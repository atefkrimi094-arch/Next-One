package dev.blackleg.app.data

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.longOrNull
import java.net.InetAddress
import java.net.InetSocketAddress
import java.security.cert.X509Certificate
import java.security.interfaces.ECPublicKey
import java.security.interfaces.RSAPublicKey
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import javax.net.ssl.HttpsURLConnection
import javax.net.ssl.SNIHostName
import javax.net.ssl.SNIServerName
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLSocket

private suspend fun <T> onIo(block: suspend () -> T): T = withContext(Dispatchers.IO) { block() }

/** runCatching for suspend calls: keeps cancellation working, swallows everything else. */
private suspend fun <T> attempt(block: suspend () -> T): T? = try {
    block()
} catch (e: CancellationException) {
    throw e
} catch (e: Exception) {
    null
}

private val dnsTypes = mapOf(
    1 to "A", 2 to "NS", 5 to "CNAME", 6 to "SOA", 12 to "PTR",
    15 to "MX", 16 to "TXT", 28 to "AAAA", 33 to "SRV", 257 to "CAA",
)

private fun JsonElement?.text(): String? = (this as? JsonPrimitive)?.contentOrNull
private fun JsonElement?.number(): Long? = (this as? JsonPrimitive)?.longOrNull
private fun JsonObject.text(key: String): String? = this[key].text()
private fun JsonObject.strings(key: String): List<String> =
    (this[key] as? JsonArray)?.mapNotNull { it.text() } ?: emptyList()

private fun formatIso(value: String?): String = if (value.isNullOrBlank()) "-" else value.take(10)

private fun date(value: Date): String = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(value)

private fun dnsStatus(code: Int): String = when (code) {
    0 -> "NOERROR"
    1 -> "FORMERR"
    2 -> "SERVFAIL"
    3 -> "NXDOMAIN"
    5 -> "REFUSED"
    else -> "RCODE $code"
}

private fun reverseName(host: String): String {
    if (!host.contains(':')) {
        return host.split('.').reversed().joinToString(".") + ".in-addr.arpa"
    }
    val nibbles = InetAddress.getByName(host).address
        .map { (it.toInt() and 0xFF).toString(16).padStart(2, '0') }
        .joinToString("")
        .reversed()
    return nibbles.toCharArray().joinToString(".") + ".ip6.arpa"
}

object ReconRepository {

    suspend fun dns(target: String, type: String): DnsResult = dnsName(Targets.host(target), type)

    suspend fun dnsName(host: String, type: String): DnsResult = onIo {
        val name = if (type == "PTR") reverseName(host) else host
        val url = "https://dns.google/resolve?name=${Targets.encode(name)}&type=$type"
        val root = Http.getJson(url) as? JsonObject ?: throw ApiException("Unexpected DNS response")

        fun answers(key: String): List<DnsAnswer> = (root[key] as? JsonArray)?.mapNotNull { element ->
            val obj = element as? JsonObject ?: return@mapNotNull null
            val data = obj.text("data") ?: return@mapNotNull null
            val code = obj["type"].number()?.toInt() ?: return@mapNotNull null
            DnsAnswer(
                name = obj.text("name").orEmpty(),
                type = dnsTypes[code] ?: "TYPE$code",
                ttl = obj["TTL"].number() ?: 0,
                data = data,
            )
        } ?: emptyList()

        val code = root["Status"].number()?.toInt() ?: -1
        val records = answers("Answer")
        val authority = answers("Authority")
        if (code != 0 && records.isEmpty()) {
            throw ApiException("DNS answered ${dnsStatus(code)}: no $type records for $name")
        }
        DnsResult(host, type, dnsStatus(code), records, authority)
    }

    suspend fun rdap(target: String): RdapInfo = onIo {
        val host = Targets.host(target)
        val kind = if (Targets.isIp(host)) "ip" else "domain"
        val root = Http.getJson("https://rdap.org/$kind/$host") as? JsonObject
            ?: throw ApiException("Unexpected RDAP response")
        if (kind == "domain") domainRdap(root) else ipRdap(root)
    }

    private fun domainRdap(root: JsonObject): RdapInfo {
        val fields = mutableListOf<Field>()
        root.text("handle")?.let { fields += Field("Registry handle", it) }
        root.entities().firstOrNull { it.roles.contains("registrar") }?.name
            ?.let { fields += Field("Registrar", it) }
        root.text("port43")?.let { fields += Field("WHOIS server", it) }
        return RdapInfo(
            kind = "Domain registration",
            headline = root.text("ldhName") ?: root.text("unicodeName") ?: "domain",
            fields = fields,
            statuses = root.strings("status"),
            nameservers = root.nameservers(),
            entities = root.entities().map {
                RdapEntity(it.roles.joinToString(", ").ifBlank { "entity" }, it.name ?: "-")
            },
            events = root.events(),
        )
    }

    private fun ipRdap(root: JsonObject): RdapInfo {
        val fields = mutableListOf<Field>()
        root.text("name")?.let { fields += Field("Network name", it) }
        root.text("handle")?.let { fields += Field("Handle", it) }
        val start = root.text("startAddress")
        val end = root.text("endAddress")
        if (start != null && end != null) fields += Field("Address range", "$start - $end")
        root.text("country")?.let { fields += Field("Country", it) }
        root.text("type")?.let { fields += Field("Type", it) }
        root.text("parentHandle")?.let { fields += Field("Parent", it) }
        return RdapInfo(
            kind = "IP network registration",
            headline = root.text("name") ?: start ?: "network",
            fields = fields,
            statuses = root.strings("status"),
            nameservers = emptyList(),
            entities = root.entities().map {
                RdapEntity(it.roles.joinToString(", ").ifBlank { "entity" }, it.name ?: "-")
            },
            events = root.events(),
        )
    }

    private data class RawEntity(val roles: List<String>, val name: String?)

    private fun JsonObject.entities(): List<RawEntity> =
        (this["entities"] as? JsonArray)?.mapNotNull { element ->
            val obj = element as? JsonObject ?: return@mapNotNull null
            RawEntity(obj.strings("roles"), obj.vcardName())
        } ?: emptyList()

    private fun JsonObject.vcardName(): String? {
        val properties = (this["vcardArray"] as? JsonArray)?.getOrNull(1) as? JsonArray ?: return null
        return properties.mapNotNull { it as? JsonArray }
            .firstOrNull { it.getOrNull(0).text() == "fn" }
            ?.getOrNull(3).text()
    }

    private fun JsonObject.events(): List<RdapEvent> =
        (this["events"] as? JsonArray)?.mapNotNull { element ->
            val obj = element as? JsonObject ?: return@mapNotNull null
            val action = obj.text("eventAction") ?: return@mapNotNull null
            RdapEvent(
                action.replace('-', ' ').replaceFirstChar { it.uppercase() },
                formatIso(obj.text("eventDate")),
            )
        } ?: emptyList()

    private fun JsonObject.nameservers(): List<String> =
        (this["nameservers"] as? JsonArray)?.mapNotNull { element ->
            (element as? JsonObject)?.let { it.text("ldhName") ?: it.text("unicodeName") }
        } ?: emptyList()

    suspend fun certificateTransparency(target: String): CtInfo = onIo {
        val domain = Targets.host(target)
        val query = Targets.encode("%.$domain")
        val url = "https://crt.sh/?q=$query&output=json&exclude=expired&deduplicate=Y"
        val array = Http.getJson(url) as? JsonArray
            ?: throw ApiException("crt.sh returned an unexpected response")
        if (array.isEmpty()) throw ApiException("No unexpired certificates are logged for $domain")

        val names = sortedSetOf<String>()
        val issuers = linkedSetOf<String>()
        var newest: String? = null
        for (element in array) {
            val obj = element as? JsonObject ?: continue
            obj.text("issuer_name")?.let { issuer ->
                val short = issuer.split(',').takeLast(2).joinToString(",").trim()
                if (short.isNotBlank()) issuers += short
            }
            obj.text("name_value")?.split('\n')?.forEach { raw ->
                val name = raw.trim().lowercase().removePrefix("*.")
                if (name.isNotBlank() && (name == domain || name.endsWith(".$domain"))) names += name
            }
            val notBefore = obj.text("not_before")
            if (notBefore != null && (newest == null || notBefore > newest)) newest = notBefore
        }
        CtInfo(
            domain = domain,
            certCount = array.size,
            names = names.take(400),
            issuers = issuers.take(8),
            newest = formatIso(newest),
        )
    }

    private data class HeaderRule(val header: String, val note: String)

    private val headerRules = listOf(
        HeaderRule("strict-transport-security", "Tells browsers to use HTTPS only on later visits."),
        HeaderRule("content-security-policy", "Restricts which scripts and origins may run. The main defence against XSS."),
        HeaderRule("x-content-type-options", "Stops browsers guessing content types (nosniff)."),
        HeaderRule("x-frame-options", "Blocks clickjacking by refusing to be framed."),
        HeaderRule("referrer-policy", "Controls how much URL data leaks to other sites."),
        HeaderRule("permissions-policy", "Turns off browser features the site does not need."),
        HeaderRule("cross-origin-opener-policy", "Isolates the page from cross-origin windows."),
        HeaderRule("cross-origin-resource-policy", "Limits which origins may embed the response."),
    )

    private val disclosureHeaders = setOf("server", "x-powered-by", "x-aspnet-version", "x-generator")

    suspend fun httpHeaders(target: String): HttpInfo = onIo {
        val host = Targets.host(target)
        val url = "https://$host"
        val response = Http.fetch(url)

        val findings = headerRules.map { rule ->
            HeaderFinding(
                name = rule.header,
                value = response.headers.firstOrNull { it.first.equals(rule.header, true) }?.second,
                note = rule.note,
            )
        }
        val disclosures = response.headers
            .filter { it.first.lowercase() in disclosureHeaders }
            .map { Field(it.first, it.second) }
        val other = response.headers
            .filterNot { header -> headerRules.any { it.header.equals(header.first, true) } }
            .filterNot { it.first.lowercase() in disclosureHeaders }
            .map { Field(it.first, it.second) }

        val securityTxt = runCatching {
            val result = Http.fetch("https://$host/.well-known/security.txt")
            if (result.status == 200) result.bodyPreview.trim().take(1500) else null
        }.getOrNull()

        HttpInfo(url, response.status, response.protocol, findings, disclosures, securityTxt, other)
    }

    suspend fun tls(target: String): TlsInfo = onIo {
        val host = Targets.host(target)
        val factory = SSLContext.getDefault().socketFactory
        val socket = factory.createSocket() as SSLSocket
        socket.use { ssl ->
            if (!Targets.isIp(host)) {
                val params = ssl.sslParameters
                params.serverNames = arrayListOf<SNIServerName>(SNIHostName(host))
                ssl.sslParameters = params
            }
            ssl.connect(InetSocketAddress(host, 443), 10_000)
            ssl.soTimeout = 10_000
            ssl.startHandshake()

            val session = ssl.session
            val certificate = session.peerCertificates.firstOrNull() as? X509Certificate
                ?: throw ApiException("The server did not present a certificate")

            val sans = certificate.subjectAlternativeNames
                ?.mapNotNull { entry ->
                    val value = entry.getOrNull(1)?.toString() ?: return@mapNotNull null
                    when (entry.getOrNull(0)) {
                        2 -> value.lowercase()
                        7 -> value
                        else -> null
                    }
                }
                ?.distinct()
                .orEmpty()

            TlsInfo(
                host = host,
                protocol = session.protocol,
                cipher = session.cipherSuite,
                hostnameVerified = runCatching {
                    HttpsURLConnection.getDefaultHostnameVerifier().verify(host, session)
                }.getOrDefault(false),
                subject = certificate.subjectX500Principal.name,
                issuer = certificate.issuerX500Principal.name,
                validFrom = date(certificate.notBefore),
                validTo = date(certificate.notAfter),
                daysLeft = (certificate.notAfter.time - System.currentTimeMillis()) / 86_400_000L,
                serial = certificate.serialNumber.toString(16),
                sigAlg = certificate.sigAlgName,
                keyBits = when (val key = certificate.publicKey) {
                    is RSAPublicKey -> key.modulus.bitLength()
                    is ECPublicKey -> key.params.order.bitLength()
                    else -> null
                },
                sans = sans,
                chainLength = session.peerCertificates.size,
            )
        }
    }

    suspend fun ipInfo(target: String): IpInfo = onIo {
        val host = Targets.host(target)
        val ip = if (Targets.isIp(host)) {
            host
        } else {
            runCatching { InetAddress.getByName(host).hostAddress }
                .getOrElse { throw ApiException("Could not resolve $host to an IP address") }
        }
        val root = Http.getJson("https://ipapi.co/$ip/json/") as? JsonObject
            ?: throw ApiException("Unexpected response from the IP service")
        if (root.text("error") == "true") {
            throw ApiException(root.text("reason") ?: "The IP service rejected this lookup")
        }
        val fields = listOfNotNull(
            root.text("ip")?.let { Field("IP address", it) },
            listOfNotNull(root.text("city"), root.text("region"), root.text("country_name"))
                .joinToString(", ").takeIf { it.isNotBlank() }?.let { Field("Location", it) },
            root.text("org")?.takeIf { it.isNotBlank() }?.let { Field("Organisation", it) },
            root.text("asn")?.takeIf { it.isNotBlank() }?.let { Field("ASN", it) },
            root.text("timezone")?.takeIf { it.isNotBlank() }?.let { Field("Timezone", it) },
            listOfNotNull(root.text("latitude"), root.text("longitude"))
                .joinToString(", ").takeIf { it.isNotBlank() }?.let { Field("Coordinates", it) },
        )
        IpInfo(ip, fields)
    }

    // ---- read-only probes -------------------------------------------------

    private fun methodNote(status: Int): String = when (status) {
        200 -> "Answered"
        204 -> "Answered with no content"
        301, 302, 303, 307, 308 -> "Redirect"
        400 -> "Bad request"
        401 -> "Authentication required"
        403 -> "Forbidden"
        404 -> "Not found"
        405 -> "Method not allowed"
        501 -> "Not implemented"
        else -> "HTTP $status"
    }

    suspend fun methods(target: String): MethodsInfo = onIo {
        val url = Targets.url(target)
        val probes = mutableListOf<MethodProbe>()
        var allow: List<String> = emptyList()
        var traceEchoes = false

        val options = runCatching { Http.probe(url, "OPTIONS") }.getOrNull()
        if (options == null) {
            probes += MethodProbe("OPTIONS", 0, null, "No answer")
        } else {
            val header = options.headers.firstOrNull { it.first.equals("Allow", true) }?.second
            allow = header
                ?.split(',')
                ?.map { it.trim().uppercase() }
                ?.filter { it.isNotEmpty() }
                ?.distinct()
                ?: emptyList()
            probes += MethodProbe(
                "OPTIONS",
                options.status,
                header,
                if (header != null) "Server advertises these methods" else "No Allow header returned",
            )
        }

        val head = runCatching { Http.probe(url, "HEAD") }.getOrNull()
        probes += MethodProbe("HEAD", head?.status ?: 0, null, head?.let { methodNote(it.status) } ?: "No answer")

        val trace = runCatching { Http.probe(url, "TRACE") }.getOrNull()
        if (trace == null) {
            probes += MethodProbe("TRACE", 0, null, "No answer")
        } else {
            traceEchoes = trace.status in 200..299 && trace.bodyPreview.contains("TRACE ", ignoreCase = true)
            probes += MethodProbe(
                "TRACE",
                trace.status,
                null,
                if (traceEchoes) "TRACE is enabled and echoes the request: cross-site tracing risk"
                else "TRACE refused or ignored, which is correct",
            )
        }

        MethodsInfo(url, allow, traceEchoes, probes)
    }

    private val readableFiles = listOf(
        "/robots.txt",
        "/sitemap.xml",
        "/.well-known/security.txt",
        "/humans.txt",
    )

    suspend fun files(target: String): FilesInfo = onIo {
        val host = Targets.host(target)
        val results = readableFiles.map { path ->
            val response = runCatching { Http.fetch("https://$host$path") }.getOrNull()
            when {
                response == null -> FetchedFile(path, 0, null, "No answer")
                response.status in 200..299 -> FetchedFile(
                    path,
                    response.status,
                    response.bodyPreview.trim().take(2000),
                    "Found",
                )
                response.status == 404 -> FetchedFile(path, response.status, null, "Not present")
                else -> FetchedFile(path, response.status, null, methodNote(response.status))
            }
        }
        FilesInfo(host, results)
    }

    private class Signature(val name: String, val pattern: Regex, val evidence: String)

    private val techSignatures = listOf(
        Signature("WordPress", Regex("wp-content|wp-includes"), "wp-content paths"),
        Signature("Drupal", Regex("sites/default/files|drupal"), "Drupal paths"),
        Signature("Joomla", Regex("joomla|/media/system/js/"), "Joomla paths"),
        Signature("Shopify", Regex("cdn\\.shopify\\.com"), "Shopify CDN"),
        Signature("Next.js", Regex("__next_data__|/_next/"), "Next.js bundle"),
        Signature("React", Regex("data-reactroot|react-dom"), "React markup"),
        Signature("Vue", Regex("data-v-[0-9a-f]{6}|__vue__"), "Vue attributes"),
        Signature("Angular", Regex("ng-version|ng-app"), "Angular attributes"),
        Signature("jQuery", Regex("jquery[.-]?\\d"), "jQuery include"),
        Signature("Bootstrap", Regex("bootstrap(\\.min)?\\.css"), "Bootstrap CSS"),
        Signature("Google Analytics", Regex("google-analytics\\.com|gtag\\("), "Analytics tag"),
        Signature("Google Tag Manager", Regex("googletagmanager\\.com"), "Tag manager"),
        Signature("reCAPTCHA", Regex("recaptcha"), "reCAPTCHA widget"),
        Signature("Cloudflare", Regex("cf-ray|cloudflare"), "Cloudflare edge"),
        Signature("Akamai", Regex("akamai"), "Akamai edge"),
        Signature("Fastly", Regex("fastly"), "Fastly edge"),
        Signature("nginx", Regex("nginx"), "nginx in a header"),
        Signature("Apache", Regex("apache"), "Apache in a header"),
        Signature("Microsoft IIS", Regex("microsoft-iis"), "IIS in a header"),
        Signature("PHP", Regex("php/\\d|x-powered-by: php"), "PHP in a header"),
        Signature("ASP.NET", Regex("asp\\.net|x-aspnet"), "ASP.NET in a header"),
        Signature("Express", Regex("x-powered-by: express"), "Express in a header"),
        Signature("Laravel", Regex("laravel_session"), "Laravel session cookie"),
        Signature("Django", Regex("csrftoken"), "Django CSRF cookie"),
        Signature("Rails", Regex("_rails_session|phusion"), "Rails session markers"),
    )

    suspend fun tech(target: String): TechInfo = onIo {
        val url = Targets.url(target)
        val response = Http.fetch(url)
        val headers = response.headers.joinToString("\n") { "${it.first}: ${it.second}" }
        val haystack = (headers + "\n" + response.bodyPreview).lowercase()
        val findings = techSignatures
            .filter { it.pattern.containsMatchIn(haystack) }
            .map { TechFinding(it.name, it.evidence) }
            .distinctBy { it.name }
        val server = response.headers.firstOrNull { it.first.equals("Server", true) }?.second
        val poweredBy = response.headers.firstOrNull { it.first.equals("X-Powered-By", true) }?.second
        TechInfo(url, server, poweredBy, findings)
    }

    private val dkimSelectors = listOf("default", "google", "selector1", "selector2", "k1", "mail", "s1", "dkim")

    private fun txtRecords(result: DnsResult?): List<String> =
        result?.answers
            ?.filter { it.type == "TXT" }
            ?.map { it.data.trim('"', ' ') }
            ?: emptyList()

    suspend fun email(target: String): EmailInfo = onIo {
        val domain = Targets.host(target)

        val mx = attempt { dns(domain, "MX") }
            ?.answers?.filter { it.type == "MX" }?.map { it.data } ?: emptyList()

        val txt = txtRecords(attempt { dns(domain, "TXT") })
        val spf = txt.firstOrNull { it.startsWith("v=spf1", ignoreCase = true) }

        val dmarcTxt = txtRecords(attempt { dnsName("_dmarc.$domain", "TXT") })
        val dmarc = dmarcTxt.firstOrNull { it.startsWith("v=DMARC1", ignoreCase = true) }

        val dkim = dkimSelectors.filter { selector ->
            val records = txtRecords(attempt { dnsName("$selector._domainkey.$domain", "TXT") })
            records.any { it.contains("v=DKIM1") || it.contains("p=") }
        }

        val checks = mutableListOf<EmailCheck>()
        var score = 0

        if (mx.isEmpty()) {
            checks += EmailCheck("MX records", "missing", "No mail exchangers found, so the domain may not receive mail")
        } else {
            score += 10
            checks += EmailCheck("MX records", "ok", mx.joinToString(", "))
        }

        if (spf == null) {
            checks += EmailCheck("SPF", "missing", "No v=spf1 record, so anyone can claim to send mail as this domain")
        } else {
            val policy = when {
                spf.contains("-all") -> "-all (hard fail)"
                spf.contains("~all") -> "~all (soft fail)"
                spf.contains("?all") -> "?all (neutral)"
                spf.contains("+all") -> "+all (any host may send)"
                else -> "no all mechanism"
            }
            val strict = spf.contains("-all")
            score += if (strict) 35 else 25
            checks += EmailCheck("SPF", if (strict) "ok" else "warn", "$policy · ${spf.take(140)}")
        }

        if (dmarc == null) {
            checks += EmailCheck("DMARC", "missing", "No _dmarc record, so receivers cannot enforce a policy")
        } else {
            val policy = Regex("p\\s*=\\s*(none|quarantine|reject)", RegexOption.IGNORE_CASE)
                .find(dmarc)?.groupValues?.get(1)?.lowercase()
            score += when (policy) {
                "reject" -> 35
                "quarantine" -> 25
                else -> 10
            }
            checks += EmailCheck(
                "DMARC",
                if (policy == "reject" || policy == "quarantine") "ok" else "warn",
                "policy ${policy ?: "unset"} · ${dmarc.take(140)}",
            )
        }

        if (dkim.isEmpty()) {
            checks += EmailCheck("DKIM", "warn", "No common selector answered; the domain may use a custom one")
        } else {
            score += 20
            checks += EmailCheck("DKIM", "ok", "Selectors found: ${dkim.joinToString(", ")}")
        }

        val grade = when {
            score >= 90 -> "A"
            score >= 75 -> "B"
            score >= 55 -> "C"
            score >= 35 -> "D"
            else -> "F"
        }
        EmailInfo(domain, mx, checks, grade, score.coerceAtMost(100))
    }

    private val archiveHints = listOf(
        "?", "admin", "api", "backup", ".env", ".git", "config", "login", "upload", "debug", "test", "private",
    )

    suspend fun archive(target: String): ArchiveInfo = onIo {
        val domain = Targets.host(target)
        val url = "https://web.archive.org/cdx/search/cdx" +
            "?url=${Targets.encode("$domain/*")}" +
            "&output=json&fl=original,timestamp,statuscode&collapse=urlkey&limit=1500"
        val rows = Http.getJson(url) as? JsonArray ?: throw ApiException("Unexpected archive response")
        val entries = rows.drop(1).mapNotNull { row ->
            val cells = (row as? JsonArray)?.mapNotNull { (it as? JsonPrimitive)?.contentOrNull }
            if (cells == null || cells.size < 3) null else ArchivedUrl(cells[0], cells[1], cells[2])
        }
        val interesting = entries
            .filter { entry -> archiveHints.any { entry.url.lowercase().contains(it) } }
            .take(40)
        ArchiveInfo(domain, entries.size, interesting)
    }

    suspend fun cve(query: String): CveInfo = onIo {
        val text = query.trim()
        if (text.length < 3) throw ApiException("Enter at least three characters, such as a product name or CVE id")
        val url = "https://services.nvd.nist.gov/rest/json/cves/2.0" +
            "?keywordSearch=${Targets.encode(text)}&resultsPerPage=15"
        val root = Http.getJson(url) as? JsonObject ?: throw ApiException("Unexpected NVD response")
        val total = root["totalResults"].number()?.toInt() ?: 0
        val entries = (root["vulnerabilities"] as? JsonArray)?.mapNotNull { element ->
            val cve = ((element as? JsonObject)?.get("cve")) as? JsonObject ?: return@mapNotNull null
            val id = cve.text("id") ?: return@mapNotNull null
            val summary = (cve["descriptions"] as? JsonArray)
                ?.mapNotNull { it as? JsonObject }
                ?.firstOrNull { it.text("lang") == "en" }
                ?.text("value")
                .orEmpty()
            val metrics = cve["metrics"] as? JsonObject
            val cvss = ((metrics?.get("cvssMetricV31") as? JsonArray)?.firstOrNull() as? JsonObject)
                ?.get("cvssData") as? JsonObject
            val score = (cvss?.get("baseScore") as? JsonPrimitive)?.contentOrNull?.toDoubleOrNull()
            CveEntry(
                id = id,
                score = score,
                severity = cvss?.text("baseSeverity").orEmpty(),
                published = cve.text("published").orEmpty().take(10),
                summary = summary.take(400),
            )
        } ?: emptyList()
        CveInfo(text, total, entries)
    }
}

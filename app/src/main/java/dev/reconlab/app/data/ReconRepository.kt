package dev.reconlab.app.data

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

private suspend fun <T> onIo(block: () -> T): T = withContext(Dispatchers.IO) { block() }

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

    suspend fun dns(target: String, type: String): DnsResult = onIo {
        val host = Targets.host(target)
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
}

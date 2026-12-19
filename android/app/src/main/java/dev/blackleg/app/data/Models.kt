package dev.blackleg.app.data

data class Field(val label: String, val value: String)

data class DnsAnswer(val name: String, val type: String, val ttl: Long, val data: String)

data class DnsResult(
    val host: String,
    val type: String,
    val status: String,
    val answers: List<DnsAnswer>,
    val authority: List<DnsAnswer>,
)

data class RdapEntity(val roles: String, val name: String)

data class RdapEvent(val action: String, val date: String)

data class RdapInfo(
    val kind: String,
    val headline: String,
    val fields: List<Field>,
    val statuses: List<String>,
    val nameservers: List<String>,
    val entities: List<RdapEntity>,
    val events: List<RdapEvent>,
)

data class CtInfo(
    val domain: String,
    val certCount: Int,
    val names: List<String>,
    val issuers: List<String>,
    val newest: String?,
)

data class HeaderFinding(val name: String, val value: String?, val note: String) {
    val present: Boolean get() = value != null
}

data class HttpInfo(
    val url: String,
    val status: Int,
    val protocol: String,
    val findings: List<HeaderFinding>,
    val disclosures: List<Field>,
    val securityTxt: String?,
    val otherHeaders: List<Field>,
) {
    val score: Int
        get() = if (findings.isEmpty()) 0 else findings.count { it.present } * 100 / findings.size
}

data class TlsInfo(
    val host: String,
    val protocol: String,
    val cipher: String,
    val hostnameVerified: Boolean,
    val subject: String,
    val issuer: String,
    val validFrom: String,
    val validTo: String,
    val daysLeft: Long,
    val serial: String,
    val sigAlg: String,
    val keyBits: Int?,
    val sans: List<String>,
    val chainLength: Int,
)

data class IpInfo(val ip: String, val fields: List<Field>)

data class JwtInfo(
    val header: String,
    val payload: String,
    val claims: List<Field>,
    val warnings: List<String>,
)

data class Entropy(val bits: Double, val label: String, val note: String)

data class PortEntry(val port: Int, val service: String, val proto: String, val note: String)

data class MethodProbe(val method: String, val status: Int, val allow: String?, val note: String)

data class MethodsInfo(
    val url: String,
    val allow: List<String>,
    val traceEchoes: Boolean,
    val probes: List<MethodProbe>,
)

data class FetchedFile(val path: String, val status: Int, val content: String?, val note: String)

data class FilesInfo(val host: String, val files: List<FetchedFile>)

data class TechFinding(val name: String, val evidence: String)

data class TechInfo(
    val url: String,
    val server: String?,
    val poweredBy: String?,
    val findings: List<TechFinding>,
)

data class EmailCheck(val label: String, val status: String, val detail: String)

data class EmailInfo(
    val domain: String,
    val mx: List<String>,
    val checks: List<EmailCheck>,
    val grade: String,
    val score: Int,
)

data class ArchivedUrl(val url: String, val timestamp: String, val status: String)

data class ArchiveInfo(val domain: String, val total: Int, val interesting: List<ArchivedUrl>)

data class CveEntry(
    val id: String,
    val score: Double?,
    val severity: String,
    val published: String,
    val summary: String,
)

data class CveInfo(val query: String, val total: Int, val entries: List<CveEntry>)

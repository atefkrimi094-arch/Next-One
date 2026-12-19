package dev.reconlab.app.data

import java.net.URLEncoder

/**
 * Input hygiene for everything the user types. Every lookup target passes through
 * [host] so a stray scheme, path or port never reaches a request builder.
 */
object Targets {
    private val domainPattern = Regex("^[a-z0-9]([a-z0-9._-]*[a-z0-9])?$")
    private val ipv4Pattern = Regex("^\\d{1,3}(\\.\\d{1,3}){3}$")
    private val ipv6Pattern = Regex("^[0-9a-f:]+$")

    fun clean(raw: String): String {
        var value = raw.trim().lowercase()
        value = value.removePrefix("https://").removePrefix("http://")
        value = value.substringBefore('/').substringBefore('?').substringBefore('#')
        value = when {
            value.startsWith("[") -> value.removePrefix("[").substringBefore(']')
            value.count { it == ':' } == 1 -> value.substringBefore(':')
            else -> value
        }
        return value.trimEnd('.')
    }

    fun host(raw: String): String {
        val value = clean(raw)
        if (value.isBlank()) throw ApiException("Enter a domain name or IP address")
        if (value.length > 253) throw ApiException("That host name is too long")
        val looksValid = domainPattern.matches(value) || ipv4Pattern.matches(value) || ipv6Pattern.matches(value)
        if (!looksValid) throw ApiException("That does not look like a domain or IP address")
        return value
    }

    fun isIp(value: String): Boolean =
        ipv4Pattern.matches(value) || (value.contains(':') && ipv6Pattern.matches(value))

    fun url(raw: String): String = "https://" + host(raw)

    fun encode(value: String): String = URLEncoder.encode(value, "UTF-8")
}

package dev.blackleg.app.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.util.concurrent.TimeUnit

/**
 * The assistant talks to any OpenAI-compatible endpoint and may call the six
 * read-only lookups below. It cannot scan, run a command, or change a setting:
 * the only things it can reach are the functions declared in [AiTools].
 */
const val AI_SYSTEM_PROMPT = """You are BlackLeg's assistant inside an educational
reconnaissance app. The person using it learns how public data about a host is
gathered, and is expected to hold authorisation for any host they name.

You may call these read-only lookups: dns_lookup, http_headers, tls_certificate,
certificate_logs, email_security, ip_info. Each one only reads public records or
sends a single safe HTTPS request. Use them when a question is about a specific
host, and explain what the results mean.

Rules:
- You cannot run shell commands, scan ports, brute force, or exploit anything.
  If asked, say what a professional would run and let them decide.
- Refuse to help with a host the user has not named and has no claim to.
- Be concrete and short. Prefer passive checks first, and say when something
  would be intrusive.
"""

data class AiSettings(
    val baseUrl: String = DEFAULT_BASE_URL,
    val model: String = DEFAULT_MODEL,
    val apiKey: String = "",
) {
    val ready: Boolean get() = baseUrl.isNotBlank() && model.isNotBlank()

    val chatUrl: String get() = baseUrl.trim().trimEnd('/') + "/chat/completions"

    companion object {
        const val DEFAULT_BASE_URL = "http://10.0.2.2:11434/v1"
        const val DEFAULT_MODEL = "llama3.1"
    }
}

sealed interface AiTurn {
    data class User(val text: String) : AiTurn
    data class Reply(val text: String) : AiTurn
    data class Step(val label: String, val hint: String = "") : AiTurn
    data class Problem(val text: String) : AiTurn
}

data class ToolOutcome(val label: String, val text: String)

object AiTools {
    private fun function(name: String, description: String, property: String = "host"): JsonObject =
        buildJsonObject {
            put("type", "function")
            put(
                "function",
                buildJsonObject {
                    put("name", name)
                    put("description", description)
                    put(
                        "parameters",
                        buildJsonObject {
                            put("type", "object")
                            put(
                                "properties",
                                buildJsonObject {
                                    put(
                                        property,
                                        buildJsonObject {
                                            put("type", "string")
                                            put("description", "Host name or IP address, for example example.com")
                                        },
                                    )
                                },
                            )
                            put("required", buildJsonArray { add(property) })
                        },
                    )
                },
            )
        }

    val schema: JsonArray = buildJsonArray {
        add(function("dns_lookup", "Resolve A, AAAA, MX, TXT, NS or CNAME records for a host."))
        add(function("http_headers", "Fetch response headers over HTTPS and audit the security headers."))
        add(function("tls_certificate", "Read the TLS certificate: issuer, subject, validity, SANs."))
        add(function("certificate_logs", "Names seen for the host in public certificate transparency logs."))
        add(function("email_security", "Check SPF, DMARC, DKIM and MX for a domain."))
        add(function("ip_info", "Address and ownership details for a host or IP."))
    }

    suspend fun run(name: String, arguments: JsonElement): ToolOutcome = try {
        val host = hostOf(arguments)
        if (host.isBlank()) {
            ToolOutcome(name, "No host was given. Ask the user which host they mean.")
        } else {
            when (name) {
                "dns_lookup" -> dns(host)
                "http_headers" -> headers(host)
                "tls_certificate" -> tls(host)
                "certificate_logs" -> ct(host)
                "email_security" -> email(host)
                "ip_info" -> ip(host)
                else -> ToolOutcome(name, "There is no lookup called $name.")
            }
        }
    } catch (e: Throwable) {
        ToolOutcome(name, "The lookup failed: ${friendlyMessage(e)}")
    }

    /** Arguments arrive as an object from some servers and as a JSON string from others. */
    internal fun hostOf(arguments: JsonElement): String {
        val obj = when {
            arguments is JsonObject -> arguments
            arguments is JsonPrimitive && arguments.isString ->
                runCatching { Http.json.parseToJsonElement(arguments.content).jsonObject }.getOrNull()
            else -> null
        } ?: return ""
        return obj["host"]?.jsonPrimitive?.contentOrNull.orEmpty().trim()
    }

    private suspend fun dns(host: String): ToolOutcome {
        val result = ReconRepository.dns(host, "A")
        val lines = result.answers.take(12).joinToString("\n") { "${it.type} ${it.name} ${it.data} (ttl ${it.ttl})" }
        return ToolOutcome(
            "DNS lookup for ${result.host}",
            "DNS ${result.type} for ${result.host}, status ${result.status}:\n" + lines.ifBlank { "no records returned" },
        )
    }

    private suspend fun headers(host: String): ToolOutcome {
        val info = ReconRepository.httpHeaders(host)
        val present = info.findings.filter { it.present }
        val missing = info.findings.filterNot { it.present }
        val body = buildString {
            appendLine("HTTP ${info.status} over ${info.protocol} for ${info.url}")
            appendLine("security headers present: " + present.joinToString { it.name }.ifBlank { "none" })
            appendLine("security headers missing: " + missing.joinToString { it.name }.ifBlank { "none" })
            info.disclosures.take(4).forEach { appendLine("${it.label}: ${it.value}") }
        }
        return ToolOutcome("header audit for ${info.url}", body.trim())
    }

    private suspend fun tls(host: String): ToolOutcome {
        val info = ReconRepository.tls(host)
        val body = buildString {
            appendLine("TLS ${info.protocol}, cipher ${info.cipher}")
            appendLine("subject: ${info.subject}")
            appendLine("issuer: ${info.issuer}")
            appendLine("valid ${info.validFrom} to ${info.validTo} (${info.daysLeft} days left)")
            appendLine("hostname verified: ${info.hostnameVerified}, chain length ${info.chainLength}")
            appendLine("SANs: " + info.sans.take(12).joinToString(", "))
        }
        return ToolOutcome("TLS certificate for $host", body.trim())
    }

    private suspend fun ct(host: String): ToolOutcome {
        val info = ReconRepository.certificateTransparency(host)
        val body = buildString {
            appendLine("${info.certCount} certificate(s) in the logs for ${info.domain}")
            appendLine("newest: ${info.newest ?: "unknown"}")
            appendLine("issuers: " + info.issuers.take(5).joinToString(", "))
            appendLine("names: " + info.names.take(15).joinToString(", "))
        }
        return ToolOutcome("certificate logs for ${info.domain}", body.trim())
    }

    private suspend fun email(host: String): ToolOutcome {
        val info = ReconRepository.email(host)
        val body = buildString {
            appendLine("email setup for ${info.domain}: ${info.grade} (${info.score}/100)")
            appendLine("MX: " + info.mx.take(4).joinToString(", "))
            info.checks.take(6).forEach { appendLine("${it.label}: ${it.status} - ${it.detail}") }
        }
        return ToolOutcome("email security for ${info.domain}", body.trim())
    }

    private suspend fun ip(host: String): ToolOutcome {
        val info = ReconRepository.ipInfo(host)
        val body = "address ${info.ip}\n" + info.fields.take(10).joinToString("\n") { "${it.label}: ${it.value}" }
        return ToolOutcome("IP details for ${info.ip}", body)
    }
}

class AiClient(private val settings: AiSettings) {
    private val json = Http.json

    private val client = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(180, TimeUnit.SECONDS)
        .callTimeout(240, TimeUnit.SECONDS)
        .build()

    /**
     * One exchange, including any tool rounds. [history] is the visible
     * conversation as role to content pairs; [onStep] reports each lookup.
     */
    suspend fun ask(
        history: List<Pair<String, String>>,
        system: String = AI_SYSTEM_PROMPT,
        onStep: (String) -> Unit = {},
    ): String = withContext(Dispatchers.IO) {
        val messages = mutableListOf<JsonObject>()
        messages += buildJsonObject {
            put("role", "system")
            put("content", system)
        }
        history.forEach { (role, content) ->
            messages += buildJsonObject {
                put("role", role)
                put("content", content)
            }
        }

        repeat(MAX_ROUNDS) {
            val message = messageOf(post(messages))
            val calls = message["tool_calls"]?.let { runCatching { it.jsonArray }.getOrNull() }
            val text = message["content"]?.jsonPrimitive?.contentOrNull.orEmpty().trim()

            if (calls.isNullOrEmpty()) {
                return@withContext text.ifBlank { "The model returned an empty answer." }
            }

            messages += message
            calls.forEach { element ->
                val call = element.jsonObject
                val function = call["function"]?.jsonObject
                val name = function?.get("name")?.jsonPrimitive?.contentOrNull.orEmpty()
                val arguments = function?.get("arguments") ?: JsonPrimitive("{}")
                val id = call["id"]?.jsonPrimitive?.contentOrNull.orEmpty()

                val outcome = AiTools.run(name, arguments)
                onStep(outcome.label)
                messages += buildJsonObject {
                    put("role", "tool")
                    put("tool_call_id", id)
                    put("name", name)
                    put("content", outcome.text.take(4000))
                }
            }
        }
        "The model kept calling lookups without answering. Try a narrower question."
    }

    private fun messageOf(body: JsonObject): JsonObject {
        val choice = body["choices"]?.jsonArray?.firstOrNull()?.jsonObject
            ?: throw ApiException("The model returned no choices.")
        return choice["message"]?.jsonObject ?: throw ApiException("The model returned no message.")
    }

    private fun post(messages: List<JsonObject>): JsonObject {
        val payload = buildJsonObject {
            put("model", settings.model)
            put("messages", JsonArray(messages))
            put("tools", AiTools.schema)
            put("tool_choice", "auto")
            put("temperature", 0.2)
            put("stream", false)
        }

        val builder = Request.Builder()
            .url(settings.chatUrl)
            .header("Content-Type", "application/json")
            .post(payload.toString().toRequestBody(JSON_TYPE))

        if (settings.apiKey.isNotBlank()) {
            builder.header("Authorization", "Bearer ${settings.apiKey.trim()}")
        }

        client.newCall(builder.build()).execute().use { response ->
            val body = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                val hint = if (response.code == 401 || response.code == 403) {
                    " The key was rejected; check the API key in settings."
                } else {
                    ""
                }
                throw ApiException("HTTP ${response.code} from the model endpoint.$hint ${body.take(160)}".trim())
            }
            return try {
                json.parseToJsonElement(body).jsonObject
            } catch (e: Exception) {
                throw ApiException("The endpoint answered with something that is not JSON.")
            }
        }
    }

    private companion object {
        const val MAX_ROUNDS = 4
        val JSON_TYPE = "application/json".toMediaType()
    }
}

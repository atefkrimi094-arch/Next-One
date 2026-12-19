package dev.blackleg.app.data

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.concurrent.TimeUnit
import javax.net.ssl.SSLException

class ApiException(message: String) : Exception(message)

data class RawResponse(
    val status: Int,
    val message: String,
    val protocol: String,
    val headers: List<Pair<String, String>>,
    val bodyPreview: String,
)

object Http {
    private const val USER_AGENT = "BlackLeg/2.2 (Android; educational)"

    val json = Json { ignoreUnknownKeys = true; isLenient = true }

    private val client = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .callTimeout(45, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .build()

    private fun request(url: String) = Request.Builder()
        .url(url)
        .header("User-Agent", USER_AGENT)
        .header("Accept", "application/json, text/plain;q=0.9, */*;q=0.8")
        .build()

    fun getText(url: String): String {
        client.newCall(request(url)).execute().use { response ->
            if (!response.isSuccessful) {
                throw ApiException("HTTP ${response.code} from ${response.request.url.host}")
            }
            return response.body?.string() ?: throw ApiException("Empty response from ${response.request.url.host}")
        }
    }

    fun getJson(url: String): JsonElement = try {
        json.parseToJsonElement(getText(url))
    } catch (e: ApiException) {
        throw e
    } catch (e: Exception) {
        throw ApiException("Response was not valid JSON")
    }

    fun fetch(url: String): RawResponse = client.newCall(request(url)).execute().use { response ->
        RawResponse(
            status = response.code,
            message = response.message,
            protocol = response.protocol.toString(),
            headers = response.headers.toList(),
            bodyPreview = response.peekBody(4096).string(),
        )
    }

    /** Safe methods only: the caller must never pass a method that can change server state. */
    fun probe(url: String, method: String): RawResponse {
        require(method in setOf("GET", "HEAD", "OPTIONS", "TRACE")) { "Unsafe method $method" }
        val probeRequest = Request.Builder()
            .url(url)
            .header("User-Agent", USER_AGENT)
            .header("Accept", "*/*")
            .method(method, null)
            .build()
        return client.newCall(probeRequest).execute().use { response ->
            RawResponse(
                status = response.code,
                message = response.message,
                protocol = response.protocol.toString(),
                headers = response.headers.toList(),
                bodyPreview = response.peekBody(4096).string(),
            )
        }
    }
}

fun friendlyMessage(error: Throwable): String = when (error) {
    is ApiException -> error.message ?: "Lookup failed"
    is UnknownHostException -> "Host not found. Check the spelling and your connection."
    is SocketTimeoutException -> "The server took too long to answer. Try again."
    is SSLException -> "TLS handshake failed: ${error.message ?: "unknown reason"}"
    is IOException -> "Network error: ${error.message ?: "no connection"}"
    else -> error.message ?: error.javaClass.simpleName
}

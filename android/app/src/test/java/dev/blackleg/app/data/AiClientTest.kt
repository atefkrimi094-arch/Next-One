package dev.blackleg.app.data

import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test

/**
 * The assistant talks to an OpenAI-compatible endpoint over HTTP. These tests
 * put a real server on a loopback port and run the whole exchange: the first
 * answer asks for a lookup, the second answers in prose.
 */
class AiClientTest {

    private lateinit var server: MockWebServer

    @Before
    fun start() {
        server = MockWebServer()
        server.start()
    }

    @After
    fun stop() {
        server.shutdown()
    }

    private fun settings(): AiSettings =
        AiSettings(
            baseUrl = server.url("/v1").toString().trimEnd('/'),
            model = "test-model",
            apiKey = "test-key",
        )

    @Test
    fun toolRoundTripsAndTheAnswerComesBack() = runBlocking {
        server.enqueue(MockResponse().setBody(TOOL_CALL).setHeader("Content-Type", "application/json"))
        server.enqueue(MockResponse().setBody(FINAL_ANSWER).setHeader("Content-Type", "application/json"))

        val steps = mutableListOf<String>()
        val answer = AiClient(settings()).ask(listOf("user" to "look at example.com")) { steps += it }

        assertEquals("The certificate expires in 42 days.", answer)
        assertEquals(1, steps.size)
        assertTrue(steps[0].contains("no_such_lookup"))

        val first = Json.parseToJsonElement(server.takeRequest().body.readUtf8()).jsonObject
        assertEquals("test-model", first["model"]?.jsonPrimitive?.content)
        assertTrue(first["tools"]!!.jsonArray.size >= 6)

        val second = Json.parseToJsonElement(server.takeRequest().body.readUtf8()).jsonObject
        val messages = second["messages"]!!.jsonArray.map { it.jsonObject }
        val toolMessage = messages.last { it["role"]?.jsonPrimitive?.content == "tool" }
        assertEquals("no_such_lookup", toolMessage["name"]?.jsonPrimitive?.content)
        assertTrue(toolMessage["content"]!!.jsonPrimitive.content.contains("no lookup called"))
    }

    @Test
    fun theKeyTravelsAsABearerToken() = runBlocking {
        server.enqueue(MockResponse().setBody(FINAL_ANSWER).setHeader("Content-Type", "application/json"))
        AiClient(settings()).ask(listOf("user" to "hello"))
        assertEquals("Bearer test-key", server.takeRequest().getHeader("Authorization"))
    }

    @Test
    fun aRejectedKeyIsReportedWithAHint() = runBlocking {
        server.enqueue(
            MockResponse().setResponseCode(401).setBody("""{"error":"nope"}""")
                .setHeader("Content-Type", "application/json"),
        )
        try {
            AiClient(settings()).ask(listOf("user" to "hello"))
            fail("expected ApiException")
        } catch (e: ApiException) {
            assertTrue(e.message!!.contains("401"))
            assertTrue(e.message!!.contains("key"))
        }
    }

    @Test
    fun missingHostIsExplainedToTheModelWithoutANetworkCall() = runBlocking {
        val outcome = AiTools.run("dns_lookup", Json.parseToJsonElement("{}"))
        assertTrue(outcome.text.contains("No host"))
    }

    @Test
    fun unknownLookupIsNamed() = runBlocking {
        val outcome = AiTools.run("rm_rf", Json.parseToJsonElement("""{"host":"example.com"}"""))
        assertTrue(outcome.text.contains("no lookup called"))
    }

    @Test
    fun argumentsAreReadWhetherTheyArriveAsAStringOrAnObject() {
        val asString = kotlinx.serialization.json.JsonPrimitive("""{"host":"example.com"}""")
        val asObject = Json.parseToJsonElement("""{"host":"example.com"}""")
        assertEquals("example.com", AiTools.hostOf(asString))
        assertEquals("example.com", AiTools.hostOf(asObject))
        assertEquals("", AiTools.hostOf(kotlinx.serialization.json.JsonPrimitive("not json")))
        assertEquals("", AiTools.hostOf(Json.parseToJsonElement("""{"other":"x"}""")))
    }

    @Test
    fun everyDeclaredToolTakesAHost() {
        val tools = AiTools.schema.map { it.jsonObject["function"]!!.jsonObject }
        assertEquals(6, tools.size)
        tools.forEach { function ->
            val name = function["name"]!!.jsonPrimitive.content
            val required = function["parameters"]!!.jsonObject["required"]!!.jsonArray
            assertTrue("$name requires a host", required.any { it.jsonPrimitive.content == "host" })
        }
    }

    private companion object {
        val TOOL_CALL = """
            {"choices":[{"message":{"role":"assistant","content":null,
              "tool_calls":[{"id":"call_1","type":"function",
                "function":{"name":"no_such_lookup","arguments":"{\"host\":\"example.com\"}"}}]}}]}
        """.trimIndent()

        val FINAL_ANSWER = """
            {"choices":[{"message":{"role":"assistant",
              "content":"The certificate expires in 42 days."}}]}
        """.trimIndent()
    }
}

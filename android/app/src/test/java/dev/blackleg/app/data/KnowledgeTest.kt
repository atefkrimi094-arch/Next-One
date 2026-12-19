package dev.blackleg.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** The reference data in assets, read the way the app reads it. */
class KnowledgeTest {
    private val base = Knowledge.parse(File("src/main/assets/knowledge.json").readText())

    @Test
    fun everyEntryIsComplete() {
        assertTrue(base.entryCount >= 90)
        for (topic in base.topics) {
            assertTrue(topic.entries.isNotEmpty())
            for (entry in topic.entries) {
                assertTrue("${topic.id}/${entry.term}", entry.term.isNotBlank())
                assertTrue("${topic.id}/${entry.term}", entry.meaning.isNotBlank())
                assertTrue("${topic.id}/${entry.term}", entry.matters.isNotBlank())
                assertTrue("${topic.id}/${entry.term}", entry.defender.isNotBlank())
                assertTrue("${topic.id}/${entry.term}", entry.source.startsWith("https://"))
            }
        }
    }

    @Test
    fun everyLookupTheAssistantCanCallHasATopic() {
        for (name in listOf("dns_lookup", "http_headers", "tls_certificate", "certificate_logs", "email_security", "ip_info")) {
            assertNotNull(name, base.forTool(name))
        }
    }

    @Test
    fun searchReachesTheEmailTopic() {
        val hits = base.find("dmarc")
        assertTrue(hits.any { it.first == "email" })
    }

    @Test
    fun aMissingHeaderIsExplainedByTerm() {
        val topic = base.topic("headers")
        assertNotNull(topic)
        val hsts = topic!!.entries.firstOrNull { it.term == "Strict-Transport-Security" }
        assertNotNull(hsts)
        assertTrue(hsts!!.recommended)
    }

    @Test
    fun theBriefNamesEveryTopicAndStaysTrimmed() {
        val brief = Knowledge.brief(base, limit = 2600)
        assertTrue(brief.length <= 2600)
        for (topic in base.topics) {
            assertTrue(topic.title, brief.contains(topic.title))
        }
    }

    @Test
    fun theListsAreUsable() {
        assertTrue((base.lists["subdomains"]?.items?.size ?: 0) >= 20)
        assertTrue(base.lists["paths"]?.items?.contains("/.well-known/security.txt") == true)
        assertTrue(base.lists["ports"]?.items?.contains("443") == true)
    }

    @Test
    fun anUnknownTopicIsNull() {
        assertEquals(null, base.topic("nonsense"))
    }
}

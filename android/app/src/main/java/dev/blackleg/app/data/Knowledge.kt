package dev.blackleg.app.data

import android.content.Context
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
data class KnowledgeEntry(
    val term: String,
    val meaning: String,
    val matters: String,
    val defender: String,
    val source: String,
    val recommended: Boolean = false,
)

@Serializable
data class KnowledgeTopic(
    val id: String,
    val title: String,
    val summary: String,
    val tools: List<String> = emptyList(),
    val entries: List<KnowledgeEntry> = emptyList(),
)

@Serializable
data class KnowledgeList(
    val description: String = "",
    val items: List<String> = emptyList(),
)

@Serializable
data class KnowledgeBase(
    val version: Int,
    val updated: String,
    val topics: List<KnowledgeTopic> = emptyList(),
    val lists: Map<String, KnowledgeList> = emptyMap(),
) {
    val entryCount: Int get() = topics.sumOf { it.entries.size }

    fun topic(id: String): KnowledgeTopic? = topics.firstOrNull { it.id == id }

    fun forTool(tool: String): KnowledgeTopic? = topics.firstOrNull { tool in it.tools }

    fun find(query: String): List<Pair<String, KnowledgeEntry>> {
        val needle = query.trim().lowercase()
        if (needle.isEmpty()) return emptyList()
        return topics.flatMap { topic ->
            topic.entries
                .filter {
                    needle in it.term.lowercase() ||
                        needle in it.meaning.lowercase() ||
                        needle in it.matters.lowercase()
                }
                .map { topic.id to it }
        }
    }
}

/**
 * The reference data that ships in assets/knowledge.json. The Linux CLI carries
 * the same file, so a finding is explained with the same words on both surfaces.
 */
object Knowledge {
    private val json = Json { ignoreUnknownKeys = true }

    @Volatile
    private var cached: KnowledgeBase? = null

    fun parse(text: String): KnowledgeBase = json.decodeFromString(text)

    fun load(context: Context): KnowledgeBase = cached ?: synchronized(this) {
        cached ?: parse(
            context.assets.open("knowledge.json").bufferedReader().use { it.readText() },
        ).also { cached = it }
    }

    fun brief(base: KnowledgeBase, limit: Int = 2600, perTopic: Int = 3): String {
        val lines = mutableListOf("Reference material, authoritative for this app:")
        var size = lines.first().length
        for (topic in base.topics) {
            val head = "\n${topic.title} - ${topic.summary}"
            if (size + head.length > limit) break
            lines += head
            size += head.length + 1
        }
        for (topic in base.topics) {
            for (entry in topic.entries.take(perTopic)) {
                val line = "- ${entry.term}: ${entry.meaning}"
                if (size + line.length > limit) return lines.joinToString("\n")
                lines += line
                size += line.length + 1
            }
        }
        return lines.joinToString("\n")
    }

    fun grounded(context: Context): String = AI_SYSTEM_PROMPT + "\n\n" + brief(load(context))
}

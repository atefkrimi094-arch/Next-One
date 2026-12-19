package dev.blackleg.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import dev.blackleg.app.data.Knowledge
import dev.blackleg.app.data.KnowledgeEntry
import dev.blackleg.app.ui.LabScaffold
import dev.blackleg.app.ui.ListRow
import dev.blackleg.app.ui.NoticeBox
import dev.blackleg.app.ui.ScreenColumn
import dev.blackleg.app.ui.SectionLabel
import dev.blackleg.app.ui.theme.Amber
import dev.blackleg.app.ui.theme.InkHigh
import dev.blackleg.app.ui.theme.Rose
import dev.blackleg.app.ui.theme.Sky
import dev.blackleg.app.ui.theme.TextHigh
import dev.blackleg.app.ui.theme.TextMuted

@Composable
fun KnowledgeScreen(onBack: () -> Unit, onOpenTopic: (String) -> Unit) {
    val context = LocalContext.current
    val base = remember { runCatching { Knowledge.load(context) }.getOrNull() }

    LabScaffold("Reference", "What the output means", onBack) { padding ->
        ScreenColumn(padding) {
            if (base == null) {
                NoticeBox(
                    title = "Reference data is missing",
                    body = "Reinstall the app. The knowledge base ships inside the APK.",
                    accent = Rose,
                )
                return@ScreenColumn
            }
            Text(
                "${base.entryCount} entries, updated ${base.updated}. The assistant and the Linux " +
                    "CLI read the same file, so a finding is explained the same way on both.",
                style = MaterialTheme.typography.bodySmall,
                color = TextMuted,
            )
            base.topics.forEach { topic ->
                ListRow(
                    title = topic.title,
                    subtitle = topic.summary,
                    icon = Icons.AutoMirrored.Outlined.MenuBook,
                    accent = Sky,
                    trailing = "${topic.entries.size}",
                    onClick = { onOpenTopic(topic.id) },
                )
            }
            SectionLabel("Lists", Amber)
            base.lists.forEach { (name, list) ->
                Text(
                    "$name (${list.items.size})",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextHigh,
                )
                Text(
                    list.description,
                    style = MaterialTheme.typography.bodySmall,
                    color = TextMuted,
                )
            }
        }
    }
}

@Composable
fun KnowledgeTopicScreen(topicId: String, onBack: () -> Unit) {
    val context = LocalContext.current
    val topic = remember(topicId) { runCatching { Knowledge.load(context).topic(topicId) }.getOrNull() }

    LabScaffold(topic?.title ?: "Reference", topic?.summary, onBack) { padding ->
        ScreenColumn(padding) {
            if (topic == null) {
                NoticeBox(
                    title = "No such topic",
                    body = "The reference data in this build does not have a topic called $topicId.",
                    accent = Rose,
                )
                return@ScreenColumn
            }
            topic.entries.forEach { entry -> EntryCard(entry) }
        }
    }
}

@Composable
private fun EntryCard(entry: KnowledgeEntry) {
    Surface(color = InkHigh, shape = RoundedCornerShape(12.dp)) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(entry.term, style = MaterialTheme.typography.bodyMedium, color = TextHigh)
            Text(entry.meaning, style = MaterialTheme.typography.bodySmall, color = TextMuted)
            Labeled("Why it matters", entry.matters, Amber)
            Labeled("What the owner should do", entry.defender, Sky)
            Text(entry.source, style = MaterialTheme.typography.bodySmall, color = TextMuted)
        }
    }
}

@Composable
private fun Labeled(label: String, body: String, accent: Color) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        SectionLabel(label, accent)
        Text(body, style = MaterialTheme.typography.bodySmall, color = TextHigh)
    }
}

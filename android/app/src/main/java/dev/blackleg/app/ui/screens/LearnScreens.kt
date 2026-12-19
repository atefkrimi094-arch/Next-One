package dev.blackleg.app.ui.screens

import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import dev.blackleg.app.data.Lessons
import dev.blackleg.app.ui.CodeBlock
import dev.blackleg.app.ui.FieldList
import dev.blackleg.app.ui.LabScaffold
import dev.blackleg.app.ui.ListRow
import dev.blackleg.app.ui.NoticeBox
import dev.blackleg.app.ui.Pill
import dev.blackleg.app.ui.ScreenColumn
import dev.blackleg.app.ui.SectionLabel
import dev.blackleg.app.ui.theme.Amber
import dev.blackleg.app.ui.theme.Mint
import dev.blackleg.app.ui.theme.Rose
import dev.blackleg.app.ui.theme.Sky
import dev.blackleg.app.ui.theme.TextHigh
import dev.blackleg.app.ui.theme.TextMuted

@Composable
fun LearnScreen(onBack: () -> Unit, onOpenLesson: (String) -> Unit, onOpenReference: () -> Unit) {
    LabScaffold("Field notes", "Nine short lessons", onBack) { padding ->
        ScreenColumn(padding) {
            Text(
                "Read these before you point any tool at a target. They are short on purpose: " +
                    "each one covers a single idea you can use the same day.",
                style = MaterialTheme.typography.bodySmall,
                color = TextMuted,
            )
            ListRow(
                title = "Reference",
                subtitle = "What the output means: ports, DNS, headers, TLS, email and more",
                icon = Icons.AutoMirrored.Outlined.MenuBook,
                accent = Sky,
                trailing = "look up",
                onClick = onOpenReference,
            )
            Lessons.all.forEach { lesson ->
                ListRow(
                    title = lesson.title,
                    subtitle = lesson.tagline,
                    icon = Icons.AutoMirrored.Outlined.MenuBook,
                    accent = Amber,
                    trailing = "${lesson.minutes} min",
                    onClick = { onOpenLesson(lesson.id) },
                )
            }
        }
    }
}

@Composable
fun LessonScreen(lessonId: String, onBack: () -> Unit) {
    val lesson = Lessons.byId(lessonId)

    LabScaffold(lesson?.title ?: "Lesson", lesson?.tagline, onBack) { padding ->
        ScreenColumn(padding) {
            if (lesson == null) {
                NoticeBox("Missing lesson", "That lesson is not in this build.", Rose)
                return@ScreenColumn
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Pill("${lesson.minutes} min read", Amber)
                Pill("field notes", Sky)
            }
            lesson.sections.forEach { section ->
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(section.heading, style = MaterialTheme.typography.titleMedium, color = Mint)
                    Text(
                        section.body,
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextHigh,
                    )
                }
            }
            if (lesson.sources.isNotEmpty()) {
                SectionLabel("Sources")
                FieldList(lesson.sources.map { it.label to it.value })
            }
            Spacer(Modifier.height(12.dp))
        }
    }
}

@Composable
fun AboutScreen(onBack: () -> Unit, onResetConsent: () -> Unit) {
    val context = LocalContext.current

    LabScaffold("About", "BlackLeg", onBack) { padding ->
        ScreenColumn(padding) {
            Text(
                "BlackLeg is a learning app. It walks through the passive side of reconnaissance " +
                    "and explains what each result means, using public data sources that anyone can query.",
                style = MaterialTheme.typography.bodyMedium,
                color = TextHigh,
            )

            SectionLabel("Where the data comes from")
            FieldList(
                listOf(
                    "DNS records" to "dns.google (Google Public DNS over HTTPS)",
                    "Registration" to "rdap.org (RDAP, the modern WHOIS)",
                    "Certificates" to "crt.sh (Certificate Transparency logs)",
                    "HTTP headers" to "the target site itself, over HTTPS",
                    "IP details" to "ipapi.co",
                    "Archive history" to "archive.org (Wayback Machine CDX API)",
                    "Vulnerabilities" to "nvd.nist.gov (NIST National Vulnerability Database)",
                ),
            )
            Text(
                "Those services see the names you look up. The hash, encoding, JWT and passphrase " +
                    "tools run entirely on the device.",
                style = MaterialTheme.typography.bodySmall,
                color = TextMuted,
            )

            SectionLabel("What it does not do", Amber)
            CodeBlock(
                "No port scanning\n" +
                    "No brute forcing\n" +
                    "No exploitation\n" +
                    "No unsafe HTTP methods\n" +
                    "No account, no telemetry, no analytics",
            )

            NoticeBox(
                title = "Scope is everything",
                body = "Reconnaissance on a system you do not own or have written permission to test " +
                    "can be a criminal offence, even when it only reads public data. Practise on your " +
                    "own lab.",
                accent = Amber,
            )

            NoticeBox(
                title = "Disclaimer",
                body = "This app is for education only. The creator is not responsible for anything " +
                    "you do with it, or for any consequence of using it.",
                accent = Amber,
            )

            SectionLabel("Licence")
            Text(
                "Source code is released under the MIT licence. The lessons are original text written " +
                    "for this project.",
                style = MaterialTheme.typography.bodySmall,
                color = TextMuted,
            )

            OutlinedButton(
                onClick = onResetConsent,
                shape = RoundedCornerShape(10.dp),
            ) {
                Text("Show the consent notice again", style = MaterialTheme.typography.labelMedium, color = Sky)
            }

            Text(
                "Version ${versionName(context)}",
                style = MaterialTheme.typography.labelSmall,
                color = TextMuted,
                modifier = Modifier.padding(top = 6.dp, bottom = 12.dp),
            )
        }
    }
}

@Suppress("DEPRECATION")
private fun versionName(context: Context): String = runCatching {
    context.packageManager.getPackageInfo(context.packageName, 0).versionName
}.getOrNull() ?: "unknown"

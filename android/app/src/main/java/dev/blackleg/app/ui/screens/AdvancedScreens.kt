package dev.blackleg.app.ui.screens

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.blackleg.app.data.ArchiveInfo
import dev.blackleg.app.data.CveInfo
import dev.blackleg.app.data.EmailInfo
import dev.blackleg.app.data.FilesInfo
import dev.blackleg.app.data.MethodsInfo
import dev.blackleg.app.data.ReconRepository
import dev.blackleg.app.data.TechInfo
import dev.blackleg.app.ui.ActionButton
import dev.blackleg.app.ui.CodeBlock
import dev.blackleg.app.ui.KeyValueRow
import dev.blackleg.app.ui.LabScaffold
import dev.blackleg.app.ui.LabTextField
import dev.blackleg.app.ui.NoticeBox
import dev.blackleg.app.ui.Pill
import dev.blackleg.app.ui.ScreenColumn
import dev.blackleg.app.ui.SectionLabel
import dev.blackleg.app.ui.UiState
import dev.blackleg.app.ui.UiStateView
import dev.blackleg.app.ui.rememberLookup
import dev.blackleg.app.ui.theme.Amber
import dev.blackleg.app.ui.theme.Mint
import dev.blackleg.app.ui.theme.Mono
import dev.blackleg.app.ui.theme.Rose
import dev.blackleg.app.ui.theme.Sky
import dev.blackleg.app.ui.theme.TextHigh
import dev.blackleg.app.ui.theme.TextMuted

@Composable
private fun PillRow(items: List<String>, color: Color = Sky) {
    Row(
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        items.forEach { Pill(it, color) }
    }
}

@Composable
private fun statusColor(status: String): Color = when (status) {
    "ok" -> Mint
    "warn" -> Amber
    "missing" -> Rose
    else -> TextMuted
}

@Composable
fun MethodsScreen(onBack: () -> Unit) {
    var target by rememberSaveable { mutableStateOf("") }
    val lookup = rememberLookup<MethodsInfo>()
    val submit: () -> Unit = {
        if (target.isNotBlank()) lookup.run { ReconRepository.methods(target) }
    }

    LabScaffold("HTTP methods", "OPTIONS, HEAD and TRACE only", onBack) { padding ->
        ScreenColumn(padding) {
            Text(
                "Three safe requests. POST, PUT, PATCH and DELETE are never sent because they can " +
                    "change data on the server.",
                style = MaterialTheme.typography.bodySmall,
                color = TextMuted,
            )
            LabTextField(target, { target = it }, "example.com", onDone = submit)
            ActionButton(label = "Probe methods", onClick = submit, enabled = target.isNotBlank(), busy = lookup.value is UiState.Loading)
            UiStateView(lookup.value) { result ->
                if (result.traceEchoes) {
                    NoticeBox(
                        "TRACE is enabled",
                        "The server echoes the request back. That enables cross-site tracing, " +
                            "which can leak cookies to script. Most servers disable TRACE.",
                        accent = Rose,
                    )
                }
                if (result.allow.isNotEmpty()) {
                    SectionLabel("Advertised in Allow", Mint)
                    PillRow(result.allow)
                }
                SectionLabel("Answers", TextMuted)
                result.probes.forEach { probe ->
                    KeyValueRow(
                        probe.method,
                        if (probe.status == 0) probe.note else "${probe.status} · ${probe.note}",
                    )
                }
            }
        }
    }
}

@Composable
fun FilesScreen(onBack: () -> Unit) {
    var target by rememberSaveable { mutableStateOf("") }
    val lookup = rememberLookup<FilesInfo>()
    val submit: () -> Unit = {
        if (target.isNotBlank()) lookup.run { ReconRepository.files(target) }
    }

    LabScaffold("Published files", "robots, sitemap, security.txt", onBack) { padding ->
        ScreenColumn(padding) {
            Text(
                "Four files that sites publish on purpose. They often reveal paths, sitemaps and " +
                    "the right address for a security report.",
                style = MaterialTheme.typography.bodySmall,
                color = TextMuted,
            )
            LabTextField(target, { target = it }, "example.com", onDone = submit)
            ActionButton(label = "Fetch files", onClick = submit, enabled = target.isNotBlank(), busy = lookup.value is UiState.Loading)
            UiStateView(lookup.value) { result ->
                result.files.forEach { file ->
                    KeyValueRow(
                        file.path,
                        if (file.status == 0) file.note else "${file.status} · ${file.note}",
                    )
                    if (file.content != null) {
                        CodeBlock(file.content)
                    }
                }
            }
        }
    }
}

@Composable
fun TechScreen(onBack: () -> Unit) {
    var target by rememberSaveable { mutableStateOf("") }
    val lookup = rememberLookup<TechInfo>()
    val submit: () -> Unit = {
        if (target.isNotBlank()) lookup.run { ReconRepository.tech(target) }
    }

    LabScaffold("Technology", "What the homepage gives away", onBack) { padding ->
        ScreenColumn(padding) {
            Text(
                "One page request, then the headers and markup are matched against common " +
                    "products. Fingerprints are hints, not proof.",
                style = MaterialTheme.typography.bodySmall,
                color = TextMuted,
            )
            LabTextField(target, { target = it }, "example.com", onDone = submit)
            ActionButton(label = "Fingerprint", onClick = submit, enabled = target.isNotBlank(), busy = lookup.value is UiState.Loading)
            UiStateView(lookup.value) { result ->
                if (result.server != null) KeyValueRow("Server", result.server)
                if (result.poweredBy != null) KeyValueRow("X-Powered-By", result.poweredBy)
                if (result.findings.isEmpty()) {
                    NoticeBox("Nothing matched", "No known signature appeared in the headers or markup.")
                } else {
                    SectionLabel("${result.findings.size} signatures", Mint)
                    result.findings.forEach { finding ->
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Pill(finding.name, Mint)
                            Text(
                                finding.evidence,
                                style = MaterialTheme.typography.bodySmall,
                                color = TextMuted,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun EmailScreen(onBack: () -> Unit) {
    var target by rememberSaveable { mutableStateOf("") }
    val lookup = rememberLookup<EmailInfo>()
    val submit: () -> Unit = {
        if (target.isNotBlank()) lookup.run { ReconRepository.email(target) }
    }

    LabScaffold("Email security", "SPF, DMARC and DKIM", onBack) { padding ->
        ScreenColumn(padding) {
            Text(
                "These DNS records decide whether anyone can send mail pretending to be this " +
                    "domain. Every check here is a normal resolver query.",
                style = MaterialTheme.typography.bodySmall,
                color = TextMuted,
            )
            LabTextField(target, { target = it }, "example.com", onDone = submit)
            ActionButton(label = "Check email records", onClick = submit, enabled = target.isNotBlank(), busy = lookup.value is UiState.Loading)
            UiStateView(lookup.value) { result ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        result.grade,
                        style = MaterialTheme.typography.displaySmall.copy(fontFamily = Mono, fontWeight = FontWeight.Bold),
                        color = when (result.grade) {
                            "A", "B" -> Mint
                            "C" -> Amber
                            else -> Rose
                        },
                    )
                    Column {
                        Text("${result.score} of 100", style = MaterialTheme.typography.bodyMedium, color = TextHigh)
                        Text(
                            "Grade from MX, SPF strictness, DMARC policy and DKIM",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextMuted,
                        )
                    }
                }
                result.checks.forEach { check ->
                    KeyValueRow(check.label, check.detail)
                    PillRow(listOf(check.status.uppercase()), statusColor(check.status))
                }
                if (result.mx.isNotEmpty()) {
                    SectionLabel("Mail exchangers", Sky)
                    result.mx.forEach { Text(it, style = MaterialTheme.typography.labelMedium.copy(fontFamily = Mono), color = TextHigh) }
                }
            }
        }
    }
}

@Composable
fun ArchiveScreen(onBack: () -> Unit) {
    var target by rememberSaveable { mutableStateOf("") }
    val lookup = rememberLookup<ArchiveInfo>()
    val submit: () -> Unit = {
        if (target.isNotBlank()) lookup.run { ReconRepository.archive(target) }
    }

    LabScaffold("Archive history", "Wayback Machine snapshots", onBack) { padding ->
        ScreenColumn(padding) {
            Text(
                "The Internet Archive keeps old copies of pages. Dead endpoints, forgotten " +
                    "parameters and test paths often survive there.",
                style = MaterialTheme.typography.bodySmall,
                color = TextMuted,
            )
            LabTextField(target, { target = it }, "example.com", onDone = submit)
            ActionButton(label = "Search archive", onClick = submit, enabled = target.isNotBlank(), busy = lookup.value is UiState.Loading)
            UiStateView(lookup.value) { result ->
                KeyValueRow("Archived URLs", "${result.total} found (capped at 1500)")
                if (result.interesting.isEmpty()) {
                    NoticeBox("Nothing notable", "No archived URL matched the interest list.")
                } else {
                    SectionLabel("Worth a look", Amber)
                    result.interesting.forEach { entry ->
                        Text(
                            entry.url,
                            style = MaterialTheme.typography.labelMedium.copy(fontFamily = Mono),
                            color = TextHigh,
                            modifier = Modifier.padding(vertical = 3.dp),
                        )
                        Text(
                            "captured ${entry.timestamp} · HTTP ${entry.status}",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextMuted,
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun CveScreen(onBack: () -> Unit) {
    var query by rememberSaveable { mutableStateOf("") }
    val lookup = rememberLookup<CveInfo>()
    val submit: () -> Unit = {
        if (query.isNotBlank()) lookup.run { ReconRepository.cve(query) }
    }

    LabScaffold("Vulnerability lookup", "NVD keyword search", onBack) { padding ->
        ScreenColumn(padding) {
            Text(
                "Search the National Vulnerability Database by product, vendor or CVE id. " +
                    "The public API is rate limited, so repeated searches may need a pause.",
                style = MaterialTheme.typography.bodySmall,
                color = TextMuted,
            )
            LabTextField(query, { query = it }, "nginx 1.24 or CVE-2024", onDone = submit)
            ActionButton(label = "Search NVD", onClick = submit, enabled = query.isNotBlank(), busy = lookup.value is UiState.Loading)
            UiStateView(lookup.value) { result ->
                KeyValueRow("Matches", "${result.total} records, showing ${result.entries.size}")
                result.entries.forEach { entry ->
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            entry.id,
                            style = MaterialTheme.typography.bodyMedium.copy(fontFamily = Mono, fontWeight = FontWeight.Medium),
                            color = TextHigh,
                        )
                        if (entry.score != null) {
                            Pill(
                                "${entry.score} ${entry.severity}".trim(),
                                when {
                                    entry.score >= 9.0 -> Rose
                                    entry.score >= 7.0 -> Amber
                                    else -> Sky
                                },
                            )
                        }
                    }
                    Text(
                        "published ${entry.published}",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextMuted,
                    )
                    Text(
                        entry.summary,
                        style = MaterialTheme.typography.bodySmall,
                        color = TextHigh,
                    )
                }
            }
        }
    }
}

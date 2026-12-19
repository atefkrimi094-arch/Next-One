package dev.blackleg.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.blackleg.app.data.CtInfo
import dev.blackleg.app.data.DnsAnswer
import dev.blackleg.app.data.DnsResult
import dev.blackleg.app.data.HttpInfo
import dev.blackleg.app.data.IpInfo
import dev.blackleg.app.data.RdapInfo
import dev.blackleg.app.data.ReconRepository
import dev.blackleg.app.data.TlsInfo
import dev.blackleg.app.ui.ActionButton
import dev.blackleg.app.ui.CodeBlock
import dev.blackleg.app.ui.FieldList
import dev.blackleg.app.ui.FindingRow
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
import dev.blackleg.app.ui.theme.InkRaised
import dev.blackleg.app.ui.theme.Line
import dev.blackleg.app.ui.theme.Mint
import dev.blackleg.app.ui.theme.Mono
import dev.blackleg.app.ui.theme.Rose
import dev.blackleg.app.ui.theme.Sky
import dev.blackleg.app.ui.theme.TextHigh
import dev.blackleg.app.ui.theme.TextMuted

private val dnsRecordTypes = listOf("A", "AAAA", "MX", "TXT", "NS", "CNAME", "SOA", "CAA", "PTR")

@Composable
fun DnsScreen(onBack: () -> Unit) {
    var target by rememberSaveable { mutableStateOf("") }
    var type by rememberSaveable { mutableStateOf("A") }
    val lookup = rememberLookup<DnsResult>()
    val submit: () -> Unit = {
        if (target.isNotBlank()) lookup.run { ReconRepository.dns(target, type) }
    }

    LabScaffold("DNS lookup", "Google public DNS over HTTPS", onBack) { padding ->
        ScreenColumn(padding) {
            Text(
                "Ask the resolver for one record type at a time. Enter an IP address with PTR " +
                    "selected to look up its reverse name.",
                style = MaterialTheme.typography.bodySmall,
                color = TextMuted,
            )
            LabTextField(target, { target = it }, "example.com", onDone = submit)
            ChipRow(dnsRecordTypes, type) { type = it }
            ActionButton(
                label = "Resolve",
                onClick = submit,
                enabled = target.isNotBlank(),
                busy = lookup.value is UiState.Loading,
            )
            UiStateView(lookup.value) { result -> DnsResultView(result) }
        }
    }
}

@Composable
private fun ChipRow(options: List<String>, selected: String, onSelect: (String) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        options.forEach { option ->
            FilterChip(
                selected = option == selected,
                onClick = { onSelect(option) },
                label = { Text(option, style = MaterialTheme.typography.labelMedium) },
                colors = FilterChipDefaults.filterChipColors(
                    containerColor = InkRaised,
                    labelColor = TextMuted,
                    selectedContainerColor = Mint.copy(alpha = 0.16f),
                    selectedLabelColor = Mint,
                ),
            )
        }
    }
}

@Composable
private fun DnsResultView(result: DnsResult) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Pill(result.status, if (result.status == "NOERROR") Mint else Rose)
            Pill("${result.answers.size} record(s)", Sky)
        }
        if (result.answers.isEmpty()) {
            NoticeBox("Nothing returned", "${result.host} has no ${result.type} records in this answer.")
        } else {
            result.answers.forEach { answer -> AnswerCard(answer) }
        }
        if (result.authority.isNotEmpty()) {
            SectionLabel("Authority section", TextMuted)
            result.authority.forEach { answer -> AnswerCard(answer, accent = TextMuted) }
        }
    }
}

@Composable
private fun AnswerCard(answer: DnsAnswer, accent: androidx.compose.ui.graphics.Color = Mint) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(InkRaised)
            .border(1.dp, Line, RoundedCornerShape(12.dp))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Pill(answer.type, accent)
            Pill("TTL ${answer.ttl}s", TextMuted)
        }
        Text(
            answer.data,
            style = MaterialTheme.typography.bodyMedium.copy(fontFamily = Mono),
            color = TextHigh,
        )
        if (answer.name.isNotBlank()) {
            Text(answer.name, style = MaterialTheme.typography.labelMedium, color = TextMuted)
        }
    }
}

@Composable
fun RdapScreen(onBack: () -> Unit) {
    var target by rememberSaveable { mutableStateOf("") }
    val lookup = rememberLookup<RdapInfo>()
    val submit: () -> Unit = {
        if (target.isNotBlank()) lookup.run { ReconRepository.rdap(target) }
    }

    LabScaffold("Registration data", "RDAP, the modern WHOIS", onBack) { padding ->
        ScreenColumn(padding) {
            Text(
                "Enter a domain for its registration record, or an IP address for the network block " +
                    "it belongs to.",
                style = MaterialTheme.typography.bodySmall,
                color = TextMuted,
            )
            LabTextField(target, { target = it }, "example.com or 8.8.8.8", onDone = submit)
            ActionButton("Look up", submit, enabled = target.isNotBlank(), busy = lookup.value is UiState.Loading)
            UiStateView(lookup.value) { result -> RdapResultView(result) }
        }
    }
}

@Composable
private fun RdapResultView(result: RdapInfo) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(
            result.headline,
            style = MaterialTheme.typography.headlineSmall.copy(fontFamily = Mono),
            color = Mint,
        )
        Pill(result.kind, Sky)
        FieldList(result.fields.map { it.label to it.value })
        if (result.statuses.isNotEmpty()) {
            SectionLabel("Status")
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                result.statuses.forEach { Pill(it, Amber) }
            }
        }
        if (result.nameservers.isNotEmpty()) {
            SectionLabel("Nameservers")
            CodeBlock(result.nameservers.joinToString("\n"))
        }
        if (result.events.isNotEmpty()) {
            SectionLabel("Events")
            FieldList(result.events.map { it.action to it.date })
        }
        if (result.entities.isNotEmpty()) {
            SectionLabel("Entities")
            result.entities.forEach { entity ->
                KeyValueRow(entity.roles, entity.name)
                HorizontalDivider(color = Line.copy(alpha = 0.5f))
            }
        }
    }
}

@Composable
fun CtScreen(onBack: () -> Unit) {
    var target by rememberSaveable { mutableStateOf("") }
    val lookup = rememberLookup<CtInfo>()
    val submit: () -> Unit = {
        if (target.isNotBlank()) lookup.run { ReconRepository.certificateTransparency(target) }
    }

    LabScaffold("Certificate transparency", "crt.sh certificate search", onBack) { padding ->
        ScreenColumn(padding) {
            Text(
                "Every publicly trusted certificate is logged. This search returns names that " +
                    "appear in certificates issued for a domain, including ones that no longer resolve.",
                style = MaterialTheme.typography.bodySmall,
                color = TextMuted,
            )
            LabTextField(target, { target = it }, "example.com", onDone = submit)
            ActionButton("Search logs", submit, enabled = target.isNotBlank(), busy = lookup.value is UiState.Loading)
            UiStateView(lookup.value) { result -> CtResultView(result) }
        }
    }
}

@Composable
private fun CtResultView(result: CtInfo) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Pill("${result.certCount} certificates", Mint)
            result.newest?.let { Pill("newest $it", Sky) }
        }
        if (result.issuers.isNotEmpty()) {
            SectionLabel("Issuers seen")
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                result.issuers.forEach { Text(it, style = MaterialTheme.typography.bodySmall, color = TextMuted) }
            }
        }
        SectionLabel("Names (${result.names.size})")
        CodeBlock(result.names.joinToString("\n"))
        Text(
            "Wildcard entries are shown without the leading asterisk. Treat the list as leads and " +
                "confirm anything you plan to report.",
            style = MaterialTheme.typography.bodySmall,
            color = TextMuted,
        )
    }
}

@Composable
fun HeadersScreen(onBack: () -> Unit) {
    var target by rememberSaveable { mutableStateOf("") }
    val lookup = rememberLookup<HttpInfo>()
    val submit: () -> Unit = {
        if (target.isNotBlank()) lookup.run { ReconRepository.httpHeaders(target) }
    }

    LabScaffold("HTTP headers", "Security headers and disclosure", onBack) { padding ->
        ScreenColumn(padding) {
            Text(
                "Fetch the front page over HTTPS and read what the server tells browsers to enforce. " +
                    "A missing header is a hardening gap, not proof of a vulnerability.",
                style = MaterialTheme.typography.bodySmall,
                color = TextMuted,
            )
            LabTextField(target, { target = it }, "example.com", onDone = submit)
            ActionButton("Fetch headers", submit, enabled = target.isNotBlank(), busy = lookup.value is UiState.Loading)
            UiStateView(lookup.value) { result -> HeadersResultView(result) }
        }
    }
}

@Composable
private fun HeadersResultView(result: HttpInfo) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Pill("HTTP ${result.status}", if (result.status in 200..399) Mint else Rose)
            Pill(result.protocol, Sky)
            Pill("score ${result.score}%", if (result.score >= 60) Mint else Amber)
        }
        SectionLabel("Security headers")
        Column {
            result.findings.forEachIndexed { index, finding ->
                if (index > 0) HorizontalDivider(color = Line.copy(alpha = 0.5f))
                FindingRow(finding.name, finding.value, finding.note)
            }
        }
        if (result.disclosures.isNotEmpty()) {
            SectionLabel("Information disclosure", Amber)
            FieldList(result.disclosures.map { it.label to it.value })
        }
        if (result.securityTxt != null) {
            SectionLabel("security.txt")
            CodeBlock(result.securityTxt)
        } else {
            NoticeBox(
                "No security.txt",
                "No /.well-known/security.txt was found, so there is no published way to report a problem.",
                Amber,
            )
        }
        if (result.otherHeaders.isNotEmpty()) {
            SectionLabel("All other headers", TextMuted)
            FieldList(result.otherHeaders.map { it.label to it.value })
        }
    }
}

@Composable
fun TlsScreen(onBack: () -> Unit) {
    var target by rememberSaveable { mutableStateOf("") }
    val lookup = rememberLookup<TlsInfo>()
    val submit: () -> Unit = {
        if (target.isNotBlank()) lookup.run { ReconRepository.tls(target) }
    }

    LabScaffold("TLS certificate", "What the server presents on port 443", onBack) { padding ->
        ScreenColumn(padding) {
            Text(
                "Open a TLS connection and read the certificate. This shows what any browser sees " +
                    "during the handshake, without trusting the result.",
                style = MaterialTheme.typography.bodySmall,
                color = TextMuted,
            )
            LabTextField(target, { target = it }, "example.com", onDone = submit)
            ActionButton("Inspect", submit, enabled = target.isNotBlank(), busy = lookup.value is UiState.Loading)
            UiStateView(lookup.value) { result -> TlsResultView(result) }
        }
    }
}

@Composable
private fun TlsResultView(result: TlsInfo) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Pill(result.protocol, Mint)
            Pill(
                if (result.hostnameVerified) "name matches" else "name mismatch",
                if (result.hostnameVerified) Mint else Rose,
            )
            Pill(
                if (result.daysLeft >= 0) "${result.daysLeft} days left" else "expired",
                if (result.daysLeft > 14) Sky else Rose,
            )
        }
        FieldList(
            listOf(
                "Subject" to result.subject,
                "Issuer" to result.issuer,
                "Valid from" to result.validFrom,
                "Valid to" to result.validTo,
                "Signature" to result.sigAlg,
                "Public key" to (result.keyBits?.let { "$it bits" } ?: "unknown"),
                "Cipher suite" to result.cipher,
                "Serial" to result.serial,
                "Chain length" to "${result.chainLength} certificate(s)",
            ),
        )
        SectionLabel("Subject alternative names (${result.sans.size})")
        CodeBlock(if (result.sans.isEmpty()) "none" else result.sans.joinToString("\n"))
    }
}

@Composable
fun IpScreen(onBack: () -> Unit) {
    var target by rememberSaveable { mutableStateOf("") }
    val lookup = rememberLookup<IpInfo>()
    val submit: () -> Unit = {
        if (target.isNotBlank()) lookup.run { ReconRepository.ipInfo(target) }
    }

    LabScaffold("IP and network", "Address details and ownership", onBack) { padding ->
        ScreenColumn(padding) {
            Text(
                "Resolve a domain or paste an address. Details come from ipapi.co and describe the " +
                    "network, not a person.",
                style = MaterialTheme.typography.bodySmall,
                color = TextMuted,
            )
            LabTextField(target, { target = it }, "example.com or 1.1.1.1", onDone = submit)
            ActionButton("Look up", submit, enabled = target.isNotBlank(), busy = lookup.value is UiState.Loading)
            UiStateView(lookup.value) { result ->
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        result.ip,
                        style = MaterialTheme.typography.headlineSmall.copy(
                            fontFamily = Mono,
                            fontWeight = FontWeight.Bold,
                        ),
                        color = Mint,
                    )
                    FieldList(result.fields.map { it.label to it.value })
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "Geolocation is approximate and often wrong at city level. Do not use it to " +
                            "make claims about where a person is.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextMuted,
                    )
                }
            }
        }
    }
}

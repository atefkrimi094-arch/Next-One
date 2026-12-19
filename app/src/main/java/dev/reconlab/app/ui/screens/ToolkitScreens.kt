package dev.reconlab.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.reconlab.app.data.Field
import dev.reconlab.app.data.JwtInfo
import dev.reconlab.app.data.Ports
import dev.reconlab.app.data.Toolkit
import dev.reconlab.app.data.friendlyMessage
import dev.reconlab.app.ui.ActionButton
import dev.reconlab.app.ui.CodeBlock
import dev.reconlab.app.ui.FieldList
import dev.reconlab.app.ui.LabScaffold
import dev.reconlab.app.ui.LabTextField
import dev.reconlab.app.ui.NoticeBox
import dev.reconlab.app.ui.Pill
import dev.reconlab.app.ui.ScreenColumn
import dev.reconlab.app.ui.SectionLabel
import dev.reconlab.app.ui.UiState
import dev.reconlab.app.ui.UiStateView
import dev.reconlab.app.ui.rememberLookup
import dev.reconlab.app.ui.theme.Amber
import dev.reconlab.app.ui.theme.InkRaised
import dev.reconlab.app.ui.theme.Line
import dev.reconlab.app.ui.theme.Mint
import dev.reconlab.app.ui.theme.Mono
import dev.reconlab.app.ui.theme.Rose
import dev.reconlab.app.ui.theme.Sky
import dev.reconlab.app.ui.theme.TextHigh
import dev.reconlab.app.ui.theme.TextMuted
import kotlin.math.roundToInt

@Composable
private fun MultiLineField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    minLines: Int = 3,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = Modifier.fillMaxWidth(),
        placeholder = { Text(placeholder, style = MaterialTheme.typography.bodyMedium, color = TextMuted) },
        minLines = minLines,
        shape = RoundedCornerShape(12.dp),
        textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = Mono),
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = Mint,
            unfocusedBorderColor = Line,
            cursorColor = Mint,
            focusedContainerColor = InkRaised,
            unfocusedContainerColor = InkRaised,
        ),
    )
}

@Composable
fun HashScreen(onBack: () -> Unit) {
    var input by rememberSaveable { mutableStateOf("") }
    var decoded by remember { mutableStateOf<String?>(null) }
    var decodeError by remember { mutableStateOf<String?>(null) }

    val hashes: List<Field> = remember(input) { if (input.isEmpty()) emptyList() else Toolkit.hashes(input) }
    val encodings: List<Field> = remember(input) { if (input.isEmpty()) emptyList() else Toolkit.encodings(input) }

    fun decode(kind: String) {
        decoded = null
        decodeError = null
        try {
            decoded = when (kind) {
                "Base64" -> Toolkit.decodeBase64(input)
                "Hex" -> Toolkit.decodeHex(input)
                else -> Toolkit.decodeUrl(input)
            }
        } catch (error: Throwable) {
            decodeError = friendlyMessage(error)
        }
    }

    LabScaffold("Hash and encode", "Offline, nothing leaves the device", onBack) { padding ->
        ScreenColumn(padding) {
            MultiLineField(input, { input = it }, "Type or paste text")
            if (hashes.isEmpty()) {
                NoticeBox("Waiting for input", "Everything below updates as you type.")
            } else {
                SectionLabel("Digests")
                FieldList(hashes.map { it.label to it.value })
                SectionLabel("Encodings")
                FieldList(encodings.map { it.label to it.value })
            }
            SectionLabel("Decode", Sky)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("Base64", "Hex", "URL").forEach { kind ->
                    OutlinedButton(
                        onClick = { decode(kind) },
                        enabled = input.isNotBlank(),
                        shape = RoundedCornerShape(10.dp),
                    ) {
                        Text(kind, style = MaterialTheme.typography.labelMedium, color = Sky)
                    }
                }
            }
            when {
                decodeError != null -> NoticeBox("Could not decode", decodeError!!, Rose)
                decoded != null -> CodeBlock(decoded!!)
            }
        }
    }
}

@Composable
fun JwtScreen(onBack: () -> Unit) {
    var token by rememberSaveable { mutableStateOf("") }
    val lookup = rememberLookup<JwtInfo>()
    val submit: () -> Unit = {
        if (token.isNotBlank()) lookup.run { Toolkit.jwt(token) }
    }

    LabScaffold("JWT inspector", "Decode without verifying", onBack) { padding ->
        ScreenColumn(padding) {
            Text(
                "Paste a JSON Web Token. Decoding is not verification: this tool reads the " +
                    "claims, it does not check the signature.",
                style = MaterialTheme.typography.bodySmall,
                color = TextMuted,
            )
            MultiLineField(token, { token = it }, "header.payload.signature", minLines = 4)
            ActionButton("Decode", submit, enabled = token.isNotBlank(), busy = lookup.value is UiState.Loading)
            UiStateView(lookup.value) { result -> JwtResultView(result) }
        }
    }
}

@Composable
private fun JwtResultView(result: JwtInfo) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (result.warnings.isNotEmpty()) {
            NoticeBox("Warnings", result.warnings.joinToString("\n\n"), Amber)
        }
        SectionLabel("Header")
        CodeBlock(result.header)
        SectionLabel("Payload")
        CodeBlock(result.payload)
        if (result.claims.isNotEmpty()) {
            SectionLabel("Claims")
            FieldList(result.claims.map { it.label to it.value })
        }
    }
}

@Composable
fun PassphraseScreen(onBack: () -> Unit) {
    var wordTotal by rememberSaveable { mutableStateOf(4f) }
    var separator by rememberSaveable { mutableStateOf("-") }
    var withDigits by rememberSaveable { mutableStateOf(true) }
    var generated by remember { mutableStateOf("") }
    var password by rememberSaveable { mutableStateOf("") }

    val words = wordTotal.roundToInt()
    val entropy = remember(password) { Toolkit.entropy(password) }

    LabScaffold("Passphrases", "Generate and score secrets offline", onBack) { padding ->
        ScreenColumn(padding) {
            SectionLabel("Passphrase generator")
            Text(
                "Words are picked with SecureRandom from a built-in list of ${Toolkit.wordCount} " +
                    "words, so the guesswork grows with every word you add.",
                style = MaterialTheme.typography.bodySmall,
                color = TextMuted,
            )
            Text("Words: $words", style = MaterialTheme.typography.labelMedium, color = TextHigh)
            Slider(
                value = wordTotal,
                onValueChange = { wordTotal = it },
                valueRange = 3f..10f,
                steps = 6,
                colors = SliderDefaults.colors(
                    thumbColor = Mint,
                    activeTrackColor = Mint,
                    inactiveTrackColor = Line,
                ),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("-", ".", "_", " ").forEach { option ->
                    OutlinedButton(
                        onClick = { separator = option },
                        shape = RoundedCornerShape(10.dp),
                    ) {
                        Text(
                            if (option == " ") "space" else option,
                            style = MaterialTheme.typography.labelMedium,
                            color = if (separator == option) Mint else TextMuted,
                        )
                    }
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text("Append two digits", style = MaterialTheme.typography.bodyMedium, color = TextHigh)
                Switch(
                    checked = withDigits,
                    onCheckedChange = { withDigits = it },
                    colors = SwitchDefaults.colors(checkedThumbColor = dev.reconlab.app.ui.theme.Ink, checkedTrackColor = Mint),
                )
            }
            ActionButton("Generate", {
                generated = Toolkit.passphrase(words, separator, withDigits)
            })
            if (generated.isNotEmpty()) {
                CodeBlock(generated)
                Text(
                    "${Toolkit.passphraseBits(words).roundToInt()} bits of entropy from the word choice alone.",
                    style = MaterialTheme.typography.bodySmall,
                    color = Mint,
                )
            }

            Spacer(Modifier.height(8.dp))
            SectionLabel("Password strength", Sky)
            LabTextField(password, { password = it }, "Type a password to estimate", keyboardType = androidx.compose.ui.text.input.KeyboardType.Password)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Pill(entropy.label, when {
                    entropy.bits < 40 -> Rose
                    entropy.bits < 60 -> Amber
                    else -> Mint
                })
                Pill("${entropy.bits.roundToInt()} bits", Sky)
            }
            Text(entropy.note, style = MaterialTheme.typography.bodySmall, color = TextMuted)
        }
    }
}

@Composable
fun PortsScreen(onBack: () -> Unit) {
    var query by rememberSaveable { mutableStateOf("") }
    val entries = remember(query) {
        val needle = query.trim().lowercase()
        if (needle.isEmpty()) Ports.common
        else Ports.common.filter {
            it.port.toString().contains(needle) ||
                it.service.contains(needle) ||
                it.note.lowercase().contains(needle)
        }
    }

    LabScaffold("Port reference", "A table, not a scanner", onBack) { padding ->
        ScreenColumn(padding) {
            Text(
                "This app never scans anything. These are the ports you will meet when reading " +
                    "someone else's report or building your own lab.",
                style = MaterialTheme.typography.bodySmall,
                color = TextMuted,
            )
            LabTextField(query, { query = it }, "Filter by port or service", keyboardType = androidx.compose.ui.text.input.KeyboardType.Text)
            if (entries.isEmpty()) {
                NoticeBox("No match", "Nothing in the table matches that filter.")
            }
            entries.forEach { entry ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(
                        entry.port.toString(),
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontFamily = Mono,
                            fontWeight = FontWeight.Bold,
                        ),
                        color = Mint,
                        modifier = Modifier.width(52.dp),
                    )
                    Column(Modifier.weight(1f)) {
                        Text(entry.service, style = MaterialTheme.typography.bodyMedium, color = TextHigh)
                        Text(entry.note, style = MaterialTheme.typography.bodySmall, color = TextMuted)
                    }
                    Pill(entry.proto, TextMuted)
                }
                HorizontalDivider(color = Line.copy(alpha = 0.5f))
            }
        }
    }
}

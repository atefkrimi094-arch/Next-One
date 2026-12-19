package dev.blackleg.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.automirrored.outlined.Chat
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import dev.blackleg.app.data.AI_SYSTEM_PROMPT
import dev.blackleg.app.data.AiClient
import dev.blackleg.app.data.AiSettings
import dev.blackleg.app.data.AiTurn
import dev.blackleg.app.data.Knowledge
import dev.blackleg.app.data.Prefs
import dev.blackleg.app.data.friendlyMessage
import dev.blackleg.app.ui.ActionButton
import dev.blackleg.app.ui.LabScaffold
import dev.blackleg.app.ui.LabTextField
import dev.blackleg.app.ui.NoticeBox
import dev.blackleg.app.ui.Pill
import dev.blackleg.app.ui.SectionLabel
import dev.blackleg.app.ui.theme.Amber
import dev.blackleg.app.ui.theme.Ink
import dev.blackleg.app.ui.theme.InkHigh
import dev.blackleg.app.ui.theme.InkRaised
import dev.blackleg.app.ui.theme.Line
import dev.blackleg.app.ui.theme.Mint
import dev.blackleg.app.ui.theme.Rose
import dev.blackleg.app.ui.theme.Sky
import dev.blackleg.app.ui.theme.TextHigh
import dev.blackleg.app.ui.theme.TextMuted
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

private val suggestions = listOf(
    "What does the TLS certificate of example.com tell me?",
    "Audit the security headers of example.com",
    "Explain how SPF and DMARC protect a domain",
    "What should I check first when auditing a host?",
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AiScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    var settings by remember { mutableStateOf(Prefs.aiSettings(context)) }
    var editing by rememberSaveable { mutableStateOf(!settings.ready) }
    val turns = remember { mutableStateListOf<AiTurn>() }
    var input by rememberSaveable { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    fun send(text: String) {
        val question = text.trim()
        if (question.isEmpty() || busy) return
        input = ""
        turns += AiTurn.User(question)
        busy = true
        scope.launch {
            try {
                val history = turns.mapNotNull { turn ->
                    when (turn) {
                        is AiTurn.User -> "user" to turn.text
                        is AiTurn.Reply -> "assistant" to turn.text
                        else -> null
                    }
                }
                val reference = runCatching { Knowledge.load(context) }.getOrNull()
                val reply = AiClient(settings).ask(
                    history,
                    system = reference?.let { Knowledge.grounded(context) } ?: AI_SYSTEM_PROMPT,
                ) { label ->
                    val hint = reference?.forTool(label)?.summary.orEmpty()
                    scope.launch { turns += AiTurn.Step(label, hint) }
                }
                turns += AiTurn.Reply(reply)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                turns += AiTurn.Problem(friendlyMessage(e))
            } finally {
                busy = false
            }
        }
    }

    LabScaffold(
        title = "Assistant",
        subtitle = if (editing) "endpoint settings" else "${settings.model} at ${hostOf(settings.baseUrl)}",
        onBack = onBack,
        actions = {
            IconButton(onClick = { editing = !editing }) {
                Icon(
                    if (editing) Icons.AutoMirrored.Outlined.Chat else Icons.Outlined.Tune,
                    contentDescription = if (editing) "Back to the conversation" else "Endpoint settings",
                    tint = TextHigh,
                )
            }
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).imePadding()) {
            if (editing) {
                SettingsPanel(
                    current = settings,
                    onSave = { saved ->
                        Prefs.saveAiSettings(context, saved)
                        settings = saved
                        editing = false
                    },
                    onClear = {
                        Prefs.clearAiSettings(context)
                        settings = Prefs.aiSettings(context)
                    },
                )
            } else {
                ChatPanel(
                    turns = turns,
                    busy = busy,
                    input = input,
                    onInput = { input = it },
                    onSend = { send(input) },
                    onPick = { send(it) },
                )
            }
        }
    }
}

@Composable
private fun ColumnScope.ChatPanel(
    turns: List<AiTurn>,
    busy: Boolean,
    input: String,
    onInput: (String) -> Unit,
    onSend: () -> Unit,
    onPick: (String) -> Unit,
) {
    if (turns.isEmpty()) {
        IntroPanel(onPick)
    } else {
        LazyColumn(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            itemsIndexed(turns) { _, turn -> TurnBubble(turn) }
        }
    }

    if (busy) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CircularProgressIndicator(Modifier.size(14.dp), strokeWidth = 2.dp, color = Mint)
            Spacer(Modifier.width(8.dp))
            Text("working", style = MaterialTheme.typography.labelSmall, color = TextMuted)
        }
    }

    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.Bottom,
    ) {
        OutlinedTextField(
            value = input,
            onValueChange = onInput,
            modifier = Modifier.weight(1f),
            placeholder = {
                Text("Ask about a host, or how something works", style = MaterialTheme.typography.bodyMedium, color = TextMuted)
            },
            maxLines = 4,
            shape = RoundedCornerShape(12.dp),
            textStyle = MaterialTheme.typography.bodyMedium,
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = Mint,
                unfocusedBorderColor = Line,
                cursorColor = Mint,
                focusedContainerColor = InkRaised,
                unfocusedContainerColor = InkRaised,
            ),
        )
        Spacer(Modifier.width(8.dp))
        FilledIconButton(
            onClick = onSend,
            enabled = !busy && input.isNotBlank(),
            colors = IconButtonDefaults.filledIconButtonColors(
                containerColor = Mint,
                contentColor = Ink,
                disabledContainerColor = InkHigh,
                disabledContentColor = TextMuted,
            ),
        ) {
            Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Send")
        }
    }
}

@Composable
private fun ColumnScope.IntroPanel(onPick: (String) -> Unit) {
    Column(
        modifier = Modifier
            .weight(1f)
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        NoticeBox(
            title = "What this is",
            body = "A conversation with the model you configure. It can call six read-only lookups " +
                "inside this app: DNS, HTTP headers, TLS, certificate logs, email security and IP " +
                "details. It cannot scan ports, run commands or change anything.",
            accent = Mint,
        )
        SectionLabel("Try one of these", Sky)
        suggestions.forEach { prompt ->
            OutlinedButton(
                onClick = { onPick(prompt) },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
            ) {
                Text(prompt, style = MaterialTheme.typography.bodyMedium, color = TextHigh)
            }
        }
        NoticeBox(
            title = "The model is a guest",
            body = "It sees only what you type and what the six lookups return. The key you enter is " +
                "stored in this app's private storage and sent only to the endpoint you name.",
            accent = Sky,
        )
    }
}

@Composable
private fun TurnBubble(turn: AiTurn) {
    when (turn) {
        is AiTurn.User -> Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            Surface(
                color = InkHigh,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth(0.92f),
            ) {
                Text(
                    turn.text,
                    modifier = Modifier.padding(12.dp),
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextHigh,
                )
            }
        }

        is AiTurn.Reply -> Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            SectionLabel("Assistant", Mint)
            SelectionContainer {
                Text(
                    turn.text,
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextHigh,
                )
            }
        }

        is AiTurn.Step -> Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.Search, contentDescription = null, tint = Sky, modifier = Modifier.size(14.dp))
                Spacer(Modifier.width(6.dp))
                Pill(turn.label, Sky)
            }
            if (turn.hint.isNotEmpty()) {
                Text(turn.hint, style = MaterialTheme.typography.bodySmall, color = TextMuted)
            }
        }

        is AiTurn.Problem -> NoticeBox(
            title = "The model did not answer",
            body = turn.text,
            accent = Rose,
        )
    }
}

@Composable
private fun SettingsPanel(
    current: AiSettings,
    onSave: (AiSettings) -> Unit,
    onClear: () -> Unit,
) {
    var baseUrl by rememberSaveable { mutableStateOf(current.baseUrl) }
    var model by rememberSaveable { mutableStateOf(current.model) }
    var key by rememberSaveable { mutableStateOf(current.apiKey) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        SectionLabel("Model endpoint")
        Text(
            "Any OpenAI-compatible endpoint works: Ollama, LM Studio, llama.cpp, vLLM or a hosted " +
                "provider. On a phone, use the address your computer has on the same Wi-Fi.",
            style = MaterialTheme.typography.bodySmall,
            color = TextMuted,
        )
        LabTextField(
            value = baseUrl,
            onValueChange = { baseUrl = it },
            placeholder = "http://192.168.1.20:11434/v1",
            keyboardType = KeyboardType.Uri,
        )
        LabTextField(
            value = model,
            onValueChange = { model = it },
            placeholder = "llama3.1",
            keyboardType = KeyboardType.Text,
        )
        LabTextField(
            value = key,
            onValueChange = { key = it },
            placeholder = "API key, only if the endpoint asks for one",
            keyboardType = KeyboardType.Password,
        )
        ActionButton(
            label = "Save and chat",
            onClick = {
                onSave(
                    AiSettings(
                        baseUrl = baseUrl.trim(),
                        model = model.trim().ifBlank { AiSettings.DEFAULT_MODEL },
                        apiKey = key.trim(),
                    ),
                )
            },
            enabled = baseUrl.isNotBlank(),
        )
        OutlinedButton(
            onClick = onClear,
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(12.dp),
        ) {
            Text("Forget this endpoint", style = MaterialTheme.typography.labelLarge, color = TextMuted)
        }

        NoticeBox(
            title = "How the assistant works",
            body = "The app sends your question and the conversation to the endpoint above, together " +
                "with a list of six lookups it may request. When the model asks for one, this app runs " +
                "it and sends the result back. Every lookup is read-only and limited to the host you " +
                "named. Nothing is scanned, and no command is ever executed.",
            accent = Mint,
        )
        NoticeBox(
            title = "About the key",
            body = "It is kept in this app's private storage on this device and sent only to the " +
                "endpoint you name. Prefer a key with a small budget, and clear it here when you are " +
                "done with a shared phone.",
            accent = Amber,
        )
        NoticeBox(
            title = "Plain HTTP",
            body = "This build permits plain HTTP so a model on your own network can be reached " +
                "without a certificate. Every lookup the app performs on its own still uses HTTPS.",
            accent = TextMuted,
        )
        Spacer(Modifier.width(1.dp))
    }
}

private fun hostOf(baseUrl: String): String = baseUrl
    .substringAfter("://", baseUrl)
    .substringBefore("/")
    .ifBlank { "not configured" }

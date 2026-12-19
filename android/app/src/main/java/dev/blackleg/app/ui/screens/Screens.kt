package dev.blackleg.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Assignment
import androidx.compose.material.icons.outlined.AlternateEmail
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.BugReport
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Dns
import androidx.compose.material.icons.outlined.Extension
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Http
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.outlined.Password
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.Router
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.Tag
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import dev.blackleg.app.ui.ActionButton
import dev.blackleg.app.ui.LabTextField
import dev.blackleg.app.ui.ListRow
import dev.blackleg.app.ui.ModuleCard
import dev.blackleg.app.ui.NoticeBox
import dev.blackleg.app.ui.Pill
import dev.blackleg.app.ui.SectionLabel
import dev.blackleg.app.ui.theme.Amber
import dev.blackleg.app.ui.theme.Ink
import dev.blackleg.app.ui.theme.Mint
import dev.blackleg.app.ui.theme.Rose
import dev.blackleg.app.ui.theme.Sky
import dev.blackleg.app.ui.theme.TextHigh
import dev.blackleg.app.ui.theme.TextMuted

data class Module(
    val route: String,
    val title: String,
    val subtitle: String,
    val icon: ImageVector,
    val accent: Color,
)

private val reconModules = listOf(
    Module("dns", "DNS lookup", "A, MX, TXT and more", Icons.Outlined.Dns, Mint),
    Module("rdap", "Registration", "RDAP domain and IP data", Icons.AutoMirrored.Outlined.Assignment, Sky),
    Module("ct", "Certificate logs", "Names from crt.sh", Icons.Outlined.VerifiedUser, Mint),
    Module("headers", "HTTP headers", "Security header audit", Icons.Outlined.Http, Amber),
    Module("tls", "TLS certificate", "Issuer, SANs, validity", Icons.Outlined.Security, Sky),
    Module("ip", "IP and network", "Address and ownership", Icons.Outlined.Public, Mint),
)

private val probeModules = listOf(
    Module("methods", "HTTP methods", "OPTIONS, HEAD, TRACE", Icons.Outlined.Bolt, Amber),
    Module("files", "Published files", "robots, sitemap, security.txt", Icons.Outlined.Description, Mint),
    Module("tech", "Technology", "Fingerprint the stack", Icons.Outlined.Extension, Sky),
    Module("email", "Email security", "SPF, DMARC, DKIM", Icons.Outlined.AlternateEmail, Mint),
    Module("archive", "Archive history", "Wayback snapshots", Icons.Outlined.History, Sky),
    Module("cve", "Vulnerability lookup", "Search the NVD", Icons.Outlined.BugReport, Amber),
)

private val toolkitModules = listOf(
    Module("hash", "Hash and encode", "Digests, Base64, hex", Icons.Outlined.Tag, Sky),
    Module("jwt", "JWT inspector", "Decode header and claims", Icons.Outlined.Key, Amber),
    Module("passphrase", "Passphrases", "Generate and score", Icons.Outlined.Password, Mint),
    Module("ports", "Port reference", "Common services", Icons.Outlined.Router, Sky),
)

@Composable
fun ConsentScreen(onAccept: () -> Unit) {
    var checked by rememberSaveable { mutableStateOf(false) }

    Surface(color = Ink, modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            Spacer(Modifier.height(24.dp))
            Text(
                "BlackLeg",
                style = MaterialTheme.typography.displaySmall,
                color = Mint,
            )
            Text(
                "A field guide to passive reconnaissance, built for people who are learning.",
                style = MaterialTheme.typography.bodyLarge,
                color = TextHigh,
            )

            NoticeBox(
                title = "Authorised use only",
                body = "This app reads public data. It does not scan, brute force, or exploit anything. " +
                    "Use it on domains and addresses you own, or that you have written permission to " +
                    "investigate.",
                accent = Amber,
            )

            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                listOf(
                    "I will not use it against systems I do not control.",
                    "I will follow the law where I live and where the target lives.",
                    "I will report anything I find responsibly, not publicly first.",
                ).forEach { line ->
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("•", color = Mint, style = MaterialTheme.typography.bodyLarge)
                        Text(line, style = MaterialTheme.typography.bodyMedium, color = TextHigh)
                    }
                }
            }

            NoticeBox(
                title = "Disclaimer",
                body = "For education only. The creator of this app is not responsible for anything " +
                    "you do with it, or for any consequence of using it.",
                accent = Rose,
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Checkbox(
                    checked = checked,
                    onCheckedChange = { checked = it },
                    colors = CheckboxDefaults.colors(checkedColor = Mint, uncheckedColor = TextMuted),
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    "I understand and accept these terms.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextHigh,
                )
            }

            ActionButton(
                label = "Start learning",
                onClick = onAccept,
                enabled = checked,
            )
            Text(
                "You can read this notice again from the About screen.",
                style = MaterialTheme.typography.bodySmall,
                color = TextMuted,
            )
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
fun HomeScreen(onOpen: (String) -> Unit) {
    var query by rememberSaveable { mutableStateOf("") }

    fun matches(module: Module): Boolean {
        val needle = query.trim().lowercase()
        if (needle.isEmpty()) return true
        return module.title.lowercase().contains(needle) || module.subtitle.lowercase().contains(needle)
    }

    val recon = reconModules.filter(::matches)
    val probes = probeModules.filter(::matches)
    val toolkit = toolkitModules.filter(::matches)

    LazyVerticalGrid(
        columns = GridCells.Fixed(2),
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(18.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("BlackLeg", style = MaterialTheme.typography.displaySmall, color = Mint)
                    Spacer(Modifier.width(10.dp))
                    Pill("EDU", Sky)
                }
                Text(
                    "Learn reconnaissance by reading the same public data a defender sees.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextMuted,
                )
                NoticeBox(
                    title = "Read-only by design",
                    body = "No port scanning, no brute forcing, no exploitation. Lookups read public " +
                        "records, and the probes send only safe HTTP methods.",
                    accent = Mint,
                )
            }
        }

        if (query.isBlank() || "assistant ai model chat".contains(query.trim().lowercase())) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                ListRow(
                    title = "Assistant",
                    subtitle = "Ask a model; it can call six read-only lookups",
                    icon = Icons.Outlined.AutoAwesome,
                    accent = Sky,
                    onClick = { onOpen("ai") },
                )
            }
        }

        item(span = { GridItemSpan(maxLineSpan) }) {
            LabTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = "Find a tool",
                keyboardType = KeyboardType.Text,
                imeAction = ImeAction.Done,
            )
        }

        if (recon.isNotEmpty()) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                SectionLabel("Passive recon", Mint, Modifier.padding(top = 6.dp))
            }
            items(recon, key = { it.route }) { module ->
                ModuleCard(
                    title = module.title,
                    subtitle = module.subtitle,
                    icon = module.icon,
                    accent = module.accent,
                    onClick = { onOpen(module.route) },
                )
            }
        }

        if (probes.isNotEmpty()) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                SectionLabel("Read-only probes", Amber, Modifier.padding(top = 6.dp))
            }
            items(probes, key = { it.route }) { module ->
                ModuleCard(
                    title = module.title,
                    subtitle = module.subtitle,
                    icon = module.icon,
                    accent = module.accent,
                    onClick = { onOpen(module.route) },
                )
            }
        }

        if (toolkit.isNotEmpty()) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                SectionLabel("Toolkit", Sky, Modifier.padding(top = 6.dp))
            }
            items(toolkit, key = { it.route }) { module ->
                ModuleCard(
                    title = module.title,
                    subtitle = module.subtitle,
                    icon = module.icon,
                    accent = module.accent,
                    onClick = { onOpen(module.route) },
                )
            }
        }

        if (query.isBlank()) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                SectionLabel("Learn", Amber, Modifier.padding(top = 6.dp))
            }
            item(span = { GridItemSpan(maxLineSpan) }) {
                ListRow(
                    title = "Field notes",
                    subtitle = "Ten short lessons on scope, DNS, certificates and the law",
                    icon = Icons.AutoMirrored.Outlined.MenuBook,
                    accent = Amber,
                    onClick = { onOpen("learn") },
                )
            }
            item(span = { GridItemSpan(maxLineSpan) }) {
                ListRow(
                    title = "About this app",
                    subtitle = "Data sources, licence and the rules of the road",
                    icon = Icons.Outlined.Info,
                    accent = TextMuted,
                    onClick = { onOpen("about") },
                )
            }
        } else if (recon.isEmpty() && probes.isEmpty() && toolkit.isEmpty()) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                NoticeBox("No match", "Nothing matches \"$query\". Try a shorter word.")
            }
        }

        item(span = { GridItemSpan(maxLineSpan) }) {
            Text(
                "Built for learning. Stay inside your scope.",
                style = MaterialTheme.typography.labelSmall,
                color = TextMuted,
                modifier = Modifier.padding(top = 10.dp, bottom = 12.dp),
            )
        }
    }
}

package dev.blackleg.app.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import dev.blackleg.app.data.Prefs
import dev.blackleg.app.ui.screens.AboutScreen
import dev.blackleg.app.ui.screens.AiScreen
import dev.blackleg.app.ui.screens.ArchiveScreen
import dev.blackleg.app.ui.screens.ConsentScreen
import dev.blackleg.app.ui.screens.CtScreen
import dev.blackleg.app.ui.screens.CveScreen
import dev.blackleg.app.ui.screens.DnsScreen
import dev.blackleg.app.ui.screens.EmailScreen
import dev.blackleg.app.ui.screens.FilesScreen
import dev.blackleg.app.ui.screens.HashScreen
import dev.blackleg.app.ui.screens.HeadersScreen
import dev.blackleg.app.ui.screens.HomeScreen
import dev.blackleg.app.ui.screens.IpScreen
import dev.blackleg.app.ui.screens.JwtScreen
import dev.blackleg.app.ui.screens.KnowledgeScreen
import dev.blackleg.app.ui.screens.KnowledgeTopicScreen
import dev.blackleg.app.ui.screens.LearnScreen
import dev.blackleg.app.ui.screens.LessonScreen
import dev.blackleg.app.ui.screens.MethodsScreen
import dev.blackleg.app.ui.screens.PassphraseScreen
import dev.blackleg.app.ui.screens.PortsScreen
import dev.blackleg.app.ui.screens.RdapScreen
import dev.blackleg.app.ui.screens.TechScreen
import dev.blackleg.app.ui.screens.TlsScreen

object Routes {
    const val HOME = "home"
    const val AI = "ai"
    const val DNS = "dns"
    const val RDAP = "rdap"
    const val CT = "ct"
    const val HEADERS = "headers"
    const val TLS = "tls"
    const val IP = "ip"
    const val METHODS = "methods"
    const val FILES = "files"
    const val TECH = "tech"
    const val EMAIL = "email"
    const val ARCHIVE = "archive"
    const val CVE = "cve"
    const val HASH = "hash"
    const val JWT = "jwt"
    const val PASSPHRASE = "passphrase"
    const val PORTS = "ports"
    const val LEARN = "learn"
    const val ABOUT = "about"
    const val LESSON = "lesson/{id}"
    const val KNOWLEDGE = "knowledge"
    const val KNOWLEDGE_TOPIC = "knowledge/{id}"

    fun lesson(id: String): String = "lesson/$id"

    fun knowledgeTopic(id: String): String = "knowledge/$id"
}

@Composable
fun BlackLegApp() {
    val context = LocalContext.current
    var accepted by remember { mutableStateOf(Prefs.consentAccepted(context)) }

    if (!accepted) {
        ConsentScreen(
            onAccept = {
                Prefs.acceptConsent(context)
                accepted = true
            },
        )
        return
    }

    val nav = rememberNavController()
    val back: () -> Unit = { nav.popBackStack() }

    NavHost(navController = nav, startDestination = Routes.HOME) {
        composable(Routes.HOME) { HomeScreen(onOpen = { route -> nav.navigate(route) }) }
        composable(Routes.AI) { AiScreen(back) }
        composable(Routes.DNS) { DnsScreen(back) }
        composable(Routes.RDAP) { RdapScreen(back) }
        composable(Routes.CT) { CtScreen(back) }
        composable(Routes.HEADERS) { HeadersScreen(back) }
        composable(Routes.TLS) { TlsScreen(back) }
        composable(Routes.IP) { IpScreen(back) }
        composable(Routes.METHODS) { MethodsScreen(back) }
        composable(Routes.FILES) { FilesScreen(back) }
        composable(Routes.TECH) { TechScreen(back) }
        composable(Routes.EMAIL) { EmailScreen(back) }
        composable(Routes.ARCHIVE) { ArchiveScreen(back) }
        composable(Routes.CVE) { CveScreen(back) }
        composable(Routes.HASH) { HashScreen(back) }
        composable(Routes.JWT) { JwtScreen(back) }
        composable(Routes.PASSPHRASE) { PassphraseScreen(back) }
        composable(Routes.PORTS) { PortsScreen(back) }
        composable(Routes.LEARN) {
            LearnScreen(
                onBack = back,
                onOpenLesson = { id -> nav.navigate(Routes.lesson(id)) },
                onOpenReference = { nav.navigate(Routes.KNOWLEDGE) },
            )
        }
        composable(Routes.KNOWLEDGE) {
            KnowledgeScreen(onBack = back, onOpenTopic = { id -> nav.navigate(Routes.knowledgeTopic(id)) })
        }
        composable(
            route = Routes.KNOWLEDGE_TOPIC,
            arguments = listOf(navArgument("id") { type = NavType.StringType }),
        ) { entry ->
            KnowledgeTopicScreen(entry.arguments?.getString("id").orEmpty(), back)
        }
        composable(
            route = Routes.LESSON,
            arguments = listOf(navArgument("id") { type = NavType.StringType }),
        ) { entry ->
            LessonScreen(entry.arguments?.getString("id").orEmpty(), back)
        }
        composable(Routes.ABOUT) {
            AboutScreen(
                onBack = back,
                onResetConsent = {
                    Prefs.resetConsent(context)
                    accepted = false
                },
            )
        }
    }
}

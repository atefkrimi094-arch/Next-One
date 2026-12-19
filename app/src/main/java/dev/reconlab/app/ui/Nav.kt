package dev.reconlab.app.ui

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
import dev.reconlab.app.data.Prefs
import dev.reconlab.app.ui.screens.AboutScreen
import dev.reconlab.app.ui.screens.ConsentScreen
import dev.reconlab.app.ui.screens.CtScreen
import dev.reconlab.app.ui.screens.DnsScreen
import dev.reconlab.app.ui.screens.HashScreen
import dev.reconlab.app.ui.screens.HeadersScreen
import dev.reconlab.app.ui.screens.HomeScreen
import dev.reconlab.app.ui.screens.IpScreen
import dev.reconlab.app.ui.screens.JwtScreen
import dev.reconlab.app.ui.screens.LearnScreen
import dev.reconlab.app.ui.screens.LessonScreen
import dev.reconlab.app.ui.screens.PassphraseScreen
import dev.reconlab.app.ui.screens.PortsScreen
import dev.reconlab.app.ui.screens.RdapScreen
import dev.reconlab.app.ui.screens.TlsScreen

object Routes {
    const val HOME = "home"
    const val DNS = "dns"
    const val RDAP = "rdap"
    const val CT = "ct"
    const val HEADERS = "headers"
    const val TLS = "tls"
    const val IP = "ip"
    const val HASH = "hash"
    const val JWT = "jwt"
    const val PASSPHRASE = "passphrase"
    const val PORTS = "ports"
    const val LEARN = "learn"
    const val ABOUT = "about"
    const val LESSON = "lesson/{id}"

    fun lesson(id: String): String = "lesson/$id"
}

@Composable
fun ReconLabApp() {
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
        composable(Routes.DNS) { DnsScreen(back) }
        composable(Routes.RDAP) { RdapScreen(back) }
        composable(Routes.CT) { CtScreen(back) }
        composable(Routes.HEADERS) { HeadersScreen(back) }
        composable(Routes.TLS) { TlsScreen(back) }
        composable(Routes.IP) { IpScreen(back) }
        composable(Routes.HASH) { HashScreen(back) }
        composable(Routes.JWT) { JwtScreen(back) }
        composable(Routes.PASSPHRASE) { PassphraseScreen(back) }
        composable(Routes.PORTS) { PortsScreen(back) }
        composable(Routes.LEARN) {
            LearnScreen(onBack = back, onOpenLesson = { id -> nav.navigate(Routes.lesson(id)) })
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

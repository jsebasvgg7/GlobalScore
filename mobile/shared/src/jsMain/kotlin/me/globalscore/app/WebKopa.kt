package me.globalscore.app

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.jan.supabase.SupabaseClient
import kotlinx.browser.document
import kotlinx.browser.window
import me.globalscore.game.career.BrowserCareerWorkspace
import me.globalscore.game.career.CareerCloudRepository
import me.globalscore.game.presentation.CareerCloudController
import me.globalscore.game.presentation.MatchController
import me.globalscore.game.ui.KopaApp
import org.w3c.dom.events.Event

@Composable
internal fun WebKopa(database: SupabaseClient, owner: String, host: KopaHostActions) {
    val controller: MatchController = viewModel(key = "kopa-match-$owner") { MatchController() }
    val cloud: CareerCloudController = viewModel(key = "kopa-cloud-$owner") { CareerCloudController() }
    val workspace = remember { BrowserCareerWorkspace() }
    LaunchedEffect(database, owner) {
        if (!cloud.isConfigured) cloud.initialize(CareerCloudRepository(database, owner), workspace, controller)
    }
    LaunchedEffect(cloud.initialized, controller.ready, controller.page) {
        cloud.synchronizeHosted()
    }
    DisposableEffect(controller, cloud) {
        fun updateVisibility() {
            val visible = document.asDynamic().hidden != true
            controller.setForeground(visible)
            cloud.setHostedActive(visible)
        }
        val visibility: (Event) -> Unit = { updateVisibility() }
        val online: (Event) -> Unit = { if (document.asDynamic().hidden != true) cloud.setHostedActive(true) }
        document.addEventListener("visibilitychange", visibility)
        window.addEventListener("online", online)
        updateVisibility()
        onDispose {
            document.removeEventListener("visibilitychange", visibility)
            window.removeEventListener("online", online)
            cloud.setHostedActive(false)
            controller.setForeground(false)
        }
    }
    KopaApp(null, controller, cloud, host.exit, host.navigation, host.header, host.avatar,
        hostDarkTheme = host.darkTheme, hostStatusBar = host.statusBar)
}

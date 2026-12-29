package me.globalscore.app

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.jan.supabase.SupabaseClient
import java.io.File
import me.globalscore.game.career.AndroidCareerWorkspace
import me.globalscore.game.career.CareerCloudRepository
import me.globalscore.game.presentation.CareerCloudController
import me.globalscore.game.presentation.MatchController
import me.globalscore.game.ui.KopaApp

@Composable
internal fun GlobalScoreKopa(database: SupabaseClient, owner: String, host: KopaHostActions) {
    val controller: MatchController = viewModel(key = "kopa-match-$owner")
    val cloud: CareerCloudController = viewModel(key = "kopa-cloud-$owner")
    val filesDir = LocalContext.current.filesDir
    val workspace = remember(filesDir) { AndroidCareerWorkspace(File(filesDir, "game-careers")) }
    LaunchedEffect(database, owner) {
        if (!cloud.isConfigured) cloud.initialize(CareerCloudRepository(database, owner), workspace, controller)
    }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(cloud.initialized, controller.ready, controller.page) {
        cloud.synchronizeHosted()
    }
    DisposableEffect(lifecycle, controller, cloud) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> {
                    controller.setForeground(true)
                    cloud.setHostedActive(true)
                }
                Lifecycle.Event.ON_STOP -> {
                    cloud.setHostedActive(false)
                    controller.setForeground(false)
                }
                else -> Unit
            }
        }
        lifecycle.addObserver(observer)
        onDispose {
            lifecycle.removeObserver(observer)
            cloud.setHostedActive(false)
            controller.setForeground(false)
        }
    }
    KopaApp(environment = null, controller = controller, cloud = cloud, onExitHost = host.exit, hostNavigation = host.navigation,
        hostHeader = host.header, hostAvatar = host.avatar, hostDarkTheme = host.darkTheme, hostStatusBar = host.statusBar)
}

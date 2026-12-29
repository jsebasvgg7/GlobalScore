package me.globalscore.game.sandbox

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import me.globalscore.game.GameApp
import me.globalscore.game.GameEnvironment
import androidx.lifecycle.ViewModelProvider
import me.globalscore.game.presentation.MatchController
import me.globalscore.game.career.AndroidCareerWorkspace
import me.globalscore.game.presentation.CareerCloudController
import java.io.File

class GameSandboxActivity : ComponentActivity() {
    private val controller by lazy { ViewModelProvider(this)[MatchController::class.java] }
    private val cloud by lazy { ViewModelProvider(this)[CareerCloudController::class.java] }
    private val environment by lazy {
        GameEnvironment(BuildConfig.SUPABASE_URL, BuildConfig.SUPABASE_PUBLIC_KEY)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (!cloud.isConfigured) {
            cloud.initialize(environment.careerCloud(), AndroidCareerWorkspace(File(filesDir, "game-careers")), controller)
        }
        setContent { GameApp(environment, controller, cloud) }
    }

    override fun onStart() {
        super.onStart()
        controller.setForeground(true)
    }

    override fun onStop() {
        controller.setForeground(false)
        super.onStop()
    }
}

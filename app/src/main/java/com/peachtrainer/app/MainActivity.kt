package com.peachtrainer.app

import android.content.Intent
import android.os.Bundle
import android.provider.Settings as AndroidSettings
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.core.net.toUri
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.peachtrainer.app.ui.PeachTheme
import com.peachtrainer.app.ui.PeachTrainer
import com.peachtrainer.app.ui.TrainerViewModel
import com.peachtrainer.app.update.Release

class MainActivity : ComponentActivity() {
    private val model: TrainerViewModel by viewModels {
        viewModelFactory {
            initializer {
                val app = application as PeachApp
                TrainerViewModel(app.repository, app.player, app.updater, app::installLessons)
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val clear = android.graphics.Color.TRANSPARENT
        enableEdgeToEdge(SystemBarStyle.light(clear, clear), SystemBarStyle.light(clear, clear))
        setContent {
            PeachTheme { PeachTrainer(model, onInstall = ::install) }
        }
    }

    override fun onStart() {
        super.onStart()
        model.checkForUpdateDaily()
    }

    override fun onStop() {
        super.onStop()
        model.stopSound()
    }

    /** Android asks once for permission to install from this app; after that, the update starts directly. */
    private fun install(release: Release) {
        if (packageManager.canRequestPackageInstalls()) {
            model.install(release)
        } else {
            startActivity(Intent(AndroidSettings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, "package:$packageName".toUri()))
        }
    }
}

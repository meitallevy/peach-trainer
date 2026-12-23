package com.peachtrainer.app

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings as AndroidSettings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.core.net.toUri
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.peachtrainer.app.ui.DeviceActions
import com.peachtrainer.app.ui.PeachTheme
import com.peachtrainer.app.ui.PeachTrainer
import com.peachtrainer.app.ui.TrainerViewModel
import com.peachtrainer.app.update.Release
import java.io.IOException
import java.time.LocalDate
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private val app get() = application as PeachApp
    private val model: TrainerViewModel by viewModels {
        viewModelFactory {
            initializer { TrainerViewModel(app.repository, app.player, app.updater, app::installLessons) }
        }
    }

    private val exportFile = registerForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri ->
        if (uri != null) backup(uri, "Backup saved") { app.exportTo(it) }
    }
    private val importFile = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) backup(uri, "Backup restored") { app.importFrom(it) }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val clear = android.graphics.Color.TRANSPARENT
        enableEdgeToEdge(SystemBarStyle.light(clear, clear), SystemBarStyle.light(clear, clear))
        val actions = DeviceActions(
            install = ::install,
            exportBackup = { exportFile.launch("peach-trainer-${LocalDate.now()}.db") },
            importBackup = { importFile.launch(arrayOf("*/*")) },
        )
        setContent {
            PeachTheme { PeachTrainer(model, actions) }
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

    private fun backup(uri: Uri, done: String, action: suspend (Uri) -> Unit) {
        lifecycleScope.launch {
            val message = try {
                action(uri)
                done
            } catch (e: IOException) {
                e.message ?: "The backup didn’t work."
            }
            Toast.makeText(this@MainActivity, message, Toast.LENGTH_LONG).show()
        }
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

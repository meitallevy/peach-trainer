package com.peachtrainer.app.update

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.os.Build
import androidx.core.content.IntentCompat
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import kotlin.coroutines.coroutineContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerializationException

sealed interface UpdateState {
    data object Idle : UpdateState
    data object Checking : UpdateState
    data object UpToDate : UpdateState
    /** GitHub shows no release: none is published yet, or the repository is still private. */
    data object NothingPublished : UpdateState
    data class Available(val release: Release) : UpdateState
    data class Downloading(val release: Release, val percent: Int) : UpdateState
    data class Installing(val release: Release) : UpdateState
    /** [release] is set when trying again should continue with the same version. */
    data class Failed(val message: String, val release: Release? = null) : UpdateState
}

/** Finds, downloads, verifies and installs new versions published on GitHub. */
class Updater(
    private val context: Context,
    private val repo: String,
    private val installed: Version,
) {
    val state: StateFlow<UpdateState> get() = _state

    /** True when GitHub answered. Being offline is normal, so a [quiet] check hides that failure. */
    suspend fun check(quiet: Boolean): Boolean {
        val busy = _state.value
        if (busy is UpdateState.Checking || busy is UpdateState.Downloading || busy is UpdateState.Installing) return false
        _state.value = UpdateState.Checking
        return try {
            val release = withContext(Dispatchers.IO) { latestRelease() }
            _state.value = when {
                release == null -> UpdateState.NothingPublished
                release.version > installed -> UpdateState.Available(release)
                else -> UpdateState.UpToDate
            }
            true
        } catch (e: IOException) {
            _state.value = if (quiet) UpdateState.Idle else UpdateState.Failed("Couldn’t reach GitHub. Check your internet connection and try again.")
            false
        } catch (e: SerializationException) {
            _state.value = if (quiet) UpdateState.Idle else UpdateState.Failed("GitHub sent an answer the app couldn’t read.")
            false
        } catch (e: CancellationException) {
            _state.value = UpdateState.Idle
            throw e
        }
    }

    suspend fun downloadAndInstall(release: Release) {
        _state.value = UpdateState.Downloading(release, 0)
        try {
            val apk = withContext(Dispatchers.IO) { download(release) }
            _state.value = UpdateState.Installing(release)
            withContext(Dispatchers.IO) { install(apk) }
        } catch (e: IOException) {
            _state.value = UpdateState.Failed(e.message ?: "The download stopped. Try again.", release)
        } catch (e: CancellationException) {
            _state.value = UpdateState.Available(release)
            throw e
        }
    }

    private fun latestRelease(): Release? {
        val connection = open("https://api.github.com/repos/$repo/releases/latest")
        connection.setRequestProperty("Accept", "application/vnd.github+json")
        try {
            if (connection.responseCode == HttpURLConnection.HTTP_NOT_FOUND) return null
            if (connection.responseCode != HttpURLConnection.HTTP_OK) throw IOException("HTTP ${connection.responseCode}")
            return parseRelease(connection.inputStream.bufferedReader().use { it.readText() })
        } finally {
            connection.disconnect()
        }
    }

    private suspend fun download(release: Release): File {
        val folder = File(context.cacheDir, "updates").apply {
            deleteRecursively()
            mkdirs()
        }
        val file = File(folder, "peach-trainer-${release.version}.apk")
        val digest = MessageDigest.getInstance("SHA-256")
        val connection = open(release.apkUrl)
        try {
            if (connection.responseCode != HttpURLConnection.HTTP_OK) {
                throw IOException("GitHub couldn’t send the new version. Try again later.")
            }
            connection.inputStream.use { input ->
                file.outputStream().use { output ->
                    val buffer = ByteArray(64 * 1024)
                    var received = 0L
                    while (true) {
                        coroutineContext.ensureActive()
                        val count = input.read(buffer)
                        if (count < 0) break
                        output.write(buffer, 0, count)
                        digest.update(buffer, 0, count)
                        received += count
                        val percent = (received * 100 / release.size.coerceAtLeast(1)).toInt().coerceAtMost(100)
                        _state.value = UpdateState.Downloading(release, percent)
                    }
                }
            }
        } finally {
            connection.disconnect()
        }
        val actual = digest.digest().joinToString("") { "%02x".format(it) }
        if (actual != release.sha256) {
            file.delete()
            throw IOException("The downloaded file is damaged, so it wasn’t installed. Try again.")
        }
        return file
    }

    private fun install(apk: File) {
        val installer = context.packageManager.packageInstaller
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
            setAppPackageName(context.packageName)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
            }
        }
        val id = installer.createSession(params)
        installer.openSession(id).use { session ->
            apk.inputStream().use { input ->
                session.openWrite("app.apk", 0, apk.length()).use { output ->
                    input.copyTo(output)
                    session.fsync(output)
                }
            }
            val result = Intent(context, InstallResultReceiver::class.java)
            // Android fills in the result, so this intent has to be mutable.
            val mutable = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) PendingIntent.FLAG_MUTABLE else 0
            val pending = PendingIntent.getBroadcast(context, id, result, PendingIntent.FLAG_UPDATE_CURRENT or mutable)
            session.commit(pending.intentSender)
        }
    }

    private fun open(url: String): HttpURLConnection = (URL(url).openConnection() as HttpURLConnection).apply {
        connectTimeout = 15_000
        readTimeout = 30_000
        setRequestProperty("User-Agent", "PeachTrainer")
    }

    companion object {
        // Shared with InstallResultReceiver, which Android creates by itself.
        private val _state = MutableStateFlow<UpdateState>(UpdateState.Idle)

        internal fun onInstallResult(status: Int, message: String?) {
            val release = (_state.value as? UpdateState.Installing)?.release
            _state.value = when (status) {
                PackageInstaller.STATUS_SUCCESS -> UpdateState.UpToDate
                PackageInstaller.STATUS_FAILURE_ABORTED ->
                    release?.let { UpdateState.Available(it) } ?: UpdateState.Idle
                PackageInstaller.STATUS_FAILURE_CONFLICT, PackageInstaller.STATUS_FAILURE_INCOMPATIBLE ->
                    UpdateState.Failed("Android refused this version: it doesn’t match the installed app.", release)
                PackageInstaller.STATUS_FAILURE_STORAGE ->
                    UpdateState.Failed("There isn’t enough free space on the phone.", release)
                else -> UpdateState.Failed("Android couldn’t install the update. ${message.orEmpty()}".trim(), release)
            }
        }
    }
}

class InstallResultReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)
        if (status == PackageInstaller.STATUS_PENDING_USER_ACTION) {
            val confirm = IntentCompat.getParcelableExtra(intent, Intent.EXTRA_INTENT, Intent::class.java) ?: return
            context.startActivity(confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } else {
            Updater.onInstallResult(status, intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE))
        }
    }
}

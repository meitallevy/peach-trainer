package com.peachtrainer.app.feedback

import android.content.SharedPreferences
import androidx.core.content.edit
import java.io.File
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json

/** Why feedback is still on the phone. */
enum class Obstacle { NOT_CONNECTED, OFFLINE, KEY_REFUSED, GITHUB_TROUBLE }

data class Delivery(val sent: Map<String, Issue>, val obstacle: Obstacle?)

/** Keeps feedback on the phone until GitHub has it. The key stays out of the database, and so out of backups. */
class Outbox(
    private val folder: File,
    private val preferences: SharedPreferences,
    private val connect: (key: String) -> GitHub = { GitHub(it) },
) {
    private val sending = Mutex()
    private val _waiting = MutableStateFlow(reports().size)
    val waiting: StateFlow<Int> = _waiting
    private val _connected = MutableStateFlow(key != null)
    val connected: StateFlow<Boolean> = _connected

    private val key: String? get() = preferences.getString(KEY, null)

    /** Returns what is wrong with the key, or null after saving a good one. */
    suspend fun useKey(key: String): Obstacle? = withContext(Dispatchers.IO) {
        if (!key.matches(Regex("\\w+"))) return@withContext Obstacle.KEY_REFUSED
        try {
            connect(key).check()
            preferences.edit { putString(KEY, key) }
            _connected.value = true
            null
        } catch (e: IOException) {
            e.obstacle()
        }
    }

    fun forgetKey() {
        preferences.edit { remove(KEY) }
        _connected.value = false
    }

    suspend fun add(report: Report, jpeg: ByteArray?) = withContext(Dispatchers.IO) {
        folder.mkdirs()
        if (jpeg != null) picture(report).writeBytes(jpeg)
        save(report)
        _waiting.value = reports().size
    }

    /** Sends everything that waits, oldest first, and stops at the first obstacle. */
    suspend fun sendAll(): Delivery = withContext(Dispatchers.IO) {
        sending.withLock {
            val sent = mutableMapOf<String, Issue>()
            val reports = reports()
            if (reports.isEmpty()) return@withLock Delivery(sent, null)
            val github = connect(key ?: return@withLock Delivery(sent, Obstacle.NOT_CONNECTED))
            try {
                for (report in reports) {
                    sent[report.id] = send(report, github)
                    file(report).delete()
                    picture(report).delete()
                }
                Delivery(sent, null)
            } catch (e: IOException) {
                Delivery(sent, e.obstacle())
            } finally {
                _waiting.value = reports().size
            }
        }
    }

    private fun send(report: Report, github: GitHub): Issue {
        if (report.tried) github.findIssue(report)?.let { return it }
        save(report.copy(tried = true))
        if (report.hasPicture) github.uploadPicture(report, picture(report).readBytes())
        return github.openIssue(report)
    }

    private fun IOException.obstacle(): Obstacle = when {
        this !is GitHubException -> Obstacle.OFFLINE
        // GitHub says "not found" for a private repository that the key isn't for.
        code == 401 || code == 403 || code == 404 -> Obstacle.KEY_REFUSED
        else -> Obstacle.GITHUB_TROUBLE
    }

    private fun save(report: Report) {
        val half = File(folder, "${report.id}.tmp")
        half.writeText(Json.encodeToString(Report.serializer(), report))
        if (!half.renameTo(file(report))) throw IOException("The feedback couldn’t be saved.")
    }

    private fun reports(): List<Report> = folder.listFiles { file -> file.extension == "json" }.orEmpty()
        .sortedBy { it.name }
        .map { Json.decodeFromString(Report.serializer(), it.readText()) }

    private fun file(report: Report) = File(folder, "${report.id}.json")

    private fun picture(report: Report) = File(folder, "${report.id}.jpg")

    private companion object {
        const val KEY = "github_key"
    }
}

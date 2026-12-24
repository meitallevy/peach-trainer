package com.peachtrainer.app.feedback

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
enum class Obstacle { NO_KEY, OFFLINE, KEY_REFUSED, GITHUB_TROUBLE }

data class Delivery(val sent: Map<String, Issue>, val obstacle: Obstacle?)

/** Keeps feedback on the phone until GitHub has it. Without [github] it only collects. */
class Outbox(private val folder: File, private val github: GitHub?) {
    private val sending = Mutex()
    private val _waiting = MutableStateFlow(reports().size)
    val waiting: StateFlow<Int> = _waiting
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
            if (github == null) return@withLock Delivery(sent, Obstacle.NO_KEY)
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
}

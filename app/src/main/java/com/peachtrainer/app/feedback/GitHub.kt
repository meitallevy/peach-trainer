package com.peachtrainer.app.feedback

import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.util.Base64
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray

data class Issue(val number: Int, val url: String)

/** GitHub answered, but not with a yes. */
class GitHubException(val code: Int, message: String) : IOException(message)

/** The only part of the app that uses the internet. Every call blocks. */
class GitHub(private val key: String, private val server: String = "https://api.github.com") {
    /** Fails if the key can't see the repository's issues. */
    fun check() {
        call("GET", "issues?per_page=1") { it.jsonArray }
    }

    fun uploadPicture(report: Report, jpeg: ByteArray) {
        val body = buildJsonObject {
            put("message", "Screenshot for feedback ${report.id}")
            put("content", Base64.getEncoder().encodeToString(jpeg))
            put("branch", PICTURE_BRANCH)
        }
        try {
            call("PUT", "contents/${report.picturePath}", body) {}
        } catch (e: GitHubException) {
            // An earlier try already uploaded it.
            if (!(e.code == 422 && "sha" in e.message.orEmpty())) throw e
        }
    }

    fun openIssue(report: Report): Issue = call(
        "POST",
        "issues",
        buildJsonObject {
            put("title", report.title)
            put("body", report.issueBody(REPOSITORY))
            putJsonArray("labels") { add(LABEL) }
        },
    ) { it.jsonObject.toIssue() }

    /** The issue of a report whose earlier try may have worked. */
    fun findIssue(report: Report): Issue? = call("GET", "issues?state=all&labels=$LABEL&per_page=100") { issues ->
        issues.jsonArray
            .map { it.jsonObject }
            .firstOrNull { report.id in it["body"]?.jsonPrimitive?.contentOrNull.orEmpty() }
            ?.toIssue()
    }

    private fun JsonObject.toIssue() = Issue(getValue("number").jsonPrimitive.int, getValue("html_url").jsonPrimitive.content)

    private fun <T> call(method: String, path: String, body: JsonObject? = null, read: (JsonElement) -> T): T {
        val connection = URL("$server/repos/$REPOSITORY/$path").openConnection() as HttpURLConnection
        try {
            connection.requestMethod = method
            connection.connectTimeout = TIMEOUT_MS
            connection.readTimeout = TIMEOUT_MS
            connection.setRequestProperty("Authorization", "Bearer $key")
            connection.setRequestProperty("Accept", "application/vnd.github+json")
            connection.setRequestProperty("X-GitHub-Api-Version", "2022-11-28")
            connection.setRequestProperty("User-Agent", "peach-trainer")
            if (body != null) {
                connection.doOutput = true
                connection.setRequestProperty("Content-Type", "application/json")
                connection.outputStream.use { it.write(body.toString().toByteArray()) }
            }
            val code = connection.responseCode
            val stream = if (code < 400) connection.inputStream else connection.errorStream
            val text = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
            if (code >= 400) throw GitHubException(code, text.take(300))
            return read(Json.parseToJsonElement(text))
        } catch (e: IllegalArgumentException) {
            // Some networks answer with a page of their own.
            throw IOException("That wasn’t GitHub’s answer.", e)
        } finally {
            connection.disconnect()
        }
    }

    companion object {
        const val REPOSITORY = "meitallevy/peach-trainer"
        const val PICTURE_BRANCH = "feedback-screenshots"
        const val LABEL = "feedback"
        private const val TIMEOUT_MS = 30_000

        /** GitHub's page for a new key, with everything filled in but the repository, which has to be picked by hand. */
        const val NEW_KEY_PAGE = "https://github.com/settings/personal-access-tokens/new" +
            "?name=Peach+Trainer+feedback&target_name=meitallevy&expires_in=366&contents=write&issues=write"
    }
}

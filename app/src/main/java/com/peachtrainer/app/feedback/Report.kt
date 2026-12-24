package com.peachtrainer.app.feedback

import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import kotlin.random.Random
import kotlinx.serialization.Serializable

/** One piece of feedback, as it waits on the phone and as it reads on GitHub. */
@Serializable
data class Report(
    val id: String,
    val title: String,
    val details: String,
    /** Where in the app it was written. */
    val place: String,
    val app: String,
    val phone: String,
    val hasPicture: Boolean,
    /** Set before the first try, because a lost answer doesn't mean that GitHub didn't get it. */
    val tried: Boolean = false,
) {
    val picturePath: String get() = "feedback/$id.jpg"

    fun issueBody(repository: String): String = buildString {
        if (details.isNotBlank()) appendLine(details.trim()).appendLine()
        if (hasPicture) {
            val address = "https://github.com/$repository/blob/${GitHub.PICTURE_BRANCH}/$picturePath"
            appendLine("![Screenshot]($address?raw=true)").appendLine()
            appendLine("[Open the screenshot]($address)").appendLine()
        }
        appendLine("- **Where:** $place")
        appendLine("- **App:** $app")
        appendLine("- **Phone:** $phone")
        append("- **Feedback id:** $id")
    }

    companion object {
        /** Starts with the time, so that feedback sorts and sends in the order it was written. */
        fun newId(now: LocalDateTime = LocalDateTime.now()): String =
            now.format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss")) + "-%04x".format(Random.nextInt(0x10000))
    }
}

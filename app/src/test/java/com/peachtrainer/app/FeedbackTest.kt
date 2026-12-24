package com.peachtrainer.app

import android.app.Application
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.os.Looper
import android.view.Window
import androidx.activity.ComponentActivity
import androidx.compose.material3.Text
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeRight
import androidx.core.graphics.createBitmap
import androidx.test.core.app.ApplicationProvider
import com.peachtrainer.app.feedback.GitHub
import com.peachtrainer.app.feedback.Issue
import com.peachtrainer.app.feedback.Mark
import com.peachtrainer.app.feedback.Obstacle
import com.peachtrainer.app.feedback.Outbox
import com.peachtrainer.app.feedback.Report
import com.peachtrainer.app.feedback.withLines
import com.peachtrainer.app.ui.ConfirmDialog
import com.peachtrainer.app.ui.FeedbackEverywhere
import com.peachtrainer.app.ui.FeedbackStep
import com.peachtrainer.app.ui.FeedbackViewModel
import com.peachtrainer.app.ui.PeachTheme
import java.io.File
import java.net.ServerSocket
import java.net.SocketException
import kotlin.concurrent.thread
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w393dp-h820dp-420dpi", application = Application::class)
class FeedbackTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @get:Rule
    val folder = TemporaryFolder()

    /** What GitHub was asked, and what it answers. */
    private val asked = mutableListOf<String>()
    private var answer: (request: String) -> Pair<Int, String> = { request ->
        when {
            request.startsWith("GET") -> 200 to "[]"
            request.startsWith("PUT") -> 201 to "{}"
            else -> 201 to """{"number": 7, "html_url": "https://github.com/issue/7"}"""
        }
    }
    private val server = ServerSocket(0)

    init {
        thread(isDaemon = true) {
            try {
                while (true) server.accept().use { socket ->
                    val input = socket.getInputStream().buffered()
                    val head = StringBuilder()
                    while (!head.endsWith("\r\n\r\n")) head.append(input.read().toChar())
                    val length = Regex("content-length: (\\d+)", RegexOption.IGNORE_CASE).find(head)?.groupValues?.get(1)?.toInt() ?: 0
                    val request = head.lines().first() + "\n" + String(input.readNBytes(length))
                    asked += request
                    val (code, text) = answer(request)
                    socket.getOutputStream().write("HTTP/1.1 $code X\r\nContent-Length: ${text.toByteArray().size}\r\nConnection: close\r\n\r\n$text".toByteArray())
                }
            } catch (_: SocketException) {
                // The test is over.
            }
        }
    }

    @After
    fun stop() = server.close()

    private val preferences = ApplicationProvider.getApplicationContext<Application>().getSharedPreferences("test", Context.MODE_PRIVATE)

    private fun outbox() = Outbox(File(folder.root, "feedback"), preferences) { GitHub(it, "http://localhost:${server.localPort}") }

    private fun report(id: String = "20261224-185000-abcd", hasPicture: Boolean = true) =
        Report(id, "Wrong chord", "It says major", "Settings", "Peach Trainer 1", "Phone", hasPicture)

    @Test
    fun feedbackWaitsForTheKeyAndThenBecomesAnIssue() = runBlocking {
        val outbox = outbox()
        outbox.add(report(), byteArrayOf(1, 2, 3))
        assertEquals(Obstacle.NOT_CONNECTED, outbox.sendAll().obstacle)
        assertTrue(asked.isEmpty())

        assertNull(outbox.useKey("github_pat_1"))
        val later = outbox()
        assertEquals(1, later.waiting.value)
        asked.clear()
        assertEquals(mapOf(report().id to Issue(7, "https://github.com/issue/7")), later.sendAll().sent)
        assertEquals(0, later.waiting.value)
        assertEquals(2, asked.size)
        assertTrue(asked[0].startsWith("PUT /repos/meitallevy/peach-trainer/contents/feedback/${report().id}.jpg"))
        assertTrue(""""content":"AQID","branch":"feedback-screenshots"""" in asked[0])
        assertTrue(""""title":"Wrong chord"""" in asked[1] && """"labels":["feedback"]""" in asked[1])
        assertTrue("blob/feedback-screenshots/feedback/${report().id}.jpg?raw=true" in asked[1])
        assertEquals(0, File(folder.root, "feedback").listFiles()!!.size)
    }

    @Test
    fun aLostAnswerDoesNotMakeASecondIssue() = runBlocking {
        val outbox = outbox()
        outbox.useKey("key")
        outbox.add(report(), byteArrayOf(1))
        val works = answer
        answer = { if (it.startsWith("POST")) 502 to "" else works(it) }
        assertEquals(Obstacle.GITHUB_TROUBLE, outbox.sendAll().obstacle)
        assertEquals(1, outbox.waiting.value)

        answer = { if (it.startsWith("GET")) 200 to """[{"number": 8, "html_url": "u", "body": null}, {"number": 7, "html_url": "u", "body": "id ${report().id}"}]""" else works(it) }
        asked.clear()
        assertEquals(7, outbox.sendAll().sent.getValue(report().id).number)
        assertFalse(asked.any { it.startsWith("POST") })
        assertEquals(0, outbox.waiting.value)
    }

    @Test
    fun aPictureThatIsAlreadyThereIsFine() = runBlocking {
        val outbox = outbox()
        outbox.useKey("key")
        outbox.add(report(), byteArrayOf(1))
        val works = answer
        answer = { if (it.startsWith("PUT")) 422 to """{"message": "Invalid request.\n\n\"sha\" wasn't supplied."}""" else works(it) }
        assertNull(outbox.sendAll().obstacle)
    }

    @Test
    fun badKeysAreNotKept() = runBlocking {
        val outbox = outbox()
        assertEquals(Obstacle.KEY_REFUSED, outbox.useKey("two words"))
        answer = { 404 to "" }
        assertEquals(Obstacle.KEY_REFUSED, outbox.useKey("key"))
        answer = { 200 to "<html>" }
        assertEquals(Obstacle.OFFLINE, outbox.useKey("key"))
        assertFalse(outbox.connected.value)
    }

    @Test
    fun linesAreDrawnOnThePicture() {
        val white = createBitmap(1000, 2000).apply { eraseColor(Color.WHITE) }
        val jpeg = white.withLines(listOf(listOf(Mark(0f, 0.5f), Mark(1f, 0.5f)), listOf(Mark(0.5f, 0.1f))))
        val drawn = BitmapFactory.decodeByteArray(jpeg, 0, jpeg.size)
        assertEquals(1000, drawn.width)
        assertTrue(Color.green(drawn.getPixel(500, 1000)) < 160)
        assertTrue(Color.green(drawn.getPixel(500, 600)) > 230)
    }

    private fun show(model: FeedbackViewModel, over: MutableList<Window?> = mutableListOf(), withDialog: Boolean = false) = compose.setContent {
        PeachTheme {
            FeedbackEverywhere(model, { over += it; createBitmap(300, 600, Bitmap.Config.ARGB_8888) }, { "Settings" }) {
                Text("The screen")
                if (withDialog) ConfirmDialog("Sure?", "Really", "Yes", "No", {}, {})
            }
        }
    }

    @Test
    fun fromTheButtonToTheIssue() {
        val outbox = outbox()
        runBlocking { outbox.useKey("key") }
        asked.clear()
        val model = FeedbackViewModel(outbox)
        show(model)
        compose.onNodeWithContentDescription("Send feedback").performClick()
        compose.onNodeWithText("Draw on what’s wrong").assertIsDisplayed()
        compose.onNodeWithContentDescription("Screenshot").performTouchInput { swipeRight() }
        compose.onNodeWithContentDescription("Screenshot").performTouchInput { click() }
        compose.runOnIdle {
            assertEquals(2, model.state.value!!.lines.size)
            assertTrue(model.state.value!!.lines[0].let { it.first().x < 0.1f && it.last().x > 0.9f })
        }
        compose.onNodeWithText("Undo").performClick()
        compose.runOnIdle { assertEquals(1, model.state.value!!.lines.size) }
        compose.onNodeWithText("Next").performClick()
        compose.onNodeWithText("Title").performTextInput("Too quiet")
        compose.onNodeWithText("Send").performClick()
        compose.waitUntil(5_000) {
            shadowOf(Looper.getMainLooper()).idle()
            model.state.value!!.step == FeedbackStep.DONE
        }
        compose.onNodeWithText("Sent").assertIsDisplayed()
        compose.onNodeWithText("Back to the app").performClick()
        compose.runOnIdle { assertNull(model.state.value) }
        assertTrue(asked.last().startsWith("POST") && "**Where:** Settings" in asked.last())
    }

    @Test
    fun aDialogCanBeReportedToo() {
        val model = FeedbackViewModel(outbox())
        val over = mutableListOf<Window?>()
        show(model, over, withDialog = true)
        compose.onAllNodesWithContentDescription("Send feedback").onLast().performClick()
        compose.waitUntil(5_000) { model.state.value != null }
        assertNotNull(over.single())
        compose.onNodeWithText("Draw on what’s wrong").assertIsDisplayed()
    }
}

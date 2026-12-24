package com.peachtrainer.app.ui

import android.graphics.Bitmap
import android.os.Build
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.peachtrainer.app.BuildConfig
import com.peachtrainer.app.feedback.Issue
import com.peachtrainer.app.feedback.Line
import com.peachtrainer.app.feedback.Obstacle
import com.peachtrainer.app.feedback.Outbox
import com.peachtrainer.app.feedback.Report
import com.peachtrainer.app.feedback.withLines
import com.peachtrainer.app.training.Question
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class FeedbackStep { DRAW, WRITE, DONE, CONNECT }

data class FeedbackState(
    val step: FeedbackStep,
    val place: String = "",
    val picture: Bitmap? = null,
    val lines: List<Line> = emptyList(),
    val title: String = "",
    val details: String = "",
    val withPicture: Boolean = true,
    val busy: Boolean = false,
    /** After sending. Without an issue the feedback waits on the phone. */
    val issue: Issue? = null,
    val obstacle: Obstacle? = null,
    /** The phone has no room for the feedback. */
    val notSaved: Boolean = false,
)

class FeedbackViewModel(private val outbox: Outbox) : ViewModel() {
    private val _state = MutableStateFlow<FeedbackState?>(null)
    /** Null while the feedback window is closed. */
    val state: StateFlow<FeedbackState?> = _state
    val waiting: StateFlow<Int> = outbox.waiting
    val connected: StateFlow<Boolean> = outbox.connected

    fun open(picture: Bitmap?, place: String) {
        _state.value = FeedbackState(if (picture == null) FeedbackStep.WRITE else FeedbackStep.DRAW, place, picture)
    }

    fun openConnection() {
        _state.value = FeedbackState(FeedbackStep.CONNECT)
    }

    fun change(edit: (FeedbackState) -> FeedbackState) = _state.update { it?.let(edit) }

    /** For when the work is over. The window may have been closed and opened again in the meantime. */
    private fun changeBusy(edit: (FeedbackState) -> FeedbackState) = change { if (it.busy) edit(it).copy(busy = false) else it }

    fun close() {
        _state.value = null
    }

    fun back() {
        val now = _state.value ?: return
        if (now.busy) return
        if (now.step == FeedbackStep.WRITE && now.picture != null) change { it.copy(step = FeedbackStep.DRAW) } else close()
    }

    fun send() {
        val draft = _state.value ?: return
        if (draft.busy || draft.title.isBlank()) return
        change { it.copy(busy = true, notSaved = false) }
        viewModelScope.launch {
            val picture = draft.picture.takeIf { draft.withPicture }
            val report = Report(
                id = Report.newId(),
                title = draft.title.trim(),
                details = draft.details,
                place = draft.place,
                app = "Peach Trainer ${BuildConfig.VERSION_NAME}",
                phone = "${Build.MANUFACTURER} ${Build.MODEL}, Android ${Build.VERSION.RELEASE}",
                hasPicture = picture != null,
            )
            try {
                outbox.add(report, picture?.let { withContext(Dispatchers.Default) { it.withLines(draft.lines) } })
            } catch (e: IOException) {
                changeBusy { it.copy(notSaved = true) }
                return@launch
            }
            val delivery = outbox.sendAll()
            changeBusy { it.copy(step = FeedbackStep.DONE, issue = delivery.sent[report.id], obstacle = delivery.obstacle) }
        }
    }

    fun connect(key: String) {
        if (_state.value?.busy != false) return
        change { it.copy(busy = true, obstacle = null) }
        viewModelScope.launch {
            val obstacle = outbox.useKey(key.trim())
            changeBusy { it.copy(obstacle = obstacle) }
            if (obstacle == null) sendWaiting()
        }
    }

    fun disconnect() = outbox.forgetKey()

    /** Tries again quietly. Whatever can't go now keeps waiting. */
    fun sendWaiting() {
        if (connected.value && waiting.value > 0) viewModelScope.launch { outbox.sendAll() }
    }
}

/** Tells whoever fixes it exactly where the feedback was written. */
fun placeOf(screen: Screen, model: TrainerViewModel): String = when (screen) {
    Screen.Welcome -> "Welcome"
    Screen.Path -> "Path of ${model.skill.value.label}"
    Screen.Custom -> "Custom drill (${model.customDrill.value?.skill?.label})"
    Screen.Statistics -> "Statistics"
    Screen.SettingsScreen -> "Settings"
    is Screen.LessonIntro -> "Lesson `${screen.lesson.id}`"
    is Screen.LessonEditor -> "Lesson editor, `${screen.lesson.id}`"
    is Screen.DrillRun -> with(screen.state) {
        val asked = when (val question = question) {
            is Question.Choice -> "`${question.sounding}` sounding"
            is Question.YesNo -> "`${question.sounding}` sounding, asked if it is `${question.asked}`"
        }
        val given = answer?.let { if (it.correct) ", answered right" else ", answered wrong" + it.given?.let { item -> " with `$item`" }.orEmpty() }
        "Drill in ${question.skill.label}, lesson `${question.lesson.id}`, question $number of $total, $asked${given.orEmpty()}, ${timbre.label}, `${question.prompt}`"
    }
    is Screen.Results -> "Results, ${screen.result.correct} of ${screen.result.total} right"
    is Screen.Placed -> "Placement result"
}

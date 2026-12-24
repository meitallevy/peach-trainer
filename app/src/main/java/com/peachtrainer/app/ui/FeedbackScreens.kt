package com.peachtrainer.app.ui

import android.graphics.Bitmap
import android.view.Window
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.peachtrainer.app.R
import com.peachtrainer.app.feedback.GitHub
import com.peachtrainer.app.feedback.Line
import com.peachtrainer.app.feedback.Mark
import com.peachtrainer.app.feedback.Obstacle
import com.peachtrainer.app.feedback.PEN_COLOR
import com.peachtrainer.app.feedback.PEN_WIDTH
import kotlinx.coroutines.launch

/** Lets dialogs offer feedback too, because they cover the tab. */
private class FeedbackOffer(val hidden: Boolean, val start: (over: Window?) -> Unit)

private val LocalFeedback = staticCompositionLocalOf<FeedbackOffer?> { null }

/** Puts a feedback tab at the edge of every screen, and the feedback window over it. */
@Composable
fun FeedbackEverywhere(
    model: FeedbackViewModel,
    takeScreenshot: suspend (Window?) -> Bitmap?,
    place: () -> String,
    content: @Composable () -> Unit,
) {
    val state by model.state.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    var taking by remember { mutableStateOf(false) }
    val start = { over: Window? ->
        if (!taking) {
            taking = true
            scope.launch {
                // The picture is of what is on the glass, so wait until the button is gone from there.
                repeat(3) { withFrameNanos {} }
                val where = place()
                val picture = takeScreenshot(over)
                taking = false
                model.open(picture, where)
            }
        }
    }
    Box(Modifier.fillMaxSize()) {
        CompositionLocalProvider(LocalFeedback provides FeedbackOffer(taking, start), content = content)
        FeedbackTab(Modifier.alpha(if (taking) 0f else 1f)) { start(null) }
    }
    state?.let { FeedbackWindow(it, model) }
}

/** Can be dragged up and down when it is in the way. */
@Composable
private fun FeedbackTab(modifier: Modifier, onClick: () -> Unit) {
    var height by rememberSaveable { mutableFloatStateOf(0.43f) }
    BoxWithConstraints(Modifier.fillMaxSize().safeDrawingPadding()) {
        val room = constraints.maxHeight.toFloat()
        val shape = RoundedCornerShape(topStart = 14.dp, bottomStart = 14.dp)
        Box(
            modifier
                .align(Alignment.TopEnd)
                .offset(y = maxHeight * height)
                .size(30.dp, 52.dp)
                .clip(shape)
                .background(Peach.Ink.copy(alpha = 0.82f))
                .draggable(rememberDraggableState { height = (height + it / room).coerceIn(0.05f, 0.85f) }, Orientation.Vertical)
                .clickable(role = Role.Button, onClick = onClick),
            contentAlignment = Alignment.Center,
        ) {
            Icon(painterResource(R.drawable.ic_feedback), "Send feedback", Modifier.size(18.dp), tint = Color.White)
        }
    }
}

/** A yes or no question over the screen. */
@Composable
fun ConfirmDialog(title: String, text: String, yes: String, no: String, onYes: () -> Unit, onNo: () -> Unit) {
    AlertDialog(
        onDismissRequest = onNo,
        containerColor = Peach.Card,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(title, Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
                LocalFeedback.current?.let { feedback ->
                    val window = (LocalView.current.parent as? DialogWindowProvider)?.window
                    IconButton({ feedback.start(window) }, Modifier.alpha(if (feedback.hidden) 0f else 1f)) {
                        Icon(painterResource(R.drawable.ic_feedback), "Send feedback", Modifier.size(20.dp), tint = Peach.Quiet)
                    }
                }
            }
        },
        text = { Text(text, style = MaterialTheme.typography.bodyLarge) },
        confirmButton = { TextButton(onYes) { Text(yes, style = MaterialTheme.typography.labelLarge) } },
        dismissButton = { TextButton(onNo) { Text(no, style = MaterialTheme.typography.labelLarge, color = Peach.Quiet) } },
    )
}

@Composable
private fun FeedbackWindow(state: FeedbackState, model: FeedbackViewModel) {
    val connected by model.connected.collectAsStateWithLifecycle()
    Dialog(model::back, DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        val view = LocalView.current
        SideEffect {
            val window = (view.parent as? DialogWindowProvider)?.window ?: return@SideEffect
            WindowCompat.getInsetsController(window, view).run {
                isAppearanceLightStatusBars = true
                isAppearanceLightNavigationBars = true
            }
        }
        FeedbackPage(state, connected, model)
    }
}

@Composable
private fun FeedbackPage(state: FeedbackState, connected: Boolean, model: FeedbackViewModel) = when (state.step) {
    FeedbackStep.DRAW -> DrawPage(
        state,
        onClose = model::close,
        onLines = { lines -> model.change { it.copy(lines = lines) } },
        onNext = { model.change { it.copy(step = FeedbackStep.WRITE) } },
    )
    FeedbackStep.WRITE -> WritePage(state, model::close, model::back, model::change, model::send)
    FeedbackStep.DONE -> DonePage(state, model::close, model::openConnection)
    FeedbackStep.CONNECT -> ConnectPage(state, connected, model::close, model::connect, model::disconnect)
}

@Composable
private fun Page(title: String, onClose: () -> Unit, content: @Composable () -> Unit) {
    Column(Modifier.fillMaxSize().background(Peach.Background).safeDrawingPadding()) {
        Row(Modifier.padding(start = 8.dp, end = 20.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClose) { Icon(painterResource(R.drawable.ic_close), "Close", tint = Peach.Ink) }
            Text(title, style = MaterialTheme.typography.titleLarge, color = Peach.Ink)
        }
        content()
    }
}

@Composable
fun DrawPage(state: FeedbackState, onClose: () -> Unit, onLines: (List<Line>) -> Unit, onNext: () -> Unit) = Page("Draw on what’s wrong", onClose) {
    val picture = state.picture ?: return@Page
    Column(Modifier.padding(horizontal = 20.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
            Drawing(picture, state.lines, onLines)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            ChunkyButton("Undo", { onLines(state.lines.dropLast(1)) }, Modifier.weight(1f), quiet = true, enabled = state.lines.isNotEmpty())
            ChunkyButton("Next", onNext, Modifier.weight(1f))
        }
    }
}

/** The screenshot with the lines on it. Without [onLines] it can only be looked at. */
@Composable
private fun Drawing(picture: Bitmap, lines: List<Line>, onLines: ((List<Line>) -> Unit)? = null) {
    val current = remember { mutableStateListOf<Mark>() }
    val latest by rememberUpdatedState(lines)
    val image = remember(picture) { picture.asImageBitmap() }
    Box(
        Modifier
            .aspectRatio(picture.width.toFloat() / picture.height, matchHeightConstraintsFirst = true)
            .clip(RoundedCornerShape(12.dp))
            .semantics { contentDescription = "Screenshot" },
    ) {
        Image(image, contentDescription = null, Modifier.fillMaxSize())
        val drawing = if (onLines == null) Modifier else Modifier.pointerInput(Unit) {
            fun mark(at: Offset) = Mark((at.x / size.width).coerceIn(0f, 1f), (at.y / size.height).coerceIn(0f, 1f))
            awaitEachGesture {
                val down = awaitFirstDown()
                down.consume()
                current += mark(down.position)
                drag(down.id) {
                    it.consume()
                    current += mark(it.position)
                }
                onLines(latest + listOf(current.toList()))
                current.clear()
            }
        }
        Canvas(Modifier.fillMaxSize().clipToBounds().then(drawing)) {
            lines.forEach(::draw)
            draw(current)
        }
    }
}

private fun DrawScope.draw(line: Line) {
    fun place(mark: Mark) = Offset(mark.x * size.width, mark.y * size.height)
    val first = line.firstOrNull() ?: return
    for ((from, to) in line.zipWithNext().ifEmpty { listOf(first to first) }) {
        drawLine(Color(PEN_COLOR), place(from), place(to), size.width * PEN_WIDTH, StrokeCap.Round)
    }
}

@Composable
fun WritePage(
    state: FeedbackState,
    onClose: () -> Unit,
    onDraw: () -> Unit,
    onChange: ((FeedbackState) -> FeedbackState) -> Unit,
    onSend: () -> Unit,
) = Page("Feedback", onClose) {
    Column(Modifier.fillMaxSize()) {
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            val sentences = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences)
            OutlinedTextField(
                state.title,
                { title -> onChange { it.copy(title = title.take(120)) } },
                Modifier.fillMaxWidth(),
                label = { Text("Title") },
                placeholder = { Text("What’s wrong, or what’s missing?") },
                singleLine = true,
                keyboardOptions = sentences,
                textStyle = MaterialTheme.typography.bodyLarge,
            )
            OutlinedTextField(
                state.details,
                { details -> onChange { it.copy(details = details.take(5000)) } },
                Modifier.fillMaxWidth(),
                label = { Text("Description") },
                minLines = 4,
                keyboardOptions = sentences,
                textStyle = MaterialTheme.typography.bodyLarge,
            )
            if (state.picture == null) {
                Text("The screenshot didn’t work this time. You can send without it.", style = MaterialTheme.typography.bodyMedium, color = Peach.Quiet)
            } else {
                val change = { on: Boolean -> onChange { it.copy(withPicture = on) } }
                Row(
                    Modifier.fillMaxWidth().toggleable(state.withPicture, role = Role.Switch, onValueChange = change).padding(vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Send the screenshot", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                    Switch(state.withPicture, onCheckedChange = null)
                }
                if (state.withPicture) {
                    Box(Modifier.height(260.dp).clickable(onClickLabel = "Draw on it", onClick = onDraw)) { Drawing(state.picture, state.lines) }
                }
            }
            if (state.notSaved) {
                Text("It couldn’t be saved. Is the phone’s storage full?", style = MaterialTheme.typography.bodyLarge, color = Peach.Bad)
            }
        }
        ChunkyButton(
            when {
                state.busy -> "Sending…"
                state.title.isBlank() -> "Give it a title"
                else -> "Send"
            },
            onSend,
            Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp),
            enabled = !state.busy && state.title.isNotBlank(),
        )
    }
}

@Composable
fun DonePage(state: FeedbackState, onClose: () -> Unit, onConnect: () -> Unit) = Page("Feedback", onClose) {
    val links = LocalUriHandler.current
    Column(Modifier.fillMaxSize().padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterVertically)) {
            val (title, text) = when {
                state.issue != null -> "Sent" to "It’s issue ${state.issue.number} on GitHub. A suggested fix will show up there for you to merge."
                state.obstacle == Obstacle.NOT_CONNECTED ->
                    "Saved on your phone" to "Connect the app to GitHub once, and this feedback goes out right away."
                state.obstacle == Obstacle.KEY_REFUSED ->
                    "Saved on your phone" to "GitHub doesn’t accept the app’s key any more. Connect again with a new one to send it."
                state.obstacle == Obstacle.OFFLINE ->
                    "Saved on your phone" to "GitHub can’t be reached now. The feedback goes out the next time you open the app with internet."
                else -> "Saved on your phone" to "GitHub has trouble right now. The feedback goes out the next time you open the app."
            }
            Text(title, style = MaterialTheme.typography.headlineMedium)
            Text(text, style = MaterialTheme.typography.bodyLarge)
        }
        if (state.issue != null) {
            ChunkyButton("Open it on GitHub", { links.openUri(state.issue.url) }, Modifier.fillMaxWidth(), quiet = true)
        }
        val needsKey = state.issue == null && (state.obstacle == Obstacle.NOT_CONNECTED || state.obstacle == Obstacle.KEY_REFUSED)
        if (needsKey) ChunkyButton("Connect to GitHub", onConnect, Modifier.fillMaxWidth())
        ChunkyButton(if (needsKey) "Later" else "Back to the app", onClose, Modifier.fillMaxWidth(), quiet = needsKey)
    }
}

@Composable
fun ConnectPage(state: FeedbackState, connected: Boolean, onClose: () -> Unit, onConnect: (String) -> Unit, onDisconnect: () -> Unit) =
    Page("Connect to GitHub", onClose) {
        val links = LocalUriHandler.current
        var key by remember { mutableStateOf("") }
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            if (connected) {
                PeachCard {
                    Text("Connected", style = MaterialTheme.typography.titleLarge, color = Peach.Good)
                    Text("Feedback goes straight to GitHub.", style = MaterialTheme.typography.bodyLarge)
                    Spacer(Modifier.height(12.dp))
                    ChunkyButton("Done", onClose, Modifier.fillMaxWidth())
                    TextButton(onDisconnect, Modifier.align(Alignment.CenterHorizontally)) {
                        Text("Disconnect", style = MaterialTheme.typography.labelLarge, color = Peach.Quiet)
                    }
                }
                return@Column
            }
            PeachCard {
                Text("1. Make a key", style = MaterialTheme.typography.titleLarge)
                Text(
                    "On the page that opens, under Repository access, choose “Only select repositories” and pick peach-trainer. " +
                        "Everything else is filled in. Then press Generate token and copy it.",
                    Modifier.padding(vertical = 8.dp),
                    style = MaterialTheme.typography.bodyLarge,
                )
                ChunkyButton("Open GitHub", { links.openUri(GitHub.NEW_KEY_PAGE) }, Modifier.fillMaxWidth(), quiet = true)
            }
            PeachCard {
                Text("2. Paste it here", style = MaterialTheme.typography.titleLarge)
                OutlinedTextField(
                    key,
                    { key = it.trim() },
                    Modifier.fillMaxWidth().padding(vertical = 8.dp),
                    label = { Text("Key") },
                    singleLine = true,
                    isError = state.obstacle != null,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    textStyle = MaterialTheme.typography.bodyLarge,
                )
                val problem = when (state.obstacle) {
                    null, Obstacle.NOT_CONNECTED -> null
                    Obstacle.OFFLINE -> "GitHub can’t be reached. Check the internet connection."
                    Obstacle.KEY_REFUSED -> "This key can’t open peach-trainer. Check that the repository is picked and the whole key is copied."
                    Obstacle.GITHUB_TROUBLE -> "GitHub has trouble right now. Try again in a few minutes."
                }
                if (problem != null) Text(problem, Modifier.padding(bottom = 8.dp), style = MaterialTheme.typography.bodyMedium, color = Peach.Bad)
                ChunkyButton(
                    if (state.busy) "Checking…" else "Connect",
                    { onConnect(key) },
                    Modifier.fillMaxWidth(),
                    enabled = key.isNotEmpty() && !state.busy,
                )
            }
            Text(
                "The key stays on this phone, isn’t part of backups, and only opens this one repository. GitHub ends it after a year.",
                style = MaterialTheme.typography.bodyMedium,
                color = Peach.Quiet,
            )
        }
    }

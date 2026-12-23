package com.peachtrainer.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.peachtrainer.app.R
import com.peachtrainer.app.data.PathStep
import com.peachtrainer.app.lessons.Lesson
import com.peachtrainer.app.update.UpdateState

@Composable
fun PathScreen(
    steps: List<PathStep>,
    update: UpdateState,
    onOpen: (Lesson) -> Unit,
    onSkipTo: (Lesson) -> Unit,
    onContinue: () -> Unit,
    onUpdate: () -> Unit,
) {
    var locked by remember { mutableStateOf<Lesson?>(null) }
    val list = rememberLazyListState()
    val current = steps.indexOfFirst { it.unlocked && !it.isDone }
    LaunchedEffect(steps.isNotEmpty()) { if (current > 2) list.scrollToItem(current - 1) }

    Box(Modifier.fillMaxSize()) {
        Column {
            if (update is UpdateState.Available) UpdateBanner(update, onUpdate)
            Lessons(steps, current, list) { if (it.unlocked) onOpen(it.lesson) else locked = it.lesson }
        }
        PlayButton(onContinue, Modifier.align(Alignment.BottomCenter).padding(bottom = 18.dp))
    }

    locked?.let { lesson ->
        AlertDialog(
            onDismissRequest = { locked = null },
            containerColor = Peach.Card,
            title = { Text("Skip ahead?", style = MaterialTheme.typography.titleLarge) },
            text = {
                Text(
                    "“${lesson.title}” is still locked. Get at least 8 of 10 questions right in a quick check to open it now.",
                    style = MaterialTheme.typography.bodyLarge,
                )
            },
            confirmButton = {
                TextButton({ locked = null; onSkipTo(lesson) }) {
                    Text("Take the check", style = MaterialTheme.typography.labelLarge)
                }
            },
            dismissButton = {
                TextButton({ locked = null }) { Text("Not now", style = MaterialTheme.typography.labelLarge, color = Peach.Quiet) }
            },
        )
    }
}

@Composable
private fun Lessons(steps: List<PathStep>, current: Int, state: LazyListState, onClick: (PathStep) -> Unit) {
    LazyColumn(
        state = state,
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 120.dp),
    ) {
        item {
            Column(Modifier.padding(bottom = 18.dp)) {
                Text("Notes", style = MaterialTheme.typography.headlineMedium)
                val done = steps.count { it.isDone }
                Text("$done of ${steps.size} lessons done", style = MaterialTheme.typography.bodyMedium, color = Peach.Quiet)
            }
        }
        itemsIndexed(steps, key = { _, step -> step.lesson.id }) { i, step ->
            PathRow(step, number = i + 1, isCurrent = i == current, isLast = i == steps.lastIndex, onClick = { onClick(step) })
        }
    }
}

@Composable
private fun UpdateBanner(update: UpdateState.Available, onClick: () -> Unit) {
    Row(
        Modifier
            .padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 4.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(Peach.Soft)
            .clickable(onClick = onClick)
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("Version ${update.release.version} is ready", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
        Text("See update", style = MaterialTheme.typography.labelLarge, color = Peach.OrangeDeep)
    }
}

@Composable
private fun PathRow(step: PathStep, number: Int, isCurrent: Boolean, isLast: Boolean, onClick: () -> Unit) {
    Row(Modifier.height(IntrinsicSize.Min)) {
        Column(Modifier.width(44.dp).fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally) {
            Spacer(Modifier.height(16.dp))
            val filled = step.isDone || isCurrent
            Box(
                Modifier.size(40.dp).background(if (filled) Peach.Orange else Peach.Line, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                when {
                    step.isDone -> Icon(painterResource(R.drawable.ic_check), "Done", tint = Color.White)
                    step.unlocked -> Text("$number", color = Color.White, style = MaterialTheme.typography.labelLarge)
                    else -> Icon(painterResource(R.drawable.ic_lock), "Locked", Modifier.size(20.dp), tint = Peach.Quiet)
                }
            }
            if (!isLast) {
                Box(Modifier.weight(1f).width(4.dp).background(if (step.isDone) Peach.Fruit else Peach.Line))
            }
        }
        Spacer(Modifier.width(12.dp))
        val shape = RoundedCornerShape(20.dp)
        Row(
            Modifier
                .weight(1f)
                .padding(bottom = 14.dp)
                .shadow(if (step.unlocked) 2.dp else 0.dp, shape, ambientColor = Peach.OrangeDeep, spotColor = Peach.OrangeDeep)
                .clip(shape)
                .background(if (step.unlocked) Peach.Card else Color(0xFFFBEDE4))
                .clickable(onClick = onClick)
                .padding(horizontal = 18.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    step.lesson.title,
                    style = MaterialTheme.typography.titleLarge,
                    color = if (step.unlocked) Peach.Ink else Peach.Quiet,
                )
                val detail = if (step.lesson.isCheckpoint && step.lesson.mood.isEmpty()) "Checkpoint" else step.lesson.mood
                Text(detail, style = MaterialTheme.typography.bodyMedium, color = Peach.Quiet)
            }
            if (step.stars > 0) Stars(step.stars, 20)
        }
    }
}

@Composable
fun Stars(count: Int, size: Int, modifier: Modifier = Modifier) {
    Row(
        modifier.semantics(mergeDescendants = true) { contentDescription = "$count of 3 stars" },
        horizontalArrangement = Arrangement.spacedBy((size / 10).dp),
    ) {
        repeat(3) { i ->
            Icon(painterResource(R.drawable.ic_star), null, Modifier.size(size.dp), tint = if (i < count) Peach.Star else Peach.Line)
        }
    }
}

@Composable
private fun PlayButton(onClick: () -> Unit, modifier: Modifier = Modifier) {
    Box(
        modifier
            .size(84.dp)
            .shadow(8.dp, CircleShape)
            .background(Peach.OrangeDeep, CircleShape)
            .padding(bottom = 6.dp)
            .clip(CircleShape)
            .background(Peach.Orange)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(painterResource(R.drawable.ic_play), "Continue training", Modifier.size(46.dp), tint = Color.White)
    }
}

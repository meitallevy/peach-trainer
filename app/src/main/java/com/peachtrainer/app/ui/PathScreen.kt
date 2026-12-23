package com.peachtrainer.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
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
import com.peachtrainer.app.music.NoteNames
import com.peachtrainer.app.music.Skill
import com.peachtrainer.app.update.UpdateState

@Composable
fun PathScreen(
    skills: List<Skill>,
    skill: Skill,
    steps: List<PathStep>,
    names: NoteNames,
    update: UpdateState,
    onSkill: (Skill) -> Unit,
    onOpen: (Lesson) -> Unit,
    onSkipTo: (Lesson) -> Unit,
    onSession: () -> Unit,
    onUpdate: () -> Unit,
) {
    var locked by remember { mutableStateOf<Lesson?>(null) }
    val list = rememberLazyListState()
    val current = steps.indexOfFirst { it.unlocked && !it.isDone }
    LaunchedEffect(skill, steps.isNotEmpty()) { list.scrollToItem(if (current > 2) current - 1 else 0) }

    Box(Modifier.fillMaxSize()) {
        Column {
            if (update is UpdateState.Available) UpdateBanner(update, onUpdate)
            if (skills.size > 1) SkillTabs(skills, skill, onSkill)
            Lessons(skill, steps, names, current, list) { if (it.unlocked) onOpen(it.lesson) else locked = it.lesson }
        }
        PlayButton(onSession, Modifier.align(Alignment.BottomCenter).padding(bottom = 18.dp))
    }

    locked?.let { lesson ->
        AlertDialog(
            onDismissRequest = { locked = null },
            containerColor = Peach.Card,
            title = { Text("Skip ahead?", style = MaterialTheme.typography.titleLarge) },
            text = {
                Text(
                    "“${lesson.displayTitle(names)}” is still locked. Get at least 8 of 10 questions right in a quick check to open it now.",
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
private fun SkillTabs(skills: List<Skill>, selected: Skill, onSelect: (Skill) -> Unit) {
    Row(
        Modifier.horizontalScroll(rememberScrollState()).padding(start = 20.dp, end = 20.dp, top = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        for (skill in skills) {
            CompositionLocalProvider(LocalAccent provides skill.accent) {
                ChoiceChip(skill.label, skill == selected, { onSelect(skill) }, single = true)
            }
        }
    }
}

@Composable
private fun Lessons(skill: Skill, steps: List<PathStep>, names: NoteNames, current: Int, state: LazyListState, onClick: (PathStep) -> Unit) {
    LazyColumn(
        state = state,
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 120.dp),
    ) {
        item {
            Column(Modifier.padding(bottom = 18.dp)) {
                Text(skill.label, style = MaterialTheme.typography.headlineMedium)
                val done = steps.count { it.isDone }
                Text("$done of ${steps.size} lessons done", style = MaterialTheme.typography.bodyMedium, color = Peach.Quiet)
            }
        }
        itemsIndexed(steps, key = { _, step -> step.lesson.id }) { i, step ->
            PathRow(step, names, number = i + 1, isCurrent = i == current, isLast = i == steps.lastIndex, onClick = { onClick(step) })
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
private fun PathRow(step: PathStep, names: NoteNames, number: Int, isCurrent: Boolean, isLast: Boolean, onClick: () -> Unit) {
    val accent = LocalAccent.current
    Row(Modifier.height(IntrinsicSize.Min)) {
        Column(Modifier.width(44.dp).fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally) {
            Spacer(Modifier.height(16.dp))
            val filled = step.isDone || isCurrent
            Box(
                Modifier.size(40.dp).background(if (filled) accent.main else Peach.Line, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                when {
                    step.isDone -> Icon(painterResource(R.drawable.ic_check), "Done", tint = Color.White)
                    step.unlocked -> Text("$number", color = Color.White, style = MaterialTheme.typography.labelLarge)
                    else -> Icon(painterResource(R.drawable.ic_lock), "Locked", Modifier.size(20.dp), tint = Peach.Quiet)
                }
            }
            if (!isLast) {
                Box(Modifier.weight(1f).width(4.dp).background(if (step.isDone) accent.light else Peach.Line))
            }
        }
        Spacer(Modifier.width(12.dp))
        val shape = RoundedCornerShape(20.dp)
        Row(
            Modifier
                .weight(1f)
                .padding(bottom = 14.dp)
                .shadow(if (step.unlocked) 2.dp else 0.dp, shape, ambientColor = accent.deep, spotColor = accent.deep)
                .clip(shape)
                .background(if (step.unlocked) Peach.Card else Color(0xFFFBEDE4))
                .clickable(onClick = onClick)
                .padding(horizontal = 18.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    step.lesson.displayTitle(names),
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
            .size(92.dp)
            .shadow(8.dp, CircleShape)
            .background(Peach.OrangeDeep, CircleShape)
            .padding(bottom = 6.dp)
            .clip(CircleShape)
            .background(Peach.Orange)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(painterResource(R.drawable.ic_play), "Start today’s session", Modifier.size(38.dp), tint = Color.White)
            Text("Today", style = MaterialTheme.typography.labelMedium, color = Color.White)
        }
    }
}

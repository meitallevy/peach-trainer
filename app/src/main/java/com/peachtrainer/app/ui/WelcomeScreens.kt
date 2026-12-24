package com.peachtrainer.app.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.peachtrainer.app.R
import com.peachtrainer.app.lessons.Lesson
import com.peachtrainer.app.music.NoteNames
import com.peachtrainer.app.music.Skill

@Composable
fun WelcomeScreen(onPlacement: () -> Unit, onBeginning: () -> Unit) {
    Column(Modifier.fillMaxSize().padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
        ) {
            Image(painterResource(R.drawable.ic_launcher_foreground), contentDescription = null, Modifier.size(200.dp))
            Text("Peach Trainer", style = MaterialTheme.typography.headlineMedium)
            Text(
                "Learn to name notes, intervals, chords, scales and progressions by ear. " +
                    "There are also drills for the guitar neck and for written theory. " +
                    "A short listening test can find the right place to start. It stops as soon as it gets hard.",
                style = MaterialTheme.typography.bodyLarge,
                textAlign = TextAlign.Center,
            )
        }
        ChunkyButton("Take the test", onPlacement, Modifier.fillMaxWidth())
        ChunkyButton("Start from the beginning", onBeginning, Modifier.fillMaxWidth(), quiet = true)
    }
}

@Composable
fun PlacedScreen(starts: List<Pair<Skill, Lesson?>>, names: NoteNames, onDone: () -> Unit) {
    Column(Modifier.fillMaxSize().padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
        ) {
            Text("Your starting points", style = MaterialTheme.typography.headlineMedium)
            PeachCard {
                for ((skill, lesson) in starts) {
                    Row(Modifier.padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(skill.label, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, color = skill.accent.deep)
                        Text(
                            lesson?.displayTitle(names) ?: "All lessons done",
                            Modifier.weight(1.2f),
                            style = MaterialTheme.typography.bodyLarge,
                        )
                    }
                }
            }
            Text(
                "Earlier lessons are open too, so you can go back to any of them.",
                style = MaterialTheme.typography.bodyLarge,
            )
        }
        ChunkyButton("Go to the path", onDone, Modifier.fillMaxWidth())
    }
}

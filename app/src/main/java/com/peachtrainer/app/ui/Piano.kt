package com.peachtrainer.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.peachtrainer.app.R
import com.peachtrainer.app.music.NoteNames
import com.peachtrainer.app.music.NoteNaming
import com.peachtrainer.app.music.pitchClass

enum class KeyMark { CORRECT, WRONG }

/** One octave of keys. Keys outside [enabled] are dimmed and can't be pressed. */
@Composable
fun PianoKeyboard(
    enabled: Collection<Int>,
    names: NoteNames,
    onKey: (note: Int) -> Unit,
    modifier: Modifier = Modifier,
    marks: Map<Int, KeyMark> = emptyMap(),
    ringing: Int? = null,
) {
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val whiteWidth = maxWidth / WHITE.size
        WHITE.forEachIndexed { i, note ->
            Key(note, whiteWidth, 210.dp, whiteWidth * i, false, note in enabled, marks[note], note == ringing, names, onKey)
        }
        val blackWidth = whiteWidth * 0.78f
        for ((note, afterWhite) in BLACK) {
            Key(note, blackWidth, 124.dp, whiteWidth * afterWhite - blackWidth / 2, true, note in enabled, marks[note], note == ringing, names, onKey)
        }
    }
}

/** A key of the [KeyRange] that stands out, with the name to write on it. */
data class KeyLabel(val color: Color, val name: String)

/** Any stretch of the piano that begins and ends with a white key, by MIDI numbers. */
@Composable
fun KeyRange(
    keys: IntRange,
    names: NoteNames,
    modifier: Modifier = Modifier,
    labels: Map<Int, KeyLabel> = emptyMap(),
    /** Whether the other white keys show their names. */
    showNames: Boolean = false,
    height: Dp = 210.dp,
    onKey: ((midi: Int) -> Unit)? = null,
) {
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val (white, black) = keys.partition { pitchClass(it) in WHITE }
        val whiteWidth = maxWidth / white.size
        val blackWidth = whiteWidth * 0.7f
        for (midi in white + black) {
            val isBlack = midi in black
            val label = labels[midi]
            val whiteBefore = white.count { it < midi }
            val shape = RoundedCornerShape(bottomStart = 8.dp, bottomEnd = 8.dp, topStart = 3.dp, topEnd = 3.dp)
            val name = label?.name ?: if (showNames && !isBlack) names.concert[midi] else ""
            // The octave tells two keys with the same name apart.
            val description = "Key ${names.concert[midi]}${midi / 12 - 1}"
            Box(
                Modifier
                    .offset(x = if (isBlack) whiteWidth * whiteBefore - blackWidth / 2 else whiteWidth * whiteBefore)
                    .width(if (isBlack) blackWidth else whiteWidth)
                    .height(if (isBlack) height * 0.6f else height)
                    .padding(horizontal = 1.dp)
                    .clip(shape)
                    .background(label?.color ?: if (isBlack) Peach.Ink else Color.White)
                    // A chosen key keeps an edge, or it would melt into a chosen neighbour.
                    .border(if (label != null) 1.5.dp else 1.dp, if (label != null) Color.White else if (isBlack) Color.Transparent else Peach.Line, shape)
                    .then(if (onKey == null) Modifier else Modifier.clickable(role = Role.Button) { onKey(midi) })
                    .semantics {
                        contentDescription = description
                        selected = label != null
                    },
                contentAlignment = Alignment.BottomCenter,
            ) {
                val ink = if (label != null || isBlack) Color.White else Peach.Ink
                // Names such as Sol♯ are wider than a black key, so the sign goes below.
                val text = if (names.naming == NoteNaming.SOLFEGE) name.replaceFirst(Regex("(?=[♯♭])"), "\n") else name
                Text(text, Modifier.padding(bottom = 10.dp), color = ink, style = MaterialTheme.typography.labelSmall, textAlign = TextAlign.Center, softWrap = false)
            }
        }
    }
}

@Composable
private fun Key(
    note: Int,
    width: Dp,
    height: Dp,
    x: Dp,
    black: Boolean,
    enabled: Boolean,
    mark: KeyMark?,
    ringing: Boolean,
    names: NoteNames,
    onKey: (Int) -> Unit,
) {
    val shape = RoundedCornerShape(bottomStart = 10.dp, bottomEnd = 10.dp, topStart = 4.dp, topEnd = 4.dp)
    val color = when {
        mark == KeyMark.CORRECT -> Peach.Good
        mark == KeyMark.WRONG -> Peach.Bad
        black && enabled -> Peach.Ink
        black -> Color(0xFFCDBBB0)
        enabled -> Color.White
        else -> Color(0xFFF5EAE3)
    }
    val ink = when {
        mark != null -> Color.White
        !enabled -> Color(0xFF9C877C)
        black -> Color.White
        else -> Peach.Ink
    }
    val name = names[note]
    Box(
        Modifier
            .offset(x = x)
            .width(width)
            .height(height)
            .padding(horizontal = 1.5.dp)
            .clip(shape)
            .background(color)
            .border(1.dp, if (black) Color.Transparent else Peach.Line, shape)
            .clickable(enabled = enabled, role = Role.Button) { onKey(note) }
            .semantics { contentDescription = name },
        contentAlignment = Alignment.BottomCenter,
    ) {
        if (ringing) SoundIcon(ink, Modifier.padding(bottom = 36.dp))
        val style = if (names.naming == NoteNaming.SOLFEGE) MaterialTheme.typography.labelSmall else MaterialTheme.typography.labelLarge
        Text(name, Modifier.padding(bottom = 12.dp), color = ink, style = style, maxLines = 1, softWrap = false)
    }
}

/** Marks the key or answer that is playing. */
@Composable
fun SoundIcon(color: Color, modifier: Modifier = Modifier) =
    Icon(painterResource(R.drawable.ic_sound), "Playing", modifier.size(20.dp), tint = color)

private val WHITE = listOf(0, 2, 4, 5, 7, 9, 11)

/** Each black key with the number of white keys to its left. */
private val BLACK = listOf(1 to 1, 3 to 2, 6 to 4, 8 to 5, 10 to 6)

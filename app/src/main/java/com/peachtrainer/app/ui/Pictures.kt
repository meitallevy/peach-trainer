package com.peachtrainer.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.peachtrainer.app.music.Clef
import com.peachtrainer.app.music.MUTED
import com.peachtrainer.app.music.NoteNames
import com.peachtrainer.app.music.NoteNaming
import com.peachtrainer.app.music.Picture
import com.peachtrainer.app.music.Play
import com.peachtrainer.app.music.Written
import kotlin.math.abs
import kotlin.math.max

/** Draws whatever a question is about. [frets] is the part of the neck to show. */
@Composable
fun PictureView(picture: Picture, names: NoteNames, frets: IntRange, modifier: Modifier = Modifier) {
    when (picture) {
        is Picture.Fret -> Fretboard(frets, listOf(Dot(picture.string, picture.fret, LocalAccent.current.main)), modifier.fillMaxWidth())
        is Picture.Shape -> ChordDiagram(picture, modifier)
        is Picture.Staff -> StaffView(picture, modifier)
        is Picture.Letters -> LettersView(picture, names, modifier)
        is Picture.Words -> Text(picture.text, modifier.padding(12.dp), style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
    }
}

data class Dot(val string: Int, val fret: Int, val color: Color, val label: String = "")

/** Neck and head: the thinnest string on top, as in tablature. The open strings are left of the nut. */
@Composable
fun Fretboard(
    frets: IntRange,
    dots: List<Dot>,
    modifier: Modifier = Modifier,
    /** The string a question is about. */
    string: Int? = null,
    onFret: ((Int) -> Unit)? = null,
) {
    val measurer = rememberTextMeasurer()
    val accent = LocalAccent.current
    val small = MaterialTheme.typography.labelMedium
    val description = dots.joinToString { "String ${it.string}, fret ${it.fret}" + if (it.label.isEmpty()) "" else ", ${it.label}" }
    Row(modifier.height(196.dp)) {
        Canvas(Modifier.width(22.dp).fillMaxHeight()) {
            for (i in 1..6) {
                val color = if (i == string) accent.deep else Peach.Quiet
                write(measurer, "$i", small.copy(color = color), Offset(size.width / 2 - 2.dp.toPx(), stringY(i)))
            }
        }
        Box(Modifier.weight(1f)) {
            Canvas(Modifier.fillMaxSize().semantics { contentDescription = description }) {
                val slot = size.width / frets.count()
                val x = { fret: Int -> slot * (fret - frets.first + 0.5f) }
                val top = stringY(1) - stringGap() / 2
                val bottom = stringY(6) + stringGap() / 2
                val firstOnNeck = max(1, frets.first)
                val neck = slot * (firstOnNeck - frets.first)
                drawRect(Color(0xFFF6E6D3), Offset(neck, top), Size(size.width - neck, bottom - top))
                for (fret in firstOnNeck..frets.last) {
                    val middle = (top + bottom) / 2
                    val radius = 5.dp.toPx()
                    val inlay = Color(0xFFDCC3A8)
                    if (fret % 12 == 0) {
                        for (side in listOf(-1, 1)) drawCircle(inlay, radius, Offset(x(fret), middle + side * stringGap() * 2))
                    } else if (fret % 12 in listOf(3, 5, 7, 9)) {
                        drawCircle(inlay, radius, Offset(x(fret), middle))
                    }
                    val right = slot * (fret - frets.first + 1)
                    drawLine(Color(0xFFB79F8C), Offset(right, top), Offset(right, bottom), 2.dp.toPx())
                }
                for (fret in frets) write(measurer, "$fret", small.copy(color = Peach.Quiet), Offset(x(fret), size.height - 10.dp.toPx()))
                if (frets.first <= 1) drawLine(Peach.Ink, Offset(neck, top), Offset(neck, bottom), 5.dp.toPx())
                for (i in 1..6) {
                    if (i == string) drawLine(accent.light, Offset(0f, stringY(i)), Offset(size.width, stringY(i)), 9.dp.toPx())
                    drawLine(Color(0xFF6B5A50), Offset(0f, stringY(i)), Offset(size.width, stringY(i)), (0.8f + i * 0.35f).dp.toPx())
                }
                for (dot in dots.filter { it.fret in frets }) {
                    val center = Offset(x(dot.fret), stringY(dot.string))
                    val radius = minOf(13.dp.toPx(), slot * 0.48f)
                    drawCircle(Color.White, radius + 1.5.dp.toPx(), center)
                    drawCircle(dot.color, radius, center)
                    if (dot.label.isNotEmpty()) write(measurer, dot.label, small.copy(color = Color.White), center)
                }
            }
            if (onFret != null) {
                // The whole height of a fret can be tapped, because the string is given.
                Row {
                    for (fret in frets) {
                        Box(
                            Modifier.weight(1f).fillMaxHeight()
                                .clickable(role = Role.Button) { onFret(fret) }
                                .semantics { contentDescription = "Fret $fret" },
                        )
                    }
                }
            }
        }
    }
}

private fun DrawScope.stringGap() = (size.height - 24.dp.toPx()) / 6

private fun DrawScope.stringY(string: Int) = stringGap() * (string - 0.5f)

private fun DrawScope.write(measurer: TextMeasurer, text: String, style: TextStyle, center: Offset) {
    val layout = measurer.measure(text, style, softWrap = false)
    drawText(layout, topLeft = center - Offset(layout.size.width / 2f, layout.size.height / 2f))
}

/** A chord as it is drawn in song books, with the thickest string on the left. */
@Composable
fun ChordDiagram(shape: Picture.Shape, modifier: Modifier = Modifier) {
    val measurer = rememberTextMeasurer()
    val accent = LocalAccent.current
    val label = MaterialTheme.typography.labelMedium.copy(color = Peach.Ink)
    val played = shape.frets.filter { it > 0 }
    // Near the end of the neck the nut is shown, and further up the number of the first fret.
    val first = if (played.max() <= ROWS) 1 else played.min()
    val description = "Chord diagram: " + shape.frets.joinToString(" ") { if (it == MUTED) "x" else "$it" }
    Canvas(modifier.aspectRatio(1.05f).semantics { contentDescription = description }) {
        val gap = size.width / 7.6f
        val left = gap * 1.6f
        val top = size.height * 0.17f
        val row = (size.height - top - gap * 0.3f) / ROWS
        val x = { i: Int -> left + gap * i }
        val line = 1.6.dp.toPx()
        for (i in 0..5) drawLine(Color(0xFF6B5A50), Offset(x(i), top), Offset(x(i), top + row * ROWS), line)
        for (i in 0..ROWS) drawLine(Color(0xFFB79F8C), Offset(x(0), top + row * i), Offset(x(5), top + row * i), line)
        if (first == 1) {
            drawLine(Peach.Ink, Offset(x(0), top), Offset(x(5), top), 5.dp.toPx(), StrokeCap.Round)
        } else {
            write(measurer, "$first", label, Offset(left - gap * 0.95f, top + row / 2))
        }
        val radius = minOf(gap, row) * 0.4f
        val center = { i: Int, fret: Int -> Offset(x(i), top + row * (fret - first + 0.5f)) }
        shape.barre?.let { barre ->
            val from = center(shape.frets.indexOfFirst { it != MUTED }, barre)
            drawRoundRect(accent.main, from - Offset(radius, radius), Size(x(5) - from.x + 2 * radius, 2 * radius), CornerRadius(radius))
        }
        shape.frets.forEachIndexed { i, fret ->
            val above = Offset(x(i), top * 0.45f)
            val r = gap * 0.24f
            when (fret) {
                MUTED -> {
                    drawLine(Peach.Quiet, above + Offset(-r, -r), above + Offset(r, r), line)
                    drawLine(Peach.Quiet, above + Offset(-r, r), above + Offset(r, -r), line)
                }
                0 -> drawCircle(Peach.Quiet, r, above, style = Stroke(line))
                else -> drawCircle(accent.main, radius, center(i, fret))
            }
        }
    }
}

private const val ROWS = 4

/** Notes on five lines. The height follows from the notes, so that nothing is cut off. [minGaps] is how many line gaps fit in the width: more is smaller. */
@Composable
fun StaffView(staff: Picture.Staff, modifier: Modifier = Modifier, minGaps: Float = 9f) {
    val description = "Staff, ${staff.clef.label.lowercase()} clef"
    val steps = staff.groups.flatten().map { it.step }
    // Room for the clef, and for anything beyond it.
    val highest = max(staff.clef.topLine + 4, (steps.maxOrNull() ?: 0) + 2)
    val lowest = minOf(staff.clef.bottomLine - 4, (steps.minOrNull() ?: staff.clef.bottomLine) - 2)
    val halfGaps = highest - lowest
    // In line gaps: the clef, the key signature and the notes.
    val signature = abs(staff.fifths)
    val noteWidth = if (staff.groups.size > 3) 3.3f else 4f
    val width = 4f + signature * 1.05f + staff.groups.size * noteWidth + if (staff.groups.isEmpty()) 1.5f else 0.5f
    // As wide as possible, or narrower where the height is limited.
    Canvas(modifier.aspectRatio(max(width, minGaps) / (halfGaps / 2f)).semantics { contentDescription = description }) {
        val gap = size.height / (halfGaps / 2f)
        val y = { step: Int -> (highest - step) * gap / 2 }
        val line = max(1f, gap * 0.1f)
        for (i in 0..4) {
            val at = y(staff.clef.bottomLine + 2 * i)
            drawLine(Peach.Quiet, Offset(0f, at), Offset(size.width, at), line)
        }
        val scale = gap / MusicGlyphs.LINE_GAP
        fun glyph(path: Path, x: Float, step: Int, color: Color = Peach.Ink) = withTransform({
            translate(x, y(step))
            scale(scale, -scale, Offset.Zero)
        }) { drawPath(path, color) }

        when (staff.clef) {
            Clef.TREBLE -> glyph(MusicGlyphs.TREBLE, gap * 0.5f, staff.clef.bottomLine + 2)
            Clef.BASS -> glyph(MusicGlyphs.BASS, gap * 0.5f, staff.clef.bottomLine + 6)
        }
        val places = (if (staff.fifths > 0) SHARP_PLACES else FLAT_PLACES).take(signature)
        places.forEachIndexed { i, place ->
            glyph(if (staff.fifths > 0) MusicGlyphs.SHARP else MusicGlyphs.FLAT, gap * (3.7f + i * 1.05f), staff.clef.bottomLine + place)
        }

        val start = gap * (4f + signature * 1.05f)
        val slot = (size.width - start - gap * 0.5f) / max(1, staff.groups.size)
        staff.groups.forEachIndexed { i, group ->
            val x = start + slot * (i + 0.5f) - gap * 0.4f
            var lastShifted = false
            var lastStep: Int? = null
            var column = 0
            for (note in group.sortedBy { it.step }) {
                // Neighbours don't fit on top of each other.
                val shifted = lastStep != null && note.step - lastStep == 1 && !lastShifted
                val left = x + if (shifted) gap * 1.6f else 0f
                extraLines(note, staff.clef).forEach { step ->
                    drawLine(Peach.Quiet, Offset(left - gap * 0.4f, y(step)), Offset(left + gap * 2.1f, y(step)), line)
                }
                glyph(MusicGlyphs.WHOLE, left, note.step)
                if (note.alter != 0) {
                    glyph(if (note.alter > 0) MusicGlyphs.SHARP else MusicGlyphs.FLAT, x - gap * (1.25f + column * 1.1f), note.step)
                    column = (column + 1) % 3
                }
                lastShifted = shifted
                lastStep = note.step
            }
        }
    }
}

/** The lines a note needs beyond the staff. */
private fun extraLines(note: Written, clef: Clef): List<Int> =
    (clef.bottomLine - 2 downTo note.step step 2).toList() + (clef.topLine + 2..note.step step 2)

/** The order of a key signature's signs, counted from the lowest line. */
private val SHARP_PLACES = listOf(8, 5, 9, 6, 3, 7, 4)
private val FLAT_PLACES = listOf(4, 7, 3, 6, 2, 5, 1)

/** Note names in bubbles. Of two notes it also says which one is higher. */
@Composable
private fun LettersView(letters: Picture.Letters, names: NoteNames, modifier: Modifier) {
    val isScale = letters.notes.size > 4
    // Names such as Sol♯ need more room, and a sign must never be cut off.
    val perRow = if (isScale && names.naming == NoteNaming.SOLFEGE) 4 else letters.notes.size
    Column(
        modifier.padding(vertical = 6.dp).widthIn(max = if (isScale) 400.dp else (perRow * 68).dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        for (row in letters.notes.chunked(perRow)) {
            Row(horizontalArrangement = Arrangement.spacedBy(if (isScale) 3.dp else 6.dp), verticalAlignment = Alignment.CenterVertically) {
                row.forEachIndexed { i, note ->
                    if (i == 1 && letters.direction != null) {
                        val word = if (letters.direction == Play.DOWN) "down to" else "up to"
                        Text(word, style = MaterialTheme.typography.labelMedium, color = Peach.Quiet, softWrap = false)
                    }
                    Box(
                        Modifier.weight(1f).background(LocalAccent.current.soft, RoundedCornerShape(12.dp)).heightIn(min = 46.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        val style = if (isScale) MaterialTheme.typography.titleMedium else MaterialTheme.typography.titleLarge
                        Text(names.spell(note), style = style, maxLines = 1, softWrap = false)
                    }
                }
            }
        }
    }
}

/** How many cards fit side by side. Scales and longer rows of letters need the whole width. */
fun columnsFor(pictures: List<Picture?>): Int {
    val needsWidth = pictures.any { it is Picture.Letters && it.notes.size > 2 || it is Picture.Staff && it.groups.size > 2 }
    return if (needsWidth) 1 else 2
}

/** A picture that can be tapped, as an answer or to hear it. [caption] is its name, once that isn't a secret. */
@Composable
fun PictureCard(
    picture: Picture,
    names: NoteNames,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    caption: String? = null,
    mark: KeyMark? = null,
    ringing: Boolean = false,
    label: String? = null,
) {
    val shape = RoundedCornerShape(16.dp)
    val edge = when (mark) {
        KeyMark.CORRECT -> Peach.Good
        KeyMark.WRONG -> Peach.Bad
        null -> LocalAccent.current.soft
    }
    Column(
        modifier
            .clip(shape)
            .background(Peach.Card)
            .border(if (mark == null) 1.5.dp else 4.dp, edge, shape)
            .clickable(onClickLabel = label, role = Role.Button, onClick = onClick)
            .padding(10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        PictureView(picture, names, 0..4, if (picture is Picture.Shape) Modifier.widthIn(max = 150.dp) else Modifier)
        if (caption != null) {
            Row(Modifier.padding(top = 4.dp), Arrangement.spacedBy(6.dp), Alignment.CenterVertically) {
                val ink = if (mark == null) Peach.Ink else edge
                if (ringing) SoundIcon(ink)
                Text(caption, style = MaterialTheme.typography.titleMedium, color = ink, textAlign = TextAlign.Center)
            }
        }
    }
}

/** Cards side by side, [columns] in a row. */
@Composable
fun <T> CardGrid(items: List<T>, columns: Int, modifier: Modifier = Modifier, card: @Composable (T, Modifier) -> Unit) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        for (row in items.chunked(columns)) {
            Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for (item in row) card(item, Modifier.weight(1f).fillMaxHeight())
                repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

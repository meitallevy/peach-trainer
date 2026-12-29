package com.peachtrainer.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.peachtrainer.app.R
import com.peachtrainer.app.music.Skill

object Peach {
    val Background = Color(0xFFFFF4EC)
    val Card = Color.White
    val Orange = Color(0xFFD9541E)
    val OrangeDeep = Color(0xFFAB3D10)
    val Soft = Color(0xFFFFE0CC)
    val Fruit = Color(0xFFFF9A62)
    val Ink = Color(0xFF3B2A22)
    val Quiet = Color(0xFF7A6257)
    val Line = Color(0xFFEBD9CD)
    val Good = Color(0xFF2E7D4F)
    val GoodSoft = Color(0xFFD5F0DF)
    val Bad = Color(0xFFB3261E)
    val BadSoft = Color(0xFFFBDCD9)
    val Star = Color(0xFFF2A900)
}

/** The colours of one trainer. */
data class Accent(val main: Color, val deep: Color, val soft: Color, val light: Color)

val Skill.accent: Accent
    get() = when (this) {
        Skill.NOTES -> Accent(Peach.Orange, Peach.OrangeDeep, Peach.Soft, Peach.Fruit)
        Skill.INTERVALS -> Accent(Color(0xFF2C6DB2), Color(0xFF1D4E85), Color(0xFFD6E6F7), Color(0xFF7FB2E5))
        Skill.CHORDS -> Accent(Color(0xFF8347A0), Color(0xFF5F3177), Color(0xFFEDDDF5), Color(0xFFBE8FD4))
        Skill.SCALES -> Accent(Color(0xFF2E7D6B), Color(0xFF1E5A4D), Color(0xFFD3EDE6), Color(0xFF79BFAF))
        Skill.PROGRESSIONS -> Accent(Color(0xFFB23A62), Color(0xFF842646), Color(0xFFF8DBE4), Color(0xFFE18BA7))
        Skill.FRETBOARD -> Accent(Color(0xFF9A5B13), Color(0xFF6F3F08), Color(0xFFF6E3C8), Color(0xFFD9A35F))
        Skill.SHAPES -> Accent(Color(0xFFB0413E), Color(0xFF812B29), Color(0xFFF8DCDA), Color(0xFFE09490))
        Skill.BARRE -> Accent(Color(0xFF6B7021), Color(0xFF4C5013), Color(0xFFE9EBC9), Color(0xFFB2B866))
        Skill.READING -> Accent(Color(0xFF4A5BB5), Color(0xFF334088), Color(0xFFDFE3F8), Color(0xFF98A4E0))
        Skill.WRITTEN_INTERVALS -> Accent(Color(0xFF1F7690), Color(0xFF125468), Color(0xFFD2EAF1), Color(0xFF76B8CC))
        Skill.BUILD_INTERVALS -> Accent(Color(0xFFA85414), Color(0xFF7A3A09), Color(0xFFF9E2CF), Color(0xFFE0A06B))
        Skill.WRITTEN_CHORDS -> Accent(Color(0xFF9A3F8C), Color(0xFF6F2A64), Color(0xFFF4DBF0), Color(0xFFD08FC5))
        Skill.BUILD_CHORDS -> Accent(Color(0xFFAD3A4F), Color(0xFF7E2537), Color(0xFFF8DBE0), Color(0xFFE08C9B))
        Skill.WRITTEN_SCALES -> Accent(Color(0xFF3A7D3C), Color(0xFF265A28), Color(0xFFD9EDD9), Color(0xFF8BC08C))
        Skill.KEYS -> Accent(Color(0xFF6A54A8), Color(0xFF4B397D), Color(0xFFE5DFF5), Color(0xFFAC9BDB))
    }

/** The accent of the trainer on screen. Screens about all trainers use the peach one. */
val LocalAccent = staticCompositionLocalOf { Skill.NOTES.accent }

@OptIn(ExperimentalTextApi::class)
private val Nunito = FontFamily(
    listOf(500, 700, 800).map { weight ->
        Font(R.font.nunito, FontWeight(weight), variationSettings = FontVariation.Settings(FontVariation.weight(weight)))
    },
)

private fun style(size: Int, line: Int, weight: Int = 500) =
    TextStyle(fontFamily = Nunito, fontSize = size.sp, lineHeight = line.sp, fontWeight = FontWeight(weight))

@Composable
fun PeachTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = lightColorScheme(
            primary = Peach.Orange,
            onPrimary = Color.White,
            primaryContainer = Peach.Soft,
            onPrimaryContainer = Peach.Ink,
            secondary = Peach.Ink,
            secondaryContainer = Peach.Soft,
            onSecondaryContainer = Peach.Ink,
            background = Peach.Background,
            onBackground = Peach.Ink,
            surface = Peach.Card,
            onSurface = Peach.Ink,
            onSurfaceVariant = Peach.Quiet,
            surfaceContainer = Peach.Card,
            surfaceContainerHigh = Peach.Card,
            surfaceContainerHighest = Peach.Line,
            outline = Peach.Quiet,
            outlineVariant = Peach.Line,
            error = Peach.Bad,
        ),
        typography = Typography(
            displaySmall = style(44, 50, 800),
            headlineMedium = style(28, 34, 800),
            headlineSmall = style(23, 29, 800),
            titleLarge = style(20, 26, 800),
            titleMedium = style(17, 23, 700),
            bodyLarge = style(17, 25),
            bodyMedium = style(15, 21),
            labelLarge = style(17, 22, 800),
            labelMedium = style(13, 17, 700),
            labelSmall = style(12, 16, 700),
        ),
        content = content,
    )
}

/** A chunky button that sinks when pressed. */
@Composable
fun ChunkyButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: Int? = null,
    quiet: Boolean = false,
    enabled: Boolean = true,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val shape = RoundedCornerShape(18.dp)
    val accent = LocalAccent.current
    val face = if (quiet) Peach.Card else accent.main
    val edge = if (quiet) Peach.Line else accent.deep
    val ink = if (quiet) Peach.Ink else Color.White
    val fade = if (enabled) 1f else 0.45f
    Box(
        modifier
            .clip(shape)
            .background(edge.copy(alpha = fade))
            .clickable(interaction, indication = null, enabled = enabled, role = Role.Button, onClick = onClick),
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(bottom = 5.dp)
                .offset(y = if (pressed) 4.dp else 0.dp)
                .clip(shape)
                .background(if (enabled) face else Peach.Background)
                .border(1.5.dp, if (quiet || !enabled) Peach.Line else Color.Transparent, shape)
                .heightIn(min = 54.dp)
                .padding(horizontal = 18.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val color = if (enabled) ink else Peach.Quiet
            if (icon != null) Icon(painterResource(icon), contentDescription = null, tint = color, modifier = Modifier.size(24.dp))
            Text(text, style = MaterialTheme.typography.labelLarge, color = color, textAlign = TextAlign.Center)
        }
    }
}

@Composable
fun PeachCard(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    val shape = RoundedCornerShape(22.dp)
    Column(
        modifier
            .fillMaxWidth()
            .shadow(2.dp, shape, ambientColor = Peach.OrangeDeep, spotColor = Peach.OrangeDeep)
            .background(Peach.Card, shape)
            .padding(18.dp),
        content = content,
    )
}

/** A small choice that can be on or off. */
@Composable
fun ChoiceChip(text: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier, single: Boolean = false) {
    val accent = LocalAccent.current
    val shape = RoundedCornerShape(14.dp)
    Box(
        modifier
            .clip(shape)
            .background(if (selected) accent.main else accent.soft)
            .then(
                if (single) {
                    Modifier.selectable(selected, role = Role.RadioButton, onClick = onClick)
                } else {
                    Modifier.toggleable(selected, role = Role.Checkbox, onValueChange = { onClick() })
                },
            )
            .heightIn(min = 48.dp)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text,
            style = MaterialTheme.typography.titleMedium,
            color = if (selected) Color.White else Peach.Ink,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
fun StepButton(sign: String, description: String, enabled: Boolean, onClick: () -> Unit) {
    Box(
        Modifier
            .size(48.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(if (enabled) LocalAccent.current.soft else Peach.Background)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .clearAndSetSemantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        Text(sign, style = MaterialTheme.typography.titleLarge, color = if (enabled) Peach.Ink else Peach.Quiet)
    }
}

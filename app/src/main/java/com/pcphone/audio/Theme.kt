package com.pcphone.audio

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay

@Immutable
class Pal(
    val dark: Boolean,
    val bg: Color,
    val card: Color,
    val sheet: Color,
    val text: Color,
    val sub: Color,
    val faint: Color,
    val border: Color,
    val track: Color,
    val chip: Color,
    val chipSel: Color,
    val iconBg: Color,
    val primary: Color,
    val primaryDeep: Color,
    val peach: Color,
    val soft: Color,
    val navBg: Color,
    val navIdle: Color,
    val navChip: Color,
    val navChipIcon: Color,
    val green: Color,
    val red: Color,
    val redSoft: Color,
)

val LightPal = Pal(
    dark = false,
    bg = Color(0xFFF4F5F7), card = Color(0xFFFFFFFF), sheet = Color(0xFFF8F9FB),
    text = Color(0xFF111827), sub = Color(0xFF6B7280), faint = Color(0xFF9CA3AF),
    border = Color(0xFFF0F1F3), track = Color(0xFFE5E7EB), chip = Color(0xFFF0F2F5), chipSel = Color(0xFFFFFFFF),
    iconBg = Color(0xFFFFEEDD), primary = Color(0xFFFF6B35), primaryDeep = Color(0xFFFF5518), peach = Color(0xFFFF9A5C),
    soft = Color(0xFFFFF0EB),
    navBg = Color(0xFF18181B), navIdle = Color(0xFF9CA3AF), navChip = Color(0xFFFFFFFF), navChipIcon = Color(0xFF111827),
    green = Color(0xFF10B981), red = Color(0xFFDC2626), redSoft = Color(0xFFFEE2E2),
)

val DarkPal = Pal(
    dark = true,
    bg = Color(0xFF0F0F10), card = Color(0xFF1A1A1C), sheet = Color(0xFF151517),
    text = Color(0xFFF5F5F6), sub = Color(0xFFA1A1AA), faint = Color(0xFF71717A),
    border = Color(0x14FFFFFF), track = Color(0xFF3A3A3F), chip = Color(0xFF2A2A2D), chipSel = Color(0xFF3F3F44),
    iconBg = Color(0xFF3A2418), primary = Color(0xFFFF6B35), primaryDeep = Color(0xFFFF5518), peach = Color(0xFFFF9A5C),
    soft = Color(0xFF3A2418),
    navBg = Color(0xFF000000), navIdle = Color(0xFF8E8E96), navChip = Color(0xFFFFFFFF), navChipIcon = Color(0xFF111827),
    green = Color(0xFF10B981), red = Color(0xFFF87171), redSoft = Color(0xFF3F1D1D),
)

val LocalPal = staticCompositionLocalOf { LightPal }

val P: Pal
    @Composable
    @ReadOnlyComposable
    get() = LocalPal.current

/** Text. Uses the system sans font. */
@Composable
fun T(
    text: String,
    size: Int,
    color: Color = P.text,
    weight: FontWeight = FontWeight.Normal,
    modifier: Modifier = Modifier,
    align: TextAlign = TextAlign.Start,
    maxLines: Int = Int.MAX_VALUE,
    tracking: Float = 0f,
    tnum: Boolean = false,
) {
    BasicText(
        text = text,
        modifier = modifier,
        style = TextStyle(
            color = color,
            fontSize = size.sp,
            fontWeight = weight,
            textAlign = align,
            letterSpacing = tracking.sp,
            lineHeight = (size * 1.3f).sp,
            fontFeatureSettings = if (tnum) "tnum" else null,
        ),
        maxLines = maxLines,
        overflow = TextOverflow.Ellipsis,
    )
}

/** Click with a small press-down scale, no ripple. */
fun Modifier.tap(enabled: Boolean = true, scaleTo: Float = 0.96f, onClick: () -> Unit): Modifier = composed {
    val src = remember { MutableInteractionSource() }
    val pressed by src.collectIsPressedAsState()
    val s by animateFloatAsState(if (pressed && enabled) scaleTo else 1f, tween(120))
    this
        .graphicsLayer {
            scaleX = s
            scaleY = s
        }
        .clickable(interactionSource = src, indication = null, enabled = enabled, onClick = onClick)
}

/** Click without any visual feedback. */
fun Modifier.plainClick(enabled: Boolean = true, onClick: () -> Unit): Modifier = composed {
    val src = remember { MutableInteractionSource() }
    this.clickable(interactionSource = src, indication = null, enabled = enabled, onClick = onClick)
}

/** White rounded card with a very soft shadow (a thin border in dark mode). */
@Composable
fun Card(
    modifier: Modifier = Modifier,
    pad: Dp = 20.dp,
    content: @Composable ColumnScope.() -> Unit,
) {
    val shape = RoundedCornerShape(26.dp)
    val p = P
    Column(
        modifier
            .fillMaxWidth()
            .then(
                if (p.dark) Modifier.border(BorderStroke(1.dp, p.border), shape)
                else Modifier.shadow(10.dp, shape, ambientColor = Color(0x1A111827), spotColor = Color(0x1A111827))
            )
            .background(p.card, shape)
            .padding(pad),
        content = content
    )
}

/** Fades and slides a card in. Plays once when the screen opens. */
@Composable
fun Reveal(index: Int, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    var shown by remember { mutableStateOf(Ui.introDone) }
    LaunchedEffect(Unit) {
        if (!shown) {
            delay(index * 55L)
            shown = true
        }
    }
    val a by animateFloatAsState(if (shown) 1f else 0f, tween(380))
    androidx.compose.foundation.layout.Box(
        modifier.graphicsLayer {
            alpha = a
            translationY = (1f - a) * 22.dp.toPx()
        }
    ) { content() }
}

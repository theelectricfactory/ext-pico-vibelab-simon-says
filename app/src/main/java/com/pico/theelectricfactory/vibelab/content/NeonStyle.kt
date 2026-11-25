package com.pico.theelectricfactory.vibelab.content

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableFloatState
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import kotlinx.coroutines.delay
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.layout.findRootCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pico.spatial.ui.design.PicoTheme
import com.pico.spatial.ui.design.Text
import com.pico.spatial.ui.foundation.haptic.controllerHapticFeedback
import com.pico.spatial.ui.foundation.layout.offset
import com.pico.theelectricfactory.vibelab.R
import com.pico.theelectricfactory.vibelab.theme.forText
import com.pico.theelectricfactory.vibelab.theme.hasChinese
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/*
 * The neon look of the panels: the setup panel, the milestone tag, the stats and game-over panels
 * and the action buttons. Together with `PanelStyle.kt` it is the whole of the panels' look: panel
 * files hold content and nothing else.
 *
 * The design is drawn at headset-poster size, so each family of panels has its own scale (the `.s`,
 * `.t` and `.b` helpers below turn a design pixel into dp for the setup panel, the tag and the
 * scoreboard; the game-over card has its own `.g`). Change a scale and the whole panel follows.
 */

// ---------------------------------------------------------------------------------------------
// Tokens
// ---------------------------------------------------------------------------------------------

internal val NEON_NAVY = Color(0xFF111941)
internal val NEON_RIM = Color(0xFF33AAFF)
internal val NEON_CYAN = Color(0xFF00EEFF)
internal val NEON_CARD = Color(0xFF0F1638)
internal val NEON_CARD_SELECTED = Color(0xFF152054)
internal val NEON_CARD_BORDER = Color(0xFF2A3A7A)
internal val NEON_INK = Color(0xFF0A0F29)
internal val NEON_SUBTITLE = Color(0xFF9EB2EB)
internal val NEON_MUTED = Color(0xFF9EADD9)
internal val NEON_GOLD = Color(0xFFFFD21A)

/** Empty room around a panel for its glow to spill into: a panel's surface ends where its layout does. */
internal val GLOW_MARGIN = 64.dp

/** The colour of a pad, as the panels show it. */
internal val Pad.color: Color
    get() = Color(0xFF000000L or hex)

private val Difficulty.accent: Color
    get() = when (this) {
        Difficulty.Easy -> Color(0xFF22E07A)
        Difficulty.Medium -> Color(0xFFFFD21A)
        Difficulty.Hard -> Color(0xFFFF3D7F)
    }

/** The colours of one milestone tier's tag. */
internal class TierPalette(
    val top: Color,
    val bottom: Color,
    val dark: Color,
    val glow: Color,
    val rainbow: Boolean = false,
)

internal fun tierPalette(tier: Int): TierPalette =
    when (tier) {
        1 -> TierPalette(Color(0xFF3DF08C), Color(0xFF0BA84F), Color(0xFF066B33), Color(0xFF22E07A))
        2 -> TierPalette(Color(0xFF55B6FF), Color(0xFF0A4FE0), Color(0xFF06308C), Color(0xFF3FA9FF))
        3 -> TierPalette(Color(0xFFFF5C7A), Color(0xFFC2005A), Color(0xFF7A0038), Color(0xFFFF3D7F))
        4 -> TierPalette(Color(0xFFFFE14D), Color(0xFFFF9500), Color(0xFF9A5200), Color(0xFFFFC400))
        else -> TierPalette(Color(0xFF3FA9FF), Color(0xFFFF3D7F), Color(0xFF2A1060), Color.White, rainbow = true)
    }

private val RAINBOW = listOf(Color(0xFF22E07A), Color(0xFF3FA9FF), Color(0xFFFF3D7F), Color(0xFFFFC400))

/** The chip and the stars' colour for a tier: the tag's own hue, white for the rainbow one. */
internal fun tierAccent(tier: Int): Color = tierPalette(tier).glow

// Design pixels to dp, one scale per family of panels.
private const val SETUP_SCALE = 0.56f
private const val TAG_SCALE = 0.5f
private const val BOARD_SCALE = 0.95f

private val Int.s: Dp get() = (this * SETUP_SCALE).dp
private val Int.ss: TextUnit get() = (this * SETUP_SCALE).sp
private val Int.t: Dp get() = (this * TAG_SCALE).dp
private val Int.ts: TextUnit get() = (this * TAG_SCALE).sp
private val Int.b: Dp get() = (this * BOARD_SCALE).dp
private val Int.bs: TextUnit get() = (this * BOARD_SCALE).sp

/** The setup panel's size, for the volume to centre it. */
internal val SETUP_PANEL_WIDTH = 1255.s + GLOW_MARGIN * 2

/** Its height, worked out from its rows (the volume stands the title above it): the panel wraps its content. */
internal val SETUP_PANEL_HEIGHT = 946.s + GLOW_MARGIN * 2

// ---------------------------------------------------------------------------------------------
// Building blocks shared by the panels
// ---------------------------------------------------------------------------------------------

/**
 * A glow around a rounded box, drawn behind it and only outside its edge (the inside is clipped
 * away, so a translucent box is not tinted by it). Stack two for the design's layered glows.
 */
internal fun Modifier.neonGlow(color: Color, radius: Dp, corner: Dp): Modifier =
    drawBehind {
        val cornerPx = corner.toPx()
        val box = Path().apply {
            addRoundRect(RoundRect(0f, 0f, size.width, size.height, CornerRadius(cornerPx)))
        }
        clipPath(box, ClipOp.Difference) {
            drawIntoCanvas { canvas ->
                val paint = Paint()
                paint.asFrameworkPaint().apply {
                    isAntiAlias = true
                    this.color = android.graphics.Color.BLACK
                    setShadowLayer(radius.toPx(), 0f, 0f, color.toArgb())
                }
                canvas.drawRoundRect(0f, 0f, size.width, size.height, cornerPx, cornerPx, paint)
            }
        }
    }

/**
 * The tappable recipe of the neon panels: `clip` first so the highlight
 * follows the corners, [spatialHoverEffect] before `clickable` so it covers the area the click does,
 * then haptics. A disabled one gets neither hover nor taps.
 */
@Composable
private fun Modifier.neonClickable(shape: Shape, enabled: Boolean, label: String, onClick: () -> Unit): Modifier {
    val interactionSource = remember { MutableInteractionSource() }
    return this
        .clip(shape)
        .then(if (enabled) Modifier.panelHoverEffect() else Modifier)
        .clickable(
            enabled = enabled,
            interactionSource = interactionSource,
            indication = LocalIndication.current,
            onClickLabel = label,
            role = Role.Button,
            onClick = onClick,
        )
        .controllerHapticFeedback(interactionSource = interactionSource)
}

/**
 * Heavy, tracked text, the voice of the whole design, on one line.
 *
 * The same panel holds English and Chinese, so the text adapts to what it says. Chinese is drawn in the
 * Chinese font, never smaller than [CHINESE_MIN_SIZE] (its strokes need more room than Latin capitals),
 * and Bold rather than Black below [CHINESE_BOLD_BELOW], where Black fills its strokes in. And text that
 * is too long for its slot, in either language, shrinks just enough to fit instead of being cut.
 */
@Composable
private fun NeonText(
    text: String,
    size: TextUnit,
    color: Color,
    modifier: Modifier = Modifier,
    spacing: TextUnit = TextUnit.Unspecified,
    shadow: Shadow? = null,
) {
    val chinese = text.hasChinese()
    val fontSize = if (chinese && size.value < CHINESE_MIN_SIZE.value) CHINESE_MIN_SIZE else size
    Text(
        text = text,
        modifier = modifier,
        color = color,
        softWrap = false,
        maxLines = 1,
        autoSize = TextAutoSize.StepBased(minFontSize = fontSize * MIN_FIT, maxFontSize = fontSize, stepSize = FIT_STEP),
        style =
            PicoTheme.typography.titleLarge.forText(text).copy(
                fontSize = fontSize,
                fontWeight = if (chinese && fontSize.value < CHINESE_BOLD_BELOW.value) FontWeight.Bold else FontWeight.Black,
                letterSpacing = spacing,
                lineHeight = fontSize * 1.2f,
                shadow = shadow,
            ),
    )
}

/** The smallest Chinese text: below it the characters' strokes run together on the headset. */
private val CHINESE_MIN_SIZE = 14.sp

/** Chinese text smaller than this is Bold, not Black. */
private val CHINESE_BOLD_BELOW = 20.sp

/** How far a text that is too long may shrink to fit its slot, and in what steps. */
private const val MIN_FIT = 0.6f
private val FIT_STEP = 0.25.sp

/** A five-pointed star, [lit] gold or dimmed. */
@Composable
internal fun StarIcon(lit: Boolean, size: Dp) {
    val fill = if (lit) Color(0xFFFFC21A) else Color(0xFF28316B)
    Canvas(modifier = Modifier.size(size)) {
        val outer = this.size.minDimension / 2f
        val inner = outer * 0.46f
        val path = Path()
        for (i in 0 until 10) {
            val angle = -PI / 2 + i * PI / 5
            val radius = if (i % 2 == 0) outer else inner
            val x = center.x + (cos(angle) * radius).toFloat()
            val y = center.y + (sin(angle) * radius).toFloat()
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        path.close()
        drawPath(path, fill)
        drawPath(path, fill, style = Stroke(width = outer * 0.18f, join = StrokeJoin.Round))
    }
}

/** The round tick badge on a selected card. The cards float forward, so it is lifted further, to stay in front of them. */
@Composable
private fun CheckBadge(color: Color, size: Dp, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier.size(size)) {
        drawCircle(color)
        val w = this.size.width
        val tick = Path().apply {
            moveTo(w * 0.28f, w * 0.52f)
            lineTo(w * 0.44f, w * 0.68f)
            lineTo(w * 0.73f, w * 0.34f)
        }
        drawPath(
            tick,
            NEON_INK,
            style = Stroke(width = w * 0.11f, cap = StrokeCap.Round, join = StrokeJoin.Round),
        )
    }
}

// ---------------------------------------------------------------------------------------------
// Setup panel
// ---------------------------------------------------------------------------------------------

/** The glowing navy surface of the setup panel. */
@Composable
internal fun SetupFrame(content: @Composable ColumnScope.() -> Unit) {
    val shape = RoundedCornerShape(32.s)
    Box(modifier = Modifier.padding(GLOW_MARGIN)) {
        Column(
            modifier =
                Modifier.width(1255.s)
                    .neonGlow(NEON_RIM.copy(alpha = 0.7f), 36.s, 32.s)
                    .neonGlow(Color(0xFF0087FF).copy(alpha = 0.5f), 100.s, 32.s)
                    .clip(shape)
                    .background(NEON_NAVY)
                    .border(3.s, NEON_RIM, shape)
                    .padding(56.s, 56.s, 56.s, 60.s),
            verticalArrangement = Arrangement.spacedBy(28.s),
            horizontalAlignment = Alignment.CenterHorizontally,
            content = content,
        )
    }
}

/**
 * The panel's heading, centred, with [leading] (the music volume) in its top left corner and [corner]
 * (the language switch) in its top right one.
 */
@Composable
internal fun SetupTitle(
    title: String,
    subtitle: String,
    leading: @Composable () -> Unit = {},
    corner: @Composable () -> Unit = {},
) {
    Box(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.align(Alignment.Center),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.s),
        ) {
            NeonText(title, 48.ss, NEON_CYAN, spacing = 4.ss)
            NeonText(subtitle, 22.ss, NEON_SUBTITLE)
        }
        Box(modifier = Modifier.align(Alignment.TopStart)) { leading() }
        Box(modifier = Modifier.align(Alignment.TopEnd)) { corner() }
    }
}

/** The music volume control's height: its buttons, the pill's padding and its border. */
private val MUSIC_VOLUME_HEIGHT = 48.s + 6.s * 2 + 2.s * 2

/**
 * [−] ▮▮▮▯▯ [+]: the music's volume, one bar per step, as many lit as [level], in a pill like the
 * language switch. It is part of whichever panel is up: the setup panel's heading, under the stats while
 * playing, and under game over's buttons. A button with nowhere left to go is dimmed and takes no taps.
 */
@Composable
internal fun MusicVolume(
    label: String,
    downLabel: String,
    upLabel: String,
    level: Int,
    maxLevel: Int,
    onDown: () -> Unit,
    onUp: () -> Unit,
) {
    val pill = RoundedCornerShape(50)
    Row(
        modifier =
            Modifier.offset(z = FLOATING_CARD_Z_OFFSET)
                .clip(pill)
                .background(NEON_INK)
                .border(2.s, NEON_CARD_BORDER, pill)
                .padding(6.s),
        horizontalArrangement = Arrangement.spacedBy(10.s),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        VolumeButton(plus = false, enabled = level > 0, label = "$label: $downLabel", onClick = onDown)
        Row(horizontalArrangement = Arrangement.spacedBy(6.s), verticalAlignment = Alignment.Bottom) {
            for (step in 1..maxLevel) {
                Box(
                    modifier =
                        Modifier.width(12.s)
                            // Rising bars, like a volume meter.
                            .height((14 + 22 * step / maxLevel).s)
                            .clip(RoundedCornerShape(3.s))
                            .background(if (step <= level) NEON_CYAN else NEON_CARD_BORDER),
                )
            }
        }
        VolumeButton(plus = true, enabled = level < maxLevel, label = "$label: $upLabel", onClick = onUp)
    }
}

/** A round − or + button of [MusicVolume], its sign drawn rather than typed so it is the same in every font. */
@Composable
private fun VolumeButton(plus: Boolean, enabled: Boolean, label: String, onClick: () -> Unit) {
    val circle = CircleShape
    Box(
        modifier =
            Modifier.size(48.s)
                .alpha(if (enabled) 1f else DISABLED_CARD_ALPHA)
                .neonClickable(circle, enabled = enabled, label = label, onClick = onClick)
                .background(NEON_CARD_SELECTED),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.size(20.s)) {
            val stroke = size.width * 0.16f
            val mid = size.height / 2
            drawLine(NEON_CYAN, Offset(0f, mid), Offset(size.width, mid), stroke, StrokeCap.Round)
            if (plus) drawLine(NEON_CYAN, Offset(size.width / 2, 0f), Offset(size.width / 2, size.height), stroke, StrokeCap.Round)
        }
    }
}

/**
 * EN | 中文: a small pill with one segment per language, the current one lit. Each language is named
 * in itself, so it can be found whichever one the panel is in.
 */
@Composable
internal fun LanguageSwitch(label: String, options: List<String>, selected: Int, onSelect: (Int) -> Unit) {
    val pill = RoundedCornerShape(50)
    Row(
        modifier =
            Modifier.offset(z = FLOATING_CARD_Z_OFFSET)
                .clip(pill)
                .background(NEON_INK)
                .border(2.s, NEON_CARD_BORDER, pill)
                .padding(6.s),
        horizontalArrangement = Arrangement.spacedBy(4.s),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        options.forEachIndexed { index, option ->
            val on = index == selected
            Box(
                modifier =
                    Modifier.widthIn(min = 84.s)
                        .height(48.s)
                        .neonClickable(pill, enabled = true, label = "$label: $option", onClick = { onSelect(index) })
                        .background(if (on) NEON_CYAN else Color.Transparent)
                        .padding(horizontal = 20.s),
                contentAlignment = Alignment.Center,
            ) {
                NeonText(option, 22.ss, if (on) NEON_INK else NEON_MUTED, spacing = 1.ss)
            }
        }
    }
}

/** "1 THEME": a numbered section heading, left-aligned in the panel. */
@Composable
internal fun StepLabel(step: Int, text: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(14.s),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(modifier = Modifier.size(40.s).clip(CircleShape).background(NEON_RIM), contentAlignment = Alignment.Center) {
            NeonText("$step", 20.ss, Color(0xFF0A0F29))
        }
        NeonText(text, 24.ss, Color.White, spacing = 3.ss)
    }
}

@Composable
internal fun OptionRow(content: @Composable RowScope.() -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(24.s),
        verticalAlignment = Alignment.Top,
        content = content,
    )
}

/**
 * Where a card's picture area sits in its panel, in pixels: the middle and size of the area, and the
 * size of the whole panel. A 3D model that stands in for the picture is placed from it.
 */
internal data class PreviewSlot(val center: Offset, val size: IntSize, val panel: IntSize)

/**
 * A theme to pick: its hero object over the dark vignette, and its name. Selected is a cyan rim and
 * a tick; hover is the system's highlight. The picture is an empty vignette and the card reports where
 * it is through [onSlot], because a 3D model is stood there; there is no flat picture to show first.
 */
@Composable
internal fun RowScope.ThemeCard(
    label: String,
    selected: Boolean,
    onSlot: (PreviewSlot) -> Unit,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(28.s)
    Box(modifier = Modifier.weight(1f)) {
        Column(
            modifier =
                Modifier.fillMaxWidth()
                    .offset(z = FLOATING_CARD_Z_OFFSET)
                    .then(if (selected) Modifier.neonGlow(NEON_CYAN.copy(alpha = 0.55f), 20.s, 28.s) else Modifier)
                    .neonClickable(shape, enabled = true, label = label, onClick = onClick)
                    .background(if (selected) NEON_CARD_SELECTED else NEON_CARD)
                    .border(if (selected) 4.s else 2.s, if (selected) NEON_CYAN else NEON_CARD_BORDER, shape)
                    .padding(10.s, 10.s, 10.s, 18.s),
            verticalArrangement = Arrangement.spacedBy(14.s),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                modifier =
                    Modifier.fillMaxWidth()
                        .height(172.s)
                        .clip(RoundedCornerShape(20.s))
                        .background(
                            Brush.radialGradient(
                                listOf(Color(0xFF24439A), Color(0xFF14275F), Color(0xFF0A1030)),
                            ),
                        )
                        .onGloballyPositioned { area ->
                            val topLeft = area.positionInRoot()
                            onSlot(
                                PreviewSlot(
                                    center = topLeft + Offset(area.size.width / 2f, area.size.height / 2f),
                                    size = area.size,
                                    panel = area.findRootCoordinates().size,
                                ),
                            )
                        },
            )
            NeonText(label, 30.ss, if (selected) NEON_CYAN else Color.White, spacing = 2.ss)
        }
        if (selected) {
            CheckBadge(NEON_CYAN, 44.s, Modifier.align(Alignment.TopEnd).offset(y = (-18).s).offset(z = FLOATING_CARD_Z_OFFSET * 2))
        }
    }
}

/** A difficulty to pick: a preview of the board's layout, its name and how many items it has. */
@Composable
internal fun RowScope.DifficultyCard(difficulty: Difficulty, selected: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(28.s)
    val accent = difficulty.accent
    Box(modifier = Modifier.weight(1f)) {
        Row(
            modifier =
                Modifier.fillMaxWidth()
                    .offset(z = FLOATING_CARD_Z_OFFSET)
                    .then(if (selected) Modifier.neonGlow(accent.copy(alpha = 0.55f), 20.s, 28.s) else Modifier)
                    .neonClickable(shape, enabled = true, label = tr(difficulty.label), onClick = onClick)
                    .background(if (selected) NEON_CARD_SELECTED else NEON_CARD)
                    .border(if (selected) 4.s else 2.s, if (selected) accent else NEON_CARD_BORDER, shape)
                    .padding(24.s, 22.s),
            horizontalArrangement = Arrangement.spacedBy(22.s),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BoardPreview(difficulty, selected)
            Column(verticalArrangement = Arrangement.spacedBy(2.s)) {
                NeonText(tr(difficulty.label), 20.ss, accent, spacing = 3.ss)
                // "4 ITEMS" sit on one baseline: aligned by their boxes, the small word hung below the number.
                Row(horizontalArrangement = Arrangement.spacedBy(10.s)) {
                    NeonText("${difficulty.itemCount}", 64.ss, Color.White, Modifier.alignByBaseline())
                    NeonText(tr(R.string.difficulty_items), 26.ss, if (selected) Color.White else NEON_MUTED, Modifier.alignByBaseline())
                }
            }
        }
        if (selected) {
            CheckBadge(accent, 44.s, Modifier.align(Alignment.TopEnd).offset(y = (-18).s).offset(z = FLOATING_CARD_Z_OFFSET * 2))
        }
    }
}

/** The little board: one dot per item in its slot colour, laid out like the real one. */
@Composable
private fun BoardPreview(difficulty: Difficulty, selected: Boolean) {
    val accent = difficulty.accent
    Column(
        modifier =
            Modifier.size(112.s)
                .clip(RoundedCornerShape(22.s))
                .background(Color(0xFF090D24))
                .border(2.s, accent.copy(alpha = if (selected) 0.9f else 0.4f), RoundedCornerShape(22.s)),
        verticalArrangement = Arrangement.spacedBy(8.s, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        difficulty.pads.chunked(difficulty.columns).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.s)) {
                row.forEach { pad ->
                    Box(
                        modifier =
                            Modifier.size(24.s)
                                .neonGlow(pad.color.copy(alpha = 0.7f), 8.s, 7.s)
                                .clip(RoundedCornerShape(7.s))
                                .background(pad.color),
                    )
                }
            }
        }
    }
}

@Composable
internal fun PlayButton(label: String, enabled: Boolean = true, onClick: () -> Unit) {
    val shape = RoundedCornerShape(18.s)
    Box(
        modifier =
            Modifier.width(380.s)
                .height(110.s)
                .alpha(if (enabled) 1f else DISABLED_CARD_ALPHA)
                .offset(z = FLOATING_CARD_Z_OFFSET)
                .neonGlow(Color(0xFFFF1A3D).copy(alpha = 0.6f), 36.s, 18.s)
                .neonClickable(shape, enabled = enabled, label = label, onClick = onClick)
                .background(Brush.linearGradient(listOf(Color(0xFFFF1A3D), Color(0xFFC70029))))
                .border(2.s, Color(0xFFFF4F63).copy(alpha = 0.6f), shape),
        contentAlignment = Alignment.Center,
    ) {
        NeonText(label, 40.ss, Color.White, spacing = 5.ss)
    }
}

// ---------------------------------------------------------------------------------------------
// Difficulty chip
// ---------------------------------------------------------------------------------------------

/** The chip's size next to the text around it, the same on the stats card and on the game-over card. */
private const val CHIP_SCALE = 0.71f

/** The little board as an icon: one rounded dot per item in its slot colour, laid out like the real one. */
@Composable
private fun DifficultyDots(difficulty: Difficulty, dot: Dp) {
    Column(verticalArrangement = Arrangement.spacedBy(dot / 4), horizontalAlignment = Alignment.CenterHorizontally) {
        difficulty.pads.chunked(difficulty.columns).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(dot / 4)) {
                row.forEach { pad ->
                    Box(modifier = Modifier.size(dot).clip(RoundedCornerShape(dot / 3)).background(pad.color))
                }
            }
        }
    }
}

/** "MEDIUM · 5 ITEMS": the level of the game being played, in its own colour. */
@Composable
private fun DifficultyChip(difficulty: Difficulty, modifier: Modifier = Modifier) {
    val pill = RoundedCornerShape(50)
    val accent = difficulty.accent
    val u = CHIP_SCALE
    Row(
        modifier =
            modifier.offset(z = FLOATING_CARD_Z_OFFSET)
                .neonGlow(accent.copy(alpha = 0.45f), (12 * u).dp, 999.dp)
                .clip(pill)
                .background(NEON_INK)
                .border((2 * u).dp, accent, pill)
                .padding((20 * u).dp, (9 * u).dp),
        horizontalArrangement = Arrangement.spacedBy((12 * u).dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        DifficultyDots(difficulty, (9 * u).dp)
        NeonText(tr(difficulty.label), (24 * u).sp, accent, spacing = (2 * u).sp)
        NeonText(tr(R.string.difficulty_chip_items, difficulty.itemCount), (17 * u).sp, NEON_SUBTITLE, spacing = u.sp)
    }
}

// ---------------------------------------------------------------------------------------------
// Stats panel
// ---------------------------------------------------------------------------------------------

/** The width of the stats panel, which the volume uses to stand it beside the board. */
internal val STATS_PANEL_WIDTH = 306.b + GLOW_MARGIN * 2

/** Its height: the card, the button and the music volume under it, and the glow margins. */
internal val STATS_PANEL_HEIGHT = 267.b + 14.b + 56.b + 14.b + MUSIC_VOLUME_HEIGHT + GLOW_MARGIN * 2

/**
 * What the player is playing and its best streak, on a glowing card, with the way back to the menu
 * under it and [musicVolume] under that. [goldGlow] lights the best streak's box brighter, for the last
 * milestone's celebration.
 */
@Composable
internal fun StatsCard(
    difficulty: Difficulty,
    bestStreak: String,
    goldGlow: Boolean,
    onMenu: () -> Unit,
    musicVolume: @Composable () -> Unit,
) {
    val shape = RoundedCornerShape(16.b)
    Column(
        modifier = Modifier.padding(GLOW_MARGIN),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.b),
    ) {
        Column(
            modifier =
                Modifier.width(306.b)
                    .neonGlow(NEON_RIM.copy(alpha = 0.8f), 18.b, 16.b)
                    .neonGlow(Color(0xFF0088FF).copy(alpha = 0.6f), 50.b, 16.b)
                    .clip(shape)
                    .background(
                        Brush.radialGradient(
                            listOf(Color(0xFF1B3AB0), Color(0xFF0C2199), Color(0xFF050D33)),
                        ),
                    )
                    .border(2.b, NEON_RIM, shape)
                    .padding(40.b, 32.b),
            verticalArrangement = Arrangement.spacedBy(20.b),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            DifficultyChip(difficulty)
            ScoreSection(tr(R.string.best_streak), bestStreak, Color(0xFFFFCC00), strong = goldGlow)
        }
        ToneButton(
            label = tr(R.string.back_to_menu),
            tone = ActionTone.Menu,
            textSize = 22.bs,
            corner = 12.b,
            modifier = Modifier.width(306.b).height(56.b),
            onClick = onMenu,
        )
        musicVolume()
    }
}

@Composable
private fun ScoreSection(label: String, value: String, rim: Color, strong: Boolean) {
    val box = RoundedCornerShape(12.b)
    Column(
        modifier = Modifier.width(222.b),
        verticalArrangement = Arrangement.spacedBy(12.b),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        NeonText(label, 20.bs, NEON_CYAN, spacing = 2.bs)
        Box(
            modifier =
                Modifier.fillMaxWidth()
                    .height(1.dp)
                    .neonGlow(NEON_RIM, 6.b, 0.dp)
                    .background(NEON_RIM),
        )
        Box(
            modifier =
                Modifier.fillMaxWidth()
                    .height(90.b)
                    .offset(z = FLOATING_CARD_Z_OFFSET)
                    .neonGlow(rim.copy(alpha = if (strong) 1f else 0.8f), if (strong) 36.b else 14.b, 12.b)
                    .neonGlow(rim.copy(alpha = if (strong) 0.8f else 0.4f), 40.b, 12.b)
                    .clip(box)
                    .background(Color(0xB30A0F32))
                    .border(2.b, rim, box),
            contentAlignment = Alignment.Center,
        ) {
            NeonText(value, 56.bs, rim)
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Game over
// ---------------------------------------------------------------------------------------------

/** The game-over card's design pixels to dp. */
private const val OVER_SCALE = 0.6f
private val Int.g: Dp get() = (this * OVER_SCALE).dp
private val Int.gs: TextUnit get() = (this * OVER_SCALE).sp

/** Seconds into the card before the NEW BEST sticker pops on, and how long its pop takes. */
private const val STICKER_DELAY = 0.35f
private const val STICKER_POP = 0.35f

/**
 * "GAME OVER": the level, this game's streak and the best one, the two ways on and [musicVolume] under
 * them. With [newBest] the best streak's box glows brighter and a NEW BEST! sticker pops onto its corner.
 *
 * It opens where the setup panel does, under the title, so it is kept no taller than that panel: the
 * buttons and the gaps are a little tighter than the design's to make room for the music volume.
 */
@Composable
internal fun GameOverCard(
    difficulty: Difficulty,
    current: String,
    best: String,
    newBest: Boolean,
    onReplay: () -> Unit,
    onMenu: () -> Unit,
    musicVolume: @Composable () -> Unit,
) {
    val shape = RoundedCornerShape(36.g)
    Box(modifier = Modifier.padding(GLOW_MARGIN)) {
        Column(
            modifier =
                Modifier.width(700.g)
                    .neonGlow(NEON_RIM.copy(alpha = 0.7f), 36.g, 36.g)
                    .neonGlow(Color(0xFF0087FF).copy(alpha = 0.5f), 100.g, 36.g)
                    .clip(shape)
                    .background(NEON_NAVY)
                    .border(3.g, NEON_RIM, shape)
                    .padding(65.g, 55.g, 65.g, 50.g),
            verticalArrangement = Arrangement.spacedBy(24.g),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(modifier = Modifier.offset(z = FLOATING_CARD_Z_OFFSET), horizontalArrangement = Arrangement.spacedBy(24.g)) {
                NeonText(tr(R.string.game_over_first), 84.gs, Color(0xFFFF3355), spacing = 4.gs, shadow = Shadow(Color(0xFFFF3355).copy(alpha = 0.7f), Offset.Zero, 24f))
                NeonText(tr(R.string.game_over_second), 84.gs, Color(0xFF33AAFF), spacing = 4.gs, shadow = Shadow(Color(0xFF33AAFF).copy(alpha = 0.7f), Offset.Zero, 24f))
            }
            DifficultyChip(difficulty)
            // With the sticker the row gets a little room under it, so the sticker's lower half clears Replay.
            Row(
                modifier = Modifier.padding(bottom = if (newBest) 10.g else 0.g),
                horizontalArrangement = Arrangement.spacedBy(29.g),
            ) {
                StreakBox(tr(R.string.current_streak), current, Color(0xFFE8E8FF), strong = false, newBest = false)
                StreakBox(tr(R.string.best_streak), best, Color(0xFFFFCC00), strong = newBest, newBest = newBest)
            }
            Column(verticalArrangement = Arrangement.spacedBy(20.g)) {
                ToneButton(tr(R.string.replay), ActionTone.Blue, 40.gs, 20.g, Modifier.fillMaxWidth().height(112.g), onClick = onReplay)
                ToneButton(tr(R.string.back_to_menu), ActionTone.Menu, 36.gs, 20.g, Modifier.fillMaxWidth().height(112.g), onClick = onMenu)
            }
            musicVolume()
        }
    }
}

/** A labelled streak number in its own lit box; the best one can carry the NEW BEST! sticker. */
@Composable
private fun StreakBox(label: String, value: String, rim: Color, strong: Boolean, newBest: Boolean) {
    val box = RoundedCornerShape(24.g)
    Column(
        modifier = Modifier.width(272.g),
        verticalArrangement = Arrangement.spacedBy(19.g),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        NeonText(label, 24.gs, NEON_CYAN, spacing = 1.gs)
        Box {
            Box(
                modifier =
                    Modifier.fillMaxWidth()
                        .height(158.g)
                        .offset(z = FLOATING_CARD_Z_OFFSET)
                        .neonGlow(rim.copy(alpha = if (strong) 1f else 0.8f), if (strong) 36.g else 14.g, 24.g)
                        .neonGlow(rim.copy(alpha = if (strong) 0.8f else 0.4f), 40.g, 24.g)
                        .clip(box)
                        .background(Color(0xB30A0F32))
                        .border(3.g, rim, box),
                contentAlignment = Alignment.Center,
            ) {
                NeonText(value, 110.gs, Color.White)
            }
            if (newBest) {
                NewBestSticker(modifier = Modifier.align(Alignment.BottomEnd).offset(x = 15.g + STICKER_MARGIN, y = 30.g + STICKER_MARGIN))
            }
        }
    }
}

/** Room kept clear around the sticker, so what it draws past its pill (its tilt, its glow) is not cut. */
private val STICKER_MARGIN = 28.g

/**
 * The gold NEW BEST! sticker, tilted, standing out from the card, popping on with a soft bounce. It floats
 * in its own layer, which is cut at its edges: so the pill sits inside a transparent margin, and the
 * tilt (which takes the pill's corners past its straight bounds) and the glow have room and are not cut.
 */
@Composable
private fun NewBestSticker(modifier: Modifier = Modifier) {
    val time = rememberElapsedSeconds()
    val pill = RoundedCornerShape(50)
    Box(
        modifier =
            // A little in front of the box it is stuck on (which floats at one step), not a whole step further.
            modifier.offset(z = FLOATING_CARD_Z_OFFSET * 1.4f)
                .graphicsLayer {
                    val t = ((time.floatValue - STICKER_DELAY) / STICKER_POP).coerceIn(0f, 1f)
                    // Past full size at 60%, then settling back to it.
                    val pop = if (t < 0.6f) 1.2f * (t / 0.6f) else 1.2f - 0.2f * ((t - 0.6f) / 0.4f)
                    scaleX = pop
                    scaleY = pop
                    rotationZ = 6f
                }
                .padding(STICKER_MARGIN),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier =
                Modifier.neonGlow(NEON_GOLD.copy(alpha = 0.6f), 16.g, 999.dp)
                    .clip(pill)
                    .background(Brush.verticalGradient(listOf(Color(0xFFFFD84A), Color(0xFFFF9F1A))))
                    .border(2.g, Color.White.copy(alpha = 0.4f), pill)
                    .padding(30.g, 16.g),
            contentAlignment = Alignment.Center,
        ) {
            NeonText(tr(R.string.new_best), 26.gs, Color(0xFF4A2400), spacing = 1.gs)
        }
    }
}

/** Seconds since this composable entered the composition, ticking once a frame; read it in a draw/layer lambda. */
@Composable
private fun rememberElapsedSeconds(): MutableFloatState {
    val time = remember { mutableFloatStateOf(0f) }
    LaunchedEffect(Unit) {
        val start = withFrameNanos { it }
        while (true) withFrameNanos { time.floatValue = (it - start) / 1_000_000_000f }
    }
    return time
}

// ---------------------------------------------------------------------------------------------
// Round number
// ---------------------------------------------------------------------------------------------

/** The big white number that announces a round in front of the board; [alpha] is read as it draws. */
@Composable
internal fun RoundNumber(round: Int, alpha: () -> Float) {
    Box(modifier = Modifier.padding(GLOW_MARGIN).graphicsLayer { this.alpha = alpha() }) {
        NeonText(
            text = "$round",
            size = 240.sp,
            color = Color.White,
            shadow = Shadow(NEON_RIM.copy(alpha = 0.9f), Offset.Zero, 48f),
        )
    }
}

// ---------------------------------------------------------------------------------------------
// Entrances
// ---------------------------------------------------------------------------------------------

/** How long a panel takes to pop in, in milliseconds. */
private const val POP_IN_MS = 380f

/** Slow in at the start, past the end and back: the overshoot of a soft pop. */
private fun easeOutBack(t: Float): Float {
    val c1 = 1.70158f
    val c3 = c1 + 1f
    val x = t - 1f
    return 1f + c3 * x * x * x + c1 * x * x
}

/** How long a panel takes to fade out, in milliseconds. */
internal const val POP_OUT_MS = 200L

/**
 * How long a panel's entity stays on after it was told to go, so it fades out first and is switched off
 * only once it has drawn nothing: a panel keeps the last picture it drew, and switched off mid-fade it
 * would show that picture, half faded, the next time it is switched on.
 */
internal const val POP_OFF_LINGER_MS = POP_OUT_MS + 120L

/**
 * A panel's entrance, the same pop the title's letters have: when [visible] turns true the content
 * grows from a little smaller than itself, past its size and back, while it fades in, after waiting
 * [enterDelayMs] (not the first time, so the first screen does not wait). When it turns false the
 * content fades out and shrinks a little. It is always drawn as nothing when it is not visible, so what
 * a panel holds between its appearances is a transparent picture.
 */
@Composable
internal fun PopIn(visible: Boolean, enterDelayMs: Long = 0L, content: @Composable () -> Unit) {
    val progress = remember { mutableFloatStateOf(0f) }
    val leaving = remember { mutableStateOf(true) }
    val firstRun = remember { booleanArrayOf(true) }
    LaunchedEffect(visible) {
        val wait = if (firstRun[0]) 0L else enterDelayMs
        firstRun[0] = false
        if (!visible) {
            leaving.value = true
            val from = progress.floatValue
            if (from > 0f) {
                val start = withFrameNanos { it }
                while (progress.floatValue > 0f) {
                    withFrameNanos { now ->
                        progress.floatValue = (from * (1f - (now - start) / 1_000_000f / POP_OUT_MS)).coerceIn(0f, 1f)
                    }
                }
            }
            return@LaunchedEffect
        }
        leaving.value = false
        progress.floatValue = 0f
        if (wait > 0L) delay(wait)
        val start = withFrameNanos { it }
        while (progress.floatValue < 1f) {
            withFrameNanos { now -> progress.floatValue = ((now - start) / 1_000_000f / POP_IN_MS).coerceIn(0f, 1f) }
        }
    }
    Box(
        modifier =
            Modifier.graphicsLayer {
                val p = progress.floatValue
                if (leaving.value) {
                    val scale = 0.9f + 0.1f * p
                    scaleX = scale
                    scaleY = scale
                    alpha = p
                } else {
                    val scale = 0.8f + 0.2f * easeOutBack(p)
                    scaleX = scale
                    scaleY = scale
                    alpha = minOf(1f, p * 3f)
                }
            },
    ) {
        content()
    }
}

// ---------------------------------------------------------------------------------------------
// Action buttons
// ---------------------------------------------------------------------------------------------

/** What a button is made of: a gradient, a rim and how much glow it throws. */
internal enum class ActionTone(val top: Color, val bottom: Color, val rim: Color, val glow: Color, val glowAlpha: Float) {
    Blue(Color(0xFF1470FF), Color(0xFF0048D0), Color(0x803C82FF), Color(0xFF0066FF), 0.6f),
    Menu(Color(0xFF1B2A6B), Color(0xFF16215C), Color(0xFF2F6FD0), Color(0xFF1E6BFF), 0.25f),
}

/**
 * A glowing button. It floats forward off its panel ([FLOATING_CARD_Z_OFFSET]); a disabled one is
 * dimmed and takes neither hover nor taps. Its size comes from [modifier].
 */
@Composable
internal fun ToneButton(
    label: String,
    tone: ActionTone,
    textSize: TextUnit,
    corner: Dp,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(corner)
    Box(
        modifier =
            modifier.alpha(if (enabled) 1f else DISABLED_CARD_ALPHA)
                .offset(z = FLOATING_CARD_Z_OFFSET)
                .neonGlow(tone.glow.copy(alpha = tone.glowAlpha), 14.dp, corner)
                .neonGlow(tone.glow.copy(alpha = tone.glowAlpha * 0.6f), 36.dp, corner)
                .neonClickable(shape, enabled = enabled, label = label, onClick = onClick)
                .background(Brush.verticalGradient(listOf(tone.top, tone.bottom)))
                .border(2.dp, tone.rim, shape),
        contentAlignment = Alignment.Center,
    ) {
        NeonText(label.uppercase(), textSize, Color.White, spacing = textSize * 0.08f)
    }
}

// ---------------------------------------------------------------------------------------------
// Milestone tag
// ---------------------------------------------------------------------------------------------

/** The size the tag panel needs, glow included: the widest tag plus its margin. */
internal val MILESTONE_PANEL_WIDTH = 1000.t + GLOW_MARGIN * 2

/** The tag's animation, in seconds: pops in, floats, floats up and away. */
internal const val TAG_IN_END = 0.35f
internal const val TAG_OUT_START = 1.9f
internal const val TAG_END = 2.2f

/**
 * One tier's name tag: the crown (last tier only), the stars, the round chip and the tag itself,
 * [time] seconds into its animation. It pops in from nothing past full size with a soft bounce while
 * the stars fill one by one, floats a little while it is held, then rises and fades out.
 */
@Composable
internal fun MilestoneTagView(tier: Int, rounds: Int, time: Float) {
    val starsLit = if (time >= TAG_IN_END) tier else kotlin.math.ceil(tier * (time / TAG_IN_END)).toInt()
    val popScale = when {
        time < 0.2f -> 1.15f * (time / 0.2f)
        time < TAG_IN_END -> 1.15f - 0.15f * ((time - 0.2f) / (TAG_IN_END - 0.2f))
        else -> 1f
    }
    val outProgress = ((time - TAG_OUT_START) / (TAG_END - TAG_OUT_START)).coerceIn(0f, 1f)
    val float = if (time in TAG_IN_END..TAG_OUT_START) sin((time - TAG_IN_END) * 2f * PI.toFloat() / 1.2f) * 6f else 0f
    val palette = tierPalette(tier)
    val accent = tierAccent(tier)
    val pill = RoundedCornerShape(50)
    val localDensity = LocalDensity.current
    Column(
        modifier =
            Modifier.padding(GLOW_MARGIN)
                .padding(24.t)
                .graphicsLayer {
                    scaleX = popScale
                    scaleY = popScale
                    alpha = minOf(1f, time / 0.15f) * (1f - outProgress)
                    translationY = (float - outProgress * 60f) * density
                },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.t),
    ) {
        if (tier >= MILESTONE_TIERS) {
            Image(
                painter = androidx.compose.ui.res.painterResource(R.drawable.milestone_crown),
                contentDescription = null,
                modifier = Modifier.width(96.t).height(64.t),
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.t)) {
            repeat(MILESTONE_TIERS) { StarIcon(lit = it < starsLit, size = 34.t) }
        }
        Box(
            modifier =
                Modifier.clip(pill)
                    .background(NEON_INK)
                    .border(2.t, accent, pill)
                    .padding(22.t, 8.t),
        ) {
            NeonText(tr(R.string.milestone_round, rounds), 22.ts, accent, spacing = 4.ts)
        }
        Box(
            modifier =
                Modifier.padding(bottom = 10.t)
                    .neonGlow(palette.glow.copy(alpha = 0.65f), 60.t, 999.dp)
                    .drawBehind {
                        drawRoundRect(
                            color = palette.dark,
                            topLeft = Offset(0f, 10.t.toPx()),
                            size = size,
                            cornerRadius = CornerRadius(size.height / 2),
                        )
                    }
                    .clip(pill)
                    .background(
                        if (palette.rainbow) Brush.horizontalGradient(RAINBOW)
                        else Brush.verticalGradient(listOf(palette.top, palette.bottom)),
                    )
                    .border(4.t, Color.White.copy(alpha = 0.55f), pill)
                    .padding(64.t, 22.t, 64.t, 30.t),
            contentAlignment = Alignment.Center,
        ) {
            NeonText(
                text = tr(milestoneName(tier)),
                size = 84.ts,
                color = Color.White,
                spacing = 2.ts,
                shadow = Shadow(
                    color = palette.dark.copy(alpha = 0.9f),
                    offset = Offset(0f, with(localDensity) { 5.t.toPx() }),
                    blurRadius = 0f,
                ),
            )
        }
    }
}

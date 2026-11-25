package com.pico.theelectricfactory.vibelab.content

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/*
 * The effects that play around the board for each milestone tier. They are drawn on one flat canvas
 * from a clock, with the pieces' paths worked out from a seeded random, so a celebration looks the
 * same every time it is replayed and nothing is kept between frames.
 *
 * Tier 1: confetti bursts from the board's centre in the board's colours.
 * Tier 2: a light chase, speed streaks racing clockwise round the board.
 * Tier 3: three firework bursts, left, right and top.
 * Tier 4: a ring of sparkles orbiting the board.
 * Tier 5: gold and rainbow confetti raining down.
 *
 * Nothing flashes: every piece fades smoothly, in line with the design's comfort rule.
 */

/** The canvas the effects are drawn on; the volume stands this panel behind the pads. */
internal val FX_WIDTH = 1000.dp
internal val FX_HEIGHT = 760.dp

private val FX_DURATION = floatArrayOf(2.0f, 2.2f, 2.5f, 2.5f, 3.0f)

/** How long a tier's effects play, in seconds: the game keeps the celebration up that long. */
internal fun celebrationSeconds(tier: Int): Float = FX_DURATION[(tier - 1).coerceIn(0, 4)]

/** The longest of them: the celebration clock runs this far, whatever the tier. */
internal val FX_END: Float = FX_DURATION.max()
private val GOLD = Color(0xFFFFC21A)
private val RAINBOW_CONFETTI = listOf(Color(0xFFFFC21A), Color(0xFF22E07A), Color(0xFF3FA9FF), Color(0xFFFF3D7F), Color(0xFFA65BFF))
private const val GRAVITY = 520f

/** One piece: where it starts (in dp from the centre), where it heads, how fast, and how long it waits. */
private class Piece(
    val x: Float,
    val y: Float,
    val angle: Float,
    val speed: Float,
    val spin: Float,
    val size: Float,
    val delay: Float,
    val color: Color,
)

private fun pieces(tier: Int, random: Random): List<Piece> {
    fun any(from: Float, to: Float) = from + random.nextFloat() * (to - from)
    return when (tier) {
        1 -> List(70) {
            Piece(0f, 0f, any(0f, 2 * PI.toFloat()), any(260f, 620f), any(-400f, 400f), any(8f, 14f), 0f, Pad.entries.random(random).color)
        }
        3 -> BURST_CENTRES.flatMapIndexed { index, (x, y) ->
            List(42) {
                Piece(x, y, any(0f, 2 * PI.toFloat()), any(120f, 300f), 0f, any(4f, 7f), index * 0.5f, RAINBOW_CONFETTI.random(random))
            }
        }
        5 -> List(130) {
            Piece(any(-500f, 500f), any(-520f, -380f), PI.toFloat() / 2, any(240f, 420f), any(-300f, 300f), any(9f, 15f), any(0f, 1.2f), RAINBOW_CONFETTI.random(random))
        }
        else -> emptyList()
    }
}

private val BURST_CENTRES = listOf(-300f to -40f, 300f to -40f, 0f to -250f)

@Composable
internal fun CelebrationFx(tier: Int, serial: Int, time: Float) {
    val pieces = remember(serial) { pieces(tier, Random(serial)) }
    Canvas(modifier = Modifier.size(FX_WIDTH, FX_HEIGHT)) {
        val fade = (1f - time / celebrationSeconds(tier)).coerceIn(0f, 1f)
        when (tier) {
            1 -> confetti(pieces, time, fade, gravity = true)
            2 -> chase(time, fade)
            3 -> fireworks(pieces, time)
            4 -> sparkleRing(time, fade)
            else -> confetti(pieces, time, fade = minOf(1f, fade * 2f), gravity = false)
        }
    }
}

private fun DrawScope.confetti(pieces: List<Piece>, time: Float, fade: Float, gravity: Boolean) {
    val unit = density
    val centre = Offset(size.width / 2f, size.height / 2f)
    pieces.forEach { piece ->
        val t = time - piece.delay
        if (t <= 0f) return@forEach
        val dx = cos(piece.angle) * piece.speed * t
        val dy = sin(piece.angle) * piece.speed * t + if (gravity) GRAVITY * t * t / 2f else 0f
        val at = Offset(centre.x + (piece.x + dx) * unit, centre.y + (piece.y + dy) * unit)
        rotate(piece.spin * t, pivot = at) {
            drawRect(piece.color.copy(alpha = fade), topLeft = at - Offset(piece.size * unit / 2, piece.size * unit / 4), size = Size(piece.size * unit, piece.size * unit / 2))
        }
    }
}

/** Streaks racing clockwise round the board, each with a fading tail. */
private fun DrawScope.chase(time: Float, fade: Float) {
    val unit = density
    val centre = Offset(size.width / 2f, size.height / 2f)
    val streaks = 8
    repeat(streaks) { k ->
        val head = time * 2f * PI.toFloat() * 1.1f + k * 2f * PI.toFloat() / streaks
        repeat(10) { step ->
            val a = head - step * 0.045f
            val alpha = fade * (1f - step / 10f)
            val from = Offset(centre.x + cos(a) * 330f * unit, centre.y + sin(a) * 260f * unit)
            val b = a - 0.04f
            val to = Offset(centre.x + cos(b) * 330f * unit, centre.y + sin(b) * 260f * unit)
            drawLine(Pad.entries[k % 4].color.copy(alpha = alpha), from, to, strokeWidth = (9f - step * 0.6f) * unit, cap = StrokeCap.Round)
        }
    }
}

private fun DrawScope.fireworks(pieces: List<Piece>, time: Float) {
    val unit = density
    val centre = Offset(size.width / 2f, size.height / 2f)
    pieces.forEach { piece ->
        val t = time - piece.delay
        if (t <= 0f || t > 1.3f) return@forEach
        val travel = piece.speed * (t - t * t * 0.3f)
        val at = Offset(
            centre.x + (piece.x + cos(piece.angle) * travel) * unit,
            centre.y + (piece.y + sin(piece.angle) * travel + GRAVITY * 0.25f * t * t) * unit,
        )
        val alpha = (1f - t / 1.3f).coerceIn(0f, 1f)
        drawCircle(piece.color.copy(alpha = alpha), radius = piece.size * unit * (1f - t / 2f), center = at)
    }
}

private fun DrawScope.sparkleRing(time: Float, fade: Float) {
    val unit = density
    val centre = Offset(size.width / 2f, size.height / 2f)
    val count = 28
    repeat(count) { k ->
        val a = time * 2f * PI.toFloat() * 0.45f + k * 2f * PI.toFloat() / count
        val at = Offset(centre.x + cos(a) * 340f * unit, centre.y + sin(a) * 270f * unit)
        // Each sparkle swells and shrinks on its own beat, slowly enough to stay gentle.
        val twinkle = 0.5f + 0.5f * abs(sin(time * 2.2f + k))
        val radius = (5f + 6f * twinkle) * unit
        val colour = RAINBOW_CONFETTI[k % RAINBOW_CONFETTI.size].copy(alpha = fade * (0.55f + 0.45f * twinkle))
        drawLine(colour, at - Offset(radius, 0f), at + Offset(radius, 0f), strokeWidth = 2.5f * unit, cap = StrokeCap.Round)
        drawLine(colour, at - Offset(0f, radius), at + Offset(0f, radius), strokeWidth = 2.5f * unit, cap = StrokeCap.Round)
        drawCircle(colour, radius = radius * 0.35f, center = at)
    }
}

package com.pico.theelectricfactory.vibelab.content

import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.pico.spatial.ui.foundation.hover.spatialHoverEffect
import com.pico.spatial.ui.foundation.hover.tween

/*
 * What every tappable thing on the panels shares: how far it floats off its panel, how it looks when
 * switched off, and how it answers the gaze. The panels themselves are drawn in `NeonStyle.kt`.
 */

/** Real depth: a tappable sits this far proud of its panel's surface. */
internal val FLOATING_CARD_Z_OFFSET = 16.dp

/** A tappable that is switched off (the game is not running) stays visible but clearly inert. */
internal const val DISABLED_CARD_ALPHA = 0.4f

/**
 * The gaze highlight of everything tappable on a panel. The system's own highlight fades in slowly and
 * its timing cannot be set, so the target also grows a little, on our timing: at once when it is looked
 * at ([HOVER_IN_MS]), a bit more gently when the gaze leaves ([HOVER_OUT_MS]). That tells at a glance
 * what is being looked at, while the highlight is still fading in.
 *
 * Both run outside the app process, so every interactor (ray, hand, eye) triggers them.
 */
internal fun Modifier.panelHoverEffect(): Modifier =
    spatialHoverEffect().spatialHoverEffect { context ->
        animation(tween(durationMillis = if (context.isActive) HOVER_IN_MS else HOVER_OUT_MS)) {
            scale(if (context.isActive) HOVER_SCALE else 1f)
        }
    }

/** How much a tappable grows while looked at. */
private const val HOVER_SCALE = 1.05f

/** Milliseconds to grow when the gaze lands, and to settle back when it leaves. */
private const val HOVER_IN_MS = 60
private const val HOVER_OUT_MS = 150

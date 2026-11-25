package com.pico.theelectricfactory.vibelab.content

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChangedBy
import kotlinx.coroutines.flow.filterNotNull

/**
 * The round's number, big and white in front of the board: fades in, holds briefly, fades out. It is
 * the only place the round shows.
 *
 * Between announcements the number is still there, fully transparent, and the panel is never empty.
 * An empty panel has no size, and a panel with no size is not drawn again: it keeps the last picture
 * it drew, so the last number was still on it when the next round switched it on, and showed for a
 * moment before the new one was drawn over it. A transparent number keeps the panel the size of a
 * number, so what it holds is always what was last drawn: nothing.
 *
 * Content only — the look comes from `NeonStyle.kt`.
 */
@Composable
internal fun RoundBannerPanel(banner: RoundBanner?) {
    // The number on the panel and its opacity are kept apart from the banner: the number is only
    // changed while it is fully transparent, and has been drawn before it starts to fade in. And it is
    // left alone when the banner goes away, so the fade-out always runs to its end on the same number.
    val shown = remember { mutableIntStateOf(PLACEHOLDER_ROUND) }
    val alpha = remember { mutableFloatStateOf(0f) }
    val current = rememberUpdatedState(banner)
    LaunchedEffect(Unit) {
        snapshotFlow { current.value }.filterNotNull().distinctUntilChangedBy { it.serial }.collectLatest { announced ->
            alpha.floatValue = 0f
            // Let the transparent state reach the panel, change the number, and let it be drawn, all unseen.
            repeat(SETTLE_FRAMES) { withFrameNanos { } }
            shown.intValue = announced.round
            repeat(SETTLE_FRAMES) { withFrameNanos { } }
            val start = withFrameNanos { it }
            while (true) {
                val ms = (withFrameNanos { it } - start) / 1_000_000f
                alpha.floatValue = when {
                    ms < ROUND_BANNER_IN_MS -> ms / ROUND_BANNER_IN_MS
                    ms < ROUND_BANNER_IN_MS + ROUND_BANNER_HOLD_MS -> 1f
                    else -> 1f - (ms - ROUND_BANNER_IN_MS - ROUND_BANNER_HOLD_MS) / ROUND_BANNER_OUT_MS
                }.coerceIn(0f, 1f)
                if (ms >= ROUND_BANNER_IN_MS + ROUND_BANNER_HOLD_MS + ROUND_BANNER_OUT_MS) break
            }
            alpha.floatValue = 0f
        }
    }
    // The panel is never empty: it keeps a number's size, transparent between announcements.
    RoundNumber(shown.intValue) { alpha.floatValue }
}

/** Frames the number waits, transparent, for the panel to draw the change before it is shown. */
private const val SETTLE_FRAMES = 2

/** The number the panel holds, invisible, before the first announcement. */
private const val PLACEHOLDER_ROUND = 0

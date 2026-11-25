package com.pico.theelectricfactory.vibelab.content

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos

/**
 * Seconds since the celebration [serial] began, ticking once a frame. The tag and the effects around
 * the board both read it, so they stay in step; a new celebration (a new [serial]) starts it over.
 */
@Composable
internal fun rememberMilestoneTime(serial: Int): Float {
    var time by remember(serial) { mutableFloatStateOf(0f) }
    LaunchedEffect(serial) {
        val start = withFrameNanos { it }
        // Past the tag's own end its view is invisible, and the effects run on to theirs.
        while (time < maxOf(TAG_END, FX_END)) {
            withFrameNanos { time = (it - start) / 1_000_000_000f }
        }
    }
    return time
}

/**
 * The milestone's name tag, floating above the board for the length of its animation. Nothing is
 * drawn between celebrations.
 *
 * Content only — the look comes from `NeonStyle.kt`.
 */
@Composable
internal fun MilestoneTagPanel(milestone: Milestone?) {
    if (milestone == null) return
    MilestoneTagView(milestone.tier, milestone.rounds, rememberMilestoneTime(milestone.serial))
}

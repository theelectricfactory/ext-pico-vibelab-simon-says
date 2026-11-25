package com.pico.theelectricfactory.vibelab.content

import androidx.compose.runtime.Composable

/**
 * The effects around the board while a milestone is celebrated, one per tier. A flat panel standing
 * behind the pads, so the pads stay in front of it and stay tappable.
 *
 * Content only — the look comes from `CelebrationFx.kt`.
 */
@Composable
internal fun CelebrationPanel(milestone: Milestone?) {
    if (milestone == null) return
    CelebrationFx(milestone.tier, milestone.serial, rememberMilestoneTime(milestone.serial))
}

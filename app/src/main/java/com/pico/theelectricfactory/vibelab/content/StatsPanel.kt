package com.pico.theelectricfactory.vibelab.content

import androidx.compose.runtime.Composable

/**
 * What stands left of the board while a game is on: the level being played, its best streak, the way
 * back to the menu and the music's volume. Nothing here counts the game as it goes; the round shows up on its own in
 * front of the board, and the milestones as their tags.
 *
 * Content only — the look comes from `NeonStyle.kt`.
 */
@Composable
internal fun StatsPanel(
    difficulty: Difficulty,
    bestStreak: Int,
    celebrating: Milestone?,
    onMenu: () -> Unit,
    musicLevel: Int,
    onMusicDown: () -> Unit,
    onMusicUp: () -> Unit,
) {
    StatsCard(
        difficulty = difficulty,
        bestStreak = "$bestStreak",
        // The last tier's celebration makes the best streak's box glow gold.
        goldGlow = celebrating?.tier == MILESTONE_TIERS,
        onMenu = onMenu,
        musicVolume = { MusicVolumeControl(musicLevel, onMusicDown, onMusicUp) },
    )
}

package com.pico.theelectricfactory.vibelab.content

import androidx.compose.runtime.Composable

/**
 * The game-over panel, in the setup panel's place: the level, this game's streak and the best one,
 * with Replay (same setup), Back to menu and the music's volume. It is always composed, and drawn as nothing unless the game
 * is over, so its entrance starts over every time and never leaves an old picture behind.
 *
 * Content only — the look comes from `NeonStyle.kt`.
 */
@Composable
internal fun GameOverPanel(
    show: Boolean,
    difficulty: Difficulty,
    streak: Int,
    bestStreak: Int,
    newBest: Boolean,
    onReplay: () -> Unit,
    onMenu: () -> Unit,
    musicLevel: Int,
    onMusicDown: () -> Unit,
    onMusicUp: () -> Unit,
) {
    // It comes in once the setup panel, in the same place, has faded out.
    PopIn(visible = show, enterDelayMs = POP_OUT_MS + 60L) {
        GameOverCard(
            difficulty = difficulty,
            current = "$streak",
            best = "$bestStreak",
            newBest = newBest,
            onReplay = onReplay,
            onMenu = onMenu,
            musicVolume = { MusicVolumeControl(musicLevel, onMusicDown, onMusicUp) },
        )
    }
}

package com.pico.theelectricfactory.vibelab.content

import androidx.compose.runtime.Composable
import com.pico.theelectricfactory.vibelab.R

/**
 * The music's volume control, with its labels, as the setup, stats and game-over panels each carry it:
 * one of them is always up, so the volume can always be changed.
 *
 * Content only — the look comes from `NeonStyle.kt`.
 */
@Composable
internal fun MusicVolumeControl(level: Int, onDown: () -> Unit, onUp: () -> Unit) {
    MusicVolume(
        label = tr(R.string.music_volume),
        downLabel = tr(R.string.music_volume_down),
        upLabel = tr(R.string.music_volume_up),
        level = level,
        maxLevel = BackgroundMusic.MAX_LEVEL,
        onDown = onDown,
        onUp = onUp,
    )
}

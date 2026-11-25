package com.pico.theelectricfactory.vibelab.content

import androidx.compose.runtime.Composable
import com.pico.theelectricfactory.vibelab.R

/**
 * "Choose your game": the theme, the difficulty and PLAY. It opens by itself whenever no game is
 * running, and PLAY is the only way a game starts. The music's volume and the interface's language are
 * set here too, in the heading's two corners.
 *
 * Content only — the look comes from `NeonStyle.kt`.
 */
@Composable
internal fun SetupPanel(
    theme: GameTheme,
    difficulty: Difficulty,
    onTheme: (GameTheme) -> Unit,
    onDifficulty: (Difficulty) -> Unit,
    onPlay: () -> Unit,
    ready: Boolean,
    onPreviewSlot: (GameTheme, PreviewSlot) -> Unit,
    language: AppLanguage,
    onLanguage: (AppLanguage) -> Unit,
    musicLevel: Int,
    onMusicDown: () -> Unit,
    onMusicUp: () -> Unit,
) {
    SetupFrame {
        SetupTitle(
            title = tr(R.string.setup_title),
            subtitle = tr(R.string.setup_subtitle),
            leading = { MusicVolumeControl(musicLevel, onMusicDown, onMusicUp) },
        ) {
            LanguageSwitch(
                label = tr(R.string.language_switch),
                options = AppLanguage.entries.map { tr(it.nameRes) },
                selected = language.ordinal,
                onSelect = { onLanguage(AppLanguage.entries[it]) },
            )
        }
        StepLabel(1, tr(R.string.setup_step_theme))
        OptionRow {
            GameTheme.entries.forEach { option ->
                ThemeCard(
                    label = tr(option.label),
                    selected = option == theme,
                    onSlot = { slot -> onPreviewSlot(option, slot) },
                    onClick = { onTheme(option) },
                )
            }
        }
        StepLabel(2, tr(R.string.setup_step_difficulty))
        OptionRow {
            Difficulty.entries.forEach { option ->
                DifficultyCard(option, selected = option == difficulty, onClick = { onDifficulty(option) })
            }
        }
        // The board is still loading on a cold start: Play waits for it instead of starting a game with no pieces.
        PlayButton(tr(if (ready) R.string.setup_play else R.string.setup_loading), enabled = ready, onClick = onPlay)
    }
}

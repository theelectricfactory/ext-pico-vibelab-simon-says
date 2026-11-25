package com.pico.theelectricfactory.vibelab.content

import androidx.annotation.StringRes
import com.pico.theelectricfactory.vibelab.R

/**
 * The look of the items on the board: Classic is the cubes, Candy the six sweets, Mushrooms the six
 * mushrooms and Presents the six gift boxes. A theme whose set is missing or incomplete in the scene
 * plays with the cubes.
 *
 * Where the sets plug in: [PadRegistry.setTheme] is called with the chosen theme for every loaded
 * scene copy, and `arrangePads` in `SimonPads.kt` shows that theme's models and switches the others
 * off. A theme's set needs one model per pad, found by node name (see `setUpPads`). Nothing else in
 * the game knows about themes.
 */
internal enum class GameTheme(@StringRes val label: Int) {
    Classic(R.string.theme_classic),
    Presents(R.string.theme_presents),
    Mushrooms(R.string.theme_mushrooms),
    Candy(R.string.theme_candy),
}

/**
 * How many items are on the board. Items are added in [Pad] slot order, so Easy is the first four
 * pads, Medium adds purple and Hard adds pink.
 */
internal enum class Difficulty(@StringRes val label: Int, val itemCount: Int, val columns: Int) {
    Easy(R.string.difficulty_easy, 4, 2),
    Medium(R.string.difficulty_medium, 5, 3),
    Hard(R.string.difficulty_hard, 6, 3),
    ;

    val pads: List<Pad> get() = Pad.entries.take(itemCount)
    val rows: Int get() = (itemCount + columns - 1) / columns
}

/** The pads in the order a light travels around the board's edge: along the top row, back along the bottom one. */
internal fun Difficulty.clockwise(): List<Pad> {
    val top = pads.take(columns)
    val bottom = pads.drop(columns).reversed()
    return top + bottom
}

/** A milestone every this many completed rounds, up to [MILESTONE_TIERS] distinct tags. */
internal const val MILESTONE_EVERY = 5
internal const val MILESTONE_TIERS = 5

/** The tag's name for a tier (1..[MILESTONE_TIERS]), as a string resource. */
@StringRes
internal fun milestoneName(tier: Int): Int =
    when (tier) {
        1 -> R.string.milestone_1
        2 -> R.string.milestone_2
        3 -> R.string.milestone_3
        4 -> R.string.milestone_4
        else -> R.string.milestone_5
    }

/** The tier a round count earns; past the last one the last keeps being replayed. */
internal fun milestoneTier(rounds: Int): Int = minOf(MILESTONE_TIERS, rounds / MILESTONE_EVERY)

/**
 * A celebration under way. [serial] tells two celebrations of the same tier apart, so the tag's
 * animation restarts when the last tier is replayed.
 */
internal data class Milestone(val tier: Int, val rounds: Int, val serial: Int)

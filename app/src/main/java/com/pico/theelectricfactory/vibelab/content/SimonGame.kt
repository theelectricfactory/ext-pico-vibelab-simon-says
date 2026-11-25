package com.pico.theelectricfactory.vibelab.content

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.ecs.TransformComponent
import com.pico.spatial.core.math.Vector3
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.sin

/**
 * What a pad does while it is "on": the one place the light and the tone are driven together.
 *
 * The game never touches a pad's glow or a sound directly, it only calls [on] and [off], so each
 * pad's light and its tone always start and stop at the same instant. Today the only signal is
 * [GlowSignal] and [PadSound], listed in [PadSignal.combined] — adding another signal changes
 * nothing in [SimonGame].
 */
internal interface PadSignal {
    fun on(pad: Pad)
    fun off(pad: Pad)

    /** The pad's light alone, with no tone: for the celebrations, which dance the lights without playing notes. */
    fun light(pad: Pad, on: Boolean) = Unit

    /** The player made a mistake. Most signals have nothing to do for it. */
    fun gameOver() = Unit

    /** A milestone of [tier] (1..[MILESTONE_TIERS]) was reached. Only sound has anything to do for it. */
    fun milestone(tier: Int) = Unit

    companion object {
        fun combined(vararg signals: PadSignal): PadSignal = object : PadSignal {
            override fun on(pad: Pad) = signals.forEach { it.on(pad) }
            override fun off(pad: Pad) = signals.forEach { it.off(pad) }
            override fun light(pad: Pad, on: Boolean) = signals.forEach { it.light(pad, on) }
            override fun gameOver() = signals.forEach { it.gameOver() }
            override fun milestone(tier: Int) = signals.forEach { it.milestone(tier) }
        }
    }
}

/**
 * Every loaded copy of the pads; the game drives all of them, and a copy that loads later is
 * brought in line with the others. Main thread only.
 */
internal class PadRegistry(private val scope: CoroutineScope) {
    private val sets = mutableListOf<PadModels>()
    private val pulses = mutableMapOf<Entity, Job>()
    private var disabledLook = false
    private var difficulty = Difficulty.Easy
    private var theme = GameTheme.Classic

    /** A copy loaded later starts with the look and the board the others already have. */
    fun register(models: PadModels) {
        sets += models
        if (disabledLook) models.forEveryEntity { it.setDisabledLook(true) }
        arrangePads(models, difficulty, theme)
    }

    /** Puts [difficulty]'s pads on the board in every loaded copy. */
    fun setDifficulty(difficulty: Difficulty) {
        this.difficulty = difficulty
        sets.forEach { arrangePads(it, difficulty, theme) }
    }

    /** Swaps the board to [theme]'s models in every loaded copy. */
    fun setTheme(theme: GameTheme) {
        this.theme = theme
        sets.forEach { arrangePads(it, difficulty, theme) }
    }

    fun setDisabledLook(disabled: Boolean) {
        disabledLook = disabled
        sets.forEach { models -> models.forEveryEntity { it.setDisabledLook(disabled) } }
    }

    fun unregister(models: PadModels) { sets -= models }
    fun isEmpty() = sets.all { it.isEmpty }

    /**
     * A little pop: [pad]'s model swells and settles back to the size the board gave it, so a lit
     * piece also moves. Short and gentle, well inside the design's comfort rule.
     */
    fun pulse(pad: Pad) {
        sets.forEach { models ->
            val entity = models.entities(theme)[pad] ?: return@forEach
            val rest = models.arrangedScaleOf(entity) ?: return@forEach
            pulses[entity]?.cancel()
            pulses[entity] = scope.launch {
                val start = System.nanoTime()
                try {
                    while (true) {
                        val p = (System.nanoTime() - start) / 1_000_000f / PULSE_MS
                        if (p >= 1f) break
                        val k = 1f + PULSE_GAIN * sin(PI.toFloat() * p)
                        entity.components[TransformComponent::class.java]?.setScaleVector(Vector3(rest.x * k, rest.y * k, rest.z * k))
                        delay(PULSE_STEP_MS)
                    }
                } finally {
                    entity.components[TransformComponent::class.java]?.setScaleVector(rest)
                }
            }
        }
    }

    /** Runs [action] on [pad]'s model of the shown theme, in every loaded copy. */
    fun forEach(pad: Pad, action: (Entity) -> Unit) = sets.forEach { it.entities(theme)[pad]?.let(action) }
}

private const val PULSE_MS = 240f
private const val PULSE_GAIN = 0.1f
private const val PULSE_STEP_MS = 16L

/** The pad lighting up, through its material's emissive glow, in every registered scene copy. */
internal class GlowSignal(private val registry: PadRegistry) : PadSignal {
    override fun on(pad: Pad) {
        registry.forEach(pad) { it.setGlow(pad, on = true) }
        registry.pulse(pad)
    }
    override fun off(pad: Pad) = registry.forEach(pad) { it.setGlow(pad, on = false) }
    override fun light(pad: Pad, on: Boolean) {
        registry.forEach(pad) { it.setGlow(pad, on) }
        if (on) registry.pulse(pad)
    }
}

/**
 * The one game of the process. It lives outside the composition, so the game carries on when the
 * volume is left and comes back; the volume reads and drives it. Its scope is the main thread,
 * because signals touch entities.
 */
internal object SimonSession {
    val registry = PadRegistry(CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate))

    /** What the setup panel has selected; the game is started with it on PLAY, and it is remembered across launches. */
    var theme by mutableStateOf(GameTheme.Classic)
    var difficulty by mutableStateOf(Difficulty.Easy)

    private var prefs: SharedPreferences? = null

    /** Built by [init], which `SpatialApplication` calls before anything can read it. */
    lateinit var game: SimonGame
        private set

    /** The music under the whole app: the menu, the game and game over alike. Built by [init]. */
    lateinit var music: BackgroundMusic
        private set

    /** The game needs a [Context] for the best streak it keeps on disk, hence not a plain `val`. */
    fun init(context: Context) {
        if (::game.isInitialized) return
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        this.prefs = prefs
        theme = prefs.getString(KEY_THEME, null)?.let { saved -> GameTheme.entries.find { it.name == saved } } ?: theme
        difficulty = prefs.getString(KEY_DIFFICULTY, null)?.let { saved -> Difficulty.entries.find { it.name == saved } } ?: difficulty
        music = BackgroundMusic(context.applicationContext, CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate), theme)
        game = SimonGame(
            scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate),
            signal = PadSignal.combined(GlowSignal(registry), PadSound(context.applicationContext) { theme }),
            initialBestStreaks = Difficulty.entries.associateWith { prefs.getInt(bestStreakKey(it), 0) },
            onBestStreakChanged = { difficulty, streak -> prefs.edit().putInt(bestStreakKey(difficulty), streak).apply() },
        )
    }

    /** PLAY: remembers the selection and starts a game with it. */
    fun play() {
        prefs?.edit()?.putString(KEY_THEME, theme.name)?.putString(KEY_DIFFICULTY, difficulty.name)?.apply()
        music.restart()
        game.start(difficulty)
    }

    /** Replay: the same game again, and the music from its start, as on PLAY. */
    fun replay() {
        music.restart()
        game.start()
    }

    private const val PREFS_NAME = "simon_says"
    private const val KEY_THEME = "theme"
    private const val KEY_DIFFICULTY = "difficulty"
    // One record per difficulty. The old single key (`best_completed_rounds`) is not read: it cannot
    // be told apart by difficulty.
    private fun bestStreakKey(difficulty: Difficulty) = "best_streak_${difficulty.name.lowercase()}"
}

/** The round number announced in front of the board; [serial] tells two announcements of the same number apart. */
internal data class RoundBanner(val round: Int, val serial: Int)

/** The announcement's whole animation: fades in, holds, fades out (see `RoundBannerPanel`). */
internal const val ROUND_BANNER_IN_MS = 200L
internal const val ROUND_BANNER_HOLD_MS = 500L
internal const val ROUND_BANNER_OUT_MS = 250L
private const val ROUND_BANNER_MS = ROUND_BANNER_IN_MS + ROUND_BANNER_HOLD_MS + ROUND_BANNER_OUT_MS

internal enum class GamePhase {
    /** Nothing started yet. */
    Idle,

    /** Play mode: Simon is showing the sequence, taps are ignored. */
    Playing,

    /** Listen mode: waiting for the player to repeat the sequence. */
    Listening,

    /** A milestone is being celebrated; any tap on the board skips it. */
    Celebrating,

    GameOver,
}

/** Idle and GameOver: the game is off, so the pads look inert and only the Start/Replay button takes taps. */
internal val GamePhase.isOff: Boolean get() = this == GamePhase.Idle || this == GamePhase.GameOver

/**
 * The endless Simon loop. Play mode and listen mode alternate: every round appends one random pad
 * to the sequence and plays the whole of it; the player then repeats it. A wrong tap ends the game.
 *
 * Observable state ([phase], [round]) is Compose state, so panels can read it. Everything runs on
 * [scope], which must be the main-thread scope: [signal] touches entities.
 */
internal class SimonGame(
    private val scope: CoroutineScope,
    private val signal: PadSignal,
    initialBestStreaks: Map<Difficulty, Int>,
    private val onBestStreakChanged: (Difficulty, Int) -> Unit,
) {
    var phase by mutableStateOf(GamePhase.Idle)
        private set

    /** Length of the current sequence; the score is the number of completed rounds, `round - 1`. */
    var round by mutableIntStateOf(0)
        private set

    /** The most rounds ever completed in one game on each difficulty, across games and app launches. */
    private val bestStreaks = mutableStateMapOf<Difficulty, Int>().apply { putAll(initialBestStreaks) }

    fun bestStreak(difficulty: Difficulty): Int = bestStreaks[difficulty] ?: 0

    /** Whether the game that just ended beat the best streak the board had when it started. */
    var newBest by mutableStateOf(false)
        private set

    /** The round number announced in front of the board while it is up, null the rest of the time. */
    var roundBanner by mutableStateOf<RoundBanner?>(null)
        private set

    /** Rounds completed in the current game. */
    var completed by mutableIntStateOf(0)
        private set

    /** The milestone being celebrated, null the rest of the time. */
    var milestone by mutableStateOf<Milestone?>(null)
        private set

    /** The board of the current game. */
    var difficulty by mutableStateOf(Difficulty.Easy)
        private set

    private var milestoneSerial = 0
    private var bannerSerial = 0
    private var bestAtStart = 0
    private val sequence = mutableListOf<Pad>()
    private var inputIndex = 0
    private var paused = false
    private var lost = false
    private var loop: Job? = null
    private val flashes = mutableMapOf<Pad, Job>()

    /**
     * Starts a fresh game: play mode with one random tone, on the board of [difficulty]. Also the
     * "try again", which keeps the board of the last game.
     */
    fun start(difficulty: Difficulty = this.difficulty) {
        loop?.cancel()
        sequence.clear()
        paused = false
        lost = false
        completed = 0
        milestone = null
        roundBanner = null
        newBest = false
        this.difficulty = difficulty
        bestAtStart = bestStreak(difficulty)
        loop = scope.launch { playRound(addTone = true, leadInMs = START_LEAD_IN_MS) }
    }

    /** Back to the setup panel: nothing is running and the board is off until PLAY. */
    fun backToSetup() {
        loop?.cancel()
        sequence.clear()
        paused = false
        lost = false
        milestone = null
        roundBanner = null
        newBest = false
        round = 0
        completed = 0
        phase = GamePhase.Idle
    }

    /**
     * Freezes the game where it is, e.g. when the app goes to the background and nobody can see the
     * pads. The sequence, round and phase are kept; [resume] picks it up again.
     */
    fun pause() {
        // A lost game only waits out its delay, which touches nothing, so there is nothing to freeze.
        if (lost || phase == GamePhase.Idle || phase == GamePhase.GameOver) return
        loop?.cancel()
        flashes.values.forEach { it.cancel() }
        flashes.clear()
        milestone = null
        roundBanner = null
        paused = true
    }

    /**
     * Continues a [pause]d game. Simon shows the current sequence again from the start, since the
     * player has lost track of it, then waits for the player; a round the player had already
     * completed moves on to its new tone instead.
     */
    fun resume() {
        if (!paused) return
        paused = false
        val roundCompleted = inputIndex == sequence.size
        loop = scope.launch { playRound(addTone = roundCompleted) }
    }

    /** The player tapped [pad]. Only counts in listen mode. */
    fun onPadTapped(pad: Pad) {
        if (phase == GamePhase.Celebrating) {
            skipCelebration()
            return
        }
        if (phase != GamePhase.Listening) return
        flash(pad, TAP_FLASH_MS)
        if (pad != sequence[inputIndex]) {
            // Let the player take in the mistake before the game-over state and Replay appear;
            // Playing meanwhile keeps taps out.
            lost = true
            newBest = completed > bestAtStart
            phase = GamePhase.Playing
            signal.gameOver()
            loop = scope.launch {
                delay(GAME_OVER_DELAY_MS)
                phase = GamePhase.GameOver
            }
            return
        }
        inputIndex++
        if (inputIndex == sequence.size) {
            // The round is complete: that is what the best streak counts.
            completed = sequence.size
            if (sequence.size > bestStreak(difficulty)) {
                bestStreaks[difficulty] = sequence.size
                onBestStreakChanged(difficulty, sequence.size)
            }
            if (completed % MILESTONE_EVERY == 0) {
                celebrate(milestoneTier(completed))
                return
            }
            // Hold listen mode closed while the next round is queued, so a stray tap can't land in it.
            phase = GamePhase.Playing
            loop = scope.launch {
                delay(NEXT_ROUND_DELAY_MS)
                playRound(addTone = true)
            }
        }
    }

    /**
     * A milestone: the tag shows for [TAG_MS] (and the effects for as long as the tier's last) while the pads put on their light show for the tier,
     * then the next round follows after a short beat. The board is closed meanwhile, except that a
     * tap skips the rest of it ([skipCelebration]).
     */
    private fun celebrate(tier: Int) {
        phase = GamePhase.Celebrating
        milestone = Milestone(tier, completed, ++milestoneSerial)
        signal.milestone(tier)
        loop = scope.launch {
            val show = launch { lightShow(tier) }
            // The tag and the effects around the board both play out in full before they go.
            delay(maxOf(TAG_MS, (celebrationSeconds(tier) * 1000).toLong()))
            milestone = null
            show.join()
            delay(MILESTONE_BEAT_MS)
            playRound(addTone = true)
        }
    }

    private fun skipCelebration() {
        loop?.cancel()
        milestone = null
        phase = GamePhase.Playing
        loop = scope.launch {
            delay(MILESTONE_BEAT_MS)
            playRound(addTone = true)
        }
    }

    /**
     * What the pads do for each tier: lights only, never their own tones. No light comes on more than
     * three times a second, per the design's comfort rule.
     */
    private suspend fun lightShow(tier: Int) {
        val ring = difficulty.clockwise()
        when (tier) {
            // All together, once.
            1 -> glowAll(ring, 500L)
            // A fast loop around the edge, twice.
            2 -> repeat(2) { ring.forEach { glow(it, CHASE_STEP_MS) } }
            // A sweep in reading order, then back.
            3 -> {
                difficulty.pads.forEach { glow(it, SWEEP_STEP_MS) }
                difficulty.pads.reversed().forEach { glow(it, SWEEP_STEP_MS) }
            }
            // The last four pads of the sequence, one after another. Lights only: the pads' own tones
            // would be mistaken for the player's turn, so the milestone sting is the only sound.
            4 -> sequence.takeLast(4).forEach {
                glow(it, JINGLE_NOTE_MS)
                delay(JINGLE_GAP_MS)
            }
            // The rainbow: every pad's colour in turn, three laps.
            else -> repeat(3) { ring.forEach { glow(it, CHASE_STEP_MS) } }
        }
    }

    private suspend fun glow(pad: Pad, durationMs: Long) {
        signal.light(pad, true)
        try {
            delay(durationMs)
        } finally {
            signal.light(pad, false)
        }
    }

    private suspend fun glowAll(pads: List<Pad>, durationMs: Long) {
        pads.forEach { signal.light(it, true) }
        try {
            delay(durationMs)
        } finally {
            pads.forEach { signal.light(it, false) }
        }
    }

    private suspend fun playRound(addTone: Boolean, leadInMs: Long = ROUND_LEAD_IN_MS) {
        phase = GamePhase.Playing
        inputIndex = 0
        if (addTone) {
            // Plain uniform random: the sequence only ever grows, so it never repeats an earlier one.
            sequence += difficulty.pads.random()
        }
        round = sequence.size
        delay(leadInMs)
        // The round's number comes up in front of the board before Simon shows the sequence.
        roundBanner = RoundBanner(round, ++bannerSerial)
        delay(ROUND_BANNER_MS)
        roundBanner = null
        delay(AFTER_BANNER_MS)
        for (pad in sequence) {
            lightFor(pad, TONE_MS)
            delay(TONE_GAP_MS)
        }
        phase = GamePhase.Listening
    }

    /** Light and tone on together, off together, even if the coroutine is cancelled mid-tone. */
    private suspend fun lightFor(pad: Pad, durationMs: Long) {
        signal.on(pad)
        try {
            delay(durationMs)
        } finally {
            signal.off(pad)
        }
    }

    private fun flash(pad: Pad, durationMs: Long) {
        flashes[pad]?.cancel()
        flashes[pad] = scope.launch { lightFor(pad, durationMs) }
    }

    private companion object {
        const val TONE_MS = 500L
        const val TONE_GAP_MS = 250L
        const val ROUND_LEAD_IN_MS = 0L

        /** After PLAY/Replay: the player was reading a button a moment ago and needs time to look at the pads. */
        const val START_LEAD_IN_MS = 600L

        /** A beat between the round number going away and the first light. */
        const val AFTER_BANNER_MS = 300L

        /** From the wrong tap to the game-over state, so the mistake registers before Replay shows up. */
        const val GAME_OVER_DELAY_MS = 1000L
        const val NEXT_ROUND_DELAY_MS = 900L
        const val TAP_FLASH_MS = 300L

        /** The tag's whole animation: in, hold and out (see `MilestoneTagPanel`). */
        const val TAG_MS = 2200L
        const val MILESTONE_BEAT_MS = 500L
        const val CHASE_STEP_MS = 120L
        const val SWEEP_STEP_MS = 140L
        const val JINGLE_NOTE_MS = 260L
        const val JINGLE_GAP_MS = 90L
    }
}

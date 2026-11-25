package com.pico.theelectricfactory.vibelab.content

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.MediaPlayer
import android.os.SystemClock
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import com.pico.theelectricfactory.vibelab.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Each theme's track, in `res/raw`. All four are instrumental loops at the same tempo (100 BPM, so a beat
 * is [BackgroundMusic.BEAT_MS]) and in C major, the key of the pads' notes, on the theme's own
 * instruments: synths for the cubes, sleigh bells and glockenspiel for the presents, marimba and kalimba
 * for the mushrooms, bubbly plucks for the candy. Each is cut on a bar line and cross-faded into its own
 * start, and an Ogg loops without a gap in [MediaPlayer], so the seam is not heard. The cubes' track is
 * the original one; the other three are ElevenLabs recordings.
 */
private val GameTheme.track: Int
    get() = when (this) {
        GameTheme.Classic -> R.raw.music_cubes
        GameTheme.Presents -> R.raw.music_presents
        GameTheme.Mushrooms -> R.raw.music_mushrooms
        GameTheme.Candy -> R.raw.music_candy
    }

/**
 * The background music: the selected theme's track, under the whole app. Picking another theme in the
 * setup panel cross-fades into its track, entering on the beat the old one is on, like a DJ choosing the
 * track to dance to. Starting a game, PLAY or Replay, takes the track back to its start.
 *
 * Its volume is one of [MAX_LEVEL] + 1 steps, set from the setup panel and kept across launches; step 0
 * is silent. A first launch starts in the middle step, and even the loudest sits well under the pads:
 * the music is a bed, the tones are what the player listens to.
 *
 * Lives as long as the process, like the game; the volume's lifecycle plays and pauses it. [scope] must
 * be a main-thread scope: the fades run on it.
 */
internal class BackgroundMusic(
    private val context: Context,
    private val scope: CoroutineScope,
    initialTheme: GameTheme,
) {
    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    /** The volume step, 0..[MAX_LEVEL]; the setup panel reads it, so it is Compose state. */
    var level by mutableIntStateOf(prefs.getInt(KEY_LEVEL, DEFAULT_LEVEL).coerceIn(0, MAX_LEVEL))
        private set

    /** One player per theme, kept, so going back to a track is instant. Filled as each one loads. */
    private val players = mutableMapOf<GameTheme, MediaPlayer>()

    /** Each player's share of the volume, 0..1, while it fades in or out. */
    private val fades = mutableMapOf<GameTheme, Float>()

    /** The theme whose track is heard (or would be, while paused or still loading). */
    private var current = initialTheme

    /** Whether the app is in front, so the music should be heard. */
    private var active = false

    private var fadeJob: Job? = null

    init {
        // Preparing a player can take seconds, so the tracks load off the main thread, the selected one
        // first; a track asked for before it has loaded starts as soon as it is ready.
        scope.launch {
            for (theme in listOf(initialTheme) + GameTheme.entries.filter { it != initialTheme }) {
                val player = withContext(Dispatchers.IO) { load(theme) } ?: continue
                players[theme] = player
                fades[theme] = 0f
                applyVolume(theme)
                if (active && theme == current) enter(theme)
            }
        }
    }

    fun play() {
        active = true
        val player = players[current] ?: return
        fades[current] = 1f
        applyVolume(current)
        if (!player.isPlaying) player.start()
    }

    /** Stops every track where it is; a cross-fade under way is cut short, its new track kept. */
    fun pause() {
        active = false
        fadeJob?.cancel()
        players.forEach { (theme, player) ->
            if (player.isPlaying) player.pause()
            if (theme != current) fades[theme] = 0f
        }
    }

    /** Cross-fades to [theme]'s track. */
    fun select(theme: GameTheme) {
        if (theme == current) return
        current = theme
        if (active) enter(theme)
    }

    /** A game has started: the track goes back to its start, with a quick dip so the jump does not click. */
    fun restart() {
        val player = players[current] ?: return
        if (!active) {
            player.seekTo(0)
            return
        }
        fadeJob?.cancel()
        val start = players.keys.associateWith { fades[it] ?: 0f }
        fadeJob = scope.launch {
            ramp(RESTART_DIP_MS) { p -> start.mapValues { (_, from) -> from * cos(p * PI / 2).toFloat() } }
            stopAllBut(current)
            player.seekTo(0)
            if (!player.isPlaying) player.start()
            ramp(RESTART_RISE_MS) { p -> mapOf(current to sin(p * PI / 2).toFloat()) }
        }
    }

    fun louder() = changeLevel(level + 1)

    fun quieter() = changeLevel(level - 1)

    /** Heard at once, on the music already playing, and remembered. */
    private fun changeLevel(value: Int) {
        val next = value.coerceIn(0, MAX_LEVEL)
        if (next == level) return
        level = next
        players.keys.forEach(::applyVolume)
        prefs.edit().putInt(KEY_LEVEL, next).apply()
    }

    /**
     * Fades over to [theme]'s track. The others start fading out at once, so the pick is heard straight
     * away; the new track fades in from the moment it starts, in step with the one playing.
     */
    private fun enter(theme: GameTheme) {
        val player = players[theme] ?: return
        // The loudest track playing, to keep in step with: a quick pick can land before the last one started.
        val from = players.entries.filter { it.key != theme && it.value.isPlaying }
            .maxByOrNull { fades[it.key] ?: 0f }?.value
        val outgoing = players.keys.filter { it != theme }.associateWith { fades[it] ?: 0f }
        fadeJob?.cancel()
        fadeJob = scope.launch {
            val fadeOut = launch {
                ramp(FADE_OUT_MS) { p -> outgoing.mapValues { (_, from) -> from * cos(p * PI / 2).toFloat() } }
            }
            if (!player.isPlaying) {
                fades[theme] = 0f
                applyVolume(theme)
                if (from != null) startInStep(player, from) else player.start()
            }
            val start = fades[theme] ?: 0f
            ramp(FADE_IN_MS) { p -> mapOf(theme to start + (1f - start) * sin(p * PI / 2).toFloat()) }
            fadeOut.join()
            stopAllBut(theme)
        }
    }

    /**
     * Starts [player] on the beat [from] is on. A seek takes a moment and lands only roughly, so it aims a
     * little ahead of the outgoing track, waits for the seek to land, then starts the new track when the
     * outgoing one reaches the same place in its beat.
     */
    private suspend fun startInStep(player: MediaPlayer, from: MediaPlayer) {
        // Some seeks never report landing; past the time limit the track is started where it is.
        withTimeoutOrNull(SEEK_TIMEOUT_MS) { player.seekAndWait((from.currentPosition + SYNC_LEAD_MS) % BAR_MS) }
        delay((((player.currentPosition - from.currentPosition) % BEAT_MS + BEAT_MS) % BEAT_MS).toLong())
        player.start()
    }

    private suspend fun MediaPlayer.seekAndWait(position: Int) = suspendCancellableCoroutine { done ->
        setOnSeekCompleteListener {
            setOnSeekCompleteListener(null)
            if (done.isActive) done.resume(Unit)
        }
        done.invokeOnCancellation { setOnSeekCompleteListener(null) }
        seekTo(position)
    }

    /** Steps the fades on the frame rate for [durationMs]; [at] gives each track's fade at progress 0..1. */
    private suspend fun ramp(durationMs: Long, at: (Double) -> Map<GameTheme, Float>) {
        val begin = SystemClock.uptimeMillis()
        while (true) {
            val p = ((SystemClock.uptimeMillis() - begin).toDouble() / durationMs).coerceAtMost(1.0)
            at(p).forEach { (theme, fade) ->
                fades[theme] = fade
                applyVolume(theme)
            }
            if (p >= 1.0) return
            delay(FRAME_MS)
        }
    }

    private fun stopAllBut(keep: GameTheme) {
        players.forEach { (theme, player) ->
            if (theme == keep) return@forEach
            fades[theme] = 0f
            if (player.isPlaying) player.pause()
        }
    }

    private fun applyVolume(theme: GameTheme) {
        val gain = GAINS[level] * (fades[theme] ?: 0f)
        players[theme]?.setVolume(gain, gain)
    }

    private fun load(theme: GameTheme): MediaPlayer? =
        MediaPlayer.create(
            context,
            theme.track,
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_GAME)
                .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                .build(),
            (context.getSystemService(Context.AUDIO_SERVICE) as AudioManager).generateAudioSessionId(),
        )?.apply {
            isLooping = true
            setVolume(0f, 0f)
        }.also { if (it == null) Log.w(TAG, "Music for $theme could not be loaded") }

    companion object {
        /** The loudest step; the panel draws one bar per step. */
        const val MAX_LEVEL = 5

        /** One beat of 4/4 at 100 BPM, the tempo of every track, and a bar of four. */
        const val BEAT_MS = 600
        private const val BAR_MS = 4 * BEAT_MS

        private const val TAG = "BackgroundMusic"

        /**
         * Long enough to hear the two tracks blend, short enough to keep up with quick browsing. The old
         * track takes longer to go, as the new one starts a moment after the pick.
         */
        private const val FADE_IN_MS = 1000L
        private const val FADE_OUT_MS = 1800L

        /** How far ahead of the outgoing track a new one is sought: more than a seek usually takes. */
        private const val SYNC_LEAD_MS = 300
        private const val SEEK_TIMEOUT_MS = 500L

        private const val RESTART_DIP_MS = 150L
        private const val RESTART_RISE_MS = 250L
        private const val FRAME_MS = 16L

        /** The step a first launch starts at: the middle one. */
        private const val DEFAULT_LEVEL = 3

        /**
         * The player's gain at each step. Loudness is heard on a log scale, so the steps grow by ratio
         * rather than by equal amounts, which makes each press sound like the same change.
         */
        private val GAINS = floatArrayOf(0f, 0.02f, 0.03f, 0.05f, 0.08f, 0.13f)

        // The same file as the game's settings (see `SimonSession`).
        private const val PREFS_NAME = "simon_says"
        // Renamed when the steps were rescaled, so a level saved on the old scale is not read on the new one.
        private const val KEY_LEVEL = "music_volume_v2"
    }
}

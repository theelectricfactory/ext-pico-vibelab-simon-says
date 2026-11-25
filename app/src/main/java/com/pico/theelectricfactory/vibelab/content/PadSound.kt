package com.pico.theelectricfactory.vibelab.content

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.media.SoundPool
import android.util.Log
import com.pico.theelectricfactory.vibelab.R

/**
 * Each theme's tones, in [Pad] order, in `res/raw`. Every theme plays the same six notes (C4 E4 G4 C5
 * E5 G5, so Easy's four pads are C E G C) on its own instrument: a synth blip for the cubes, a marimba
 * for the mushrooms, a music box for the presents, a pluck for the candy: ElevenLabs recordings,
 * retuned to the notes.
 */
private val GameTheme.tones: List<Int>
    get() = when (this) {
        GameTheme.Classic -> listOf(
            R.raw.pad_cubes_green, R.raw.pad_cubes_red, R.raw.pad_cubes_yellow,
            R.raw.pad_cubes_blue, R.raw.pad_cubes_purple, R.raw.pad_cubes_pink,
        )
        GameTheme.Mushrooms -> listOf(
            R.raw.pad_mushrooms_green, R.raw.pad_mushrooms_red, R.raw.pad_mushrooms_yellow,
            R.raw.pad_mushrooms_blue, R.raw.pad_mushrooms_purple, R.raw.pad_mushrooms_pink,
        )
        GameTheme.Presents -> listOf(
            R.raw.pad_presents_green, R.raw.pad_presents_red, R.raw.pad_presents_yellow,
            R.raw.pad_presents_blue, R.raw.pad_presents_purple, R.raw.pad_presents_pink,
        )
        GameTheme.Candy -> listOf(
            R.raw.pad_candy_green, R.raw.pad_candy_red, R.raw.pad_candy_yellow,
            R.raw.pad_candy_blue, R.raw.pad_candy_purple, R.raw.pad_candy_pink,
        )
    }

/**
 * The pad's tone in the [theme] being played, and the game over sound, played from the start when the pad lights up. It is not cut when the pad goes
 * off: the tones are struck sounds that fade out on their own in about half a second, so they ring
 * out and the tails of consecutive pads overlap quietly. A [SoundPool] keeps the start latency low,
 * so the tone lands with the light.
 *
 * Lives as long as the process, like the game that owns it.
 */
internal class PadSound(context: Context, private val theme: () -> GameTheme) : PadSignal {
    private val attributes = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_GAME)
        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
        .build()

    private val pool = SoundPool.Builder()
        .setMaxStreams(MAX_STREAMS)
        .setAudioAttributes(attributes)
        .build()

    /** The stings, synthesised once: tier n climbs n + 2 notes of a major pentatonic scale. */
    private val stings: Map<Int, ShortArray> = (1..MILESTONE_TIERS).associateWith { tier ->
        val scale = doubleArrayOf(523.25, 587.33, 659.25, 783.99, 880.0, 1046.5, 1174.7)
        val notes = tier + 2
        val noteFrames = STING_RATE * NOTE_MS / 1000
        val out = ShortArray(noteFrames * (notes + 1))
        for (n in 0 until notes) {
            // The last note rings longer than its slot, over the end of the one before it.
            val frames = if (n == notes - 1) noteFrames * 2 else noteFrames
            for (i in 0 until frames) {
                val index = n * noteFrames + i
                if (index >= out.size) break
                val t = i.toDouble() / STING_RATE
                val envelope = minOf(1.0, i / 120.0) * kotlin.math.exp(-t * 5.0)
                val wave = kotlin.math.sin(2 * Math.PI * scale[n] * t) + 0.35 * kotlin.math.sin(4 * Math.PI * scale[n] * t)
                out[index] = (out[index] + (wave * envelope * STING_AMPLITUDE).toInt()).coerceIn(-32768, 32767).toShort()
            }
        }
        out
    }

    /**
     * Every theme's tones, loaded up front (they are small) so switching theme is instant. Loading is
     * asynchronous: a tone requested before its sample is ready is skipped, not queued.
     */
    private val ids: Map<GameTheme, List<Int>> = GameTheme.entries.associateWith { theme ->
        theme.tones.map { pool.load(context, it, 1) }
    }
    private val gameOverId = pool.load(context, R.raw.game_over, 1)

    override fun on(pad: Pad) {
        val id = ids.getValue(theme())[pad.ordinal]
        if (pool.play(id, 1f, 1f, 1, 0, 1f) == 0) Log.w(TAG, "Tone for ${pad.nodeName} not played")
    }

    /** One rising sting per tier: the higher the tier, the more notes it climbs. */
    override fun milestone(tier: Int) {
        val track = AudioTrack.Builder()
            .setAudioAttributes(attributes)
            .setAudioFormat(
                AudioFormat.Builder()
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setSampleRate(STING_RATE)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .build(),
            )
            .setTransferMode(AudioTrack.MODE_STATIC)
            .setBufferSizeInBytes(stings.getValue(tier).size * 2)
            .build()
        val samples = stings.getValue(tier)
        track.write(samples, 0, samples.size)
        track.setNotificationMarkerPosition(samples.size - 1)
        track.setPlaybackPositionUpdateListener(object : AudioTrack.OnPlaybackPositionUpdateListener {
            override fun onMarkerReached(t: AudioTrack) = t.release()
            override fun onPeriodicNotification(t: AudioTrack) = Unit
        })
        track.play()
    }

    /** Plays on the wrong tap itself, over the tone of the pad that was tapped. */
    override fun gameOver() {
        if (pool.play(gameOverId, 1f, 1f, 1, 0, 1f) == 0) Log.w(TAG, "Game over sound not played")
    }

    override fun off(pad: Pad) = Unit

    private companion object {
        const val TAG = "PadSound"

        /** Every pad can ring at once when tails overlap the next tones, plus the game over sound. */
        const val MAX_STREAMS = 7
        const val STING_RATE = 44100
        const val NOTE_MS = 110

        /** Of 32767: as loud as the pads' tones, well over the music. */
        const val STING_AMPLITUDE = 12000
    }
}

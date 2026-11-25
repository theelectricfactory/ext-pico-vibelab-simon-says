package com.pico.theelectricfactory.vibelab.content

import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.ecs.ModelComponent
import com.pico.spatial.core.ecs.TransformComponent
import com.pico.spatial.core.math.Quat
import com.pico.spatial.core.math.Vector3
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.sin
import kotlin.math.sqrt

/*
 * The title's life: each letter pops into the scene from nothing with a squash and stretch, and then
 * floats. The float is not a sine: every letter wanders on its own smooth noise, on a few layers of
 * different speeds, so there is no period to recognise and the letters never move in step. Besides
 * drifting up, down and sideways each one tips a little, which is what makes it playful.
 *
 * Up, sideways and "towards the viewer" are the volume's, not the model's: a title exported with Z up
 * (as the current one is) has its letters in a frame turned a quarter of a turn, so each letter works
 * out where those three directions are in its own parent's space and moves along them.
 *
 * It is driven by the frame clock (see `HomeVolume`) and not by an ECS system: the container ticks
 * its systems about once a second in this volume, far too slow to animate.
 */

/**
 * Whether the letters float once they are in. Off: the title pops in and stays still. The float is
 * all here, and turning this on adds it.
 */
private const val FLOATING = false

/** How far a letter drifts up and down, as a fraction of its own height. */
private const val REACH_OF_HEIGHT = 0.12f

/** The sideways drift, as a fraction of the vertical one. */
private const val SWAY = 0.5f

/** How far a letter tips either way, in radians (about 5 degrees). */
private const val TIP = 0.09f

/** How fast the wandering goes: noise steps per second. Around one new direction every couple of seconds. */
private const val WANDER_SPEED = 0.55f

/** The entrance: a short wait, then letters pop in left to right, each [ENTRANCE_GAP] after the last, taking [ENTRANCE_SECONDS]. */
private const val ENTRANCE_START = 0.4f
private const val ENTRANCE_GAP = 0.14f
private const val ENTRANCE_SECONDS = 0.95f

/** How hard the squash and stretch is: the tall stretch of the first bounce, as a fraction of the height. */
private const val SQUASH = 0.4f

/** A letter is never scaled to exactly nothing: a zero scale cannot be inverted by the renderer. */
private const val TINY = 0.0001f

/** The letters of a title and how each one enters and floats. Main thread only. */
internal class TitleFloat private constructor(private val letters: List<Letter>) {
    private class Letter(
        val entity: Entity,
        val restPosition: Vector3,
        val restRotation: Quat,
        val restScale: Vector3,
        val reach: Float,
        val seed: Float,
        val delay: Float,
        /** The volume's up, right and towards-the-viewer directions in the space the letter's position is in. */
        val up: Vector3,
        val right: Vector3,
        val facing: Vector3,
        /** The glow behind this letter, which comes in with it. */
        val glow: LetterGlow?,
    )

    init {
        // Born invisible: the title is in the scene before the first frame of the entrance.
        letters.forEach { it.entity.components[TransformComponent::class.java]?.setScaleVector(Vector3(TINY)) }
        letters.forEach { it.glow?.entity?.components?.get(TransformComponent::class.java)?.setScaleVector(Vector3(TINY)) }
    }

    /** When the last letter has landed: the entrance is over and [update] has nothing more to do. */
    private val doneAt = letters.maxOfOrNull { it.delay }?.plus(ENTRANCE_SECONDS) ?: 0f

    /**
     * Puts every letter, and the glow behind each, where they are [seconds] after the title entered.
     * Returns true once the entrance is over (and the title floats, if it is meant to), so the caller
     * can stop calling it when the title has nothing left to do.
     */
    fun update(seconds: Float): Boolean {
        letters.forEach { letter ->
            val transform = letter.entity.components[TransformComponent::class.java] ?: return@forEach
            val t = seconds * WANDER_SPEED
            val rise = if (FLOATING) letter.reach * wander(t, letter.seed) else 0f
            val side = if (FLOATING) letter.reach * SWAY * wander(t * 0.8f, letter.seed + 17f) else 0f
            val tip = if (FLOATING) TIP * wander(t * 1.1f, letter.seed + 41f) else 0f

            transform.setPosition(
                Vector3(
                    letter.restPosition.x + letter.right.x * side + letter.up.x * rise,
                    letter.restPosition.y + letter.right.y * side + letter.up.y * rise,
                    letter.restPosition.z + letter.right.z * side + letter.up.z * rise,
                ),
            )
            transform.setQuaternion(Quat(letter.facing, tip) * letter.restRotation)

            // Stretch along the volume's up, whichever of the letter's own axes that is.
            val (across, upward) = entrance(seconds - letter.delay)
            fun along(axis: Float, rest: Float) = rest * (across + (upward - across) * abs(axis))
            transform.setScaleVector(
                Vector3(
                    along(letter.up.x, letter.restScale.x),
                    along(letter.up.y, letter.restScale.y),
                    along(letter.up.z, letter.restScale.z),
                ),
            )
            // Its glow pops in with it, with the same stretch and squash: a plane, whose height is its own Z.
            letter.glow?.let { glow ->
                glow.entity.components[TransformComponent::class.java]?.setScaleVector(
                    Vector3(glow.finalScale.x * across, glow.finalScale.y * across, glow.finalScale.z * upward),
                )
            }
        }
        return !FLOATING && seconds > doneAt
    }

    companion object {
        /**
         * Makes the letters of [title] enter and float. A letter is any entity under it that has a
         * model; each keeps the place, tilt and size it has now as its rest and gets a reach worked out
         * from its own height, so the motion is the same fraction of a letter whatever the title's
         * scale. Call once the title is in the scene, with its scale already set: sizes and directions
         * are read from the live entities. The letters are shrunk to nothing at once, ready for
         * [update]. Null if it has no letters.
         */
        fun of(title: Entity, glows: Map<Entity, LetterGlow> = emptyMap()): TitleFloat? {
            val found = mutableListOf<Entity>()
            fun visit(entity: Entity) {
                entity.getChildren().forEach { child ->
                    visit(child)
                    if (child.components.has(TransformComponent::class.java) && child.components.has(ModelComponent::class.java)) {
                        found += child
                    }
                }
            }
            visit(title)
            val prepared = found.mapNotNull { entity ->
                val transform = entity.components[TransformComponent::class.java] ?: return@mapNotNull null
                val frame = entity.getParent() ?: title
                val up = frame.directionOf(Vector3(0f, 1f, 0f))
                val right = frame.directionOf(Vector3(1f, 0f, 0f))
                val facing = frame.directionOf(Vector3(0f, 0f, 1f))
                // Its height along the volume's up: the extents of its box in the parent's space, projected on that direction.
                val box = entity.getVisualBounds(frame, recursive = true).size
                val height = abs(up.x) * box.x + abs(up.y) * box.y + abs(up.z) * box.z
                if (height <= 0f) return@mapNotNull null
                Letter(
                    entity = entity,
                    restPosition = transform.position,
                    restRotation = transform.quaternion,
                    restScale = transform.scaleVector,
                    reach = height * REACH_OF_HEIGHT,
                    seed = 0f,
                    delay = 0f,
                    up = up,
                    right = right,
                    facing = facing,
                    glow = glows[entity],
                )
            }
            if (prepared.isEmpty()) return null
            // Left to right along the word, whatever order the letters are stored in.
            val ordered = prepared.sortedBy {
                it.restPosition.x * it.right.x + it.restPosition.y * it.right.y + it.restPosition.z * it.right.z
            }
            return TitleFloat(
                ordered.mapIndexed { place, letter ->
                    Letter(
                        letter.entity, letter.restPosition, letter.restRotation, letter.restScale, letter.reach,
                        seed = place * 7.31f + 3f,
                        delay = ENTRANCE_START + place * ENTRANCE_GAP,
                        up = letter.up,
                        right = letter.right,
                        facing = letter.facing,
                        glow = letter.glow,
                    )
                },
            )
        }

        /** A direction of the container's space, as a unit vector in the space of this entity's children. */
        private fun Entity.directionOf(direction: Vector3): Vector3 {
            val origin = convertPositionFrom(Vector3.ZERO, null)
            val along = convertPositionFrom(direction, null)
            val x = along.x - origin.x
            val y = along.y - origin.y
            val z = along.z - origin.z
            val length = sqrt(x * x + y * y + z * z)
            return if (length > 0f) Vector3(x / length, y / length, z / length) else direction
        }
    }
}

/**
 * The pop of one letter [elapsed] seconds into its entrance, as how much of its size it has across
 * (width and depth) and up (height). It grows from nothing, and while it grows it stretches tall,
 * squashes flat and stretches again, each bounce smaller, the width doing the opposite of the height
 * so the letter keeps its bulk, until it settles at its own size. Before [elapsed] is 0 it is
 * nothing, after the entrance it is exactly 1.
 */
private fun entrance(elapsed: Float): Pair<Float, Float> {
    if (elapsed <= 0f) return Pair(TINY, TINY)
    val p = elapsed / ENTRANCE_SECONDS
    if (p >= 1f) return Pair(1f, 1f)
    val grow = 1f - (1f - p) * (1f - p) * (1f - p)
    val bounce = exp(-4.5f * p) * sin(2f * PI.toFloat() * 2f * p) * SQUASH
    return Pair(
        maxOf(TINY, grow * (1f - bounce * 0.55f)),
        maxOf(TINY, grow * (1f + bounce)),
    )
}

/**
 * Smooth noise in -1..1 at [x]: a random value at each whole number, blended smoothly between them,
 * with a second, faster and gentler layer on top so the motion has no single rhythm. Each [seed] is
 * its own wandering.
 */
private fun wander(x: Float, seed: Float): Float =
    (valueNoise(x, seed) + 0.5f * valueNoise(x * 2.3f + 5.7f, seed + 101f)) / 1.5f

private fun valueNoise(x: Float, seed: Float): Float {
    val i = floor(x)
    val f = x - i
    val smooth = f * f * (3f - 2f * f)
    val a = hash(i, seed)
    val b = hash(i + 1f, seed)
    return a + (b - a) * smooth
}

/** A repeatable pseudo-random value in -1..1 for a whole number and a seed. */
private fun hash(i: Float, seed: Float): Float {
    val s = sin(i * 127.1f + seed * 311.7f) * 43758.547f
    return (s - floor(s)) * 2f - 1f
}

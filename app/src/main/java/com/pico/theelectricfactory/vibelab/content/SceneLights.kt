package com.pico.theelectricfactory.vibelab.content

import com.pico.spatial.core.ecs.DirectionalLightComponent
import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.ecs.TransformComponent
import com.pico.spatial.core.math.Color4
import com.pico.spatial.core.math.Quat
import com.pico.spatial.core.math.Vector3

/*
 * The lights of the volume: a key light from the front, above and to the right, a softer fill from
 * the left, so every model is lit from the front and nothing falls into shade, and cyan rim lights
 * from behind that outline them. They are
 * directional (a distant source: where they stand does not matter, only where they point), they add
 * to what the system already lights the volume with, and they cast no shadows, which is the cost of
 * a shadow map saved. Only models with a material that takes light are affected: the panels are
 * flat interface and stay as they are.
 */

/**
 * How strong the key light is, in lux. The SDK's own sample uses 2000; 2500 burned out the centres of
 * the lighter models, and light that is too strong washes colour to white, so it is kept moderate.
 */
private const val KEY_LUX = 1500f

/** The fill is a bit over half the key, which keeps the shadowed side from going flat. */
private const val FILL_LUX = 850f

/**
 * The rim lights shine from behind the models towards the viewer, so mostly their edges catch them:
 * a line of cyan along the silhouettes and in the clear coat, the same blue the panels' borders glow.
 * There are three, from behind on the left, on the right and from above, so the cyan wraps round the
 * whole outline instead of lighting one side.
 */
private const val RIM_LUX = 2600f

/** A key light slightly warm and a fill slightly cool, which reads as natural light, and a cyan rim. */
private val KEY_COLOUR = Color4(1f, 0.97f, 0.92f, 1f)
private val FILL_COLOUR = Color4(0.9f, 0.95f, 1f, 1f)
private val RIM_COLOUR = Color4(0.2f, 0.7f, 1f, 1f)

/** The lights to add to the scene. */
internal fun sceneLights(): List<Entity> =
    listOf(
        light(KEY_COLOUR, KEY_LUX, yaw = 0.25f, pitch = -0.6f),
        light(FILL_COLOUR, FILL_LUX, yaw = -0.6f, pitch = -0.2f),
        // Half a turn about the vertical axis: they shine from behind the board, towards the viewer.
        light(RIM_COLOUR, RIM_LUX, yaw = Math.PI.toFloat() - 0.75f, pitch = -0.1f),
        light(RIM_COLOUR, RIM_LUX, yaw = Math.PI.toFloat() + 0.75f, pitch = -0.1f),
        light(RIM_COLOUR, RIM_LUX * 0.8f, yaw = Math.PI.toFloat(), pitch = -0.6f),
    )

/**
 * A directional light entity. A directional light shines along its entity's forward (-Z) axis, so it
 * is aimed by turning the entity: [yaw] about the vertical axis, then [pitch] about the sideways one
 * (negative tips it to shine downwards), both in radians.
 */
private fun light(colour: Color4, lux: Float, yaw: Float, pitch: Float): Entity =
    Entity().apply {
        components.set(DirectionalLightComponent(colour, lux))
        val aim = Quat(Vector3(0f, 1f, 0f), yaw) * Quat(Vector3(1f, 0f, 0f), pitch)
        val transform = components[TransformComponent::class.java] ?: TransformComponent().also { components.set(it) }
        transform.setQuaternion(aim)
    }

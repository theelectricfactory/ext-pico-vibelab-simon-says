package com.pico.theelectricfactory.vibelab.content

import android.util.Log
import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.ecs.ModelComponent
import com.pico.spatial.core.ecs.TransformComponent
import com.pico.spatial.core.ecs.resource.BlendingMode
import com.pico.spatial.core.ecs.resource.UnlitMaterial
import com.pico.spatial.core.math.Color4
import com.pico.spatial.core.math.Vector3

/*
 * The glow behind the title: a soft blob of colour behind each letter, red behind SIMON and blue
 * behind SAYS, which together make one bar of light. Each blob comes in with its letter, with the same
 * pop (see `TitleFloat`), so the glow is painted as the word is, and the whole reads as one piece.
 *
 * The blobs are made out of the scene's single glow plane, the way the pieces' halos are (see
 * `makeHalos` in `SimonPads.kt`): a copy per letter, on an unlit material the colour is added through, so
 * black adds nothing and the plane has no visible edge or background.
 */

/** The title's glow plane in the Editor scene: one, which is copied for every letter. */
internal const val TITLE_GLOW_NODE = "Glow_Title"

/** How strong the glow is: the unlit colour is multiplied by this and added to what is behind. */
private const val TITLE_GLOW_LEVEL = 0.7f

/**
 * How much bigger than its letter a letter's blob is, across and up. The blobs overlap their
 * neighbours, so they run together into one band; the extra height lets the light spill above and
 * below the word.
 */
private const val GROW_ACROSS = 2.2f
private const val GROW_UP = 2.6f

/** A letter's glow: its entity and the scale it ends up at, which the entrance grows it to. */
internal class LetterGlow(val entity: Entity, val finalScale: Vector3)

/** This entity and everything under it that has a model. */
private fun Entity.modelParts(): List<Entity> =
    (if (components.has(ModelComponent::class.java)) listOf(this) else emptyList()) +
        getChildren().flatMap { it.modelParts() }

/**
 * Makes the glow of every letter of [title], out of [template] (the Editor's plane, which is hidden),
 * and hands each to [add] to be put in the scene. A letter is told apart as SIMON's or SAYS' by its
 * name, as in [paintTitle]. [spot] is where the title's middle ends up and [titleWidth] how wide it
 * ends up: the letters' boxes are read before the title's new place and scale have reached the
 * engine, so they are scaled by how much the title will change. Returns each letter's glow, by letter.
 */
internal fun makeLetterGlows(
    title: Entity,
    template: Entity,
    spot: Vector3,
    titleWidth: Float,
    add: (Entity) -> Unit,
): Map<Entity, LetterGlow> {
    val titleBox = title.getVisualBounds(null)
    if (titleBox.size.x <= 0f) return emptyMap()
    val ratio = titleWidth / titleBox.size.x
    val authored = template.components[TransformComponent::class.java]?.scaleVector ?: Vector3(1f)
    val unit = template.getVisualBounds(null).size.x / authored.x
    if (unit <= 0f) {
        Log.w("TitleGlow", "'$TITLE_GLOW_NODE' has no size, no glow")
        return emptyMap()
    }
    val glows = mutableMapOf<Entity, LetterGlow>()
    title.modelParts().forEach { letter ->
        val name = letter.getName()
        val pad = when {
            name.startsWith("Simon", ignoreCase = true) -> Pad.Red
            name.startsWith("Says", ignoreCase = true) -> Pad.Blue
            else -> return@forEach
        }
        val texture = haloTextureFor(pad) ?: return@forEach
        val copy = template.clone(Entity.CloneOptions(recursive = true)) ?: return@forEach
        val box = letter.getVisualBounds(null)
        val centre = Vector3(
            spot.x + (box.center.x - titleBox.center.x) * ratio,
            spot.y + (box.center.y - titleBox.center.y) * ratio,
            spot.z + (box.center.z - titleBox.center.z) * ratio,
        )
        val scale = Vector3(
            box.size.x * ratio * GROW_ACROSS / unit,
            authored.y * ratio,
            box.size.y * ratio * GROW_UP / unit,
        )
        copy.setName("TitleGlow_$name")
        copy.enabled = true
        copy.components[TransformComponent::class.java]?.apply {
            setPosition(centre)
            setScaleVector(scale)
        }
        // A material that no light touches, added over the background and not written to the depth buffer.
        val material = UnlitMaterial.create(BlendingMode.ADD).apply {
            setBaseColorTexture(texture)
            setBaseColor(Color4(TITLE_GLOW_LEVEL, TITLE_GLOW_LEVEL, TITLE_GLOW_LEVEL, 1f))
            setOpacity(1f)
            setDepthWrite(false)
        }
        copy.components[ModelComponent::class.java]?.materials?.set(0, material)
        add(copy)
        glows[letter] = LetterGlow(copy, scale)
    }
    template.enabled = false
    return glows
}

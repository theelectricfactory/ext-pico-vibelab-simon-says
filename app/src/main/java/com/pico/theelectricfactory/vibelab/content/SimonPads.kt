package com.pico.theelectricfactory.vibelab.content

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Log
import kotlinx.coroutines.yield
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.ecs.HoverEffectComponent
import com.pico.spatial.core.ecs.InteractableComponent
import com.pico.spatial.core.ecs.ModelComponent
import com.pico.spatial.core.ecs.TransformComponent
import com.pico.spatial.core.ecs.resource.BlendingMode
import com.pico.spatial.core.ecs.resource.PhysicallyBasedMaterial
import com.pico.spatial.core.ecs.resource.TextureResource
import com.pico.spatial.core.ecs.resource.UnlitMaterial
import com.pico.spatial.core.math.Color4
import com.pico.spatial.core.math.Vector3
import com.pico.spatial.ui.foundation.gesture.TargetEntity
import com.pico.spatial.ui.foundation.gesture.detectSpatialTapGesture
import kotlin.math.hypot

/**
 * The Simon pads, in slot order: the order the board fills up as the difficulty grows (see
 * [Difficulty]) and the reading order of their layout. [nodeName] names the pad's cube: the scene
 * has a single cube, [CUBE_NODE], and [setUpPads] makes one cube per pad out of it under these names.
 * The other sets are found by node name too (see [nodeIn]); the names are the contract with the
 * Spatial Editor scene. [hex] is the pad's colour, as `0xRRGGBB`, and the one place it is written: the
 * panels draw their chips and numbers in it (see `Pad.color`) and the models are painted in it, so
 * the 2D and the 3D are the same colour.
 */
internal enum class Pad(val nodeName: String, val hex: Long) {
    Green("PadGreen", 0x22E07A),
    Red("PadRed", 0xFF3355),
    Yellow("PadYellow", 0xFFD21A),
    Blue("PadBlue", 0x3399FF),
    Purple("PadPurple", 0xA65BFF),
    Pink("PadPink", 0xFF5FB0),
    ;

    /**
     * The colour the 3D models are painted in, as `0xRRGGBB`: [hex] made more saturated and a touch
     * brighter ([SATURATION_BOOST]). The panels keep [hex]; the models need more because light on a
     * model washes colour out and the panels are self-lit.
     */
    val vivid: Int = vividRgb(hex)

    /** [vivid] in linear space, which is what a material's base colour is. */
    val body: Color4 = Color4(linear((vivid shr 16).toLong()), linear((vivid shr 8).toLong()), linear(vivid.toLong()), 1f)
}

/**
 * How much more saturated than the panels' colours the 3D models are: 1.3 takes a pastel violet or
 * pink to a deep, neon one. The light on a model dilutes its colour (the lights and the clear coat
 * add white), so the paint has to be richer than what is meant to be seen.
 */
private const val SATURATION_BOOST = 1.3f

/** [hex] with its saturation multiplied by [SATURATION_BOOST] (up to full) and its brightness by 1.05, as `0xRRGGBB`. */
private fun vividRgb(hex: Long): Int {
    val hsv = FloatArray(3)
    android.graphics.Color.RGBToHSV(((hex shr 16) and 0xFF).toInt(), ((hex shr 8) and 0xFF).toInt(), (hex and 0xFF).toInt(), hsv)
    hsv[1] = minOf(1f, hsv[1] * SATURATION_BOOST)
    hsv[2] = minOf(1f, hsv[2] * 1.05f)
    return android.graphics.Color.HSVToColor(hsv) and 0xFFFFFF
}

/** One 8-bit sRGB channel of [rgb] (its lowest byte) as a linear value. */
private fun linear(rgb: Long): Float {
    val c = (rgb and 0xFF) / 255f
    return if (c <= 0.04045f) c / 12.92f else Math.pow(((c + 0.055f) / 1.055f).toDouble(), 2.4).toFloat()
}

/**
 * Each pad's model in the sets other than the cubes: its node in the scene, or null when the theme has
 * no set there. Candies are matched to the pads by colour (the star is green, the cherries red, the
 * ring yellow, the jelly blue, the marshmallow pink-ish and the sugared heart red and white). Mushrooms
 * have no such colours, so they are matched by how distinct they look on a board: the pale enoki, the
 * red fly agaric, the yellow chanterelle, the white champignon, the brown eryngii and the amber honey
 * mushroom. The presents are matched by their wrapping: green, blue and purple as named, the red heart,
 * the orange six-sided box for yellow and the pink square one. Like [Pad.nodeName], the names are the
 * contract with the Editor scene.
 */
private fun Pad.nodeIn(theme: GameTheme): String? =
    when (theme) {
        GameTheme.Classic -> nodeName
        GameTheme.Candy -> when (this) {
            Pad.Green -> "Candy_star"
            Pad.Red -> "Candy_cherries"
            Pad.Yellow -> "Candy_ring"
            Pad.Blue -> "Candy_blue_jelly"
            Pad.Purple -> "Candy_marshmallow"
            Pad.Pink -> "Candy_heart"
        }
        GameTheme.Mushrooms -> when (this) {
            Pad.Green -> "Mushrooms_enoki"
            Pad.Red -> "Mushrooms_fly_agaric"
            Pad.Yellow -> "Mushrooms_chanterelle"
            Pad.Blue -> "Mushrooms_champignon"
            Pad.Purple -> "Mushrooms_eryngii"
            Pad.Pink -> "Mushrooms_honey"
        }
        GameTheme.Presents -> when (this) {
            Pad.Green -> "Presents_green"
            Pad.Red -> "Presents_heart"
            Pad.Yellow -> "Presents_6sided"
            Pad.Blue -> "Presents_blue"
            Pad.Purple -> "Presents_purple"
            Pad.Pink -> "Presents_square"
        }
    }

/** The one cube the Editor scene has; every cube pad is a copy of it. */
private const val CUBE_NODE = "Pad"

/** Where the layout is centred, in the scene's own space: the middle of the board. */
private const val LAYOUT_CENTER_X = -0.1626f
private const val LAYOUT_CENTER_Y = 0.0054f
internal val BOARD_CENTRE = Vector3(LAYOUT_CENTER_X, LAYOUT_CENTER_Y, 0f)

/** Distance between neighbouring pad centres in the two-column board. */
private const val COLUMN_SPACING = 0.24f
private const val ROW_SPACING = 0.245f

/** The size of one piece, in meters, before [DENSE_PAD_FACTOR]: every model is authored to about 0.2 m. */
private const val PIECE_SIZE = 0.2f

/** Three columns would be wider than the board's room, so those layouts shrink their pads by this much. */
private const val DENSE_PAD_FACTOR = 0.75f

private const val TAG = "SimonPads"
private val NO_GLOW = Color4(0f, 0f, 0f, 1f)

/**
 * What a lit pad glows with, whatever the pad or the theme: white, not the pad's colour. A bit under
 * full white, because the glow is added on top of the model's own colours and full white washes them
 * out entirely.
 */
private const val GLOW_LEVEL = 0.8f
private val GLOW_ON = Color4(GLOW_LEVEL, GLOW_LEVEL, GLOW_LEVEL, 1f)

/** How much of its [Pad.body] colour a cube pad's body keeps. */
private const val BODY_LEVEL = 0.9f

/**
 * Every model a loaded scene copy has for the pads: one entity per pad for each theme that has a set
 * in the scene. Only the set of the chosen theme is on the board at a time (see [arrangePads]); the
 * others are switched off. [authoredScale] is the size each entity was given in the Editor, which the
 * layout keeps instead of imposing one: a 2 m cube is authored at 0.1, a candy at 1.
 */
internal class PadModels(
    val byTheme: Map<GameTheme, Map<Pad, Entity>>,
    private val authoredScale: Map<Entity, Vector3>,
    /** The glow plane behind each pad, if the scene has one (see [makeHalos]). */
    val halos: Map<Pad, Entity> = emptyMap(),
    /** How wide a halo plane is at a scale of 1, in meters. */
    val haloUnit: Float = 0f,
    /** How far in front of the board's plane (negative: behind) the halos stand: where the plane was put in the Editor. */
    val haloZ: Float = 0f,
) {
    val isEmpty: Boolean get() = byTheme.values.all { it.isEmpty() }

    private val preparers = mutableMapOf<GameTheme, () -> Unit>()

    /** What a theme's set needs done before it is first shown (painting it, making it tappable): [prepare] runs it, once. */
    fun onFirstShow(theme: GameTheme, prepare: () -> Unit) {
        preparers[theme] = prepare
    }

    /** Does what [theme]'s set needs before it is shown, if that has not been done: only the theme in use is ever painted. */
    fun prepare(theme: GameTheme) {
        preparers.remove(theme)?.invoke()
    }

    /** The theme whose set is actually shown for [theme]: the same one, or the cubes if the scene has no set for it. */
    fun shownFor(theme: GameTheme): GameTheme = if (theme in byTheme) theme else GameTheme.Classic

    fun entities(theme: GameTheme): Map<Pad, Entity> = byTheme[shownFor(theme)].orEmpty()

    fun scaleOf(entity: Entity): Vector3 = authoredScale[entity] ?: Vector3(1f)

    private val arrangedScale = mutableMapOf<Entity, Vector3>()

    /** The size [arrangePads] last gave [entity]: what a pulse returns to. */
    fun arrangedScaleOf(entity: Entity): Vector3? = arrangedScale[entity]

    fun rememberArranged(entity: Entity, scale: Vector3) {
        arrangedScale[entity] = scale
    }

    /** The pad that [entity], or one of the entities above it, stands for: a tap can land on a part of a model. */
    fun padOf(entity: Entity): Pad? {
        generateSequence(entity) { it.getParent() }.forEach { candidate ->
            byTheme.values.forEach { set ->
                set.entries.firstOrNull { it.value == candidate }?.let { return it.key }
            }
        }
        return null
    }

    fun forEveryEntity(action: (Entity) -> Unit) = byTheme.values.forEach { set -> set.values.forEach(action) }

    companion object {
        val EMPTY = PadModels(emptyMap(), emptyMap())
    }
}

/** This entity and everything under it that has a model. */
private fun Entity.modelEntities(): List<Entity> =
    (if (components.has(ModelComponent::class.java)) listOf(this) else emptyList()) +
        getChildren().flatMap { it.modelEntities() }

/** Every PBR material of this entity's models: a candy may be made of more than one part. */
private fun Entity.pbrMaterials(): List<PhysicallyBasedMaterial> =
    modelEntities().flatMap { model ->
        model.components[ModelComponent::class.java]?.materials?.filterIsInstance<PhysicallyBasedMaterial>().orEmpty()
    }

/** A one-pixel white texture: standing in for a model's colour texture it makes the base colour the whole colour. Null if it cannot be made. */
private var flatWhiteMade: TextureResource? = null

/**
 * The flat white texture, made the first time it is asked for. A failure is not remembered (the engine
 * can refuse a texture for a while when it is short of memory): it is simply tried again next time.
 */
private fun flatWhite(): TextureResource? {
    flatWhiteMade?.let { return it }
    return runCatching {
        TextureResource.create(Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888).apply { eraseColor(android.graphics.Color.WHITE) })
    }.onFailure { Log.w(TAG, "Could not make the flat texture, models keep their own colours", it) }
        .getOrNull()
        .also { flatWhiteMade = it }
}

/** How glossy the pieces are: the lower the roughness, the sharper their highlights and reflections. */
private const val PIECE_ROUGHNESS = 0.5f


/** Plastic is not a metal: the shine comes from the surface, not from tinted reflections. */
private const val PLASTIC_METALLIC = 0f

/**
 * How dark a model gets where its map is darkest, as a fraction of its colour: the self-shadow. The
 * map says how thick and lit each part is, so the colour fades towards the edges and the hollows and
 * is full where the model is thickest: the same lit-centre, dark-edge degradé the panels have.
 */
private const val SHADE_FLOOR = 0.2f

/**
 * The cubes' shade is a little stronger than the other models': their map is a plain gradient on
 * every face, and a cube is all flat faces, so it needs more to read as a solid, but not much: 0.08
 * with a curve of 1.6 was too much. Their floor is lower, and the curve [CUBE_SHADE_CURVE] keeps the
 * middle of each face bright and drops the shade towards its edges.
 */
private const val CUBE_SHADE_FLOOR = 0.4f

/**
 * The mushrooms are shaded less deeply: their maps have more dark ground (thin stems, hollow caps),
 * so with the same floor they came out a little darker than the other sets.
 */
private const val MUSHROOM_SHADE_FLOOR = 0.4f

/**
 * The title is shaded much less than the pieces: its letters are big and close, so the whole range of
 * the shade would show as too hard a difference between the brightest and the darkest point.
 */
private const val TITLE_SHADE_FLOOR = 0.6f
private const val CUBE_SHADE_CURVE = 1.2f

/**
 * The side, in pixels, of the textures made from the maps. The shade is a smooth degradé, so a
 * quarter of the maps' pixels is plenty, and there are over twenty textures to create on the main
 * thread while the scene loads.
 */
private const val LOOK_SIZE = 256

/** The share of a map's pixels that count as its brightest: the map is stretched so these reach full brightness. */
private const val MAP_BRIGHT_SHARE = 0.98f

private val lookTextures = mutableMapOf<String, TextureResource>()

/**
 * The colour texture of the model in scene node [node] painted for [pad]: the pad's colour shaded by
 * the model's map. The map is the model's own emissive map (a grey picture of how thick and glowing
 * each part is), kept in `res/raw` as `opacity_<node>.png` because the SDK's material has no shading
 * map of its own: the shade is in the texture's colour. Bright parts are the lighter. The map is first
 * stretched so its brightest parts are full brightness, as the maps are mostly dark. Null if the model
 * has no map.
 */
private fun lookTextureFor(context: Context, node: String, pad: Pad): TextureResource? {
    val key = "$node|${pad.hex}"
    lookTextures[key]?.let { return it }
    return runCatching {
        val id = context.resources.getIdentifier("opacity_" + node.lowercase(), "raw", context.packageName)
        if (id == 0) return@runCatching null
        val map = BitmapFactory.decodeResource(context.resources, id) ?: return@runCatching null
        val width = map.width
        val height = map.height
        val pixels = IntArray(width * height)
        map.getPixels(pixels, 0, width, 0, 0, width, height)

        // Where the map's brightest 2 % begin, so that they and everything above can be full brightness.
        val histogram = IntArray(256)
        pixels.forEach { histogram[(it shr 16) and 0xFF]++ }
        var seen = 0
        var bright = 255
        while (bright > 0 && seen < pixels.size * (1f - MAP_BRIGHT_SHARE)) {
            seen += histogram[bright]
            bright--
        }
        val stretch = 255f / maxOf(bright, 64)

        // The cubes are shaded harder than the other models.
        val cube = node == CUBE_NODE
        val floor = when {
            cube -> CUBE_SHADE_FLOOR
            node.startsWith("Mushrooms_") -> MUSHROOM_SHADE_FLOOR
            node.startsWith("Title_") -> TITLE_SHADE_FLOOR
            else -> SHADE_FLOOR
        }
        val curve = if (cube) CUBE_SHADE_CURVE else 1f
        val red = (pad.vivid shr 16) and 0xFF
        val green = (pad.vivid shr 8) and 0xFF
        val blue = pad.vivid and 0xFF
        // Sampled down to LOOK_SIZE: every step-th pixel of every step-th row.
        val step = maxOf(1, width / LOOK_SIZE)
        val side = width / step
        val look = IntArray(side * side)
        for (y in 0 until side) {
            for (x in 0 until side) {
                val brightness = minOf(1f, ((pixels[(y * step) * width + x * step] shr 16) and 0xFF) * stretch / 255f)
                val shade = floor + (1f - floor) * Math.pow(brightness.toDouble(), curve.toDouble()).toFloat()
                look[y * side + x] = (0xFF shl 24) or
                    ((red * shade).toInt() shl 16) or
                    ((green * shade).toInt() shl 8) or
                    (blue * shade).toInt()
            }
        }
        val texture = Bitmap.createBitmap(side, side, Bitmap.Config.ARGB_8888)
            .apply { setPixels(look, 0, side, 0, 0, side, side) }
            .let { TextureResource.create(it) }
        lookTextures[key] = texture
        texture
    }.onFailure { Log.w(TAG, "Could not make the look of '$node', it stays flat", it) }.getOrNull()
}

/**
 * Paints a pad's model in the pad's [Pad.body] colour, whatever model it is, and gives it the same
 * glossy plastic finish: the cubes are colourless anyway, and the textured ones (candies, mushrooms,
 * presents) lose their colour, roughness and metal textures to a plain white one, so the factors set
 * here are the whole value and every theme is made by the same system. The models keep their shape
 * detail: their normal and occlusion maps are left alone. The finish has a roughness of
 * [PIECE_ROUGHNESS] and no metal, and is opaque; where a [look] is given (see [lookTextureFor])
 * it is also shaded by the model's map, else flat. The clear coat, where a model has one, comes from the scene (the
 * SDK's PBR material 6.1.9 has no setter for it). Every pad has its own material, so painting one does
 * not touch the others.
 *
 * PENDING (export, for a lighter load): of the four 1024 px textures each Candy, Mushrooms and Presents
 * model carries, the app only uses the normal map and the occlusion map. The colour, the roughness
 * and metal map are replaced here, and the emissive map is kept apart as `opacity_<node>.png` in
 * `res/raw`. Exporting the models with only those two maps (at 512 px) would cut the scene's load by
 * about three quarters. The masks would then have to be remade from the new exports.
 */
private fun Entity.paint(pad: Pad, look: TextureResource? = null) {
    val materials = pbrMaterials()
    if (materials.isEmpty()) {
        Log.w(TAG, "'${pad.nodeName}' has no PBR material, cannot paint")
        return
    }
    val body = pad.body
    val colour = Color4(body.red * BODY_LEVEL, body.green * BODY_LEVEL, body.blue * BODY_LEVEL, 1f)
    val white = flatWhite()
    materials.forEach {
        // With a look the colour texture is it: the colour already shaded. Without one, the flat white
        // lets the base colour be the whole colour; and if there is not even that (the engine refused
        // it), the base colour still tints whatever the model has, so a model is never left uncoloured.
        (look ?: white)?.let { colourTexture -> it.setBaseColorTexture(colourTexture) }
        white?.let { flat ->
            it.setRoughnessTexture(flat)
            it.setMetallicTexture(flat)
        }
        // The look already has the colour in it, so the base colour that multiplies it is white.
        it.setBaseColor(if (look != null) Color4(1f, 1f, 1f, 1f) else colour)
        it.setFinish(PIECE_ROUGHNESS)
    }
}

/** The plastic finish itself: the given [roughness], no metal, and opaque. */
private fun PhysicallyBasedMaterial.setFinish(roughness: Float) {
    setRoughness(roughness)
    setMetallic(PLASTIC_METALLIC)
    setBlendingMode(BlendingMode.OPAQUE)
    setOpacity(1f)
}

/**
 * Paints the title like the pieces: every letter in the colour of a pad, with the same finish
 * ([PIECE_ROUGHNESS], no metal, opaque) and the same shading from the letter's own map (see
 * [lookTextureFor]; the maps are `opacity_title_<letter>.png`). SIMON is all one red, [Pad.Red], and
 * SAYS all one blue, [Pad.Blue], whatever colours the model came with. A letter is told apart by its
 * entity's name, which starts with `Simon` or `Says` (`Says_S2` is the second S of SAYS); one that
 * is neither is left as it came, and said so in the log. The clear coat comes from the scene.
 */
internal fun Entity.paintTitle(context: Context) {
    switchGlowOff()
    modelEntities().forEach { letter ->
        val name = letter.getName()
        val pad = when {
            name.startsWith("Simon", ignoreCase = true) -> Pad.Red
            name.startsWith("Says", ignoreCase = true) -> Pad.Blue
            else -> {
                Log.w(TAG, "Title part '$name' is neither SIMON nor SAYS, left as it came")
                return@forEach
            }
        }
        letter.paint(pad, lookTextureFor(context, "Title_$name", pad))
    }
}

/**
 * Switches a model's emissive off, ready for [setGlow]. Models arrive from the Editor with whatever
 * emissive their file carried (the converter leaves a white one), which would make every pad look lit
 * from the start; the emissive is a colour that multiplies any emissive texture, so black is off
 * whatever the model has.
 */
private fun Entity.switchGlowOff() = pbrMaterials().forEach { it.setEmissiveColor(NO_GLOW) }

/** Makes a pad's model tappable: a collision shape plus an [InteractableComponent], the pair a spatial tap needs to reach an entity, and a [HoverEffectComponent] for the system-drawn highlight. */
private fun Entity.makeTappable() {
    createCollisionShapes(recursive = true)
    components.set(InteractableComponent())
    components.set(HoverEffectComponent())
}

/**
 * Finds every pad model in a loaded scene (the cubes, and each other theme's set if the scene has it
 * whole) and makes each tappable. Main thread only.
 */
internal fun setUpPads(scene: Entity, context: Context): PadModels {
    makeCubePads(scene)

    val cubes = Pad.entries
        .mapNotNull { pad ->
            val entity = scene.findEntity(pad.nodeName)
            if (entity == null) {
                Log.w(TAG, "Pad node '${pad.nodeName}' not found in the scene")
                return@mapNotNull null
            }
            pad to entity
        }
        .toMap()

    // The other sets are only worth showing whole: with a model missing the board would have a hole.
    val others = GameTheme.entries.filter { it != GameTheme.Classic }.mapNotNull { theme ->
        val found = Pad.entries
            .mapNotNull { pad -> pad.nodeIn(theme)?.let { node -> scene.findEntity(node)?.let { pad to it } } }
            .toMap()
        when {
            found.isEmpty() -> null
            found.size < Pad.entries.size -> {
                Log.w(TAG, "$theme set incomplete (${found.keys}), using cubes")
                null
            }
            else -> theme to found
        }
    }

    val sets = buildMap {
        put(GameTheme.Classic, cubes)
        others.forEach { (theme, set) -> put(theme, set) }
    }
    val scales = sets.values.flatMap { it.values }.associateWith {
        it.components[TransformComponent::class.java]?.scaleVector ?: Vector3(1f)
    }
    val (halos, haloUnit, haloZ) = makeHalos(scene)
    val models = PadModels(sets, scales, halos, haloUnit, haloZ)

    // A set is painted and made tappable the first time it is shown, not all at the start: painting means
    // a texture and a material per model, and only the theme in use is ever on the board.
    sets.forEach { (theme, set) ->
        models.onFirstShow(theme) {
            set.forEach { (pad, entity) ->
                val node = if (theme == GameTheme.Classic) CUBE_NODE else pad.nodeIn(theme)
                entity.paint(pad, node?.let { lookTextureFor(context, it, pad) })
                entity.makeTappable()
                entity.switchGlowOff()
            }
        }
    }
    return models
}

/**
 * Makes the cube pads out of the scene's single cube: the cube itself becomes the first pad and the
 * others are copies of it next to it, so the board can have as many cubes as it needs without the
 * Editor project having them. Done before anything is painted or made tappable, so a copy starts as a
 * plain copy of the original; the layout moves it where it belongs. Every copy gets its own material,
 * so painting one leaves the others alone. A scene that already names its cubes is left as it is.
 */
private fun makeCubePads(scene: Entity) {
    val template = scene.findEntity(CUBE_NODE) ?: scene.findEntity(Pad.entries.first().nodeName) ?: return
    val parent = template.getParent() ?: return
    Pad.entries.forEachIndexed { index, pad ->
        if (scene.findEntity(pad.nodeName) != null) return@forEachIndexed
        if (index == 0) {
            template.setName(pad.nodeName)
            return@forEachIndexed
        }
        val copy = template.clone(Entity.CloneOptions(recursive = true))
        if (copy == null) {
            Log.w(TAG, "Could not copy the cube for '${pad.nodeName}'")
            return@forEachIndexed
        }
        copy.setName(pad.nodeName)
        parent.addChild(copy)
    }
}

/** The node each theme's card in the setup panel shows in 3D: the one that says the theme at a glance. */
private fun previewNode(theme: GameTheme): String =
    when (theme) {
        GameTheme.Classic -> CUBE_NODE
        GameTheme.Presents -> "Presents_6sided"
        GameTheme.Mushrooms -> "Mushrooms_chanterelle"
        GameTheme.Candy -> "Candy_cherries"
    }

/** The pad whose colour a theme's card paints its model with: a different one for each card, so the four are told apart at a glance. */
private fun previewPad(theme: GameTheme): Pad =
    when (theme) {
        GameTheme.Classic -> Pad.Blue
        GameTheme.Presents -> Pad.Purple
        GameTheme.Mushrooms -> Pad.Yellow
        GameTheme.Candy -> Pad.Red
    }

/**
 * A copy of the model each theme's card shows in 3D, for the themes the scene has one of. Made before
 * the pads are set up, so the copies are not tappable and the cube is still named [CUBE_NODE]; the
 * copies start with their glow off and each is painted in its own colour (see [previewPad]).
 */
internal fun Entity.cloneThemePreviews(context: Context): Map<GameTheme, Entity> =
    GameTheme.entries
        .mapNotNull { theme ->
            val copy = findEntity(previewNode(theme))?.clone(Entity.CloneOptions(recursive = true)) ?: return@mapNotNull null
            copy.switchGlowOff()
            copy.paint(previewPad(theme), lookTextureFor(context, previewNode(theme), previewPad(theme)))
            theme to copy
        }
        .toMap()

/** The glow plane in the Editor scene: one, which [makeHalos] copies for every pad. */
private const val GLOW_NODE = "Glow"

/** How much bigger than its piece a halo is, side to side: the glow reaches this far past the piece. */
private const val HALO_SPREAD = 1.6f

/**
 * How strong a halo glows: always the same, whether its pad is lit or not. It is the colour behind
 * the piece, not a signal. The unlit colour is multiplied by this and added to what is behind.
 */
private const val HALO_LEVEL = 0.7f

/** How much of its colour's saturation a halo keeps: a halo in the full colour looks like paint, in less it looks like light. */
private const val HALO_SATURATION = 0.55f

/** Side, in pixels, of the halo texture: it is a soft degradé, so small is plenty. */
private const val HALO_TEXTURE_SIZE = 128

private val haloTextures = mutableMapOf<Long, TextureResource>()

/**
 * The texture of a pad's halo: its colour, less saturated ([HALO_SATURATION]), at full strength in the
 * middle and fading smoothly to black at the edge. The colour itself fades, not an alpha: the halo is
 * blended by adding it to what is behind (see [makeHalos]), and adding black adds nothing, so the
 * plane has no visible edge or background, whatever the engine does with alpha.
 */
internal fun haloTextureFor(pad: Pad): TextureResource? {
    haloTextures[pad.hex]?.let { return it }
    return runCatching {
        val side = HALO_TEXTURE_SIZE
        val hsv = FloatArray(3)
        android.graphics.Color.RGBToHSV((pad.vivid shr 16) and 0xFF, (pad.vivid shr 8) and 0xFF, pad.vivid and 0xFF, hsv)
        hsv[1] *= HALO_SATURATION
        val colour = android.graphics.Color.HSVToColor(hsv)
        val red = (colour shr 16) and 0xFF
        val green = (colour shr 8) and 0xFF
        val blue = colour and 0xFF
        val pixels = IntArray(side * side)
        val half = (side - 1) / 2f
        for (y in 0 until side) {
            for (x in 0 until side) {
                val distance = hypot((x - half) / half, (y - half) / half)
                val falloff = (1f - distance).coerceIn(0f, 1f)
                // A gentle curve: bright in the middle, a long soft tail that reaches exactly black at the edge.
                val strength = falloff * falloff * (3f - 2f * falloff)
                pixels[y * side + x] = (0xFF shl 24) or
                    ((red * strength).toInt() shl 16) or
                    ((green * strength).toInt() shl 8) or
                    (blue * strength).toInt()
            }
        }
        val texture = Bitmap.createBitmap(side, side, Bitmap.Config.ARGB_8888)
            .apply { setPixels(pixels, 0, side, 0, 0, side, side) }
            .let { TextureResource.create(it) }
        haloTextures[pad.hex] = texture
        texture
    }.onFailure { Log.w(TAG, "Could not make the halo of ${pad.nodeName}", it) }.getOrNull()
}

/**
 * Makes a glowing plane for every pad, out of the scene's single [GLOW_NODE] plane, which stays
 * hidden: a copy per pad, named `Glow<Pad>`, next to it. Each copy is given the pad's colour as a soft
 * radial degradé on an unlit material, added to what is behind it and not blended over it: black adds
 * nothing, so the plane is invisible except for the glow. It is not written to the depth buffer, so it
 * never hides the piece or another halo. The halos stand at the depth the plane has in the Editor,
 * which is the middle of the pieces: the pieces hide the part of the glow that is behind them, so it
 * shows around them and through any hole. Returns the halos, how wide one is at a scale of 1 and that
 * depth; no halos if the scene has no such plane.
 */
private fun makeHalos(scene: Entity): Triple<Map<Pad, Entity>, Float, Float> {
    val template = scene.findEntity(GLOW_NODE) ?: return Triple(emptyMap(), 0f, 0f)
    val parent = template.getParent() ?: return Triple(emptyMap(), 0f, 0f)
    // Where the plane was put, in depth: the halos stand there, in the middle of the pieces, as in the Editor.
    val z = template.components[TransformComponent::class.java]?.position?.z ?: 0f
    val authored = template.components[TransformComponent::class.java]?.scaleVector ?: Vector3(1f)
    val unit = template.getVisualBounds(null).size.x / authored.x
    if (unit <= 0f) {
        Log.w(TAG, "'$GLOW_NODE' has no size, no halos")
        return Triple(emptyMap(), 0f, 0f)
    }
    val halos = Pad.entries.mapNotNull { pad ->
        val texture = haloTextureFor(pad) ?: return@mapNotNull null
        val copy = template.clone(Entity.CloneOptions(recursive = true)) ?: return@mapNotNull null
        copy.setName("Glow${pad.name}")
        parent.addChild(copy)
        // A material that no light touches: any lit material, even a black one, still reflects the lights and
        // the room a little, and added over the background that shows as a grey square.
        val material = UnlitMaterial.create(BlendingMode.ADD).apply {
            setBaseColorTexture(texture)
            setBaseColor(Color4(HALO_LEVEL, HALO_LEVEL, HALO_LEVEL, 1f))
            setOpacity(1f)
            setDepthWrite(false)
        }
        copy.components[ModelComponent::class.java]?.materials?.set(0, material)
        pad to copy
    }.toMap()
    template.enabled = false
    return Triple(halos, unit, z)
}

/**
 * Makes ahead of time the textures the first screen needs: the flat one, the halos, the title's looks, the
 * cards' models and the shown [theme]'s pieces. They are small, and the scene loads tens of big
 * ones: made first they are in place before the engine can run short of room for them, which it has
 * done on a memory-starved emulator, leaving models without their colour. A [yield] between groups
 * lets the screen draw in between, so the panels do not freeze while this runs.
 */
internal suspend fun prewarmTextures(context: Context, theme: GameTheme) {
    flatWhite()
    Pad.entries.forEach { haloTextureFor(it) }
    yield()
    listOf("Simon_I", "Simon_M", "Simon_N", "Simon_O", "Simon_S").forEach { lookTextureFor(context, "Title_$it", Pad.Red) }
    listOf("Says_A", "Says_S", "Says_S2", "Says_Y").forEach { lookTextureFor(context, "Title_$it", Pad.Blue) }
    yield()
    GameTheme.entries.forEach { lookTextureFor(context, previewNode(it), previewPad(it)) }
    yield()
    Pad.entries.forEach { pad ->
        val node = if (theme == GameTheme.Classic) CUBE_NODE else pad.nodeIn(theme)
        node?.let { lookTextureFor(context, it, pad) }
    }
}

/**
 * Puts the pads of [difficulty] on the board in the set of [theme] and switches everything else off.
 * Items fill a grid in slot order, left to right and top to bottom; the last row of Medium has two,
 * centred like the layout preview on the difficulty card. Positions are in the scene's own space. Each
 * model keeps the size it was authored with (shrunk for the
 * three-column boards) and its own orientation. Main thread only.
 */
internal fun arrangePads(models: PadModels, difficulty: Difficulty, theme: GameTheme) {
    val shown = models.shownFor(theme)
    models.prepare(shown)
    val dense = difficulty.columns > 2
    val factor = if (dense) DENSE_PAD_FACTOR else 1f
    val columns = difficulty.columns
    // Where a pad's slot is on the board: left to right and top to bottom.
    fun slotX(pad: Pad): Float {
        val column = pad.ordinal % columns
        val row = pad.ordinal / columns
        // A short last row is centred under the ones above it.
        val inRow = minOf(columns, difficulty.itemCount - row * columns)
        return LAYOUT_CENTER_X + (column + (columns - inRow) / 2f - (columns - 1) / 2f) * COLUMN_SPACING * factor
    }
    fun slotY(pad: Pad): Float = LAYOUT_CENTER_Y + ((difficulty.rows - 1) / 2f - pad.ordinal / columns) * ROW_SPACING * factor

    models.halos.forEach { (pad, halo) ->
        val active = pad.ordinal < difficulty.itemCount
        halo.enabled = active && models.haloUnit > 0f
        if (!active || models.haloUnit <= 0f) return@forEach
        val size = PIECE_SIZE * factor * HALO_SPREAD / models.haloUnit
        halo.components[TransformComponent::class.java]?.apply {
            setPosition(Vector3(slotX(pad), slotY(pad), models.haloZ))
            setScaleVector(Vector3(size))
        }
    }
    models.byTheme.forEach { (set, pads) ->
        pads.forEach { (pad, entity) ->
            val active = set == shown && pad.ordinal < difficulty.itemCount
            entity.enabled = active
            if (!active) return@forEach
            val x = slotX(pad)
            val y = slotY(pad)
            val authored = models.scaleOf(entity)
            val scale = Vector3(authored.x * factor, authored.y * factor, authored.z * factor)
            models.rememberArranged(entity, scale)
            entity.components[TransformComponent::class.java]?.apply {
                setPosition(Vector3(x, y, 0f))
                setScaleVector(scale)
            }
        }
    }
}

/**
 * The game-off look: the pad keeps its colour but loses its hover highlight, so it does not react
 * to the pointer. (Taps are ignored by the game itself while it is off.) Undone with
 * `disabled = false`. Main thread only.
 */
internal fun Entity.setDisabledLook(disabled: Boolean) {
    if (disabled) components.remove(HoverEffectComponent::class.java)
    else components.set(HoverEffectComponent())
}

/** Turns a pad's glow on (white) or off through its models' emissive colour. */
internal fun Entity.setGlow(pad: Pad, on: Boolean) {
    val materials = pbrMaterials()
    if (materials.isEmpty()) {
        Log.w(TAG, "'${pad.nodeName}' has no PBR material, cannot glow")
        return
    }
    val colour = if (on) GLOW_ON else NO_GLOW
    materials.forEach { it.setEmissiveColor(colour) }
}

/**
 * Sends taps on [models] to the shared game.
 */
@Composable
internal fun padTapModifier(models: PadModels): Modifier {
    val context = LocalContext.current
    return Modifier.pointerInput(models) {
        // Only the pads: `any()` would also match a panel's own entity and swallow its clicks.
        detectSpatialTapGesture(context, TargetEntity.any { models.padOf(it) != null }) { tap ->
            val tapped = tap.targetEntity ?: return@detectSpatialTapGesture
            val pad = models.padOf(tapped) ?: return@detectSpatialTapGesture
            SimonSession.game.onPadTapped(pad)
        }
    }
}

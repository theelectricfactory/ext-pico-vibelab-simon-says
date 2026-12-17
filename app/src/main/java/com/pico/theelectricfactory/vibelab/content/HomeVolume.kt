package com.pico.theelectricfactory.vibelab.content

import android.util.Log
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.ecs.TransformComponent
import com.pico.spatial.core.math.Quat
import com.pico.spatial.core.math.Vector3
import com.pico.spatial.ui.foundation.content.SpatialView
import com.pico.spatial.ui.platform.LengthUnit
import com.pico.spatial.ui.platform.LocalPhysicalLengthConverter
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.round

/**
 * The app's root 3D content: the authored scene (the Simon pads), with its panels around it: the stats
 * on the board's left while a game is on, the setup and game-over panels in the middle of the volume,
 * the round number and the milestone tag in front of the board, and the title above it all.
 *
 * The panel pattern: `attachments` declares each panel with an `id`, `initial` looks the same `id`
 * back up as an entity, places it, and adds it to the scene. The `id` is the only link between the
 * two lambdas. Positions are in **meters**, and an [AttachmentPanel] declared without a `size` wraps
 * its content, so a panel's real size comes from Compose.
 *
 * The scene comes from the bundle packed into the app's assets — see [loadEditorScene].
 *
 * State lives here and the panels stay stateless.
 */
@Composable
fun HomeVolume() {
    // Panels are authored in dp but placed in meters. The stats panel stands left of the board and the
    // board right of it, the pair centred on the volume; the board's centre is where the stats' own
    // half width puts it (see `initial`), which is the only conversion the layout needs.
    val converter = LocalPhysicalLengthConverter.current
    val statsHalfWidth = converter.dpToLength(STATS_PANEL_WIDTH / 2, LengthUnit.Meters)
    // The title is as wide as the panels: the setup panel's own width, without the room for its glow.
    val titleWidth = converter.dpToLength(SETUP_PANEL_WIDTH - GLOW_MARGIN * 2, LengthUnit.Meters)
    var scene by remember { mutableStateOf<Entity?>(null) }

    val game = SimonSession.game

    // While the setup or the game-over panel is open it takes the board's place, so the pads step aside.
    val boardOff = game.phase.isOff

    var pads by remember { mutableStateOf(PadModels.EMPTY) }

    // The panels that come and go. Their entities are looked up in `initial`, and switched on and
    // off below: a switched-off panel neither shows nor takes taps.
    var setupPanel by remember { mutableStateOf<Entity?>(null) }
    var gameOverPanel by remember { mutableStateOf<Entity?>(null) }
    var statsPanel by remember { mutableStateOf<Entity?>(null) }
    var roundPanel by remember { mutableStateOf<Entity?>(null) }
    var tagPanel by remember { mutableStateOf<Entity?>(null) }
    var effectsPanel by remember { mutableStateOf<Entity?>(null) }
    // Each theme's card in the setup panel shows a 3D model standing in front of it. For each theme: the
    // model, how big it is at the scale it was authored with (see [PreviewUnit]), and where the card's
    // picture area sits in the panel (reported by the card). `setupCentre` is where the panel stands:
    // together they are what each model is placed from (see `anchors`).
    var titleFloat by remember { mutableStateOf<TitleFloat?>(null) }
    var previews by remember { mutableStateOf<Map<GameTheme, Entity>>(emptyMap()) }
    var previewUnits by remember { mutableStateOf<Map<GameTheme, PreviewUnit>>(emptyMap()) }
    val previewSlots = remember { mutableStateMapOf<GameTheme, PreviewSlot>() }
    var setupCentre by remember { mutableStateOf<Vector3?>(null) }
    val density = LocalDensity.current.density
    val context = LocalContext.current
    // The title is always up. The setup and game-over panels each have the middle of the volume to
    // themselves; while playing the stats stand left of the board, and the round number and the
    // milestone tag come and go in front of it.
    //
    // Everything is switched here, in one `SideEffect`, so that what goes and what comes happen in the
    // same frame as the state that asks for it: an effect launched from a coroutine lands a frame
    // late, and that frame shows the old state. The same switches are applied when each entity is
    // created in `initial`, so nothing is ever seen in the wrong state at launch either.
    //
    // Everything it uses is read here, in the composition, and not inside the `SideEffect`: reads
    // inside it are not observed, so a state read only there would never ask for a recomposition and
    // its panel would not be switched until something else happened to recompose this function.
    val phase = game.phase
    val roundBannerUp = game.roundBanner != null
    // The round number's panel is switched off a moment after the number goes, not with it: a panel
    // keeps the last picture it drew, so switching it off the instant its content disappears leaves the
    // old number on it, to be seen for a frame or two when the next round switches it on again. Kept
    // on a little longer it draws the empty content first, and is switched off blank.
    var roundShown by remember { mutableStateOf(false) }
    LaunchedEffect(roundBannerUp) {
        if (roundBannerUp) {
            roundShown = true
        } else {
            delay(ROUND_PANEL_LINGER_MS)
            roundShown = false
        }
    }
    // A theme's model is only shown once it has been put on its card: until then it is where and as big
    // as it was authored, which is a big model in the middle of the volume.
    var placedPreviews by remember { mutableStateOf(emptySet<GameTheme>()) }
    val placedNow = placedPreviews
    val milestoneUp = game.milestone != null
    val sceneEntity = scene
    val setupEntity = setupPanel
    val gameOverEntity = gameOverPanel
    val statsEntity = statsPanel
    val roundEntity = roundPanel
    val tagEntity = tagPanel
    val effectsEntity = effectsPanel
    val previewEntities = previews
    // Each panel's entity is switched on and off by `rememberPresence`, so that it is on while its content
    // fades out, and off only once it has drawn nothing. The setup and game-over panels share a place and
    // wait for each other's fade; the board waits a moment for the pads to take their lit look first (it
    // is set in an effect, a frame after the phase changes), and the 3D models wait for their card to pop.
    val setupOn = rememberPresence(phase == GamePhase.Idle, onDelayMs = POP_OUT_MS)
    val gameOverOn = rememberPresence(phase == GamePhase.GameOver, onDelayMs = POP_OUT_MS)
    val statsOn = rememberPresence(!boardOff)
    val sceneOn = rememberPresence(!boardOff, onDelayMs = SCENE_IN_DELAY_MS, offDelayMs = 0L)
    val previewsOn = rememberPresence(phase == GamePhase.Idle, onDelayMs = PREVIEWS_IN_DELAY_MS, offDelayMs = 0L)
    SideEffect {
        sceneEntity.show(sceneOn)
        setupEntity.show(setupOn)
        gameOverEntity.show(gameOverOn)
        statsEntity.show(statsOn)
        roundEntity.show(roundShown || roundBannerUp)
        tagEntity.show(milestoneUp)
        effectsEntity.show(milestoneUp)
        previewEntities.forEach { (theme, model) -> model.show(previewsOn && theme in placedNow) }
    }

    // What the setup panel has selected shows on the board at once, in every scene copy.
    LaunchedEffect(pads, SimonSession.difficulty) { SimonSession.registry.setDifficulty(SimonSession.difficulty) }
    LaunchedEffect(pads, SimonSession.theme) { SimonSession.registry.setTheme(SimonSession.theme) }
    // ...and is heard: the music cross-fades into the theme's track.
    LaunchedEffect(SimonSession.theme) { SimonSession.music.select(SimonSession.theme) }

    // The title pops in, letter by letter, on the frame clock, and the loop ends when it is done.
    LaunchedEffect(titleFloat) {
        val title = titleFloat ?: return@LaunchedEffect
        val start = withFrameNanos { it }
        var done = false
        while (!done) withFrameNanos { done = title.update((it - start) / 1_000_000_000f) }
    }

    // Where each model stands and how big it is: at the middle of its card's picture area, a little in
    // front of the card, as tall as most of that area and no wider than most of it (a model that turns
    // sweeps a circle, so its width is that circle's). Worked out from pixels the card reports: panel
    // pixels to dp, dp to meters. It stays inside the volume: the volume clips whatever crosses its
    // front wall, so the model's front is held back by its whole radius. The result is an anchor, which
    // the loop below puts the model on.
    val slots = previewSlots.toMap()
    val anchors = remember { mutableMapOf<GameTheme, PreviewAnchor>() }
    LaunchedEffect(previews, previewUnits, slots, setupCentre) {
        val centre = setupCentre ?: return@LaunchedEffect
        fun meters(px: Float) = converter.dpToLength((px / density).dp, LengthUnit.Meters)
        previews.keys.forEach { theme ->
            val slot = slots[theme] ?: return@forEach
            val unit = previewUnits[theme] ?: return@forEach
            if (unit.height <= 0f || unit.radius <= 0f) return@forEach
            val fit = minOf(
                meters(slot.size.height * PREVIEW_FILL) / unit.height,
                meters(slot.size.width * PREVIEW_FILL) / (2f * unit.radius),
            ) * (PREVIEW_BOOST[theme] ?: 1f)
            val radius = unit.radius * fit
            val x = centre.x + meters(slot.center.x - slot.panel.width / 2f)
            val y = centre.y - meters(slot.center.y - slot.panel.height / 2f)
            val surface = centre.z + converter.dpToLength(FLOATING_CARD_Z_OFFSET, LengthUnit.Meters)
            val frontWall = converter.dpToLength(VOLUME_DEPTH / 2, LengthUnit.Meters) - radius - PREVIEW_WALL_GAP
            val z = minOf(surface + radius, frontWall)
            // Perspective: a model in front of the card, seen by an eye in front of the volume's middle,
            // is drawn magnified and shifted away from the eye's axis, so it would look too big and
            // off-centre on its card. Putting it where the eye's ray to the card's spot crosses its
            // depth, and shrinking it by the same ratio, makes it look the size and place intended.
            val ratio = (EYE_DISTANCE - (z - surface)) / EYE_DISTANCE
            anchors[theme] = PreviewAnchor(Vector3(x * ratio, y * ratio, z), fit * ratio)
        }
    }

    // A theme's model turns slowly on the spot while its card is the selected one, so that it reads as
    // an object and not as a picture; the others ease back to the way they were authored and stay
    // there. The turn is about the vertical axis, on top of the tilt each was authored with, and about
    // the model's own middle: its pivot is not there, so the pivot is moved each frame to cancel how far
    // the middle swings round it, which keeps the middle on the card's.
    LaunchedEffect(previews, previewUnits) {
        if (previews.isEmpty()) return@LaunchedEffect
        val rests = previews.mapValues { (_, model) -> model.components[TransformComponent::class.java]?.quaternion ?: Quat() }
        val angles = previews.keys.associateWith { 0f }.toMutableMap()
        val applied = mutableMapOf<GameTheme, Pair<Float, PreviewAnchor>>()
        var last = withFrameNanos { it }
        while (true) {
            withFrameNanos { now ->
                val dt = (now - last) / 1_000_000_000f
                last = now
                previews.forEach { (theme, model) ->
                    var angle = angles.getValue(theme)
                    if (SimonSession.theme == theme) {
                        angle += PREVIEW_TURN * dt
                    } else {
                        // To the nearest whole turn, so it never spins backwards to get home.
                        val home = round(angle / FULL_TURN) * FULL_TURN
                        angle += (home - angle) * minOf(1f, dt * PREVIEW_EASE_HOME)
                    }
                    angles[theme] = angle

                    val anchor = anchors[theme]
                    val unit = previewUnits[theme]
                    if (anchor == null || unit == null) return@forEach
                    val before = applied[theme]
                    if (before != null && before.second === anchor && abs(angle - before.first) <= 0.0005f) return@forEach
                    applied[theme] = angle to anchor
                    if (theme !in placedPreviews) placedPreviews = placedPreviews + theme

                    val spin = Quat(Vector3(0f, 1f, 0f), angle)
                    val middle = spin.rotateVector(Vector3(unit.middle.x * anchor.fit, unit.middle.y * anchor.fit, unit.middle.z * anchor.fit))
                    model.components[TransformComponent::class.java]?.apply {
                        setPosition(Vector3(anchor.position.x - middle.x, anchor.position.y - middle.y, anchor.position.z - middle.z))
                        setQuaternion(spin * rests.getValue(theme))
                        setScaleVector(
                            Vector3(
                                unit.authoredScale.x * anchor.fit,
                                unit.authoredScale.y * anchor.fit,
                                unit.authoredScale.z * anchor.fit,
                            ),
                        )
                    }
                }
            }
        }
    }

    // Registered so the game lights this scene; the game itself outlives it.
    DisposableEffect(pads) {
        SimonSession.registry.register(pads)
        onDispose { SimonSession.registry.unregister(pads) }
    }

    // The game waits for Start. If one was already under way (the app went to the home screen and
    // came back) it is resumed, once there are pads to show it.
    LaunchedEffect(pads) {
        if (!pads.isEmpty) game.resume()
    }

    // While the game is off the pads go grey and inert; the registry also hands that look to a scene
    // that loads later.
    LaunchedEffect(pads, game.phase) { SimonSession.registry.setDisabledLook(game.phase.isOff) }

    // The game lives in the process, not in this container, so leaving the app only freezes it, and
    // the music stops with it. ON_START also arrives when the observer is added, which starts the music.
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_STOP -> {
                    game.pause()
                    SimonSession.music.pause()
                }
                Lifecycle.Event.ON_START -> {
                    if (!SimonSession.registry.isEmpty()) game.resume()
                    SimonSession.music.play()
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    SpatialView(
        modifier = padTapModifier(pads),
        initial = { content, attachments ->
            // The panels go in first and the scene after, because the scene takes a long time to load (see
            // `loadEditorScene`) and nothing was shown until it had: the setup panel is there from the
            // start, its Play button waiting for the board (see `pads`), and the 3D arrives behind it.
            // Everything is placed from the board's centre, which is known without the scene: the scene
            // is put at `sceneHeight` and its layout is centred on `BOARD_CENTRE`.
            val sceneHeight = -0.15f
            val padsCentreX = statsHalfWidth
            val padsCentreY = sceneHeight + BOARD_CENTRE.y
            val statsX = -BOARD_HALF_WIDTH

            // Over the panels' top (their visible edge, not the room they leave for their glow), with a little air.
            val panelsTop = padsCentreY + converter.dpToLength(SETUP_PANEL_HEIGHT / 2 - GLOW_MARGIN, LengthUnit.Meters)

            // The round number stands in the middle of everything that is on screen while a game is on, facing
            // the user: of the box that holds the title, the stats panel and the board, left to right and
            // top to bottom (each by what shows, not by the room a panel leaves for its glow). The title's
            // top is only estimated until the title is loaded, and the number is placed again then.
            val compositionLeft = statsX - converter.dpToLength(STATS_PANEL_WIDTH / 2 - GLOW_MARGIN, LengthUnit.Meters)
            val compositionRight = padsCentreX + BOARD_HALF_WIDTH
            val compositionBottom = minOf(
                padsCentreY - converter.dpToLength(STATS_PANEL_HEIGHT / 2 - GLOW_MARGIN, LengthUnit.Meters),
                padsCentreY - BOARD_HALF_HEIGHT,
            )
            fun placeRoundNumber(entity: Entity?, compositionTop: Float) {
                entity?.components?.get(TransformComponent::class.java)?.setPosition(
                    Vector3(
                        (compositionLeft + compositionRight) / 2f,
                        (compositionTop + compositionBottom) / 2f,
                        ROUND_BANNER_Z,
                    ),
                )
            }

            // Left of the board, level with it, and in front of the pads' plane so their depth does
            // not hide it.
            attachments.entity(id = STATS_PANEL_ID)?.apply {
                components[TransformComponent::class.java]?.apply {
                    setPosition(Vector3(statsX, padsCentreY, STATS_PANEL_Z))
                }
                enabled = !game.phase.isOff
                content.addEntity(this)
                statsPanel = this
            }

            // The setup and game-over panels open in the same spot, in front of everything, in the
            // middle of the volume.
            attachments.entity(id = SETUP_PANEL_ID)?.apply {
                components[TransformComponent::class.java]?.apply {
                    setPosition(Vector3(0f, padsCentreY, SETUP_PANEL_Z))
                }
                enabled = game.phase == GamePhase.Idle
                content.addEntity(this)
                setupPanel = this
                setupCentre = Vector3(0f, padsCentreY, SETUP_PANEL_Z)
            }
            attachments.entity(id = GAME_OVER_PANEL_ID)?.apply {
                components[TransformComponent::class.java]?.apply {
                    setPosition(Vector3(0f, padsCentreY, SETUP_PANEL_Z))
                }
                enabled = game.phase == GamePhase.GameOver
                content.addEntity(this)
                gameOverPanel = this
            }

            attachments.entity(id = ROUND_BANNER_PANEL_ID)?.apply {
                placeRoundNumber(this, panelsTop + TITLE_GAP + titleWidth * TITLE_ASPECT)
                enabled = game.roundBanner != null
                content.addEntity(this)
                roundPanel = this
            }

            // The milestone tag floats above the board, at the title's height, facing the user.
            attachments.entity(id = MILESTONE_TAG_PANEL_ID)?.apply {
                components[TransformComponent::class.java]?.apply {
                    setPosition(Vector3(padsCentreX, MILESTONE_TAG_HEIGHT, MILESTONE_TAG_Z))
                }
                enabled = game.milestone != null
                content.addEntity(this)
                tagPanel = this
            }

            // The celebration effects stand behind the pads, so they never get in front of a tap.
            attachments.entity(id = CELEBRATION_PANEL_ID)?.apply {
                components[TransformComponent::class.java]?.apply {
                    setPosition(Vector3(padsCentreX, padsCentreY, CELEBRATION_PANEL_Z))
                }
                enabled = game.milestone != null
                content.addEntity(this)
                effectsPanel = this
            }

            // The small textures, made before the scene's big ones take the engine's room (see `prewarmTextures`).
            prewarmTextures(context, SimonSession.theme)

            // Now the scene, which takes its time.
            var title: Entity? = null
            var titleGlow: Entity? = null
            var themePreviews = emptyMap<GameTheme, Entity>()
            loadEditorScene().apply {
                title = takeTitle()
                titleGlow = findEntity(TITLE_GLOW_NODE)
                // Copied before the pads are set up, so the copies are not tappable.
                themePreviews = cloneThemePreviews(context)
                // The board goes right of the stats: the scene is slid so that the board's centre lands
                // there. The panels were placed assuming the scene is not turned in the Editor; if it is, the
                // board's centre is elsewhere and they are out of line, which is said in the log.
                val turn = components[TransformComponent::class.java]?.quaternion ?: Quat()
                val centre = turn.rotateVector(BOARD_CENTRE)
                if (abs(centre.x - BOARD_CENTRE.x) > 0.001f || abs(centre.y - BOARD_CENTRE.y) > 0.001f) {
                    Log.w(TAG, "The scene is turned in the Editor: the panels are placed as if it were not")
                }
                components[TransformComponent::class.java]?.apply {
                    setPosition(Vector3(statsHalfWidth - centre.x, sceneHeight, 0f))
                }
                // Born in the right state: on screen only while a game is on, never a frame of board first.
                enabled = !game.phase.isOff
                content.addEntity(this)
                scene = this
                sceneLights().forEach { content.addEntity(it) }
                pads = setUpPads(this, context)
            }

            // The 3D models of the theme cards; where each goes is worked out once its card reports its place.
            val units = mutableMapOf<GameTheme, PreviewUnit>()
            themePreviews.forEach { (theme, model) ->
                // Hidden until it is on its card (see `placedPreviews`).
                model.enabled = false
                content.addEntity(model)
                val bounds = model.getVisualBounds(null)
                units[theme] = PreviewUnit(
                    height = bounds.size.y,
                    // How far it reaches from its own middle while it turns about the vertical axis.
                    radius = hypot(bounds.halfExtent.x, bounds.halfExtent.z),
                    middle = bounds.center,
                    authoredScale = model.components[TransformComponent::class.java]?.scaleVector ?: Vector3(1f),
                )
            }
            previewUnits = units
            previews = themePreviews

            // The title: still, always in the middle of the volume, as wide as the panels (see `titleWidth`)
            // and at one height, just over the tallest of them, the setup and game-over panels, whatever
            // is on screen. It pops in when it appears (see `TitleFloat`) and then stays still.
            title?.apply {
                // The scene may have it hidden (the Editor's visibility flag is `enabled`): it is always up.
                enabled = true
                content.addEntity(this)
                paintTitle(context)
                // As authored the title is the model's own size, about 4.4 m across, far wider than
                // the volume: it is scaled to the width it is meant to have, measured from the
                // model so a new version of it needs no new number.
                val authored = getVisualBounds(null).size
                val fit = if (authored.x > 0f) titleWidth / authored.x else 1f
                if (authored.x > 0f) {
                    components[TransformComponent::class.java]?.setScaleVector(Vector3(fit))
                } else {
                    Log.w(TAG, "title '$TITLE_NODE' has no bounds, left at its authored size")
                }
                val spot = Vector3(0f, panelsTop + TITLE_GAP + authored.y * fit / 2f, 0f)
                components[TransformComponent::class.java]?.setPosition(spot)
                // Now its height is known, the round number is centred on the real box.
                placeRoundNumber(roundPanel, spot.y + authored.y * fit / 2f)

                // The glow behind it: a blob behind each letter, which comes in with its letter (see `TitleGlow`).
                val glows = titleGlow?.let { makeLetterGlows(this, it, spot, titleWidth) { glow -> content.addEntity(glow) } }
                    ?: emptyMap()
                titleFloat = TitleFloat.of(this, glows)
            }
        },
        attachments = {
            AttachmentPanel(id = STATS_PANEL_ID) {
                PopIn(visible = !game.phase.isOff) {
                    StatsPanel(
                        difficulty = game.difficulty,
                        bestStreak = game.bestStreak(game.difficulty),
                        celebrating = game.milestone,
                        onMenu = game::backToSetup,
                        musicLevel = SimonSession.music.level,
                        onMusicDown = SimonSession.music::quieter,
                        onMusicUp = SimonSession.music::louder,
                    )
                }
            }
            AttachmentPanel(id = GAME_OVER_PANEL_ID) {
                GameOverPanel(
                    show = game.phase == GamePhase.GameOver,
                    difficulty = game.difficulty,
                    streak = game.completed,
                    bestStreak = game.bestStreak(game.difficulty),
                    newBest = game.newBest,
                    onReplay = SimonSession::replay,
                    onMenu = game::backToSetup,
                    musicLevel = SimonSession.music.level,
                    onMusicDown = SimonSession.music::quieter,
                    onMusicUp = SimonSession.music::louder,
                )
            }
            AttachmentPanel(id = ROUND_BANNER_PANEL_ID) { RoundBannerPanel(game.roundBanner) }
            AttachmentPanel(id = SETUP_PANEL_ID) {
                PopIn(visible = game.phase == GamePhase.Idle, enterDelayMs = POP_OUT_MS + 60L) {
                    SetupPanel(
                        theme = SimonSession.theme,
                        difficulty = SimonSession.difficulty,
                        onTheme = { SimonSession.theme = it },
                        onDifficulty = { SimonSession.difficulty = it },
                        onPlay = SimonSession::play,
                        ready = !pads.isEmpty,
                        onPreviewSlot = { theme, slot -> if (previewSlots[theme] != slot) previewSlots[theme] = slot },
                        language = AppStrings.language,
                        onLanguage = AppStrings::select,
                        musicLevel = SimonSession.music.level,
                        onMusicDown = SimonSession.music::quieter,
                        onMusicUp = SimonSession.music::louder,
                    )
                }
            }
            AttachmentPanel(id = MILESTONE_TAG_PANEL_ID) { MilestoneTagPanel(game.milestone) }
            AttachmentPanel(id = CELEBRATION_PANEL_ID) { CelebrationPanel(game.milestone) }
        },
    )
}

/** How long the board waits, after a game starts, for its pads to take their lit look before it appears. */
private const val SCENE_IN_DELAY_MS = 150L

/** How long the 3D models of the cards wait, after the menu comes back, for their cards to pop in. */
private const val PREVIEWS_IN_DELAY_MS = 250L

/**
 * Whether something that is [wanted] is on: it turns on [onDelayMs] after it is wanted (not the first
 * time, so the first screen does not wait) and off [offDelayMs] after it is not, which lets it fade out
 * while it is still on.
 */
@Composable
private fun rememberPresence(wanted: Boolean, onDelayMs: Long = 0L, offDelayMs: Long = POP_OFF_LINGER_MS): Boolean {
    var present by remember { mutableStateOf(wanted) }
    LaunchedEffect(wanted) {
        if (wanted) {
            if (!present && onDelayMs > 0L) delay(onDelayMs)
            present = true
        } else {
            if (offDelayMs > 0L) delay(offDelayMs)
            present = false
        }
    }
    return present
}

/** Switches an entity on or off, touching it only when that changes something. */
private fun Entity?.show(visible: Boolean) {
    if (this != null && enabled != visible) enabled = visible
}

/**
 * How big a theme's 3D model is at the scale it was authored with: its height, how far it reaches
 * from its own middle while turning about the vertical axis, where its middle is relative to its
 * pivot (all in meters) and the authored scale itself. The model is fitted to its card from these (a
 * cube is authored at 0.1 and a candy at 1).
 */
private class PreviewUnit(val height: Float, val radius: Float, val middle: Vector3, val authoredScale: Vector3)

/** Where a model's middle stands in the volume and how much it is scaled from its authored size. */
private class PreviewAnchor(val position: Vector3, val fit: Float)

/** Mirrors the depth in `pico.spatial.windowcontainer.defaultsize` in the manifest. */
private val VOLUME_DEPTH = 500.dp

private const val SETUP_PANEL_ID = "setup_panel"
private const val GAME_OVER_PANEL_ID = "game_over_panel"

/** Meters: the setup and game-over panels' depth, forward of the board but well inside the volume's front wall. */
private const val SETUP_PANEL_Z = 0.08f

private const val ROUND_BANNER_PANEL_ID = "round_banner_panel"

/** How long the round number's panel stays on, empty, after the number has gone (see `roundShown`). */
private const val ROUND_PANEL_LINGER_MS = 200L

/** Meters: half the height of the tallest board (two rows of the smaller pieces), for the box the round number is centred in. */
private const val BOARD_HALF_HEIGHT = 0.17f

/** Meters: in front of the pads (and of the celebration effects behind them), so the number is never hidden. */
private const val ROUND_BANNER_Z = 0.2f

private const val MILESTONE_TAG_PANEL_ID = "milestone_tag_panel"

/** Meters: the height of the milestone tag's centre, over the board and under the title. */
private const val MILESTONE_TAG_HEIGHT = 0.19f
private const val MILESTONE_TAG_Z = 0.12f

private const val CELEBRATION_PANEL_ID = "celebration_panel"
private const val CELEBRATION_PANEL_Z = -0.15f

private const val STATS_PANEL_Z = 0.05f

/**
 * Meters: half the width of the widest board (three columns of pads, turned about 21 degrees). The
 * stats stand this far left of the volume's centre, and the board's centre as far right of it as the
 * stats' own half width, which centres the pair.
 */
private const val BOARD_HALF_WIDTH = 0.28f

private const val TAG = "HomeVolume"

/** The title's height as a fraction of its width, to place the round number before the title is loaded (the real one replaces it). */
private const val TITLE_ASPECT = 0.14f

/** Meters of air between the top of the panels and the bottom of the title. */
private const val TITLE_GAP = 0.045f

/** How fast the theme models turn, in radians a second: one full turn in about eight seconds. */
private const val PREVIEW_TURN = 0.8f

private const val FULL_TURN = 6.2831855f

/** How quickly a model eases home when its card is not selected: the bigger, the sooner. */
private const val PREVIEW_EASE_HOME = 8f

/** Meters of air kept between a model's front and the volume's front wall. */
private const val PREVIEW_WALL_GAP = 0.01f

/**
 * Models that look small on their card, scaled up by this much: the fit is made to the model's box, and
 * the cherries are tilted 45 degrees, so their box is much bigger than they are.
 */
private val PREVIEW_BOOST = mapOf(GameTheme.Candy to 1.35f)

/**
 * How much of a card's picture area its 3D model fills, top to bottom and side to side. Well under the
 * whole: a model stands in front of the card, so seen from off the panel's axis it is magnified and
 * shifted outwards a little, and it must still sit inside the area.
 */
private const val PREVIEW_FILL = 0.56f

/**
 * How far in front of the cards the viewer's eye is taken to be, in meters, on the axis through the
 * volume's middle: where the perspective of the models on the cards is corrected for. About an arm's
 * length and a half, a normal distance to a window in front of you.
 */
private const val EYE_DISTANCE = 1.3f

private const val STATS_PANEL_ID = "stats_panel"

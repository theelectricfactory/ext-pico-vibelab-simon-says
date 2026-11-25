package com.pico.theelectricfactory.vibelab.content

import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.ecs.resource.AssetBundle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Matches `spatial { name = "editor-asset" }` in `editor-asset/build.gradle`. */
private const val SCENE_BUNDLE = "editor-asset.bundle"

/** The basename of the Spatial Editor scene file packed into that bundle. */
private const val SCENE_NAME = "MyScene"

/** The title's node in the scene: the contract with the Editor, like the pads' names. */
internal const val TITLE_NODE = "SimonSays_Title"

/**
 * Takes the title out of a loaded scene so it can stand on its own. It is authored in the scene, but
 * the scene switches off while the setup or game-over panel is open and the title has to stay up, and
 * the scene is turned with the pads while the title faces the user. Null if the scene has no title.
 */
internal fun Entity.takeTitle(): Entity? = findEntity(TITLE_NODE)?.also { it.removeFromParent() }

/**
 * Loads the scene authored in `:editor-asset`.
 *
 * The `:editor-asset` module repacks the bundle on every build, so editing the scene in Spatial
 * Editor needs no manual packaging step. Load off the main thread, and close the bundle straight
 * after — the [Entity] outlives the handle.
 *
 * Every call returns a fresh [Entity].
 */
internal suspend fun loadEditorScene(): Entity {
    val bundle = withContext(Dispatchers.IO) { AssetBundle.load("asset://$SCENE_BUNDLE") }
    val scene = Entity.loadSuspend(modelName = SCENE_NAME, bundle = bundle)
    bundle.close()
    return scene
}

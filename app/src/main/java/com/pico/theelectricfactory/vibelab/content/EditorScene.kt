package com.pico.theelectricfactory.vibelab.content

import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.ecs.resource.AssetBundle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** The packed scene, committed in `app/src/main/assets/`. */
private const val SCENE_BUNDLE = "editor-asset.bundle"

/**
 * The scene's key in that bundle: its `runtimeSceneKey` in `editor-asset.scenes.json`, the scene
 * file's path under `Sources/` without its extension.
 */
private const val SCENE_NAME = "Scenes/MyScene"

/** The title's node in the scene: the contract with the Editor, like the pads' names. */
internal const val TITLE_NODE = "SimonSays_Title"

/**
 * Takes the title out of a loaded scene so it can stand on its own. It is authored in the scene, but
 * the scene switches off while the setup or game-over panel is open and the title has to stay up, and
 * the scene is turned with the pads while the title faces the user. Null if the scene has no title.
 */
internal fun Entity.takeTitle(): Entity? = findEntity(TITLE_NODE)?.also { it.removeFromParent() }

/**
 * Loads the scene authored in Spatial Editor, from the bundle packed into the app's assets.
 *
 * Load off the main thread, and close the bundle straight after — the [Entity] outlives the handle.
 *
 * Every call returns a fresh [Entity].
 */
internal suspend fun loadEditorScene(): Entity {
    val bundle = withContext(Dispatchers.IO) { AssetBundle.load("asset://$SCENE_BUNDLE") }
    val scene = Entity.loadSuspend(modelName = SCENE_NAME, bundle = bundle)
    bundle.close()
    return scene
}

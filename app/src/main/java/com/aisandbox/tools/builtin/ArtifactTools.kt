package com.aisandbox.tools.builtin

import com.aisandbox.artifacts.ArtifactRecord
import com.aisandbox.artifacts.ArtifactStore
import com.aisandbox.tools.Capability
import com.aisandbox.tools.Tool
import com.aisandbox.tools.ToolContext
import com.aisandbox.tools.ToolResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive

private var cachedArtifactStore: ArtifactStore? = null

private fun artifactStoreFor(ctx: ToolContext): ArtifactStore =
    cachedArtifactStore ?: ArtifactStore(ctx.appContext).also { cachedArtifactStore = it }

/* The Artifacts screen used to guess what a file was from its extension. Now
   the agent says so: one call when something is finished, and the list is the
   agent's own picks rather than a folder scan. */
class RegisterArtifactTool : Tool {
    override val id = "core.register_artifact"
    override val version = "1.0"
    override val description =
        "Tell the app that a file is an artifact worth the user's attention, so it shows up in the Artifacts list. " +
            "Call this once when you finish building something: a game, a demo, a page, a photo, a video, a 3D model. " +
            "kind should be one of game, demo, page, photo, video, model3d, audio, other. " +
            "path is relative to the project folder — the same path the file tools use, e.g. index.html. " +
            "Registering the same path again updates it. Set remove to true to drop a path from the list."
    override val capability = Capability.NONE
    override val parametersJson =
        """{"type":"object","properties":{"path":{"type":"string","description":"File path relative to the project folder, e.g. index.html or build/level1.html"},"kind":{"type":"string","description":"One of: game, demo, page, photo, video, model3d, audio, other"},"title":{"type":"string","description":"Short name shown to the user, e.g. 'Space Invaders'"},"note":{"type":"string","description":"Optional one-liner shown under the title"},"remove":{"type":"boolean","description":"Remove this path from the artifact list instead of registering it"}},"required":["path","kind"]}"""

    override suspend fun execute(args: JsonObject, ctx: ToolContext): ToolResult {
        val path = args["path"]?.jsonPrimitive?.contentOrNull?.trim()?.trim('/')?.takeIf { it.isNotEmpty() }
            ?: return ToolResult.Error("missing path")
        val store = artifactStoreFor(ctx)
        val remove = args["remove"]?.jsonPrimitive?.contentOrNull?.toBoolean() ?: false

        if (remove) {
            withContext(Dispatchers.IO) { store.remove(ctx.projectId, path) }
            return ToolResult.Success("artifact removed: $path")
        }

        val kind = args["kind"]?.jsonPrimitive?.contentOrNull?.trim()?.lowercase()?.takeIf { it.isNotEmpty() }
            ?: return ToolResult.Error("missing kind (one of game, demo, page, photo, video, model3d, audio, other)")
        val title = args["title"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
        val note = args["note"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()

        return try {
            withContext(Dispatchers.IO) {
                store.add(
                    ctx.projectId,
                    ArtifactRecord(path = path, kind = kind, title = title, note = note),
                )
            }
            ToolResult.Success(
                "artifact registered: $path (kind=$kind" + (if (title.isNotEmpty()) ", title=$title" else "") + ")"
            )
        } catch (t: Throwable) {
            ToolResult.Error("could not register artifact: ${t.message}")
        }
    }
}

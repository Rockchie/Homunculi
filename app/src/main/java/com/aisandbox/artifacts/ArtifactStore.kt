package com.aisandbox.artifacts

import android.content.Context
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File

/* What the agent decided is worth the user's attention: a game, a demo, a 3D
   model, a video. Registered with core.register_artifact instead of being
   guessed from a file extension by the Artifacts screen. One JSON file per
   project, kept beside the other app-private data — no DB migration. */
@Serializable
data class ArtifactRecord(
    val path: String,
    val kind: String = "other",
    val title: String = "",
    val note: String = "",
)

class ArtifactStore(context: Context) {
    private val rootDir = File(context.filesDir, "artifacts").apply { mkdirs() }
    private val json = Json { ignoreUnknownKeys = true; prettyPrint = true }

    fun list(projectId: String): List<ArtifactRecord> {
        val file = fileFor(projectId)
        if (!file.isFile) return emptyList()
        return try {
            json.decodeFromString<List<ArtifactRecord>>(file.readText())
        } catch (_: Throwable) {
            emptyList()
        }
    }

    /* Same path twice replaces the old record, so re-registering after a
       rebuild updates kind and title instead of duplicating the entry. */
    fun add(projectId: String, record: ArtifactRecord): List<ArtifactRecord> {
        val next = list(projectId).filter { it.path != record.path } + record
        write(projectId, next)
        return next
    }

    fun remove(projectId: String, path: String): List<ArtifactRecord> {
        val next = list(projectId).filter { it.path != path }
        write(projectId, next)
        return next
    }

    private fun write(projectId: String, records: List<ArtifactRecord>) {
        try {
            fileFor(projectId).writeText(json.encodeToString(records))
        } catch (_: Throwable) {
            // a failed write only means the list misses this entry
        }
    }

    private fun fileFor(projectId: String) = File(rootDir, safeName(projectId) + ".json")

    private fun safeName(projectId: String) = projectId.replace(Regex("[^A-Za-z0-9._-]"), "_")
}

package com.aisandbox.agent

import android.content.Context
import android.net.Uri
import android.util.Log
import com.aisandbox.fs.SafBroker
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.util.UUID

/* A checkpoint is a copy of the project folder taken into app-private storage
   before a run, so a bad turn can be rolled back. The files live under
   filesDir/checkpoints/<id>/ mirroring the folder's relative paths, beside a
   meta.json — the same JSON-file-store pattern as ArtifactStore and
   CompactionStore. Snapshotting is capped so a huge folder can never hang a run. */
@Serializable
data class CheckpointMeta(
    val id: String,
    val projectId: String,
    val createdAt: Long,
    val label: String = "",
    val fileCount: Int = 0,
    val totalBytes: Long = 0L,
)

class CheckpointStore(context: Context) {
    private val rootDir = File(context.filesDir, "checkpoints").apply { mkdirs() }
    private val json = Json { ignoreUnknownKeys = true; prettyPrint = true }

    /* Newest first — the one you most likely want back is at the top. */
    fun list(projectId: String): List<CheckpointMeta> {
        val dirs = rootDir.listFiles() ?: return emptyList()
        return dirs.filter { it.isDirectory }
            .mapNotNull { metaOf(it) }
            .filter { it.projectId == projectId }
            .sortedByDescending { it.createdAt }
    }

    /* Copies what fits inside the caps and records what it actually copied. A
       folder we cannot even list still yields an empty checkpoint rather than an
       exception: this runs at the start of a normal turn. */
    suspend fun create(
        projectId: String,
        folderUri: Uri,
        safBroker: SafBroker,
        label: String = "",
    ): Result<CheckpointMeta> = withContext(Dispatchers.IO) {
        try {
            val id = newId()
            val dir = File(rootDir, id)
            if (!dir.mkdirs()) {
                return@withContext Result.failure(IllegalStateException("cannot create checkpoint $id"))
            }
            var count = 0
            var total = 0L
            var capped = false

            suspend fun walk(path: String, depth: Int) {
                if (capped || depth > MAX_DEPTH) return
                val entries = try {
                    safBroker.listFilesDetailed(folderUri, path)
                } catch (c: CancellationException) {
                    throw c
                } catch (_: Throwable) {
                    emptyList()
                }
                for (entry in entries) {
                    if (capped) return
                    if (entry.isDirectory) {
                        if (entry.name.lowercase() in SKIP_DIRS) continue
                        walk(entry.relativePath, depth + 1)
                        continue
                    }
                    /* Never mirror our own meta.json: a project file of that name
                       at the root would overwrite the record. */
                    if (entry.relativePath == META_FILE) continue
                    if (entry.sizeBytes > MAX_FILE_BYTES) continue
                    if (count >= MAX_FILES || total >= MAX_TOTAL_BYTES) {
                        capped = true
                        return
                    }
                    val bytes = try {
                        safBroker.readFile(folderUri, entry.relativePath, MAX_FILE_BYTES.toInt())
                    } catch (c: CancellationException) {
                        throw c
                    } catch (_: Throwable) {
                        null
                    }
                    if (bytes == null) continue
                    val dest = File(dir, entry.relativePath)
                    if (!inside(dir, dest)) continue
                    try {
                        dest.parentFile?.mkdirs()
                        dest.writeBytes(bytes)
                    } catch (_: Throwable) {
                        continue
                    }
                    count++
                    total += bytes.size
                }
            }

            walk("", 0)

            val meta = CheckpointMeta(
                id = id,
                projectId = projectId,
                createdAt = System.currentTimeMillis(),
                label = label.take(120),
                fileCount = count,
                totalBytes = total,
            )
            try {
                File(dir, META_FILE).writeText(json.encodeToString(meta))
            } catch (t: Throwable) {
                return@withContext Result.failure(t)
            }
            prune(projectId)
            Log.i(TAG, "checkpoint $id project=$projectId files=$count bytes=$total")
            Result.success(meta)
        } catch (c: CancellationException) {
            throw c
        } catch (t: Throwable) {
            Log.w(TAG, "checkpoint skipped: ${t.message}")
            Result.failure(t)
        }
    }

    /* Writes every file of the snapshot back into the folder. Files created
       after the snapshot are left where they are: this undoes changes, it is not
       a wipe. Returns how many files were written. */
    suspend fun restore(
        checkpointId: String,
        folderUri: Uri,
        safBroker: SafBroker,
    ): Result<Int> = withContext(Dispatchers.IO) {
        try {
            val dir = File(rootDir, safeName(checkpointId))
            if (!dir.isDirectory) {
                return@withContext Result.failure(
                    IllegalStateException("checkpoint not found: $checkpointId")
                )
            }
            var written = 0
            val files = dir.walkTopDown().filter { it.isFile }.toList()
            for (file in files) {
                val rel = file.relativeTo(dir).path.replace(File.separatorChar, '/')
                if (rel == META_FILE) continue
                val bytes = try {
                    file.readBytes()
                } catch (c: CancellationException) {
                    throw c
                } catch (_: Throwable) {
                    continue
                }
                val ok = try {
                    safBroker.writeFile(folderUri, rel, bytes)
                } catch (c: CancellationException) {
                    throw c
                } catch (_: Throwable) {
                    false
                }
                if (ok) written++
            }
            Result.success(written)
        } catch (c: CancellationException) {
            throw c
        } catch (t: Throwable) {
            Log.w(TAG, "restore failed: ${t.message}")
            Result.failure(t)
        }
    }

    fun delete(checkpointId: String) {
        try {
            File(rootDir, safeName(checkpointId)).deleteRecursively()
        } catch (_: Throwable) {
            // a leftover directory only costs disk
        }
    }

    /* Keep the newest `keep` checkpoints of a project and drop the rest, so one
       per run cannot fill the phone. */
    fun prune(projectId: String, keep: Int = 5) {
        try {
            list(projectId).drop(keep.coerceAtLeast(0)).forEach { delete(it.id) }
        } catch (_: Throwable) {
            // ignore
        }
    }

    private fun metaOf(dir: File): CheckpointMeta? {
        val file = File(dir, META_FILE)
        if (!file.isFile) return null
        return try {
            json.decodeFromString<CheckpointMeta>(file.readText())
        } catch (_: Throwable) {
            null
        }
    }

    private fun newId(): String =
        safeName("cp" + System.currentTimeMillis().toString(36) + "_" + UUID.randomUUID().toString().take(8))

    private fun safeName(s: String) = s.replace(Regex("[^A-Za-z0-9._-]"), "_")

    private fun inside(root: File, child: File): Boolean =
        child.canonicalPath.startsWith(root.canonicalPath + File.separator)

    companion object {
        private const val TAG = "Homunculi"
        private const val META_FILE = "meta.json"

        /* Caps: a snapshot must never be the reason a run is slow. */
        private const val MAX_FILES = 400
        private const val MAX_TOTAL_BYTES = 20L * 1024 * 1024
        private const val MAX_FILE_BYTES = 1024L * 1024
        private const val MAX_DEPTH = 8
        private val SKIP_DIRS = setOf("node_modules", ".git", ".idea", "build", "dist", "__macosx")
    }
}

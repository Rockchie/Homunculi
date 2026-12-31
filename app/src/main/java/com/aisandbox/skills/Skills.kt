package com.aisandbox.skills

import android.content.Context
import com.aisandbox.tools.Capability
import com.aisandbox.tools.Tool
import com.aisandbox.tools.ToolContext
import com.aisandbox.tools.ToolResult
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import java.io.File

data class SkillMeta(val id: String, val name: String, val description: String)

/* Skills are text recipes the agent loads on demand: one folder per skill with a
   SKILL.md whose frontmatter carries a one-line description. Only the
   description is shown up front; the body is read when the agent asks for it.
   Modules are WebView programs, skills are just text — siblings, not the same. */
class SkillRegistry(context: Context) {
    private val rootDir = File(context.filesDir, "skills").apply { mkdirs() }

    fun rootDir(): File = rootDir

    fun list(): List<SkillMeta> {
        val dirs = rootDir.listFiles() ?: return emptyList()
        return dirs.filter { it.isDirectory }
            .mapNotNull { d ->
                val f = File(d, "SKILL.md")
                if (!f.isFile) null else meta(d.name, f.readText())
            }
            .sortedBy { it.id }
    }

    fun body(id: String): String? {
        if (!valid(id)) return null
        val f = File(rootDir, "$id/SKILL.md")
        if (!f.isFile) return null
        return stripFrontmatter(f.readText()).trim()
    }

    fun write(id: String, content: String): String {
        if (!valid(id)) throw IllegalArgumentException("id must match ^[a-z][a-z0-9_-]{1,40}$")
        val dir = File(rootDir, id).apply { mkdirs() }
        File(dir, "SKILL.md").writeText(content)
        val m = meta(id, content)
        return "saved skill '${m.id}' — ${m.description}"
    }

    private fun valid(id: String) = Regex("^[a-z][a-z0-9_-]{1,40}$").matches(id)

    private fun meta(id: String, text: String): SkillMeta {
        val fm = frontmatter(text)
        return SkillMeta(
            id = id,
            name = fm["name"] ?: id,
            description = fm["description"] ?: firstLine(text),
        )
    }

    private fun firstLine(text: String): String =
        stripFrontmatter(text).lineSequence().map { it.trim() }
            .firstOrNull { it.isNotEmpty() }?.take(140) ?: ""

    private fun frontmatter(text: String): Map<String, String> {
        val lines = text.lines()
        if (lines.firstOrNull()?.trim() != "---") return emptyMap()
        val end = lines.drop(1).indexOfFirst { it.trim() == "---" }
        if (end < 0) return emptyMap()
        val out = LinkedHashMap<String, String>()
        lines.subList(1, end + 1).forEach { line ->
            val i = line.indexOf(':')
            if (i > 0) out[line.substring(0, i).trim()] = line.substring(i + 1).trim().trim('"')
        }
        return out
    }

    private fun stripFrontmatter(text: String): String {
        val lines = text.lines()
        if (lines.firstOrNull()?.trim() != "---") return text
        val end = lines.drop(1).indexOfFirst { it.trim() == "---" }
        if (end < 0) return text
        return lines.drop(end + 2).joinToString("\n")
    }
}

class ListSkillsTool(private val skills: SkillRegistry) : Tool {
    override val id = "core.list_skills"
    override val version = "1.0"

    /* Built per request, so this description always carries the current index.
       That is the whole point of skills: the agent sees what exists without
       paying for the bodies. */
    override val description: String
        get() {
            val all = skills.list()
            if (all.isEmpty()) return "List the skills available on this device. None yet — create one with core_write_skill."
            return "List the skills available on this device. A skill is a text recipe you read before doing work it covers. Available now:\n" +
                all.joinToString("\n") { "- ${it.id}: ${it.description}" }
        }

    override val capability = Capability.NONE
    override val parametersJson = """{"type":"object","properties":{}}"""

    override suspend fun execute(args: JsonObject, ctx: ToolContext): ToolResult {
        val all = skills.list()
        if (all.isEmpty()) return ToolResult.Success("(no skills installed — create one with core_write_skill)")
        return ToolResult.Success(all.joinToString("\n") { "- ${it.id} (${it.name}): ${it.description}" })
    }
}

class LoadSkillTool(private val skills: SkillRegistry) : Tool {
    override val id = "core.load_skill"
    override val version = "1.0"
    override val description = "Load the full text of a skill by id. Skills are short recipes — read one before doing the work it covers."
    override val capability = Capability.NONE
    override val parametersJson = """{"type":"object","properties":{"id":{"type":"string"}},"required":["id"]}"""

    override suspend fun execute(args: JsonObject, ctx: ToolContext): ToolResult {
        val id = args["id"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
        if (id.isEmpty()) return ToolResult.Error("missing id")
        val body = skills.body(id)
            ?: return ToolResult.Error("no skill '$id' — call core_list_skills to see what exists")
        return ToolResult.Success(body.ifBlank { "(skill '$id' is empty)" })
    }
}

class WriteSkillTool(private val skills: SkillRegistry) : Tool {
    override val id = "core.write_skill"
    override val version = "1.0"
    override val description = "Create or overwrite a skill. content is a SKILL.md: frontmatter with name and description between --- lines, then the recipe body. Only the description appears in the index; the body loads when the skill is read."
    override val capability = Capability.FILES_WRITE
    override val parametersJson = """{"type":"object","properties":{"id":{"type":"string","description":"lowercase id, e.g. tdd"},"content":{"type":"string","description":"full SKILL.md text"}},"required":["id","content"]}"""

    override suspend fun execute(args: JsonObject, ctx: ToolContext): ToolResult {
        val id = args["id"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
        if (id.isEmpty()) return ToolResult.Error("missing id")
        val content = args["content"]?.jsonPrimitive?.contentOrNull
            ?: return ToolResult.Error("missing content")
        return try {
            ToolResult.Success(skills.write(id, content))
        } catch (t: Throwable) {
            ToolResult.Error(t.message ?: "could not save skill")
        }
    }
}

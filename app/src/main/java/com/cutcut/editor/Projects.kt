package com.cutcut.editor

import android.content.Context
import android.util.AtomicFile
import org.json.JSONObject
import java.io.File
import java.util.UUID

/** First-slice project: one video, with source times in milliseconds. */
data class Project(
    val id: String,
    val name: String,
    val uri: String,
    val durationMs: Long,
    val startMs: Long = 0,
    val endMs: Long = durationMs,
    val updatedAt: Long = System.currentTimeMillis(),
) {
    init {
        require(id.matches(Regex("[a-f0-9-]{36}")))
        require(name.isNotBlank() && uri.isNotBlank() && durationMs > 0)
        require(startMs >= 0 && endMs <= durationMs && endMs > startMs)
    }
}

class ProjectStore(context: Context) {
    private val dir = File(context.filesDir, "projects").apply { mkdirs() }
    private fun file(id: String): File {
        require(id.matches(Regex("[a-f0-9-]{36}")))
        return File(dir, "$id.cutcut")
    }
    fun save(project: Project) {
        val json = JSONObject().put("version", 1).put("id", project.id).put("name", project.name)
            .put("uri", project.uri).put("durationMs", project.durationMs)
            .put("startMs", project.startMs).put("endMs", project.endMs).put("updatedAt", project.updatedAt)
        val atomic = AtomicFile(file(project.id))
        val stream = atomic.startWrite()
        try {
            stream.write(json.toString().toByteArray(Charsets.UTF_8))
            atomic.finishWrite(stream)
        } catch (e: Exception) {
            atomic.failWrite(stream)
            throw e
        }
    }
    fun list(): List<Project> = dir.listFiles { f -> f.extension == "cutcut" }.orEmpty().mapNotNull { file ->
        runCatching {
            val j = JSONObject(AtomicFile(file).openRead().bufferedReader().use { it.readText() })
            require(j.getInt("version") == 1)
            Project(j.getString("id"), j.getString("name"), j.getString("uri"), j.getLong("durationMs"),
                j.getLong("startMs"), j.getLong("endMs"), j.getLong("updatedAt"))
        }.getOrNull()
    }.sortedByDescending { it.updatedAt }
    fun delete(id: String) { file(id).delete() }
    fun duplicate(p: Project): Project = p.copy(id = UUID.randomUUID().toString(), name = "${p.name} copy", updatedAt = System.currentTimeMillis())
}

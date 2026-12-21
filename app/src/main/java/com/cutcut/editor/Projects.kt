package com.cutcut.editor

import android.content.Context
import android.util.AtomicFile
import com.cutcut.model.Clip
import com.cutcut.model.CutCutProject
import com.cutcut.model.FrameRate
import com.cutcut.model.Track
import com.cutcut.model.TrackKind
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.json.JSONObject
import java.io.File
import java.util.UUID

const val MAIN_TRACK = "main"

/** Timeline frames use a 1000 Hz timebase (one unit per millisecond), not a video frame rate. */
data class Project(val timeline: CutCutProject, val updatedAt: Long = System.currentTimeMillis()) {
    val id get() = timeline.id
    val name get() = timeline.name
    val clips get() = timeline.tracks.single { it.id == MAIN_TRACK }.clips.sortedBy { it.start }
    val durationMs get() = clips.lastOrNull()?.end ?: 0L
}

fun newProject(uri: String, durationMs: Long): Project {
    val id = UUID.randomUUID().toString()
    return Project(CutCutProject(id, "Untitled project", FrameRate(1000, 1), 1080, 1920,
        listOf(Track(MAIN_TRACK, TrackKind.VIDEO, listOf(Clip(UUID.randomUUID().toString(), uri, 0, durationMs))))))
}

class ProjectStore(context: Context) {
    private val dir = File(context.filesDir, "projects").apply { mkdirs() }
    private fun file(id: String): File {
        require(id.matches(Regex("[a-f0-9-]{36}")))
        return File(dir, "$id.cutcut")
    }
    fun save(project: Project) {
        val json = JSONObject().put("version", 2)
            .put("timeline", JSONObject(Json.encodeToString(project.timeline)))
            .put("updatedAt", project.updatedAt)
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
            when (j.getInt("version")) {
                1 -> {
                    val start = j.getLong("startMs")
                    val end = j.getLong("endMs")
                    val clip = Clip(UUID.randomUUID().toString(), j.getString("uri"), 0, end - start, start)
                    Project(CutCutProject(j.getString("id"), j.getString("name"), FrameRate(1000, 1), 1080, 1920,
                        listOf(Track(MAIN_TRACK, TrackKind.VIDEO, listOf(clip)))), j.getLong("updatedAt"))
                }
                2 -> Project(Json.decodeFromString<CutCutProject>(j.getJSONObject("timeline").toString()), j.getLong("updatedAt"))
                else -> error("Unsupported project version")
            }.also { p ->
                require(p.id == file.nameWithoutExtension && p.timeline.frameRate == FrameRate(1000, 1))
                require(p.timeline.tracks.size == 1 && p.timeline.tracks.single().id == MAIN_TRACK)
                require(p.clips.isEmpty() || (p.clips.first().start == 0L && p.clips.zipWithNext().all { (a, b) -> a.end == b.start }))
            }
        }.getOrNull()
    }.sortedByDescending { it.updatedAt }
    fun delete(id: String) { file(id).delete() }
    fun duplicate(p: Project): Project = p.copy(timeline = p.timeline.copy(id = UUID.randomUUID().toString(), name = "${p.name} copy"), updatedAt = System.currentTimeMillis())
}

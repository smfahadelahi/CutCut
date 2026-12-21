package com.cutcut.timeline

import com.cutcut.model.Clip
import com.cutcut.model.CutCutProject
import com.cutcut.model.Track

/** Pure edits return a new project; failures leave the original unchanged. */
object Timeline {
    private fun editTrack(project: CutCutProject, trackId: String, edit: (Track) -> Track): CutCutProject {
        val index = project.tracks.indexOfFirst { it.id == trackId }
        require(index >= 0) { "Track not found: $trackId" }
        val track = project.tracks[index]
        require(!track.locked) { "Track is locked" }
        val tracks = project.tracks.toMutableList()
        tracks[index] = edit(track)
        return project.copy(tracks = tracks.toList())
    }

    private fun Track.clip(id: String): Clip = clips.firstOrNull { it.id == id }
        ?: throw IllegalArgumentException("Clip not found: $id")

    /** Split strictly inside a clip. The right clip gets a caller-supplied unique ID. */
    fun split(project: CutCutProject, trackId: String, clipId: String, frame: Long, rightId: String): CutCutProject =
        editTrack(project, trackId) { track ->
            val clip = track.clip(clipId)
            require(frame > clip.start && frame < clip.end) { "Split must be inside clip" }
            val leftDuration = frame - clip.start
            val left = clip.copy(duration = leftDuration)
            val right = clip.copy(id = rightId, start = frame, duration = clip.duration - leftDuration,
                sourceIn = Math.addExact(clip.sourceIn, leftDuration))
            track.copy(clips = track.clips.flatMap { if (it.id == clipId) listOf(left, right) else listOf(it) })
        }

    /** Non-ripple trim to a nonempty subrange of the current clip. */
    fun trim(project: CutCutProject, trackId: String, clipId: String, start: Long, end: Long): CutCutProject =
        editTrack(project, trackId) { track ->
            val clip = track.clip(clipId)
            require(start >= clip.start && end <= clip.end && start < end) { "Invalid trim range" }
            val trimmed = clip.copy(start = start, duration = end - start,
                sourceIn = Math.addExact(clip.sourceIn, start - clip.start))
            track.copy(clips = track.clips.map { if (it.id == clipId) trimmed else it })
        }

    /** Remove one clip and close its duration on this track only. Gaps remain otherwise unchanged. */
    fun rippleDelete(project: CutCutProject, trackId: String, clipId: String): CutCutProject =
        editTrack(project, trackId) { track ->
            val removed = track.clip(clipId)
            track.copy(clips = track.clips.filterNot { it.id == clipId }.map {
                if (it.start >= removed.end) it.copy(start = it.start - removed.duration) else it
            })
        }
}

/** Session-only linear history. Failed or no-op edits do not alter history. */
class UndoManager(initial: CutCutProject) {
    var current: CutCutProject = initial
        private set
    private val undo = ArrayDeque<CutCutProject>()
    private val redo = ArrayDeque<CutCutProject>()
    val canUndo: Boolean get() = undo.isNotEmpty()
    val canRedo: Boolean get() = redo.isNotEmpty()

    fun execute(edit: (CutCutProject) -> CutCutProject) {
        val next = edit(current)
        if (next == current) return
        undo.addLast(current)
        current = next
        redo.clear()
    }

    fun undo(): Boolean {
        if (undo.isEmpty()) return false
        redo.addLast(current)
        current = undo.removeLast()
        return true
    }

    fun redo(): Boolean {
        if (redo.isEmpty()) return false
        undo.addLast(current)
        current = redo.removeLast()
        return true
    }
}

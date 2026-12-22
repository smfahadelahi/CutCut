package com.cutcut.timeline

import com.cutcut.model.Clip
import com.cutcut.model.MediaType
import com.cutcut.model.AspectRatio
import com.cutcut.model.CutCutProject
import com.cutcut.model.Track
import com.cutcut.model.TrackKind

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
            require(clip.mediaType != MediaType.IMAGE || (leftDuration >= 500 && clip.duration - leftDuration >= 500)) { "Image segments must be at least 500 ms" }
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
            require(clip.mediaType != MediaType.IMAGE || end - start >= 500) { "Image duration must be at least 500 ms" }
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
    /** Append after the last clip without changing its source range. */
    fun append(project: CutCutProject, trackId: String, clip: Clip): CutCutProject = editTrack(project, trackId) { track ->
        val end = track.clips.maxOfOrNull { it.end } ?: 0L
        track.copy(clips = track.clips + clip.copy(start = end))
    }

    /** Trim to an existing subrange and close the removed time on a contiguous track. */
    fun rippleTrim(project: CutCutProject, trackId: String, clipId: String, start: Long, end: Long): CutCutProject =
        editTrack(project, trackId) { track ->
            val clip = track.clip(clipId)
            require(start >= clip.start && end <= clip.end && start < end) { "Invalid trim range" }
            require(clip.mediaType != MediaType.IMAGE || end - start >= 500) { "Image duration must be at least 500 ms" }
            val removed = clip.duration - (end - start)
            val trimmed = clip.copy(duration = end - start, sourceIn = Math.addExact(clip.sourceIn, start - clip.start))
            track.copy(clips = track.clips.map {
                when {
                    it.id == clipId -> trimmed
                    it.start >= clip.end -> it.copy(start = it.start - removed)
                    else -> it
                }
            })
        }

    /** Set a video clip's gain, clamping finite inputs to the supported range. */
    fun setVolume(project: CutCutProject, trackId: String, clipId: String, volume: Float): CutCutProject =
        editTrack(project, trackId) { track ->
            require(volume.isFinite()) { "Volume must be finite" }
            val clip = track.clip(clipId)
            require(clip.mediaType == MediaType.VIDEO) { "Images have no audio" }
            track.copy(clips = track.clips.map { if (it.id == clipId) it.copy(volume = volume.coerceIn(0f, 2f)) else it })
        }

    fun toggleMute(project: CutCutProject, trackId: String, clipId: String): CutCutProject =
        editTrack(project, trackId) { track ->
            val clip = track.clip(clipId)
            require(clip.mediaType == MediaType.VIDEO) { "Images have no audio" }
            track.copy(clips = track.clips.map { if (it.id == clipId) it.copy(isMuted = !it.isMuted) else it })
        }

    /** Set the display duration of a still image, rippling subsequent clips. */
    fun resizeImage(project: CutCutProject, trackId: String, clipId: String, duration: Long): CutCutProject =
        editTrack(project, trackId) { track ->
            val clip = track.clip(clipId)
            require(clip.mediaType == MediaType.IMAGE) { "Clip is not an image" }
            require(duration in 500..30_000) { "Image duration must be 500–30000 ms" }
            val delta = duration - clip.duration
            track.copy(clips = track.clips.map {
                when {
                    it.id == clipId -> it.copy(duration = duration)
                    it.start >= clip.end -> it.copy(start = Math.addExact(it.start, delta))
                    else -> it
                }
            })
        }

    fun setAspectRatio(project: CutCutProject, ratio: AspectRatio): CutCutProject =
        project.copy(aspectRatio = ratio, width = ratio.canvasWidth, height = ratio.canvasHeight)

    /** Add an empty visual track. Track order is the compositing order, bottom to top. */
    fun addVisualTrack(project: CutCutProject, id: String, kind: TrackKind): CutCutProject {
        require(kind == TrackKind.VIDEO || kind == TrackKind.OVERLAY) { "Only visual tracks are supported" }
        return project.copy(tracks = project.tracks + Track(id, kind))
    }

    /** Insert a visual clip at an absolute timeline position without modifying other tracks. */
    fun placeVisualClip(project: CutCutProject, trackId: String, clip: Clip, start: Long): CutCutProject =
        editTrack(project, trackId) { track ->
            require(track.kind == TrackKind.VIDEO || track.kind == TrackKind.OVERLAY) { "Not a visual track" }
            track.copy(clips = (track.clips + clip.copy(start = start)).sortedBy { it.start })
        }

    /** Move a visual clip without ripple, atomically rejecting collisions or locked tracks. */
    fun moveVisualClip(project: CutCutProject, sourceTrackId: String, clipId: String, targetTrackId: String, start: Long): CutCutProject {
        val sourceIndex = project.tracks.indexOfFirst { it.id == sourceTrackId }
        val targetIndex = project.tracks.indexOfFirst { it.id == targetTrackId }
        require(sourceIndex >= 0 && targetIndex >= 0) { "Track not found" }
        val source = project.tracks[sourceIndex]
        val target = project.tracks[targetIndex]
        require(!source.locked && !target.locked) { "Track is locked" }
        require(source.kind == TrackKind.VIDEO || source.kind == TrackKind.OVERLAY) { "Not a visual source track" }
        require(target.kind == TrackKind.VIDEO || target.kind == TrackKind.OVERLAY) { "Not a visual target track" }
        val clip = source.clip(clipId).copy(start = start)
        val tracks = project.tracks.toMutableList()
        if (sourceIndex == targetIndex) {
            tracks[sourceIndex] = source.copy(clips = (source.clips.filterNot { it.id == clipId } + clip).sortedBy { it.start })
        } else {
            tracks[sourceIndex] = source.copy(clips = source.clips.filterNot { it.id == clipId })
            tracks[targetIndex] = target.copy(clips = (target.clips + clip).sortedBy { it.start })
        }
        return project.copy(tracks = tracks.toList())
    }

    /** Visible visual clips at a position, in track compositing order. */
    fun activeVisualClips(project: CutCutProject, frame: Long): List<Pair<String, Clip>> {
        require(frame >= 0)
        return project.tracks.filter { it.visible && (it.kind == TrackKind.VIDEO || it.kind == TrackKind.OVERLAY) }
            .flatMap { track -> track.clips.filter { frame >= it.start && frame < it.end }.map { track.id to it } }
    }

    /** Reorder adjacent clips, retaining all source ranges; requires a gapless track. */
    fun move(project: CutCutProject, trackId: String, clipId: String, direction: Int): CutCutProject =
        editTrack(project, trackId) { track ->
            require(direction == -1 || direction == 1)
            val clips = track.clips.sortedBy { it.start }.toMutableList()
            require(clips.isEmpty() || clips.first().start == 0L)
            require(clips.zipWithNext().all { (a, b) -> a.end == b.start }) { "Track must be contiguous" }
            val from = clips.indexOfFirst { it.id == clipId }
            require(from >= 0) { "Clip not found" }
            val to = from + direction
            require(to in clips.indices) { "No clip in that direction" }
            val selected = clips.removeAt(from)
            clips.add(to, selected)
            var position = 0L
            track.copy(clips = clips.map { clip ->
                val result = clip.copy(start = position)
                position = Math.addExact(position, clip.duration)
                result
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

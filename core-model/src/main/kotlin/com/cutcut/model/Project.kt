package com.cutcut.model

import kotlinx.serialization.Serializable

/** A positive rational frame rate, e.g. 30000/1001. */
@Serializable
data class FrameRate(val numerator: Int, val denominator: Int) {
    init { require(numerator > 0 && denominator > 0) }
}

@Serializable
enum class MediaType { VIDEO, IMAGE }

@Serializable
enum class AspectRatio(val canvasWidth: Int, val canvasHeight: Int, val label: String) {
    PORTRAIT_9_16(1080, 1920, "9:16"), LANDSCAPE_16_9(1920, 1080, "16:9"),
    SQUARE_1_1(1080, 1080, "1:1"), FEED_4_5(1080, 1350, "4:5")
}

@Serializable
enum class TrackKind { VIDEO, OVERLAY, AUDIO, TEXT }

/** All positions and durations are in project frames. Ranges are half-open. */
@Serializable
data class Clip(
    val id: String,
    val sourceUri: String,
    val start: Long,
    val duration: Long,
    val sourceIn: Long = 0,
    val mediaType: MediaType = MediaType.VIDEO,
    val mimeType: String? = null,
    val volume: Float = 1f,
    val isMuted: Boolean = false,
) {
    init {
        require(id.isNotBlank() && sourceUri.isNotBlank())
        require(start >= 0 && duration > 0 && sourceIn >= 0)
        require(volume.isFinite() && volume in 0f..2f) { "Volume must be finite and between 0 and 2" }
        Math.addExact(start, duration)
        Math.addExact(sourceIn, duration)
    }
    val end: Long get() = Math.addExact(start, duration)
}

/** Clips in this first model are 1x and non-overlapping within a track. */
@Serializable
data class Track(
    val id: String,
    val kind: TrackKind,
    val clips: List<Clip> = emptyList(),
    val locked: Boolean = false,
    val muted: Boolean = false,
    val visible: Boolean = true,
) {
    init {
        require(id.isNotBlank())
        require(clips.map { it.id }.toSet().size == clips.size) { "Duplicate clip ID" }
        val ordered = clips.sortedBy { it.start }
        require(ordered.zipWithNext().all { (a, b) -> a.end <= b.start }) { "Clips overlap" }
    }
}

@Serializable
data class CutCutProject(
    val id: String,
    val name: String,
    val frameRate: FrameRate,
    val width: Int,
    val height: Int,
    val tracks: List<Track> = emptyList(),
    val schemaVersion: Int = 1,
    val aspectRatio: AspectRatio = AspectRatio.PORTRAIT_9_16,
) {
    init {
        require(id.isNotBlank() && name.isNotBlank())
        require(width > 0 && height > 0 && schemaVersion == 1)
        require(tracks.map { it.id }.toSet().size == tracks.size) { "Duplicate track ID" }
        val clipIds = tracks.flatMap { track -> track.clips.map { it.id } }
        require(clipIds.toSet().size == clipIds.size) { "Duplicate project clip ID" }
    }
}

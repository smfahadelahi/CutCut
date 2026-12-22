package com.cutcut.timeline

import com.cutcut.model.*
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlin.test.*

class VisualTrackTest {
    private fun project() = CutCutProject("p", "Edit", FrameRate(1000, 1), 1080, 1920,
        listOf(Track("main", TrackKind.VIDEO, listOf(Clip("base", "content://a", 0, 2000)))))

    @Test fun activeClipsAreHalfOpenAndInTrackOrder() {
        val p = Timeline.placeVisualClip(Timeline.addVisualTrack(project(), "pip", TrackKind.OVERLAY),
            "pip", Clip("overlay", "content://b", 0, 500), 500)
        assertEquals(listOf("main"), Timeline.activeVisualClips(p, 499).map { it.first })
        assertEquals(listOf("main", "pip"), Timeline.activeVisualClips(p, 500).map { it.first })
        assertEquals(listOf("main"), Timeline.activeVisualClips(p, 1000).map { it.first })
        assertTrue(Timeline.activeVisualClips(p, 2000).isEmpty())
        val hidden = p.copy(tracks = p.tracks.map { if (it.id == "pip") it.copy(visible = false) else it })
        assertEquals(listOf("main"), Timeline.activeVisualClips(hidden, 600).map { it.first })
    }

    @Test fun crossTrackMoveIsAtomicAndUndoable() {
        val p = Timeline.addVisualTrack(project(), "pip", TrackKind.OVERLAY)
        val history = UndoManager(p)
        history.execute { Timeline.moveVisualClip(it, "main", "base", "pip", 120) }
        assertTrue(history.current.tracks[0].clips.isEmpty())
        assertEquals(120L, history.current.tracks[1].clips.single().start)
        assertTrue(history.undo()); assertEquals(p, history.current)
        assertTrue(history.redo())
        assertEquals(history.current, Json.decodeFromString<CutCutProject>(Json.encodeToString(history.current)))
    }

    @Test fun collisionsAndLocksAreRejected() {
        val p = Timeline.placeVisualClip(Timeline.addVisualTrack(project(), "pip", TrackKind.OVERLAY),
            "pip", Clip("overlay", "content://b", 0, 500), 500)
        assertFailsWith<IllegalArgumentException> { Timeline.moveVisualClip(p, "main", "base", "pip", 400) }
        assertEquals(0L, p.tracks[0].clips.single().start)
        val locked = p.copy(tracks = p.tracks.map { if (it.id == "pip") it.copy(locked = true) else it })
        assertFailsWith<IllegalArgumentException> { Timeline.moveVisualClip(locked, "main", "base", "pip", 1500) }
        assertFailsWith<IllegalArgumentException> { Timeline.placeVisualClip(locked, "pip", Clip("c", "content://c", 0, 10), 0) }
        assertFailsWith<IllegalArgumentException> { Timeline.addVisualTrack(p, "pip", TrackKind.OVERLAY) }
    }

    @Test fun clipThumbnailSamplesUseTrimmedSourceTime() {
        val clip = Clip("a", "content://a", 0, 600, sourceIn = 100)
        assertEquals(listOf(200L, 400L, 600L), (0..2).map { ThumbnailSampling.sampleSourceTime(clip, it) })
        val image = Clip("i", "content://i", 0, 3000, mediaType = MediaType.IMAGE)
        assertEquals(0L, ThumbnailSampling.sampleSourceTime(image, 2))
        assertFailsWith<IllegalArgumentException> { ThumbnailSampling.sampleSourceTime(clip, 3) }
        val long = Clip("long", "content://long", 0, Long.MAX_VALUE)
        assertTrue(ThumbnailSampling.sampleSourceTime(long, 2) < Long.MAX_VALUE)
    }
}

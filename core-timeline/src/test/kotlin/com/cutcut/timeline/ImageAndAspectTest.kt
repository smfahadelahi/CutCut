package com.cutcut.timeline

import com.cutcut.model.*
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlin.test.*

class ImageAndAspectTest {
    private fun initial(): CutCutProject = CutCutProject("p", "Mixed", FrameRate(1000, 1), 1080, 1920,
        listOf(Track("main", TrackKind.VIDEO, listOf(
            Clip("v", "content://video", 0, 2000),
            Clip("i", "content://image", 2000, 3000, mediaType = MediaType.IMAGE, mimeType = "image/jpeg"),
            Clip("v2", "content://video2", 5000, 1000)
        ))))

    @Test fun imageResizeRipplesMixedSequenceAndHistory() {
        val history = UndoManager(initial())
        history.execute { Timeline.resizeImage(it, "main", "i", 6000) }
        assertEquals(listOf(0L, 2000L, 8000L), history.current.tracks.single().clips.map { it.start })
        assertEquals(9000L, history.current.tracks.single().clips.last().end)
        assertTrue(history.undo())
        assertEquals(initial(), history.current)
        assertTrue(history.redo())
        assertEquals(6000L, history.current.tracks.single().clips[1].duration)
    }

    @Test fun imageTrimAndSplitEnforceMinimumDuration() {
        val trimmed = Timeline.rippleTrim(initial(), "main", "i", 2500, 4000)
        assertEquals(1500L, trimmed.tracks.single().clips[1].duration)
        assertEquals(3500L, trimmed.tracks.single().clips[2].start)
        assertFailsWith<IllegalArgumentException> { Timeline.resizeImage(initial(), "main", "i", 499) }
        assertFailsWith<IllegalArgumentException> { Timeline.resizeImage(initial(), "main", "i", 30_001) }
        assertFailsWith<IllegalArgumentException> { Timeline.rippleTrim(initial(), "main", "i", 2000, 2499) }
        assertFailsWith<IllegalArgumentException> { Timeline.split(initial(), "main", "i", 2200, "short") }
        val split = Timeline.split(initial(), "main", "i", 3000, "i2")
        assertEquals(listOf(2000L, 1000L, 2000L, 1000L), split.tracks.single().clips.map { it.duration })
    }

    @Test fun aspectRatioUndoRedoAndJsonRoundTrip() {
        val history = UndoManager(initial())
        history.execute { Timeline.setAspectRatio(it, AspectRatio.FEED_4_5) }
        assertEquals(1080, history.current.width)
        assertEquals(1350, history.current.height)
        assertEquals(history.current, Json.decodeFromString<CutCutProject>(Json.encodeToString(history.current)))
        assertTrue(history.undo())
        assertEquals(AspectRatio.PORTRAIT_9_16, history.current.aspectRatio)
        assertTrue(history.redo())
        assertEquals(AspectRatio.FEED_4_5, history.current.aspectRatio)
    }

    @Test fun olderJsonDefaultsToVideoAndPortrait() {
        val old = """{"id":"p","name":"Old","frameRate":{"numerator":1000,"denominator":1},"width":1080,"height":1920,"tracks":[{"id":"main","kind":"VIDEO","clips":[{"id":"v","sourceUri":"content://v","start":0,"duration":1000}]}]}"""
        val project = Json.decodeFromString<CutCutProject>(old)
        assertEquals(AspectRatio.PORTRAIT_9_16, project.aspectRatio)
        assertEquals(MediaType.VIDEO, project.tracks.single().clips.single().mediaType)
        assertNull(project.tracks.single().clips.single().mimeType)
    }
}

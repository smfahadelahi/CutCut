package com.cutcut.timeline

import com.cutcut.model.Clip
import com.cutcut.model.MediaType

/** Three midpoint samples from a trimmed 1x clip, in source timebase units. */
object ThumbnailSampling {
    const val VIDEO_SAMPLES = 3

    fun sampleSourceTime(clip: Clip, index: Int): Long {
        require(index in 0 until VIDEO_SAMPLES)
        if (clip.mediaType == MediaType.IMAGE) return 0L
        val factor = 2 * index + 1
        // Avoid duration * factor overflow, even for very long valid clips.
        val offset = (clip.duration / 6) * factor + (clip.duration % 6) * factor / 6
        return Math.addExact(clip.sourceIn, offset)
    }
}

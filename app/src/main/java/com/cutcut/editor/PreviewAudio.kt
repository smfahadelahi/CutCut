package com.cutcut.editor

import android.content.Context
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import com.cutcut.model.Clip
import com.cutcut.model.MediaType

/** Use PCM instead of encoded passthrough/offload so the gain processor is not bypassed. */
@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
class PreviewRenderersFactory(context: Context, private val gain: GainAudioProcessor) : DefaultRenderersFactory(context) {
    @Suppress("DEPRECATION")
    override fun buildAudioSink(context: Context, enableFloatOutput: Boolean, enableAudioTrackPlaybackParams: Boolean): AudioSink =
        DefaultAudioSink.Builder()
            .setEnableFloatOutput(false)
            .setAudioProcessors(arrayOf<AudioProcessor>(gain))
            .build()
}

fun clipGain(clip: Clip?, draftGain: Pair<String, Float>? = null): Float =
    if (clip == null || clip.mediaType != MediaType.VIDEO || clip.isMuted) 0f
    else if (draftGain?.first == clip.id) draftGain.second else clip.volume

package com.cutcut.editor

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor.AudioFormat
import androidx.media3.common.audio.AudioProcessor.UnhandledAudioFormatException
import androidx.media3.common.audio.BaseAudioProcessor
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.roundToInt

/** Thread-safe PCM-16 gain processor. Gain changes apply to subsequently queued buffers. */
@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
class GainAudioProcessor(initialGain: Float = 1f) : BaseAudioProcessor() {
    @Volatile
    var gain: Float = checkedGain(initialGain)
        set(value) { field = checkedGain(value) }

    override fun onConfigure(inputAudioFormat: AudioFormat): AudioFormat {
        if (inputAudioFormat.encoding != C.ENCODING_PCM_16BIT) throw UnhandledAudioFormatException(inputAudioFormat)
        // Stay active at unity so gain changes need no audio sink reconfiguration.
        return inputAudioFormat
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val bytes = inputBuffer.remaining()
        require(bytes % Short.SIZE_BYTES == 0) { "PCM-16 requires whole samples" }
        val output = replaceOutputBuffer(bytes).order(ByteOrder.nativeOrder())
        inputBuffer.order(ByteOrder.nativeOrder())
        val currentGain = gain
        while (inputBuffer.hasRemaining()) {
            val sample = inputBuffer.short.toInt()
            output.putShort((sample * currentGain).roundToInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort())
        }
        output.flip()
    }

    companion object {
        private fun checkedGain(value: Float): Float {
            require(value.isFinite() && value in 0f..2f) { "Gain must be finite and between 0 and 2" }
            return value
        }
    }
}

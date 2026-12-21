package com.cutcut.editor

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor.AudioFormat
import org.junit.Assert.*
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder

@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
class GainAudioProcessorTest {
    private fun runGain(gain: Float, vararg samples: Short): List<Short> {
        val processor = GainAudioProcessor(gain)
        processor.configure(AudioFormat(48000, 1, C.ENCODING_PCM_16BIT))
        processor.flush()
        val input = ByteBuffer.allocateDirect(samples.size * 2).order(ByteOrder.nativeOrder())
        samples.forEach { input.putShort(it) }
        input.flip()
        processor.queueInput(input)
        val output = processor.output.order(ByteOrder.nativeOrder())
        return List(samples.size) { output.short }
    }

    @Test fun mute() { assertEquals(listOf<Short>(0, 0, 0), runGain(0f, -32768, 1234, 32767)) }
    @Test fun unity() { assertEquals(listOf<Short>(-32768, -1234, 0, 32767), runGain(1f, -32768, -1234, 0, 32767)) }
    @Test fun boostClamps() { assertEquals(listOf<Short>(-32768, -2000, 2000, 32767), runGain(2f, -20000, -1000, 1000, 20000)) }
    @Test fun invalidGainRejected() {
        assertThrows(IllegalArgumentException::class.java) { GainAudioProcessor(Float.NaN) }
        assertThrows(IllegalArgumentException::class.java) { GainAudioProcessor(2.1f) }
    }
}

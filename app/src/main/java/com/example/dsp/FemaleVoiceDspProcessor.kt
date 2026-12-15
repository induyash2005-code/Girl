package com.example.dsp

import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.tanh

/**
 * Lock-free real-time PCM vocal DSP processor supporting mono/stereo 8/16/float PCM frames
 * at 16kHz, 44.1kHz, and 48kHz.
 *
 * Processing chain per channel:
 *  1. High-Pass Biquad (200Hz–600Hz, default 380Hz) to attenuate heavy chest resonance
 *  2. Hann-Windowed OLA Granular Pitch Shifter (1.00x–1.65x, default 1.38x)
 *  3. Peaking EQ (+6.0 dB @ 2600Hz) for crisp female vocal brilliance
 *  4. Mic Gain & Soft-Knee Saturation Limiter to prevent digital clipping
 */
class FemaleVoiceDspProcessor(
    @Volatile var sampleRate: Int = 48000,
    @Volatile var channelCount: Int = 1
) {
    private class ChannelChain {
        val highPass = BiquadFilter()
        val brightnessEq = BiquadFilter()
        val pitchShifter = GranularPitchShifter()

        fun processSample(x: Float, params: DspParameters, sr: Int): Float {
            val srFloat = sr.toFloat()
            highPass.configureHighPass(srFloat, params.highPassCutoffHz, q = 0.75f)
            brightnessEq.configurePeakingEq(srFloat, centerHz = 2600f, gainDb = params.peakingGainDb, q = 1.15f)

            val chestCut = highPass.process(x)
            val shifted = pitchShifter.process(chestCut, params.pitchRatio, sr)
            val brightened = brightnessEq.process(shifted)
            val gained = brightened * params.micGain

            // Soft-knee limiter above 0.85 full scale to stay clean and natural
            return if (abs(gained) > 0.85f) {
                tanh(gained.toDouble()).toFloat()
            } else {
                gained
            }
        }

        fun reset() {
            highPass.reset()
            brightnessEq.reset()
            pitchShifter.reset()
        }
    }

    private val channels = Array(2) { ChannelChain() }

    // Pre-allocated scratch array for optional visualizer telemetry
    private var telemetryScratch = FloatArray(2048)

    fun configureFormat(sampleRateHz: Int, channelsCount: Int) {
        if (sampleRateHz in 8000..192000) {
            sampleRate = sampleRateHz
        }
        channelCount = channelsCount.coerceIn(1, 2)
    }

    fun reset() {
        channels.forEach { it.reset() }
    }

    /**
     * Processes 16-bit signed PCM stored in a ShortArray in-place.
     */
    fun processShorts(
        buffer: ShortArray,
        offset: Int,
        count: Int,
        params: DspParameters,
        telemetrySink: AudioVisualizerBuffer? = null
    ) {
        if (count <= 0) return
        val sr = sampleRate
        val chCount = channelCount.coerceIn(1, 2)
        val active = params.isActiveProcessing
        val end = (offset + count).coerceAtMost(buffer.size)
        var monoSampleCount = 0

        if (telemetrySink != null && telemetryScratch.size < count) {
            telemetryScratch = FloatArray(count)
        }

        var i = offset
        while (i < end) {
            val ch = (i - offset) % chCount
            val normalized = buffer[i] / 32768.0f
            val processed = if (active) {
                channels[ch].processSample(normalized, params, sr)
            } else {
                (normalized * params.micGain).coerceIn(-1f, 1f)
            }
            val outInt = (processed.coerceIn(-1.0f, 0.9999695f) * 32767.0f).toInt()
            buffer[i] = outInt.toShort()

            if (telemetrySink != null && ch == 0) {
                telemetryScratch[monoSampleCount++] = processed
            }
            i++
        }

        if (telemetrySink != null && monoSampleCount > 0) {
            telemetrySink.pushPcmSamples(telemetryScratch, monoSampleCount, sr)
        }
    }

    /**
     * Processes 16-bit little-endian PCM stored in a ByteArray in-place.
     */
    fun processBytes16BitLe(
        buffer: ByteArray,
        offset: Int,
        byteCount: Int,
        params: DspParameters,
        telemetrySink: AudioVisualizerBuffer? = null
    ) {
        if (byteCount < 2) return
        val sr = sampleRate
        val chCount = channelCount.coerceIn(1, 2)
        val active = params.isActiveProcessing
        val alignedCount = (byteCount and 0x7FFFFFFE)
        val end = (offset + alignedCount).coerceAtMost(buffer.size - 1)
        val sampleTotal = (end - offset) / 2
        if (sampleTotal <= 0) return

        if (telemetrySink != null && telemetryScratch.size < sampleTotal) {
            telemetryScratch = FloatArray(sampleTotal)
        }

        var sampleIdx = 0
        var monoSampleCount = 0
        var b = offset
        while (b < end) {
            val lo = buffer[b].toInt() and 0xFF
            val hi = buffer[b + 1].toInt()
            val pcmShort = ((hi shl 8) or lo).toShort()
            val normalized = pcmShort / 32768.0f

            val ch = sampleIdx % chCount
            val processed = if (active) {
                channels[ch].processSample(normalized, params, sr)
            } else {
                (normalized * params.micGain).coerceIn(-1f, 1f)
            }

            val outShort = (processed.coerceIn(-1.0f, 0.9999695f) * 32767.0f).toInt().toShort()
            buffer[b] = (outShort.toInt() and 0xFF).toByte()
            buffer[b + 1] = ((outShort.toInt() shr 8) and 0xFF).toByte()

            if (telemetrySink != null && ch == 0) {
                telemetryScratch[monoSampleCount++] = processed
            }
            sampleIdx++
            b += 2
        }

        if (telemetrySink != null && monoSampleCount > 0) {
            telemetrySink.pushPcmSamples(telemetryScratch, monoSampleCount, sr)
        }
    }

    /**
     * Processes IEEE 32-bit float PCM stored in a FloatArray in-place.
     */
    fun processFloats(
        buffer: FloatArray,
        offset: Int,
        count: Int,
        params: DspParameters,
        telemetrySink: AudioVisualizerBuffer? = null
    ) {
        if (count <= 0) return
        val sr = sampleRate
        val chCount = channelCount.coerceIn(1, 2)
        val active = params.isActiveProcessing
        val end = (offset + count).coerceAtMost(buffer.size)
        var monoSampleCount = 0

        if (telemetrySink != null && telemetryScratch.size < count) {
            telemetryScratch = FloatArray(count)
        }

        var i = offset
        while (i < end) {
            val ch = (i - offset) % chCount
            val x = buffer[i]
            val processed = if (active) {
                channels[ch].processSample(x, params, sr)
            } else {
                (x * params.micGain).coerceIn(-1f, 1f)
            }
            buffer[i] = processed.coerceIn(-1.0f, 1.0f)

            if (telemetrySink != null && ch == 0) {
                telemetryScratch[monoSampleCount++] = buffer[i]
            }
            i++
        }

        if (telemetrySink != null && monoSampleCount > 0) {
            telemetrySink.pushPcmSamples(telemetryScratch, monoSampleCount, sr)
        }
    }

    /**
     * Processes 16-bit PCM inside a ByteBuffer (direct or heap) in-place, preserving buffer position/limit.
     */
    fun processByteBuffer16Bit(
        byteBuffer: ByteBuffer,
        startPos: Int,
        bytesWritten: Int,
        params: DspParameters,
        isFloatEncoding: Boolean = false
    ) {
        if (bytesWritten <= 0) return
        val originalOrder = byteBuffer.order()
        val originalPos = byteBuffer.position()
        val originalLimit = byteBuffer.limit()

        try {
            byteBuffer.order(ByteOrder.LITTLE_ENDIAN)
            val sr = sampleRate
            val chCount = channelCount.coerceIn(1, 2)
            val active = params.isActiveProcessing

            if (isFloatEncoding) {
                val floatCount = bytesWritten / 4
                var idx = 0
                while (idx < floatCount) {
                    val byteIdx = startPos + idx * 4
                    if (byteIdx + 3 >= byteBuffer.capacity()) break
                    val x = byteBuffer.getFloat(byteIdx)
                    val ch = idx % chCount
                    val processed = if (active) {
                        channels[ch].processSample(x, params, sr)
                    } else {
                        (x * params.micGain).coerceIn(-1f, 1f)
                    }
                    byteBuffer.putFloat(byteIdx, processed.coerceIn(-1.0f, 1.0f))
                    idx++
                }
            } else {
                val sampleCount = bytesWritten / 2
                var idx = 0
                while (idx < sampleCount) {
                    val byteIdx = startPos + idx * 2
                    if (byteIdx + 1 >= byteBuffer.capacity()) break
                    val pcmShort = byteBuffer.getShort(byteIdx)
                    val normalized = pcmShort / 32768.0f
                    val ch = idx % chCount
                    val processed = if (active) {
                        channels[ch].processSample(normalized, params, sr)
                    } else {
                        (normalized * params.micGain).coerceIn(-1f, 1f)
                    }
                    val outShort = (processed.coerceIn(-1.0f, 0.9999695f) * 32767.0f).toInt().toShort()
                    byteBuffer.putShort(byteIdx, outShort)
                    idx++
                }
            }
        } finally {
            byteBuffer.order(originalOrder)
            byteBuffer.limit(originalLimit)
            byteBuffer.position(originalPos)
        }
    }
}

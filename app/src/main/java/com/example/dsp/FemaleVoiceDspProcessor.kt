package com.example.dsp

import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.tanh

/**
 * Lock-free real-time PCM vocal DSP processor supporting mono/stereo PCM frames.
 *
 * Feminine vocal processing order:
 *  1. Pre-Shift Sub-Rumble HPF (135 Hz) — preserves speaker fundamental F0 for clean pitch tracking while removing mic thump
 *  2. True Upward Granular Pitch Shifter (1.00x–2.00x) — shifts F0 & harmonics upward into female register
 *  3. Post-Shift Chest & Tone HPF (180Hz–600Hz) — removes residual low male chest boom after shifting
 *  4. Chest De-Mud Dip (260Hz, -3.5dB) — clears boxy/masculine throat resonance
 *  5. Female Formant Presence Boost (2800Hz, +4 to +8dB) — adds natural female vocal brightness & clarity
 *  6. Air Sparkle Peak (5500Hz, +2.5dB) — adds light feminine breathiness
 *  7. Mic Gain & Soft-Knee Limiter
 */
class FemaleVoiceDspProcessor(
    @Volatile var sampleRate: Int = 48000,
    @Volatile var channelCount: Int = 1
) {
    private class ChannelChain {
        val preRumbleHpf = BiquadFilter()
        val pitchShifter = GranularPitchShifter()
        val postHighPass = BiquadFilter()
        val chestDip = BiquadFilter()
        val brightnessEq = BiquadFilter()
        val airEq = BiquadFilter()

        fun processSample(x: Float, params: DspParameters, sr: Int): Float {
            val srFloat = sr.toFloat()
            preRumbleHpf.configureHighPass(srFloat, cutoffHz = 135f, q = 0.7071f)
            postHighPass.configureHighPass(srFloat, cutoffHz = params.highPassCutoffHz, q = 0.78f)
            chestDip.configurePeakingEq(srFloat, centerHz = 260f, gainDb = params.chestCutDb, q = 1.0f)
            brightnessEq.configurePeakingEq(srFloat, centerHz = 2800f, gainDb = params.peakingGainDb, q = 1.15f)
            airEq.configurePeakingEq(srFloat, centerHz = 5500f, gainDb = params.airBoostDb, q = 0.9f)

            val cleanIn = preRumbleHpf.process(x)
            val shifted = pitchShifter.process(cleanIn, params.pitchRatio, sr)
            val highPassed = postHighPass.process(shifted)
            val deMudded = chestDip.process(highPassed)
            val brightened = brightnessEq.process(deMudded)
            val airy = airEq.process(brightened)
            val gained = airy * params.micGain

            return if (abs(gained) > 0.85f) {
                tanh(gained.toDouble()).toFloat()
            } else {
                gained
            }
        }

        fun reset() {
            preRumbleHpf.reset()
            pitchShifter.reset()
            postHighPass.reset()
            chestDip.reset()
            brightnessEq.reset()
            airEq.reset()
        }
    }

    private val channels = Array(2) { ChannelChain() }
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

package com.example

import com.example.dsp.AudioVisualizerBuffer
import com.example.dsp.BiquadFilter
import com.example.dsp.DspParameters
import com.example.dsp.FemaleVoiceDspProcessor
import com.example.dsp.GranularPitchShifter
import com.example.dsp.VoicePreset
import com.example.dsp.VoiceSampleAnalyzer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

class DspEngineTest {

    @Test
    fun `high pass biquad attenuates low chest frequencies`() {
        val sr = 48000f
        val hpf = BiquadFilter().apply { configureHighPass(sr, 380f) }

        var lowRms = 0.0
        val n = 4800
        for (i in 0 until n) {
            val s = sin(2.0 * PI * 110.0 * i / sr).toFloat()
            val out = hpf.process(s)
            if (i > 1200) lowRms += out * out
        }
        lowRms = sqrt(lowRms / (n - 1200))

        hpf.reset()
        var highRms = 0.0
        for (i in 0 until n) {
            val s = sin(2.0 * PI * 1200.0 * i / sr).toFloat()
            val out = hpf.process(s)
            if (i > 1200) highRms += out * out
        }
        highRms = sqrt(highRms / (n - 1200))

        assertTrue("110Hz should be strongly attenuated vs 1200Hz ($lowRms vs $highRms)", lowRms < highRms * 0.25)
    }

    @Test
    fun `pitch shifter raises 120Hz signal upward to ~180Hz at 1_50x`() {
        val sr = 48000
        val shifter = GranularPitchShifter()
        val totalSamples = sr / 2 // 0.5 seconds
        val out = FloatArray(totalSamples)

        for (i in 0 until totalSamples) {
            val input = sin(2.0 * PI * 120.0 * i / sr).toFloat()
            out[i] = shifter.process(input, pitchRatio = 1.50f, sampleRate = sr)
        }

        // Measure dominant frequency in steady-state second half via DFT scan (60Hz..300Hz)
        val start = totalSamples / 2
        val len = 4096
        var peakFreq = 0
        var peakMag = -1.0

        for (freq in 60..300 step 5) {
            var re = 0.0
            var im = 0.0
            val w = 2.0 * PI * freq / sr
            for (n in 0 until len) {
                val s = out[start + n]
                re += s * cos(w * n)
                im -= s * sin(w * n)
            }
            val mag = sqrt(re * re + im * im)
            if (mag > peakMag) {
                peakMag = mag
                peakFreq = freq
            }
        }

        assertTrue("Expected upward pitch shift near 180Hz, got ${peakFreq}Hz", peakFreq in 165..195)
    }

    @Test
    fun `voice sample analyzer detects female F0 and matches clone pitch ratio`() {
        val sr = 48000
        val n = sr // 1 second
        val femaleVoice = FloatArray(n) { i ->
            val t = i.toDouble() / sr
            (0.50 * sin(2.0 * PI * 230.0 * t) +
                0.25 * sin(2.0 * PI * 460.0 * t) +
                0.12 * sin(2.0 * PI * 2800.0 * t)).toFloat()
        }

        val analysis = VoiceSampleAnalyzer.analyzePcmSamples(femaleVoice, sr)
        assertTrue("Detected F0 should be near 230Hz, got ${analysis.medianF0Hz}", analysis.medianF0Hz in 215f..245f)

        val clone = VoiceSampleAnalyzer.buildClonedProfile("Test Girl", analysis, userBaseF0Hz = 120f)
        assertTrue("Matched pitch ratio should be ~1.92x, got ${clone.matchedPitchRatio}", clone.matchedPitchRatio in 1.75f..2.00f)
    }

    @Test
    fun `six female presets exist plus bypass`() {
        val femalePresets = VoicePreset.entries.filter { !it.isBypass }
        assertEquals(6, femalePresets.size)
    }

    @Test
    fun `dsp processor handles all PCM buffer types and populates visualizer`() {
        val sr = 48000
        val dsp = FemaleVoiceDspProcessor(sampleRate = sr, channelCount = 1)
        val params = DspParameters(enabled = true, pitchRatio = 1.52f, highPassCutoffHz = 290f, micGain = 1.20f)
        val visualizer = AudioVisualizerBuffer()

        val shorts = ShortArray(1024) { i ->
            (sin(2.0 * PI * 140.0 * i / sr) * 12000.0).toInt().toShort()
        }
        dsp.processShorts(shorts, 0, shorts.size, params, visualizer)
        visualizer.sampleForFrame()

        assertTrue("Visualizer RMS should be > 0", visualizer.currentRms > 0.01f)
        assertTrue("Visualizer spectrum should show energy", visualizer.spectrumOut.maxOrNull()!! > 0.1f)

        val bytes = ByteArray(1024)
        for (i in 0 until 512) {
            val v = (sin(2.0 * PI * 300.0 * i / sr) * 10000.0).toInt().toShort()
            bytes[i * 2] = (v.toInt() and 0xFF).toByte()
            bytes[i * 2 + 1] = ((v.toInt() shr 8) and 0xFF).toByte()
        }
        dsp.processBytes16BitLe(bytes, 0, bytes.size, params)

        val floats = FloatArray(512) { i -> (sin(2.0 * PI * 300.0 * i / sr) * 0.4).toFloat() }
        dsp.processFloats(floats, 0, floats.size, params)
        assertTrue("Float PCM output should remain bounded", floats.all { abs(it) <= 1.0f && !it.isNaN() })

        val bb = ByteBuffer.allocateDirect(512).order(ByteOrder.LITTLE_ENDIAN)
        for (i in 0 until 256) {
            bb.putShort((sin(2.0 * PI * 300.0 * i / sr) * 9000.0).toInt().toShort())
        }
        bb.position(0)
        dsp.processByteBuffer16Bit(bb, startPos = 0, bytesWritten = 512, params = params)
        assertEquals(0, bb.position())
    }
}

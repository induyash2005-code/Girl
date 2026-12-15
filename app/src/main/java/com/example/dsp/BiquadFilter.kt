package com.example.dsp

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin

/**
 * Direct-Form II Transposed Biquad IIR filter with zero heap allocations on the audio thread.
 */
class BiquadFilter {
    private var b0 = 1.0f
    private var b1 = 0.0f
    private var b2 = 0.0f
    private var a1 = 0.0f
    private var a2 = 0.0f

    private var z1 = 0.0f
    private var z2 = 0.0f

    private var lastSampleRate = -1f
    private var lastFreq = -1f
    private var lastGainDb = Float.NaN
    private var lastQ = -1f

    fun configureHighPass(sampleRate: Float, cutoffHz: Float, q: Float = 0.7071f) {
        val clampedFreq = cutoffHz.coerceIn(40f, sampleRate * 0.45f)
        if (sampleRate == lastSampleRate && clampedFreq == lastFreq && q == lastQ && lastGainDb == 0f) {
            return
        }
        lastSampleRate = sampleRate
        lastFreq = clampedFreq
        lastGainDb = 0f
        lastQ = q

        val w0 = (2.0 * PI * clampedFreq / sampleRate).toFloat()
        val cosW0 = cos(w0.toDouble()).toFloat()
        val sinW0 = sin(w0.toDouble()).toFloat()
        val alpha = sinW0 / (2.0f * q)

        val a0 = 1.0f + alpha
        val invA0 = 1.0f / a0

        b0 = ((1.0f + cosW0) * 0.5f) * invA0
        b1 = (-(1.0f + cosW0)) * invA0
        b2 = ((1.0f + cosW0) * 0.5f) * invA0
        a1 = (-2.0f * cosW0) * invA0
        a2 = (1.0f - alpha) * invA0
    }

    fun configurePeakingEq(sampleRate: Float, centerHz: Float, gainDb: Float, q: Float = 1.15f) {
        val clampedFreq = centerHz.coerceIn(80f, sampleRate * 0.45f)
        if (sampleRate == lastSampleRate && clampedFreq == lastFreq && gainDb == lastGainDb && q == lastQ) {
            return
        }
        lastSampleRate = sampleRate
        lastFreq = clampedFreq
        lastGainDb = gainDb
        lastQ = q

        val aAmp = 10.0.pow(gainDb / 40.0).toFloat()
        val w0 = (2.0 * PI * clampedFreq / sampleRate).toFloat()
        val cosW0 = cos(w0.toDouble()).toFloat()
        val sinW0 = sin(w0.toDouble()).toFloat()
        val alpha = sinW0 / (2.0f * q)

        val a0 = 1.0f + alpha / aAmp
        val invA0 = 1.0f / a0

        b0 = (1.0f + alpha * aAmp) * invA0
        b1 = (-2.0f * cosW0) * invA0
        b2 = (1.0f - alpha * aAmp) * invA0
        a1 = (-2.0f * cosW0) * invA0
        a2 = (1.0f - alpha / aAmp) * invA0
    }

    fun process(x: Float): Float {
        val y = b0 * x + z1
        z1 = b1 * x - a1 * y + z2
        z2 = b2 * x - a2 * y
        return y
    }

    fun reset() {
        z1 = 0.0f
        z2 = 0.0f
    }
}

package com.example.dsp

import kotlin.math.PI
import kotlin.math.cos

/**
 * Lock-free, zero-allocation Hann-windowed Overlap-Add (OLA) granular pitch shifter.
 *
 * Uses two 180-degree phase-offset Hann-windowed delay grains reading from a circular ring buffer
 * with linear fractional interpolation. Because hann(p) + hann(p + 0.5) == 1.0 identically,
 * crossfading between the two grains preserves constant energy without metallic amplitude flutter.
 */
class GranularPitchShifter(
    private val ringCapacity: Int = 8192
) {
    private val mask = ringCapacity - 1
    private val ring = FloatArray(ringCapacity)

    private var writePos = 0
    private var grainPhase = 0.0f

    // Pre-computed 512-entry Hann lookup table for fast real-time window evaluation
    private val hannLutSize = 512
    private val hannLut = FloatArray(hannLutSize) { i ->
        val p = i.toFloat() / hannLutSize.toFloat()
        (0.5 * (1.0 - cos(2.0 * PI * p))).toFloat()
    }

    init {
        require(ringCapacity and mask == 0) { "ringCapacity must be a power of 2" }
    }

    fun process(sample: Float, pitchRatio: Float, sampleRate: Int): Float {
        // Store incoming sample into circular delay ring
        ring[writePos] = sample

        // Bypass quickly if ratio is effectively unity
        if (pitchRatio in 0.995f..1.005f) {
            writePos = (writePos + 1) and mask
            return sample
        }

        // ~26ms grain window tuned for natural human vocal pitch periods across 16kHz–48kHz
        val grainSize = (sampleRate * 0.026f).coerceIn(256f, 2048f)

        // Delay rate delta: positive pitch ratio reads faster than write pointer,
        // meaning delay shrinks at (pitchRatio - 1.0) samples per sample.
        // Phase step per sample = (pitchRatio - 1.0) / grainSize.
        val phaseStep = (pitchRatio - 1.0f) / grainSize

        val phaseA = grainPhase
        val phaseB = phaseA + 0.5f - if (phaseA >= 0.5f) 1.0f else 0.0f

        val delayA = phaseA * grainSize + 2.0f
        val delayB = phaseB * grainSize + 2.0f

        val sampleA = readInterpolated(delayA)
        val sampleB = readInterpolated(delayB)

        val winA = lookupHann(phaseA)
        val winB = lookupHann(phaseB)

        var nextPhase = grainPhase + phaseStep
        if (nextPhase >= 1.0f) nextPhase -= 1.0f
        if (nextPhase < 0.0f) nextPhase += 1.0f
        grainPhase = nextPhase

        writePos = (writePos + 1) and mask
        return sampleA * winA + sampleB * winB
    }

    private fun readInterpolated(delaySamples: Float): Float {
        val readPos = writePos - delaySamples
        val idx0 = kotlin.math.floor(readPos).toInt()
        val frac = readPos - idx0
        val s0 = ring[idx0 and mask]
        val s1 = ring[(idx0 + 1) and mask]
        return s0 + (s1 - s0) * frac
    }

    private fun lookupHann(phase: Float): Float {
        val idx = (phase * hannLutSize).toInt().coerceIn(0, hannLutSize - 1)
        return hannLut[idx]
    }

    fun reset() {
        ring.fill(0f)
        writePos = 0
        grainPhase = 0f
    }
}

package com.example.dsp

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.floor

/**
 * Lock-free, zero-allocation Phase-Locked WSOLA (Waveform-Similarity Overlap-Add)
 * Hann-windowed granular pitch shifter.
 *
 * Uses two 180-degree out-of-phase Hann-windowed read pointers advancing at `pitchRatio`.
 * Whenever a grain completes its Hann fade-out (amplitude == 0.0), its read pointer
 * repositions behind `writePos` and locks onto the waveform lag with highest cross-correlation
 * to the active grain, eliminating phase cancellation and metallic/robotic artifacts.
 */
class GranularPitchShifter(
    private val ringCapacity: Int = 8192
) {
    private val mask = ringCapacity - 1
    private val ring = FloatArray(ringCapacity)

    private var writePos = 0
    private var readPosA = 0.0f
    private var readPosB = 0.0f
    private var phaseA = 0.0f
    private var phaseB = 0.5f
    private var initialized = false

    private val hannLutSize = 512
    private val hannLut = FloatArray(hannLutSize) { i ->
        val p = i.toFloat() / hannLutSize.toFloat()
        (0.5 * (1.0 - cos(2.0 * PI * p))).toFloat()
    }

    init {
        require(ringCapacity and mask == 0) { "ringCapacity must be a power of 2" }
    }

    fun process(sample: Float, pitchRatio: Float, sampleRate: Int): Float {
        ring[writePos and mask] = sample

        if (pitchRatio in 0.995f..1.005f) {
            writePos++
            initialized = false
            return sample
        }

        // ~24ms grain window (scales cleanly from 16kHz to 48kHz)
        val grainSamples = (sampleRate * 0.024f).toInt().coerceIn(256, 1536)
        val phaseStep = 1.0f / grainSamples.toFloat()

        if (!initialized) {
            val baseStart = writePos - grainSamples * 1.25f
            readPosA = baseStart
            readPosB = baseStart + grainSamples * 0.5f * pitchRatio
            phaseA = 0.0f
            phaseB = 0.5f
            initialized = true
        }

        // Advance both read pointers at exact pitchRatio speed
        readPosA += pitchRatio
        readPosB += pitchRatio

        // Keep read pointers strictly behind writePos
        val maxRead = writePos - 4.0f
        if (readPosA > maxRead) readPosA = maxRead
        if (readPosB > maxRead) readPosB = maxRead

        val sA = readInterpolated(readPosA)
        val sB = readInterpolated(readPosB)
        val out = sA * lookupHann(phaseA) + sB * lookupHann(phaseB)

        phaseA += phaseStep
        phaseB += phaseStep

        if (phaseA >= 1.0f) {
            phaseA -= 1.0f
            readPosA = findPhaseLockedStart(
                referenceReadPos = readPosB,
                grainSamples = grainSamples,
                pitchRatio = pitchRatio,
                sampleRate = sampleRate
            )
        }

        if (phaseB >= 1.0f) {
            phaseB -= 1.0f
            readPosB = findPhaseLockedStart(
                referenceReadPos = readPosA,
                grainSamples = grainSamples,
                pitchRatio = pitchRatio,
                sampleRate = sampleRate
            )
        }

        writePos++
        return out
    }

    /**
     * Searches a ~14ms neighborhood behind the nominal reset position to find the
     * waveform alignment matching the currently active grain's local phase.
     */
    private fun findPhaseLockedStart(
        referenceReadPos: Float,
        grainSamples: Int,
        pitchRatio: Float,
        sampleRate: Int
    ): Float {
        val margin = ((pitchRatio - 1.0f).coerceAtLeast(0.15f) * grainSamples) + 32f
        val nominalStart = (writePos - margin).toInt()
        val refCenter = referenceReadPos.toInt()
        val searchLagMax = (sampleRate * 0.014f).toInt().coerceIn(96, 512)
        val templateLen = (sampleRate * 0.004f).toInt().coerceIn(32, 128)
        val step = 2

        var bestDelta = 0
        var bestScore = Float.NEGATIVE_INFINITY

        var delta = 0
        while (delta <= searchLagMax) {
            val candBase = nominalStart - delta
            var score = 0.0f
            var k = 0
            while (k < templateLen) {
                val r = ring[(refCenter - k) and mask]
                val c = ring[(candBase - k) and mask]
                score += r * c
                k += step
            }
            if (score > bestScore) {
                bestScore = score
                bestDelta = delta
            }
            delta += 2
        }

        return (nominalStart - bestDelta).toFloat()
    }

    private fun readInterpolated(pos: Float): Float {
        val idx0 = floor(pos).toInt()
        val frac = pos - idx0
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
        readPosA = 0f
        readPosB = 0f
        phaseA = 0f
        phaseB = 0.5f
        initialized = false
    }
}

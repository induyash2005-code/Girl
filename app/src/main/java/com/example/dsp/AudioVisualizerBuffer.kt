package com.example.dsp

import java.util.concurrent.atomic.AtomicLong
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Lock-free ring buffer + pre-allocated Radix-2 FFT analyzer that feeds the Compose
 * real-time crimson & gold waveform and frequency spectrum visualizer at 60+ fps
 * with zero per-frame allocations on either the audio thread or the UI thread.
 */
class AudioVisualizerBuffer(
    val waveformPoints: Int = 128,
    val spectrumBins: Int = 40,
    private val fftSize: Int = 512
) {
    private val ringMask = 1023
    private val ringBuffer = FloatArray(1024)
    @Volatile private var writeIndex = 0
    @Volatile private var sampleRate = 48000
    private val sequence = AtomicLong(0L)

    // Pre-allocated FFT working arrays (accessed on UI/render snapshot thread only)
    private val fftReal = FloatArray(fftSize)
    private val fftImag = FloatArray(fftSize)
    private val hannWindow = FloatArray(fftSize) { i ->
        (0.5 * (1.0 - cos(2.0 * PI * i / (fftSize - 1)))).toFloat()
    }

    // Pre-allocated bit-reversal lookup for fast FFT
    private val bitRev = IntArray(fftSize).apply {
        val bits = Integer.numberOfTrailingZeros(fftSize)
        for (i in 0 until fftSize) {
            var rev = 0
            var n = i
            for (b in 0 until bits) {
                rev = (rev shl 1) or (n and 1)
                n = n shr 1
            }
            this[i] = rev
        }
    }

    // Reusable output snapshot arrays written by sampleSnapshot() for Canvas rendering
    val waveformOut = FloatArray(waveformPoints)
    val spectrumOut = FloatArray(spectrumBins)
    val peakHoldOut = FloatArray(spectrumBins)
    var currentRms: Float = 0f
        private set
    var currentPeakDb: Float = -60f
        private set

    private var lastRenderedSeq = -1L

    /**
     * Called from the real-time audio thread. Lock-free & allocation-free.
     */
    fun pushPcmSamples(samples: FloatArray, count: Int, currentSampleRate: Int) {
        if (count <= 0) return
        sampleRate = currentSampleRate
        var wp = writeIndex
        for (i in 0 until count) {
            ringBuffer[wp and ringMask] = samples[i]
            wp++
        }
        writeIndex = wp
        sequence.incrementAndGet()
    }

    fun clear() {
        ringBuffer.fill(0f)
        waveformOut.fill(0f)
        spectrumOut.fill(0f)
        peakHoldOut.fill(0f)
        currentRms = 0f
        currentPeakDb = -60f
        sequence.incrementAndGet()
    }

    /**
     * Updates [waveformOut], [spectrumOut], and [peakHoldOut] in-place for smooth Canvas drawing.
     * Applies smooth exponential decay when audio goes quiet so bars fall naturally without jitter.
     */
    fun sampleForFrame() {
        val seq = sequence.get()
        val wp = writeIndex

        if (seq == lastRenderedSeq) {
            // Smooth decay when no new audio buffer arrived this frame
            for (i in 0 until waveformPoints) {
                waveformOut[i] *= 0.86f
            }
            for (i in 0 until spectrumBins) {
                spectrumOut[i] *= 0.84f
                peakHoldOut[i] = max(spectrumOut[i], peakHoldOut[i] - 0.015f)
            }
            currentRms *= 0.86f
            return
        }
        lastRenderedSeq = seq

        // 1. Extract recent waveform window (decimated cleanly over 512 samples)
        var sumSq = 0f
        var maxAbs = 0f
        val waveSpan = fftSize
        val startIdx = wp - waveSpan
        for (i in 0 until waveformPoints) {
            val srcOffset = (i * waveSpan) / waveformPoints
            val s = ringBuffer[(startIdx + srcOffset) and ringMask]
            waveformOut[i] = s.coerceIn(-1f, 1f)
        }

        // 2. Copy Hann-windowed samples into FFT buffers & measure RMS
        val fftStart = wp - fftSize
        for (i in 0 until fftSize) {
            val s = ringBuffer[(fftStart + i) and ringMask]
            sumSq += s * s
            val absS = kotlin.math.abs(s)
            if (absS > maxAbs) maxAbs = absS
            val rev = bitRev[i]
            fftReal[rev] = s * hannWindow[i]
            fftImag[rev] = 0f
        }

        currentRms = sqrt(sumSq / fftSize)
        currentPeakDb = if (maxAbs > 1e-4f) {
            (20f * log10(maxAbs)).coerceIn(-60f, 0f)
        } else {
            -60f
        }

        // 3. In-place iterative Cooley-Tukey Radix-2 FFT
        var size = 2
        while (size <= fftSize) {
            val half = size / 2
            val angleStep = (-2.0 * PI / size).toFloat()
            val wStepR = cos(angleStep.toDouble()).toFloat()
            val wStepI = sin(angleStep.toDouble()).toFloat()

            var start = 0
            while (start < fftSize) {
                var wR = 1.0f
                var wI = 0.0f
                for (k in 0 until half) {
                    val evenIdx = start + k
                    val oddIdx = evenIdx + half
                    val oR = fftReal[oddIdx]
                    val oI = fftImag[oddIdx]

                    val tR = wR * oR - wI * oI
                    val tI = wR * oI + wI * oR

                    val eR = fftReal[evenIdx]
                    val eI = fftImag[evenIdx]

                    fftReal[evenIdx] = eR + tR
                    fftImag[evenIdx] = eI + tI
                    fftReal[oddIdx] = eR - tR
                    fftImag[oddIdx] = eI - tI

                    val nextWR = wR * wStepR - wI * wStepI
                    wI = wR * wStepI + wI * wStepR
                    wR = nextWR
                }
                start += size
            }
            size = size shl 1
        }

        // 4. Map positive FFT bins (80Hz – 9kHz vocal band) logarithmically onto [spectrumBins]
        val nyquist = sampleRate * 0.5f
        val minFreq = 85f
        val maxFreq = min(9000f, nyquist)
        val halfFft = fftSize / 2
        val binHz = sampleRate.toFloat() / fftSize.toFloat()

        for (b in 0 until spectrumBins) {
            val t0 = b.toFloat() / spectrumBins
            val t1 = (b + 1).toFloat() / spectrumBins
            val f0 = minFreq * Math.pow((maxFreq / minFreq).toDouble(), t0.toDouble()).toFloat()
            val f1 = minFreq * Math.pow((maxFreq / minFreq).toDouble(), t1.toDouble()).toFloat()

            val idx0 = (f0 / binHz).toInt().coerceIn(1, halfFft - 1)
            val idx1 = (f1 / binHz).toInt().coerceIn(idx0, halfFft - 1)

            var peakMag = 0f
            for (k in idx0..idx1) {
                val mag = sqrt(fftReal[k] * fftReal[k] + fftImag[k] * fftImag[k]) / (fftSize * 0.25f)
                if (mag > peakMag) peakMag = mag
            }

            // Convert magnitude to normalized perceptual dB [0f..1f]
            val db = if (peakMag > 1e-5f) 20f * log10(peakMag) else -65f
            val normalized = ((db + 54f) / 48f).coerceIn(0f, 1f)

            // Fast attack, smooth release for 60fps fluid motion
            val prev = spectrumOut[b]
            val smoothed = if (normalized > prev) {
                prev + (normalized - prev) * 0.65f
            } else {
                prev + (normalized - prev) * 0.25f
            }
            spectrumOut[b] = smoothed
            peakHoldOut[b] = max(smoothed, peakHoldOut[b] - 0.010f)
        }
    }
}

package com.example.dsp

import android.content.Context
import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import android.provider.OpenableColumns
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sqrt

data class ClonedVoiceProfile(
    val id: String,
    val name: String,
    val targetF0Hz: Float,
    val brightnessHz: Float,
    val matchedPitchRatio: Float,
    val highPassHz: Float,
    val peakingDb: Float,
    val chestCutDb: Float,
    val airBoostDb: Float,
    val micGain: Float = 1.20f,
    val createdAtMs: Long = System.currentTimeMillis()
) {
    fun toDspParameters(enabled: Boolean = true): DspParameters = DspParameters(
        enabled = enabled,
        pitchRatio = matchedPitchRatio,
        highPassCutoffHz = highPassHz,
        peakingGainDb = peakingDb,
        chestCutDb = chestCutDb,
        airBoostDb = airBoostDb,
        micGain = micGain,
        bypass = false
    ).normalized()
}

data class VoiceAnalysisResult(
    val medianF0Hz: Float,
    val spectralCentroidHz: Float,
    val presenceRatio: Float,
    val airRatio: Float,
    val lowChestRatio: Float,
    val voicedFramesCount: Int
)

/**
 * On-device acoustic voice profiler & cloner.
 * Decodes user-supplied audio samples (.wav, .mp3, .m4a, .aac, .ogg) using MediaExtractor + MediaCodec,
 * extracts fundamental pitch (F0) via normalized autocorrelation and formant energy distribution,
 * and synthesizes matching DSP parameters to replicate that target vocal timbre.
 */
object VoiceSampleAnalyzer {

    fun analyzeAudioUri(
        context: Context,
        uri: Uri,
        userBaseF0Hz: Float,
        customName: String? = null
    ): Result<ClonedVoiceProfile> = runCatching {
        val displayName = customName?.trim()?.takeIf { it.isNotEmpty() }
            ?: resolveFileName(context, uri)
                .substringBeforeLast('.')
                .take(26)
                .ifBlank { "Cloned Voice" }

        val (pcm, sampleRate) = decodeAudioToMonoFloat(context, uri)
        require(pcm.isNotEmpty()) { "Audio sample contains no readable audio frames." }

        val analysis = analyzePcmSamples(pcm, sampleRate)
        require(analysis.voicedFramesCount >= 3) {
            "Could not detect clear vocal speech in this clip. Try a cleaner 2-10s voice sample."
        }

        buildClonedProfile(
            name = displayName,
            analysis = analysis,
            userBaseF0Hz = userBaseF0Hz
        )
    }

    fun analyzePcmSamples(samples: FloatArray, sampleRate: Int): VoiceAnalysisResult {
        val frameSize = (sampleRate * 0.032f).toInt().coerceIn(512, 2048)
        val hop = (frameSize / 2).coerceAtLeast(256)
        val minLag = (sampleRate / 420f).toInt().coerceAtLeast(16)
        val maxLag = (sampleRate / 75f).toInt().coerceAtMost(frameSize - 2)

        val detectedF0s = ArrayList<Float>()
        var totalLowEnergy = 0.0
        var totalMidEnergy = 0.0
        var totalPresenceEnergy = 0.0
        var totalAirEnergy = 0.0

        var start = 0
        while (start + frameSize <= samples.size) {
            var rmsSq = 0.0
            for (i in 0 until frameSize) {
                val v = samples[start + i]
                rmsSq += v * v
            }
            val rms = sqrt(rmsSq / frameSize)

            if (rms > 0.015) {
                val f0 = detectFrameF0(samples, start, frameSize, minLag, maxLag, sampleRate)
                if (f0 != null) {
                    detectedF0s.add(f0)
                }

                // Measure vocal band energy via Goertzel bank across key formant frequencies
                val eLow = bandEnergy(samples, start, frameSize, sampleRate, floatArrayOf(140f, 220f, 300f))
                val eMid = bandEnergy(samples, start, frameSize, sampleRate, floatArrayOf(500f, 850f, 1250f))
                val ePres = bandEnergy(samples, start, frameSize, sampleRate, floatArrayOf(2100f, 2800f, 3500f))
                val eAir = bandEnergy(samples, start, frameSize, sampleRate, floatArrayOf(4600f, 5800f, 7000f))

                totalLowEnergy += eLow
                totalMidEnergy += eMid
                totalPresenceEnergy += ePres
                totalAirEnergy += eAir
            }
            start += hop
        }

        val medianF0 = if (detectedF0s.isNotEmpty()) {
            detectedF0s.sort()
            detectedF0s[detectedF0s.size / 2]
        } else {
            210f
        }

        val sumAll = (totalLowEnergy + totalMidEnergy + totalPresenceEnergy + totalAirEnergy).coerceAtLeast(1e-9)
        val lowRatio = (totalLowEnergy / sumAll).toFloat()
        val presenceRatio = (totalPresenceEnergy / sumAll).toFloat()
        val airRatio = (totalAirEnergy / sumAll).toFloat()

        val centroid = ((totalLowEnergy * 220.0 + totalMidEnergy * 850.0 +
            totalPresenceEnergy * 2800.0 + totalAirEnergy * 5800.0) / sumAll).toFloat()

        return VoiceAnalysisResult(
            medianF0Hz = medianF0,
            spectralCentroidHz = centroid.coerceIn(300f, 4500f),
            presenceRatio = presenceRatio,
            airRatio = airRatio,
            lowChestRatio = lowRatio,
            voicedFramesCount = detectedF0s.size
        )
    }

    fun buildClonedProfile(
        name: String,
        analysis: VoiceAnalysisResult,
        userBaseF0Hz: Float
    ): ClonedVoiceProfile {
        val safeUserF0 = userBaseF0Hz.coerceIn(75f, 260f)
        // Ensure target female F0 stays in natural female speaking band (165Hz..320Hz)
        val effectiveTargetF0 = analysis.medianF0Hz.coerceIn(165f, 320f)
        val matchedRatio = (effectiveTargetF0 / safeUserF0).coerceIn(1.12f, 2.00f)

        // Brighter/lighter female samples need higher HPF & presence boost to match timbre
        val hpfHz = (240f + (1f - analysis.lowChestRatio).coerceIn(0f, 1f) * 140f).coerceIn(220f, 400f)
        val peakingDb = (4.5f + analysis.presenceRatio * 12f).coerceIn(4.2f, 8.5f)
        val chestCutDb = (-2.2f - (1f - analysis.lowChestRatio) * 3.5f).coerceIn(-6.0f, -2.0f)
        val airBoostDb = (1.8f + analysis.airRatio * 14f).coerceIn(1.5f, 5.2f)

        return ClonedVoiceProfile(
            id = "clone_${System.currentTimeMillis()}",
            name = name,
            targetF0Hz = effectiveTargetF0,
            brightnessHz = analysis.spectralCentroidHz,
            matchedPitchRatio = matchedRatio,
            highPassHz = hpfHz,
            peakingDb = peakingDb,
            chestCutDb = chestCutDb,
            airBoostDb = airBoostDb,
            micGain = 1.22f
        )
    }

    private fun detectFrameF0(
        samples: FloatArray,
        offset: Int,
        frameSize: Int,
        minLag: Int,
        maxLag: Int,
        sampleRate: Int
    ): Float? {
        var bestLag = -1
        var bestCorr = 0.0
        val windowLen = frameSize - maxLag
        if (windowLen <= 32) return null

        for (lag in minLag..maxLag) {
            var num = 0.0
            var denA = 0.0
            var denB = 0.0
            for (i in 0 until windowLen) {
                val a = samples[offset + i]
                val b = samples[offset + i + lag]
                num += a * b
                denA += a * a
                denB += b * b
            }
            val denom = sqrt(denA * denB)
            val corr = if (denom > 1e-8) num / denom else 0.0
            if (corr > bestCorr) {
                bestCorr = corr
                bestLag = lag
            }
        }

        if (bestLag <= 0 || bestCorr < 0.52) return null
        return sampleRate.toFloat() / bestLag.toFloat()
    }

    private fun bandEnergy(
        samples: FloatArray,
        offset: Int,
        frameSize: Int,
        sampleRate: Int,
        freqs: FloatArray
    ): Double {
        var sum = 0.0
        for (f in freqs) {
            val omega = 2.0 * PI * f / sampleRate
            val coeff = 2.0 * cos(omega)
            var q0: Double
            var q1 = 0.0
            var q2 = 0.0
            for (i in 0 until frameSize) {
                q0 = coeff * q1 - q2 + samples[offset + i]
                q2 = q1
                q1 = q0
            }
            val magSq = (q1 * q1 + q2 * q2 - q1 * q2 * coeff).coerceAtLeast(0.0)
            sum += sqrt(magSq) / frameSize
        }
        return sum / freqs.size
    }

    private fun decodeAudioToMonoFloat(context: Context, uri: Uri): Pair<FloatArray, Int> {
        val extractor = MediaExtractor()
        var codec: MediaCodec? = null
        try {
            extractor.setDataSource(context, uri, null)
            var audioTrackIndex = -1
            var trackFormat: MediaFormat? = null
            for (i in 0 until extractor.trackCount) {
                val fmt = extractor.getTrackFormat(i)
                val mime = fmt.getString(MediaFormat.KEY_MIME) ?: ""
                if (mime.startsWith("audio/")) {
                    audioTrackIndex = i
                    trackFormat = fmt
                    break
                }
            }
            require(audioTrackIndex >= 0 && trackFormat != null) { "No audio track found in selected file." }
            extractor.selectTrack(audioTrackIndex)

            val mime = trackFormat.getString(MediaFormat.KEY_MIME)!!
            var sampleRate = trackFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE)
            var channelCount = trackFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceAtLeast(1)

            codec = MediaCodec.createDecoderByType(mime)
            codec.configure(trackFormat, null, null, 0)
            codec.start()

            val maxSamples = sampleRate * 10 // analyze up to 10 seconds
            val collected = FloatArray(maxSamples)
            var collectedCount = 0

            val bufferInfo = MediaCodec.BufferInfo()
            var inputDone = false
            var outputDone = false

            while (!outputDone && collectedCount < maxSamples) {
                if (!inputDone) {
                    val inIdx = codec.dequeueInputBuffer(10_000)
                    if (inIdx >= 0) {
                        val inBuf = codec.getInputBuffer(inIdx)!!
                        val sampleSize = extractor.readSampleData(inBuf, 0)
                        if (sampleSize < 0) {
                            codec.queueInputBuffer(inIdx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            inputDone = true
                        } else {
                            codec.queueInputBuffer(inIdx, 0, sampleSize, extractor.sampleTime, 0)
                            extractor.advance()
                        }
                    }
                }

                val outIdx = codec.dequeueOutputBuffer(bufferInfo, 10_000)
                when {
                    outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        val outFmt = codec.outputFormat
                        if (outFmt.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                            sampleRate = outFmt.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                        }
                        if (outFmt.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                            channelCount = outFmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceAtLeast(1)
                        }
                    }

                    outIdx >= 0 -> {
                        val outBuf = codec.getOutputBuffer(outIdx)
                        if (outBuf != null && bufferInfo.size > 0) {
                            outBuf.order(ByteOrder.LITTLE_ENDIAN)
                            outBuf.position(bufferInfo.offset)
                            outBuf.limit(bufferInfo.offset + bufferInfo.size)

                            val pcmEncoding = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.N &&
                                codec.outputFormat.containsKey(MediaFormat.KEY_PCM_ENCODING)
                            ) {
                                codec.outputFormat.getInteger(MediaFormat.KEY_PCM_ENCODING)
                            } else {
                                AudioFormat.ENCODING_PCM_16BIT
                            }

                            if (pcmEncoding == AudioFormat.ENCODING_PCM_FLOAT) {
                                val floatBuf = outBuf.asFloatBuffer()
                                val totalFloats = floatBuf.remaining()
                                var i = 0
                                while (i + channelCount <= totalFloats && collectedCount < maxSamples) {
                                    var sum = 0f
                                    for (c in 0 until channelCount) {
                                        sum += floatBuf.get()
                                    }
                                    collected[collectedCount++] = (sum / channelCount).coerceIn(-1f, 1f)
                                    i += channelCount
                                }
                            } else {
                                val shortBuf = outBuf.asShortBuffer()
                                val totalShorts = shortBuf.remaining()
                                var i = 0
                                while (i + channelCount <= totalShorts && collectedCount < maxSamples) {
                                    var sum = 0f
                                    for (c in 0 until channelCount) {
                                        sum += shortBuf.get() / 32768f
                                    }
                                    collected[collectedCount++] = (sum / channelCount).coerceIn(-1f, 1f)
                                    i += channelCount
                                }
                            }
                        }
                        codec.releaseOutputBuffer(outIdx, false)
                        if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                            outputDone = true
                        }
                    }
                }
            }

            return collected.copyOf(collectedCount) to sampleRate
        } finally {
            runCatching { codec?.stop() }
            runCatching { codec?.release() }
            runCatching { extractor.release() }
        }
    }

    private fun resolveFileName(context: Context, uri: Uri): String {
        runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) {
                    val idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) return c.getString(idx)
                }
            }
        }
        return uri.lastPathSegment ?: "Female Sample"
    }
}

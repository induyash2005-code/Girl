package com.example.audio

import android.annotation.SuppressLint
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.AudioTrack
import android.media.MediaRecorder
import android.os.Build
import android.os.Process
import com.example.dsp.AudioVisualizerBuffer
import com.example.dsp.DspParameters
import com.example.dsp.FemaleVoiceDspProcessor
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Low-latency local loopback preview engine ("Live Earphone Test").
 * Captures live mic PCM via AudioRecord, runs the FemaleVoiceDspProcessor in real time,
 * feeds the AudioVisualizerBuffer for 60fps crimson & gold waveform/spectrum rendering,
 * and plays back through AudioTrack(USAGE_VOICE_COMMUNICATION).
 */
class LiveEarphoneTestEngine(
    val visualizerBuffer: AudioVisualizerBuffer = AudioVisualizerBuffer()
) {
    private val running = AtomicBoolean(false)
    private var workerThread: Thread? = null

    @Volatile
    private var liveParams: DspParameters = DspParameters()

    private val _isTesting = MutableStateFlow(false)
    val isTesting: StateFlow<Boolean> = _isTesting.asStateFlow()

    private val _activeSampleRate = MutableStateFlow(48000)
    val activeSampleRate: StateFlow<Int> = _activeSampleRate.asStateFlow()

    private val _errorMessage = MutableStateFlow<String?>(null)
    val errorMessage: StateFlow<String?> = _errorMessage.asStateFlow()

    fun updateParameters(params: DspParameters) {
        liveParams = params
    }

    @SuppressLint("MissingPermission")
    fun start(): Boolean {
        if (!running.compareAndSet(false, true)) return true
        _errorMessage.value = null

        val thread = Thread({
            Process.setThreadPriority(Process.THREAD_PRIORITY_URGENT_AUDIO)
            var record: AudioRecord? = null
            var track: AudioTrack? = null

            try {
                val sampleRate = chooseBestSampleRate()
                _activeSampleRate.value = sampleRate

                val minRecBytes = AudioRecord.getMinBufferSize(
                    sampleRate,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT
                ).coerceAtLeast(1024)

                val minTrackBytes = AudioTrack.getMinBufferSize(
                    sampleRate,
                    AudioFormat.CHANNEL_OUT_MONO,
                    AudioFormat.ENCODING_PCM_16BIT
                ).coerceAtLeast(1024)

                // ~10ms–20ms frame chunk for snappy low-latency monitoring
                val frameSamples = (sampleRate / 50).coerceIn(256, 1024)
                val recBufBytes = (minRecBytes * 2).coerceAtLeast(frameSamples * 4)
                val trackBufBytes = (minTrackBytes * 2).coerceAtLeast(frameSamples * 4)

                record = AudioRecord(
                    MediaRecorder.AudioSource.VOICE_COMMUNICATION,
                    sampleRate,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT,
                    recBufBytes
                )

                if (record.state != AudioRecord.STATE_INITIALIZED) {
                    record.release()
                    record = AudioRecord(
                        MediaRecorder.AudioSource.MIC,
                        sampleRate,
                        AudioFormat.CHANNEL_IN_MONO,
                        AudioFormat.ENCODING_PCM_16BIT,
                        recBufBytes
                    )
                }

                if (record.state != AudioRecord.STATE_INITIALIZED) {
                    _errorMessage.value = "Unable to initialize AudioRecord microphone."
                    running.set(false)
                    _isTesting.value = false
                    return@Thread
                }

                val attrs = AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build()

                val format = AudioFormat.Builder()
                    .setSampleRate(sampleRate)
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .build()

                val trackBuilder = AudioTrack.Builder()
                    .setAudioAttributes(attrs)
                    .setAudioFormat(format)
                    .setBufferSizeInBytes(trackBufBytes)
                    .setTransferMode(AudioTrack.MODE_STREAM)

                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    trackBuilder.setPerformanceMode(AudioTrack.PERFORMANCE_MODE_LOW_LATENCY)
                }

                track = trackBuilder.build()
                if (track.state != AudioTrack.STATE_INITIALIZED) {
                    _errorMessage.value = "Unable to initialize AudioTrack playback."
                    running.set(false)
                    _isTesting.value = false
                    return@Thread
                }

                val dsp = FemaleVoiceDspProcessor(sampleRate = sampleRate, channelCount = 1)
                val pcmChunk = ShortArray(frameSamples)

                record.startRecording()
                track.play()
                _isTesting.value = true

                while (running.get()) {
                    val readCount = record.read(pcmChunk, 0, pcmChunk.size)
                    if (readCount > 0) {
                        dsp.processShorts(
                            buffer = pcmChunk,
                            offset = 0,
                            count = readCount,
                            params = liveParams,
                            telemetrySink = visualizerBuffer
                        )
                        track.write(pcmChunk, 0, readCount)
                    }
                }
            } catch (t: Throwable) {
                _errorMessage.value = t.message ?: "Audio loopback failed"
            } finally {
                _isTesting.value = false
                running.set(false)
                visualizerBuffer.clear()
                runCatching { record?.stop() }
                runCatching { record?.release() }
                runCatching { track?.pause() }
                runCatching { track?.flush() }
                runCatching { track?.release() }
            }
        }, "AetherVox-EarphoneTest")

        workerThread = thread
        thread.start()
        return true
    }

    fun stop() {
        running.set(false)
        workerThread?.interrupt()
        workerThread = null
        _isTesting.value = false
        visualizerBuffer.clear()
    }

    private fun chooseBestSampleRate(): Int {
        val candidates = intArrayOf(48000, 44100, 16000)
        for (rate in candidates) {
            val minSize = AudioRecord.getMinBufferSize(
                rate,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT
            )
            if (minSize > 0) return rate
        }
        return 16000
    }
}

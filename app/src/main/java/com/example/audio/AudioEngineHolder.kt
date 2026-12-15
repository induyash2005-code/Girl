package com.example.audio

import com.example.dsp.AudioVisualizerBuffer

/**
 * Process-scoped holder for LiveEarphoneTestEngine and AudioVisualizerBuffer so
 * audio loopback and PCM visualization continue running seamlessly in the background
 * even when MainActivity is minimized or recreated.
 */
object AudioEngineHolder {
    val visualizerBuffer: AudioVisualizerBuffer = AudioVisualizerBuffer()
    val earphoneEngine: LiveEarphoneTestEngine = LiveEarphoneTestEngine(visualizerBuffer)
}

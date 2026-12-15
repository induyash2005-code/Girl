package com.example.dsp

/**
 * Immutable DSP configuration snapshot read lock-free by the audio processing thread.
 */
data class DspParameters(
    val enabled: Boolean = true,
    val pitchRatio: Float = 1.38f,
    val highPassCutoffHz: Float = 380f,
    val peakingGainDb: Float = 6.0f,
    val micGain: Float = 1.15f,
    val bypass: Boolean = false
) {
    fun normalized(): DspParameters = copy(
        pitchRatio = pitchRatio.coerceIn(1.00f, 1.65f),
        highPassCutoffHz = highPassCutoffHz.coerceIn(200f, 600f),
        peakingGainDb = peakingGainDb.coerceIn(0f, 10f),
        micGain = micGain.coerceIn(0.5f, 2.5f)
    )

    val isActiveProcessing: Boolean
        get() = enabled && !bypass
}

enum class VoicePreset(
    val id: String,
    val title: String,
    val subtitle: String,
    val pitchRatio: Float,
    val highPassHz: Float,
    val peakingDb: Float,
    val micGain: Float,
    val isBypass: Boolean = false
) {
    NATURAL_GIRL(
        id = "natural_girl",
        title = "Natural Girl",
        subtitle = "1.38x · 380Hz HPF",
        pitchRatio = 1.38f,
        highPassHz = 380f,
        peakingDb = 6.0f,
        micGain = 1.15f
    ),
    SOFT_SWEET(
        id = "soft_sweet",
        title = "Soft Sweet",
        subtitle = "1.30x · 320Hz HPF",
        pitchRatio = 1.30f,
        highPassHz = 320f,
        peakingDb = 4.8f,
        micGain = 1.10f
    ),
    HIGH_PITCH(
        id = "high_pitch",
        title = "High Pitch",
        subtitle = "1.52x · 450Hz HPF",
        pitchRatio = 1.52f,
        highPassHz = 450f,
        peakingDb = 6.8f,
        micGain = 1.20f
    ),
    BYPASS(
        id = "bypass",
        title = "Bypass / Original",
        subtitle = "1.00x · Raw Mic",
        pitchRatio = 1.00f,
        highPassHz = 200f,
        peakingDb = 0.0f,
        micGain = 1.00f,
        isBypass = true
    )
}

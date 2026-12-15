package com.example.dsp

/**
 * Immutable DSP configuration snapshot read lock-free by the audio processing thread.
 */
data class DspParameters(
    val enabled: Boolean = true,
    val pitchRatio: Float = 1.52f,
    val highPassCutoffHz: Float = 290f,
    val peakingGainDb: Float = 6.0f,
    val chestCutDb: Float = -3.5f,
    val airBoostDb: Float = 2.5f,
    val micGain: Float = 1.20f,
    val bypass: Boolean = false
) {
    fun normalized(): DspParameters = copy(
        pitchRatio = pitchRatio.coerceIn(1.00f, 2.00f),
        highPassCutoffHz = highPassCutoffHz.coerceIn(180f, 600f),
        peakingGainDb = peakingGainDb.coerceIn(0f, 10f),
        chestCutDb = chestCutDb.coerceIn(-8f, 0f),
        airBoostDb = airBoostDb.coerceIn(0f, 6f),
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
    val chestCutDb: Float,
    val airBoostDb: Float,
    val micGain: Float,
    val isBypass: Boolean = false
) {
    NATURAL_GIRL(
        id = "natural_girl",
        title = "Natural Girl",
        subtitle = "1.52x · Balanced Female",
        pitchRatio = 1.52f,
        highPassHz = 290f,
        peakingDb = 6.0f,
        chestCutDb = -3.5f,
        airBoostDb = 2.5f,
        micGain = 1.20f
    ),
    SOFT_SWEET(
        id = "soft_sweet",
        title = "Soft Sweet",
        subtitle = "1.44x · Gentle & Warm",
        pitchRatio = 1.44f,
        highPassHz = 250f,
        peakingDb = 4.8f,
        chestCutDb = -2.5f,
        airBoostDb = 3.2f,
        micGain = 1.15f
    ),
    YOUNG_CUTE(
        id = "young_cute",
        title = "Young Cute",
        subtitle = "1.68x · Bright Youthful",
        pitchRatio = 1.68f,
        highPassHz = 340f,
        peakingDb = 6.8f,
        chestCutDb = -4.5f,
        airBoostDb = 3.5f,
        micGain = 1.22f
    ),
    ANIME_HIGH(
        id = "anime_high",
        title = "Anime / High",
        subtitle = "1.82x · High Playful",
        pitchRatio = 1.82f,
        highPassHz = 380f,
        peakingDb = 7.5f,
        chestCutDb = -5.5f,
        airBoostDb = 4.0f,
        micGain = 1.25f
    ),
    WARM_ALTO(
        id = "warm_alto",
        title = "Warm Alto",
        subtitle = "1.36x · Smooth Mature",
        pitchRatio = 1.36f,
        highPassHz = 240f,
        peakingDb = 4.5f,
        chestCutDb = -3.0f,
        airBoostDb = 1.8f,
        micGain = 1.15f
    ),
    CRYSTAL_STREAMER(
        id = "crystal_streamer",
        title = "Crystal Streamer",
        subtitle = "1.58x · Clear VoIP Studio",
        pitchRatio = 1.58f,
        highPassHz = 310f,
        peakingDb = 7.0f,
        chestCutDb = -4.0f,
        airBoostDb = 3.8f,
        micGain = 1.25f
    ),
    BYPASS(
        id = "bypass",
        title = "Bypass / Original",
        subtitle = "1.00x · Raw Mic",
        pitchRatio = 1.00f,
        highPassHz = 180f,
        peakingDb = 0.0f,
        chestCutDb = 0.0f,
        airBoostDb = 0.0f,
        micGain = 1.00f,
        isBypass = true
    )
}

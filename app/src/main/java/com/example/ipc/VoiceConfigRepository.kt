package com.example.ipc

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import com.example.dsp.DspParameters
import com.example.dsp.VoicePreset
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

data class HookTelemetryState(
    val lastHookedPackage: String? = null,
    val sampleRateHz: Int = 0,
    val framesProcessed: Long = 0L,
    val lastSeenTimestampMs: Long = 0L
) {
    fun isLive(nowMs: Long = System.currentTimeMillis()): Boolean =
        lastHookedPackage != null && (nowMs - lastSeenTimestampMs) < 5_000L
}

data class VoiceEngineState(
    val params: DspParameters = DspParameters(),
    val selectedPreset: VoicePreset = VoicePreset.NATURAL_GIRL,
    val targetPackages: Set<String> = setOf(AetherVoxContract.DEFAULT_TARGET_PACKAGE),
    val telemetry: HookTelemetryState = HookTelemetryState()
)

/**
 * Single source of truth for DSP parameters, target package list, and cross-process hook status.
 */
class VoiceConfigRepository private constructor(context: Context) {

    private val appContext = context.applicationContext

    private val prefs: SharedPreferences = openReadablePrefs(appContext)

    private val _state = MutableStateFlow(loadInitialState())
    val state: StateFlow<VoiceEngineState> = _state.asStateFlow()

    @SuppressLint("WorldReadableFiles")
    private fun openReadablePrefs(ctx: Context): SharedPreferences {
        return try {
            @Suppress("DEPRECATION")
            ctx.getSharedPreferences(AetherVoxContract.PREFS_NAME, Context.MODE_WORLD_READABLE)
        } catch (_: SecurityException) {
            ctx.getSharedPreferences(AetherVoxContract.PREFS_NAME, Context.MODE_PRIVATE)
        }
    }

    private fun loadInitialState(): VoiceEngineState {
        val enabled = prefs.getBoolean(AetherVoxContract.COL_ENABLED, true)
        val pitch = prefs.getFloat(AetherVoxContract.COL_PITCH_RATIO, 1.38f)
        val hpf = prefs.getFloat(AetherVoxContract.COL_HIGH_PASS_HZ, 380f)
        val peak = prefs.getFloat(AetherVoxContract.COL_PEAKING_DB, 6.0f)
        val gain = prefs.getFloat(AetherVoxContract.COL_MIC_GAIN, 1.15f)
        val bypass = prefs.getBoolean(AetherVoxContract.COL_BYPASS, false)
        val presetId = prefs.getString(AetherVoxContract.COL_PRESET_ID, VoicePreset.NATURAL_GIRL.id)
        val pkgCsv = prefs.getString(AetherVoxContract.COL_TARGET_PACKAGES, AetherVoxContract.DEFAULT_TARGET_PACKAGE)

        val packages = pkgCsv
            ?.split(',')
            ?.map { it.trim() }
            ?.filter { it.isNotEmpty() }
            ?.toSet()
            ?.ifEmpty { setOf(AetherVoxContract.DEFAULT_TARGET_PACKAGE) }
            ?: setOf(AetherVoxContract.DEFAULT_TARGET_PACKAGE)

        val preset = VoicePreset.entries.firstOrNull { it.id == presetId } ?: VoicePreset.NATURAL_GIRL

        val telemetry = HookTelemetryState(
            lastHookedPackage = prefs.getString(AetherVoxContract.KEY_HOOK_ACTIVE_PKG, null),
            sampleRateHz = prefs.getInt(AetherVoxContract.KEY_HOOK_SAMPLE_RATE, 0),
            framesProcessed = prefs.getLong(AetherVoxContract.KEY_HOOK_FRAMES, 0L),
            lastSeenTimestampMs = prefs.getLong(AetherVoxContract.KEY_HOOK_LAST_SEEN_MS, 0L)
        )

        return VoiceEngineState(
            params = DspParameters(
                enabled = enabled,
                pitchRatio = pitch,
                highPassCutoffHz = hpf,
                peakingGainDb = peak,
                micGain = gain,
                bypass = bypass
            ).normalized(),
            selectedPreset = preset,
            targetPackages = packages,
            telemetry = telemetry
        )
    }

    fun setMasterEnabled(enabled: Boolean) {
        updateAndPersist { current ->
            current.copy(params = current.params.copy(enabled = enabled))
        }
    }

    fun applyPreset(preset: VoicePreset) {
        updateAndPersist { current ->
            current.copy(
                selectedPreset = preset,
                params = current.params.copy(
                    pitchRatio = preset.pitchRatio,
                    highPassCutoffHz = preset.highPassHz,
                    peakingGainDb = preset.peakingDb,
                    micGain = preset.micGain,
                    bypass = preset.isBypass
                ).normalized()
            )
        }
    }

    fun updatePitchRatio(pitch: Float) {
        updateAndPersist { current ->
            val next = current.params.copy(pitchRatio = pitch, bypass = false).normalized()
            current.copy(params = next, selectedPreset = matchPresetOrKeep(next, current.selectedPreset))
        }
    }

    fun updateHighPassCutoff(cutoffHz: Float) {
        // Tone Brightness maps 200Hz..600Hz HPF smoothly and scales 2.6kHz presence (+3.5dB..+7.5dB)
        val clamped = cutoffHz.coerceIn(200f, 600f)
        val mappedBrightnessDb = 3.5f + ((clamped - 200f) / 400f) * 4.0f
        updateAndPersist { current ->
            val next = current.params.copy(
                highPassCutoffHz = clamped,
                peakingGainDb = mappedBrightnessDb,
                bypass = false
            ).normalized()
            current.copy(params = next)
        }
    }

    fun updateMicGain(gain: Float) {
        updateAndPersist { current ->
            val next = current.params.copy(micGain = gain).normalized()
            current.copy(params = next)
        }
    }

    fun addTargetPackage(packageName: String) {
        val clean = packageName.trim()
        if (clean.isEmpty()) return
        updateAndPersist { current ->
            current.copy(targetPackages = current.targetPackages + clean)
        }
    }

    fun toggleTargetPackage(packageName: String) {
        val clean = packageName.trim()
        if (clean.isEmpty()) return
        updateAndPersist { current ->
            val updated = if (clean in current.targetPackages) {
                current.targetPackages - clean
            } else {
                current.targetPackages + clean
            }
            current.copy(targetPackages = updated)
        }
    }

    fun recordRemoteHookTelemetry(packageName: String, sampleRate: Int, frames: Long) {
        val now = System.currentTimeMillis()
        prefs.edit()
            .putString(AetherVoxContract.KEY_HOOK_ACTIVE_PKG, packageName)
            .putInt(AetherVoxContract.KEY_HOOK_SAMPLE_RATE, sampleRate)
            .putLong(AetherVoxContract.KEY_HOOK_FRAMES, frames)
            .putLong(AetherVoxContract.KEY_HOOK_LAST_SEEN_MS, now)
            .apply()

        _state.update {
            it.copy(
                telemetry = HookTelemetryState(
                    lastHookedPackage = packageName,
                    sampleRateHz = sampleRate,
                    framesProcessed = frames,
                    lastSeenTimestampMs = now
                )
            )
        }
    }

    fun refreshTelemetryFromPrefs() {
        _state.update {
            it.copy(
                telemetry = HookTelemetryState(
                    lastHookedPackage = prefs.getString(AetherVoxContract.KEY_HOOK_ACTIVE_PKG, null),
                    sampleRateHz = prefs.getInt(AetherVoxContract.KEY_HOOK_SAMPLE_RATE, 0),
                    framesProcessed = prefs.getLong(AetherVoxContract.KEY_HOOK_FRAMES, 0L),
                    lastSeenTimestampMs = prefs.getLong(AetherVoxContract.KEY_HOOK_LAST_SEEN_MS, 0L)
                )
            )
        }
    }

    private fun matchPresetOrKeep(params: DspParameters, fallback: VoicePreset): VoicePreset {
        return VoicePreset.entries.firstOrNull {
            !it.isBypass &&
                kotlin.math.abs(it.pitchRatio - params.pitchRatio) < 0.01f &&
                kotlin.math.abs(it.highPassHz - params.highPassCutoffHz) < 5f
        } ?: fallback
    }

    private fun updateAndPersist(transform: (VoiceEngineState) -> VoiceEngineState) {
        _state.update { old ->
            val updated = transform(old)
            persistState(updated)
            updated
        }
    }

    private fun persistState(state: VoiceEngineState) {
        val p = state.params
        prefs.edit()
            .putBoolean(AetherVoxContract.COL_ENABLED, p.enabled)
            .putFloat(AetherVoxContract.COL_PITCH_RATIO, p.pitchRatio)
            .putFloat(AetherVoxContract.COL_HIGH_PASS_HZ, p.highPassCutoffHz)
            .putFloat(AetherVoxContract.COL_PEAKING_DB, p.peakingGainDb)
            .putFloat(AetherVoxContract.COL_MIC_GAIN, p.micGain)
            .putBoolean(AetherVoxContract.COL_BYPASS, p.bypass)
            .putString(AetherVoxContract.COL_PRESET_ID, state.selectedPreset.id)
            .putString(AetherVoxContract.COL_TARGET_PACKAGES, state.targetPackages.joinToString(","))
            .apply()

        runCatching {
            appContext.contentResolver.notifyChange(AetherVoxContract.CONFIG_URI, null)
            val intent = Intent(AetherVoxContract.ACTION_CONFIG_UPDATED).apply {
                putExtra(AetherVoxContract.COL_ENABLED, p.enabled)
                putExtra(AetherVoxContract.COL_PITCH_RATIO, p.pitchRatio)
                putExtra(AetherVoxContract.COL_HIGH_PASS_HZ, p.highPassCutoffHz)
                putExtra(AetherVoxContract.COL_PEAKING_DB, p.peakingGainDb)
                putExtra(AetherVoxContract.COL_MIC_GAIN, p.micGain)
                putExtra(AetherVoxContract.COL_BYPASS, p.bypass)
                putExtra(AetherVoxContract.COL_TARGET_PACKAGES, state.targetPackages.joinToString(","))
            }
            appContext.sendBroadcast(intent)
        }
    }

    companion object {
        @Volatile
        private var instance: VoiceConfigRepository? = null

        fun getInstance(context: Context): VoiceConfigRepository {
            return instance ?: synchronized(this) {
                instance ?: VoiceConfigRepository(context).also { instance = it }
            }
        }
    }
}

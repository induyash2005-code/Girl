package com.example.ipc

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import com.example.dsp.ClonedVoiceProfile
import com.example.dsp.DspParameters
import com.example.dsp.VoicePreset
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlin.math.abs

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
    val selectedPreset: VoicePreset? = VoicePreset.NATURAL_GIRL,
    val activeCloneId: String? = null,
    val clonedProfiles: List<ClonedVoiceProfile> = emptyList(),
    val userBaseF0Hz: Float = 122f,
    val targetPackages: Set<String> = setOf(AetherVoxContract.DEFAULT_TARGET_PACKAGE),
    val telemetry: HookTelemetryState = HookTelemetryState()
)

/**
 * Single source of truth for DSP parameters, 6 female presets, cloned voice profiles,
 * target package list, and cross-process hook status.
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
        val pitch = prefs.getFloat(AetherVoxContract.COL_PITCH_RATIO, 1.52f)
        val hpf = prefs.getFloat(AetherVoxContract.COL_HIGH_PASS_HZ, 290f)
        val peak = prefs.getFloat(AetherVoxContract.COL_PEAKING_DB, 6.0f)
        val chestCut = prefs.getFloat(AetherVoxContract.COL_CHEST_CUT_DB, -3.5f)
        val airBoost = prefs.getFloat(AetherVoxContract.COL_AIR_BOOST_DB, 2.5f)
        val gain = prefs.getFloat(AetherVoxContract.COL_MIC_GAIN, 1.20f)
        val bypass = prefs.getBoolean(AetherVoxContract.COL_BYPASS, false)
        val presetId = prefs.getString(AetherVoxContract.COL_PRESET_ID, VoicePreset.NATURAL_GIRL.id)
        val activeCloneId = prefs.getString(AetherVoxContract.KEY_ACTIVE_CLONE_ID, null)
        val userBaseF0 = prefs.getFloat(AetherVoxContract.KEY_USER_BASE_F0_HZ, 122f).coerceIn(75f, 260f)
        val clones = deserializeClones(prefs.getString(AetherVoxContract.KEY_CLONED_PROFILES_DATA, null))
        val pkgCsv = prefs.getString(AetherVoxContract.COL_TARGET_PACKAGES, AetherVoxContract.DEFAULT_TARGET_PACKAGE)

        val packages = pkgCsv
            ?.split(',')
            ?.map { it.trim() }
            ?.filter { it.isNotEmpty() }
            ?.toSet()
            ?.ifEmpty { setOf(AetherVoxContract.DEFAULT_TARGET_PACKAGE) }
            ?: setOf(AetherVoxContract.DEFAULT_TARGET_PACKAGE)

        val preset = if (activeCloneId != null) null else VoicePreset.entries.firstOrNull { it.id == presetId }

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
                chestCutDb = chestCut,
                airBoostDb = airBoost,
                micGain = gain,
                bypass = bypass
            ).normalized(),
            selectedPreset = preset,
            activeCloneId = activeCloneId,
            clonedProfiles = clones,
            userBaseF0Hz = userBaseF0,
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
                activeCloneId = null,
                params = current.params.copy(
                    pitchRatio = preset.pitchRatio,
                    highPassCutoffHz = preset.highPassHz,
                    peakingGainDb = preset.peakingDb,
                    chestCutDb = preset.chestCutDb,
                    airBoostDb = preset.airBoostDb,
                    micGain = preset.micGain,
                    bypass = preset.isBypass
                ).normalized()
            )
        }
    }

    fun saveAndApplyClonedProfile(profile: ClonedVoiceProfile) {
        updateAndPersist { current ->
            val updatedList = listOf(profile) + current.clonedProfiles.filterNot { it.id == profile.id }
            current.copy(
                clonedProfiles = updatedList,
                activeCloneId = profile.id,
                selectedPreset = null,
                params = profile.toDspParameters(enabled = current.params.enabled)
            )
        }
    }

    fun applyClonedProfile(profile: ClonedVoiceProfile) {
        updateAndPersist { current ->
            current.copy(
                activeCloneId = profile.id,
                selectedPreset = null,
                params = profile.toDspParameters(enabled = current.params.enabled)
            )
        }
    }

    fun deleteClonedProfile(profileId: String) {
        updateAndPersist { current ->
            val remaining = current.clonedProfiles.filterNot { it.id == profileId }
            val wasActive = current.activeCloneId == profileId
            if (wasActive) {
                val fallback = VoicePreset.NATURAL_GIRL
                current.copy(
                    clonedProfiles = remaining,
                    activeCloneId = null,
                    selectedPreset = fallback,
                    params = current.params.copy(
                        pitchRatio = fallback.pitchRatio,
                        highPassCutoffHz = fallback.highPassHz,
                        peakingGainDb = fallback.peakingDb,
                        chestCutDb = fallback.chestCutDb,
                        airBoostDb = fallback.airBoostDb,
                        micGain = fallback.micGain,
                        bypass = false
                    ).normalized()
                )
            } else {
                current.copy(clonedProfiles = remaining)
            }
        }
    }

    fun setUserBaseF0(f0Hz: Float) {
        val clamped = f0Hz.coerceIn(75f, 260f)
        updateAndPersist { current ->
            // If a cloned voice is currently active, recalculate its matched pitch ratio against the new user baseline!
            val activeClone = current.clonedProfiles.firstOrNull { it.id == current.activeCloneId }
            val updatedClones = current.clonedProfiles.map { c ->
                c.copy(matchedPitchRatio = (c.targetF0Hz / clamped).coerceIn(1.12f, 2.00f))
            }
            val nextParams = if (activeClone != null) {
                val recalc = updatedClones.first { it.id == activeClone.id }
                recalc.toDspParameters(enabled = current.params.enabled)
            } else {
                current.params
            }
            current.copy(
                userBaseF0Hz = clamped,
                clonedProfiles = updatedClones,
                params = nextParams
            )
        }
    }

    fun updatePitchRatio(pitch: Float) {
        updateAndPersist { current ->
            val next = current.params.copy(pitchRatio = pitch, bypass = false).normalized()
            current.copy(
                params = next,
                activeCloneId = null,
                selectedPreset = matchPresetOrNull(next)
            )
        }
    }

    fun updateHighPassCutoff(cutoffHz: Float) {
        val clamped = cutoffHz.coerceIn(180f, 600f)
        val mappedBrightnessDb = 3.5f + ((clamped - 180f) / 420f) * 4.5f
        updateAndPersist { current ->
            val next = current.params.copy(
                highPassCutoffHz = clamped,
                peakingGainDb = mappedBrightnessDb,
                bypass = false
            ).normalized()
            current.copy(params = next, activeCloneId = null)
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

    private fun matchPresetOrNull(params: DspParameters): VoicePreset? {
        return VoicePreset.entries.firstOrNull {
            !it.isBypass &&
                abs(it.pitchRatio - params.pitchRatio) < 0.01f &&
                abs(it.highPassHz - params.highPassCutoffHz) < 5f
        }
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
            .putFloat(AetherVoxContract.COL_CHEST_CUT_DB, p.chestCutDb)
            .putFloat(AetherVoxContract.COL_AIR_BOOST_DB, p.airBoostDb)
            .putFloat(AetherVoxContract.COL_MIC_GAIN, p.micGain)
            .putBoolean(AetherVoxContract.COL_BYPASS, p.bypass)
            .putString(AetherVoxContract.COL_PRESET_ID, state.selectedPreset?.id)
            .putString(AetherVoxContract.KEY_ACTIVE_CLONE_ID, state.activeCloneId)
            .putFloat(AetherVoxContract.KEY_USER_BASE_F0_HZ, state.userBaseF0Hz)
            .putString(AetherVoxContract.KEY_CLONED_PROFILES_DATA, serializeClones(state.clonedProfiles))
            .putString(AetherVoxContract.COL_TARGET_PACKAGES, state.targetPackages.joinToString(","))
            .apply()

        runCatching {
            appContext.contentResolver.notifyChange(AetherVoxContract.CONFIG_URI, null)
            val intent = Intent(AetherVoxContract.ACTION_CONFIG_UPDATED).apply {
                putExtra(AetherVoxContract.COL_ENABLED, p.enabled)
                putExtra(AetherVoxContract.COL_PITCH_RATIO, p.pitchRatio)
                putExtra(AetherVoxContract.COL_HIGH_PASS_HZ, p.highPassCutoffHz)
                putExtra(AetherVoxContract.COL_PEAKING_DB, p.peakingGainDb)
                putExtra(AetherVoxContract.COL_CHEST_CUT_DB, p.chestCutDb)
                putExtra(AetherVoxContract.COL_AIR_BOOST_DB, p.airBoostDb)
                putExtra(AetherVoxContract.COL_MIC_GAIN, p.micGain)
                putExtra(AetherVoxContract.COL_BYPASS, p.bypass)
                putExtra(AetherVoxContract.COL_TARGET_PACKAGES, state.targetPackages.joinToString(","))
            }
            appContext.sendBroadcast(intent)
        }
    }

    private fun serializeClones(clones: List<ClonedVoiceProfile>): String {
        return clones.joinToString("\n") { c ->
            val safeName = c.name.replace("|", " ").replace("\n", " ")
            listOf(
                c.id,
                safeName,
                c.targetF0Hz,
                c.brightnessHz,
                c.matchedPitchRatio,
                c.highPassHz,
                c.peakingDb,
                c.chestCutDb,
                c.airBoostDb,
                c.micGain,
                c.createdAtMs
            ).joinToString("|")
        }
    }

    private fun deserializeClones(raw: String?): List<ClonedVoiceProfile> {
        if (raw.isNullOrBlank()) return emptyList()
        return raw.lines().mapNotNull { line ->
            val parts = line.split('|')
            if (parts.size < 11) return@mapNotNull null
            runCatching {
                ClonedVoiceProfile(
                    id = parts[0],
                    name = parts[1],
                    targetF0Hz = parts[2].toFloat(),
                    brightnessHz = parts[3].toFloat(),
                    matchedPitchRatio = parts[4].toFloat(),
                    highPassHz = parts[5].toFloat(),
                    peakingDb = parts[6].toFloat(),
                    chestCutDb = parts[7].toFloat(),
                    airBoostDb = parts[8].toFloat(),
                    micGain = parts[9].toFloat(),
                    createdAtMs = parts[10].toLong()
                )
            }.getOrNull()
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

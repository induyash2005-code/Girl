package com.example.ui

import android.app.Application
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.audio.LiveEarphoneTestEngine
import com.example.dsp.AudioVisualizerBuffer
import com.example.dsp.VoicePreset
import com.example.ipc.AetherVoxContract
import com.example.ipc.VoiceConfigRepository
import com.example.ipc.VoiceEngineState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

data class InstalledAppOption(
    val label: String,
    val packageName: String
)

data class AetherVoxUiState(
    val engine: VoiceEngineState = VoiceEngineState(),
    val isEarphoneTestActive: Boolean = false,
    val earphoneSampleRate: Int = 48000,
    val earphoneError: String? = null,
    val installedApps: List<InstalledAppOption> = emptyList(),
    val hookLiveNow: Boolean = false
)

class AetherVoxViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = VoiceConfigRepository.getInstance(application)
    val visualizerBuffer = AudioVisualizerBuffer()
    private val earphoneEngine = LiveEarphoneTestEngine(visualizerBuffer)

    private val installedAppsFlow = MutableStateFlow<List<InstalledAppOption>>(emptyList())

    val uiState: StateFlow<AetherVoxUiState> = combine(
        repository.state,
        earphoneEngine.isTesting,
        earphoneEngine.activeSampleRate,
        earphoneEngine.errorMessage,
        installedAppsFlow
    ) { engineState, testing, sr, err, apps ->
        earphoneEngine.updateParameters(engineState.params)
        AetherVoxUiState(
            engine = engineState,
            isEarphoneTestActive = testing,
            earphoneSampleRate = sr,
            earphoneError = err,
            installedApps = apps,
            hookLiveNow = engineState.telemetry.isLive()
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = AetherVoxUiState(engine = repository.state.value)
    )

    init {
        earphoneEngine.updateParameters(repository.state.value.params)
        loadInstalledTargetCandidates()
        startTelemetryRefreshLoop()
    }

    private fun startTelemetryRefreshLoop() {
        viewModelScope.launch {
            while (isActive) {
                repository.refreshTelemetryFromPrefs()
                delay(1500L)
            }
        }
    }

    private fun loadInstalledTargetCandidates() {
        viewModelScope.launch(Dispatchers.IO) {
            val pm = getApplication<Application>().packageManager
            val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
            val resolved = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.queryIntentActivities(intent, PackageManager.ResolveInfoFlags.of(0L))
            } else {
                @Suppress("DEPRECATION")
                pm.queryIntentActivities(intent, 0)
            }

            val options = resolved
                .asSequence()
                .mapNotNull { info ->
                    val pkg = info.activityInfo?.packageName ?: return@mapNotNull null
                    if (pkg == AetherVoxContract.MODULE_PACKAGE) return@mapNotNull null
                    val label = info.loadLabel(pm)?.toString()?.trim().orEmpty().ifEmpty { pkg }
                    InstalledAppOption(label = label, packageName = pkg)
                }
                .distinctBy { it.packageName }
                .sortedWith(
                    compareByDescending<InstalledAppOption> { it.packageName == AetherVoxContract.DEFAULT_TARGET_PACKAGE }
                        .thenBy { it.label.lowercase() }
                )
                .toList()

            installedAppsFlow.value = options
        }
    }

    fun setMasterEnabled(enabled: Boolean) {
        repository.setMasterEnabled(enabled)
    }

    fun selectPreset(preset: VoicePreset) {
        repository.applyPreset(preset)
    }

    fun setPitchRatio(pitch: Float) {
        repository.updatePitchRatio(pitch)
    }

    fun setToneBrightnessCutoff(cutoffHz: Float) {
        repository.updateHighPassCutoff(cutoffHz)
    }

    fun setMicGain(gain: Float) {
        repository.updateMicGain(gain)
    }

    fun addTargetPackage(packageName: String) {
        repository.addTargetPackage(packageName)
    }

    fun toggleTargetPackage(packageName: String) {
        repository.toggleTargetPackage(packageName)
    }

    fun toggleEarphoneTest(shouldRun: Boolean) {
        if (shouldRun) {
            earphoneEngine.updateParameters(repository.state.value.params)
            earphoneEngine.start()
        } else {
            earphoneEngine.stop()
        }
    }

    override fun onCleared() {
        earphoneEngine.stop()
        super.onCleared()
    }
}

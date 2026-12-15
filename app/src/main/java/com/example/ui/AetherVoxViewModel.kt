package com.example.ui

import android.annotation.SuppressLint
import android.app.Application
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.net.Uri
import android.os.Build
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.audio.AudioEngineHolder
import com.example.dsp.ClonedVoiceProfile
import com.example.dsp.VoicePreset
import com.example.dsp.VoiceSampleAnalyzer
import com.example.ipc.AetherVoxContract
import com.example.ipc.VoiceConfigRepository
import com.example.ipc.VoiceEngineState
import com.example.service.AetherVoxKeepAliveService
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
    val packageName: String,
    val icon: ImageBitmap? = null
)

data class CloneWorkflowStatus(
    val isAnalyzingSample: Boolean = false,
    val isCalibratingMic: Boolean = false,
    val message: String? = null,
    val isError: Boolean = false
)

data class AetherVoxUiState(
    val engine: VoiceEngineState = VoiceEngineState(),
    val isEarphoneTestActive: Boolean = false,
    val earphoneSampleRate: Int = 48000,
    val earphoneError: String? = null,
    val installedApps: List<InstalledAppOption> = emptyList(),
    val isLoadingApps: Boolean = true,
    val hookLiveNow: Boolean = false,
    val isBackgroundServiceRunning: Boolean = false,
    val cloneStatus: CloneWorkflowStatus = CloneWorkflowStatus()
)

class AetherVoxViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = VoiceConfigRepository.getInstance(application)
    val visualizerBuffer = AudioEngineHolder.visualizerBuffer
    private val earphoneEngine = AudioEngineHolder.earphoneEngine

    private val installedAppsFlow = MutableStateFlow<List<InstalledAppOption>>(emptyList())
    private val isLoadingAppsFlow = MutableStateFlow(true)
    private val cloneStatusFlow = MutableStateFlow(CloneWorkflowStatus())

    val uiState: StateFlow<AetherVoxUiState> = combine(
        repository.state,
        earphoneEngine.isTesting,
        earphoneEngine.activeSampleRate,
        earphoneEngine.errorMessage,
        installedAppsFlow,
        isLoadingAppsFlow,
        AetherVoxKeepAliveService.isRunning,
        cloneStatusFlow
    ) { values ->
        @Suppress("UNCHECKED_CAST")
        val engineState = values[0] as VoiceEngineState
        val testing = values[1] as Boolean
        val sr = values[2] as Int
        val err = values[3] as String?
        @Suppress("UNCHECKED_CAST")
        val apps = values[4] as List<InstalledAppOption>
        val loadingApps = values[5] as Boolean
        val bgRunning = values[6] as Boolean
        val cloneStatus = values[7] as CloneWorkflowStatus

        earphoneEngine.updateParameters(engineState.params)
        AetherVoxUiState(
            engine = engineState,
            isEarphoneTestActive = testing,
            earphoneSampleRate = sr,
            earphoneError = err,
            installedApps = apps,
            isLoadingApps = loadingApps,
            hookLiveNow = engineState.telemetry.isLive(),
            isBackgroundServiceRunning = bgRunning,
            cloneStatus = cloneStatus
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = AetherVoxUiState(engine = repository.state.value)
    )

    init {
        earphoneEngine.updateParameters(repository.state.value.params)
        if (repository.state.value.params.enabled) {
            AetherVoxKeepAliveService.start(application)
        }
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

    fun loadInstalledTargetCandidates() {
        isLoadingAppsFlow.value = true
        viewModelScope.launch(Dispatchers.IO) {
            val appCtx = getApplication<Application>()
            val pm = appCtx.packageManager
            val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
            val resolved = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.queryIntentActivities(intent, PackageManager.ResolveInfoFlags.of(0L))
            } else {
                @Suppress("DEPRECATION")
                pm.queryIntentActivities(intent, 0)
            }

            val selectedSet = repository.state.value.targetPackages
            val options = resolved
                .asSequence()
                .mapNotNull { info ->
                    val pkg = info.activityInfo?.packageName ?: return@mapNotNull null
                    if (pkg == AetherVoxContract.MODULE_PACKAGE || pkg == appCtx.packageName) {
                        return@mapNotNull null
                    }
                    val label = info.loadLabel(pm).toString().trim().ifEmpty { pkg }
                    val iconBitmap = runCatching { drawableToImageBitmap(info.loadIcon(pm)) }.getOrNull()
                    InstalledAppOption(label = label, packageName = pkg, icon = iconBitmap)
                }
                .distinctBy { it.packageName }
                .sortedWith(
                    compareByDescending<InstalledAppOption> { it.packageName in selectedSet }
                        .thenBy { it.label.lowercase() }
                )
                .toList()

            installedAppsFlow.value = options
            isLoadingAppsFlow.value = false
        }
    }

    private fun drawableToImageBitmap(drawable: Drawable): ImageBitmap {
        if (drawable is BitmapDrawable && drawable.bitmap != null) {
            return drawable.bitmap.asImageBitmap()
        }
        val width = drawable.intrinsicWidth.coerceIn(48, 96)
        val height = drawable.intrinsicHeight.coerceIn(48, 96)
        val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        drawable.setBounds(0, 0, canvas.width, canvas.height)
        drawable.draw(canvas)
        return bmp.asImageBitmap()
    }

    fun setMasterEnabled(enabled: Boolean) {
        repository.setMasterEnabled(enabled)
        if (enabled) {
            AetherVoxKeepAliveService.start(getApplication())
        } else if (!earphoneEngine.isTesting.value) {
            AetherVoxKeepAliveService.stop(getApplication())
        }
    }

    fun setBackgroundServiceEnabled(enabled: Boolean) {
        if (enabled) {
            AetherVoxKeepAliveService.start(getApplication())
        } else {
            AetherVoxKeepAliveService.stop(getApplication())
        }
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

    fun toggleTargetPackage(packageName: String) {
        repository.toggleTargetPackage(packageName)
    }

    fun toggleEarphoneTest(shouldRun: Boolean) {
        if (shouldRun) {
            AetherVoxKeepAliveService.start(getApplication())
            earphoneEngine.updateParameters(repository.state.value.params)
            earphoneEngine.start()
            AetherVoxKeepAliveService.refreshType(getApplication())
        } else {
            earphoneEngine.stop()
            AetherVoxKeepAliveService.refreshType(getApplication())
        }
    }

    fun importAndCloneSample(uri: Uri, customName: String? = null) {
        if (cloneStatusFlow.value.isAnalyzingSample) return
        cloneStatusFlow.value = CloneWorkflowStatus(
            isAnalyzingSample = true,
            message = "Decoding sample & extracting vocal pitch/formants..."
        )

        viewModelScope.launch(Dispatchers.IO) {
            val userBaseF0 = repository.state.value.userBaseF0Hz
            val result = VoiceSampleAnalyzer.analyzeAudioUri(
                context = getApplication(),
                uri = uri,
                userBaseF0Hz = userBaseF0,
                customName = customName
            )
            result.fold(
                onSuccess = { profile ->
                    repository.saveAndApplyClonedProfile(profile)
                    cloneStatusFlow.value = CloneWorkflowStatus(
                        message = "Cloned '${profile.name}' · Target ${profile.targetF0Hz.toInt()}Hz -> ${String.format("%.2fx", profile.matchedPitchRatio)}"
                    )
                },
                onFailure = { err ->
                    cloneStatusFlow.value = CloneWorkflowStatus(
                        message = err.message ?: "Failed to analyze voice sample.",
                        isError = true
                    )
                }
            )
        }
    }

    fun applyClonedProfile(profile: ClonedVoiceProfile) {
        repository.applyClonedProfile(profile)
        cloneStatusFlow.value = CloneWorkflowStatus(
            message = "Active Clone: '${profile.name}' (${String.format("%.2fx", profile.matchedPitchRatio)})"
        )
    }

    fun deleteClonedProfile(profileId: String) {
        repository.deleteClonedProfile(profileId)
    }

    @SuppressLint("MissingPermission")
    fun calibrateUserBaseVoice() {
        if (cloneStatusFlow.value.isCalibratingMic) return
        earphoneEngine.stop()

        cloneStatusFlow.value = CloneWorkflowStatus(
            isCalibratingMic = true,
            message = "Speak normally for 2.5 seconds to measure your base voice pitch..."
        )

        viewModelScope.launch(Dispatchers.IO) {
            var recorder: AudioRecord? = null
            try {
                val sampleRate = 48000
                val durationSamples = (sampleRate * 2.5f).toInt()
                val minBuf = AudioRecord.getMinBufferSize(
                    sampleRate,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT
                ).coerceAtLeast(2048)

                recorder = AudioRecord(
                    MediaRecorder.AudioSource.MIC,
                    sampleRate,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT,
                    minBuf * 2
                )
                if (recorder.state != AudioRecord.STATE_INITIALIZED) {
                    cloneStatusFlow.value = CloneWorkflowStatus(
                        message = "Microphone unavailable for calibration.",
                        isError = true
                    )
                    return@launch
                }

                val captured = FloatArray(durationSamples)
                val chunk = ShortArray(1024)
                var written = 0
                recorder.startRecording()

                while (written < durationSamples && isActive) {
                    val r = recorder.read(chunk, 0, chunk.size)
                    if (r > 0) {
                        val copyLen = minOf(r, durationSamples - written)
                        for (i in 0 until copyLen) {
                            captured[written + i] = chunk[i] / 32768f
                        }
                        written += copyLen
                    }
                }

                val analysis = VoiceSampleAnalyzer.analyzePcmSamples(captured.copyOf(written), sampleRate)
                if (analysis.voicedFramesCount < 3) {
                    cloneStatusFlow.value = CloneWorkflowStatus(
                        message = "No clear speech detected. Speak louder and try calibrating again.",
                        isError = true
                    )
                } else {
                    val measuredF0 = analysis.medianF0Hz.coerceIn(75f, 240f)
                    repository.setUserBaseF0(measuredF0)
                    cloneStatusFlow.value = CloneWorkflowStatus(
                        message = "Your base voice calibrated at ${measuredF0.toInt()} Hz. Cloned profiles auto-matched!"
                    )
                }
            } catch (t: Throwable) {
                cloneStatusFlow.value = CloneWorkflowStatus(
                    message = t.message ?: "Calibration failed.",
                    isError = true
                )
            } finally {
                runCatching { recorder?.stop() }
                runCatching { recorder?.release() }
            }
        }
    }
}

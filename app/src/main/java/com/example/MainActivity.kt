package com.example

import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.ui.AetherVoxViewModel
import com.example.ui.components.DspControlsCard
import com.example.ui.components.LiveEarphoneTestCard
import com.example.ui.components.MasterHookCard
import com.example.ui.components.RealTimeAudioVisualizer
import com.example.ui.components.TargetAppsAndGuideCard
import com.example.ui.components.VoicePresetsSection
import com.example.ui.theme.AetherVoxTheme
import com.example.ui.theme.OledBlack

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.Black.toArgb()),
            navigationBarStyle = SystemBarStyle.dark(Color.Black.toArgb())
        )
        setContent {
            AetherVoxTheme {
                AetherVoxScreen()
            }
        }
    }
}

@Composable
fun AetherVoxScreen(
    viewModel: AetherVoxViewModel = viewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current

    var hasMicPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.RECORD_AUDIO
            ) == PackageManager.PERMISSION_GRANTED
        )
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasMicPermission = granted
        if (granted) {
            viewModel.toggleEarphoneTest(true)
        }
    }

    Scaffold(
        modifier = Modifier
            .fillMaxSize()
            .background(OledBlack),
        containerColor = OledBlack,
        contentWindowInsets = WindowInsets.safeDrawing
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(OledBlack)
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 640.dp),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                item(key = "master_hook") {
                    MasterHookCard(
                        enabled = uiState.engine.params.enabled,
                        bypass = uiState.engine.params.bypass,
                        telemetry = uiState.engine.telemetry,
                        hookLiveNow = uiState.hookLiveNow,
                        onToggleEnabled = viewModel::setMasterEnabled
                    )
                }

                item(key = "visualizer") {
                    RealTimeAudioVisualizer(
                        visualizerBuffer = viewModel.visualizerBuffer,
                        isLiveAudio = uiState.isEarphoneTestActive,
                        sampleRateHz = uiState.earphoneSampleRate,
                        pitchRatio = uiState.engine.params.pitchRatio
                    )
                }

                item(key = "presets") {
                    VoicePresetsSection(
                        selectedPreset = uiState.engine.selectedPreset,
                        bypassActive = uiState.engine.params.bypass,
                        onSelectPreset = viewModel::selectPreset
                    )
                }

                item(key = "dsp_sliders") {
                    DspControlsCard(
                        params = uiState.engine.params,
                        onPitchChange = viewModel::setPitchRatio,
                        onToneCutoffChange = viewModel::setToneBrightnessCutoff,
                        onMicGainChange = viewModel::setMicGain
                    )
                }

                item(key = "earphone_test") {
                    LiveEarphoneTestCard(
                        isTesting = uiState.isEarphoneTestActive,
                        hasMicPermission = hasMicPermission,
                        errorMessage = uiState.earphoneError,
                        onRequestPermissionAndStart = {
                            if (hasMicPermission) {
                                viewModel.toggleEarphoneTest(true)
                            } else {
                                permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                            }
                        },
                        onStopTest = { viewModel.toggleEarphoneTest(false) }
                    )
                }

                item(key = "target_apps_guide") {
                    TargetAppsAndGuideCard(
                        targetPackages = uiState.engine.targetPackages,
                        installedApps = uiState.installedApps,
                        onTogglePackage = viewModel::toggleTargetPackage,
                        onAddCustomPackage = viewModel::addTargetPackage
                    )
                }
            }
        }
    }
}

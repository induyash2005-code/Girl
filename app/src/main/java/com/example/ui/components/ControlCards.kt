package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.BatterySaver
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.dsp.DspParameters
import com.example.dsp.VoicePreset
import com.example.ipc.HookTelemetryState
import com.example.ui.InstalledAppOption
import com.example.ui.theme.ActiveEmerald
import com.example.ui.theme.BorderSubtle
import com.example.ui.theme.CrimsonDeep
import com.example.ui.theme.CrimsonRed
import com.example.ui.theme.GoldAccent
import com.example.ui.theme.OledBlack
import com.example.ui.theme.SurfaceCard
import com.example.ui.theme.SurfaceElevated
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import java.util.Locale

@Composable
fun MasterHookCard(
    enabled: Boolean,
    bypass: Boolean,
    telemetry: HookTelemetryState,
    hookLiveNow: Boolean,
    isBackgroundServiceRunning: Boolean,
    onToggleEnabled: (Boolean) -> Unit,
    onToggleBackgroundService: (Boolean) -> Unit,
    onOpenBatterySettings: () -> Unit
) {
    val badgeColor by animateColorAsState(
        targetValue = when {
            !enabled -> TextMuted
            hookLiveNow -> ActiveEmerald
            isBackgroundServiceRunning -> GoldAccent
            else -> CrimsonRed
        },
        label = "hook_badge_color"
    )

    val badgeLabel = when {
        !enabled -> "HOOK PAUSED"
        hookLiveNow -> "ACTIVE HOOK · ${telemetry.lastHookedPackage} (${telemetry.sampleRateHz / 1000}kHz)"
        bypass -> "HOOK ARMED · BYPASS"
        isBackgroundServiceRunning -> "BACKGROUND HOOK ACTIVE · READY"
        else -> "HOOK ARMED · TAP BACKGROUND KEEP-ALIVE"
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("master_hook_card"),
        shape = RoundedCornerShape(22.dp),
        color = SurfaceCard,
        border = BorderStroke(
            width = 1.dp,
            brush = Brush.horizontalGradient(
                colors = if (enabled) {
                    listOf(CrimsonRed.copy(alpha = 0.85f), GoldAccent.copy(alpha = 0.6f))
                } else {
                    listOf(BorderSubtle, BorderSubtle)
                }
            )
        )
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.aether_vox_icon_1797328962803),
                        contentDescription = "Aether Vox emblem",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(48.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .border(1.dp, GoldAccent.copy(alpha = 0.45f), RoundedCornerShape(14.dp))
                    )
                    Column {
                        Text(
                            text = "AETHER VOX",
                            style = MaterialTheme.typography.headlineLarge,
                            color = TextPrimary
                        )
                        Text(
                            text = "Live Female Voice Hook",
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextSecondary
                        )
                    }
                }

                Switch(
                    checked = enabled,
                    onCheckedChange = onToggleEnabled,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("master_hook_switch"),
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = GoldAccent,
                        checkedTrackColor = CrimsonRed,
                        checkedBorderColor = GoldAccent.copy(alpha = 0.6f),
                        uncheckedThumbColor = TextSecondary,
                        uncheckedTrackColor = SurfaceElevated,
                        uncheckedBorderColor = BorderSubtle
                    )
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Active Hook Status Badge
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(OledBlack)
                    .border(1.dp, badgeColor.copy(alpha = 0.4f), RoundedCornerShape(12.dp))
                    .padding(horizontal = 12.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(badgeColor)
                    )
                    Text(
                        text = badgeLabel,
                        style = MaterialTheme.typography.labelMedium,
                        color = badgeColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                if (telemetry.framesProcessed > 0L) {
                    Text(
                        text = "${telemetry.framesProcessed / 1000}k smp",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextMuted
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Background Keep-Alive Bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(SurfaceElevated)
                    .border(1.dp, BorderSubtle, RoundedCornerShape(12.dp))
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Keep Working in Background",
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary
                    )
                    Text(
                        text = if (isBackgroundServiceRunning) {
                            "Foreground service running · quick controls in notification"
                        } else {
                            "Enable to keep hook & earphone test alive across apps"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isBackgroundServiceRunning) ActiveEmerald else TextMuted
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    IconButton(
                        onClick = onOpenBatterySettings,
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) {
                        Icon(
                            imageVector = Icons.Filled.BatterySaver,
                            contentDescription = "Allow unrestricted background battery",
                            tint = GoldAccent
                        )
                    }
                    Switch(
                        checked = isBackgroundServiceRunning,
                        onCheckedChange = onToggleBackgroundService,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("background_service_switch"),
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = GoldAccent,
                            checkedTrackColor = ActiveEmerald.copy(alpha = 0.6f),
                            uncheckedThumbColor = TextSecondary,
                            uncheckedTrackColor = OledBlack
                        )
                    )
                }
            }
        }
    }
}

@Composable
fun VoicePresetsSection(
    selectedPreset: VoicePreset?,
    bypassActive: Boolean,
    onSelectPreset: (VoicePreset) -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(bottom = 10.dp)
        ) {
            Icon(
                imageVector = Icons.Filled.GraphicEq,
                contentDescription = null,
                tint = GoldAccent,
                modifier = Modifier.size(18.dp)
            )
            Text(
                text = "FEMALE VOICE PRESETS (6 PROFILES)",
                style = MaterialTheme.typography.labelMedium,
                color = GoldAccent
            )
        }

        val femalePresets = VoicePreset.entries.filter { !it.isBypass }
        val bypassPreset = VoicePreset.BYPASS

        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            femalePresets.chunked(2).forEach { pair ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    pair.forEach { preset ->
                        PresetTile(
                            preset = preset,
                            selected = selectedPreset == preset && !bypassActive,
                            onClick = { onSelectPreset(preset) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            PresetTile(
                preset = bypassPreset,
                selected = bypassActive || selectedPreset == bypassPreset,
                onClick = { onSelectPreset(bypassPreset) },
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@Composable
private fun PresetTile(
    preset: VoicePreset,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .minimumInteractiveComponentSize()
            .testTag("preset_${preset.id}"),
        shape = RoundedCornerShape(16.dp),
        color = if (selected) Color(0xFF1E0B0E) else SurfaceCard,
        border = BorderStroke(
            width = if (selected) 1.5.dp else 1.dp,
            color = if (selected) CrimsonRed else BorderSubtle
        )
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = preset.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = if (selected) GoldAccent else TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (selected) {
                    Icon(
                        imageVector = Icons.Filled.Check,
                        contentDescription = "Selected preset",
                        tint = CrimsonRed,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
            Text(
                text = preset.subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = if (selected) TextPrimary.copy(alpha = 0.85f) else TextMuted,
                maxLines = 1
            )
        }
    }
}

@Composable
fun DspControlsCard(
    params: DspParameters,
    onPitchChange: (Float) -> Unit,
    onToneCutoffChange: (Float) -> Unit,
    onMicGainChange: (Float) -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("dsp_controls_card"),
        shape = RoundedCornerShape(22.dp),
        color = SurfaceCard,
        border = BorderStroke(1.dp, BorderSubtle)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Tune,
                        contentDescription = null,
                        tint = CrimsonRed,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "VOCAL FORMANT & DSP",
                        style = MaterialTheme.typography.labelMedium,
                        color = GoldAccent
                    )
                }
                Text(
                    text = String.format(Locale.US, "+%.1f dB @ 2.8kHz", params.peakingGainDb),
                    style = MaterialTheme.typography.labelSmall,
                    color = TextSecondary
                )
            }

            DspSliderRow(
                label = "Pitch Shift (Upward)",
                valueText = String.format(Locale.US, "%.2fx", params.pitchRatio),
                value = params.pitchRatio,
                range = 1.00f..2.00f,
                accentColor = CrimsonRed,
                testTag = "slider_pitch_shift",
                onValueChange = onPitchChange
            )

            DspSliderRow(
                label = "Tone Brightness (HPF)",
                valueText = "${params.highPassCutoffHz.toInt()} Hz",
                value = params.highPassCutoffHz,
                range = 180f..600f,
                accentColor = GoldAccent,
                testTag = "slider_tone_brightness",
                onValueChange = onToneCutoffChange
            )

            DspSliderRow(
                label = "Mic Gain",
                valueText = String.format(Locale.US, "%.2fx", params.micGain),
                value = params.micGain,
                range = 0.50f..2.50f,
                accentColor = CrimsonRed,
                testTag = "slider_mic_gain",
                onValueChange = onMicGainChange
            )
        }
    }
}

@Composable
private fun DspSliderRow(
    label: String,
    valueText: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    accentColor: Color,
    testTag: String,
    onValueChange: (Float) -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyLarge,
                color = TextPrimary
            )
            Text(
                text = valueText,
                style = MaterialTheme.typography.labelMedium,
                color = GoldAccent,
                fontWeight = FontWeight.Bold
            )
        }
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = onValueChange,
            valueRange = range,
            modifier = Modifier
                .fillMaxWidth()
                .testTag(testTag),
            colors = SliderDefaults.colors(
                thumbColor = GoldAccent,
                activeTrackColor = accentColor,
                inactiveTrackColor = SurfaceElevated
            )
        )
    }
}

@Composable
fun LiveEarphoneTestCard(
    isTesting: Boolean,
    hasMicPermission: Boolean,
    errorMessage: String?,
    onRequestPermissionAndStart: () -> Unit,
    onStopTest: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("earphone_test_card"),
        shape = RoundedCornerShape(22.dp),
        color = SurfaceCard,
        border = BorderStroke(
            width = 1.dp,
            color = if (isTesting) GoldAccent.copy(alpha = 0.8f) else BorderSubtle
        )
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (isTesting) CrimsonRed.copy(alpha = 0.22f) else SurfaceElevated),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (isTesting) Icons.Filled.Mic else Icons.Filled.Headphones,
                        contentDescription = null,
                        tint = if (isTesting) GoldAccent else CrimsonRed
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Live Earphone Test",
                        style = MaterialTheme.typography.titleLarge,
                        color = TextPrimary
                    )
                    Text(
                        text = "Preview modulated female voice via AudioRecord -> AudioTrack (keeps running in background)",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary
                    )
                }
            }

            if (!hasMicPermission && !isTesting) {
                Text(
                    text = "Microphone permission is required for local earphone loopback and live waveform capture.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = GoldAccent
                )
            }

            if (!errorMessage.isNullOrBlank()) {
                Text(
                    text = errorMessage,
                    style = MaterialTheme.typography.bodyMedium,
                    color = CrimsonRed
                )
            }

            Button(
                onClick = {
                    if (isTesting) onStopTest() else onRequestPermissionAndStart()
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("earphone_test_button"),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (isTesting) CrimsonDeep else CrimsonRed,
                    contentColor = TextPrimary
                ),
                border = BorderStroke(
                    width = 1.dp,
                    color = if (isTesting) GoldAccent else CrimsonRed
                )
            ) {
                Icon(
                    imageVector = if (isTesting) Icons.Filled.Mic else Icons.Filled.Headphones,
                    contentDescription = null,
                    tint = GoldAccent,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (isTesting) {
                        "STOP LIVE EARPHONE TEST"
                    } else if (hasMicPermission) {
                        "START LIVE EARPHONE TEST"
                    } else {
                        "GRANT MIC & START TEST"
                    },
                    style = MaterialTheme.typography.labelMedium,
                    color = TextPrimary,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

@Composable
fun TargetAppsAndGuideCard(
    targetPackages: Set<String>,
    installedApps: List<InstalledAppOption>,
    isLoadingApps: Boolean,
    onTogglePackage: (String) -> Unit,
    onRefreshApps: () -> Unit
) {
    var searchQuery by remember { mutableStateOf("") }
    var showHookedOnly by remember { mutableStateOf(false) }

    val filteredApps = remember(installedApps, searchQuery, showHookedOnly, targetPackages) {
        val q = searchQuery.trim().lowercase()
        installedApps.filter { app ->
            val matchesQuery = q.isEmpty() ||
                app.label.lowercase().contains(q) ||
                app.packageName.lowercase().contains(q)
            val matchesFilter = !showHookedOnly || app.packageName in targetPackages
            matchesQuery && matchesFilter
        }
    }

    val hookedInstalledCount = remember(installedApps, targetPackages) {
        installedApps.count { it.packageName in targetPackages }
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("target_apps_guide_card"),
        shape = RoundedCornerShape(22.dp),
        color = SurfaceCard,
        border = BorderStroke(1.dp, BorderSubtle)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Layers,
                        contentDescription = null,
                        tint = GoldAccent,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "INSTALLED APPS (${installedApps.size})",
                        style = MaterialTheme.typography.labelMedium,
                        color = GoldAccent
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    OutlinedButton(
                        onClick = { showHookedOnly = !showHookedOnly },
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(
                            1.dp,
                            if (showHookedOnly) GoldAccent else BorderSubtle
                        )
                    ) {
                        Text(
                            text = if (showHookedOnly) "HOOKED ($hookedInstalledCount)" else "ALL",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (showHookedOnly) GoldAccent else TextSecondary
                        )
                    }
                    IconButton(
                        onClick = onRefreshApps,
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Refresh,
                            contentDescription = "Refresh installed apps",
                            tint = CrimsonRed
                        )
                    }
                }
            }

            // Search installed apps on device
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = {
                    Text(
                        text = "Search installed mobile apps...",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextMuted
                    )
                },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Filled.Search,
                        contentDescription = null,
                        tint = GoldAccent
                    )
                },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("installed_apps_search"),
                shape = RoundedCornerShape(14.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = CrimsonRed,
                    unfocusedBorderColor = BorderSubtle,
                    focusedContainerColor = OledBlack,
                    unfocusedContainerColor = OledBlack,
                    focusedTextColor = TextPrimary,
                    unfocusedTextColor = TextPrimary
                )
            )

            // Real Installed Mobile Apps List
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 120.dp, max = 280.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(OledBlack)
                    .border(1.dp, BorderSubtle, RoundedCornerShape(16.dp))
            ) {
                when {
                    isLoadingApps -> {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(24.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            CircularProgressIndicator(
                                color = CrimsonRed,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = "Scanning installed apps...",
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextSecondary
                            )
                        }
                    }

                    filteredApps.isEmpty() -> {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Apps,
                                contentDescription = null,
                                tint = TextMuted,
                                modifier = Modifier.size(28.dp)
                            )
                            Text(
                                text = if (showHookedOnly) {
                                    "No installed apps selected yet. Tap ALL to select apps."
                                } else {
                                    "No matching installed apps found."
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextMuted
                            )
                        }
                    }

                    else -> {
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 280.dp)
                                .padding(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            items(filteredApps, key = { it.packageName }) { app ->
                                val selected = app.packageName in targetPackages
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(if (selected) Color(0xFF210B0E) else SurfaceCard)
                                        .border(
                                            width = 1.dp,
                                            color = if (selected) CrimsonRed else BorderSubtle.copy(alpha = 0.6f),
                                            shape = RoundedCornerShape(12.dp)
                                        )
                                        .clickable { onTogglePackage(app.packageName) }
                                        .minimumInteractiveComponentSize()
                                        .padding(horizontal = 10.dp, vertical = 8.dp)
                                        .testTag("installed_app_${app.packageName}"),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    if (app.icon != null) {
                                        Image(
                                            bitmap = app.icon,
                                            contentDescription = "${app.label} icon",
                                            modifier = Modifier
                                                .size(34.dp)
                                                .clip(RoundedCornerShape(8.dp))
                                        )
                                    } else {
                                        Box(
                                            modifier = Modifier
                                                .size(34.dp)
                                                .clip(RoundedCornerShape(8.dp))
                                                .background(SurfaceElevated),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                imageVector = Icons.Filled.Shield,
                                                contentDescription = null,
                                                tint = GoldAccent,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }

                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = app.label,
                                            style = MaterialTheme.typography.titleMedium,
                                            color = if (selected) GoldAccent else TextPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = app.packageName,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = TextMuted,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }

                                    Checkbox(
                                        checked = selected,
                                        onCheckedChange = { onTogglePackage(app.packageName) },
                                        colors = CheckboxDefaults.colors(
                                            checkedColor = CrimsonRed,
                                            checkmarkColor = GoldAccent,
                                            uncheckedColor = TextMuted
                                        )
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // LSPatch Non-Root Setup Guide
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(OledBlack)
                    .border(1.dp, BorderSubtle, RoundedCornerShape(16.dp))
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Info,
                        contentDescription = null,
                        tint = CrimsonRed,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "NON-ROOT LSPATCH SETUP GUIDE",
                        style = MaterialTheme.typography.labelMedium,
                        color = CrimsonRed
                    )
                }

                GuideStep("1", "Install LSPatch Manager on your non-rooted phone or tablet.")
                GuideStep("2", "In LSPatch -> Manage -> '+' -> Select an installed app from your phone.")
                GuideStep("3", "Choose Local or Integrated Patch Mode and embed Aether Vox as the active Xposed module.")
                GuideStep("4", "Select that installed app above, keep 'Keep Working in Background' ON, and enjoy live voice modulation in calls.")
            }
        }
    }
}

@Composable
private fun GuideStep(number: String, text: String) {
    Row(
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Box(
            modifier = Modifier
                .size(20.dp)
                .clip(CircleShape)
                .background(CrimsonRed.copy(alpha = 0.22f))
                .border(1.dp, CrimsonRed.copy(alpha = 0.65f), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = number,
                style = MaterialTheme.typography.labelSmall,
                color = GoldAccent,
                fontWeight = FontWeight.Bold
            )
        }
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            color = TextSecondary,
            modifier = Modifier.weight(1f)
        )
    }
}

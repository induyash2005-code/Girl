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
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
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
import androidx.compose.material3.TextButton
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
    onToggleEnabled: (Boolean) -> Unit
) {
    val badgeColor by animateColorAsState(
        targetValue = when {
            !enabled -> TextMuted
            hookLiveNow -> ActiveEmerald
            else -> GoldAccent
        },
        label = "hook_badge_color"
    )

    val badgeLabel = when {
        !enabled -> "HOOK PAUSED"
        hookLiveNow -> "ACTIVE HOOK · ${telemetry.lastHookedPackage} (${telemetry.sampleRateHz / 1000}kHz)"
        bypass -> "HOOK ARMED · BYPASS"
        else -> "HOOK ARMED · LSPATCH READY"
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
        }
    }
}

@Composable
fun VoicePresetsSection(
    selectedPreset: VoicePreset,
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
                text = "VOICE PRESETS",
                style = MaterialTheme.typography.labelMedium,
                color = GoldAccent
            )
        }

        val presets = VoicePreset.entries
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                PresetTile(
                    preset = presets[0],
                    selected = selectedPreset == presets[0] && !bypassActive,
                    onClick = { onSelectPreset(presets[0]) },
                    modifier = Modifier.weight(1f)
                )
                PresetTile(
                    preset = presets[1],
                    selected = selectedPreset == presets[1] && !bypassActive,
                    onClick = { onSelectPreset(presets[1]) },
                    modifier = Modifier.weight(1f)
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                PresetTile(
                    preset = presets[2],
                    selected = selectedPreset == presets[2] && !bypassActive,
                    onClick = { onSelectPreset(presets[2]) },
                    modifier = Modifier.weight(1f)
                )
                PresetTile(
                    preset = presets[3],
                    selected = bypassActive || selectedPreset == presets[3],
                    onClick = { onSelectPreset(presets[3]) },
                    modifier = Modifier.weight(1f)
                )
            }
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
                    text = String.format(Locale.US, "+%.1f dB @ 2.6kHz", params.peakingGainDb),
                    style = MaterialTheme.typography.labelSmall,
                    color = TextSecondary
                )
            }

            DspSliderRow(
                label = "Pitch Shift",
                valueText = String.format(Locale.US, "%.2fx", params.pitchRatio),
                value = params.pitchRatio,
                range = 1.00f..1.65f,
                accentColor = CrimsonRed,
                testTag = "slider_pitch_shift",
                onValueChange = onPitchChange
            )

            DspSliderRow(
                label = "Tone Brightness (HPF)",
                valueText = "${params.highPassCutoffHz.toInt()} Hz",
                value = params.highPassCutoffHz,
                range = 200f..600f,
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
                        text = "Preview modulated female voice via AudioRecord -> AudioTrack (USAGE_VOICE_COMMUNICATION)",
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TargetAppsAndGuideCard(
    targetPackages: Set<String>,
    installedApps: List<InstalledAppOption>,
    onTogglePackage: (String) -> Unit,
    onAddCustomPackage: (String) -> Unit
) {
    var showAddDialog by remember { mutableStateOf(false) }
    var customPkgInput by remember { mutableStateOf("") }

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
            verticalArrangement = Arrangement.spacedBy(14.dp)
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
                        text = "HOOK TARGET APPS",
                        style = MaterialTheme.typography.labelMedium,
                        color = GoldAccent
                    )
                }

                OutlinedButton(
                    onClick = { showAddDialog = true },
                    modifier = Modifier.testTag("add_target_pkg_button"),
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, CrimsonRed.copy(alpha = 0.7f))
                ) {
                    Icon(
                        imageVector = Icons.Filled.Add,
                        contentDescription = "Add target package",
                        tint = GoldAccent,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = "ADD PKG",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextPrimary
                    )
                }
            }

            // Combine configured target packages with discovered installed apps (WePlay pinned first)
            val combinedPackages = remember(targetPackages, installedApps) {
                val map = linkedMapOf<String, String>()
                map["com.weplay.world"] = "WePlay (com.weplay.world)"
                targetPackages.forEach { pkg ->
                    if (!map.containsKey(pkg)) map[pkg] = pkg
                }
                installedApps.take(12).forEach { app ->
                    if (!map.containsKey(app.packageName)) {
                        map[app.packageName] = "${app.label} (${app.packageName})"
                    }
                }
                map.entries.toList()
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                combinedPackages.forEach { (pkg, displayLabel) ->
                    val selected = pkg in targetPackages
                    FilterChip(
                        selected = selected,
                        onClick = { onTogglePackage(pkg) },
                        label = {
                            Text(
                                text = displayLabel,
                                style = MaterialTheme.typography.labelSmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        },
                        leadingIcon = if (selected) {
                            {
                                Icon(
                                    imageVector = Icons.Filled.Shield,
                                    contentDescription = null,
                                    tint = GoldAccent,
                                    modifier = Modifier.size(14.dp)
                                )
                            }
                        } else null,
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = Color(0xFF250B0E),
                            selectedLabelColor = GoldAccent,
                            containerColor = SurfaceElevated,
                            labelColor = TextSecondary
                        ),
                        border = FilterChipDefaults.filterChipBorder(
                            enabled = true,
                            selected = selected,
                            selectedBorderColor = CrimsonRed,
                            borderColor = BorderSubtle
                        ),
                        modifier = Modifier.testTag("target_pkg_$pkg")
                    )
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
                GuideStep("2", "In LSPatch -> Manage -> '+' -> Select target app (e.g., WePlay / com.weplay.world).")
                GuideStep("3", "Choose Local or Integrated Patch Mode and embed Aether Vox as the active Xposed module.")
                GuideStep("4", "Install the patched APK, enable 'Live Female Voice Hook' above, and adjust sliders live while inside a voice room.")
            }
        }
    }

    if (showAddDialog) {
        AlertDialog(
            onDismissRequest = { showAddDialog = false },
            containerColor = SurfaceCard,
            title = {
                Text(
                    text = "Add Target Package",
                    style = MaterialTheme.typography.titleLarge,
                    color = TextPrimary
                )
            },
            text = {
                OutlinedTextField(
                    value = customPkgInput,
                    onValueChange = { customPkgInput = it },
                    label = { Text("Package Name (e.g. com.weplay.world)") },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = CrimsonRed,
                        unfocusedBorderColor = BorderSubtle,
                        focusedLabelColor = GoldAccent,
                        focusedTextColor = TextPrimary,
                        unfocusedTextColor = TextPrimary
                    )
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onAddCustomPackage(customPkgInput)
                        customPkgInput = ""
                        showAddDialog = false
                    }
                ) {
                    Text("ADD", color = GoldAccent)
                }
            },
            dismissButton = {
                TextButton(onClick = { showAddDialog = false }) {
                    Text("CANCEL", color = TextSecondary)
                }
            }
        )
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

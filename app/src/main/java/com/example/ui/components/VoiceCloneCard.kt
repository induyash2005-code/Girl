package com.example.ui.components

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.dsp.ClonedVoiceProfile
import com.example.ui.CloneWorkflowStatus
import com.example.ui.theme.ActiveEmerald
import com.example.ui.theme.BorderSubtle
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
fun VoiceCloneStudioCard(
    userBaseF0Hz: Float,
    clonedProfiles: List<ClonedVoiceProfile>,
    activeCloneId: String?,
    status: CloneWorkflowStatus,
    onPickSampleClick: () -> Unit,
    onCalibrateMyVoiceClick: () -> Unit,
    onApplyClone: (ClonedVoiceProfile) -> Unit,
    onDeleteClone: (String) -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("voice_clone_card"),
        shape = RoundedCornerShape(22.dp),
        color = SurfaceCard,
        border = BorderStroke(
            width = 1.dp,
            color = if (activeCloneId != null) GoldAccent.copy(alpha = 0.75f) else BorderSubtle
        )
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
                        imageVector = Icons.Filled.AutoFixHigh,
                        contentDescription = null,
                        tint = GoldAccent,
                        modifier = Modifier.size(19.dp)
                    )
                    Text(
                        text = "VOICE SAMPLE CLONER",
                        style = MaterialTheme.typography.labelMedium,
                        color = GoldAccent
                    )
                }

                Text(
                    text = "YOUR BASE: ${userBaseF0Hz.toInt()} Hz",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextSecondary
                )
            }

            Text(
                text = "Import any girl's voice clip (.mp3, .wav, .m4a, .ogg). Aether Vox analyzes her pitch & vocal formants and auto-tunes your mic to match her voice.",
                style = MaterialTheme.typography.bodyMedium,
                color = TextSecondary
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = onPickSampleClick,
                    enabled = !status.isAnalyzingSample && !status.isCalibratingMic,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("pick_voice_sample_button"),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = CrimsonRed,
                        contentColor = TextPrimary
                    )
                ) {
                    if (status.isAnalyzingSample) {
                        CircularProgressIndicator(
                            color = GoldAccent,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(16.dp)
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Filled.AudioFile,
                            contentDescription = null,
                            tint = GoldAccent,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (status.isAnalyzingSample) "ANALYZING..." else "IMPORT SAMPLE",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold
                    )
                }

                OutlinedButton(
                    onClick = onCalibrateMyVoiceClick,
                    enabled = !status.isAnalyzingSample && !status.isCalibratingMic,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("calibrate_my_voice_button"),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, GoldAccent.copy(alpha = 0.7f))
                ) {
                    if (status.isCalibratingMic) {
                        CircularProgressIndicator(
                            color = CrimsonRed,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(16.dp)
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Filled.RecordVoiceOver,
                            contentDescription = null,
                            tint = CrimsonRed,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (status.isCalibratingMic) "LISTENING..." else "CALIBRATE MIC",
                        style = MaterialTheme.typography.labelSmall,
                        color = GoldAccent,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            if (!status.message.isNullOrBlank()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(OledBlack)
                        .border(
                            1.dp,
                            if (status.isError) CrimsonRed else ActiveEmerald.copy(alpha = 0.55f),
                            RoundedCornerShape(10.dp)
                        )
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                ) {
                    Text(
                        text = status.message,
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (status.isError) CrimsonRed else ActiveEmerald
                    )
                }
            }

            if (clonedProfiles.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    clonedProfiles.forEach { profile ->
                        val isActive = profile.id == activeCloneId
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(if (isActive) Color(0xFF1F0C0F) else SurfaceElevated)
                                .border(
                                    width = if (isActive) 1.5.dp else 1.dp,
                                    color = if (isActive) GoldAccent else BorderSubtle,
                                    shape = RoundedCornerShape(14.dp)
                                )
                                .clickable { onApplyClone(profile) }
                                .minimumInteractiveComponentSize()
                                .padding(horizontal = 12.dp, vertical = 10.dp)
                                .testTag("cloned_profile_${profile.id}"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = profile.name,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = if (isActive) GoldAccent else TextPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (isActive) {
                                        Icon(
                                            imageVector = Icons.Filled.Check,
                                            contentDescription = "Active clone",
                                            tint = CrimsonRed,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                                Text(
                                    text = String.format(
                                        Locale.US,
                                        "Target %.0fHz · Shift %.2fx · Formant +%.1fdB",
                                        profile.targetF0Hz,
                                        profile.matchedPitchRatio,
                                        profile.peakingDb
                                    ),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TextMuted
                                )
                            }

                            IconButton(
                                onClick = { onDeleteClone(profile.id) },
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.DeleteOutline,
                                    contentDescription = "Delete cloned profile",
                                    tint = TextSecondary
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

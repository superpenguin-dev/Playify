package com.music.spotui.ui.immersive.player

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.myspoti.engine.R
import com.music.spotui.data.preferences.EqualizerPref
import com.music.spotui.data.preferences.ReverbPreset
import com.music.spotui.ui.immersive.Immersive
import com.music.spotui.ui.look.ThinSlider
import com.music.spotui.ui.screens.percentStep
import com.music.spotui.ui.screens.percentText
import com.music.spotui.ui.screens.reverbPresetLabel

/** Reverb controls straight from the player: switch, presets and mix/room/damping sliders.
 *  Same setting as Settings > Equalizer; applies to the local player only. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PlayerReverbSheet(onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val pref = EqualizerPref
    val selectedPreset = if (!pref.reverbEnabled) ReverbPreset.OFF else pref.reverbPreset
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = Immersive.Raised,
    ) {
        Column(
            Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 20.dp, vertical = 8.dp),
        ) {
            Text(
                stringResource(R.string.reverb_title),
                style = Immersive.Title.copy(color = Immersive.Text),
                fontSize = 22.sp,
                fontWeight = FontWeight.Bold,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                stringResource(R.string.reverb_detail),
                style = Immersive.Caption.copy(color = Immersive.TextSecondary),
            )
            Spacer(Modifier.height(12.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
            ) {
                Text(
                    stringResource(R.string.reverb_enable),
                    style = Immersive.Body.copy(color = Immersive.Text),
                    modifier = Modifier.weight(1f),
                )
                Switch(
                    checked = pref.reverbEnabled,
                    onCheckedChange = { pref.setReverbEnabled(ctx, it) },
                )
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())
                    .padding(vertical = 12.dp),
            ) {
                for (preset in ReverbPreset.entries) {
                    val chosen = preset == selectedPreset
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (chosen) Immersive.Accent else Immersive.Text.copy(alpha = 0.08f))
                            .clickable(role = Role.Tab) { if (!chosen) pref.setReverbPreset(ctx, preset) }
                            .padding(horizontal = 12.dp, vertical = 7.dp),
                    ) {
                        Text(
                            text = stringResource(reverbPresetLabel(preset)),
                            style = Immersive.Subhead.copy(
                                color = if (chosen) Color.White else Immersive.TextSecondary,
                                fontWeight = FontWeight.Medium,
                            ),
                            maxLines = 1,
                        )
                    }
                }
            }
            ReverbSliderRow(
                label = stringResource(R.string.reverb_mix),
                value = pref.reverbMix,
                enabled = pref.reverbEnabled,
                onChange = { pref.setReverbMix(ctx, it, save = false) },
                onDone = { pref.saveReverb(ctx) },
            )
            ReverbSliderRow(
                label = stringResource(R.string.reverb_room_size),
                value = pref.reverbRoomSize,
                enabled = pref.reverbEnabled,
                onChange = { pref.setReverbRoomSize(ctx, it, save = false) },
                onDone = { pref.saveReverb(ctx) },
            )
            ReverbSliderRow(
                label = stringResource(R.string.reverb_damping),
                value = pref.reverbDamping,
                enabled = pref.reverbEnabled,
                onChange = { pref.setReverbDamping(ctx, it, save = false) },
                onDone = { pref.saveReverb(ctx) },
            )
            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
private fun ReverbSliderRow(
    label: String,
    value: Float,
    enabled: Boolean,
    onChange: (Float) -> Unit,
    onDone: () -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
    ) {
        Text(
            label,
            style = Immersive.Body.copy(color = if (enabled) Immersive.Text else Immersive.TextTertiary),
            modifier = Modifier.width(72.dp),
        )
        ThinSlider(
            value = value.coerceIn(0f, 1f),
            onValueChange = { if (enabled) onChange(percentStep(it)) },
            onValueChangeFinished = { if (enabled) onDone() },
            modifier = Modifier.weight(1f),
            activeColor = if (enabled) Immersive.Accent else Immersive.TextTertiary,
        )
        Spacer(Modifier.width(10.dp))
        Text(
            percentText(value),
            style = Immersive.Caption,
            modifier = Modifier.width(48.dp),
            textAlign = TextAlign.End,
        )
    }
}

/** The Reverb pill under the player's action row; lit while reverb is active. */
@Composable
internal fun PlayerReverbPill(onOpen: () -> Unit) {
    val on = EqualizerPref.reverbActive
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.clip(RoundedCornerShape(999.dp))
                .background(if (on) Immersive.Accent else Color.White.copy(alpha = 0.10f))
                .clickable { onOpen() }
                .padding(horizontal = 14.dp, vertical = 6.dp),
        ) {
            Text(
                stringResource(R.string.reverb_title),
                style = Immersive.Caption.copy(color = if (on) Color.White else Color.White.copy(alpha = 0.75f)),
            )
        }
    }
    Spacer(Modifier.height(6.dp))
}

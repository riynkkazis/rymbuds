package com.rymbuds.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rymbuds.app.data.EqPreset
import com.rymbuds.app.data.NoiseMode
import com.rymbuds.app.data.RymbudsState
import com.rymbuds.app.ui.theme.*
import com.rymbuds.app.viewmodel.RymbudsViewModel

@Composable
fun AudioScreen(state: RymbudsState, vm: RymbudsViewModel) {
    val bandLabels = listOf("60Hz", "230Hz", "910Hz", "3.6kHz", "14kHz")

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text(
            text = "Audio & Equalizer",
            color = TextPrimary,
            fontSize = 22.sp,
            fontWeight = FontWeight.Bold
        )

        // HTC NE40 Hardware EQ Preset Panel (Synced + Ready for vendor packet)
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            color = SurfaceCard,
            border = BorderStroke(1.dp, CrimsonPrimary)
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "Preset EQ HTC NE40",
                    color = TextPrimary,
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp
                )
                Text(
                    text = "Menyesuaikan preset headset & disinkronkan ke output Android agar perubahan langsung terasa.",
                    color = TextSecondary,
                    fontSize = 11.sp
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(EqPreset.entries.filter { it != EqPreset.CUSTOM }) { preset ->
                        val selected = state.htcEqPreset == preset
                        FilterChip(
                            selected = selected,
                            onClick = { vm.setHtcEqPreset(preset) },
                            label = { Text(preset.label, fontSize = 12.sp) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = CrimsonSoft,
                                selectedLabelColor = CrimsonGlow,
                                labelColor = TextSecondary
                            ),
                            border = FilterChipDefaults.filterChipBorder(
                                enabled = true,
                                selected = selected,
                                selectedBorderColor = CrimsonPrimary,
                                borderColor = BorderSubtle
                            )
                        )
                    }
                }
            }
        }

        // Android Global AudioEffect Equalizer
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            color = SurfaceCard,
            border = BorderStroke(1.dp, BorderSubtle)
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Android Equalizer (5-Band)",
                    color = TextPrimary,
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(EqPreset.entries) { preset ->
                        val selected = state.eqPreset == preset
                        FilterChip(
                            selected = selected,
                            onClick = { vm.setEqPreset(preset) },
                            label = { Text(preset.label, fontSize = 11.sp) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = CrimsonSoft,
                                selectedLabelColor = CrimsonGlow
                            )
                        )
                    }
                }
                state.eqBandsDb.forEachIndexed { index, value ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = bandLabels.getOrElse(index) { "B${index + 1}" },
                            color = TextSecondary,
                            fontSize = 12.sp,
                            modifier = Modifier.width(56.dp)
                        )
                        Slider(
                            value = value,
                            onValueChange = { vm.setEqBand(index, it) },
                            valueRange = -12f..12f,
                            modifier = Modifier.weight(1f),
                            colors = SliderDefaults.colors(
                                thumbColor = CrimsonGlow,
                                activeTrackColor = CrimsonPrimary,
                                inactiveTrackColor = SurfaceElevated
                            )
                        )
                        Text(
                            text = "${if (value >= 0) "+" else ""}${value.toInt()} dB",
                            color = TextPrimary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.width(48.dp)
                        )
                    }
                }
            }
        }

        // Bass Boost, Virtualizer & Transparency Mic Gain
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            color = SurfaceCard,
            border = BorderStroke(1.dp, BorderSubtle)
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                SliderSettingRow(
                    title = "Bass Boost",
                    value = state.bassBoostStrength,
                    valueLabel = "${(state.bassBoostStrength * 100).toInt()}%",
                    onValueChange = { vm.setBassBoost(it) }
                )
                SliderSettingRow(
                    title = "Spatial Virtualizer",
                    value = state.virtualizerStrength,
                    valueLabel = "${(state.virtualizerStrength * 100).toInt()}%",
                    onValueChange = { vm.setVirtualizer(it) }
                )
                if (state.noiseMode == NoiseMode.TRANSPARENCY) {
                    SliderSettingRow(
                        title = "Gain Transparency (Mic HP → NE40)",
                        value = state.transparencyGain,
                        valueLabel = "${(state.transparencyGain * 100).toInt()}%",
                        onValueChange = { vm.setTransparencyGain(it) }
                    )
                }
            }
        }

        // Low-Latency Game Mode Card (Synced with Touch Controls)
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            color = SurfaceCard,
            border = BorderStroke(1.dp, if (state.gameModeEnabled) CrimsonPrimary else BorderSubtle)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Mode Game Low-Latency",
                        color = TextPrimary,
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp
                    )
                    Text(
                        text = "Otomatis menambahkan/melepas 'Toggle Game Mode' di gestur tap headset.",
                        color = TextSecondary,
                        fontSize = 12.sp
                    )
                }
                Switch(
                    checked = state.gameModeEnabled,
                    onCheckedChange = { vm.toggleGameMode() },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = CrimsonGlow,
                        checkedTrackColor = CrimsonSoft
                    )
                )
            }
        }
    }
}

@Composable
private fun SliderSettingRow(
    title: String,
    value: Float,
    valueLabel: String,
    onValueChange: (Float) -> Unit
) {
    Column {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(text = title, color = TextPrimary, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
            Text(text = valueLabel, color = CrimsonGlow, fontWeight = FontWeight.Bold, fontSize = 13.sp)
        }
        Slider(
            value = value,
            onValueChange = onValueChange,
            colors = SliderDefaults.colors(
                thumbColor = CrimsonGlow,
                activeTrackColor = CrimsonPrimary,
                inactiveTrackColor = SurfaceElevated
            )
        )
    }
}

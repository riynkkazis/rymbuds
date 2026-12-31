package com.rymbuds.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rymbuds.app.data.RymbudsState
import com.rymbuds.app.data.TranslateMode
import com.rymbuds.app.ui.theme.*
import com.rymbuds.app.viewmodel.RymbudsViewModel

@Composable
fun TranslateScreen(
    state: RymbudsState,
    vm: RymbudsViewModel,
    onRequestMicPermission: () -> Unit
) {
    val languages = vm.translator.supportedLanguages

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = "AI Real-Time Translate",
            color = TextPrimary,
            fontSize = 22.sp,
            fontWeight = FontWeight.Bold
        )
        Text(
            text = "Mendukung mode Face-to-Face dua arah & Multilingual Meeting via SpeechRecognizer + TTS.",
            color = TextSecondary,
            fontSize = 12.sp
        )

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TranslateMode.entries.forEach { mode ->
                val selected = state.translateMode == mode
                FilterChip(
                    selected = selected,
                    onClick = { vm.setTranslateMode(mode) },
                    label = { Text(mode.label, fontSize = 12.sp) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = CrimsonSoft,
                        selectedLabelColor = CrimsonGlow
                    )
                )
            }
        }

        // Language Picker Row
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            color = SurfaceCard,
            border = BorderStroke(1.dp, BorderSubtle)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                LanguageDropdown(
                    selectedCode = state.sourceLanguage,
                    languages = languages,
                    modifier = Modifier.weight(1f),
                    onSelect = { vm.setLanguages(it, state.targetLanguage) }
                )
                IconButton(onClick = { vm.swapLanguages() }) {
                    Icon(Icons.Default.SwapHoriz, contentDescription = "Tukar", tint = CrimsonGlow)
                }
                LanguageDropdown(
                    selectedCode = state.targetLanguage,
                    languages = languages,
                    modifier = Modifier.weight(1f),
                    onSelect = { vm.setLanguages(state.sourceLanguage, it) }
                )
            }
        }

        // Speak CTA Button
        Button(
            onClick = {
                if (state.isListening) {
                    vm.stopVoiceTranslation()
                } else {
                    onRequestMicPermission()
                    vm.startVoiceTranslation()
                }
            },
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp),
            shape = RoundedCornerShape(14.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = if (state.isListening) CrimsonGlow else CrimsonPrimary
            )
        ) {
            Icon(
                imageVector = if (state.isListening) Icons.Default.Stop else Icons.Default.Mic,
                contentDescription = null
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = if (state.isListening) "Mendengarkan... (Tap Stop)" else "Mulai Bicara & Terjemahkan",
                fontWeight = FontWeight.Bold
            )
        }

        // History list
        LazyColumn(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (state.translationHistory.isEmpty()) {
                item {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        color = SurfaceCard,
                        border = BorderStroke(1.dp, BorderSubtle)
                    ) {
                        Text(
                            text = "Belum ada riwayat percakapan. Tekan tombol mikrofon untuk mulai menerjemahkan.",
                            color = TextSecondary,
                            fontSize = 13.sp,
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                }
            } else {
                items(state.translationHistory, key = { it.id }) { entry ->
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                        color = SurfaceCard,
                        border = BorderStroke(1.dp, BorderSubtle)
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Text(
                                text = "${entry.speakerLabel} • ${entry.sourceLang} → ${entry.targetLang}",
                                color = CrimsonGlow,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(text = entry.sourceText, color = TextPrimary, fontSize = 14.sp)
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(text = entry.translatedText, color = TextSecondary, fontSize = 13.sp)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LanguageDropdown(
    selectedCode: String,
    languages: List<Pair<String, String>>,
    modifier: Modifier,
    onSelect: (String) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    val display = languages.firstOrNull { it.first == selectedCode }?.second ?: selectedCode

    Box(modifier = modifier) {
        TextButton(onClick = { expanded = true }) {
            Text(text = display, color = TextPrimary, fontSize = 12.sp, maxLines = 1)
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            languages.forEach { (code, name) ->
                DropdownMenuItem(
                    text = { Text(name) },
                    onClick = {
                        onSelect(code)
                        expanded = false
                    }
                )
            }
        }
    }
}

package com.vivan.gt8.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Hearing
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.NoiseControlOff
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RadioButtonChecked
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vivan.gt8.R
import com.vivan.gt8.protocol.BudsUiState
import com.vivan.gt8.protocol.RcspProtocol
import com.vivan.gt8.protocol.RcspProtocol.EarSide
import com.vivan.gt8.protocol.RcspProtocol.NoiseMode
import com.vivan.gt8.protocol.RcspProtocol.TapGesture
import com.vivan.gt8.protocol.RcspProtocol.TouchAction
import com.vivan.gt8.ui.components.AnimatedEarbudsCase
import com.vivan.gt8.ui.theme.AccentTeal
import com.vivan.gt8.ui.theme.BgCanvas
import com.vivan.gt8.ui.theme.InkPrimary
import com.vivan.gt8.ui.theme.InkSecondary
import com.vivan.gt8.ui.theme.PillInactive
import com.vivan.gt8.ui.theme.SurfaceCard

private enum class Page { HOME, TOUCH, EQ, FIND }

@Composable
fun HomeScreen(
    state: BudsUiState,
    hasOverlayPermission: Boolean,
    onConnectClick: () -> Unit,
    onDisconnectClick: () -> Unit,
    onTogglePreview: () -> Unit,
    onShowPopup: () -> Unit,
    onRequestOverlayPermission: () -> Unit,
    onSelectNoiseMode: (NoiseMode) -> Unit,
    onToggleGameMode: (Boolean) -> Unit,
    onSetFindPlaying: (Boolean) -> Unit,
    onSetTouchAction: (EarSide, TapGesture, TouchAction) -> Unit,
    onSelectEqPreset: (Byte, IntArray) -> Unit,
    onChangeEqBand: (Int, Int) -> Unit
) {
    var page by remember { mutableStateOf(Page.HOME) }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = BgCanvas
    ) {
        when (page) {
            Page.HOME -> MainDashboard(
                state = state,
                hasOverlayPermission = hasOverlayPermission,
                onConnectClick = onConnectClick,
                onDisconnectClick = onDisconnectClick,
                onTogglePreview = onTogglePreview,
                onShowPopup = onShowPopup,
                onRequestOverlayPermission = onRequestOverlayPermission,
                onSelectNoiseMode = onSelectNoiseMode,
                onToggleGameMode = onToggleGameMode,
                onOpenTouch = { page = Page.TOUCH },
                onOpenEq = { page = Page.EQ },
                onOpenFind = { page = Page.FIND }
            )

            Page.TOUCH -> TouchSettingsScreen(
                state = state,
                onBack = { page = Page.HOME },
                onSetTouchAction = onSetTouchAction
            )

            Page.EQ -> EqualizerScreen(
                state = state,
                onBack = { page = Page.HOME },
                onSelectPreset = onSelectEqPreset,
                onChangeBand = onChangeEqBand
            )

            Page.FIND -> FindEarbudsScreen(
                state = state,
                onBack = {
                    onSetFindPlaying(false)
                    page = Page.HOME
                },
                onTogglePlay = { onSetFindPlaying(!state.findPlaying) }
            )
        }
    }
}

@Composable
private fun MainDashboard(
    state: BudsUiState,
    hasOverlayPermission: Boolean,
    onConnectClick: () -> Unit,
    onDisconnectClick: () -> Unit,
    onTogglePreview: () -> Unit,
    onShowPopup: () -> Unit,
    onRequestOverlayPermission: () -> Unit,
    onSelectNoiseMode: (NoiseMode) -> Unit,
    onToggleGameMode: (Boolean) -> Unit,
    onOpenTouch: () -> Unit,
    onOpenEq: () -> Unit,
    onOpenFind: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 18.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Header
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column {
                Text(
                    text = state.deviceName,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    color = InkPrimary
                )
                Text(
                    text = when {
                        state.connected -> stringResource(R.string.status_connected)
                        state.connecting -> stringResource(R.string.status_connecting)
                        state.previewMode -> stringResource(R.string.status_preview)
                        else -> stringResource(R.string.status_disconnected)
                    },
                    fontSize = 12.sp,
                    color = if (state.isCaseOpen) AccentTeal else InkSecondary
                )
            }
            OutlinedButton(
                onClick = if (state.connected) onDisconnectClick else onConnectClick,
                shape = RoundedCornerShape(14.dp)
            ) {
                Text(
                    text = stringResource(
                        if (state.connected) R.string.action_disconnect else R.string.action_connect
                    ),
                    fontSize = 12.sp
                )
            }
        }

        Spacer(Modifier.height(10.dp))

        // Procedural animated earbuds case (closed when disconnected, opens & floats when connected)
        AnimatedEarbudsCase(
            isOpen = state.isCaseOpen,
            size = 230.dp
        )

        // L & R Battery Indicators (case battery not supported by firmware)
        Row(
            horizontalArrangement = Arrangement.spacedBy(48.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            BatteryBadge(
                label = stringResource(R.string.label_left),
                percent = state.leftBattery
            )
            BatteryBadge(
                label = stringResource(R.string.label_right),
                percent = state.rightBattery
            )
        }

        Spacer(Modifier.height(14.dp))

        // Demo / Overlay Popup Controls
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            OutlinedButton(
                onClick = onTogglePreview,
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(14.dp)
            ) {
                Text(stringResource(R.string.action_toggle_preview), fontSize = 12.sp)
            }
            Button(
                onClick = { if (hasOverlayPermission) onShowPopup() else onRequestOverlayPermission() },
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(containerColor = InkPrimary)
            ) {
                Text(
                    text = stringResource(
                        if (hasOverlayPermission) R.string.action_preview_popup
                        else R.string.action_grant_overlay
                    ),
                    fontSize = 12.sp,
                    maxLines = 1
                )
            }
        }

        Spacer(Modifier.height(22.dp))

        // Noise Control
        Text(
            text = stringResource(R.string.section_noise_control),
            fontSize = 16.sp,
            fontWeight = FontWeight.SemiBold,
            color = InkPrimary
        )
        Spacer(Modifier.height(12.dp))
        NoiseControlBar(
            selected = state.noiseMode,
            onSelect = onSelectNoiseMode
        )

        Spacer(Modifier.height(18.dp))

        // Two-column feature cards (Touch Controls & Equalizer)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            FeatureGridCard(
                modifier = Modifier.weight(1f),
                icon = Icons.Rounded.Tune,
                title = stringResource(R.string.card_touch_title),
                subtitle = stringResource(R.string.card_touch_sub),
                onClick = onOpenTouch
            )
            FeatureGridCard(
                modifier = Modifier.weight(1f),
                icon = Icons.Rounded.GraphicEq,
                title = stringResource(R.string.card_eq_title),
                subtitle = stringResource(R.string.card_eq_sub),
                onClick = onOpenEq
            )
        }

        Spacer(Modifier.height(12.dp))

        // Find Earbuds card
        ActionRowCard(
            icon = Icons.Rounded.LocationOn,
            title = stringResource(R.string.card_find_title),
            subtitle = stringResource(R.string.card_find_sub),
            onClick = onOpenFind
        )

        Spacer(Modifier.height(12.dp))

        // Game Mode card
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(22.dp),
            color = SurfaceCard,
            shadowElevation = 2.dp
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.SportsEsports, contentDescription = null, tint = InkPrimary)
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text(
                            stringResource(R.string.card_game_title),
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Medium,
                            color = InkPrimary
                        )
                        Text(
                            stringResource(R.string.card_game_sub),
                            fontSize = 12.sp,
                            color = InkSecondary
                        )
                    }
                }
                Switch(
                    checked = state.gameMode,
                    onCheckedChange = onToggleGameMode
                )
            }
        }

        Spacer(Modifier.height(14.dp))

        if (!hasOverlayPermission) {
            Text(
                text = stringResource(R.string.perm_overlay_hint),
                fontSize = 11.sp,
                color = InkSecondary,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 12.dp)
            )
            Spacer(Modifier.height(6.dp))
        }
        Text(
            text = stringResource(R.string.auth_notice),
            fontSize = 11.sp,
            color = InkSecondary,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = 12.dp)
        )
        Spacer(Modifier.height(20.dp))
    }
}

@Composable
private fun BatteryBadge(label: String, percent: Int?) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(CircleShape)
                .background(SurfaceCard),
            contentAlignment = Alignment.Center
        ) {
            Text(label, fontWeight = FontWeight.Bold, fontSize = 13.sp, color = InkPrimary)
        }
        Spacer(Modifier.height(4.dp))
        Text(
            text = percent?.let { "$it%" } ?: stringResource(R.string.label_battery_unknown),
            fontSize = 13.sp,
            color = InkSecondary
        )
    }
}

@Composable
private fun NoiseControlBar(
    selected: NoiseMode,
    onSelect: (NoiseMode) -> Unit
) {
    val items = listOf(
        Triple(NoiseMode.TRANSPARENCY, Icons.Rounded.Hearing, R.string.mode_transparency),
        Triple(NoiseMode.NORMAL, Icons.Rounded.RadioButtonChecked, R.string.mode_normal),
        Triple(NoiseMode.ANC, Icons.Rounded.NoiseControlOff, R.string.mode_anc)
    )
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(28.dp))
                .background(SurfaceCard)
                .padding(4.dp)
        ) {
            items.forEach { (mode, icon, _) ->
                val isSelected = selected == mode
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .clip(RoundedCornerShape(24.dp))
                        .background(if (isSelected) InkPrimary else Color.Transparent)
                        .clickable { onSelect(mode) },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = if (isSelected) Color.White else InkSecondary
                    )
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        Row(modifier = Modifier.fillMaxWidth()) {
            items.forEach { (mode, _, labelRes) ->
                Text(
                    text = stringResource(labelRes),
                    modifier = Modifier.weight(1f),
                    textAlign = TextAlign.Center,
                    fontSize = 12.sp,
                    fontWeight = if (selected == mode) FontWeight.SemiBold else FontWeight.Normal,
                    color = if (selected == mode) InkPrimary else InkSecondary
                )
            }
        }
    }
}

@Composable
private fun FeatureGridCard(
    modifier: Modifier = Modifier,
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit
) {
    Surface(
        modifier = modifier
            .clip(RoundedCornerShape(22.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(22.dp),
        color = SurfaceCard,
        shadowElevation = 2.dp
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(PillInactive),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = null, tint = InkPrimary)
            }
            Spacer(Modifier.height(10.dp))
            Text(title, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = InkPrimary, textAlign = TextAlign.Center)
            Spacer(Modifier.height(2.dp))
            Text(subtitle, fontSize = 11.sp, color = InkSecondary, textAlign = TextAlign.Center)
        }
    }
}

@Composable
private fun ActionRowCard(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(22.dp),
        color = SurfaceCard,
        shadowElevation = 2.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(icon, contentDescription = null, tint = InkPrimary)
            Spacer(Modifier.width(12.dp))
            Column {
                Text(title, fontSize = 15.sp, fontWeight = FontWeight.Medium, color = InkPrimary)
                Text(subtitle, fontSize = 12.sp, color = InkSecondary)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TouchSettingsScreen(
    state: BudsUiState,
    onBack: () -> Unit,
    onSetTouchAction: (EarSide, TapGesture, TouchAction) -> Unit
) {
    var editingTarget by remember { mutableStateOf<Pair<EarSide, TapGesture>?>(null) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp)
    ) {
        SubHeader(title = stringResource(R.string.card_touch_title), onBack = onBack)
        Spacer(Modifier.height(8.dp))

        listOf(
            TapGesture.SINGLE to R.string.touch_single,
            TapGesture.DOUBLE to R.string.touch_double,
            TapGesture.TRIPLE to R.string.touch_triple
        ).forEach { (gesture, titleRes) ->
            Text(
                text = stringResource(titleRes),
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                color = InkPrimary,
                modifier = Modifier.padding(top = 12.dp, bottom = 6.dp, start = 4.dp)
            )
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                color = SurfaceCard
            ) {
                Column {
                    listOf(EarSide.LEFT to R.string.side_left, EarSide.RIGHT to R.string.side_right)
                        .forEach { (side, sideRes) ->
                            val current = state.touchMap[side to gesture] ?: TouchAction.NONE
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { editingTarget = side to gesture }
                                    .padding(horizontal = 18.dp, vertical = 14.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Rounded.TouchApp, contentDescription = null, tint = InkSecondary)
                                    Spacer(Modifier.width(10.dp))
                                    Text(stringResource(sideRes), fontSize = 14.sp, color = InkPrimary)
                                }
                                Text(
                                    text = stringResource(actionLabelRes(current)),
                                    fontSize = 13.sp,
                                    color = InkSecondary
                                )
                            }
                        }
                }
            }
        }
    }

    editingTarget?.let { (side, gesture) ->
        val current = state.touchMap[side to gesture] ?: TouchAction.NONE
        ModalBottomSheet(onDismissRequest = { editingTarget = null }) {
            Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)) {
                TouchAction.entries.forEach { action ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                onSetTouchAction(side, gesture, action)
                                editingTarget = null
                            }
                            .padding(vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(stringResource(actionLabelRes(action)), fontSize = 15.sp, color = InkPrimary)
                        RadioButton(selected = current == action, onClick = {
                            onSetTouchAction(side, gesture, action)
                            editingTarget = null
                        })
                    }
                }
                Spacer(Modifier.height(16.dp))
            }
        }
    }
}

@Composable
private fun EqualizerScreen(
    state: BudsUiState,
    onBack: () -> Unit,
    onSelectPreset: (Byte, IntArray) -> Unit,
    onChangeBand: (Int, Int) -> Unit
) {
    val presets = listOf(
        Triple(0x09.toByte(), R.string.eq_default, RcspProtocol.CAPTURED_EQ_VALUES[0x09]!!),
        Triple(0x02.toByte(), R.string.eq_pop, RcspProtocol.CAPTURED_EQ_VALUES[0x02]!!),
        Triple(0x03.toByte(), R.string.eq_rock, RcspProtocol.CAPTURED_EQ_VALUES[0x03]!!),
        Triple(0x04.toByte(), R.string.eq_jazz, RcspProtocol.CAPTURED_EQ_VALUES[0x04]!!),
        Triple(0x05.toByte(), R.string.eq_country, RcspProtocol.CAPTURED_EQ_VALUES[0x05]!!),
        Triple(0x06.toByte(), R.string.eq_blues, RcspProtocol.CAPTURED_EQ_VALUES[0x06]!!),
        Triple(0x07.toByte(), R.string.eq_classic, RcspProtocol.CAPTURED_EQ_VALUES[0x07]!!)
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp)
    ) {
        SubHeader(title = stringResource(R.string.card_eq_title), onBack = onBack)
        Spacer(Modifier.height(12.dp))

        // Preset selector
        presets.chunked(3).forEach { row ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                row.forEach { (id, labelRes, bands) ->
                    FilterChip(
                        selected = state.eqPresetId == id,
                        onClick = { onSelectPreset(id, bands) },
                        label = { Text(stringResource(labelRes), fontSize = 12.sp) },
                        modifier = Modifier.weight(1f)
                    )
                }
                repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
            }
            Spacer(Modifier.height(6.dp))
        }

        Spacer(Modifier.height(12.dp))
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(22.dp),
            color = SurfaceCard
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(stringResource(R.string.eq_custom), fontWeight = FontWeight.SemiBold, color = InkPrimary)
                    Text(
                        text = stringResource(R.string.eq_reset),
                        color = AccentTeal,
                        fontSize = 13.sp,
                        modifier = Modifier.clickable {
                            onSelectPreset(0x09, IntArray(10) { 0 })
                        }
                    )
                }
                Spacer(Modifier.height(8.dp))
                RcspProtocol.EQ_FREQUENCIES.forEachIndexed { idx, freq ->
                    val value = state.eqBands.getOrElse(idx) { 0 }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(freq, modifier = Modifier.width(38.dp), fontSize = 12.sp, color = InkSecondary)
                        Slider(
                            value = value.toFloat(),
                            onValueChange = { onChangeBand(idx, it.toInt()) },
                            valueRange = -10f..10f,
                            steps = 19,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = if (value > 0) "+$value" else "$value",
                            modifier = Modifier.width(30.dp),
                            textAlign = TextAlign.End,
                            fontSize = 12.sp,
                            color = InkPrimary
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun FindEarbudsScreen(
    state: BudsUiState,
    onBack: () -> Unit,
    onTogglePlay: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        SubHeader(title = stringResource(R.string.card_find_title), onBack = onBack)
        Spacer(Modifier.weight(1f))
        Box(
            modifier = Modifier
                .size(112.dp)
                .clip(CircleShape)
                .background(if (state.findPlaying) AccentTeal else InkPrimary)
                .clickable(onClick = onTogglePlay),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = if (state.findPlaying) Icons.Rounded.Stop else Icons.Rounded.PlayArrow,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(54.dp)
            )
        }
        Spacer(Modifier.height(20.dp))
        Text(
            text = stringResource(if (state.findPlaying) R.string.find_stop else R.string.find_play),
            fontSize = 18.sp,
            fontWeight = FontWeight.SemiBold,
            color = InkPrimary
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = stringResource(R.string.card_find_sub),
            fontSize = 13.sp,
            color = InkSecondary,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.weight(1.3f))
    }
}

@Composable
private fun SubHeader(title: String, onBack: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(onClick = onBack) {
            Icon(
                Icons.AutoMirrored.Rounded.ArrowBack,
                contentDescription = stringResource(R.string.action_back),
                tint = InkPrimary
            )
        }
        Text(title, fontSize = 18.sp, fontWeight = FontWeight.SemiBold, color = InkPrimary)
    }
}

private fun actionLabelRes(action: TouchAction): Int = when (action) {
    TouchAction.NONE -> R.string.act_none
    TouchAction.VOICE_ASSISTANT -> R.string.act_voice
    TouchAction.PREVIOUS_TRACK -> R.string.act_prev
    TouchAction.NEXT_TRACK -> R.string.act_next
    TouchAction.PLAY_PAUSE -> R.string.act_play_pause
    TouchAction.VOLUME_UP -> R.string.act_vol_up
    TouchAction.VOLUME_DOWN -> R.string.act_vol_down
    TouchAction.GAME_MODE -> R.string.act_game_mode
    TouchAction.CYCLE_ANC -> R.string.act_anc_cycle
}

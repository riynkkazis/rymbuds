package com.vivan.gt8.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Canvas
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
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.BluetoothConnected
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Hearing
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.NoiseControlOff
import androidx.compose.material.icons.rounded.PictureInPictureAlt
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RadioButtonChecked
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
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
import com.vivan.gt8.ui.theme.BatteryAmber
import com.vivan.gt8.ui.theme.BatteryGreen
import com.vivan.gt8.ui.theme.BatteryRed
import com.vivan.gt8.ui.theme.BudsBlue
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private enum class Page { HOME, TOUCH, EQ, FIND }

@Composable
fun HomeScreen(
    state: BudsUiState,
    hasOverlayPermission: Boolean,
    pairedDevices: List<Pair<String, String>> = emptyList(),
    onConnectClick: (String?) -> Unit,
    onDisconnectClick: () -> Unit,
    onRefreshBattery: () -> Unit,
    onShowPopup: () -> Unit,
    onRequestOverlayPermission: () -> Unit,
    onDismissError: () -> Unit,
    onSelectNoiseMode: (NoiseMode) -> Unit,
    onToggleGameMode: (Boolean) -> Unit,
    onSetFindPlaying: (Boolean) -> Unit,
    onSetTouchAction: (EarSide, TapGesture, TouchAction) -> Unit,
    onSelectEqPreset: (Byte, IntArray) -> Unit,
    onChangeEqBand: (Int, Int) -> Unit
) {
    var page by remember { mutableStateOf(Page.HOME) }
    val cs = MaterialTheme.colorScheme

    BackHandler(enabled = page != Page.HOME) {
        if (page == Page.FIND) onSetFindPlaying(false)
        page = Page.HOME
    }

    Surface(
        modifier = Modifier
            .fillMaxSize()
            .systemBarsPadding(),
        color = cs.background
    ) {
        when (page) {
            Page.HOME -> BudsDashboard(
                state = state,
                hasOverlayPermission = hasOverlayPermission,
                pairedDevices = pairedDevices,
                onConnectClick = onConnectClick,
                onDisconnectClick = onDisconnectClick,
                onRefreshBattery = onRefreshBattery,
                onShowPopup = onShowPopup,
                onRequestOverlayPermission = onRequestOverlayPermission,
                onDismissError = onDismissError,
                onSelectNoiseMode = onSelectNoiseMode,
                onToggleGameMode = onToggleGameMode,
                onSelectEqPreset = onSelectEqPreset,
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BudsDashboard(
    state: BudsUiState,
    hasOverlayPermission: Boolean,
    pairedDevices: List<Pair<String, String>>,
    onConnectClick: (String?) -> Unit,
    onDisconnectClick: () -> Unit,
    onRefreshBattery: () -> Unit,
    onShowPopup: () -> Unit,
    onRequestOverlayPermission: () -> Unit,
    onDismissError: () -> Unit,
    onSelectNoiseMode: (NoiseMode) -> Unit,
    onToggleGameMode: (Boolean) -> Unit,
    onSelectEqPreset: (Byte, IntArray) -> Unit,
    onOpenTouch: () -> Unit,
    onOpenEq: () -> Unit,
    onOpenFind: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    var showDevicePicker by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Top bar (Galaxy Buds style)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = state.deviceName,
                fontSize = 21.sp,
                fontWeight = FontWeight.SemiBold,
                color = cs.onBackground
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (state.connected) {
                    IconButton(onClick = onRefreshBattery) {
                        Icon(
                            Icons.Rounded.Refresh,
                            contentDescription = "Refresh",
                            tint = cs.onBackground
                        )
                    }
                }
                IconButton(
                    onClick = { if (hasOverlayPermission) onShowPopup() else onRequestOverlayPermission() }
                ) {
                    Icon(
                        Icons.Rounded.PictureInPictureAlt,
                        contentDescription = stringResource(R.string.action_preview_popup),
                        tint = cs.onBackground
                    )
                }
            }
        }

        // Real error banner (never pretend connected!)
        AnimatedVisibility(visible = state.errorMessage != null) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                color = BatteryRed.copy(alpha = 0.14f)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = state.errorMessage.orEmpty(),
                        fontSize = 12.sp,
                        color = BatteryRed,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = onDismissError, modifier = Modifier.size(24.dp)) {
                        Icon(Icons.Rounded.Close, contentDescription = "Dismiss", tint = BatteryRed)
                    }
                }
            }
        }

        // HERO CARD — procedural animated matte-black VIVAN Infinity GT8 + battery bars
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(28.dp),
            color = cs.surface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 18.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                AnimatedEarbudsCase(
                    isOpen = state.connected,
                    isConnecting = state.connecting,
                    size = 216.dp
                )

                Text(
                    text = state.deviceName,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = cs.onSurface
                )
                Spacer(Modifier.height(3.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (state.connecting) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(13.dp),
                            strokeWidth = 1.8.dp,
                            color = cs.secondary
                        )
                        Spacer(Modifier.width(6.dp))
                    }
                    Text(
                        text = when {
                            state.connected -> "${stringResource(R.string.status_connected)} · ${state.statusDetail ?: "Active"}"
                            state.connecting -> state.statusDetail ?: stringResource(R.string.status_connecting)
                            else -> stringResource(R.string.status_disconnected)
                        },
                        fontSize = 12.sp,
                        color = if (state.connected) BatteryGreen else cs.onSurfaceVariant
                    )
                }

                if (state.connecting) {
                    Spacer(Modifier.height(10.dp))
                    LinearProgressIndicator(
                        modifier = Modifier
                            .fillMaxWidth(0.7f)
                            .height(3.dp)
                            .clip(RoundedCornerShape(4.dp)),
                        color = cs.secondary,
                        trackColor = cs.surfaceVariant
                    )
                }

                Spacer(Modifier.height(16.dp))

                // Galaxy Buds-style thin horizontal battery bars
                Row(
                    horizontalArrangement = Arrangement.spacedBy(28.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    BatteryBarItem(stringResource(R.string.label_left), state.leftBattery)
                    if (state.caseBattery != null) {
                        BatteryBarItem(stringResource(R.string.label_case), state.caseBattery)
                    }
                    BatteryBarItem(stringResource(R.string.label_right), state.rightBattery)
                }

                Spacer(Modifier.height(16.dp))

                Button(
                    onClick = {
                        if (state.connected) onDisconnectClick()
                        else onConnectClick(state.deviceAddress)
                    },
                    enabled = !state.connecting,
                    shape = RoundedCornerShape(18.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (state.connected) cs.surfaceVariant else cs.secondary,
                        contentColor = if (state.connected) cs.onSurface else Color.White
                    ),
                    modifier = Modifier.fillMaxWidth(0.76f)
                ) {
                    Icon(
                        imageVector = if (state.connected) Icons.Rounded.BluetoothConnected else Icons.Rounded.Bluetooth,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = stringResource(
                            when {
                                state.connecting -> R.string.status_connecting
                                state.connected -> R.string.action_disconnect
                                else -> R.string.action_connect
                            }
                        ),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
        }

        // NOISE CONTROLS CARD — 3 circular connected nodes + Game Mode toggle
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(26.dp),
            color = cs.surface
        ) {
            Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 18.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.section_noise_control),
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = cs.onSurface
                    )
                    Icon(
                        Icons.Rounded.GraphicEq,
                        contentDescription = null,
                        tint = cs.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                }

                Spacer(Modifier.height(18.dp))

                NoiseNodesSelector(
                    selected = state.noiseMode,
                    enabled = state.connected,
                    onSelect = onSelectNoiseMode
                )

                Spacer(Modifier.height(18.dp))
                HorizontalDivider(color = cs.outline.copy(alpha = 0.45f))
                Spacer(Modifier.height(14.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Rounded.SportsEsports,
                            contentDescription = null,
                            tint = cs.onSurface,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(Modifier.width(10.dp))
                        Column {
                            Text(
                                text = stringResource(R.string.card_game_title),
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Medium,
                                color = cs.onSurface
                            )
                            Text(
                                text = stringResource(R.string.card_game_sub),
                                fontSize = 11.sp,
                                color = cs.onSurfaceVariant
                            )
                        }
                    }
                    Switch(
                        checked = state.gameMode,
                        onCheckedChange = onToggleGameMode,
                        enabled = state.connected
                    )
                }
            }
        }

        // EQUALIZER CARD — Galaxy Buds circular dial selector + button to full 10-band EQ
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(26.dp))
                .clickable(onClick = onOpenEq),
            shape = RoundedCornerShape(26.dp),
            color = cs.surface
        ) {
            Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 18.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.card_eq_title),
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = cs.onSurface
                    )
                    Icon(
                        Icons.Rounded.Tune,
                        contentDescription = null,
                        tint = cs.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                }
                Spacer(Modifier.height(14.dp))
                CircularEqDial(
                    selectedPresetId = state.eqPresetId,
                    onSelectPreset = { id ->
                        val bands = RcspProtocol.CAPTURED_EQ_VALUES[id] ?: state.eqBands.toIntArray()
                        onSelectEqPreset(id, bands)
                    }
                )
            }
        }

        // TOUCH CONTROLS & FIND EARBUDS
        SettingsNavCard(
            icon = Icons.Rounded.TouchApp,
            title = stringResource(R.string.card_touch_title),
            subtitle = stringResource(R.string.card_touch_sub),
            onClick = onOpenTouch
        )
        SettingsNavCard(
            icon = Icons.Rounded.LocationOn,
            title = stringResource(R.string.card_find_title),
            subtitle = stringResource(R.string.card_find_sub),
            onClick = onOpenFind
        )

        if (!hasOverlayPermission) {
            Text(
                text = stringResource(R.string.perm_overlay_hint),
                fontSize = 11.sp,
                color = cs.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 4.dp)
            )
        }
        Spacer(Modifier.height(24.dp))
    }

    if (showDevicePicker) {
        ModalBottomSheet(onDismissRequest = { showDevicePicker = false }) {
            Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp)) {
                Text(
                    text = "Pilih Perangkat Bluetooth",
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = cs.onSurface
                )
                Spacer(Modifier.height(12.dp))
                pairedDevices.forEach { (name, address) ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .clickable {
                                showDevicePicker = false
                                onConnectClick(address)
                            }
                            .padding(horizontal = 12.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(name, fontSize = 14.sp, fontWeight = FontWeight.Medium, color = cs.onSurface)
                            Text(address, fontSize = 11.sp, color = cs.onSurfaceVariant)
                        }
                        Icon(Icons.Rounded.Bluetooth, contentDescription = null, tint = cs.secondary)
                    }
                }
                Spacer(Modifier.height(20.dp))
            }
        }
    }
}

@Composable
private fun BatteryBarItem(label: String, percent: Int?) {
    val cs = MaterialTheme.colorScheme
    val barColor = when {
        percent == null -> cs.outline
        percent <= 20 -> BatteryRed
        percent <= 40 -> BatteryAmber
        else -> BatteryGreen
    }
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            modifier = Modifier
                .width(42.dp)
                .height(4.dp)
                .clip(RoundedCornerShape(4.dp))
                .background(cs.surfaceVariant)
        ) {
            if (percent != null) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(fraction = (percent / 100f).coerceIn(0.05f, 1f))
                        .height(4.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(barColor)
                )
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(
            text = "$label ${percent?.let { "$it%" } ?: "--"}",
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
            color = cs.onSurface
        )
    }
}

@Composable
private fun NoiseNodesSelector(
    selected: NoiseMode,
    enabled: Boolean,
    onSelect: (NoiseMode) -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val nodes = listOf(
        Triple(NoiseMode.ANC, Icons.Rounded.NoiseControlOff, R.string.mode_anc),
        Triple(NoiseMode.NORMAL, Icons.Rounded.RadioButtonChecked, R.string.mode_normal),
        Triple(NoiseMode.TRANSPARENCY, Icons.Rounded.Hearing, R.string.mode_transparency)
    )

    Box(modifier = Modifier.fillMaxWidth()) {
        // Horizontal connecting line behind circular icon nodes
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(46.dp)
                .padding(horizontal = 44.dp)
        ) {
            drawLine(
                color = cs.outline.copy(alpha = 0.6f),
                start = Offset(0f, size.height / 2f),
                end = Offset(size.width, size.height / 2f),
                strokeWidth = 3f,
                cap = StrokeCap.Round
            )
        }

        Row(modifier = Modifier.fillMaxWidth()) {
            nodes.forEach { (mode, icon, labelRes) ->
                val isSelected = selected == mode
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clickable { onSelect(mode) },
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Box(
                        modifier = Modifier
                            .size(46.dp)
                            .clip(CircleShape)
                            .background(
                                if (isSelected) cs.primary else cs.surfaceVariant
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            tint = if (isSelected) cs.onPrimary
                            else cs.onSurfaceVariant.copy(alpha = if (enabled) 1f else 0.55f),
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = stringResource(labelRes),
                        fontSize = 12.sp,
                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                        color = if (isSelected) cs.onSurface else cs.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                }
            }
        }
    }
}

@Composable
private fun CircularEqDial(
    selectedPresetId: Byte,
    onSelectPreset: (Byte) -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val quick = listOf(
        0x09.toByte() to R.string.eq_default,
        0x02.toByte() to R.string.eq_pop,
        0x03.toByte() to R.string.eq_rock,
        0x06.toByte() to R.string.eq_blues
    )
    val selectedIdx = quick.indexOfFirst { it.first == selectedPresetId }.coerceAtLeast(0)
    val anglesDeg = listOf(-135f, -45f, 45f, 135f)
    val activeAngle = anglesDeg[selectedIdx]

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(18.dp)) {
            DialLabel(quick[0], selectedPresetId == quick[0].first) { onSelectPreset(quick[0].first) }
            DialLabel(quick[3], selectedPresetId == quick[3].first) { onSelectPreset(quick[3].first) }
        }

        Box(contentAlignment = Alignment.Center, modifier = Modifier.size(104.dp)) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val r = size.minDimension / 2f - 10f
                val c = Offset(size.width / 2f, size.height / 2f)
                drawCircle(color = cs.surfaceVariant, radius = r, center = c, style = Stroke(width = 12f))
                drawCircle(color = cs.surface, radius = r - 10f, center = c)
                drawCircle(color = BudsBlue, radius = r - 16f, center = c, style = Stroke(width = 3.5f))

                val rad = activeAngle * PI / 180.0
                val dot = Offset(c.x + (r * cos(rad)).toFloat(), c.y + (r * sin(rad)).toFloat())
                drawCircle(color = BudsBlue, radius = 7.5f, center = dot)
                drawCircle(color = cs.surface, radius = 3.5f, center = dot)
            }
            Text(
                text = "EQ",
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                color = cs.onSurface
            )
        }

        Column(
            horizontalAlignment = Alignment.End,
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            DialLabel(quick[1], selectedPresetId == quick[1].first) { onSelectPreset(quick[1].first) }
            DialLabel(quick[2], selectedPresetId == quick[2].first) { onSelectPreset(quick[2].first) }
        }
    }
}

@Composable
private fun DialLabel(
    item: Pair<Byte, Int>,
    selected: Boolean,
    onClick: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    Text(
        text = stringResource(item.second),
        fontSize = 13.sp,
        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
        color = if (selected) BudsBlue else cs.onSurfaceVariant,
        modifier = Modifier.clickable(onClick = onClick)
    )
}

@Composable
private fun SettingsNavCard(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(22.dp),
        color = cs.surface
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(icon, contentDescription = null, tint = cs.onSurface)
                Spacer(Modifier.width(12.dp))
                Column {
                    Text(title, fontSize = 14.sp, fontWeight = FontWeight.Medium, color = cs.onSurface)
                    Text(subtitle, fontSize = 11.sp, color = cs.onSurfaceVariant)
                }
            }
            Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = cs.onSurfaceVariant)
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
    val cs = MaterialTheme.colorScheme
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
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                color = cs.onSurfaceVariant,
                modifier = Modifier.padding(top = 12.dp, bottom = 6.dp, start = 4.dp)
            )
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(22.dp),
                color = cs.surface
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
                                Text(stringResource(sideRes), fontSize = 14.sp, color = cs.onSurface)
                                Text(
                                    text = stringResource(actionLabelRes(current)),
                                    fontSize = 13.sp,
                                    color = cs.onSurfaceVariant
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
                        Text(stringResource(actionLabelRes(action)), fontSize = 15.sp, color = cs.onSurface)
                        RadioButton(selected = current == action, onClick = {
                            onSetTouchAction(side, gesture, action)
                            editingTarget = null
                        })
                    }
                }
                if (pairedDevices.size > 1 && !state.connected) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = "Pilih perangkat lain",
                        fontSize = 12.sp,
                        color = cs.secondary,
                        modifier = Modifier.clickable { showDevicePicker = true }
                    )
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
    val cs = MaterialTheme.colorScheme
    val presets = listOf(
        Triple(0x09.toByte(), R.string.eq_default, RcspProtocol.CAPTURED_EQ_VALUES[0x09]!!),
        Triple(0x01.toByte(), R.string.eq_classic, RcspProtocol.CAPTURED_EQ_VALUES[0x01]!!),
        Triple(0x02.toByte(), R.string.eq_pop, RcspProtocol.CAPTURED_EQ_VALUES[0x02]!!),
        Triple(0x03.toByte(), R.string.eq_rock, RcspProtocol.CAPTURED_EQ_VALUES[0x03]!!),
        Triple(0x04.toByte(), R.string.eq_jazz, RcspProtocol.CAPTURED_EQ_VALUES[0x04]!!),
        Triple(0x05.toByte(), R.string.eq_country, RcspProtocol.CAPTURED_EQ_VALUES[0x05]!!),
        Triple(0x06.toByte(), R.string.eq_blues, RcspProtocol.CAPTURED_EQ_VALUES[0x06]!!),
        Triple(0x08.toByte(), R.string.eq_classic_alt, RcspProtocol.CAPTURED_EQ_VALUES[0x08]!!),
        Triple(0x07.toByte(), R.string.eq_custom, state.eqBands.toIntArray())
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp)
    ) {
        SubHeader(title = stringResource(R.string.card_eq_title), onBack = onBack)
        Spacer(Modifier.height(12.dp))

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
            shape = RoundedCornerShape(24.dp),
            color = cs.surface
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(stringResource(R.string.eq_custom), fontWeight = FontWeight.SemiBold, color = cs.onSurface)
                    Text(
                        text = stringResource(R.string.eq_reset),
                        color = BudsBlue,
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
                        Text(freq, modifier = Modifier.width(38.dp), fontSize = 12.sp, color = cs.onSurfaceVariant)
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
                            color = cs.onSurface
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
    val cs = MaterialTheme.colorScheme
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
                .size(116.dp)
                .clip(CircleShape)
                .background(if (state.findPlaying) BudsBlue else cs.primary)
                .clickable(onClick = onTogglePlay),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = if (state.findPlaying) Icons.Rounded.Stop else Icons.Rounded.PlayArrow,
                contentDescription = null,
                tint = if (state.findPlaying) Color.White else cs.onPrimary,
                modifier = Modifier.size(56.dp)
            )
        }
        Spacer(Modifier.height(20.dp))
        Text(
            text = stringResource(if (state.findPlaying) R.string.find_stop else R.string.find_play),
            fontSize = 18.sp,
            fontWeight = FontWeight.SemiBold,
            color = cs.onBackground
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = stringResource(R.string.card_find_sub),
            fontSize = 13.sp,
            color = cs.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.weight(1.3f))
    }
}

@Composable
private fun SubHeader(title: String, onBack: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(onClick = onBack) {
            Icon(
                Icons.AutoMirrored.Rounded.ArrowBack,
                contentDescription = stringResource(R.string.action_back),
                tint = cs.onBackground
            )
        }
        Text(title, fontSize = 18.sp, fontWeight = FontWeight.SemiBold, color = cs.onBackground)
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

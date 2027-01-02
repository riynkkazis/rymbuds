package com.vivan.gt8.service

import android.app.Service
import android.content.Intent
import android.graphics.PixelFormat
import android.os.IBinder
import android.provider.Settings
import android.view.Gravity
import android.view.WindowManager
import androidx.compose.foundation.background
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
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.vivan.gt8.MainActivity
import com.vivan.gt8.R
import com.vivan.gt8.VivanApp
import com.vivan.gt8.protocol.BudsUiState
import com.vivan.gt8.protocol.RcspProtocol.NoiseMode
import com.vivan.gt8.ui.components.AnimatedEarbudsCase
import com.vivan.gt8.ui.theme.BatteryAmber
import com.vivan.gt8.ui.theme.BatteryGreen
import com.vivan.gt8.ui.theme.BatteryRed
import com.vivan.gt8.ui.theme.VivanGt8Theme

/**
 * Galaxy Buds-style floating popup shown OUTSIDE the app on Bluetooth connect.
 * Reflects REAL connection state: closed + radar while connecting, opens & floats when connected.
 */
class BudsOverlayService : Service(), LifecycleOwner, SavedStateRegistryOwner {

    private val lifecycleRegistry = LifecycleRegistry(this)
    private val savedStateController = SavedStateRegistryController.create(this)
    override val lifecycle: Lifecycle get() = lifecycleRegistry
    override val savedStateRegistry: SavedStateRegistry get() = savedStateController.savedStateRegistry

    private var windowManager: WindowManager? = null
    private var overlayView: ComposeView? = null

    override fun onCreate() {
        super.onCreate()
        savedStateController.performRestore(null)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_CREATE)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_START)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_RESUME)

        if (!Settings.canDrawOverlays(this)) {
            stopSelf()
            return
        }
        showOverlay()
    }

    override fun onDestroy() {
        overlayView?.let { runCatching { windowManager?.removeView(it) } }
        overlayView = null
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_PAUSE)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_STOP)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_DESTROY)
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun showOverlay() {
        val wm = getSystemService(WINDOW_SERVICE) as WindowManager
        windowManager = wm
        val client = (application as VivanApp).budsClient

        val view = ComposeView(this).apply {
            setViewTreeLifecycleOwner(this@BudsOverlayService)
            setViewTreeSavedStateRegistryOwner(this@BudsOverlayService)
            setContent {
                val state by client.state.collectAsState()
                VivanGt8Theme {
                    OverlayPopupCard(
                        state = state,
                        onSelectNoise = { client.setNoiseMode(it) },
                        onOpenApp = {
                            startActivity(
                                Intent(this@BudsOverlayService, MainActivity::class.java).apply {
                                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                                }
                            )
                            stopSelf()
                        },
                        onClose = { stopSelf() }
                    )
                }
            }
        }

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
            y = 48
        }

        overlayView = view
        wm.addView(view, params)
    }
}

@Composable
private fun OverlayPopupCard(
    state: BudsUiState,
    onSelectNoise: (NoiseMode) -> Unit,
    onOpenApp: () -> Unit,
    onClose: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
    ) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(30.dp),
            color = cs.surface,
            shadowElevation = 20.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 18.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column {
                        Text(
                            text = state.deviceName,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = cs.onSurface
                        )
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (state.connecting) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(12.dp),
                                    strokeWidth = 1.6.dp,
                                    color = cs.secondary
                                )
                                Spacer(Modifier.width(6.dp))
                            }
                            Text(
                                text = when {
                                    state.connected -> stringResource(R.string.status_connected)
                                    state.connecting -> stringResource(R.string.status_connecting)
                                    else -> state.errorMessage ?: stringResource(R.string.status_disconnected)
                                },
                                fontSize = 12.sp,
                                color = if (state.errorMessage != null && !state.connected) BatteryRed else cs.onSurfaceVariant
                            )
                        }
                    }
                    IconButton(onClick = onClose, modifier = Modifier.size(32.dp)) {
                        Icon(
                            Icons.Rounded.Close,
                            contentDescription = stringResource(R.string.action_close),
                            tint = cs.onSurfaceVariant
                        )
                    }
                }

                AnimatedEarbudsCase(
                    isOpen = state.connected,
                    isConnecting = state.connecting,
                    size = 176.dp
                )

                // Thin Galaxy Buds-style battery bars
                Row(
                    horizontalArrangement = Arrangement.spacedBy(24.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OverlayBatteryBar(stringResource(R.string.label_left), state.leftBattery)
                    if (state.caseBattery != null) {
                        OverlayBatteryBar(stringResource(R.string.label_case), state.caseBattery)
                    }
                    OverlayBatteryBar(stringResource(R.string.label_right), state.rightBattery)
                }

                Spacer(Modifier.height(14.dp))

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(20.dp))
                        .background(cs.surfaceVariant)
                        .padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    listOf(
                        NoiseMode.ANC to R.string.mode_anc,
                        NoiseMode.NORMAL to R.string.mode_normal,
                        NoiseMode.TRANSPARENCY to R.string.mode_transparency
                    ).forEach { (mode, labelRes) ->
                        val selected = state.noiseMode == mode && state.connected
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(16.dp))
                                .background(if (selected) cs.primary else Color.Transparent)
                                .clickable(enabled = state.connected) { onSelectNoise(mode) }
                                .padding(vertical = 8.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = stringResource(labelRes),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                                color = if (selected) cs.onPrimary
                                else cs.onSurface.copy(alpha = if (state.connected) 1f else 0.45f)
                            )
                        }
                    }
                }

                Spacer(Modifier.height(12.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(16.dp))
                            .background(cs.surfaceVariant)
                            .clickable(onClick = onOpenApp)
                            .padding(vertical = 10.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = stringResource(R.string.action_open_app),
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            color = cs.onSurface
                        )
                    }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(16.dp))
                            .background(cs.primary)
                            .clickable(onClick = onClose)
                            .padding(vertical = 10.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = stringResource(R.string.action_close),
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            color = cs.onPrimary
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun OverlayBatteryBar(label: String, percent: Int?) {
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
                .width(38.dp)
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
        Spacer(Modifier.height(4.dp))
        Text(
            text = "$label ${percent?.let { "$it%" } ?: "--"}",
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            color = cs.onSurface
        )
    }
}

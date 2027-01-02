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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
import com.vivan.gt8.ui.theme.InkPrimary
import com.vivan.gt8.ui.theme.InkSecondary
import com.vivan.gt8.ui.theme.PillInactive
import com.vivan.gt8.ui.theme.VivanGt8Theme
import kotlinx.coroutines.delay

/**
 * Floating bottom-card popup rendered OUTSIDE the app using WindowManager.
 * Plays the exact same procedural AnimatedEarbudsCase animation:
 * starts closed, then opens and floats both earbuds out.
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
        overlayView?.let {
            runCatching { windowManager?.removeView(it) }
        }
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
    // Starts closed briefly so the user sees the lid open & earbuds float out
    var animateOpen by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        delay(220)
        animateOpen = true
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
    ) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(30.dp),
            color = Color.White,
            shadowElevation = 18.dp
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
                            color = InkPrimary
                        )
                        Text(
                            text = stringResource(
                                if (state.connected) R.string.status_connected else R.string.status_preview
                            ),
                            fontSize = 12.sp,
                            color = InkSecondary
                        )
                    }
                    IconButton(onClick = onClose, modifier = Modifier.size(32.dp)) {
                        Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.action_close))
                    }
                }

                AnimatedEarbudsCase(
                    isOpen = animateOpen,
                    size = 168.dp
                )

                Row(
                    horizontalArrangement = Arrangement.spacedBy(28.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OverlayBatteryChip(
                        side = stringResource(R.string.label_left),
                        percent = state.leftBattery
                    )
                    OverlayBatteryChip(
                        side = stringResource(R.string.label_right),
                        percent = state.rightBattery
                    )
                }

                Spacer(Modifier.height(14.dp))

                // Quick noise mode toggle row
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(20.dp))
                        .background(PillInactive)
                        .padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    listOf(
                        NoiseMode.TRANSPARENCY to R.string.mode_transparency,
                        NoiseMode.NORMAL to R.string.mode_normal,
                        NoiseMode.ANC to R.string.mode_anc
                    ).forEach { (mode, labelRes) ->
                        val selected = state.noiseMode == mode
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(16.dp))
                                .background(if (selected) InkPrimary else Color.Transparent)
                                .clickable { onSelectNoise(mode) }
                                .padding(vertical = 8.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = stringResource(labelRes),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                                color = if (selected) Color.White else InkPrimary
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
                            .background(PillInactive)
                            .clickable(onClick = onOpenApp)
                            .padding(vertical = 10.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = stringResource(R.string.action_open_app),
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            color = InkPrimary
                        )
                    }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(16.dp))
                            .background(InkPrimary)
                            .clickable(onClick = onClose)
                            .padding(vertical = 10.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = stringResource(R.string.action_close),
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            color = Color.White
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun OverlayBatteryChip(side: String, percent: Int?) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(26.dp)
                .clip(CircleShape)
                .background(PillInactive),
            contentAlignment = Alignment.Center
        ) {
            Text(side, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = InkPrimary)
        }
        Spacer(Modifier.width(6.dp))
        Text(
            text = percent?.let { "$it%" } ?: stringResource(R.string.label_battery_unknown),
            fontSize = 14.sp,
            fontWeight = FontWeight.Medium,
            color = InkPrimary
        )
    }
}

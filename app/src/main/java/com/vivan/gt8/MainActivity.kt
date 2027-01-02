package com.vivan.gt8

import android.Manifest
import android.bluetooth.BluetoothAdapter
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import com.vivan.gt8.service.BudsControlService
import com.vivan.gt8.service.BudsOverlayService
import com.vivan.gt8.ui.screens.HomeScreen
import com.vivan.gt8.ui.theme.VivanGt8Theme

class MainActivity : ComponentActivity() {

    private var hasOverlayPermission by mutableStateOf(false)

    private var pendingDeviceAddress: String? = null

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { }

    private val enableBtLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == RESULT_OK) {
            val client = (application as VivanApp).budsClient
            client.connectPairedDevice(pendingDeviceAddress)
            pendingDeviceAddress = null
            startControlNotification()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        requestRuntimePermissions()
        hasOverlayPermission = Settings.canDrawOverlays(this)

        val client = (application as VivanApp).budsClient

        setContent {
            val state by client.state.collectAsState()
            VivanGt8Theme {
                HomeScreen(
                    state = state,
                    hasOverlayPermission = hasOverlayPermission,
                    pairedDevices = client.getPairedDevices(),
                    onConnectClick = { address ->
                        if (!client.isBluetoothEnabled()) {
                            pendingDeviceAddress = address
                            enableBtLauncher.launch(Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE))
                        } else {
                            client.connectPairedDevice(address)
                            startControlNotification()
                        }
                    },
                    onDisconnectClick = {
                        client.disconnect()
                        stopService(Intent(this, BudsControlService::class.java))
                    },
                    onRefreshBattery = { client.refreshBattery() },
                    onShowPopup = {
                        if (Settings.canDrawOverlays(this)) {
                            startService(Intent(this, BudsOverlayService::class.java))
                        }
                    },
                    onRequestOverlayPermission = {
                        startActivity(
                            Intent(
                                Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                Uri.parse("package:$packageName")
                            )
                        )
                    },
                    onDismissError = { client.clearError() },
                    onSelectNoiseMode = { client.setNoiseMode(it) },
                    onToggleGameMode = { client.setGameMode(it) },
                    onSetFindPlaying = { client.setFindEarbuds(it) },
                    onSetTouchAction = { side, gesture, action ->
                        client.setTouchControl(side, gesture, action)
                    },
                    onSelectEqPreset = { id, bands -> client.setEqPreset(id, bands) },
                    onChangeEqBand = { idx, value -> client.setEqBand(idx, value) }
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        hasOverlayPermission = Settings.canDrawOverlays(this)
    }

    private fun startControlNotification() {
        ContextCompat.startForegroundService(
            this,
            Intent(this, BudsControlService::class.java)
        )
    }

    private fun requestRuntimePermissions() {
        val perms = buildList {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                add(Manifest.permission.BLUETOOTH_CONNECT)
                add(Manifest.permission.BLUETOOTH_SCAN)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                add(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
        if (perms.isNotEmpty()) {
            permissionLauncher.launch(perms.toTypedArray())
        }
    }
}

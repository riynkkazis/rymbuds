package com.vivan.gt8.service

import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.core.content.ContextCompat
import com.vivan.gt8.VivanApp

class BluetoothEventReceiver : BroadcastReceiver() {

    @SuppressLint("MissingPermission")
    override fun onReceive(context: Context, intent: Intent) {
        val device = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java)
        } else {
            @Suppress("DEPRECATION")
            intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE)
        } ?: return

        val name = device.name ?: return
        if (!name.contains("VIVAN", ignoreCase = true)) return

        val client = (context.applicationContext as VivanApp).budsClient

        when (intent.action) {
            BluetoothDevice.ACTION_ACL_CONNECTED -> {
                client.connectPairedDevice()
                ContextCompat.startForegroundService(
                    context,
                    Intent(context, BudsControlService::class.java)
                )
                if (Settings.canDrawOverlays(context)) {
                    context.startService(Intent(context, BudsOverlayService::class.java))
                }
            }

            BluetoothDevice.ACTION_ACL_DISCONNECTED -> {
                client.disconnect()
                context.stopService(Intent(context, BudsOverlayService::class.java))
                context.stopService(Intent(context, BudsControlService::class.java))
            }
        }
    }
}

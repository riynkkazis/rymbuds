package com.vivan.gt8.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.vivan.gt8.MainActivity
import com.vivan.gt8.R
import com.vivan.gt8.VivanApp
import com.vivan.gt8.protocol.BudsUiState
import com.vivan.gt8.protocol.RcspProtocol.NoiseMode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

/**
 * Persistent foreground notification with live L/R battery and quick action controls:
 * Normal, ANC, Transparency, and Game Mode toggle.
 */
class BudsControlService : Service() {

    companion object {
        const val CHANNEL_ID = "gt8_control_channel"
        const val NOTIF_ID = 1001

        const val ACTION_MODE_NORMAL = "com.vivan.gt8.ACTION_NORMAL"
        const val ACTION_MODE_ANC = "com.vivan.gt8.ACTION_ANC"
        const val ACTION_MODE_TRANSPARENCY = "com.vivan.gt8.ACTION_TRANSPARENCY"
        const val ACTION_TOGGLE_GAME = "com.vivan.gt8.ACTION_TOGGLE_GAME"
        const val ACTION_STOP = "com.vivan.gt8.ACTION_STOP"
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    override fun onCreate() {
        super.onCreate()
        createChannel()
        val client = (application as VivanApp).budsClient
        startForeground(NOTIF_ID, buildNotification(client.state.value))
        scope.launch {
            client.state.collectLatest { state ->
                val nm = getSystemService(NotificationManager::class.java)
                nm.notify(NOTIF_ID, buildNotification(state))
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val client = (application as VivanApp).budsClient
        when (intent?.action) {
            ACTION_MODE_NORMAL -> client.setNoiseMode(NoiseMode.NORMAL)
            ACTION_MODE_ANC -> client.setNoiseMode(NoiseMode.ANC)
            ACTION_MODE_TRANSPARENCY -> client.setNoiseMode(NoiseMode.TRANSPARENCY)
            ACTION_TOGGLE_GAME -> client.setGameMode(!client.state.value.gameMode)
            ACTION_STOP -> {
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
            }
        }
        return START_STICKY
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun buildNotification(state: BudsUiState): Notification {
        val openIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val lText = state.leftBattery?.let { "$it%" } ?: getString(R.string.label_battery_unknown)
        val rText = state.rightBattery?.let { "$it%" } ?: getString(R.string.label_battery_unknown)
        val batText = state.caseBattery?.let {
            getString(R.string.battery_format_case, lText, "$it%", rText)
        } ?: getString(R.string.battery_format, lText, rText)
        val modeLabel = when (state.noiseMode) {
            NoiseMode.NORMAL -> getString(R.string.mode_normal)
            NoiseMode.ANC -> getString(R.string.mode_anc)
            NoiseMode.TRANSPARENCY -> getString(R.string.mode_transparency)
        }
        val gameSuffix = if (state.gameMode) " · ${getString(R.string.card_game_title)}" else ""

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_earbuds)
            .setContentTitle(state.deviceName)
            .setContentText("$batText  ·  $modeLabel$gameSuffix")
            .setContentIntent(openIntent)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .addAction(0, getString(R.string.mode_normal), serviceAction(ACTION_MODE_NORMAL, 1))
            .addAction(0, getString(R.string.mode_anc), serviceAction(ACTION_MODE_ANC, 2))
            .addAction(
                0,
                getString(R.string.mode_transparency),
                serviceAction(ACTION_MODE_TRANSPARENCY, 3)
            )
            .addAction(
                0,
                "${getString(R.string.notif_game_short)}: ${
                    getString(if (state.gameMode) R.string.game_on else R.string.game_off)
                }",
                serviceAction(ACTION_TOGGLE_GAME, 4)
            )
            .build()
    }

    private fun serviceAction(action: String, requestCode: Int): PendingIntent {
        val intent = Intent(this, BudsControlService::class.java).setAction(action)
        return PendingIntent.getService(
            this,
            requestCode,
            intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
    }

    private fun createChannel() {
        val channel = NotificationChannel(
            CHANNEL_ID,
            getString(R.string.notif_channel_name),
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = getString(R.string.notif_channel_desc)
            setShowBadge(false)
        }
        getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
    }
}

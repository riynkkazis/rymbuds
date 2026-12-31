package com.rymbuds.app.diagnostics

import android.Manifest
import android.bluetooth.BluetoothManager
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.media.audiofx.Equalizer
import android.os.Build
import android.speech.SpeechRecognizer
import androidx.core.content.ContextCompat
import com.rymbuds.app.BuildConfig
import com.rymbuds.app.data.RymbudsState
import java.net.URLEncoder
import java.nio.charset.StandardCharsets

enum class CheckStatus(val label: String) {
    OK("OK"),
    WARNING("PERINGATAN"),
    ERROR("MASALAH")
}

data class DiagnosticCheck(
    val title: String,
    val status: CheckStatus,
    val detail: String,
    val suggestion: String? = null
)

object DiagnosticsRunner {

    fun runAllChecks(context: Context, state: RymbudsState): List<DiagnosticCheck> {
        val checks = mutableListOf<DiagnosticCheck>()

        // 1. Bluetooth Adapter
        val btManager = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
        val adapter = btManager?.adapter
        when {
            adapter == null -> checks += DiagnosticCheck(
                "Hardware Bluetooth",
                CheckStatus.ERROR,
                "Perangkat tidak memiliki adapter Bluetooth.",
                "Aplikasi membutuhkan Bluetooth untuk terhubung ke HTC NE40."
            )
            !adapter.isEnabled -> checks += DiagnosticCheck(
                "Status Bluetooth",
                CheckStatus.ERROR,
                "Bluetooth sedang mati (OFF).",
                "Nyalakan Bluetooth di pengaturan perangkat Anda."
            )
            else -> checks += DiagnosticCheck(
                "Status Bluetooth",
                CheckStatus.OK,
                "Bluetooth aktif dan siap memindai."
            )
        }

        // 2. Bluetooth Permissions
        val hasBtPerm = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_SCAN) == PackageManager.PERMISSION_GRANTED
        } else {
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        }
        checks += if (hasBtPerm) {
            DiagnosticCheck("Izin Bluetooth / Scan", CheckStatus.OK, "Semua izin Bluetooth telah diberikan.")
        } else {
            DiagnosticCheck(
                "Izin Bluetooth / Scan",
                CheckStatus.ERROR,
                "Izin scan/koneksi Bluetooth belum diizinkan.",
                "Berikan izin Nearby Devices / Bluetooth di Pengaturan Aplikasi."
            )
        }

        // 3. Microphone Permission (for AI Translate)
        val hasMic = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        checks += if (hasMic) {
            DiagnosticCheck("Izin Mikrofon", CheckStatus.OK, "Siap digunakan untuk AI Real-Time Translate.")
        } else {
            DiagnosticCheck(
                "Izin Mikrofon",
                CheckStatus.WARNING,
                "Izin mikrofon belum diaktifkan.",
                "Fitur AI Translate membutuhkan izin RECORD_AUDIO."
            )
        }

        // 4. Connection Status
        checks += when {
            state.isDemoMode -> DiagnosticCheck(
                "Koneksi HTC NE40",
                CheckStatus.WARNING,
                "Saat ini dalam Mode Demo (simulasi).",
                "Matikan Mode Demo untuk menguji koneksi asli ke HTC NE40."
            )
            state.isConnected -> DiagnosticCheck(
                "Koneksi HTC NE40",
                CheckStatus.OK,
                "Terhubung ke ${state.connectedDeviceName} (${state.connectedDeviceAddress})."
            )
            else -> DiagnosticCheck(
                "Koneksi HTC NE40",
                CheckStatus.WARNING,
                "Headset HTC NE40 belum terhubung.",
                "Buka case HTC NE40, pairing di Bluetooth HP, lalu hubungkan di tab Perangkat."
            )
        }

        // 5. AudioEffect Equalizer availability
        val eqOk = runCatching {
            val eq = Equalizer(0, 0)
            eq.release()
            true
        }.getOrDefault(false)
        checks += if (eqOk) {
            DiagnosticCheck("AudioEffect Equalizer", CheckStatus.OK, "Engine EQ Android aktif.")
        } else {
            DiagnosticCheck(
                "AudioEffect Equalizer",
                CheckStatus.WARNING,
                "AudioEffect session 0 ditolak oleh ROM perangkat.",
                "Beberapa perangkat Android membatasi EQ global; coba putar musik terlebih dahulu."
            )
        }

        // 6. SpeechRecognizer availability
        val speechOk = SpeechRecognizer.isRecognitionAvailable(context)
        checks += if (speechOk) {
            DiagnosticCheck("Mesin Speech-to-Text", CheckStatus.OK, "SpeechRecognizer tersedia.")
        } else {
            DiagnosticCheck(
                "Mesin Speech-to-Text",
                CheckStatus.WARNING,
                "SpeechRecognizer tidak tersedia di perangkat ini.",
                "Pasang atau aktifkan Google Speech Services."
            )
        }

        // 7. Audio Volume
        val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val curVol = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
        val maxVol = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
        checks += if (curVol == 0) {
            DiagnosticCheck(
                "Volume Media",
                CheckStatus.WARNING,
                "Volume media sedang 0 / mute.",
                "Naikkan volume media jika audio atau Find Earbuds tidak terdengar."
            )
        } else {
            DiagnosticCheck("Volume Media", CheckStatus.OK, "Level volume $curVol / $maxVol.")
        }

        // 7b. Active Audio Output Route (BT vs Phone Speaker)
        val btOut = audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS).firstOrNull { dev ->
            dev.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP ||
                (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                    (dev.type == AudioDeviceInfo.TYPE_BLE_HEADSET || dev.type == AudioDeviceInfo.TYPE_BLE_SPEAKER))
        }
        checks += if (btOut != null) {
            DiagnosticCheck(
                "Rute Output Audio",
                CheckStatus.OK,
                "Audio & Find Earbuds diarahkan ke Bluetooth (${btOut.productName})."
            )
        } else {
            DiagnosticCheck(
                "Rute Output Audio",
                CheckStatus.WARNING,
                "Saat ini memakai Speaker HP (tidak ada output audio Bluetooth aktif).",
                "Find My Earbuds diblokir sementara agar tidak bunyi di speaker HP."
            )
        }

        // 8. Previous Crash Check
        val lastCrash = ProblemLogRecorder.getLastCrash(context)
        if (lastCrash != null) {
            checks += DiagnosticCheck(
                "Riwayat Crash Terakhir",
                CheckStatus.ERROR,
                "Terdeteksi crash sebelumnya pada ${lastCrash.first}.",
                "Sertakan laporan ini ke GitHub Issue agar bisa segera diperbaiki."
            )
        } else {
            checks += DiagnosticCheck(
                "Stabilitas Aplikasi",
                CheckStatus.OK,
                "Tidak ada crash tercatat pada sesi sebelumnya."
            )
        }

        // 9. GATT Services check (when connected)
        if (state.isConnected && !state.isDemoMode && state.gattServices.isEmpty()) {
            checks += DiagnosticCheck(
                "BLE / GATT Services",
                CheckStatus.WARNING,
                "Belum ada GATT service yang terbaca dari perangkat.",
                "Coba hubungkan ulang dari tab Perangkat → Scan."
            )
        }

        return checks
    }

    fun buildMarkdownReport(
        context: Context,
        state: RymbudsState,
        checks: List<DiagnosticCheck>,
        category: String,
        userDescription: String
    ): String {
        val sb = StringBuilder()
        sb.appendLine("## rymbuds Problem Report")
        sb.appendLine()
        sb.appendLine("**Kategori:** $category")
        sb.appendLine("**Deskripsi Pengguna:**")
        sb.appendLine(if (userDescription.isBlank()) "_(tidak diisi)_" else userDescription.trim())
        sb.appendLine()
        sb.appendLine("### Informasi Perangkat")
        sb.appendLine("- **App:** rymbuds v${BuildConfig.VERSION_NAME} (code ${BuildConfig.VERSION_CODE})")
        sb.appendLine("- **Device:** ${Build.MANUFACTURER} ${Build.MODEL}")
        sb.appendLine("- **Android:** ${Build.VERSION.RELEASE} (SDK ${Build.VERSION.SDK_INT})")
        sb.appendLine("- **Koneksi:** ${if (state.isConnected) "Terhubung (${state.connectedDeviceName})" else "Terputus"} | Demo: ${state.isDemoMode}")
        sb.appendLine("- **Baterai:** L ${state.batteryLeft}% / Case ${state.batteryCase}% / R ${state.batteryRight}%")
        sb.appendLine("- **Noise / EQ / Game:** ${state.noiseMode.label} / ${state.eqPreset.label} / Game=${state.gameModeEnabled}")
        sb.appendLine()
        sb.appendLine("### Hasil Diagnostik Otomatis")
        checks.forEach { check ->
            val icon = when (check.status) {
                CheckStatus.OK -> "✅"
                CheckStatus.WARNING -> "⚠️"
                CheckStatus.ERROR -> "❌"
            }
            sb.appendLine("- $icon **${check.title}** (${check.status.label}): ${check.detail}")
            if (!check.suggestion.isNullOrBlank()) {
                sb.appendLine("  - _Saran: ${check.suggestion}_")
            }
        }

        if (state.gattServices.isNotEmpty()) {
            sb.appendLine()
            sb.appendLine("### BLE / GATT UUIDs")
            state.gattServices.forEach { svc ->
                sb.appendLine("- Service `${svc.uuid}`")
                svc.characteristics.forEach { ch ->
                    sb.appendLine("  - Char `${ch.uuid}` [${ch.properties}]")
                }
            }
        }

        if (state.classicUuids.isNotEmpty()) {
            sb.appendLine()
            sb.appendLine("### Classic BT / SDP UUIDs")
            state.classicUuids.forEach { uuid ->
                sb.appendLine("- `$uuid`")
            }
        }

        if (state.hwRegistersSummary.isNotEmpty()) {
            sb.appendLine()
            sb.appendLine("### NE40 Decoded Hardware Registers")
            sb.appendLine("- Nama Firmware: ${state.hwDeviceName.ifBlank { "-" }}")
            sb.appendLine("- Classic MAC: ${state.hwClassicMac.ifBlank { "-" }}")
            state.hwRegistersSummary.forEach { sb.appendLine("- `$it`") }
        }

        if (state.nonBatteryLog.isNotEmpty()) {
            sb.appendLine()
            sb.appendLine("### NE40 Non-Battery HITs (Protocol Probe)")
            sb.appendLine("```")
            state.nonBatteryLog.forEach { sb.appendLine(it) }
            sb.appendLine("```")
        }

        if (state.blePacketLog.isNotEmpty()) {
            sb.appendLine()
            sb.appendLine("### HTC NE40 BLE Hex Packet Log")
            sb.appendLine("```")
            state.blePacketLog.forEach { sb.appendLine(it) }
            sb.appendLine("```")
        }

        if (state.sppPacketLog.isNotEmpty()) {
            sb.appendLine()
            sb.appendLine("### RFCOMM SPP Probe Log")
            sb.appendLine("```")
            state.sppPacketLog.forEach { sb.appendLine(it) }
            sb.appendLine("```")
        }

        val lastCrash = ProblemLogRecorder.getLastCrash(context)
        if (lastCrash != null) {
            sb.appendLine()
            sb.appendLine("### Crash Log Terakhir (${lastCrash.first})")
            sb.appendLine("```")
            sb.appendLine(lastCrash.second.take(2000))
            sb.appendLine("```")
        }

        val logs = ProblemLogRecorder.getLogs().takeLast(25)
        if (logs.isNotEmpty()) {
            sb.appendLine()
            sb.appendLine("### Event Log Terbaru")
            sb.appendLine("```")
            logs.forEach { entry ->
                sb.appendLine("${entry.timestamp} [${entry.level}] ${entry.tag}: ${entry.message}")
            }
            sb.appendLine("```")
        }

        return sb.toString()
    }

    fun buildGitHubIssueUrl(
        repoSlug: String,
        title: String,
        markdownBody: String
    ): String {
        val cleanSlug = repoSlug.trim()
            .removePrefix("https://github.com/")
            .removePrefix("http://github.com/")
            .trim('/')
            .ifBlank { "OWNER/REPO" }

        // Trim body to keep URL within browser limits
        val safeBody = if (markdownBody.length > 3500) {
            markdownBody.take(3500) + "\n\n...(dipotong untuk URL; gunakan tombol Salin Laporan untuk log lengkap)"
        } else {
            markdownBody
        }

        val encTitle = URLEncoder.encode(title, StandardCharsets.UTF_8.toString())
        val encBody = URLEncoder.encode(safeBody, StandardCharsets.UTF_8.toString())
        return "https://github.com/$cleanSlug/issues/new?title=$encTitle&body=$encBody"
    }
}

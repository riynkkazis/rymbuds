package com.rymbuds.app.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rymbuds.app.data.RymbudsState
import com.rymbuds.app.diagnostics.CheckStatus
import com.rymbuds.app.diagnostics.DiagnosticsRunner
import com.rymbuds.app.diagnostics.ProblemLogRecorder
import com.rymbuds.app.ui.theme.*
import com.rymbuds.app.viewmodel.RymbudsViewModel

@Composable
fun ReportProblemScreen(
    state: RymbudsState,
    vm: RymbudsViewModel,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val categories = listOf(
        "Bluetooth / Koneksi",
        "Baterai",
        "Audio / Equalizer",
        "AI Translate",
        "Animasi / UI",
        "Crash / Error Lain"
    )

    var selectedCategory by remember { mutableStateOf(categories.first()) }
    var userDescription by remember { mutableStateOf("") }
    var githubRepo by remember { mutableStateOf(vm.getGithubRepo()) }
    var checks by remember { mutableStateOf(DiagnosticsRunner.runAllChecks(context, state)) }
    var refreshTick by remember { mutableIntStateOf(0) }

    val logs = remember(refreshTick) { ProblemLogRecorder.getLogs().takeLast(20) }
    val lastCrash = remember(refreshTick) { ProblemLogRecorder.getLastCrash(context) }

    val errorCount = checks.count { it.status == CheckStatus.ERROR }
    val warningCount = checks.count { it.status == CheckStatus.WARNING }

    val buildReport = {
        DiagnosticsRunner.buildMarkdownReport(
            context = context,
            state = state,
            checks = checks,
            category = selectedCategory,
            userDescription = userDescription
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Header
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            IconButton(onClick = onBack) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Kembali",
                    tint = TextPrimary
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Report a Problem",
                    color = TextPrimary,
                    fontSize = 21.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "Diagnostik otomatis, salin log, & kirim ke GitHub Issue",
                    color = TextSecondary,
                    fontSize = 11.sp
                )
            }
        }

        // Diagnostic Summary Card
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            color = if (errorCount > 0) Color(0xFF2A1215) else SurfaceCard,
            border = BorderStroke(1.dp, if (errorCount > 0) CrimsonPrimary else BorderSubtle)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = when {
                            errorCount > 0 -> "$errorCount Masalah Ditemukan"
                            warningCount > 0 -> "$warningCount Peringatan Terdeteksi"
                            else -> "Semua Sistem Normal"
                        },
                        color = if (errorCount > 0) CrimsonGlow else TextPrimary,
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp
                    )
                    Text(
                        text = "Total ${checks.size} pemeriksaan • ${logs.size} log event terbaru",
                        color = TextSecondary,
                        fontSize = 12.sp
                    )
                }
                Button(
                    onClick = {
                        checks = DiagnosticsRunner.runAllChecks(context, state)
                        refreshTick++
                        ProblemLogRecorder.info("Diagnostics", "Pemindaian ulang selesai")
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = CrimsonPrimary),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Scan", fontSize = 12.sp)
                }
            }
        }

        // Detected Issues / Checklist
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            color = SurfaceCard,
            border = BorderStroke(1.dp, BorderSubtle)
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Hasil Pemeriksaan Sistem",
                    color = TextPrimary,
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp
                )
                checks.forEach { item ->
                    val statusColor = when (item.status) {
                        CheckStatus.OK -> Color(0xFF4CAF50)
                        CheckStatus.WARNING -> Color(0xFFFFB300)
                        CheckStatus.ERROR -> CrimsonGlow
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Icon(
                            imageVector = when (item.status) {
                                CheckStatus.OK -> Icons.Default.CheckCircle
                                CheckStatus.WARNING -> Icons.Default.Warning
                                CheckStatus.ERROR -> Icons.Default.Error
                            },
                            contentDescription = null,
                            tint = statusColor,
                            modifier = Modifier.size(18.dp).padding(top = 2.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${item.title} (${item.status.label})",
                                color = TextPrimary,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(text = item.detail, color = TextSecondary, fontSize = 11.sp)
                            if (!item.suggestion.isNullOrBlank()) {
                                Text(
                                    text = "Saran: ${item.suggestion}",
                                    color = statusColor,
                                    fontSize = 11.sp
                                )
                            }
                        }
                    }
                }
            }
        }

        // Crash Trace Banner (if exists)
        if (lastCrash != null) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                color = Color(0xFF281214),
                border = BorderStroke(1.dp, CrimsonPrimary)
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Crash Log (${lastCrash.first})",
                            color = CrimsonGlow,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp
                        )
                        TextButton(onClick = {
                            ProblemLogRecorder.clearLastCrash(context)
                            refreshTick++
                            checks = DiagnosticsRunner.runAllChecks(context, state)
                        }) {
                            Text("Hapus", color = TextSecondary, fontSize = 11.sp)
                        }
                    }
                    Text(
                        text = lastCrash.second.take(400),
                        color = TextPrimary,
                        fontSize = 10.sp,
                        fontFamily = FontFamily.Monospace
                    )
                }
            }
        }

        // Form: Category, GitHub Repo, Description
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            color = SurfaceCard,
            border = BorderStroke(1.dp, BorderSubtle)
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("Detail Laporan", color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = 14.sp)

                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(categories) { cat ->
                        val selected = selectedCategory == cat
                        FilterChip(
                            selected = selected,
                            onClick = { selectedCategory = cat },
                            label = { Text(cat, fontSize = 11.sp) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = CrimsonSoft,
                                selectedLabelColor = CrimsonGlow
                            )
                        )
                    }
                }

                OutlinedTextField(
                    value = githubRepo,
                    onValueChange = {
                        githubRepo = it
                        vm.saveGithubRepo(it)
                    },
                    label = { Text("Repository GitHub (owner/repo)") },
                    placeholder = { Text("contoh: username/rymbuds") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = CrimsonPrimary,
                        unfocusedBorderColor = BorderSubtle,
                        focusedLabelColor = CrimsonGlow,
                        cursorColor = CrimsonGlow
                    )
                )

                OutlinedTextField(
                    value = userDescription,
                    onValueChange = { userDescription = it },
                    label = { Text("Jelaskan masalah yang terjadi") },
                    placeholder = { Text("Contoh: Saat dibuka setelah pairing, baterai tidak terbaca...") },
                    minLines = 3,
                    maxLines = 5,
                    modifier = Modifier.fillMaxWidth(),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = CrimsonPrimary,
                        unfocusedBorderColor = BorderSubtle,
                        focusedLabelColor = CrimsonGlow,
                        cursorColor = CrimsonGlow
                    )
                )
            }
        }

        // Action Buttons: Copy / Send to GitHub Issue / Share
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            OutlinedButton(
                onClick = {
                    val report = buildReport()
                    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    clipboard.setPrimaryClip(ClipData.newPlainText("rymbuds Report", report))
                    Toast.makeText(context, "Laporan Markdown disalin ke clipboard!", Toast.LENGTH_SHORT).show()
                },
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp),
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, CrimsonPrimary)
            ) {
                Icon(Icons.Default.ContentCopy, contentDescription = null, tint = CrimsonGlow, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Salin Laporan", color = TextPrimary, fontSize = 12.sp)
            }

            Button(
                onClick = {
                    val report = buildReport()
                    val title = "[Bug] $selectedCategory — rymbuds"
                    val url = DiagnosticsRunner.buildGitHubIssueUrl(githubRepo, title, report)
                    // Copy full report as backup automatically
                    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    clipboard.setPrimaryClip(ClipData.newPlainText("rymbuds Report", report))
                    runCatching {
                        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
                        context.startActivity(intent)
                    }.onFailure {
                        Toast.makeText(context, "Browser tidak ditemukan. Laporan sudah disalin!", Toast.LENGTH_SHORT).show()
                    }
                },
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp),
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(containerColor = CrimsonPrimary)
            ) {
                Icon(Icons.Default.BugReport, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Kirim ke Issue", fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
        }

        OutlinedButton(
            onClick = {
                val report = buildReport()
                val share = Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_SUBJECT, "[rymbuds] Report: $selectedCategory")
                    putExtra(Intent.EXTRA_TEXT, report)
                }
                context.startActivity(Intent.createChooser(share, "Bagikan Laporan Masalah"))
            },
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(12.dp),
            border = BorderStroke(1.dp, BorderSubtle)
        ) {
            Icon(Icons.Default.Share, contentDescription = null, tint = TextSecondary, modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text("Bagikan via WhatsApp / Email / App Lain", color = TextSecondary, fontSize = 12.sp)
        }

        // Event Logs Preview
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            color = SurfaceCard,
            border = BorderStroke(1.dp, BorderSubtle)
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Log Event Terbaru", color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    TextButton(onClick = {
                        ProblemLogRecorder.clearLogs()
                        refreshTick++
                    }) {
                        Text("Bersihkan", color = CrimsonGlow, fontSize = 11.sp)
                    }
                }
                if (logs.isEmpty()) {
                    Text("Belum ada log aktivitas.", color = TextSecondary, fontSize = 11.sp)
                } else {
                    logs.forEach { entry ->
                        Text(
                            text = "${entry.timestamp} [${entry.level}] ${entry.tag}: ${entry.message}",
                            color = if (entry.level == "ERROR") CrimsonGlow else TextSecondary,
                            fontSize = 10.sp,
                            fontFamily = FontFamily.Monospace
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))
    }
}

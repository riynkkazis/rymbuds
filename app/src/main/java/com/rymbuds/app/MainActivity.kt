package com.rymbuds.app

import android.Manifest
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.lifecycle.viewmodel.compose.viewModel
import com.rymbuds.app.ui.screens.*
import com.rymbuds.app.ui.theme.*
import com.rymbuds.app.viewmodel.RymbudsViewModel

private enum class RymTab(val label: String, val icon: ImageVector) {
    HOME("Beranda", Icons.Default.Headphones),
    AUDIO("EQ", Icons.Default.GraphicEq),
    CONTROLS("Kontrol", Icons.Default.TouchApp),
    TRANSLATE("Translate", Icons.Default.Translate),
    DEVICES("Perangkat", Icons.Default.Bluetooth)
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            RymbudsTheme {
                RymbudsApp()
            }
        }
    }
}

@Composable
private fun RymbudsApp(vm: RymbudsViewModel = viewModel()) {
    val state by vm.state.collectAsState()
    var selectedTab by remember { mutableStateOf(RymTab.HOME) }
    var showReportProblem by remember { mutableStateOf(false) }
    val snackbarHostState = remember { SnackbarHostState() }

    val btPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        if (results.values.any { it }) {
            vm.onPermissionsGranted()
        }
    }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) {}

    val requestBtPermissions = {
        val perms = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            arrayOf(
                Manifest.permission.BLUETOOTH_SCAN,
                Manifest.permission.BLUETOOTH_CONNECT
            )
        } else {
            arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)
        }
        btPermissionLauncher.launch(perms)
    }

    LaunchedEffect(Unit) {
        requestBtPermissions()
    }

    LaunchedEffect(state.statusBanner) {
        state.statusBanner?.let { msg ->
            snackbarHostState.showSnackbar(msg, duration = SnackbarDuration.Short)
            vm.clearBanner()
        }
    }

    Scaffold(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBg),
        containerColor = ObsidianBg,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        bottomBar = {
            if (!showReportProblem) {
                NavigationBar(
                    containerColor = SurfaceCard,
                    contentColor = TextPrimary
                ) {
                    RymTab.entries.forEach { tab ->
                        val selected = selectedTab == tab
                        NavigationBarItem(
                            selected = selected,
                            onClick = { selectedTab = tab },
                            icon = { Icon(tab.icon, contentDescription = tab.label) },
                            label = { Text(tab.label) },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = CrimsonGlow,
                                selectedTextColor = CrimsonGlow,
                                indicatorColor = CrimsonSoft,
                                unselectedIconColor = TextSecondary,
                                unselectedTextColor = TextSecondary
                            )
                        )
                    }
                }
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            if (showReportProblem) {
                ReportProblemScreen(
                    state = state,
                    vm = vm,
                    onBack = { showReportProblem = false }
                )
            } else {
                when (selectedTab) {
                    RymTab.HOME -> DashboardScreen(
                        state = state,
                        vm = vm,
                        onOpenBluetoothTab = { selectedTab = RymTab.DEVICES }
                    )
                    RymTab.AUDIO -> AudioScreen(state = state, vm = vm)
                    RymTab.CONTROLS -> ControlsScreen(state = state, vm = vm)
                    RymTab.TRANSLATE -> TranslateScreen(
                        state = state,
                        vm = vm,
                        onRequestMicPermission = {
                            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                        }
                    )
                    RymTab.DEVICES -> SettingsScreen(
                        state = state,
                        vm = vm,
                        onRequestBtPermission = requestBtPermissions,
                        onOpenReportProblem = { showReportProblem = true }
                    )
                }
            }
        }
    }
}

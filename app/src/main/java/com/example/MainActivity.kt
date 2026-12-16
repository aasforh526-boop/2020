package com.example

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Print
import androidx.compose.material.icons.outlined.ReceiptLong
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ui.MainViewModel
import com.example.ui.screens.HistoryScreen
import com.example.ui.screens.HomeDashboardScreen
import com.example.ui.screens.PrintersScreen
import com.example.ui.screens.QuickPrintScreen
import com.example.ui.theme.EmeraldSuccess
import com.example.ui.theme.RawPrintTheme

private enum class AppTab(
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val tag: String
) {
    HOME("الرئيسية", Icons.Filled.Home, Icons.Outlined.Home, "nav_home"),
    PRINTERS("الطابعات", Icons.Filled.Print, Icons.Outlined.Print, "nav_printers"),
    STUDIO("طباعة سريعة", Icons.Filled.ReceiptLong, Icons.Outlined.ReceiptLong, "nav_studio"),
    HISTORY("السجل", Icons.Filled.History, Icons.Outlined.History, "nav_history")
}

class MainActivity : ComponentActivity() {

    private val viewModel: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        viewModel.handleIncomingIntent(intent)

        setContent {
            RawPrintTheme {
                RawPrintRootApp(viewModel = viewModel)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        viewModel.handleIncomingIntent(intent)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RawPrintRootApp(viewModel: MainViewModel) {
    val context = LocalContext.current
    var currentTab by rememberSaveable { mutableStateOf(AppTab.HOME) }
    val snackbarHostState = remember { SnackbarHostState() }

    val printers by viewModel.printers.collectAsStateWithLifecycle()
    val defaultPrinter by viewModel.defaultPrinter.collectAsStateWithLifecycle()
    val logs by viewModel.logs.collectAsStateWithLifecycle()
    val bridgeSettings by viewModel.bridgeSettings.collectAsStateWithLifecycle()
    val bridgeRuntime by viewModel.bridgeRuntime.collectAsStateWithLifecycle()
    val pairedBtDevices by viewModel.pairedBtDevices.collectAsStateWithLifecycle()
    val usbDevices by viewModel.usbDevices.collectAsStateWithLifecycle()
    val isBusy by viewModel.isBusy.collectAsStateWithLifecycle()
    val snackbarMessage by viewModel.snackbarMessage.collectAsStateWithLifecycle()

    var hasNotifPermission by remember {
        mutableStateOf(
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.POST_NOTIFICATIONS
                ) == PackageManager.PERMISSION_GRANTED
            } else {
                true
            }
        )
    }

    var hasBtPermission by remember {
        mutableStateOf(viewModel.hasBluetoothPermission())
    }

    val notificationLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
        onResult = { granted ->
            hasNotifPermission = granted
            if (granted) {
                viewModel.showMessage("تم تفعيل إشعار الخدمة المستمرة")
            }
        }
    )

    val bluetoothLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions(),
        onResult = {
            hasBtPermission = viewModel.hasBluetoothPermission()
            viewModel.refreshHardwareDevices()
        }
    )

    LaunchedEffect(snackbarMessage) {
        snackbarMessage?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            viewModel.consumeSnackbar()
        }
    }

    if (currentTab != AppTab.HOME) {
        BackHandler {
            currentTab = AppTab.HOME
        }
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        topBar = {
            Column {
                CenterAlignedTopAppBar(
                    title = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = "RawPrint",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Surface(
                                color = if (bridgeRuntime.isRunning) {
                                    EmeraldSuccess.copy(alpha = 0.16f)
                                } else {
                                    MaterialTheme.colorScheme.surfaceVariant
                                },
                                shape = RoundedCornerShape(999.dp)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Bolt,
                                        contentDescription = null,
                                        tint = if (bridgeRuntime.isRunning) EmeraldSuccess else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Spacer(modifier = Modifier.width(2.dp))
                                    Text(
                                        text = if (bridgeRuntime.isRunning) "نشط" else "متوقف",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (bridgeRuntime.isRunning) EmeraldSuccess else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    },
                    colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
                        containerColor = MaterialTheme.colorScheme.background
                    )
                )
                if (isBusy) {
                    LinearProgressIndicator(modifier = Modifier.padding(horizontal = 0.dp))
                }
            }
        },
        bottomBar = {
            NavigationBar {
                AppTab.entries.forEach { tab ->
                    val selected = currentTab == tab
                    NavigationBarItem(
                        selected = selected,
                        onClick = { currentTab = tab },
                        icon = {
                            Icon(
                                imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                contentDescription = tab.label
                            )
                        },
                        label = { Text(tab.label, maxLines = 1) },
                        modifier = Modifier.testTag(tab.tag)
                    )
                }
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            when (currentTab) {
                AppTab.HOME -> {
                    HomeDashboardScreen(
                        defaultPrinter = defaultPrinter,
                        bridgeSettings = bridgeSettings,
                        bridgeRuntime = bridgeRuntime,
                        isBusy = isBusy,
                        onToggleService = viewModel::togglePersistentService,
                        onToggleAutoStart = viewModel::setAutoStartOnBoot,
                        onUpdatePorts = viewModel::updateBridgePorts,
                        onTestPrint = viewModel::printTestReceipt,
                        onOpenCashDrawer = viewModel::openCashDrawer,
                        onFeedAndCut = viewModel::feedAndCut,
                        onNavigateToPrinters = { currentTab = AppTab.PRINTERS },
                        onOpenSystemPrintSettings = {
                            runCatching {
                                context.startActivity(Intent(Settings.ACTION_PRINT_SETTINGS))
                            }.onFailure {
                                context.startActivity(Intent(Settings.ACTION_SETTINGS))
                            }
                        },
                        onOpenBatteryOptimizationSettings = {
                            runCatching {
                                context.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
                            }.onFailure {
                                context.startActivity(Intent(Settings.ACTION_SETTINGS))
                            }
                        },
                        onRequestNotificationPermission = {
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            }
                        },
                        hasNotificationPermission = hasNotifPermission
                    )
                }

                AppTab.PRINTERS -> {
                    PrintersScreen(
                        printers = printers,
                        pairedBtDevices = pairedBtDevices,
                        usbDevices = usbDevices,
                        hasBtPermission = hasBtPermission,
                        isBusy = isBusy,
                        onRequestBtPermission = {
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                                bluetoothLauncher.launch(
                                    arrayOf(
                                        Manifest.permission.BLUETOOTH_CONNECT,
                                        Manifest.permission.BLUETOOTH_SCAN
                                    )
                                )
                            } else {
                                bluetoothLauncher.launch(arrayOf(Manifest.permission.BLUETOOTH))
                            }
                        },
                        onOpenBluetoothSettings = {
                            runCatching {
                                context.startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS))
                            }
                        },
                        onRefreshDevices = {
                            hasBtPermission = viewModel.hasBluetoothPermission()
                            viewModel.refreshHardwareDevices()
                        },
                        onRequestUsbPermission = viewModel::requestUsbPermission,
                        onSavePrinter = viewModel::savePrinter,
                        onSetDefault = viewModel::setDefaultPrinter,
                        onDeletePrinter = viewModel::deletePrinter,
                        onTestConnection = viewModel::testConnection,
                        onPrintTest = viewModel::printTestReceipt
                    )
                }

                AppTab.STUDIO -> {
                    QuickPrintScreen(
                        defaultPrinter = defaultPrinter,
                        isBusy = isBusy,
                        decodeBitmapForPreview = viewModel::decodeBitmapForPreview,
                        onPrintText = viewModel::printText,
                        onPrintImage = viewModel::printImageUri,
                        onPrintPdf = { uri -> viewModel.printPdfUri(uri) },
                        onPrintQrOrBarcode = viewModel::printQrOrBarcode
                    )
                }

                AppTab.HISTORY -> {
                    HistoryScreen(
                        logs = logs,
                        onClearLogs = viewModel::clearLogs
                    )
                }
            }
        }
    }
}

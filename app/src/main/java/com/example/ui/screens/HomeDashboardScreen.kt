package com.example.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.Lan
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.PointOfSale
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.SettingsEthernet
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Usb
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.local.BridgeSettings
import com.example.data.model.ConnectionType
import com.example.data.model.PrinterProfile
import com.example.service.BridgeRuntimeState
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.EmeraldSuccess
import com.example.ui.theme.JetBrainsMonoFontFamily

@Composable
fun HomeDashboardScreen(
    defaultPrinter: PrinterProfile?,
    bridgeSettings: BridgeSettings,
    bridgeRuntime: BridgeRuntimeState,
    isBusy: Boolean,
    onToggleService: (Boolean) -> Unit,
    onToggleAutoStart: (Boolean) -> Unit,
    onUpdatePorts: (Int, Int) -> Unit,
    onTestPrint: (PrinterProfile) -> Unit,
    onOpenCashDrawer: (PrinterProfile) -> Unit,
    onFeedAndCut: (PrinterProfile) -> Unit,
    onNavigateToPrinters: () -> Unit,
    onOpenSystemPrintSettings: () -> Unit,
    onOpenBatteryOptimizationSettings: () -> Unit,
    onRequestNotificationPermission: () -> Unit,
    hasNotificationPermission: Boolean,
    modifier: Modifier = Modifier
) {
    var showPortsDialog by remember { mutableStateOf(false) }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 640.dp),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // 1. Always-On Hero Status Card
            item {
                AlwaysOnHeroCard(
                    bridgeRuntime = bridgeRuntime,
                    bridgeSettings = bridgeSettings,
                    onToggleService = onToggleService,
                    onEditPorts = { showPortsDialog = true }
                )
            }

            // Notification permission banner on Android 13+ if denied
            if (!hasNotificationPermission) {
                item {
                    Card(
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.tertiaryContainer
                        ),
                        shape = MaterialTheme.shapes.medium
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.NotificationsActive,
                                contentDescription = "تنبيه الإشعارات",
                                tint = MaterialTheme.colorScheme.onTertiaryContainer
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "فعّل إشعار الخدمة المستمر",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onTertiaryContainer
                                )
                                Text(
                                    text = "مطلوب لإبقاء جسر الطباعة نشطاً في الخلفية بدون توقف.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onTertiaryContainer
                                )
                            }
                            FilledTonalButton(
                                onClick = onRequestNotificationPermission,
                                modifier = Modifier.testTag("grant_notification_btn")
                            ) {
                                Text("تفعيل")
                            }
                        }
                    }
                }
            }

            // 2. Default Printer & Quick Hardware Actions
            item {
                ActivePrinterCard(
                    printer = defaultPrinter,
                    isBusy = isBusy,
                    onTestPrint = onTestPrint,
                    onOpenCashDrawer = onOpenCashDrawer,
                    onFeedAndCut = onFeedAndCut,
                    onNavigateToPrinters = onNavigateToPrinters
                )
            }

            // 3. System Integration & Always-On Checklist
            item {
                SystemIntegrationCard(
                    autoStartOnBoot = bridgeSettings.autoStartOnBoot,
                    onToggleAutoStart = onToggleAutoStart,
                    onOpenSystemPrintSettings = onOpenSystemPrintSettings,
                    onOpenBatteryOptimizationSettings = onOpenBatteryOptimizationSettings
                )
            }

            // 4. Developer / POS Endpoint Info Card
            item {
                PosBridgeGuideCard(bridgeSettings = bridgeSettings)
            }

            item { Spacer(modifier = Modifier.height(16.dp)) }
        }
    }

    if (showPortsDialog) {
        PortsConfigDialog(
            initialTcpPort = bridgeSettings.tcpPort,
            initialHttpPort = bridgeSettings.httpPort,
            onDismiss = { showPortsDialog = false },
            onSave = { tcp, http ->
                onUpdatePorts(tcp, http)
                showPortsDialog = false
            }
        )
    }
}

@Composable
private fun AlwaysOnHeroCard(
    bridgeRuntime: BridgeRuntimeState,
    bridgeSettings: BridgeSettings,
    onToggleService: (Boolean) -> Unit,
    onEditPorts: () -> Unit
) {
    val isRunning = bridgeRuntime.isRunning
    val badgeColor by animateColorAsState(
        targetValue = if (isRunning) EmeraldSuccess else AmberWarning,
        label = "service_status_color"
    )

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.large)
            .background(
                Brush.linearGradient(
                    colors = if (isRunning) {
                        listOf(Color(0xFF0B3B49), Color(0xFF105568), Color(0xFF0A4F48))
                    } else {
                        listOf(Color(0xFF2B3539), Color(0xFF1E2629))
                    }
                )
            )
            .padding(20.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(12.dp)
                            .clip(CircleShape)
                            .background(badgeColor)
                    )
                    Text(
                        text = if (isRunning) "الخدمة شغالة دائماً • مجاناً 100%" else "الخدمة متوقفة",
                        style = MaterialTheme.typography.titleMedium,
                        color = Color.White,
                        fontWeight = FontWeight.Bold
                    )
                }

                IconButton(
                    onClick = onEditPorts,
                    modifier = Modifier.testTag("edit_ports_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Tune,
                        contentDescription = "تعديل المنافذ",
                        tint = Color.White.copy(alpha = 0.85f)
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                EndpointPill(
                    icon = Icons.Default.SettingsEthernet,
                    label = "RAW TCP",
                    value = "127.0.0.1:${bridgeSettings.tcpPort}",
                    modifier = Modifier.weight(1f)
                )
                EndpointPill(
                    icon = Icons.Default.Lan,
                    label = "HTTP / WS",
                    value = "localhost:${bridgeSettings.httpPort}",
                    modifier = Modifier.weight(1f)
                )
            }

            if (bridgeRuntime.jobsProcessed > 0 || bridgeRuntime.lastActivity != null) {
                Text(
                    text = "عمليات الجسر: ${bridgeRuntime.jobsProcessed} • ${bridgeRuntime.lastActivity ?: ""}",
                    style = MaterialTheme.typography.labelMedium,
                    color = Color(0xFFB7ECE3)
                )
            }

            Button(
                onClick = { onToggleService(!isRunning) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("toggle_service_button"),
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (isRunning) Color.White.copy(alpha = 0.16f) else EmeraldSuccess,
                    contentColor = Color.White
                ),
                shape = RoundedCornerShape(14.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.PowerSettingsNew,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (isRunning) "إيقاف خادم الخلفية" else "تشغيل الخدمة الدائمة الآن",
                    style = MaterialTheme.typography.labelLarge
                )
            }
        }
    }
}

@Composable
private fun EndpointPill(
    icon: ImageVector,
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        color = Color.White.copy(alpha = 0.11f),
        shape = RoundedCornerShape(12.dp)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = Color(0xFF5CE1CE),
                modifier = Modifier.size(18.dp)
            )
            Column {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White.copy(alpha = 0.72f)
                )
                Text(
                    text = value,
                    style = MaterialTheme.typography.labelSmall,
                    fontFamily = JetBrainsMonoFontFamily,
                    color = Color.White,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

@Composable
private fun ActivePrinterCard(
    printer: PrinterProfile?,
    isBusy: Boolean,
    onTestPrint: (PrinterProfile) -> Unit,
    onOpenCashDrawer: (PrinterProfile) -> Unit,
    onFeedAndCut: (PrinterProfile) -> Unit,
    onNavigateToPrinters: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        shape = MaterialTheme.shapes.medium
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "الطابعة الافتراضية",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                TextButton(
                    onClick = onNavigateToPrinters,
                    modifier = Modifier.testTag("manage_printers_link")
                ) {
                    Text(if (printer == null) "إضافة طابعة" else "تبديل / إدارة")
                }
            }

            if (printer == null) {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Print,
                            contentDescription = "لا توجد طابعة",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(34.dp)
                        )
                        Text(
                            text = "لم يتم إضافة طابعة بعد",
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            text = "أضف طابعة بلوتوث أو شبكة Wi-Fi أو USB OTG للبدء فوراً",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Button(
                            onClick = onNavigateToPrinters,
                            modifier = Modifier.testTag("empty_add_printer_btn")
                        ) {
                            Icon(Icons.Default.Add, contentDescription = null)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("إضافة طابعة الآن")
                        }
                    }
                }
            } else {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.size(48.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = when (printer.connectionType) {
                                    ConnectionType.BLUETOOTH -> Icons.Default.Bluetooth
                                    ConnectionType.WIFI_TCP -> Icons.Default.Wifi
                                    ConnectionType.USB -> Icons.Default.Usb
                                },
                                contentDescription = printer.connectionType.name,
                                tint = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                    }

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = printer.name,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "${printer.address} • ${printer.paperWidthMm}mm",
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = JetBrainsMonoFontFamily,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    Icon(
                        imageVector = Icons.Default.CheckCircle,
                        contentDescription = "طابعة نشطة",
                        tint = EmeraldSuccess
                    )
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = { onTestPrint(printer) },
                        enabled = !isBusy,
                        modifier = Modifier
                            .weight(1.2f)
                            .height(48.dp)
                            .testTag("quick_test_print_btn")
                    ) {
                        Icon(Icons.Default.ReceiptLong, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("طباعة تجريبية")
                    }

                    OutlinedButton(
                        onClick = { onOpenCashDrawer(printer) },
                        enabled = !isBusy,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("open_drawer_btn")
                    ) {
                        Icon(Icons.Default.PointOfSale, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("الدرج")
                    }

                    OutlinedButton(
                        onClick = { onFeedAndCut(printer) },
                        enabled = !isBusy,
                        modifier = Modifier
                            .weight(0.9f)
                            .height(48.dp)
                            .testTag("feed_cut_btn")
                    ) {
                        Icon(Icons.Default.ContentCut, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("قص")
                    }
                }
            }
        }
    }
}

@Composable
private fun SystemIntegrationCard(
    autoStartOnBoot: Boolean,
    onToggleAutoStart: (Boolean) -> Unit,
    onOpenSystemPrintSettings: () -> Unit,
    onOpenBatteryOptimizationSettings: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        shape = MaterialTheme.shapes.medium
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "إعدادات العمل الدائم وطباعة النظام",
                style = MaterialTheme.typography.titleMedium
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "تشغيل تلقائي مع الهاتف",
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.Medium
                    )
                    Text(
                        text = "يبدأ خدمة الطباعة تلقائياً عند إعادة تشغيل الجهاز",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = autoStartOnBoot,
                    onCheckedChange = onToggleAutoStart,
                    modifier = Modifier.testTag("autostart_switch")
                )
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.3f))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilledTonalButton(
                    onClick = onOpenSystemPrintSettings,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("open_print_settings_btn")
                ) {
                    Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("خدمة طباعة النظام")
                }

                FilledTonalButton(
                    onClick = onOpenBatteryOptimizationSettings,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("open_battery_settings_btn")
                ) {
                    Icon(Icons.Default.BatteryChargingFull, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("استثناء البطارية")
                }
            }
        }
    }
}

@Composable
private fun PosBridgeGuideCard(bridgeSettings: BridgeSettings) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        shape = MaterialTheme.shapes.medium
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "طرق الطباعة المدعومة (بديل RawBT)",
                style = MaterialTheme.typography.titleMedium
            )
            Text(
                text = "• الطباعة من Chrome وأي تطبيق عبر قائمة «طباعة» واختيار RawPrint Thermal.\n" +
                    "• إرسال أوامر ESC/POS خام إلى 127.0.0.1:${bridgeSettings.tcpPort}.\n" +
                    "• ربط أنظمة الكاشير الويب عبر ws://localhost:${bridgeSettings.httpPort} أو POST http://localhost:${bridgeSettings.httpPort}/print.\n" +
                    "• روابط rawbt:base64,... أو مشاركة الصور وملفات PDF مباشرة للتطبيق.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun PortsConfigDialog(
    initialTcpPort: Int,
    initialHttpPort: Int,
    onDismiss: () -> Unit,
    onSave: (Int, Int) -> Unit
) {
    var tcpText by remember { mutableStateOf(initialTcpPort.toString()) }
    var httpText by remember { mutableStateOf(initialHttpPort.toString()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("منافذ خادم الطباعة المحلي") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = tcpText,
                    onValueChange = { tcpText = it.filter(Char::isDigit) },
                    label = { Text("منفذ RAW TCP (الافتراضي 9100)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = httpText,
                    onValueChange = { httpText = it.filter(Char::isDigit) },
                    label = { Text("منفذ HTTP / WebSocket (الافتراضي 40213)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val tcp = tcpText.toIntOrNull()?.coerceIn(1024, 65535) ?: 9100
                    val http = httpText.toIntOrNull()?.coerceIn(1024, 65535) ?: 40213
                    onSave(tcp, http)
                }
            ) {
                Text("حفظ وتطبيق")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("إلغاء")
            }
        }
    )
}

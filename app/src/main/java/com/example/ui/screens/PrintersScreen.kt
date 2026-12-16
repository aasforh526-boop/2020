package com.example.ui.screens

import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.NetworkCheck
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Usb
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.model.ArabicMode
import com.example.data.model.ConnectionType
import com.example.data.model.PrinterProfile
import com.example.transport.DiscoveredBluetoothDevice
import com.example.transport.DiscoveredUsbDevice
import com.example.ui.theme.EmeraldSuccess
import com.example.ui.theme.JetBrainsMonoFontFamily

@Composable
fun PrintersScreen(
    printers: List<PrinterProfile>,
    pairedBtDevices: List<DiscoveredBluetoothDevice>,
    usbDevices: List<DiscoveredUsbDevice>,
    hasBtPermission: Boolean,
    isBusy: Boolean,
    onRequestBtPermission: () -> Unit,
    onOpenBluetoothSettings: () -> Unit,
    onRefreshDevices: () -> Unit,
    onRequestUsbPermission: (String) -> Unit,
    onSavePrinter: (PrinterProfile) -> Unit,
    onSetDefault: (Long) -> Unit,
    onDeletePrinter: (PrinterProfile) -> Unit,
    onTestConnection: (PrinterProfile) -> Unit,
    onPrintTest: (PrinterProfile) -> Unit,
    modifier: Modifier = Modifier
) {
    var editingPrinter by remember { mutableStateOf<PrinterProfile?>(null) }
    var showAddDialog by remember { mutableStateOf(false) }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        floatingActionButton = {
            FloatingActionButton(
                onClick = {
                    onRefreshDevices()
                    editingPrinter = null
                    showAddDialog = true
                },
                modifier = Modifier.testTag("add_printer_fab")
            ) {
                Icon(Icons.Default.Add, contentDescription = "إضافة طابعة")
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
            if (printers.isEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(32.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Print,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(64.dp)
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    Text(
                        text = "لا توجد طابعات محفوظة",
                        style = MaterialTheme.typography.titleLarge
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "اضغط على زر (+) لإضافة طابعة بلوتوث أو Wi-Fi/LAN أو USB OTG",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(20.dp))
                    Button(
                        onClick = {
                            onRefreshDevices()
                            editingPrinter = null
                            showAddDialog = true
                        },
                        modifier = Modifier.testTag("printers_empty_add_btn")
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("إضافة طابعة")
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .widthIn(max = 640.dp),
                    contentPadding = PaddingValues(
                        start = 16.dp,
                        end = 16.dp,
                        top = 16.dp,
                        bottom = 88.dp
                    ),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(printers, key = { it.id }) { printer ->
                        PrinterProfileCard(
                            printer = printer,
                            isBusy = isBusy,
                            onSetDefault = { onSetDefault(printer.id) },
                            onTestConnection = { onTestConnection(printer) },
                            onPrintTest = { onPrintTest(printer) },
                            onEdit = {
                                onRefreshDevices()
                                editingPrinter = printer
                                showAddDialog = true
                            },
                            onDelete = { onDeletePrinter(printer) }
                        )
                    }
                }
            }
        }
    }

    if (showAddDialog) {
        PrinterEditorDialog(
            initial = editingPrinter,
            pairedBtDevices = pairedBtDevices,
            usbDevices = usbDevices,
            hasBtPermission = hasBtPermission,
            onRequestBtPermission = onRequestBtPermission,
            onOpenBluetoothSettings = onOpenBluetoothSettings,
            onRefreshDevices = onRefreshDevices,
            onRequestUsbPermission = onRequestUsbPermission,
            onDismiss = { showAddDialog = false },
            onSave = { profile ->
                onSavePrinter(profile)
                showAddDialog = false
            }
        )
    }
}

@Composable
private fun PrinterProfileCard(
    printer: PrinterProfile,
    isBusy: Boolean,
    onSetDefault: () -> Unit,
    onTestConnection: () -> Unit,
    onPrintTest: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = if (printer.isDefault) 3.dp else 1.dp),
        shape = MaterialTheme.shapes.medium
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Surface(
                    color = if (printer.isDefault) {
                        MaterialTheme.colorScheme.primaryContainer
                    } else {
                        MaterialTheme.colorScheme.surfaceVariant
                    },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.size(46.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = when (printer.connectionType) {
                                ConnectionType.BLUETOOTH -> Icons.Default.Bluetooth
                                ConnectionType.WIFI_TCP -> Icons.Default.Wifi
                                ConnectionType.USB -> Icons.Default.Usb
                            },
                            contentDescription = printer.connectionType.name,
                            tint = if (printer.isDefault) {
                                MaterialTheme.colorScheme.onPrimaryContainer
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            }
                        )
                    }
                }

                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = printer.name,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        if (printer.isDefault) {
                            Icon(
                                imageVector = Icons.Default.CheckCircle,
                                contentDescription = "الافتراضية",
                                tint = EmeraldSuccess,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                    Text(
                        text = buildString {
                            append(printer.address)
                            if (printer.connectionType == ConnectionType.WIFI_TCP) {
                                append(":${printer.port}")
                            }
                            append(" • ${printer.paperWidthMm}mm")
                        },
                        style = MaterialTheme.typography.labelSmall,
                        fontFamily = JetBrainsMonoFontFamily,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                IconButton(onClick = onEdit) {
                    Icon(Icons.Default.Edit, contentDescription = "تعديل")
                }
                IconButton(onClick = onDelete) {
                    Icon(
                        Icons.Default.DeleteOutline,
                        contentDescription = "حذف",
                        tint = MaterialTheme.colorScheme.error
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (!printer.isDefault) {
                    OutlinedButton(
                        onClick = onSetDefault,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                    ) {
                        Text("تعيين كافتراضية")
                    }
                }
                OutlinedButton(
                    onClick = onTestConnection,
                    enabled = !isBusy,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                ) {
                    Icon(Icons.Default.NetworkCheck, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("فحص")
                }
                Button(
                    onClick = onPrintTest,
                    enabled = !isBusy,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                ) {
                    Icon(Icons.Default.ReceiptLong, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("اختبار")
                }
            }
        }
    }
}

@Composable
private fun PrinterEditorDialog(
    initial: PrinterProfile?,
    pairedBtDevices: List<DiscoveredBluetoothDevice>,
    usbDevices: List<DiscoveredUsbDevice>,
    hasBtPermission: Boolean,
    onRequestBtPermission: () -> Unit,
    onOpenBluetoothSettings: () -> Unit,
    onRefreshDevices: () -> Unit,
    onRequestUsbPermission: (String) -> Unit,
    onDismiss: () -> Unit,
    onSave: (PrinterProfile) -> Unit
) {
    var name by remember { mutableStateOf(initial?.name ?: "") }
    var connectionType by remember { mutableStateOf(initial?.connectionType ?: ConnectionType.BLUETOOTH) }
    var address by remember { mutableStateOf(initial?.address ?: "") }
    var portText by remember { mutableStateOf((initial?.port ?: 9100).toString()) }
    var paperWidthMm by remember { mutableIntStateOf(initial?.paperWidthMm ?: 80) }
    var arabicMode by remember { mutableStateOf(initial?.arabicMode ?: ArabicMode.RASTER_BITMAP) }
    var autoCut by remember { mutableStateOf(initial?.autoCut ?: true) }
    var feedLines by remember { mutableIntStateOf(initial?.feedLines ?: 4) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "إضافة طابعة جديدة" else "تعديل الطابعة") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("اسم الطابعة (مثال: طابعة الكاشير)") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("printer_name_input")
                )

                Text("نوع الاتصال", style = MaterialTheme.typography.labelLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = connectionType == ConnectionType.BLUETOOTH,
                        onClick = { connectionType = ConnectionType.BLUETOOTH },
                        label = { Text("بلوتوث") },
                        leadingIcon = { Icon(Icons.Default.Bluetooth, contentDescription = null, Modifier.size(16.dp)) }
                    )
                    FilterChip(
                        selected = connectionType == ConnectionType.WIFI_TCP,
                        onClick = { connectionType = ConnectionType.WIFI_TCP },
                        label = { Text("Wi-Fi") },
                        leadingIcon = { Icon(Icons.Default.Wifi, contentDescription = null, Modifier.size(16.dp)) }
                    )
                    FilterChip(
                        selected = connectionType == ConnectionType.USB,
                        onClick = { connectionType = ConnectionType.USB },
                        label = { Text("USB") },
                        leadingIcon = { Icon(Icons.Default.Usb, contentDescription = null, Modifier.size(16.dp)) }
                    )
                }

                when (connectionType) {
                    ConnectionType.BLUETOOTH -> {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("الطابعات المقترنة", style = MaterialTheme.typography.labelLarge)
                            Row {
                                IconButton(onClick = onRefreshDevices) {
                                    Icon(Icons.Default.Refresh, contentDescription = "تحديث")
                                }
                                TextButton(onClick = onOpenBluetoothSettings) {
                                    Text("إعدادات BT")
                                }
                            }
                        }

                        if (!hasBtPermission) {
                            Button(onClick = onRequestBtPermission, modifier = Modifier.fillMaxWidth()) {
                                Text("منح إذن البلوتوث لعرض الأجهزة")
                            }
                        } else if (pairedBtDevices.isEmpty()) {
                            Text(
                                text = "لا توجد أجهزة بلوتوث مقترنة. قم بالاقتران من إعدادات الهاتف ثم اضغط تحديث.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        } else {
                            pairedBtDevices.forEach { dev ->
                                Surface(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            address = dev.macAddress
                                            if (name.isBlank()) name = dev.name
                                        },
                                    color = if (address == dev.macAddress) {
                                        MaterialTheme.colorScheme.primaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.surfaceVariant
                                    },
                                    shape = RoundedCornerShape(10.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(10.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        RadioButton(
                                            selected = address == dev.macAddress,
                                            onClick = {
                                                address = dev.macAddress
                                                if (name.isBlank()) name = dev.name
                                            }
                                        )
                                        Column {
                                            Text(dev.name, style = MaterialTheme.typography.bodyLarge)
                                            Text(
                                                dev.macAddress,
                                                style = MaterialTheme.typography.labelSmall,
                                                fontFamily = JetBrainsMonoFontFamily
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        OutlinedTextField(
                            value = address,
                            onValueChange = { address = it },
                            label = { Text("عنوان MAC (أو اختر من الأعلى)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    ConnectionType.WIFI_TCP -> {
                        OutlinedTextField(
                            value = address,
                            onValueChange = { address = it },
                            label = { Text("عنوان IP الطابعة (مثال: 192.168.1.100)") },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("printer_ip_input")
                        )
                        OutlinedTextField(
                            value = portText,
                            onValueChange = { portText = it.filter(Char::isDigit) },
                            label = { Text("المنفذ (الافتراضي 9100)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    ConnectionType.USB -> {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("أجهزة USB المتصلة", style = MaterialTheme.typography.labelLarge)
                            IconButton(onClick = onRefreshDevices) {
                                Icon(Icons.Default.Refresh, contentDescription = "تحديث USB")
                            }
                        }
                        if (usbDevices.isEmpty()) {
                            Text(
                                text = "قم بتوصيل الطابعة عبر كابل USB OTG ثم اضغط تحديث.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        } else {
                            usbDevices.forEach { usb ->
                                Surface(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            address = "${usb.vendorId}:${usb.productId}"
                                            if (name.isBlank()) name = usb.displayName
                                        },
                                    color = if (address == "${usb.vendorId}:${usb.productId}" || address == usb.deviceName) {
                                        MaterialTheme.colorScheme.primaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.surfaceVariant
                                    },
                                    shape = RoundedCornerShape(10.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(usb.displayName, style = MaterialTheme.typography.bodyMedium)
                                            Text(
                                                if (usb.isPrinterClass) "طابعة حرارية" else "جهاز USB",
                                                style = MaterialTheme.typography.labelSmall
                                            )
                                        }
                                        if (!usb.hasPermission) {
                                            AssistChip(
                                                onClick = { onRequestUsbPermission(usb.deviceName) },
                                                label = { Text("سماح") }
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                HorizontalDivider()

                Text("عرض الورق", style = MaterialTheme.typography.labelLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = paperWidthMm == 58,
                        onClick = { paperWidthMm = 58 },
                        label = { Text("58mm (384 نقطة)") }
                    )
                    FilterChip(
                        selected = paperWidthMm == 80,
                        onClick = { paperWidthMm = 80 },
                        label = { Text("80mm (576 نقطة)") }
                    )
                }

                Text("دعم اللغة العربية", style = MaterialTheme.typography.labelLarge)
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(
                        selected = arabicMode == ArabicMode.RASTER_BITMAP,
                        onClick = { arabicMode = ArabicMode.RASTER_BITMAP },
                        label = { Text("رسم عربي ذكي (مضمون لكل الطابعات)") }
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = arabicMode == ArabicMode.WINDOWS_1256,
                            onClick = { arabicMode = ArabicMode.WINDOWS_1256 },
                            label = { Text("Windows-1256") }
                        )
                        FilterChip(
                            selected = arabicMode == ArabicMode.UTF8_RAW,
                            onClick = { arabicMode = ArabicMode.UTF8_RAW },
                            label = { Text("UTF-8 مباشر") }
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("قص الورق تلقائياً بعد الطباعة", style = MaterialTheme.typography.bodyMedium)
                    Switch(checked = autoCut, onCheckedChange = { autoCut = it })
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val cleanAddr = address.trim()
                    if (cleanAddr.isBlank()) return@Button
                    val cleanName = name.trim().ifBlank {
                        when (connectionType) {
                            ConnectionType.BLUETOOTH -> "طابعة بلوتوث"
                            ConnectionType.WIFI_TCP -> "طابعة شبكة $cleanAddr"
                            ConnectionType.USB -> "طابعة USB"
                        }
                    }
                    onSave(
                        PrinterProfile(
                            id = initial?.id ?: 0L,
                            name = cleanName,
                            connectionType = connectionType,
                            address = cleanAddr,
                            port = portText.toIntOrNull() ?: 9100,
                            paperWidthMm = paperWidthMm,
                            arabicMode = arabicMode,
                            autoCut = autoCut,
                            feedLines = feedLines,
                            isDefault = initial?.isDefault ?: false
                        )
                    )
                },
                enabled = address.isNotBlank(),
                modifier = Modifier.testTag("save_printer_btn")
            ) {
                Text("حفظ")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("إلغاء") }
        }
    )
}

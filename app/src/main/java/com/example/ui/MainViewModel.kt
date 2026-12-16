package com.example.ui

import android.app.Application
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.RawPrintApplication
import com.example.data.local.BridgeSettings
import com.example.data.model.PrintJobLog
import com.example.data.model.PrintSource
import com.example.data.model.PrinterProfile
import com.example.data.model.TextAlignMode
import com.example.escpos.EscPosEngine
import com.example.service.BridgeRuntimeState
import com.example.service.PrintBridgeService
import com.example.transport.DiscoveredBluetoothDevice
import com.example.transport.DiscoveredUsbDevice
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as RawPrintApplication
    private val repository = app.repository

    val printers: StateFlow<List<PrinterProfile>> = repository.printersFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val defaultPrinter: StateFlow<PrinterProfile?> = repository.defaultPrinterFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val logs: StateFlow<List<PrintJobLog>> = repository.logsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val bridgeSettings: StateFlow<BridgeSettings> = repository.bridgeSettingsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), BridgeSettings())

    val bridgeRuntime: StateFlow<BridgeRuntimeState> = PrintBridgeService.runtimeState

    private val _pairedBtDevices = MutableStateFlow<List<DiscoveredBluetoothDevice>>(emptyList())
    val pairedBtDevices: StateFlow<List<DiscoveredBluetoothDevice>> = _pairedBtDevices.asStateFlow()

    private val _usbDevices = MutableStateFlow<List<DiscoveredUsbDevice>>(emptyList())
    val usbDevices: StateFlow<List<DiscoveredUsbDevice>> = _usbDevices.asStateFlow()

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    private val _snackbarMessage = MutableStateFlow<String?>(null)
    val snackbarMessage: StateFlow<String?> = _snackbarMessage.asStateFlow()

    init {
        refreshHardwareDevices()
        viewModelScope.launch {
            val settings = repository.preferences.getSettingsOnce()
            if (settings.serviceEnabled && !PrintBridgeService.runtimeState.value.isRunning) {
                PrintBridgeService.start(app)
            }
        }
    }

    fun consumeSnackbar() {
        _snackbarMessage.value = null
    }

    fun showMessage(msg: String) {
        _snackbarMessage.value = msg
    }

    fun hasBluetoothPermission(): Boolean = repository.transport.hasBluetoothPermission()

    fun refreshHardwareDevices() {
        viewModelScope.launch(Dispatchers.IO) {
            _pairedBtDevices.value = repository.transport.getPairedBluetoothDevices()
            _usbDevices.value = repository.transport.getConnectedUsbDevices()
        }
    }

    fun requestUsbPermission(deviceName: String) {
        val granted = repository.transport.requestUsbPermission(deviceName)
        if (granted) {
            _snackbarMessage.value = "تم منح إذن USB بالفعل"
        } else {
            _snackbarMessage.value = "يرجى قبول نافذة إذن USB ثم التحديث"
        }
        refreshHardwareDevices()
    }

    fun togglePersistentService(enable: Boolean) {
        viewModelScope.launch {
            repository.preferences.setServiceEnabled(enable)
            if (enable) {
                PrintBridgeService.start(app)
                _snackbarMessage.value = "تم تشغيل خدمة الطباعة الدائمة"
            } else {
                PrintBridgeService.stop(app)
                _snackbarMessage.value = "تم إيقاف خدمة الخلفية"
            }
        }
    }

    fun setAutoStartOnBoot(enable: Boolean) {
        viewModelScope.launch {
            repository.preferences.setAutoStartOnBoot(enable)
        }
    }

    fun updateBridgePorts(tcpPort: Int, httpPort: Int) {
        viewModelScope.launch {
            repository.preferences.updatePorts(tcpPort, httpPort)
            if (bridgeRuntime.value.isRunning) {
                PrintBridgeService.stop(app)
                PrintBridgeService.start(app)
            }
            _snackbarMessage.value = "تم تحديث المنافذ: TCP $tcpPort • HTTP $httpPort"
        }
    }

    fun savePrinter(profile: PrinterProfile) {
        viewModelScope.launch {
            repository.savePrinter(profile)
            _snackbarMessage.value = "تم حفظ الطابعة: ${profile.name}"
        }
    }

    fun setDefaultPrinter(id: Long) {
        viewModelScope.launch {
            repository.setDefaultPrinter(id)
            _snackbarMessage.value = "تم تعيين الطابعة الافتراضية"
        }
    }

    fun deletePrinter(profile: PrinterProfile) {
        viewModelScope.launch {
            repository.deletePrinter(profile)
            _snackbarMessage.value = "تم حذف الطابعة: ${profile.name}"
        }
    }

    fun testConnection(profile: PrinterProfile) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = repository.transport.testConnection(profile)
            _isBusy.value = false
            _snackbarMessage.value = if (res.isSuccess) {
                "تم الاتصال بنجاح بـ ${profile.name}"
            } else {
                "فشل الاتصال: ${res.exceptionOrNull()?.message ?: "تحقق من الطابعة"}"
            }
        }
    }

    fun printTestReceipt(profile: PrinterProfile) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = withContext(Dispatchers.IO) { repository.printTestPage(profile) }
            _isBusy.value = false
            _snackbarMessage.value = if (res.isSuccess) {
                "تم إرسال صفحة الاختبار بنجاح"
            } else {
                "فشلت الطباعة: ${res.exceptionOrNull()?.message}"
            }
        }
    }

    fun openCashDrawer(profile: PrinterProfile) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = withContext(Dispatchers.IO) { repository.openCashDrawer(profile) }
            _isBusy.value = false
            _snackbarMessage.value = if (res.isSuccess) {
                "تم إرسال أمر فتح درج النقود"
            } else {
                "فشل الأمر: ${res.exceptionOrNull()?.message}"
            }
        }
    }

    fun feedAndCut(profile: PrinterProfile) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = withContext(Dispatchers.IO) { repository.feedAndCut(profile) }
            _isBusy.value = false
            _snackbarMessage.value = if (res.isSuccess) {
                "تم تغذية وقص الورق"
            } else {
                "فشل الأمر: ${res.exceptionOrNull()?.message}"
            }
        }
    }

    fun printText(text: String, fontSizePx: Float, align: TextAlignMode, isBold: Boolean) {
        if (text.isBlank()) {
            _snackbarMessage.value = "أدخل نصاً للطباعة أولاً"
            return
        }
        viewModelScope.launch {
            _isBusy.value = true
            val res = withContext(Dispatchers.IO) {
                val printer = repository.getDefaultOrFirstPrinter()
                    ?: return@withContext Result.failure<PrinterProfile>(
                        IllegalStateException("لا توجد طابعة افتراضية. أضف طابعة أولاً.")
                    )
                val bytes = EscPosEngine.buildTextPrintBytes(text, printer, fontSizePx, align, isBold)
                repository.dispatchRawBytes(bytes, PrintSource.QUICK_PRINT, "نص سريع: ${text.take(30)}", printer)
            }
            _isBusy.value = false
            _snackbarMessage.value = if (res.isSuccess) {
                "تمت الطباعة بنجاح"
            } else {
                res.exceptionOrNull()?.message ?: "فشلت الطباعة"
            }
        }
    }

    fun printImageUri(uri: Uri, dither: Boolean) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = withContext(Dispatchers.IO) {
                val printer = repository.getDefaultOrFirstPrinter()
                    ?: return@withContext Result.failure<PrinterProfile>(
                        IllegalStateException("لا توجد طابعة افتراضية. أضف طابعة أولاً.")
                    )
                val bmp = decodeBitmapFromUri(uri)
                    ?: return@withContext Result.failure<PrinterProfile>(
                        IllegalStateException("تعذر قراءة الصورة")
                    )
                val bytes = EscPosEngine.buildBitmapPrintBytes(bmp, printer, dither)
                bmp.recycle()
                repository.dispatchRawBytes(bytes, PrintSource.QUICK_PRINT, "طباعة صورة", printer)
            }
            _isBusy.value = false
            _snackbarMessage.value = if (res.isSuccess) "تمت طباعة الصورة" else res.exceptionOrNull()?.message ?: "فشلت الطباعة"
        }
    }

    fun printPdfUri(uri: Uri, source: PrintSource = PrintSource.QUICK_PRINT) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = withContext(Dispatchers.IO) {
                val printer = repository.getDefaultOrFirstPrinter()
                    ?: return@withContext Result.failure<PrinterProfile>(
                        IllegalStateException("لا توجد طابعة افتراضية. أضف طابعة أولاً.")
                    )
                val pfd = app.contentResolver.openFileDescriptor(uri, "r")
                    ?: return@withContext Result.failure<PrinterProfile>(
                        IllegalStateException("تعذر فتح ملف PDF")
                    )
                val bytes = pfd.use { EscPosEngine.renderPdfToEscPosBytes(it, printer) }
                repository.dispatchRawBytes(bytes, source, "طباعة ملف PDF", printer)
            }
            _isBusy.value = false
            _snackbarMessage.value = if (res.isSuccess) "تمت طباعة ملف PDF" else res.exceptionOrNull()?.message ?: "فشلت الطباعة"
        }
    }

    fun printQrOrBarcode(content: String, caption: String, isQr: Boolean) {
        if (content.isBlank()) {
            _snackbarMessage.value = "أدخل محتوى الرمز أولاً"
            return
        }
        viewModelScope.launch {
            _isBusy.value = true
            val res = withContext(Dispatchers.IO) {
                val printer = repository.getDefaultOrFirstPrinter()
                    ?: return@withContext Result.failure<PrinterProfile>(
                        IllegalStateException("لا توجد طابعة افتراضية. أضف طابعة أولاً.")
                    )
                val bytes = if (isQr) {
                    EscPosEngine.buildQrPrintBytes(content, caption, printer)
                } else {
                    EscPosEngine.buildBarcodePrintBytes(content, caption, printer)
                }
                val label = if (isQr) "رمز QR: ${content.take(25)}" else "باركود: ${content.take(25)}"
                repository.dispatchRawBytes(bytes, PrintSource.QUICK_PRINT, label, printer)
            }
            _isBusy.value = false
            _snackbarMessage.value = if (res.isSuccess) "تمت طباعة الرمز بنجاح" else res.exceptionOrNull()?.message ?: "فشلت الطباعة"
        }
    }

    fun clearLogs() {
        viewModelScope.launch {
            repository.clearLogs()
            _snackbarMessage.value = "تم مسح سجل الطباعة"
        }
    }

    fun handleIncomingIntent(intent: Intent?) {
        if (intent == null) return
        val action = intent.action ?: return
        val dataUri = intent.data

        if (action == Intent.ACTION_VIEW && dataUri != null) {
            if (dataUri.scheme.equals("rawbt", ignoreCase = true)) {
                viewModelScope.launch {
                    _isBusy.value = true
                    val res = withContext(Dispatchers.IO) {
                        val rawBytes = EscPosEngine.decodeRawBtUri(dataUri)
                        repository.dispatchRawBytes(
                            bytes = rawBytes,
                            source = PrintSource.RAWBT_INTENT,
                            summary = "رابط RawBT خارجي (${rawBytes.size} بايت)"
                        )
                    }
                    _isBusy.value = false
                    _snackbarMessage.value = if (res.isSuccess) {
                        "تمت طباعة رابط RawBT بنجاح"
                    } else {
                        res.exceptionOrNull()?.message ?: "فشلت طباعة الرابط"
                    }
                }
                return
            }
            if (intent.type?.contains("pdf", ignoreCase = true) == true ||
                dataUri.toString().endsWith(".pdf", ignoreCase = true)
            ) {
                printPdfUri(dataUri, PrintSource.SHARE_INTENT)
                return
            }
        }

        if (action == Intent.ACTION_SEND) {
            val mime = intent.type ?: ""
            when {
                mime == "text/plain" -> {
                    val sharedText = intent.getStringExtra(Intent.EXTRA_TEXT)
                    if (!sharedText.isNullOrBlank()) {
                        viewModelScope.launch {
                            _isBusy.value = true
                            val res = withContext(Dispatchers.IO) {
                                val printer = repository.getDefaultOrFirstPrinter()
                                    ?: return@withContext Result.failure<PrinterProfile>(
                                        IllegalStateException("لا توجد طابعة افتراضية")
                                    )
                                val bytes = EscPosEngine.buildTextPrintBytes(sharedText, printer)
                                repository.dispatchRawBytes(
                                    bytes,
                                    PrintSource.SHARE_INTENT,
                                    "نص مشارك: ${sharedText.take(30)}",
                                    printer
                                )
                            }
                            _isBusy.value = false
                            _snackbarMessage.value = if (res.isSuccess) "تمت طباعة النص المشارك" else res.exceptionOrNull()?.message
                        }
                    }
                }
                mime.startsWith("image/") -> {
                    val streamUri = getParcelableUriExtra(intent)
                    if (streamUri != null) {
                        viewModelScope.launch {
                            _isBusy.value = true
                            val res = withContext(Dispatchers.IO) {
                                val printer = repository.getDefaultOrFirstPrinter()
                                    ?: return@withContext Result.failure<PrinterProfile>(
                                        IllegalStateException("لا توجد طابعة افتراضية")
                                    )
                                val bmp = decodeBitmapFromUri(streamUri)
                                    ?: return@withContext Result.failure<PrinterProfile>(
                                        IllegalStateException("تعذر فتح الصورة المشاركة")
                                    )
                                val bytes = EscPosEngine.buildBitmapPrintBytes(bmp, printer, dither = true)
                                bmp.recycle()
                                repository.dispatchRawBytes(bytes, PrintSource.SHARE_INTENT, "صورة مشاركة", printer)
                            }
                            _isBusy.value = false
                            _snackbarMessage.value = if (res.isSuccess) "تمت طباعة الصورة المشاركة" else res.exceptionOrNull()?.message
                        }
                    }
                }
                mime == "application/pdf" -> {
                    val pdfUri = getParcelableUriExtra(intent)
                    if (pdfUri != null) printPdfUri(pdfUri, PrintSource.SHARE_INTENT)
                }
            }
        }
    }

    @Suppress("DEPRECATION")
    private fun getParcelableUriExtra(intent: Intent): Uri? {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
        } else {
            intent.getParcelableExtra(Intent.EXTRA_STREAM)
        }
    }

    suspend fun decodeBitmapForPreview(uri: Uri): Bitmap? = withContext(Dispatchers.IO) {
        decodeBitmapFromUri(uri)
    }

    private fun decodeBitmapFromUri(uri: Uri): Bitmap? {
        return runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                val source = ImageDecoder.createSource(app.contentResolver, uri)
                ImageDecoder.decodeBitmap(source) { decoder, _, _ ->
                    decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                    decoder.isMutableRequired = true
                }
            } else {
                app.contentResolver.openInputStream(uri)?.use { stream ->
                    BitmapFactory.decodeStream(stream)
                }
            }
        }.getOrNull()
    }
}

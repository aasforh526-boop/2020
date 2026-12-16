package com.example.transport

import android.content.Context
import com.example.data.local.AppDatabase
import com.example.data.local.AppPreferences
import com.example.data.local.BridgeSettings
import com.example.data.model.PrintJobLog
import com.example.data.model.PrintSource
import com.example.data.model.PrintStatus
import com.example.data.model.PrinterProfile
import com.example.escpos.EscPosEngine
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

class PrinterRepository(context: Context) {
    private val appContext = context.applicationContext
    private val db = AppDatabase.getInstance(appContext)
    private val printerDao = db.printerDao()
    private val logDao = db.printLogDao()
    val preferences = AppPreferences(appContext)
    val transport = PrinterTransportManager(appContext)

    private val printMutex = Mutex()

    val printersFlow: Flow<List<PrinterProfile>> = printerDao.observeAll()
    val defaultPrinterFlow: Flow<PrinterProfile?> = printerDao.observeDefault()
    val logsFlow: Flow<List<PrintJobLog>> = logDao.observeRecent()
    val bridgeSettingsFlow: Flow<BridgeSettings> = preferences.settingsFlow

    suspend fun getDefaultOrFirstPrinter(): PrinterProfile? {
        return printerDao.getDefaultOnce() ?: printerDao.getAllOnce().firstOrNull()
    }

    suspend fun getAllPrintersOnce(): List<PrinterProfile> = printerDao.getAllOnce()

    suspend fun savePrinter(profile: PrinterProfile): Long {
        val existing = printerDao.getAllOnce()
        val shouldBeDefault = profile.isDefault || existing.isEmpty()
        if (shouldBeDefault) {
            printerDao.clearDefaultFlag()
        }
        val toSave = profile.copy(isDefault = shouldBeDefault)
        return if (profile.id == 0L) {
            printerDao.insert(toSave)
        } else {
            printerDao.update(toSave)
            profile.id
        }
    }

    suspend fun setDefaultPrinter(id: Long) {
        printerDao.clearDefaultFlag()
        printerDao.markAsDefault(id)
    }

    suspend fun deletePrinter(profile: PrinterProfile) {
        printerDao.delete(profile)
        if (profile.isDefault) {
            printerDao.getAllOnce().firstOrNull()?.let { next ->
                printerDao.markAsDefault(next.id)
            }
        }
    }

    suspend fun clearLogs() {
        logDao.clearAll()
    }

    suspend fun dispatchRawBytes(
        bytes: ByteArray,
        source: PrintSource,
        summary: String,
        targetPrinter: PrinterProfile? = null
    ): Result<PrinterProfile> = printMutex.withLock {
        val printer = targetPrinter ?: getDefaultOrFirstPrinter()
            ?: return Result.failure(IllegalStateException("لا توجد طابعة مضافة. أضف طابعة أولاً."))

        val result = transport.sendBytes(printer, bytes)
        logDao.insert(
            PrintJobLog(
                printerName = printer.name,
                source = source,
                summary = summary.take(80),
                byteCount = bytes.size,
                status = if (result.isSuccess) PrintStatus.SUCCESS else PrintStatus.FAILED,
                errorMessage = result.exceptionOrNull()?.message
            )
        )
        return result.map { printer }
    }

    suspend fun printTestPage(printer: PrinterProfile): Result<PrinterProfile> {
        val bytes = EscPosEngine.buildTestReceiptBytes(printer)
        return dispatchRawBytes(
            bytes = bytes,
            source = PrintSource.QUICK_PRINT,
            summary = "طباعة صفحة اختبار (${printer.paperWidthMm}mm)",
            targetPrinter = printer
        )
    }

    suspend fun openCashDrawer(printer: PrinterProfile): Result<PrinterProfile> {
        return dispatchRawBytes(
            bytes = EscPosEngine.openDrawerBytes(),
            source = PrintSource.QUICK_PRINT,
            summary = "فتح درج النقود (Cash Drawer)",
            targetPrinter = printer
        )
    }

    suspend fun feedAndCut(printer: PrinterProfile): Result<PrinterProfile> {
        val bytes = EscPosEngine.feedBytes(printer.feedLines) + EscPosEngine.cutBytes()
        return dispatchRawBytes(
            bytes = bytes,
            source = PrintSource.QUICK_PRINT,
            summary = "تغذية وقص الورق",
            targetPrinter = printer
        )
    }
}

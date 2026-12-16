package com.example.print

import android.print.PrintAttributes
import android.print.PrintJobInfo
import android.print.PrinterCapabilitiesInfo
import android.print.PrinterId
import android.print.PrinterInfo
import android.printservice.PrintJob
import android.printservice.PrintService
import android.printservice.PrinterDiscoverySession
import com.example.RawPrintApplication
import com.example.data.model.PrintSource
import com.example.data.model.PrinterProfile
import com.example.escpos.EscPosEngine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

class ThermalPrintService : PrintService() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreatePrinterDiscoverySession(): PrinterDiscoverySession {
        return ThermalPrinterDiscoverySession(this)
    }

    override fun onRequestCancelPrintJob(printJob: PrintJob) {
        printJob.cancel()
    }

    override fun onPrintJobQueued(printJob: PrintJob) {
        val repo = (application as RawPrintApplication).repository
        val pfd = printJob.document.data ?: run {
            printJob.fail("ملف الطباعة غير صالح")
            return
        }
        val info: PrintJobInfo = printJob.info
        val localPrinterId = info.printerId?.localId?.toLongOrNull()

        printJob.start()
        serviceScope.launch {
            try {
                val printers = repo.getAllPrintersOnce()
                val targetPrinter: PrinterProfile? = printers.firstOrNull { it.id == localPrinterId }
                    ?: repo.getDefaultOrFirstPrinter()

                if (targetPrinter == null) {
                    pfd.close()
                    printJob.fail("لا توجد طابعة مضافة في تطبيق RawPrint")
                    return@launch
                }

                val bytes = pfd.use { descriptor ->
                    EscPosEngine.renderPdfToEscPosBytes(descriptor, targetPrinter)
                }

                val label = info.label?.takeIf { it.isNotBlank() } ?: "مستند من النظام"
                val result = repo.dispatchRawBytes(
                    bytes = bytes,
                    source = PrintSource.SYSTEM_PRINT,
                    summary = "طباعة نظام: $label",
                    targetPrinter = targetPrinter
                )

                if (result.isSuccess) {
                    printJob.complete()
                } else {
                    printJob.fail(result.exceptionOrNull()?.message ?: "فشلت الطباعة")
                }
            } catch (e: Exception) {
                runCatching { pfd.close() }
                printJob.fail(e.message ?: "خطأ غير متوقع أثناء الطباعة")
            }
        }
    }

    override fun onDestroy() {
        serviceScope.cancel()
        super.onDestroy()
    }

    private inner class ThermalPrinterDiscoverySession(
        private val service: PrintService
    ) : PrinterDiscoverySession() {

        override fun onStartPrinterDiscovery(priorityList: MutableList<PrinterId>) {
            serviceScope.launch {
                val repo = (application as RawPrintApplication).repository
                val savedPrinters = repo.getAllPrintersOnce()

                val printerInfos = if (savedPrinters.isEmpty()) {
                    listOf(
                        buildPrinterInfo(
                            localId = "default",
                            name = "RawPrint Thermal (أضف طابعة بالتطبيق)",
                            paperWidthMm = 80
                        )
                    )
                } else {
                    savedPrinters.map { p ->
                        buildPrinterInfo(
                            localId = p.id.toString(),
                            name = "RawPrint • ${p.name} (${p.paperWidthMm}mm)",
                            paperWidthMm = p.paperWidthMm
                        )
                    }
                }
                addPrinters(printerInfos)
            }
        }

        override fun onStopPrinterDiscovery() = Unit

        override fun onValidatePrinters(printerIds: MutableList<PrinterId>) = Unit

        override fun onStartPrinterStateTracking(printerId: PrinterId) {
            serviceScope.launch {
                val repo = (application as RawPrintApplication).repository
                val saved = repo.getAllPrintersOnce().firstOrNull { it.id.toString() == printerId.localId }
                val widthMm = saved?.paperWidthMm ?: 80
                val name = saved?.let { "RawPrint • ${it.name} (${it.paperWidthMm}mm)" }
                    ?: "RawPrint Thermal"
                addPrinters(listOf(buildPrinterInfo(printerId.localId, name, widthMm)))
            }
        }

        override fun onStopPrinterStateTracking(printerId: PrinterId) = Unit

        override fun onDestroy() = Unit

        private fun buildPrinterInfo(localId: String, name: String, paperWidthMm: Int): PrinterInfo {
            val printerId = service.generatePrinterId(localId)
            val media58 = PrintAttributes.MediaSize("THERMAL_58MM", "Roll 58mm", 2283, 11690)
            val media80 = PrintAttributes.MediaSize("THERMAL_80MM", "Roll 80mm", 3150, 11690)
            val defaultMedia = if (paperWidthMm <= 58) media58 else media80

            val capabilities = PrinterCapabilitiesInfo.Builder(printerId)
                .addMediaSize(defaultMedia, true)
                .addMediaSize(if (paperWidthMm <= 58) media80 else media58, false)
                .addResolution(PrintAttributes.Resolution("203DPI", "203 DPI Thermal", 203, 203), true)
                .setColorModes(
                    PrintAttributes.COLOR_MODE_MONOCHROME,
                    PrintAttributes.COLOR_MODE_MONOCHROME
                )
                .setMinMargins(PrintAttributes.Margins.NO_MARGINS)
                .build()

            return PrinterInfo.Builder(printerId, name, PrinterInfo.STATUS_IDLE)
                .setCapabilities(capabilities)
                .setDescription("طابعة حرارية مجانية - RawPrint")
                .build()
        }
    }
}

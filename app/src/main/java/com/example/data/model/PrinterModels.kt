package com.example.data.model

import androidx.room.Entity
import androidx.room.PrimaryKey

enum class ConnectionType {
    BLUETOOTH,
    WIFI_TCP,
    USB
}

enum class ArabicMode {
    RASTER_BITMAP,
    WINDOWS_1256,
    UTF8_RAW
}

enum class PrintSource {
    SYSTEM_PRINT,
    BRIDGE_TCP,
    BRIDGE_HTTP,
    RAWBT_INTENT,
    SHARE_INTENT,
    QUICK_PRINT
}

enum class PrintStatus {
    SUCCESS,
    FAILED
}

enum class TextAlignMode {
    START,
    CENTER,
    END
}

@Entity(tableName = "printers")
data class PrinterProfile(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val connectionType: ConnectionType,
    val address: String,
    val port: Int = 9100,
    val paperWidthMm: Int = 80,
    val arabicMode: ArabicMode = ArabicMode.RASTER_BITMAP,
    val autoCut: Boolean = true,
    val feedLines: Int = 4,
    val darkness: Int = 128,
    val isDefault: Boolean = false,
    val createdAt: Long = System.currentTimeMillis()
) {
    val maxDotsWidth: Int
        get() = if (paperWidthMm <= 58) 384 else 576
}

@Entity(tableName = "print_logs")
data class PrintJobLog(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val printerName: String,
    val source: PrintSource,
    val summary: String,
    val byteCount: Int,
    val status: PrintStatus,
    val errorMessage: String? = null,
    val timestamp: Long = System.currentTimeMillis()
)

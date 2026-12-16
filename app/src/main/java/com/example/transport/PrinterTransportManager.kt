package com.example.transport

import android.Manifest
import android.annotation.SuppressLint
import android.app.PendingIntent
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothSocket
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.hardware.usb.UsbConstants
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbEndpoint
import android.hardware.usb.UsbInterface
import android.hardware.usb.UsbManager
import android.os.Build
import androidx.core.content.ContextCompat
import com.example.data.model.ConnectionType
import com.example.data.model.PrinterProfile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException
import java.net.InetSocketAddress
import java.net.Socket
import java.util.UUID

data class DiscoveredBluetoothDevice(
    val name: String,
    val macAddress: String
)

data class DiscoveredUsbDevice(
    val deviceName: String,
    val displayName: String,
    val vendorId: Int,
    val productId: Int,
    val hasPermission: Boolean,
    val isPrinterClass: Boolean
)

class PrinterTransportManager(private val context: Context) {

    companion object {
        private val SPP_UUID: UUID = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB")
        const val ACTION_USB_PERMISSION = "com.example.USB_PERMISSION"
    }

    fun hasBluetoothPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.BLUETOOTH_CONNECT
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.BLUETOOTH
            ) == PackageManager.PERMISSION_GRANTED
        }
    }

    @SuppressLint("MissingPermission")
    fun getPairedBluetoothDevices(): List<DiscoveredBluetoothDevice> {
        if (!hasBluetoothPermission()) return emptyList()
        val manager = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
        val adapter: BluetoothAdapter = manager?.adapter ?: return emptyList()
        if (!adapter.isEnabled) return emptyList()
        return adapter.bondedDevices
            ?.map { device ->
                DiscoveredBluetoothDevice(
                    name = device.name?.takeIf { it.isNotBlank() } ?: "Bluetooth Printer",
                    macAddress = device.address
                )
            }
            ?.sortedBy { it.name }
            ?: emptyList()
    }

    fun getConnectedUsbDevices(): List<DiscoveredUsbDevice> {
        val usbManager = context.getSystemService(Context.USB_SERVICE) as? UsbManager ?: return emptyList()
        return usbManager.deviceList.values.map { dev ->
            val isPrinter = hasPrinterInterface(dev)
            val label = buildString {
                append(dev.productName?.takeIf { it.isNotBlank() } ?: "USB Device")
                append(" (${dev.vendorId}:${dev.productId})")
            }
            DiscoveredUsbDevice(
                deviceName = dev.deviceName,
                displayName = label,
                vendorId = dev.vendorId,
                productId = dev.productId,
                hasPermission = usbManager.hasPermission(dev),
                isPrinterClass = isPrinter
            )
        }.sortedByDescending { it.isPrinterClass }
    }

    fun requestUsbPermission(deviceName: String): Boolean {
        val usbManager = context.getSystemService(Context.USB_SERVICE) as? UsbManager ?: return false
        val device = usbManager.deviceList[deviceName] ?: return false
        if (usbManager.hasPermission(device)) return true
        val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            PendingIntent.FLAG_MUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        } else {
            PendingIntent.FLAG_UPDATE_CURRENT
        }
        val intent = PendingIntent.getBroadcast(
            context,
            device.deviceId,
            Intent(ACTION_USB_PERMISSION).setPackage(context.packageName),
            flags
        )
        usbManager.requestPermission(device, intent)
        return false
    }

    suspend fun sendBytes(profile: PrinterProfile, data: ByteArray): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                when (profile.connectionType) {
                    ConnectionType.BLUETOOTH -> sendViaBluetooth(profile.address, data)
                    ConnectionType.WIFI_TCP -> sendViaTcp(profile.address, profile.port, data)
                    ConnectionType.USB -> sendViaUsb(profile.address, data)
                }
            }
        }

    suspend fun testConnection(profile: PrinterProfile): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                when (profile.connectionType) {
                    ConnectionType.BLUETOOTH -> testBluetooth(profile.address)
                    ConnectionType.WIFI_TCP -> testTcp(profile.address, profile.port)
                    ConnectionType.USB -> testUsb(profile.address)
                }
            }
        }

    @SuppressLint("MissingPermission")
    private fun testBluetooth(macAddress: String) {
        if (!hasBluetoothPermission()) {
            throw SecurityException("يرجى منح إذن البلوتوث أولاً")
        }
        val manager = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
        val adapter = manager?.adapter ?: throw IOException("البلوتوث غير مدعوم على هذا الجهاز")
        if (!adapter.isEnabled) throw IOException("البلوتوث مغلق، يرجى تشغيله")
        val device = adapter.getRemoteDevice(macAddress)
        val socket = openBluetoothSocket(adapter, device)
        socket.close()
    }

    @SuppressLint("MissingPermission")
    private fun sendViaBluetooth(macAddress: String, data: ByteArray) {
        if (!hasBluetoothPermission()) {
            throw SecurityException("يرجى منح إذن البلوتوث أولاً")
        }
        val manager = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
        val adapter = manager?.adapter ?: throw IOException("البلوتوث غير مدعوم على هذا الجهاز")
        if (!adapter.isEnabled) throw IOException("البلوتوث مغلق، يرجى تشغيله")

        val device = adapter.getRemoteDevice(macAddress)
        var socket: BluetoothSocket? = null
        try {
            socket = openBluetoothSocket(adapter, device)
            val out = socket.outputStream
            val chunkSize = 1024
            var offset = 0
            while (offset < data.size) {
                val len = minOf(chunkSize, data.size - offset)
                out.write(data, offset, len)
                out.flush()
                offset += len
                if (offset < data.size) {
                    Thread.sleep(6)
                }
            }
            Thread.sleep(120)
        } finally {
            runCatching { socket?.close() }
        }
    }

    @SuppressLint("MissingPermission")
    private fun openBluetoothSocket(adapter: BluetoothAdapter, device: BluetoothDevice): BluetoothSocket {
        if (adapter.isDiscovering) {
            runCatching { adapter.cancelDiscovery() }
        }
        return try {
            val secure = device.createRfcommSocketToServiceRecord(SPP_UUID)
            secure.connect()
            secure
        } catch (firstErr: IOException) {
            try {
                val insecure = device.createInsecureRfcommSocketToServiceRecord(SPP_UUID)
                insecure.connect()
                insecure
            } catch (secondErr: IOException) {
                throw IOException("تعذر الاتصال بطابعة البلوتوث (${device.address}): ${secondErr.message}", secondErr)
            }
        }
    }

    private fun testTcp(host: String, port: Int) {
        Socket().use { socket ->
            socket.connect(InetSocketAddress(host.trim(), port), 4500)
        }
    }

    private fun sendViaTcp(host: String, port: Int, data: ByteArray) {
        if (host.isBlank()) throw IOException("عنوان IP غير صالح")
        Socket().use { socket ->
            socket.tcpNoDelay = true
            socket.soTimeout = 7000
            socket.connect(InetSocketAddress(host.trim(), port), 5000)
            val out = socket.getOutputStream()
            out.write(data)
            out.flush()
        }
    }

    private fun testUsb(deviceKey: String) {
        val usbManager = context.getSystemService(Context.USB_SERVICE) as? UsbManager
            ?: throw IOException("خدمة USB غير متوفرة")
        val device = findUsbDevice(usbManager, deviceKey)
            ?: throw IOException("طابعة USB غير متصلة حالياً")
        if (!usbManager.hasPermission(device)) {
            requestUsbPermission(device.deviceName)
            throw SecurityException("يرجى الموافقة على إذن طابعة USB ثم إعادة المحاولة")
        }
    }

    private fun sendViaUsb(deviceKey: String, data: ByteArray) {
        val usbManager = context.getSystemService(Context.USB_SERVICE) as? UsbManager
            ?: throw IOException("خدمة USB غير متوفرة")
        val device = findUsbDevice(usbManager, deviceKey)
            ?: throw IOException("طابعة USB غير متصلة حالياً")
        if (!usbManager.hasPermission(device)) {
            requestUsbPermission(device.deviceName)
            throw SecurityException("يرجى الموافقة على إذن طابعة USB ثم إعادة المحاولة")
        }

        val (usbInterface, endpoint) = findBulkOutEndpoint(device)
            ?: throw IOException("لم يتم العثور على قناة إرسال USB BULK OUT")

        val connection = usbManager.openDevice(device)
            ?: throw IOException("تعذر فتح اتصال USB")

        try {
            if (!connection.claimInterface(usbInterface, true)) {
                throw IOException("تعذر حجز واجهة USB للطابعة")
            }
            val chunkSize = maxOf(512, endpoint.maxPacketSize * 8).coerceAtMost(4096)
            var offset = 0
            while (offset < data.size) {
                val len = minOf(chunkSize, data.size - offset)
                val slice = data.copyOfRange(offset, offset + len)
                val written = connection.bulkTransfer(endpoint, slice, slice.size, 5000)
                if (written < 0) {
                    throw IOException("فشل إرسال البيانات عبر USB")
                }
                offset += len
            }
        } finally {
            runCatching { connection.releaseInterface(usbInterface) }
            runCatching { connection.close() }
        }
    }

    private fun findUsbDevice(usbManager: UsbManager, key: String): UsbDevice? {
        usbManager.deviceList[key]?.let { return it }
        // Fallback match by vendorId:productId
        return usbManager.deviceList.values.firstOrNull {
            "${it.vendorId}:${it.productId}" == key
        } ?: usbManager.deviceList.values.firstOrNull { hasPrinterInterface(it) }
    }

    private fun hasPrinterInterface(device: UsbDevice): Boolean {
        for (i in 0 until device.interfaceCount) {
            if (device.getInterface(i).interfaceClass == UsbConstants.USB_CLASS_PRINTER) {
                return true
            }
        }
        return false
    }

    private fun findBulkOutEndpoint(device: UsbDevice): Pair<UsbInterface, UsbEndpoint>? {
        // Prefer USB_CLASS_PRINTER interface first
        val interfaces = (0 until device.interfaceCount).map { device.getInterface(it) }
            .sortedByDescending { it.interfaceClass == UsbConstants.USB_CLASS_PRINTER }
        for (iface in interfaces) {
            for (e in 0 until iface.endpointCount) {
                val ep = iface.getEndpoint(e)
                if (ep.type == UsbConstants.USB_ENDPOINT_XFER_BULK &&
                    ep.direction == UsbConstants.USB_DIR_OUT
                ) {
                    return iface to ep
                }
            }
        }
        return null
    }
}

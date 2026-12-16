package com.example.service

import android.app.Notification
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.util.Base64
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.RawPrintApplication
import com.example.data.model.PrintSource
import com.example.escpos.EscPosEngine
import com.example.transport.PrinterRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.security.MessageDigest

data class BridgeRuntimeState(
    val isRunning: Boolean = false,
    val tcpPort: Int = 9100,
    val httpPort: Int = 40213,
    val jobsProcessed: Int = 0,
    val lastActivity: String? = null
)

class PrintBridgeService : Service() {

    companion object {
        const val CHANNEL_ID = "rawprint_service_channel"
        private const val NOTIFICATION_ID = 4021
        const val ACTION_START = "com.example.action.START_BRIDGE"
        const val ACTION_STOP = "com.example.action.STOP_BRIDGE"

        private val _runtimeState = MutableStateFlow(BridgeRuntimeState())
        val runtimeState: StateFlow<BridgeRuntimeState> = _runtimeState.asStateFlow()

        fun start(context: Context) {
            val intent = Intent(context, PrintBridgeService::class.java).apply {
                action = ACTION_START
            }
            ContextCompat.startForegroundService(context, intent)
        }

        fun stop(context: Context) {
            val intent = Intent(context, PrintBridgeService::class.java).apply {
                action = ACTION_STOP
            }
            context.startService(intent)
        }
    }

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private lateinit var repository: PrinterRepository

    private var tcpServerSocket: ServerSocket? = null
    private var httpServerSocket: ServerSocket? = null
    private var serverJob: Job? = null

    override fun onCreate() {
        super.onCreate()
        repository = (application as RawPrintApplication).repository
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            serviceScope.launch {
                repository.preferences.setServiceEnabled(false)
            }
            stopServers()
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return START_NOT_STICKY
        }

        startForegroundCompat()
        if (serverJob == null || serverJob?.isActive != true) {
            startBridgeServers()
        }
        return START_STICKY
    }

    override fun onDestroy() {
        stopServers()
        serviceScope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun startForegroundCompat() {
        val notification = buildNotification()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun buildNotification(): Notification {
        val openAppIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP
            },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val stopIntent = PendingIntent.getService(
            this,
            1,
            Intent(this, PrintBridgeService::class.java).apply { action = ACTION_STOP },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(getString(R.string.service_notification_title))
            .setContentText(getString(R.string.service_notification_body))
            .setOngoing(true)
            .setSilent(true)
            .setContentIntent(openAppIntent)
            .addAction(0, getString(R.string.service_action_stop), stopIntent)
            .build()
    }

    private fun startBridgeServers() {
        serverJob?.cancel()
        serverJob = serviceScope.launch {
            val settings = repository.preferences.getSettingsOnce()
            val tcpPort = settings.tcpPort
            val httpPort = settings.httpPort

            _runtimeState.update {
                it.copy(isRunning = true, tcpPort = tcpPort, httpPort = httpPort)
            }

            launch { runRawTcpServer(tcpPort) }
            launch { runHttpWebSocketServer(httpPort) }
        }
    }

    private fun stopServers() {
        runCatching { tcpServerSocket?.close() }
        runCatching { httpServerSocket?.close() }
        tcpServerSocket = null
        httpServerSocket = null
        serverJob?.cancel()
        serverJob = null
        _runtimeState.update { it.copy(isRunning = false) }
    }

    private suspend fun runRawTcpServer(port: Int) {
        try {
            val server = ServerSocket(port, 16, InetAddress.getByName("127.0.0.1")).apply {
                reuseAddress = true
            }
            tcpServerSocket = server
            while (serviceScope.isActive && !server.isClosed) {
                val client = server.accept()
                serviceScope.launch { handleRawTcpClient(client) }
            }
        } catch (_: Exception) {
            // Closed or port busy
        }
    }

    private suspend fun handleRawTcpClient(socket: Socket) {
        socket.use { s ->
            s.soTimeout = 1500
            val buffer = ByteArray(4096)
            val payload = ByteArrayOutputStream()
            val input = s.getInputStream()
            while (true) {
                val read = try {
                    input.read(buffer)
                } catch (_: Exception) {
                    -1
                }
                if (read <= 0) break
                payload.write(buffer, 0, read)
            }
            val bytes = payload.toByteArray()
            if (bytes.isNotEmpty()) {
                val res = repository.dispatchRawBytes(
                    bytes = bytes,
                    source = PrintSource.BRIDGE_TCP,
                    summary = "طباعة محلية عبر TCP :${_runtimeState.value.tcpPort}"
                )
                _runtimeState.update {
                    it.copy(
                        jobsProcessed = it.jobsProcessed + 1,
                        lastActivity = if (res.isSuccess) "تمت طباعة TCP (${bytes.size} بايت)" else res.exceptionOrNull()?.message
                    )
                }
            }
        }
    }

    private suspend fun runHttpWebSocketServer(port: Int) {
        try {
            val server = ServerSocket(port, 16, InetAddress.getByName("127.0.0.1")).apply {
                reuseAddress = true
            }
            httpServerSocket = server
            while (serviceScope.isActive && !server.isClosed) {
                val client = server.accept()
                serviceScope.launch { handleHttpOrWsClient(client) }
            }
        } catch (_: Exception) {
            // Closed or port busy
        }
    }

    private suspend fun handleHttpOrWsClient(socket: Socket) {
        socket.use { s ->
            val input = BufferedInputStream(s.getInputStream())
            val output = s.getOutputStream()

            val headerBytes = readUntilDoubleCrlf(input) ?: return
            val headerText = headerBytes.toString(Charsets.UTF_8)
            val lines = headerText.split("\r\n")
            if (lines.isEmpty()) return

            val requestLine = lines[0]
            val headers = mutableMapOf<String, String>()
            for (i in 1 until lines.size) {
                val idx = lines[i].indexOf(':')
                if (idx > 0) {
                    headers[lines[i].substring(0, idx).trim().lowercase()] =
                        lines[i].substring(idx + 1).trim()
                }
            }

            if (headers["upgrade"]?.equals("websocket", ignoreCase = true) == true) {
                handleWebSocketSession(headers, input, output)
                return
            }

            val parts = requestLine.split(" ")
            val method = parts.getOrNull(0)?.uppercase() ?: "GET"
            val path = parts.getOrNull(1) ?: "/"

            if (method == "OPTIONS") {
                writeHttpResponse(output, 204, "text/plain", ByteArray(0))
                return
            }

            if (method == "GET" && (path == "/status" || path == "/")) {
                val json = """{"status":"running","app":"RawPrint","free":true,"tcpPort":${_runtimeState.value.tcpPort},"httpPort":${_runtimeState.value.httpPort}}"""
                writeHttpResponse(output, 200, "application/json", json.toByteArray(Charsets.UTF_8))
                return
            }

            val contentLength = headers["content-length"]?.toIntOrNull() ?: 0
            val bodyBytes = if (contentLength > 0) readExactBytes(input, contentLength) else ByteArray(0)

            val printBytes = parseBridgePayload(bodyBytes, headers["content-type"])
            if (printBytes.isEmpty()) {
                writeHttpResponse(output, 400, "application/json", """{"ok":false,"error":"empty_payload"}""".toByteArray())
                return
            }

            val result = repository.dispatchRawBytes(
                bytes = printBytes,
                source = PrintSource.BRIDGE_HTTP,
                summary = "طلب طباعة HTTP ($path)"
            )
            _runtimeState.update {
                it.copy(
                    jobsProcessed = it.jobsProcessed + 1,
                    lastActivity = if (result.isSuccess) "تمت طباعة HTTP (${printBytes.size} بايت)" else result.exceptionOrNull()?.message
                )
            }

            if (result.isSuccess) {
                writeHttpResponse(output, 200, "application/json", """{"ok":true}""".toByteArray())
            } else {
                val msg = result.exceptionOrNull()?.message ?: "print_failed"
                val errJson = JSONObject().put("ok", false).put("error", msg).toString()
                writeHttpResponse(output, 500, "application/json", errJson.toByteArray(Charsets.UTF_8))
            }
        }
    }

    private suspend fun handleWebSocketSession(
        headers: Map<String, String>,
        input: InputStream,
        output: OutputStream
    ) {
        val wsKey = headers["sec-websocket-key"] ?: return
        val acceptSeed = wsKey + "258EAFA5-E914-47DA-95CA-C5AB0DC85B11"
        val sha1 = MessageDigest.getInstance("SHA-1").digest(acceptSeed.toByteArray(Charsets.UTF_8))
        val accept = Base64.encodeToString(sha1, Base64.NO_WRAP)

        val handshake = buildString {
            append("HTTP/1.1 101 Switching Protocols\r\n")
            append("Upgrade: websocket\r\n")
            append("Connection: Upgrade\r\n")
            append("Sec-WebSocket-Accept: $accept\r\n\r\n")
        }
        output.write(handshake.toByteArray(Charsets.UTF_8))
        output.flush()

        while (serviceScope.isActive) {
            val frame = readWebSocketFrame(input) ?: break
            if (frame.opcode == 0x8) break // Close
            if (frame.opcode == 0x9) {
                // Ping -> Pong
                writeWebSocketFrame(output, 0xA, frame.payload)
                continue
            }
            if (frame.opcode == 0x1 || frame.opcode == 0x2) {
                val raw = if (frame.opcode == 0x2) {
                    frame.payload
                } else {
                    parseBridgePayload(frame.payload, "text/plain")
                }
                if (raw.isNotEmpty()) {
                    val result = repository.dispatchRawBytes(
                        bytes = raw,
                        source = PrintSource.BRIDGE_HTTP,
                        summary = "طباعة WebSocket (RawBT)"
                    )
                    _runtimeState.update {
                        it.copy(
                            jobsProcessed = it.jobsProcessed + 1,
                            lastActivity = if (result.isSuccess) "تمت طباعة WebSocket" else result.exceptionOrNull()?.message
                        )
                    }
                    val ack = if (result.isSuccess) """{"ok":true}""" else """{"ok":false,"error":"${result.exceptionOrNull()?.message}"}"""
                    writeWebSocketFrame(output, 0x1, ack.toByteArray(Charsets.UTF_8))
                }
            }
        }
    }

    private suspend fun parseBridgePayload(body: ByteArray, contentType: String?): ByteArray {
        if (body.isEmpty()) return ByteArray(0)
        val asText = body.toString(Charsets.UTF_8).trim()
        if (asText.startsWith("{") && asText.endsWith("}")) {
            val json = runCatching { JSONObject(asText) }.getOrNull()
            if (json != null) {
                val b64 = json.optString("base64", "")
                if (b64.isNotBlank()) {
                    return runCatching { Base64.decode(b64, Base64.DEFAULT) }.getOrDefault(ByteArray(0))
                }
                val text = json.optString("text", json.optString("data", ""))
                if (text.isNotBlank()) {
                    val profile = repository.getDefaultOrFirstPrinter()
                    return if (profile != null) {
                        EscPosEngine.buildTextPrintBytes(text, profile)
                    } else {
                        text.toByteArray(Charsets.UTF_8)
                    }
                }
            }
        }
        if (asText.startsWith("base64,", ignoreCase = true)) {
            return runCatching { Base64.decode(asText.substringAfter("base64,"), Base64.DEFAULT) }
                .getOrDefault(body)
        }
        // If plain UTF-8 text without ESC/POS control bytes, render cleanly for Arabic thermal printing
        val looksLikeEscPos = body.any { it == 0x1B.toByte() || it == 0x1D.toByte() }
        if (!looksLikeEscPos && contentType?.contains("text", ignoreCase = true) == true) {
            val profile = repository.getDefaultOrFirstPrinter()
            if (profile != null) {
                return EscPosEngine.buildTextPrintBytes(asText, profile)
            }
        }
        return body
    }

    private fun readUntilDoubleCrlf(input: InputStream): ByteArray? {
        val out = ByteArrayOutputStream()
        var state = 0
        while (out.size() < 16384) {
            val b = input.read()
            if (b == -1) return null
            out.write(b)
            state = when (state) {
                0 -> if (b == '\r'.code) 1 else 0
                1 -> if (b == '\n'.code) 2 else if (b == '\r'.code) 1 else 0
                2 -> if (b == '\r'.code) 3 else 0
                3 -> if (b == '\n'.code) return out.toByteArray() else 0
                else -> 0
            }
        }
        return out.toByteArray()
    }

    private fun readExactBytes(input: InputStream, count: Int): ByteArray {
        val result = ByteArray(count)
        var offset = 0
        while (offset < count) {
            val read = input.read(result, offset, count - offset)
            if (read <= 0) break
            offset += read
        }
        return if (offset == count) result else result.copyOf(offset)
    }

    private fun writeHttpResponse(output: OutputStream, status: Int, contentType: String, body: ByteArray) {
        val statusText = when (status) {
            200 -> "OK"
            204 -> "No Content"
            400 -> "Bad Request"
            else -> "Internal Server Error"
        }
        val headers = buildString {
            append("HTTP/1.1 $status $statusText\r\n")
            append("Content-Type: $contentType; charset=utf-8\r\n")
            append("Content-Length: ${body.size}\r\n")
            append("Access-Control-Allow-Origin: *\r\n")
            append("Access-Control-Allow-Methods: GET, POST, OPTIONS\r\n")
            append("Access-Control-Allow-Headers: Content-Type\r\n")
            append("Connection: close\r\n\r\n")
        }
        output.write(headers.toByteArray(Charsets.UTF_8))
        if (body.isNotEmpty()) output.write(body)
        output.flush()
    }

    private data class WsFrame(val opcode: Int, val payload: ByteArray)

    private fun readWebSocketFrame(input: InputStream): WsFrame? {
        val b1 = input.read()
        val b2 = input.read()
        if (b1 == -1 || b2 == -1) return null
        val opcode = b1 and 0x0F
        val masked = (b2 and 0x80) != 0
        var len = (b2 and 0x7F).toLong()
        if (len == 126L) {
            val hi = input.read()
            val lo = input.read()
            if (hi == -1 || lo == -1) return null
            len = ((hi shl 8) or lo).toLong()
        } else if (len == 127L) {
            var v = 0L
            repeat(8) {
                val b = input.read()
                if (b == -1) return null
                v = (v shl 8) or b.toLong()
            }
            len = v
        }
        if (len > 4 * 1024 * 1024) return null
        val mask = if (masked) readExactBytes(input, 4) else null
        val data = readExactBytes(input, len.toInt())
        if (mask != null && mask.size == 4) {
            for (i in data.indices) {
                data[i] = (data[i].toInt() xor mask[i % 4].toInt()).toByte()
            }
        }
        return WsFrame(opcode, data)
    }

    private fun writeWebSocketFrame(output: OutputStream, opcode: Int, payload: ByteArray) {
        output.write(0x80 or (opcode and 0x0F))
        when {
            payload.size <= 125 -> output.write(payload.size)
            payload.size <= 65535 -> {
                output.write(126)
                output.write((payload.size ushr 8) and 0xFF)
                output.write(payload.size and 0xFF)
            }
            else -> {
                output.write(127)
                val lenLong = payload.size.toLong()
                for (shift in 56 downTo 0 step 8) {
                    output.write(((lenLong ushr shift) and 0xFF).toInt())
                }
            }
        }
        output.write(payload)
        output.flush()
    }
}

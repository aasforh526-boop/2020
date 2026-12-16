package com.example.escpos

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.text.Layout
import android.text.StaticLayout
import android.text.TextDirectionHeuristics
import android.text.TextPaint
import android.util.Base64
import com.example.data.model.ArabicMode
import com.example.data.model.PrinterProfile
import com.example.data.model.TextAlignMode
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.MultiFormatWriter
import com.google.zxing.qrcode.QRCodeWriter
import java.io.ByteArrayOutputStream
import java.nio.charset.Charset
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

object EscPosEngine {

    private val CMD_INIT = byteArrayOf(0x1B, 0x40)
    private val CMD_CUT_PARTIAL = byteArrayOf(0x1D, 0x56, 0x42, 0x00)
    private val CMD_OPEN_DRAWER = byteArrayOf(0x1B, 0x70, 0x00, 0x19, 0xFA.toByte())
    private val CMD_ALIGN_LEFT = byteArrayOf(0x1B, 0x61, 0x00)
    private val CMD_ALIGN_CENTER = byteArrayOf(0x1B, 0x61, 0x01)
    private val CMD_ALIGN_RIGHT = byteArrayOf(0x1B, 0x61, 0x02)
    private val CMD_BOLD_ON = byteArrayOf(0x1B, 0x45, 0x01)
    private val CMD_BOLD_OFF = byteArrayOf(0x1B, 0x45, 0x00)

    fun initBytes(): ByteArray = CMD_INIT

    fun feedBytes(lines: Int): ByteArray {
        val clamped = lines.coerceIn(0, 20)
        return byteArrayOf(0x1B, 0x64, clamped.toByte())
    }

    fun cutBytes(): ByteArray = CMD_CUT_PARTIAL

    fun openDrawerBytes(): ByteArray = CMD_OPEN_DRAWER

    fun buildTextPrintBytes(
        text: String,
        profile: PrinterProfile,
        fontSizePx: Float = 26f,
        align: TextAlignMode = TextAlignMode.START,
        isBold: Boolean = false
    ): ByteArray {
        val out = ByteArrayOutputStream()
        out.write(CMD_INIT)

        if (profile.arabicMode == ArabicMode.RASTER_BITMAP) {
            val bitmap = renderTextToBitmap(
                text = text,
                maxDotsWidth = profile.maxDotsWidth,
                fontSizePx = fontSizePx,
                align = align,
                isBold = isBold
            )
            out.write(bitmapToEscPosRaster(bitmap, profile.maxDotsWidth, dither = false, threshold = profile.darkness))
            bitmap.recycle()
        } else {
            out.write(
                when (align) {
                    TextAlignMode.START -> CMD_ALIGN_RIGHT
                    TextAlignMode.CENTER -> CMD_ALIGN_CENTER
                    TextAlignMode.END -> CMD_ALIGN_LEFT
                }
            )
            out.write(if (isBold) CMD_BOLD_ON else CMD_BOLD_OFF)
            val charset = when (profile.arabicMode) {
                ArabicMode.WINDOWS_1256 -> runCatching { Charset.forName("windows-1256") }.getOrDefault(Charsets.UTF_8)
                else -> Charsets.UTF_8
            }
            if (profile.arabicMode == ArabicMode.WINDOWS_1256) {
                // ESC t 22 (standard Windows-1256 codepage index on many ESC/POS printers)
                out.write(byteArrayOf(0x1B, 0x74, 22))
            }
            out.write(text.toByteArray(charset))
            out.write(byteArrayOf(0x0A))
        }

        if (profile.feedLines > 0) {
            out.write(feedBytes(profile.feedLines))
        }
        if (profile.autoCut) {
            out.write(CMD_CUT_PARTIAL)
        }
        return out.toByteArray()
    }

    fun buildBitmapPrintBytes(
        bitmap: Bitmap,
        profile: PrinterProfile,
        dither: Boolean = true
    ): ByteArray {
        val out = ByteArrayOutputStream()
        out.write(CMD_INIT)
        out.write(bitmapToEscPosRaster(bitmap, profile.maxDotsWidth, dither = dither, threshold = profile.darkness))
        if (profile.feedLines > 0) {
            out.write(feedBytes(profile.feedLines))
        }
        if (profile.autoCut) {
            out.write(CMD_CUT_PARTIAL)
        }
        return out.toByteArray()
    }

    fun buildQrPrintBytes(
        content: String,
        caption: String,
        profile: PrinterProfile
    ): ByteArray {
        val out = ByteArrayOutputStream()
        out.write(CMD_INIT)
        val qrSize = (profile.maxDotsWidth * 0.65f).roundToInt().coerceIn(200, 360)
        val qrBitmap = generateQrCodeBitmap(content, qrSize)
        val composed = if (caption.isNotBlank()) {
            val captionBitmap = renderTextToBitmap(
                text = caption,
                maxDotsWidth = profile.maxDotsWidth,
                fontSizePx = 24f,
                align = TextAlignMode.CENTER,
                isBold = true
            )
            val totalHeight = qrBitmap.height + captionBitmap.height + 24
            val combined = Bitmap.createBitmap(profile.maxDotsWidth, totalHeight, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(combined)
            canvas.drawColor(Color.WHITE)
            canvas.drawBitmap(qrBitmap, (profile.maxDotsWidth - qrBitmap.width) / 2f, 8f, null)
            canvas.drawBitmap(captionBitmap, 0f, qrBitmap.height + 16f, null)
            qrBitmap.recycle()
            captionBitmap.recycle()
            combined
        } else {
            val padded = Bitmap.createBitmap(profile.maxDotsWidth, qrBitmap.height + 16, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(padded)
            canvas.drawColor(Color.WHITE)
            canvas.drawBitmap(qrBitmap, (profile.maxDotsWidth - qrBitmap.width) / 2f, 8f, null)
            qrBitmap.recycle()
            padded
        }
        out.write(bitmapToEscPosRaster(composed, profile.maxDotsWidth, dither = false, threshold = 128))
        composed.recycle()
        if (profile.feedLines > 0) out.write(feedBytes(profile.feedLines))
        if (profile.autoCut) out.write(CMD_CUT_PARTIAL)
        return out.toByteArray()
    }

    fun buildBarcodePrintBytes(
        content: String,
        caption: String,
        profile: PrinterProfile
    ): ByteArray {
        val out = ByteArrayOutputStream()
        out.write(CMD_INIT)
        val barWidth = (profile.maxDotsWidth * 0.88f).roundToInt()
        val barcodeBitmap = generateBarcodeBitmap(content, barWidth, 120)
        val labelText = caption.ifBlank { content }
        val captionBitmap = renderTextToBitmap(
            text = labelText,
            maxDotsWidth = profile.maxDotsWidth,
            fontSizePx = 22f,
            align = TextAlignMode.CENTER,
            isBold = false
        )
        val combined = Bitmap.createBitmap(
            profile.maxDotsWidth,
            barcodeBitmap.height + captionBitmap.height + 20,
            Bitmap.Config.ARGB_8888
        )
        val canvas = Canvas(combined)
        canvas.drawColor(Color.WHITE)
        canvas.drawBitmap(barcodeBitmap, (profile.maxDotsWidth - barcodeBitmap.width) / 2f, 8f, null)
        canvas.drawBitmap(captionBitmap, 0f, barcodeBitmap.height + 12f, null)
        barcodeBitmap.recycle()
        captionBitmap.recycle()

        out.write(bitmapToEscPosRaster(combined, profile.maxDotsWidth, dither = false, threshold = 128))
        combined.recycle()
        if (profile.feedLines > 0) out.write(feedBytes(profile.feedLines))
        if (profile.autoCut) out.write(CMD_CUT_PARTIAL)
        return out.toByteArray()
    }

    fun buildTestReceiptBitmap(profile: PrinterProfile): Bitmap {
        val width = profile.maxDotsWidth
        val bodyText = buildString {
            appendLine("===============================")
            appendLine("RawPrint - طباعة حرارية مجانية")
            appendLine("===============================")
            appendLine("الطابعة: ${profile.name}")
            appendLine("الاتصال: ${profile.connectionType.name}")
            appendLine("العنوان: ${profile.address}")
            appendLine("عرض الورق: ${profile.paperWidthMm}mm ($width dots)")
            appendLine("الوضع العربي: ${profile.arabicMode.name}")
            appendLine("-------------------------------")
            appendLine("اختبار الحروف العربية المتصلة:")
            appendLine("بسم الله الرحمن الرحيم")
            appendLine("فاتورة مبيعات رقم #1042")
            appendLine("الإجمالي: 245.50 ج.م")
            appendLine("-------------------------------")
            appendLine("English / Numbers: 0123456789")
            appendLine("الحالة: متصل وجاهز للعمل الدائم")
        }
        val textBmp = renderTextToBitmap(
            text = bodyText,
            maxDotsWidth = width,
            fontSizePx = if (width <= 384) 21f else 24f,
            align = TextAlignMode.CENTER,
            isBold = false
        )
        val qrSize = if (width <= 384) 170 else 210
        val qrBmp = generateQrCodeBitmap("rawprint://test-ok/${profile.name}", qrSize)
        val totalHeight = textBmp.height + qrBmp.height + 28
        val combined = Bitmap.createBitmap(width, totalHeight, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(combined)
        canvas.drawColor(Color.WHITE)
        canvas.drawBitmap(textBmp, 0f, 0f, null)
        canvas.drawBitmap(qrBmp, (width - qrBmp.width) / 2f, textBmp.height + 10f, null)
        textBmp.recycle()
        qrBmp.recycle()
        return combined
    }

    fun buildTestReceiptBytes(profile: PrinterProfile): ByteArray {
        val bmp = buildTestReceiptBitmap(profile)
        val bytes = buildBitmapPrintBytes(bmp, profile, dither = false)
        bmp.recycle()
        return bytes
    }

    fun renderPdfToEscPosBytes(
        pfd: ParcelFileDescriptor,
        profile: PrinterProfile,
        onPageProgress: ((Int, Int) -> Unit)? = null
    ): ByteArray {
        val out = ByteArrayOutputStream()
        out.write(CMD_INIT)
        PdfRenderer(pfd).use { renderer ->
            val pageCount = renderer.pageCount
            for (index in 0 until pageCount) {
                onPageProgress?.invoke(index + 1, pageCount)
                renderer.openPage(index).use { page ->
                    val targetWidth = profile.maxDotsWidth
                    val scale = targetWidth.toFloat() / max(1, page.width)
                    val targetHeight = max(1, (page.height * scale).roundToInt())
                    val bitmap = Bitmap.createBitmap(targetWidth, targetHeight, Bitmap.Config.ARGB_8888)
                    val canvas = Canvas(bitmap)
                    canvas.drawColor(Color.WHITE)
                    page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_PRINT)
                    val trimmed = trimBottomWhitespace(bitmap, paddingBottom = 20)
                    out.write(bitmapToEscPosRaster(trimmed, targetWidth, dither = true, threshold = profile.darkness))
                    if (trimmed !== bitmap) trimmed.recycle()
                    bitmap.recycle()
                }
            }
        }
        if (profile.feedLines > 0) out.write(feedBytes(profile.feedLines))
        if (profile.autoCut) out.write(CMD_CUT_PARTIAL)
        return out.toByteArray()
    }

    fun decodeRawBtUri(uri: Uri): ByteArray {
        val raw = uri.toString()
        val payload = when {
            raw.startsWith("rawbt:base64,", ignoreCase = true) ->
                raw.substringAfter("rawbt:base64,")
            raw.startsWith("rawbt://base64,", ignoreCase = true) ->
                raw.substringAfter("rawbt://base64,")
            !uri.getQueryParameter("base64").isNullOrEmpty() ->
                uri.getQueryParameter("base64")!!
            !uri.getQueryParameter("data").isNullOrEmpty() ->
                return uri.getQueryParameter("data")!!.toByteArray(Charsets.UTF_8)
            raw.startsWith("rawbt:", ignoreCase = true) ->
                raw.substringAfter("rawbt:").removePrefix("//")
            else -> raw
        }

        return runCatching {
            Base64.decode(Uri.decode(payload).trim(), Base64.DEFAULT)
        }.getOrElse {
            Uri.decode(payload).toByteArray(Charsets.UTF_8)
        }
    }

    fun renderTextToBitmap(
        text: String,
        maxDotsWidth: Int,
        fontSizePx: Float = 24f,
        align: TextAlignMode = TextAlignMode.START,
        isBold: Boolean = false
    ): Bitmap {
        val padding = 10
        val usableWidth = max(64, maxDotsWidth - padding * 2)
        val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            textSize = fontSizePx
            typeface = Typeface.create(Typeface.DEFAULT, if (isBold) Typeface.BOLD else Typeface.NORMAL)
        }

        val layoutAlign = when (align) {
            TextAlignMode.START -> Layout.Alignment.ALIGN_NORMAL
            TextAlignMode.CENTER -> Layout.Alignment.ALIGN_CENTER
            TextAlignMode.END -> Layout.Alignment.ALIGN_OPPOSITE
        }

        val layout = StaticLayout.Builder
            .obtain(text, 0, text.length, paint, usableWidth)
            .setAlignment(layoutAlign)
            .setTextDirection(TextDirectionHeuristics.ANYRTL_LTR)
            .setLineSpacing(4f, 1.1f)
            .setIncludePad(true)
            .build()

        val bitmapHeight = max(32, layout.height + padding * 2)
        val bitmap = Bitmap.createBitmap(maxDotsWidth, bitmapHeight, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(Color.WHITE)
        canvas.save()
        canvas.translate(padding.toFloat(), padding.toFloat())
        layout.draw(canvas)
        canvas.restore()
        return bitmap
    }

    fun previewMonochromeBitmap(
        source: Bitmap,
        maxDotsWidth: Int,
        dither: Boolean,
        threshold: Int = 128
    ): Bitmap {
        val scaled = scaleToWidth(source, maxDotsWidth)
        val mono = toMonochromePixels(scaled, dither, threshold)
        val result = Bitmap.createBitmap(scaled.width, scaled.height, Bitmap.Config.ARGB_8888)
        val pixels = IntArray(scaled.width * scaled.height)
        for (i in mono.indices) {
            pixels[i] = if (mono[i]) Color.BLACK else Color.WHITE
        }
        result.setPixels(pixels, 0, scaled.width, 0, 0, scaled.width, scaled.height)
        if (scaled !== source) scaled.recycle()
        return result
    }

    fun generateQrCodeBitmap(content: String, sizePx: Int): Bitmap {
        val hints = mapOf(
            EncodeHintType.CHARACTER_SET to "UTF-8",
            EncodeHintType.MARGIN to 1
        )
        val matrix = QRCodeWriter().encode(content.ifBlank { "RawPrint" }, BarcodeFormat.QR_CODE, sizePx, sizePx, hints)
        val width = matrix.width
        val height = matrix.height
        val pixels = IntArray(width * height)
        for (y in 0 until height) {
            val offset = y * width
            for (x in 0 until width) {
                pixels[offset + x] = if (matrix.get(x, y)) Color.BLACK else Color.WHITE
            }
        }
        return Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).apply {
            setPixels(pixels, 0, width, 0, 0, width, height)
        }
    }

    fun generateBarcodeBitmap(content: String, widthPx: Int, heightPx: Int): Bitmap {
        val safeContent = content.ifBlank { "1234567890" }
        val matrix = MultiFormatWriter().encode(safeContent, BarcodeFormat.CODE_128, widthPx, heightPx)
        val width = matrix.width
        val height = matrix.height
        val pixels = IntArray(width * height)
        for (y in 0 until height) {
            val offset = y * width
            for (x in 0 until width) {
                pixels[offset + x] = if (matrix.get(x, y)) Color.BLACK else Color.WHITE
            }
        }
        return Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).apply {
            setPixels(pixels, 0, width, 0, 0, width, height)
        }
    }

    /**
     * Converts any Bitmap into ESC/POS GS v 0 raster slices (max 256 rows per slice for buffer safety).
     */
    fun bitmapToEscPosRaster(
        source: Bitmap,
        maxDotsWidth: Int,
        dither: Boolean = true,
        threshold: Int = 128
    ): ByteArray {
        val scaled = scaleToWidth(source, maxDotsWidth)
        val width = scaled.width
        val height = scaled.height
        val mono = toMonochromePixels(scaled, dither, threshold)
        if (scaled !== source) scaled.recycle()

        val bytesPerRow = (width + 7) / 8
        val xL = (bytesPerRow and 0xFF).toByte()
        val xH = ((bytesPerRow shr 8) and 0xFF).toByte()

        val out = ByteArrayOutputStream()
        val sliceHeight = 256
        var yStart = 0
        while (yStart < height) {
            val rows = min(sliceHeight, height - yStart)
            val yL = (rows and 0xFF).toByte()
            val yH = ((rows shr 8) and 0xFF).toByte()
            out.write(byteArrayOf(0x1D, 0x76, 0x30, 0x00, xL, xH, yL, yH))

            for (y in yStart until (yStart + rows)) {
                val rowOffset = y * width
                for (byteIdx in 0 until bytesPerRow) {
                    var b = 0
                    for (bit in 0 until 8) {
                        val x = byteIdx * 8 + bit
                        if (x < width && mono[rowOffset + x]) {
                            b = b or (1 shl (7 - bit))
                        }
                    }
                    out.write(b)
                }
            }
            yStart += rows
        }
        return out.toByteArray()
    }

    private fun scaleToWidth(source: Bitmap, maxDotsWidth: Int): Bitmap {
        if (source.width == maxDotsWidth) return source
        val ratio = maxDotsWidth.toFloat() / max(1, source.width)
        val targetHeight = max(1, (source.height * ratio).roundToInt())
        return Bitmap.createScaledBitmap(source, maxDotsWidth, targetHeight, true)
    }

    private fun toMonochromePixels(bitmap: Bitmap, dither: Boolean, threshold: Int): BooleanArray {
        val width = bitmap.width
        val height = bitmap.height
        val argb = IntArray(width * height)
        bitmap.getPixels(argb, 0, width, 0, 0, width, height)

        val luma = FloatArray(width * height)
        for (i in argb.indices) {
            val c = argb[i]
            val a = (c ushr 24) and 0xFF
            if (a < 128) {
                luma[i] = 255f
            } else {
                val r = (c ushr 16) and 0xFF
                val g = (c ushr 8) and 0xFF
                val b = c and 0xFF
                luma[i] = 0.299f * r + 0.587f * g + 0.114f * b
            }
        }

        val mono = BooleanArray(width * height)
        val cutOff = threshold.coerceIn(40, 220).toFloat()

        if (!dither) {
            for (i in luma.indices) {
                mono[i] = luma[i] < cutOff
            }
            return mono
        }

        // Floyd-Steinberg error diffusion dithering for clean thermal photos
        for (y in 0 until height) {
            for (x in 0 until width) {
                val idx = y * width + x
                val oldPixel = luma[idx]
                val isBlack = oldPixel < cutOff
                mono[idx] = isBlack
                val newPixel = if (isBlack) 0f else 255f
                val err = oldPixel - newPixel

                if (x + 1 < width) luma[idx + 1] += err * (7f / 16f)
                if (y + 1 < height) {
                    val nextRow = (y + 1) * width
                    if (x - 1 >= 0) luma[nextRow + x - 1] += err * (3f / 16f)
                    luma[nextRow + x] += err * (5f / 16f)
                    if (x + 1 < width) luma[nextRow + x + 1] += err * (1f / 16f)
                }
            }
        }
        return mono
    }

    private fun trimBottomWhitespace(bitmap: Bitmap, paddingBottom: Int): Bitmap {
        val width = bitmap.width
        val height = bitmap.height
        val rowPixels = IntArray(width)
        var lastInkRow = height - 1
        while (lastInkRow > 32) {
            bitmap.getPixels(rowPixels, 0, width, 0, lastInkRow, width, 1)
            val hasInk = rowPixels.any { c ->
                val r = (c ushr 16) and 0xFF
                val g = (c ushr 8) and 0xFF
                val b = c and 0xFF
                (r < 245 || g < 245 || b < 245)
            }
            if (hasInk) break
            lastInkRow--
        }
        val targetHeight = min(height, max(64, lastInkRow + paddingBottom))
        return if (targetHeight < height - 16) {
            Bitmap.createBitmap(bitmap, 0, 0, width, targetHeight)
        } else {
            bitmap
        }
    }
}

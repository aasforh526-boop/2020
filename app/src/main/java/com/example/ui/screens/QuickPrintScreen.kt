package com.example.ui.screens

import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.FormatAlignLeft
import androidx.compose.material.icons.automirrored.filled.FormatAlignRight
import androidx.compose.material.icons.filled.FormatAlignCenter
import androidx.compose.material.icons.filled.FormatBold
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.PrinterProfile
import com.example.data.model.TextAlignMode
import com.example.escpos.EscPosEngine
import com.example.ui.theme.ReceiptInkColor
import com.example.ui.theme.ReceiptPaperColor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

private enum class StudioMode(val label: String) {
    TEXT("نص"),
    IMAGE("صورة"),
    PDF("PDF"),
    QR("QR / باركود")
}

@Composable
fun QuickPrintScreen(
    defaultPrinter: PrinterProfile?,
    isBusy: Boolean,
    decodeBitmapForPreview: suspend (Uri) -> Bitmap?,
    onPrintText: (String, Float, TextAlignMode, Boolean) -> Unit,
    onPrintImage: (Uri, Boolean) -> Unit,
    onPrintPdf: (Uri) -> Unit,
    onPrintQrOrBarcode: (String, String, Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    var mode by remember { mutableStateOf(StudioMode.TEXT) }

    // Text mode state
    var receiptText by remember {
        mutableStateOf(
            "مرحباً بكم في متجرنا\n" +
                "------------------------\n" +
                "صنف تجريبي 1      50.00\n" +
                "صنف تجريبي 2      75.00\n" +
                "------------------------\n" +
                "الإجمالي: 125.00 ج.م\n" +
                "شكراً لزيارتكم"
        )
    }
    var fontSizePx by remember { mutableFloatStateOf(24f) }
    var textAlign by remember { mutableStateOf(TextAlignMode.START) }
    var isBold by remember { mutableStateOf(false) }

    // Image mode state
    var selectedImageUri by remember { mutableStateOf<Uri?>(null) }
    var ditherImage by remember { mutableStateOf(true) }
    var previewMonoBitmap by remember { mutableStateOf<Bitmap?>(null) }

    // PDF mode state
    var selectedPdfUri by remember { mutableStateOf<Uri?>(null) }

    // QR / Barcode mode state
    var isQrMode by remember { mutableStateOf(true) }
    var codeContent by remember { mutableStateOf("https://example.com/invoice/1042") }
    var codeCaption by remember { mutableStateOf("فاتورة رقم #1042") }
    var codePreviewBitmap by remember { mutableStateOf<Bitmap?>(null) }

    val imagePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
        onResult = { uri -> if (uri != null) selectedImageUri = uri }
    )

    val pdfPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
        onResult = { uri -> if (uri != null) selectedPdfUri = uri }
    )

    val maxDots = defaultPrinter?.maxDotsWidth ?: 576

    LaunchedEffect(selectedImageUri, ditherImage, maxDots) {
        val uri = selectedImageUri ?: return@LaunchedEffect
        previewMonoBitmap = withContext(Dispatchers.IO) {
            val raw = decodeBitmapForPreview(uri) ?: return@withContext null
            val mono = EscPosEngine.previewMonochromeBitmap(raw, maxDots, ditherImage)
            raw.recycle()
            mono
        }
    }

    LaunchedEffect(codeContent, isQrMode) {
        codePreviewBitmap = withContext(Dispatchers.IO) {
            runCatching {
                if (isQrMode) {
                    EscPosEngine.generateQrCodeBitmap(codeContent, 280)
                } else {
                    EscPosEngine.generateBarcodeBitmap(codeContent, 420, 120)
                }
            }.getOrNull()
        }
    }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 640.dp),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item {
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    StudioMode.entries.forEachIndexed { index, item ->
                        SegmentedButton(
                            selected = mode == item,
                            onClick = { mode = item },
                            shape = SegmentedButtonDefaults.itemShape(index, StudioMode.entries.size),
                            icon = {
                                val icon = when (item) {
                                    StudioMode.TEXT -> Icons.Default.TextFields
                                    StudioMode.IMAGE -> Icons.Default.Image
                                    StudioMode.PDF -> Icons.Default.PictureAsPdf
                                    StudioMode.QR -> Icons.Default.QrCode2
                                }
                                Icon(icon, contentDescription = null, modifier = Modifier.size(16.dp))
                            }
                        ) {
                            Text(item.label, maxLines = 1)
                        }
                    }
                }
            }

            when (mode) {
                StudioMode.TEXT -> {
                    item {
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            shape = MaterialTheme.shapes.medium
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                OutlinedTextField(
                                    value = receiptText,
                                    onValueChange = { receiptText = it },
                                    label = { Text("نص الفاتورة أو الإيصال (عربي / English)") },
                                    minLines = 5,
                                    maxLines = 10,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("quick_text_input")
                                )

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    FilterChip(
                                        selected = textAlign == TextAlignMode.START,
                                        onClick = { textAlign = TextAlignMode.START },
                                        label = { Icon(Icons.AutoMirrored.Filled.FormatAlignRight, contentDescription = "محاذاة لليمين") }
                                    )
                                    FilterChip(
                                        selected = textAlign == TextAlignMode.CENTER,
                                        onClick = { textAlign = TextAlignMode.CENTER },
                                        label = { Icon(Icons.Default.FormatAlignCenter, contentDescription = "توسيط") }
                                    )
                                    FilterChip(
                                        selected = textAlign == TextAlignMode.END,
                                        onClick = { textAlign = TextAlignMode.END },
                                        label = { Icon(Icons.AutoMirrored.Filled.FormatAlignLeft, contentDescription = "محاذاة لليسار") }
                                    )
                                    Spacer(modifier = Modifier.weight(1f))
                                    FilterChip(
                                        selected = isBold,
                                        onClick = { isBold = !isBold },
                                        label = { Text("عريض") },
                                        leadingIcon = { Icon(Icons.Default.FormatBold, contentDescription = null, Modifier.size(16.dp)) }
                                    )
                                }

                                Column {
                                    Text(
                                        text = "حجم الخط: ${fontSizePx.roundToInt()} px",
                                        style = MaterialTheme.typography.labelMedium
                                    )
                                    Slider(
                                        value = fontSizePx,
                                        onValueChange = { fontSizePx = it },
                                        valueRange = 16f..42f
                                    )
                                }

                                Button(
                                    onClick = { onPrintText(receiptText, fontSizePx, textAlign, isBold) },
                                    enabled = !isBusy,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(50.dp)
                                        .testTag("print_text_btn")
                                ) {
                                    Icon(Icons.Default.Print, contentDescription = null)
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text("طباعة النص الآن")
                                }
                            }
                        }
                    }

                    // Realistic Thermal Paper Preview
                    item {
                        Text(
                            text = "معاينة الورق الحراري (${defaultPrinter?.paperWidthMm ?: 80}mm)",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        ThermalPaperPreview(
                            text = receiptText,
                            fontSizePx = fontSizePx,
                            align = textAlign,
                            isBold = isBold
                        )
                    }
                }

                StudioMode.IMAGE -> {
                    item {
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            shape = MaterialTheme.shapes.medium
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                OutlinedButton(
                                    onClick = {
                                        imagePicker.launch(
                                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                        )
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(48.dp)
                                        .testTag("pick_image_btn")
                                ) {
                                    Icon(Icons.Default.Image, contentDescription = null)
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(if (selectedImageUri == null) "اختيار صورة من الجهاز" else "تغيير الصورة")
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("تحويل حراري متدرج (Dithering)", style = MaterialTheme.typography.bodyLarge)
                                        Text(
                                            "مناسب للصور الفوتوغرافية والشعارات الظلية",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Switch(checked = ditherImage, onCheckedChange = { ditherImage = it })
                                }

                                previewMonoBitmap?.let { bmp ->
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(ReceiptPaperColor)
                                            .padding(12.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Image(
                                            bitmap = bmp.asImageBitmap(),
                                            contentDescription = "معاينة الصورة الحرارية",
                                            contentScale = ContentScale.FillWidth,
                                            modifier = Modifier.fillMaxWidth(0.85f)
                                        )
                                    }
                                }

                                Button(
                                    onClick = { selectedImageUri?.let { onPrintImage(it, ditherImage) } },
                                    enabled = !isBusy && selectedImageUri != null,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(50.dp)
                                        .testTag("print_image_btn")
                                ) {
                                    Icon(Icons.Default.Print, contentDescription = null)
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text("طباعة الصورة")
                                }
                            }
                        }
                    }
                }

                StudioMode.PDF -> {
                    item {
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            shape = MaterialTheme.shapes.medium
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Text(
                                    text = "طباعة فواتير ومستندات PDF",
                                    style = MaterialTheme.typography.titleMedium
                                )
                                Text(
                                    text = "يمكنك أيضاً طباعة ملفات PDF مباشرة من Chrome أو أي تطبيق عبر قائمة الطباعة في أندرويد واختيار RawPrint Thermal.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )

                                OutlinedButton(
                                    onClick = { pdfPicker.launch(arrayOf("application/pdf")) },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(48.dp)
                                        .testTag("pick_pdf_btn")
                                ) {
                                    Icon(Icons.Default.PictureAsPdf, contentDescription = null)
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(if (selectedPdfUri == null) "اختيار ملف PDF" else "تم اختيار الملف • تغيير")
                                }

                                selectedPdfUri?.let { uri ->
                                    Text(
                                        text = uri.lastPathSegment ?: uri.toString(),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }

                                Button(
                                    onClick = { selectedPdfUri?.let(onPrintPdf) },
                                    enabled = !isBusy && selectedPdfUri != null,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(50.dp)
                                        .testTag("print_pdf_btn")
                                ) {
                                    Icon(Icons.Default.Print, contentDescription = null)
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text("طباعة ملف PDF")
                                }
                            }
                        }
                    }
                }

                StudioMode.QR -> {
                    item {
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            shape = MaterialTheme.shapes.medium
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    FilterChip(
                                        selected = isQrMode,
                                        onClick = { isQrMode = true },
                                        label = { Text("QR Code") }
                                    )
                                    FilterChip(
                                        selected = !isQrMode,
                                        onClick = { isQrMode = false },
                                        label = { Text("Barcode (Code 128)") }
                                    )
                                }

                                OutlinedTextField(
                                    value = codeContent,
                                    onValueChange = { codeContent = it },
                                    label = { Text(if (isQrMode) "النص أو الرابط (QR)" else "رقم أو كود الباركود") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )

                                OutlinedTextField(
                                    value = codeCaption,
                                    onValueChange = { codeCaption = it },
                                    label = { Text("وصف يظهر أسفل الرمز (اختياري)") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )

                                codePreviewBitmap?.let { bmp ->
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(ReceiptPaperColor)
                                            .padding(16.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Column(
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            verticalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Image(
                                                bitmap = bmp.asImageBitmap(),
                                                contentDescription = "معاينة الرمز",
                                                modifier = if (isQrMode) Modifier.size(160.dp) else Modifier.fillMaxWidth(0.85f)
                                            )
                                            if (codeCaption.isNotBlank()) {
                                                Text(
                                                    text = codeCaption,
                                                    color = ReceiptInkColor,
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    fontWeight = FontWeight.SemiBold
                                                )
                                            }
                                        }
                                    }
                                }

                                Button(
                                    onClick = { onPrintQrOrBarcode(codeContent, codeCaption, isQrMode) },
                                    enabled = !isBusy && codeContent.isNotBlank(),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(50.dp)
                                        .testTag("print_code_btn")
                                ) {
                                    Icon(Icons.Default.Print, contentDescription = null)
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text("طباعة الرمز الآن")
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ThermalPaperPreview(
    text: String,
    fontSizePx: Float,
    align: TextAlignMode,
    isBold: Boolean
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        SerratedEdge(topEdge = true, modifier = Modifier.fillMaxWidth(0.9f).height(8.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth(0.9f)
                .background(ReceiptPaperColor)
                .padding(horizontal = 16.dp, vertical = 14.dp)
        ) {
            Text(
                text = text.ifBlank { "معاينة الفاتورة..." },
                color = ReceiptInkColor,
                fontSize = (fontSizePx * 0.65f).sp,
                fontWeight = if (isBold) FontWeight.Bold else FontWeight.Normal,
                textAlign = when (align) {
                    TextAlignMode.START -> TextAlign.Start
                    TextAlignMode.CENTER -> TextAlign.Center
                    TextAlignMode.END -> TextAlign.End
                },
                modifier = Modifier.fillMaxWidth()
            )
        }
        SerratedEdge(topEdge = false, modifier = Modifier.fillMaxWidth(0.9f).height(8.dp))
    }
}

@Composable
private fun SerratedEdge(topEdge: Boolean, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val toothWidth = 14f
        val count = (size.width / toothWidth).toInt().coerceAtLeast(1)
        val step = size.width / count
        val path = Path()
        if (topEdge) {
            path.moveTo(0f, size.height)
            for (i in 0 until count) {
                path.lineTo(i * step + step / 2f, 0f)
                path.lineTo((i + 1) * step, size.height)
            }
            path.close()
        } else {
            path.moveTo(0f, 0f)
            for (i in 0 until count) {
                path.lineTo(i * step + step / 2f, size.height)
                path.lineTo((i + 1) * step, 0f)
            }
            path.close()
        }
        drawPath(path = path, color = ReceiptPaperColor)
    }
}

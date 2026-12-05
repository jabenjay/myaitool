package com.jaben.tools.tools.qr

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import com.google.zxing.BarcodeFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.EncodeHintType
import com.google.zxing.MultiFormatReader
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import java.io.OutputStream

enum class QrDotStyle(val label: String) {
    SQUARE("经典方块"),
    ROUNDED("圆角方块"),
    CIRCLE("圆点")
}

enum class QrEccLevel(val label: String, val level: ErrorCorrectionLevel) {
    L("低 (7%)", ErrorCorrectionLevel.L),
    M("中 (15%)", ErrorCorrectionLevel.M),
    Q("较高 (25%)", ErrorCorrectionLevel.Q),
    H("高 (30%)", ErrorCorrectionLevel.H)
}

object QrCodeHelper {

    fun generateStyledQrBitmap(
        content: String,
        sizePx: Int = 900,
        fgColor: Int = android.graphics.Color.BLACK,
        bgColor: Int = android.graphics.Color.WHITE,
        dotStyle: QrDotStyle = QrDotStyle.SQUARE,
        eccLevel: QrEccLevel = QrEccLevel.M,
        caption: String = "",
        centerText: String = "",
        centerLogo: Bitmap? = null
    ): Bitmap? {
        if (content.isBlank()) return null
        return runCatching {
            val effectiveEcc = if (centerLogo != null || centerText.isNotBlank()) ErrorCorrectionLevel.H else eccLevel.level
            val hints = mapOf(
                EncodeHintType.CHARACTER_SET to "UTF-8",
                EncodeHintType.ERROR_CORRECTION to effectiveEcc,
                EncodeHintType.MARGIN to 2
            )
            val matrix = QRCodeWriter().encode(content, BarcodeFormat.QR_CODE, 0, 0, hints)
            val mw = matrix.width
            val mh = matrix.height

            val captionHeight = if (caption.isNotBlank()) (sizePx * 0.11f).toInt() else 0
            val bmp = Bitmap.createBitmap(sizePx, sizePx + captionHeight, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bmp)
            canvas.drawColor(bgColor)

            val padding = sizePx * 0.06f
            val drawArea = sizePx - padding * 2f
            val cellSize = drawArea / mw.toFloat()

            val cleanCenterText = centerText.trim().replace("\n", "").take(9)
            val validCenterLogo = centerLogo?.takeIf { it.width > 0 && it.height > 0 }
            val hasCenterBadge = validCenterLogo != null || cleanCenterText.isNotEmpty()
            var clearStart = -1
            var clearEnd = -1
            if (hasCenterBadge) {
                var clearModules = kotlin.math.round(mw * 0.25f).toInt().coerceAtLeast(5)
                if (clearModules % 2 != mw % 2) clearModules += 1
                clearModules = clearModules.coerceAtMost((mw - 16).coerceAtLeast(5))
                clearStart = (mw - clearModules) / 2
                clearEnd = clearStart + clearModules - 1
            }

            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = fgColor
                style = Paint.Style.FILL
            }

            for (y in 0 until mh) {
                for (x in 0 until mw) {
                    if (hasCenterBadge && x in clearStart..clearEnd && y in clearStart..clearEnd) {
                        continue
                    }
                    if (matrix.get(x, y)) {
                        val left = padding + x * cellSize
                        val top = padding + y * cellSize
                        val right = left + cellSize
                        val bottom = top + cellSize
                        when (dotStyle) {
                            QrDotStyle.SQUARE -> canvas.drawRect(left, top, right + 0.4f, bottom + 0.4f, paint)
                            QrDotStyle.ROUNDED -> {
                                val inset = cellSize * 0.07f
                                val r = cellSize * 0.28f
                                canvas.drawRoundRect(
                                    RectF(left + inset, top + inset, right - inset, bottom - inset),
                                    r,
                                    r,
                                    paint
                                )
                            }
                            QrDotStyle.CIRCLE -> {
                                val cx = (left + right) / 2f
                                val cy = (top + bottom) / 2f
                                canvas.drawCircle(cx, cy, cellSize * 0.43f, paint)
                            }
                        }
                    }
                }
            }

            if (hasCenterBadge && clearStart >= 0) {
                val clearModulesCount = (clearEnd - clearStart + 1).toFloat()
                val clearLeft = padding + clearStart * cellSize
                val clearTop = padding + clearStart * cellSize
                val clearSize = clearModulesCount * cellSize
                val outerGap = cellSize * 0.35f
                val badgeLeft = clearLeft + outerGap
                val badgeTop = clearTop + outerGap
                val badgeSize = (clearSize - outerGap * 2f).coerceAtLeast(cellSize * 3f)
                val badgeRect = RectF(badgeLeft, badgeTop, badgeLeft + badgeSize, badgeTop + badgeSize)
                val badgeRadius = badgeSize * 0.16f

                val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = bgColor
                    style = Paint.Style.FILL
                }
                val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = fgColor
                    alpha = 45
                    style = Paint.Style.STROKE
                    strokeWidth = sizePx * 0.004f
                }
                canvas.drawRoundRect(badgeRect, badgeRadius, badgeRadius, bgPaint)
                canvas.drawRoundRect(badgeRect, badgeRadius, badgeRadius, borderPaint)

                if (validCenterLogo != null) {
                    val pad = badgeSize * 0.06f
                    val imgRect = RectF(badgeLeft + pad, badgeTop + pad, badgeLeft + badgeSize - pad, badgeTop + badgeSize - pad)
                    val clipPath = android.graphics.Path().apply {
                        addRoundRect(imgRect, badgeRadius * 0.8f, badgeRadius * 0.8f, android.graphics.Path.Direction.CW)
                    }
                    canvas.save()
                    canvas.clipPath(clipPath)
                    val srcSize = minOf(validCenterLogo.width, validCenterLogo.height)
                    val sx = (validCenterLogo.width - srcSize) / 2
                    val sy = (validCenterLogo.height - srcSize) / 2
                    val srcRect = android.graphics.Rect(sx, sy, sx + srcSize, sy + srcSize)
                    canvas.drawBitmap(validCenterLogo, srcRect, imgRect, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
                    canvas.restore()
                } else if (cleanCenterText.isNotEmpty()) {
                    val lines = cleanCenterText.chunked(3)
                    val maxLineLen = lines.maxOfOrNull { it.length } ?: 1
                    val availW = badgeSize * 0.84f
                    val availH = badgeSize * 0.84f
                    val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        color = fgColor
                        isFakeBoldText = true
                        textAlign = Paint.Align.CENTER
                        textSize = when (lines.size) {
                            1 -> if (maxLineLen <= 1) badgeSize * 0.44f else if (maxLineLen == 2) badgeSize * 0.34f else badgeSize * 0.27f
                            2 -> badgeSize * 0.25f
                            else -> badgeSize * 0.21f
                        }
                    }
                    // Auto-fit to guarantee no overflow for wide characters
                    while (textPaint.textSize > 10f) {
                        val widest = lines.maxOfOrNull { textPaint.measureText(it) } ?: 0f
                        val fm = textPaint.fontMetrics
                        val lineH = (fm.descent - fm.ascent) * 1.08f
                        if (widest <= availW && lineH * lines.size <= availH) break
                        textPaint.textSize *= 0.92f
                    }
                    val fm = textPaint.fontMetrics
                    val lineH = (fm.descent - fm.ascent) * 1.08f
                    val totalH = lineH * lines.size
                    val cx = badgeRect.centerX()
                    val startTop = badgeRect.centerY() - totalH / 2f
                    val bounds = android.graphics.Rect()
                    lines.forEachIndexed { idx, line ->
                        val lineCenterY = startTop + lineH * (idx + 0.5f)
                        textPaint.getTextBounds(line, 0, line.length, bounds)
                        val baseline = if (bounds.height() > 0) {
                            lineCenterY - (bounds.top + bounds.bottom) / 2f
                        } else {
                            lineCenterY - (fm.ascent + fm.descent) / 2f
                        }
                        canvas.drawText(line, cx, baseline, textPaint)
                    }
                }
            }

            if (caption.isNotBlank()) {
                val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = fgColor
                    textSize = sizePx * 0.044f
                    textAlign = Paint.Align.CENTER
                    isFakeBoldText = true
                }
                val textY = sizePx + captionHeight * 0.55f
                canvas.drawText(caption.take(28), sizePx / 2f, textY, textPaint)
            }

            bmp
        }.getOrNull()
    }

    fun decodeFromUri(context: Context, uri: Uri): String? {
        return runCatching {
            val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                ?: return null
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
            var sample = 1
            while (bounds.outWidth / sample > 1400 || bounds.outHeight / sample > 1400) {
                sample *= 2
            }
            val opts = BitmapFactory.Options().apply { inSampleSize = sample }
            val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts) ?: return null
            val result = decodeFromBitmap(bmp)
            bmp.recycle()
            result
        }.getOrNull()
    }

    fun decodeFromBitmap(bitmap: Bitmap): String? {
        return runCatching {
            val w = bitmap.width
            val h = bitmap.height
            val pixels = IntArray(w * h)
            bitmap.getPixels(pixels, 0, w, 0, 0, w, h)
            val source = RGBLuminanceSource(w, h, pixels)
            val binary = BinaryBitmap(HybridBinarizer(source))
            val hints = mapOf(
                DecodeHintType.TRY_HARDER to true,
                DecodeHintType.CHARACTER_SET to "UTF-8"
            )
            MultiFormatReader().decode(binary, hints).text
        }.getOrNull()
    }

    fun saveBitmapToGallery(context: Context, bitmap: Bitmap): Boolean {
        return runCatching {
            val filename = "QR_${System.currentTimeMillis()}.png"
            val baos = java.io.ByteArrayOutputStream()
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, baos)
            val uri = com.jaben.tools.data.OutputStorageHelper.saveStream(
                context = context,
                subFolder = com.jaben.tools.data.OutputStorageHelper.SUB_PICTURES,
                fileName = filename,
                mimeType = "image/png",
                inputStream = java.io.ByteArrayInputStream(baos.toByteArray())
            )
            uri != null
        }.getOrDefault(false)
    }

    private fun xmlEscape(s: String): String {
        return s.replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
            .replace("\"", "&quot;")
            .replace("'", "&apos;")
    }

    fun buildBatchScanXlsxBytes(lines: List<String>): ByteArray {
        val baos = java.io.ByteArrayOutputStream()
        java.util.zip.ZipOutputStream(baos).use { zos ->
            fun putEntry(name: String, content: String) {
                zos.putNextEntry(java.util.zip.ZipEntry(name))
                zos.write(content.toByteArray(Charsets.UTF_8))
                zos.closeEntry()
            }

            putEntry(
                "[Content_Types].xml",
                """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
  <Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>
  <Default Extension="xml" ContentType="application/xml"/>
  <Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/>
  <Override PartName="/xl/worksheets/sheet1.xml" ContentType="application/vnd.openxmlformats-officedocument.worksheet+xml"/>
</Types>"""
            )
            putEntry(
                "_rels/.rels",
                """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="xl/workbook.xml"/>
</Relationships>"""
            )
            putEntry(
                "xl/workbook.xml",
                """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">
  <sheets>
    <sheet name="批量扫码" sheetId="1" r:id="rId1"/>
  </sheets>
</workbook>"""
            )
            putEntry(
                "xl/_rels/workbook.xml.rels",
                """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet1.xml"/>
</Relationships>"""
            )

            val sb = StringBuilder()
            sb.append("<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>")
            sb.append("<worksheet xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\"><sheetData>")
            sb.append("<row r=\"1\"><c r=\"A1\" t=\"inlineStr\"><is><t>序号</t></is></c><c r=\"B1\" t=\"inlineStr\"><is><t>扫码内容</t></is></c></row>")
            lines.forEachIndexed { idx, line ->
                val r = idx + 2
                sb.append("<row r=\"$r\">")
                sb.append("<c r=\"A$r\"><v>${idx + 1}</v></c>")
                sb.append("<c r=\"B$r\" t=\"inlineStr\"><is><t>${xmlEscape(line)}</t></is></c>")
                sb.append("</row>")
            }
            sb.append("</sheetData></worksheet>")
            putEntry("xl/worksheets/sheet1.xml", sb.toString())
        }
        return baos.toByteArray()
    }

    fun exportBatchScanFile(context: Context, lines: List<String>, format: String): Boolean {
        if (lines.isEmpty()) return false
        val ts = System.currentTimeMillis()
        val ext = format.lowercase()
        val mime = when (ext) {
            "csv" -> "text/csv"
            "xlsx" -> "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
            else -> "text/plain"
        }
        val bytes: ByteArray = when (ext) {
            "csv" -> {
                val bom = byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte())
                val body = buildString {
                    append("序号,扫码内容\n")
                    lines.forEachIndexed { idx, item ->
                        val escaped = item.replace("\"", "\"\"")
                        append("${idx + 1},\"$escaped\"\n")
                    }
                }.toByteArray(Charsets.UTF_8)
                bom + body
            }
            "xlsx" -> buildBatchScanXlsxBytes(lines)
            else -> lines.joinToString("\n").toByteArray(Charsets.UTF_8)
        }
        return runCatching {
            val uri = bytes.inputStream().use { input ->
                com.jaben.tools.data.OutputStorageHelper.saveStream(
                    context = context,
                    subFolder = com.jaben.tools.data.OutputStorageHelper.SUB_FILES,
                    fileName = "batch_scan_$ts.$ext",
                    mimeType = mime,
                    inputStream = input
                )
            }
            uri != null
        }.getOrDefault(false)
    }

}

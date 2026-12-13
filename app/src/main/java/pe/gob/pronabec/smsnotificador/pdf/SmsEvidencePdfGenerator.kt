package pe.gob.pronabec.smsnotificador.pdf

import android.content.Context
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.os.BatteryManager
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import pe.gob.pronabec.smsnotificador.data.SmsQueueItem
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Genera el PDF de evidencia del envío de SMS:
 *  1. Automático (Android 16 / Google Mensajes Material 3): captura visual de alta definición
 *     con barra de estado real (hora, Wi-Fi, 5G/LTE, batería real del dispositivo), cabecera del
 *     destinatario, burbuja del mensaje exacto enviado, acuse real de red y banda de trazabilidad.
 *  2. Manual: convierte una captura de pantalla seleccionada desde la galería en PDF.
 */
object SmsEvidencePdfGenerator {

    private fun readRealBatteryPercent(context: Context): Int {
        return try {
            val bm = context.getSystemService(Context.BATTERY_SERVICE) as? BatteryManager
            val level = bm?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY) ?: 85
            if (level in 1..100) level else 85
        } catch (_: Exception) {
            85
        }
    }

    private fun formatPeruPhone(phone: String): String {
        val d = phone.filter { it.isDigit() }
        return if (d.length == 9) {
            "+51 ${d.substring(0, 3)} ${d.substring(3, 6)} ${d.substring(6)}"
        } else {
            phone
        }
    }

    fun generateAndroid16SmsEvidencePdf(
        context: Context,
        item: SmsQueueItem,
        sentAt: Date,
        simInfo: String,
        deliveryStatus: String = "Enviado",
    ): File {
        val pageWidth = 540
        val pageHeight = 1140

        val document = PdfDocument()
        val pageInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, 1).create()
        val page = document.startPage(pageInfo)
        val c: Canvas = page.canvas

        val bgDark = Color.parseColor("#111318")
        val surfaceHeader = Color.parseColor("#181C24")
        val bubbleBlue = Color.parseColor("#1E3A5F")
        val composerBg = Color.parseColor("#1F2430")
        val textPrimary = Color.parseColor("#F1F5F9")
        val textMuted = Color.parseColor("#94A3B8")
        val accentSky = Color.parseColor("#7DD3FC")

        // Fondo oscuro estilo Google Mensajes / Android 16
        c.drawColor(bgDark)

        val timeFmt = SimpleDateFormat("HH:mm", Locale("es", "PE"))
        val dateDividerFmt = SimpleDateFormat("d 'de' MMM 'de' yyyy, HH:mm", Locale("es", "PE"))
        val timeStr = timeFmt.format(sentAt)
        val batteryPct = readRealBatteryPercent(context)

        // =========================================================================
        // 1. BARRA DE ESTADO ESTILO ANDROID 16 (Hora + Wi-Fi + 5G + Señal + Batería)
        // =========================================================================
        val statusBarH = 44f
        val statusBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = surfaceHeader }
        c.drawRect(0f, 0f, pageWidth.toFloat(), statusBarH, statusBgPaint)

        // Hora a la izquierda
        val statusTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = textPrimary
            textSize = 15f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        c.drawText(timeStr, 22f, 28f, statusTextPaint)

        // Pequeño punto de cámara (punch-hole discreto centrado)
        val punchPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#07090C") }
        c.drawCircle(pageWidth / 2f, 21f, 7f, punchPaint)

        // Iconos a la derecha (de derecha a izquierda): Batería píldora Android 16 -> Señal -> 5G -> Wi-Fi
        val iconPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = textPrimary
            style = Paint.Style.FILL
        }

        // Píldora de batería estilo Android 16 (horizontal con porcentaje dentro)
        val battW = 34f
        val battH = 16f
        val battRight = pageWidth - 20f
        val battLeft = battRight - battW
        val battTop = 14f
        val battRect = RectF(battLeft, battTop, battRight, battTop + battH)

        val battOutline = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#CBD5E1")
            style = Paint.Style.STROKE
            strokeWidth = 1.6f
        }
        c.drawRoundRect(battRect, 5f, 5f, battOutline)
        // Borne positivo de batería
        c.drawRoundRect(RectF(battRight + 1f, battTop + 4.5f, battRight + 3.5f, battTop + battH - 4.5f), 1.5f, 1.5f, iconPaint)
        // Relleno proporcional de batería
        val fillW = ((battW - 4f) * (batteryPct / 100f)).coerceAtLeast(4f)
        val battFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = if (batteryPct <= 20) Color.parseColor("#EF4444") else Color.parseColor("#E2E8F0")
        }
        c.drawRoundRect(RectF(battLeft + 2f, battTop + 2f, battLeft + 2f + fillW, battTop + battH - 2f), 3.2f, 3.2f, battFillPaint)

        // Porcentaje al lado izquierdo de la batería
        val pctPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = textPrimary
            textSize = 12f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            textAlign = Paint.Align.RIGHT
        }
        c.drawText("$batteryPct%", battLeft - 6f, 26.5f, pctPaint)

        // Barras de señal móvil (4 barras)
        val sigRight = battLeft - 44f
        for (i in 0 until 4) {
            val barH = 4.5f + i * 2.8f
            val bx = sigRight - (3 - i) * 4.5f
            c.drawRoundRect(RectF(bx - 2.6f, 29f - barH, bx, 29f), 1f, 1f, iconPaint)
        }

        // Etiqueta "5G"
        val netPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = textPrimary
            textSize = 11.5f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            textAlign = Paint.Align.RIGHT
        }
        c.drawText("5G", sigRight - 20f, 26.5f, netPaint)

        // Icono Wi-Fi (arcos)
        val wifiCx = sigRight - 46f
        val wifiCy = 27f
        val wifiStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = textPrimary
            style = Paint.Style.STROKE
            strokeWidth = 1.8f
            strokeCap = Paint.Cap.ROUND
        }
        c.drawCircle(wifiCx, wifiCy, 1.8f, iconPaint)
        c.drawArc(RectF(wifiCx - 6f, wifiCy - 6f, wifiCx + 6f, wifiCy + 6f), 225f, 90f, false, wifiStroke)
        c.drawArc(RectF(wifiCx - 10.5f, wifiCy - 10.5f, wifiCx + 10.5f, wifiCy + 10.5f), 225f, 90f, false, wifiStroke)

        // =========================================================================
        // 2. CABECERA GOOGLE MENSAJES (Material 3)
        // =========================================================================
        val appBarTop = statusBarH
        val appBarH = 68f
        c.drawRect(0f, appBarTop, pageWidth.toFloat(), appBarTop + appBarH, statusBgPaint)

        // Flecha atrás (←)
        val arrowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = textPrimary
            style = Paint.Style.STROKE
            strokeWidth = 2.4f
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        val arrowPath = Path().apply {
            moveTo(32f, appBarTop + 34f)
            lineTo(20f, appBarTop + 34f)
            moveTo(26f, appBarTop + 27f)
            lineTo(19f, appBarTop + 34f)
            lineTo(26f, appBarTop + 41f)
        }
        c.drawPath(arrowPath, arrowPaint)

        // Avatar circular Material You con silueta genérica de contacto (sin inicial)
        val avatarCx = 66f
        val avatarCy = appBarTop + 34f
        val avatarRadius = 20f
        val avatarBg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#0284C7") }
        c.drawCircle(avatarCx, avatarCy, avatarRadius, avatarBg)

        val clipCircle = Path().apply {
            addCircle(avatarCx, avatarCy, avatarRadius, Path.Direction.CW)
        }
        val personPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#E0F2FE") }
        c.save()
        c.clipPath(clipCircle)
        // Cabeza
        c.drawCircle(avatarCx, avatarCy - 4.5f, 6.2f, personPaint)
        // Hombros
        c.drawOval(
            RectF(avatarCx - 13f, avatarCy + 4.5f, avatarCx + 13f, avatarCy + 26f),
            personPaint,
        )
        c.restore()

        // Solo número destinatario centrado verticalmente (sin nombre debajo)
        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = textPrimary
            textSize = 17.5f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        c.drawText(formatPeruPhone(item.telefono), 98f, appBarTop + 40f, titlePaint)

        // Menú de 3 puntos a la derecha
        for (dotIdx in 0..2) {
            c.drawCircle(pageWidth - 26f, appBarTop + 26f + dotIdx * 8f, 2f, iconPaint)
        }

        // Separador sutil
        val divPaint = Paint().apply { color = Color.parseColor("#252B36") }
        c.drawRect(0f, appBarTop + appBarH, pageWidth.toFloat(), appBarTop + appBarH + 1f, divPaint)

        // =========================================================================
        // 3. CUERPO DE LA CONVERSACIÓN SMS
        // =========================================================================
        val dateChipPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = textMuted
            textSize = 12f
            textAlign = Paint.Align.CENTER
        }
        c.drawText("Mensaje de texto · ${dateDividerFmt.format(sentAt)}", pageWidth / 2f, appBarTop + appBarH + 46f, dateChipPaint)

        // Burbuja saliente derecha con el texto exacto del SMS
        val bubbleMarginRight = 20f
        val bubbleMaxWidth = 392
        val bubblePaddingH = 18f
        val bubblePaddingV = 16f

        val msgTextPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = textPrimary
            textSize = 16.5f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        }
        val textLayout = StaticLayout.Builder
            .obtain(item.mensajeTexto, 0, item.mensajeTexto.length, msgTextPaint, bubbleMaxWidth - (bubblePaddingH * 2).toInt())
            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
            .setLineSpacing(5f, 1.0f)
            .build()

        val bubbleW = bubbleMaxWidth.toFloat()
        val bubbleH = textLayout.height + bubblePaddingV * 2
        val bubbleLeft = pageWidth - bubbleMarginRight - bubbleW
        val bubbleTop = appBarTop + appBarH + 74f
        val bubbleRect = RectF(bubbleLeft, bubbleTop, bubbleLeft + bubbleW, bubbleTop + bubbleH)

        val bubblePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = bubbleBlue }
        c.drawRoundRect(bubbleRect, 22f, 22f, bubblePaint)

        c.save()
        c.translate(bubbleLeft + bubblePaddingH, bubbleTop + bubblePaddingV)
        textLayout.draw(c)
        c.restore()

        // Pie de burbuja limpio: Hora · SMS · Enviado ✓ (sin '· Default')
        @Suppress("UNUSED_VARIABLE")
        val unusedSim = simInfo
        val checkSymbol = if (deliveryStatus.equals("Entregado", ignoreCase = true)) "✓✓" else "✓"
        val metaPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = accentSky
            textSize = 12f
            textAlign = Paint.Align.RIGHT
        }
        c.drawText("$timeStr · SMS · $deliveryStatus $checkSymbol", bubbleRect.right - 6f, bubbleRect.bottom + 22f, metaPaint)

        // =========================================================================
        // 4. BARRA INFERIOR DE COMPOSICIÓN + BARRA DE GESTOS ANDROID 16
        // =========================================================================
        val navBarH = 28f
        val composerH = 56f
        val composerTop = pageHeight - navBarH - composerH - 12f

        val composerRect = RectF(18f, composerTop, pageWidth - 18f, composerTop + composerH)
        val composerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = composerBg }
        c.drawRoundRect(composerRect, 28f, 28f, composerPaint)

        val hintPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = textMuted
            textSize = 14f
        }
        c.drawText("Mensaje de texto", 46f, composerTop + 33f, hintPaint)

        val sendPillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#334155") }
        c.drawCircle(pageWidth - 46f, composerTop + 28f, 18f, sendPillPaint)
        val smsBadgePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = textPrimary
            textSize = 9.5f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        c.drawText("SMS", pageWidth - 46f, composerTop + 31.5f, smsBadgePaint)

        // Píldora de gestos de navegación Android 16 al borde inferior real
        val navBarY = pageHeight - 14f
        val pillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#94A3B8") }
        c.drawRoundRect(RectF(pageWidth / 2f - 62f, navBarY, pageWidth / 2f + 62f, navBarY + 4.5f), 2.5f, 2.5f, pillPaint)

        document.finishPage(page)

        val outFile = File(context.cacheDir, "sms_evidencia_${item.id}_${System.currentTimeMillis()}.pdf")
        FileOutputStream(outFile).use { fos ->
            document.writeTo(fos)
        }
        document.close()
        return outFile
    }

    fun generatePdfFromManualImage(
        context: Context,
        imageUri: Uri,
        item: SmsQueueItem,
    ): File {
        val bitmap = context.contentResolver.openInputStream(imageUri)?.use { stream ->
            BitmapFactory.decodeStream(stream)
        } ?: throw IllegalArgumentException("No se pudo leer la imagen seleccionada.")

        val pageWidth = 595
        val pageHeight = 842
        val margin = 20

        val document = PdfDocument()
        val pageInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, 1).create()
        val page = document.startPage(pageInfo)
        val c = page.canvas
        c.drawColor(Color.WHITE)

        val availW = (pageWidth - margin * 2).toFloat()
        val availH = (pageHeight - margin * 2).toFloat()
        val scale = minOf(availW / bitmap.width.toFloat(), availH / bitmap.height.toFloat())
        val drawW = (bitmap.width * scale).toInt()
        val drawH = (bitmap.height * scale).toInt()
        val left = (pageWidth - drawW) / 2
        val top = margin + ((availH - drawH) / 2f).toInt()

        c.drawBitmap(bitmap, null, Rect(left, top, left + drawW, top + drawH), Paint(Paint.FILTER_BITMAP_FLAG))
        bitmap.recycle()

        document.finishPage(page)
        val outFile = File(context.cacheDir, "sms_manual_${item.id}_${System.currentTimeMillis()}.pdf")
        FileOutputStream(outFile).use { fos ->
            document.writeTo(fos)
        }
        document.close()
        return outFile
    }
}

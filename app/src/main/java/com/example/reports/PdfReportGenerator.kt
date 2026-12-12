package com.example.reports

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import androidx.core.content.FileProvider
import com.example.model.BloodPressureReading
import com.example.model.BpStatus
import com.example.model.HouseholdProfile
import com.example.model.classifyBloodPressure
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

enum class ReportRange(val label: String, val days: Int?) {
    LAST_7_DAYS("Last 7 Days", 7),
    LAST_30_DAYS("Last 30 Days", 30),
    LAST_90_DAYS("Last 90 Days", 90),
    ALL_TIME("All Recorded Readings", null)
}

object PdfReportGenerator {

    private const val PAGE_WIDTH = 595
    private const val PAGE_HEIGHT = 842
    private const val MARGIN = 36f
    private const val CONTENT_WIDTH = PAGE_WIDTH - 2 * MARGIN

    suspend fun generateDoctorReport(
        context: Context,
        profile: HouseholdProfile,
        readings: List<BloodPressureReading>,
        range: ReportRange,
        doctorNote: String,
    ): File = withContext(Dispatchers.IO) {
        val reportsDir = File(context.cacheDir, "reports").apply { mkdirs() }
        val safeName = profile.name.replace(Regex("[^a-zA-Z0-9_-]"), "_").ifBlank { "Member" }
        val dateStamp = SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date())
        val outFile = File(reportsDir, "PulseCare_${safeName}_$dateStamp.pdf")

        val sortedAsc = readings.sortedBy { it.effectiveTimestampMillis }
        val sortedDesc = sortedAsc.reversed()

        val document = PdfDocument()
        try {
            var pageNumber = 1
            var pageInfo = PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNumber).create()
            var page = document.startPage(pageInfo)
            var canvas = page.canvas
            var y = drawHeaderAndSummary(
                canvas = canvas,
                profile = profile,
                readingsAsc = sortedAsc,
                range = range,
                doctorNote = doctorNote
            )

            // Draw table header
            y = drawTableHeader(canvas, y)

            val dateFormatter = SimpleDateFormat("MMM d, yyyy", Locale.getDefault())
            val timeFormatter = SimpleDateFormat("h:mm a", Locale.getDefault())

            val rowTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#102026")
                textSize = 9.2f
            }
            val mutedPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#4D6168")
                textSize = 8.2f
            }
            val dividerPaint = Paint().apply {
                color = Color.parseColor("#DCE6E8")
                strokeWidth = 0.7f
            }
            val zebraPaint = Paint().apply {
                color = Color.parseColor("#F5F9FA")
            }

            if (sortedDesc.isEmpty()) {
                canvas.drawText(
                    "No blood pressure readings recorded in this selected period.",
                    MARGIN + 6f,
                    y + 18f,
                    mutedPaint
                )
            } else {
                sortedDesc.forEachIndexed { index, reading ->
                    val rowHeight = if (reading.note.isNotBlank()) 34f else 24f
                    if (y + rowHeight > PAGE_HEIGHT - 54f) {
                        drawFooter(canvas, pageNumber)
                        document.finishPage(page)
                        pageNumber++
                        pageInfo = PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNumber).create()
                        page = document.startPage(pageInfo)
                        canvas = page.canvas
                        y = drawContinuationHeader(canvas, profile, range)
                        y = drawTableHeader(canvas, y)
                    }

                    if (index % 2 == 1) {
                        canvas.drawRect(MARGIN, y, MARGIN + CONTENT_WIDTH, y + rowHeight, zebraPaint)
                    }

                    val dt = Date(reading.effectiveTimestampMillis)
                    val dateStr = dateFormatter.format(dt)
                    val timeStr = timeFormatter.format(dt)
                    val sysDia = "${reading.systolic}/${reading.diastolic}"
                    val pulseStr = if (reading.pulse > 0L) "${reading.pulse} bpm" else "—"
                    val status = reading.bpStatus
                    val contextStr = "${reading.measurementArm.displayName.replace(" Arm", "")} · ${reading.measurementPosture.displayName}"

                    canvas.drawText(dateStr, MARGIN + 6f, y + 11f, rowTextPaint)
                    canvas.drawText(timeStr, MARGIN + 6f, y + 21f, mutedPaint)

                    val bpPaint = Paint(rowTextPaint).apply {
                        typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
                        textSize = 10f
                    }
                    canvas.drawText(sysDia, MARGIN + 102f, y + 15f, bpPaint)
                    canvas.drawText(pulseStr, MARGIN + 168f, y + 15f, rowTextPaint)

                    // Status pill
                    val pillColor = statusToAndroidColor(status)
                    val pillBgColor = statusToBgColor(status)
                    val pillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = pillBgColor }
                    val pillTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        color = pillColor
                        textSize = 8f
                        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                    }
                    val pillRect = RectF(MARGIN + 225f, y + 4f, MARGIN + 344f, y + 19f)
                    canvas.drawRoundRect(pillRect, 6f, 6f, pillPaint)
                    canvas.drawText(status.label, MARGIN + 231f, y + 14.5f, pillTextPaint)

                    canvas.drawText(contextStr, MARGIN + 354f, y + 15f, mutedPaint)

                    if (reading.note.isNotBlank()) {
                        val truncatedNote = if (reading.note.length > 72) {
                            reading.note.take(69) + "..."
                        } else {
                            reading.note
                        }
                        canvas.drawText("Note: $truncatedNote", MARGIN + 102f, y + 29f, mutedPaint)
                    }

                    y += rowHeight
                    canvas.drawLine(MARGIN, y, MARGIN + CONTENT_WIDTH, y, dividerPaint)
                }
            }

            drawFooter(canvas, pageNumber)
            document.finishPage(page)

            FileOutputStream(outFile).use { fos ->
                document.writeTo(fos)
            }
        } finally {
            document.close()
        }

        outFile
    }

    fun getShareUri(context: Context, file: File): Uri {
        return FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file
        )
    }

    suspend fun renderPdfPages(file: File): List<Bitmap> = withContext(Dispatchers.IO) {
        val bitmaps = mutableListOf<Bitmap>()
        ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
            PdfRenderer(pfd).use { renderer ->
                val scale = 2
                for (i in 0 until renderer.pageCount) {
                    renderer.openPage(i).use { page ->
                        val bmp = Bitmap.createBitmap(
                            page.width * scale,
                            page.height * scale,
                            Bitmap.Config.ARGB_8888
                        )
                        bmp.eraseColor(Color.WHITE)
                        page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                        bitmaps.add(bmp)
                    }
                }
            }
        }
        bitmaps
    }

    private fun drawHeaderAndSummary(
        canvas: Canvas,
        profile: HouseholdProfile,
        readingsAsc: List<BloodPressureReading>,
        range: ReportRange,
        doctorNote: String,
    ): Float {
        val tealPaint = Paint().apply { color = Color.parseColor("#0F4C5C") }
        canvas.drawRect(0f, 0f, PAGE_WIDTH.toFloat(), 74f, tealPaint)

        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 18f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val subtitlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#D6EEF2")
            textSize = 9.5f
        }
        canvas.drawText("PulseCare — Blood Pressure Clinical Report", MARGIN, 32f, titlePaint)
        val genDate = SimpleDateFormat("MMM d, yyyy · h:mm a", Locale.getDefault()).format(Date())
        canvas.drawText("Generated $genDate  |  Period: ${range.label}", MARGIN, 52f, subtitlePaint)

        var y = 92f

        // Patient metadata card
        val cardPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#F3F7F8") }
        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#D3E1E4")
            style = Paint.Style.STROKE
            strokeWidth = 1f
        }
        val patientRect = RectF(MARGIN, y, MARGIN + CONTENT_WIDTH, y + 60f)
        canvas.drawRoundRect(patientRect, 8f, 8f, cardPaint)
        canvas.drawRoundRect(patientRect, 8f, 8f, borderPaint)

        val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#4D6168")
            textSize = 8.5f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val valuePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#102026")
            textSize = 11f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }

        val ageText = if (profile.ageYears > 0L) "${profile.ageYears} yrs" else "Age not noted"
        canvas.drawText("PATIENT PROFILE", MARGIN + 12f, y + 17f, labelPaint)
        canvas.drawText("${profile.name} (${profile.relation}, $ageText)", MARGIN + 12f, y + 32f, valuePaint)

        canvas.drawText("CLINICAL TARGET", MARGIN + 350f, y + 17f, labelPaint)
        canvas.drawText("${profile.targetSystolic}/${profile.targetDiastolic} mmHg", MARGIN + 350f, y + 32f, valuePaint)

        val combinedNote = buildString {
            if (profile.notes.isNotBlank()) append("Medications/Profile: ${profile.notes.take(65)}")
            if (doctorNote.isNotBlank()) {
                if (isNotEmpty()) append("  |  ")
                append("Visit Note: ${doctorNote.take(65)}")
            }
            if (isEmpty()) append("Auto-dated household monitoring log prepared for physician review.")
        }
        val notePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#4D6168")
            textSize = 8.8f
        }
        canvas.drawText(combinedNote, MARGIN + 12f, y + 49f, notePaint)
        y += 74f

        // 3 Summary Metric Cards
        val avgSys = if (readingsAsc.isNotEmpty()) readingsAsc.map { it.systolic }.average().roundToInt() else 0
        val avgDia = if (readingsAsc.isNotEmpty()) readingsAsc.map { it.diastolic }.average().roundToInt() else 0
        val pulseValues = readingsAsc.mapNotNull { if (it.pulse > 0L) it.pulse else null }
        val avgPulse = if (pulseValues.isNotEmpty()) pulseValues.average().roundToInt() else 0
        val overallStatus = if (readingsAsc.isNotEmpty()) classifyBloodPressure(avgSys, avgDia) else BpStatus.NORMAL

        val minSys = readingsAsc.minOfOrNull { it.systolic } ?: 0L
        val maxSys = readingsAsc.maxOfOrNull { it.systolic } ?: 0L
        val minDia = readingsAsc.minOfOrNull { it.diastolic } ?: 0L
        val maxDia = readingsAsc.maxOfOrNull { it.diastolic } ?: 0L
        val normalCount = readingsAsc.count { it.bpStatus == BpStatus.NORMAL }
        val normalPct = if (readingsAsc.isNotEmpty()) (normalCount * 100) / readingsAsc.size else 0

        val boxGap = 10f
        val boxW = (CONTENT_WIDTH - 2 * boxGap) / 3f
        val boxH = 58f

        // Box 1: Avg BP
        val b1 = RectF(MARGIN, y, MARGIN + boxW, y + boxH)
        canvas.drawRoundRect(b1, 8f, 8f, cardPaint)
        canvas.drawRoundRect(b1, 8f, 8f, borderPaint)
        canvas.drawText("AVERAGE BP", b1.left + 10f, b1.top + 16f, labelPaint)
        canvas.drawText(
            if (readingsAsc.isNotEmpty()) "$avgSys/$avgDia mmHg" else "—",
            b1.left + 10f, b1.top + 34f, valuePaint
        )
        val statusSummaryPaint = Paint(labelPaint).apply {
            color = if (readingsAsc.isNotEmpty()) statusToAndroidColor(overallStatus) else Color.parseColor("#4D6168")
        }
        canvas.drawText(
            if (readingsAsc.isNotEmpty()) overallStatus.label else "No logs",
            b1.left + 10f, b1.top + 49f, statusSummaryPaint
        )

        // Box 2: Range & Pulse
        val b2 = RectF(b1.right + boxGap, y, b1.right + boxGap + boxW, y + boxH)
        canvas.drawRoundRect(b2, 8f, 8f, cardPaint)
        canvas.drawRoundRect(b2, 8f, 8f, borderPaint)
        canvas.drawText("PRESSURE RANGE", b2.left + 10f, b2.top + 16f, labelPaint)
        canvas.drawText(
            if (readingsAsc.isNotEmpty()) "SYS $minSys–$maxSys  DIA $minDia–$maxDia" else "—",
            b2.left + 10f, b2.top + 34f, valuePaint
        )
        canvas.drawText(
            if (avgPulse > 0) "Mean Pulse: $avgPulse bpm" else "Pulse not recorded",
            b2.left + 10f, b2.top + 49f, notePaint
        )

        // Box 3: Total & Normal %
        val b3 = RectF(b2.right + boxGap, y, b2.right + boxGap + boxW, y + boxH)
        canvas.drawRoundRect(b3, 8f, 8f, cardPaint)
        canvas.drawRoundRect(b3, 8f, 8f, borderPaint)
        canvas.drawText("READINGS LOGGED", b3.left + 10f, b3.top + 16f, labelPaint)
        canvas.drawText("${readingsAsc.size} entries", b3.left + 10f, b3.top + 34f, valuePaint)
        canvas.drawText("$normalPct% in Normal range", b3.left + 10f, b3.top + 49f, notePaint)

        y += boxH + 12f

        // 6-Tier Status Distribution row
        val statusText = BpStatus.entries.joinToString("   ") { st ->
            val count = readingsAsc.count { it.bpStatus == st }
            "${st.label}: $count"
        }
        canvas.drawText("STATUS BREAKDOWN:  $statusText", MARGIN, y + 10f, notePaint)
        y += 22f

        // Embedded Trend Chart if >= 2 readings
        if (readingsAsc.size >= 2) {
            y = drawEmbeddedTrendChart(canvas, y, readingsAsc.takeLast(20))
        }

        return y
    }

    private fun drawEmbeddedTrendChart(
        canvas: Canvas,
        startY: Float,
        readingsAsc: List<BloodPressureReading>,
    ): Float {
        val chartHeight = 128f
        val chartRect = RectF(MARGIN, startY, MARGIN + CONTENT_WIDTH, startY + chartHeight)
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#FAFCFC") }
        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#D3E1E4")
            style = Paint.Style.STROKE
            strokeWidth = 1f
        }
        canvas.drawRoundRect(chartRect, 8f, 8f, bgPaint)
        canvas.drawRoundRect(chartRect, 8f, 8f, borderPaint)

        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#102026")
            textSize = 9f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        canvas.drawText(
            "Systolic & Diastolic Trend (Recent ${readingsAsc.size} Readings)",
            chartRect.left + 10f,
            chartRect.top + 14f,
            titlePaint
        )

        val plotLeft = chartRect.left + 34f
        val plotRight = chartRect.right - 14f
        val plotTop = chartRect.top + 24f
        val plotBottom = chartRect.bottom - 18f
        val plotW = plotRight - plotLeft
        val plotH = plotBottom - plotTop

        val minVal = 40f
        val maxVal = 200f
        fun yFor(mmHg: Float): Float {
            val clamped = mmHg.coerceIn(minVal, maxVal)
            return plotBottom - ((clamped - minVal) / (maxVal - minVal)) * plotH
        }

        // Normal zone band (100-120 / 65-80)
        val bandPaint = Paint().apply { color = Color.parseColor("#180D9488") }
        canvas.drawRect(plotLeft, yFor(120f), plotRight, yFor(65f), bandPaint)

        val gridPaint = Paint().apply {
            color = Color.parseColor("#E1ECEE")
            strokeWidth = 0.8f
        }
        val axisLabelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#61757C")
            textSize = 7.5f
        }
        listOf(60, 80, 120, 140, 180).forEach { tick ->
            val ty = yFor(tick.toFloat())
            canvas.drawLine(plotLeft, ty, plotRight, ty, gridPaint)
            canvas.drawText(tick.toString(), chartRect.left + 8f, ty + 3f, axisLabelPaint)
        }

        val sysPath = Path()
        val diaPath = Path()
        val sysPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#D94848")
            strokeWidth = 2f
            style = Paint.Style.STROKE
        }
        val diaPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#0F4C5C")
            strokeWidth = 2f
            style = Paint.Style.STROKE
        }
        val sysDotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#D94848") }
        val diaDotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#0F4C5C") }

        val stepX = if (readingsAsc.size > 1) plotW / (readingsAsc.size - 1) else 0f
        readingsAsc.forEachIndexed { idx, r ->
            val x = plotLeft + idx * stepX
            val sy = yFor(r.systolic.toFloat())
            val dy = yFor(r.diastolic.toFloat())
            if (idx == 0) {
                sysPath.moveTo(x, sy)
                diaPath.moveTo(x, dy)
            } else {
                sysPath.lineTo(x, sy)
                diaPath.lineTo(x, dy)
            }
            canvas.drawCircle(x, sy, 2.8f, sysDotPaint)
            canvas.drawCircle(x, dy, 2.8f, diaDotPaint)
        }
        canvas.drawPath(sysPath, sysPaint)
        canvas.drawPath(diaPath, diaPaint)

        // Legend
        canvas.drawCircle(plotRight - 115f, chartRect.top + 11f, 3f, sysDotPaint)
        canvas.drawText("Systolic", plotRight - 108f, chartRect.top + 14f, axisLabelPaint)
        canvas.drawCircle(plotRight - 55f, chartRect.top + 11f, 3f, diaDotPaint)
        canvas.drawText("Diastolic", plotRight - 48f, chartRect.top + 14f, axisLabelPaint)

        return chartRect.bottom + 14f
    }

    private fun drawContinuationHeader(
        canvas: Canvas,
        profile: HouseholdProfile,
        range: ReportRange,
    ): Float {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#0F4C5C")
            textSize = 11f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        canvas.drawText("PulseCare Clinical Log — ${profile.name} (${range.label})", MARGIN, 36f, paint)
        return 50f
    }

    private fun drawTableHeader(canvas: Canvas, y: Float): Float {
        val headerBg = Paint().apply { color = Color.parseColor("#0F4C5C") }
        canvas.drawRect(MARGIN, y, MARGIN + CONTENT_WIDTH, y + 22f, headerBg)

        val headerText = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 8.5f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        canvas.drawText("DATE / TIME", MARGIN + 6f, y + 14f, headerText)
        canvas.drawText("BP (mmHg)", MARGIN + 102f, y + 14f, headerText)
        canvas.drawText("PULSE", MARGIN + 168f, y + 14f, headerText)
        canvas.drawText("STATUS", MARGIN + 225f, y + 14f, headerText)
        canvas.drawText("CONTEXT", MARGIN + 354f, y + 14f, headerText)
        return y + 22f
    }

    private fun drawFooter(canvas: Canvas, pageNumber: Int) {
        val footerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#61757C")
            textSize = 7.8f
        }
        canvas.drawText(
            "Informational summary for physician review. Not a substitute for urgent medical care.",
            MARGIN,
            PAGE_HEIGHT - 22f,
            footerPaint
        )
        canvas.drawText("Page $pageNumber", PAGE_WIDTH - MARGIN - 34f, PAGE_HEIGHT - 22f, footerPaint)
    }

    private fun statusToAndroidColor(status: BpStatus): Int = when (status) {
        BpStatus.LOW -> Color.parseColor("#132D6E")
        BpStatus.LOWER_THAN_NORMAL -> Color.parseColor("#07496E")
        BpStatus.NORMAL -> Color.parseColor("#064E46")
        BpStatus.HIGHER_THAN_NORMAL -> Color.parseColor("#713800")
        BpStatus.HIGH -> Color.parseColor("#7F1D1D")
        BpStatus.VERY_HIGH -> Color.parseColor("#5B0B0B")
    }

    private fun statusToBgColor(status: BpStatus): Int = when (status) {
        BpStatus.LOW -> Color.parseColor("#E8EEFF")
        BpStatus.LOWER_THAN_NORMAL -> Color.parseColor("#E0F2FE")
        BpStatus.NORMAL -> Color.parseColor("#CCFBF1")
        BpStatus.HIGHER_THAN_NORMAL -> Color.parseColor("#FEF3C7")
        BpStatus.HIGH -> Color.parseColor("#FEE2E2")
        BpStatus.VERY_HIGH -> Color.parseColor("#FFD6D6")
    }
}

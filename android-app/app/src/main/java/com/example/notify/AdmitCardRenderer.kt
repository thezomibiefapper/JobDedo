package com.example.notify

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import androidx.core.content.FileProvider
import androidx.core.content.res.ResourcesCompat
import com.example.R
import java.io.File
import java.io.FileOutputStream

data class AdmitCardSharePayload(
    val rollNo: String,
    val title: String,
    val orgName: String,
    val stampText: String,
    val stampVerified: Boolean,
    val dates: List<Pair<String, String>>, // stageLabel to humanDate
    val sourceDomain: String,
    val note: String
)

object AdmitCardRenderer {
    fun shareAdmitCardSnapshot(context: Context, payload: AdmitCardSharePayload): Boolean {
        return runCatching {
            val bitmap = renderBitmap(context, payload)
            val exportDir = File(context.cacheDir, "exports").apply { mkdirs() }
            val safeFile = payload.rollNo.replace(Regex("[^a-zA-Z0-9_-]"), "_").take(40)
            val file = File(exportDir, "jobdedo_admit_${safeFile}.png")
            try {
                FileOutputStream(file).use { out ->
                    bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
                }
            } finally {
                bitmap.recycle()
            }

            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "image/png"
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_TEXT, "${payload.title} · Verified dates tracked on JobDedo (${payload.sourceDomain})")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            val chooser = Intent.createChooser(intent, "Share Exam Hall Admit Card").apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(chooser)
        }.isSuccess
    }

    private fun renderBitmap(context: Context, payload: AdmitCardSharePayload): Bitmap {
        val width = 1080
        val height = 1350
        val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)

        val paperBg = Color.parseColor("#F3EFE4")
        val sheetBg = Color.parseColor("#FCFAF3")
        val ink = Color.parseColor("#12132B")
        val inkSoft = Color.parseColor("#4B4C6B")
        val omrPink = Color.parseColor("#E5326B")
        val highlighter = Color.parseColor("#FFD447")
        val verifiedGreen = Color.parseColor("#0E7A5F")
        val amber = Color.parseColor("#9A5B00")

        val displayTf = ResourcesCompat.getFont(context, R.font.bricolage_grotesque) ?: Typeface.DEFAULT_BOLD
        val bodyTf = ResourcesCompat.getFont(context, R.font.instrument_sans) ?: Typeface.DEFAULT
        val monoTf = ResourcesCompat.getFont(context, R.font.ibm_plex_mono) ?: Typeface.MONOSPACE

        // 1. Cream paper background with dot grid
        canvas.drawColor(paperBg)
        val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(24, 18, 19, 43) }
        var gx = 28f
        while (gx < width) {
            var gy = 28f
            while (gy < height) {
                canvas.drawCircle(gx, gy, 2.2f, dotPaint)
                gy += 36f
            }
            gx += 36f
        }

        // 2. Hard offset paper shadow + main Admit Card sheet
        val cardRect = RectF(64f, 76f, width - 76f, height - 84f)
        val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = ink }
        canvas.drawRoundRect(
            RectF(cardRect.left + 12f, cardRect.top + 12f, cardRect.right + 12f, cardRect.bottom + 12f),
            12f, 12f, shadowPaint
        )
        val cardFill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = sheetBg }
        canvas.drawRoundRect(cardRect, 12f, 12f, cardFill)
        val cardBorder = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = ink
            style = Paint.Style.STROKE
            strokeWidth = 6f
        }
        canvas.drawRoundRect(cardRect, 12f, 12f, cardBorder)

        // 3. Top OMR brand bar
        val brandPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = ink
            typeface = Typeface.create(displayTf, Typeface.BOLD)
            textSize = 44f
        }
        canvas.drawText("JobDedo", 112f, 162f, brandPaint)
        val dotFill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = omrPink }
        canvas.drawCircle(292f, 142f, 12f, dotFill)
        val dotStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = ink
            style = Paint.Style.STROKE
            strokeWidth = 4f
        }
        canvas.drawCircle(292f, 142f, 12f, dotStroke)

        val kickerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = inkSoft
            typeface = monoTf
            textSize = 26f
        }
        canvas.drawText("EXAM HALL ADMIT CARD · NO ADS", 112f, 208f, kickerPaint)

        // Barcode stripes top right
        val barWidths = listOf(6f, 3f, 9f, 4f, 3f, 11f, 4f, 6f, 3f, 8f, 4f, 7f, 3f, 9f, 5f)
        var bx = 760f
        val barPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = ink }
        for (bw in barWidths) {
            canvas.drawRect(bx, 122f, bx + bw, 198f, barPaint)
            bx += bw + 6f
        }

        // Dashed perforation line
        val dashPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(90, 18, 19, 43)
            style = Paint.Style.STROKE
            strokeWidth = 3f
            pathEffect = DashPathEffect(floatArrayOf(14f, 10f), 0f)
        }
        canvas.drawLine(cardRect.left + 20f, 246f, cardRect.right - 20f, 246f, dashPaint)

        // Roll No & Exam Title
        val rollPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = inkSoft
            typeface = monoTf
            textSize = 26f
        }
        canvas.drawText("ROLL NO / ID: ${payload.rollNo.uppercase()}", 112f, 306f, rollPaint)

        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = ink
            typeface = Typeface.create(displayTf, Typeface.BOLD)
            textSize = 54f
        }
        var ty = 376f
        for (line in wrapText(payload.title, titlePaint, 830f).take(3)) {
            canvas.drawText(line, 112f, ty, titlePaint)
            ty += 66f
        }

        val orgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = inkSoft
            typeface = bodyTf
            textSize = 32f
        }
        canvas.drawText(payload.orgName, 112f, ty + 14f, orgPaint)

        // Rotated rubber stamp
        canvas.save()
        canvas.translate(770f, ty - 24f)
        canvas.rotate(-5f)
        val stampColor = if (payload.stampVerified) verifiedGreen else amber
        val stampRect = RectF(-150f, -34f, 150f, 34f)
        val stampStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = stampColor
            style = Paint.Style.STROKE
            strokeWidth = 5f
        }
        canvas.drawRoundRect(stampRect, 8f, 8f, stampStroke)
        val stampTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = stampColor
            typeface = Typeface.create(monoTf, Typeface.BOLD)
            textSize = 26f
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText(payload.stampText.uppercase(), 0f, 10f, stampTextPaint)
        canvas.restore()

        // Decorative OMR strip
        val stripY = ty + 88f
        val bubbleStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = ink
            style = Paint.Style.STROKE
            strokeWidth = 3f
        }
        val highlightFill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = highlighter }
        for (i in 0 until 20) {
            val cx = 128f + i * 43f
            when (i) {
                0 -> {
                    canvas.drawCircle(cx, stripY, 14f, bubbleStroke)
                    canvas.drawCircle(cx, stripY, 5f, shadowPaint)
                }
                11 -> {
                    canvas.drawCircle(cx, stripY, 14f, highlightFill)
                    canvas.drawCircle(cx, stripY, 14f, bubbleStroke)
                }
                19 -> {
                    canvas.drawCircle(cx, stripY, 14f, dotFill)
                    canvas.drawCircle(cx, stripY, 14f, bubbleStroke)
                }
                else -> canvas.drawCircle(cx, stripY, 13f, bubbleStroke)
            }
        }

        // Dates table
        var dy = stripY + 86f
        val sectionLabelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = inkSoft
            typeface = monoTf
            textSize = 24f
        }
        canvas.drawText("KEY MILESTONE DATES", 112f, dy, sectionLabelPaint)
        dy += 34f

        val stagePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = ink
            typeface = Typeface.create(bodyTf, Typeface.BOLD)
            textSize = 32f
        }
        val dateValPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = omrPink
            typeface = Typeface.create(monoTf, Typeface.BOLD)
            textSize = 32f
            textAlign = Paint.Align.RIGHT
        }

        val shownDates = payload.dates.ifEmpty { listOf("Official notification" to "Watch for next drop") }
        for ((stage, dt) in shownDates.take(5)) {
            val rowBox = RectF(112f, dy, width - 124f, dy + 82f)
            val rowFill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = paperBg }
            canvas.drawRoundRect(rowBox, 8f, 8f, rowFill)
            canvas.drawRoundRect(rowBox, 8f, 8f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = ink
                style = Paint.Style.STROKE
                strokeWidth = 3f
            })
            canvas.drawText(stage, 140f, dy + 52f, stagePaint)
            canvas.drawText(dt, width - 150f, dy + 52f, dateValPaint)
            dy += 102f
        }

        // Note
        if (payload.note.isNotBlank() && dy < height - 250f) {
            val notePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = inkSoft
                typeface = bodyTf
                textSize = 26f
            }
            var ny = dy + 24f
            for (line in wrapText(payload.note, notePaint, 830f).take(2)) {
                canvas.drawText(line, 112f, ny, notePaint)
                ny += 36f
            }
        }

        // Footer
        canvas.drawLine(cardRect.left + 20f, height - 196f, cardRect.right - 20f, height - 196f, dashPaint)
        val footPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = inkSoft
            typeface = monoTf
            textSize = 24f
        }
        canvas.drawText("SOURCE: ${payload.sourceDomain.ifBlank { "official portal" }}", 112f, height - 144f, footPaint)
        canvas.drawText("Always confirm on the conducting body's official site.", 112f, height - 108f, footPaint)

        return bmp
    }

    private fun wrapText(text: String, paint: Paint, maxWidth: Float): List<String> {
        val words = text.split(" ")
        val lines = mutableListOf<String>()
        var current = StringBuilder()
        for (w in words) {
            val candidate = if (current.isEmpty()) w else "$current $w"
            if (paint.measureText(candidate) <= maxWidth) {
                current = StringBuilder(candidate)
            } else {
                if (current.isNotEmpty()) lines += current.toString()
                current = StringBuilder(w)
            }
        }
        if (current.isNotEmpty()) lines += current.toString()
        return lines
    }
}

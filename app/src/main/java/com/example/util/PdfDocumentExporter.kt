package com.example.util

import android.content.Context
import android.graphics.*
import android.graphics.pdf.PdfDocument
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import com.example.data.model.PowerPointPresentationState
import com.example.data.model.WordDocumentState
import java.io.File
import java.io.FileOutputStream
import java.util.*

object PdfDocumentExporter {

    // A4 dimensions in PostScript points: 595 x 842 (Portrait)
    private const val A4_WIDTH = 595
    private const val A4_HEIGHT = 842

    // A4 Landscape dimensions: 842 x 595
    private const val LANDSCAPE_WIDTH = 842
    private const val LANDSCAPE_HEIGHT = 595

    /**
     * Generates a beautifully typeset PDF document from Word-style State
     */
    fun generatePdfFromWord(context: Context, state: WordDocumentState, outputFile: File) {
        val pdf = PdfDocument()
        val margin = 54f // 0.75 inch margin
        val printableWidth = A4_WIDTH - (margin * 2)
        val startY = margin + 40f
        
        // Setup Paint
        val paint = Paint().apply {
            isAntiAlias = true
            textSize = state.fontSize
            color = Color.BLACK
            typeface = when (state.fontFamily) {
                "SERIF" -> Typeface.create(Typeface.SERIF, if (state.isBold) Typeface.BOLD else Typeface.NORMAL)
                "MONOSPACE" -> Typeface.create(Typeface.MONOSPACE, if (state.isBold) Typeface.BOLD else Typeface.NORMAL)
                else -> Typeface.create(Typeface.SANS_SERIF, if (state.isBold) Typeface.BOLD else Typeface.NORMAL)
            }
            if (state.isItalic) {
                textSkewX = -0.25f
            }
        }

        // Title Paint
        val titlePaint = Paint().apply {
            isAntiAlias = true
            textSize = 24f
            color = Color.DKGRAY
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }

        var pageNumber = 1
        var pageInfo = PdfDocument.PageInfo.Builder(A4_WIDTH, A4_HEIGHT, pageNumber).create()
        var page = pdf.startPage(pageInfo)
        var canvas = page.canvas

        // Draw Document Title at the top of page 1
        canvas.drawText(state.title, margin, margin + 20f, titlePaint)
        canvas.drawLine(margin, margin + 30f, A4_WIDTH - margin, margin + 30f, Paint().apply {
            color = Color.LTGRAY
            strokeWidth = 1.5f
        })

        var yCursor = startY
        val leading = paint.fontSpacing + 4f

        // Split text by paragraph
        val paragraphs = state.text.split("\n")
        val measuredWidth = FloatArray(1)

        for (paragraph in paragraphs) {
            if (paragraph.isEmpty()) {
                // Empty paragraph is a spacer
                yCursor += leading
                if (yCursor > A4_HEIGHT - margin) {
                    pdf.finishPage(page)
                    pageNumber++
                    pageInfo = PdfDocument.PageInfo.Builder(A4_WIDTH, A4_HEIGHT, pageNumber).create()
                    page = pdf.startPage(pageInfo)
                    canvas = page.canvas
                    yCursor = margin + 20f
                }
                continue
            }

            var textOffset = 0
            while (textOffset < paragraph.length) {
                // Break paragraph text to fit within printable margins
                val charsCount = paint.breakText(
                    paragraph,
                    textOffset,
                    paragraph.length,
                    true,
                    printableWidth,
                    measuredWidth
                )

                if (charsCount <= 0) break

                var line = paragraph.substring(textOffset, textOffset + charsCount)
                
                // Keep words intact if possible by breaking at space
                var adjustedCount = charsCount
                if (textOffset + charsCount < paragraph.length && line.contains(" ")) {
                    val lastSpace = line.lastIndexOf(' ')
                    if (lastSpace > 0) {
                        adjustedCount = lastSpace + 1
                        line = paragraph.substring(textOffset, textOffset + lastSpace)
                    }
                }

                // Calculate alignment offset
                var xOffset = margin
                if (state.alignment == "CENTER") {
                    val textW = paint.measureText(line)
                    xOffset = margin + (printableWidth - textW) / 2f
                } else if (state.alignment == "RIGHT") {
                    val textW = paint.measureText(line)
                    xOffset = margin + (printableWidth - textW)
                }

                canvas.drawText(line, xOffset, yCursor, paint)
                yCursor += leading
                textOffset += adjustedCount

                // Handle pagination
                if (yCursor > A4_HEIGHT - margin) {
                    // Draw page number at bottom of page
                    drawFooter(canvas, pageNumber)
                    pdf.finishPage(page)
                    
                    pageNumber++
                    pageInfo = PdfDocument.PageInfo.Builder(A4_WIDTH, A4_HEIGHT, pageNumber).create()
                    page = pdf.startPage(pageInfo)
                    canvas = page.canvas
                    yCursor = margin + 20f
                }
            }
            // Add extra space between paragraphs
            yCursor += 8f
        }

        // Draw last page footer before finishing
        drawFooter(canvas, pageNumber)
        pdf.finishPage(page)

        // Write output
        FileOutputStream(outputFile).use { fos ->
            pdf.writeTo(fos)
        }
        pdf.close()
    }

    private fun drawFooter(canvas: Canvas, pageNumber: Int) {
        val footerPaint = Paint().apply {
            color = Color.GRAY
            textSize = 9f
            isAntiAlias = true
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        }
        val footerText = "- Seite $pageNumber -"
        val textWidth = footerPaint.measureText(footerText)
        canvas.drawText(footerText, (A4_WIDTH - textWidth) / 2f, A4_HEIGHT - 30f, footerPaint)
    }

    /**
     * Generates a structural Landscape PDF presentation from Slides State (PowerPoint equivalent)
     */
    fun generatePdfFromSlides(context: Context, state: PowerPointPresentationState, outputFile: File) {
        val pdf = PdfDocument()

        val titlePaint = Paint().apply {
            isAntiAlias = true
            textSize = 32f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }

        val bodyPaint = Paint().apply {
            isAntiAlias = true
            textSize = 18f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        }

        val footerPaint = Paint().apply {
            isAntiAlias = true
            textSize = 10f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.ITALIC)
        }

        state.slides.forEachIndexed { index, slide ->
            val pageInfo = PdfDocument.PageInfo.Builder(LANDSCAPE_WIDTH, LANDSCAPE_HEIGHT, index + 1).create()
            val page = pdf.startPage(pageInfo)
            val canvas = page.canvas

            // Parse Colors safely
            val bgColor = try { Color.parseColor(slide.bgColorHex) } catch (e: Exception) { Color.parseColor("#4F46E5") }
            val textColor = try { Color.parseColor(slide.textColorHex) } catch (e: Exception) { Color.WHITE }

            // Draw solid Background
            canvas.drawColor(bgColor)

            // Setup paint colors
            titlePaint.color = textColor
            bodyPaint.color = textColor
            footerPaint.color = textColor.adjustAlpha(0.6f)

            // Draw Slides Theme Header Line
            val accentPaint = Paint().apply {
                color = textColor.adjustAlpha(0.3f)
                strokeWidth = 2f
            }
            canvas.drawLine(50f, 85f, LANDSCAPE_WIDTH - 50f, 85f, accentPaint)

            // Slide Index Marker
            val indexMarker = "Folie ${index + 1} von ${state.slides.size}"
            val markerW = footerPaint.measureText(indexMarker)
            canvas.drawText(indexMarker, LANDSCAPE_WIDTH - 50f - markerW, 50f, footerPaint)
            
            // Document Title Header Spec
            canvas.drawText(state.title, 50f, 50f, footerPaint)

            // Write Slide Title with Alignment
            var titleX = 50f
            if (slide.alignment == "CENTER") {
                val titleW = titlePaint.measureText(slide.title)
                titleX = (LANDSCAPE_WIDTH - titleW) / 2f
            } else if (slide.alignment == "RIGHT") {
                val titleW = titlePaint.measureText(slide.title)
                titleX = LANDSCAPE_WIDTH - 50f - titleW
            }
            canvas.drawText(slide.title, titleX, 140f, titlePaint)

            // Write Slide Body (Wrapped lines)
            val lines = slide.body.split("\n")
            var bodyY = 220f
            val spacing = bodyPaint.fontSpacing + 6f
            val maxWidth = LANDSCAPE_WIDTH - 100f

            for (paragraph in lines) {
                var offset = 0
                val measured = FloatArray(1)
                while (offset < paragraph.length) {
                    val count = bodyPaint.breakText(paragraph, offset, paragraph.length, true, maxWidth, measured)
                    if (count <= 0) break
                    
                    var lineText = paragraph.substring(offset, offset + count)
                    // adjust for word bounds
                    var actualCount = count
                    if (offset + count < paragraph.length && lineText.contains(" ")) {
                        val lastSp = lineText.lastIndexOf(' ')
                        if (lastSp > 0) {
                            actualCount = lastSp + 1
                            lineText = paragraph.substring(offset, offset + lastSp)
                        }
                    }

                    var drawX = 50f
                    if (slide.alignment == "CENTER") {
                        val lineW = bodyPaint.measureText(lineText)
                        drawX = (LANDSCAPE_WIDTH - lineW) / 2f
                    } else if (slide.alignment == "RIGHT") {
                        val lineW = bodyPaint.measureText(lineText)
                        drawX = LANDSCAPE_WIDTH - 50f - lineW
                    }

                    canvas.drawText(lineText, drawX, bodyY, bodyPaint)
                    bodyY += spacing
                    offset += actualCount
                }
                bodyY += 12f // spacer between paragraphs
                if (bodyY > LANDSCAPE_HEIGHT - 60f) break // Avoid overlap on footer
            }

            // Draw copyright or brand logo footer
            canvas.drawText("Erstellt mit Dokumenten-Editor", 50f, LANDSCAPE_HEIGHT - 35f, footerPaint)

            pdf.finishPage(page)
        }

        // Write presentation output
        FileOutputStream(outputFile).use { fos ->
            pdf.writeTo(fos)
        }
        pdf.close()
    }

    /**
     * Merges multiple PDF files into one output PDF using standard Android PdfRenderer
     */
    fun mergePdfs(context: Context, srcFiles: List<File>, outputFile: File): Boolean {
        if (srcFiles.isEmpty()) return false
        val destPdf = PdfDocument()
        var pageCountCumulative = 1

        try {
            srcFiles.forEach { srcFile ->
                if (!srcFile.exists() || srcFile.length() == 0L) return@forEach
                val pfd = ParcelFileDescriptor.open(srcFile, ParcelFileDescriptor.MODE_READ_ONLY)
                val renderer = PdfRenderer(pfd)

                for (i in 0 until renderer.pageCount) {
                    val page = renderer.openPage(i)
                    
                    // Render page into a matching bitmap
                    val bitmap = Bitmap.createBitmap(page.width, page.height, Bitmap.Config.ARGB_8888)
                    page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)

                    // Draw bitmap on the new PDF page
                    val pageInfo = PdfDocument.PageInfo.Builder(page.width, page.height, pageCountCumulative).create()
                    val newPage = destPdf.startPage(pageInfo)
                    
                    newPage.canvas.drawBitmap(bitmap, 0f, 0f, null)
                    destPdf.finishPage(newPage)
                    
                    bitmap.recycle()
                    page.close()
                    pageCountCumulative++
                }
                renderer.close()
                pfd.close()
            }

            FileOutputStream(outputFile).use { fos ->
                destPdf.writeTo(fos)
            }
            return true
        } catch (e: Exception) {
            e.printStackTrace()
            return false
        } finally {
            destPdf.close()
        }
    }

    /**
     * Splits selected page indices out of a single PDF file and writes to outputFile
     */
    fun splitPdf(context: Context, srcFile: File, pageIndices: List<Int>, outputFile: File): Boolean {
        if (!srcFile.exists() || pageIndices.isEmpty()) return false
        val destPdf = PdfDocument()

        try {
            val pfd = ParcelFileDescriptor.open(srcFile, ParcelFileDescriptor.MODE_READ_ONLY)
            val renderer = PdfRenderer(pfd)

            pageIndices.forEachIndexed { outputIndex, rawPageIndex ->
                if (rawPageIndex in 0 until renderer.pageCount) {
                    val page = renderer.openPage(rawPageIndex)

                    val bitmap = Bitmap.createBitmap(page.width, page.height, Bitmap.Config.ARGB_8888)
                    page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)

                    val pageInfo = PdfDocument.PageInfo.Builder(page.width, page.height, outputIndex + 1).create()
                    val newPage = destPdf.startPage(pageInfo)

                    newPage.canvas.drawBitmap(bitmap, 0f, 0f, null)
                    destPdf.finishPage(newPage)

                    bitmap.recycle()
                    page.close()
                }
            }

            renderer.close()
            pfd.close()

            FileOutputStream(outputFile).use { fos ->
                destPdf.writeTo(fos)
            }
            return true
        } catch (e: Exception) {
            e.printStackTrace()
            return false
        } finally {
            destPdf.close()
        }
    }

    /**
     * Utility to grab total pages from a PDF for UI display or splitting picker
     */
    fun getPdfPageCount(srcFile: File): Int {
        if (!srcFile.exists() || srcFile.length() == 0L) return 0
        return try {
            val pfd = ParcelFileDescriptor.open(srcFile, ParcelFileDescriptor.MODE_READ_ONLY)
            val renderer = PdfRenderer(pfd)
            val count = renderer.pageCount
            renderer.close()
            pfd.close()
            count
        } catch (e: Exception) {
            0
        }
    }

    // Adjust opacity for alpha styling
    private fun Int.adjustAlpha(factor: Float): Int {
        val alpha = Math.round(Color.alpha(this) * factor)
        val red = Color.red(this)
        val green = Color.green(this)
        val blue = Color.blue(this)
        return Color.argb(alpha, red, green, blue)
    }

    /**
     * Copies a file to the public Downloads folder so it's directly "downloaded" by the user.
     * Returns the target destination string if successful, or null if failed.
     */
    fun saveFileToDownloads(context: Context, srcFile: File, displayName: String): String? {
        if (!srcFile.exists()) return null
        val resolver = context.contentResolver
        try {
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
                val contentValues = android.content.ContentValues().apply {
                    put(android.provider.MediaStore.MediaColumns.DISPLAY_NAME, displayName)
                    put(android.provider.MediaStore.MediaColumns.MIME_TYPE, "application/pdf")
                    put(android.provider.MediaStore.MediaColumns.RELATIVE_PATH, android.os.Environment.DIRECTORY_DOWNLOADS)
                }
                val uri = resolver.insert(android.provider.MediaStore.Downloads.EXTERNAL_CONTENT_URI, contentValues)
                    ?: return null
                resolver.openOutputStream(uri)?.use { output ->
                    srcFile.inputStream().use { input ->
                        input.copyTo(output)
                    }
                }
                return "Downloads/$displayName"
            } else {
                // Pre-Q fallback
                val downloadsDir = android.os.Environment.getExternalStoragePublicDirectory(android.os.Environment.DIRECTORY_DOWNLOADS)
                if (!downloadsDir.exists()) {
                    downloadsDir.mkdirs()
                }
                val destFile = File(downloadsDir, displayName)
                srcFile.inputStream().use { input ->
                    destFile.outputStream().use { output ->
                        input.copyTo(output)
                    }
                }
                return destFile.absolutePath
            }
        } catch (e: Exception) {
            e.printStackTrace()
            // Fallback: write directly to external files directory if downloads is inaccessible
            try {
                val fallbackDir = context.getExternalFilesDir(android.os.Environment.DIRECTORY_DOWNLOADS)
                if (fallbackDir != null) {
                    val destFile = File(fallbackDir, displayName)
                    srcFile.inputStream().use { input ->
                        destFile.outputStream().use { output ->
                            input.copyTo(output)
                        }
                    }
                    return destFile.absolutePath
                }
            } catch (ex: Exception) {
                ex.printStackTrace()
            }
            return null
        }
    }
}

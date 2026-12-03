package com.example.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.OpenableColumns
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import kotlin.math.roundToInt

data class ImportedBookPayload(
    val bookId: String,
    val title: String,
    val pagesText: List<String>,
    val hasLocalPdf: Boolean
)

object BookFileHelper {

    fun pdfFileForBook(context: Context, bookId: String): File {
        val booksDir = File(context.filesDir, "books").apply { mkdirs() }
        return File(booksDir, "$bookId.pdf")
    }

    suspend fun importFromUri(context: Context, uri: Uri): Result<ImportedBookPayload> =
        withContext(Dispatchers.IO) {
            runCatching {
                val resolver = context.contentResolver
                val displayName = resolveDisplayName(context, uri)
                val mimeType = resolver.getType(uri).orEmpty().lowercase()
                val isPdf = mimeType.contains("pdf") || displayName.lowercase().endsWith(".pdf")
                val bookId = "book_${System.currentTimeMillis()}"

                if (isPdf) {
                    val outFile = pdfFileForBook(context, bookId)
                    resolver.openInputStream(uri)?.use { input ->
                        FileOutputStream(outFile).use { output ->
                            input.copyTo(output)
                        }
                    } ?: error("Faylka PDF-ka lama furi karin.")

                    val pageCount = ParcelFileDescriptor.open(
                        outFile,
                        ParcelFileDescriptor.MODE_READ_ONLY
                    ).use { pfd ->
                        PdfRenderer(pfd).use { renderer ->
                            renderer.pageCount
                        }
                    }

                    if (pageCount <= 0) {
                        outFile.delete()
                        error("PDF-kan bogag kuma jiraan.")
                    }

                    val title = displayName.substringBeforeLast(".")
                        .ifBlank { "Buug PDF ah" }
                        .take(190)
                    val pages = (1..pageCount).map { pageNum ->
                        "Bogga PDF $pageNum/$pageCount ee '$title'. " +
                            "Riix 'Turjun Boggan' si Gemini AI uu u akhriyo sawirka bogga una turjumo Af-Soomaali."
                    }

                    ImportedBookPayload(
                        bookId = bookId,
                        title = title,
                        pagesText = pages,
                        hasLocalPdf = true
                    )
                } else {
                    val rawText = resolver.openInputStream(uri)?.bufferedReader()?.use {
                        it.readText()
                    } ?: error("Faylka qoraalka lama akhrin karin.")

                    val title = displayName.substringBeforeLast(".")
                        .ifBlank { "Buug Qoraal ah" }
                        .take(190)
                    val pages = paginateText(rawText)
                    ImportedBookPayload(
                        bookId = bookId,
                        title = title,
                        pagesText = pages,
                        hasLocalPdf = false
                    )
                }
            }
        }

    fun paginateText(rawText: String, targetCharsPerPage: Int = 1600): List<String> {
        val normalized = rawText.replace("\r\n", "\n").trim()
        if (normalized.isEmpty()) return listOf("")

        val paragraphs = normalized.split(Regex("\n\\s*\n"))
        val pages = mutableListOf<String>()
        val current = StringBuilder()

        for (para in paragraphs) {
            val trimmed = para.trim()
            if (trimmed.isEmpty()) continue

            if (current.isNotEmpty() && current.length + trimmed.length + 2 > targetCharsPerPage) {
                pages.add(current.toString().trim())
                current.clear()
            }

            if (trimmed.length > targetCharsPerPage) {
                val words = trimmed.split(Regex("\\s+"))
                for (word in words) {
                    if (current.length + word.length + 1 > targetCharsPerPage && current.isNotEmpty()) {
                        pages.add(current.toString().trim())
                        current.clear()
                    }
                    if (current.isNotEmpty()) current.append(' ')
                    current.append(word)
                }
            } else {
                if (current.isNotEmpty()) current.append("\n\n")
                current.append(trimmed)
            }
        }

        if (current.isNotEmpty()) {
            pages.add(current.toString().trim())
        }

        return if (pages.isEmpty()) listOf(normalized) else pages
    }

    suspend fun renderPdfPageBitmap(
        context: Context,
        bookId: String,
        pageIndexZeroBased: Int,
        targetWidthPx: Int = 1080
    ): Bitmap? = withContext(Dispatchers.IO) {
        runCatching {
            val file = pdfFileForBook(context, bookId)
            if (!file.exists()) return@withContext null

            ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                PdfRenderer(pfd).use { renderer ->
                    if (pageIndexZeroBased !in 0 until renderer.pageCount) {
                        return@withContext null
                    }
                    renderer.openPage(pageIndexZeroBased).use { page ->
                        val aspect = page.height.toFloat() / page.width.coerceAtLeast(1).toFloat()
                        val width = targetWidthPx.coerceIn(480, 1440)
                        val height = (width * aspect).roundToInt().coerceAtLeast(1)
                        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
                        val canvas = Canvas(bitmap)
                        canvas.drawColor(Color.WHITE)
                        page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                        bitmap
                    }
                }
            }
        }.getOrNull()
    }

    fun buildSomaliManuscriptText(
        book: BookDoc,
        pages: List<BookPageDoc>,
        glossary: List<GlossaryTermDoc>
    ): String = buildString {
        appendLine("====================================================")
        appendLine(book.title.uppercase())
        appendLine("Qoraaga: ${book.author}")
        appendLine("Tirada Bogagga: ${book.totalPages} bog")
        appendLine("La Turjumay: ${book.translatedPagesCount} / ${book.totalPages} bog")
        appendLine("====================================================")
        appendLine()

        if (glossary.isNotEmpty()) {
            appendLine("QAAMUUSKA EREYADA BUUGGA:")
            glossary.forEach { term ->
                appendLine("- ${term.sourceTerm} -> ${term.somaliEquivalent}")
            }
            appendLine()
            appendLine("----------------------------------------------------")
            appendLine()
        }

        pages.forEach { page ->
            appendLine("--- BOGGA ${page.pageNumber} ---")
            if (page.translatedSomaliText.isNotBlank()) {
                appendLine(page.translatedSomaliText.trim())
            } else {
                appendLine("[Weli lama turjumin — Qoraalkii asalka ahaa:]")
                appendLine(page.originalText.trim())
            }
            if (page.meaningNotes.isNotBlank()) {
                appendLine()
                appendLine("[Xusuusin Micne]: ${page.meaningNotes.trim()}")
            }
            appendLine()
        }
    }

    private fun resolveDisplayName(context: Context, uri: Uri): String {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) {
                        val name = cursor.getString(idx)
                        if (!name.isNullOrBlank()) return name
                    }
                }
            }
        return uri.lastPathSegment?.substringAfterLast('/') ?: "Buug_Cusub"
    }
}

package com.example.ai

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.OpenableColumns
import androidx.compose.runtime.Immutable
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.util.zip.ZipInputStream

@Immutable
data class AiImageAttachment(
    val id: String,
    val uriString: String,
    val displayName: String,
    val bitmap: Bitmap
)

@Immutable
data class AiDocumentAttachment(
    val id: String,
    val uriString: String,
    val displayName: String,
    val mimeType: String,
    val pdfBytes: ByteArray? = null,
    val extractedText: String? = null
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is AiDocumentAttachment) return false
        return id == other.id && uriString == other.uriString && displayName == other.displayName
    }

    override fun hashCode(): Int = id.hashCode()
}

object AttachmentProcessor {
    private const val MAX_IMAGE_DIM = 1600
    private const val MAX_PDF_BYTES = 12 * 1024 * 1024 // 12 MB safe under 20 MB Gemini inline limit
    private const val MAX_TEXT_CHARS = 36_000

    suspend fun loadImageAttachment(context: Context, uri: Uri): Result<AiImageAttachment> =
        withContext(Dispatchers.IO) {
            runCatching {
                val resolver = context.contentResolver
                val name = queryDisplayName(context, uri) ?: "Фото.jpg"

                // First decode bounds only to prevent OOM on high-res Samsung camera photos
                val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                resolver.openInputStream(uri)?.use { stream ->
                    BitmapFactory.decodeStream(stream, null, boundsOpts)
                }
                val rawW = boundsOpts.outWidth.coerceAtLeast(1)
                val rawH = boundsOpts.outHeight.coerceAtLeast(1)
                var sampleSize = 1
                while (rawW / sampleSize > MAX_IMAGE_DIM * 2 || rawH / sampleSize > MAX_IMAGE_DIM * 2) {
                    sampleSize *= 2
                }

                val decodeOpts = BitmapFactory.Options().apply {
                    inSampleSize = sampleSize
                    inPreferredConfig = Bitmap.Config.ARGB_8888
                }
                val decoded = resolver.openInputStream(uri)?.use { stream ->
                    BitmapFactory.decodeStream(stream, null, decodeOpts)
                } ?: error("Не удалось прочитать изображение")

                val finalBitmap = scaleBitmapIfNeeded(decoded, MAX_IMAGE_DIM)
                if (finalBitmap !== decoded) {
                    decoded.recycle()
                }

                AiImageAttachment(
                    id = "${uri}_${System.nanoTime()}",
                    uriString = uri.toString(),
                    displayName = name,
                    bitmap = finalBitmap
                )
            }
        }

    suspend fun loadDocumentAttachment(context: Context, uri: Uri): Result<AiDocumentAttachment> =
        withContext(Dispatchers.IO) {
            runCatching {
                val resolver = context.contentResolver
                val name = queryDisplayName(context, uri) ?: "Документ"
                val mime = resolver.getType(uri) ?: inferMimeFromName(name)
                val lowerName = name.lowercase()

                when {
                    mime.equals("application/pdf", ignoreCase = true) || lowerName.endsWith(".pdf") -> {
                        val bytes = readBoundedBytes(context, uri, MAX_PDF_BYTES)
                            ?: error("PDF слишком большой (максимум 12 МБ) или не читается")
                        AiDocumentAttachment(
                            id = "${uri}_${System.nanoTime()}",
                            uriString = uri.toString(),
                            displayName = name,
                            mimeType = "application/pdf",
                            pdfBytes = bytes
                        )
                    }
                    lowerName.endsWith(".docx") ||
                        mime.contains("wordprocessingml", ignoreCase = true) -> {
                        val text = extractDocxText(context, uri)
                        if (text.isBlank()) error("Не удалось извлечь текст из DOCX файла")
                        AiDocumentAttachment(
                            id = "${uri}_${System.nanoTime()}",
                            uriString = uri.toString(),
                            displayName = name,
                            mimeType = "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
                            extractedText = text.take(MAX_TEXT_CHARS)
                        )
                    }
                    else -> {
                        val text = resolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { reader ->
                            val buf = CharArray(4096)
                            val sb = StringBuilder()
                            var read = reader.read(buf)
                            while (read != -1 && sb.length < MAX_TEXT_CHARS) {
                                val remaining = MAX_TEXT_CHARS - sb.length
                                sb.append(buf, 0, minOf(read, remaining))
                                read = reader.read(buf)
                            }
                            sb.toString()
                        }.orEmpty()
                        if (text.isBlank()) error("Файл пуст или не содержит читаемого текста")
                        AiDocumentAttachment(
                            id = "${uri}_${System.nanoTime()}",
                            uriString = uri.toString(),
                            displayName = name,
                            mimeType = mime,
                            extractedText = text
                        )
                    }
                }
            }
        }

    private fun scaleBitmapIfNeeded(source: Bitmap, maxDim: Int): Bitmap {
        val w = source.width
        val h = source.height
        if (w <= maxDim && h <= maxDim) return source
        val ratio = minOf(maxDim.toFloat() / w.toFloat(), maxDim.toFloat() / h.toFloat())
        val targetW = (w * ratio).toInt().coerceAtLeast(1)
        val targetH = (h * ratio).toInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(source, targetW, targetH, true)
    }

    private fun readBoundedBytes(context: Context, uri: Uri, maxBytes: Int): ByteArray? {
        val out = ByteArrayOutputStream()
        context.contentResolver.openInputStream(uri)?.use { input ->
            val buffer = ByteArray(16 * 1024)
            var total = 0
            while (true) {
                val read = input.read(buffer)
                if (read == -1) break
                total += read
                if (total > maxBytes) return null
                out.write(buffer, 0, read)
            }
        } ?: return null
        return out.toByteArray()
    }

    private fun extractDocxText(context: Context, uri: Uri): String {
        val sb = StringBuilder()
        context.contentResolver.openInputStream(uri)?.use { input ->
            ZipInputStream(input).use { zip ->
                var entry = zip.nextEntry
                while (entry != null) {
                    if (entry.name == "word/document.xml") {
                        val xml = zip.bufferedReader(Charsets.UTF_8).readText()
                        val cleaned = xml
                            .replace(Regex("</w:p>"), "\n")
                            .replace(Regex("<[^>]+>"), " ")
                            .replace("&amp;", "&")
                            .replace("&lt;", "<")
                            .replace("&gt;", ">")
                            .replace("&quot;", "\"")
                            .replace(Regex("[ \\t]+"), " ")
                            .replace(Regex("\\n\\s+"), "\n")
                            .trim()
                        sb.append(cleaned)
                        break
                    }
                    entry = zip.nextEntry
                }
            }
        }
        return sb.toString()
    }

    private fun queryDisplayName(context: Context, uri: Uri): String? {
        return runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) cursor.getString(idx) else null
                } else null
            }
        }.getOrNull()
    }

    private fun inferMimeFromName(name: String): String {
        val l = name.lowercase()
        return when {
            l.endsWith(".pdf") -> "application/pdf"
            l.endsWith(".md") -> "text/markdown"
            l.endsWith(".csv") -> "text/csv"
            l.endsWith(".json") -> "application/json"
            l.endsWith(".docx") -> "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
            else -> "text/plain"
        }
    }
}

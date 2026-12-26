package app.cupnlog.data

import java.io.ByteArrayOutputStream
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.zip.Deflater
import java.util.zip.DeflaterOutputStream
import java.util.zip.Inflater

/** Android actuals for the common platform expectations (see data/Platform.kt). */

private val cachedDateFormatters = ConcurrentHashMap<Locale, DateTimeFormatter>()

actual fun nowEpochMs(): Long = System.currentTimeMillis()

actual fun formatEpochDateTime(epochMs: Long): String {
    val locale = Locale.getDefault()
    val formatter = cachedDateFormatters.computeIfAbsent(locale) {
        DateTimeFormatter.ofPattern("EEE d MMM yyyy · HH:mm", it)
    }
    val dateTime = Instant.ofEpochMilli(epochMs).atZone(ZoneId.systemDefault())
    return dateTime.format(formatter)
}

actual fun zlibDeflate(data: ByteArray): ByteArray {
    val out = ByteArrayOutputStream()
    DeflaterOutputStream(out, Deflater(Deflater.BEST_COMPRESSION)).use { stream ->
        stream.write(data)
    }
    return out.toByteArray()
}

actual fun zlibInflateCapped(data: ByteArray, maxBytes: Int): ByteArray {
    val inflater = Inflater()
    try {
        inflater.setInput(data)
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(4096)
        while (!inflater.finished()) {
            val read = try {
                inflater.inflate(buffer)
            } catch (e: Exception) {
                throw IllegalArgumentException("Malformed compressed payload", e)
            }
            if (read == 0) {
                if (inflater.finished()) break
                if (inflater.needsInput() || inflater.needsDictionary()) {
                    throw IllegalArgumentException("Truncated compressed payload")
                }
                continue
            }
            out.write(buffer, 0, read)
            if (out.size() > maxBytes) {
                throw PayloadTooLargeException()
            }
        }
        return out.toByteArray()
    } finally {
        inflater.end()
    }
}

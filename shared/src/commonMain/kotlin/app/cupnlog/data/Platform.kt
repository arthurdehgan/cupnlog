package app.cupnlog.data

import kotlin.math.abs
import kotlin.random.Random
import kotlin.time.ExperimentalTime
import kotlin.time.TimeSource

/**
 * Platform services shared code cannot implement itself, declared here as
 * expects with androidMain/iosMain actuals. Everything that CAN be common
 * (monotonic clock, UUIDs, exact decimal rounding, fixed formatting) is
 * implemented in this file so both platforms behave identically.
 */

/** Wall-clock time in epoch milliseconds (session timestamps, reveal stamps). */
expect fun nowEpochMs(): Long

/** Formats an epoch-ms instant as "EEE d MMM yyyy · HH:mm" in the local timezone/locale. */
expect fun formatEpochDateTime(epochMs: Long): String

/**
 * zlib-format compression (RFC 1950 wrapper, as produced by java.util.zip
 * Deflater and zlib's compress2) so payloads stay interchangeable between
 * Android and iOS devices. [zlibInflateCapped] refuses output past [maxBytes].
 */
expect fun zlibDeflate(data: ByteArray): ByteArray

/** Thrown by [zlibInflateCapped] when the inflated output would exceed the cap. */
class PayloadTooLargeException : Exception("Inflated payload exceeds the size cap")

/**
 * Inflates [data] refusing more than [maxBytes] of output.
 * Throws [PayloadTooLargeException] over the cap, [IllegalArgumentException] when malformed.
 */
expect fun zlibInflateCapped(data: ByteArray, maxBytes: Int): ByteArray

/** Monotonic clock: only differences are meaningful (the cupping timer). */
@OptIn(ExperimentalTime::class)
private val monotonicStart = TimeSource.Monotonic.markNow()

@OptIn(ExperimentalTime::class)
fun monotonicNowMs(): Long = monotonicStart.elapsedNow().inWholeMilliseconds

/** Random RFC-4122 version-4 UUID string, for session and participant ids. */
fun randomUuidString(): String {
    val bytes = Random.nextBytes(16)
    bytes[6] = ((bytes[6].toInt() and 0x0f) or 0x40).toByte()
    bytes[8] = ((bytes[8].toInt() and 0x3f) or 0x80).toByte()
    val hex = bytes.joinToString("") { byte ->
        val value = byte.toInt() and 0xff
        val hi = (value ushr 4).toString(16)
        val lo = (value and 0x0f).toString(16)
        hi + lo
    }
    return buildString(36) {
        append(hex, 0, 8); append('-')
        append(hex, 8, 12); append('-')
        append(hex, 12, 16); append('-')
        append(hex, 16, 20); append('-')
        append(hex, 20, 32)
    }
}

/**
 * Exact two-decimal half-up rounding of the exact binary [value], as a signed
 * count of hundredths. This replicates `BigDecimal(value).setScale(2, HALF_UP)`
 * (house rounding discipline, see AGENTS.md) without java.math: the IEEE-754
 * decomposition is exact integer arithmetic in a Long for every magnitude this
 * app produces. Absurd magnitudes fall back to a multiply-and-round.
 */
internal fun roundToHundredths(value: Double): Long {
    if (value.isNaN() || value.isInfinite()) {
        throw IllegalArgumentException("Cannot round $value")
    }
    val magnitude = abs(value)
    if (magnitude >= 1e12) {
        val fast = kotlin.math.floor(magnitude * 100.0 + 0.5).toLong()
        return if (value < 0) -fast else fast
    }
    val bits = value.toRawBits()
    val negative = bits < 0
    val exponentBits = ((bits ushr 52) and 0x7ff).toInt()
    val fraction = bits and ((1L shl 52) - 1)
    val mantissa: Long
    val binaryExponent: Int // value = mantissa * 2^binaryExponent
    if (exponentBits == 0) {
        mantissa = fraction
        binaryExponent = -1074
    } else {
        mantissa = fraction or (1L shl 52)
        binaryExponent = exponentBits - 1075
    }
    // hundredths = round-half-up(mantissa * 100 * 2^binaryExponent); mantissa < 2^53.
    val scaled = mantissa * 100
    val hundredths: Long = when {
        binaryExponent >= 0 -> scaled shl binaryExponent
        else -> {
            val shift = -binaryExponent
            if (shift >= 61) {
                0L
            } else {
                val quotient = scaled ushr shift
                val remainder = scaled and ((1L shl shift) - 1)
                val half = 1L shl (shift - 1)
                if (remainder >= half) quotient + 1 else quotient
            }
        }
    }
    return if (negative) -hundredths else hundredths
}

/** Formats a signed hundredths count with exactly two decimals, e.g. -250 -> "-2.50". */
internal fun formatHundredths(hundredths: Long): String {
    val negative = hundredths < 0
    val magnitude = abs(hundredths)
    val whole = magnitude / 100
    val fraction = (magnitude % 100).toInt()
    val fractionText = if (fraction < 10) "0$fraction" else fraction.toString()
    return (if (negative) "-" else "") + whole + "." + fractionText
}

/** Formats [value] with exactly two decimals, half up (the house "%.2f"). */
internal fun formatFixed2(value: Double): String = formatHundredths(roundToHundredths(value))

@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package app.cupnlog.data

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import kotlinx.cinterop.CPointer
import kotlinx.cinterop.alloc
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.allocArray
import kotlinx.cinterop.ULongVar
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.reinterpret
import kotlinx.cinterop.usePinned
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import platform.Foundation.NSDate
import platform.Foundation.NSDateFormatter
import platform.Foundation.NSLocale
import platform.Foundation.NSUserDefaults
import platform.Foundation.currentLocale
import platform.Foundation.localeIdentifier
import platform.CoreFoundation.CFAbsoluteTimeGetCurrent
import platform.zlib.Z_BEST_COMPRESSION
import platform.zlib.Z_BUF_ERROR
import platform.zlib.Z_OK
import platform.zlib.compress2
import platform.zlib.compressBound
import platform.zlib.uncompress

/**
 * iOS actuals for the common platform expectations (see data/Platform.kt).
 * NOTE: written without a local Xcode to compile against yet — first iOS
 * build on a Mac with Xcode must confirm these Foundation/zlib bindings.
 */

/**
 * iOS actual for [CuppingRepository]: the same keys the Android DataStore
 * store uses, held in NSUserDefaults. Flows are state flows updated on every
 * write and persisted straight through.
 */
class IosCuppingRepository : CuppingRepository {

    private val defaults = NSUserDefaults.standardUserDefaults
    private val writeMutex = Mutex()
    private var corruptRawHistory: String? = null

    private val _sessions = MutableStateFlow(loadInitialSessions())
    override val sessions: Flow<List<SavedSession>> = _sessions.asStateFlow()

    private val _soundOn = MutableStateFlow(storedBoolean(KEY_SOUND, default = true))
    override val soundOn: Flow<Boolean> = _soundOn.asStateFlow()

    private val _vibrateOn = MutableStateFlow(storedBoolean(KEY_VIBRATE, default = false))
    override val vibrateOn: Flow<Boolean> = _vibrateOn.asStateFlow()

    private val _scaQualityTerms =
        MutableStateFlow(storedBoolean(KEY_SCA_QUALITY_TERMS, default = false))
    override val scaQualityTerms: Flow<Boolean> = _scaQualityTerms.asStateFlow()

    private val _themeMode =
        MutableStateFlow(ThemeMode.fromWireValue(defaults.stringForKey(KEY_THEME_MODE)))
    override val themeMode: Flow<ThemeMode> = _themeMode.asStateFlow()

    private val _myId = MutableStateFlow(defaults.stringForKey(KEY_MY_ID).orEmpty())
    override val myId: Flow<String> = _myId.asStateFlow()

    private val _myName = MutableStateFlow(defaults.stringForKey(KEY_MY_NAME).orEmpty())
    override val myName: Flow<String> = _myName.asStateFlow()

    override suspend fun setSoundOn(enabled: Boolean) = writeMutex.withLock {
        _soundOn.value = enabled
        defaults.setBool(enabled, forKey = KEY_SOUND)
    }

    override suspend fun setVibrateOn(enabled: Boolean) = writeMutex.withLock {
        _vibrateOn.value = enabled
        defaults.setBool(enabled, forKey = KEY_VIBRATE)
    }

    override suspend fun setScaQualityTerms(enabled: Boolean) = writeMutex.withLock {
        _scaQualityTerms.value = enabled
        defaults.setBool(enabled, forKey = KEY_SCA_QUALITY_TERMS)
    }

    override suspend fun setThemeMode(mode: ThemeMode) = writeMutex.withLock {
        _themeMode.value = mode
        defaults.setObject(mode.wireValue, forKey = KEY_THEME_MODE)
    }

    override suspend fun getOrCreateMyId(): String = writeMutex.withLock {
        _myId.value.ifBlank {
            val generated = randomUuidString()
            _myId.value = generated
            defaults.setObject(generated, forKey = KEY_MY_ID)
            generated
        }
    }

    override suspend fun setMyName(name: String) = writeMutex.withLock {
        val cleaned = name.trim().take(CuppingRepository.MY_NAME_MAX_LENGTH)
        _myName.value = cleaned
        defaults.setObject(cleaned, forKey = KEY_MY_NAME)
    }

    override suspend fun save(session: SavedSession) = writeMutex.withLock {
        backupCorruptHistoryIfNeeded()
        val updated = (listOf(session) + _sessions.value.filterNot { it.id == session.id })
            .sortedByDescending { it.createdAtMs }
        _sessions.value = updated
        defaults.setObject(HistoryCodec.encode(updated), forKey = KEY_HISTORY)
    }

    override suspend fun delete(sessionId: String) = writeMutex.withLock {
        backupCorruptHistoryIfNeeded()
        val updated = _sessions.value.filterNot { it.id == sessionId }
        _sessions.value = updated
        defaults.setObject(HistoryCodec.encode(updated), forKey = KEY_HISTORY)
    }

    private fun loadInitialSessions(): List<SavedSession> {
        val raw = defaults.stringForKey(KEY_HISTORY)
        val decoded = HistoryCodec.decodeOrNull(raw)
        if (decoded == null) {
            corruptRawHistory = raw
            return emptyList()
        }
        return decoded
    }

    private fun backupCorruptHistoryIfNeeded() {
        val corrupt = corruptRawHistory ?: return
        defaults.setObject(corrupt, forKey = KEY_HISTORY_CORRUPT_BACKUP)
        corruptRawHistory = null
    }

    private fun storedBoolean(key: String, default: Boolean): Boolean =
        if (defaults.objectForKey(key) == null) default else defaults.boolForKey(key)

    private companion object {
        // Same key names as the Android DataStore preferences.
        const val KEY_HISTORY = "history_v1"
        const val KEY_HISTORY_CORRUPT_BACKUP = "history_v1_corrupt_backup"
        const val KEY_SOUND = "sound_on_next_step"
        const val KEY_VIBRATE = "vibrate_on_next_step"
        const val KEY_SCA_QUALITY_TERMS = "sca_quality_terms"
        const val KEY_THEME_MODE = "theme_mode"
        const val KEY_MY_ID = "my_id"
        const val KEY_MY_NAME = "my_name"
    }
}

actual fun nowEpochMs(): Long =
    ((CFAbsoluteTimeGetCurrent() + CFABSOLUTE_EPOCH_OFFSET_SECONDS) * 1000).toLong()

private var cachedFormatterLocaleId: String? = null
private val cachedDateFormatter: NSDateFormatter by lazy { NSDateFormatter() }

actual fun formatEpochDateTime(epochMs: Long): String {
    val locale = NSLocale.currentLocale
    val localeId = locale.localeIdentifier
    if (cachedFormatterLocaleId != localeId) {
        cachedDateFormatter.locale = locale
        cachedDateFormatter.dateFormat = NSDateFormatter.dateFormatFromTemplate(
            "EEEdMMMyyyyjjmm",
            options = 0u,
            locale = locale,
        ) ?: "EEE d MMM yyyy · HH:mm"
        cachedFormatterLocaleId = localeId
    }
    val date = NSDate(timeIntervalSinceReferenceDate = epochMs / 1000.0 - CFABSOLUTE_EPOCH_OFFSET_SECONDS)
    return cachedDateFormatter.stringFromDate(date)
}

/** Seconds from the Unix epoch (1970) to the CFAbsoluteTime epoch (2001). */
private const val CFABSOLUTE_EPOCH_OFFSET_SECONDS = 978307200.0

actual fun zlibDeflate(data: ByteArray): ByteArray {
    val source = (if (data.isEmpty()) byteArrayOf(0) else data).toUByteArray()
    val inputSize = data.size.toULong()
    memScoped {
        val bound = compressBound(inputSize).toInt().coerceAtLeast(16)
        val out = UByteArray(bound)
        val outLen = ULongArray(1)
        outLen[0] = bound.toULong()
        var rc = -1
        out.usePinned { outPinned ->
            source.usePinned { sourcePinned ->
                outLen.usePinned { outLenPinned ->
                    rc = compress2(
                        outPinned.addressOf(0),
                        outLenPinned.addressOf(0),
                        sourcePinned.addressOf(0),
                        inputSize,
                        Z_BEST_COMPRESSION,
                    )
                }
            }
        }
        check(rc == Z_OK) { "zlib compress2 failed: $rc" }
        val outSize = outLen[0].toInt()
        return ByteArray(outSize) { index -> out[index].toByte() }
    }
}

actual fun zlibInflateCapped(data: ByteArray, maxBytes: Int): ByteArray {
    require(data.isNotEmpty()) { "Empty compressed payload" }
    memScoped {
        val source = data.toUByteArray()
        var capacity = minOf(maxBytes + 1, maxOf(1024, data.size * 4))
        while (true) {
            val out = UByteArray(capacity)
            val outLen = ULongArray(1)
            outLen[0] = capacity.toULong()
            var rc = -1
            out.usePinned { outPinned ->
                source.usePinned { sourcePinned ->
                    outLen.usePinned { outLenPinned ->
                        rc = platform.zlib.uncompress(
                            outPinned.addressOf(0),
                            outLenPinned.addressOf(0),
                            sourcePinned.addressOf(0),
                            source.size.toULong(),
                        )
                    }
                }
            }
            when (rc) {
                Z_OK -> {
                    val outSize = outLen[0].toInt()
                    if (outSize > maxBytes) throw PayloadTooLargeException()
                    return ByteArray(outSize) { index -> out[index].toByte() }
                }
                Z_BUF_ERROR -> {
                    if (capacity > maxBytes) throw PayloadTooLargeException()
                    capacity = minOf(maxBytes + 1, capacity * 2)
                }
                else -> throw IllegalArgumentException("Malformed compressed payload: $rc")
            }
        }
    }
}

private class UnavailableNearbyExchange : NearbyExchange {

    override fun startHosting(
        displayName: String,
        sessionId: String,
        listener: NearbyExchange.Listener,
    ) {
        listener.onFailure(UNAVAILABLE_MESSAGE)
    }

    override fun startDiscovery(
        displayName: String,
        sessionId: String,
        listener: NearbyExchange.Listener,
    ) {
        listener.onFailure(UNAVAILABLE_MESSAGE)
    }

    override fun broadcast(bytes: ByteArray) = Unit

    override fun send(endpointId: String, bytes: ByteArray) = Unit

    override fun stop() = Unit

    private companion object {
        const val UNAVAILABLE_MESSAGE =
            "Wireless sharing isn't available on iOS yet. Use the QR code instead."
    }
}

@Composable
actual fun rememberNearbyExchange(): NearbyExchange = remember { UnavailableNearbyExchange() }

actual fun nearbyRuntimePermissions(): List<String> = emptyList()

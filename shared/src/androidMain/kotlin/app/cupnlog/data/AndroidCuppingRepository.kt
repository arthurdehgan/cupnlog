package app.cupnlog.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

private val Context.cupnlogDataStore by preferencesDataStore(name = "cupnlog_store")

/**
 * Android actual: persists the cupping session history as JSON in a DataStore
 * preference (`cupnlog_store`, key `history_v1`) — the store every released
 * Android build already wrote, so installed histories carry over untouched.
 * Profile preferences (`my_id`, `my_name`) live in the same store.
 */
class AndroidCuppingRepository(context: Context) : CuppingRepository {

    private val store = context.applicationContext.cupnlogDataStore
    private val historyKey = stringPreferencesKey("history_v1")
    private val historyCorruptBackupKey = stringPreferencesKey("history_v1_corrupt_backup")
    private val soundKey = booleanPreferencesKey("sound_on_next_step")
    private val vibrateKey = booleanPreferencesKey("vibrate_on_next_step")
    private val scaQualityTermsKey = booleanPreferencesKey("sca_quality_terms")
    private val themeModeKey = stringPreferencesKey("theme_mode")
    private val myIdKey = stringPreferencesKey("my_id")
    private val myNameKey = stringPreferencesKey("my_name")

    /** All saved sessions, newest first. */
    override val sessions: Flow<List<SavedSession>> = store.data
        .map { prefs -> prefs[historyKey] }
        .distinctUntilChanged()
        .map { raw -> HistoryCodec.decode(raw) }

    /** Whether a chime is played when the timer advances a step (on by default). */
    override val soundOn: Flow<Boolean> =
        store.data.map { prefs -> prefs[soundKey] ?: true }.distinctUntilChanged()

    /** Whether the phone vibrates when the timer advances a step (off by default). */
    override val vibrateOn: Flow<Boolean> =
        store.data.map { prefs -> prefs[vibrateKey] ?: false }.distinctUntilChanged()

    /** Whether detailed SCA quality wording is shown in pickers (off by default). */
    override val scaQualityTerms: Flow<Boolean> =
        store.data.map { prefs -> prefs[scaQualityTermsKey] ?: false }.distinctUntilChanged()

    /** App appearance preference (system by default). */
    override val themeMode: Flow<ThemeMode> =
        store.data.map { prefs -> ThemeMode.fromWireValue(prefs[themeModeKey]) }.distinctUntilChanged()

    /** This device's stable participant id, empty until first generated. */
    override val myId: Flow<String> =
        store.data.map { prefs -> prefs[myIdKey].orEmpty() }.distinctUntilChanged()

    /** This device's participant display name (decided lazily, editable in Settings). */
    override val myName: Flow<String> =
        store.data.map { prefs -> prefs[myNameKey].orEmpty() }.distinctUntilChanged()

    override suspend fun setSoundOn(enabled: Boolean) {
        store.edit { prefs -> prefs[soundKey] = enabled }
    }

    override suspend fun setVibrateOn(enabled: Boolean) {
        store.edit { prefs -> prefs[vibrateKey] = enabled }
    }

    override suspend fun setScaQualityTerms(enabled: Boolean) {
        store.edit { prefs -> prefs[scaQualityTermsKey] = enabled }
    }

    override suspend fun setThemeMode(mode: ThemeMode) {
        store.edit { prefs -> prefs[themeModeKey] = mode.wireValue }
    }

    /** Stable participant id, generated (random UUID) on first use. */
    override suspend fun getOrCreateMyId(): String {
        var result = ""
        store.edit { prefs ->
            val existing = prefs[myIdKey]
            if (existing.isNullOrBlank()) {
                result = randomUuidString()
                prefs[myIdKey] = result
            } else {
                result = existing
            }
        }
        return result
    }

    override suspend fun setMyName(name: String) {
        store.edit { prefs -> prefs[myNameKey] = name.trim().take(CuppingRepository.MY_NAME_MAX_LENGTH) }
    }

    override suspend fun save(session: SavedSession) {
        store.edit { prefs ->
            val raw = prefs[historyKey]
            val current = HistoryCodec.decodeOrNull(raw) ?: run {
                if (!raw.isNullOrBlank()) prefs[historyCorruptBackupKey] = raw
                emptyList()
            }
            val updated = (listOf(session) + current.filterNot { it.id == session.id })
                .sortedByDescending { it.createdAtMs }
            prefs[historyKey] = HistoryCodec.encode(updated)
        }
    }

    override suspend fun delete(sessionId: String) {
        store.edit { prefs ->
            val raw = prefs[historyKey]
            val current = HistoryCodec.decodeOrNull(raw) ?: run {
                if (!raw.isNullOrBlank()) prefs[historyCorruptBackupKey] = raw
                emptyList()
            }
            prefs[historyKey] = HistoryCodec.encode(current.filterNot { it.id == sessionId })
        }
    }

}

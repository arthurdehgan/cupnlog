package app.cupnlog.data

import kotlinx.coroutines.flow.Flow

/**
 * Persists the cupping session history plus profile/settings preferences.
 * The Android actual keeps the JSON-in-DataStore store (`cupnlog_store`,
 * `history_v1`); the iOS actual mirrors the same keys in NSUserDefaults.
 * Sessions survive app restarts without any database dependency.
 */
interface CuppingRepository {

    /** All saved sessions, newest first. */
    val sessions: Flow<List<SavedSession>>

    /** Whether a chime is played when the timer advances a step (on by default). */
    val soundOn: Flow<Boolean>

    /** Whether the phone vibrates when the timer advances a step (off by default). */
    val vibrateOn: Flow<Boolean>

    /** Whether detailed SCA quality wording is shown in pickers (off by default). */
    val scaQualityTerms: Flow<Boolean>

    /** App appearance preference (system by default). */
    val themeMode: Flow<ThemeMode>

    /** This device's stable participant id, empty until first generated. */
    val myId: Flow<String>

    /** This device's participant display name (decided lazily, editable in Settings). */
    val myName: Flow<String>

    suspend fun setSoundOn(enabled: Boolean)

    suspend fun setVibrateOn(enabled: Boolean)

    suspend fun setScaQualityTerms(enabled: Boolean)

    suspend fun setThemeMode(mode: ThemeMode)

    /** Stable participant id, generated (random UUID) on first use. */
    suspend fun getOrCreateMyId(): String

    suspend fun setMyName(name: String)

    suspend fun save(session: SavedSession)

    suspend fun delete(sessionId: String)

    companion object {
        /** Cap for the participant display name, mirrored by the Settings field. */
        const val MY_NAME_MAX_LENGTH = 40
    }
}

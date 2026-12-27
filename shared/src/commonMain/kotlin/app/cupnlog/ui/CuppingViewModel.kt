package app.cupnlog.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.cupnlog.IncomingLink
import app.cupnlog.data.CoffeeEntry
import app.cupnlog.data.CoffeeIdentityKey
import app.cupnlog.data.CoffeeLibrary
import app.cupnlog.data.CoffeeLibraryEntry
import app.cupnlog.data.CoffeeSuggestion
import app.cupnlog.data.CupColors
import app.cupnlog.data.CupRating
import app.cupnlog.data.CuppingDraft
import app.cupnlog.data.CuppingPlan
import app.cupnlog.data.CuppingRepository
import app.cupnlog.data.CuppingTimeline
import app.cupnlog.data.RatingField
import app.cupnlog.data.RatingMerge
import app.cupnlog.data.SavedSession
import app.cupnlog.data.SessionOrigin
import app.cupnlog.data.SessionStatus
import app.cupnlog.data.ShareCodec
import app.cupnlog.data.ThemeMode
import app.cupnlog.data.canDuplicateSetup
import app.cupnlog.data.isRated
import app.cupnlog.data.reveal
import app.cupnlog.data.matchAndReveal
import app.cupnlog.data.toCompleted
import app.cupnlog.data.toDuplicateDraft
import app.cupnlog.data.withDescriptors
import app.cupnlog.data.withScore
import app.cupnlog.data.withToggledDescriptor
import app.cupnlog.data.monotonicNowMs
import app.cupnlog.data.nowEpochMs
import app.cupnlog.data.randomUuidString
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** The app's destinations. Kept simple: one sealed interface plus a screen switch. */
sealed interface Screen {
    data object Home : Screen
    data class Setup(val returnTo: Screen = Screen.Home) : Screen
    data object LiveSession : Screen
    data object Ratings : Screen
    data class EditSavedRatings(
        val sessionId: String,
        val returnTo: Screen = Screen.SessionDetail(sessionId),
    ) : Screen

    /** `returnTo` keeps `handleBack()` sensible: the gear on the live screens
     *  returns to the session, the one on Home returns to Home. */
    data class Settings(val returnTo: Screen = Screen.LiveSession) : Screen

    data object History : Screen
    data class SessionDetail(
        val sessionId: String,
        val returnTo: Screen = Screen.History,
    ) : Screen

    /** Derived directory of previously cupped coffees. */
    data class CoffeeLibrary(val returnTo: Screen = Screen.Home) : Screen

    /** Aggregated scores, descriptors, and past sessions for one coffee. */
    data class CoffeeDetail(
        val key: CoffeeIdentityKey,
        val returnTo: Screen = Screen.CoffeeLibrary(),
    ) : Screen

    /**
     * Blind identification for a saved row: assign each cup position the label
     * that was under it. `returnTo` keeps `handleBack()` sensible: the flow is
     * opened from the Finished live screen or from the session detail.
     */
    data class IdentifyCups(val sessionId: String, val returnTo: Screen) : Screen

    /**
     * Phase 3 share: renders the saved setup's QR (https App Link), with
     * share-as-text / copy-link / bare-code fallbacks. `returnTo` keeps
     * `handleBack()` sensible: the screen is opened from Home's saved-setup
     * chips or the pre-pour Preparation screen.
     */
    data class ShareSetup(val sessionId: String, val returnTo: Screen) : Screen

    /**
     * Phase 4 host: collect each taster's ratings over the wireless exchange
     * (Nearby), with the QR scanner / paste as the always-available fallback.
     * `returnTo` keeps `handleBack()` sensible: opened from a done session's
     * detail screen.
     */
    data class CollectRatings(val sessionId: String, val returnTo: Screen) : Screen

    /**
     * Phase 4 guest: send this device's own ratings to the host over the
     * wireless exchange, then receive the merged results. `returnTo` keeps
     * `handleBack()` sensible: opened from a joined done session's detail.
     */
    data class SendRatings(val sessionId: String, val returnTo: Screen) : Screen

    /**
     * Phase 4 QR fallback surface: the big QR plus share-as-text / copy-link /
     * bare-code options for an already-encoded payload (a taster's ratings, or
     * the host's merged results). The collect/send screens stay uncluttered and
     * open this on demand; `returnTo` keeps `handleBack()` sensible.
     */
    data class QrShare(
        val encode: ShareCodec.ShareEncode,
        val title: String,
        val subtitle: String? = null,
        val returnTo: Screen,
    ) : Screen

    /**
     * Phase 3 join: in-app QR scanner with the paste-code fallback below it.
     * Decoded payloads go through [CuppingViewModel.handleIncoming] and the
     * confirm preview: the scanner itself never saves anything. `returnTo`
     * (null → Home) keeps `handleBack()` sensible when the scanner is opened
     * as the phase-4 QR fallback from the collect screen.
     */
    data class Scanner(val returnTo: Screen? = null) : Screen

    /**
     * Phase 3 confirm preview: shows exactly what an incoming link / scan /
     * paste carries and asks before saving anything. The decoded payload (or
     * decode error) lives in the view model's `incoming` state, not here, so
     * deep-link errors reuse the same screen. `returnTo` (null → Home) keeps
     * `handleBack()` sensible.
     */
    data class ImportPreview(val returnTo: Screen?) : Screen
}

/**
 * The rating screen's entry modes. The choice is session-scoped view-model
 * state: leaving the Ratings screen and coming back keeps it, while every
 * fresh or reset session defaults back to BY_CATEGORY. Both modes write the same
 * per-cup ratings; the mode is only the order of entry, never persisted.
 */
enum class RatingMode(val label: String) {
    BY_CUP("By cup"),
    BY_CATEGORY("By category"),
}

private val DEFAULT_RATING_MODE = RatingMode.BY_CUP

/** A session that has been set up but may not have started timing yet. */
data class LiveSession(
    val plan: CuppingPlan,
    /** Whether this live run belongs to the host (OWN, timed) or a guest (JOINED, guided rounds). */
    val origin: SessionOrigin = SessionOrigin.OWN,
    /** Current 0-based index into [CuppingTimeline.guestStages] for guest runs. */
    val guestRoundIndex: Int = 0,
    /** Optional blind-cup shuffle checklist state for the pre-timer preparation. */
    val blindCupsShuffled: Boolean = false,
    /** True during the untimed pre-pour Dry aroma step (after Preparation, before 0:00). */
    val dryAromaStage: Boolean = false,
    /** Epoch (elapsedRealtime) when the timer was started; null until the first pour. */
    val startedAtMs: Long? = null,
    /** Offset in ms added by skipped steps. */
    val extraOffsetMs: Long = 0,
    /** True once the "Done" step was reached and the session saved. */
    val finished: Boolean = false,
    /**
     * Id of the planned session row this run came from; on Done, that row is
     * converted in place (same id/createdAt, status → done). Null for runs
     * started without a saved setup behind them.
     */
    val plannedSessionId: String? = null,
    /**
     * Id of the history row the Done save wrote (the converted planned row or
     * the fresh one). Set only once the save has landed; lets the Finished
     * screen and the Ratings-exit persist point at the exact saved row.
     */
    val savedSessionId: String? = null,
    /**
     * True for the quick-started empty session ("Start Cupping" from Home).
     * The pre-start screen shows its saved-setup picker only then: a run
     * started through the setup flow already IS a setup, and a planned run
     * already has its row. Sticky across setup picks so the picker stays
     * reachable to swap or cancel a pick.
     */
    val fromQuickStart: Boolean = false,
    /** Where Back from the unstarted Preparation screen returns. */
    val preStartReturnTo: Screen = Screen.Home,
) {
    val isGuest: Boolean get() = origin == SessionOrigin.JOINED
    val isSessionActive: Boolean get() = startedAtMs != null || dryAromaStage
}

class CuppingViewModel(
    private val repository: CuppingRepository,
    pendingIncomingLink: StateFlow<IncomingLink?>,
) : ViewModel() {

    private val _screen = MutableStateFlow<Screen>(Screen.Home)
    val screen: StateFlow<Screen> = _screen.asStateFlow()

    private val _draft = MutableStateFlow(CuppingDraft())
    val draft: StateFlow<CuppingDraft> = _draft.asStateFlow()

    private val _live = MutableStateFlow<LiveSession?>(null)
    val live: StateFlow<LiveSession?> = _live.asStateFlow()

    private val _elapsedMs = MutableStateFlow(0L)
    val elapsedMs: StateFlow<Long> = _elapsedMs.asStateFlow()

    private val _showLeaveDialog = MutableStateFlow(false)
    val showLeaveDialog: StateFlow<Boolean> = _showLeaveDialog.asStateFlow()

    /**
     * Ratings captured during the live run, keyed by cup position. They live
     * in the VM only (no keystroke writes): Done persists them, and leaving
     * the Ratings screen after Done re-persists them into the saved row.
     */
    private val _myRatings = MutableStateFlow<Map<Int, CupRating>>(emptyMap())
    val myRatings: StateFlow<Map<Int, CupRating>> = _myRatings.asStateFlow()

    /** Ratings edited from a completed saved session's detail screen. */
    private val _editingSavedRatings = MutableStateFlow<Map<Int, CupRating>>(emptyMap())
    val editingSavedRatings: StateFlow<Map<Int, CupRating>> = _editingSavedRatings.asStateFlow()

    /**
     * Which entry mode the Ratings screen was last left in ("Rate by category"
     * vs "Rate by cup"). Lives in the VM so the choice survives leaving
     * and re-entering the screen during a session; [resetLiveSession],
     * [startLiveSession], [startPlannedRun] and [quickStartCupping] put it
     * back to [DEFAULT_RATING_MODE] for a fresh run.
     */
    private val _ratingMode = MutableStateFlow(DEFAULT_RATING_MODE)
    val ratingMode: StateFlow<RatingMode> = _ratingMode.asStateFlow()

    /**
     * In-progress blind identification for the saved row behind the current
     * IdentifyCups screen: cup position (0-based) → index into that row's
     * coffees. Lives in the VM only; [confirmMatch] persists it, while leaving
     * the screen or resetting the session discards it.
     */
    private val _pendingMatch = MutableStateFlow<Map<Int, Int>>(emptyMap())
    val pendingMatch: StateFlow<Map<Int, Int>> = _pendingMatch.asStateFlow()

    /**
     * Id of the planned row being edited: a Home-chip edit loads its draft and
     * remembers this, so a later "Save setup" updates the SAME row instead of
     * creating a duplicate. Cleared when a fresh setup is opened from Home.
     */
    private var editingPlannedSessionId: String? = null

    /**
     * Snapshot of the live session + draft before the first saved-setup pick
     * on the pre-start "Cupping" screen; restored by [clearSelectedSetupForLive]
     * when the pick is cancelled by tapping the selected chip again. Null until
     * the first pick; cleared again on cancel and when the session is reset.
     */
    private var liveBeforeSelection: Pair<LiveSession, CuppingDraft>? = null

    /**
     * Phase 4 collect/send screen state. Kept in the view model (not the
     * composable) so a detour to the QR fallback screen doesn't drop received
     * ratings, results, or the merged-results QR on the floor. Reset whenever
     * the corresponding screen is opened for a session.
     */
    internal val hostExchangeState = HostExchangeState()
    internal val guestExchangeState = GuestExchangeState()

    private val _stepChimes = MutableSharedFlow<Unit>(
        replay = 0,
        extraBufferCapacity = 8,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )

    /** Emits every time the timer itself advances into a new step; skipped steps stay silent. */
    val stepChimes: SharedFlow<Unit> = _stepChimes.asSharedFlow()

    /** Start second of the last step whose entry was accounted for (chimed or skipped). */
    private var announcedStepStartSec = 0L

    val history: StateFlow<List<SavedSession>> =
        repository.sessions.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = emptyList(),
        )

    /** Timer-advance chime setting (stored, on by default). */
    val soundOn: StateFlow<Boolean> = repository.soundOn.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = true,
    )

    /** Timer-advance vibration setting (stored, off by default). */
    val vibrateOn: StateFlow<Boolean> = repository.vibrateOn.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = false,
    )

    /** Detailed SCA quality wording setting (stored, off by default). */
    val scaQualityTerms: StateFlow<Boolean> = repository.scaQualityTerms.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = false,
    )

    /** App appearance theme mode (stored, system by default). */
    val themeMode: StateFlow<ThemeMode> = repository.themeMode.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = ThemeMode.SYSTEM,
    )

    /** This device's stable participant id (empty until first generated). */
    val myId: StateFlow<String> = repository.myId.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = "",
    )

    /** Derived Cupped Coffees Directory from completed visible sessions. */
    val coffeeLibrary: StateFlow<List<CoffeeLibraryEntry>> = combine(history, myId) { sessions, id ->
        CoffeeLibrary.buildDirectory(sessions, id)
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = emptyList(),
    )

    /** Deduplicated coffee suggestions for Setup autocomplete and picker. */
    val coffeeSuggestions: StateFlow<List<CoffeeSuggestion>> = combine(history, myId) { sessions, id ->
        CoffeeLibrary.buildPickerSuggestions(sessions, id)
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = emptyList(),
    )

    /** Distinct known roasters from visible sessions, newest first. */
    val knownRoasters: StateFlow<List<String>> = history
        .map { CoffeeLibrary.knownRoasters(it) }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = emptyList(),
        )

    /**
     * This device's participant display name (stamped into shared payloads).
     * Held in a plain StateFlow instead of piping DataStore straight into the
     * Settings text field: a disk round-trip per keystroke lagged behind fast
     * typing, so keystrokes composed against a stale value and in-flight
     * writes landed out of order ("Arthur" came out as "ruA"). Hydrated once
     * from the store at init; afterwards this flow is authoritative and every
     * edit persists in the background.
     */
    private val _myName = MutableStateFlow("")
    private var myNameHydrated = false
    private var myNamePersistJob: Job? = null

    /** Serializes completion and post-Done rating writes so quick navigation cannot race or wipe scores. */
    private val sessionWriteMutex = Mutex()
    private var liveRunId = 0L
    private var lastCompletedRun: Pair<Long, String>? = null
    private var postDonePersistJob: Job? = null
    private var startPlannedRunJob: Job? = null
    private var selectPlannedSetupJob: Job? = null

    /** The display name the Settings field edits (synchronous, see [_myName]). */
    val myName: StateFlow<String> = _myName

    fun setSoundOn(enabled: Boolean) {
        viewModelScope.launch { repository.setSoundOn(enabled) }
    }

    fun setVibrateOn(enabled: Boolean) {
        viewModelScope.launch { repository.setVibrateOn(enabled) }
    }

    fun setScaQualityTerms(enabled: Boolean) {
        viewModelScope.launch { repository.setScaQualityTerms(enabled) }
    }

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch { repository.setThemeMode(mode) }
    }

    /**
     * Sets the participant display name. The field-visible value applies
     * synchronously, capped like the stored copy, without live trimming so
     * trailing spaces are preserved mid-typing. Persistence cancels superseded
     * writes so rapid edits do not land out of order.
     */
    fun setMyName(name: String) {
        myNameHydrated = true
        val capped = name.take(CuppingRepository.MY_NAME_MAX_LENGTH)
        _myName.value = capped
        myNamePersistJob?.cancel()
        myNamePersistJob = viewModelScope.launch {
            delay(150)
            repository.setMyName(capped)
        }
    }

    /** Generates this device's stable rater id on first use (idempotent). */
    fun ensureMyId() {
        viewModelScope.launch { repository.getOrCreateMyId() }
    }

    /** Suspends until this device's stable rater id is available. */
    suspend fun awaitMyId(): String = repository.getOrCreateMyId()

    init {
        // Load the persisted profile name once; afterwards the local flow is
        // authoritative (see _myName) so typing never waits on disk.
        viewModelScope.launch {
            val stored = repository.myName.first()
            if (!myNameHydrated) {
                _myName.value = stored
                myNameHydrated = true
            }
        }
        // Only tick the 200 ms elapsed clock while a timed host session is actively running.
        viewModelScope.launch {
            _live
                .map { session ->
                    session != null && !session.isGuest && session.startedAtMs != null && !session.finished
                }
                .distinctUntilChanged()
                .collectLatest { ticking ->
                    if (!ticking) {
                        val session = _live.value
                        if (session == null || session.startedAtMs == null) {
                            if (_elapsedMs.value != 0L) _elapsedMs.value = 0L
                        }
                        return@collectLatest
                    }
                    while (isActive) {
                        refreshElapsed()
                        delay(200)
                    }
                }
        }
        // Deep links land here from MainActivity (onCreate / onNewIntent), via
        // the application's pending-link holder. Everything routes through
        // [handleIncoming]: queueing during a live session, confirm preview
        // otherwise. Dedup by seq: every entry is handled at most once per
        // view model, even though all stacked instances share the same holder.
        // Plain Main (not the implicit Main.immediate): the link must be
        // handled AFTER the constructor finishes: an immediate dispatch would
        // run this collector inline while the later-declared state still
        // doesn't exist.
        viewModelScope.launch(Dispatchers.Main) {
            pendingIncomingLink.collect { link ->
                if (link != null && link.seq > handledLinkSeq) {
                    handledLinkSeq = link.seq
                    handleIncoming(link.text)
                }
            }
        }
    }

    // ------------------------------------------------------------------
    // Draft editing (setup + labels)
    // ------------------------------------------------------------------

    fun setCupSize(sizeMl: Int) {
        _draft.update {
            it.copy(cupSizeMl = sizeMl.coerceIn(CuppingDraft.MIN_CUP_SIZE, CuppingDraft.MAX_CUP_SIZE))
        }
    }

    fun setCups(count: Int) {
        _draft.update { it.copy(cupCount = count.coerceIn(CuppingDraft.MIN_CUPS, CuppingDraft.MAX_CUPS)) }
    }

    /** Appends one coffee using the first unused glaze and returns its index. */
    fun addDraftCoffee(): Int {
        var addedIndex = (_draft.value.cupCount - 1).coerceAtLeast(0)
        _draft.update { draft ->
            if (draft.cupCount >= CuppingDraft.MAX_CUPS) {
                addedIndex = draft.cupCount - 1
                return@update draft
            }
            val nextIdx = draft.cupCount
            addedIndex = nextIdx
            val active = draft.coffees.take(nextIdx)
            val usedColors = active.mapTo(HashSet()) { it.colorArgb }
            val chosenColor = CupColors.palette.firstOrNull { it !in usedColors }
                ?: CupColors.palette[nextIdx % CupColors.palette.size]
            val usedLabels = active.mapTo(HashSet()) { it.displayLabel.lowercase() }
            val nextLabel = generateSequence(nextIdx + 1) { it + 1 }
                .map { it.toString() }
                .first { it.lowercase() !in usedLabels }
            val newEntry = CoffeeEntry(
                name = "",
                label = nextLabel,
                colorArgb = chosenColor,
            )
            val updatedCoffees = List(CuppingDraft.MAX_CUPS) { i ->
                when {
                    i < nextIdx -> draft.coffees[i]
                    i == nextIdx -> newEntry
                    else -> draft.coffees.getOrElse(i) {
                        CoffeeEntry(
                            label = (i + 1).toString(),
                            colorArgb = CupColors.palette[i % CupColors.palette.size],
                        )
                    }
                }
            }
            draft.copy(cupCount = nextIdx + 1, coffees = updatedCoffees)
        }
        return addedIndex
    }

    /** Removes the coffee at [index] and keeps coffees padded to MAX_CUPS. */
    fun removeDraftCoffee(index: Int) {
        _draft.update { draft ->
            if (draft.cupCount <= CuppingDraft.MIN_CUPS || index !in 0 until draft.cupCount) {
                return@update draft
            }
            val remainingActive = draft.coffees
                .take(draft.cupCount)
                .filterIndexed { i, _ -> i != index }
            val usedColors = remainingActive.mapTo(HashSet()) { it.colorArgb }
            val unusedColors = CupColors.palette.filter { it !in usedColors }
            var colorCursor = 0
            val rebuilt = buildList {
                addAll(remainingActive)
                while (size < CuppingDraft.MAX_CUPS) {
                    val slotColor = unusedColors.getOrElse(colorCursor++) {
                        CupColors.palette[size % CupColors.palette.size]
                    }
                    add(CoffeeEntry(name = "", label = (size + 1).toString(), colorArgb = slotColor))
                }
            }
            draft.copy(cupCount = draft.cupCount - 1, coffees = rebuilt)
        }
    }

    fun setCoffeeName(index: Int, name: String) {
        _draft.update { draft ->
            draft.coffees.getOrNull(index) ?: return@update draft
            draft.copy(
                coffees = draft.coffees.mapIndexed { i, entry ->
                    if (i == index) entry.copy(name = name.take(CoffeeEntry.MAX_NAME_LENGTH)) else entry
                }
            )
        }
    }

    fun setCoffeeRoaster(index: Int, roaster: String) {
        _draft.update { draft ->
            draft.coffees.getOrNull(index) ?: return@update draft
            draft.copy(
                coffees = draft.coffees.mapIndexed { i, entry ->
                    if (i == index) entry.copy(roaster = roaster.take(CoffeeEntry.MAX_ROASTER_LENGTH)) else entry
                }
            )
        }
    }

    /** Populates both name and roaster on one draft slot while keeping its label and color. */
    fun applyLibraryCoffeeToDraft(index: Int, name: String, roaster: String) {
        _draft.update { draft ->
            draft.coffees.getOrNull(index) ?: return@update draft
            draft.copy(
                coffees = draft.coffees.mapIndexed { i, entry ->
                    if (i == index) {
                        entry.copy(
                            name = name.trim().take(CoffeeEntry.MAX_NAME_LENGTH),
                            roaster = roaster.trim().take(CoffeeEntry.MAX_ROASTER_LENGTH),
                        )
                    } else {
                        entry
                    }
                },
            )
        }
    }

    /** Appends a coffee from the library to the draft, reusing its glaze color if unused. */
    fun addLibraryCoffeeToDraft(
        name: String,
        roaster: String,
        preferredColorArgb: Long? = null,
    ): Int {
        var addedIndex = (_draft.value.cupCount - 1).coerceAtLeast(0)
        _draft.update { draft ->
            if (draft.cupCount >= CuppingDraft.MAX_CUPS) {
                addedIndex = draft.cupCount - 1
                return@update draft
            }
            val nextIdx = draft.cupCount
            addedIndex = nextIdx
            val active = draft.coffees.take(nextIdx)
            val usedColors = active.mapTo(HashSet()) { it.colorArgb }
            val chosenColor = preferredColorArgb?.takeIf { it !in usedColors }
                ?: CupColors.palette.firstOrNull { it !in usedColors }
                ?: CupColors.palette[nextIdx % CupColors.palette.size]
            val usedLabels = active.mapTo(HashSet()) { it.displayLabel.lowercase() }
            val nextLabel = generateSequence(nextIdx + 1) { it + 1 }
                .map { it.toString() }
                .first { it.lowercase() !in usedLabels }
            val newEntry = CoffeeEntry(
                name = name.trim().take(CoffeeEntry.MAX_NAME_LENGTH),
                roaster = roaster.trim().take(CoffeeEntry.MAX_ROASTER_LENGTH),
                label = nextLabel,
                colorArgb = chosenColor,
            )
            val updatedCoffees = List(CuppingDraft.MAX_CUPS) { i ->
                when {
                    i < nextIdx -> draft.coffees[i]
                    i == nextIdx -> newEntry
                    else -> draft.coffees.getOrElse(i) {
                        CoffeeEntry(
                            label = (i + 1).toString(),
                            colorArgb = CupColors.palette[i % CupColors.palette.size],
                        )
                    }
                }
            }
            draft.copy(cupCount = nextIdx + 1, coffees = updatedCoffees)
        }
        return addedIndex
    }

    fun setCoffeeLabel(index: Int, label: String) {
        _draft.update { draft ->
            draft.coffees.getOrNull(index) ?: return@update draft
            draft.copy(
                coffees = draft.coffees.mapIndexed { i, entry ->
                    if (i == index) entry.copy(label = label.take(CoffeeEntry.MAX_LABEL_LENGTH)) else entry
                }
            )
        }
    }

    fun setCoffeeColor(index: Int, colorArgb: Long) {
        _draft.update { draft ->
            draft.coffees.getOrNull(index) ?: return@update draft
            draft.copy(
                coffees = draft.coffees.mapIndexed { i, entry ->
                    if (i == index) entry.copy(colorArgb = colorArgb) else entry
                }
            )
        }
    }

    /** Optional display name of the cupping session (shown for saved setups). */
    fun setSessionName(name: String) {
        _draft.update { it.copy(sessionName = name.take(40)) }
    }

    /** Blind tasting toggle on the setup screen; the flag rides the draft into
     *  the plan (and from there into the saved session at save/conversion). */
    fun setBlind(enabled: Boolean) {
        _draft.update { it.copy(blind = enabled) }
    }

    // ------------------------------------------------------------------
    // In-session ratings (phase 2)
    // ------------------------------------------------------------------

    /** Number of cups in the live plan, or 0 when no session is live. */
    private fun liveCupCount(): Int = _live.value?.plan?.cupCount ?: 0

    /** Sets (or clears when null) one score field (1-10) for one cup; persists post-Done edits. */
    fun setCupRatingScore(cup: Int, field: RatingField, value: Int?) {
        if (cup !in 0 until liveCupCount()) return
        val bounded = value?.coerceIn(1, 10)
        _myRatings.update { current ->
            val updated = (current[cup] ?: CupRating(cup = cup, raterId = "")).withScore(field, bounded)
            if (updated.isRated) current + (cup to updated) else current - cup
        }
        schedulePostDoneRatingsPersist()
    }

    /** Marks the optional blind-cup shuffle task in pre-cupping preparation. */
    fun setBlindCupsShuffled(shuffled: Boolean) {
        _live.update { session ->
            session?.takeIf { !it.isSessionActive && it.plan.blind }
                ?.copy(blindCupsShuffled = shuffled) ?: session
        }
    }

    /** Remembers the Ratings screen's entry mode for this session. */
    fun setRatingMode(mode: RatingMode) {
        _ratingMode.value = mode
    }

    /** Toggles one quality descriptor for [cup] and [field]; persists post-Done edits. */
    fun toggleCupDescriptor(cup: Int, field: RatingField, id: String) {
        if (cup !in 0 until liveCupCount()) return
        _myRatings.update { current ->
            val updated = (current[cup] ?: CupRating(cup = cup, raterId = ""))
                .withToggledDescriptor(field, id)
            if (updated.isRated) current + (cup to updated) else current - cup
        }
        schedulePostDoneRatingsPersist()
    }

    /** Replaces the quality descriptors for [cup] and [field]; persists post-Done edits. */
    fun setCupDescriptors(cup: Int, field: RatingField, ids: List<String>) {
        if (cup !in 0 until liveCupCount()) return
        _myRatings.update { current ->
            val updated = (current[cup] ?: CupRating(cup = cup, raterId = ""))
                .withDescriptors(field, ids)
            if (updated.isRated) current + (cup to updated) else current - cup
        }
        schedulePostDoneRatingsPersist()
    }

    /** Drops a cup's rating entirely (back to "not rated"). */
    fun clearCupRating(cup: Int) {
        _myRatings.update { it - cup }
        schedulePostDoneRatingsPersist()
    }

    private fun schedulePostDoneRatingsPersist() {
        val session = _live.value ?: return
        if (!session.finished) return
        postDonePersistJob?.cancel()
        postDonePersistJob = viewModelScope.launch {
            delay(250)
            persistMyRatingsIfFinished()
        }
    }

    /** Opens the scorecard editor for this device's ratings on a completed saved session. */
    fun openEditSavedRatings(
        sessionId: String,
        returnTo: Screen = (_screen.value as? Screen.SessionDetail)
            ?.takeIf { it.sessionId == sessionId }
            ?: Screen.SessionDetail(sessionId),
    ) {
        viewModelScope.launch {
            val session = repository.sessions.first()
                .firstOrNull { it.id == sessionId && it.status == SessionStatus.DONE && it.plan.cupCount > 0 }
                ?: return@launch
            val id = repository.getOrCreateMyId()
            _editingSavedRatings.value = session.ratings
                .filter { it.raterId == id }
                .associateBy { it.cup }
            _ratingMode.value = DEFAULT_RATING_MODE
            _screen.value = Screen.EditSavedRatings(sessionId = sessionId, returnTo = returnTo)
        }
    }

    fun setSavedRatingScore(cupCount: Int, cup: Int, field: RatingField, value: Int?) {
        if (cup !in 0 until cupCount) return
        val bounded = value?.coerceIn(1, 10)
        _editingSavedRatings.update { current ->
            val updated = (current[cup] ?: CupRating(cup = cup, raterId = "")).withScore(field, bounded)
            if (updated.isRated) current + (cup to updated) else current - cup
        }
    }

    fun toggleSavedRatingDescriptor(cupCount: Int, cup: Int, field: RatingField, id: String) {
        if (cup !in 0 until cupCount) return
        _editingSavedRatings.update { current ->
            val updated = (current[cup] ?: CupRating(cup = cup, raterId = ""))
                .withToggledDescriptor(field, id)
            if (updated.isRated) current + (cup to updated) else current - cup
        }
    }

    fun setSavedRatingDescriptors(cupCount: Int, cup: Int, field: RatingField, ids: List<String>) {
        if (cup !in 0 until cupCount) return
        _editingSavedRatings.update { current ->
            val updated = (current[cup] ?: CupRating(cup = cup, raterId = ""))
                .withDescriptors(field, ids)
            if (updated.isRated) current + (cup to updated) else current - cup
        }
    }

    fun clearSavedRating(cup: Int) {
        _editingSavedRatings.update { it - cup }
    }

    /** Persists edited saved-session ratings for this device, keeping all other raters intact. */
    fun saveEditedRatings(sessionId: String) {
        val snapshot = _editingSavedRatings.value
        val nameSnapshot = currentAuthoritativeName()
        val returnTo = (_screen.value as? Screen.EditSavedRatings)
            ?.takeIf { it.sessionId == sessionId }
            ?.returnTo
            ?: Screen.SessionDetail(sessionId)
        _editingSavedRatings.value = emptyMap()
        _screen.value = returnTo
        viewModelScope.launch {
            sessionWriteMutex.withLock {
                val saved = repository.sessions.first().firstOrNull { it.id == sessionId }
                    ?: return@withLock
                val id = repository.getOrCreateMyId()
                val name = nameSnapshot ?: repository.myName.first()
                val mine = snapshot
                    .filterKeys { it in 0 until saved.plan.cupCount }
                    .entries.sortedBy { it.key }
                    .map { (cup, rating) -> rating.copy(cup = cup, raterId = id, rater = name) }
                    .filter { it.isRated }
                val merged = saved.ratings
                    .filterNot { it.raterId == id }
                    .plus(mine)
                    .sortedBy { it.cup }
                repository.save(saved.copy(ratings = merged))
            }
        }
    }

    // ------------------------------------------------------------------
    // Blind identification (match cups to labels)
    // ------------------------------------------------------------------

    /**
     * Opens the identification screen for a saved row. A row that is already
     * revealed (re-matching) starts from its current assignment, so fixing one
     * mistaken cup is a single change; a fresh match starts empty: the cups
     * were mixed, so no position is known yet.
     */
    fun openIdentifyCups(sessionId: String, returnTo: Screen) {
        viewModelScope.launch {
            val session = repository.sessions.first().firstOrNull { it.id == sessionId }
                ?: return@launch
            _screen.value = Screen.IdentifyCups(sessionId = sessionId, returnTo = returnTo)
            if (session.revealedAtMs != null) {
                _pendingMatch.value = session.plan.coffees.indices.associateWith { it }
            } else {
                _pendingMatch.value = emptyMap()
            }
        }
    }

    /** Assigns a coffee (by index) to a cup position, moving it off any other position. */
    fun assignCupToCoffee(cup: Int, coffeeIndex: Int) {
        if (cup < 0 || coffeeIndex < 0) return
        _pendingMatch.update { current ->
            current.filterValues { it != coffeeIndex } + (cup to coffeeIndex)
        }
    }

    /** Clears one cup position's assignment. */
    fun clearCupAssignment(cup: Int) {
        _pendingMatch.update { it - cup }
    }

    /**
     * Confirms the identification: applies the permutation and stamps the
     * reveal (first match), or re-permutes an already-revealed row (re-match,
     * `revealedAtMs` untouched). No-op unless every cup position carries a
     * distinct in-range coffee; [matchAndReveal] validates the bijection too.
     */
    fun confirmMatch(sessionId: String) {
        val match = _pendingMatch.value
        viewModelScope.launch {
            val session = repository.sessions.first().firstOrNull { it.id == sessionId }
                ?: return@launch
            val n = session.plan.cupCount
            if ((0 until n).any { match[it] == null } ||
                match.values.any { it !in session.plan.coffees.indices } ||
                match.values.distinct().size != n
            ) {
                return@launch
            }
            val cupToCoffee = (0 until n).map { match.getValue(it) }
            repository.save(session.matchAndReveal(cupToCoffee, nowEpochMs()))
            _pendingMatch.value = emptyMap()
            // Back to wherever the identification was opened from (the Finished
            // live screen or the session detail); a stale screen falls back to
            // History.
            _screen.value =
                (screen.value as? Screen.IdentifyCups)?.takeIf { it.sessionId == sessionId }?.returnTo
                    ?: Screen.History
        }
    }

    // ------------------------------------------------------------------
    // Navigation
    // ------------------------------------------------------------------

    /** "Set up cupping" on the home screen: a fresh setup, no planned row behind it.
     *  The draft is reset to the defaults: a stale draft from a saved-setup
     *  edit/run must not leak its coffees into the new setup. */
    fun openSetup() {
        editingPlannedSessionId = null
        _draft.value = CuppingDraft()
        _screen.value = Screen.Setup()
    }

    fun openHistory() {
        _screen.value = Screen.History
    }

    fun openCoffeeLibrary(returnTo: Screen = Screen.Home) {
        _screen.value = Screen.CoffeeLibrary(returnTo)
    }

    fun openCoffeeDetail(key: CoffeeIdentityKey, returnTo: Screen = _screen.value) {
        _screen.value = Screen.CoffeeDetail(key = key, returnTo = returnTo)
    }

    /** Starts a fresh cupping draft pre-filled with one library coffee. */
    fun startCuppingWithCoffee(entry: CoffeeLibraryEntry, returnTo: Screen) {
        editingPlannedSessionId = null
        val firstColor = entry.lastColorArgb
        val otherColors = CupColors.palette.filter { it != firstColor }
        val coffees = List(CuppingDraft.MAX_CUPS) { index ->
            if (index == 0) {
                CoffeeEntry(
                    name = entry.name.take(CoffeeEntry.MAX_NAME_LENGTH),
                    roaster = entry.roaster.take(CoffeeEntry.MAX_ROASTER_LENGTH),
                    label = "1",
                    colorArgb = firstColor,
                )
            } else {
                CoffeeEntry(
                    label = (index + 1).toString(),
                    colorArgb = otherColors.getOrElse(index - 1) {
                        CupColors.palette[index % CupColors.palette.size]
                    },
                )
            }
        }
        _draft.value = CuppingDraft(cupCount = 1, coffees = coffees)
        _screen.value = Screen.Setup(returnTo = returnTo)
    }

    fun openSessionDetail(sessionId: String, returnTo: Screen = Screen.History) {
        _screen.value = Screen.SessionDetail(sessionId = sessionId, returnTo = returnTo)
    }

    /** Gear icon on the live-session screens and on Home. */
    fun openSettings(returnTo: Screen = Screen.LiveSession) {
        _screen.value = Screen.Settings(returnTo)
    }

    /** "Rate" chip on the live-session screens. */
    fun openRatings() {
        _screen.value = Screen.Ratings
    }

    /** "Share" on a saved-setup chip: renders the setup's QR (phase 3). */
    fun openShareSetup(sessionId: String) {
        _screen.value = Screen.ShareSetup(sessionId = sessionId, returnTo = Screen.Home)
    }

    /** "Join a cupping" on Home: in-app scanner, paste-code fallback below it. */
    fun openScanner(returnTo: Screen? = null) {
        _scanHint.value = null
        _screen.value = Screen.Scanner(returnTo)
    }

    /** Host: collect tasters' ratings wirelessly (session detail entry point). */
    fun openCollectRatings(sessionId: String, returnTo: Screen = Screen.History) {
        hostExchangeState.reset()
        _screen.value = Screen.CollectRatings(sessionId, returnTo)
    }

    /** Guest: send this device's ratings to the host wirelessly (session detail). */
    fun openSendRatings(sessionId: String, returnTo: Screen = Screen.History) {
        guestExchangeState.reset()
        _screen.value = Screen.SendRatings(sessionId, returnTo)
    }

    /** Opens the QR/text fallback surface for an encoded payload. */
    fun openQrShare(
        encode: ShareCodec.ShareEncode,
        title: String,
        subtitle: String? = null,
        returnTo: Screen,
    ) {
        _screen.value = Screen.QrShare(encode, title, subtitle, returnTo)
    }

    /**
     * System/hardware back. Returns true when the press was handled, false when
     * the caller should let the activity finish.
     */
    fun handleBack(): Boolean {
        return when (val current = _screen.value) {
            Screen.Home -> false
            is Screen.Setup -> {
                _screen.value = current.returnTo
                true
            }
            Screen.LiveSession -> {
                val session = _live.value
                val startedAndNotFinished =
                    session != null && session.startedAtMs != null && !session.finished
                val inDryAroma =
                    session != null && session.dryAromaStage && session.startedAtMs == null && !session.finished
                val inPreparation =
                    session != null && !session.isSessionActive && !session.finished
                when {
                    startedAndNotFinished -> _showLeaveDialog.value = true
                    inDryAroma -> {
                        if (_myRatings.value.values.any { it.isRated }) {
                            _showLeaveDialog.value = true
                        } else {
                            _live.update { it?.copy(dryAromaStage = false) }
                        }
                    }
                    inPreparation -> {
                        val returnTo = session.preStartReturnTo
                        resetLiveSession()
                        _screen.value = returnTo
                        if (returnTo == Screen.Home) popQueuedIncoming()
                    }
                    else -> discardLiveSession()
                }
                true
            }
            is Screen.Settings -> {
                _screen.value = current.returnTo
                true
            }
            Screen.Ratings -> {
                // Leaving Ratings after Done re-persists the edits (the Done
                // save has already landed); otherwise nothing is written here.
                persistMyRatingsIfFinished()
                _screen.value = Screen.LiveSession
                true
            }
            is Screen.EditSavedRatings -> {
                saveEditedRatings(current.sessionId)
                true
            }
            Screen.History -> {
                _screen.value = Screen.Home
                true
            }
            is Screen.CoffeeLibrary -> {
                _screen.value = current.returnTo
                true
            }
            is Screen.CoffeeDetail -> {
                _screen.value = current.returnTo
                true
            }
            is Screen.SessionDetail -> {
                _screen.value = current.returnTo
                true
            }
            is Screen.IdentifyCups -> {
                // Backing out discards the pending identification; the row
                // stays exactly as it was (blind until a confirmed match).
                _pendingMatch.value = emptyMap()
                _screen.value = current.returnTo
                true
            }
            is Screen.ShareSetup -> {
                _screen.value = current.returnTo
                true
            }
            is Screen.CollectRatings -> {
                _screen.value = current.returnTo
                true
            }
            is Screen.SendRatings -> {
                _screen.value = current.returnTo
                true
            }
            is Screen.QrShare -> {
                _screen.value = current.returnTo
                true
            }
            is Screen.Scanner -> {
                _screen.value = current.returnTo ?: Screen.Home
                true
            }
            is Screen.ImportPreview -> {
                // Back / cancel: nothing was saved.
                _incoming.value = null
                _screen.value = current.returnTo ?: Screen.Home
                true
            }
        }
    }

    /** Back from an unstarted session, or confirmed "End & discard": land on Home. */
    fun discardLiveSession() {
        resetLiveSession()
        _screen.value = Screen.Home
        popQueuedIncoming()
    }

    fun dismissLeaveDialog() {
        _showLeaveDialog.value = false
    }

    // ------------------------------------------------------------------
    // Live session
    // ------------------------------------------------------------------

    /** Enters the pre-pour Preparation screen for the current draft. */
    fun startLiveSession(returnTo: Screen = (_screen.value as? Screen.Setup) ?: Screen.Setup()) {
        val current = _live.value
        val plannedId = editingPlannedSessionId
        if (current == null || !current.isSessionActive) {
            liveRunId += 1
            _live.value = LiveSession(
                plan = _draft.value.toPlan(),
                // Run started from an edited planned row: Done converts that row in place.
                plannedSessionId = plannedId,
                preStartReturnTo = returnTo,
            )
            _elapsedMs.value = 0
            announcedStepStartSec = 0
            _myRatings.value = emptyMap()
            _ratingMode.value = DEFAULT_RATING_MODE
            liveBeforeSelection = null
        }
        _screen.value = Screen.LiveSession
    }

    /** Leaves Preparation: enters the untimed Dry aroma step for host setups with cups,
     *  or starts directly for guests and empty quick-start sessions. */
    fun enterDryAromaOrStart() {
        val session = _live.value ?: return
        if (session.finished || session.startedAtMs != null) return
        if (session.isGuest || session.plan.cupCount == 0) {
            beginTimer()
        } else {
            _live.update { current ->
                if (current == null || current.startedAtMs != null || current.finished) current
                else current.copy(dryAromaStage = true)
            }
        }
    }

    /** Called from the pour CTA: 0:00 = first pour (or starts guest stages). */
    fun beginTimer() {
        _live.update { session ->
            if (session == null || session.startedAtMs != null) session
            else session.copy(startedAtMs = monotonicNowMs(), dryAromaStage = false)
        }
    }

    /** "Start Cupping" on the home screen: straight to the timer, with no cups set up.
     *  A session completed this way is stored in history as an "Empty Cupping Session". */
    fun quickStartCupping() {
        val current = _live.value
        // Quick-start has no saved setup behind it, ever; a stale unstarted
        // run left over from earlier navigation is replaced, not resurrected.
        if (current == null || !current.isSessionActive) {
            liveRunId += 1
            _live.value = LiveSession(
                plan = CuppingPlan(
                    cupSizeMl = CuppingDraft.DEFAULT_CUP_SIZE,
                    cupCount = 0,
                    coffees = emptyList(),
                ),
                fromQuickStart = true,
                preStartReturnTo = Screen.Home,
            )
            _elapsedMs.value = 0
            announcedStepStartSec = 0
            _myRatings.value = emptyMap()
            _ratingMode.value = DEFAULT_RATING_MODE
            liveBeforeSelection = null
        }
        _screen.value = Screen.LiveSession
    }

    /** Advances the timeline to the start of the next step. */
    fun skipStep() {
        val session = _live.value ?: return
        if (session.isGuest || session.finished) return
        val startedAt = session.startedAtMs ?: return
        val elapsedMs = (monotonicNowMs() - startedAt + session.extraOffsetMs).coerceAtLeast(0L)
        val current = CuppingTimeline.stepAt(elapsedMs / 1000)
        val next = CuppingTimeline.nextStep(current) ?: return
        val targetMs = next.startSec * 1000
        if (targetMs <= elapsedMs) return
        _live.update { it?.copy(extraOffsetMs = it.extraOffsetMs + (targetMs - elapsedMs)) }
        _elapsedMs.value = targetMs
        // The chime is reserved for timer-driven advances; account for the skipped
        // step here so the ticker stays silent about it.
        announcedStepStartSec = next.startSec
        if (next.isLast) {
            onCuppingComplete()
        }
    }

    /** Advances a guest cupping to the next guided stage, or finishes on the final stage. */
    fun advanceGuestRound() {
        val session = _live.value ?: return
        if (!session.isGuest || session.startedAtMs == null || session.finished) return
        if (session.guestRoundIndex < CuppingTimeline.guestStages.lastIndex) {
            _live.update { current ->
                if (current == null || !current.isGuest || current.finished) current
                else current.copy(
                    guestRoundIndex = (current.guestRoundIndex + 1)
                        .coerceAtMost(CuppingTimeline.guestStages.lastIndex),
                )
            }
        } else {
            onCuppingComplete()
        }
    }

    /** Steps back to the previous guided stage in a guest cupping. */
    fun previousGuestRound() {
        _live.update { current ->
            if (current == null || !current.isGuest || current.finished || current.guestRoundIndex <= 0) {
                current
            } else {
                current.copy(guestRoundIndex = current.guestRoundIndex - 1)
            }
        }
    }

    /** Saves the session exactly once when the "Done" step becomes current.
     *  Snapshots all live state synchronously before launching so leaving the
     *  session quickly cannot clear ratings before the write lands. */
    fun onCuppingComplete() {
        val session = _live.value ?: return
        if (session.finished) return
        _live.update { it?.copy(finished = true) }
        val runId = liveRunId
        val planSnapshot = session.plan
        val plannedId = session.plannedSessionId
        val ratingsSnapshot = _myRatings.value
        val nameSnapshot = currentAuthoritativeName()
        viewModelScope.launch {
            sessionWriteMutex.withLock {
                val myId = repository.getOrCreateMyId()
                val myName = nameSnapshot ?: repository.myName.first()
                val ratings = mapRatingsSnapshot(ratingsSnapshot, planSnapshot.cupCount, myId, myName)
                // Done with a saved setup behind the run: convert that planned row
                // in place (same id, same createdAt, status -> done). If the row was
                // deleted meanwhile, fall back to a fresh history row.
                val planned = plannedId?.let { id ->
                    repository.sessions.first()
                        .firstOrNull { it.id == id && it.status == SessionStatus.PLANNED }
                }
                val saved = planned?.toCompleted(planSnapshot, ratings)
                    ?: SavedSession(
                        id = randomUuidString(),
                        createdAtMs = nowEpochMs(),
                        plan = planSnapshot,
                        blind = planSnapshot.blind,
                        ratings = ratings,
                    )
                repository.save(saved)
                lastCompletedRun = runId to saved.id
                if (liveRunId == runId) {
                    _live.update { it?.copy(savedSessionId = saved.id) }
                }
            }
        }
    }

    private fun currentAuthoritativeName(): String? =
        if (myNameHydrated) _myName.value.trim() else null

    /** Maps a synchronous snapshot of VM-held ratings into history entries for this rater. */
    private fun mapRatingsSnapshot(
        snapshot: Map<Int, CupRating>,
        cupCount: Int,
        raterId: String,
        rater: String,
    ): List<CupRating> =
        snapshot
            .filterKeys { it in 0 until cupCount }
            .entries.sortedBy { it.key }
            .map { (cup, rating) -> rating.copy(cup = cup, raterId = raterId, rater = rater) }
            .filter { it.isRated }

    /**
     * Persists VM-held rating edits into the saved row once the session is
     * finished, replacing this device's previous entries per raterId.
     * Snapshots synchronously and serializes behind [onCuppingComplete].
     */
    private fun persistMyRatingsIfFinished() {
        val session = _live.value ?: return
        if (!session.finished) return
        postDonePersistJob?.cancel()
        val runId = liveRunId
        val cupCount = session.plan.cupCount
        val ratingsSnapshot = _myRatings.value
        val nameSnapshot = currentAuthoritativeName()
        val knownSavedId = session.savedSessionId
        viewModelScope.launch {
            sessionWriteMutex.withLock {
                val savedId = knownSavedId
                    ?: _live.value?.takeIf { liveRunId == runId }?.savedSessionId
                    ?: lastCompletedRun?.takeIf { it.first == runId }?.second
                    ?: return@withLock
                val myId = repository.getOrCreateMyId()
                val myName = nameSnapshot ?: repository.myName.first()
                val mine = mapRatingsSnapshot(ratingsSnapshot, cupCount, myId, myName)
                val saved = repository.sessions.first().firstOrNull { it.id == savedId }
                    ?: return@withLock
                val merged = saved.ratings
                    .filterNot { it.raterId == myId }
                    .plus(mine)
                    .sortedBy { it.cup }
                repository.save(saved.copy(ratings = merged))
            }
        }
    }

    /**
     * Explicit blind reveal for a saved session (never automatic; not
     * reversible; see [reveal]). Only meaningful for own sessions: joined
     * copies get their reveal from the host's broadcast (phase 4).
     */
    fun revealBlind(sessionId: String) {
        viewModelScope.launch {
            val session = repository.sessions.first()
                .firstOrNull { it.id == sessionId }
                ?: return@launch
            if (session.origin == app.cupnlog.data.SessionOrigin.JOINED) return@launch
            repository.save(session.reveal(nowEpochMs()))
        }
    }
    fun goHomeAfterSession() {
        resetLiveSession()
        _screen.value = Screen.Home
        popQueuedIncoming()
    }

    fun goHistoryAfterSession() {
        resetLiveSession()
        _screen.value = Screen.History
        popQueuedIncoming()
    }

    // ------------------------------------------------------------------
    // Sharing & joining via QR (phase 3)
    // ------------------------------------------------------------------

    /** What an incoming link / scan / paste carried, decoded. */
    sealed interface IncomingShare {
        data class Setup(val setup: ShareCodec.SharedSetup) : IncomingShare
        /** One rater's own ratings, for the host to merge (kind "ratings"). */
        data class Ratings(val ratings: ShareCodec.SharedRatings) : IncomingShare
        /** Merged results for a guest to absorb (kind "group_results"). */
        data class GroupResults(val results: ShareCodec.SharedGroupResults) : IncomingShare
        data class Error(val error: ShareCodec.ShareError) : IncomingShare
    }

    /** The payload currently behind the ImportPreview screen, if any. */
    private val _incoming = MutableStateFlow<IncomingShare?>(null)
    val incoming: StateFlow<IncomingShare?> = _incoming.asStateFlow()

    private data class QueuedIncoming(
        val share: IncomingShare,
        val returnTo: Screen?,
    )

    private val incomingQueue = ArrayDeque<QueuedIncoming>()

    /**
     * Head of the multi-item queue of imports recognized during an active live
     * session. Never replaces an active timer; [popQueuedIncoming] surfaces
     * queued items once the session ends or is discarded.
     */
    private val _queuedIncoming = MutableStateFlow<IncomingShare?>(null)
    val queuedIncoming: StateFlow<IncomingShare?> = _queuedIncoming.asStateFlow()

    private val _showQueuedDialog = MutableStateFlow(false)
    val showQueuedDialog: StateFlow<Boolean> = _showQueuedDialog.asStateFlow()

    /** A last scanned code that wasn't a Cup 'n Log share (plain hint on the scanner). */
    private val _scanHint = MutableStateFlow<String?>(null)
    val scanHint: StateFlow<String?> = _scanHint.asStateFlow()

    /** Seq of the last incoming link this view model handled (see the init collect). */
    private var handledLinkSeq = 0L

    /**
     * The one entry point for every incoming form (deep link, scanner, paste).
     * Recognized payloads route to the confirm preview, or queue with a prompt
     * when an unfinished live session is on screen (never replacing the timer).
     * Finished sessions and exchange screens (Collect/Send/Scanner) open the
     * confirm preview directly so QR fallbacks are never trapped behind a prompt.
     */
    fun handleIncoming(text: String): Boolean {
        val share: IncomingShare = when (val result = ShareCodec.decode(text)) {
            is ShareCodec.DecodeResult.Setup -> IncomingShare.Setup(result.setup)
            is ShareCodec.DecodeResult.Ratings -> IncomingShare.Ratings(result.ratings)
            is ShareCodec.DecodeResult.GroupResults -> IncomingShare.GroupResults(result.results)
            is ShareCodec.DecodeResult.Failure -> {
                if (result.error == ShareCodec.ShareError.NOT_A_COFCUP_CODE) {
                    _scanHint.value = result.error.message
                    return false
                }
                IncomingShare.Error(result.error)
            }
        }
        _scanHint.value = null
        val from = _screen.value
        val returnTo = when (from) {
            is Screen.Scanner -> from.returnTo
            is Screen.ImportPreview -> null
            else -> from
        }
        val liveSession = _live.value
        val shouldQueue = liveSession != null && !liveSession.finished && when (from) {
            Screen.LiveSession, Screen.Ratings -> true
            is Screen.Settings -> from.returnTo == Screen.LiveSession || from.returnTo == Screen.Ratings
            is Screen.ShareSetup -> from.returnTo == Screen.LiveSession
            else -> false
        }
        if (shouldQueue) {
            incomingQueue.addLast(QueuedIncoming(share = share, returnTo = returnTo))
            _queuedIncoming.value = incomingQueue.firstOrNull()?.share
            _showQueuedDialog.value = true
        } else {
            showIncoming(share, returnTo = returnTo)
        }
        return true
    }

    /** Opens the confirm preview for an import (never auto-saves anything). */
    private fun showIncoming(share: IncomingShare, returnTo: Screen?) {
        _incoming.value = share
        _screen.value = Screen.ImportPreview(returnTo = returnTo)
    }

    /** Dialog action "Open now" on a queued import. */
    fun openQueuedIncoming() {
        val queued = incomingQueue.removeFirstOrNull() ?: return
        _queuedIncoming.value = incomingQueue.firstOrNull()?.share
        _showQueuedDialog.value = false
        showIncoming(queued.share, returnTo = queued.returnTo ?: Screen.LiveSession)
    }

    /** Dialog action "After this session": the import stays queued. */
    fun dismissQueuedIncoming() {
        _showQueuedDialog.value = false
    }

    /**
     * Called when the live-session surface is left (discard, or Home/History
     * after a finished session): surfaces the next queued import, preserving
     * any remaining items in the queue.
     */
    private fun popQueuedIncoming() {
        val queued = incomingQueue.removeFirstOrNull() ?: return
        _queuedIncoming.value = incomingQueue.firstOrNull()?.share
        _showQueuedDialog.value = false
        showIncoming(queued.share, returnTo = Screen.Home)
    }

    /**
     * Confirm on the import preview: saves the setup as a `planned` / `joined`
     * row of its own (own UUID in `id`, the host's id in `sessionRef`).
     * Reconciles `_live` explicitly when routing away to Home or SessionDetail
     * so no orphaned live session remains active in the background.
     */
    fun confirmImport() {
        val incoming = _incoming.value ?: return
        val returnTo = (_screen.value as? Screen.ImportPreview)?.returnTo
        viewModelScope.launch {
            when (incoming) {
                is IncomingShare.Setup -> {
                    saveSetupRow(incoming.setup)
                    _incoming.value = null
                    if (_live.value != null) resetLiveSession()
                    _screen.value = Screen.Home
                    popQueuedIncoming()
                }

                is IncomingShare.Ratings -> {
                    mergeIncomingRatings(incoming.ratings)
                    _incoming.value = null
                    val dest = returnTo ?: Screen.Home
                    if (dest == Screen.Home && _live.value != null) resetLiveSession()
                    _screen.value = dest
                    if (dest == Screen.Home) popQueuedIncoming()
                }

                is IncomingShare.GroupResults -> {
                    val hostId = incoming.results.hostSessionId
                    val localId = repository.sessions.first().firstOrNull {
                        it.id == hostId || it.sessionRef == hostId
                    }?.id
                    mergeGroupResults(incoming.results)
                    _incoming.value = null
                    val dest = localId?.let { Screen.SessionDetail(it) }
                        ?: returnTo ?: Screen.Home
                    if ((dest is Screen.SessionDetail || dest == Screen.Home) && _live.value != null) {
                        resetLiveSession()
                    }
                    _screen.value = dest
                    if (dest == Screen.Home) popQueuedIncoming()
                }

                is IncomingShare.Error -> {
                    _incoming.value = null
                    val dest = returnTo ?: Screen.Home
                    if (dest == Screen.Home && _live.value != null) resetLiveSession()
                    _screen.value = dest
                    if (dest == Screen.Home) popQueuedIncoming()
                }
            }
        }
    }

    /** Persists an accepted setup import as a planned / joined row. */
    private suspend fun saveSetupRow(setup: ShareCodec.SharedSetup) {
        val plan = CuppingPlan(
            cupSizeMl = setup.cupSizeMl,
            cupCount = setup.cupCount,
            coffees = setup.coffees.take(setup.cupCount),
            sessionName = setup.sessionName,
            blind = setup.blind,
        )
        val existing = repository.sessions.first().firstOrNull {
            it.origin == SessionOrigin.JOINED &&
                it.sessionRef == setup.hostSessionId &&
                it.status == SessionStatus.PLANNED
        }
        val row = (existing ?: SavedSession(
            id = randomUuidString(),
            createdAtMs = nowEpochMs(),
            plan = plan,
            status = SessionStatus.PLANNED,
            blind = setup.blind,
            origin = SessionOrigin.JOINED,
            hostName = setup.hostName,
            sessionRef = setup.hostSessionId,
        )).copy(plan = plan, blind = setup.blind)
        repository.save(row)
    }

    /**
     * Merges one rater's incoming ratings into the matching session
     * (replace-per-`raterId`, idempotent); see [RatingMerge]. No-op when no
     * such session exists (different cupping).
     */
    private suspend fun mergeIncomingRatings(ratings: ShareCodec.SharedRatings) {
        val updated = RatingMerge.mergeIncomingRatings(repository.sessions.first(), ratings)
            ?: return
        repository.save(updated)
    }

    /**
     * Absorbs merged results into the local (joined) copy: everyone's entries
     * except this device's own (own ratings and descriptors stay local).
     * A blind reveal backfills the position-ordered identities and stamps
     * `revealedAtMs` exactly once; see [RatingMerge].
     */
    private suspend fun mergeGroupResults(results: ShareCodec.SharedGroupResults) {
        val myId = repository.getOrCreateMyId()
        val updated = RatingMerge.mergeGroupResults(
            sessions = repository.sessions.first(),
            results = results,
            myId = myId,
            nowMs = nowEpochMs(),
        ) ?: return
        repository.save(updated)
    }

    /**
     * Merges a ratings payload decoded from a wireless exchange (the screens
     * hold the raw bytes; this is the confirmed apply step). Returns true when
     * a matching session was found and merged.
     */
    fun confirmRatings(ratings: ShareCodec.SharedRatings, onDone: () -> Unit = {}) {
        viewModelScope.launch {
            mergeIncomingRatings(ratings)
            onDone()
        }
    }

    /** Nearby confirmation is bound to the selected host session and shared event id. */
    fun confirmNearbyRatings(
        selectedSessionId: String,
        ratings: ShareCodec.SharedRatings,
        onDone: () -> Unit = {},
        onRejected: () -> Unit = {},
    ) {
        viewModelScope.launch {
            if (!isCurrentCollectRatingsSession(selectedSessionId)) {
                onRejected()
                return@launch
            }
            val updated = RatingMerge.mergeIncomingRatingsForSession(
                sessions = repository.sessions.first(),
                selectedSessionId = selectedSessionId,
                ratings = ratings,
            )
            if (updated == null || !isCurrentCollectRatingsSession(selectedSessionId)) {
                onRejected()
                return@launch
            }
            repository.save(updated)
            onDone()
        }
    }

    /** Absorbs a group_results payload decoded from a wireless exchange. */
    fun confirmGroupResults(results: ShareCodec.SharedGroupResults, onDone: () -> Unit = {}) {
        viewModelScope.launch {
            mergeGroupResults(results)
            onDone()
        }
    }

    /** Nearby confirmation is bound to the selected guest copy and shared event id. */
    fun confirmNearbyGroupResults(
        selectedSessionId: String,
        results: ShareCodec.SharedGroupResults,
        onDone: () -> Unit = {},
        onRejected: () -> Unit = {},
    ) {
        viewModelScope.launch {
            if (!isCurrentSendRatingsSession(selectedSessionId)) {
                onRejected()
                return@launch
            }
            val sessions = repository.sessions.first()
            val selected = sessions.firstOrNull { it.id == selectedSessionId }
            if (selected?.sharedSessionId != results.hostSessionId) {
                onRejected()
                return@launch
            }
            val myId = repository.getOrCreateMyId()
            val updated = RatingMerge.mergeGroupResultsForSession(
                sessions = sessions,
                selectedSessionId = selectedSessionId,
                results = results,
                myId = myId,
                nowMs = nowEpochMs(),
            )
            if (updated == null || !isCurrentSendRatingsSession(selectedSessionId)) {
                onRejected()
                return@launch
            }
            repository.save(updated)
            onDone()
        }
    }

    private fun isCurrentCollectRatingsSession(sessionId: String): Boolean =
        (_screen.value as? Screen.CollectRatings)?.sessionId == sessionId

    private fun isCurrentSendRatingsSession(sessionId: String): Boolean =
        (_screen.value as? Screen.SendRatings)?.sessionId == sessionId

    /** Cancel / back on the import preview: nothing was saved. */
    fun dismissImport() {
        _incoming.value = null
        _screen.value = (_screen.value as? Screen.ImportPreview)?.returnTo ?: Screen.Home
    }

    // ------------------------------------------------------------------
    // History
    // ------------------------------------------------------------------

    fun deleteSession(sessionId: String) {
        viewModelScope.launch { repository.delete(sessionId) }
    }

    /** Toggles whether a planned setup is pinned at the top of Home. */
    fun togglePinSetup(sessionId: String) {
        viewModelScope.launch {
            val session = repository.sessions.first()
                .firstOrNull { it.id == sessionId && it.status == SessionStatus.PLANNED }
                ?: return@launch
            repository.save(session.copy(pinned = !session.pinned))
        }
    }

    // ------------------------------------------------------------------
    // Planned sessions (saved setups)
    // ------------------------------------------------------------------

    /** Serializes the current draft into a `planned` row. When the draft was
     *  loaded from a planned chip edit, the SAME row is updated instead.
     *  Returns the saved row's id (used by the save-then-share flow). */
    private suspend fun persistDraftAsPlanned(): String {
        val plan = _draft.value.toPlan()
        val editingId = editingPlannedSessionId
        val original = if (editingId != null) {
            repository.sessions.first().firstOrNull { it.id == editingId }
        } else {
            null
        }
        val session = original
            ?: SavedSession(
                id = randomUuidString(),
                createdAtMs = nowEpochMs(),
                plan = plan,
                status = SessionStatus.PLANNED,
            )
        // The plan the draft holds is authoritative for blind too: editing a
        // planned row and toggling blind off updates the SAME row's flag.
        val row = session.copy(plan = plan, status = SessionStatus.PLANNED, blind = plan.blind)
        repository.save(row)
        return row.id
    }

    fun saveSetup() {
        viewModelScope.launch {
            persistDraftAsPlanned()
            editingPlannedSessionId = null
            // Saving leaves for Home: any unstarted run still holding this
            // draft in memory is void now; quick-starting later must not
            // resurrect it.
            _live.value?.let { if (!it.isSessionActive && !it.finished) resetLiveSession() }
            _screen.value = Screen.Home
        }
    }

    /**
     * "Share setup" from the pre-pour Preparation screen. When running an
     * existing saved setup with no pending edits, shares that id directly;
     * when editing a planned setup or starting from an unsaved draft, persists
     * the current draft first so edits (such as toggling blind mode) are never
     * omitted from the shared QR.
     */
    fun shareSetupFromPreparation() {
        val live = _live.value ?: return
        val existingId = live.plannedSessionId
        if (existingId != null && editingPlannedSessionId != existingId) {
            _screen.value = Screen.ShareSetup(sessionId = existingId, returnTo = Screen.LiveSession)
            return
        }
        viewModelScope.launch {
            val id = persistDraftAsPlanned()
            editingPlannedSessionId = null
            _live.update { current ->
                if (current != null && !current.isSessionActive && !current.finished) {
                    current.copy(plannedSessionId = id)
                } else {
                    current
                }
            }
            _screen.value = Screen.ShareSetup(sessionId = id, returnTo = Screen.LiveSession)
        }
    }

    /** Tap on a Home saved-setup chip (or "Run this setup" on the detail):
     *  loads the planned plan into the draft and opens the pre-pour Preparation screen. */
    fun startPlannedRun(sessionId: String, backTo: Screen = Screen.Home) {
        if (_live.value != null || startPlannedRunJob?.isActive == true) return
        startPlannedRunJob = viewModelScope.launch {
            val session = repository.sessions.first()
                .firstOrNull { it.id == sessionId && it.status == SessionStatus.PLANNED }
                ?: return@launch
            if (_live.value != null) return@launch
            val draft = CuppingDraft(
                cupSizeMl = session.plan.cupSizeMl,
                cupCount = session.plan.cupCount,
                coffees = session.plan.coffees,
                sessionName = session.plan.sessionName,
                blind = session.blind,
            )
            _draft.value = draft
            editingPlannedSessionId = null
            liveRunId += 1
            _live.value = LiveSession(
                plan = draft.toPlan(),
                origin = session.origin,
                plannedSessionId = sessionId,
                preStartReturnTo = backTo,
            )
            _elapsedMs.value = 0
            announcedStepStartSec = 0
            _myRatings.value = emptyMap()
            _ratingMode.value = DEFAULT_RATING_MODE
            liveBeforeSelection = null
            _screen.value = Screen.LiveSession
        }
    }

    /**
     * On the pre-start "Cupping" screen (e.g. right after a quick start, which
     * has no cups set up), the user can still pick a saved setup: its plan
     * replaces the live one, and Done later converts that planned row in place
     * (the same contract as running it from a Home chip). Only possible before
     * the timer starts; ignored once the session is running or finished.
     * Picking another chip swaps the plan and re-points the Done conversion at
     * it (a previously picked row simply stays planned); tapping the already
     * selected chip cancels the pick (see [clearSelectedSetupForLive]).
     */
    fun selectPlannedSetupForLive(sessionId: String) {
        val session = _live.value ?: return
        if (session.isSessionActive || session.finished) return
        selectPlannedSetupJob?.cancel()
        selectPlannedSetupJob = viewModelScope.launch {
            val planned = repository.sessions.first()
                .firstOrNull { it.id == sessionId && it.status == SessionStatus.PLANNED }
                ?: return@launch
            val currentLive = _live.value ?: return@launch
            if (currentLive.isSessionActive || currentLive.finished) return@launch
            if (liveBeforeSelection == null) liveBeforeSelection = currentLive to _draft.value
            // Normalize through the draft/toPlan contract (coffees = take(cupCount)).
            val plan = CuppingDraft(
                cupSizeMl = planned.plan.cupSizeMl,
                cupCount = planned.plan.cupCount,
                coffees = planned.plan.coffees,
                sessionName = planned.plan.sessionName,
                blind = planned.blind,
            ).toPlan()
            _draft.value = CuppingDraft(
                cupSizeMl = plan.cupSizeMl,
                cupCount = plan.cupCount,
                coffees = plan.coffees,
                sessionName = plan.sessionName,
                blind = plan.blind,
            )
            // A swapped plan invalidates any ratings keyed by cup position.
            _myRatings.value = emptyMap()
            _live.update { live ->
                if (live == null || live.isSessionActive || live.finished) live
                else live.copy(
                    plan = plan,
                    origin = planned.origin,
                    guestRoundIndex = 0,
                    plannedSessionId = sessionId,
                    blindCupsShuffled = false,
                )
            }
        }
    }

    /**
     * Tapping the already-selected setup again on the pre-start "Cupping"
     * screen cancels the pick: the live session (and draft) are restored to
     * exactly the state before the first pick: the empty plan for a
     * quick-started session, so Done again saves an "Empty Cupping Session".
     * Ignored when nothing was picked from that screen (e.g. the setup came
     * from a Home chip) or once the timer has started.
     */
    fun clearSelectedSetupForLive() {
        val (restoredSession, restoredDraft) = liveBeforeSelection ?: return
        val current = _live.value ?: return
        if (current.isSessionActive || current.finished) return
        selectPlannedSetupJob?.cancel()
        _live.value = restoredSession
        _draft.value = restoredDraft
        liveBeforeSelection = null
        // The pick may have swapped the plan; position-keyed ratings are void.
        _myRatings.value = emptyMap()
    }

    /** Chip overflow "Edit": loads an own planned plan into the draft and opens
     *  Setup, remembering the row so [saveSetup] overwrites it. Joined rows are
     *  blocked so blind coffee identities cannot be exposed. */
    fun editPlannedSetup(sessionId: String) {
        viewModelScope.launch {
            val session = repository.sessions.first()
                .firstOrNull {
                    it.id == sessionId &&
                        it.status == SessionStatus.PLANNED &&
                        it.origin == SessionOrigin.OWN
                }
                ?: return@launch
            val defaults = CupColors.defaultCoffees()
            val paddedCoffees = List(CuppingDraft.MAX_CUPS) { index ->
                session.plan.coffees.getOrElse(index) { defaults[index] }
            }
            _draft.value = CuppingDraft(
                cupSizeMl = session.plan.cupSizeMl,
                cupCount = session.plan.cupCount.coerceIn(CuppingDraft.MIN_CUPS, CuppingDraft.MAX_CUPS),
                coffees = paddedCoffees,
                sessionName = session.plan.sessionName,
                blind = session.blind,
            )
            editingPlannedSessionId = sessionId
            _screen.value = Screen.Setup()
        }
    }

    /** Copies an existing setup into a fresh draft and opens Setup without
     *  binding [editingPlannedSessionId], so saving creates a new setup row. */
    fun duplicateSetup(sessionId: String, returnTo: Screen = Screen.Home) {
        viewModelScope.launch {
            val session = repository.sessions.first()
                .firstOrNull { it.id == sessionId && it.canDuplicateSetup() }
                ?: return@launch
            _draft.value = session.toDuplicateDraft()
            editingPlannedSessionId = null
            _screen.value = Screen.Setup(returnTo = returnTo)
        }
    }

    // ------------------------------------------------------------------
    // Internals
    // ------------------------------------------------------------------

    private fun resetLiveSession() {
        postDonePersistJob?.cancel()
        selectPlannedSetupJob?.cancel()
        liveRunId += 1
        _live.value = null
        _elapsedMs.value = 0
        _showLeaveDialog.value = false
        liveBeforeSelection = null
        announcedStepStartSec = 0
        _myRatings.value = emptyMap()
        _ratingMode.value = DEFAULT_RATING_MODE
        _pendingMatch.value = emptyMap()
    }

    private fun refreshElapsed() {
        val session = _live.value ?: return
        if (session.isGuest) return
        val startedAt = session.startedAtMs ?: run {
            if (_elapsedMs.value != 0L) _elapsedMs.value = 0
            return
        }
        // The clock stops once the final "Done" step is reached: the session
        // ran for the timeline's length, and the screen may stay open longer.
        val doneStartMs = CuppingTimeline.steps.last().startSec * 1000
        val elapsed = (monotonicNowMs() - startedAt + session.extraOffsetMs)
            .coerceAtLeast(0)
            .coerceAtMost(doneStartMs)
        if (elapsed != _elapsedMs.value) _elapsedMs.value = elapsed
        announceChimeFor(elapsed)
        // Detect Done here in the ticker (an idempotent save-once): the session
        // is saved even when another session screen (Ratings, Settings, …) is
        // on top, since there is no screen watching for this moment anymore.
        if (CuppingTimeline.stepAt(elapsed / 1000).isLast) {
            onCuppingComplete()
        }
    }

    /** Chimes when the timer's own passage enters a new step (never for skips). */
    private fun announceChimeFor(elapsedMs: Long) {
        val stepStartSec = CuppingTimeline.stepAt(elapsedMs / 1000).startSec
        if (stepStartSec == announcedStepStartSec) return
        announcedStepStartSec = stepStartSec
        // 0:00 is the timer start itself, not a step advance; stay silent there.
        if (stepStartSec > 0) _stepChimes.tryEmit(Unit)
    }
}

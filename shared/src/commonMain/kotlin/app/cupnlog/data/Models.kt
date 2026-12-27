package app.cupnlog.data

/** One cupping cup: name, optional roaster, label under the cup, and colour. */
data class CoffeeEntry(
    val name: String = "",
    /** Optional roaster name; blank when unset. */
    val roaster: String = "",
    /** Short label under the cup (a number or short text, e.g. "3" or "ESP1"); blank = none. */
    val label: String = "",
    /** ARGB colour as a Long, e.g. 0xFFE53935L. */
    val colorArgb: Long = FALLBACK_COLOR,
) {
    val displayName: String
        get() = if (name.isBlank()) FALLBACK_NAME else name

    /** Trimmed roaster name; blank when none was set. */
    val displayRoaster: String
        get() = roaster.trim()

    /** The label as shown inside the swatch; blank when none was set. */
    val displayLabel: String
        get() = label.trim()

    companion object {
        const val FALLBACK_NAME = "Unnamed coffee"
        const val FALLBACK_COLOR = 0xFF90A4AEL
        const val MAX_NAME_LENGTH = 40
        const val MAX_ROASTER_LENGTH = 40
        /** Labels must stay short enough to fit inside the swatch circle. */
        const val MAX_LABEL_LENGTH = 6
    }
}

/** Eight distinct ACME-inspired ceramic glaze colours used to mark the cups. */
object CupColors {
    val glazes: List<Pair<Long, String>> = listOf(
        0xFF737B82L to "Dolphin Grey",
        0xFFC83E37L to "Rata Red",
        0xFFD67124L to "Cascara",
        0xFFC9971CL to "Honey",
        0xFF3D8050L to "Feijoa Green",
        0xFF257D7BL to "Kokako Teal",
        0xFF3568ADL to "Weka Blue",
        0xFF844D99L to "Plum",
    )

    val palette: List<Long> = glazes.map { it.first }

    private val namesByColor: Map<Long, String> = glazes.toMap()

    fun glazeName(colorArgb: Long): String = namesByColor[colorArgb] ?: "Custom"

    fun defaultCoffees(count: Int = palette.size): List<CoffeeEntry> =
        palette.take(count).mapIndexed { index, color ->
            CoffeeEntry(name = "", label = (index + 1).toString(), colorArgb = color)
        }
}

/** Settings picked before a session starts. Editable at any time before cupping. */
data class CuppingDraft(
    val cupSizeMl: Int = DEFAULT_CUP_SIZE,
    val cupCount: Int = DEFAULT_CUP_COUNT,
    val coffees: List<CoffeeEntry> = CupColors.defaultCoffees(),
    /** Optional display name of the cupping session; used for saved setups. */
    val sessionName: String = "",
    /** Blind tasting: identities are hidden until the cups are identified and revealed. */
    val blind: Boolean = false,
) {
    /** Immutable snapshot used while a session is running. */
    fun toPlan(): CuppingPlan = CuppingPlan(
        cupSizeMl = cupSizeMl,
        cupCount = cupCount,
        coffees = coffees.take(cupCount),
        sessionName = sessionName,
        blind = blind,
    )

    companion object {
        const val DEFAULT_CUP_SIZE = 200
        const val DEFAULT_CUP_COUNT = 2
        const val MIN_CUP_SIZE = 100
        const val MAX_CUP_SIZE = 400
        const val MIN_CUPS = 1
        const val MAX_CUPS = 8
    }
}

/** Immutable snapshot of the plan for a session actually started. */
data class CuppingPlan(
    val cupSizeMl: Int,
    val cupCount: Int,
    val coffees: List<CoffeeEntry>,
    /** Optional display name of the session (see [CuppingDraft.sessionName]). */
    val sessionName: String = "",
    /** Blind tasting: live screens render positions only (see [Blind.kt]). */
    val blind: Boolean = false,
)

/** Lifecycle state of a stored session. Absent in JSON means done (legacy rows). */
enum class SessionStatus { PLANNED, DONE }

/** Whether the session is the user's own, or a joined copy of someone else's. */
enum class SessionOrigin { OWN, JOINED }

/** App appearance preference persisted in the local store. */
enum class ThemeMode(val wireValue: String, val label: String) {
    SYSTEM("system", "System"),
    LIGHT("light", "Light"),
    DARK("dark", "Dark"),
    ;

    companion object {
        fun fromWireValue(value: String?): ThemeMode =
            entries.firstOrNull { it.wireValue == value } ?: SYSTEM
    }
}

/**
 * One rater's scores and quality descriptors for one cup. Dry aroma is captured
 * before the timer; brewed attributes are informational only; [overall] is
 * strictly manual and never derived from any other score.
 */
data class CupRating(
    /** Zero-based index of the cup, matching the plan's coffees position. */
    val cup: Int,
    /** Stable participant id; merges and re-submissions are idempotent per rater. */
    val raterId: String,
    /** Display name at save time; follows `my_name` when known. */
    val rater: String = "",
    /** Optional dry-ground aroma intensity scored during pre-cupping preparation. */
    val dryAroma: Int? = null,
    val aroma: Int? = null,
    val flavor: Int? = null,
    val acidity: Int? = null,
    val sweetness: Int? = null,
    val mouthfeel: Int? = null,
    val aftertaste: Int? = null,
    val overall: Int? = null,
    /** Optional SCA/WCR quality descriptor IDs per attribute (never populated for OVERALL). */
    val descriptors: Map<RatingField, List<String>> = emptyMap(),
)

/** Dry Aroma, the six brewed attributes and strictly manual Overall (all 1–10). */
enum class RatingField(val label: String) {
    DRY_AROMA("Dry aroma"),
    AROMA("Aroma"),
    FLAVOR("Flavor"),
    MOUTHFEEL("Body"),
    AFTERTASTE("Aftertaste"),
    ACIDITY("Acidity"),
    SWEETNESS("Sweetness"),
    OVERALL("Overall"),
}

/** Compact JSON wire key shared by HistoryCodec and ShareCodec for descriptor maps. */
internal val RatingField.descriptorWireKey: String?
    get() = when (this) {
        RatingField.DRY_AROMA -> "da"
        RatingField.AROMA -> "ar"
        RatingField.FLAVOR -> "f"
        RatingField.MOUTHFEEL -> "m"
        RatingField.AFTERTASTE -> "at"
        RatingField.ACIDITY -> "a"
        RatingField.SWEETNESS -> "sw"
        RatingField.OVERALL -> null
    }

internal fun ratingFieldFromWireKey(key: String): RatingField? = when (key) {
    "da" -> RatingField.DRY_AROMA
    "ar" -> RatingField.AROMA
    "f" -> RatingField.FLAVOR
    "m" -> RatingField.MOUTHFEEL
    "at" -> RatingField.AFTERTASTE
    "a" -> RatingField.ACIDITY
    "sw" -> RatingField.SWEETNESS
    else -> null
}

/** Sets one score field; a null value means "not rated". */
fun CupRating.withScore(field: RatingField, value: Int?): CupRating = when (field) {
    RatingField.DRY_AROMA -> copy(dryAroma = value)
    RatingField.AROMA -> copy(aroma = value)
    RatingField.FLAVOR -> copy(flavor = value)
    RatingField.MOUTHFEEL -> copy(mouthfeel = value)
    RatingField.AFTERTASTE -> copy(aftertaste = value)
    RatingField.ACIDITY -> copy(acidity = value)
    RatingField.SWEETNESS -> copy(sweetness = value)
    RatingField.OVERALL -> copy(overall = value)
}

/** Reads one score field, so screens need no per-field branching. */
fun CupRating.scoreFor(field: RatingField): Int? = when (field) {
    RatingField.DRY_AROMA -> dryAroma
    RatingField.AROMA -> aroma
    RatingField.FLAVOR -> flavor
    RatingField.MOUTHFEEL -> mouthfeel
    RatingField.AFTERTASTE -> aftertaste
    RatingField.ACIDITY -> acidity
    RatingField.SWEETNESS -> sweetness
    RatingField.OVERALL -> overall
}

/** Reads selected quality descriptor IDs for [field]. */
fun CupRating.descriptorsFor(field: RatingField): List<String> = descriptors[field].orEmpty()

/** Replaces quality descriptor IDs for [field], sanitizing against [SensoryLexicon]. */
fun CupRating.withDescriptors(field: RatingField, ids: List<String>): CupRating {
    val sanitized = ids
        .filter { SensoryLexicon.isValidFor(field, it) }
        .distinct()
        .take(SensoryLexicon.MAX_DESCRIPTORS_PER_FIELD)
    val updated = if (sanitized.isEmpty()) descriptors - field else descriptors + (field to sanitized)
    return copy(descriptors = updated)
}

/**
 * Toggles one quality descriptor ID for [field]. Invalid IDs are ignored, per-field
 * counts are capped at [SensoryLexicon.MAX_DESCRIPTORS_PER_FIELD], unselecting a parent
 * chip (e.g. `mf_smooth`) also clears its sub-chips so hidden selections are never trapped,
 * and selecting a sub-chip ensures its parent is selected.
 */
fun CupRating.withToggledDescriptor(field: RatingField, id: String): CupRating {
    if (!SensoryLexicon.isValidFor(field, id)) return this
    val current = descriptorsFor(field)
    val next = if (id in current) {
        val children = SensoryLexicon.subOptionIds(id)
        current.filterNot { it == id || it in children }
    } else {
        if (current.size >= SensoryLexicon.MAX_DESCRIPTORS_PER_FIELD) return this
        val parentId = SensoryLexicon.descriptorById(id)?.parentId
        buildList {
            addAll(current)
            if (parentId != null && parentId !in current && size < SensoryLexicon.MAX_DESCRIPTORS_PER_FIELD) {
                add(parentId)
            }
            if (size < SensoryLexicon.MAX_DESCRIPTORS_PER_FIELD) {
                add(id)
            }
        }
    }
    return withDescriptors(field, next)
}

/**
 * The "rated" definition: a cup counts as rated if any score (Dry Aroma,
 * attribute, Overall) or quality descriptor exists. Nothing gates Done on ratings.
 */
val CupRating.isRated: Boolean
    get() = dryAroma != null || aroma != null || flavor != null || acidity != null ||
        sweetness != null || mouthfeel != null || aftertaste != null || overall != null ||
        descriptors.values.any { it.isNotEmpty() }

/** A session stored in the history: planned set-ups, finished runs, joined copies. */
data class SavedSession(
    val id: String,
    val createdAtMs: Long,
    val plan: CuppingPlan,
    /** Absent in old rows; legacy JSON decodes as DONE. */
    val status: SessionStatus = SessionStatus.DONE,
    /** Blind tasting: identities are hidden until the cups are identified and revealed. */
    val blind: Boolean = false,
    /** Epoch ms of a blind identity reveal; null = not revealed. */
    val revealedAtMs: Long? = null,
    val origin: SessionOrigin = SessionOrigin.OWN,
    /** Host's display name; only set when origin is joined. */
    val hostName: String = "",
    /** Host's session id; empty for the user's own sessions. */
    val sessionRef: String = "",
    /** All participants' ratings keyed by raterId (see [CupRating.raterId]). */
    val ratings: List<CupRating> = emptyList(),
    /** Whether a planned setup is pinned to the top of Home. */
    val pinned: Boolean = false,
) {
    /** Stable event id carried by shares: own row id, or the host id on a joined copy. */
    val sharedSessionId: String
        get() = sessionRef.ifBlank { id }
}

/**
 * Planned→done conversion (user decision 3): when a run started from a planned
 * session reaches Done, the result overwrites the SAME row: same id and
 * createdAt, status flips to DONE, carrying the plan the run actually used and
 * the ratings captured during it. No second artifact is ever created.
 *
 * The blind flag follows the plan the run used: editing a planned row and
 * toggling blind off converts the row into a non-blind session.
 */
fun SavedSession.toCompleted(
    plan: CuppingPlan,
    ratings: List<CupRating> = emptyList(),
): SavedSession = copy(plan = plan, status = SessionStatus.DONE, blind = plan.blind, ratings = ratings)

/**
 * Direct blind reveal for an owned planned session. Joined copies reveal by
 * local matching after cupping or by accepting the host's group-results reveal.
 * A second call (or a call on a non-blind/joined session) is a no-op.
 */
fun SavedSession.reveal(nowMs: Long): SavedSession =
    if (origin == SessionOrigin.OWN && blind && revealedAtMs == null) {
        copy(revealedAtMs = nowMs)
    } else {
        this
    }

/**
 * Whether this session's setup can be duplicated into a fresh draft without
 * exposing unrevealed blind coffee identities.
 */
fun SavedSession.canDuplicateSetup(): Boolean {
    if (plan.cupCount <= 0) return false
    val blindHidden = blind && revealedAtMs == null
    return (status == SessionStatus.PLANNED && origin == SessionOrigin.OWN) || !blindHidden
}

/** Creates a fresh [CuppingDraft] copied from this session's setup. */
fun SavedSession.toDuplicateDraft(): CuppingDraft {
    val defaults = CupColors.defaultCoffees()
    val paddedCoffees = List(CuppingDraft.MAX_CUPS) { index ->
        plan.coffees.getOrElse(index) { defaults[index] }
    }
    return CuppingDraft(
        cupSizeMl = plan.cupSizeMl.coerceIn(CuppingDraft.MIN_CUP_SIZE, CuppingDraft.MAX_CUP_SIZE),
        cupCount = plan.cupCount.coerceIn(CuppingDraft.MIN_CUPS, CuppingDraft.MAX_CUPS),
        coffees = paddedCoffees,
        sessionName = duplicateSessionName(plan.sessionName),
        blind = blind,
    )
}

internal fun duplicateSessionName(original: String): String {
    val trimmed = original.trim()
    if (trimmed.isEmpty()) return ""
    val suffix = " (copy)"
    val base = trimmed.removeSuffix(suffix).trimEnd()
    val maxBase = (40 - suffix.length).coerceAtLeast(0)
    return (base.take(maxBase).trimEnd() + suffix).take(40)
}

package app.cupnlog.data

/** Normalized identity key for grouping coffees across sessions. */
data class CoffeeIdentityKey(
    val normalizedName: String,
    val normalizedRoaster: String,
)

/** One appearance of a coffee inside a completed visible session. */
data class CoffeeSessionOccurrence(
    val sessionId: String,
    val sessionName: String,
    val createdAtMs: Long,
    val cupIndex: Int,
    val cupSizeMl: Int,
    val blind: Boolean,
    val origin: SessionOrigin,
    val allRatings: List<CupRating>,
    val myRating: CupRating?,
)

/** Rating scope for inspecting a coffee's historical scores and descriptors. */
enum class CoffeeRatingScope(val label: String) {
    MINE("My ratings"),
    ALL("All raters"),
}

/** Sort order for the Cupped Coffees Directory. */
enum class CoffeeLibrarySort(val label: String) {
    RECENT("Recent"),
    HIGHEST_RATED("Top rated"),
    MOST_CUPPED("Most cupped"),
    NAME_AZ("A\u2013Z"),
}

/** One aggregated coffee in the derived Cupped Coffees Directory. */
data class CoffeeLibraryEntry(
    val key: CoffeeIdentityKey,
    val name: String,
    val roaster: String,
    val lastColorArgb: Long,
    val occurrences: List<CoffeeSessionOccurrence>,
    val allRatings: List<CupRating>,
    val myRatings: List<CupRating>,
) {
    val cuppedCount: Int get() = occurrences.size

    val lastCuppedAtMs: Long get() = occurrences.firstOrNull()?.createdAtMs ?: 0L

    val hasMyRatings: Boolean get() = myRatings.any { it.isRated }

    val hasOtherRaters: Boolean get() = allRatings.size > myRatings.size

    val hasAnyRatings: Boolean get() = allRatings.any { it.isRated }

    val defaultScope: CoffeeRatingScope
        get() = if (hasMyRatings) CoffeeRatingScope.MINE else CoffeeRatingScope.ALL

    fun ratingsFor(scope: CoffeeRatingScope): List<CupRating> = when (scope) {
        CoffeeRatingScope.MINE -> myRatings
        CoffeeRatingScope.ALL -> allRatings
    }

    fun averageOverall(scope: CoffeeRatingScope): Double? =
        RatingAverages.averageOverall(ratingsFor(scope))

    /** User's own average Overall, falling back to all raters when unrated by this device. */
    fun displayOverallAverage(): Double? =
        averageOverall(CoffeeRatingScope.MINE) ?: averageOverall(CoffeeRatingScope.ALL)

    fun averageField(field: RatingField, scope: CoffeeRatingScope): Double? =
        RatingAverages.averageField(ratingsFor(scope), field)

    fun overallSpread(scope: CoffeeRatingScope): Pair<Int, Int>? =
        RatingAverages.overallSpread(ratingsFor(scope))

    fun spreadLabel(scope: CoffeeRatingScope): String? =
        RatingAverages.formatSpreadLabel(ratingsFor(scope))

    fun descriptorsByField(scope: CoffeeRatingScope): List<Pair<RatingField, List<DescriptorConsensus>>> =
        RatingAverages.aggregateDescriptorsByField(ratingsFor(scope))

    fun topDescriptors(scope: CoffeeRatingScope, limit: Int): List<DescriptorConsensus> =
        aggregateTopDescriptors(ratingsFor(scope), limit)

    fun displayTopDescriptors(limit: Int): List<DescriptorConsensus> {
        val mine = topDescriptors(CoffeeRatingScope.MINE, limit)
        return mine.ifEmpty { topDescriptors(CoffeeRatingScope.ALL, limit) }
    }
}

/** Autocomplete / setup-picker item derived from visible sessions. */
data class CoffeeSuggestion(
    val key: CoffeeIdentityKey,
    val name: String,
    val roaster: String,
    val lastColorArgb: Long,
    val averageOverall: Double?,
    val cuppedCount: Int,
) {
    val chipLabel: String
        get() = if (roaster.isBlank()) name else "$name \u00b7 $roaster"
}

/**
 * Derived Coffee Library & Cupped Coffees Directory computed strictly in-memory
 * from local [SavedSession] history.
 *
 * Blind safety: every builder drops unrevealed blind sessions ([SavedSession.isBlindHidden])
 * before inspecting any coffee name or roaster.
 *
 * Legacy merging: blank-roaster entries with the same normalized coffee name as
 * a roaster-tagged entry are merged into that roaster-tagged entry so the
 * roaster version prevails.
 */
object CoffeeLibrary {

    private val WHITESPACE_RUN = Regex("\\s+")

    fun normalizeKeyPart(raw: String): String =
        raw.trim().replace(WHITESPACE_RUN, " ").lowercase()

    fun identityKey(entry: CoffeeEntry): CoffeeIdentityKey? {
        val normName = normalizeKeyPart(entry.name)
        if (normName.isEmpty()) return null
        return CoffeeIdentityKey(
            normalizedName = normName,
            normalizedRoaster = normalizeKeyPart(entry.roaster),
        )
    }

    /**
     * Builds the Cupped Coffees Directory from completed, non-blind/revealed
     * sessions. Blank-roaster entries merge into matching roaster-tagged entries
     * with the roaster version prevailing.
     */
    fun buildDirectory(
        sessions: List<SavedSession>,
        myId: String,
    ): List<CoffeeLibraryEntry> {
        val rawBuckets = LinkedHashMap<CoffeeIdentityKey, MutableList<RawOccurrence>>()

        for (session in sessions) {
            if (session.isBlindHidden || session.status != SessionStatus.DONE) continue
            val ratingsByCup = session.ratings.groupBy { it.cup }
            val coffees = session.plan.coffees.take(session.plan.cupCount)
            coffees.forEachIndexed { cupIndex, coffee ->
                val key = identityKey(coffee) ?: return@forEachIndexed
                val cupRatings = ratingsByCup[cupIndex].orEmpty()
                val myRating = if (myId.isNotBlank()) {
                    cupRatings.firstOrNull { it.raterId == myId }
                } else {
                    null
                }
                val occ = CoffeeSessionOccurrence(
                    sessionId = session.id,
                    sessionName = session.plan.sessionName.trim(),
                    createdAtMs = session.createdAtMs,
                    cupIndex = cupIndex,
                    cupSizeMl = session.plan.cupSizeMl,
                    blind = session.blind,
                    origin = session.origin,
                    allRatings = cupRatings,
                    myRating = myRating,
                )
                rawBuckets.getOrPut(key) { mutableListOf() }.add(
                    RawOccurrence(
                        displayName = coffee.name.trim(),
                        displayRoaster = coffee.displayRoaster,
                        colorArgb = coffee.colorArgb,
                        occurrence = occ,
                    ),
                )
            }
        }

        val mergedBuckets = mergeBlankRoastersIntoNamed(
            buckets = rawBuckets,
            newestTimestampOf = { list -> list.maxOf { it.occurrence.createdAtMs } },
        )

        return mergedBuckets.map { (key, rawList) ->
            val sorted = rawList.sortedWith(
                compareByDescending<RawOccurrence> { it.occurrence.createdAtMs }
                    .thenBy { it.occurrence.cupIndex },
            )
            val newest = sorted.first()
            val newestWithRoaster = sorted.firstOrNull { it.displayRoaster.isNotBlank() }
            val occurrences = sorted.map { it.occurrence }
            val allRatings = occurrences.flatMap { it.allRatings }
            val myRatings = occurrences.mapNotNull { it.myRating }
            CoffeeLibraryEntry(
                key = key,
                name = newest.displayName,
                roaster = newestWithRoaster?.displayRoaster.orEmpty(),
                lastColorArgb = newest.colorArgb,
                occurrences = occurrences,
                allRatings = allRatings,
                myRatings = myRatings,
            )
        }.sortedWith(
            compareByDescending<CoffeeLibraryEntry> { it.lastCuppedAtMs }
                .thenBy { it.name.lowercase() }
                .thenBy { it.roaster.lowercase() },
        )
    }

    /**
     * Builds deduplicated coffee suggestions for Setup autocomplete and the
     * library picker from all visible sessions (`DONE` and non-blind `PLANNED`),
     * attaching directory stats when available.
     */
    fun buildPickerSuggestions(
        sessions: List<SavedSession>,
        myId: String,
    ): List<CoffeeSuggestion> {
        val directoryByKey = buildDirectory(sessions, myId).associateBy { it.key }
        val rawBuckets = LinkedHashMap<CoffeeIdentityKey, MutableList<RawSighting>>()

        for (session in sessions) {
            if (session.isBlindHidden) continue
            session.plan.coffees.take(session.plan.cupCount).forEach { coffee ->
                val key = identityKey(coffee) ?: return@forEach
                rawBuckets.getOrPut(key) { mutableListOf() }.add(
                    RawSighting(
                        displayName = coffee.name.trim(),
                        displayRoaster = coffee.displayRoaster,
                        colorArgb = coffee.colorArgb,
                        createdAtMs = session.createdAtMs,
                    ),
                )
            }
        }

        val mergedBuckets = mergeBlankRoastersIntoNamed(
            buckets = rawBuckets,
            newestTimestampOf = { list -> list.maxOf { it.createdAtMs } },
        )

        return mergedBuckets.map { (key, sightings) ->
            val sorted = sightings.sortedByDescending { it.createdAtMs }
            val newest = sorted.first()
            val newestWithRoaster = sorted.firstOrNull { it.displayRoaster.isNotBlank() }
            val dirEntry = directoryByKey[key]
                ?: directoryByKey.values.firstOrNull {
                    it.key.normalizedName == key.normalizedName && it.key.normalizedRoaster.isEmpty()
                }
            val suggestion = CoffeeSuggestion(
                key = key,
                name = newest.displayName,
                roaster = newestWithRoaster?.displayRoaster.orEmpty(),
                lastColorArgb = newest.colorArgb,
                averageOverall = dirEntry?.displayOverallAverage(),
                cuppedCount = dirEntry?.cuppedCount ?: 0,
            )
            suggestion to newest.createdAtMs
        }.sortedWith(
            compareByDescending<Pair<CoffeeSuggestion, Long>> { it.second }
                .thenBy { it.first.name.lowercase() }
                .thenBy { it.first.roaster.lowercase() },
        ).map { it.first }
    }

    /** Distinct non-blank roasters across all visible sessions, newest first. */
    fun knownRoasters(sessions: List<SavedSession>): List<String> {
        val bestByNormalized = LinkedHashMap<String, Pair<String, Long>>()
        for (session in sessions) {
            if (session.isBlindHidden) continue
            for (coffee in session.plan.coffees.take(session.plan.cupCount)) {
                val display = coffee.displayRoaster
                if (display.isEmpty()) continue
                val norm = normalizeKeyPart(display)
                val existing = bestByNormalized[norm]
                if (existing == null || session.createdAtMs > existing.second) {
                    bestByNormalized[norm] = display to session.createdAtMs
                }
            }
        }
        return bestByNormalized.values
            .sortedWith(
                compareByDescending<Pair<String, Long>> { it.second }
                    .thenBy { it.first.lowercase() },
            )
            .map { it.first }
    }

    /** Filters and sorts directory entries by search text, roaster, rating status, and sort mode. */
    fun filterAndSort(
        entries: List<CoffeeLibraryEntry>,
        query: String = "",
        roasterFilter: String? = null,
        ratedOnly: Boolean = false,
        sort: CoffeeLibrarySort = CoffeeLibrarySort.RECENT,
    ): List<CoffeeLibraryEntry> {
        val trimmedQuery = query.trim()
        val normalizedRoasterFilter = roasterFilter?.let(::normalizeKeyPart)?.takeIf { it.isNotEmpty() }

        val filtered = entries.filter { entry ->
            if (ratedOnly && entry.displayOverallAverage() == null) return@filter false
            if (normalizedRoasterFilter != null && entry.key.normalizedRoaster != normalizedRoasterFilter) {
                return@filter false
            }
            if (trimmedQuery.isEmpty()) return@filter true
            entry.name.contains(trimmedQuery, ignoreCase = true) ||
                entry.roaster.contains(trimmedQuery, ignoreCase = true) ||
                entry.matchesDescriptorQuery(trimmedQuery)
        }

        return when (sort) {
            CoffeeLibrarySort.RECENT -> filtered.sortedWith(
                compareByDescending<CoffeeLibraryEntry> { it.lastCuppedAtMs }
                    .thenBy { it.name.lowercase() },
            )
            CoffeeLibrarySort.HIGHEST_RATED -> filtered.sortedWith(
                compareByDescending<CoffeeLibraryEntry> { it.displayOverallAverage() ?: -1.0 }
                    .thenByDescending { it.cuppedCount }
                    .thenByDescending { it.lastCuppedAtMs }
                    .thenBy { it.name.lowercase() },
            )
            CoffeeLibrarySort.MOST_CUPPED -> filtered.sortedWith(
                compareByDescending<CoffeeLibraryEntry> { it.cuppedCount }
                    .thenByDescending { it.displayOverallAverage() ?: -1.0 }
                    .thenByDescending { it.lastCuppedAtMs }
                    .thenBy { it.name.lowercase() },
            )
            CoffeeLibrarySort.NAME_AZ -> filtered.sortedWith(
                compareBy<CoffeeLibraryEntry> { it.name.lowercase() }
                    .thenBy { it.roaster.lowercase() },
            )
        }
    }

    private fun CoffeeLibraryEntry.matchesDescriptorQuery(query: String): Boolean {
        for (rating in allRatings) {
            for (ids in rating.descriptors.values) {
                for (id in ids) {
                    val label = SensoryLexicon.descriptorById(id)?.label ?: continue
                    if (label.contains(query, ignoreCase = true)) return true
                }
            }
        }
        return false
    }

    /**
     * Merges any blank-roaster bucket into the most recently seen roaster-bearing
     * bucket sharing the same normalized coffee name, so the roaster version prevails.
     */
    private fun <T> mergeBlankRoastersIntoNamed(
        buckets: Map<CoffeeIdentityKey, MutableList<T>>,
        newestTimestampOf: (List<T>) -> Long,
    ): LinkedHashMap<CoffeeIdentityKey, MutableList<T>> {
        val result = LinkedHashMap<CoffeeIdentityKey, MutableList<T>>()
        val byName = buckets.entries.groupBy { it.key.normalizedName }

        for ((_, nameBuckets) in byName) {
            val blankBucket = nameBuckets.firstOrNull { it.key.normalizedRoaster.isEmpty() }
            val roasterBuckets = nameBuckets.filter { it.key.normalizedRoaster.isNotEmpty() }

            if (blankBucket == null || roasterBuckets.isEmpty()) {
                for ((key, items) in nameBuckets) {
                    result[key] = items.toMutableList()
                }
            } else {
                val targetKey = roasterBuckets
                    .sortedWith(
                        compareByDescending<Map.Entry<CoffeeIdentityKey, MutableList<T>>> {
                            newestTimestampOf(it.value)
                        }.thenBy { it.key.normalizedRoaster },
                    )
                    .first()
                    .key
                for ((key, items) in roasterBuckets) {
                    val combined = items.toMutableList()
                    if (key == targetKey) {
                        combined.addAll(blankBucket.value)
                    }
                    result[key] = combined
                }
            }
        }
        return result
    }

    private data class RawOccurrence(
        val displayName: String,
        val displayRoaster: String,
        val colorArgb: Long,
        val occurrence: CoffeeSessionOccurrence,
    )

    private data class RawSighting(
        val displayName: String,
        val displayRoaster: String,
        val colorArgb: Long,
        val createdAtMs: Long,
    )
}

internal fun aggregateTopDescriptors(
    ratings: List<CupRating>,
    limit: Int,
): List<DescriptorConsensus> {
    if (limit <= 0 || ratings.isEmpty()) return emptyList()
    val counts = LinkedHashMap<String, Int>()
    for (rating in ratings) {
        val seenInRating = HashSet<String>()
        for (field in RatingField.entries) {
            if (!SensoryLexicon.supportsDescriptors(field)) continue
            for (id in rating.descriptorsFor(field)) {
                if (SensoryLexicon.isValidFor(field, id) && seenInRating.add(id)) {
                    counts[id] = (counts[id] ?: 0) + 1
                }
            }
        }
    }
    return counts.entries
        .map { (id, count) -> DescriptorConsensus(id = id, count = count) }
        .sortedWith(
            compareByDescending<DescriptorConsensus> { it.count }
                .thenBy { SensoryLexicon.descriptorById(it.id)?.order ?: Int.MAX_VALUE },
        )
        .take(limit)
}

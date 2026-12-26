package app.cupnlog.data

/** One descriptor's frequency across raters for a single cup and attribute. */
data class DescriptorConsensus(
    val id: String,
    val count: Int,
)

/**
 * Display-only averages and descriptor consensus across raters for the comparison view.
 *
 * Deliberately separate from [CuppingMath]: no rating maths belong in
 * CuppingMath, and none is recomputed inline in UI (guardrails §6). Each
 * field is only ever averaged across raters for that same field — the six
 * informational attributes are never averaged into an Overall (Overall is
 * strictly manual).
 *
 * Rounding follows the house discipline, two decimals, half up, done with
 * exact integer arithmetic on the sum/count ratio so values like 7.5 or 8.0
 * stay exact and never pick up a binary `Double` artifact.
 */
object RatingAverages {

    /**
     * Average of the non-null [CupRating.overall] values in [ratingsForCup]
     * (which must already be the entries for a single cup, one per rater),
     * rounded to two decimals half up. Returns null when no rater gave an
     * Overall for that cup, so the UI can render a quiet "No rating" slot.
     */
    fun averageOverall(ratingsForCup: List<CupRating>): Double? =
        averageField(ratingsForCup, RatingField.OVERALL)

    /**
     * Average of a single [RatingField] across the raters in [ratingsForCup],
     * rounded to two decimals half up with exact integer arithmetic. Returns
     * null when no rater scored that field for the cup.
     */
    fun averageField(ratingsForCup: List<CupRating>, field: RatingField): Double? {
        val values = ratingsForCup.mapNotNull { it.scoreFor(field) }
        if (values.isEmpty()) return null
        // Half-up to hundredths on the exact rational sum/size:
        // floor(sum*100/size + 1/2) == floor((200*sum + size) / (2*size)).
        val sum = values.sum().toLong()
        val size = values.size.toLong()
        val hundredths = (200 * sum + size) / (2 * size)
        return hundredths / 100.0
    }

    /** Formats an average for display, e.g. 8.0 → "8.00"; null → a quiet dash. */
    fun formatAverage(average: Double?): String =
        average?.let { formatFixed2(it) } ?: "-"

    /** Returns the (min, max) of non-null overall scores in [entries], or null if none. */
    fun overallSpread(entries: List<CupRating>): Pair<Int, Int>? {
        val values = entries.mapNotNull { it.overall }
        if (values.isEmpty()) return null
        return values.min() to values.max()
    }

    /** Formats consensus spread across raters, or single-rater overall text. */
    fun formatSpreadLabel(entries: List<CupRating>): String? {
        val values = entries.mapNotNull { it.overall }
        if (values.isEmpty()) return null
        if (values.size == 1) return "Overall ${values.first()}"
        val min = values.min()
        val max = values.max()
        val descriptor = when {
            min == max -> "Unanimous"
            max - min == 1 -> "Tight"
            else -> "Split"
        }
        return "$min\u2013$max ($descriptor)"
    }

    /**
     * Aggregates valid quality descriptors for one [field] across the raters
     * in [ratingsForCup]. Each rater contributes at most 1 per descriptor ID.
     * Sorted by count descending, then stable lexicon order ascending.
     */
    fun aggregateDescriptorsForField(
        ratingsForCup: List<CupRating>,
        field: RatingField,
    ): List<DescriptorConsensus> {
        if (!SensoryLexicon.supportsDescriptors(field)) return emptyList()
        val counts = LinkedHashMap<String, Int>()
        for (rating in ratingsForCup) {
            for (id in rating.descriptorsFor(field).distinct()) {
                if (!SensoryLexicon.isValidFor(field, id)) continue
                counts[id] = (counts[id] ?: 0) + 1
            }
        }
        return counts.entries
            .map { (id, count) -> DescriptorConsensus(id = id, count = count) }
            .sortedWith(
                compareByDescending<DescriptorConsensus> { it.count }
                    .thenBy { SensoryLexicon.descriptorById(it.id)?.order ?: Int.MAX_VALUE },
            )
    }

    /**
     * Aggregates quality descriptors across [ratingsForCup], grouped in canonical
     * [RatingField] order and skipping fields with no descriptors.
     */
    fun aggregateDescriptorsByField(
        ratingsForCup: List<CupRating>,
    ): List<Pair<RatingField, List<DescriptorConsensus>>> =
        RatingField.entries.mapNotNull { field ->
            val items = aggregateDescriptorsForField(ratingsForCup, field)
            if (items.isEmpty()) null else field to items
        }

    /**
     * Single-rater descriptors grouped in canonical [RatingField] order,
     * sorted by lexicon order within each field, skipping empty fields.
     */
    fun descriptorsByField(
        rating: CupRating,
    ): List<Pair<RatingField, List<DescriptorConsensus>>> =
        aggregateDescriptorsByField(listOf(rating))
}

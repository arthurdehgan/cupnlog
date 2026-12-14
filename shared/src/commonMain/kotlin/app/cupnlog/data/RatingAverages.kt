package app.cupnlog.data

/**
 * Display-only averages across raters for the comparison view.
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
}

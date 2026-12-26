package app.cupnlog.data

/**
 * The cupping timeline. 0:00 is the moment the first cup receives water.
 *
 * Windows follow the SCA cupping protocol and common home-cupping guides:
 * the crust stays unbroken for 4 minutes, the crust break happens at the
 * 4-minute mark, the grounds are then left alone to sink back (implied, no
 * own step), the surface is skimmed from the 6-minute mark, first tasting
 * starts around 8 minutes after the pour (~70 °C), and the cups are
 * re-tasted as they cool, with a final (optional) pass near room temperature
 * around 22-30 min.
 */
data class CuppingStep(
    val title: String,
    val instruction: String,
    /** When this step starts, in seconds from the first pour. */
    val startSec: Long,
    /** When this step ends, in seconds; null for the final "done" state. */
    val endSec: Long?,
    /** Approximate slurry temperature cue shown beside the step progress bar. */
    val tempHint: String = "",
    /** Attributes surfaced as inline collapsible rating cards during this step. */
    val suggestedFields: List<RatingField> = emptyList(),
) {
    val isLast: Boolean get() = endSec == null
}

/** One manual tasting stage for a guest running a joined cupping (host owns the master timer). */
data class GuestTastingStage(
    val title: String,
    val tempHint: String,
    val focusLabel: String,
    val instruction: String,
    /** Attributes surfaced as collapsible inline rating cards during this stage. */
    val suggestedFields: List<RatingField>,
)

object CuppingTimeline {

    const val STEEP_SECONDS = 4L * 60        // crust stays unbroken for 4 min
    const val BREAK_END_SECONDS = 6L * 60    // break crust + smell, then wait 2 min
    const val CLEAN_END_SECONDS = 8L * 60    // skim, then cool towards ~70 °C
    const val ROUND1_END_SECONDS = 15L * 60  // first round: flavour/acidity/body
    const val ROUND2_END_SECONDS = 22L * 60  // second round: as cups cool further
    const val ROUND3_END_SECONDS = 30L * 60  // optional third round, room temp

    /** Untimed pre-pour step for evaluating dry-ground aroma before starting the 0:00 timer. */
    val dryAromaStep: CuppingStep = CuppingStep(
        title = "Dry aroma (optional)",
        instruction = "Smell the dry grounds in each cup before adding water. " +
            "Rate dry aroma intensity and pick flavour descriptors, or start the pour timer when ready.",
        startSec = 0L,
        endSec = 0L,
        tempHint = "Dry grounds",
        suggestedFields = listOf(RatingField.DRY_AROMA),
    )

    val steps: List<CuppingStep> = listOf(
        CuppingStep(
            title = "Fill the cups and let steep",
            instruction = "Pour water just off the boil (~93 °C) straight onto the grounds, " +
                "filling every cup to the brim. Start the timer with your very first pour, " +
                "and fill the cups in the same order you will taste them. " +
                "Then leave everything undisturbed while the crust forms.",
            startSec = 0L,
            endSec = STEEP_SECONDS,
            tempHint = "~93 \u00b0C",
            suggestedFields = emptyList(),
        ),
        CuppingStep(
            title = "Break the crust",
            instruction = "Put your nose close to the surface and push the crust back " +
                "three times with the back of a spoon. The released burst of brewed aroma is the " +
                "strongest the coffee will give. Note the aromas and rate their intensity. " +
                "Rinse the spoon in hot water between cups, then leave the cups alone " +
                "while the grounds sink back before you skim.",
            startSec = STEEP_SECONDS,
            endSec = BREAK_END_SECONDS,
            tempHint = "~86 \u00b0C",
            suggestedFields = listOf(RatingField.AROMA),
        ),
        CuppingStep(
            title = "Clean the top of the cup",
            instruction = "Skim off the foam and any floating grounds with one or two " +
                "spoons until the surface is clean, rinsing the spoons between cups. " +
                "Then let the coffee cool down for the first cupping round.",
            startSec = BREAK_END_SECONDS,
            endSec = CLEAN_END_SECONDS,
            tempHint = "~78 \u00b0C",
            suggestedFields = emptyList(),
        ),
        CuppingStep(
            title = "First cupping round",
            instruction = "Take half a spoonful and slurp it hard, so the coffee sprays " +
                "across your whole palate. At around 70 °C focus on aroma, flavour, " +
                "acidity, body and aftertaste. Go cup by cup, rinsing the spoon between " +
                "samples.",
            startSec = CLEAN_END_SECONDS,
            endSec = ROUND1_END_SECONDS,
            tempHint = "~70 \u00b0C",
            suggestedFields = listOf(
                RatingField.FLAVOR,
                RatingField.MOUTHFEEL,
                RatingField.AFTERTASTE,
            ),
        ),
        CuppingStep(
            title = "Second cupping round",
            instruction = "Taste down the row again while the cups cool further. " +
                "Sweetness becomes clearer, acidity opens up and defects " +
                "start to show. Note what changes compared to the first round.",
            startSec = ROUND1_END_SECONDS,
            endSec = ROUND2_END_SECONDS,
            tempHint = "~58 \u00b0C",
            suggestedFields = listOf(
                RatingField.ACIDITY,
                RatingField.SWEETNESS,
            ),
        ),
        CuppingStep(
            title = "Optional third cupping round",
            instruction = "One more pass near room temperature, if you have time: this is " +
                "where faint flaws and the final aftertaste show up most clearly.",
            startSec = ROUND2_END_SECONDS,
            endSec = ROUND3_END_SECONDS,
            tempHint = "Room temp",
            suggestedFields = listOf(
                RatingField.FLAVOR,
                RatingField.OVERALL,
            ),
        ),
        CuppingStep(
            title = "Done",
            instruction = "Cupping complete. Check the coffee list below to identify " +
                "each cup by its colour and number. The session has been saved to your history.",
            startSec = ROUND3_END_SECONDS,
            endSec = null,
            tempHint = "Complete",
            suggestedFields = emptyList(),
        ),
    )

    /**
     * SCA-aligned guided stages for guests joining a host-run cupping.
     * Guests follow the host's pour and timer manually without an independent clock or chimes.
     */
    val guestStages: List<GuestTastingStage> = listOf(
        GuestTastingStage(
            title = "Dry aroma (optional)",
            tempHint = "Before pouring",
            focusLabel = "Focus on Dry aroma",
            instruction = "Smell the dry grounds in each cup before the host pours water. " +
                "Rate Dry aroma intensity and pick flavour descriptors, or move on to Break the crust.",
            suggestedFields = listOf(RatingField.DRY_AROMA),
        ),
        GuestTastingStage(
            title = "Break the crust",
            tempHint = "Hot \u00b7 crust break",
            focusLabel = "Focus on Aroma",
            instruction = "Smell each cup closely as the host breaks the crust. " +
                "Rate brewed Aroma intensity and pick your initial flavour descriptors.",
            suggestedFields = listOf(RatingField.AROMA),
        ),
        GuestTastingStage(
            title = "First cupping round",
            tempHint = "~70 \u00b0C \u00b7 hot",
            focusLabel = "Focus on Flavor, Body & Aftertaste",
            instruction = "Slurp across the row while the cups are hot. Focus on Flavor first, " +
                "then move on to Body and Aftertaste. You can revisit Flavor as the cups cool down.",
            suggestedFields = listOf(
                RatingField.FLAVOR,
                RatingField.MOUTHFEEL,
                RatingField.AFTERTASTE,
            ),
        ),
        GuestTastingStage(
            title = "Second cupping round",
            tempHint = "~55\u201360 \u00b0C \u00b7 warm",
            focusLabel = "Focus on Acidity & Sweetness",
            instruction = "Taste again as the cups cool down. Acidity and Sweetness open up clearly " +
                "now\u2014rate both and note how Flavor and Aftertaste evolve.",
            suggestedFields = listOf(RatingField.ACIDITY, RatingField.SWEETNESS),
        ),
        GuestTastingStage(
            title = "Final round (optional)",
            tempHint = "Near room temp",
            focusLabel = "Revisit Flavor & set Overall",
            instruction = "Optional last pass near room temperature. Revisit Flavor as the cups " +
                "settle, check for subtle flaws, and set your final Overall score for each cup.",
            suggestedFields = listOf(RatingField.FLAVOR, RatingField.OVERALL),
        ),
    )

    /** The step that is running at the given elapsed time (seconds since 0:00). */
    fun stepAt(elapsedSec: Long): CuppingStep =
        steps.last { elapsedSec >= it.startSec }

    /** The step after [step], or null when [step] is the final one. */
    fun nextStep(step: CuppingStep): CuppingStep? {
        val index = steps.indexOf(step)
        if (index < 0 || index == steps.size - 1) return null
        return steps[index + 1]
    }

    /** Seconds still to wait until [next] starts. */
    fun secondsUntil(elapsedSec: Long, next: CuppingStep): Long =
        (next.startSec - elapsedSec).coerceAtLeast(0)

    /** 0..1 progress of the countdown to the next step, for a progress ring. */
    fun countdownFraction(elapsedSec: Long, current: CuppingStep, next: CuppingStep): Float {
        val total = (next.startSec - current.startSec).coerceAtLeast(1)
        val remaining = secondsUntil(elapsedSec, next)
        return ((total - remaining).toFloat() / total).coerceIn(0f, 1f)
    }
}

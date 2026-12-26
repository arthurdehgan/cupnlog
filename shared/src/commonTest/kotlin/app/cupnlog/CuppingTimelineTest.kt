package app.cupnlog

import app.cupnlog.data.CuppingTimeline
import app.cupnlog.data.RatingField
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class CuppingTimelineTest {

    @Test
    fun guest_stages_cover_five_sca_aligned_tasting_rounds() {
        val stages = CuppingTimeline.guestStages
        assertEquals(5, stages.size)
        assertEquals(
            listOf(
                "Dry aroma (optional)",
                "Break the crust",
                "First cupping round",
                "Second cupping round",
                "Final round (optional)",
            ),
            stages.map { it.title },
        )
        for (stage in stages) {
            assertTrue(stage.tempHint.isNotBlank(), "Blank tempHint for ${stage.title}")
            assertTrue(stage.focusLabel.isNotBlank(), "Blank focusLabel for ${stage.title}")
            assertTrue(stage.instruction.isNotBlank(), "Blank instruction for ${stage.title}")
        }
        assertEquals(listOf(RatingField.DRY_AROMA), stages[0].suggestedFields)
        assertEquals(listOf(RatingField.AROMA), stages[1].suggestedFields)
        assertEquals(
            listOf(RatingField.FLAVOR, RatingField.MOUTHFEEL, RatingField.AFTERTASTE),
            stages[2].suggestedFields,
        )
        assertEquals(listOf(RatingField.ACIDITY, RatingField.SWEETNESS), stages[3].suggestedFields)
        assertEquals(listOf(RatingField.FLAVOR, RatingField.OVERALL), stages[4].suggestedFields)
    }

    @Test
    fun dry_aroma_pre_pour_step_targets_dry_aroma_field() {
        val step = CuppingTimeline.dryAromaStep
        assertEquals("Dry aroma (optional)", step.title)
        assertEquals("Dry grounds", step.tempHint)
        assertTrue(step.instruction.isNotBlank())
        assertEquals(listOf(RatingField.DRY_AROMA), step.suggestedFields)
    }

    @Test
    fun host_steps_define_temp_hints_and_suggested_fields() {
        val steps = CuppingTimeline.steps
        assertEquals(7, steps.size)
        for (step in steps) {
            assertTrue(step.tempHint.isNotBlank(), "Blank tempHint for ${step.title}")
        }
        assertEquals("~93 \u00b0C", steps[0].tempHint)
        assertEquals(emptyList(), steps[0].suggestedFields)

        assertEquals("~86 \u00b0C", steps[1].tempHint)
        assertEquals(listOf(RatingField.AROMA), steps[1].suggestedFields)

        assertEquals("~78 \u00b0C", steps[2].tempHint)
        assertEquals(emptyList(), steps[2].suggestedFields)

        assertEquals("~70 \u00b0C", steps[3].tempHint)
        assertEquals(
            listOf(RatingField.FLAVOR, RatingField.MOUTHFEEL, RatingField.AFTERTASTE),
            steps[3].suggestedFields,
        )

        assertEquals("~58 \u00b0C", steps[4].tempHint)
        assertEquals(listOf(RatingField.ACIDITY, RatingField.SWEETNESS), steps[4].suggestedFields)

        assertEquals("Room temp", steps[5].tempHint)
        assertEquals(listOf(RatingField.FLAVOR, RatingField.OVERALL), steps[5].suggestedFields)

        assertEquals("Complete", steps[6].tempHint)
        assertEquals(emptyList(), steps[6].suggestedFields)
    }
}

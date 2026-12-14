package app.cupnlog

import app.cupnlog.data.CuppingTimeline
import app.cupnlog.data.RatingField
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class CuppingTimelineTest {

    @Test
    fun guest_stages_cover_four_sca_aligned_tasting_rounds() {
        val stages = CuppingTimeline.guestStages
        assertEquals(4, stages.size)
        assertEquals(
            listOf(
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
        assertEquals(listOf(RatingField.AROMA), stages[0].suggestedFields)
        assertEquals(
            listOf(RatingField.FLAVOR, RatingField.MOUTHFEEL, RatingField.AFTERTASTE),
            stages[1].suggestedFields,
        )
        assertEquals(listOf(RatingField.ACIDITY, RatingField.SWEETNESS), stages[2].suggestedFields)
        assertEquals(listOf(RatingField.FLAVOR, RatingField.OVERALL), stages[3].suggestedFields)
    }
}

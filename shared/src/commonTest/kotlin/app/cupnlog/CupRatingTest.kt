package app.cupnlog

import app.cupnlog.data.CupRating
import app.cupnlog.data.RatingField
import app.cupnlog.data.SensoryLexicon
import app.cupnlog.data.descriptorsFor
import app.cupnlog.data.isRated
import app.cupnlog.data.scoreFor
import app.cupnlog.data.withDescriptors
import app.cupnlog.data.withScore
import app.cupnlog.data.withToggledDescriptor
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.test.Test

/**
 * The "rated" definition (any score or quality descriptor exists) and the
 * per-field score & descriptor accessors the rating screens are built on.
 */
class CupRatingTest {

    private fun unrated() = CupRating(cup = 0, raterId = "r1")

    @Test
    fun all_empty_is_not_rated() {
        assertFalse(unrated().isRated)
    }

    @Test
    fun any_single_attribute_makes_it_rated() {
        RatingField.entries.forEach { field ->
            assertTrue(unrated().withScore(field, 5).isRated, "$field")
        }
    }

    @Test
    fun descriptors_alone_count_as_rated() {
        assertTrue(unrated().withToggledDescriptor(RatingField.FLAVOR, "fw_blueberry").isRated)
    }

    @Test
    fun clearing_every_field_and_descriptor_is_not_rated_again() {
        val rated = unrated()
            .withScore(RatingField.OVERALL, 8)
            .withScore(RatingField.AROMA, 7)
            .withToggledDescriptor(RatingField.AROMA, "fw_jasmine")
        assertTrue(rated.isRated)
        assertFalse(
            rated
                .withScore(RatingField.OVERALL, null)
                .withScore(RatingField.AROMA, null)
                .withDescriptors(RatingField.AROMA, emptyList())
                .isRated,
        )
    }

    @Test
    fun toggle_descriptor_validates_field_and_caps_at_max() {
        // Invalid or cross-vocabulary IDs are ignored.
        assertEquals(unrated(), unrated().withToggledDescriptor(RatingField.FLAVOR, "mf_smooth"))
        assertEquals(unrated(), unrated().withToggledDescriptor(RatingField.OVERALL, "fw_fruity"))
        assertEquals(unrated(), unrated().withToggledDescriptor(RatingField.ACIDITY, "does_not_exist"))

        // Toggling on then off removes the empty entry cleanly.
        val added = unrated().withToggledDescriptor(RatingField.ACIDITY, "ac_citric")
        assertEquals(listOf("ac_citric"), added.descriptorsFor(RatingField.ACIDITY))
        val removed = added.withToggledDescriptor(RatingField.ACIDITY, "ac_citric")
        assertTrue(removed.descriptors.isEmpty())

        // Capped at MAX_DESCRIPTORS_PER_FIELD.
        val wheelIds = SensoryLexicon.flavorWheelFamilies
            .flatMap { it.subcategories }
            .flatMap { it.notes }
            .map { it.id }
            .take(SensoryLexicon.MAX_DESCRIPTORS_PER_FIELD + 3)
        var rating = unrated()
        for (id in wheelIds) {
            rating = rating.withToggledDescriptor(RatingField.FLAVOR, id)
        }
        assertEquals(SensoryLexicon.MAX_DESCRIPTORS_PER_FIELD, rating.descriptorsFor(RatingField.FLAVOR).size)
    }

    @Test
    fun mouthfeel_parent_and_child_toggle_rules() {
        // Selecting a sub-chip ensures its parent chip is also selected.
        val withChild = unrated().withToggledDescriptor(RatingField.MOUTHFEEL, "mf_silky")
        assertEquals(listOf("mf_smooth", "mf_silky"), withChild.descriptorsFor(RatingField.MOUTHFEEL))

        // Unselecting the parent clears its sub-chips too.
        val withTwoChildren = withChild.withToggledDescriptor(RatingField.MOUTHFEEL, "mf_creamy")
        val cleared = withTwoChildren.withToggledDescriptor(RatingField.MOUTHFEEL, "mf_smooth")
        assertTrue(cleared.descriptorsFor(RatingField.MOUTHFEEL).isEmpty())
    }

    @Test
    fun score_accessor_round_trips_each_field() {
        var rating = unrated()
        RatingField.entries.forEach { field ->
            rating = rating.withScore(field, 10)
            assertEquals(10, rating.scoreFor(field))
        }
        // Overall is stored, never derived from the attributes.
        assertEquals(10, rating.overall)
    }

    @Test
    fun unset_score_reads_as_null() {
        assertNull(unrated().scoreFor(RatingField.OVERALL))
    }

    @Test
    fun category_order_places_acidity_and_sweetness_just_before_overall() {
        assertEquals(
            listOf(
                RatingField.DRY_AROMA,
                RatingField.AROMA,
                RatingField.FLAVOR,
                RatingField.MOUTHFEEL,
                RatingField.AFTERTASTE,
                RatingField.ACIDITY,
                RatingField.SWEETNESS,
                RatingField.OVERALL,
            ),
            RatingField.entries,
        )
    }
}

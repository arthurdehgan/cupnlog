package app.cupnlog

import app.cupnlog.data.CupRating
import app.cupnlog.data.DescriptorConsensus
import app.cupnlog.data.RatingAverages
import app.cupnlog.data.RatingField
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.test.Test

/**
 * Pure-JVM tests for the display-average helper (phase 4 comparison view).
 * Only the manual Overall is averaged; rounding is two decimals half up, done
 * with exact decimal arithmetic so representable values stay exact.
 */
class RatingAverageTest {

    private fun overalls(vararg values: Int?): List<CupRating> =
        values.mapIndexed { index, value ->
            CupRating(cup = index, raterId = "r$index", overall = value)
        }

    /** The non-null average for the given overalls (assertions on empty use assertNull). */
    private fun avg(vararg values: Int?): Double =
        RatingAverages.averageOverall(overalls(*values))!!

    @Test
    fun noEntries_isNull() {
        assertNull(RatingAverages.averageOverall(emptyList()))
    }

    @Test
    fun allNullOverall_isNull() {
        assertNull(RatingAverages.averageOverall(overalls(null, null)))
    }

    @Test
    fun singleValue_isItself() {
        assertEquals(8.0, avg(8), 0.0)
    }

    @Test
    fun evenSplit_isExact() {
        assertEquals(7.5, avg(8, 7), 0.0)
    }

    @Test
    fun nullsAreIgnored() {
        assertEquals(7.5, avg(8, null, 7), 0.0)
    }

    @Test
    fun roundDownAtTwoDecimals() {
        // 22 / 3 = 7.3333… → 7.33
        assertEquals(7.33, avg(8, 7, 7), 0.0)
    }

    @Test
    fun roundHalfUpAtTwoDecimals() {
        // 9 / 8 = 1.125 → 1.13 (half up)
        assertEquals(1.13, avg(1, 1, 1, 1, 1, 1, 1, 2), 0.0)
    }

    @Test
    fun formatAverage_handlesNullAndValue() {
        assertEquals("-", RatingAverages.formatAverage(null))
        assertEquals("8.00", RatingAverages.formatAverage(8.0))
        assertEquals("7.50", RatingAverages.formatAverage(7.5))
    }

    @Test
    fun averageField_averagesEachAttributeIndependentlyAcrossRaters() {
        val entries = listOf(
            CupRating(cup = 0, raterId = "a", dryAroma = 7, aroma = 8, flavor = 9, overall = 8),
            CupRating(cup = 0, raterId = "b", dryAroma = 8, aroma = 7, flavor = null, acidity = 6, overall = 9),
        )
        assertEquals(7.5, RatingAverages.averageField(entries, RatingField.DRY_AROMA)!!, 0.0)
        assertEquals(7.5, RatingAverages.averageField(entries, RatingField.AROMA)!!, 0.0)
        assertEquals(9.0, RatingAverages.averageField(entries, RatingField.FLAVOR)!!, 0.0)
        assertEquals(6.0, RatingAverages.averageField(entries, RatingField.ACIDITY)!!, 0.0)
        assertNull(RatingAverages.averageField(entries, RatingField.SWEETNESS))
        assertEquals(8.5, RatingAverages.averageField(entries, RatingField.OVERALL)!!, 0.0)
    }

    @Test
    fun aggregateDescriptorsForField_sortsByFrequencyDescThenLexiconOrder() {
        val entries = listOf(
            CupRating(
                cup = 0,
                raterId = "a",
                descriptors = mapOf(
                    RatingField.FLAVOR to listOf("fw_dark_choc", "fw_blueberry", "fw_jasmine"),
                ),
            ),
            CupRating(
                cup = 0,
                raterId = "b",
                descriptors = mapOf(
                    RatingField.FLAVOR to listOf("fw_blueberry", "fw_blackberry", "fw_dark_choc"),
                ),
            ),
            CupRating(
                cup = 0,
                raterId = "c",
                descriptors = mapOf(
                    RatingField.FLAVOR to listOf("fw_blueberry"),
                ),
            ),
        )
        // Expected: fw_blueberry (3), fw_dark_choc (2), then ties of 1 in lexicon order:
        // fw_blackberry (Fruity) before fw_jasmine (Floral).
        assertEquals(
            listOf(
                DescriptorConsensus("fw_blueberry", 3),
                DescriptorConsensus("fw_dark_choc", 2),
                DescriptorConsensus("fw_blackberry", 1),
                DescriptorConsensus("fw_jasmine", 1),
            ),
            RatingAverages.aggregateDescriptorsForField(entries, RatingField.FLAVOR),
        )
    }

    @Test
    fun aggregateDescriptorsForField_deduplicatesPerRaterAndIgnoresInvalid() {
        val entries = listOf(
            CupRating(
                cup = 0,
                raterId = "a",
                descriptors = mapOf(
                    RatingField.ACIDITY to listOf("ac_citric", "ac_citric", "fw_blueberry", "bogus"),
                    RatingField.OVERALL to listOf("fw_fruity"),
                ),
            ),
        )
        assertEquals(
            listOf(DescriptorConsensus("ac_citric", 1)),
            RatingAverages.aggregateDescriptorsForField(entries, RatingField.ACIDITY),
        )
        assertTrue(RatingAverages.aggregateDescriptorsForField(entries, RatingField.OVERALL).isEmpty())
    }

    @Test
    fun aggregateDescriptorsByField_groupsInCanonicalFieldOrderAndSkipsEmpty() {
        val entries = listOf(
            CupRating(
                cup = 0,
                raterId = "a",
                descriptors = mapOf(
                    RatingField.SWEETNESS to listOf("sw_honey"),
                    RatingField.DRY_AROMA to listOf("fw_jasmine"),
                    RatingField.MOUTHFEEL to listOf("mf_silky", "mf_smooth"),
                ),
            ),
            CupRating(
                cup = 0,
                raterId = "b",
                descriptors = mapOf(
                    RatingField.MOUTHFEEL to listOf("mf_smooth"),
                ),
            ),
        )
        val grouped = RatingAverages.aggregateDescriptorsByField(entries)
        assertEquals(
            listOf(RatingField.DRY_AROMA, RatingField.MOUTHFEEL, RatingField.SWEETNESS),
            grouped.map { it.first },
        )
        assertEquals(
            listOf(DescriptorConsensus("mf_smooth", 2), DescriptorConsensus("mf_silky", 1)),
            grouped[1].second,
        )
    }

    @Test
    fun descriptorsByField_sortsSingleRaterByLexiconOrder() {
        val rating = CupRating(
            cup = 0,
            raterId = "a",
            descriptors = mapOf(
                RatingField.MOUTHFEEL to listOf("mf_metallic", "mf_silky", "mf_smooth"),
            ),
        )
        val grouped = RatingAverages.descriptorsByField(rating)
        assertEquals(1, grouped.size)
        assertEquals(RatingField.MOUTHFEEL, grouped.single().first)
        assertEquals(
            listOf("mf_smooth", "mf_silky", "mf_metallic"),
            grouped.single().second.map { it.id },
        )
    }

    @Test
    fun overallSpread_and_formatSpreadLabel_cover_all_consensus_buckets() {
        assertNull(RatingAverages.overallSpread(emptyList()))
        assertNull(RatingAverages.overallSpread(overalls(null, null)))
        assertNull(RatingAverages.formatSpreadLabel(overalls(null)))

        assertEquals(8 to 8, RatingAverages.overallSpread(overalls(8)))
        assertEquals("Overall 8", RatingAverages.formatSpreadLabel(overalls(8)))

        assertEquals(9 to 9, RatingAverages.overallSpread(overalls(9, 9, null)))
        assertEquals("9\u20139 (Unanimous)", RatingAverages.formatSpreadLabel(overalls(9, 9)))

        assertEquals(8 to 9, RatingAverages.overallSpread(overalls(8, 9, 9)))
        assertEquals("8\u20139 (Tight)", RatingAverages.formatSpreadLabel(overalls(8, 9, 9)))

        assertEquals(6 to 9, RatingAverages.overallSpread(overalls(6, 8, 9)))
        assertEquals("6\u20139 (Split)", RatingAverages.formatSpreadLabel(overalls(6, 8, 9)))
    }
}
package app.cupnlog

import app.cupnlog.data.CupColors
import app.cupnlog.data.CuppingDraft
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.test.Test

/** Regression guard: an 8-cup plan must have 8 coffee entries and colours. */
class CupColorsTest {

    private val maxCups = CuppingDraft.MAX_CUPS

    @Test
    fun palette_has_8_entries_matching_MAX_CUPS() {
        assertEquals(8, maxCups)
        assertEquals(maxCups, CupColors.palette.size)
        assertTrue(CupColors.palette.toSet().size == CupColors.palette.size, "Palette colours must be distinct")
    }

    @Test
    fun eight_cup_plan_has_8_coffees() {
        val plan = CuppingDraft(cupCount = maxCups).toPlan()
        assertEquals(maxCups, plan.coffees.size)
        assertEquals(
            CupColors.palette.take(maxCups).toSet(),
            plan.coffees.map { it.colorArgb }.toSet(),
        )
    }

    @Test
    fun default_coffees_default_to_full_palette() {
        assertEquals(maxCups, CupColors.defaultCoffees().size)
        assertEquals(maxCups, CuppingDraft().coffees.size)
    }

    @Test
    fun default_coffees_carry_sequential_number_labels() {
        val coffees = CupColors.defaultCoffees(4)
        assertEquals(listOf("1", "2", "3", "4"), coffees.map { it.label })
    }

    @Test
    fun acme_glaze_palette_includes_dolphin_grey_and_names() {
        assertEquals(0xFF737B82L, CupColors.palette.first())
        assertEquals("Dolphin Grey", CupColors.glazeName(0xFF737B82L))
        assertEquals("Rata Red", CupColors.glazeName(0xFFC83E37L))
        assertEquals("Cascara", CupColors.glazeName(0xFFD67124L))
        assertEquals("Honey", CupColors.glazeName(0xFFC9971CL))
        assertEquals("Feijoa Green", CupColors.glazeName(0xFF3D8050L))
        assertEquals("Kokako Teal", CupColors.glazeName(0xFF257D7BL))
        assertEquals("Weka Blue", CupColors.glazeName(0xFF3568ADL))
        assertEquals("Plum", CupColors.glazeName(0xFF844D99L))
        assertEquals("Custom", CupColors.glazeName(0xFF000000L))
    }

    @Test
    fun default_draft_starts_with_two_cups() {
        assertEquals(2, CuppingDraft.DEFAULT_CUP_COUNT)
        assertEquals(2, CuppingDraft().cupCount)
        assertEquals(2, CuppingDraft().toPlan().coffees.size)
    }
}

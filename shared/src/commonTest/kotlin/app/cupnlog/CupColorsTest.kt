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
}

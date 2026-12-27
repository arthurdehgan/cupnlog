package app.cupnlog

import app.cupnlog.data.CoffeeEntry
import app.cupnlog.data.CuppingPlan
import app.cupnlog.data.SavedSession
import app.cupnlog.data.blindDoneInstruction
import app.cupnlog.data.blindedByPosition
import app.cupnlog.data.isBlindHidden
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.test.Test

/** Blind redaction helpers: visible identity is position only, never any metadata. */
class BlindRedactionTest {

    @Test
    fun blind_display_shows_positions_only() {
        val coffees = listOf(
            CoffeeEntry(name = "Ethiopia", roaster = "Onyx", label = "7", colorArgb = 0xFFFF5252L),
            CoffeeEntry(name = "", roaster = "La Cabra", label = "2", colorArgb = 0xFF43A047L),
            CoffeeEntry(name = "Kenya", roaster = "Tim Wendelboe", label = "", colorArgb = 0xFF42A5F5L),
        )
        val blind = coffees.blindedByPosition()
        assertEquals(listOf("Cup 1", "Cup 2", "Cup 3"), blind.map { it.label })
        assertTrue(blind.none { it.label.contains("Onyx") || it.label.contains("La Cabra") })
    }

    @Test
    fun isBlindHidden_tracks_blind_and_reveal_state() {
        val plan = CuppingPlan(cupSizeMl = 200, cupCount = 1, coffees = listOf(CoffeeEntry(name = "A", roaster = "R")))
        val visible = SavedSession(id = "1", createdAtMs = 1L, plan = plan, blind = false, revealedAtMs = null)
        val hidden = SavedSession(id = "2", createdAtMs = 2L, plan = plan.copy(blind = true), blind = true, revealedAtMs = null)
        val revealed = hidden.copy(id = "3", revealedAtMs = 10L)

        assertFalse(visible.isBlindHidden)
        assertTrue(hidden.isBlindHidden)
        assertFalse(revealed.isBlindHidden)
    }

    @Test
    fun blind_display_is_empty_for_empty_plans() {
        assertEquals(emptyList<String>(), emptyList<CoffeeEntry>().blindedByPosition().map { it.label })
    }

    @Test
    fun blind_done_instruction_never_mentions_colours_numbers_or_names() {
        for (count in listOf(1, 4, 8)) {
            val text = blindDoneInstruction(count)
            assertEquals(false, text.contains("colour"))
            assertEquals(false, text.contains("color"))
            assertEquals(false, text.contains("number"))
            assertEquals(false, text.contains("Unnamed"))
        }
        assertEquals(false, blindDoneInstruction(1).contains("cups"))
        assertEquals(true, blindDoneInstruction(4).contains("1–4"))
    }
}


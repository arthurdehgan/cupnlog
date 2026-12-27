package app.cupnlog

import app.cupnlog.data.CoffeeEntry
import app.cupnlog.data.CoffeeIdentityKey
import app.cupnlog.data.CoffeeLibrary
import app.cupnlog.data.CoffeeLibrarySort
import app.cupnlog.data.CoffeeRatingScope
import app.cupnlog.data.CupColors
import app.cupnlog.data.CupRating
import app.cupnlog.data.CuppingPlan
import app.cupnlog.data.RatingField
import app.cupnlog.data.SavedSession
import app.cupnlog.data.SessionOrigin
import app.cupnlog.data.SessionStatus
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class CoffeeLibraryTest {

    private fun session(
        id: String,
        createdAtMs: Long,
        coffees: List<CoffeeEntry>,
        ratings: List<CupRating> = emptyList(),
        status: SessionStatus = SessionStatus.DONE,
        blind: Boolean = false,
        revealedAtMs: Long? = null,
        origin: SessionOrigin = SessionOrigin.OWN,
        sessionName: String = "",
    ) = SavedSession(
        id = id,
        createdAtMs = createdAtMs,
        plan = CuppingPlan(
            cupSizeMl = 200,
            cupCount = coffees.size,
            coffees = coffees,
            sessionName = sessionName,
            blind = blind,
        ),
        status = status,
        blind = blind,
        revealedAtMs = revealedAtMs,
        origin = origin,
        ratings = ratings,
    )

    @Test
    fun normalizes_groups_and_merges_blank_roaster_into_roaster_version() {
        val legacyOlder = session(
            id = "s1",
            createdAtMs = 100L,
            coffees = listOf(
                CoffeeEntry(name = "  ethiopia   guji ", roaster = "", label = "1", colorArgb = CupColors.palette[0]),
                CoffeeEntry(name = "   ", roaster = "Onyx", label = "2", colorArgb = CupColors.palette[1]),
            ),
            ratings = listOf(CupRating(cup = 0, raterId = "me", overall = 8)),
        )
        val newerWithRoaster = session(
            id = "s2",
            createdAtMs = 200L,
            coffees = listOf(
                CoffeeEntry(name = "Ethiopia Guji", roaster = "Onyx", label = "1", colorArgb = CupColors.palette[2]),
            ),
            ratings = listOf(CupRating(cup = 0, raterId = "me", overall = 9)),
        )

        val entries = CoffeeLibrary.buildDirectory(listOf(legacyOlder, newerWithRoaster), myId = "me")
        assertEquals(1, entries.size)
        val guji = entries.single()
        assertEquals(CoffeeIdentityKey("ethiopia guji", "onyx"), guji.key)
        assertEquals("Ethiopia Guji", guji.name)
        assertEquals("Onyx", guji.roaster)
        assertEquals(CupColors.palette[2], guji.lastColorArgb)
        assertEquals(2, guji.cuppedCount)
        assertEquals(listOf("s2", "s1"), guji.occurrences.map { it.sessionId })
        assertEquals(8.5, guji.averageOverall(CoffeeRatingScope.MINE))
    }

    @Test
    fun roaster_prevails_even_when_blank_roaster_session_is_newer() {
        val withRoasterOlder = session(
            id = "s1",
            createdAtMs = 100L,
            coffees = listOf(CoffeeEntry(name = "Kenya Nyeri", roaster = "La Cabra", label = "1")),
        )
        val withoutRoasterNewer = session(
            id = "s2",
            createdAtMs = 300L,
            coffees = listOf(CoffeeEntry(name = "Kenya Nyeri", roaster = "", label = "1")),
        )

        val dir = CoffeeLibrary.buildDirectory(listOf(withRoasterOlder, withoutRoasterNewer), myId = "me")
        assertEquals(1, dir.size)
        assertEquals("La Cabra", dir.single().roaster)
        assertEquals(2, dir.single().cuppedCount)

        val suggestions = CoffeeLibrary.buildPickerSuggestions(listOf(withRoasterOlder, withoutRoasterNewer), myId = "me")
        assertEquals(1, suggestions.size)
        assertEquals("La Cabra", suggestions.single().roaster)
    }

    @Test
    fun distinct_roasters_for_same_coffee_name_stay_separate() {
        val onyx = session(
            id = "s1",
            createdAtMs = 100L,
            coffees = listOf(CoffeeEntry(name = "Ethiopia Guji", roaster = "Onyx", label = "1")),
        )
        val laCabra = session(
            id = "s2",
            createdAtMs = 200L,
            coffees = listOf(CoffeeEntry(name = "Ethiopia Guji", roaster = "La Cabra", label = "1")),
        )

        val dir = CoffeeLibrary.buildDirectory(listOf(onyx, laCabra), myId = "me")
        assertEquals(2, dir.size)
        assertEquals(listOf("La Cabra", "Onyx"), dir.map { it.roaster })
    }

    @Test
    fun blind_unrevealed_and_planned_sessions_follow_visibility_rules() {
        val blindHiddenDone = session(
            id = "b1",
            createdAtMs = 100L,
            coffees = listOf(CoffeeEntry(name = "Secret Lot", roaster = "Secret Roaster", label = "1")),
            blind = true,
            revealedAtMs = null,
        )
        val blindHiddenJoined = session(
            id = "b2",
            createdAtMs = 150L,
            coffees = listOf(CoffeeEntry(name = "Joined Secret", roaster = "Hidden Roaster", label = "1")),
            blind = true,
            revealedAtMs = null,
            origin = SessionOrigin.JOINED,
        )
        val blindHiddenPlanned = session(
            id = "b3",
            createdAtMs = 200L,
            coffees = listOf(CoffeeEntry(name = "Planned Secret", roaster = "Hidden Plan Roaster", label = "1")),
            status = SessionStatus.PLANNED,
            blind = true,
            revealedAtMs = null,
        )
        val visiblePlanned = session(
            id = "p1",
            createdAtMs = 250L,
            coffees = listOf(CoffeeEntry(name = "Planned Visible", roaster = "Tim Wendelboe", label = "1")),
            status = SessionStatus.PLANNED,
        )
        val blindRevealedDone = session(
            id = "r1",
            createdAtMs = 300L,
            coffees = listOf(CoffeeEntry(name = "Revealed Lot", roaster = "Sey", label = "1")),
            blind = true,
            revealedAtMs = 350L,
        )

        val all = listOf(blindHiddenDone, blindHiddenJoined, blindHiddenPlanned, visiblePlanned, blindRevealedDone)

        val dir = CoffeeLibrary.buildDirectory(all, myId = "me")
        assertEquals(listOf("Revealed Lot"), dir.map { it.name })

        val suggestions = CoffeeLibrary.buildPickerSuggestions(all, myId = "me")
        assertEquals(listOf("Revealed Lot", "Planned Visible"), suggestions.map { it.name })

        val roasters = CoffeeLibrary.knownRoasters(all)
        assertEquals(listOf("Sey", "Tim Wendelboe"), roasters)
    }

    @Test
    fun averages_use_exact_integer_math_and_fallback_from_mine_to_all() {
        val s1 = session(
            id = "s1",
            createdAtMs = 100L,
            coffees = listOf(
                CoffeeEntry(name = "Colombia Pink Bourbon", roaster = "Sey", label = "1"),
                CoffeeEntry(name = "Peru Gesha", roaster = "Sey", label = "2"),
            ),
            ratings = listOf(
                CupRating(cup = 0, raterId = "me", aroma = 7, flavor = 8, overall = 7),
                CupRating(cup = 0, raterId = "guest1", aroma = 8, flavor = 9, overall = 8),
                CupRating(cup = 1, raterId = "guest1", overall = 9),
                CupRating(cup = 1, raterId = "guest2", overall = 8),
            ),
        )
        val s2 = session(
            id = "s2",
            createdAtMs = 200L,
            coffees = listOf(
                CoffeeEntry(name = "Colombia Pink Bourbon", roaster = "Sey", label = "1"),
            ),
            ratings = listOf(
                CupRating(cup = 0, raterId = "me", aroma = 8, overall = 8),
                CupRating(cup = 0, raterId = "guest1", aroma = 9),
            ),
        )

        val dir = CoffeeLibrary.buildDirectory(listOf(s1, s2), myId = "me")
        val bourbon = dir.first { it.name == "Colombia Pink Bourbon" }
        assertEquals(7.5, bourbon.averageOverall(CoffeeRatingScope.MINE))
        assertEquals(7.67, bourbon.averageOverall(CoffeeRatingScope.ALL)) // (7 + 8 + 8) / 3 = 7.666... -> 7.67
        assertEquals(7.5, bourbon.displayOverallAverage())
        assertEquals(8.0, bourbon.averageField(RatingField.AROMA, CoffeeRatingScope.ALL))
        assertEquals(CoffeeRatingScope.MINE, bourbon.defaultScope)

        val gesha = dir.first { it.name == "Peru Gesha" }
        assertNull(gesha.averageOverall(CoffeeRatingScope.MINE))
        assertEquals(8.5, gesha.averageOverall(CoffeeRatingScope.ALL))
        assertEquals(8.5, gesha.displayOverallAverage())
        assertEquals(CoffeeRatingScope.ALL, gesha.defaultScope)
    }

    @Test
    fun filters_by_query_descriptor_roaster_ratedOnly_and_sorts() {
        val s1 = session(
            id = "s1",
            createdAtMs = 100L,
            coffees = listOf(
                CoffeeEntry(name = "Ethiopia Worka", roaster = "Onyx", label = "1"),
                CoffeeEntry(name = "Brazil Mogiana", roaster = "La Cabra", label = "2"),
            ),
            ratings = listOf(
                CupRating(
                    cup = 0,
                    raterId = "me",
                    overall = 9,
                    descriptors = mapOf(RatingField.FLAVOR to listOf("fw_blueberry")),
                ),
            ),
        )
        val s2 = session(
            id = "s2",
            createdAtMs = 200L,
            coffees = listOf(
                CoffeeEntry(name = "Brazil Mogiana", roaster = "La Cabra", label = "1"),
            ),
            ratings = listOf(
                CupRating(cup = 0, raterId = "me", overall = 7),
            ),
        )
        val s3 = session(
            id = "s3",
            createdAtMs = 300L,
            coffees = listOf(
                CoffeeEntry(name = "Unrated Lot", roaster = "Onyx", label = "1"),
            ),
        )

        val dir = CoffeeLibrary.buildDirectory(listOf(s1, s2, s3), myId = "me")

        assertEquals(
            listOf("Ethiopia Worka"),
            CoffeeLibrary.filterAndSort(dir, query = "blueberry").map { it.name },
        )
        assertEquals(
            listOf("Unrated Lot", "Ethiopia Worka"),
            CoffeeLibrary.filterAndSort(dir, roasterFilter = "onyx").map { it.name },
        )
        assertEquals(
            listOf("Ethiopia Worka", "Brazil Mogiana"),
            CoffeeLibrary.filterAndSort(dir, ratedOnly = true, sort = CoffeeLibrarySort.HIGHEST_RATED).map { it.name },
        )
        assertEquals(
            listOf("Brazil Mogiana", "Ethiopia Worka", "Unrated Lot"),
            CoffeeLibrary.filterAndSort(dir, sort = CoffeeLibrarySort.MOST_CUPPED).map { it.name },
        )
        assertEquals(
            listOf("Brazil Mogiana", "Ethiopia Worka", "Unrated Lot"),
            CoffeeLibrary.filterAndSort(dir, sort = CoffeeLibrarySort.NAME_AZ).map { it.name },
        )
    }
}

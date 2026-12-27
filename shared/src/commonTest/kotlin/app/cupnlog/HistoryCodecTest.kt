package app.cupnlog

import app.cupnlog.data.CoffeeEntry
import app.cupnlog.data.CupRating
import app.cupnlog.data.HistoryCodec
import app.cupnlog.data.RatingField
import app.cupnlog.data.SavedSession
import app.cupnlog.data.SensoryLexicon
import app.cupnlog.data.SessionOrigin
import app.cupnlog.data.SessionStatus
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.test.Test

/**
 * Tests for the persisted-history codec: legacy tolerance, tolerant decode
 * granularity, and the phase-0 optional-field schema round-trip.
 */
class HistoryCodecTest {

    // Legacy row shape: only the original fields, no status/blind/ratings keys.
    private val legacyJson =
        """[{"id":"legacy-1","createdAt":1700000000000,"cupSizeMl":150,"cupCount":4,
           "coffees":[{"name":"Ethiopia","number":1,"color":-1614531}]}]"""

    @Test
    fun legacy_rows_decode_as_done_own_visible() {
        val sessions = HistoryCodec.decode(legacyJson)
        assertEquals(1, sessions.size)
        val session = sessions.first()
        assertEquals(SessionStatus.DONE, session.status)
        assertEquals(SessionOrigin.OWN, session.origin)
        assertEquals(false, session.blind)
        assertNull(session.revealedAtMs)
        assertEquals("", session.sessionRef)
        assertEquals("", session.hostName)
        assertTrue(session.ratings.isEmpty())
        assertEquals(150, session.plan.cupSizeMl)
        assertEquals(4, session.plan.cupCount)
    }

    @Test
    fun legacy_number_coffees_decode_their_number_as_the_label() {
        val session = HistoryCodec.decode(legacyJson).single()
        assertEquals("1", session.plan.coffees.single().label)
    }

    @Test
    fun legacy_rows_survive_a_round_trip_unchanged() {
        val decoded = HistoryCodec.decode(legacyJson)
        val encoded = HistoryCodec.encode(decoded)
        // Defaults are omitted, so re-encoded legacy rows keep the legacy shape.
        assertTrue(encoded.contains("id\":\"legacy-1"))
        assertTrue(!encoded.contains("status"))
        val redecoded = HistoryCodec.decode(encoded)
        assertEquals(decoded, redecoded)
    }

    @Test
    fun optional_fields_round_trip() {
        val session = SavedSession(
            id = "abc",
            createdAtMs = 1_700_000_000_000,
            plan = app.cupnlog.data.CuppingPlan(
                cupSizeMl = 200,
                cupCount = 2,
                coffees = listOf(
                    CoffeeEntry(name = "Kenya", roaster = "Onyx", label = "3", colorArgb = 0xFF123456L),
                    CoffeeEntry(),
                ),
                blind = true,
            ),
            status = SessionStatus.PLANNED,
            blind = true,
            revealedAtMs = 1_700_000_001_000,
            origin = SessionOrigin.JOINED,
            hostName = "Host",
            sessionRef = "host-session-id",
            ratings = listOf(
                CupRating(
                    cup = 0,
                    raterId = "r1",
                    rater = "Arthur",
                    dryAroma = 7,
                    aroma = 8,
                    flavor = 7,
                    acidity = 6,
                    sweetness = 5,
                    mouthfeel = 4,
                    aftertaste = 3,
                    overall = 9,
                    descriptors = mapOf(
                        RatingField.DRY_AROMA to listOf("fw_jasmine"),
                        RatingField.AROMA to listOf("fw_berry", "fw_blueberry"),
                        RatingField.FLAVOR to listOf("fw_orange", "fw_dark_choc"),
                        RatingField.MOUTHFEEL to listOf("mf_smooth", "mf_silky"),
                        RatingField.AFTERTASTE to listOf("at_clean", "at_lingering"),
                        RatingField.ACIDITY to listOf("ac_sweet_juicy", "ac_citric"),
                        RatingField.SWEETNESS to listOf("sw_honey"),
                    ),
                ),
                CupRating(cup = 1, raterId = "r2"),
            ),
        )
        val redecoded = HistoryCodec.decode(HistoryCodec.encode(listOf(session))).single()
        assertEquals(session, redecoded)
    }

    @Test
    fun defaults_are_not_written_into_the_json() {
        val plain = SavedSession(
            id = "x",
            createdAtMs = 1L,
            plan = app.cupnlog.data.CuppingPlan(cupSizeMl = 150, cupCount = 1, coffees = emptyList()),
        )
        val encoded = HistoryCodec.encode(listOf(plain))
        // Planned/blind/joined/ratings keys only appear when they carry a value.
        assertTrue(!encoded.contains("status"))
        assertTrue(!encoded.contains("blind"))
        assertTrue(!encoded.contains("origin"))
        assertTrue(!encoded.contains("ratings"))
        assertTrue(!encoded.contains("pinned"))
    }

    @Test
    fun pinned_flag_round_trips_and_defaults_false_for_legacy() {
        val legacy = HistoryCodec.decode(legacyJson).single()
        assertEquals(false, legacy.pinned)

        val pinned = SavedSession(
            id = "pin-1",
            createdAtMs = 10L,
            plan = app.cupnlog.data.CuppingPlan(cupSizeMl = 200, cupCount = 2, coffees = emptyList()),
            status = SessionStatus.PLANNED,
            pinned = true,
        )
        val encoded = HistoryCodec.encode(listOf(pinned))
        assertTrue(encoded.contains("\"pinned\":true"))
        val decoded = HistoryCodec.decode(encoded).single()
        assertTrue(decoded.pinned)
    }

    @Test
    fun malformed_rating_skips_the_rating_not_the_session() {
        val json =
            """[{"id":"a","createdAt":1,"cupSizeMl":150,"cupCount":2,"coffees":[],
               "ratings":[
                 {"cup":0,"raterId":"r1","aroma":8},
                 {"cup":0,"aroma":"not-a-rater-id"},
                 {"not":"even a raterId"}
               ]}]"""
        val sessions = HistoryCodec.decode(json)
        assertEquals(1, sessions.size)
        assertEquals(1, sessions.first().ratings.size)
        assertEquals("r1", sessions.first().ratings.first().raterId)
    }

    @Test
    fun malformed_coffee_entry_skips_the_entry_not_the_session() {
        // The malformed entry is valid JSON but not an object, so only the array
        // level stays well-formed and the other entries decode.
        val json =
            """[{"id":"a","createdAt":1,"cupSizeMl":150,"cupCount":2,
               "coffees":[{"name":"Ok","number":1,"color":1},"oops"]}]"""
        val sessions = HistoryCodec.decode(json)
        assertEquals(1, sessions.size)
        assertEquals(1, sessions.first().plan.coffees.size)
        assertEquals("Ok", sessions.first().plan.coffees.first().name)
    }

    @Test
    fun malformed_records_are_dropped_individually() {
        // A non-object element is skipped as well as one missing required fields.
        val json =
            """[{"id":"good","createdAt":1,"cupSizeMl":150,"cupCount":1,"coffees":[]},
               {"id":"no-size"},
               "just a string"]"""
        val sessions = HistoryCodec.decode(json)
        assertEquals(1, sessions.size)
        assertEquals("good", sessions.first().id)
    }

    @Test
    fun records_without_required_fields_are_dropped() {
        val noId = """[{"createdAt":1,"cupSizeMl":150,"cupCount":1,"coffees":[]}]"""
        assertTrue(HistoryCodec.decode(noId).isEmpty())
        val noSize = """[{"id":"x","createdAt":1,"coffees":[]}]"""
        assertTrue(HistoryCodec.decode(noSize).isEmpty())
    }

    @Test
    fun absent_zero_revealedAt_decodes_as_not_revealed() {
        val json =
            """[{"id":"a","createdAt":1,"cupSizeMl":150,"cupCount":1,"coffees":[]},
               {"id":"b","createdAt":2,"cupSizeMl":150,"cupCount":1,"coffees":[],"blind":true,"revealedAt":0},
               {"id":"c","createdAt":3,"cupSizeMl":150,"cupCount":1,"coffees":[],"blind":true,"revealedAt":5}]"""
        val sessions = HistoryCodec.decode(json)
        assertNull(sessions.first { it.id == "a" }.revealedAtMs)
        assertNull(sessions.first { it.id == "b" }.revealedAtMs)
        assertEquals(5L, sessions.first { it.id == "c" }.revealedAtMs)
    }

    @Test
    fun sessions_are_returned_newest_first() {
        val json =
            """[{"id":"old","createdAt":1,"cupSizeMl":150,"cupCount":1,"coffees":[]},
               {"id":"new","createdAt":2,"cupSizeMl":150,"cupCount":1,"coffees":[]}]"""
        assertEquals("new", HistoryCodec.decode(json).first().id)
    }

    @Test
    fun legacy_notes_key_is_ignored_and_invalid_descriptors_are_sanitized() {
        val manyWheelIds = SensoryLexicon.flavorWheelFamilies
            .flatMap { it.subcategories }
            .flatMap { it.notes }
            .take(15)
            .joinToString(",") { "\"${it.id}\"" }
        val json =
            """[{"id":"a","createdAt":1,"cupSizeMl":150,"cupCount":1,"coffees":[],
               "ratings":[{"cup":0,"raterId":"r1","aroma":8,"notes":"legacy note",
               "descriptors":{
                 "f":[$manyWheelIds],
                 "ar":["fw_jasmine","fw_jasmine","mf_smooth","bogus",123],
                 "m":["mf_smooth","fw_fruity"],
                 "o":["fw_fruity"],
                 "unknown":["fw_fruity"]
               }}]}]"""
        val rating = HistoryCodec.decode(json).single().ratings.single()
        assertEquals(8, rating.aroma)
        assertEquals(SensoryLexicon.MAX_DESCRIPTORS_PER_FIELD, rating.descriptors[RatingField.FLAVOR]?.size)
        assertEquals(listOf("fw_jasmine"), rating.descriptors[RatingField.AROMA])
        assertEquals(listOf("mf_smooth"), rating.descriptors[RatingField.MOUTHFEEL])
        assertNull(rating.descriptors[RatingField.OVERALL])
    }

    @Test
    fun degenerate_inputs_decode_to_empty_history() {
        assertTrue(HistoryCodec.decode(null).isEmpty())
        assertTrue(HistoryCodec.decode("").isEmpty())
        assertTrue(HistoryCodec.decode("   ").isEmpty())
        assertTrue(HistoryCodec.decode("not json at all").isEmpty())
        assertEquals(emptyList(), HistoryCodec.decodeOrNull(null))
        assertEquals(emptyList(), HistoryCodec.decodeOrNull("   "))
        assertNull(HistoryCodec.decodeOrNull("not json at all"))
        assertNull(HistoryCodec.decodeOrNull("""{"not":"an array"}"""))
    }

    @Test
    fun json_null_strings_decode_as_empty_not_literal_null() {
        val json =
            """[{"id":"n1","createdAt":1,"cupSizeMl":200,"cupCount":1,
               "sessionName":null,"hostName":null,"sessionRef":null,
               "coffees":[{"name":null,"label":null,"color":1}],
               "ratings":[{"cup":0,"raterId":"r1","rater":null,"aroma":8}]}]"""
        val session = HistoryCodec.decode(json).single()
        assertEquals("", session.plan.sessionName)
        assertEquals("", session.hostName)
        assertEquals("", session.sessionRef)
        assertEquals("", session.plan.coffees.single().name)
        assertEquals("", session.plan.coffees.single().label)
        assertEquals("", session.ratings.single().rater)
    }

    @Test
    fun out_of_range_scores_and_bounds_are_clamped_or_rejected() {
        val badBounds =
            """[{"id":"small","createdAt":1,"cupSizeMl":50,"cupCount":1,"coffees":[]},
               {"id":"big","createdAt":2,"cupSizeMl":500,"cupCount":1,"coffees":[]},
               {"id":"tooMany","createdAt":3,"cupSizeMl":200,"cupCount":9,"coffees":[]},
               {"id":"ok","createdAt":4,"cupSizeMl":200,"cupCount":1,"coffees":[],
                "ratings":[{"cup":0,"raterId":"r1","aroma":0,"flavor":11,"overall":8}]}]"""
        val session = HistoryCodec.decode(badBounds).single()
        assertEquals("ok", session.id)
        val rating = session.ratings.single()
        assertNull(rating.aroma)
        assertNull(rating.flavor)
        assertEquals(8, rating.overall)
    }

    @Test
    fun roaster_round_trips_omits_blank_and_caps_length() {
        val blank = SavedSession(
            id = "r-blank",
            createdAtMs = 1L,
            plan = app.cupnlog.data.CuppingPlan(
                cupSizeMl = 200,
                cupCount = 1,
                coffees = listOf(CoffeeEntry(name = "Ethiopia", roaster = "   ", label = "1")),
            ),
        )
        val blankEncoded = HistoryCodec.encode(listOf(blank))
        assertTrue(!blankEncoded.contains("\"roaster\""))
        assertEquals("", HistoryCodec.decode(blankEncoded).single().plan.coffees.single().roaster)

        val longRoaster = "R".repeat(CoffeeEntry.MAX_ROASTER_LENGTH + 15)
        val withRoaster = SavedSession(
            id = "r-long",
            createdAtMs = 2L,
            plan = app.cupnlog.data.CuppingPlan(
                cupSizeMl = 200,
                cupCount = 1,
                coffees = listOf(CoffeeEntry(name = "Ethiopia", roaster = "  $longRoaster  ", label = "1")),
            ),
        )
        val decoded = HistoryCodec.decode(HistoryCodec.encode(listOf(withRoaster))).single()
        assertEquals("R".repeat(CoffeeEntry.MAX_ROASTER_LENGTH), decoded.plan.coffees.single().roaster)

        val nullJson = """[{"id":"r-null","createdAt":3,"cupSizeMl":200,"cupCount":1,
            "coffees":[{"name":"Kenya","roaster":null,"label":"1","color":1}]}]"""
        assertEquals("", HistoryCodec.decode(nullJson).single().plan.coffees.single().roaster)
    }

    @Test
    fun planned_setups_are_preserved_when_history_exceeds_cap() {
        val planned = SavedSession(
            id = "planned-old",
            createdAtMs = 1L,
            plan = app.cupnlog.data.CuppingPlan(cupSizeMl = 200, cupCount = 2, coffees = emptyList()),
            status = SessionStatus.PLANNED,
        )
        val doneSessions = (1..205).map { idx ->
            SavedSession(
                id = "done-$idx",
                createdAtMs = 1000L + idx,
                plan = app.cupnlog.data.CuppingPlan(cupSizeMl = 200, cupCount = 2, coffees = emptyList()),
                status = SessionStatus.DONE,
            )
        }
        val decoded = HistoryCodec.decode(HistoryCodec.encode(doneSessions + planned))
        assertEquals(200, decoded.size)
        assertTrue(decoded.any { it.id == "planned-old" })
    }
}

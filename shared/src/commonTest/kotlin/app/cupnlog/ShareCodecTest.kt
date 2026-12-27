package app.cupnlog

import app.cupnlog.data.CoffeeEntry
import app.cupnlog.data.CupColors
import app.cupnlog.data.CuppingPlan
import app.cupnlog.data.CupRating
import app.cupnlog.data.RatingField
import app.cupnlog.data.SavedSession
import app.cupnlog.data.SensoryLexicon
import app.cupnlog.data.SessionOrigin
import app.cupnlog.data.SessionStatus
import app.cupnlog.data.ShareCodec
import app.cupnlog.data.ShareCodec.DecodeResult
import app.cupnlog.data.ShareCodec.ShareError
import app.cupnlog.data.ShareCodec.SharedSetup
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.test.Test
import app.cupnlog.data.PayloadTooLargeException
import app.cupnlog.data.zlibDeflate
import app.cupnlog.data.zlibInflateCapped
import kotlin.test.assertFailsWith
import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi

/**
 * Common tests for the QR share codec (phase 3): round-trips, the three
 * accepted entry forms, strict validation, blind-payload privacy and the
 * decompression-bomb cap. Runs on Android host tests and iOS test targets.
 */
class ShareCodecTest {

    // ------------------------------------------------------------------
    // Fixtures
    // ------------------------------------------------------------------

    private val coffees = listOf(
        CoffeeEntry(name = "Ethiopia", roaster = "Onyx", label = "1", colorArgb = 0xFFFF5252L),
        CoffeeEntry(name = "", label = "2", colorArgb = 0xFFFF9800L),
        CoffeeEntry(name = "Kenya AA", roaster = "La Cabra", label = "", colorArgb = 0xFF43A047L),
    )

    private fun session(
        blind: Boolean = false,
        cupCount: Int = 3,
        sessionName: String = "Sunday cupping",
        coffees: List<CoffeeEntry> = this.coffees,
    ) = SavedSession(
        id = "11111111-2222-3333-4444-555555555555",
        createdAtMs = 1_700_000_000_000,
        plan = CuppingPlan(
            cupSizeMl = 150,
            cupCount = cupCount,
            coffees = coffees.take(cupCount),
            sessionName = sessionName,
            blind = blind,
        ),
        status = SessionStatus.PLANNED,
        blind = blind,
    )

    /** Compresses + base64url-encodes like [ShareCodec], for crafted payloads. */
    @OptIn(ExperimentalEncodingApi::class)
    private fun payload(json: String): String =
        Base64.UrlSafe.encode(zlibDeflate(json.encodeToByteArray())).trimEnd('=')

    private fun decodeError(input: String): ShareError =
        (ShareCodec.decode(input) as DecodeResult.Failure).error

    private fun decodeSetup(input: String): SharedSetup =
        (ShareCodec.decode(input) as DecodeResult.Setup).setup

    private fun encoded(session: SavedSession, hostName: String = "Arthur") =
        ShareCodec.encodeSetup(session, hostName)

    // ------------------------------------------------------------------
    // Round-trips
    // ------------------------------------------------------------------

    @Test
    fun fullSetup_roundTrips() {
        val encode = encoded(session())
        val decoded = decodeSetup(encode.url)
        assertEquals("11111111-2222-3333-4444-555555555555", decoded.hostSessionId)
        assertEquals("Arthur", decoded.hostName)
        assertEquals("Sunday cupping", decoded.sessionName)
        assertEquals(150, decoded.cupSizeMl)
        assertEquals(3, decoded.cupCount)
        assertFalse(decoded.blind)
        assertEquals(coffees, decoded.coffees)
    }

    @Test
    fun fullSetup_urlMatchesAppLinkShape() {
        val encode = encoded(session())
        assertTrue(encode.url.startsWith("https://arthurdehgan.github.io/cupnlog/cofcup/i?v=1&d="))
        assertTrue(encode.fitsQr)
        // The bare code shown under the QR is exactly the URL's d= payload.
        assertEquals(encode.url.substringAfter("d="), encode.code)
    }

    @Test
    fun blankNameAndHost_dropped() {
        val decoded = decodeSetup(
            encoded(session(sessionName = ""), hostName = "").url,
        )
        assertEquals("", decoded.sessionName)
        assertEquals("", decoded.hostName)
    }

    @Test
    fun eightCups_fitInQrGuard() {
        val encode = encoded(session(cupCount = 8, coffees = CupColors.defaultCoffees(8)))
        assertTrue(encode.fitsQr)
        assertTrue(encode.url.length <= ShareCodec.QR_SAFE_URL_CHARS)
        assertEquals(8, decodeSetup(encode.url).coffees.size)
    }

    // ------------------------------------------------------------------
    // Entry-form equivalence
    // ------------------------------------------------------------------

    @Test
    fun threeEntryForms_decodeIdentically() {
        val encode = encoded(session())
        val expected = decodeSetup(encode.url)
        assertEquals(
            expected,
            decodeSetup("cofcup://import?v=1&d=${encode.code}"),
        )
        assertEquals(expected, decodeSetup(encode.code))
        // A "d=" prefix on the pasted code also works.
        assertEquals(expected, decodeSetup("d=${encode.code}"))
    }

    @Test
    fun foreignHost_rejected() {
        val code = encoded(session()).code
        assertEquals(
            ShareError.NOT_A_COFCUP_CODE,
            decodeError("https://example.com/cupnlog/cofcup/i?v=1&d=$code"),
        )
    }

    @Test
    fun wrongPath_rejected() {
        val code = encoded(session()).code
        assertEquals(
            ShareError.NOT_A_COFCUP_CODE,
            decodeError("https://arthurdehgan.github.io/other/cofcup/i?v=1&d=$code"),
        )
    }

    @Test
    fun nonCofCupText_rejected() {
        assertEquals(
            ShareError.NOT_A_COFCUP_CODE,
            decodeError("hello, this is not a code"),
        )
        assertEquals(
            ShareError.NOT_A_COFCUP_CODE,
            decodeError(""),
        )
    }

    // ------------------------------------------------------------------
    // Version / kind checks
    // ------------------------------------------------------------------

    @Test
    fun newerVersion_rejected() {
        assertEquals(
            ShareError.UNSUPPORTED_VERSION,
            decodeError(payload("""{"v":2,"kind":"setup","sid":"x","ml":150,"cups":2}""")),
        )
        assertEquals(
            ShareError.UNSUPPORTED_VERSION,
            decodeError(payload("""{"kind":"setup","sid":"x","ml":150,"cups":2}""")),
        )
    }

    @Test
    fun unknownKind_rejected() {
        // A kind CofCup doesn't know is refused; "ratings" / "group_results"
        // are valid phase-4 kinds and are covered by their own tests.
        assertEquals(
            ShareError.UNKNOWN_KIND,
            decodeError(payload("""{"v":1,"kind":"nonsense","sid":"x","ml":150,"cups":2}""")),
        )
    }

    // ------------------------------------------------------------------
    // Payload validation
    // ------------------------------------------------------------------

    @Test
    fun missingOrOversizedSid_rejected() {
        assertEquals(
            ShareError.INVALID_DATA,
            decodeError(payload("""{"v":1,"kind":"setup","ml":150,"cups":2}""")),
        )
        assertEquals(
            ShareError.INVALID_DATA,
            decodeError(payload("""{"v":1,"kind":"setup","sid":"${"x".repeat(65)}","ml":150,"cups":2}""")),
        )
    }

    @Test
    fun outOfRangeCupsAndSize_rejected() {
        assertEquals(
            ShareError.INVALID_DATA,
            decodeError(payload("""{"v":1,"kind":"setup","sid":"x","ml":99,"cups":2}""")),
        )
        assertEquals(
            ShareError.INVALID_DATA,
            decodeError(payload("""{"v":1,"kind":"setup","sid":"x","ml":401,"cups":2}""")),
        )
        assertEquals(
            ShareError.INVALID_DATA,
            decodeError(payload("""{"v":1,"kind":"setup","sid":"x","ml":150,"cups":0}""")),
        )
        assertEquals(
            ShareError.INVALID_DATA,
            decodeError(payload("""{"v":1,"kind":"setup","sid":"x","ml":150,"cups":9}""")),
        )
    }

    @Test
    fun coffeeArrayMismatch_rejected() {
        // Two entries for a three-cup setup, positions must cover 1…N.
        assertEquals(
            ShareError.INVALID_DATA,
            decodeError(
                payload(
                    """{"v":1,"kind":"setup","sid":"x","ml":150,"cups":3,"co":[""" +
                        """{"n":"A","c":1},{"n":"B","c":2}]}""",
                ),
            ),
        )
    }

    @Test
    fun oversizedNameOrLabel_rejected() {
        assertEquals(
            ShareError.INVALID_DATA,
            decodeError(
                payload("""{"v":1,"kind":"setup","sid":"x","ml":150,"cups":1,"co":[{"n":"${"x".repeat(41)}","c":1}]}"""),
            ),
        )
        assertEquals(
            ShareError.INVALID_DATA,
            decodeError(
                payload("""{"v":1,"kind":"setup","sid":"x","ml":150,"cups":1,"co":[{"r":"${"r".repeat(41)}","c":1}]}"""),
            ),
        )
        assertEquals(
            ShareError.INVALID_DATA,
            decodeError(
                payload("""{"v":1,"kind":"setup","sid":"x","ml":150,"cups":1,"co":[{"l":"${"x".repeat(7)}","c":1}]}"""),
            ),
        )
    }

    @Test
    fun colorOutOfRange_rejected() {
        assertEquals(
            ShareError.INVALID_DATA,
            decodeError(
                payload("""{"v":1,"kind":"setup","sid":"x","ml":150,"cups":1,"co":[{"n":"A","c":4294967296}]}"""),
            ),
        )
    }

    // ------------------------------------------------------------------
    // Blind identities (carried, 2026-11-13 decision)
    // ------------------------------------------------------------------

    @Test
    fun blindRoundTrip_carriesIdentities() {
        val encode = encoded(session(blind = true))
        // The blind payload carries the full identities so the joiner's copy
        // can run the same end-of-session identify-by-label as the host; only
        // the row's blind flag (the kind) differs from a full share.
        val decoded = decodeSetup(encode.url)
        assertTrue(decoded.blind)
        assertEquals(3, decoded.cupCount)
        assertEquals(coffees, decoded.coffees)
    }

    @Test
    fun blindPayload_rejectsOnlyStructuralIssues() {
        // Identity data is no longer special-cased for blind: a blind payload
        // fails on the same structural rules as a full one (e.g. array/count
        // mismatch), never because it carries names or colours.
        assertEquals(
            ShareError.INVALID_DATA,
            decodeError(
                payload(
                    """{"v":1,"kind":"blind_setup","sid":"x","ml":150,"cups":2,"co":[""" +
                        """{"n":"Ethiopia","l":"1","c":-1614531},{"n":"Kenya","l":"2","c":-1},{"n":"X","c":-2}]}""",
                ),
            ),
        )
    }

    // ------------------------------------------------------------------
    // Size guards
    // ------------------------------------------------------------------

    @Test
    fun decompressionBomb_rejected() {
        // A tiny compressed payload that inflates past the 64 KB cap.
        val junk = "{\"v\":1,\"kind\":\"setup\",\"junk\":\"${"a".repeat(70_000)}\"}"
        assertEquals(ShareError.TOO_LARGE, decodeError(payload(junk)))
    }

    @Test
    fun damagedCode_rejected() {
        // Truncated base64 → undecodable.
        assertEquals(
            ShareError.MALFORMED,
            decodeError(encoded(session()).code.dropLast(3)),
        )
    }

    @Test
    fun longHostAndName_truncated() {
        val decoded = decodeSetup(
            encoded(session(sessionName = "n".repeat(60)), hostName = "h".repeat(60)).url,
        )
        assertEquals(40, decoded.sessionName.length)
        assertEquals(40, decoded.hostName.length)
    }

    // ------------------------------------------------------------------
    // Phase 4: ratings + group_results
    // ------------------------------------------------------------------

    private val hostId = "11111111-2222-3333-4444-555555555555"

    private fun ratedSession(
        blind: Boolean = false,
        revealed: Boolean = false,
        ratings: List<CupRating>,
    ) = SavedSession(
        id = hostId,
        createdAtMs = 1_700_000_000_000,
        plan = CuppingPlan(
            cupSizeMl = 150,
            cupCount = 3,
            coffees = coffees,
            sessionName = "Sunday cupping",
            blind = blind,
        ),
        status = SessionStatus.DONE,
        blind = blind,
        revealedAtMs = if (revealed) 1_700_000_100_000 else null,
        ratings = ratings,
    )

    private fun sampleRatings(raterId: String, rater: String): List<CupRating> = listOf(
        CupRating(
            cup = 0, raterId = raterId, rater = rater,
            dryAroma = 7, aroma = 8, flavor = 8, acidity = 7, sweetness = 8, mouthfeel = 7,
            aftertaste = 8, overall = 8,
            descriptors = mapOf(
                RatingField.DRY_AROMA to listOf("fw_jasmine"),
                RatingField.AROMA to listOf("fw_black_tea"),
                RatingField.FLAVOR to listOf("fw_blueberry", "fw_dark_choc"),
                RatingField.MOUTHFEEL to listOf("mf_smooth", "mf_silky"),
                RatingField.AFTERTASTE to listOf("at_clean", "at_lingering"),
                RatingField.ACIDITY to listOf("ac_sweet_juicy", "ac_citric"),
                RatingField.SWEETNESS to listOf("sw_honey"),
            ),
        ),
        CupRating(cup = 1, raterId = raterId, rater = rater, overall = 7),
        CupRating(cup = 2, raterId = raterId, rater = rater),
    )

    private fun decodeRatings(input: String): ShareCodec.SharedRatings =
        (ShareCodec.decode(input) as DecodeResult.Ratings).ratings

    private fun decodeGroup(input: String): ShareCodec.SharedGroupResults =
        (ShareCodec.decode(input) as DecodeResult.GroupResults).results

    @Test
    fun ratings_roundTrips() {
        val encode = ShareCodec.encodeRatings(
            ratedSession(ratings = sampleRatings("rater-1", "Arthur")),
            raterId = "rater-1",
            raterName = "Arthur",
        )
        val decoded = decodeRatings(encode.url)
        assertEquals(hostId, decoded.hostSessionId)
        assertEquals("rater-1", decoded.raterId)
        assertEquals("Arthur", decoded.raterName)
        assertEquals(3, decoded.ratings.size)
        assertEquals(0, decoded.ratings[0].cup)
        assertEquals(7, decoded.ratings[0].dryAroma)
        assertEquals(8, decoded.ratings[0].overall)
        assertEquals(
            mapOf(
                RatingField.DRY_AROMA to listOf("fw_jasmine"),
                RatingField.AROMA to listOf("fw_black_tea"),
                RatingField.FLAVOR to listOf("fw_blueberry", "fw_dark_choc"),
                RatingField.MOUTHFEEL to listOf("mf_smooth", "mf_silky"),
                RatingField.AFTERTASTE to listOf("at_clean", "at_lingering"),
                RatingField.ACIDITY to listOf("ac_sweet_juicy", "ac_citric"),
                RatingField.SWEETNESS to listOf("sw_honey"),
            ),
            decoded.ratings[0].descriptors,
        )
        assertEquals(7, decoded.ratings[1].overall)
    }

    @Test
    fun ratings_threeEntryForms_decodeIdentically() {
        val encode = ShareCodec.encodeRatings(
            ratedSession(ratings = sampleRatings("rater-1", "Arthur")),
            raterId = "rater-1",
            raterName = "Arthur",
        )
        val expected = decodeRatings(encode.url)
        assertEquals(expected, decodeRatings("cofcup://import?v=1&d=${encode.code}"))
        assertEquals(expected, decodeRatings(encode.code))
    }

    @Test
    fun ratings_sanitizesInvalidAndOversizedDescriptors() {
        val manyWheelIds = SensoryLexicon.flavorWheelFamilies
            .flatMap { it.subcategories }
            .flatMap { it.notes }
            .take(15)
            .joinToString(",") { "\"${it.id}\"" }
        val json = """{"v":1,"kind":"ratings","sid":"$hostId","rater":{"id":"r1","name":"A"},""" +
            """"notesShared":true,"rs":[{"c":0,"o":8,"n":"legacy note","q":{""" +
            """"f":[$manyWheelIds],"ar":["fw_jasmine","fw_jasmine","mf_smooth","bogus",99],""" +
            """"o":["fw_fruity"],"zz":["fw_fruity"]}}]}"""
        val decoded = decodeRatings(payload(json))
        val rating = decoded.ratings.single()
        assertEquals(8, rating.overall)
        assertEquals(SensoryLexicon.MAX_DESCRIPTORS_PER_FIELD, rating.descriptors[RatingField.FLAVOR]?.size)
        assertEquals(listOf("fw_jasmine"), rating.descriptors[RatingField.AROMA])
        assertNull(rating.descriptors[RatingField.OVERALL])
    }

    @Test
    fun ratings_joinedUsesSessionRefAsSid() {
        val joined = ratedSession(ratings = sampleRatings("rater-1", "Arthur")).copy(
            origin = SessionOrigin.JOINED,
            sessionRef = hostId,
        )
        val decoded = decodeRatings(
            ShareCodec.encodeRatings(joined, "rater-1", "Arthur").url,
        )
        assertEquals(hostId, decoded.hostSessionId)
    }

    @Test
    fun ratings_outOfRangeCupSkipped() {
        val json = """{"v":1,"kind":"ratings","sid":"$hostId","rater":{"id":"r1","name":"A"},""" +
            """"rs":[{"c":0,"o":8},{"c":99,"o":3}]}"""
        val decoded = decodeRatings(payload(json))
        assertEquals(1, decoded.ratings.size)
        assertEquals(0, decoded.ratings[0].cup)
    }

    @Test
    fun ratings_outOfRangeScoreDropped() {
        val json = """{"v":1,"kind":"ratings","sid":"$hostId","rater":{"id":"r1","name":"A"},""" +
            """"rs":[{"c":0,"o":11,"ar":0}]}"""
        val decoded = decodeRatings(payload(json))
        assertNull(decoded.ratings[0].overall)
        assertNull(decoded.ratings[0].aroma)
    }

    @Test
    fun ratings_ignoresInjectedIdentities() {
        // Identities may only arrive via group_results; a stray co[] in a
        // ratings payload is ignored, not applied.
        val json = """{"v":1,"kind":"ratings","sid":"$hostId","rater":{"id":"r1","name":"A"},""" +
            """"co":[{"n":"Secret","c":1}],"rs":[{"c":0,"o":8}]}"""
        val decoded = decodeRatings(payload(json))
        assertEquals(1, decoded.ratings.size)
        assertEquals(8, decoded.ratings[0].overall)
    }

    @Test
    fun groupResults_roundTrips() {
        val ratings = sampleRatings("rater-1", "Arthur") + sampleRatings("rater-2", "Sam")
        val decoded = decodeGroup(ShareCodec.encodeGroupResults(ratedSession(ratings = ratings)).url)
        assertEquals(hostId, decoded.hostSessionId)
        assertFalse(decoded.revealed)
        assertNull(decoded.revealCoffees)
        assertEquals(6, decoded.ratings.size)
        assertEquals(setOf("rater-1", "rater-2"), decoded.ratings.map { it.raterId }.toSet())
        assertEquals(
            listOf("fw_blueberry", "fw_dark_choc"),
            decoded.ratings.first { it.raterId == "rater-1" && it.cup == 0 }.descriptors[RatingField.FLAVOR],
        )
    }

    @Test
    fun groupResults_revealCarriesCoffees() {
        val session = ratedSession(
            blind = true,
            revealed = true,
            ratings = sampleRatings("rater-1", "Arthur"),
        )
        val decoded = decodeGroup(ShareCodec.encodeGroupResults(session).url)
        assertTrue(decoded.revealed)
        assertEquals(3, decoded.revealCoffees?.size)
        assertEquals("Ethiopia", decoded.revealCoffees?.get(0)?.name)
        assertEquals("Onyx", decoded.revealCoffees?.get(0)?.roaster)
        assertEquals("La Cabra", decoded.revealCoffees?.get(2)?.roaster)
    }

    @Test
    fun legacySetupWithoutRoaster_decodesEmptyAndEightRoasteredCupsFitQr() {
        val legacy = """{"v":1,"kind":"setup","sid":"s1","ml":150,"cups":1,"co":[{"n":"Ethiopia","l":"1","c":1}]}"""
        val legacyDecoded = decodeSetup(payload(legacy))
        assertEquals("", legacyDecoded.coffees.single().roaster)

        val eightCoffees = CupColors.palette.mapIndexed { idx, color ->
            CoffeeEntry(
                name = "Single Origin Lot ${idx + 1}",
                roaster = "Specialty Roaster ${idx + 1}",
                label = (idx + 1).toString(),
                colorArgb = color,
            )
        }
        val encode = encoded(session(cupCount = 8, coffees = eightCoffees))
        assertTrue(encode.fitsQr, "8-cup roastered URL length ${encode.url.length} exceeded QR guard")
        assertEquals(eightCoffees, decodeSetup(encode.url).coffees)
    }

    @Test
    fun eightCupsWithRatingsAndDescriptors_fitInQrGuard() {
        val eightCupRatings = (0 until 8).map { cup ->
            CupRating(
                cup = cup,
                raterId = "rater-1",
                rater = "Arthur",
                dryAroma = 7,
                aroma = 8,
                flavor = 8,
                acidity = 7,
                sweetness = 8,
                mouthfeel = 7,
                aftertaste = 8,
                overall = 8,
                descriptors = mapOf(
                    RatingField.DRY_AROMA to listOf("fw_jasmine", "fw_orange_blossom"),
                    RatingField.AROMA to listOf("fw_berry", "fw_blueberry"),
                    RatingField.FLAVOR to listOf("fw_orange", "fw_dark_choc", "fw_caramel"),
                    RatingField.MOUTHFEEL to listOf("mf_smooth", "mf_silky"),
                    RatingField.AFTERTASTE to listOf("at_clean", "at_lingering"),
                    RatingField.ACIDITY to listOf("ac_sweet_juicy", "ac_citric"),
                    RatingField.SWEETNESS to listOf("sw_honey", "sw_brown_sugar"),
                ),
            )
        }
        val bigSession = SavedSession(
            id = hostId,
            createdAtMs = 1_700_000_000_000,
            plan = CuppingPlan(
                cupSizeMl = 150,
                cupCount = 8,
                coffees = CupColors.defaultCoffees(8),
                sessionName = "Big 8-cup session",
            ),
            status = SessionStatus.DONE,
            ratings = eightCupRatings,
        )
        val encoded = ShareCodec.encodeRatings(bigSession, "rater-1", "Arthur")
        assertTrue(encoded.fitsQr, "8-cup ratings URL length ${encoded.url.length} exceeded QR guard")
        assertTrue(encoded.url.length <= ShareCodec.QR_SAFE_URL_CHARS)
        val decoded = decodeRatings(encoded.url)
        assertEquals(8, decoded.ratings.size)
        assertEquals(
            listOf("fw_orange", "fw_dark_choc", "fw_caramel"),
            decoded.ratings[7].descriptors[RatingField.FLAVOR],
        )
    }

    @Test
    fun url_with_fragment_and_surrounding_chat_text_decodes() {
        val encode = encoded(session())
        val wrapped = "Join our table! ${encode.url}#section1."
        assertEquals(decodeSetup(encode.url), decodeSetup(wrapped))
    }

    @Test
    fun url_with_unsupported_query_version_rejected() {
        val code = encoded(session()).code
        assertEquals(
            ShareError.UNSUPPORTED_VERSION,
            decodeError("https://arthurdehgan.github.io/cupnlog/cofcup/i?v=2&d=$code"),
        )
        assertEquals(
            ShareError.UNSUPPORTED_VERSION,
            decodeError("cofcup://import?v=99&d=$code"),
        )
    }

    @Test
    fun json_null_strings_decode_as_empty_not_literal_null() {
        val json = """{"v":1,"kind":"setup","sid":"s1","host":null,"name":null,"ml":150,"cups":1,""" +
            """"co":[{"n":null,"l":null,"c":1}]}"""
        val decoded = decodeSetup(payload(json))
        assertEquals("", decoded.hostName)
        assertEquals("", decoded.sessionName)
        assertEquals("", decoded.coffees.single().name)
        assertEquals("", decoded.coffees.single().label)
    }

    @Test
    fun duplicate_non_blank_coffee_labels_rejected() {
        val json = """{"v":1,"kind":"setup","sid":"s1","ml":150,"cups":2,""" +
            """"co":[{"n":"A","l":"1","c":1},{"n":"B","l":"1","c":2}]}"""
        assertEquals(ShareError.INVALID_DATA, decodeError(payload(json)))
    }

    @Test
    fun duplicate_rater_cup_entries_are_deduplicated() {
        val ratingsJson = """{"v":1,"kind":"ratings","sid":"$hostId","rater":{"id":"r1","name":"A"},""" +
            """"rs":[{"c":0,"o":6},{"c":0,"o":9}]}"""
        val decodedRatings = decodeRatings(payload(ratingsJson))
        assertEquals(1, decodedRatings.ratings.size)
        assertEquals(9, decodedRatings.ratings.single().overall)

        val groupJson = """{"v":1,"kind":"group_results","sid":"$hostId","revealed":false,""" +
            """"raters":[{"id":"r1","rn":"A","rs":[{"c":0,"o":5},{"c":0,"o":8}]},""" +
            """{"id":"r1","rn":"A","rs":[{"c":0,"o":7}]}]}"""
        val decodedGroup = decodeGroup(payload(groupJson))
        assertEquals(1, decodedGroup.ratings.size)
        assertEquals(7, decodedGroup.ratings.single().overall)
    }

    @Test
    fun groupResults_revealed_without_coffees_clears_revealed_flag() {
        val json = """{"v":1,"kind":"group_results","sid":"$hostId","revealed":true,"raters":[]}"""
        val decoded = decodeGroup(payload(json))
        assertFalse(decoded.revealed)
        assertNull(decoded.revealCoffees)
    }

    @Test
    fun groupResults_invalid_rater_row_rejected() {
        val json = """{"v":1,"kind":"group_results","sid":"$hostId","revealed":false,""" +
            """"raters":[{"id":"","rn":"Bad","rs":[]}]}"""
        assertEquals(ShareError.INVALID_DATA, decodeError(payload(json)))
    }

    @Test
    fun zlib_empty_input_and_exact_cap_boundary() {
        val emptyCompressed = zlibDeflate(ByteArray(0))
        assertEquals(0, zlibInflateCapped(emptyCompressed, 64).size)

        val exactBytes = ByteArray(128) { (it % 251).toByte() }
        val exactCompressed = zlibDeflate(exactBytes)
        assertEquals(128, zlibInflateCapped(exactCompressed, 128).size)
        assertFailsWith<PayloadTooLargeException> {
            zlibInflateCapped(exactCompressed, 127)
        }
    }
}

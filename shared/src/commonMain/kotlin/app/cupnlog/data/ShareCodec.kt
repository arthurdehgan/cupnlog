package app.cupnlog.data

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi

/**
 * Encodes and decodes the QR / link payloads that move cuppings between devices.
 * The QR encodes an https App Link whose query string carries the whole payload
 * (no backend; the link IS the data, user decision 5):
 *
 *   https://<pages-host><APP_LINK_PATH>?v=1&d=<base64url(deflate(json))>
 *
 * Three incoming forms are accepted everywhere (deep link, in-app scanner,
 * pasted text) and decode identically:
 *   - the https App Link URL above,
 *   * `cofcup://import?v=1&d=…`,
 *   - the bare `d=` payload (the raw code shown under the QR).
 *
 * `kind` discriminates the payload:
 *  - "setup" / "blind_setup" (phase 3): a saved setup, host → guest. Both
 *    carry the full coffee identities (names, labels, colours) so the host can
 *    later include them in a confirmed group_results reveal. The guest can
 *    identify the joined copy locally or accept that reveal; the kind marks
 *    the row blind, not withheld data.
 *  - "ratings" (phase 4): one rater's own scores, guest → host, so the host
 *    can merge them. Carries the preparation-only Dry Aroma score, brewed
 *    attributes, the strictly manual Overall, and structured quality
 *    descriptors. Injected coffee identity fields are ignored; coffee identities
 *    arrive in setup payloads and optional position mappings in group_results.
 *  - "group_results" (phase 4): every rater's entries, host → guests, plus
 *    an optional blind reveal mapping (position → identity) that backfills a
 *    guest's copy and stamps its reveal. No new kind beyond this.
 *
 * The QR is the always-available fallback (phase 4 adds a one-shot wireless
 * exchange as the primary, but this codec is the transport-neutral payload);
 * the same encode/decode path serves both.
 *
 * Everything is untrusted: strict version/kind checks, bounded sizes, cup
 * size/count ranges, per-coffee / rater / descriptor caps, score ranges, a
 * decompression-bomb cap, and a ~2 KB practical QR guard for the generated
 * link (fall back to share-as-text / copy-link when over). Validation never
 * auto-applies anything: the caller always shows a confirm preview first.
 *
 * The zlib + base64url envelope is byte-compatible with the previous
 * java.util.zip implementation, so codes minted by older Android builds
 * still decode, and codes minted here decode there.
 */
object ShareCodec {

    // ------------------------------------------------------------------
    // Link shape
    // ------------------------------------------------------------------

    /** GitHub Pages host serving the static landing page + assetlinks.json. */
    const val APP_LINK_HOST = "arthurdehgan.github.io"

    /** Path of the App Link entry on that host (repo: cupnlog). */
    const val APP_LINK_PATH = "/cupnlog/cofcup/i"

    /** Custom scheme fallback, still accepted on every incoming path. */
    const val CUSTOM_SCHEME = "cofcup://import"

    // ------------------------------------------------------------------
    // Bounds (untrusted input; generation caps at the same values)
    // ------------------------------------------------------------------

    /** Envelope version this codec speaks; anything else is rejected. */
    const val VERSION = 1

    private const val NAME_MAX = CoffeeEntry.MAX_NAME_LENGTH
    private const val ROASTER_MAX = CoffeeEntry.MAX_ROASTER_LENGTH
    private const val SID_MAX = 64
    private const val HOST_MAX = 40
    private const val RATER_ID_MAX = 64
    private const val RATER_NAME_MAX = 40
    private const val MIN_CUP_SIZE = CuppingDraft.MIN_CUP_SIZE   // 100
    private const val MAX_CUP_SIZE = CuppingDraft.MAX_CUP_SIZE   // 400
    private const val MIN_CUPS = CuppingDraft.MIN_CUPS           // 1
    private const val MAX_CUPS = CuppingDraft.MAX_CUPS           // 8
    private const val MIN_SCORE = 1
    private const val MAX_SCORE = 10
    private const val MAX_RATERS = 64

    /** Compressed payload longer than this is refused before decoding. */
    private const val MAX_ENCODED_CHARS = 16_384

    /** Decompression-bomb cap: an inflated payload may never exceed 64 KB. */
    private const val MAX_DECOMPRESSED_BYTES = 64 * 1024

    /**
     * Practical QR guard: links longer than this risk unscannable density.
     * Encode marks such payloads `fitsQr = false` so the share screen can fall
     * back to "Share text" / "Copy link" instead of rendering a dead QR.
     */
    const val QR_SAFE_URL_CHARS = 2_000

    private const val KIND_SETUP = "setup"
    private const val KIND_BLIND_SETUP = "blind_setup"
    private const val KIND_RATINGS = "ratings"
    private const val KIND_GROUP_RESULTS = "group_results"

    // ------------------------------------------------------------------
    // Results
    // ------------------------------------------------------------------

    /** A validated inbound setup, ready for the confirm preview. */
    data class SharedSetup(
        /** Host's session id; becomes the joiner copy's `sessionRef`. */
        val hostSessionId: String,
        /** Host's display name, when the payload carried one. */
        val hostName: String = "",
        /** Optional session title; never leaks cup identity. */
        val sessionName: String = "",
        val cupSizeMl: Int,
        val cupCount: Int,
        /** True for blind payloads: the joiner's copy stays blind (positions
         *  only on pre-reveal surfaces), but [coffees] carry full identities
         *  so the end-of-session identify works exactly like the host's. */
        val blind: Boolean,
        /** The coffees as received: real names/labels/colours for both kinds. */
        val coffees: List<CoffeeEntry>,
    )

    /**
     * One rater's scores and quality descriptors as received (kind "ratings").
     * [ratings] carry the rater's own [CupRating.raterId] / [CupRating.rater]
     * stamped on every entry.
     */
    data class SharedRatings(
        /** Host session id the ratings belong to (`session.id` or `sessionRef`). */
        val hostSessionId: String,
        val raterId: String,
        val raterName: String,
        val ratings: List<CupRating>,
    )

    /**
     * Merged results as received (kind "group_results"): every rater's entries
     * across all cups. When [revealed] is true, [revealCoffees] carries the
     * position-ordered identities the guest backfills into its copy (and stamps
     * its reveal); null otherwise.
     */
    data class SharedGroupResults(
        val hostSessionId: String,
        val ratings: List<CupRating>,
        val revealCoffees: List<CoffeeEntry>?,
        val revealed: Boolean,
    )

    sealed interface DecodeResult {
        data class Setup(val setup: SharedSetup) : DecodeResult
        data class Ratings(val ratings: SharedRatings) : DecodeResult
        data class GroupResults(val results: SharedGroupResults) : DecodeResult
        data class Failure(val error: ShareError) : DecodeResult
    }

    /** Friendly one-line reasons a payload was refused; shown on the preview. */
    enum class ShareError(val message: String) {
        NOT_A_COFCUP_CODE("That code isn't a Cup 'n Log share."),
        UNSUPPORTED_VERSION("This code comes from a newer version of Cup 'n Log. Update the app and try again."),
        UNKNOWN_KIND("This code isn't a shareable Cup 'n Log item."),
        MALFORMED("This code is damaged or incomplete. Ask for a fresh one."),
        INVALID_DATA("This code holds values Cup 'n Log doesn't accept."),
        DIFFERENT_EVENT("These results are for a different cupping."),
        TOO_LARGE("This code is too large to scan reliably. Ask the host to share it as text."),
    }

    /** The encoded forms of a payload, produced by the `encode*` functions. */
    data class ShareEncode(
        /** The full https App Link URL: what the QR renders. */
        val url: String,
        /** The bare payload (the offline fallback code shown under the QR). */
        val code: String,
        /** False when the URL exceeds [QR_SAFE_URL_CHARS]; skip the QR then. */
        val fitsQr: Boolean,
    )

    // ------------------------------------------------------------------
    // Encode
    // ------------------------------------------------------------------

    /**
     * Encodes a saved session as a shareable setup. Intended for planned rows
     * (the host's `sid` must stay stable for join idempotency); a done row
     * encodes the same way; its id is just as unique per event.
     */
    fun encodeSetup(session: SavedSession, hostName: String): ShareEncode {
        val kind = if (session.blind) KIND_BLIND_SETUP else KIND_SETUP
        val json = buildJsonObject {
            put("v", JsonPrimitive(VERSION))
            put("kind", kind)
            put("sid", session.sharedSessionId.take(SID_MAX))
            if (hostName.isNotBlank()) put("host", hostName.take(HOST_MAX))
            if (session.plan.sessionName.isNotBlank()) {
                put("name", session.plan.sessionName.take(NAME_MAX))
            }
            put("ml", JsonPrimitive(session.plan.cupSizeMl))
            put("cups", JsonPrimitive(session.plan.cupCount))
            // Both kinds carry full identities so the host can later send an
            // identity reveal in group_results. Joined copies remain anonymous
            // until that confirmed reveal is received.
            val coffees = session.plan.coffees.take(session.plan.cupCount)
                .map { encodeCoffeeEntry(it) }
            put("co", JsonArray(coffees))
        }
        return finalize(json)
    }

    /**
     * Encodes this device's own ratings for [raterId] as a "ratings" payload
     * for the host to merge. The `sid` is the shared event id, which is the
     * host session id for a joined copy rather than its local row id.
     */
    fun encodeRatings(
        session: SavedSession,
        raterId: String,
        raterName: String,
    ): ShareEncode {
        val json = buildJsonObject {
            put("v", JsonPrimitive(VERSION))
            put("kind", KIND_RATINGS)
            put("sid", session.sharedSessionId.take(SID_MAX))
            put(
                "rater",
                buildJsonObject {
                    put("id", raterId.take(RATER_ID_MAX))
                    put("name", raterName.take(RATER_NAME_MAX))
                },
            )
            val rs = session.ratings
                .filter { it.raterId == raterId }
                .sortedBy { it.cup }
                .map { rating -> encodeRatingEntry(rating) }
            put("rs", JsonArray(rs))
        }
        return finalize(json)
    }

    /**
     * Encodes the merged session as a "group_results" payload: every rater's
     * entries (the host's own included). When the session is a revealed blind
     * one, the position-ordered identities ride along so each guest can
     * backfill its copy and stamp its reveal.
     */
    fun encodeGroupResults(session: SavedSession): ShareEncode {
        val json = buildJsonObject {
            put("v", JsonPrimitive(VERSION))
            put("kind", KIND_GROUP_RESULTS)
            put("sid", session.sharedSessionId.take(SID_MAX))
            val byRater = session.ratings.groupBy { it.raterId }
            val raters = byRater.map { (raterId, entries) ->
                val raterName = entries.firstOrNull { it.rater.isNotBlank() }?.rater.orEmpty()
                val rs = entries.sortedBy { it.cup }
                    .map { rating -> encodeRatingEntry(rating) }
                buildJsonObject {
                    put("id", raterId.take(RATER_ID_MAX))
                    put("rn", raterName.take(RATER_NAME_MAX))
                    put("rs", JsonArray(rs))
                }
            }
            put("raters", JsonArray(raters))
            if (session.blind && session.revealedAtMs != null) {
                put("revealed", JsonPrimitive(true))
                val co = session.plan.coffees.take(session.plan.cupCount)
                    .map { encodeCoffeeEntry(it) }
                put("co", JsonArray(co))
            } else {
                put("revealed", JsonPrimitive(false))
            }
        }
        return finalize(json)
    }

    private fun encodeCoffeeEntry(coffee: CoffeeEntry): JsonObject = buildJsonObject {
        if (coffee.name.isNotBlank()) put("n", coffee.name.take(NAME_MAX))
        val roaster = coffee.roaster.trim().take(ROASTER_MAX)
        if (roaster.isNotBlank()) put("r", roaster)
        if (coffee.label.isNotBlank()) put("l", coffee.label.take(CoffeeEntry.MAX_LABEL_LENGTH))
        put("c", JsonPrimitive(coffee.colorArgb))
    }

    /** One cup's score & descriptor entry, shared by "ratings" and "group_results". */
    private fun encodeRatingEntry(rating: CupRating): JsonObject =
        buildJsonObject {
            put("c", JsonPrimitive(rating.cup))
            rating.dryAroma?.let { put("da", JsonPrimitive(it)) }
            rating.aroma?.let { put("ar", JsonPrimitive(it)) }
            rating.flavor?.let { put("f", JsonPrimitive(it)) }
            rating.acidity?.let { put("a", JsonPrimitive(it)) }
            rating.sweetness?.let { put("sw", JsonPrimitive(it)) }
            rating.mouthfeel?.let { put("m", JsonPrimitive(it)) }
            rating.aftertaste?.let { put("at", JsonPrimitive(it)) }
            rating.overall?.let { put("o", JsonPrimitive(it)) }
            encodeDescriptors(rating.descriptors)?.let { put("q", it) }
        }

    private fun encodeDescriptors(descriptors: Map<RatingField, List<String>>): JsonObject? {
        if (descriptors.isEmpty()) return null
        val obj = buildJsonObject {
            for (field in RatingField.entries) {
                val key = field.descriptorWireKey ?: continue
                val ids = descriptors[field]
                    ?.filter { SensoryLexicon.isValidFor(field, it) }
                    ?.distinct()
                    ?.take(SensoryLexicon.MAX_DESCRIPTORS_PER_FIELD)
                    .orEmpty()
                if (ids.isNotEmpty()) {
                    put(key, JsonArray(ids.map(::JsonPrimitive)))
                }
            }
        }
        return obj.takeIf { it.isNotEmpty() }
    }

    private fun finalize(json: JsonObject): ShareEncode {
        val code = compressAndEncode(json.toString())
        val url = "https://$APP_LINK_HOST$APP_LINK_PATH?v=$VERSION&d=$code"
        return ShareEncode(url = url, code = code, fitsQr = url.length <= QR_SAFE_URL_CHARS)
    }

    // ------------------------------------------------------------------
    // Decode (all three entry forms)
    // ------------------------------------------------------------------

    /** Decodes any accepted incoming form; every failure gets a friendly reason. */
    fun decode(input: String): DecodeResult = try {
        decodePayload(extractPayload(input))
    } catch (e: ShareException) {
        DecodeResult.Failure(e.error)
    } catch (e: Exception) {
        DecodeResult.Failure(ShareError.MALFORMED)
    }

    private class ShareException(val error: ShareError) : Exception()

    /**
     * Pulls the bare `d=` payload out of the accepted forms:
     * the https App Link, the `cofcup://import?…` URI, or the payload itself.
     * Unknown hosts/paths are rejected before any payload processing.
     */
    private fun extractPayload(raw: String): String {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) throw ShareException(ShareError.NOT_A_COFCUP_CODE)

        // Allow pasted chat messages that wrap an App Link or custom-scheme URI.
        val text = EMBEDDED_URL.find(trimmed)?.value?.trimEnd('.', ',', ';', ')', ']', '>', '!', '?')
            ?: trimmed

        val withoutFragment = text.substringBefore('#')

        // The https App Link.
        val scheme = withoutFragment.substringBefore("://", missingDelimiterValue = "").lowercase()
        if (scheme == "https" || scheme == "http") {
            val withoutScheme = withoutFragment.removePrefix(withoutFragment.substringBefore("://") + "://")
            val host = withoutScheme.substringBefore('/').substringBefore(':').lowercase()
            val path = withoutScheme.substringAfter('/', "").substringBefore('?')
            if (host != APP_LINK_HOST || path.trimEnd('/') != APP_LINK_PATH.trimStart('/')) {
                throw ShareException(ShareError.NOT_A_COFCUP_CODE)
            }
            val query = withoutFragment.substringAfter('?', "")
            validateQueryVersion(query)
            return queryValue(query, "d")
                ?: throw ShareException(ShareError.NOT_A_COFCUP_CODE)
        }

        // The custom scheme.
        if (withoutFragment.startsWith(CUSTOM_SCHEME, ignoreCase = true)) {
            val query = withoutFragment.substringAfter('?', "")
            validateQueryVersion(query)
            return queryValue(query, "d")
                ?: throw ShareException(ShareError.NOT_A_COFCUP_CODE)
        }

        // The bare payload: optionally prefixed "d=", then pure base64url.
        val candidate = if (withoutFragment.startsWith("d=")) {
            withoutFragment.removePrefix("d=")
        } else {
            withoutFragment
        }
        if (candidate.length >= 8 && BASE64URL_ONLY.matches(candidate)) return candidate

        throw ShareException(ShareError.NOT_A_COFCUP_CODE)
    }

    private fun validateQueryVersion(query: String) {
        val vParam = queryValue(query, "v") ?: return
        if (vParam.toIntOrNull() != VERSION) {
            throw ShareException(ShareError.UNSUPPORTED_VERSION)
        }
    }

    /** `v=1&d=…`: split on '&'/'='; values carry no reserved characters. */
    private fun queryValue(query: String, key: String): String? =
        query.substringBefore('#')
            .split('&')
            .mapNotNull { part ->
                val i = part.indexOf('=')
                if (i <= 0) null else part.substring(0, i) to part.substring(i + 1)
            }
            .toMap()[key]

    private val EMBEDDED_URL = Regex("""(?:https?://|cofcup://)\S+""", RegexOption.IGNORE_CASE)
    private val BASE64URL_ONLY = Regex("^[A-Za-z0-9_-]+$")

    /** Inflates and validates the JSON envelope, dispatching on `kind`. */
    private fun decodePayload(encoded: String): DecodeResult {
        if (encoded.length > MAX_ENCODED_CHARS) throw ShareException(ShareError.TOO_LARGE)
        val compressed = try {
            base64UrlDecode(encoded)
        } catch (e: IllegalArgumentException) {
            throw ShareException(ShareError.MALFORMED)
        }
        val inflated = try {
            zlibInflateCapped(compressed, MAX_DECOMPRESSED_BYTES)
        } catch (e: PayloadTooLargeException) {
            throw ShareException(ShareError.TOO_LARGE)
        } catch (e: IllegalArgumentException) {
            throw ShareException(ShareError.MALFORMED)
        }
        val json = runCatching {
            Json.parseToJsonElement(inflated.decodeToString()) as? JsonObject
        }.getOrNull() ?: throw ShareException(ShareError.MALFORMED)

        if (json.optInt("v", -1) != VERSION) throw ShareException(ShareError.UNSUPPORTED_VERSION)
        return when (json.optString("kind")) {
            KIND_SETUP, KIND_BLIND_SETUP -> DecodeResult.Setup(decodeSetupJson(json))
            KIND_RATINGS -> DecodeResult.Ratings(decodeRatingsJson(json))
            KIND_GROUP_RESULTS -> DecodeResult.GroupResults(decodeGroupResultsJson(json))
            else -> throw ShareException(ShareError.UNKNOWN_KIND)
        }
    }

    private fun requireSid(json: JsonObject): String {
        val sid = json.optString("sid").trim()
        if (sid.isEmpty() || sid.length > SID_MAX) throw ShareException(ShareError.INVALID_DATA)
        return sid
    }

    // ------------------------------------------------------------------
    // Decode: setup
    // ------------------------------------------------------------------

    private fun decodeSetupJson(json: JsonObject): SharedSetup {
        val sid = requireSid(json)

        val cupSizeMl = json.optInt("ml", -1)
        if (cupSizeMl !in MIN_CUP_SIZE..MAX_CUP_SIZE) throw ShareException(ShareError.INVALID_DATA)
        val cupCount = json.optInt("cups", -1)
        if (cupCount !in MIN_CUPS..MAX_CUPS) throw ShareException(ShareError.INVALID_DATA)

        val blind = json.optString("kind") == KIND_BLIND_SETUP
        // Both kinds decode identities the same way. A blind joined row keeps
        // them private on screen until it is locally identified or a confirmed
        // group_results reveal arrives.
        val coffees = decodeCoffees(json.optArray("co"), cupCount)

        return SharedSetup(
            hostSessionId = sid,
            hostName = json.optString("host").trim().take(HOST_MAX),
            sessionName = json.optString("name").trim().take(NAME_MAX),
            cupSizeMl = cupSizeMl,
            cupCount = cupCount,
            blind = blind,
            coffees = coffees,
        )
    }

    /** Per-coffee bounds: array length == cup count, unique non-blank labels, caps on name/label, Int color. */
    private fun decodeCoffees(coffees: JsonArray?, cupCount: Int): List<CoffeeEntry> {
        if (coffees == null || coffees.size != cupCount) {
            throw ShareException(ShareError.INVALID_DATA)
        }
        val entries = List(cupCount) { index ->
            decodeCoffeeEntry(coffees[index] as? JsonObject ?: throw ShareException(ShareError.INVALID_DATA))
        }
        val seenLabels = HashSet<String>()
        for (entry in entries) {
            val key = entry.label.lowercase()
            if (key.isNotEmpty() && !seenLabels.add(key)) {
                throw ShareException(ShareError.INVALID_DATA)
            }
        }
        return entries
    }

    private fun decodeCoffeeEntry(entry: JsonObject): CoffeeEntry {
        val name = entry.optString("n")
        if (name.length > NAME_MAX) throw ShareException(ShareError.INVALID_DATA)
        val roaster = entry.optString("r")
        if (roaster.length > ROASTER_MAX) throw ShareException(ShareError.INVALID_DATA)
        val label = entry.optString("l")
        if (label.length > CoffeeEntry.MAX_LABEL_LENGTH) throw ShareException(ShareError.INVALID_DATA)
        val color = entry.optLong("c", Long.MIN_VALUE)
        // ARGB colours live in 0..0xFFFFFFFF (the palette uses full-alpha
        // 0xFF… values as *positive* longs; Int would truncate them).
        if (color !in 0L..0xFFFFFFFFL) throw ShareException(ShareError.INVALID_DATA)
        return CoffeeEntry(
            name = name.trim(),
            roaster = roaster.trim(),
            label = label.trim(),
            colorArgb = color,
        )
    }

    // ------------------------------------------------------------------
    // Decode: ratings
    // ------------------------------------------------------------------

    private fun decodeRatingsJson(json: JsonObject): SharedRatings {
        val sid = requireSid(json)
        val rater = json.optObject("rater")
            ?: throw ShareException(ShareError.INVALID_DATA)
        val raterId = rater.optString("id").trim()
        if (raterId.isEmpty() || raterId.length > RATER_ID_MAX) {
            throw ShareException(ShareError.INVALID_DATA)
        }
        val raterName = rater.optString("name").trim().take(RATER_NAME_MAX)
        val entries = decodeRatingEntries(
            rs = json.optArray("rs"),
            raterId = raterId,
            raterName = raterName,
        )
        return SharedRatings(
            hostSessionId = sid,
            raterId = raterId,
            raterName = raterName,
            ratings = entries,
        )
    }

    // ------------------------------------------------------------------
    // Decode: group_results
    // ------------------------------------------------------------------

    private fun decodeGroupResultsJson(json: JsonObject): SharedGroupResults {
        val sid = requireSid(json)
        val revealed = json.optBoolean("revealed", false)

        val deduped = LinkedHashMap<Pair<String, Int>, CupRating>()
        val raters = json.optArray("raters")
        if (raters != null) {
            if (raters.size > MAX_RATERS) throw ShareException(ShareError.INVALID_DATA)
            for (element in raters) {
                val rater = element as? JsonObject
                    ?: throw ShareException(ShareError.INVALID_DATA)
                val raterId = rater.optString("id").trim()
                if (raterId.isEmpty() || raterId.length > RATER_ID_MAX) {
                    throw ShareException(ShareError.INVALID_DATA)
                }
                val raterName = rater.optString("rn").trim().take(RATER_NAME_MAX)
                for (entry in decodeRatingEntries(rater.optArray("rs"), raterId, raterName)) {
                    deduped[raterId to entry.cup] = entry
                }
            }
        }

        val revealCoffees = if (revealed) decodeRevealCoffees(json.optArray("co")) else null
        val effectiveRevealed = revealed && !revealCoffees.isNullOrEmpty()
        return SharedGroupResults(
            hostSessionId = sid,
            ratings = deduped.values.toList(),
            revealCoffees = if (effectiveRevealed) revealCoffees else null,
            revealed = effectiveRevealed,
        )
    }

    /** Reveal identities: an array (position order) with per-entry caps. */
    private fun decodeRevealCoffees(coffees: JsonArray?): List<CoffeeEntry>? {
        if (coffees == null) return null
        if (coffees.isEmpty() || coffees.size > MAX_CUPS) throw ShareException(ShareError.INVALID_DATA)
        return List(coffees.size) { index ->
            decodeCoffeeEntry(coffees[index] as? JsonObject ?: throw ShareException(ShareError.INVALID_DATA))
        }
    }

    /**
     * Decodes one rater's score & descriptor entries. Tolerant granularity: a
     * malformed entry (bad cup index) is skipped, not the whole payload; a
     * present score outside 1-10 is dropped to null; unknown/invalid descriptor
     * IDs are dropped and per-field lists are capped at [SensoryLexicon.MAX_DESCRIPTORS_PER_FIELD].
     * Duplicate entries for the same cup keep the latest value.
     */
    private fun decodeRatingEntries(
        rs: JsonArray?,
        raterId: String,
        raterName: String,
    ): List<CupRating> {
        if (rs == null) return emptyList()
        val byCup = LinkedHashMap<Int, CupRating>(rs.size)
        for (element in rs) {
            val entry = element as? JsonObject ?: continue
            val cup = entry.optInt("c", -1)
            if (cup !in 0 until MAX_CUPS) continue
            byCup[cup] = CupRating(
                cup = cup,
                raterId = raterId,
                rater = raterName,
                dryAroma = entry.optScoreOrNull("da"),
                aroma = entry.optScoreOrNull("ar"),
                flavor = entry.optScoreOrNull("f"),
                acidity = entry.optScoreOrNull("a"),
                sweetness = entry.optScoreOrNull("sw"),
                mouthfeel = entry.optScoreOrNull("m"),
                aftertaste = entry.optScoreOrNull("at"),
                overall = entry.optScoreOrNull("o"),
                descriptors = decodeDescriptors(entry.optObject("q")),
            )
        }
        return byCup.values.toList()
    }

    private fun decodeDescriptors(obj: JsonObject?): Map<RatingField, List<String>> {
        if (obj == null) return emptyMap()
        val result = LinkedHashMap<RatingField, List<String>>()
        for ((key, value) in obj) {
            val field = ratingFieldFromWireKey(key) ?: continue
            val array = value as? JsonArray ?: continue
            val ids = array.mapNotNull { elem ->
                val prim = elem as? JsonPrimitive ?: return@mapNotNull null
                if (!prim.isString) return@mapNotNull null
                prim.content.takeIf { SensoryLexicon.isValidFor(field, it) }
            }.distinct().take(SensoryLexicon.MAX_DESCRIPTORS_PER_FIELD)
            if (ids.isNotEmpty()) result[field] = ids
        }
        return result
    }

    /** A present score in 1–10, or null when absent / out of range / non-numeric. */
    private fun JsonObject.optScoreOrNull(key: String): Int? {
        val element = this[key] ?: return null
        val primitive = element as? JsonPrimitive ?: return null
        if (primitive.isString) return null
        return primitive.intOrNull?.takeIf { it in MIN_SCORE..MAX_SCORE }
    }

    // ------------------------------------------------------------------
    // JSON accessors (org.json-style tolerant reads over JsonObject)
    // ------------------------------------------------------------------

    private fun JsonObject.optString(key: String, default: String = ""): String =
        (this[key] as? JsonPrimitive)?.takeIf { it.isString }?.content ?: default

    private fun JsonObject.optInt(key: String, default: Int): Int =
        (this[key] as? JsonPrimitive)?.intOrNull ?: default

    private fun JsonObject.optLong(key: String, default: Long): Long =
        (this[key] as? JsonPrimitive)?.longOrNull ?: default

    private fun JsonObject.optBoolean(key: String, default: Boolean): Boolean =
        (this[key] as? JsonPrimitive)?.booleanOrNull ?: default

    private fun JsonObject.optArray(key: String): JsonArray? = this[key] as? JsonArray

    private fun JsonObject.optObject(key: String): JsonObject? = this[key] as? JsonObject

    // ------------------------------------------------------------------
    // Compression + base64url
    // ------------------------------------------------------------------

    @OptIn(ExperimentalEncodingApi::class)
    private fun compressAndEncode(text: String): String =
        Base64.UrlSafe.encode(zlibDeflate(text.encodeToByteArray())).trimEnd('=')

    @OptIn(ExperimentalEncodingApi::class)
    private fun base64UrlDecode(encoded: String): ByteArray {
        // Kotlin's decoder wants canonical padding; the wire form omits it.
        val missing = (4 - encoded.length % 4) % 4
        val padded = if (missing == 0) encoded else encoded + "=".repeat(missing)
        return Base64.UrlSafe.decode(padded)
    }
}

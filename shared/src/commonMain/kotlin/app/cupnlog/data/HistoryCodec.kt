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

/**
 * JSON codec for the persisted session history (the `history_v1` preference).
 *
 * Decode is tolerant in granularity: a malformed record drops only that record,
 * but within a record a malformed rating drops only that rating and a malformed
 * coffee entry only that coffee, never the whole session. New optional fields
 * are read with `opt*` calls so legacy rows decode untouched. The wire format
 * is byte-compatible with the previous org.json implementation (same keys,
 * same omission rules), so histories written by earlier Android builds load
 * unchanged on both platforms.
 */
internal object HistoryCodec {

    fun decode(json: String?): List<SavedSession> = decodeOrNull(json) ?: emptyList()

    /** Returns null when [json] is non-blank but cannot be parsed as a JSON array. */
    fun decodeOrNull(json: String?): List<SavedSession>? {
        if (json.isNullOrBlank()) return emptyList()
        return runCatching {
            val array = Json.parseToJsonElement(json) as? JsonArray ?: return null
            array.mapNotNull { element ->
                decodeSession(element as? JsonObject ?: return@mapNotNull null)
            }.sortedByDescending { it.createdAtMs }
        }.getOrNull()
    }

    fun encode(sessions: List<SavedSession>): String {
        val bounded = if (sessions.size <= MAX_STORED_SESSIONS) {
            sessions
        } else {
            val planned = sessions.filter { it.status == SessionStatus.PLANNED }
                .take(MAX_STORED_SESSIONS)
            val remaining = (MAX_STORED_SESSIONS - planned.size).coerceAtLeast(0)
            val done = sessions.filter { it.status != SessionStatus.PLANNED }
                .take(remaining)
            (planned + done).sortedByDescending { it.createdAtMs }
        }
        val array = JsonArray(bounded.map { encodeSession(it) })
        return array.toString()
    }

    // ------------------------------------------------------------------
    // Decode
    // ------------------------------------------------------------------

    private fun decodeSession(obj: JsonObject): SavedSession? = runCatching {
        val id = obj.optString("id")
        if (id.isBlank()) return null
        val cupSizeMl = obj.optInt("cupSizeMl", -1)
        val cupCount = obj.optInt("cupCount", -1)
        if (cupSizeMl !in CuppingDraft.MIN_CUP_SIZE..CuppingDraft.MAX_CUP_SIZE) return null
        if (cupCount !in 0..CuppingDraft.MAX_CUPS) return null
        val blind = obj.optBoolean("blind", false)
        SavedSession(
            id = id,
            createdAtMs = obj.optLong("createdAt", 0L),
            plan = CuppingPlan(
                cupSizeMl = cupSizeMl,
                cupCount = cupCount,
                coffees = decodeCoffees(obj),
                sessionName = obj.optString("sessionName", ""),
                blind = blind,
            ),
            status = when (obj.optString("status")) {
                "planned" -> SessionStatus.PLANNED
                else -> SessionStatus.DONE
            },
            blind = blind,
            revealedAtMs = obj.optLong("revealedAt", 0L).takeIf { it > 0 },
            origin = when (obj.optString("origin")) {
                "joined" -> SessionOrigin.JOINED
                else -> SessionOrigin.OWN
            },
            hostName = obj.optString("hostName", ""),
            sessionRef = obj.optString("sessionRef", ""),
            ratings = decodeRatings(obj),
            pinned = obj.optBoolean("pinned", false),
        )
    }.getOrNull()

    /** A malformed coffee entry drops only that entry, not the session. */
    private fun decodeCoffees(obj: JsonObject): List<CoffeeEntry> {
        val coffeesArray = obj.optArray("coffees") ?: return emptyList()
        return buildList {
            for (element in coffeesArray) {
                val coffee = element as? JsonObject ?: continue
                runCatching {
                    add(
                        CoffeeEntry(
                            name = coffee.optString("name", ""),
                            roaster = coffee.optString("roaster", "")
                                .trim()
                                .take(CoffeeEntry.MAX_ROASTER_LENGTH),
                            // New rows carry a text label; legacy rows only had a number.
                            label = coffee.optString("label", "").ifBlank {
                                coffee.optInt("number", 0).takeIf { it > 0 }?.toString().orEmpty()
                            },
                            colorArgb = coffee.optLong("color", CoffeeEntry.FALLBACK_COLOR),
                        )
                    )
                }
            }
        }
    }

    /** A malformed rating drops only that rating, not the session. */
    private fun decodeRatings(obj: JsonObject): List<CupRating> {
        val ratingsArray = obj.optArray("ratings") ?: return emptyList()
        return buildList {
            for (element in ratingsArray) {
                val rating = element as? JsonObject ?: continue
                runCatching { decodeRating(rating)?.let(::add) }
            }
        }
    }

    private fun decodeRating(rating: JsonObject): CupRating? {
        val raterId = rating.optString("raterId")
        if (raterId.isBlank()) return null
        return CupRating(
            cup = rating.optInt("cup", 0),
            raterId = raterId,
            rater = rating.optString("rater", ""),
            dryAroma = rating.optScore("dryAroma"),
            aroma = rating.optScore("aroma"),
            flavor = rating.optScore("flavor"),
            acidity = rating.optScore("acidity"),
            sweetness = rating.optScore("sweetness"),
            mouthfeel = rating.optScore("mouthfeel"),
            aftertaste = rating.optScore("aftertaste"),
            overall = rating.optScore("overall"),
            descriptors = decodeDescriptors(rating.optObject("descriptors")),
        )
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

    /** In the history store explicit scores are optional; absent or out-of-range stays absent. */
    private fun JsonObject.optScore(key: String): Int? {
        val element = this[key] ?: return null
        if (element is JsonPrimitive && element.isString) return null
        return (element as? JsonPrimitive)?.intOrNull?.takeIf { it in 1..10 }
    }

    // ------------------------------------------------------------------
    // Encode
    // ------------------------------------------------------------------

    private fun encodeSession(session: SavedSession): JsonObject = buildJsonObject {
        put("id", session.id)
        put("createdAt", JsonPrimitive(session.createdAtMs))
        put("cupSizeMl", JsonPrimitive(session.plan.cupSizeMl))
        put("cupCount", JsonPrimitive(session.plan.cupCount))
        put(
            "coffees",
            JsonArray(
                session.plan.coffees.map { coffee ->
                    buildJsonObject {
                        put("name", coffee.name)
                        val roaster = coffee.roaster.trim().take(CoffeeEntry.MAX_ROASTER_LENGTH)
                        if (roaster.isNotBlank()) put("roaster", roaster)
                        if (coffee.label.isNotBlank()) put("label", coffee.label)
                        put("color", JsonPrimitive(coffee.colorArgb))
                    }
                },
            ),
        )
        if (session.plan.sessionName.isNotBlank()) put("sessionName", session.plan.sessionName)
        if (session.status == SessionStatus.PLANNED) put("status", "planned")
        if (session.blind) put("blind", true)
        if (session.revealedAtMs != null) put("revealedAt", JsonPrimitive(session.revealedAtMs))
        if (session.origin == SessionOrigin.JOINED) put("origin", "joined")
        if (session.hostName.isNotBlank()) put("hostName", session.hostName)
        if (session.sessionRef.isNotBlank()) put("sessionRef", session.sessionRef)
        if (session.ratings.isNotEmpty()) put("ratings", encodeRatings(session.ratings))
        if (session.pinned) put("pinned", true)
    }

    private fun encodeRatings(ratings: List<CupRating>): JsonArray = JsonArray(
        ratings.map { rating ->
            buildJsonObject {
                put("cup", JsonPrimitive(rating.cup))
                put("raterId", rating.raterId)
                if (rating.rater.isNotBlank()) put("rater", rating.rater)
                rating.dryAroma?.let { put("dryAroma", JsonPrimitive(it)) }
                rating.aroma?.let { put("aroma", JsonPrimitive(it)) }
                rating.flavor?.let { put("flavor", JsonPrimitive(it)) }
                rating.acidity?.let { put("acidity", JsonPrimitive(it)) }
                rating.sweetness?.let { put("sweetness", JsonPrimitive(it)) }
                rating.mouthfeel?.let { put("mouthfeel", JsonPrimitive(it)) }
                rating.aftertaste?.let { put("aftertaste", JsonPrimitive(it)) }
                rating.overall?.let { put("overall", JsonPrimitive(it)) }
                encodeDescriptors(rating.descriptors)?.let { put("descriptors", it) }
            }
        },
    )

    private fun encodeDescriptors(descriptors: Map<RatingField, List<String>>): JsonObject? {
        if (descriptors.isEmpty()) return null
        val encoded = buildJsonObject {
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
        return encoded.takeIf { it.isNotEmpty() }
    }

    // org.json-style tolerant accessors over JsonObject.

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

    private const val MAX_STORED_SESSIONS = 200
}

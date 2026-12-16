package com.razor.nav2.preview

import com.razor.nav2.search.NavPlace
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.util.UUID
import java.util.concurrent.TimeUnit

data class RoutePoint(
    val lat: Double,
    val lon: Double
)

enum class ManeuverDirection {
    START,
    DESTINATION,
    STRAIGHT,
    SLIGHT_RIGHT,
    RIGHT,
    SHARP_RIGHT,
    UTURN_RIGHT,
    UTURN_LEFT,
    SHARP_LEFT,
    LEFT,
    SLIGHT_LEFT,
    RAMP_RIGHT,
    RAMP_LEFT,
    EXIT_RIGHT,
    EXIT_LEFT,
    MERGE,
    ROUNDABOUT
}

data class RouteManeuver(
    val index: Int,
    val type: Int,
    val direction: ManeuverDirection,
    val instruction: String,
    val verbalPreTransition: String,
    val verbalPostTransition: String,
    val distanceMiles: Double,
    val durationSeconds: Double,
    val beginShapeIndex: Int,
    val endShapeIndex: Int,
    val streetName: String,
    val exitNumber: String?,
    val exitBranch: String?,
    val exitToward: String?
) {
    val exitBannerText: String?
        get() {
            val prefix = exitNumber?.takeIf { it.isNotBlank() }?.let { "Exit $it" }
            val branch = exitBranch?.takeIf { it.isNotBlank() }
            val toward = exitToward?.takeIf { it.isNotBlank() }
            return when {
                prefix != null && branch != null && toward != null -> "$prefix: $branch \u00BB $toward"
                prefix != null && toward != null -> "$prefix \u00BB $toward"
                prefix != null && branch != null -> "$prefix: $branch"
                prefix != null -> prefix
                branch != null && toward != null -> "$branch \u00BB $toward"
                toward != null -> toward
                else -> null
            }
        }
}

data class NavRoute(
    val id: String,
    val index: Int,
    val isPrimary: Boolean,
    val destination: NavPlace,
    val points: List<RoutePoint>,
    val maneuvers: List<RouteManeuver>,
    val totalDistanceMiles: Double,
    val totalDurationSeconds: Double,
    val summaryVia: String
)

class RoutePreviewEngine(
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(18, TimeUnit.SECONDS)
        .build()
) {
    suspend fun fetchRoutes(
        originLat: Double,
        originLon: Double,
        destination: NavPlace
    ): Result<List<NavRoute>> = withContext(Dispatchers.IO) {
        try {
            val payload = JSONObject().apply {
                put(
                    "locations",
                    JSONArray().apply {
                        put(JSONObject().apply {
                            put("lat", originLat)
                            put("lon", originLon)
                        })
                        put(JSONObject().apply {
                            put("lat", destination.lat)
                            put("lon", destination.lon)
                        })
                    }
                )
                put("costing", "auto")
                put("alternates", 2)
                put(
                    "directions_options",
                    JSONObject().apply {
                        put("units", "miles")
                        put("language", "en-US")
                    }
                )
            }

            val request = Request.Builder()
                .url("https://valhalla1.openstreetmap.de/route")
                .header("User-Agent", "RazorNav/2.0 (Android)")
                .header("Content-Type", "application/json")
                .header("Accept", "application/json")
                .post(payload.toString().toRequestBody(JSON_MEDIA_TYPE))
                .build()

            client.newCall(request).execute().use { response ->
                val body = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    val msg = parseErrorMessage(body) ?: "Routing failed (HTTP ${response.code})"
                    return@withContext Result.failure(IOException(msg))
                }
                val routes = parseValhallaResponse(body, destination)
                if (routes.isEmpty()) {
                    return@withContext Result.failure(IOException("No drivable route returned."))
                }
                Result.success(routes)
            }
        } catch (t: Throwable) {
            Result.failure(t)
        }
    }

    private fun parseErrorMessage(body: String): String? = try {
        val obj = JSONObject(body)
        obj.optString("error").takeIf { it.isNotBlank() }
    } catch (_: Throwable) {
        null
    }

    private fun parseValhallaResponse(jsonBody: String, destination: NavPlace): List<NavRoute> {
        val root = JSONObject(jsonBody)
        val routes = ArrayList<NavRoute>(3)

        root.optJSONObject("trip")?.let { trip ->
            parseTrip(trip, index = 0, isPrimary = true, destination = destination)?.let(routes::add)
        }

        val alternates = root.optJSONArray("alternates")
        if (alternates != null) {
            for (i in 0 until alternates.length()) {
                val altWrapper = alternates.optJSONObject(i) ?: continue
                val altTrip = altWrapper.optJSONObject("trip") ?: continue
                parseTrip(
                    altTrip,
                    index = routes.size,
                    isPrimary = false,
                    destination = destination
                )?.let(routes::add)
            }
        }
        return routes
    }

    private fun parseTrip(
        trip: JSONObject,
        index: Int,
        isPrimary: Boolean,
        destination: NavPlace
    ): NavRoute? {
        val summary = trip.optJSONObject("summary") ?: return null
        val legs = trip.optJSONArray("legs") ?: return null
        if (legs.length() == 0) return null

        val leg = legs.optJSONObject(0) ?: return null
        val encodedShape = leg.optString("shape")
        if (encodedShape.isBlank()) return null

        val points = decodePolyline6(encodedShape)
        if (points.size < 2) return null

        val maneuversJson = leg.optJSONArray("maneuvers") ?: JSONArray()
        val maneuvers = ArrayList<RouteManeuver>(maneuversJson.length())
        for (i in 0 until maneuversJson.length()) {
            val m = maneuversJson.optJSONObject(i) ?: continue
            val type = m.optInt("type", 8)
            val streets = m.optJSONArray("street_names")
            val streetName = buildStreetLabel(streets)
            val sign = m.optJSONObject("sign")
            val exitNum = joinSignElements(sign?.optJSONArray("exit_number_elements"))
            val exitBranch = joinSignElements(sign?.optJSONArray("exit_branch_elements"))
            val exitToward = joinSignElements(sign?.optJSONArray("exit_toward_elements"))
                ?: joinSignElements(sign?.optJSONArray("exit_name_elements"))

            maneuvers.add(
                RouteManeuver(
                    index = i,
                    type = type,
                    direction = mapValhallaType(type),
                    instruction = m.optString("instruction").trim(),
                    verbalPreTransition = m.optString("verbal_pre_transition_instruction").trim(),
                    verbalPostTransition = m.optString("verbal_post_transition_instruction").trim(),
                    distanceMiles = m.optDouble("length", 0.0),
                    durationSeconds = m.optDouble("time", 0.0),
                    beginShapeIndex = m.optInt("begin_shape_index", 0),
                    endShapeIndex = m.optInt("end_shape_index", points.lastIndex),
                    streetName = streetName,
                    exitNumber = exitNum,
                    exitBranch = exitBranch,
                    exitToward = exitToward
                )
            )
        }

        val totalMiles = summary.optDouble("length", 0.0)
        val totalSeconds = summary.optDouble("time", 0.0)
        val viaRoads = maneuvers
            .map { it.streetName }
            .filter { it.isNotBlank() }
            .distinct()
            .take(3)
            .joinToString("; ")
            .let { if (it.isNotBlank()) "Via $it" else destination.address }

        return NavRoute(
            id = UUID.randomUUID().toString(),
            index = index,
            isPrimary = isPrimary,
            destination = destination,
            points = points,
            maneuvers = maneuvers,
            totalDistanceMiles = totalMiles,
            totalDurationSeconds = totalSeconds,
            summaryVia = viaRoads
        )
    }

    private fun buildStreetLabel(array: JSONArray?): String {
        if (array == null || array.length() == 0) return ""
        val parts = ArrayList<String>(array.length())
        for (i in 0 until array.length()) {
            val s = array.optString(i).trim()
            if (s.isNotEmpty()) parts.add(s)
        }
        return parts.take(2).joinToString(" / ")
    }

    private fun joinSignElements(array: JSONArray?): String? {
        if (array == null || array.length() == 0) return null
        val parts = ArrayList<String>(array.length())
        for (i in 0 until array.length()) {
            val obj = array.optJSONObject(i) ?: continue
            val text = obj.optString("text").trim()
            if (text.isNotEmpty()) parts.add(text)
        }
        return parts.take(2).joinToString(" / ").takeIf { it.isNotEmpty() }
    }

    private fun mapValhallaType(type: Int): ManeuverDirection = when (type) {
        1, 2, 3 -> ManeuverDirection.START
        4, 5, 6 -> ManeuverDirection.DESTINATION
        7, 8, 22 -> ManeuverDirection.STRAIGHT
        9, 23 -> ManeuverDirection.SLIGHT_RIGHT
        10 -> ManeuverDirection.RIGHT
        11 -> ManeuverDirection.SHARP_RIGHT
        12 -> ManeuverDirection.UTURN_RIGHT
        13 -> ManeuverDirection.UTURN_LEFT
        14 -> ManeuverDirection.SHARP_LEFT
        15 -> ManeuverDirection.LEFT
        16, 24 -> ManeuverDirection.SLIGHT_LEFT
        17, 18 -> ManeuverDirection.RAMP_RIGHT
        19 -> ManeuverDirection.RAMP_LEFT
        20 -> ManeuverDirection.EXIT_RIGHT
        21 -> ManeuverDirection.EXIT_LEFT
        25, 37, 38 -> ManeuverDirection.MERGE
        26, 27 -> ManeuverDirection.ROUNDABOUT
        else -> ManeuverDirection.STRAIGHT
    }

    companion object {
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()

        fun decodePolyline6(encoded: String): List<RoutePoint> {
            val points = ArrayList<RoutePoint>(encoded.length / 4)
            var index = 0
            val len = encoded.length
            var lat = 0
            var lon = 0

            while (index < len) {
                var shift = 0
                var result = 0
                var b: Int
                do {
                    if (index >= len) break
                    b = encoded[index++].code - 63
                    result = result or ((b and 0x1f) shl shift)
                    shift += 5
                } while (b >= 0x20)
                val dLat = if ((result and 1) != 0) (result shr 1).inv() else (result shr 1)
                lat += dLat

                shift = 0
                result = 0
                do {
                    if (index >= len) break
                    b = encoded[index++].code - 63
                    result = result or ((b and 0x1f) shl shift)
                    shift += 5
                } while (b >= 0x20)
                val dLon = if ((result and 1) != 0) (result shr 1).inv() else (result shr 1)
                lon += dLon

                points.add(RoutePoint(lat / 1_000_000.0, lon / 1_000_000.0))
            }
            return points
        }
    }
}

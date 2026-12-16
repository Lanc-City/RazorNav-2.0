package com.razor.nav2.search

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

data class NavPlace(
    val id: String,
    val name: String,
    val address: String,
    val lat: Double,
    val lon: Double,
    val category: String = "",
    val distanceMiles: Double? = null
)

class RouteSearchEngine(
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(12, TimeUnit.SECONDS)
        .build()
) {
    suspend fun search(
        query: String,
        biasLat: Double?,
        biasLon: Double?,
        limit: Int = 10
    ): Result<List<NavPlace>> = withContext(Dispatchers.IO) {
        val trimmed = query.trim()
        if (trimmed.length < 2) {
            return@withContext Result.success(emptyList())
        }

        try {
            val urlBuilder = "https://photon.komoot.io/api/".toHttpUrl().newBuilder()
                .addQueryParameter("q", trimmed)
                .addQueryParameter("limit", limit.toString())
                .addQueryParameter("lang", "en")

            if (biasLat != null && biasLon != null) {
                urlBuilder.addQueryParameter("lat", biasLat.toString())
                urlBuilder.addQueryParameter("lon", biasLon.toString())
            }

            val request = Request.Builder()
                .url(urlBuilder.build())
                .header("User-Agent", "RazorNav/2.0 (Android)")
                .header("Accept", "application/json")
                .get()
                .build()

            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    return@withContext Result.failure(
                        IOException("Search failed with HTTP ${response.code}")
                    )
                }
                val body = response.body?.string().orEmpty()
                val parsed = parsePhotonResponse(body, biasLat, biasLon)
                Result.success(parsed)
            }
        } catch (t: Throwable) {
            Result.failure(t)
        }
    }

    private fun parsePhotonResponse(
        jsonBody: String,
        biasLat: Double?,
        biasLon: Double?
    ): List<NavPlace> {
        val root = JSONObject(jsonBody)
        val features = root.optJSONArray("features") ?: return emptyList()
        val seenKeys = HashSet<String>()
        val results = ArrayList<NavPlace>(features.length())

        for (i in 0 until features.length()) {
            val feature = features.optJSONObject(i) ?: continue
            val geometry = feature.optJSONObject("geometry") ?: continue
            val coords = geometry.optJSONArray("coordinates") ?: continue
            if (coords.length() < 2) continue

            val lon = coords.optDouble(0, Double.NaN)
            val lat = coords.optDouble(1, Double.NaN)
            if (lat.isNaN() || lon.isNaN()) continue

            val props = feature.optJSONObject("properties") ?: JSONObject()
            val rawName = props.optString("name").trim()
            val houseNumber = props.optString("housenumber").trim()
            val street = props.optString("street").trim()
            val city = props.optString("city").trim()
                .ifEmpty { props.optString("town").trim() }
                .ifEmpty { props.optString("village").trim() }
                .ifEmpty { props.optString("county").trim() }
            val state = props.optString("state").trim()
            val postcode = props.optString("postcode").trim()
            val country = props.optString("country").trim()

            val streetLine = listOf(houseNumber, street)
                .filter { it.isNotEmpty() }
                .joinToString(" ")

            val displayName = rawName.ifEmpty {
                streetLine.ifEmpty {
                    city.ifEmpty { state.ifEmpty { "Pinned Location" } }
                }
            }

            val addressParts = LinkedHashSet<String>()
            if (streetLine.isNotEmpty() && !streetLine.equals(displayName, ignoreCase = true)) {
                addressParts.add(streetLine)
            }
            if (city.isNotEmpty() && !city.equals(displayName, ignoreCase = true)) {
                addressParts.add(city)
            }
            if (state.isNotEmpty() && !state.equals(displayName, ignoreCase = true)) {
                addressParts.add(state)
            }
            if (postcode.isNotEmpty()) {
                addressParts.add(postcode)
            }
            if (addressParts.isEmpty() && country.isNotEmpty()) {
                addressParts.add(country)
            }

            val address = addressParts.joinToString(", ").ifEmpty {
                "%.5f, %.5f".format(lat, lon)
            }

            val dedupKey = "${displayName.lowercase()}|${address.lowercase()}"
            if (!seenKeys.add(dedupKey)) continue

            val osmId = props.optLong("osm_id", 0L)
            val id = if (osmId != 0L) "${osmId}_${lat}_$lon" else "${lat}_$lon"
            val category = props.optString("osm_value").trim()
                .ifEmpty { props.optString("osm_key").trim() }

            val dist = if (biasLat != null && biasLon != null) {
                haversineMiles(biasLat, biasLon, lat, lon)
            } else {
                null
            }

            results.add(
                NavPlace(
                    id = id,
                    name = displayName,
                    address = address,
                    lat = lat,
                    lon = lon,
                    category = category,
                    distanceMiles = dist
                )
            )
        }
        return results
    }

    companion object {
        fun haversineMiles(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
            val earthRadiusMiles = 3958.7613
            val dLat = Math.toRadians(lat2 - lat1)
            val dLon = Math.toRadians(lon2 - lon1)
            val a = sin(dLat / 2).pow(2) +
                cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) *
                sin(dLon / 2).pow(2)
            val c = 2 * atan2(sqrt(a), sqrt(1 - a))
            return earthRadiusMiles * c
        }
    }
}

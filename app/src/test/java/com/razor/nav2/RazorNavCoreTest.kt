package com.razor.nav2

import com.razor.nav2.map.MapStyleResolver
import com.razor.nav2.preview.RoutePreviewEngine
import com.razor.nav2.search.RouteSearchEngine
import com.razor.nav2.settings.MapThemeMode
import com.razor.nav2.settings.ThemePreference
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

class RazorNavCoreTest {

    @Test
    fun decodePolyline6_decodesKnownCoordinates() {
        // Valhalla precision-6 encoded polyline for [(39.9612, -76.7277), (39.9650, -76.7200)]
        // Let's encode a simple known pair inline to verify exact round-trip precision
        val lat1 = 39961200
        val lon1 = -76727700
        val lat2 = 39965000
        val lon2 = -76720000
        val encoded = buildString {
            append(encodeSigned(lat1))
            append(encodeSigned(lon1))
            append(encodeSigned(lat2 - lat1))
            append(encodeSigned(lon2 - lon1))
        }

        val decoded = RoutePreviewEngine.decodePolyline6(encoded)
        assertEquals(2, decoded.size)
        assertEquals(39.9612, decoded[0].lat, 1e-6)
        assertEquals(-76.7277, decoded[0].lon, 1e-6)
        assertEquals(39.9650, decoded[1].lat, 1e-6)
        assertEquals(-76.7200, decoded[1].lon, 1e-6)
    }

    @Test
    fun mapStyleResolver_respectsAutoCarDarkModeAndClock() {
        val noon = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 12)
            set(Calendar.MINUTE, 0)
        }
        val dusk = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 18)
            set(Calendar.MINUTE, 30)
        }
        val night = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 22)
            set(Calendar.MINUTE, 15)
        }

        assertEquals(
            MapThemeMode.DAY.assetUri,
            MapStyleResolver.resolveStyleUri(ThemePreference.AUTO, isCarDarkMode = false, calendar = noon)
        )
        assertEquals(
            MapThemeMode.NIGHT.assetUri,
            MapStyleResolver.resolveStyleUri(ThemePreference.AUTO, isCarDarkMode = true, calendar = noon)
        )
        assertEquals(
            MapThemeMode.DUSK.assetUri,
            MapStyleResolver.resolveStyleUri(ThemePreference.AUTO, isCarDarkMode = null, calendar = dusk)
        )
        assertEquals(
            MapThemeMode.NIGHT.assetUri,
            MapStyleResolver.resolveStyleUri(ThemePreference.AUTO, isCarDarkMode = null, calendar = night)
        )
        assertEquals(
            MapThemeMode.DUSK.assetUri,
            MapStyleResolver.resolveStyleUri(ThemePreference.DUSK, isCarDarkMode = false, calendar = noon)
        )
    }

    @Test
    fun haversineMiles_returnsReasonableDistance() {
        val miles = RouteSearchEngine.haversineMiles(40.7128, -74.0060, 39.9526, -75.1652)
        assertTrue("Expected NYC-to-Philly ~80 miles, got $miles", miles in 75.0..90.0)
    }

    private fun encodeSigned(value: Int): String {
        var v = if (value < 0) (value shl 1).inv() else (value shl 1)
        val out = StringBuilder()
        while (v >= 0x20) {
            out.append(((0x20 or (v and 0x1f)) + 63).toChar())
            v = v ushr 5
        }
        out.append((v + 63).toChar())
        return out.toString()
    }
}

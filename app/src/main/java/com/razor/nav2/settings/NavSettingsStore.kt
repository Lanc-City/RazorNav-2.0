package com.razor.nav2.settings

import android.content.Context
import android.content.SharedPreferences
import com.razor.nav2.search.NavPlace
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject

data class NavSettings(
    val themePreference: ThemePreference = ThemePreference.AUTO,
    val voiceGuidanceMode: VoiceGuidanceMode = VoiceGuidanceMode.NORMAL,
    val distanceUnit: DistanceUnit = DistanceUnit.MILES,
    val homePlace: NavPlace? = null,
    val workPlace: NavPlace? = null,
    val recentPlaces: List<NavPlace> = emptyList()
)

class NavSettingsStore(context: Context) {

    private val prefs: SharedPreferences = context.applicationContext
        .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _settings = MutableStateFlow(loadFromPrefs())
    val settings: StateFlow<NavSettings> = _settings.asStateFlow()

    fun setThemePreference(preference: ThemePreference) {
        prefs.edit().putString(KEY_THEME_PREF, preference.name).apply()
        _settings.value = _settings.value.copy(themePreference = preference)
    }

    fun setVoiceGuidanceMode(mode: VoiceGuidanceMode) {
        prefs.edit().putString(KEY_VOICE_MODE, mode.name).apply()
        _settings.value = _settings.value.copy(voiceGuidanceMode = mode)
    }

    fun cycleVoiceGuidanceMode(): VoiceGuidanceMode {
        val modes = VoiceGuidanceMode.entries
        val current = _settings.value.voiceGuidanceMode
        val next = modes[(modes.indexOf(current) + 1) % modes.size]
        setVoiceGuidanceMode(next)
        return next
    }

    fun setDistanceUnit(unit: DistanceUnit) {
        prefs.edit().putString(KEY_DISTANCE_UNIT, unit.name).apply()
        _settings.value = _settings.value.copy(distanceUnit = unit)
    }

    fun saveHomePlace(place: NavPlace?) {
        if (place == null) {
            prefs.edit().remove(KEY_HOME_PLACE).apply()
        } else {
            prefs.edit().putString(KEY_HOME_PLACE, placeToJson(place).toString()).apply()
        }
        _settings.value = _settings.value.copy(homePlace = place)
    }

    fun saveWorkPlace(place: NavPlace?) {
        if (place == null) {
            prefs.edit().remove(KEY_WORK_PLACE).apply()
        } else {
            prefs.edit().putString(KEY_WORK_PLACE, placeToJson(place).toString()).apply()
        }
        _settings.value = _settings.value.copy(workPlace = place)
    }

    fun recordRecentPlace(place: NavPlace) {
        val current = _settings.value.recentPlaces.toMutableList()
        current.removeAll {
            it.id == place.id ||
                (it.name.equals(place.name, ignoreCase = true) &&
                    it.address.equals(place.address, ignoreCase = true))
        }
        current.add(0, place.copy(distanceMiles = null))
        val trimmed = current.take(MAX_RECENTS)
        val array = JSONArray()
        trimmed.forEach { array.put(placeToJson(it)) }
        prefs.edit().putString(KEY_RECENT_PLACES, array.toString()).apply()
        _settings.value = _settings.value.copy(recentPlaces = trimmed)
    }

    fun clearRecents() {
        prefs.edit().remove(KEY_RECENT_PLACES).apply()
        _settings.value = _settings.value.copy(recentPlaces = emptyList())
    }

    private fun loadFromPrefs(): NavSettings {
        val themeName = prefs.getString(KEY_THEME_PREF, ThemePreference.AUTO.name)
        val theme = ThemePreference.entries.firstOrNull { it.name == themeName }
            ?: ThemePreference.AUTO

        val voiceName = prefs.getString(KEY_VOICE_MODE, VoiceGuidanceMode.NORMAL.name)
        val voice = VoiceGuidanceMode.entries.firstOrNull { it.name == voiceName }
            ?: VoiceGuidanceMode.NORMAL

        val unitName = prefs.getString(KEY_DISTANCE_UNIT, DistanceUnit.MILES.name)
        val unit = DistanceUnit.entries.firstOrNull { it.name == unitName }
            ?: DistanceUnit.MILES

        val home = prefs.getString(KEY_HOME_PLACE, null)?.let(::jsonToPlace)
        val work = prefs.getString(KEY_WORK_PLACE, null)?.let(::jsonToPlace)
        val recents = prefs.getString(KEY_RECENT_PLACES, null)?.let(::jsonToPlaceList)
            ?: emptyList()

        return NavSettings(
            themePreference = theme,
            voiceGuidanceMode = voice,
            distanceUnit = unit,
            homePlace = home,
            workPlace = work,
            recentPlaces = recents
        )
    }

    private fun placeToJson(place: NavPlace): JSONObject = JSONObject().apply {
        put("id", place.id)
        put("name", place.name)
        put("address", place.address)
        put("lat", place.lat)
        put("lon", place.lon)
        put("category", place.category)
    }

    private fun jsonToPlace(raw: String): NavPlace? = try {
        val obj = JSONObject(raw)
        NavPlace(
            id = obj.getString("id"),
            name = obj.getString("name"),
            address = obj.getString("address"),
            lat = obj.getDouble("lat"),
            lon = obj.getDouble("lon"),
            category = obj.optString("category", "")
        )
    } catch (_: Throwable) {
        null
    }

    private fun jsonToPlaceList(raw: String): List<NavPlace> = try {
        val arr = JSONArray(raw)
        buildList(arr.length()) {
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                jsonToPlace(obj.toString())?.let(::add)
            }
        }
    } catch (_: Throwable) {
        emptyList()
    }

    companion object {
        private const val PREFS_NAME = "razornav2_prefs"
        private const val KEY_THEME_PREF = "theme_preference"
        private const val KEY_VOICE_MODE = "voice_guidance_mode"
        private const val KEY_DISTANCE_UNIT = "distance_unit"
        private const val KEY_HOME_PLACE = "home_place"
        private const val KEY_WORK_PLACE = "work_place"
        private const val KEY_RECENT_PLACES = "recent_places"
        private const val MAX_RECENTS = 15
    }
}

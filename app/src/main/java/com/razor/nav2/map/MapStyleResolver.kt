package com.razor.nav2.map

import com.razor.nav2.settings.MapThemeMode
import com.razor.nav2.settings.ThemePreference
import java.util.Calendar

object MapStyleResolver {

    fun resolveThemeMode(
        preference: ThemePreference,
        isCarDarkMode: Boolean?,
        calendar: Calendar = Calendar.getInstance()
    ): MapThemeMode {
        return when (preference) {
            ThemePreference.DAY -> MapThemeMode.DAY
            ThemePreference.DUSK -> MapThemeMode.DUSK
            ThemePreference.NIGHT -> MapThemeMode.NIGHT
            ThemePreference.AUTO -> {
                val hour = calendar.get(Calendar.HOUR_OF_DAY)
                val minute = calendar.get(Calendar.MINUTE)
                val minutesOfDay = hour * 60 + minute

                val isDawnOrDusk = (minutesOfDay in (5 * 60 + 30) until (7 * 60)) ||
                    (minutesOfDay in (17 * 60 + 30) until (20 * 60))
                val isNightClock = minutesOfDay >= 20 * 60 || minutesOfDay < (5 * 60 + 30)

                when (isCarDarkMode) {
                    true -> if (isDawnOrDusk) MapThemeMode.DUSK else MapThemeMode.NIGHT
                    false -> if (isDawnOrDusk) MapThemeMode.DUSK else MapThemeMode.DAY
                    null -> when {
                        isNightClock -> MapThemeMode.NIGHT
                        isDawnOrDusk -> MapThemeMode.DUSK
                        else -> MapThemeMode.DAY
                    }
                }
            }
        }
    }

    fun resolveStyleUri(
        preference: ThemePreference,
        isCarDarkMode: Boolean?,
        calendar: Calendar = Calendar.getInstance()
    ): String = resolveThemeMode(preference, isCarDarkMode, calendar).assetUri
}

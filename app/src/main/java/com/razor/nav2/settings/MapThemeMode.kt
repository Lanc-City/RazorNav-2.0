package com.razor.nav2.settings

enum class ThemePreference(val label: String) {
    AUTO("Auto"),
    DAY("Day"),
    DUSK("Dusk"),
    NIGHT("Night")
}

enum class MapThemeMode(
    val label: String,
    val assetFileName: String
) {
    DAY("Day", "razornav_day.json"),
    DUSK("Dusk", "razornav_dusk.json"),
    NIGHT("Night", "razornav_night.json");

    val assetUri: String
        get() = "asset://$assetFileName"
}

enum class VoiceGuidanceMode(val label: String) {
    NORMAL("Normal"),
    LESS_CHATTY("Less chatty"),
    ONLY_ALERTS("Only alerts"),
    OFF("Off")
}

enum class DistanceUnit(val label: String, val speedSuffix: String) {
    MILES("Miles", "MPH"),
    KILOMETERS("Kilometers", "KM/H")
}

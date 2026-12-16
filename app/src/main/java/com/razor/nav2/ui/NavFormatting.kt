package com.razor.nav2.ui

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MergeType
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.ForkLeft
import androidx.compose.material.icons.filled.ForkRight
import androidx.compose.material.icons.filled.RoundaboutRight
import androidx.compose.material.icons.filled.TurnLeft
import androidx.compose.material.icons.filled.TurnRight
import androidx.compose.material.icons.filled.TurnSharpLeft
import androidx.compose.material.icons.filled.TurnSharpRight
import androidx.compose.material.icons.filled.TurnSlightLeft
import androidx.compose.material.icons.filled.TurnSlightRight
import androidx.compose.material.icons.filled.UTurnLeft
import androidx.compose.material.icons.filled.UTurnRight
import androidx.compose.ui.graphics.vector.ImageVector
import com.razor.nav2.preview.ManeuverDirection
import com.razor.nav2.settings.DistanceUnit
import java.text.DateFormat
import java.util.Date
import kotlin.math.roundToInt

object NavFormatting {

    fun formatManeuverDistance(miles: Double, unit: DistanceUnit): String {
        return when (unit) {
            DistanceUnit.MILES -> {
                val feet = miles * 5280.0
                when {
                    miles >= 10.0 -> "${miles.roundToInt()} mi"
                    miles >= 0.25 -> "${"%.1f".format(miles)} mi"
                    feet >= 150 -> "${((feet / 50.0).roundToInt() * 50)} ft"
                    else -> "100 ft"
                }
            }
            DistanceUnit.KILOMETERS -> {
                val km = miles * 1.60934
                val meters = km * 1000.0
                when {
                    km >= 10.0 -> "${km.roundToInt()} km"
                    km >= 0.3 -> "${"%.1f".format(km)} km"
                    else -> "${((meters / 25.0).roundToInt() * 25).coerceAtLeast(25)} m"
                }
            }
        }
    }

    fun formatSummaryDistance(miles: Double, unit: DistanceUnit): String {
        return when (unit) {
            DistanceUnit.MILES -> if (miles >= 10.0) "${miles.roundToInt()} mi" else "${"%.1f".format(miles)} mi"
            DistanceUnit.KILOMETERS -> {
                val km = miles * 1.60934
                if (km >= 10.0) "${km.roundToInt()} km" else "${"%.1f".format(km)} km"
            }
        }
    }

    fun formatDuration(seconds: Double): String {
        val totalMin = (seconds / 60.0).roundToInt().coerceAtLeast(1)
        val hrs = totalMin / 60
        val mins = totalMin % 60
        return if (hrs > 0) "${hrs} hr ${mins} min" else "$totalMin min"
    }

    fun formatEta(epochMillis: Long): String =
        DateFormat.getTimeInstance(DateFormat.SHORT).format(Date(epochMillis))

    fun maneuverIcon(direction: ManeuverDirection?): ImageVector = when (direction) {
        ManeuverDirection.DESTINATION -> Icons.Default.Flag
        ManeuverDirection.SLIGHT_RIGHT -> Icons.Default.TurnSlightRight
        ManeuverDirection.RIGHT -> Icons.Default.TurnRight
        ManeuverDirection.SHARP_RIGHT -> Icons.Default.TurnSharpRight
        ManeuverDirection.UTURN_RIGHT -> Icons.Default.UTurnRight
        ManeuverDirection.UTURN_LEFT -> Icons.Default.UTurnLeft
        ManeuverDirection.SHARP_LEFT -> Icons.Default.TurnSharpLeft
        ManeuverDirection.LEFT -> Icons.Default.TurnLeft
        ManeuverDirection.SLIGHT_LEFT -> Icons.Default.TurnSlightLeft
        ManeuverDirection.RAMP_RIGHT, ManeuverDirection.EXIT_RIGHT -> Icons.Default.ForkRight
        ManeuverDirection.RAMP_LEFT, ManeuverDirection.EXIT_LEFT -> Icons.Default.ForkLeft
        ManeuverDirection.MERGE -> Icons.AutoMirrored.Filled.MergeType
        ManeuverDirection.ROUNDABOUT -> Icons.Default.RoundaboutRight
        ManeuverDirection.START, ManeuverDirection.STRAIGHT, null -> Icons.Default.ArrowUpward
    }
}

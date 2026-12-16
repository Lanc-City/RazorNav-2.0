package com.example.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color

@Immutable
data class NavHudColors(
    val hudSurface: Color,
    val hudSurfaceElevated: Color,
    val hudSurfaceMuted: Color,
    val hudOnSurface: Color,
    val hudOnSurfaceSecondary: Color,
    val hudDivider: Color,
    val primaryAccent: Color,
    val onPrimaryAccent: Color,
    val turnCardContainer: Color,
    val turnCardOnContainer: Color,
    val exitBadgeContainer: Color,
    val exitBadgeText: Color,
    val etaHighlight: Color,
    val dangerContainer: Color,
    val onDangerContainer: Color,
    val routeCyan: Color,
    val routeCasing: Color
)

val DayHudColors = NavHudColors(
    hudSurface = Color(0xFFF8FAFC),
    hudSurfaceElevated = Color(0xFFFFFFFF),
    hudSurfaceMuted = Color(0xFFE2E8F0),
    hudOnSurface = Color(0xFF0F172A),
    hudOnSurfaceSecondary = Color(0xFF475569),
    hudDivider = Color(0xFFCBD5E1),
    primaryAccent = Color(0xFF0284C7),
    onPrimaryAccent = Color(0xFFFFFFFF),
    turnCardContainer = Color(0xFF0F172A),
    turnCardOnContainer = Color(0xFFF8FAFC),
    exitBadgeContainer = Color(0xFF0284C7),
    exitBadgeText = Color(0xFFFFFFFF),
    etaHighlight = Color(0xFF15803D),
    dangerContainer = Color(0xFFDC2626),
    onDangerContainer = Color(0xFFFFFFFF),
    routeCyan = Color(0xFF00B4D8),
    routeCasing = Color(0xFF0369A1)
)

val DuskHudColors = NavHudColors(
    hudSurface = Color(0xFF1B2238),
    hudSurfaceElevated = Color(0xFF252E4A),
    hudSurfaceMuted = Color(0xFF313D61),
    hudOnSurface = Color(0xFFF8FAFC),
    hudOnSurfaceSecondary = Color(0xFFCBD5E1),
    hudDivider = Color(0xFF3B4973),
    primaryAccent = Color(0xFF00D8FF),
    onPrimaryAccent = Color(0xFF06131F),
    turnCardContainer = Color(0xFF1E253D),
    turnCardOnContainer = Color(0xFFF8FAFC),
    exitBadgeContainer = Color(0xFFFB923C),
    exitBadgeText = Color(0xFF111827),
    etaHighlight = Color(0xFF4ADE80),
    dangerContainer = Color(0xFFEF4444),
    onDangerContainer = Color(0xFFFFFFFF),
    routeCyan = Color(0xFF00D8FF),
    routeCasing = Color(0xFF0284C7)
)

val NightHudColors = NavHudColors(
    hudSurface = Color(0xFF131A26),
    hudSurfaceElevated = Color(0xFF1C2536),
    hudSurfaceMuted = Color(0xFF263248),
    hudOnSurface = Color(0xFFF8FAFC),
    hudOnSurfaceSecondary = Color(0xFF94A3B8),
    hudDivider = Color(0xFF2A364B),
    primaryAccent = Color(0xFF00D8FF),
    onPrimaryAccent = Color(0xFF04131E),
    turnCardContainer = Color(0xFF131A26),
    turnCardOnContainer = Color(0xFFF8FAFC),
    exitBadgeContainer = Color(0xFF00D8FF),
    exitBadgeText = Color(0xFF04131E),
    etaHighlight = Color(0xFF22C55E),
    dangerContainer = Color(0xFFEF4444),
    onDangerContainer = Color(0xFFFFFFFF),
    routeCyan = Color(0xFF00D8FF),
    routeCasing = Color(0xFF0369A1)
)

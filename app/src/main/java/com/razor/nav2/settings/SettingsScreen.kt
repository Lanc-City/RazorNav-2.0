package com.razor.nav2.settings

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.BrightnessAuto
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.NightsStay
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Straighten
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material.icons.filled.WbTwilight
import androidx.compose.material.icons.filled.Work
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.theme.LocalNavHudColors
import com.razor.nav2.sync.NavSyncState

@Composable
fun SettingsScreen(
    state: NavSyncState,
    onClose: () -> Unit,
    onSetThemePreference: (ThemePreference) -> Unit,
    onSetVoiceMode: (VoiceGuidanceMode) -> Unit,
    onSetDistanceUnit: (DistanceUnit) -> Unit,
    onSetHomeClick: () -> Unit,
    onClearHome: () -> Unit,
    onSetWorkClick: () -> Unit,
    onClearWork: () -> Unit,
    onClearRecents: () -> Unit,
    onRequestForegroundLocation: () -> Unit,
    onRequestBackgroundLocation: () -> Unit,
    onRequestNotifications: () -> Unit,
    onOpenAppSettings: () -> Unit
) {
    BackHandler { onClose() }

    val hud = LocalNavHudColors.current
    val settings = state.settings
    val isAuto = settings.themePreference == ThemePreference.AUTO

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(hud.hudSurface)
            .windowInsetsPadding(WindowInsets.safeDrawing)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 620.dp)
                .align(Alignment.TopCenter)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onClose,
                    modifier = Modifier.testTag("settings_back_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = stringResource(R.string.cancel),
                        tint = hud.hudOnSurface
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.settings_title),
                    style = MaterialTheme.typography.headlineSmall,
                    color = hud.hudOnSurface
                )
                Spacer(modifier = Modifier.weight(1f))
                if (state.isCarConnected) {
                    Surface(
                        color = hud.primaryAccent.copy(alpha = 0.16f),
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Default.DirectionsCar,
                                contentDescription = "Android Auto connected",
                                tint = hud.primaryAccent,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Car Synced",
                                style = MaterialTheme.typography.labelMedium,
                                color = hud.primaryAccent
                            )
                        }
                    }
                }
            }

            HorizontalDivider(color = hud.hudDivider)

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // Map Theme Mode Card
                Card(
                    colors = CardDefaults.cardColors(containerColor = hud.hudSurfaceElevated),
                    shape = RoundedCornerShape(20.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Default.BrightnessAuto,
                                    contentDescription = null,
                                    tint = hud.primaryAccent
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Column {
                                    Text(
                                        text = stringResource(R.string.map_theme_section),
                                        style = MaterialTheme.typography.titleMedium,
                                        color = hud.hudOnSurface
                                    )
                                    Text(
                                        text = "Active: ${state.resolvedTheme.label}",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = hud.hudOnSurfaceSecondary
                                    )
                                }
                            }
                            Switch(
                                checked = isAuto,
                                onCheckedChange = { checked ->
                                    if (checked) {
                                        onSetThemePreference(ThemePreference.AUTO)
                                    } else {
                                        val manual = when (state.resolvedTheme) {
                                            MapThemeMode.DAY -> ThemePreference.DAY
                                            MapThemeMode.DUSK -> ThemePreference.DUSK
                                            MapThemeMode.NIGHT -> ThemePreference.NIGHT
                                        }
                                        onSetThemePreference(manual)
                                    }
                                },
                                modifier = Modifier.testTag("theme_auto_switch")
                            )
                        }

                        Text(
                            text = if (isAuto) {
                                "Auto uses Android Auto dark mode and local time of day."
                            } else {
                                "Manual theme locked. Select Day, Dusk, or Night:"
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = hud.hudOnSurfaceSecondary
                        )

                        if (!isAuto) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                ThemeChoiceCard(
                                    label = stringResource(R.string.theme_day),
                                    swatch = Color(0xFFF3F5F8),
                                    icon = Icons.Default.WbSunny,
                                    selected = settings.themePreference == ThemePreference.DAY,
                                    onClick = { onSetThemePreference(ThemePreference.DAY) },
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("theme_day_option")
                                )
                                ThemeChoiceCard(
                                    label = stringResource(R.string.theme_dusk),
                                    swatch = Color(0xFF1E253D),
                                    icon = Icons.Default.WbTwilight,
                                    selected = settings.themePreference == ThemePreference.DUSK,
                                    onClick = { onSetThemePreference(ThemePreference.DUSK) },
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("theme_dusk_option")
                                )
                                ThemeChoiceCard(
                                    label = stringResource(R.string.theme_night),
                                    swatch = Color(0xFF080C14),
                                    icon = Icons.Default.NightsStay,
                                    selected = settings.themePreference == ThemePreference.NIGHT,
                                    onClick = { onSetThemePreference(ThemePreference.NIGHT) },
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("theme_night_option")
                                )
                            }
                        }
                    }
                }

                // Voice Guidance Card
                Card(
                    colors = CardDefaults.cardColors(containerColor = hud.hudSurfaceElevated),
                    shape = RoundedCornerShape(20.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = if (settings.voiceGuidanceMode == VoiceGuidanceMode.OFF) {
                                    Icons.AutoMirrored.Filled.VolumeOff
                                } else {
                                    Icons.AutoMirrored.Filled.VolumeUp
                                },
                                contentDescription = null,
                                tint = hud.primaryAccent
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = stringResource(R.string.voice_guidance_section),
                                style = MaterialTheme.typography.titleMedium,
                                color = hud.hudOnSurface
                            )
                        }

                        VoiceGuidanceMode.entries.forEach { mode ->
                            val selected = settings.voiceGuidanceMode == mode
                            val subtitle = when (mode) {
                                VoiceGuidanceMode.NORMAL -> "Full distance callouts, street names, and exits"
                                VoiceGuidanceMode.LESS_CHATTY -> "Immediate turn and highway exit prompts only"
                                VoiceGuidanceMode.ONLY_ALERTS -> "Reroutes, exits, and arrival alerts only"
                                VoiceGuidanceMode.OFF -> "Mute all spoken navigation prompts"
                            }
                            Surface(
                                onClick = { onSetVoiceMode(mode) },
                                color = if (selected) hud.primaryAccent.copy(alpha = 0.14f) else hud.hudSurfaceMuted,
                                shape = RoundedCornerShape(14.dp),
                                border = if (selected) BorderStroke(1.5.dp, hud.primaryAccent) else null,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("voice_mode_${mode.name.lowercase()}")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = mode.label,
                                            style = MaterialTheme.typography.labelLarge,
                                            color = hud.hudOnSurface
                                        )
                                        Text(
                                            text = subtitle,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = hud.hudOnSurfaceSecondary
                                        )
                                    }
                                    if (selected) {
                                        Icon(
                                            imageVector = Icons.Default.CheckCircle,
                                            contentDescription = "Selected",
                                            tint = hud.primaryAccent
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Distance Units Card
                Card(
                    colors = CardDefaults.cardColors(containerColor = hud.hudSurfaceElevated),
                    shape = RoundedCornerShape(20.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Default.Straighten,
                                contentDescription = null,
                                tint = hud.primaryAccent
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = "Distance & Speed Units",
                                style = MaterialTheme.typography.titleMedium,
                                color = hud.hudOnSurface
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            DistanceUnit.entries.forEach { unit ->
                                val selected = settings.distanceUnit == unit
                                Surface(
                                    onClick = { onSetDistanceUnit(unit) },
                                    color = if (selected) hud.primaryAccent else hud.hudSurfaceMuted,
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("unit_${unit.name.lowercase()}")
                                ) {
                                    Box(
                                        modifier = Modifier.padding(vertical = 12.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = "${unit.label} (${unit.speedSuffix})",
                                            style = MaterialTheme.typography.labelLarge,
                                            color = if (selected) hud.onPrimaryAccent else hud.hudOnSurface
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Saved Places Card
                Card(
                    colors = CardDefaults.cardColors(containerColor = hud.hudSurfaceElevated),
                    shape = RoundedCornerShape(20.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.saved_places_section),
                            style = MaterialTheme.typography.titleMedium,
                            color = hud.hudOnSurface
                        )

                        SavedPlaceRow(
                            icon = Icons.Default.Home,
                            title = stringResource(R.string.shortcut_home),
                            subtitle = settings.homePlace?.address ?: "Tap to set Home address",
                            hasValue = settings.homePlace != null,
                            onRowClick = onSetHomeClick,
                            onClearClick = onClearHome
                        )

                        SavedPlaceRow(
                            icon = Icons.Default.Work,
                            title = stringResource(R.string.shortcut_work),
                            subtitle = settings.workPlace?.address ?: "Tap to set Work address",
                            hasValue = settings.workPlace != null,
                            onRowClick = onSetWorkClick,
                            onClearClick = onClearWork
                        )

                        if (settings.recentPlaces.isNotEmpty()) {
                            OutlinedButton(
                                onClick = onClearRecents,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("clear_recents_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.DeleteOutline,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "${stringResource(R.string.clear_recents)} (${settings.recentPlaces.size})"
                                )
                            }
                        }
                    }
                }

                // Permissions Status Card
                Card(
                    colors = CardDefaults.cardColors(containerColor = hud.hudSurfaceElevated),
                    shape = RoundedCornerShape(20.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "Permissions",
                            style = MaterialTheme.typography.titleMedium,
                            color = hud.hudOnSurface
                        )
                        PermissionStatusRow(
                            label = "Precise GPS Location",
                            granted = state.permissions.hasFineLocation,
                            actionLabel = if (!state.permissions.hasFineLocation) "Grant" else null,
                            onAction = onRequestForegroundLocation
                        )
                        PermissionStatusRow(
                            label = "Background Navigation Location",
                            granted = state.permissions.hasBackgroundLocation,
                            actionLabel = if (state.permissions.hasFineLocation && !state.permissions.hasBackgroundLocation) "Allow" else null,
                            onAction = onRequestBackgroundLocation
                        )
                        PermissionStatusRow(
                            label = "Navigation Notifications",
                            granted = state.permissions.hasPostNotifications,
                            actionLabel = if (!state.permissions.hasPostNotifications) "Allow" else null,
                            onAction = onRequestNotifications
                        )
                        PermissionStatusRow(
                            label = "Foreground Location Service & Internet",
                            granted = state.permissions.hasForegroundServiceLocation && state.permissions.hasInternet,
                            actionLabel = null,
                            onAction = {}
                        )
                        OutlinedButton(
                            onClick = onOpenAppSettings,
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = hud.primaryAccent),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(stringResource(R.string.open_settings))
                        }
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }
}

@Composable
private fun ThemeChoiceCard(
    label: String,
    swatch: Color,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val hud = LocalNavHudColors.current
    Surface(
        onClick = onClick,
        color = if (selected) hud.primaryAccent.copy(alpha = 0.16f) else hud.hudSurfaceMuted,
        shape = RoundedCornerShape(14.dp),
        border = if (selected) BorderStroke(2.dp, hud.primaryAccent) else null,
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(vertical = 12.dp, horizontal = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clip(CircleShape)
                    .background(swatch),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = label,
                    tint = if (swatch == Color(0xFFF3F5F8)) Color(0xFF0F172A) else Color.White,
                    modifier = Modifier.size(16.dp)
                )
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = hud.hudOnSurface,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
            )
        }
    }
}

@Composable
private fun SavedPlaceRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    hasValue: Boolean,
    onRowClick: () -> Unit,
    onClearClick: () -> Unit
) {
    val hud = LocalNavHudColors.current
    Surface(
        color = hud.hudSurfaceMuted,
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onRowClick)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, top = 8.dp, bottom = 8.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = title,
                tint = hud.primaryAccent,
                modifier = Modifier.size(22.dp)
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelLarge,
                    color = hud.hudOnSurface
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = hud.hudOnSurfaceSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (hasValue) {
                IconButton(onClick = onClearClick) {
                    Icon(
                        imageVector = Icons.Default.DeleteOutline,
                        contentDescription = "Clear $title",
                        tint = hud.hudOnSurfaceSecondary
                    )
                }
            }
        }
    }
}

@Composable
private fun PermissionStatusRow(
    label: String,
    granted: Boolean,
    actionLabel: String?,
    onAction: () -> Unit
) {
    val hud = LocalNavHudColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = if (label.contains("Notification")) Icons.Default.Notifications else Icons.Default.LocationOn,
            contentDescription = null,
            tint = if (granted) hud.etaHighlight else hud.hudOnSurfaceSecondary,
            modifier = Modifier.size(18.dp)
        )
        Spacer(modifier = Modifier.width(10.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = hud.hudOnSurface,
            modifier = Modifier.weight(1f)
        )
        if (granted) {
            Text(
                text = "Granted",
                style = MaterialTheme.typography.labelMedium,
                color = hud.etaHighlight
            )
        } else if (actionLabel != null) {
            Surface(
                onClick = onAction,
                color = hud.primaryAccent,
                shape = RoundedCornerShape(10.dp)
            ) {
                Text(
                    text = actionLabel,
                    style = MaterialTheme.typography.labelMedium,
                    color = hud.onPrimaryAccent,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                )
            }
        } else {
            Text(
                text = "Missing",
                style = MaterialTheme.typography.labelMedium,
                color = hud.dangerContainer
            )
        }
    }
}

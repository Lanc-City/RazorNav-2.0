package com.razor.nav2.phone

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.LocationOff
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Navigation
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Work
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ui.theme.LocalNavHudColors
import com.razor.nav2.map.RazorMapLibreView
import com.razor.nav2.preview.NavRoute
import com.razor.nav2.search.NavPlace
import com.razor.nav2.settings.DistanceUnit
import com.razor.nav2.settings.SettingsScreen
import com.razor.nav2.settings.VoiceGuidanceMode
import com.razor.nav2.sync.ActiveNavigationState
import com.razor.nav2.sync.NavPhase
import com.razor.nav2.sync.NavSyncState
import com.razor.nav2.sync.SearchTarget
import com.razor.nav2.ui.NavFormatting

@Composable
fun PhoneNavScreen(
    state: NavSyncState,
    onOpenSettings: () -> Unit,
    onCloseSettings: () -> Unit,
    onOpenSearch: (SearchTarget) -> Unit,
    onCloseSearch: () -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onSearchSubmit: (String) -> Unit,
    onSelectPlace: (NavPlace) -> Unit,
    onHomeClick: () -> Unit,
    onWorkClick: () -> Unit,
    onSelectPreviewRoute: (Int) -> Unit,
    onStartNavigation: () -> Unit,
    onCancelPreview: () -> Unit,
    onStopNavigation: () -> Unit,
    onRecenter: () -> Unit,
    onUserPannedMap: () -> Unit,
    onCycleVoiceMode: () -> Unit,
    onSetThemePreference: (com.razor.nav2.settings.ThemePreference) -> Unit,
    onSetVoiceMode: (VoiceGuidanceMode) -> Unit,
    onSetDistanceUnit: (DistanceUnit) -> Unit,
    onClearHome: () -> Unit,
    onClearWork: () -> Unit,
    onClearRecents: () -> Unit,
    onRequestForegroundLocation: () -> Unit,
    onRequestBackgroundLocation: () -> Unit,
    onRequestNotifications: () -> Unit,
    onOpenAppSettings: () -> Unit
) {
    val hud = LocalNavHudColors.current
    val activeNav = state.activeNavigation

    Box(modifier = Modifier.fillMaxSize()) {
        // Full-bleed MapLibre 3D Canvas
        RazorMapLibreView(
            styleUri = state.mapStyleUri,
            location = state.location,
            phase = state.phase,
            previewRoutes = state.previewRoutes,
            selectedRouteIndex = state.selectedRouteIndex,
            snappedLat = activeNav?.snappedLat,
            snappedLon = activeNav?.snappedLon,
            snappedBearing = activeNav?.snappedBearing,
            isCameraFollowing = state.isCameraFollowing,
            onUserPannedMap = onUserPannedMap,
            modifier = Modifier.fillMaxSize()
        )

        // Top HUD Layer
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            when (state.phase) {
                NavPhase.IDLE -> {
                    IdleTopControls(
                        voiceMode = state.settings.voiceGuidanceMode,
                        showRecenter = !state.isCameraFollowing && state.location != null,
                        onMenuClick = onOpenSettings,
                        onSoundClick = onCycleVoiceMode,
                        onRecenterClick = onRecenter
                    )
                }

                NavPhase.PREVIEW -> {
                    PreviewTopCard(
                        destinationName = state.activeDestination?.name.orEmpty(),
                        onBack = onCancelPreview
                    )
                }

                NavPhase.NAVIGATING -> {
                    if (activeNav != null) {
                        ActiveTopTurnBanner(
                            nav = activeNav,
                            unit = state.settings.distanceUnit,
                            onDoneArrived = onStopNavigation
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End
                    ) {
                        Column(
                            horizontalAlignment = Alignment.End,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            CircularHudButton(
                                icon = if (state.settings.voiceGuidanceMode == VoiceGuidanceMode.OFF) {
                                    Icons.AutoMirrored.Filled.VolumeOff
                                } else {
                                    Icons.AutoMirrored.Filled.VolumeUp
                                },
                                contentDescription = "Voice guidance: ${state.settings.voiceGuidanceMode.label}",
                                badgeText = when (state.settings.voiceGuidanceMode) {
                                    VoiceGuidanceMode.NORMAL -> null
                                    VoiceGuidanceMode.LESS_CHATTY -> "LESS"
                                    VoiceGuidanceMode.ONLY_ALERTS -> "ALERTS"
                                    VoiceGuidanceMode.OFF -> "OFF"
                                },
                                onClick = onCycleVoiceMode,
                                testTag = "nav_sound_toggle"
                            )
                            if (!state.isCameraFollowing) {
                                CircularHudButton(
                                    icon = Icons.Default.MyLocation,
                                    contentDescription = stringResource(R.string.recenter),
                                    onClick = onRecenter,
                                    testTag = "nav_recenter_button"
                                )
                            }
                        }
                    }
                }

                NavPhase.SEARCHING -> Unit
            }

            // Runtime Location Permission Prompt Banner if missing
            if (!state.permissions.hasAnyLocation && state.phase != NavPhase.SEARCHING) {
                PermissionBanner(
                    title = stringResource(R.string.permissions_title),
                    subtitle = stringResource(R.string.permissions_subtitle),
                    actionLabel = stringResource(R.string.grant_location),
                    onAction = onRequestForegroundLocation
                )
            } else if (state.permissions.hasAnyLocation && state.location == null && state.phase != NavPhase.SEARCHING) {
                Surface(
                    color = hud.hudSurface.copy(alpha = 0.94f),
                    shape = RoundedCornerShape(16.dp),
                    shadowElevation = 6.dp
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = hud.primaryAccent
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = stringResource(R.string.waiting_for_gps),
                            style = MaterialTheme.typography.bodyMedium,
                            color = hud.hudOnSurface
                        )
                    }
                }
            }
        }

        // Bottom HUD Layer
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .widthIn(max = 620.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (state.phase == NavPhase.IDLE || state.phase == NavPhase.NAVIGATING) {
                val speedValue = when (state.settings.distanceUnit) {
                    DistanceUnit.MILES -> state.location?.speedMph ?: 0
                    DistanceUnit.KILOMETERS -> state.location?.speedKmh ?: 0
                }
                val streetLabel = when (state.phase) {
                    NavPhase.NAVIGATING -> activeNav?.currentStreet.orEmpty()
                    else -> state.location?.currentStreet.orEmpty()
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp)
                ) {
                    SpeedBadge(
                        speed = speedValue,
                        unitSuffix = state.settings.distanceUnit.speedSuffix,
                        modifier = Modifier.align(Alignment.CenterStart)
                    )
                    if (streetLabel.isNotBlank()) {
                        Surface(
                            color = hud.hudSurface.copy(alpha = 0.94f),
                            shape = RoundedCornerShape(20.dp),
                            border = BorderStroke(1.dp, hud.hudDivider),
                            shadowElevation = 6.dp,
                            modifier = Modifier
                                .align(Alignment.Center)
                                .widthIn(max = 220.dp)
                        ) {
                            Text(
                                text = streetLabel,
                                style = MaterialTheme.typography.labelLarge,
                                color = hud.hudOnSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                            )
                        }
                    }
                }
            }

            when (state.phase) {
                NavPhase.IDLE -> {
                    WhereToBottomSheet(
                        homePlace = state.settings.homePlace,
                        workPlace = state.settings.workPlace,
                        recentPlaces = state.settings.recentPlaces,
                        onOpenSearch = { onOpenSearch(SearchTarget.NAVIGATE_TO) },
                        onHomeClick = onHomeClick,
                        onWorkClick = onWorkClick,
                        onRecentClick = onSelectPlace
                    )
                }

                NavPhase.PREVIEW -> {
                    RoutePreviewBottomSheet(
                        routes = state.previewRoutes,
                        selectedIndex = state.selectedRouteIndex,
                        isLoading = state.isLoadingRoutes,
                        error = state.routeError,
                        unit = state.settings.distanceUnit,
                        onSelectRoute = onSelectPreviewRoute,
                        onGoClick = onStartNavigation,
                        onCancelClick = onCancelPreview,
                        onRetryClick = {
                            state.activeDestination?.let(onSelectPlace)
                        }
                    )
                }

                NavPhase.NAVIGATING -> {
                    if (activeNav != null) {
                        ActiveNavigationBottomBar(
                            nav = activeNav,
                            unit = state.settings.distanceUnit,
                            onSearchClick = { onOpenSearch(SearchTarget.NAVIGATE_TO) },
                            onEndClick = onStopNavigation
                        )
                    }
                }

                NavPhase.SEARCHING -> Unit
            }
        }

        // Full-Screen Search Sheet Overlay
        AnimatedVisibility(
            visible = state.phase == NavPhase.SEARCHING,
            enter = slideInVertically { it / 4 } + fadeIn(),
            exit = slideOutVertically { it / 4 } + fadeOut()
        ) {
            SearchSheetOverlay(
                state = state,
                onClose = onCloseSearch,
                onQueryChange = onSearchQueryChange,
                onSubmit = onSearchSubmit,
                onSelectPlace = onSelectPlace,
                onHomeClick = onHomeClick,
                onWorkClick = onWorkClick
            )
        }

        // Settings Screen Overlay
        AnimatedVisibility(
            visible = state.showSettings,
            enter = slideInVertically { it / 6 } + fadeIn(),
            exit = slideOutVertically { it / 6 } + fadeOut()
        ) {
            SettingsScreen(
                state = state,
                onClose = onCloseSettings,
                onSetThemePreference = onSetThemePreference,
                onSetVoiceMode = onSetVoiceMode,
                onSetDistanceUnit = onSetDistanceUnit,
                onSetHomeClick = { onOpenSearch(SearchTarget.SET_HOME) },
                onClearHome = onClearHome,
                onSetWorkClick = { onOpenSearch(SearchTarget.SET_WORK) },
                onClearWork = onClearWork,
                onClearRecents = onClearRecents,
                onRequestForegroundLocation = onRequestForegroundLocation,
                onRequestBackgroundLocation = onRequestBackgroundLocation,
                onRequestNotifications = onRequestNotifications,
                onOpenAppSettings = onOpenAppSettings
            )
        }
    }
}

@Composable
private fun IdleTopControls(
    voiceMode: VoiceGuidanceMode,
    showRecenter: Boolean,
    onMenuClick: () -> Unit,
    onSoundClick: () -> Unit,
    onRecenterClick: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Top
    ) {
        CircularHudButton(
            icon = Icons.Default.Menu,
            contentDescription = stringResource(R.string.settings_title),
            onClick = onMenuClick,
            testTag = "open_settings_button"
        )

        Column(
            horizontalAlignment = Alignment.End,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            CircularHudButton(
                icon = if (voiceMode == VoiceGuidanceMode.OFF) {
                    Icons.AutoMirrored.Filled.VolumeOff
                } else {
                    Icons.AutoMirrored.Filled.VolumeUp
                },
                contentDescription = "Voice guidance: ${voiceMode.label}",
                badgeText = when (voiceMode) {
                    VoiceGuidanceMode.NORMAL -> null
                    VoiceGuidanceMode.LESS_CHATTY -> "LESS"
                    VoiceGuidanceMode.ONLY_ALERTS -> "ALERTS"
                    VoiceGuidanceMode.OFF -> "OFF"
                },
                onClick = onSoundClick,
                testTag = "idle_sound_toggle"
            )
            if (showRecenter) {
                CircularHudButton(
                    icon = Icons.Default.MyLocation,
                    contentDescription = stringResource(R.string.recenter),
                    onClick = onRecenterClick,
                    testTag = "idle_recenter_button"
                )
            }
        }
    }
}

@Composable
private fun CircularHudButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    testTag: String,
    badgeText: String? = null
) {
    val hud = LocalNavHudColors.current
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Surface(
            onClick = onClick,
            shape = CircleShape,
            color = hud.hudSurface.copy(alpha = 0.94f),
            shadowElevation = 6.dp,
            border = BorderStroke(1.dp, hud.hudDivider),
            modifier = Modifier
                .size(48.dp)
                .testTag(testTag)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = icon,
                    contentDescription = contentDescription,
                    tint = hud.hudOnSurface,
                    modifier = Modifier.size(22.dp)
                )
            }
        }
        if (badgeText != null) {
            Spacer(modifier = Modifier.height(3.dp))
            Surface(
                color = hud.hudSurface.copy(alpha = 0.92f),
                shape = RoundedCornerShape(8.dp)
            ) {
                Text(
                    text = badgeText,
                    style = MaterialTheme.typography.labelSmall,
                    color = hud.primaryAccent,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                )
            }
        }
    }
}

@Composable
private fun SpeedBadge(
    speed: Int,
    unitSuffix: String,
    modifier: Modifier = Modifier
) {
    val hud = LocalNavHudColors.current
    Surface(
        shape = CircleShape,
        color = hud.hudSurface.copy(alpha = 0.94f),
        border = BorderStroke(2.dp, hud.hudDivider),
        shadowElevation = 6.dp,
        modifier = modifier.size(64.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = speed.toString(),
                style = MaterialTheme.typography.titleLarge.copy(
                    fontFamily = MaterialTheme.typography.labelMedium.fontFamily,
                    fontSize = 21.sp,
                    fontWeight = FontWeight.Bold
                ),
                color = hud.hudOnSurface
            )
            Text(
                text = unitSuffix,
                style = MaterialTheme.typography.labelSmall,
                color = hud.hudOnSurfaceSecondary
            )
        }
    }
}

@Composable
private fun WhereToBottomSheet(
    homePlace: NavPlace?,
    workPlace: NavPlace?,
    recentPlaces: List<NavPlace>,
    onOpenSearch: () -> Unit,
    onHomeClick: () -> Unit,
    onWorkClick: () -> Unit,
    onRecentClick: (NavPlace) -> Unit
) {
    val hud = LocalNavHudColors.current
    Surface(
        color = hud.hudSurface,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        shadowElevation = 14.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Drag Handle
            Box(
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .width(40.dp)
                    .height(4.dp)
                    .background(hud.hudDivider, RoundedCornerShape(2.dp))
            )

            // "Where to?" Pill Search Trigger
            Surface(
                onClick = onOpenSearch,
                color = hud.hudSurfaceMuted,
                shape = RoundedCornerShape(26.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("where_to_button")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 18.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Default.Search,
                        contentDescription = stringResource(R.string.where_to_hint),
                        tint = hud.hudOnSurface
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Text(
                        text = stringResource(R.string.where_to_hint),
                        style = MaterialTheme.typography.titleMedium,
                        color = hud.hudOnSurfaceSecondary
                    )
                }
            }

            // Home & Work Shortcuts
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                ShortcutChip(
                    icon = Icons.Default.Home,
                    label = if (homePlace != null) stringResource(R.string.shortcut_home) else stringResource(R.string.shortcut_set_home),
                    subtitle = homePlace?.name,
                    isConfigured = homePlace != null,
                    onClick = onHomeClick,
                    testTag = "shortcut_home_chip"
                )
                ShortcutChip(
                    icon = Icons.Default.Work,
                    label = if (workPlace != null) stringResource(R.string.shortcut_work) else stringResource(R.string.shortcut_set_work),
                    subtitle = workPlace?.name,
                    isConfigured = workPlace != null,
                    onClick = onWorkClick,
                    testTag = "shortcut_work_chip"
                )
            }

            // Persisted Recent Destinations (zero placeholder items)
            if (recentPlaces.isNotEmpty()) {
                Text(
                    text = stringResource(R.string.recent_destinations),
                    style = MaterialTheme.typography.labelLarge,
                    color = hud.hudOnSurfaceSecondary
                )
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    recentPlaces.take(3).forEach { place ->
                        PlaceListRow(
                            icon = Icons.Default.History,
                            place = place,
                            onClick = { onRecentClick(place) }
                        )
                    }
                }
            } else {
                Text(
                    text = stringResource(R.string.no_recent_destinations),
                    style = MaterialTheme.typography.bodyMedium,
                    color = hud.hudOnSurfaceSecondary,
                    modifier = Modifier.padding(vertical = 4.dp)
                )
            }
        }
    }
}

@Composable
private fun ShortcutChip(
    icon: ImageVector,
    label: String,
    subtitle: String?,
    isConfigured: Boolean,
    onClick: () -> Unit,
    testTag: String
) {
    val hud = LocalNavHudColors.current
    Surface(
        onClick = onClick,
        color = hud.hudSurfaceElevated,
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(
            1.dp,
            if (isConfigured) hud.primaryAccent.copy(alpha = 0.5f) else hud.hudDivider
        ),
        modifier = Modifier
            .height(48.dp)
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (isConfigured) hud.primaryAccent else hud.hudOnSurfaceSecondary,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Column {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelLarge,
                    color = hud.hudOnSurface
                )
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodyMedium.copy(fontSize = 11.sp),
                        color = hud.hudOnSurfaceSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.widthIn(max = 110.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun SearchSheetOverlay(
    state: NavSyncState,
    onClose: () -> Unit,
    onQueryChange: (String) -> Unit,
    onSubmit: (String) -> Unit,
    onSelectPlace: (NavPlace) -> Unit,
    onHomeClick: () -> Unit,
    onWorkClick: () -> Unit
) {
    BackHandler { onClose() }

    val hud = LocalNavHudColors.current
    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        focusRequester.requestFocus()
    }

    val hintText = when (state.searchTarget) {
        SearchTarget.SET_HOME -> stringResource(R.string.set_home_hint)
        SearchTarget.SET_WORK -> stringResource(R.string.set_work_hint)
        SearchTarget.NAVIGATE_TO -> stringResource(R.string.where_to_hint)
    }

    Surface(
        color = hud.hudSurface,
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 620.dp)
                .padding(horizontal = 16.dp, vertical = 12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onClose,
                    modifier = Modifier.testTag("search_back_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = stringResource(R.string.cancel),
                        tint = hud.hudOnSurface
                    )
                }
                OutlinedTextField(
                    value = state.searchQuery,
                    onValueChange = onQueryChange,
                    placeholder = {
                        Text(text = hintText, color = hud.hudOnSurfaceSecondary)
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(24.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = hud.hudSurfaceMuted,
                        unfocusedContainerColor = hud.hudSurfaceMuted,
                        focusedBorderColor = hud.primaryAccent,
                        unfocusedBorderColor = hud.hudDivider,
                        focusedTextColor = hud.hudOnSurface,
                        unfocusedTextColor = hud.hudOnSurface
                    ),
                    trailingIcon = {
                        if (state.searchQuery.isNotEmpty()) {
                            IconButton(onClick = { onQueryChange("") }) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = "Clear search",
                                    tint = hud.hudOnSurfaceSecondary
                                )
                            }
                        }
                    },
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { onSubmit(state.searchQuery) }),
                    modifier = Modifier
                        .weight(1f)
                        .focusRequester(focusRequester)
                        .testTag("search_query_input")
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            when {
                state.isSearching -> {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 20.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            strokeWidth = 2.dp,
                            color = hud.primaryAccent
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = stringResource(R.string.searching_places),
                            color = hud.hudOnSurfaceSecondary
                        )
                    }
                }

                state.searchError != null -> {
                    Text(
                        text = state.searchError,
                        color = hud.dangerContainer,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(12.dp)
                    )
                }

                state.searchQuery.trim().length >= 2 && state.searchResults.isEmpty() -> {
                    Text(
                        text = stringResource(R.string.no_search_results),
                        color = hud.hudOnSurfaceSecondary,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(12.dp)
                    )
                }

                state.searchResults.isNotEmpty() -> {
                    LazyColumn(
                        contentPadding = PaddingValues(vertical = 6.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(state.searchResults, key = { it.id }) { place ->
                            PlaceListRow(
                                icon = Icons.Default.Place,
                                place = place,
                                onClick = { onSelectPlace(place) }
                            )
                        }
                    }
                }

                state.searchTarget == SearchTarget.NAVIGATE_TO -> {
                    LazyColumn(
                        contentPadding = PaddingValues(vertical = 6.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        item {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                ShortcutChip(
                                    icon = Icons.Default.Home,
                                    label = if (state.settings.homePlace != null) "Home" else "Set Home",
                                    subtitle = state.settings.homePlace?.name,
                                    isConfigured = state.settings.homePlace != null,
                                    onClick = onHomeClick,
                                    testTag = "search_home_chip"
                                )
                                ShortcutChip(
                                    icon = Icons.Default.Work,
                                    label = if (state.settings.workPlace != null) "Work" else "Set Work",
                                    subtitle = state.settings.workPlace?.name,
                                    isConfigured = state.settings.workPlace != null,
                                    onClick = onWorkClick,
                                    testTag = "search_work_chip"
                                )
                            }
                        }
                        if (state.settings.recentPlaces.isNotEmpty()) {
                            item {
                                Text(
                                    text = stringResource(R.string.recent_destinations),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = hud.hudOnSurfaceSecondary,
                                    modifier = Modifier.padding(top = 8.dp)
                                )
                            }
                            items(state.settings.recentPlaces, key = { "recent_${it.id}" }) { place ->
                                PlaceListRow(
                                    icon = Icons.Default.History,
                                    place = place,
                                    onClick = { onSelectPlace(place) }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PlaceListRow(
    icon: ImageVector,
    place: NavPlace,
    onClick: () -> Unit
) {
    val hud = LocalNavHudColors.current
    Surface(
        color = hud.hudSurfaceElevated,
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .background(hud.hudSurfaceMuted, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = hud.primaryAccent,
                    modifier = Modifier.size(20.dp)
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = place.name,
                    style = MaterialTheme.typography.titleMedium,
                    color = hud.hudOnSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = place.address,
                    style = MaterialTheme.typography.bodyMedium,
                    color = hud.hudOnSurfaceSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (place.distanceMiles != null) {
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "${"%.1f".format(place.distanceMiles)} mi",
                    style = MaterialTheme.typography.labelMedium,
                    color = hud.hudOnSurfaceSecondary
                )
            }
        }
    }
}

@Composable
private fun PreviewTopCard(
    destinationName: String,
    onBack: () -> Unit
) {
    val hud = LocalNavHudColors.current
    Surface(
        color = hud.hudSurface.copy(alpha = 0.96f),
        shape = RoundedCornerShape(20.dp),
        shadowElevation = 8.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier.testTag("preview_back_button")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = stringResource(R.string.cancel),
                    tint = hud.hudOnSurface
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Your location",
                    style = MaterialTheme.typography.bodyMedium,
                    color = hud.hudOnSurfaceSecondary
                )
                Text(
                    text = destinationName,
                    style = MaterialTheme.typography.titleMedium,
                    color = hud.hudOnSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun RoutePreviewBottomSheet(
    routes: List<NavRoute>,
    selectedIndex: Int,
    isLoading: Boolean,
    error: String?,
    unit: DistanceUnit,
    onSelectRoute: (Int) -> Unit,
    onGoClick: () -> Unit,
    onCancelClick: () -> Unit,
    onRetryClick: () -> Unit
) {
    BackHandler { onCancelClick() }

    val hud = LocalNavHudColors.current
    Surface(
        color = hud.hudSurface,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        shadowElevation = 16.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 18.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            when {
                isLoading -> {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 18.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CircularProgressIndicator(color = hud.primaryAccent)
                        Spacer(modifier = Modifier.width(12.dp))
                        Text(
                            text = stringResource(R.string.calculating_route),
                            style = MaterialTheme.typography.titleMedium,
                            color = hud.hudOnSurface
                        )
                    }
                }

                error != null -> {
                    Text(
                        text = error,
                        style = MaterialTheme.typography.bodyLarge,
                        color = hud.dangerContainer
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        OutlinedButton(
                            onClick = onCancelClick,
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(stringResource(R.string.cancel))
                        }
                        Button(
                            onClick = onRetryClick,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = hud.primaryAccent,
                                contentColor = hud.onPrimaryAccent
                            ),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Retry")
                        }
                    }
                }

                routes.isNotEmpty() -> {
                    val selected = routes.getOrElse(selectedIndex) { routes.first() }
                    if (routes.size > 1) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            routes.forEachIndexed { idx, route ->
                                val isSel = idx == selectedIndex
                                val label = buildString {
                                    append(NavFormatting.formatDuration(route.totalDurationSeconds))
                                    if (idx == 0) append(" • Best")
                                }
                                Surface(
                                    onClick = { onSelectRoute(idx) },
                                    color = if (isSel) hud.primaryAccent.copy(alpha = 0.18f) else hud.hudSurfaceMuted,
                                    shape = RoundedCornerShape(14.dp),
                                    border = if (isSel) BorderStroke(1.5.dp, hud.primaryAccent) else null,
                                    modifier = Modifier.testTag("route_option_$idx")
                                ) {
                                    Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                                        Text(
                                            text = label,
                                            style = MaterialTheme.typography.labelLarge,
                                            color = if (isSel) hud.primaryAccent else hud.hudOnSurface
                                        )
                                        Text(
                                            text = NavFormatting.formatSummaryDistance(route.totalDistanceMiles, unit),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = hud.hudOnSurfaceSecondary
                                        )
                                    }
                                }
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Bottom
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = NavFormatting.formatDuration(selected.totalDurationSeconds),
                                style = MaterialTheme.typography.headlineMedium,
                                color = hud.hudOnSurface
                            )
                            Text(
                                text = selected.summaryVia,
                                style = MaterialTheme.typography.bodyMedium,
                                color = hud.hudOnSurfaceSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                text = NavFormatting.formatSummaryDistance(selected.totalDistanceMiles, unit),
                                style = MaterialTheme.typography.titleMedium,
                                color = hud.hudOnSurface
                            )
                            val etaMs = System.currentTimeMillis() + (selected.totalDurationSeconds * 1000.0).toLong()
                            Text(
                                text = "ETA ${NavFormatting.formatEta(etaMs)}",
                                style = MaterialTheme.typography.labelMedium,
                                color = hud.etaHighlight
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        OutlinedButton(
                            onClick = onCancelClick,
                            shape = RoundedCornerShape(24.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(52.dp)
                                .testTag("preview_cancel_button")
                        ) {
                            Text(stringResource(R.string.cancel))
                        }
                        Button(
                            onClick = onGoClick,
                            shape = RoundedCornerShape(24.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = hud.primaryAccent,
                                contentColor = hud.onPrimaryAccent
                            ),
                            modifier = Modifier
                                .weight(1.6f)
                                .height(52.dp)
                                .testTag("preview_go_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Navigation,
                                contentDescription = null,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = stringResource(R.string.go_now),
                                style = MaterialTheme.typography.titleMedium
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ActiveTopTurnBanner(
    nav: ActiveNavigationState,
    unit: DistanceUnit,
    onDoneArrived: () -> Unit
) {
    val hud = LocalNavHudColors.current
    val next = nav.nextManeuver
    val exitText = next?.exitBannerText

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Surface(
            color = hud.turnCardContainer,
            shape = RoundedCornerShape(22.dp),
            shadowElevation = 10.dp,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("active_turn_banner")
        ) {
            if (nav.hasArrived) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.arrived),
                            style = MaterialTheme.typography.titleLarge,
                            color = hud.turnCardOnContainer
                        )
                        Text(
                            text = nav.route.destination.name,
                            style = MaterialTheme.typography.bodyMedium,
                            color = hud.turnCardOnContainer.copy(alpha = 0.78f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Button(
                        onClick = onDoneArrived,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = hud.primaryAccent,
                            contentColor = hud.onPrimaryAccent
                        )
                    ) {
                        Text("Done")
                    }
                }
            } else {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = NavFormatting.maneuverIcon(next?.direction),
                        contentDescription = next?.instruction,
                        tint = hud.turnCardOnContainer,
                        modifier = Modifier.size(48.dp)
                    )
                    Spacer(modifier = Modifier.width(14.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = NavFormatting.formatManeuverDistance(
                                nav.distanceToNextManeuverMiles,
                                unit
                            ),
                            style = MaterialTheme.typography.displaySmall.copy(
                                fontFamily = MaterialTheme.typography.labelMedium.fontFamily,
                                fontSize = 28.sp
                            ),
                            color = hud.turnCardOnContainer
                        )
                        if (exitText != null) {
                            Spacer(modifier = Modifier.height(4.dp))
                            Surface(
                                color = hud.exitBadgeContainer,
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                Text(
                                    text = exitText,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = hud.exitBadgeText,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = next?.streetName?.takeIf { it.isNotBlank() }
                                ?: next?.instruction
                                ?: nav.route.destination.name,
                            style = MaterialTheme.typography.titleMedium,
                            color = hud.turnCardOnContainer.copy(alpha = 0.92f),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        if (nav.isRerouting) {
            Surface(
                color = hud.dangerContainer,
                shape = RoundedCornerShape(14.dp)
            ) {
                Text(
                    text = stringResource(R.string.rerouting),
                    style = MaterialTheme.typography.labelLarge,
                    color = hud.onDangerContainer,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                )
            }
        } else if (nav.followingManeuver != null && !nav.hasArrived) {
            Surface(
                color = hud.turnCardContainer.copy(alpha = 0.90f),
                shape = RoundedCornerShape(14.dp)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Then",
                        style = MaterialTheme.typography.labelMedium,
                        color = hud.turnCardOnContainer.copy(alpha = 0.72f)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Icon(
                        imageVector = NavFormatting.maneuverIcon(nav.followingManeuver.direction),
                        contentDescription = null,
                        tint = hud.turnCardOnContainer,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = nav.followingManeuver.streetName.ifBlank { nav.followingManeuver.instruction },
                        style = MaterialTheme.typography.bodyMedium,
                        color = hud.turnCardOnContainer,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun ActiveNavigationBottomBar(
    nav: ActiveNavigationState,
    unit: DistanceUnit,
    onSearchClick: () -> Unit,
    onEndClick: () -> Unit
) {
    val hud = LocalNavHudColors.current
    Surface(
        color = hud.hudSurface,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        shadowElevation = 16.dp,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("active_bottom_eta_bar")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            IconButton(
                onClick = onSearchClick,
                modifier = Modifier
                    .background(hud.hudSurfaceMuted, CircleShape)
                    .testTag("active_search_button")
            ) {
                Icon(
                    imageVector = Icons.Default.Search,
                    contentDescription = stringResource(R.string.where_to_hint),
                    tint = hud.hudOnSurface
                )
            }

            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = NavFormatting.formatEta(nav.etaEpochMillis),
                    style = MaterialTheme.typography.headlineSmall.copy(
                        fontFamily = MaterialTheme.typography.labelMedium.fontFamily,
                        fontWeight = FontWeight.Bold
                    ),
                    color = hud.etaHighlight
                )
                Text(
                    text = "${NavFormatting.formatDuration(nav.remainingDurationSeconds)} • ${
                        NavFormatting.formatSummaryDistance(nav.remainingDistanceMiles, unit)
                    }",
                    style = MaterialTheme.typography.labelMedium,
                    color = hud.hudOnSurfaceSecondary
                )
            }

            Surface(
                onClick = onEndClick,
                color = hud.dangerContainer,
                shape = RoundedCornerShape(22.dp),
                modifier = Modifier
                    .height(48.dp)
                    .testTag("active_end_route_button")
            ) {
                Box(
                    modifier = Modifier.padding(horizontal = 18.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = stringResource(R.string.end_route),
                        style = MaterialTheme.typography.labelLarge,
                        color = hud.onDangerContainer
                    )
                }
            }
        }
    }
}

@Composable
private fun PermissionBanner(
    title: String,
    subtitle: String,
    actionLabel: String,
    onAction: () -> Unit
) {
    val hud = LocalNavHudColors.current
    Surface(
        color = hud.hudSurface,
        shape = RoundedCornerShape(20.dp),
        border = BorderStroke(1.dp, hud.primaryAccent),
        shadowElevation = 10.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Default.LocationOff,
                    contentDescription = null,
                    tint = hud.primaryAccent
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    color = hud.hudOnSurface
                )
            }
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = hud.hudOnSurfaceSecondary
            )
            Button(
                onClick = onAction,
                colors = ButtonDefaults.buttonColors(
                    containerColor = hud.primaryAccent,
                    contentColor = hud.onPrimaryAccent
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("grant_location_button")
            ) {
                Text(actionLabel)
            }
        }
    }
}

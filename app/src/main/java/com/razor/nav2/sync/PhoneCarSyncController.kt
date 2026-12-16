package com.razor.nav2.sync

import android.annotation.SuppressLint
import android.content.Context
import android.location.Geocoder
import android.location.Location
import android.os.Build
import android.os.Looper
import com.google.android.gms.location.FusedLocationProviderClient
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.razor.nav2.map.MapStyleResolver
import com.razor.nav2.permissions.NavPermissionManager
import com.razor.nav2.permissions.PermissionSnapshot
import com.razor.nav2.preview.NavRoute
import com.razor.nav2.preview.RouteManeuver
import com.razor.nav2.preview.RoutePoint
import com.razor.nav2.preview.RoutePreviewEngine
import com.razor.nav2.search.NavPlace
import com.razor.nav2.search.RouteSearchEngine
import com.razor.nav2.settings.DistanceUnit
import com.razor.nav2.settings.MapThemeMode
import com.razor.nav2.settings.NavSettings
import com.razor.nav2.settings.NavSettingsStore
import com.razor.nav2.settings.ThemePreference
import com.razor.nav2.settings.VoiceGuidanceMode
import com.razor.nav2.voice.SpeechTier
import com.razor.nav2.voice.TurnByTurnVoiceEngine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

enum class NavPhase {
    IDLE,
    SEARCHING,
    PREVIEW,
    NAVIGATING
}

enum class SearchTarget {
    NAVIGATE_TO,
    SET_HOME,
    SET_WORK
}

data class LiveGpsState(
    val lat: Double,
    val lon: Double,
    val bearing: Float,
    val speedMps: Float,
    val accuracyMeters: Float,
    val timestampMillis: Long,
    val currentStreet: String
) {
    val speedMph: Int
        get() = (speedMps * 2.23694f).roundToInt().coerceAtLeast(0)

    val speedKmh: Int
        get() = (speedMps * 3.6f).roundToInt().coerceAtLeast(0)
}

data class ActiveNavigationState(
    val route: NavRoute,
    val currentManeuverIndex: Int,
    val nextManeuver: RouteManeuver?,
    val followingManeuver: RouteManeuver?,
    val distanceToNextManeuverMiles: Double,
    val remainingDistanceMiles: Double,
    val remainingDurationSeconds: Double,
    val etaEpochMillis: Long,
    val currentStreet: String,
    val isRerouting: Boolean = false,
    val hasArrived: Boolean = false,
    val snappedLat: Double,
    val snappedLon: Double,
    val snappedBearing: Float,
    val nearestShapeIndex: Int
)

data class NavSyncState(
    val permissions: PermissionSnapshot = PermissionSnapshot(),
    val location: LiveGpsState? = null,
    val settings: NavSettings = NavSettings(),
    val isCarConnected: Boolean = false,
    val isCarDarkMode: Boolean? = null,
    val resolvedTheme: MapThemeMode = MapThemeMode.DAY,
    val mapStyleUri: String = MapThemeMode.DAY.assetUri,
    val phase: NavPhase = NavPhase.IDLE,
    val searchTarget: SearchTarget = SearchTarget.NAVIGATE_TO,
    val searchQuery: String = "",
    val isSearching: Boolean = false,
    val searchResults: List<NavPlace> = emptyList(),
    val searchError: String? = null,
    val activeDestination: NavPlace? = null,
    val isLoadingRoutes: Boolean = false,
    val routeError: String? = null,
    val previewRoutes: List<NavRoute> = emptyList(),
    val selectedRouteIndex: Int = 0,
    val activeNavigation: ActiveNavigationState? = null,
    val isCameraFollowing: Boolean = true,
    val showSettings: Boolean = false
)

class PhoneCarSyncController private constructor(context: Context) {

    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val settingsStore = NavSettingsStore(appContext)
    private val searchEngine = RouteSearchEngine()
    private val previewEngine = RoutePreviewEngine()
    private val voiceEngine = TurnByTurnVoiceEngine(appContext)
    private val fusedClient: FusedLocationProviderClient =
        LocationServices.getFusedLocationProviderClient(appContext)

    private val _state = MutableStateFlow(
        NavSyncState(
            permissions = NavPermissionManager.checkPermissions(appContext),
            settings = settingsStore.settings.value,
            resolvedTheme = MapStyleResolver.resolveThemeMode(
                settingsStore.settings.value.themePreference,
                null
            ),
            mapStyleUri = MapStyleResolver.resolveStyleUri(
                settingsStore.settings.value.themePreference,
                null
            )
        )
    )
    val state: StateFlow<NavSyncState> = _state.asStateFlow()

    private var locationStarted = false
    private var searchJob: Job? = null
    private var routeJob: Job? = null
    private var rerouteJob: Job? = null
    private var lastRerouteAttemptMs = 0L
    private var lastGeocodeMs = 0L
    private var lastGeocodeLat = Double.NaN
    private var lastGeocodeLon = Double.NaN
    private var cachedIdleStreet: String = ""

    private var cumulativeMilesCacheRouteId: String? = null
    private var cumulativeMilesFromStart: DoubleArray = DoubleArray(0)
    private var isRouteSnapped = false

    private val locationCallback = object : LocationCallback() {
        override fun onLocationResult(result: LocationResult) {
            val loc = result.lastLocation ?: return
            handleNewLocation(loc)
        }
    }

    init {
        scope.launch {
            settingsStore.settings.collect { settings ->
                voiceEngine.setMode(settings.voiceGuidanceMode)
                _state.update { current ->
                    val resolved = MapStyleResolver.resolveThemeMode(
                        settings.themePreference,
                        current.isCarDarkMode
                    )
                    current.copy(
                        settings = settings,
                        resolvedTheme = resolved,
                        mapStyleUri = resolved.assetUri
                    )
                }
            }
        }

        // Periodic time-of-day re-evaluation for Auto theme mode
        scope.launch {
            while (isActive) {
                delay(30_000L)
                recomputeTheme()
            }
        }

        refreshPermissionsAndStartLocationIfReady()
    }

    fun refreshPermissionsAndStartLocationIfReady() {
        val snapshot = NavPermissionManager.checkPermissions(appContext)
        _state.update { it.copy(permissions = snapshot) }
        if (snapshot.hasAnyLocation && !locationStarted) {
            startLocationUpdates()
        }
    }

    fun updateCarConnection(connected: Boolean, isCarDarkMode: Boolean?) {
        _state.update { current ->
            val resolved = MapStyleResolver.resolveThemeMode(
                current.settings.themePreference,
                if (connected) isCarDarkMode else null
            )
            current.copy(
                isCarConnected = connected,
                isCarDarkMode = if (connected) isCarDarkMode else null,
                resolvedTheme = resolved,
                mapStyleUri = resolved.assetUri
            )
        }
    }

    fun setThemePreference(preference: ThemePreference) {
        settingsStore.setThemePreference(preference)
    }

    fun setVoiceGuidanceMode(mode: VoiceGuidanceMode) {
        settingsStore.setVoiceGuidanceMode(mode)
        if (mode != VoiceGuidanceMode.OFF) {
            voiceEngine.speakAlert("settings", SpeechTier.TEST, "Voice guidance set to ${mode.label}.")
        }
    }

    fun cycleVoiceGuidanceMode() {
        val next = settingsStore.cycleVoiceGuidanceMode()
        if (next != VoiceGuidanceMode.OFF) {
            voiceEngine.speakAlert("settings", SpeechTier.TEST, next.label)
        }
    }

    fun setDistanceUnit(unit: DistanceUnit) {
        settingsStore.setDistanceUnit(unit)
    }

    fun openSettings(open: Boolean) {
        _state.update { it.copy(showSettings = open) }
    }

    fun openSearch(target: SearchTarget = SearchTarget.NAVIGATE_TO) {
        _state.update {
            it.copy(
                phase = NavPhase.SEARCHING,
                searchTarget = target,
                searchQuery = "",
                searchResults = emptyList(),
                searchError = null,
                showSettings = false
            )
        }
    }

    fun closeSearch() {
        _state.update { current ->
            val nextPhase = when {
                current.activeNavigation != null -> NavPhase.NAVIGATING
                current.previewRoutes.isNotEmpty() -> NavPhase.PREVIEW
                else -> NavPhase.IDLE
            }
            current.copy(
                phase = nextPhase,
                searchQuery = "",
                isSearching = false,
                searchResults = emptyList(),
                searchError = null
            )
        }
    }

    fun updateSearchQuery(query: String) {
        _state.update { it.copy(searchQuery = query, searchError = null) }
        searchJob?.cancel()
        val trimmed = query.trim()
        if (trimmed.length < 2) {
            _state.update { it.copy(isSearching = false, searchResults = emptyList()) }
            return
        }
        searchJob = scope.launch {
            delay(280L)
            executeSearch(trimmed)
        }
    }

    fun submitSearchNow(query: String) {
        searchJob?.cancel()
        val trimmed = query.trim()
        _state.update { it.copy(searchQuery = query, searchError = null) }
        if (trimmed.length < 2) return
        searchJob = scope.launch {
            executeSearch(trimmed)
        }
    }

    private suspend fun executeSearch(query: String) {
        _state.update { it.copy(isSearching = true, searchError = null) }
        val gps = _state.value.location
        val result = searchEngine.search(
            query = query,
            biasLat = gps?.lat,
            biasLon = gps?.lon
        )
        result.fold(
            onSuccess = { places ->
                _state.update {
                    it.copy(
                        isSearching = false,
                        searchResults = places,
                        searchError = null
                    )
                }
            },
            onFailure = { err ->
                _state.update {
                    it.copy(
                        isSearching = false,
                        searchResults = emptyList(),
                        searchError = err.message ?: "Unable to reach search service."
                    )
                }
            }
        )
    }

    fun selectPlace(place: NavPlace) {
        when (_state.value.searchTarget) {
            SearchTarget.SET_HOME -> {
                settingsStore.saveHomePlace(place)
                _state.update {
                    it.copy(
                        phase = NavPhase.IDLE,
                        searchTarget = SearchTarget.NAVIGATE_TO,
                        searchQuery = "",
                        searchResults = emptyList()
                    )
                }
            }
            SearchTarget.SET_WORK -> {
                settingsStore.saveWorkPlace(place)
                _state.update {
                    it.copy(
                        phase = NavPhase.IDLE,
                        searchTarget = SearchTarget.NAVIGATE_TO,
                        searchQuery = "",
                        searchResults = emptyList()
                    )
                }
            }
            SearchTarget.NAVIGATE_TO -> {
                settingsStore.recordRecentPlace(place)
                requestRoutePreview(place)
            }
        }
    }

    fun onHomeShortcutClicked() {
        val home = _state.value.settings.homePlace
        if (home == null) {
            openSearch(SearchTarget.SET_HOME)
        } else {
            settingsStore.recordRecentPlace(home)
            requestRoutePreview(home)
        }
    }

    fun onWorkShortcutClicked() {
        val work = _state.value.settings.workPlace
        if (work == null) {
            openSearch(SearchTarget.SET_WORK)
        } else {
            settingsStore.recordRecentPlace(work)
            requestRoutePreview(work)
        }
    }

    fun clearHomePlace() = settingsStore.saveHomePlace(null)
    fun clearWorkPlace() = settingsStore.saveWorkPlace(null)
    fun clearRecentPlaces() = settingsStore.clearRecents()

    fun requestRoutePreview(destination: NavPlace) {
        val gps = _state.value.location
        if (gps == null) {
            _state.update {
                it.copy(
                    phase = NavPhase.PREVIEW,
                    activeDestination = destination,
                    isLoadingRoutes = false,
                    routeError = "Waiting for live GPS fix before calculating route.",
                    previewRoutes = emptyList()
                )
            }
            return
        }

        routeJob?.cancel()
        _state.update {
            it.copy(
                phase = NavPhase.PREVIEW,
                activeDestination = destination,
                isLoadingRoutes = true,
                routeError = null,
                previewRoutes = emptyList(),
                selectedRouteIndex = 0,
                searchQuery = "",
                searchResults = emptyList(),
                isCameraFollowing = false
            )
        }

        routeJob = scope.launch {
            val result = previewEngine.fetchRoutes(gps.lat, gps.lon, destination)
            result.fold(
                onSuccess = { routes ->
                    _state.update {
                        it.copy(
                            isLoadingRoutes = false,
                            previewRoutes = routes,
                            selectedRouteIndex = 0,
                            routeError = null
                        )
                    }
                },
                onFailure = { err ->
                    _state.update {
                        it.copy(
                            isLoadingRoutes = false,
                            previewRoutes = emptyList(),
                            routeError = err.message ?: "Unable to calculate route."
                        )
                    }
                }
            )
        }
    }

    fun selectPreviewRoute(index: Int) {
        val routes = _state.value.previewRoutes
        if (index in routes.indices) {
            _state.update { it.copy(selectedRouteIndex = index) }
        }
    }

    fun cancelRoutePreview() {
        routeJob?.cancel()
        _state.update {
            it.copy(
                phase = NavPhase.IDLE,
                activeDestination = null,
                isLoadingRoutes = false,
                routeError = null,
                previewRoutes = emptyList(),
                selectedRouteIndex = 0,
                isCameraFollowing = true
            )
        }
    }

    fun startNavigation() {
        val current = _state.value
        val route = current.previewRoutes.getOrNull(current.selectedRouteIndex) ?: return
        val gps = current.location ?: return

        prepareCumulativeMiles(route)
        isRouteSnapped = false
        voiceEngine.resetForRoute(route.id)

        val initialNav = computeNavigationState(
            route = route,
            gps = gps,
            isRerouting = false,
            previousSnappedBearing = null
        )

        _state.update {
            it.copy(
                phase = NavPhase.NAVIGATING,
                activeNavigation = initialNav,
                isCameraFollowing = true
            )
        }

        initialNav.nextManeuver?.let { maneuver ->
            voiceEngine.speakManeuver(
                routeId = route.id,
                maneuver = maneuver,
                distanceToManeuverMiles = initialNav.distanceToNextManeuverMiles,
                tier = SpeechTier.ROUTE_START,
                unit = current.settings.distanceUnit
            )
        }

        NavigationForegroundService.start(appContext)
    }

    fun stopNavigation() {
        rerouteJob?.cancel()
        isRouteSnapped = false
        voiceEngine.stopSpeaking()
        voiceEngine.resetForRoute(null)
        NavigationForegroundService.stop(appContext)
        _state.update {
            it.copy(
                phase = NavPhase.IDLE,
                activeDestination = null,
                previewRoutes = emptyList(),
                selectedRouteIndex = 0,
                activeNavigation = null,
                isCameraFollowing = true
            )
        }
    }

    fun setCameraFollowing(following: Boolean) {
        _state.update { it.copy(isCameraFollowing = following) }
    }

    private fun recomputeTheme() {
        _state.update { current ->
            val resolved = MapStyleResolver.resolveThemeMode(
                current.settings.themePreference,
                if (current.isCarConnected) current.isCarDarkMode else null
            )
            if (resolved == current.resolvedTheme) {
                current
            } else {
                current.copy(resolvedTheme = resolved, mapStyleUri = resolved.assetUri)
            }
        }
    }

    @SuppressLint("MissingPermission")
    private fun startLocationUpdates() {
        if (locationStarted) return
        val snapshot = NavPermissionManager.checkPermissions(appContext)
        if (!snapshot.hasAnyLocation) return

        locationStarted = true
        fusedClient.lastLocation.addOnSuccessListener { location ->
            if (location != null) {
                handleNewLocation(location)
            }
        }

        val request = LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, 1000L)
            .setMinUpdateIntervalMillis(500L)
            .setMinUpdateDistanceMeters(1.5f)
            .build()

        fusedClient.requestLocationUpdates(request, locationCallback, Looper.getMainLooper())
    }

    private fun handleNewLocation(loc: Location) {
        val current = _state.value
        val prevLoc = current.location
        val previousBearing = prevLoc?.bearing ?: 0f
        val movedMiles = if (prevLoc != null) {
            RouteSearchEngine.haversineMiles(
                prevLoc.lat,
                prevLoc.lon,
                loc.latitude,
                loc.longitude
            )
        } else {
            0.0
        }
        val speedMps = if (loc.hasSpeed()) loc.speed else 0f
        val bearing = when {
            loc.hasBearing() && loc.hasSpeed() && loc.speed >= 2.2f -> loc.bearing
            prevLoc != null && movedMiles >= 0.005 && (!loc.hasAccuracy() || loc.accuracy <= 25f) ->
                computeBearing(
                    prevLoc.lat,
                    prevLoc.lon,
                    loc.latitude,
                    loc.longitude
                )
            else -> previousBearing
        }

        val liveGps = LiveGpsState(
            lat = loc.latitude,
            lon = loc.longitude,
            bearing = bearing,
            speedMps = speedMps,
            accuracyMeters = if (loc.hasAccuracy()) loc.accuracy else 0f,
            timestampMillis = loc.time,
            currentStreet = cachedIdleStreet
        )

        // Update idle street asynchronously via Android Geocoder (throttled)
        maybeReverseGeocodeStreet(loc.latitude, loc.longitude)

        val activeNav = current.activeNavigation
        if (current.phase == NavPhase.NAVIGATING && activeNav != null) {
            val updatedNav = computeNavigationState(
                route = activeNav.route,
                gps = liveGps,
                isRerouting = activeNav.isRerouting,
                previousSnappedBearing = activeNav.snappedBearing
            )
            _state.update {
                it.copy(
                    location = liveGps.copy(
                        currentStreet = updatedNav.currentStreet.ifBlank { cachedIdleStreet }
                    ),
                    activeNavigation = updatedNav
                )
            }

            evaluateVoiceAndReroute(liveGps, updatedNav)
        } else {
            _state.update { it.copy(location = liveGps) }
        }
    }

    private fun evaluateVoiceAndReroute(gps: LiveGpsState, nav: ActiveNavigationState) {
        val unit = _state.value.settings.distanceUnit
        val route = nav.route

        if (nav.hasArrived) {
            voiceEngine.speakAlert(route.id, SpeechTier.ARRIVAL, "You have arrived.")
            return
        }

        val next = nav.nextManeuver
        if (next != null) {
            val dist = nav.distanceToNextManeuverMiles
            when {
                dist <= 0.07 -> voiceEngine.speakManeuver(
                    route.id, next, dist, SpeechTier.IMMEDIATE, unit
                )
                dist <= 0.28 -> voiceEngine.speakManeuver(
                    route.id, next, dist, SpeechTier.NEAR_APPROACH, unit
                )
                dist <= 0.85 -> voiceEngine.speakManeuver(
                    route.id, next, dist, SpeechTier.FAR_APPROACH, unit
                )
            }
        }

        val nearestRoutePoint = route.points.getOrNull(nav.nearestShapeIndex)
        val offRouteMiles = if (nearestRoutePoint != null) {
            RouteSearchEngine.haversineMiles(
                gps.lat, gps.lon, nearestRoutePoint.lat, nearestRoutePoint.lon
            )
        } else {
            0.0
        }
        val now = System.currentTimeMillis()
        if (offRouteMiles > 0.05 && !nav.isRerouting && now - lastRerouteAttemptMs > 12_000L) {
            triggerReroute(gps, route.destination)
        }
    }

    private fun triggerReroute(gps: LiveGpsState, destination: NavPlace) {
        lastRerouteAttemptMs = System.currentTimeMillis()
        rerouteJob?.cancel()
        _state.update { current ->
            current.copy(
                activeNavigation = current.activeNavigation?.copy(isRerouting = true)
            )
        }
        voiceEngine.speakAlert(
            routeId = _state.value.activeNavigation?.route?.id ?: "reroute",
            tier = SpeechTier.REROUTE,
            text = "Rerouting."
        )

        rerouteJob = scope.launch {
            val result = previewEngine.fetchRoutes(gps.lat, gps.lon, destination)
            result.fold(
                onSuccess = { routes ->
                    if (_state.value.phase != NavPhase.NAVIGATING) return@fold
                    val primary = routes.firstOrNull() ?: return@fold
                    prepareCumulativeMiles(primary)
                    isRouteSnapped = false
                    voiceEngine.resetForRoute(primary.id)
                    val refreshed = computeNavigationState(
                        route = primary,
                        gps = gps,
                        isRerouting = false,
                        previousSnappedBearing = _state.value.activeNavigation?.snappedBearing
                    )
                    _state.update { current ->
                        if (current.phase != NavPhase.NAVIGATING) current
                        else current.copy(
                            previewRoutes = routes,
                            selectedRouteIndex = 0,
                            activeNavigation = refreshed
                        )
                    }
                },
                onFailure = {
                    if (_state.value.phase != NavPhase.NAVIGATING) return@fold
                    _state.update { current ->
                        current.copy(
                            activeNavigation = current.activeNavigation?.copy(isRerouting = false)
                        )
                    }
                }
            )
        }
    }

    private fun prepareCumulativeMiles(route: NavRoute) {
        if (cumulativeMilesCacheRouteId == route.id &&
            cumulativeMilesFromStart.size == route.points.size
        ) {
            return
        }
        val pts = route.points
        val arr = DoubleArray(pts.size)
        var acc = 0.0
        for (i in 1 until pts.size) {
            acc += RouteSearchEngine.haversineMiles(
                pts[i - 1].lat, pts[i - 1].lon,
                pts[i].lat, pts[i].lon
            )
            arr[i] = acc
        }
        cumulativeMilesFromStart = arr
        cumulativeMilesCacheRouteId = route.id
    }

    private fun computeNavigationState(
        route: NavRoute,
        gps: LiveGpsState,
        isRerouting: Boolean,
        previousSnappedBearing: Float? = null
    ): ActiveNavigationState {
        prepareCumulativeMiles(route)
        val pts = route.points
        var bestIdx = 0
        var bestDist = Double.MAX_VALUE
        for (i in pts.indices) {
            val d = RouteSearchEngine.haversineMiles(gps.lat, gps.lon, pts[i].lat, pts[i].lon)
            if (d < bestDist) {
                bestDist = d
                bestIdx = i
            }
        }

        val totalPolylineMiles = cumulativeMilesFromStart.lastOrNull() ?: route.totalDistanceMiles
        val coveredMiles = cumulativeMilesFromStart.getOrElse(bestIdx) { 0.0 }
        val remainingMiles = (totalPolylineMiles - coveredMiles).coerceAtLeast(0.0)

        val progressRatio = if (totalPolylineMiles > 0.01) {
            (remainingMiles / totalPolylineMiles).coerceIn(0.0, 1.0)
        } else {
            0.0
        }
        val remainingSeconds = route.totalDurationSeconds * progressRatio

        val maneuvers = route.maneuvers
        val currentIdx = maneuvers.indexOfLast { it.beginShapeIndex <= bestIdx }.coerceAtLeast(0)
        val currentManeuver = maneuvers.getOrNull(currentIdx)
        val nextIdx = (currentIdx + 1).coerceAtMost(maneuvers.lastIndex.coerceAtLeast(0))
        val nextManeuver = maneuvers.getOrNull(nextIdx)
        val followingManeuver = maneuvers.getOrNull(nextIdx + 1)

        val distToNext = if (nextManeuver != null) {
            val nextStartIdx = nextManeuver.beginShapeIndex.coerceIn(0, pts.lastIndex)
            val nextCumulative = cumulativeMilesFromStart.getOrElse(nextStartIdx) { totalPolylineMiles }
            (nextCumulative - coveredMiles).coerceAtLeast(0.0)
        } else {
            remainingMiles
        }

        val snappedPoint = pts[bestIdx]
        val nextAheadPoint = pts[(bestIdx + 1).coerceAtMost(pts.lastIndex)]
        val segmentBearing = if (bestIdx < pts.lastIndex) {
            computeBearing(snappedPoint.lat, snappedPoint.lon, nextAheadPoint.lat, nextAheadPoint.lon)
        } else {
            gps.bearing
        }

        // Hysteresis aligned with the 0.05 mi off-route reroute threshold:
        // snap within 0.035 mi, hold snap up to 0.045 mi, and unsnap cleanly before rerouting.
        val shouldSnap = if (isRouteSnapped) {
            bestDist <= 0.045
        } else {
            bestDist <= 0.035
        }
        isRouteSnapped = shouldSnap

        // Smoothly transition between road segmentBearing (low speed) and gps.bearing (driving speed)
        val targetBearing = if (shouldSnap) {
            when {
                gps.speedMps < 2.2f -> segmentBearing
                gps.speedMps < 5.0f -> {
                    val blend = ((gps.speedMps - 2.2f) / 2.8f).coerceIn(0f, 1f)
                    lerpBearing(segmentBearing, gps.bearing, blend)
                }
                else -> gps.bearing
            }
        } else {
            gps.bearing
        }
        val smoothedBearing = if (previousSnappedBearing != null) {
            val alpha = if (gps.speedMps < 2.2f) 0.35f else 0.6f
            lerpBearing(previousSnappedBearing, targetBearing, alpha)
        } else {
            targetBearing
        }

        val distToDestination = RouteSearchEngine.haversineMiles(
            gps.lat, gps.lon,
            route.destination.lat, route.destination.lon
        )
        val nearRouteEnd = remainingMiles <= 0.1 || bestIdx >= (pts.lastIndex - 10).coerceAtLeast(0)
        val hasArrived = distToDestination <= 0.035 && nearRouteEnd

        val currentStreet = currentManeuver?.streetName?.takeIf { it.isNotBlank() }
            ?: cachedIdleStreet

        return ActiveNavigationState(
            route = route,
            currentManeuverIndex = currentIdx,
            nextManeuver = nextManeuver,
            followingManeuver = followingManeuver,
            distanceToNextManeuverMiles = distToNext,
            remainingDistanceMiles = remainingMiles,
            remainingDurationSeconds = remainingSeconds,
            etaEpochMillis = System.currentTimeMillis() + (remainingSeconds * 1000.0).toLong(),
            currentStreet = currentStreet,
            isRerouting = isRerouting,
            hasArrived = hasArrived,
            snappedLat = if (shouldSnap) snappedPoint.lat else gps.lat,
            snappedLon = if (shouldSnap) snappedPoint.lon else gps.lon,
            snappedBearing = smoothedBearing,
            nearestShapeIndex = bestIdx
        )
    }

    private fun maybeReverseGeocodeStreet(lat: Double, lon: Double) {
        val now = System.currentTimeMillis()
        val movedFar = lastGeocodeLat.isNaN() ||
            RouteSearchEngine.haversineMiles(lastGeocodeLat, lastGeocodeLon, lat, lon) > 0.06
        if (!movedFar && now - lastGeocodeMs < 15_000L) return
        if (!Geocoder.isPresent()) return

        lastGeocodeMs = now
        lastGeocodeLat = lat
        lastGeocodeLon = lon

        scope.launch {
            val street = withContext(Dispatchers.IO) {
                try {
                    val geocoder = Geocoder(appContext, Locale.getDefault())
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        var resolved = ""
                        val latch = java.util.concurrent.CountDownLatch(1)
                        geocoder.getFromLocation(lat, lon, 1) { list ->
                            resolved = list.firstOrNull()?.thoroughfare.orEmpty()
                            latch.countDown()
                        }
                        latch.await(1500, java.util.concurrent.TimeUnit.MILLISECONDS)
                        resolved
                    } else {
                        @Suppress("DEPRECATION")
                        geocoder.getFromLocation(lat, lon, 1)
                            ?.firstOrNull()?.thoroughfare.orEmpty()
                    }
                } catch (_: Throwable) {
                    ""
                }
            }
            if (street.isNotBlank()) {
                cachedIdleStreet = street
                _state.update { current ->
                    current.copy(
                        location = current.location?.copy(
                            currentStreet = current.activeNavigation?.currentStreet
                                ?.ifBlank { street } ?: street
                        )
                    )
                }
            }
        }
    }

    private fun computeBearing(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Float {
        val phi1 = Math.toRadians(lat1)
        val phi2 = Math.toRadians(lat2)
        val dLambda = Math.toRadians(lon2 - lon1)
        val y = sin(dLambda) * cos(phi2)
        val x = cos(phi1) * sin(phi2) - sin(phi1) * cos(phi2) * cos(dLambda)
        val deg = Math.toDegrees(atan2(y, x))
        return ((deg + 360.0) % 360.0).toFloat()
    }

    private fun lerpBearing(fromDeg: Float, toDeg: Float, fraction: Float): Float {
        val delta = (((toDeg - fromDeg) + 540f) % 360f) - 180f
        return ((fromDeg + delta * fraction.coerceIn(0f, 1f)) + 360f) % 360f
    }

    companion object {
        @Volatile
        private var instance: PhoneCarSyncController? = null

        fun getInstance(context: Context): PhoneCarSyncController {
            return instance ?: synchronized(this) {
                instance ?: PhoneCarSyncController(context.applicationContext).also {
                    instance = it
                }
            }
        }
    }
}

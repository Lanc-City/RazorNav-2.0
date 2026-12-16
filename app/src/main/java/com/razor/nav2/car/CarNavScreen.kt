package com.razor.nav2.car

import android.graphics.Rect
import android.text.SpannableString
import android.text.Spanned
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.car.app.CarContext
import androidx.car.app.Screen
import androidx.car.app.model.Action
import androidx.car.app.model.ActionStrip
import androidx.car.app.model.CarColor
import androidx.car.app.model.CarIcon
import androidx.car.app.model.DateTimeWithZone
import androidx.car.app.model.Distance
import androidx.car.app.model.DistanceSpan
import androidx.car.app.model.DurationSpan
import androidx.car.app.model.Header
import androidx.car.app.model.ItemList
import androidx.car.app.model.ListTemplate
import androidx.car.app.model.Row as CarRow
import androidx.car.app.model.SearchTemplate
import androidx.car.app.model.Template
import androidx.car.app.navigation.NavigationManager
import androidx.car.app.navigation.model.Maneuver
import androidx.car.app.navigation.model.NavigationTemplate
import androidx.car.app.navigation.model.RoutePreviewNavigationTemplate
import androidx.car.app.navigation.model.RoutingInfo
import androidx.car.app.navigation.model.Step
import androidx.car.app.navigation.model.TravelEstimate
import androidx.car.app.navigation.model.Trip
import androidx.core.graphics.drawable.IconCompat
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.lifecycleScope
import com.example.R
import com.example.ui.theme.LocalNavHudColors
import com.razor.nav2.map.RazorMapLibreView
import com.razor.nav2.preview.ManeuverDirection
import com.razor.nav2.preview.NavRoute
import com.razor.nav2.preview.RouteManeuver
import com.razor.nav2.search.NavPlace
import com.razor.nav2.settings.DistanceUnit
import com.razor.nav2.settings.MapThemeMode
import com.razor.nav2.settings.VoiceGuidanceMode
import com.razor.nav2.sync.NavPhase
import com.razor.nav2.sync.NavSyncState
import com.razor.nav2.sync.PhoneCarSyncController
import com.razor.nav2.sync.SearchTarget
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import java.util.TimeZone
import kotlin.math.roundToInt

class CarNavScreen(
    carContext: CarContext,
    private val syncController: PhoneCarSyncController,
    private val navigationManager: NavigationManager
) : Screen(carContext) {

    private var wasNavigating = false
    private var lastRenderedSignature = ""
    private var lastTripSignature = ""

    init {
        lifecycle.addObserver(object : DefaultLifecycleObserver {
            override fun onCreate(owner: LifecycleOwner) {
                lifecycleScope.launch {
                    syncController.state.collectLatest { state ->
                        syncNavigationManager(state)
                        val sig = buildTemplateSignature(state)
                        if (sig != lastRenderedSignature) {
                            lastRenderedSignature = sig
                            invalidate()
                        }
                    }
                }
            }
        })
    }

    private fun syncNavigationManager(state: NavSyncState) {
        val active = state.activeNavigation
        val isNavigatingNow = state.phase == NavPhase.NAVIGATING && active != null

        if (isNavigatingNow && !wasNavigating) {
            wasNavigating = true
            lastTripSignature = ""
            navigationManager.navigationStarted()
        } else if (!isNavigatingNow && wasNavigating) {
            wasNavigating = false
            lastTripSignature = ""
            navigationManager.navigationEnded()
        }

        if (active != null && state.phase == NavPhase.NAVIGATING) {
            val tripSig = buildTripSignature(state)
            if (tripSig == lastTripSignature) return
            lastTripSignature = tripSig

            val step = active.nextManeuver?.let { buildCarStep(it, state.settings.distanceUnit) }
            val estimate = buildTravelEstimate(
                distanceMiles = active.remainingDistanceMiles,
                durationSeconds = active.remainingDurationSeconds,
                etaEpochMillis = active.etaEpochMillis,
                unit = state.settings.distanceUnit
            )
            val tripBuilder = Trip.Builder()
            if (step != null) {
                tripBuilder.addStep(
                    step,
                    buildTravelEstimate(
                        distanceMiles = active.distanceToNextManeuverMiles,
                        durationSeconds = active.nextManeuver.durationSeconds,
                        etaEpochMillis = System.currentTimeMillis() + (active.nextManeuver.durationSeconds * 1000).toLong(),
                        unit = state.settings.distanceUnit
                    )
                )
            }
            tripBuilder.addDestination(
                androidx.car.app.navigation.model.Destination.Builder()
                    .setName(active.route.destination.name)
                    .setAddress(active.route.destination.address)
                    .build(),
                estimate
            )
            active.currentStreet.takeIf { it.isNotBlank() }?.let { tripBuilder.setCurrentRoad(it) }
            tripBuilder.setLoading(active.isRerouting)
            navigationManager.updateTrip(tripBuilder.build())
        }
    }

    override fun onGetTemplate(): Template {
        val state = syncController.state.value
        return when (state.phase) {
            NavPhase.PREVIEW -> buildPreviewTemplate(state)
            NavPhase.NAVIGATING -> buildActiveNavigationTemplate(state)
            NavPhase.IDLE, NavPhase.SEARCHING -> buildIdleNavigationTemplate(state)
        }
    }

    private fun buildIdleNavigationTemplate(state: NavSyncState): Template {
        val voiceTitle = when (state.settings.voiceGuidanceMode) {
            VoiceGuidanceMode.OFF -> carContext.getString(R.string.car_unmute)
            else -> carContext.getString(R.string.car_mute)
        }

        val actionStrip = ActionStrip.Builder()
            .addAction(
                Action.Builder()
                    .setTitle(carContext.getString(R.string.car_search))
                    .setOnClickListener {
                        screenManager.push(
                            CarSearchScreen(carContext, syncController, SearchTarget.NAVIGATE_TO)
                        )
                    }
                    .build()
            )
            .addAction(
                Action.Builder()
                    .setTitle("Places")
                    .setOnClickListener {
                        screenManager.push(CarPlacesScreen(carContext, syncController))
                    }
                    .build()
            )
            .addAction(
                Action.Builder()
                    .setTitle(voiceTitle)
                    .setOnClickListener { syncController.cycleVoiceGuidanceMode() }
                    .build()
            )
            .build()

        val mapActionStrip = ActionStrip.Builder()
            .addAction(Action.PAN)
            .addAction(
                Action.Builder()
                    .setIcon(
                        CarIcon.Builder(
                            IconCompat.createWithResource(carContext, android.R.drawable.ic_menu_mylocation)
                        ).build()
                    )
                    .setOnClickListener { syncController.setCameraFollowing(true) }
                    .build()
            )
            .build()

        return NavigationTemplate.Builder()
            .setActionStrip(actionStrip)
            .setMapActionStrip(mapActionStrip)
            .setBackgroundColor(carBannerColor(state.resolvedTheme))
            .build()
    }

    @Suppress("DEPRECATION")
    private fun buildPreviewTemplate(state: NavSyncState): Template {
        val header = Header.Builder()
            .setTitle(state.activeDestination?.name ?: carContext.getString(R.string.app_name))
            .setStartHeaderAction(Action.BACK)
            .build()

        val builder = RoutePreviewNavigationTemplate.Builder()
            .setHeader(header)

        if (state.isLoadingRoutes) {
            return builder.setLoading(true).build()
        }

        val listBuilder = ItemList.Builder()
        if (state.previewRoutes.isEmpty()) {
            listBuilder.setNoItemsMessage(
                state.routeError ?: carContext.getString(R.string.calculating_route)
            )
        } else {
            state.previewRoutes.forEachIndexed { idx, route ->
                val title = buildRouteRowTitle(route, idx == 0, state.settings.distanceUnit)
                listBuilder.addItem(
                    CarRow.Builder()
                        .setTitle(title)
                        .addText(route.summaryVia)
                        .build()
                )
            }
            listBuilder.setSelectedIndex(state.selectedRouteIndex.coerceIn(0, state.previewRoutes.lastIndex))
            listBuilder.setOnSelectedListener { selectedIdx ->
                syncController.selectPreviewRoute(selectedIdx)
            }
            builder.setNavigateAction(
                Action.Builder()
                    .setTitle(carContext.getString(R.string.car_start))
                    .setOnClickListener { syncController.startNavigation() }
                    .build()
            )
        }

        builder.setActionStrip(
            ActionStrip.Builder()
                .addAction(
                    Action.Builder()
                        .setTitle(carContext.getString(R.string.cancel))
                        .setOnClickListener { syncController.cancelRoutePreview() }
                        .build()
                )
                .build()
        )
        builder.setItemList(listBuilder.build())
        return builder.build()
    }

    private fun buildActiveNavigationTemplate(state: NavSyncState): Template {
        val active = state.activeNavigation ?: return buildIdleNavigationTemplate(state)

        val voiceLabel = if (state.settings.voiceGuidanceMode == VoiceGuidanceMode.OFF) {
            carContext.getString(R.string.car_unmute)
        } else {
            carContext.getString(R.string.car_mute)
        }

        val actionStrip = ActionStrip.Builder()
            .addAction(
                Action.Builder()
                    .setTitle(carContext.getString(R.string.car_search))
                    .setOnClickListener {
                        screenManager.push(
                            CarSearchScreen(carContext, syncController, SearchTarget.NAVIGATE_TO)
                        )
                    }
                    .build()
            )
            .addAction(
                Action.Builder()
                    .setTitle(voiceLabel)
                    .setOnClickListener { syncController.cycleVoiceGuidanceMode() }
                    .build()
            )
            .addAction(
                Action.Builder()
                    .setTitle(carContext.getString(R.string.car_stop))
                    .setOnClickListener { syncController.stopNavigation() }
                    .build()
            )
            .build()

        val mapActionStrip = ActionStrip.Builder()
            .addAction(Action.PAN)
            .addAction(
                Action.Builder()
                    .setIcon(
                        CarIcon.Builder(
                            IconCompat.createWithResource(carContext, android.R.drawable.ic_menu_mylocation)
                        ).build()
                    )
                    .setOnClickListener { syncController.setCameraFollowing(true) }
                    .build()
            )
            .build()

        val builder = NavigationTemplate.Builder()
            .setActionStrip(actionStrip)
            .setMapActionStrip(mapActionStrip)
            .setBackgroundColor(carBannerColor(state.resolvedTheme))

        val next = active.nextManeuver
        if (next != null) {
            val routingBuilder = RoutingInfo.Builder()
                .setLoading(active.isRerouting)
            if (!active.isRerouting) {
                routingBuilder.setCurrentStep(
                    buildCarStep(next, state.settings.distanceUnit),
                    buildCarDistance(active.distanceToNextManeuverMiles, state.settings.distanceUnit)
                )
                active.followingManeuver?.let { following ->
                    routingBuilder.setNextStep(buildCarStep(following, state.settings.distanceUnit))
                }
            }
            builder.setNavigationInfo(routingBuilder.build())
        }

        builder.setDestinationTravelEstimate(
            buildTravelEstimate(
                distanceMiles = active.remainingDistanceMiles,
                durationSeconds = active.remainingDurationSeconds,
                etaEpochMillis = active.etaEpochMillis,
                unit = state.settings.distanceUnit
            )
        )
        return builder.build()
    }

    private fun buildRouteRowTitle(route: NavRoute, isBest: Boolean, unit: DistanceUnit): SpannableString {
        val durationSec = route.totalDurationSeconds.roundToInt().coerceAtLeast(60).toLong()
        val suffix = if (isBest) " • Best" else ""
        val text = "  $suffix"
        return SpannableString(text).apply {
            setSpan(DurationSpan.create(durationSec), 0, 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            setSpan(
                DistanceSpan.create(
                    buildCarDistance(route.totalDistanceMiles, unit)
                ),
                1,
                2,
                Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
            )
        }
    }

    private fun buildCarStep(maneuver: RouteManeuver, unit: DistanceUnit): Step {
        val cue = maneuver.exitBannerText ?: maneuver.streetName.ifBlank { maneuver.instruction }
        val stepBuilder = Step.Builder(cue)
            .setManeuver(
                Maneuver.Builder(mapCarManeuverType(maneuver.direction))
                    .setIcon(CarIcon.APP_ICON)
                    .build()
            )
        maneuver.streetName.takeIf { it.isNotBlank() }?.let { stepBuilder.setRoad(it) }
        return stepBuilder.build()
    }

    private fun buildTravelEstimate(
        distanceMiles: Double,
        durationSeconds: Double,
        etaEpochMillis: Long,
        unit: DistanceUnit
    ): TravelEstimate {
        val arrival = DateTimeWithZone.create(etaEpochMillis, TimeZone.getDefault())
        return TravelEstimate.Builder(
            buildCarDistance(distanceMiles, unit),
            arrival
        )
            .setRemainingTimeSeconds(durationSeconds.roundToInt().coerceAtLeast(0).toLong())
            .build()
    }

    private fun buildCarDistance(miles: Double, unit: DistanceUnit): Distance {
        return when (unit) {
            DistanceUnit.MILES -> {
                if (miles >= 0.25) {
                    Distance.create(miles, Distance.UNIT_MILES)
                } else {
                    Distance.create((miles * 5280.0).coerceAtLeast(50.0), Distance.UNIT_FEET)
                }
            }
            DistanceUnit.KILOMETERS -> {
                val km = miles * 1.60934
                if (km >= 1.0) {
                    Distance.create(km, Distance.UNIT_KILOMETERS)
                } else {
                    Distance.create((km * 1000.0).coerceAtLeast(25.0), Distance.UNIT_METERS)
                }
            }
        }
    }

    private fun mapCarManeuverType(direction: ManeuverDirection): Int = when (direction) {
        ManeuverDirection.START -> Maneuver.TYPE_DEPART
        ManeuverDirection.DESTINATION -> Maneuver.TYPE_DESTINATION
        ManeuverDirection.STRAIGHT -> Maneuver.TYPE_STRAIGHT
        ManeuverDirection.SLIGHT_RIGHT -> Maneuver.TYPE_TURN_SLIGHT_RIGHT
        ManeuverDirection.RIGHT -> Maneuver.TYPE_TURN_NORMAL_RIGHT
        ManeuverDirection.SHARP_RIGHT -> Maneuver.TYPE_TURN_SHARP_RIGHT
        ManeuverDirection.UTURN_RIGHT -> Maneuver.TYPE_U_TURN_RIGHT
        ManeuverDirection.UTURN_LEFT -> Maneuver.TYPE_U_TURN_LEFT
        ManeuverDirection.SHARP_LEFT -> Maneuver.TYPE_TURN_SHARP_LEFT
        ManeuverDirection.LEFT -> Maneuver.TYPE_TURN_NORMAL_LEFT
        ManeuverDirection.SLIGHT_LEFT -> Maneuver.TYPE_TURN_SLIGHT_LEFT
        ManeuverDirection.RAMP_RIGHT, ManeuverDirection.EXIT_RIGHT -> Maneuver.TYPE_OFF_RAMP_NORMAL_RIGHT
        ManeuverDirection.RAMP_LEFT, ManeuverDirection.EXIT_LEFT -> Maneuver.TYPE_OFF_RAMP_NORMAL_LEFT
        ManeuverDirection.MERGE -> Maneuver.TYPE_MERGE_SIDE_UNSPECIFIED
        ManeuverDirection.ROUNDABOUT -> Maneuver.TYPE_ROUNDABOUT_ENTER_AND_EXIT_CCW
    }

    private fun carBannerColor(mode: MapThemeMode): CarColor = when (mode) {
        MapThemeMode.DAY -> CarColor.createCustom(0xFF0284C7.toInt(), 0xFF0284C7.toInt())
        MapThemeMode.DUSK -> CarColor.createCustom(0xFF1E253D.toInt(), 0xFF1E253D.toInt())
        MapThemeMode.NIGHT -> CarColor.createCustom(0xFF131A26.toInt(), 0xFF131A26.toInt())
    }

    private fun buildTemplateSignature(state: NavSyncState): String {
        val nav = state.activeNavigation
        val distBucket = nav?.let { formatDistanceBucket(it.distanceToNextManeuverMiles) } ?: "NONE"
        val remBucket = nav?.remainingDistanceMiles?.let { (it * 10).roundToInt() } ?: -1
        val etaMinuteBucket = nav?.let { it.etaEpochMillis / 60_000L } ?: -1L
        return "${state.phase}|${state.resolvedTheme}|${state.settings.voiceGuidanceMode}|" +
            "${state.settings.distanceUnit}|${state.isLoadingRoutes}|${state.routeError}|" +
            "${state.activeDestination?.id}|${state.previewRoutes.size}|${state.selectedRouteIndex}|" +
            "${nav?.route?.id}|${nav?.currentManeuverIndex}|$distBucket|$remBucket|" +
            "$etaMinuteBucket|${nav?.isRerouting}|${nav?.hasArrived}"
    }

    private fun buildTripSignature(state: NavSyncState): String {
        val nav = state.activeNavigation ?: return "${state.phase}|NONE"
        val distBucket = formatDistanceBucket(nav.distanceToNextManeuverMiles)
        val remBucket = (nav.remainingDistanceMiles * 10).roundToInt()
        val etaMinuteBucket = nav.etaEpochMillis / 60_000L
        return "${state.phase}|${nav.route.id}|${nav.currentManeuverIndex}|" +
            "$distBucket|$remBucket|$etaMinuteBucket|${nav.currentStreet}|" +
            "${nav.isRerouting}|${nav.hasArrived}|${state.settings.distanceUnit}"
    }

    private fun formatDistanceBucket(miles: Double): String {
        return if (miles < 0.25) {
            "near:${(miles * 50).roundToInt()}"
        } else {
            "far:${(miles * 20).roundToInt()}"
        }
    }
}

class CarPlacesScreen(
    carContext: CarContext,
    private val syncController: PhoneCarSyncController
) : Screen(carContext) {

    init {
        lifecycle.addObserver(object : DefaultLifecycleObserver {
            override fun onCreate(owner: LifecycleOwner) {
                lifecycleScope.launch {
                    syncController.state.collectLatest { invalidate() }
                }
            }
        })
    }

    override fun onGetTemplate(): Template {
        val state = syncController.state.value
        val listBuilder = ItemList.Builder()

        val home = state.settings.homePlace
        listBuilder.addItem(
            CarRow.Builder()
                .setTitle(if (home != null) carContext.getString(R.string.shortcut_home) else carContext.getString(R.string.shortcut_set_home))
                .addText(home?.address ?: carContext.getString(R.string.set_home_hint))
                .setOnClickListener {
                    if (home != null) {
                        syncController.onHomeShortcutClicked()
                        screenManager.pop()
                    } else {
                        screenManager.push(
                            CarSearchScreen(carContext, syncController, SearchTarget.SET_HOME)
                        )
                    }
                }
                .build()
        )

        val work = state.settings.workPlace
        listBuilder.addItem(
            CarRow.Builder()
                .setTitle(if (work != null) carContext.getString(R.string.shortcut_work) else carContext.getString(R.string.shortcut_set_work))
                .addText(work?.address ?: carContext.getString(R.string.set_work_hint))
                .setOnClickListener {
                    if (work != null) {
                        syncController.onWorkShortcutClicked()
                        screenManager.pop()
                    } else {
                        screenManager.push(
                            CarSearchScreen(carContext, syncController, SearchTarget.SET_WORK)
                        )
                    }
                }
                .build()
        )

        state.settings.recentPlaces.take(4).forEach { place ->
            listBuilder.addItem(
                CarRow.Builder()
                    .setTitle(place.name)
                    .addText(place.address)
                    .setOnClickListener {
                        syncController.selectPlace(place)
                        screenManager.pop()
                    }
                    .build()
            )
        }

        val header = Header.Builder()
            .setTitle(carContext.getString(R.string.recent_destinations))
            .setStartHeaderAction(Action.BACK)
            .addEndHeaderAction(
                Action.Builder()
                    .setTitle(carContext.getString(R.string.car_search))
                    .setOnClickListener {
                        screenManager.push(
                            CarSearchScreen(carContext, syncController, SearchTarget.NAVIGATE_TO)
                        )
                    }
                    .build()
            )
            .build()

        return ListTemplate.Builder()
            .setHeader(header)
            .setSingleList(listBuilder.build())
            .build()
    }
}

class CarSearchScreen(
    carContext: CarContext,
    private val syncController: PhoneCarSyncController,
    private val target: SearchTarget
) : Screen(carContext) {

    private var lastResultsSignature = ""

    init {
        syncController.openSearch(target)
        lifecycle.addObserver(object : DefaultLifecycleObserver {
            override fun onCreate(owner: LifecycleOwner) {
                lifecycleScope.launch {
                    syncController.state.collectLatest { state ->
                        val sig = "${state.isSearching}|${state.searchResults.size}|${state.searchError}"
                        if (sig != lastResultsSignature) {
                            lastResultsSignature = sig
                            invalidate()
                        }
                    }
                }
            }

            override fun onDestroy(owner: LifecycleOwner) {
                if (syncController.state.value.phase == NavPhase.SEARCHING) {
                    syncController.closeSearch()
                }
            }
        })
    }

    override fun onGetTemplate(): Template {
        val state = syncController.state.value
        val hint = when (target) {
            SearchTarget.SET_HOME -> carContext.getString(R.string.set_home_hint)
            SearchTarget.SET_WORK -> carContext.getString(R.string.set_work_hint)
            SearchTarget.NAVIGATE_TO -> carContext.getString(R.string.where_to_hint)
        }

        val listBuilder = ItemList.Builder()
        val items: List<NavPlace> = if (state.searchResults.isNotEmpty()) {
            state.searchResults.take(6)
        } else {
            state.settings.recentPlaces.take(5)
        }

        if (items.isEmpty()) {
            listBuilder.setNoItemsMessage(
                state.searchError ?: carContext.getString(R.string.no_search_results)
            )
        } else {
            items.forEach { place ->
                val distLabel = place.distanceMiles?.let { " • ${"%.1f".format(it)} mi" } ?: ""
                listBuilder.addItem(
                    CarRow.Builder()
                        .setTitle(place.name)
                        .addText("${place.address}$distLabel")
                        .setOnClickListener {
                            syncController.selectPlace(place)
                            screenManager.pop()
                        }
                        .build()
                )
            }
        }

        return SearchTemplate.Builder(
            object : SearchTemplate.SearchCallback {
                override fun onSearchTextChanged(searchText: String) {
                    syncController.updateSearchQuery(searchText)
                }

                override fun onSearchSubmitted(searchText: String) {
                    syncController.submitSearchNow(searchText)
                }
            }
        )
            .setHeaderAction(Action.BACK)
            .setSearchHint(hint)
            .setShowKeyboardByDefault(true)
            .setItemList(listBuilder.build())
            .build()
    }
}

@Composable
fun CarMapPresentationContent(
    state: NavSyncState,
    visibleArea: Rect?,
    onUserPannedMap: () -> Unit
) {
    val hud = LocalNavHudColors.current
    val activeNav = state.activeNavigation
    val density = LocalDensity.current

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val surfaceHeightPx = constraints.maxHeight
        val obscuredBottomPx = if (visibleArea != null && visibleArea.bottom in 1 until surfaceHeightPx) {
            (surfaceHeightPx - visibleArea.bottom).coerceIn(0, surfaceHeightPx / 2)
        } else {
            0
        }
        val bottomPaddingDp = with(density) { obscuredBottomPx.toDp() } + 16.dp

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
            modifier = Modifier.fillMaxSize(),
            bottomInsetPaddingPx = obscuredBottomPx
        )

        // Synced Corner Car HUD (Speedometer + Current Street Pill inside unobstructed area)
        Row(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 18.dp, bottom = bottomPaddingDp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            val street = activeNav?.currentStreet?.takeIf { it.isNotBlank() }
                ?: state.location?.currentStreet.orEmpty()
            if (street.isNotBlank()) {
                Surface(
                    color = hud.hudSurface.copy(alpha = 0.92f),
                    shape = RoundedCornerShape(18.dp),
                    border = BorderStroke(1.dp, hud.hudDivider)
                ) {
                    Text(
                        text = street,
                        style = MaterialTheme.typography.labelLarge,
                        color = hud.hudOnSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .widthIn(max = 220.dp)
                            .padding(horizontal = 12.dp, vertical = 8.dp)
                    )
                }
            }

            val speed = when (state.settings.distanceUnit) {
                DistanceUnit.MILES -> state.location?.speedMph ?: 0
                DistanceUnit.KILOMETERS -> state.location?.speedKmh ?: 0
            }
            Surface(
                color = hud.hudSurface.copy(alpha = 0.94f),
                shape = CircleShape,
                border = BorderStroke(2.dp, hud.hudDivider),
                modifier = Modifier.size(62.dp)
            ) {
                Column(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = speed.toString(),
                        style = MaterialTheme.typography.titleLarge.copy(
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Bold
                        ),
                        color = hud.hudOnSurface
                    )
                    Text(
                        text = state.settings.distanceUnit.speedSuffix,
                        style = MaterialTheme.typography.labelSmall,
                        color = hud.hudOnSurfaceSecondary
                    )
                }
            }
        }
    }
}

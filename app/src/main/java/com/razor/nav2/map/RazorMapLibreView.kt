package com.razor.nav2.map

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.razor.nav2.preview.NavRoute
import com.razor.nav2.preview.RoutePoint
import com.razor.nav2.sync.LiveGpsState
import com.razor.nav2.sync.NavPhase
import org.maplibre.android.MapLibre
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.geometry.LatLngBounds
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style
import org.maplibre.android.style.expressions.Expression
import org.maplibre.android.style.layers.LineLayer
import org.maplibre.android.style.layers.Property
import org.maplibre.android.style.layers.PropertyFactory
import org.maplibre.android.style.layers.SymbolLayer
import org.maplibre.android.style.sources.GeoJsonSource
import org.maplibre.geojson.Feature
import org.maplibre.geojson.FeatureCollection
import org.maplibre.geojson.LineString
import org.maplibre.geojson.Point

@Composable
fun RazorMapLibreView(
    styleUri: String,
    location: LiveGpsState?,
    phase: NavPhase,
    previewRoutes: List<NavRoute>,
    selectedRouteIndex: Int,
    snappedLat: Double?,
    snappedLon: Double?,
    snappedBearing: Float?,
    isCameraFollowing: Boolean,
    onUserPannedMap: () -> Unit,
    modifier: Modifier = Modifier,
    bottomInsetPaddingPx: Int = 0
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    remember(context) {
        MapLibre.getInstance(context.applicationContext)
    }

    val mapView = remember(context) {
        MapView(context).apply {
            onCreate(null)
        }
    }

    var mapInstance by remember { mutableStateOf<MapLibreMap?>(null) }
    var loadedStyleUri by remember { mutableStateOf<String?>(null) }
    var latestRequestedStyleUri by remember { mutableStateOf<String?>(null) }
    var loadedStyle by remember { mutableStateOf<Style?>(null) }
    var lastFittedPreviewRouteKey by remember { mutableStateOf<String?>(null) }
    var hasDoneInitialCenter by remember { mutableStateOf(false) }
    var wasCameraFollowing by remember { mutableStateOf(isCameraFollowing) }
    var lastCameraPhase by remember { mutableStateOf<NavPhase?>(null) }
    var lastAppliedBearing by remember { mutableStateOf<Double?>(null) }

    val latestPhase by rememberUpdatedState(phase)
    val latestPreviewRoutes by rememberUpdatedState(previewRoutes)
    val latestSelectedRouteIndex by rememberUpdatedState(selectedRouteIndex)
    val latestLocation by rememberUpdatedState(location)
    val latestSnappedLat by rememberUpdatedState(snappedLat)
    val latestSnappedLon by rememberUpdatedState(snappedLon)
    val latestSnappedBearing by rememberUpdatedState(snappedBearing)

    DisposableEffect(lifecycleOwner, mapView) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> mapView.onStart()
                Lifecycle.Event.ON_RESUME -> mapView.onResume()
                Lifecycle.Event.ON_PAUSE -> mapView.onPause()
                Lifecycle.Event.ON_STOP -> mapView.onStop()
                Lifecycle.Event.ON_DESTROY -> mapView.onDestroy()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        if (lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) {
            mapView.onStart()
        }
        if (lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
            mapView.onResume()
        }
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            mapView.onPause()
            mapView.onStop()
            mapView.onDestroy()
        }
    }

    // Load or swap MapLibre style JSON asset whenever Day/Dusk/Night resolves
    LaunchedEffect(mapInstance, styleUri) {
        val map = mapInstance ?: return@LaunchedEffect
        if (loadedStyleUri != styleUri || latestRequestedStyleUri != styleUri) {
            latestRequestedStyleUri = styleUri
            loadedStyle = null
            map.setStyle(Style.Builder().fromUri(styleUri)) { style ->
                if (latestRequestedStyleUri != styleUri) return@setStyle
                ensureOverlaySourcesAndLayers(style)
                updateOverlayData(
                    style = style,
                    phase = latestPhase,
                    previewRoutes = latestPreviewRoutes,
                    selectedRouteIndex = latestSelectedRouteIndex,
                    location = latestLocation,
                    snappedLat = latestSnappedLat,
                    snappedLon = latestSnappedLon,
                    snappedBearing = latestSnappedBearing
                )
                loadedStyleUri = styleUri
                loadedStyle = style
            }
        }
    }

    // Update GeoJSON sources for routes, destination pin, and vehicle puck
    LaunchedEffect(
        loadedStyle,
        phase,
        previewRoutes,
        selectedRouteIndex,
        location,
        snappedLat,
        snappedLon,
        snappedBearing
    ) {
        val style = loadedStyle ?: return@LaunchedEffect
        if (!style.isFullyLoaded) return@LaunchedEffect
        ensureOverlaySourcesAndLayers(style)
        updateOverlayData(
            style = style,
            phase = phase,
            previewRoutes = previewRoutes,
            selectedRouteIndex = selectedRouteIndex,
            location = location,
            snappedLat = snappedLat,
            snappedLon = snappedLon,
            snappedBearing = snappedBearing
        )
    }

    // Update camera smoothly based on mode & follow state
    LaunchedEffect(
        mapInstance,
        phase,
        previewRoutes,
        selectedRouteIndex,
        location,
        snappedLat,
        snappedLon,
        snappedBearing,
        isCameraFollowing,
        bottomInsetPaddingPx
    ) {
        val map = mapInstance ?: return@LaunchedEffect

        if (phase == NavPhase.PREVIEW && previewRoutes.isNotEmpty()) {
            val routeKey = previewRoutes.joinToString("|") { it.id } + ":$selectedRouteIndex"
            if (lastFittedPreviewRouteKey != routeKey) {
                lastFittedPreviewRouteKey = routeKey
                val allPoints = previewRoutes.flatMap { it.points }
                if (allPoints.size >= 2) {
                    val builder = LatLngBounds.Builder()
                    allPoints.forEach { builder.include(LatLng(it.lat, it.lon)) }
                    location?.let { builder.include(LatLng(it.lat, it.lon)) }
                    val bounds = builder.build()
                    map.animateCamera(
                        CameraUpdateFactory.newLatLngBounds(
                            bounds,
                            110,
                            240,
                            110,
                            (340 + bottomInsetPaddingPx / 2).coerceAtLeast(320)
                        ),
                        650
                    )
                }
            }
            wasCameraFollowing = isCameraFollowing
            lastCameraPhase = phase
            lastAppliedBearing = null
            return@LaunchedEffect
        } else {
            lastFittedPreviewRouteKey = null
        }

        if (!isCameraFollowing) {
            wasCameraFollowing = false
            lastCameraPhase = phase
            return@LaunchedEffect
        }

        val targetLat = snappedLat ?: location?.lat ?: return@LaunchedEffect
        val targetLon = snappedLon ?: location?.lon ?: return@LaunchedEffect
        val rawTargetBearing = (snappedBearing ?: location?.bearing ?: 0f).toDouble()
        val speedMps = location?.speedMps ?: 0f

        val isInitialCenter = !hasDoneInitialCenter
        val isRecenterOrPhaseChange = !isInitialCenter &&
            (!wasCameraFollowing || (lastCameraPhase != null && lastCameraPhase != phase))

        val effectiveBearing = if (phase == NavPhase.NAVIGATING) {
            val prevBearing = lastAppliedBearing
            val chosen = if (
                !isInitialCenter &&
                !isRecenterOrPhaseChange &&
                prevBearing != null &&
                speedMps < 3.0f &&
                angularDifferenceDegrees(rawTargetBearing, prevBearing) < 2.5
            ) {
                prevBearing
            } else {
                rawTargetBearing
            }
            lastAppliedBearing = chosen
            chosen
        } else {
            lastAppliedBearing = null
            0.0
        }

        val camPosition = CameraPosition.Builder()
            .target(LatLng(targetLat, targetLon))
            .zoom(if (phase == NavPhase.NAVIGATING) 17.4 else 16.2)
            .tilt(if (phase == NavPhase.NAVIGATING) 54.0 else 32.0)
            .bearing(effectiveBearing)
            .padding(
                0.0,
                if (phase == NavPhase.NAVIGATING) 180.0 else 60.0,
                0.0,
                (if (phase == NavPhase.NAVIGATING) 280.0 else 220.0) + bottomInsetPaddingPx * 0.25
            )
            .build()

        when {
            isInitialCenter -> {
                map.moveCamera(CameraUpdateFactory.newCameraPosition(camPosition))
            }
            isRecenterOrPhaseChange -> {
                map.animateCamera(CameraUpdateFactory.newCameraPosition(camPosition), 450)
            }
            phase == NavPhase.NAVIGATING -> {
                // Short linear ease smoothly bridges 1 Hz GPS ticks without restarting fly-to animations
                map.easeCamera(CameraUpdateFactory.newCameraPosition(camPosition), 380, false)
            }
            else -> {
                map.easeCamera(CameraUpdateFactory.newCameraPosition(camPosition), 280, false)
            }
        }

        hasDoneInitialCenter = true
        wasCameraFollowing = true
        lastCameraPhase = phase
    }

    AndroidView(
        factory = {
            mapView.apply {
                getMapAsync { map ->
                    map.uiSettings.apply {
                        isCompassEnabled = false
                        isAttributionEnabled = false
                        isLogoEnabled = false
                        isRotateGesturesEnabled = true
                        isTiltGesturesEnabled = true
                    }
                    map.addOnMoveListener(object : MapLibreMap.OnMoveListener {
                        override fun onMoveBegin(detector: org.maplibre.android.gestures.MoveGestureDetector) {
                            onUserPannedMap()
                        }

                        override fun onMove(detector: org.maplibre.android.gestures.MoveGestureDetector) = Unit
                        override fun onMoveEnd(detector: org.maplibre.android.gestures.MoveGestureDetector) = Unit
                    })
                    mapInstance = map
                }
            }
        },
        modifier = modifier
    )
}

private const val SRC_ALT_ROUTES = "razornav_alt_routes_src"
private const val SRC_PRIMARY_ROUTE = "razornav_primary_route_src"
private const val SRC_DESTINATION = "razornav_destination_src"
private const val SRC_VEHICLE_PUCK = "razornav_vehicle_puck_src"

private const val LAYER_ALT_CASING = "razornav_alt_casing"
private const val LAYER_ALT_FILL = "razornav_alt_fill"
private const val LAYER_PRIMARY_CASING = "razornav_primary_casing"
private const val LAYER_PRIMARY_FILL = "razornav_primary_fill"
private const val LAYER_DESTINATION_PIN = "razornav_dest_pin_layer"
private const val LAYER_VEHICLE_PUCK = "razornav_vehicle_puck_layer"

private const val IMG_PUCK_ARROW = "razornav_puck_arrow"
private const val IMG_DEST_PIN = "razornav_dest_pin"

private fun ensureOverlaySourcesAndLayers(style: Style) {
    if (style.getImage(IMG_PUCK_ARROW) == null) {
        style.addImage(IMG_PUCK_ARROW, createVehiclePuckBitmap())
    }
    if (style.getImage(IMG_DEST_PIN) == null) {
        style.addImage(IMG_DEST_PIN, createDestinationPinBitmap())
    }

    if (style.getSource(SRC_ALT_ROUTES) == null) {
        style.addSource(GeoJsonSource(SRC_ALT_ROUTES))
    }
    if (style.getSource(SRC_PRIMARY_ROUTE) == null) {
        style.addSource(GeoJsonSource(SRC_PRIMARY_ROUTE))
    }
    if (style.getSource(SRC_DESTINATION) == null) {
        style.addSource(GeoJsonSource(SRC_DESTINATION))
    }
    if (style.getSource(SRC_VEHICLE_PUCK) == null) {
        style.addSource(GeoJsonSource(SRC_VEHICLE_PUCK))
    }

    if (style.getLayer(LAYER_ALT_CASING) == null) {
        style.addLayer(
            LineLayer(LAYER_ALT_CASING, SRC_ALT_ROUTES).withProperties(
                PropertyFactory.lineColor("#1E293B"),
                PropertyFactory.lineWidth(9.5f),
                PropertyFactory.lineCap(Property.LINE_CAP_ROUND),
                PropertyFactory.lineJoin(Property.LINE_JOIN_ROUND),
                PropertyFactory.lineOpacity(0.75f)
            )
        )
    }
    if (style.getLayer(LAYER_ALT_FILL) == null) {
        style.addLayer(
            LineLayer(LAYER_ALT_FILL, SRC_ALT_ROUTES).withProperties(
                PropertyFactory.lineColor("#64748B"),
                PropertyFactory.lineWidth(6.0f),
                PropertyFactory.lineCap(Property.LINE_CAP_ROUND),
                PropertyFactory.lineJoin(Property.LINE_JOIN_ROUND),
                PropertyFactory.lineOpacity(0.85f)
            )
        )
    }
    if (style.getLayer(LAYER_PRIMARY_CASING) == null) {
        style.addLayer(
            LineLayer(LAYER_PRIMARY_CASING, SRC_PRIMARY_ROUTE).withProperties(
                PropertyFactory.lineColor("#0369A1"),
                PropertyFactory.lineWidth(13.0f),
                PropertyFactory.lineCap(Property.LINE_CAP_ROUND),
                PropertyFactory.lineJoin(Property.LINE_JOIN_ROUND)
            )
        )
    }
    if (style.getLayer(LAYER_PRIMARY_FILL) == null) {
        style.addLayer(
            LineLayer(LAYER_PRIMARY_FILL, SRC_PRIMARY_ROUTE).withProperties(
                PropertyFactory.lineColor("#00D8FF"),
                PropertyFactory.lineWidth(8.0f),
                PropertyFactory.lineCap(Property.LINE_CAP_ROUND),
                PropertyFactory.lineJoin(Property.LINE_JOIN_ROUND)
            )
        )
    }
    if (style.getLayer(LAYER_DESTINATION_PIN) == null) {
        style.addLayer(
            SymbolLayer(LAYER_DESTINATION_PIN, SRC_DESTINATION).withProperties(
                PropertyFactory.iconImage(IMG_DEST_PIN),
                PropertyFactory.iconAnchor(Property.ICON_ANCHOR_BOTTOM),
                PropertyFactory.iconAllowOverlap(true),
                PropertyFactory.iconIgnorePlacement(true),
                PropertyFactory.iconSize(1.0f)
            )
        )
    }
    if (style.getLayer(LAYER_VEHICLE_PUCK) == null) {
        style.addLayer(
            SymbolLayer(LAYER_VEHICLE_PUCK, SRC_VEHICLE_PUCK).withProperties(
                PropertyFactory.iconImage(IMG_PUCK_ARROW),
                PropertyFactory.iconRotate(Expression.get("bearing")),
                PropertyFactory.iconRotationAlignment(Property.ICON_ROTATION_ALIGNMENT_MAP),
                PropertyFactory.iconPitchAlignment(Property.ICON_PITCH_ALIGNMENT_MAP),
                PropertyFactory.iconAllowOverlap(true),
                PropertyFactory.iconIgnorePlacement(true),
                PropertyFactory.iconSize(1.05f)
            )
        )
    }
}

private fun updateOverlayData(
    style: Style,
    phase: NavPhase,
    previewRoutes: List<NavRoute>,
    selectedRouteIndex: Int,
    location: LiveGpsState?,
    snappedLat: Double?,
    snappedLon: Double?,
    snappedBearing: Float?
) {
    val showRoutes = (phase == NavPhase.PREVIEW || phase == NavPhase.NAVIGATING) &&
        previewRoutes.isNotEmpty()

    val altFeatures = if (phase == NavPhase.PREVIEW && previewRoutes.size > 1) {
        previewRoutes.mapIndexedNotNull { idx, route ->
            if (idx == selectedRouteIndex) null else routeToFeature(route.points)
        }
    } else {
        emptyList()
    }
    style.getSourceAs<GeoJsonSource>(SRC_ALT_ROUTES)?.setGeoJson(
        FeatureCollection.fromFeatures(altFeatures)
    )

    val primaryRoute = if (showRoutes) previewRoutes.getOrNull(selectedRouteIndex) else null
    val primaryFeatures = primaryRoute?.let { listOfNotNull(routeToFeature(it.points)) } ?: emptyList()
    style.getSourceAs<GeoJsonSource>(SRC_PRIMARY_ROUTE)?.setGeoJson(
        FeatureCollection.fromFeatures(primaryFeatures)
    )

    val destFeatures = primaryRoute?.destination?.let { dest ->
        listOf(Feature.fromGeometry(Point.fromLngLat(dest.lon, dest.lat)))
    } ?: emptyList()
    style.getSourceAs<GeoJsonSource>(SRC_DESTINATION)?.setGeoJson(
        FeatureCollection.fromFeatures(destFeatures)
    )

    val puckLat = snappedLat ?: location?.lat
    val puckLon = snappedLon ?: location?.lon
    val puckBearing = snappedBearing ?: location?.bearing ?: 0f
    val puckFeatures = if (puckLat != null && puckLon != null) {
        val feature = Feature.fromGeometry(Point.fromLngLat(puckLon, puckLat))
        feature.addNumberProperty("bearing", puckBearing)
        listOf(feature)
    } else {
        emptyList()
    }
    style.getSourceAs<GeoJsonSource>(SRC_VEHICLE_PUCK)?.setGeoJson(
        FeatureCollection.fromFeatures(puckFeatures)
    )
}

private fun routeToFeature(points: List<RoutePoint>): Feature? {
    if (points.size < 2) return null
    val geoPoints = points.map { Point.fromLngLat(it.lon, it.lat) }
    return Feature.fromGeometry(LineString.fromLngLats(geoPoints))
}

private fun createVehiclePuckBitmap(): Bitmap {
    val size = 112
    val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    val cx = size / 2f
    val cy = size / 2f

    // Soft glow ring
    val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(72, 0, 216, 255)
        style = Paint.Style.FILL
    }
    canvas.drawCircle(cx, cy, 48f, glowPaint)

    // Outer white circular puck
    val outerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        style = Paint.Style.FILL
    }
    canvas.drawCircle(cx, cy, 34f, outerPaint)

    // Deep slate ring
    val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#0F172A")
        style = Paint.Style.STROKE
        strokeWidth = 4f
    }
    canvas.drawCircle(cx, cy, 34f, ringPaint)

    // Directional cyan chevron pointing North (0 deg)
    val arrowPath = Path().apply {
        moveTo(cx, cy - 23f)
        lineTo(cx + 18f, cy + 16f)
        lineTo(cx, cy + 7f)
        lineTo(cx - 18f, cy + 16f)
        close()
    }
    val arrowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#00B4D8")
        style = Paint.Style.FILL
    }
    canvas.drawPath(arrowPath, arrowPaint)

    return bitmap
}

private fun createDestinationPinBitmap(): Bitmap {
    val w = 88
    val h = 104
    val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    val cx = w / 2f

    val pinPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#00D8FF")
        style = Paint.Style.FILL
    }
    val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#0F172A")
        style = Paint.Style.STROKE
        strokeWidth = 5f
    }

    canvas.drawCircle(cx, 38f, 28f, pinPaint)
    canvas.drawCircle(cx, 38f, 28f, borderPaint)

    val tipPath = Path().apply {
        moveTo(cx - 16f, 58f)
        lineTo(cx + 16f, 58f)
        lineTo(cx, 96f)
        close()
    }
    canvas.drawPath(tipPath, pinPaint)

    val centerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#0F172A")
        style = Paint.Style.FILL
    }
    canvas.drawCircle(cx, 38f, 11f, centerPaint)

    return bitmap
}

private fun angularDifferenceDegrees(a: Double, b: Double): Double {
    val diff = ((a - b + 540.0) % 360.0) - 180.0
    return kotlin.math.abs(diff)
}


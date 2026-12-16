package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ui.theme.RazorNavTheme
import com.razor.nav2.permissions.NavPermissionManager
import com.razor.nav2.phone.PhoneNavScreen
import com.razor.nav2.sync.PhoneCarSyncController

class MainActivity : ComponentActivity() {

    private lateinit var syncController: PhoneCarSyncController

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        syncController = PhoneCarSyncController.getInstance(applicationContext)

        setContent {
            val state by syncController.state.collectAsStateWithLifecycle()

            val fgPermissionLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.RequestMultiplePermissions()
            ) {
                syncController.refreshPermissionsAndStartLocationIfReady()
            }

            val singlePermissionLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.RequestPermission()
            ) {
                syncController.refreshPermissionsAndStartLocationIfReady()
            }

            LaunchedEffect(Unit) {
                val snapshot = NavPermissionManager.checkPermissions(this@MainActivity)
                if (!snapshot.hasAnyLocation) {
                    val toRequest = buildList {
                        addAll(NavPermissionManager.foregroundLocationPermissions())
                        NavPermissionManager.notificationPermissionOrNull()?.let(::add)
                    }.toTypedArray()
                    fgPermissionLauncher.launch(toRequest)
                }
            }

            RazorNavTheme(mapThemeMode = state.resolvedTheme) {
                PhoneNavScreen(
                    state = state,
                    onOpenSettings = { syncController.openSettings(true) },
                    onCloseSettings = { syncController.openSettings(false) },
                    onOpenSearch = { target -> syncController.openSearch(target) },
                    onCloseSearch = { syncController.closeSearch() },
                    onSearchQueryChange = { q -> syncController.updateSearchQuery(q) },
                    onSearchSubmit = { q -> syncController.submitSearchNow(q) },
                    onSelectPlace = { place -> syncController.selectPlace(place) },
                    onHomeClick = { syncController.onHomeShortcutClicked() },
                    onWorkClick = { syncController.onWorkShortcutClicked() },
                    onSelectPreviewRoute = { idx -> syncController.selectPreviewRoute(idx) },
                    onStartNavigation = { syncController.startNavigation() },
                    onCancelPreview = { syncController.cancelRoutePreview() },
                    onStopNavigation = { syncController.stopNavigation() },
                    onRecenter = { syncController.setCameraFollowing(true) },
                    onUserPannedMap = { syncController.setCameraFollowing(false) },
                    onCycleVoiceMode = { syncController.cycleVoiceGuidanceMode() },
                    onSetThemePreference = { pref -> syncController.setThemePreference(pref) },
                    onSetVoiceMode = { mode -> syncController.setVoiceGuidanceMode(mode) },
                    onSetDistanceUnit = { unit -> syncController.setDistanceUnit(unit) },
                    onClearHome = { syncController.clearHomePlace() },
                    onClearWork = { syncController.clearWorkPlace() },
                    onClearRecents = { syncController.clearRecentPlaces() },
                    onRequestForegroundLocation = {
                        val toRequest = buildList {
                            addAll(NavPermissionManager.foregroundLocationPermissions())
                            NavPermissionManager.notificationPermissionOrNull()?.let(::add)
                        }.toTypedArray()
                        fgPermissionLauncher.launch(toRequest)
                    },
                    onRequestBackgroundLocation = {
                        val bg = NavPermissionManager.backgroundLocationPermissionOrNull()
                        if (bg != null && NavPermissionManager.canRequestBackgroundLocation(this@MainActivity)) {
                            singlePermissionLauncher.launch(bg)
                        } else {
                            NavPermissionManager.openAppSettings(this@MainActivity)
                        }
                    },
                    onRequestNotifications = {
                        val notif = NavPermissionManager.notificationPermissionOrNull()
                        if (notif != null) {
                            singlePermissionLauncher.launch(notif)
                        }
                    },
                    onOpenAppSettings = {
                        NavPermissionManager.openAppSettings(this@MainActivity)
                    }
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        if (this::syncController.isInitialized) {
            syncController.refreshPermissionsAndStartLocationIfReady()
        }
    }
}

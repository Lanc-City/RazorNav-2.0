package com.razor.nav2.car

import android.app.Presentation
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.res.Configuration
import android.graphics.Rect
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.util.Log
import androidx.car.app.AppManager
import androidx.car.app.CarAppService
import androidx.car.app.Screen
import androidx.car.app.Session
import androidx.car.app.SessionInfo
import androidx.car.app.SurfaceCallback
import androidx.car.app.SurfaceContainer
import androidx.car.app.navigation.NavigationManager
import androidx.car.app.navigation.NavigationManagerCallback
import androidx.car.app.validation.HostValidator
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.ComposeView
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.example.ui.theme.RazorNavTheme
import com.razor.nav2.sync.PhoneCarSyncController
import kotlinx.coroutines.flow.MutableStateFlow
import java.util.Locale

class NavCarAppService : CarAppService() {

    /**
     * Debuggable builds allow all hosts (e.g., DHU / local test hosts).
     *
     * Release builds validate connecting car hosts against verified SHA-256 signing certificate
     * digests for Android Auto (`com.google.android.projection.gearhead`) and Android Automotive OS
     * (`com.google.android.apps.automotive.templates.host`). Add any additional OEM head-unit host
     * package/SHA-256 digest pairs to [RELEASE_ALLOWED_HOSTS] so release connections never fail
     * host validation silently.
     */
    override fun createHostValidator(): HostValidator {
        return if ((applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0) {
            HostValidator.ALLOW_ALL_HOSTS_VALIDATOR
        } else {
            val builder = HostValidator.Builder(applicationContext)
            RELEASE_ALLOWED_HOSTS.forEach { (packageName, sha256Digest) ->
                val normalizedPkg = packageName.trim()
                val normalizedDigest = sha256Digest.replace(":", "").trim().lowercase(Locale.US)
                if (normalizedPkg.isNotEmpty() && normalizedDigest.length == 64) {
                    builder.addAllowedHost(normalizedPkg, normalizedDigest)
                } else {
                    Log.w(TAG, "Skipping malformed host allowlist entry for '$packageName'.")
                }
            }
            val validator = builder.build()
            if (validator.allowedHosts.isEmpty()) {
                Log.e(TAG, "Release HostValidator allowlist is empty; car hosts will be rejected.")
            } else {
                Log.i(TAG, "Configured release HostValidator for ${validator.allowedHosts.size} host packages.")
            }
            validator
        }
    }

    override fun onCreateSession(sessionInfo: SessionInfo): Session {
        return NavCarSession()
    }

    companion object {
        private const val TAG = "NavCarAppService"

        // Verified SHA-256 certificate digests (lowercase hex, no colons) for official car hosts.
        // To add an OEM or custom head-unit host, append Pair("<package>", "<sha256_hex>").
        private val RELEASE_ALLOWED_HOSTS: List<Pair<String, String>> = listOf(
            // Android Auto (Google Play / Production)
            "com.google.android.projection.gearhead" to
                "fdb00c43dbde8b51cb312aa81d3b5fa17713adb94b28f598d77f8eb89daceedf",
            // Android Auto (Google Dogfood / Dev)
            "com.google.android.projection.gearhead" to
                "70811a3eacfd2e83e18da9bfede52df16ce91f2e69a44d21f18ab66991130771",
            // Android Auto (Desktop Head Unit / Emulator)
            "com.google.android.projection.gearhead" to
                "1975b2f17177bc89a5dff31f9e64a6cae281a53dc1d1d59b1d147fe1c82afa00",
            // Android Automotive OS Template Host (Production / Emulator variants)
            "com.google.android.apps.automotive.templates.host" to
                "c241ffbc8e287c4e9a4ad19632ba1b1351ad361d5177b7d7b29859bd2b7fc631",
            "com.google.android.apps.automotive.templates.host" to
                "dd66deaf312d8daec7adbe85a218ecc8c64f3b152f9b5998d5b29300c2623f61",
            "com.google.android.apps.automotive.templates.host" to
                "50e603d333c6049a37bd751375d08f3bd0abebd33facd30bd17b64b89658b421"
        )
    }
}

class NavCarSession : Session(), SavedStateRegistryOwner {

    private val savedStateRegistryController = SavedStateRegistryController.create(this)
    override val savedStateRegistry: SavedStateRegistry
        get() = savedStateRegistryController.savedStateRegistry

    private lateinit var syncController: PhoneCarSyncController
    private lateinit var navigationManager: NavigationManager

    private var virtualDisplay: VirtualDisplay? = null
    private var presentation: Presentation? = null
    private val visibleAreaState = MutableStateFlow<Rect?>(null)

    private val surfaceCallback = object : SurfaceCallback {
        override fun onSurfaceAvailable(surfaceContainer: SurfaceContainer) {
            val surface = surfaceContainer.surface ?: return
            if (surfaceContainer.width <= 0 || surfaceContainer.height <= 0 || surfaceContainer.dpi <= 0) {
                return
            }

            val existingVd = virtualDisplay
            val existingPres = presentation
            if (existingVd != null && existingPres != null) {
                existingVd.resize(
                    surfaceContainer.width,
                    surfaceContainer.height,
                    surfaceContainer.dpi
                )
                existingVd.surface = surface
                if (!existingPres.isShowing) {
                    existingPres.show()
                }
                return
            }

            destroyPresentation()

            val displayManager = carContext.getSystemService(DisplayManager::class.java) ?: return

            val vd = displayManager.createVirtualDisplay(
                VIRTUAL_DISPLAY_NAME,
                surfaceContainer.width,
                surfaceContainer.height,
                surfaceContainer.dpi,
                surface,
                DisplayManager.VIRTUAL_DISPLAY_FLAG_OWN_CONTENT_ONLY
            )
            virtualDisplay = vd

            val pres = Presentation(carContext, vd.display)
            val composeView = ComposeView(carContext).apply {
                setViewTreeLifecycleOwner(this@NavCarSession)
                setViewTreeSavedStateRegistryOwner(this@NavCarSession)
                setContent {
                    val state by syncController.state.collectAsStateWithLifecycle()
                    val visibleArea by visibleAreaState.collectAsStateWithLifecycle()
                    RazorNavTheme(mapThemeMode = state.resolvedTheme) {
                        CarMapPresentationContent(
                            state = state,
                            visibleArea = visibleArea,
                            onUserPannedMap = { syncController.setCameraFollowing(false) }
                        )
                    }
                }
            }
            pres.setContentView(composeView)
            pres.show()
            presentation = pres
        }

        override fun onVisibleAreaChanged(visibleArea: Rect) {
            visibleAreaState.value = visibleArea
        }

        override fun onStableAreaChanged(stableArea: Rect) {
            visibleAreaState.value = stableArea
        }

        override fun onScroll(distanceX: Float, distanceY: Float) {
            syncController.setCameraFollowing(false)
        }

        override fun onFling(velocityX: Float, velocityY: Float) {
            syncController.setCameraFollowing(false)
        }

        override fun onScale(focusX: Float, focusY: Float, scaleFactor: Float) {
            syncController.setCameraFollowing(false)
        }

        override fun onSurfaceDestroyed(surfaceContainer: SurfaceContainer) {
            destroyPresentation()
        }
    }

    init {
        savedStateRegistryController.performAttach()
        savedStateRegistryController.performRestore(null)

        lifecycle.addObserver(object : DefaultLifecycleObserver {
            override fun onCreate(owner: LifecycleOwner) {
                syncController = PhoneCarSyncController.getInstance(carContext.applicationContext)
                syncController.updateCarConnection(
                    connected = true,
                    isCarDarkMode = carContext.isDarkMode
                )

                navigationManager = carContext.getCarService(NavigationManager::class.java)
                navigationManager.setNavigationManagerCallback(object : NavigationManagerCallback {
                    override fun onStopNavigation() {
                        syncController.stopNavigation()
                    }

                    override fun onAutoDriveEnabled() {
                        // Intentionally keep real FusedLocationProviderClient GPS telemetry (zero fake GPS)
                    }
                })

                carContext.getCarService(AppManager::class.java)
                    .setSurfaceCallback(surfaceCallback)
            }

            override fun onDestroy(owner: LifecycleOwner) {
                destroyPresentation()
                if (this@NavCarSession::syncController.isInitialized) {
                    syncController.updateCarConnection(connected = false, isCarDarkMode = null)
                }
            }
        })
    }

    override fun onCreateScreen(intent: Intent): Screen {
        if (!this::syncController.isInitialized) {
            syncController = PhoneCarSyncController.getInstance(carContext.applicationContext)
        }
        if (!this::navigationManager.isInitialized) {
            navigationManager = carContext.getCarService(NavigationManager::class.java)
        }
        return CarNavScreen(carContext, syncController, navigationManager)
    }

    override fun onCarConfigurationChanged(newConfiguration: Configuration) {
        super.onCarConfigurationChanged(newConfiguration)
        if (this::syncController.isInitialized) {
            syncController.updateCarConnection(
                connected = true,
                isCarDarkMode = carContext.isDarkMode
            )
        }
    }

    private fun destroyPresentation() {
        presentation?.dismiss()
        presentation = null
        virtualDisplay?.release()
        virtualDisplay = null
    }

    companion object {
        private const val VIRTUAL_DISPLAY_NAME = "RazorNavCarVirtualDisplay"
    }
}

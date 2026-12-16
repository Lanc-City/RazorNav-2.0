package com.razor.nav2.car

import android.app.Presentation
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.res.Configuration
import android.graphics.Rect
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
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

class NavCarAppService : CarAppService() {

    override fun createHostValidator(): HostValidator {
        return if ((applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0) {
            HostValidator.ALLOW_ALL_HOSTS_VALIDATOR
        } else {
            HostValidator.Builder(applicationContext)
                .addAllowedHosts(androidx.car.app.R.array.hosts_allowlist_sample)
                .build()
        }
    }

    override fun onCreateSession(sessionInfo: SessionInfo): Session {
        return NavCarSession()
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
            destroyPresentation()

            val surface = surfaceContainer.surface ?: return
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

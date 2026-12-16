package com.razor.nav2.sync

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.car.app.notification.CarAppExtender
import androidx.car.app.notification.CarPendingIntent
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.razor.nav2.car.NavCarAppService
import com.razor.nav2.ui.NavFormatting
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import java.text.DateFormat
import java.util.Date

class NavigationForegroundService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var stateObserverJob: Job? = null
    private var startupTimeoutJob: Job? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        ensureChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stateObserverJob?.cancel()
            startupTimeoutJob?.cancel()
            PhoneCarSyncController.getInstance(this).stopNavigation()
            stopSelf()
            return START_NOT_STICKY
        }

        val controller = PhoneCarSyncController.getInstance(this)
        val initialState = controller.state.value
        val initialActive = initialState.activeNavigation
        val initialNotification = if (initialState.phase == NavPhase.NAVIGATING && initialActive != null) {
            val title = initialActive.nextManeuver?.instruction ?: initialActive.route.destination.name
            val etaStr = DateFormat.getTimeInstance(DateFormat.SHORT)
                .format(Date(initialActive.etaEpochMillis))
            val distStr = NavFormatting.formatSummaryDistance(
                initialActive.remainingDistanceMiles,
                initialState.settings.distanceUnit
            )
            buildNotification(title = title, content = "ETA $etaStr • $distStr")
        } else {
            buildNotification(
                title = getString(R.string.app_name),
                content = getString(R.string.calculating_route)
            )
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                NOTIFICATION_ID,
                initialNotification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION
            )
        } else {
            startForeground(NOTIFICATION_ID, initialNotification)
        }

        stateObserverJob?.cancel()
        startupTimeoutJob?.cancel()

        var hasEnteredNavigating = initialState.phase == NavPhase.NAVIGATING && initialActive != null
        if (!hasEnteredNavigating) {
            startupTimeoutJob = serviceScope.launch {
                delay(STARTUP_GRACE_MS)
                val current = controller.state.value
                if (!hasEnteredNavigating &&
                    (current.phase != NavPhase.NAVIGATING || current.activeNavigation == null)
                ) {
                    stopSelf()
                }
            }
        }

        stateObserverJob = serviceScope.launch {
            controller.state.collectLatest { state ->
                val active = state.activeNavigation
                if (state.phase == NavPhase.NAVIGATING && active != null) {
                    hasEnteredNavigating = true
                    startupTimeoutJob?.cancel()
                    val title = active.nextManeuver?.instruction ?: active.route.destination.name
                    val etaStr = DateFormat.getTimeInstance(DateFormat.SHORT)
                        .format(Date(active.etaEpochMillis))
                    val distStr = NavFormatting.formatSummaryDistance(
                        active.remainingDistanceMiles,
                        state.settings.distanceUnit
                    )
                    val updated = buildNotification(
                        title = title,
                        content = "ETA $etaStr • $distStr"
                    )
                    val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                    manager.notify(NOTIFICATION_ID, updated)
                } else if (hasEnteredNavigating) {
                    stopSelf()
                }
            }
        }
        return START_STICKY
    }

    override fun onDestroy() {
        stateObserverJob?.cancel()
        startupTimeoutJob?.cancel()
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun ensureChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.nav_service_channel_name),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = getString(R.string.nav_service_channel_desc)
                setShowBadge(false)
            }
            manager.createNotificationChannel(channel)
        }
    }

    private fun buildNotification(title: String, content: String): Notification {
        val openIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val stopIntent = PendingIntent.getService(
            this,
            1,
            Intent(this, NavigationForegroundService::class.java).apply {
                action = ACTION_STOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val carAppIntent = CarPendingIntent.getCarApp(
            this,
            2,
            Intent(this, NavCarAppService::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT
        )

        val carExtender = CarAppExtender.Builder()
            .setContentTitle(title)
            .setContentText(content)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentIntent(carAppIntent)
            .setImportance(NotificationManager.IMPORTANCE_LOW)
            .build()

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(content)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setCategory(NotificationCompat.CATEGORY_NAVIGATION)
            .setContentIntent(openIntent)
            .addAction(0, getString(R.string.end_route), stopIntent)
            .extend(carExtender)
            .build()
    }

    companion object {
        private const val CHANNEL_ID = "razornav_active_navigation"
        private const val NOTIFICATION_ID = 2042
        private const val STARTUP_GRACE_MS = 5_000L
        private const val ACTION_STOP = "com.razor.nav2.ACTION_STOP_NAV"

        fun start(context: Context) {
            val intent = Intent(context, NavigationForegroundService::class.java)
            ContextCompat.startForegroundService(context, intent)
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, NavigationForegroundService::class.java))
        }
    }
}

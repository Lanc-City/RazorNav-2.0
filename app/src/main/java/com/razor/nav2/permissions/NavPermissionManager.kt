package com.razor.nav2.permissions

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.ContextCompat

data class PermissionSnapshot(
    val hasFineLocation: Boolean = false,
    val hasCoarseLocation: Boolean = false,
    val hasBackgroundLocation: Boolean = false,
    val hasForegroundServiceLocation: Boolean = false,
    val hasInternet: Boolean = false,
    val hasPostNotifications: Boolean = false
) {
    val hasAnyLocation: Boolean
        get() = hasFineLocation || hasCoarseLocation

    val allCoreNavPermissionsGranted: Boolean
        get() = hasFineLocation && hasCoarseLocation && hasInternet && hasForegroundServiceLocation
}

object NavPermissionManager {

    fun checkPermissions(context: Context): PermissionSnapshot {
        val fine = isGranted(context, Manifest.permission.ACCESS_FINE_LOCATION)
        val coarse = isGranted(context, Manifest.permission.ACCESS_COARSE_LOCATION)
        val background = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            isGranted(context, Manifest.permission.ACCESS_BACKGROUND_LOCATION)
        } else {
            fine || coarse
        }
        val fgServiceLocation = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            isGranted(context, Manifest.permission.FOREGROUND_SERVICE_LOCATION)
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            isGranted(context, Manifest.permission.FOREGROUND_SERVICE)
        } else {
            true
        }
        val internet = isGranted(context, Manifest.permission.INTERNET)
        val notifications = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            isGranted(context, Manifest.permission.POST_NOTIFICATIONS)
        } else {
            true
        }
        return PermissionSnapshot(
            hasFineLocation = fine,
            hasCoarseLocation = coarse,
            hasBackgroundLocation = background,
            hasForegroundServiceLocation = fgServiceLocation,
            hasInternet = internet,
            hasPostNotifications = notifications
        )
    }

    fun foregroundLocationPermissions(): Array<String> = arrayOf(
        Manifest.permission.ACCESS_FINE_LOCATION,
        Manifest.permission.ACCESS_COARSE_LOCATION
    )

    fun notificationPermissionOrNull(): String? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            Manifest.permission.POST_NOTIFICATIONS
        } else {
            null
        }

    fun backgroundLocationPermissionOrNull(): String? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            Manifest.permission.ACCESS_BACKGROUND_LOCATION
        } else {
            null
        }

    fun canRequestBackgroundLocation(context: Context): Boolean {
        val snapshot = checkPermissions(context)
        return snapshot.hasFineLocation && !snapshot.hasBackgroundLocation &&
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q
    }

    fun openAppSettings(context: Context) {
        val intent = Intent(
            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            Uri.fromParts("package", context.packageName, null)
        ).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }

    private fun isGranted(context: Context, permission: String): Boolean =
        ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED
}

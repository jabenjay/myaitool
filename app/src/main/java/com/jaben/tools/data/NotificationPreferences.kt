package com.jaben.tools.data

import android.app.NotificationManager
import android.content.Context
import android.os.Build
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class NotificationSettingsState(
    val fluidCloudEnabled: Boolean = true,
    val buildMonitorServiceEnabled: Boolean = true,
    val buildStatusAlertsEnabled: Boolean = true
)

object NotificationPreferences {
    private const val PREFS_NAME = "jools_notification_prefs"
    private const val KEY_FLUID_CLOUD = "fluid_cloud_enabled"
    private const val KEY_BUILD_MONITOR_SERVICE = "build_monitor_service_enabled"
    private const val KEY_BUILD_STATUS_ALERTS = "build_status_alerts_enabled"

    private val _state = MutableStateFlow(NotificationSettingsState())
    val state: StateFlow<NotificationSettingsState> = _state.asStateFlow()

    @Volatile
    private var loaded = false

    fun ensureLoaded(context: Context) {
        if (loaded) return
        synchronized(this) {
            if (loaded) return
            val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            _state.value = NotificationSettingsState(
                fluidCloudEnabled = prefs.getBoolean(KEY_FLUID_CLOUD, true),
                buildMonitorServiceEnabled = prefs.getBoolean(KEY_BUILD_MONITOR_SERVICE, true),
                buildStatusAlertsEnabled = prefs.getBoolean(KEY_BUILD_STATUS_ALERTS, true)
            )
            loaded = true
        }
    }

    fun isFluidCloudEnabled(context: Context): Boolean {
        ensureLoaded(context)
        return _state.value.fluidCloudEnabled
    }

    fun isBuildMonitorServiceEnabled(context: Context): Boolean {
        ensureLoaded(context)
        return _state.value.buildMonitorServiceEnabled
    }

    fun isBuildStatusAlertsEnabled(context: Context): Boolean {
        ensureLoaded(context)
        return _state.value.buildStatusAlertsEnabled
    }

    fun setFluidCloudEnabled(context: Context, enabled: Boolean) {
        ensureLoaded(context)
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putBoolean(KEY_FLUID_CLOUD, enabled).apply()
        _state.value = _state.value.copy(fluidCloudEnabled = enabled)
    }

    fun setBuildMonitorServiceEnabled(context: Context, enabled: Boolean) {
        ensureLoaded(context)
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putBoolean(KEY_BUILD_MONITOR_SERVICE, enabled).apply()
        _state.value = _state.value.copy(buildMonitorServiceEnabled = enabled)
    }

    fun setBuildStatusAlertsEnabled(context: Context, enabled: Boolean) {
        ensureLoaded(context)
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putBoolean(KEY_BUILD_STATUS_ALERTS, enabled).apply()
        _state.value = _state.value.copy(buildStatusAlertsEnabled = enabled)
    }

    fun canPostPromotedNotifications(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < 36) return false
        return runCatching {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val method = NotificationManager::class.java.getMethod("canPostPromotedNotifications")
            (method.invoke(nm) as? Boolean) ?: false
        }.getOrDefault(false)
    }
}

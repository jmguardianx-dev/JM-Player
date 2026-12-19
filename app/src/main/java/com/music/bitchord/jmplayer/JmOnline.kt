package com.music.bitchord.jmplayer

import android.content.Context
import com.music.bitchord.data.settings.AppSettings
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Whether JM Player may use the internet for its two online extras, lyrics
 * and artwork (SCOPE: off until switched on, optionally Wi-Fi only). What
 * they fetched before keeps working whatever this says.
 */
object JmOnline {
    private const val PREFS = "jm_online"
    private const val KEY_ON = "enabled"
    private const val KEY_WIFI = "wifi_only"

    private val _enabled = MutableStateFlow(false)
    val enabled: StateFlow<Boolean> = _enabled.asStateFlow()
    private val _wifiOnly = MutableStateFlow(true)
    val wifiOnly: StateFlow<Boolean> = _wifiOnly.asStateFlow()

    fun init(context: Context) {
        read(context)
        JmTidalApi.init(context)
        // A clip that is already on the phone costs nothing to play on mobile data;
        // fetching is what Wi-Fi only governs (see allowed()).
        if (JmOffline.ENABLED) AppSettings.setCanvasOverCellular(true)
    }

    /** Reads the switches only (safe before settings are loaded: JmNet's gate needs them at start). */
    fun read(context: Context) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (!prefs.contains(KEY_ON)) {
            // A phone that already ran JM Player was fetching lyrics online before
            // this switch existed, so it starts on there; a new install starts off.
            val info = runCatching { context.packageManager.getPackageInfo(context.packageName, 0) }.getOrNull()
            val upgraded = info != null && info.firstInstallTime != info.lastUpdateTime
            prefs.edit().putBoolean(KEY_ON, upgraded).apply()
        }
        _enabled.value = prefs.getBoolean(KEY_ON, false)
        _wifiOnly.value = prefs.getBoolean(KEY_WIFI, true)
    }

    fun setEnabled(context: Context, on: Boolean) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(KEY_ON, on).apply()
        _enabled.value = on
        if (on) JmMotionArt.scheduleBackground(context)
    }

    fun setWifiOnly(context: Context, on: Boolean) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(KEY_WIFI, on).apply()
        _wifiOnly.value = on
    }

    /** On Wi-Fi or another unmetered network right now. */
    fun onWifi(): Boolean = AppSettings.meteredConnection.value == false

    /** Whether a fetch may go out now: switched on, connected, and on Wi-Fi when that is asked for. */
    fun allowed(): Boolean {
        val metered = AppSettings.meteredConnection.value ?: return false
        return _enabled.value && (!_wifiOnly.value || !metered)
    }

    /** For hooks in BitChord files: true when JM Player must not go online now. */
    fun blocked(): Boolean = JmOffline.ENABLED && !allowed()
}

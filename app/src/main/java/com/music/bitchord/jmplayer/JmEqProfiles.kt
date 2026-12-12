package com.music.bitchord.jmplayer

import android.content.Context
import android.content.SharedPreferences
import com.music.bitchord.data.settings.AppSettings
import com.music.bitchord.data.settings.EqualizerMode
import com.music.bitchord.playback.AudioOutputStatus
import com.music.bitchord.playback.AudioRouting
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/**
 * EQ per output device (SCOPE.md, Audio quality): the phone speaker, each
 * pair of wired or Bluetooth headphones, the car and each USB DAC keep their
 * own equaliser, and it switches when the output changes.
 *
 * BitChord's equaliser settings stay the live ones: this saves them under the
 * current output whenever they change, and loads the saved set into them when
 * the output changes. A device seen for the first time starts with the
 * equaliser off. Nothing in the audio path changes.
 */
@OptIn(FlowPreview::class)
object JmEqProfiles {
    private const val PREFS = "jm_eq_profiles"

    /** The output whose equaliser is live, as a readable label for Settings. */
    private val _currentLabel = MutableStateFlow<String?>(null)
    val currentLabel: StateFlow<String?> = _currentLabel.asStateFlow()

    @Volatile private var currentKey: String? = null
    private var started = false

    data class Profile(
        val enabled: Boolean,
        val mode: EqualizerMode,
        val toneX: Int,
        val toneY: Int,
        val focused: Boolean,
        val balance: Float,
        val bands: List<Float>,
    ) {
        fun encode(): String = listOf(
            enabled, mode.name, toneX, toneY, focused, balance, bands.joinToString(","),
        ).joinToString("|")

        companion object {
            fun decode(raw: String): Profile? = runCatching {
                val p = raw.split('|')
                Profile(
                    enabled = p[0].toBooleanStrict(),
                    mode = EqualizerMode.valueOf(p[1]),
                    toneX = p[2].toInt(),
                    toneY = p[3].toInt(),
                    focused = p[4].toBooleanStrict(),
                    balance = p[5].toFloat(),
                    bands = p[6].split(',').filter { it.isNotBlank() }.map { it.toFloat() },
                )
            }.getOrNull()
        }
    }

    /** The profile key for an output: one per kind of route, and per named device where it has a name. */
    internal fun keyFor(kind: AudioRouting.Kind, deviceName: String): String = when (kind) {
        AudioRouting.Kind.PHONE -> "PHONE"
        else -> "${kind.name}:${deviceName.trim().ifBlank { "default" }}"
    }

    fun start(context: Context) {
        if (started) return
        started = true
        val prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

        // The output: settled for a moment, so a route renegotiating does not flap the EQ.
        scope.launch {
            AudioOutputStatus.current
                .map { it.routeKind to it.deviceName }
                .distinctUntilChanged()
                .debounce(OUTPUT_SETTLE_MS)
                .collect { (kind, name) -> onOutput(prefs, keyFor(kind, name), labelFor(kind, name)) }
        }
        // Every EQ edit is saved under the output it was made on.
        scope.launch {
            combine<Any, Profile>(
                AppSettings.equalizerEnabled,
                AppSettings.equalizerMode,
                AppSettings.equalizerToneX,
                AppSettings.equalizerToneY,
                AppSettings.equalizerFocused,
                AppSettings.equalizerBalance,
                AppSettings.equalizerBands,
            ) { liveProfile() }
                .distinctUntilChanged()
                .collect { profile -> currentKey?.let { prefs.edit().putString(it, profile.encode()).apply() } }
        }
    }

    private fun onOutput(prefs: SharedPreferences, key: String, label: String) {
        if (key == currentKey) return
        val previous = currentKey
        currentKey = key
        _currentLabel.value = label
        val saved = prefs.getString(key, null)?.let(Profile::decode)
        when {
            saved != null -> apply(saved)
            // The first output this install sees keeps the EQ it already had.
            previous == null -> prefs.edit().putString(key, liveProfile().encode()).apply()
            // A new device starts flat: its own EQ, not the last device's.
            else -> AppSettings.setEqualizerEnabled(false)
        }
    }

    private fun liveProfile() = Profile(
        enabled = AppSettings.equalizerEnabled.value,
        mode = AppSettings.equalizerMode.value,
        toneX = AppSettings.equalizerToneX.value,
        toneY = AppSettings.equalizerToneY.value,
        focused = AppSettings.equalizerFocused.value,
        balance = AppSettings.equalizerBalance.value,
        bands = AppSettings.equalizerBands.value,
    )

    private fun apply(profile: Profile) {
        AppSettings.setEqualizerMode(profile.mode)
        AppSettings.setEqualizerTone(profile.toneX, profile.toneY)
        AppSettings.setEqualizerFocused(profile.focused)
        AppSettings.setEqualizerBalance(profile.balance)
        if (profile.bands.isNotEmpty()) AppSettings.setEqualizerBands(profile.bands)
        AppSettings.setEqualizerEnabled(profile.enabled)
    }

    private fun labelFor(kind: AudioRouting.Kind, name: String): String = when (kind) {
        AudioRouting.Kind.PHONE -> "Phone speaker"
        else -> name.ifBlank { kind.name.lowercase().replaceFirstChar { it.uppercase() } }
    }

    private const val OUTPUT_SETTLE_MS = 750L
}

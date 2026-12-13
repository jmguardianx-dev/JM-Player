package com.music.bitchord.jmplayer

import android.content.Context
import android.content.Intent
import android.provider.Settings
import android.widget.Toast
import com.music.bitchord.R
import com.music.bitchord.playback.AudioOutputStatus
import com.music.bitchord.playback.AudioRouting
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import java.util.Locale

/**
 * Feeds the output picker's Bluetooth codec line ([JmBtCodec]) from BitChord's
 * Bluetooth tracker, which reads the codec Android reports (SBC, AAC, aptX,
 * aptX HD, LDAC, LC3, Opus) with its sample rate, bit depth and LDAC mode.
 *
 * Android announces the codec when the headphones connect or the codec
 * changes. On Android 13 and later that announcement is the only way an app
 * can learn it, so headphones connected before the app started may read
 * "codec not shared yet" until they reconnect. Switching the codec is kept for
 * system apps; the line opens Developer options, where the phone's own
 * Bluetooth audio codec setting is.
 */
object JmBtCodecWatch {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    fun start(context: Context) {
        val app = context.applicationContext
        JmBtCodec.openCodecSettings = { openDeveloperOptions(app) }
        scope.launch {
            AudioOutputStatus.current
                .map { caption(app, it) }
                .distinctUntilChanged()
                .collect { JmBtCodec.caption.value = it }
        }
    }

    private fun caption(context: Context, s: AudioOutputStatus.Snapshot): String? {
        if (s.routeKind != AudioRouting.Kind.BLUETOOTH) return null
        if (s.bluetoothProfile == "LE Audio") return context.getString(R.string.jm_bt_codec_le_audio)
        val t = s.bluetoothTelemetry?.takeIf { it.isConnected && it.hasNamedCodec }
            ?: return context.getString(R.string.jm_bt_codec_unknown)
        return describe(t.codecName, t.sampleRateHz, t.bitDepth, t.mode)
    }

    internal fun describe(codec: String, sampleRateHz: Int?, bitDepth: Int?, mode: String?): String =
        listOfNotNull(
            codec,
            sampleRateHz?.let { khz(it) },
            bitDepth?.let { "$it-bit" },
            mode?.takeIf { it.isNotBlank() },
        ).joinToString(" · ")

    private fun khz(hz: Int): String {
        val k = hz / 1000.0
        return if (k % 1.0 == 0.0) "${k.toInt()} kHz" else String.format(Locale.ROOT, "%.1f kHz", k)
    }

    private fun openDeveloperOptions(context: Context) {
        val on = runCatching {
            Settings.Global.getInt(context.contentResolver, Settings.Global.DEVELOPMENT_SETTINGS_ENABLED, 0) == 1
        }.getOrDefault(false)
        if (!on) {
            Toast.makeText(context, R.string.jm_bt_codec_dev_off, Toast.LENGTH_LONG).show()
            return
        }
        runCatching {
            context.startActivity(Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            Toast.makeText(context, R.string.jm_bt_codec_dev_hint, Toast.LENGTH_LONG).show()
        }
    }
}

package com.music.bitchord.jmplayer

import com.music.bitchord.ui.screens.SettingsCategory

/** Settings pages that only configure removed online features. */
object JmOfflineSettings {
    val hiddenCategories: Set<SettingsCategory> =
        if (JmOffline.ENABLED) {
            setOf(
                SettingsCategory.DOWNLOADS, // YouTube downloads
                SettingsCategory.CONTENT_PREFERENCES, // YouTube feed and video options
                SettingsCategory.ONLINE, // its cards are on the Library page (owner's request)
            )
        } else {
            emptySet()
        }
}

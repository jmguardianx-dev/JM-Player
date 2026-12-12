package com.music.bitchord.playback

import androidx.media3.datasource.DataSource

/**
 * JM: SMB shares are deleted with the smbj library. BitChord's player routes
 * `smb://` reads through [RoutingFactory]; in JM Player it routes everything
 * to the normal chain. Kept as JM Player's version by the upstream sync
 * (jm-sync-keep-ours.txt).
 */
object SmbDataSource {
    class RoutingFactory(private val downstream: DataSource.Factory) : DataSource.Factory {
        override fun createDataSource(): DataSource = downstream.createDataSource()
    }
}

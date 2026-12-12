package com.music.bitchord.data.smb

import com.music.bitchord.data.model.Song

/**
 * JM: SMB shares are deleted with the smbj library. This stub keeps BitChord's
 * calls compiling: no share is ever configured, listed or reachable. Kept as
 * JM Player's version by the upstream sync (jm-sync-keep-ours.txt).
 */
object SmbRepository {
    fun isConfigured(): Boolean = false

    suspend fun getSongs(): List<Song> = emptyList()

    @Suppress("UNUSED_PARAMETER")
    suspend fun testConnection(
        host: String,
        share: String,
        basePath: String,
        username: String,
        password: String,
    ): Result<Unit> = Result.failure(UnsupportedOperationException("SMB is not part of JM Player"))
}

package com.music.bitchord.jmplayer

import android.content.Context
import com.music.bitchord.data.AppleCatalogue
import com.music.bitchord.data.LocalGroups
import com.music.bitchord.data.YtMusicRepository
import com.music.bitchord.data.model.BrowseType
import com.music.bitchord.data.model.DetailPage
import com.music.bitchord.data.model.SearchFilter
import com.music.bitchord.data.model.SearchResult
import com.music.bitchord.data.model.Song
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File

/**
 * An artist's About text, YouTube subscribers and monthly audience (2.0), off
 * their YouTube Music page. Fetched only by Download for offline (never in the
 * background), kept in `files/jm_artist_info.json`, and shown on the
 * Library's artist pages from there, offline.
 */
object JmArtistInfo {
    @Serializable
    data class Info(
        val about: String? = null,
        val subscribers: String? = null,
        val monthly: String? = null,
        val checked: Long = 0L,
    )

    /** Asked again after a week, so the counts stay roughly current. */
    private const val REFRESH_MS = 7L * 24 * 60 * 60 * 1000
    private val json = Json { ignoreUnknownKeys = true }
    private var file: File? = null
    @Volatile private var kept: Map<String, Info> = emptyMap()

    private fun key(name: String) = AppleCatalogue.matchKey(name)

    @Synchronized
    fun init(context: Context) {
        if (file != null) return
        val f = File(context.applicationContext.filesDir, "jm_artist_info.json").also { file = it }
        kept = runCatching { json.decodeFromString<Map<String, Info>>(f.readText()) }.getOrDefault(emptyMap())
    }

    fun of(name: String): Info? = kept[key(name)]

    /** The artists of [songs] (joint credits split) that have nothing saved or a week-old count. */
    fun due(songs: List<Song>, now: Long = System.currentTimeMillis()): List<String> =
        JmArtistSplit.groups(songs.filter { it.artist.isNotBlank() && !JmLibraryScan.unknown(it.artist) })
            .map { it.first }
            .filter { name -> kept[key(name)]?.let { now - it.checked > REFRESH_MS } ?: true }

    /** Looks [name] up on YouTube Music (an artist of exactly that name) and saves what its page says. */
    suspend fun fetch(name: String): Boolean {
        if (!JmOnline.allowed()) return false
        val browseId = runCatching {
            YtMusicRepository.search(name, SearchFilter.ARTISTS).getOrNull().orEmpty()
                .filterIsInstance<SearchResult.Browse>()
                .map { it.item }
                .firstOrNull { it.type == BrowseType.ARTIST && key(it.title) == key(name) }
                ?.browseId
        }.getOrNull()
        val page = browseId?.let { id -> runCatching { YtMusicRepository.artistPage(id).getOrNull() }.getOrNull() }
        val info = Info(
            about = page?.description?.trim()?.takeIf { it.isNotEmpty() },
            subscribers = page?.subscriberCountText,
            monthly = page?.monthlyListenerCount,
            checked = System.currentTimeMillis(),
        )
        put(name, info)
        return page != null
    }

    @Synchronized
    private fun put(name: String, info: Info) {
        kept = kept + (key(name) to info)
        val f = file ?: return
        runCatching {
            val tmp = File(f.parentFile, f.name + ".tmp")
            tmp.writeText(json.encodeToString(kept))
            tmp.renameTo(f)
        }
    }

    /** A Library artist page with what was saved for that artist. */
    fun decorate(page: DetailPage): DetailPage {
        if (!LocalGroups.isArtist(page.browseId)) return page
        val info = of(page.title) ?: return page
        return page.copy(description = info.about, subscriberCountText = info.subscribers, monthlyListenerCount = info.monthly)
    }
}

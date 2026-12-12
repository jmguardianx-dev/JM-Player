package com.music.bitchord.jmplayer

/**
 * JM Player's home: the Music tab is BitChord's Local Music page, opened on
 * launch and kept underneath everything pushed over it on that tab.
 */
object JmHome {
    /** The Local Music page's browse id. */
    const val ROOT_ID = "local:all"

    /** True when the Music tab is showing its root page and nothing over it. */
    fun isRoot(onHomeTab: Boolean, routesOpen: Boolean, detailIds: List<String>): Boolean =
        onHomeTab && !routesOpen && detailIds.size == 1 && detailIds[0] == ROOT_ID
}

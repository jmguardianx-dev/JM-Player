package com.music.bitchord.jmplayer

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.music.bitchord.R
import com.music.bitchord.ui.SearchSource
import com.music.bitchord.ui.screens.SegmentedControl

/**
 * Search page switch: Library (first, and where search always opens) and YouTube.
 * BitChord's own switcher put YouTube first and had an Addons source; addons are off here.
 */
internal object JmSearchSource {
    private val order = listOf(SearchSource.LIBRARY, SearchSource.YOUTUBE)

    fun switcher(source: SearchSource, onChange: (SearchSource) -> Unit): @Composable () -> Unit = {
        SegmentedControl(
            options = listOf(stringResource(R.string.library), stringResource(R.string.search_source_youtube)),
            selectedIndex = order.indexOf(source).coerceAtLeast(0),
            onSelect = { onChange(order[it]) },
        )
    }
}

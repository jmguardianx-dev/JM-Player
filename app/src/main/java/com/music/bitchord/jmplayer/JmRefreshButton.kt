package com.music.bitchord.jmplayer

import android.widget.Toast
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.music.bitchord.R
import com.music.bitchord.ui.MainViewModel
import kotlinx.coroutines.launch

/**
 * The refresh button on the Library and folder pages' top bar: re-reads the
 * files whose tags changed (see [JmRescan]), then lists the page afresh. A
 * spinner shows while it runs.
 */
@Composable
internal fun JmRefreshButton(viewModel: MainViewModel, pageId: String?) {
    val running by JmRescan.running.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    IconButton(
        enabled = !running,
        onClick = {
            scope.launch {
                val count = JmRescan.run(context)
                viewModel.reloadLocalDetail(JmHome.ROOT_ID)
                if (pageId != null && pageId != JmHome.ROOT_ID) viewModel.reloadLocalDetail(pageId)
                val text = if (count == 0) {
                    context.getString(R.string.jm_refresh_none)
                } else {
                    context.resources.getQuantityString(R.plurals.jm_refresh_done, count, count)
                }
                Toast.makeText(context, text, Toast.LENGTH_SHORT).show()
            }
        },
    ) {
        if (running) {
            CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onSurface)
        } else {
            Icon(Icons.Rounded.Refresh, contentDescription = stringResource(R.string.jm_refresh), tint = MaterialTheme.colorScheme.onSurface)
        }
    }
}

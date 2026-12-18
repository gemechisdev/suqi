package et.suqi.app.ui.components

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState

/** Calls [onLoadMore] whenever the user scrolls within [buffer] rows of the end and [enabled] is true. */
@Composable
fun LazyListState.OnEndReached(enabled: Boolean, buffer: Int = 5, onLoadMore: () -> Unit) {
    val latest by rememberUpdatedState(onLoadMore)
    val nearEnd by remember(this) {
        derivedStateOf {
            val total = layoutInfo.totalItemsCount
            val last = layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: -1
            total > 0 && last >= total - 1 - buffer
        }
    }
    LaunchedEffect(nearEnd, enabled) {
        if (nearEnd && enabled) latest()
    }
}

package com.lambrk.android.ui.components

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow

/** Calls [onLoadMore] when the user scrolls within [threshold] items of the end. */
@Composable
fun LazyListState.OnNearEnd(threshold: Int = 4, onLoadMore: () -> Unit) {
    val shouldLoad by remember {
        derivedStateOf {
            val last = layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: return@derivedStateOf false
            layoutInfo.totalItemsCount > 0 && last >= layoutInfo.totalItemsCount - threshold
        }
    }
    LaunchedEffect(this) {
        snapshotFlow { shouldLoad }.collect { if (it) onLoadMore() }
    }
}

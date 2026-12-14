package com.lambrk.android.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.IntOffset
import com.lambrk.android.ui.navigation.LambrkMotion

/**
 * Tab content that slides horizontally toward the selected tab (no fade),
 * matching how the screens and the Home feed pager move.
 */
@Composable
fun SlidingTabContent(
    selectedIndex: Int,
    modifier: Modifier = Modifier,
    content: @Composable (index: Int) -> Unit,
) {
    AnimatedContent(
        targetState = selectedIndex,
        transitionSpec = {
            val direction = if (targetState > initialState) 1 else -1
            val spec = tween<IntOffset>(LambrkMotion.MEDIUM, easing = LambrkMotion.Emphasized)
            slideInHorizontally(spec) { it * direction } togetherWith slideOutHorizontally(spec) { -it * direction }
        },
        modifier = modifier,
        label = "tabContent",
    ) { index -> content(index) }
}

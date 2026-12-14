package com.lambrk.android.ui.navigation

import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.ui.unit.IntOffset
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavDestination
import androidx.navigation.NavDestination.Companion.hasRoute

/** Material 3 motion tokens (emphasized easing + durations). */
object LambrkMotion {
    val Emphasized = CubicBezierEasing(0.2f, 0f, 0f, 1f)
    val EmphasizedDecelerate = CubicBezierEasing(0.05f, 0.7f, 0.1f, 1f)
    val EmphasizedAccelerate = CubicBezierEasing(0.3f, 0f, 0.8f, 0.15f)
    const val LONG = 450
    const val MEDIUM = 300
    const val SHORT = 200
}

/** Bottom-bar destinations, in bar order. -1 when not a tab. */
fun NavDestination.tabIndex() = when {
    hasRoute<HomeRoute>() -> 0
    hasRoute<LoopMixRoute>() -> 1
    hasRoute<ExploreRoute>() -> 2
    hasRoute<HotRoute>() -> 3
    hasRoute<NotificationsRoute>() -> 3
    hasRoute<ProfileRoute>() -> 4
    else -> -1
}

fun NavDestination.isTab() = tabIndex() >= 0

private typealias Scope = AnimatedContentTransitionScope<NavBackStackEntry>

private val Scope.from get() = initialState.destination
private val Scope.to get() = targetState.destination

/** True when switching between two bottom-bar tabs (the "fragments" of the main screen). */
private fun Scope.betweenTabs() = from.isTab() && to.isTab()

// Bottom-tab switches are instant (no animation). Everything else is a horizontal slide:
// no fades, and no vertical motion (slide up/down is reserved for real bottom sheets).

private val horizontal = tween<IntOffset>(LambrkMotion.LONG, easing = LambrkMotion.Emphasized)

/** Push: new screen slides in from the right, the old one shifts a third to the left. */
val lambrkEnter: Scope.() -> EnterTransition = {
    if (betweenTabs()) EnterTransition.None else slideInHorizontally(horizontal) { it }
}

val lambrkExit: Scope.() -> ExitTransition = {
    if (betweenTabs()) ExitTransition.None else slideOutHorizontally(horizontal) { -it / 3 }
}

/** Back: reverse of push. */
val lambrkPopEnter: Scope.() -> EnterTransition = {
    if (betweenTabs()) EnterTransition.None else slideInHorizontally(horizontal) { -it / 3 }
}

val lambrkPopExit: Scope.() -> ExitTransition = {
    if (betweenTabs()) ExitTransition.None else slideOutHorizontally(horizontal) { it }
}

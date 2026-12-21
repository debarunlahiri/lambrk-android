package com.lambrk.android.ui.navigation

import androidx.compose.animation.fadeIn
import androidx.compose.animation.scaleIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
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
    hasRoute<MessagesRoute>() -> 2
    hasRoute<ExploreRoute>() -> 3
    hasRoute<HotRoute>() -> 3
    hasRoute<ProfileRoute>() -> 4
    else -> -1
}

fun NavDestination.isTab() = tabIndex() >= 0

/** The bars leaving and returning as a feed is scrolled; header and bottom bar move together. */
fun <T> barMotion() = tween<T>(LambrkMotion.MEDIUM, easing = LambrkMotion.Emphasized)

private typealias Scope = AnimatedContentTransitionScope<NavBackStackEntry>

private val Scope.from get() = initialState.destination
private val Scope.to get() = targetState.destination

/** True when switching between two bottom-bar tabs (the "fragments" of the main screen). */
private fun Scope.betweenTabs() = from.isTab() && to.isTab()

// Bottom-tab switches fade through quickly (instantly to and from LoopMix, which is full-screen video). Stories rise and drop away like a sheet, because they
// are closed by swiping down. Everything else is a horizontal slide, with no fades.

private val horizontal = tween<IntOffset>(LambrkMotion.LONG, easing = LambrkMotion.Emphasized)
private val vertical = tween<IntOffset>(LambrkMotion.MEDIUM, easing = LambrkMotion.Emphasized)

/**
 * Set when a story was swiped away: it has already slid off the screen by the finger, so the screen under it fades in
 * instead of the story sliding out again from where it started (which looked like a jump back).
 */
object StoryDismissal {
    @Volatile
    var byGesture = false
}

private val Scope.fromStory get() = from.hasRoute<StoryViewerRoute>()
private val Scope.toStory get() = to.hasRoute<StoryViewerRoute>()

private val Scope.videoTab get() = from.hasRoute<LoopMixRoute>() || to.hasRoute<LoopMixRoute>()

private fun Scope.tabEnter() =
    if (videoTab) EnterTransition.None
    else fadeIn(tween(LambrkMotion.SHORT, delayMillis = 60)) + scaleIn(tween(LambrkMotion.SHORT, delayMillis = 60), initialScale = 0.97f)

private fun Scope.tabExit() = if (videoTab) ExitTransition.None else fadeOut(tween(90))

/** Push: new screen slides in from the right, the old one shifts a third to the left. */
val lambrkEnter: Scope.() -> EnterTransition = {
    when {
        betweenTabs() -> tabEnter()
        // Opening stories comes up from below; moving on to the next person's goes sideways.
        toStory && !fromStory -> slideInVertically(vertical) { it }
        else -> slideInHorizontally(horizontal) { it }
    }
}

val lambrkExit: Scope.() -> ExitTransition = {
    when {
        betweenTabs() -> tabExit()
        // The screen under a story stays put until the story covers it.
        toStory && !fromStory -> ExitTransition.KeepUntilTransitionsFinished
        else -> slideOutHorizontally(horizontal) { -it / 3 }
    }
}

/** Back: reverse of push. */
val lambrkPopEnter: Scope.() -> EnterTransition = {
    // Nothing to do under a closing story: it is already there.
    when {
        betweenTabs() -> tabEnter()
        fromStory -> EnterTransition.None
        else -> slideInHorizontally(horizontal) { -it / 3 }
    }
}

val lambrkPopExit: Scope.() -> ExitTransition = {
    when {
        betweenTabs() -> tabExit()
        // Carries on in the direction of the swipe that closed it.
        fromStory -> if (StoryDismissal.byGesture) fadeOut(tween(LambrkMotion.SHORT)) else slideOutVertically(vertical) { it }
        else -> slideOutHorizontally(horizontal) { it }
    }
}

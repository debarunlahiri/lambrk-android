package com.lambrk.android.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import com.lambrk.android.ui.navigation.LambrkMotion

/** Shrinks a little while pressed, then springs back. Give the clickable the same [source]. */
@Composable
fun Modifier.pressScale(source: InteractionSource, pressedScale: Float = 0.94f): Modifier {
    val pressed by source.collectIsPressedAsState()
    val scale by animateFloatAsState(
        if (pressed) pressedScale else 1f,
        spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
        label = "press",
    )
    return graphicsLayer { scaleX = scale; scaleY = scale }
}

/** Bounces each time [on] turns true; something already on when first shown stays still. */
@Composable
fun Modifier.popWhen(on: Boolean): Modifier {
    val scale = remember { Animatable(1f) }
    var was by remember { mutableStateOf(on) }
    LaunchedEffect(on) {
        val turnedOn = on && !was
        was = on
        if (turnedOn) {
            scale.snapTo(0.55f)
            scale.animateTo(1f, spring(dampingRatio = 0.35f, stiffness = Spring.StiffnessMedium))
        } else scale.snapTo(1f)
    }
    return graphicsLayer { scaleX = scale.value; scaleY = scale.value }
}

/** Fades and rises into place when first shown. */
@Composable
fun Modifier.appear(): Modifier {
    val shown = remember { Animatable(0f) }
    LaunchedEffect(Unit) { shown.animateTo(1f, tween(LambrkMotion.MEDIUM, easing = LambrkMotion.EmphasizedDecelerate)) }
    return graphicsLayer { alpha = shown.value; translationY = (1f - shown.value) * 16.dp.toPx() }
}

/** A count or short label whose old value rolls up and out as the new one comes in. */
@Composable
fun RollingText(text: String, content: @Composable (String) -> Unit) {
    AnimatedContent(
        targetState = text,
        transitionSpec = {
            (slideInVertically { it } + fadeIn()) togetherWith (slideOutVertically { -it } + fadeOut()) using SizeTransform(clip = false)
        },
        label = "rolling",
    ) { content(it) }
}

package com.lambrk.android.ui.screens.compose

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lambrk.android.domain.model.User
import com.lambrk.android.ui.base.CollectEvents
import com.lambrk.android.ui.components.compose.PickStep
import com.lambrk.android.ui.components.compose.PreviewStep
import com.lambrk.android.ui.components.compose.ShareStep
import com.lambrk.android.ui.navigation.AppNavigator
import com.lambrk.android.ui.navigation.ComposeRoute
import com.lambrk.android.ui.navigation.LambrkMotion
import com.lambrk.android.ui.navigation.LoopMixRoute
import com.lambrk.android.ui.viewmodels.compose.ComposeViewModel

private enum class LoopStep { Pick, Preview, Share }

/**
 * Reels-style LoopMix upload, separate from the regular post composer:
 * 1. Pick: full-screen gallery prompt.
 * 2. Preview: the clip plays full-bleed in 9:16 on black, with Replace / Next.
 * 3. Share: thumbnail + caption, community picker, big Share button.
 */
@Composable
fun LoopMixUploadScreen(nav: AppNavigator, me: User?, vm: ComposeViewModel = hiltViewModel()) {
    val s by vm.state.collectAsStateWithLifecycle()
    CollectEvents(vm.events, nav)

    // Publishing continues in the background; go back to the LoopMix feed right away.
    LaunchedEffect(s.queued) {
        if (!s.queued) return@LaunchedEffect
        nav.controller.navigate(LoopMixRoute) { popUpTo<ComposeRoute> { inclusive = true } }
    }

    val video = s.media.firstOrNull { it.isVideo }?.uri
    var step by rememberSaveable { mutableStateOf(LoopStep.Pick) }
    val pickVideo = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            vm.replaceVideo(uri)
            step = LoopStep.Preview
        }
    }

    fun openGallery() = pickVideo.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly))

    // Open the gallery straight away the first time, like Instagram.
    var autoPicked by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        if (!autoPicked && video == null) {
            autoPicked = true
            openGallery()
        }
    }
    LaunchedEffect(video) { if (video == null) step = LoopStep.Pick }

    BackHandler(enabled = step != LoopStep.Pick) {
        step = if (step == LoopStep.Share) LoopStep.Preview else LoopStep.Pick
    }

    AnimatedContent(
        targetState = step,
        transitionSpec = {
            val forward = targetState.ordinal > initialState.ordinal
            val spec = tween<androidx.compose.ui.unit.IntOffset>(LambrkMotion.MEDIUM, easing = LambrkMotion.Emphasized)
            slideInHorizontally(spec) { if (forward) it else -it } togetherWith
                slideOutHorizontally(spec) { if (forward) -it else it }
        },
        label = "loopStep",
    ) { current ->
        when {
            current == LoopStep.Pick || video == null -> PickStep(onClose = nav::back, onPick = ::openGallery)
            current == LoopStep.Preview -> PreviewStep(
                video = video,
                onClose = { step = LoopStep.Pick },
                onReplace = ::openGallery,
                onNext = { step = LoopStep.Share },
            )

            else -> ShareStep(
                state = s,
                video = video,
                onBack = { step = LoopStep.Preview },
                onCaption = vm::onContent,
                onCommunity = vm::selectCommunity,
                onShare = vm::publish,
            )
        }
    }
}

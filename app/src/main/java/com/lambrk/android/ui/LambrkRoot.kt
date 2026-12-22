package com.lambrk.android.ui

import android.content.Intent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavDestination
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.lambrk.android.MainActivity
import com.lambrk.android.core.push.PushNavigation
import com.lambrk.android.ui.base.LocalSnackbar
import com.lambrk.android.ui.components.LambrkSnackbarHost
import com.lambrk.android.ui.components.LocalShareItem
import com.lambrk.android.ui.components.LocalSharePost
import com.lambrk.android.ui.components.LocalShareProfile
import com.lambrk.android.ui.components.LocalWatchVideo
import com.lambrk.android.ui.components.MediaSnackbarVisuals
import com.lambrk.android.ui.components.UploadProgressPill
import com.lambrk.android.ui.components.share.ShareItem
import com.lambrk.android.ui.components.share.toShareItem
import com.lambrk.android.ui.components.watch.MiniPlayer
import com.lambrk.android.ui.components.watch.miniVideo
import com.lambrk.android.ui.navigation.AppNavigator
import com.lambrk.android.ui.navigation.BookmarksRoute
import com.lambrk.android.ui.navigation.ChatRoute
import com.lambrk.android.ui.navigation.CommunityRoute
import com.lambrk.android.ui.navigation.ComposeKind
import com.lambrk.android.ui.navigation.ComposeRoute
import com.lambrk.android.ui.navigation.CreateCommunityRoute
import com.lambrk.android.ui.navigation.DiscoverRoute
import com.lambrk.android.ui.navigation.EditProfileRoute
import com.lambrk.android.ui.navigation.ExploreRoute
import com.lambrk.android.ui.navigation.FilesRoute
import com.lambrk.android.ui.navigation.HomeRoute
import com.lambrk.android.ui.navigation.HotRoute
import com.lambrk.android.ui.navigation.LoginRoute
import com.lambrk.android.ui.navigation.LoopMixPlayerRoute
import com.lambrk.android.ui.navigation.LoopMixRoute
import com.lambrk.android.ui.navigation.MessagesRoute
import com.lambrk.android.ui.navigation.NotificationsRoute
import com.lambrk.android.ui.navigation.PostRoute
import com.lambrk.android.ui.navigation.ProfileRoute
import com.lambrk.android.ui.navigation.RegisterRoute
import com.lambrk.android.ui.navigation.SearchRoute
import com.lambrk.android.ui.navigation.SettingsRoute
import com.lambrk.android.ui.navigation.SocialRoute
import com.lambrk.android.ui.navigation.UserRoute
import com.lambrk.android.ui.navigation.VideoWatchRoute
import com.lambrk.android.ui.navigation.barMotion
import com.lambrk.android.ui.navigation.isTab
import com.lambrk.android.ui.navigation.lambrkEnter
import com.lambrk.android.ui.navigation.lambrkExit
import com.lambrk.android.ui.navigation.lambrkPopEnter
import com.lambrk.android.ui.navigation.lambrkPopExit
import com.lambrk.android.ui.screens.accounts.SaveLoginDialog
import com.lambrk.android.ui.screens.auth.AuthBottomSheet
import com.lambrk.android.ui.screens.bookmarks.BookmarksScreen
import com.lambrk.android.ui.screens.community.CommunityScreen
import com.lambrk.android.ui.screens.community.CreateCommunityScreen
import com.lambrk.android.ui.screens.compose.ComposeScreen
import com.lambrk.android.ui.screens.compose.LoopMixUploadScreen
import com.lambrk.android.ui.screens.explore.DiscoverScreen
import com.lambrk.android.ui.screens.explore.ExploreScreen
import com.lambrk.android.ui.screens.files.FilesScreen
import com.lambrk.android.ui.screens.home.HomeScreen
import com.lambrk.android.ui.screens.home.HotScreen
import com.lambrk.android.ui.screens.loopmix.LoopMixScreen
import com.lambrk.android.ui.screens.messages.ChatScreen
import com.lambrk.android.ui.screens.messages.MessagesScreen
import com.lambrk.android.ui.screens.messages.chatDetailScreens
import com.lambrk.android.ui.screens.notifications.NotificationsScreen
import com.lambrk.android.ui.screens.post.PostDetailScreen
import com.lambrk.android.ui.screens.profile.EditProfileScreen
import com.lambrk.android.ui.screens.profile.ProfileScreen
import com.lambrk.android.ui.screens.profile.SocialScreen
import com.lambrk.android.ui.screens.search.SearchScreen
import com.lambrk.android.ui.screens.settings.SettingsScreen
import com.lambrk.android.ui.screens.share.ShareSheet
import com.lambrk.android.ui.screens.watch.VideoWatchScreen
import com.lambrk.android.ui.viewmodels.accounts.AccountsViewModel
import kotlinx.coroutines.launch

private fun NavDestination?.isTopLevel() = this != null && isTab()

@Composable
fun LambrkRoot(vm: RootViewModel = hiltViewModel(), accountsVm: AccountsViewModel = hiltViewModel()) {
    val controller = rememberNavController()
    val nav = remember(controller) { AppNavigator(controller) }
    val user by vm.user.collectAsStateWithLifecycle()
    val unreadNotifications by vm.unreadNotifications.collectAsStateWithLifecycle()
    val unreadMessages by vm.unreadMessages.collectAsStateWithLifecycle()
    val entry by controller.currentBackStackEntryAsState()
    val destination = entry?.destination
    // What one account has seen says nothing about the next.
    LaunchedEffect(user?.id) { vm.views.forget() }
    // A closing story is still on screen for a moment; the bottom bar coming back then would squash it.
    val onScreen by controller.visibleEntries.collectAsStateWithLifecycle()
    val storyOnScreen = onScreen.any { it.destination.hasRoute<com.lambrk.android.ui.navigation.StoryViewerRoute>() }
    var barsHidden by remember { mutableStateOf(false) }
    // Which screen a crash report should name: the route, without its arguments.
    LaunchedEffect(destination?.route) {
        com.lambrk.android.core.crash.CrashReporter.screen =
            destination?.route?.substringBefore('/')?.substringBefore('?')?.substringAfterLast('.')
    }
    // Every screen starts with its bars showing.
    LaunchedEffect(destination?.id) { barsHidden = false }
    val snackbar = remember { SnackbarHostState() }
    val drawer = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    val loggedIn = user != null

    // Every screen holds data for one account, so switching starts the app afresh.
    val context = LocalContext.current
    var shownUserId by rememberSaveable { mutableStateOf(user?.id) }
    LaunchedEffect(user?.id) {
        val previous = shownUserId
        val current = user?.id
        shownUserId = current
        if (previous != null && current != null && previous != current) {
            context.startActivity(
                Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK),
            )
        }
    }

    // A lambrk.com link opened from outside. Signed out, it still shows what is public.
    val linked by com.lambrk.android.core.links.WebLinks.target.collectAsStateWithLifecycle()
    LaunchedEffect(linked) {
        when (val target = linked ?: return@LaunchedEffect) {
            is com.lambrk.android.core.links.WebTarget.Post -> nav.post(target.idOrCode)
            is com.lambrk.android.core.links.WebTarget.Profile -> nav.user(target.username)
        }
        com.lambrk.android.core.links.WebLinks.done()
    }

    // A tapped notification, once its account is the one signed in.
    val pushed by PushNavigation.target.collectAsStateWithLifecycle()
    LaunchedEffect(pushed, user?.id) {
        val target = pushed ?: return@LaunchedEffect
        if (user?.id != target.userId) return@LaunchedEffect
        val conversationId = target.conversationId
        val postId = target.postId
        val username = target.username
        when {
            conversationId != null -> nav.conversation(conversationId)
            postId != null -> nav.post(postId)
            username != null -> nav.user(username)
            else -> nav.open(NotificationsRoute)
        }
        PushNavigation.done()
    }

    // Upload results (published or failed) arrive here whatever screen the user is on.
    val uploading by vm.uploads.active.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) {
        vm.uploads.events.collect { event ->
            launch {
                when (event) {
                    is com.lambrk.android.core.upload.UploadEvent.Published -> {
                        val result = snackbar.showSnackbar(
                            MediaSnackbarVisuals(
                                event.message,
                                event.thumbnail,
                                isError = false,
                                actionLabel = if (event.postId != null || event.storyUserId != null) "View" else null
                            ),
                        )
                        if (result == androidx.compose.material3.SnackbarResult.ActionPerformed) {
                            val postId = event.postId
                            val storyUserId = event.storyUserId
                            when {
                                storyUserId != null -> nav.open(com.lambrk.android.ui.navigation.StoryViewerRoute(storyUserId))
                                postId == null -> Unit
                                event.isLoopMix -> nav.open(com.lambrk.android.ui.navigation.LoopMixPlayerRoute(postId))
                                else -> nav.post(postId)
                            }
                        }
                    }

                    is com.lambrk.android.core.upload.UploadEvent.Failed -> {
                        val result = snackbar.showSnackbar(
                            MediaSnackbarVisuals(
                                "Upload failed: ${event.message}. Saved to drafts.",
                                event.thumbnail,
                                isError = true,
                                actionLabel = "Drafts"
                            ),
                        )
                        if (result == androidx.compose.material3.SnackbarResult.ActionPerformed) nav.open(com.lambrk.android.ui.navigation.DraftsRoute)
                    }
                }
            }
        }
    }

    // Screens that need an account open the sign-in sheet when signed out.
    fun guarded(route: Any) = if (loggedIn) nav.open(route) else nav.login()

    var sharing by remember { mutableStateOf<ShareItem?>(null) }
    CompositionLocalProvider(
        LocalSnackbar provides snackbar,
        LocalSharePost provides { post -> sharing = post.toShareItem() },
        com.lambrk.android.ui.components.LocalPostSeen provides { postId ->
            if (user != null) vm.views.seen(postId, viewSource(destination))
        },
        LocalShareItem provides { item -> sharing = item },
        com.lambrk.android.ui.components.LocalOpenProfile provides { username -> nav.user(username) },
        LocalWatchVideo provides { postId, media -> nav.open(VideoWatchRoute(postId, media)) },
        LocalShareProfile provides { profile -> sharing = profile.toShareItem() },
        // Lists don't start videos of their own over the one in the mini player.
        com.lambrk.android.ui.components.LocalVideoAutoplay provides
            (com.lambrk.android.ui.components.LocalVideoAutoplay.current && miniVideo == null),
    ) {
        // The drawer belongs to Home. When the window changes size (picture-in-picture, rotation) it
        // can be left showing, so anywhere else it is shut again.
        val window = androidx.compose.ui.platform.LocalConfiguration.current
        LaunchedEffect(destination?.id, window.screenWidthDp, window.screenHeightDp) {
            if (destination == null || destination.hasRoute<HomeRoute>()) return@LaunchedEffect
            // Once the new size has been laid out.
            repeat(2) { androidx.compose.runtime.withFrameNanos {} }
            drawer.snapTo(androidx.compose.material3.DrawerValue.Closed)
        }
        Box(Modifier.fillMaxSize()) {
            ModalNavigationDrawer(
                drawerState = drawer,
                gesturesEnabled = destination?.hasRoute<HomeRoute>() == true ||
                    (drawer.isOpen && destination?.hasRoute<VideoWatchRoute>() != true),
                drawerContent = {
                    AppDrawer(user, unreadMessages) { route ->
                        scope.launch { drawer.close() }
                        when (route) {
                            is BookmarksRoute, is MessagesRoute, is FilesRoute, is SettingsRoute -> guarded(route)
                            else -> nav.open(route)
                        }
                    }
                },
            ) {
                Scaffold(
                    snackbarHost = {
                        // With the bottom bar showing, the Scaffold already lifts the snackbar above it (and the system
                        // bar). Without it, nothing does, so keep it clear of the system navigation bar here.
                        val barShown = destination.isTopLevel() && !barsHidden && !storyOnScreen
                        LambrkSnackbarHost(snackbar, if (barShown) Modifier else Modifier.navigationBarsPadding())
                    },
                    bottomBar = {
                        // Shown on top-level tabs only. No slide: up/down motion is reserved for bottom sheets.
                        // The bar is held by its top edge as its space closes, so all of it slides down and back.
                        AnimatedVisibility(
                            destination.isTopLevel() && !barsHidden && !storyOnScreen,
                            enter = expandVertically(barMotion(), expandFrom = Alignment.Top),
                            exit = shrinkVertically(barMotion(), shrinkTowards = Alignment.Top),
                        ) {
                            BottomBar(destination, loggedIn, unreadMessages) { route ->
                                when (route) {
                                    is ComposeRoute -> guarded(route)
                                    is LoginRoute, is RegisterRoute -> nav.open(route)
                                    // Home is the start destination: popping back to it is enough. Navigating to it with
                                    // restoreState would restore the stack just saved *under* Home (e.g. LoopMix).
                                    // Already on Home: navigating again would only re-run the screen transition.
                                    is HomeRoute -> if (destination?.hasRoute<HomeRoute>() != true &&
                                        !controller.popBackStack<HomeRoute>(inclusive = false, saveState = true)
                                    ) {
                                        controller.navigate(HomeRoute) { launchSingleTop = true }
                                    }

                                    else -> controller.navigate(route) {
                                        popUpTo(HomeRoute) { saveState = true }
                                        launchSingleTop = true
                                        restoreState = true
                                    }
                                }
                            }
                        }
                    },
                    contentWindowInsets = WindowInsets(0),
                ) { padding ->
                    Box(Modifier.fillMaxSize()) {
                        NavHost(
                            navController = controller,
                            startDestination = HomeRoute,
                            enterTransition = lambrkEnter,
                            exitTransition = lambrkExit,
                            popEnterTransition = lambrkPopEnter,
                            popExitTransition = lambrkPopExit,
                            modifier = Modifier
                                .padding(bottom = padding.calculateBottomPadding())
                                .background(MaterialTheme.colorScheme.background),
                        ) {
                            composable<HomeRoute> {
                                HomeScreen(
                                    nav = nav,
                                    unreadNotifications = unreadNotifications,
                                    isLoggedIn = loggedIn,
                                    user = user,
                                    onOpenDrawer = { scope.launch { drawer.open() } },
                                    barsHidden = barsHidden,
                                    onBarsHidden = { barsHidden = it },
                                )
                            }
                            composable<HotRoute> { HotScreen(nav) }
                            composable<LoopMixRoute> { LoopMixScreen(nav) }
                            composable<LoopMixPlayerRoute> { LoopMixScreen(nav) }
                            composable<ExploreRoute> { ExploreScreen(nav) }
                            composable<DiscoverRoute> { DiscoverScreen(nav) }
                            composable<SearchRoute> { SearchScreen(nav) }
                            composable<PostRoute> { PostDetailScreen(nav) }
                            composable<com.lambrk.android.ui.navigation.AnalyticsRoute> {
                                com.lambrk.android.ui.screens.analytics.AnalyticsScreen(
                                    nav
                                )
                            }
                            composable<VideoWatchRoute> { entry ->
                                entry.toRoute<VideoWatchRoute>().let { VideoWatchScreen(nav, it.media, it.fullScreen) }
                            }
                            composable<ComposeRoute> { entry ->
                                // LoopMix gets its own Reels-style flow; posts and regular videos use the composer.
                                when (entry.toRoute<ComposeRoute>().kind) {
                                    ComposeKind.LOOPMIX -> LoopMixUploadScreen(nav, user)
                                    ComposeKind.STORY -> com.lambrk.android.ui.screens.stories.StoryCreateScreen(nav)
                                    ComposeKind.VIDEO -> com.lambrk.android.ui.screens.compose.VideoUploadScreen(nav)
                                    else -> ComposeScreen(nav, user)
                                }
                            }
                            composable<com.lambrk.android.ui.navigation.StoryViewerRoute> {
                                com.lambrk.android.ui.screens.stories.StoryViewerScreen(nav)
                            }
                            composable<CreateCommunityRoute> { CreateCommunityScreen(nav) }
                            composable<com.lambrk.android.ui.navigation.DraftsRoute> { com.lambrk.android.ui.screens.drafts.DraftsScreen(nav) }
                            composable<CommunityRoute> { CommunityScreen(nav) }
                            composable<com.lambrk.android.ui.navigation.CommunityGroupRoute> {
                                com.lambrk.android.ui.screens.community.CommunityGroupScreen(
                                    nav
                                )
                            }
                            composable<com.lambrk.android.ui.navigation.EditCommunityRoute> {
                                com.lambrk.android.ui.screens.community.EditCommunityScreen(
                                    nav
                                )
                            }
                            composable<NotificationsRoute> { NotificationsScreen(nav) }
                            composable<MessagesRoute> { MessagesScreen(nav) }
                            composable<ChatRoute> { ChatScreen(nav) }
                            chatDetailScreens(nav)
                            composable<BookmarksRoute> { BookmarksScreen(nav) }
                            composable<ProfileRoute> { ProfileScreen(nav, showBack = false) }
                            composable<UserRoute> { ProfileScreen(nav, showBack = true) }
                            composable<SocialRoute> { SocialScreen(nav) }
                            composable<SettingsRoute> { SettingsScreen(nav) }
                            composable<com.lambrk.android.ui.navigation.RestrictionsRoute> {
                                com.lambrk.android.ui.screens.settings.RestrictionsScreen(
                                    nav
                                )
                            }
                            composable<com.lambrk.android.ui.navigation.FollowRequestsRoute> {
                                com.lambrk.android.ui.screens.settings.FollowRequestsScreen(
                                    nav
                                )
                            }
                            composable<com.lambrk.android.ui.navigation.AccountSettingsRoute> {
                                com.lambrk.android.ui.screens.settings.AccountSettingsScreen(
                                    nav
                                )
                            }
                            composable<com.lambrk.android.ui.navigation.PrivacySettingsRoute> {
                                com.lambrk.android.ui.screens.settings.PrivacySettingsScreen(
                                    nav
                                )
                            }
                            composable<com.lambrk.android.ui.navigation.FollowSettingsRoute> {
                                com.lambrk.android.ui.screens.settings.FollowSettingsScreen(
                                    nav
                                )
                            }
                            composable<com.lambrk.android.ui.navigation.AiRepliesRoute> {
                                com.lambrk.android.ui.screens.settings.AiRepliesScreen(
                                    nav
                                )
                            }
                            composable<EditProfileRoute> { EditProfileScreen(nav) }
                            composable<FilesRoute> { FilesScreen(nav) }
                        }
                        UploadProgressPill(uploading, Modifier.align(Alignment.TopCenter).statusBarsPadding())
                    }
                }
            }
            // A video's own page has its player; the small one is only for having left it.
            if (destination?.hasRoute<VideoWatchRoute>() != true) {
                MiniPlayer(
                    nav,
                    quiet = destination?.let {
                        it.hasRoute<LoopMixRoute>() || it.hasRoute<LoopMixPlayerRoute>() || it.hasRoute<ComposeRoute>() ||
                            it.hasRoute<com.lambrk.android.ui.navigation.StoryViewerRoute>()
                    } == true,
                )
            }
        }

        val savePrompt by accountsVm.savePrompt.collectAsStateWithLifecycle()
        savePrompt?.let { asking ->
            // Wait until signing in is out of the way.
            if (nav.authSheet == null) {
                SaveLoginDialog(asking, onSave = accountsVm::saveCurrent, onDecline = accountsVm::declineSave)
            }
        }

        sharing?.let { item -> ShareSheet(item, onDismiss = { sharing = null }) }

        // Asked again each time the app comes back, so one left open still hears of a release.
        androidx.lifecycle.compose.LifecycleResumeEffect(Unit) {
            vm.checkForUpdate()
            onPauseOrDispose { }
        }
        // No signed-in use until an adult's date of birth is on the account.
        com.lambrk.android.ui.screens.safety.AgeGate()

        // Accounts from before email verification have a few days to confirm theirs.
        user?.let { com.lambrk.android.ui.screens.auth.VerifyEmailPrompt(it.id) }

        nav.authSheet?.let { mode ->
            AuthBottomSheet(
                initialMode = mode,
                initialUsername = nav.authUsername,
                onDismiss = nav::dismissAuth,
                onDone = nav::afterAuth,
            )
        }

        val update by vm.update.collectAsStateWithLifecycle()
        update?.takeIf { it.required || !vm.updatePutOff }?.let {
            com.lambrk.android.ui.components.UpdateDialog(it, onLater = { vm.updatePutOff = true })
        }
    }
}

/** Where a post was seen, as analytics names it. */
private fun viewSource(destination: NavDestination?): String = when {
    destination == null -> "OTHER"
    destination.hasRoute<HomeRoute>() || destination.hasRoute<HotRoute>() -> "HOME"
    destination.hasRoute<ProfileRoute>() || destination.hasRoute<UserRoute>() -> "PROFILE"
    destination.hasRoute<SearchRoute>() -> "SEARCH"
    destination.hasRoute<ExploreRoute>() || destination.hasRoute<DiscoverRoute>() -> "EXPLORE"
    destination.hasRoute<CommunityRoute>() -> "COMMUNITY"
    destination.hasRoute<LoopMixRoute>() || destination.hasRoute<LoopMixPlayerRoute>() -> "LOOPMIX"
    destination.hasRoute<PostRoute>() -> "POST"
    destination.hasRoute<BookmarksRoute>() -> "BOOKMARKS"
    else -> "OTHER"
}

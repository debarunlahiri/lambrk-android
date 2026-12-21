package com.lambrk.android.ui

import androidx.compose.animation.Crossfade
import com.lambrk.android.ui.components.appear
import com.lambrk.android.ui.components.popWhen
import com.lambrk.android.ui.components.Fa
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.automirrored.outlined.Message
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.PlayCircle
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.navigation.NavDestination
import androidx.navigation.NavDestination.Companion.hasRoute
import com.lambrk.android.domain.model.User
import com.lambrk.android.ui.components.BrandText
import com.lambrk.android.ui.components.UserAvatar
import com.lambrk.android.ui.navigation.BookmarksRoute
import com.lambrk.android.ui.navigation.CreateCommunityRoute
import com.lambrk.android.ui.navigation.DiscoverRoute
import com.lambrk.android.ui.navigation.ExploreRoute
import com.lambrk.android.ui.navigation.FilesRoute
import com.lambrk.android.ui.navigation.HomeRoute
import com.lambrk.android.ui.navigation.HotRoute
import com.lambrk.android.ui.navigation.LoginRoute
import com.lambrk.android.ui.navigation.LoopMixRoute
import com.lambrk.android.ui.navigation.MessagesRoute
import com.lambrk.android.ui.navigation.ProfileRoute
import com.lambrk.android.ui.navigation.RegisterRoute
import com.lambrk.android.ui.navigation.SearchRoute
import com.lambrk.android.ui.navigation.SettingsRoute
import com.lambrk.android.ui.theme.Lambrk

// ─── Bottom navigation (Material 3 NavigationBar with pill indicators) ───
// Signed in: Home · LoopMix · Chat · Explore · Profile. Signed out: Home · LoopMix · Explore · Hot · Sign in.
// Create and Alerts live in the Home top bar.

private data class BarItem(
    val label: String,
    val icon: ImageVector,
    val selectedIcon: ImageVector,
    val route: Any,
    val selected: Boolean,
    val badge: Int = 0,
)

@Composable
internal fun BottomBar(
    destination: NavDestination?,
    loggedIn: Boolean,
    unreadMessages: Int,
    onNavigate: (Any) -> Unit,
) {
    val c = Lambrk.colors
    val left = listOf(
        BarItem("Home", Fa.Home, Fa.Home, HomeRoute, destination?.hasRoute<HomeRoute>() == true),
        BarItem("LoopMix", Fa.PlayCircle, Fa.PlayCircleSolid, LoopMixRoute, destination?.hasRoute<LoopMixRoute>() == true),
    )
    val explore = BarItem("Explore", Fa.Compass, Fa.CompassSolid, ExploreRoute, destination?.hasRoute<ExploreRoute>() == true)
    val right = if (loggedIn) {
        listOf(
            BarItem("Chat", Fa.Message, Fa.MessageSolid, MessagesRoute, destination?.hasRoute<MessagesRoute>() == true, unreadMessages),
            explore,
            BarItem("Profile", Fa.User, Fa.UserSolid, ProfileRoute, destination?.hasRoute<ProfileRoute>() == true),
        )
    } else {
        listOf(
            explore,
            BarItem("Hot", Fa.Fire, Fa.Fire, HotRoute, destination?.hasRoute<HotRoute>() == true),
            BarItem("Sign in", Fa.SignIn, Fa.SignIn, LoginRoute, selected = false),
        )
    }
    val itemColors = NavigationBarItemDefaults.colors(
        selectedIconColor = MaterialTheme.colorScheme.onSecondaryContainer,
        selectedTextColor = c.foreground,
        indicatorColor = c.accent.copy(alpha = 0.18f),
        unselectedIconColor = c.muted,
        unselectedTextColor = c.muted,
    )

    NavigationBar(containerColor = MaterialTheme.colorScheme.surfaceContainer, tonalElevation = 0.dp) {
        left.forEach { BarNavItem(it, itemColors, onNavigate) }
        right.forEach { BarNavItem(it, itemColors, onNavigate) }
    }
}

@Composable
private fun androidx.compose.foundation.layout.RowScope.BarNavItem(
    item: BarItem,
    colors: androidx.compose.material3.NavigationBarItemColors,
    onNavigate: (Any) -> Unit,
) {
    NavigationBarItem(
        selected = item.selected,
        onClick = { onNavigate(item.route) },
        icon = {
            BadgedBox(
                badge = {
                    if (item.badge > 0) Badge(Modifier.appear()) {
                        com.lambrk.android.ui.components.RollingText(if (item.badge > 99) "99+" else "${item.badge}") { Text(it) }
                    }
                }
            ) {
                Crossfade(if (item.selected) item.selectedIcon else item.icon, Modifier.popWhen(item.selected), label = "tab") {
                    Icon(it, contentDescription = item.label)
                }
            }
        },
        label = {
            Text(
                item.label,
                fontWeight = if (item.selected) FontWeight.Bold else FontWeight.Medium,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
            )
        },
        colors = colors,
    )
}

// ─── Drawer (mirrors the web sidebar, minus Docs) ───

@Composable
internal fun AppDrawer(user: User?, unreadMessages: Int, onNavigate: (Any) -> Unit) {
    val c = Lambrk.colors
    ModalDrawerSheet(
        drawerContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        drawerShape = RoundedCornerShape(topEnd = 28.dp, bottomEnd = 28.dp),
    ) {
        Column(Modifier.padding(20.dp)) {
            BrandText("Lambrk", MaterialTheme.typography.headlineMedium)
            Spacer(Modifier.height(16.dp))
            if (user != null) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.clickable { onNavigate(ProfileRoute) }) {
                    UserAvatar(user, 44.dp)
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text(user.displayName, fontWeight = FontWeight.Bold)
                        Text("@${user.username}", color = c.muted, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
        val items = buildList<Triple<String, ImageVector, Any>> {
            add(Triple("Discover", Fa.Sparkle, DiscoverRoute))
            add(Triple("Hot", Fa.Fire, HotRoute))
            add(Triple("Search", Fa.Search, SearchRoute()))
            add(Triple("Create community", Fa.UserPlus, CreateCommunityRoute))
            if (user != null) {
                add(Triple("Messages", Fa.Message, MessagesRoute))
                add(Triple("Bookmarks", Fa.Bookmark, BookmarksRoute))
                add(Triple("My files", Fa.Folder, FilesRoute))
                add(Triple("Settings", Fa.Settings, SettingsRoute))
            } else {
                add(Triple("Sign in", Fa.SignIn, LoginRoute))
                add(Triple("Create account", Fa.UserPlus, RegisterRoute))
            }
        }
        items.forEach { (label, icon, route) ->
            NavigationDrawerItem(
                label = { Text(label) },
                icon = { Icon(icon, null) },
                badge = { if (route == MessagesRoute && unreadMessages > 0) Badge { Text("$unreadMessages") } },
                selected = false,
                onClick = { onNavigate(route) },
                shape = RoundedCornerShape(50),
                modifier = Modifier.padding(horizontal = 12.dp),
            )
        }
    }
}

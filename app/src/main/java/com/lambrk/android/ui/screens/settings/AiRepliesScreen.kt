package com.lambrk.android.ui.screens.settings

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lambrk.android.ui.base.CollectEvents
import com.lambrk.android.ui.components.*
import com.lambrk.android.ui.components.settings.AiUsageRow
import com.lambrk.android.ui.components.settings.Group
import com.lambrk.android.ui.components.settings.SettingsSwitch
import com.lambrk.android.ui.navigation.AppNavigator
import com.lambrk.android.ui.theme.Lambrk
import com.lambrk.android.ui.viewmodels.settings.AiRepliesViewModel
import com.lambrk.android.ui.viewmodels.shared.*

/** Every AI feature in one place: what it does, whether the person wants it, and the monthly AI credits. */
@Composable
fun AiRepliesScreen(nav: AppNavigator, vm: AiRepliesViewModel = hiltViewModel()) {
    val s by vm.state.collectAsStateWithLifecycle()
    CollectEvents(vm.events, nav)

    Scaffold(topBar = { LambrkTopBar("AI features", onBack = nav::back) }) { padding ->
        Column(
            Modifier.padding(padding).fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            val usage = s.usage
            Text(
                "AI can help you in a few places. Turn on only what you want. Each one says what it reads, and it does nothing while it is off.",
                style = MaterialTheme.typography.bodyMedium,
                color = Lambrk.colors.muted,
            )
            when {
                usage == null && s.loading -> LoadingState(Modifier.height(160.dp))
                usage == null -> ErrorState(s.error ?: "Couldn't load AI features", vm::load)
                else -> {
                    val f = usage.features
                    Group("AI credits") { AiUsageRow(usage) }
                    Group("Features") {
                        SettingsSwitch(
                            Fa.Reply, "Suggested replies",
                            if (usage.enabled) "On. Uses 1 credit each time AI writes replies" else "Off. Chats show no suggestions, notifications use basic replies",
                            usage.enabled, true,
                        ) { vm.setEnabled(it) }
                        SettingsSwitch(
                            Fa.Pen,
                            "Post summaries",
                            if (f.summaries) "On. Long posts get a Summarize button" else "Off",
                            f.summaries,
                            true
                        ) { vm.setFeature("summaries", it) }
                        SettingsSwitch(
                            Fa.History,
                            "Chat catch-up",
                            if (f.catchup) "On. \"What did I miss?\" in chats with many unread messages" else "Off",
                            f.catchup,
                            true
                        ) { vm.setFeature("catchup", it) }
                        SettingsSwitch(
                            Fa.Search,
                            "Smarter search",
                            if (f.search) "On. Search also finds posts and communities that mean the same" else "Off. Search matches words only",
                            f.search,
                            true
                        ) { vm.setFeature("search", it) }
                        SettingsSwitch(
                            Fa.Compass,
                            "Community suggestions",
                            if (f.recommendations) "On. Picked for you from what you read and post" else "Off. You see the popular communities",
                            f.recommendations,
                            true
                        ) { vm.setFeature("recommendations", it) }
                    }
                }
            }

            Text("What each one does", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            Info(
                "Suggested replies",
                "Uses 1 AI credit each time AI writes replies for a message you received.",
                "When someone sends you a message, AI reads it, with a few earlier messages from that chat, and writes three short replies you can send with one tap, in the same language as the message. They show above the message box in one-to-one chats and under message notifications. When they are off or your credits run out, chats and notifications use basic replies written on your phone without AI."
            )
            Info(
                "Post summaries",
                FREE,
                "Posts with a lot of text get a Summarize button that shows a one-line summary. Only the text of that post is sent to an AI service."
            )
            Info(
                "Chat catch-up",
                FREE,
                "Open a chat with many unread messages and tap \"What did I miss?\" for a short recap. Only the unread messages from other people are sent to an AI service, and only when you tap."
            )
            Info(
                "Smarter search",
                FREE,
                "Search also finds posts and communities that mean the same as what you typed, not just the same words. Your search text is sent to an AI service to compare meanings."
            )
            Info(
                "Community suggestions",
                FREE,
                "Suggests communities you may like from the posts you read, like and write. When it is off you see the most popular communities."
            )
            Info(
                "AI credits",
                "200 credits a month.",
                "Each account gets 200 AI credits a month. Suggested replies use 1 credit each time AI writes replies for a message you received. The other features do not use credits. Credits start over on the 1st of every month."
            )
            Info(
                "Your privacy",
                "Applies to every feature.",
                "Only the text a feature needs is sent to an AI service, and nothing else about you. Turning a feature off stops it completely."
            )
            Spacer(Modifier.height(24.dp))
        }
    }
}

private const val FREE = "Free. Does not use AI credits."

@Composable
private fun Info(title: String, credits: String, body: String) {
    val c = Lambrk.colors
    val shape = RoundedCornerShape(16.dp)
    Column(
        Modifier.fillMaxWidth().clip(shape).border(1.dp, c.border, shape).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text(title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
        Text(credits, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold, color = c.accent)
        Text(body, style = MaterialTheme.typography.bodyMedium, color = c.muted)
    }
}

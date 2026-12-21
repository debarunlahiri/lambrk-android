package com.lambrk.android.core.push

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Shader
import android.graphics.Typeface
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.Person
import androidx.core.app.RemoteInput
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import coil3.SingletonImageLoader
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.allowHardware
import coil3.toBitmap
import com.lambrk.android.MainActivity
import com.lambrk.android.R
import com.lambrk.android.data.remote.absoluteUrl
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Draws pushes as notifications. A chat is one conversation-style notification that grows with each
 * message; other news is one per post or person, listing what has happened there.
 * Call [show] off the main thread: it fetches pictures.
 */
object Notifications {
    const val ACTION_REPLY = "com.lambrk.android.notification.REPLY"
    const val ACTION_READ = "com.lambrk.android.notification.READ"
    const val ACTION_MUTE = "com.lambrk.android.notification.MUTE"
    const val KEY_REPLY = "reply"
    const val MUTE_HOURS = 8

    private const val MESSAGES = "messages"
    private const val ACTIVITY = "activity"
    private const val LINES = "lambrk.lines"
    private const val PICTURE_PX = 192

    /** What an action needs to know travels with it. */
    private val CARRIED = listOf("userId", "conversationId", "postId", "commentId", "notificationId", "type")

    fun chatId(conversationId: String) = conversationId.hashCode()

    fun show(context: Context, data: Map<String, String>) {
        val conversationId = data["conversationId"]?.ifBlank { null }
        // A chat message, or being named in one; both belong to the chat's notification.
        if (conversationId != null && data["text"] != null) chat(context, conversationId, data)
        else activity(context, data)
    }

    private fun channel(context: Context, id: String, name: String, importance: Int) {
        if (Build.VERSION.SDK_INT >= 26) {
            context.getSystemService(NotificationManager::class.java)
                .createNotificationChannel(NotificationChannel(id, name, importance))
        }
    }

    // ─── Updates ───

    /** Tapping it opens the download page. */
    fun update(context: Context, versionName: String, url: String) {
        channel(context, "updates", "App updates", NotificationManager.IMPORTANCE_DEFAULT)
        val open = android.app.PendingIntent.getActivity(
            context, 0, android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(url)),
            android.app.PendingIntent.FLAG_IMMUTABLE or android.app.PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val notification = androidx.core.app.NotificationCompat.Builder(context, "updates")
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("Update available")
            .setContentText("Lambrk $versionName is ready. Tap to update.")
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        // The permission is checked by the caller.
        runCatching { androidx.core.app.NotificationManagerCompat.from(context).notify("app-update".hashCode(), notification) }
    }

    // ─── Chats ───

    private fun chat(context: Context, conversationId: String, data: Map<String, String>) {
        channel(context, MESSAGES, "Messages", NotificationManager.IMPORTANCE_HIGH)
        val id = chatId(conversationId)
        val group = data["isGroup"] == "true"
        val senderName = data["senderName"].orEmpty()
        val face = picture(context, data["senderAvatar"], senderName)
        val sender = Person.Builder()
            .setName(senderName)
            .setKey(data["senderUsername"])
            .setIcon(IconCompat.createWithBitmap(face))
            .build()
        val title = if (group) data["groupTitle"].orEmpty() else senderName
        val icon = if (group) picture(context, data["groupIcon"], title) else face

        // The messages already shown for this chat stay above the new one.
        val style = current(context, id)?.let { NotificationCompat.MessagingStyle.extractMessagingStyleFromNotification(it) }
            ?: NotificationCompat.MessagingStyle(Person.Builder().setName("You").setKey("me").build())
        style.setGroupConversation(group)
        style.setConversationTitle(title.takeIf { group })
        val text = data["text"].orEmpty()
        val shown = if (data["type"] == "group_mention") "Mentioned you: $text" else text
        style.addMessage(shown, data["sentAt"]?.toLongOrNull() ?: System.currentTimeMillis(), sender)

        // A shortcut is what lets Android treat it as a conversation and show the picture large.
        runCatching {
            ShortcutManagerCompat.pushDynamicShortcut(
                context,
                ShortcutInfoCompat.Builder(context, conversationId)
                    .setShortLabel(title.ifBlank { "Chat" })
                    .setLongLived(true)
                    .setIcon(IconCompat.createWithBitmap(icon))
                    .setIntent(PushNavigation.fill(Intent(context, MainActivity::class.java).setAction(Intent.ACTION_VIEW), data))
                    .build(),
            )
        }

        val reply = RemoteInput.Builder(KEY_REPLY).setLabel("Reply").setChoices(suggestions(text, data["suggestions"])).build()
        val builder = NotificationCompat.Builder(context, MESSAGES)
            .setSmallIcon(R.drawable.ic_notification)
            .setStyle(style)
            .setShortcutId(conversationId)
            .setLargeIcon(icon)
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(open(context, id, data))
            .addAction(
                NotificationCompat.Action.Builder(
                    R.drawable.ic_notification,
                    "Reply",
                    action(context, ACTION_REPLY, id, data, mutable = true)
                )
                    .addRemoteInput(reply)
                    // Only the suggestions below (AI-written, in the message's language): none from the phone mixed in.
                    .setAllowGeneratedReplies(false)
                    .setSemanticAction(NotificationCompat.Action.SEMANTIC_ACTION_REPLY)
                    .setShowsUserInterface(false)
                    .build(),
            )
            .addAction(button(context, "Mark as read", ACTION_READ, NotificationCompat.Action.SEMANTIC_ACTION_MARK_AS_READ, id, data))
            .addAction(button(context, "Mute ${MUTE_HOURS}h", ACTION_MUTE, NotificationCompat.Action.SEMANTIC_ACTION_MUTE, id, data))
        post(context, id, builder)
    }

    /** Adds the person's own reply under the chat, or says that it didn't go. */
    fun replied(context: Context, conversationId: String, text: String, sent: Boolean) {
        val id = chatId(conversationId)
        val shown = current(context, id) ?: return
        val style = NotificationCompat.MessagingStyle.extractMessagingStyleFromNotification(shown) ?: return
        // A null sender means the person themself.
        style.addMessage(if (sent) text else "Couldn't send. Open the chat to try again.", System.currentTimeMillis(), null as Person?)
        val builder = NotificationCompat.Builder(context, shown).setStyle(style).setOnlyAlertOnce(true).clearActions()
        // Answered: the reply buttons (AI or basic) were for the message just replied to, so they go. A new message brings new ones.
        for (i in 0 until NotificationCompat.getActionCount(shown)) {
            val action = NotificationCompat.getAction(shown, i) ?: continue
            if (action.remoteInputs.isNullOrEmpty()) {
                builder.addAction(action)
            } else {
                builder.addAction(
                    NotificationCompat.Action.Builder(action.iconCompat, action.title, action.actionIntent)
                        .addRemoteInput(RemoteInput.Builder(KEY_REPLY).setLabel("Reply").build())
                        .setAllowGeneratedReplies(false)
                        .setSemanticAction(action.semanticAction)
                        .setShowsUserInterface(action.showsUserInterface)
                        .build(),
                )
            }
        }
        post(context, id, builder)
    }

    /**
     * Three short replies to tap instead of typing. The server asks its AI for them in the message's own language and
     * sends them along ([fromServer], a JSON array); without them the words are matched against simple rules.
     */
    private fun suggestions(text: String, fromServer: String? = null): Array<CharSequence> {
        runCatching {
            val array = org.json.JSONArray(fromServer ?: return@runCatching)
            val list = (0 until array.length()).map { array.optString(it).trim() }.filter { it.isNotEmpty() }.take(3)
            if (list.isNotEmpty()) return list.map { it as CharSequence }.toTypedArray()
        }
        return keywordSuggestions(text)
    }

    fun keywordSuggestions(text: String): Array<CharSequence> {
        val t = text.trim().lowercase()
        fun has(vararg words: String) = words.any { Regex("\\b${Regex.escape(it)}\\b").containsMatchIn(t) }
        val replies: List<String> = when {
            t.isEmpty() -> listOf("Sure", "Okay", "Thanks!")
            has("mentioned you") -> listOf("On it", "Thanks for the tag", "Looking now")
            has("congrats", "congratulations", "won", "promoted", "passed", "got the job") -> listOf(
                "Thank you!",
                "Thanks so much!",
                "Means a lot"
            )

            has("sorry", "apologies", "my bad") -> listOf("No worries", "It's okay", "All good")
            has("thanks", "thank you", "thx", "appreciate") -> listOf("You're welcome!", "Anytime", "No problem")
            has("hi", "hello", "hey", "hii", "yo") && t.length < 25 -> listOf("Hey!", "Hi, what's up?", "Hello!")
            has("good morning") -> listOf("Good morning!", "Morning!", "Hey, good morning")
            has("good night", "gn") -> listOf("Good night", "Sleep well", "Night!")
            has("bye", "see you", "ttyl", "cya") -> listOf("Bye!", "See you!", "Talk later")
            has("where") && t.endsWith("?") -> listOf("On my way", "Let me check", "I'll send the location")
            has("when", "what time") && t.endsWith("?") -> listOf("Not sure yet", "Let me check", "I'll let you know")
            has("call", "free", "available", "busy") && t.endsWith("?") -> listOf("Yes, I'm free", "Give me 5 minutes", "Can't right now")
            has("how are you", "how r u", "how are u", "what's up", "whats up", "wassup", "sup") -> listOf(
                "Doing good, you?",
                "All good!",
                "Not much, you?"
            )

            has(
                "did you",
                "do you",
                "are you",
                "can you",
                "could you",
                "will you",
                "would you",
                "have you",
                "is it",
                "is that"
            ) && t.endsWith("?") ->
                listOf("Yes", "No", "Let me check")

            t.endsWith("?") -> listOf("Yes", "No", "Not sure")
            has("lol", "haha", "hahaha", "lmao", "funny") || t.contains("😂") || t.contains("🤣") -> listOf(
                "That's funny",
                "Haha, true",
                "Same"
            )

            has("love", "miss you") || t.contains("❤") || t.contains("😍") -> listOf("Love it", "Love you too", "Aww")
            has("please", "pls", "plz", "urgent", "asap", "need") -> listOf("On it", "Will do", "Give me a bit")
            has("ok", "okay", "sure", "alright", "fine", "done", "sent", "got it") -> listOf("Sounds good", "Great!", "Perfect")
            has("photo", "pic", "picture", "video", "check this", "look at") || t.startsWith("http") -> listOf(
                "Nice!",
                "Looks great",
                "Will check it out"
            )

            has("meet", "tomorrow", "tonight", "today", "later", "plan") -> listOf("Sounds good", "What time?", "Works for me")
            has("sad", "tired", "sick", "upset", "bad day", "stressed") -> listOf(
                "Hope you feel better",
                "I'm here for you",
                "Want to talk?"
            )

            t.length > 120 -> listOf("Got it, thanks", "Will read properly", "Let me think")
            else -> listOf("Sure", "Okay", "Got it")
        }
        return replies.map { it as CharSequence }.toTypedArray()
    }

    // ─── Everything else ───

    private fun activity(context: Context, data: Map<String, String>) {
        channel(context, ACTIVITY, "Activity", NotificationManager.IMPORTANCE_DEFAULT)
        // News about one post, or from one person, gathers in one place.
        val about = data["postId"]?.ifBlank { null } ?: data["conversationId"]?.ifBlank { null }
        ?: data["actorUsername"]?.ifBlank { null } ?: data["body"].orEmpty()
        val id = "activity:$about".hashCode()
        val preview = data["preview"].orEmpty()
        val line = data["body"].orEmpty() + if (preview.isBlank()) "" else ": “$preview”"
        val lines = (current(context, id)?.extras?.getStringArrayList(LINES).orEmpty() + line).takeLast(6)
        val title = data["context"]?.ifBlank { null } ?: data["title"] ?: context.getString(R.string.app_name)
        val name = data["actorName"]?.ifBlank { null } ?: title
        val image = data["image"]?.ifBlank { null }?.let { load(context, it, 1024) }

        val style = when {
            lines.size > 1 -> NotificationCompat.InboxStyle().also { inbox -> lines.forEach { inbox.addLine(it) } }
            image != null -> NotificationCompat.BigPictureStyle().bigPicture(image).setSummaryText(line)
            else -> NotificationCompat.BigTextStyle().bigText(line)
        }
        val builder = NotificationCompat.Builder(context, ACTIVITY)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(line)
            .setLargeIcon(picture(context, data["actorAvatar"], name))
            .setStyle(style)
            .setAutoCancel(true)
            .setContentIntent(open(context, id, data))
        builder.extras.putStringArrayList(LINES, ArrayList(lines))

        if (data["notificationId"] != null) {
            // Comments and replies can be answered without opening the app.
            if (data["type"] in listOf("post_comment", "comment_reply", "comment_mention") && !data["postId"].isNullOrBlank()) {
                builder.addAction(
                    NotificationCompat.Action.Builder(
                        R.drawable.ic_notification,
                        "Reply",
                        action(context, ACTION_REPLY, id, data, mutable = true)
                    )
                        .addRemoteInput(RemoteInput.Builder(KEY_REPLY).setLabel("Reply").setChoices(suggestions(preview)).build())
                        .setAllowGeneratedReplies(true)
                        .setShowsUserInterface(false)
                        .build(),
                )
            }
            builder.addAction(
                button(
                    context,
                    "Mark as read",
                    ACTION_READ,
                    NotificationCompat.Action.SEMANTIC_ACTION_MARK_AS_READ,
                    id,
                    data
                )
            )
        }
        post(context, id, builder)
    }

    // ─── Parts ───

    private fun current(context: Context, id: Int) =
        NotificationManagerCompat.from(context).activeNotifications.firstOrNull { it.id == id }?.notification

    private fun post(context: Context, id: Int, builder: NotificationCompat.Builder) {
        // The permission was checked when the push arrived; it can still be withdrawn since.
        try {
            NotificationManagerCompat.from(context).notify(id, builder.build())
        } catch (_: SecurityException) {
        }
    }

    private fun open(context: Context, id: Int, data: Map<String, String>): PendingIntent = PendingIntent.getActivity(
        context, id,
        PushNavigation.fill(Intent(context, MainActivity::class.java), data)
            .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    private fun action(context: Context, action: String, id: Int, data: Map<String, String>, mutable: Boolean = false): PendingIntent {
        val intent = Intent(context, NotificationActionReceiver::class.java)
            .setAction(action)
            // Tells one notification's button from another's.
            .setData(Uri.parse("lambrk-notification://$id"))
            .putExtra("id", id)
        CARRIED.forEach { intent.putExtra(it, data[it]) }
        // A reply is written into the intent, so that one has to be changeable.
        val change = if (!mutable) PendingIntent.FLAG_IMMUTABLE else if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0
        return PendingIntent.getBroadcast(context, id, intent, PendingIntent.FLAG_UPDATE_CURRENT or change)
    }

    private fun button(context: Context, label: String, action: String, meaning: Int, id: Int, data: Map<String, String>) =
        NotificationCompat.Action.Builder(R.drawable.ic_notification, label, action(context, action, id, data))
            .setSemanticAction(meaning)
            .setShowsUserInterface(false)
            .build()

    private fun load(context: Context, path: String, size: Int): Bitmap? = runCatching {
        val url = absoluteUrl(path) ?: return null
        runBlocking {
            withTimeoutOrNull(4_000) {
                val request = ImageRequest.Builder(context).data(url).size(size).allowHardware(false).build()
                (SingletonImageLoader.get(context).execute(request) as? SuccessResult)?.image?.toBitmap()
            }
        }
    }.getOrNull()

    /** A round photo, or the initials on a disc where there's no photo, as in the app. */
    private fun picture(context: Context, path: String?, name: String): Bitmap {
        val photo = path?.ifBlank { null }?.let { load(context, it, PICTURE_PX) }
        val round = Bitmap.createBitmap(PICTURE_PX, PICTURE_PX, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(round)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        val half = PICTURE_PX / 2f
        if (photo != null) {
            // Cropped to a square from the middle, then drawn through a circle.
            val side = minOf(photo.width, photo.height)
            val square = Bitmap.createBitmap(photo, (photo.width - side) / 2, (photo.height - side) / 2, side, side)
            val scaled = Bitmap.createScaledBitmap(square, PICTURE_PX, PICTURE_PX, true)
            paint.shader = BitmapShader(scaled, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
            canvas.drawCircle(half, half, half, paint)
        } else {
            paint.color = 0xFF262626.toInt()
            canvas.drawCircle(half, half, half, paint)
            paint.color = 0xFFFFFFFF.toInt()
            paint.textAlign = Paint.Align.CENTER
            paint.textSize = PICTURE_PX * 0.36f
            paint.typeface = Typeface.DEFAULT_BOLD
            val words = name.split(' ', '_', '.').filter { it.isNotBlank() }
            val initials = if (words.size > 1) "${words[0].first()}${words[1].first()}" else words.firstOrNull()?.take(2) ?: "?"
            canvas.drawText(initials.uppercase(), half, half - (paint.ascent() + paint.descent()) / 2, paint)
        }
        return round
    }
}

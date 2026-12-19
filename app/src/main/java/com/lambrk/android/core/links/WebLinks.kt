package com.lambrk.android.core.links

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** What a lambrk.com link points to. */
sealed interface WebTarget {
    /** By id or short share code; the post page takes either. */
    data class Post(val idOrCode: String) : WebTarget
    data class Profile(val username: String) : WebTarget
}

/**
 * Takes a lambrk.com link that Android opened in the app to the right screen. The manifest can't tell a
 * username from a page of the website, so anything that isn't a post or a profile is sent back to the browser.
 */
object WebLinks {
    private val CODE = Regex("[A-Za-z0-9]{4}-[A-Za-z0-9]{4}")
    private val USERNAME = Regex("[A-Za-z0-9_]{3,30}")

    /** The website's own pages; the server refuses these as usernames. */
    private val PAGES = setOf(
        "accounts", "admin", "bookmarks", "community", "compass", "compose", "discover", "docs", "drafts", "explore",
        "files", "hot", "lambrk", "login", "loopmix", "messages", "notifications", "post", "profile", "recover",
        "register", "search", "settings", "setup", "splitease", "stories", "stride", "user",
    )

    private val _target = MutableStateFlow<WebTarget?>(null)
    val target: StateFlow<WebTarget?> = _target.asStateFlow()

    fun parse(segments: List<String>): WebTarget? {
        val first = segments.getOrNull(0) ?: return null
        val second = segments.getOrNull(1)
        return when {
            segments.size == 2 && first == "post" -> WebTarget.Post(second!!)
            segments.size == 2 && first == "user" -> WebTarget.Profile(second!!)
            segments.size != 1 -> null
            CODE.matches(first) -> WebTarget.Post(first)
            USERNAME.matches(first) && first.lowercase() !in PAGES -> WebTarget.Profile(first)
            else -> null
        }
    }

    /** Returns the link when the app has a screen for it. */
    fun open(context: Context, intent: Intent?): String? {
        if (intent?.action != Intent.ACTION_VIEW) return null
        val link = intent.data?.takeIf { it.scheme == "https" && it.host in setOf("lambrk.com", "www.lambrk.com") } ?: return null
        val found = parse(link.pathSegments)
        if (found == null) {
            openInBrowser(context, link)
            return null
        }
        _target.value = found
        return link.toString()
    }

    fun done() {
        _target.value = null
    }

    private fun openInBrowser(context: Context, link: Uri) {
        // Named explicitly: a plain VIEW of this address would come straight back here.
        val browser = context.packageManager
            .resolveActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://example.com")), 0)
            ?.activityInfo?.packageName
            ?.takeIf { it != context.packageName && it != "android" } ?: return
        try {
            context.startActivity(Intent(Intent.ACTION_VIEW, link).setPackage(browser))
        } catch (_: ActivityNotFoundException) {
            // No browser to hand it to.
        }
    }
}

package com.lambrk.android.ui.components

import android.text.SpannableString
import android.text.style.URLSpan
import android.text.util.Linkify
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.lambrk.android.ui.theme.Lambrk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private data class Found(val start: Int, val end: Int, val url: String)

/** Web addresses, emails and phone numbers; with [addresses] also street addresses, which is the slow part. */
@Suppress("DEPRECATION")
private fun findLinks(text: String, addresses: Boolean): List<Found> {
    val spannable = SpannableString(text)
    var mask = Linkify.WEB_URLS or Linkify.EMAIL_ADDRESSES or Linkify.PHONE_NUMBERS
    if (addresses) mask = mask or Linkify.MAP_ADDRESSES
    Linkify.addLinks(spannable, mask)
    return spannable.getSpans(0, spannable.length, URLSpan::class.java).map {
        Found(spannable.getSpanStart(it), spannable.getSpanEnd(it), it.url)
    }
}

/** An address has a house number and, nearly always, a comma; anything else isn't worth asking the (slow) address finder. */
private fun maybeAddress(text: String) = text.length >= 15 && text.any { it.isDigit() } && ',' in text

/**
 * [base] with every link, email, phone number and street address in it made tappable: they open the browser, the mail
 * app, the dialer and the maps app. Street addresses are found off the main thread and appear a moment later.
 */
@Composable
fun linkified(base: AnnotatedString, linkColor: Color): AnnotatedString {
    val text = base.text
    val quick = remember(text) { findLinks(text, addresses = false) }
    val withAddresses by produceState<List<Found>?>(null, text) {
        value = if (maybeAddress(text)) withContext(Dispatchers.Default) {
            runCatching {
                findLinks(
                    text,
                    addresses = true
                )
            }.getOrNull()
        } else null
    }
    val uriHandler = LocalUriHandler.current
    val links = withAddresses ?: quick
    return remember(base, links, linkColor) {
        if (links.isEmpty()) base
        else buildAnnotatedString {
            append(base)
            val taken = base.getLinkAnnotations(0, base.length).map { it.start until it.end }
            val style = TextLinkStyles(SpanStyle(color = linkColor, textDecoration = TextDecoration.Underline))
            links.forEach { f ->
                // A tapped @name keeps its own action.
                if (taken.none { f.start < it.last + 1 && it.first < f.end }) {
                    addLink(LinkAnnotation.Clickable(f.url, style) { runCatching { uriHandler.openUri(f.url) } }, f.start, f.end)
                }
            }
        }
    }
}

/**
 * Text that stops after [collapsedLines] with "Read more", and shows everything with "Read less" when tapped.
 * With [linkColor] its links, emails, phone numbers and addresses are tappable. [collapsible] = false shows it all.
 */
@Composable
fun ExpandableText(
    text: AnnotatedString,
    modifier: Modifier = Modifier,
    style: TextStyle = MaterialTheme.typography.bodyLarge,
    color: Color = Color.Unspecified,
    collapsedLines: Int = 10,
    collapsible: Boolean = true,
    linkColor: Color? = null,
) {
    var expanded by remember(text.text) { mutableStateOf(false) }
    var overflows by remember(text.text) { mutableStateOf(false) }
    val shown = if (linkColor != null) linkified(text, linkColor) else text
    Column(modifier) {
        Text(
            shown, style = style, color = color,
            maxLines = if (!collapsible || expanded) Int.MAX_VALUE else collapsedLines,
            overflow = TextOverflow.Ellipsis,
            onTextLayout = { if (!expanded) overflows = it.hasVisualOverflow },
        )
        if (collapsible && (overflows || expanded)) {
            Text(
                if (expanded) "Read less" else "Read more",
                style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold,
                color = if (color == Color.Unspecified) Lambrk.colors.accent else color.copy(alpha = 0.75f),
                modifier = Modifier.padding(top = 4.dp).clickable { expanded = !expanded },
            )
        }
    }
}

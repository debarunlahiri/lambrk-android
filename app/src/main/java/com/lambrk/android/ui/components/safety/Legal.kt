package com.lambrk.android.ui.components.safety

import android.annotation.SuppressLint
import android.content.ActivityNotFoundException
import android.content.Intent
import android.graphics.Bitmap
import android.view.ContextThemeWrapper
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.tween
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import com.lambrk.android.core.config.AppConfig
import com.lambrk.android.ui.components.ErrorState
import com.lambrk.android.ui.components.LambrkTopBar
import com.lambrk.android.ui.components.LoadingState
import com.lambrk.android.ui.theme.Lambrk
import java.util.Locale

/** The rules and policies. They live on the website, so there is one copy to keep up to date. */
enum class LegalPage(val title: String, private val path: String) {
    PRIVACY("Privacy policy", "lambrk/privacy-policy"),
    TERMS("Terms of use", "lambrk/terms"),
    GUIDELINES("Community guidelines", "lambrk/community-guidelines"),
    CHILD_SAFETY("Child safety standards", "lambrk/child-safety");

    val url: String get() = "${AppConfig.WEB_BASE_URL}/$path"
}

/** One page over whatever is on screen, the sign-up sheet included. It slides in from the side and back out. */
@Composable
fun LegalDialog(page: LegalPage, onClose: () -> Unit) {
    val shown = remember { MutableTransitionState(false).apply { targetState = true } }
    val close = { shown.targetState = false }
    // Removed only once it has slid out.
    LaunchedEffect(shown.isIdle, shown.currentState) { if (shown.isIdle && !shown.currentState && !shown.targetState) onClose() }
    Dialog(onDismissRequest = close, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        val view = LocalView.current
        val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f
        SideEffect {
            val window = (view.parent as? DialogWindowProvider)?.window ?: return@SideEffect
            // The slide is the only animation: no window fade or dimming on top of it.
            window.setWindowAnimations(0)
            window.setDimAmount(0f)
            // The dialog has its own window, so its bar icons need telling which theme this is.
            WindowCompat.getInsetsController(window, view).apply {
                isAppearanceLightStatusBars = !dark
                isAppearanceLightNavigationBars = !dark
            }
        }
        AnimatedVisibility(shown, enter = slideInHorizontally(tween(300)) { it }, exit = slideOutHorizontally(tween(250)) { it }) {
            Surface(Modifier.fillMaxSize()) {
                Column {
                    LambrkTopBar(page.title, onBack = close)
                    WebPage(page.url, Modifier.weight(1f).fillMaxWidth())
                }
            }
        }
    }
}

private fun Color.css() = String.format(Locale.US, "#%06X", 0xFFFFFF and toArgb())

/** A page of our own site. Anything leading elsewhere, an email address included, opens outside the app. */
@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun WebPage(url: String, modifier: Modifier) {
    var loading by remember { mutableStateOf(true) }
    var failed by remember { mutableStateOf(false) }
    var web by remember { mutableStateOf<WebView?>(null) }
    var canGoBack by remember { mutableStateOf(false) }
    BackHandler(enabled = canGoBack) { web?.goBack() }
    // The site would follow the phone's theme; these make it follow the one chosen in the app.
    val c = Lambrk.colors
    val dark = c.background.luminance() < 0.5f
    val theme = if (dark) "dark" else "light"
    val paint = "(function(){var r=document.documentElement;r.dataset.theme='$theme';r.style.colorScheme='$theme';" +
        listOf(
            "background" to c.background, "foreground" to c.foreground, "card" to c.card,
            "surface" to c.surface, "border" to c.border, "muted" to c.muted,
        ).joinToString("") { (name, color) -> "r.style.setProperty('--$name','${color.css()}');" } +
        "})()"
    Box(modifier) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { context ->
                // The WebView takes "light or dark" from its context's theme, which is always light for the activity.
                val base = if (dark) android.R.style.Theme_Material_NoActionBar else android.R.style.Theme_Material_Light_NoActionBar
                WebView(ContextThemeWrapper(context, base)).apply {
                    setBackgroundColor(c.background.toArgb())
                    // The site's pages need it; only our own site is ever loaded here.
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
                    settings.allowFileAccess = false
                    settings.allowContentAccess = false
                    webViewClient = object : WebViewClient() {
                        override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                            val target = request.url
                            val host = target.host.orEmpty()
                            val ours = target.scheme == "https" && (host == "lambrk.com" || host == "www.lambrk.com")
                            if (ours) return false
                            try {
                                view.context.startActivity(Intent(Intent.ACTION_VIEW, target))
                            } catch (_: ActivityNotFoundException) {
                                // Nothing on this phone can open it.
                            }
                            return true
                        }

                        override fun onPageStarted(view: WebView, url: String?, favicon: Bitmap?) {
                            loading = true
                            failed = false
                        }

                        override fun onPageFinished(view: WebView, url: String?) {
                            view.evaluateJavascript(paint, null)
                            loading = false
                            canGoBack = view.canGoBack()
                        }

                        override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) {
                            if (request.isForMainFrame) failed = true
                        }

                        // A missing page or a server fault would otherwise show the site's own error page.
                        override fun onReceivedHttpError(view: WebView, request: WebResourceRequest, errorResponse: WebResourceResponse) {
                            if (request.isForMainFrame) failed = true
                        }
                    }
                    loadUrl(url)
                    web = this
                }
            },
            onRelease = { it.destroy() },
        )
        if (loading || failed) {
            Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background), contentAlignment = Alignment.Center) {
                if (failed) {
                    ErrorState(
                        "We couldn't load this page. Check your connection and try again.",
                        onRetry = { failed = false; web?.reload() })
                } else {
                    LoadingState()
                }
            }
        }
    }
}

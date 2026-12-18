package com.lambrk.android.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lambrk.android.ui.theme.Lambrk

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LambrkTopBar(
    title: String,
    onBack: (() -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {},
) {
    TopAppBar(
        title = { Text(title, style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        navigationIcon = {
            if (onBack != null) IconButton(onClick = onBack) { Icon(Fa.Back, "Back") }
        },
        actions = actions,
        colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
    )
}

/** Big heading: "Your **Feed**" (second word bold). */
@Composable
fun PageHeader(plain: String, highlighted: String, subtitle: String? = null, modifier: Modifier = Modifier) {
    Column(modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
        Row {
            Text("$plain ", style = MaterialTheme.typography.headlineMedium)
            BrandText(highlighted, style = MaterialTheme.typography.headlineMedium)
        }
        if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = Lambrk.colors.muted)
    }
}

@Composable
fun BrandText(text: String, style: androidx.compose.ui.text.TextStyle) {
    Text(text, style = style, color = Lambrk.colors.foreground, fontWeight = FontWeight.ExtraBold)
}

@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(
        text.uppercase(), style = MaterialTheme.typography.labelMedium, color = Lambrk.colors.muted,
        letterSpacing = 1.sp, modifier = modifier.padding(horizontal = 16.dp, vertical = 8.dp),
    )
}

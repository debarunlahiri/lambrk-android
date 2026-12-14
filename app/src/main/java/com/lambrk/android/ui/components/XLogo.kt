package com.lambrk.android.ui.components

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

/** The X (formerly Twitter) logo; the Font Awesome set used here predates it. Tinted by [androidx.compose.material3.Icon]. */
val XLogo: ImageVector by lazy {
    ImageVector.Builder(name = "XLogo", defaultWidth = 20.dp, defaultHeight = 20.dp, viewportWidth = 24f, viewportHeight = 24f)
        .addPath(
            pathData = addPathNodes(
                "M18.901 1.153h3.68l-8.04 9.19L24 22.846h-7.406l-5.8-7.584-6.638 7.584H0.474l8.6-9.83L0 1.154h7.594l5.243 6.932Z" +
                    "M17.61 20.644h2.039L6.486 3.24H4.298Z",
            ),
            fill = SolidColor(Color.Black),
        )
        .build()
}

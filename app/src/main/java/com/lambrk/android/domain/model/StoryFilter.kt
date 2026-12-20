package com.lambrk.android.domain.model

/** [rgb] is a row-major 3x3 matrix, so the same numbers work for photo previews, photo export and video. */
enum class StoryFilter(val label: String, val rgb: FloatArray) {
    ORIGINAL("Original", floatArrayOf(1f, 0f, 0f, 0f, 1f, 0f, 0f, 0f, 1f)),
    MONO("Mono", floatArrayOf(0.213f, 0.715f, 0.072f, 0.213f, 0.715f, 0.072f, 0.213f, 0.715f, 0.072f)),
    SEPIA("Sepia", floatArrayOf(0.393f, 0.769f, 0.189f, 0.349f, 0.686f, 0.168f, 0.272f, 0.534f, 0.131f)),
    WARM("Warm", floatArrayOf(1.12f, 0f, 0f, 0f, 1.02f, 0f, 0f, 0f, 0.86f)),
    COOL("Cool", floatArrayOf(0.88f, 0f, 0f, 0f, 1.0f, 0f, 0f, 0f, 1.15f)),
    VIVID("Vivid", floatArrayOf(1.276f, -0.25f, -0.026f, -0.074f, 1.1f, -0.026f, -0.074f, -0.25f, 1.324f)),
    NOIR("Noir", floatArrayOf(0.266f, 0.894f, 0.09f, 0.266f, 0.894f, 0.09f, 0.266f, 0.894f, 0.09f)),
    SILVER("Silver", floatArrayOf(0.209f, 0.701f, 0.071f, 0.217f, 0.729f, 0.073f, 0.239f, 0.801f, 0.081f)),
    FADE("Fade", floatArrayOf(0.726f, 0.303f, 0.031f, 0.089f, 0.921f, 0.03f, 0.087f, 0.292f, 0.641f)),
    VINTAGE("Vintage", floatArrayOf(0.856f, 0.24f, 0.024f, 0.064f, 0.914f, 0.022f, 0.051f, 0.172f, 0.577f)),
    GOLDEN("Golden", floatArrayOf(1.319f, -0.127f, -0.013f, -0.034f, 1.095f, -0.011f, -0.026f, -0.088f, 0.934f)),
    ROSE("Rose", floatArrayOf(1.12f, 0.0f, 0.0f, 0.0f, 0.95f, 0.0f, 0.0f, 0.0f, 1.04f)),
    FOREST("Forest", floatArrayOf(0.935f, -0.032f, -0.003f, -0.012f, 1.116f, -0.004f, -0.01f, -0.033f, 0.963f)),
    ARCTIC("Arctic", floatArrayOf(0.723f, 0.161f, 0.016f, 0.055f, 0.966f, 0.019f, 0.063f, 0.211f, 0.906f)),
    POP("Pop", floatArrayOf(1.472f, -0.429f, -0.043f, -0.128f, 1.171f, -0.043f, -0.128f, -0.429f, 1.557f)),
    BRIGHT("Bright", floatArrayOf(1.16f, 0.0f, 0.0f, 0.0f, 1.16f, 0.0f, 0.0f, 0.0f, 1.16f)),
    MOODY("Moody", floatArrayOf(0.691f, 0.117f, 0.012f, 0.035f, 0.773f, 0.012f, 0.037f, 0.126f, 0.717f));

    /** 4x5 matrix for android.graphics and Compose. */
    fun colorMatrix(): FloatArray = floatArrayOf(
        rgb[0], rgb[1], rgb[2], 0f, 0f,
        rgb[3], rgb[4], rgb[5], 0f, 0f,
        rgb[6], rgb[7], rgb[8], 0f, 0f,
        0f, 0f, 0f, 1f, 0f,
    )

    /** Column-major 4x4 matrix for Media3. */
    fun glMatrix(): FloatArray = FloatArray(16).also { out ->
        for (row in 0..2) for (col in 0..2) out[col * 4 + row] = rgb[row * 3 + col]
        out[15] = 1f
    }
}

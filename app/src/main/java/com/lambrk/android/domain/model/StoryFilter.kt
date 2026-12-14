package com.lambrk.android.domain.model

/** [rgb] is a row-major 3x3 matrix, so the same numbers work for photo previews, photo export and video. */
enum class StoryFilter(val label: String, val rgb: FloatArray) {
    ORIGINAL("Original", floatArrayOf(1f, 0f, 0f, 0f, 1f, 0f, 0f, 0f, 1f)),
    MONO("Mono", floatArrayOf(0.213f, 0.715f, 0.072f, 0.213f, 0.715f, 0.072f, 0.213f, 0.715f, 0.072f)),
    SEPIA("Sepia", floatArrayOf(0.393f, 0.769f, 0.189f, 0.349f, 0.686f, 0.168f, 0.272f, 0.534f, 0.131f)),
    WARM("Warm", floatArrayOf(1.12f, 0f, 0f, 0f, 1.02f, 0f, 0f, 0f, 0.86f)),
    COOL("Cool", floatArrayOf(0.88f, 0f, 0f, 0f, 1.0f, 0f, 0f, 0f, 1.15f)),
    VIVID("Vivid", floatArrayOf(1.276f, -0.25f, -0.026f, -0.074f, 1.1f, -0.026f, -0.074f, -0.25f, 1.324f));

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

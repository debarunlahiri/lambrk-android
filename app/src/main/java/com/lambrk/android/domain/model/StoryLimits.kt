package com.lambrk.android.domain.model

/** Story limits. The server enforces the video length and daily count too. */
object StoryLimits {
    const val MAX_VIDEO_SECONDS = 120

    /** Cameras stop a moment after the limit, so allow half a second extra. */
    const val MAX_VIDEO_MS = MAX_VIDEO_SECONDS * 1000L + 500
    const val MAX_MEGABYTES = 100
    const val MAX_BYTES = MAX_MEGABYTES * 1024L * 1024

    /** Stories last 24 hours, so this is also the most you can add in a day. */
    const val MAX_ACTIVE = 10

    const val SUMMARY = "Videos up to ${MAX_VIDEO_SECONDS / 60} minutes · $MAX_ACTIVE stories a day"
}

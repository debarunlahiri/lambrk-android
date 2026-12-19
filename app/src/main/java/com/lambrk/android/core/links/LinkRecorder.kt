package com.lambrk.android.core.links

import com.lambrk.android.core.common.safeCall
import com.lambrk.android.core.network.api.LinkApi
import com.lambrk.android.core.network.api.LinkEventRequest
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

/** Keeps a record of share links being shared and opened. Losing one is not worth telling anyone about. */
@Singleton
class LinkRecorder @Inject constructor(private val api: LinkApi) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    fun shared(link: String, channel: String) = send("SHARE", link, channel)

    fun opened(link: String) = send("OPEN", link, null)

    private fun send(kind: String, link: String, channel: String?) {
        scope.launch { safeCall { api.record(LinkEventRequest(kind, link, channel, "android")) } }
    }
}

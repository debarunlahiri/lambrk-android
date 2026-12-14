package com.lambrk.android.core.push

import com.google.firebase.messaging.FirebaseMessaging
import com.lambrk.android.core.common.await
import com.lambrk.android.core.datastore.SessionManager
import com.lambrk.android.core.network.api.NotificationApi
import com.lambrk.android.core.network.dto.NodeDeviceRequest
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.distinctUntilChangedBy
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import javax.inject.Inject
import javax.inject.Singleton

/** Tells the server which phone belongs to the signed-in account. Failures are retried at the next launch. */
@Singleton
class PushRegistrar @Inject constructor(
    private val api: NotificationApi,
    private val session: SessionManager,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    fun start() {
        scope.launch {
            session.session
                .distinctUntilChangedBy { it?.user?.id }
                .collect { if (it != null) register() }
        }
    }

    /** Also called when Firebase issues this phone a new token. */
    fun register(token: String? = null) {
        scope.launch {
            if (session.storedUserId() == null) return@launch
            runCatching { api.registerDevice(NodeDeviceRequest(token ?: FirebaseMessaging.getInstance().token.await())) }
        }
    }

    /** Call before signing out. Gives up quickly so signing out never hangs on a bad network. */
    suspend fun unregister() {
        withTimeoutOrNull(4_000) {
            runCatching { api.unregisterDevice(NodeDeviceRequest(FirebaseMessaging.getInstance().token.await())) }
        }
    }
}

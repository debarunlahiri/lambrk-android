package com.lambrk.android.core.crash

import com.lambrk.android.core.network.api.CrashApi
import com.lambrk.android.domain.repository.AuthRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import retrofit2.HttpException
import javax.inject.Inject
import javax.inject.Singleton

/** Sends the reports [CrashReporter] saved, and tells it who is signed in. */
@Singleton
class CrashUploader @Inject constructor(private val api: CrashApi, private val auth: AuthRepository) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    fun start() {
        scope.launch { auth.currentUser.collect { CrashReporter.userId = it?.id } }
        scope.launch {
            // With the stored sign-in read, the report goes up as that account.
            auth.isReady.first { it }
            for (file in CrashReporter.pending()) {
                val report = runCatching { Json.decodeFromString<CrashReport>(file.readText()) }.getOrNull()
                if (report == null) {
                    file.delete()
                    continue
                }
                val sent = runCatching { api.send(report) }
                // A report the server will never accept is dropped; anything else waits for next time.
                val rejected = (sent.exceptionOrNull() as? HttpException)?.code() in listOf(400, 413)
                if (sent.isSuccess || rejected) file.delete() else break
            }
        }
    }
}

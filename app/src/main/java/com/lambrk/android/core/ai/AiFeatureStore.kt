package com.lambrk.android.core.ai

import com.lambrk.android.domain.model.AiFeatures
import com.lambrk.android.domain.repository.AuthRepository
import com.lambrk.android.domain.repository.MessageRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Which AI features the signed-in person has switched on. Everything is on until the server says otherwise, so
 * a slow or failed load never hides a feature. Reloaded when the signed-in account changes.
 */
@Singleton
class AiFeatureStore @Inject constructor(
    private val messages: MessageRepository,
    auth: AuthRepository,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _flags = MutableStateFlow(AiFeatures())
    val flags: StateFlow<AiFeatures> = _flags.asStateFlow()

    init {
        scope.launch {
            auth.currentUser.map { it?.id }.distinctUntilChanged().collect { id ->
                _flags.value = AiFeatures()
                if (id != null) messages.aiUsage().onSuccess { _flags.value = it.features }
            }
        }
    }

    /** The settings screen calls this after loading or changing the switches. */
    fun set(features: AiFeatures) {
        _flags.value = features
    }
}

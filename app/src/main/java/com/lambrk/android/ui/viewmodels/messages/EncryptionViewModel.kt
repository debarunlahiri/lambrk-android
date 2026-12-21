package com.lambrk.android.ui.viewmodels.messages

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import com.lambrk.android.core.common.toAppException
import com.lambrk.android.core.crypto.E2eeCrypto
import com.lambrk.android.core.crypto.E2eeManager
import com.lambrk.android.core.datastore.SessionManager
import com.lambrk.android.core.network.api.E2eeChatDto
import com.lambrk.android.ui.components.*
import com.lambrk.android.ui.navigation.ChatEncryptionRoute
import com.lambrk.android.ui.viewmodels.shared.*
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** One other person in the chat, as far as encryption goes. */
data class Peer(val userId: String, val name: String, val publicKey: String?, val code: String?, val changed: Boolean)

data class EncryptionState(
    val loading: Boolean = true,
    val encrypted: Boolean = false,
    /** What the switch is set to; it takes effect once everyone has a key. */
    val wanted: Boolean = false,
    /** This phone holds the key the server knows for me. */
    val ready: Boolean = false,
    /** The server has a key for me, so another phone or install set one up. */
    val hasServerKey: Boolean = false,
    val hasBackup: Boolean = false,
    val peers: List<Peer> = emptyList(),
    val busy: Boolean = false,
    val error: String? = null,
)

@HiltViewModel
class EncryptionViewModel @Inject constructor(
    savedState: SavedStateHandle,
    private val manager: E2eeManager,
    private val session: SessionManager,
) : ViewModel() {
    private val conversationId = savedState.toRoute<ChatEncryptionRoute>().conversationId
    private val _state = MutableStateFlow(EncryptionState())
    val state = _state.asStateFlow()

    /** Does [work], then reads everything again. */
    fun run(work: suspend () -> Unit) {
        if (_state.value.busy) return
        _state.update { it.copy(busy = true, error = null) }
        viewModelScope.launch {
            try {
                // Stretching a PIN takes a moment; not on the screen's thread.
                withContext(Dispatchers.Default) { work() }
                reload()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(loading = false, busy = false, error = e.toAppException().message) }
            }
        }
    }

    init {
        run {}
    }

    private suspend fun reload() {
        // Setting up when the app started may not have got through; without a key there is no code to show.
        manager.ensureKey()
        val chat: E2eeChatDto = manager.chat(conversationId)
        val server = manager.serverKey()
        val mine = manager.myPublicKey()
        val changed = manager.noteKeys(chat)
        val me = session.currentUser?.id
        _state.update {
            EncryptionState(
                loading = false,
                encrypted = chat.encrypted,
                wanted = chat.wanted,
                ready = mine != null && mine == server.publicKey,
                hasServerKey = server.publicKey != null,
                hasBackup = server.backup != null,
                peers = chat.members.filter { m -> m.userId != me }.map { m ->
                    Peer(
                        m.userId,
                        m.name,
                        m.publicKey,
                        if (mine != null && m.publicKey != null) E2eeCrypto.safetyCode(mine, m.publicKey) else null,
                        m.userId in changed
                    )
                },
            )
        }
    }

    /** Looks again without a spinner, so a code appears as soon as the other person's phone has a key. */
    suspend fun refresh() {
        if (_state.value.busy || _state.value.loading) return
        try {
            withContext(Dispatchers.Default) { reload() }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // The next look will do.
        }
    }

    fun create(pin: String?) = run { manager.create(pin) }
    fun restore(pin: String) = run { manager.restore(pin) }
    fun setBackup(pin: String?) = run { manager.setBackup(pin) }
    fun setEncrypted(on: Boolean) = run { manager.setEncrypted(conversationId, on) }
    fun dismissChange(peer: Peer) = run { manager.dismissChange(peer.userId) }
}

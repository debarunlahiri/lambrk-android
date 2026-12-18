package com.lambrk.android.data.repository

import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.GoogleAuthProvider
import com.lambrk.android.core.common.AppException
import com.lambrk.android.core.common.await
import com.lambrk.android.core.common.safeCall
import com.lambrk.android.core.database.LambrkDatabase
import com.lambrk.android.core.datastore.AccountStore
import com.lambrk.android.core.datastore.StoredAccount
import com.lambrk.android.core.network.RefreshResult
import com.lambrk.android.core.network.TokenService
import com.lambrk.android.core.push.PushRegistrar
import com.lambrk.android.core.datastore.SessionManager
import com.lambrk.android.core.network.api.AuthApi
import com.lambrk.android.core.network.dto.*
import com.lambrk.android.data.mapper.toDomain
import com.lambrk.android.data.remote.toLegacy
import com.lambrk.android.domain.model.AccountSetup
import com.lambrk.android.domain.model.CodeSent
import com.lambrk.android.domain.model.EmailVerification
import com.lambrk.android.domain.model.SavedAccount
import com.lambrk.android.domain.model.UsernameCheck
import com.lambrk.android.domain.model.User
import com.lambrk.android.domain.repository.AuthRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AuthRepositoryImpl @Inject constructor(
    private val authApi: AuthApi,
    private val session: SessionManager,
    private val db: LambrkDatabase,
    private val firebaseAuth: FirebaseAuth,
    private val accounts: AccountStore,
    private val tokenService: TokenService,
    private val push: PushRegistrar,
) : AuthRepository {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    override val currentUser: StateFlow<User?> =
        session.session.map { it?.user?.toDomain() }.stateIn(scope, SharingStarted.Eagerly, null)

    override val isReady: StateFlow<Boolean> = session.loaded

    private val _emailStatus = MutableStateFlow<EmailVerification?>(null)
    override val emailStatus: StateFlow<EmailVerification?> = _emailStatus.asStateFlow()

    private fun NodeEmailVerificationDto.toDomain() = EmailVerification(verified, email, daysLeft)

    private val _pendingSetup = MutableStateFlow<AccountSetup?>(null)
    override val pendingSetup: StateFlow<AccountSetup?> = _pendingSetup.asStateFlow()

    /** Generated password from signup, used once to set the user's chosen password. */
    private var generatedPassword: String? = null

    override val savedAccounts: StateFlow<List<SavedAccount>> =
        accounts.accounts.map { it.toDomain() }.stateIn(scope, SharingStarted.Eagerly, accounts.accounts.value.toDomain())

    override val savePrompt: Flow<User?> =
        combine(session.session, accounts.accounts, accounts.declined) { active, saved, declined ->
            active?.user?.takeIf { user -> user.id !in declined && saved.none { it.user.id == user.id } }?.toDomain()
        }.distinctUntilChanged()

    override fun saveCurrentAccount() {
        val active = session.session.value ?: return
        accounts.save(StoredAccount(active.user, active.accessToken, active.refreshToken))
    }

    override fun declineSaveAccount() {
        session.currentUser?.let { accounts.setDeclined(it.id, true) }
    }

    override suspend fun switchAccount(userId: String) = safeCall {
        if (session.currentUser?.id == userId) return@safeCall session.currentUser!!.toDomain()
        val target = accounts.find(userId)
        val refresh = target?.refreshToken ?: throw AppException(EXPIRED)
        // Refresh first, so a dead login never replaces the working one.
        val tokens = when (val result = withContext(Dispatchers.IO) { tokenService.refresh(refresh) }) {
            is RefreshResult.Success -> result.tokens
            RefreshResult.Rejected -> {
                accounts.expire(userId)
                throw AppException(EXPIRED)
            }
            RefreshResult.Unreachable -> throw AppException("Couldn't switch accounts. Check your connection and try again.")
        }
        // Refresh tokens rotate: store the new one before anything else can fail.
        accounts.update(userId) { it.copy(accessToken = tokens.accessToken, refreshToken = tokens.refreshToken) }
        signIn(AuthResponseDto(accessToken = tokens.accessToken, refreshToken = tokens.refreshToken, expiresIn = 15 * 60, user = target.user))
        target.user.toDomain()
    }

    override suspend fun removeAccount(userId: String) {
        val account = accounts.find(userId) ?: return
        accounts.remove(userId)
        accounts.setDeclined(userId, true)
        val refresh = account.refreshToken
        // The active session shares these tokens, so only revoke logins that aren't in use.
        if (refresh != null && session.currentUser?.id != userId) {
            withContext(Dispatchers.IO) { tokenService.revoke(account.accessToken, refresh) }
        }
    }

    /** Makes [auth] the active session, clearing whatever the previous account left behind. */
    private suspend fun signIn(auth: AuthResponseDto) {
        val previous = session.session.value
        if (previous?.user?.id != auth.user.id) {
            _emailStatus.value = null
            finishSetup()
            // A login that wasn't saved can't be returned to, so don't leave it valid.
            if (previous != null && accounts.find(previous.user.id) == null) {
                withContext(Dispatchers.IO) { tokenService.revoke(previous.accessToken, previous.refreshToken) }
            }
            firebaseAuth.signOut()
            // Signing out already cleared the cache; clearing again here would empty the feed on screen.
            if (previous != null) withContext(Dispatchers.IO) { db.clearAllTables() }
        }
        session.save(auth)
    }

    private fun List<StoredAccount>.toDomain() = map { SavedAccount(it.user.toDomain(), needsSignIn = it.refreshToken == null) }

    override suspend fun login(identifier: String, password: String) = safeCall {
        val res = authApi.login(NodeLoginRequest(identifier.trim(), password)).require()
        signIn(res.toLegacy())
        _emailStatus.value = (res.emailVerification ?: res.user.emailVerification)?.toDomain()
        res.user.toLegacy().toDomain()
    }

    /**
     * Accounts need an email now: the server emails a code and the account is usable once it is entered
     * ([verifyEmail]). The server no longer generates a password or recovery key.
     */
    override suspend fun register(username: String, email: String, password: String, displayName: String) = safeCall {
        val sent = authApi.register(
            NodeRegisterRequest(username.trim(), email.trim(), password, displayName.trim().ifBlank { null }),
        ).require()
        CodeSent(sent.email)
    }

    override suspend fun verifyEmail(identifier: String, code: String) = safeCall {
        val res = authApi.verifyEmail(NodeVerifyRequest(identifier.trim(), code.trim())).require()
        val user = res.user
        if (res.accessToken != null && res.refreshToken != null && user != null) {
            signIn(AuthResponseDto(accessToken = res.accessToken, refreshToken = res.refreshToken, expiresIn = 15 * 60, user = user.toLegacy()))
            _emailStatus.value = EmailVerification(verified = true, email = user.email, daysLeft = null)
            true
        } else false
    }

    override suspend fun resendCode(identifier: String) = safeCall {
        CodeSent(authApi.resendCode(NodeResendRequest(identifier.trim())).require().email)
    }

    override suspend fun addEmail(identifier: String, password: String, email: String) = safeCall {
        CodeSent(authApi.addEmail(NodeAddEmailRequest(identifier.trim(), password, email.trim())).require().email)
    }

    override suspend fun requestEmailCode(email: String?) = safeCall {
        CodeSent(authApi.requestEmailCode(NodeEmailCodeRequest(email?.trim()?.ifBlank { null })).require().email)
    }

    override suspend fun confirmEmailCode(code: String) = safeCall {
        val user = authApi.confirmEmailCode(NodeEmailConfirmRequest(code.trim())).require().user
        _emailStatus.value = (user.emailVerification ?: NodeEmailVerificationDto(verified = true, email = user.email)).toDomain()
        session.updateUser(user.toLegacy())
    }

    override suspend fun checkUsername(username: String) = safeCall {
        authApi.usernameAvailable(username.trim()).require().let { UsernameCheck(it.available, it.message, it.suggestion) }
    }

    /**
     * [idToken] (Google) comes from Credential Manager. It is exchanged for a Firebase session,
     * and the Firebase ID token is what the backend verifies (Firebase Admin, POST /api/auth/google).
     */
    override suspend fun signInWithGoogle(idToken: String) = safeCall {
        val credential = GoogleAuthProvider.getCredential(idToken, null)
        val firebaseUser = firebaseAuth.signInWithCredential(credential).await().user
            ?: throw AppException("Google sign-in failed")
        val firebaseIdToken = firebaseUser.getIdToken(true).await().token
            ?: throw AppException("Couldn't get a Firebase token")
        val res = authApi.google(NodeGoogleRequest(firebaseIdToken)).require()
        signIn(res.toLegacy())
        // Google accounts have no recovery key or password to set up, so there is no setup screen.
        res.user.toLegacy().toDomain()
    }

    override suspend fun changeUsernamePassword(currentPassword: String?, newPassword: String) = safeCall {
        val current = currentPassword ?: generatedPassword ?: throw AppException("Enter your current password")
        authApi.changePassword(NodeChangePasswordRequest(current, newPassword))
        generatedPassword = null
    }

    override fun finishSetup() {
        _pendingSetup.value = null
        generatedPassword = null
    }

    override suspend fun refreshMe() = safeCall {
        val node = authApi.profile().require().user
        node.emailVerification?.let { _emailStatus.value = it.toDomain() }
        val me = node.toLegacy()
        session.updateUser(me)
        me.toDomain()
    }

    override suspend fun logout(forget: Boolean) {
        val id = session.currentUser?.id
        // While still signed in: this phone should stop getting the account's notifications.
        push.unregister()
        // Revoking would also kill the saved copy, so a saved login is only signed out locally.
        if (forget || id == null || accounts.find(id) == null) {
            runCatching { authApi.logout(NodeLogoutRequest(session.refreshToken)) }
            if (id != null) accounts.remove(id)
        }
        firebaseAuth.signOut()
        finishSetup()
        _emailStatus.value = null
        session.clear()
        withContext(Dispatchers.IO) { db.clearAllTables() }
    }

    private companion object {
        const val EXPIRED = "That saved login has expired. Sign in again."
    }
}

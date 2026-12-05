package com.teamterra.stockbridge.feature.debug

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.teamterra.stockbridge.core.data.outbox.Outbox
import com.teamterra.stockbridge.core.data.realtime.RealtimeRepository
import com.teamterra.stockbridge.core.data.session.SessionRepository
import com.teamterra.stockbridge.core.data.settings.AppSettings
import com.teamterra.stockbridge.core.data.settings.EnvironmentId
import com.teamterra.stockbridge.core.data.settings.SettingsRepository
import com.teamterra.stockbridge.core.model.api.EventOut
import com.teamterra.stockbridge.core.network.auth.StoredSession
import com.teamterra.stockbridge.core.network.http.ApiError
import com.teamterra.stockbridge.core.network.http.ApiResult
import com.teamterra.stockbridge.core.network.realtime.StreamState
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** What the demo sign-in is doing. */
sealed interface SignInStep {
    data object EnterPhone : SignInStep

    data class EnterCode(val phone: String, val simulated: Boolean, val baseUrl: String) : SignInStep

    data object Working : SignInStep

    data class Failed(val error: ApiError) : SignInStep
}

@HiltViewModel
class DebugViewModel
@Inject
constructor(
    private val settingsRepository: SettingsRepository,
    private val sessions: SessionRepository,
    private val realtime: RealtimeRepository,
    outbox: Outbox
) : ViewModel() {
    private val stop = SharingStarted.WhileSubscribed(STOP_MS)
    val settings: StateFlow<AppSettings?> = settingsRepository.settings.stateIn(viewModelScope, stop, null)
    val session: StateFlow<StoredSession?> = sessions.session.stateIn(viewModelScope, stop, null)
    val stream: StateFlow<StreamState> = realtime.state
    val events: StateFlow<List<EventOut>> = realtime.log.events
    val pending: StateFlow<Int> = outbox.pendingCount.stateIn(viewModelScope, stop, 0)

    private val step = MutableStateFlow<SignInStep>(SignInStep.EnterPhone)
    val signIn: StateFlow<SignInStep> = step.asStateFlow()

    // A server switch is a session change: a session from the old server ends, and the stream reopens.
    fun setEnvironment(id: EnvironmentId) = launchThenReconnect {
        settingsRepository.setEnvironment(id)
        sessions.endIfNotFrom(settingsRepository.baseUrl())
        step.value = SignInStep.EnterPhone
    }

    fun setLocalUrl(url: String) = launchThenReconnect {
        settingsRepository.setLocalUrl(url)
        sessions.endIfNotFrom(settingsRepository.baseUrl())
        step.value = SignInStep.EnterPhone
    }

    fun setDemoMode(on: Boolean) = viewModelScope.launch { settingsRepository.setDemoMode(on) }

    fun requestCode(phone: String) {
        step.value = SignInStep.Working
        viewModelScope.launch {
            val server = sessions.signInServer()
            step.value =
                when (val r = sessions.requestOtp(phone.trim(), server)) {
                    is ApiResult.Ok -> SignInStep.EnterCode(phone.trim(), r.value.simulated, server)
                    is ApiResult.Failure -> SignInStep.Failed(r.error)
                }
        }
    }

    fun verify(request: SignInStep.EnterCode, code: String) {
        step.value = SignInStep.Working
        viewModelScope.launch {
            step.value =
                when (val r = sessions.verifyOtp(request.phone, code.trim(), request.baseUrl)) {
                    is ApiResult.Ok -> SignInStep.EnterPhone.also { reconnect() }
                    is ApiResult.Failure -> SignInStep.Failed(r.error)
                }
        }
    }

    fun signOut() = launchThenReconnect { sessions.signOut() }

    fun backToPhone() {
        step.value = SignInStep.EnterPhone
    }

    fun reconnect() {
        realtime.stop()
        realtime.start()
    }

    fun clearLog() = realtime.log.clear()

    private fun launchThenReconnect(block: suspend () -> Unit) = viewModelScope.launch {
        block()
        reconnect()
    }

    private companion object {
        const val STOP_MS = 5_000L
    }
}

package com.teamterra.stockbridge.feature.route.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.teamterra.stockbridge.core.data.network.NetworkMonitor
import com.teamterra.stockbridge.core.data.outbox.OutboxState
import com.teamterra.stockbridge.core.data.realtime.RealtimeRepository
import com.teamterra.stockbridge.core.data.session.Sessions
import com.teamterra.stockbridge.core.network.http.ApiResult
import com.teamterra.stockbridge.core.network.realtime.StopReason
import com.teamterra.stockbridge.core.network.realtime.StreamState
import com.teamterra.stockbridge.feature.onboarding.SIGN_IN_CODE
import com.teamterra.stockbridge.feature.onboarding.SignInError
import com.teamterra.stockbridge.feature.onboarding.SignInPhase
import com.teamterra.stockbridge.feature.onboarding.SignInUi
import com.teamterra.stockbridge.feature.onboarding.normalisePhone
import com.teamterra.stockbridge.feature.onboarding.toSignIn
import com.teamterra.stockbridge.feature.route.data.RouteApi
import com.teamterra.stockbridge.feature.route.data.RouteRepository
import com.teamterra.stockbridge.feature.route.data.RouteState
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** What the route screens draw: the day, which visit is picked on the map, and the connection. */
data class RouteUi(
    val route: RouteState = RouteState(),
    val selectedKey: String? = null,
    val stream: StreamState = StreamState.Idle,
    val online: Boolean = true,
    val refreshing: Boolean = false,
    /** This route's writes still in the outbox, and those the server refused (for the day-end check). */
    val outboxWaiting: Int = 0,
    val outboxFailed: Int = 0,
    /** Stops whose count is saved on this phone and not sent yet: no code to ask for, and no second count. */
    val queuedStops: Set<String> = emptySet()
) {
    /** The visit the map and the sheet focus: the one picked, else the stop to go to now. */
    val focusKey: String? get() = selectedKey?.takeIf { k -> route.day?.visit(k) != null } ?: route.day?.current?.key
}

/** One view model for Today, the map and list, and a stop: they read the same day from [RouteRepository]. */
@HiltViewModel
class RouteViewModel
@Inject
constructor(
    private val repo: RouteRepository,
    private val sessions: Sessions,
    realtime: RealtimeRepository,
    network: NetworkMonitor
) : ViewModel() {
    private val selected = MutableStateFlow<String?>(null)
    private val refreshing = MutableStateFlow(false)

    val ui: StateFlow<RouteUi> =
        combine(combineUi(repo.state, selected, realtime.state, network.isOnline, refreshing), repo.outboxRows()) { ui, rows ->
            ui.copy(
                outboxWaiting = rows.count { it.state == OutboxState.Pending },
                outboxFailed = rows.count { it.state == OutboxState.Failed || it.state == OutboxState.Rejected },
                queuedStops = rows.filter { it.state == OutboxState.Pending }.mapNotNull { RouteApi.stopOfCountPath(it.path) }.toSet()
            )
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_MS), RouteUi())

    init {
        // The server shut the stream for this route (the driver was taken off it): drop the day here and on the
        // phone, then read once more; the server answers 404 unless the route is still this driver's.
        viewModelScope.launch {
            realtime.state
                .map { it is StreamState.Stopped && it.reason == StopReason.NoAccess }
                .distinctUntilChanged()
                .filter { it }
                .collect {
                    repo.forgetDay()
                    repo.refresh()
                }
        }
    }

    /** Pick a visit from the list or a pin on the map; the other follows. Tapping the picked one again lets go. */
    fun select(key: String?) {
        selected.update { if (it == key) null else key }
    }

    fun retry() {
        if (refreshing.value) return
        refreshing.value = true
        viewModelScope.launch {
            try {
                repo.refresh()
            } finally {
                refreshing.value = false
            }
        }
    }

    fun changeSeen() = repo.changeSeen()

    fun signOut() {
        viewModelScope.launch { sessions.signOut() }
    }

    companion object {
        private const val STOP_MS = 5_000L

        fun combineUi(
            route: Flow<RouteState>,
            selected: Flow<String?>,
            stream: Flow<StreamState>,
            online: Flow<Boolean>,
            refreshing: Flow<Boolean>
        ): Flow<RouteUi> = combine(route, selected, stream, online, refreshing) { r, s, st, on, busy -> RouteUi(r, s, st, on, busy) }
    }
}

/** Phone + OTP sign-in for the delivery partner (Simulated OTP in demo mode). */
@HiltViewModel
class DeliverySignInViewModel
@Inject
constructor(private val sessions: Sessions) : ViewModel() {
    private val state = MutableStateFlow(SignInUi())
    val ui: StateFlow<SignInUi> = state.asStateFlow()

    fun requestCode(rawPhone: String) {
        val phone = normalisePhone(rawPhone) ?: return fail(SignInError.Phone)
        state.update { it.copy(phase = SignInPhase.Sending, error = null) }
        viewModelScope.launch {
            val server = sessions.signInServer()
            when (val r = sessions.requestOtp(phone, server)) {
                is ApiResult.Ok -> state.update { it.copy(phase = SignInPhase.EnterCode(phone, r.value.simulated, server)) }
                is ApiResult.Failure -> fail(r.error.toSignIn(), SignInPhase.EnterPhone)
            }
        }
    }

    fun verifyCode(code: String) {
        val request = state.value.phase as? SignInPhase.EnterCode ?: return
        if (!SIGN_IN_CODE.matches(code.trim())) return fail(SignInError.Code)
        state.update { it.copy(phase = SignInPhase.Verifying(request), error = null) }
        viewModelScope.launch {
            when (val r = sessions.verifyOtp(request.phone, code.trim(), request.baseUrl)) {
                // The session flow moves the app on.
                is ApiResult.Ok -> state.value = SignInUi()

                is ApiResult.Failure -> fail(r.error.toSignIn(code = true), request)
            }
        }
    }

    fun changeNumber() {
        state.update { it.copy(phase = SignInPhase.EnterPhone, error = null) }
    }

    private fun fail(error: SignInError, phase: SignInPhase? = null) {
        state.update { it.copy(phase = phase ?: it.phase, error = error) }
    }
}

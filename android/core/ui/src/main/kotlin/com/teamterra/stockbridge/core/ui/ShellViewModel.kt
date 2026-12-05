package com.teamterra.stockbridge.core.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.teamterra.stockbridge.core.data.network.NetworkMonitor
import com.teamterra.stockbridge.core.data.realtime.RealtimeRepository
import com.teamterra.stockbridge.core.data.settings.AppSettings
import com.teamterra.stockbridge.core.data.settings.SettingsRepository
import com.teamterra.stockbridge.core.data.settings.ThemeMode
import com.teamterra.stockbridge.core.network.realtime.StreamState
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

/** App-wide state for the shell: settings (theme), connection, and the live stream. */
@HiltViewModel
class ShellViewModel
@Inject
constructor(
    private val settingsRepository: SettingsRepository,
    realtime: RealtimeRepository,
    networkMonitor: NetworkMonitor,
) : ViewModel() {
    val settings: StateFlow<AppSettings?> =
        settingsRepository.settings.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_MS), null)
    val stream: StateFlow<StreamState> = realtime.state
    val online: StateFlow<Boolean> = networkMonitor.isOnline.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_MS), true)

    fun setTheme(mode: ThemeMode) {
        viewModelScope.launch { settingsRepository.setTheme(mode) }
    }

    private companion object {
        const val STOP_MS = 5_000L
    }
}

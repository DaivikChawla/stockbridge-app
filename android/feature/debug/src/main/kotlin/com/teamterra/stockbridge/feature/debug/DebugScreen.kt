package com.teamterra.stockbridge.feature.debug

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.teamterra.stockbridge.core.data.settings.AppSettings
import com.teamterra.stockbridge.core.data.settings.EnvironmentId
import com.teamterra.stockbridge.core.designsystem.component.AnswerChips
import com.teamterra.stockbridge.core.designsystem.component.ButtonKind
import com.teamterra.stockbridge.core.designsystem.component.EmptyState
import com.teamterra.stockbridge.core.designsystem.component.SimulatedTag
import com.teamterra.stockbridge.core.designsystem.component.StockbridgeButton
import com.teamterra.stockbridge.core.designsystem.component.StockbridgePreviews
import com.teamterra.stockbridge.core.designsystem.theme.StockbridgeTheme
import com.teamterra.stockbridge.core.designsystem.theme.tabularFigures
import com.teamterra.stockbridge.core.model.api.EventOut
import com.teamterra.stockbridge.core.network.auth.StoredSession
import com.teamterra.stockbridge.core.network.http.ApiError
import com.teamterra.stockbridge.core.network.realtime.StreamState
import com.teamterra.stockbridge.core.ui.ConnectionStatus
import com.teamterra.stockbridge.core.ui.SbTopBar

/** The debug menu (debug and demo builds): environment, demo mode, demo sign-in, the live stream and its event log. */
@Composable
fun DebugScreen(onBack: () -> Unit, viewModel: DebugViewModel = hiltViewModel()) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val session by viewModel.session.collectAsStateWithLifecycle()
    val stream by viewModel.stream.collectAsStateWithLifecycle()
    val events by viewModel.events.collectAsStateWithLifecycle()
    val pending by viewModel.pending.collectAsStateWithLifecycle()
    val signIn by viewModel.signIn.collectAsStateWithLifecycle()
    val spacing = StockbridgeTheme.spacing

    Scaffold(topBar = { SbTopBar(stringResource(R.string.debug_title), onBack) }) { padding ->
        LazyColumn(
            // The OTP field and its button scroll above the keyboard.
            modifier = Modifier.padding(padding).consumeWindowInsets(padding).imePadding().fillMaxWidth(),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(spacing.gutter),
            verticalArrangement = Arrangement.spacedBy(spacing.m)
        ) {
            settings?.let { s ->
                item { EnvironmentSection(s, viewModel::setEnvironment, viewModel::setLocalUrl) }
                item { DemoModeSection(s.demoMode, viewModel::setDemoMode) }
            }
            item { SignInSection(session, signIn, viewModel) }
            item {
                Section(stringResource(R.string.debug_stream)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(spacing.s), verticalAlignment = Alignment.CenterVertically) {
                        ConnectionStatus(stream, online = true)
                        Text(describe(stream), style = MaterialTheme.typography.bodyMedium)
                    }
                    Text(stringResource(R.string.debug_outbox_pending, pending), style = MaterialTheme.typography.bodyMedium)
                    Row(horizontalArrangement = Arrangement.spacedBy(spacing.s)) {
                        StockbridgeButton(stringResource(R.string.debug_reconnect), viewModel::reconnect, kind = ButtonKind.Tonal)
                        StockbridgeButton(stringResource(R.string.debug_clear_log), viewModel::clearLog, kind = ButtonKind.Text)
                    }
                }
            }
            item {
                Text(
                    stringResource(R.string.debug_event_log),
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.semantics {
                        heading()
                    }
                )
            }
            if (events.isEmpty()) {
                item { EmptyState(stringResource(R.string.debug_no_events_title), stringResource(R.string.debug_no_events_body)) }
            }
            items(events, key = { it.seq.toString() + it.entityId }) { EventRow(it) }
        }
    }
}

@Composable
private fun EnvironmentSection(settings: AppSettings, onEnvironment: (EnvironmentId) -> Unit, onLocalUrl: (String) -> Unit) {
    var url by rememberSaveable(settings.localUrl) { mutableStateOf(settings.localUrl) }
    Section(stringResource(R.string.debug_environment)) {
        AnswerChips(
            options = listOf(stringResource(R.string.debug_env_local), stringResource(R.string.debug_env_azure)),
            selected = EnvironmentId.entries.indexOf(settings.environment),
            onSelect = { onEnvironment(EnvironmentId.entries[it]) }
        )
        if (!settings.azureConfigured) Text(stringResource(R.string.debug_azure_missing), style = MaterialTheme.typography.bodySmall)
        OutlinedTextField(
            value = url,
            onValueChange = { url = it },
            label = { Text(stringResource(R.string.debug_local_url)) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
            modifier = Modifier.fillMaxWidth()
        )
        StockbridgeButton(stringResource(R.string.debug_save_url), { onLocalUrl(url) }, kind = ButtonKind.Outlined)
        Text(stringResource(R.string.debug_using, settings.baseUrl), style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun DemoModeSection(on: Boolean, onChange: (Boolean) -> Unit) {
    Section(stringResource(R.string.debug_demo_mode)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(StockbridgeTheme.spacing.s)) {
            Text(
                stringResource(R.string.debug_simulated_payments),
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.weight(1f)
            )
            SimulatedTag()
            Switch(checked = on, onCheckedChange = onChange)
        }
    }
}

@Composable
private fun SignInSection(session: StoredSession?, step: SignInStep, viewModel: DebugViewModel) {
    var phone by rememberSaveable { mutableStateOf("") }
    var code by rememberSaveable { mutableStateOf("") }
    Section(stringResource(R.string.debug_sign_in)) {
        if (session != null) {
            Text(
                stringResource(R.string.debug_signed_in, session.role, session.shopIds.size, session.routeIds.size),
                style = MaterialTheme.typography.bodyMedium
            )
            if (session.simulatedOtp) SimulatedTag()
            StockbridgeButton(stringResource(R.string.debug_sign_out), viewModel::signOut, kind = ButtonKind.Outlined)
        }
        when (step) {
            is SignInStep.EnterCode -> {
                if (step.simulated) SimulatedTag()
                OutlinedTextField(
                    value = code,
                    onValueChange = { code = it },
                    label = { Text(stringResource(R.string.debug_code)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    modifier = Modifier.fillMaxWidth()
                )
                StockbridgeButton(stringResource(R.string.debug_verify), { viewModel.verify(step, code) })
            }

            else -> {
                OutlinedTextField(
                    value = phone,
                    onValueChange = { phone = it },
                    label = { Text(stringResource(R.string.debug_phone)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    modifier = Modifier.fillMaxWidth()
                )
                StockbridgeButton(
                    stringResource(R.string.debug_send_code),
                    { viewModel.requestCode(phone) },
                    enabled = step !is SignInStep.Working && phone.isNotBlank()
                )
                if (step is SignInStep.Failed) Text(describe(step.error), color = MaterialTheme.colorScheme.error)
            }
        }
    }
}

@Composable
private fun EventRow(event: EventOut) {
    Column {
        Text(
            stringResource(R.string.debug_event_line, event.seq, event.type.name, event.entity),
            style = MaterialTheme.typography.bodyMedium.tabularFigures()
        )
        Text(event.occurredAt, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        HorizontalDivider(color = StockbridgeTheme.colors.rule)
    }
}

@Composable
private fun Section(title: String, content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(StockbridgeTheme.spacing.s)) {
        Text(title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.semantics { heading() })
        content()
        HorizontalDivider(color = StockbridgeTheme.colors.rule)
    }
}

@Composable
private fun describe(state: StreamState): String = when (state) {
    StreamState.Idle -> stringResource(R.string.debug_stream_idle)
    is StreamState.Connecting -> stringResource(R.string.debug_stream_connecting, state.attempt)
    is StreamState.Syncing -> stringResource(R.string.debug_stream_syncing, state.headSeq)
    is StreamState.Live -> stringResource(R.string.debug_stream_live, state.headSeq)
    is StreamState.Waiting -> stringResource(R.string.debug_stream_waiting, state.delayMs / MS_PER_S, state.closeCode ?: 0)
    is StreamState.Stopped -> stringResource(R.string.debug_stream_stopped, state.reason.name)
}

@Composable
private fun describe(error: ApiError): String = when (error) {
    ApiError.Offline -> stringResource(R.string.debug_error_offline)
    ApiError.Timeout -> stringResource(R.string.debug_error_timeout)
    is ApiError.Unauthorized -> stringResource(R.string.debug_error_code)
    is ApiError.Http -> error.problem?.title ?: stringResource(R.string.debug_error_http, error.status)
    is ApiError.Decode, is ApiError.Unknown -> stringResource(R.string.debug_error_unknown)
}

private const val MS_PER_S = 1_000

@StockbridgePreviews
@Composable
private fun DebugSectionsPreview() {
    StockbridgeTheme {
        Column(Modifier.padding(StockbridgeTheme.spacing.gutter), verticalArrangement = Arrangement.spacedBy(StockbridgeTheme.spacing.m)) {
            EnvironmentSection(
                AppSettings(
                    environment = EnvironmentId.Local,
                    localUrl = "http://10.0.2.2:8000",
                    azureUrl = "",
                    demoMode = true,
                    theme = com.teamterra.stockbridge.core.data.settings.ThemeMode.System
                ),
                onEnvironment = {},
                onLocalUrl = {}
            )
            DemoModeSection(on = true, onChange = {})
        }
    }
}

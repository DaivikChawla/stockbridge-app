package com.teamterra.stockbridge.feature.onboarding

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.teamterra.stockbridge.core.data.consent.ConsentRepository
import com.teamterra.stockbridge.core.data.consent.ConsentState
import com.teamterra.stockbridge.core.data.onboarding.CounterMode
import com.teamterra.stockbridge.core.data.onboarding.OnboardingStore
import com.teamterra.stockbridge.core.data.onboarding.SpeechEngineChoice
import com.teamterra.stockbridge.core.data.session.Sessions
import com.teamterra.stockbridge.core.designsystem.R as DsR
import com.teamterra.stockbridge.core.designsystem.component.AnswerChips
import com.teamterra.stockbridge.core.designsystem.component.PaperChit
import com.teamterra.stockbridge.core.designsystem.component.SimulatedTag
import com.teamterra.stockbridge.core.designsystem.component.StatusTag
import com.teamterra.stockbridge.core.designsystem.component.TagTone
import com.teamterra.stockbridge.core.designsystem.theme.StockbridgeTheme
import com.teamterra.stockbridge.core.model.api.ConsentKind
import com.teamterra.stockbridge.core.model.api.Me
import com.teamterra.stockbridge.core.model.api.Role
import com.teamterra.stockbridge.core.network.http.ApiError
import com.teamterra.stockbridge.core.network.http.ApiResult
import com.teamterra.stockbridge.core.ui.Heading
import com.teamterra.stockbridge.core.ui.LinkRow
import com.teamterra.stockbridge.core.ui.rememberSpeaker
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class ShopSettingsUi(
    val me: Me? = null,
    val consents: ConsentState = ConsentState(),
    val counterMode: CounterMode = CounterMode.Manual,
    val speechEngine: SpeechEngineChoice = SpeechEngineChoice.Sarvam,
    /** The kind just turned on: its effect (microphone dialog, notification list) runs once. */
    val justGranted: ConsentKind? = null,
    val error: ApiError? = null,
    val busy: ConsentKind? = null
) {
    val isOwner: Boolean get() = me?.user?.role == Role.SHOP_OWNER

    /** The counter starts in Auto only with the owner's live microphone consent. */
    val effectiveMode: CounterMode get() = if (consents.micAllowed) counterMode else CounterMode.Manual
}

/** The shop's own settings: counter mode, the owner's consents (turn off and on, through the API), helper hand-off. */
@HiltViewModel
class ShopSettingsViewModel
@Inject
constructor(
    private val sessions: Sessions,
    private val consents: ConsentRepository,
    private val store: OnboardingStore,
    private val locale: LocaleSource
) : ViewModel() {
    private val localFlow = MutableStateFlow(ShopSettingsUi())
    private val meState = MutableStateFlow<Me?>(null)

    val state: StateFlow<ShopSettingsUi> =
        combine(localFlow, meState, consents.state, store.prefs) { l, me, c, p ->
            l.copy(me = me, consents = c, counterMode = p.counterMode, speechEngine = p.speechEngine)
        }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_MS), ShopSettingsUi())

    init {
        viewModelScope.launch {
            (sessions.me() as? ApiResult.Ok)?.value?.let { me ->
                meState.value = me
                me.shops.firstOrNull()?.let { consents.refresh(it.id) }
            }
        }
    }

    fun setCounterMode(mode: CounterMode) {
        if (mode == CounterMode.Auto && !consents.state.value.micAllowed) return
        viewModelScope.launch { store.setCounterMode(mode) }
    }

    fun setSpeechEngine(engine: SpeechEngineChoice) {
        viewModelScope.launch { store.setSpeechEngine(engine) }
    }

    fun turnOff(kind: ConsentKind) {
        val me = meState.value ?: return
        val shop = me.shops.firstOrNull() ?: return
        if (me.user.role != Role.SHOP_OWNER) return
        localFlow.value = localFlow.value.copy(busy = kind, error = null)
        viewModelScope.launch {
            when (val r = consents.revoke(kind)) {
                is ApiResult.Ok -> {
                    store.setDeclined(me.user.id, shop.id, kind, true)
                    if (kind == ConsentKind.MICROPHONE) store.setCounterMode(CounterMode.Manual)
                    localFlow.value = localFlow.value.copy(busy = null)
                }

                is ApiResult.Failure -> localFlow.value = localFlow.value.copy(busy = null, error = r.error)
            }
        }
    }

    fun turnOn(kind: ConsentKind) {
        val me = meState.value ?: return
        val shop = me.shops.firstOrNull() ?: return
        if (me.user.role != Role.SHOP_OWNER) return
        localFlow.value = localFlow.value.copy(busy = kind, error = null, justGranted = null)
        viewModelScope.launch {
            when (val r = consents.grant(shop.id, kind, locale.current())) {
                is ApiResult.Ok -> {
                    store.setDeclined(me.user.id, shop.id, kind, false)
                    localFlow.value = localFlow.value.copy(busy = null, justGranted = kind)
                }

                is ApiResult.Failure -> localFlow.value = localFlow.value.copy(busy = null, error = r.error)
            }
        }
    }

    fun grantHandled() {
        localFlow.value = localFlow.value.copy(justGranted = null)
    }

    fun signOut() {
        viewModelScope.launch {
            consents.clear()
            sessions.signOut()
        }
    }

    private companion object {
        const val STOP_MS = 5_000L
    }
}

/** The shop app's sections inside Settings. Turning a consent on opens its full page ([onAskConsent]). */
@Composable
fun ColumnScope.ShopSettingsSections(vm: ShopSettingsViewModel, onOpenAbout: () -> Unit, onAskConsent: (ConsentKind) -> Unit) {
    val ui by vm.state.collectAsStateWithLifecycle()
    ShopSettingsContent(
        ui,
        vm::setCounterMode,
        vm::turnOff,
        onAskConsent,
        signOutForHelper = vm::signOut,
        signOut = vm::signOut,
        onOpenAbout = onOpenAbout,
        onEngine = vm::setSpeechEngine
    )
}

/**
 * Turning a consent back on from Settings: the owner reads the same page as in onboarding, and the grant is saved
 * against that text. Android's microphone dialog or notification list opens only after the save.
 */
@Composable
fun ConsentAgainScreen(kind: ConsentKind, vm: ShopSettingsViewModel, onDone: () -> Unit) {
    val ui by vm.state.collectAsStateWithLifecycle()
    val (speaker, _) = rememberSpeaker()
    val phase =
        when {
            ui.busy == kind -> ConsentPhase.Saving
            ui.justGranted == kind -> ConsentPhase.Granted
            ui.error != null -> ConsentPhase.Failed(ui.error!!)
            else -> ConsentPhase.Asking
        }
    CompositionLocalProvider(LocalConsentEffects provides rememberConsentEffects()) {
        ConsentScreen(
            Step.Consent(kind, 1, 1, assisted = false, phase = phase),
            distributorName = ui.me?.distributor?.name.orEmpty(),
            onYes = { vm.turnOn(kind) },
            onNo = onDone,
            onNext = {
                vm.grantHandled()
                onDone()
            },
            speaker = speaker,
            languageTag = com.teamterra.stockbridge.core.ui.AppLanguage.current().tag
        )
    }
}

@Composable
fun ColumnScope.ShopSettingsContent(
    ui: ShopSettingsUi,
    onMode: (CounterMode) -> Unit,
    onTurnOff: (ConsentKind) -> Unit,
    onTurnOn: (ConsentKind) -> Unit,
    signOutForHelper: () -> Unit,
    signOut: () -> Unit,
    onOpenAbout: () -> Unit,
    onEngine: (SpeechEngineChoice) -> Unit = {}
) {
    val spacing = StockbridgeTheme.spacing
    Heading(stringResource(R.string.ob_set_counter))
    AnswerChips(
        options = listOf(stringResource(R.string.ob_set_auto), stringResource(R.string.ob_set_manual)),
        selected = if (ui.effectiveMode == CounterMode.Auto) 0 else 1,
        onSelect = { onMode(if (it == 0) CounterMode.Auto else CounterMode.Manual) },
        modifier = Modifier.testTag("counter-mode")
    )
    if (!ui.consents.micAllowed) {
        StatusTag(
            stringResource(R.string.ob_set_auto_needs_mic),
            TagTone.Neutral,
            DsR.drawable.sb_ic_info,
            Modifier.testTag("auto-needs-mic")
        )
    }
    if (ui.effectiveMode == CounterMode.Auto) {
        // Which engine hears the counter (prompt 20). The phone's own is free; Sarvam sends speech to our server.
        Text(stringResource(R.string.ob_set_engine), style = MaterialTheme.typography.titleSmall)
        AnswerChips(
            options = listOf(stringResource(R.string.ob_set_engine_device), stringResource(R.string.ob_set_engine_sarvam)),
            selected = if (ui.speechEngine == SpeechEngineChoice.Device) 0 else 1,
            onSelect = { onEngine(if (it == 0) SpeechEngineChoice.Device else SpeechEngineChoice.Sarvam) },
            modifier = Modifier.testTag("speech-engine")
        )
    }

    Heading(stringResource(R.string.ob_set_consent))
    if (!ui.isOwner && ui.me != null) Text(stringResource(R.string.ob_owner_only), style = MaterialTheme.typography.bodyMedium)
    Column(verticalArrangement = Arrangement.spacedBy(spacing.s)) {
        ConsentOrder.forEach { kind ->
            ConsentRow(
                kind,
                ui.consents.live[kind],
                canChange = ui.isOwner && ui.busy == null && ui.consents.loaded,
                onTurnOff = { onTurnOff(kind) },
                onTurnOn = { onTurnOn(kind) },
                withdrawing = kind in ui.consents.withdrawing
            )
        }
    }
    ui.error?.let { ErrorLine(apiErrorText(it)) }

    HorizontalDivider(color = StockbridgeTheme.colors.rule)
    Column(verticalArrangement = Arrangement.spacedBy(spacing.xs)) {
        LinkRow(stringResource(R.string.ob_set_helper), signOutForHelper)
        Text(
            stringResource(R.string.ob_set_helper_body),
            style = MaterialTheme.typography.bodySmall,
            color = StockbridgeTheme.colors.inkSoft
        )
    }
    LinkRow(stringResource(R.string.ob_set_about), onOpenAbout)
    ui.me?.let { me ->
        Text(
            stringResource(R.string.ob_set_signed_in, me.user.name, me.user.phone),
            style = MaterialTheme.typography.bodySmall,
            color = StockbridgeTheme.colors.inkSoft
        )
    }
    LinkRow(stringResource(R.string.ob_sign_out), signOut)
}

/** About, with every simulated part of the prototype listed (AGENTS.md section 5). */
@Composable
fun AboutContent() {
    val spacing = StockbridgeTheme.spacing
    Column(verticalArrangement = Arrangement.spacedBy(spacing.m)) {
        Text(stringResource(R.string.ob_about_body), style = MaterialTheme.typography.bodyLarge)
        PaperChit {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    stringResource(R.string.ob_about_sim_title),
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f)
                )
                SimulatedTag()
            }
            Spacer(Modifier.size(spacing.s))
            listOf(
                R.string.ob_sim_otp,
                R.string.ob_sim_upi,
                R.string.ob_sim_photo,
                R.string.ob_sim_tally,
                R.string.ob_sim_whatsapp,
                R.string.ob_sim_answers,
                R.string.ob_sim_reset
            )
                .forEach { res ->
                    Row(Modifier, verticalAlignment = Alignment.Top) {
                        Icon(
                            painterResource(DsR.drawable.sb_ic_science),
                            contentDescription = null,
                            modifier = Modifier.size(spacing.l + spacing.xs)
                        )
                        Spacer(Modifier.width(spacing.s))
                        Text(stringResource(res), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                    }
                    Spacer(Modifier.size(spacing.xs))
                }
        }
        Text(stringResource(R.string.ob_synthetic), style = MaterialTheme.typography.bodyMedium, color = StockbridgeTheme.colors.inkSoft)
    }
}

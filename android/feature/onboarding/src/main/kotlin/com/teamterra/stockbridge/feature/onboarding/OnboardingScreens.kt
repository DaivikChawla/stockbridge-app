@file:OptIn(ExperimentalSharedTransitionApi::class)

package com.teamterra.stockbridge.feature.onboarding

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import com.teamterra.stockbridge.core.data.consent.ConsentRecord
import com.teamterra.stockbridge.core.data.consent.ConsentState
import com.teamterra.stockbridge.core.designsystem.R as DsR
import com.teamterra.stockbridge.core.designsystem.component.LoadingState
import com.teamterra.stockbridge.core.designsystem.component.PaperChit
import com.teamterra.stockbridge.core.designsystem.component.RedHand
import com.teamterra.stockbridge.core.designsystem.component.RubberStamp
import com.teamterra.stockbridge.core.designsystem.component.SimulatedTag
import com.teamterra.stockbridge.core.designsystem.component.StampTone
import com.teamterra.stockbridge.core.designsystem.component.StatusTag
import com.teamterra.stockbridge.core.designsystem.component.TagTone
import com.teamterra.stockbridge.core.designsystem.component.paperFieldColors
import com.teamterra.stockbridge.core.designsystem.theme.StockbridgeTheme
import com.teamterra.stockbridge.core.designsystem.theme.animatedSelectionShape
import com.teamterra.stockbridge.core.model.api.ConsentKind
import com.teamterra.stockbridge.core.network.http.ApiError
import com.teamterra.stockbridge.core.ui.SilentSpeaker
import com.teamterra.stockbridge.core.ui.Speaker
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** The two scopes a shared element needs; null in previews and tests. */
class SharedScopes(val transition: SharedTransitionScope, val visibility: AnimatedVisibilityScope)

/** The language word stays on its page: nothing flies between pages (task 32c, ADR-039). */
@Composable
@Suppress("UnusedParameter") // kept for its callers: the word no longer flies between pages (ADR-039)
fun Modifier.sharedLanguage(scopes: SharedScopes?, tag: String): Modifier = this

/** English or Hindi, each written in its own script so either reader finds theirs. */
data class LanguageOption(val tag: String, val word: Int, val hint: Int, val spoken: Int)

val LanguageOptions =
    listOf(
        LanguageOption("en", R.string.ob_lang_english, R.string.ob_lang_english_hint, R.string.ob_lang_spoken_en),
        LanguageOption("hi", R.string.ob_lang_hindi, R.string.ob_lang_hindi_hint, R.string.ob_lang_spoken_hi)
    )

// ---------------------------------------------------------------- language

@Composable
fun LanguageScreen(selected: String?, onChoose: (String) -> Unit, speaker: Speaker, speakerReady: Boolean, scopes: SharedScopes? = null) {
    val spacing = StockbridgeTheme.spacing
    val spoken = LanguageOptions.map { it.tag to stringResource(it.spoken) }
    // The page reads itself out once, in both languages, as soon as the voice engine is ready.
    var spokenOnce by rememberSaveable { mutableStateOfFalse() }
    LaunchedEffect(speakerReady) {
        if (speakerReady && !spokenOnce) {
            spokenOnce = true
            spoken.forEachIndexed { i, (tag, text) -> speaker.speak(text, tag, queue = i > 0) }
        }
    }
    OnboardingPage {
        PageTitle(stringResource(R.string.ob_lang_title))
        Text(
            stringResource(R.string.ob_lang_title_other),
            style = MaterialTheme.typography.headlineSmall,
            color = StockbridgeTheme.colors.inkSoft
        )
        Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(spacing.m)) {
            LanguageOptions.forEach { option ->
                val isSelected = option.tag == selected
                val word = stringResource(option.word)
                Surface(
                    selected = isSelected,
                    onClick = { onChoose(option.tag) },
                    shape = animatedSelectionShape(isSelected, height = spacing.xxxl * 2),
                    color = if (isSelected) MaterialTheme.colorScheme.primary else StockbridgeTheme.colors.card,
                    contentColor = if (isSelected) MaterialTheme.colorScheme.onPrimary else StockbridgeTheme.colors.ink,
                    border = androidx.compose.foundation.BorderStroke(spacing.xxs / 2, StockbridgeTheme.colors.rule),
                    modifier = Modifier.fillMaxWidth().heightIn(min = spacing.xxxl * 2).semantics {
                        role = Role.RadioButton
                    }.testTag("lang-${option.tag}")
                ) {
                    Row(Modifier.padding(start = spacing.l, end = spacing.xs), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f).padding(vertical = spacing.m)) {
                            Text(
                                word,
                                style = MaterialTheme.typography.headlineMedium,
                                modifier = Modifier.sharedLanguage(scopes, option.tag)
                            )
                            Text(stringResource(option.hint), style = MaterialTheme.typography.bodyMedium)
                        }
                        if (speaker.canSpeak(option.tag)) {
                            val text = stringResource(option.spoken)
                            val label = stringResource(R.string.ob_lang_speak, word)
                            IconButton(onClick = { speaker.speak(text, option.tag) }, modifier = Modifier.size(spacing.touchTarget)) {
                                Icon(painterResource(DsR.drawable.sb_ic_volume_up), contentDescription = label)
                            }
                        }
                    }
                }
            }
        }
        Text(
            stringResource(R.string.ob_lang_change_later),
            style = MaterialTheme.typography.bodyMedium,
            color = StockbridgeTheme.colors.inkSoft
        )
    }
}

private fun mutableStateOfFalse() = androidx.compose.runtime.mutableStateOf(false)

/** The chosen language, small, at the top of the next page: the tile's word lands here. */
@Composable
fun LanguageLine(tag: String, scopes: SharedScopes?) {
    val option = LanguageOptions.firstOrNull { it.tag == tag } ?: return
    val spacing = StockbridgeTheme.spacing
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(
            painterResource(DsR.drawable.sb_ic_translate),
            contentDescription = null,
            tint = StockbridgeTheme.colors.inkSoft,
            modifier = Modifier.size(spacing.l)
        )
        Spacer(Modifier.width(spacing.xs))
        Text(stringResource(option.word), style = MaterialTheme.typography.titleMedium, modifier = Modifier.sharedLanguage(scopes, tag))
    }
}

// ---------------------------------------------------------------- sign in

@Composable
fun SignInScreen(
    ui: SignInUi,
    onSend: (String) -> Unit,
    onVerify: (String) -> Unit,
    onChangeNumber: () -> Unit,
    topLine: @Composable () -> Unit = {},
    body: String? = null,
    demoPhone: String? = null,
    /** Back from the phone number page (the shop app's language step); null where there is nothing before it. */
    onBack: (() -> Unit)? = null
) {
    var phone by rememberSaveable { androidx.compose.runtime.mutableStateOf("") }
    var code by rememberSaveable { androidx.compose.runtime.mutableStateOf("") }
    val codeFocus = remember { FocusRequester() }
    // Errors show only after a submit, and hide again while the person edits (S24 run: the owner saw "Check the
    // number" before typing anything). A full-length number that can't be Indian mobile shows at once.
    var submitted by rememberSaveable { androidx.compose.runtime.mutableStateOf(false) }
    val phoneDigits = phone.count { it.isDigit() }
    val phoneLooksWrong = phoneDigits >= INDIAN_MOBILE_DIGITS && normalisePhone(phone) == null
    val shownError = ui.error.takeIf { submitted }
    val phase = ui.phase
    val codePhase = phase as? SignInPhase.EnterCode ?: (phase as? SignInPhase.Verifying)?.request
    val busy = phase is SignInPhase.Sending || phase is SignInPhase.Verifying
    LaunchedEffect(codePhase?.phone) {
        if (codePhase != null) runCatching { codeFocus.requestFocus() }
    }
    // Back from the code goes to the number (nothing is saved yet); never while a code is being sent or checked.
    val back = if (codePhase != null) onChangeNumber else onBack
    BackHandler(enabled = back != null) { if (!busy) back?.invoke() }
    OnboardingPage(
        topLine = topLine,
        onBack = back?.takeUnless { busy },
        buttons = {
            if (codePhase == null) {
                MainButton(stringResource(R.string.ob_signin_send), {
                    submitted = true
                    onSend(phone)
                }, enabled = !busy)
                if (demoPhone != null) {
                    QuietButton(stringResource(R.string.ob_signin_use_demo, demoPhone), {
                        phone = demoPhone
                        submitted = true
                        onSend(demoPhone)
                    }, enabled = !busy)
                }
            } else {
                MainButton(stringResource(R.string.ob_signin_verify), {
                    submitted = true
                    onVerify(code)
                }, enabled = !busy)
                QuietButton(stringResource(R.string.ob_signin_change_number), onChangeNumber, enabled = !busy)
            }
        }
    ) {
        if (ui.ownerNext) RedHand(stringResource(R.string.ob_signin_owner_next))
        if (codePhase == null) {
            PageTitle(stringResource(R.string.ob_signin_title))
            PageBody(body ?: stringResource(R.string.ob_signin_body))
            OutlinedTextField(
                colors = paperFieldColors(),
                value = phone,
                onValueChange = {
                    phone = it.filter { c -> c.isDigit() || c == ' ' || c == '+' }.take(PHONE_CHARS)
                    submitted = false
                },
                label = { Text(stringResource(R.string.ob_signin_phone)) },
                supportingText = { Text(stringResource(R.string.ob_signin_phone_hint)) },
                prefix = { Text(stringResource(R.string.ob_signin_prefix)) },
                singleLine = true,
                isError = shownError == SignInError.Phone || phoneLooksWrong,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone, imeAction = ImeAction.Done),
                textStyle = MaterialTheme.typography.titleLarge,
                modifier = Modifier.fillMaxWidth().testTag("phone")
            )
        } else {
            PageTitle(stringResource(R.string.ob_signin_code_title))
            PageBody(stringResource(R.string.ob_signin_code_sent, formatIndianPhone(codePhase.phone)))
            if (codePhase.simulated) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(StockbridgeTheme.spacing.s)
                ) {
                    SimulatedTag()
                }
                Text(
                    stringResource(R.string.ob_signin_simulated),
                    style = MaterialTheme.typography.bodyMedium,
                    color = StockbridgeTheme.colors.inkSoft
                )
            }
            OutlinedTextField(
                colors = paperFieldColors(),
                value = code,
                onValueChange = {
                    code = it.filter { c -> c.isDigit() }.take(CODE_DIGITS)
                    submitted = false
                },
                label = { Text(stringResource(R.string.ob_signin_code)) },
                singleLine = true,
                isError = shownError == SignInError.Code,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword, imeAction = ImeAction.Done),
                textStyle = MaterialTheme.typography.headlineSmall,
                modifier = Modifier.fillMaxWidth().focusRequester(codeFocus).testTag("code")
            )
        }
        if (busy) LoadingState()
        (shownError ?: SignInError.Phone.takeIf { phoneLooksWrong && codePhase == null })?.let { ErrorLine(stringResource(it.message())) }
    }
}

private fun formatIndianPhone(phone: String): String {
    val digits = phone.filter { it.isDigit() }
    return if (digits.length == 12 && digits.startsWith("91")) {
        "+91 ${digits.substring(2, 7)} ${digits.substring(7)}"
    } else if (digits.length == 10) {
        "+91 ${digits.substring(0, 5)} ${digits.substring(5)}"
    } else {
        phone
    }
}

private const val PHONE_CHARS = 16
private const val CODE_DIGITS = 8
private const val INDIAN_MOBILE_DIGITS = 10

private fun SignInError.message(): Int = when (this) {
    SignInError.Phone -> R.string.ob_err_phone
    SignInError.Code -> R.string.ob_err_code
    SignInError.TooMany -> R.string.ob_err_too_many
    SignInError.NoSms -> R.string.ob_err_no_sms
    SignInError.Offline -> R.string.ob_err_offline
    SignInError.Generic -> R.string.ob_err_generic
}

/** An error said plainly, with its icon (never colour alone). */
@Composable
fun ErrorLine(text: String) {
    StatusTag(text, TagTone.Error, DsR.drawable.sb_ic_error)
}

@Composable
fun apiErrorText(error: ApiError): String = when {
    error is ApiError.Offline || error is ApiError.Timeout -> stringResource(R.string.ob_err_offline)
    error is ApiError.Http && error.code == "owner_missing" -> stringResource(R.string.ob_owner_missing)
    else -> stringResource(R.string.ob_err_generic)
}

// ---------------------------------------------------------------- consent

private data class ConsentCopy(val title: Int, val body: Int, val facts: List<Pair<Int, Int>>, val yes: Int, val no: Int, val hand: Int)

private fun ConsentKind.copy(): ConsentCopy = when (this) {
    ConsentKind.MICROPHONE ->
        ConsentCopy(
            R.string.ob_mic_title,
            R.string.ob_mic_body,
            listOf(
                DsR.drawable.sb_ic_mic to R.string.ob_mic_fact1,
                DsR.drawable.sb_ic_description to R.string.ob_mic_fact2,
                DsR.drawable.sb_ic_settings to R.string.ob_mic_fact3
            ),
            R.string.ob_mic_yes,
            R.string.ob_mic_no,
            R.string.ob_hand_mic
        )

    ConsentKind.NOTIFICATION_ACCESS ->
        ConsentCopy(
            R.string.ob_alerts_title,
            R.string.ob_alerts_body,
            listOf(
                DsR.drawable.sb_ic_notifications_active to R.string.ob_alerts_fact1,
                DsR.drawable.sb_ic_settings to R.string.ob_alerts_fact2,
                DsR.drawable.sb_ic_check_circle to R.string.ob_alerts_fact3
            ),
            R.string.ob_alerts_yes,
            R.string.ob_alerts_no,
            R.string.ob_hand_alerts
        )

    ConsentKind.DATA_USE ->
        ConsentCopy(
            R.string.ob_data_title,
            R.string.ob_data_body,
            listOf(
                DsR.drawable.sb_ic_storefront to R.string.ob_data_fact1,
                DsR.drawable.sb_ic_shield_person to R.string.ob_data_fact2,
                DsR.drawable.sb_ic_mic to R.string.ob_data_fact3
            ),
            R.string.ob_data_yes,
            R.string.ob_data_no,
            R.string.ob_hand_data
        )
}

/**
 * One consent on a white chit. Yes posts the grant; when the server has saved it the Yes stamp lands, and only
 * then does the phone ask Android for the microphone or open the notification-access list ([LocalConsentEffects]).
 */
@Composable
fun ConsentScreen(
    step: Step.Consent,
    distributorName: String,
    onYes: () -> Unit,
    onNo: () -> Unit,
    onNext: () -> Unit,
    speaker: Speaker,
    languageTag: String,
    topLine: @Composable () -> Unit = {}
) {
    val copy = step.kind.copy()
    val spacing = StockbridgeTheme.spacing
    val effects = LocalConsentEffects.current
    val granted = step.phase is ConsentPhase.Granted
    // Fire once per granted page, even if the screen is recreated while it shows.
    var fired by rememberSaveable(step.kind, step.assisted) { androidx.compose.runtime.mutableStateOf(false) }
    LaunchedEffect(granted) {
        if (granted && !fired) {
            fired = true
            when (step.kind) {
                ConsentKind.MICROPHONE -> effects.requestMicrophone()
                ConsentKind.NOTIFICATION_ACCESS -> effects.openPaymentAlertSettings()
                ConsentKind.DATA_USE -> Unit
            }
        }
    }
    val factTexts = copy.facts.map { (_, text) ->
        if (text ==
            R.string.ob_data_fact1
        ) {
            stringResource(text, distributorName)
        } else {
            stringResource(text)
        }
    }
    val spokenText = listOf(stringResource(copy.title), stringResource(copy.body)) + factTexts
    OnboardingPage(
        stepText = if (step.total > 1) stringResource(R.string.ob_step, step.number, step.total) else null,
        topLine = topLine,
        onListen = if (speaker.canSpeak(languageTag)) ({ speaker.speak(spokenText.joinToString(" "), languageTag) }) else null,
        buttons = {
            when (step.phase) {
                ConsentPhase.Asking, ConsentPhase.Saving -> {
                    MainButton(stringResource(copy.yes), onYes, enabled = step.phase == ConsentPhase.Asking, confirms = true)
                    QuietButton(stringResource(copy.no), onNo, enabled = step.phase == ConsentPhase.Asking)
                }

                ConsentPhase.Granted -> {
                    MainButton(stringResource(R.string.ob_next), onNext)
                    if (step.kind == ConsentKind.NOTIFICATION_ACCESS) {
                        SecondButton(stringResource(R.string.ob_alerts_open_again), effects::openPaymentAlertSettings)
                    }
                }

                is ConsentPhase.Failed -> {
                    MainButton(stringResource(R.string.ob_try_again), onYes)
                    QuietButton(stringResource(copy.no), onNo)
                }
            }
        }
    ) {
        Box {
            PaperChit(Modifier.testTag("consent-${step.kind.name}")) {
                Icon(painterResource(consentIcon(step.kind)), contentDescription = null, modifier = Modifier.size(spacing.xxl))
                Spacer(Modifier.size(spacing.s))
                PageTitle(stringResource(copy.title))
                Spacer(Modifier.size(spacing.s))
                PageBody(stringResource(copy.body))
                Spacer(Modifier.size(spacing.m))
                Column(verticalArrangement = Arrangement.spacedBy(spacing.m)) {
                    copy.facts.forEachIndexed { i, (icon, _) -> Fact(icon, factTexts[i]) }
                }
            }
            if (granted) {
                RubberStamp(
                    stringResource(R.string.ob_stamp_yes),
                    StampTone.Yes,
                    Modifier.align(Alignment.TopEnd).padding(spacing.s),
                    land = true
                )
            }
        }
        if (step.phase == ConsentPhase.Saving) LoadingState()
        if (granted) RedHand(stringResource(if (step.assisted) R.string.ob_hand_saved_assisted else copy.hand))
        (step.phase as? ConsentPhase.Failed)?.let { ErrorLine(stringResource(R.string.ob_grant_failed, apiErrorText(it.error))) }
        if (!speaker.canSpeak(languageTag) && speakerReadyHint(speaker)) {
            Text(stringResource(R.string.ob_no_voice), style = MaterialTheme.typography.bodySmall, color = StockbridgeTheme.colors.inkSoft)
        }
    }
}

/** Show "no voice" only for a real engine without the language; previews and tests have none at all. */
private fun speakerReadyHint(speaker: Speaker) = speaker !is SilentSpeaker && speaker.canSpeak("en")

@Composable
fun DeclinedScreen(dataUse: Boolean, onContinue: () -> Unit, topLine: @Composable () -> Unit = {}) {
    OnboardingPage(topLine = topLine, buttons = { MainButton(stringResource(R.string.ob_continue), onContinue) }) {
        RubberStamp(stringResource(R.string.ob_stamp_no), StampTone.Refused, land = true)
        PageTitle(stringResource(if (dataUse) R.string.ob_data_no_title else R.string.ob_manual_title))
        PageBody(stringResource(if (dataUse) R.string.ob_data_no_body else R.string.ob_manual_body))
        Text(
            stringResource(if (dataUse) R.string.ob_data_no_later else R.string.ob_manual_later),
            style = MaterialTheme.typography.bodyMedium,
            color = StockbridgeTheme.colors.inkSoft
        )
    }
}

// ---------------------------------------------------------------- the owner checks what a helper recorded

@Composable
fun ReviewScreen(consents: ConsentState, error: ApiError?, onTurnOff: (ConsentKind) -> Unit, onDone: () -> Unit) {
    val spacing = StockbridgeTheme.spacing
    OnboardingPage(buttons = { MainButton(stringResource(R.string.ob_review_ok), onDone, confirms = true) }) {
        PageTitle(stringResource(R.string.ob_review_title))
        PageBody(stringResource(R.string.ob_review_body))
        ConsentOrder.forEach { kind ->
            ConsentRow(
                kind,
                consents.live[kind],
                canChange = true,
                onTurnOff = { onTurnOff(kind) },
                onTurnOn = null,
                withdrawing =
                    kind in consents.withdrawing
            )
        }
        error?.let { ErrorLine(apiErrorText(it)) }
        Spacer(Modifier.size(spacing.s))
    }
}

/** One consent kind with its state as a word and a stamp, and the owner's switch. Used by the review and Settings. */
@Composable
fun ConsentRow(
    kind: ConsentKind,
    record: ConsentRecord?,
    canChange: Boolean,
    onTurnOff: () -> Unit,
    onTurnOn: (() -> Unit)?,
    /** Turned off on this phone, not yet confirmed by the server: off here, with a Try again (same request). */
    withdrawing: Boolean = false
) {
    val spacing = StockbridgeTheme.spacing
    val name = stringResource(kind.label())
    PaperChit(Modifier.semantics(mergeDescendants = false) { contentDescription = name }) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(painterResource(consentIcon(kind)), contentDescription = null, modifier = Modifier.size(spacing.xl))
            Spacer(Modifier.width(spacing.m))
            Column(Modifier.weight(1f)) {
                Text(name, style = MaterialTheme.typography.titleMedium)
                val status =
                    when {
                        withdrawing -> stringResource(R.string.ob_status_withdrawing)
                        record == null -> stringResource(R.string.ob_status_off)
                        record.assistedByUserId != null -> stringResource(R.string.ob_review_by_helper, formatWhen(record.grantedAt))
                        else -> stringResource(R.string.ob_status_on, formatWhen(record.grantedAt))
                    }
                Text(status, style = MaterialTheme.typography.bodyMedium, color = StockbridgeTheme.colors.inkSoft)
            }
            when {
                withdrawing -> RubberStamp(stringResource(R.string.ob_stamp_waiting), StampTone.Waiting)
                record != null -> RubberStamp(stringResource(R.string.ob_stamp_yes), StampTone.Yes)
                else -> RubberStamp(stringResource(R.string.ob_stamp_no), StampTone.Refused)
            }
        }
        if (canChange) {
            Spacer(Modifier.size(spacing.s))
            if (withdrawing) {
                SecondButton(stringResource(R.string.ob_try_again), onTurnOff)
            } else if (record != null) {
                SecondButton(stringResource(R.string.ob_turn_off), onTurnOff)
            } else if (onTurnOn != null) {
                SecondButton(stringResource(R.string.ob_turn_on), onTurnOn)
            }
        }
    }
}

fun ConsentKind.label(): Int = when (this) {
    ConsentKind.MICROPHONE -> R.string.ob_kind_mic
    ConsentKind.NOTIFICATION_ACCESS -> R.string.ob_kind_alerts
    ConsentKind.DATA_USE -> R.string.ob_kind_data
}

/** "5 Dec, 3:47 pm" in the phone's time zone. */
fun formatWhen(iso: String): String = runCatching {
    OffsetDateTime.parse(iso).atZoneSameInstant(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("d MMM, h:mm a"))
}.getOrDefault(iso)

// ---------------------------------------------------------------- loading, failure and the dead ends

@Composable
fun LoadingScreen() {
    OnboardingPage {
        PageBody(stringResource(R.string.ob_loading_shop))
        LoadingState()
    }
}

@Composable
fun MessageScreen(
    title: String,
    body: String,
    primary: Pair<String, () -> Unit>,
    secondary: Pair<String, () -> Unit>? = null,
    topLine: @Composable () -> Unit = {},
    onBack: (() -> Unit)? = null
) {
    OnboardingPage(
        topLine = topLine,
        onBack = onBack,
        buttons = {
            MainButton(primary.first, primary.second)
            secondary?.let { QuietButton(it.first, it.second) }
        }
    ) {
        PageTitle(title)
        PageBody(body)
    }
}

package com.teamterra.stockbridge.feature.onboarding

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.teamterra.stockbridge.core.data.consent.ConsentRepository
import com.teamterra.stockbridge.core.data.onboarding.OnboardingStore
import com.teamterra.stockbridge.core.data.session.Sessions
import com.teamterra.stockbridge.core.data.setup.ShopSetupRepository
import com.teamterra.stockbridge.core.model.api.ConsentKind
import com.teamterra.stockbridge.core.model.api.Locale
import com.teamterra.stockbridge.core.model.api.Me
import com.teamterra.stockbridge.core.model.api.Role
import com.teamterra.stockbridge.core.network.http.ApiError
import com.teamterra.stockbridge.core.network.http.ApiResult
import dagger.hilt.android.lifecycle.HiltViewModel
import java.util.UUID
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.intOrNull

/** The language the app shows now (en or hi). A seam so tests don't need Android's locale classes. */
fun interface LocaleSource {
    fun current(): Locale
}

/**
 * The shop app's way in (journey h): language, sign-in, then either the owner's consent pages or the JanAI Café
 * helper's setup (consent with the owner present, the Simulated bill import, the weekly budget, the hand-off).
 *
 * Consent is the server's: a page is shown for a kind that is not live and that the owner has not declined, and
 * nothing that needs consent (the microphone, payment alerts) is touched before the grant is saved.
 */
@HiltViewModel
class OnboardingViewModel
@Inject
constructor(
    private val sessions: Sessions,
    private val consents: ConsentRepository,
    private val store: OnboardingStore,
    private val setup: ShopSetupRepository,
    private val locale: LocaleSource,
    private val saved: SavedStateHandle
) : ViewModel() {
    private val ui = MutableStateFlow(OnboardingUi())
    val state: StateFlow<OnboardingUi> = ui.asStateFlow()

    /** Kinds still to ask in this run, in [ConsentOrder]. */
    private var queue: List<ConsentKind> = emptyList()
    private var queueTotal = 0

    init {
        viewModelScope.launch { consents.state.collect { c -> ui.update { it.copy(consents = c) } } }
        // Any change of who is signed in (sign-in, sign-out, a 401 that ended the session) starts over.
        viewModelScope.launch {
            sessions.session.map { it?.userId }.distinctUntilChanged().collect { resolve() }
        }
    }

    // ---------------------------------------------------------------- entry

    /** Decide where to be from the server's view of the user and their shop. */
    fun resolve() {
        viewModelScope.launch {
            val prefs = store.current()
            when {
                !prefs.languageChosen -> go(Step.Language)

                sessions.currentUserId() == null -> {
                    ui.update { it.copy(me = null, shop = null) }
                    go(Step.SignIn)
                }

                else -> loadMe()
            }
        }
    }

    private suspend fun loadMe() {
        go(Step.Loading)
        when (val r = sessions.me()) {
            is ApiResult.Failure -> failed(r.error)
            is ApiResult.Ok -> route(r.value)
        }
    }

    private suspend fun route(me: Me) {
        ui.update { it.copy(me = me) }
        val role = me.user.role
        when {
            role == Role.HELPER && me.user.helperOrg != null ->
                if (me.shops.isEmpty()) go(Step.NoShop) else go(Step.HelperShop)

            role == Role.SHOP_OWNER || role == Role.HELPER -> {
                val shop = me.shops.firstOrNull() ?: return go(Step.NoShop)
                ui.update { it.copy(shop = shop) }
                // An owner reads the full history (ids to withdraw, who recorded it); a helper reads live or not.
                val r = if (role == Role.SHOP_OWNER) consents.refresh(shop.id) else consents.refreshStatus(shop.id)
                when (r) {
                    is ApiResult.Failure -> failed(r.error)
                    is ApiResult.Ok -> if (role == Role.SHOP_OWNER) ownerNext() else counterHelperNext()
                }
            }

            else -> go(Step.WrongRole)
        }
    }

    /** A counter helper (not a café helper) can't give consent; without data use the owner must sign in once. */
    private fun counterHelperNext() {
        go(if (consents.state.value.isLive(ConsentKind.DATA_USE)) Step.Done else Step.NeedsOwner)
    }

    private suspend fun ownerNext(skipReview: Boolean = false) {
        val me = ui.value.me ?: return
        val shop = ui.value.shop ?: return
        val prefs = store.current()
        val c = consents.state.value
        if (!skipReview && c.anyAssisted && !prefs.reviewed(me.user.id, shop.id)) return go(Step.Review)
        startQueue(ConsentOrder.filter { !c.isLive(it) && !prefs.declined(me.user.id, shop.id, it) }, assisted = false)
    }

    private fun startQueue(kinds: List<ConsentKind>, assisted: Boolean) {
        queue = kinds
        queueTotal = kinds.size
        showNextConsent(assisted)
    }

    private fun showNextConsent(assisted: Boolean) {
        val kind = queue.firstOrNull()
        if (kind == null) {
            go(if (assisted) Step.Catalogue else Step.Done)
            return
        }
        go(Step.Consent(kind, queueTotal - queue.size + 1, queueTotal, assisted, ConsentPhase.Asking, ui.value.shop?.id.orEmpty()))
    }

    // ---------------------------------------------------------------- language

    fun chooseLanguage(tag: String) {
        ui.update { it.copy(chosenLanguage = tag) }
        viewModelScope.launch {
            store.setLanguageChosen()
            resolve()
        }
    }

    // ---------------------------------------------------------------- sign in

    fun requestCode(rawPhone: String) {
        val phone = normalisePhone(rawPhone) ?: return signInError(SignInError.Phone)
        ui.update { it.copy(signIn = it.signIn.copy(phase = SignInPhase.Sending, error = null)) }
        viewModelScope.launch {
            val server = sessions.signInServer()
            when (val r = sessions.requestOtp(phone, server)) {
                is ApiResult.Ok -> ui.update {
                    it.copy(signIn = it.signIn.copy(phase = SignInPhase.EnterCode(phone, r.value.simulated, server)))
                }

                is ApiResult.Failure -> signInError(r.error.toSignIn(), SignInPhase.EnterPhone)
            }
        }
    }

    fun verifyCode(code: String) {
        val request = ui.value.signIn.phase as? SignInPhase.EnterCode ?: return
        if (!CODE.matches(code.trim())) return signInError(SignInError.Code)
        ui.update { it.copy(signIn = it.signIn.copy(phase = SignInPhase.Verifying(request), error = null)) }
        viewModelScope.launch {
            when (val r = sessions.verifyOtp(request.phone, code.trim(), request.baseUrl)) {
                // The session flow fires and resolve() runs from there.
                is ApiResult.Ok -> ui.update { it.copy(signIn = SignInUi()) }

                is ApiResult.Failure -> signInError(r.error.toSignIn(code = true), request)
            }
        }
    }

    /** Back from the phone number page to the language: nothing is saved yet, so nothing is undone. */
    fun backToLanguage() {
        if (ui.value.step != Step.SignIn) return
        ui.update { it.copy(signIn = it.signIn.copy(phase = SignInPhase.EnterPhone, error = null)) }
        go(Step.Language)
    }

    fun changeNumber() {
        ui.update { it.copy(signIn = it.signIn.copy(phase = SignInPhase.EnterPhone, error = null)) }
    }

    private fun signInError(error: SignInError, phase: SignInPhase? = null) {
        ui.update { it.copy(signIn = it.signIn.copy(phase = phase ?: it.signIn.phase, error = error)) }
    }

    fun signOut() {
        viewModelScope.launch {
            consents.clear()
            sessions.signOut()
        }
    }

    // ---------------------------------------------------------------- consent pages

    /** The owner's Yes on [shown]: ignored unless [shown] is the page on screen now (not one animating away). */
    fun consentYes(shown: Step.Consent) {
        val step = ui.value.step as? Step.Consent ?: return
        if (!step.samePage(shown)) return
        if (step.phase != ConsentPhase.Asking && step.phase !is ConsentPhase.Failed) return
        val shop = ui.value.shop?.takeIf { it.id == step.shopId } ?: return
        go(step.copy(phase = ConsentPhase.Saving))
        viewModelScope.launch {
            val r = consents.grant(shop.id, step.kind, locale.current())
            if (!step.assisted && r is ApiResult.Ok) ui.value.me?.let { store.setDeclined(it.user.id, shop.id, step.kind, false) }
            // Apply the answer only to the page that asked (not after a sign-out or on another page).
            val now = ui.value.step as? Step.Consent
            if (now == null || !now.samePage(step) || now.phase != ConsentPhase.Saving || ui.value.shop?.id != shop.id) {
                return@launch
            }
            go(step.copy(phase = if (r is ApiResult.Failure) ConsentPhase.Failed(r.error) else ConsentPhase.Granted))
        }
    }

    fun consentNo(shown: Step.Consent) {
        val step = ui.value.step as? Step.Consent ?: return
        if (!step.samePage(shown)) return
        if (step.phase != ConsentPhase.Asking && step.phase !is ConsentPhase.Failed) return
        val shop = ui.value.shop?.takeIf { it.id == step.shopId } ?: return
        viewModelScope.launch {
            // The owner's own No is remembered on this phone; a helper's is not, so the owner hears it again.
            if (!step.assisted) ui.value.me?.let { store.setDeclined(it.user.id, shop.id, step.kind, true) }
            when (step.kind) {
                ConsentKind.MICROPHONE -> go(Step.ManualOnly(step.assisted))
                ConsentKind.DATA_USE -> go(Step.DataDeclined(step.assisted))
                ConsentKind.NOTIFICATION_ACCESS -> advance(step.assisted)
            }
        }
    }

    /** After the stamp (or a decline page): the next consent, or the next part of the flow. */
    fun consentNext(shown: Step) {
        val now = ui.value.step
        // Only the page on screen moves on: a tap on a page animating away, or a second tap that lands on the
        // next unanswered page, does nothing.
        if (now is Step.Consent) {
            if (shown !is Step.Consent || !now.samePage(shown)) return
        } else if (now != shown) {
            return
        }
        val assisted =
            when (val s = now) {
                is Step.Consent -> if (s.phase == ConsentPhase.Granted && queue.firstOrNull() == s.kind) s.assisted else return
                is Step.ManualOnly -> s.assisted
                is Step.DataDeclined -> s.assisted
                else -> return
            }
        advance(assisted)
    }

    private fun advance(assisted: Boolean) {
        queue = queue.drop(1)
        showNextConsent(assisted)
    }

    // ---------------------------------------------------------------- owner review after a hand-off

    fun reviewTurnOff(kind: ConsentKind) {
        val me = ui.value.me ?: return
        val shop = ui.value.shop ?: return
        ui.update { it.copy(reviewError = null) }
        viewModelScope.launch {
            when (val r = consents.revoke(kind)) {
                is ApiResult.Ok -> store.setDeclined(me.user.id, shop.id, kind, true)
                is ApiResult.Failure -> ui.update { it.copy(reviewError = r.error) }
            }
        }
    }

    fun reviewDone() {
        val me = ui.value.me ?: return
        val shop = ui.value.shop ?: return
        viewModelScope.launch {
            store.setReviewed(me.user.id, shop.id)
            ownerNext(skipReview = true)
        }
    }

    // ---------------------------------------------------------------- helper mode

    fun helperPickShop(shopId: String) {
        val shop = ui.value.me?.shops?.firstOrNull { it.id == shopId } ?: return
        ui.update { it.copy(shop = shop, catalogue = CataloguePhase.Ready, budget = BudgetUi()) }
        go(Step.Loading)
        viewModelScope.launch {
            when (val r = setup.shop(shop.id)) {
                is ApiResult.Failure -> failed(r.error)

                is ApiResult.Ok ->
                    if (ui.value.shop?.id != shop.id || ui.value.step != Step.Loading) {
                        return@launch
                    } else if (r.value.onboardedAt != null) {
                        go(Step.HelperAlreadyDone(r.value.name))
                    } else {
                        when (val c = consents.refreshStatus(shop.id)) {
                            is ApiResult.Failure -> failed(c.error)
                            is ApiResult.Ok -> go(Step.HelperOwner)
                        }
                    }
            }
        }
    }

    fun helperBackToShops() = go(Step.HelperShop)

    fun helperOwnerHere() {
        val c = consents.state.value
        startQueue(ConsentOrder.filter { !c.isLive(it) }, assisted = true)
    }

    fun helperOwnerLater() = go(Step.HelperOwnerLater)

    /** Simulated: reads the sample bill (no camera, no OCR) and matches it to the catalogue. */
    fun readBill() {
        ui.update { it.copy(catalogue = CataloguePhase.Reading) }
        viewModelScope.launch {
            when (val r = setup.catalogue()) {
                is ApiResult.Failure -> ui.update { it.copy(catalogue = CataloguePhase.Failed(null, r.error)) }

                is ApiResult.Ok -> {
                    val byId = r.value.associateBy { it.id }
                    val lines =
                        SampleBill.lines.mapNotNull { l ->
                            byId[l.itemId]?.let { item -> BillLine(l.itemId, item.name, item.mrpPaise, l.batchCode, l.expiryOn, l.qty) }
                        }
                    ui.update { it.copy(catalogue = CataloguePhase.Found(lines)) }
                }
            }
        }
    }

    fun loadBill() {
        val lines =
            when (val c = ui.value.catalogue) {
                is CataloguePhase.Found -> c.lines
                is CataloguePhase.Failed -> c.lines
                else -> null
            } ?: return
        val shop = ui.value.shop ?: return
        // Stock is the shop's data: nothing is loaded when the owner said not now to data use.
        if (!consents.state.value.isLive(ConsentKind.DATA_USE)) return
        // One key for this bill until it is loaded: a retry after a timeout can't load the stock twice.
        val key = saved.get<String>(IMPORT_KEY) ?: UUID.randomUUID().toString().also { saved[IMPORT_KEY] = it }
        ui.update { it.copy(catalogue = CataloguePhase.Loading(lines)) }
        viewModelScope.launch {
            val next =
                when (val r = setup.importSampleBill(shop.id, SampleBill.csv(lines), key)) {
                    is ApiResult.Ok -> CataloguePhase.Loaded(
                        lines,
                        if (r.value.alreadyLoaded) lines.size else r.value.rows,
                        r.value.alreadyLoaded
                    )

                    is ApiResult.Failure -> {
                        val e = r.error
                        if (e is ApiError.Http && e.status == UNPROCESSABLE && e.code == "import_invalid") {
                            saved.remove<String>(IMPORT_KEY)
                            CataloguePhase.Rejected(lines, e.rowErrors())
                        } else {
                            CataloguePhase.Failed(lines, e)
                        }
                    }
                }
            ui.update { it.copy(catalogue = next) }
        }
    }

    fun catalogueNext() = go(Step.Budget)

    fun budgetChange(deltaPaise: Long) {
        // A new amount is a new request.
        saved.remove<String>(SETUP_KEY)
        ui.update {
            val paise = (it.budget.paise + deltaPaise).coerceIn(BudgetUi.MIN_PAISE, BudgetUi.MAX_PAISE)
            it.copy(budget = it.budget.copy(paise = paise, error = null))
        }
    }

    fun budgetSave() {
        val shop = ui.value.shop ?: return
        val paise = ui.value.budget.paise
        val key = saved.get<String>(SETUP_KEY) ?: UUID.randomUUID().toString().also { saved[SETUP_KEY] = it }
        ui.update { it.copy(budget = it.budget.copy(saving = true, error = null)) }
        viewModelScope.launch {
            when (val r = setup.completeSetup(shop.id, paise, key)) {
                is ApiResult.Ok -> {
                    ui.update { it.copy(budget = it.budget.copy(saving = false, saved = true)) }
                    go(Step.HandOff)
                }

                is ApiResult.Failure -> {
                    // After a timeout or no network the save may have landed: retry with the same key, so the server
                    // replays its answer instead of refusing a second helper write. A definite refusal starts over.
                    if (r.error !is ApiError.Timeout && r.error !is ApiError.Offline) saved.remove<String>(SETUP_KEY)
                    ui.update { it.copy(budget = it.budget.copy(saving = false, error = r.error)) }
                }
            }
        }
    }

    fun budgetSkip() = go(Step.HandOff)

    /** The helper hands the phone to the owner: signed out, and the owner signs in with their own number. */
    fun handOver() {
        saved.remove<String>(IMPORT_KEY)
        saved.remove<String>(SETUP_KEY)
        ui.update { it.copy(signIn = SignInUi(ownerNext = true), catalogue = CataloguePhase.Ready, budget = BudgetUi()) }
        signOut()
    }

    // ---------------------------------------------------------------- helpers

    private fun go(step: Step) {
        // Once onboarding is done, the language belongs to Settings: forget the onboarding choice.
        ui.update { it.copy(step = step, chosenLanguage = if (step == Step.Done) null else it.chosenLanguage) }
    }

    private suspend fun failed(error: ApiError) {
        if (error is ApiError.Unauthorized) {
            // The session ended on the server: sign in again (the session flow calls resolve()).
            consents.clear()
            sessions.signOut()
        } else {
            go(Step.Failed(error))
        }
    }

    private companion object {
        const val IMPORT_KEY = "import_key"
        const val SETUP_KEY = "setup_key"
        const val UNPROCESSABLE = 422
        val CODE = SIGN_IN_CODE
    }
}

/** 10 digits starting 6 to 9, with or without +91 or a leading 0, spaces allowed. Also used by the delivery app. */
fun normalisePhone(raw: String): String? {
    val digits = raw.filter { it.isDigit() }
    val local =
        when {
            digits.length == INDIAN_DIGITS -> digits
            digits.length == INDIAN_DIGITS + 2 && digits.startsWith("91") -> digits.drop(2)
            digits.length == INDIAN_DIGITS + 1 && digits.startsWith("0") -> digits.drop(1)
            else -> return null
        }
    return if (local.first() in '6'..'9') "+91$local" else null
}

private const val INDIAN_DIGITS = 10

/** A one-time code: 4 to 8 digits. */
val SIGN_IN_CODE = Regex("^[0-9]{4,8}$")

/** A sign-in call's failure in the screen's terms ([code]: the verify step). Also used by the delivery app. */
fun ApiError.toSignIn(code: Boolean = false): SignInError = when {
    this is ApiError.Offline || this is ApiError.Timeout -> SignInError.Offline
    this is ApiError.Unauthorized -> if (code) SignInError.Code else SignInError.Generic
    this is ApiError.Http && status == 429 -> SignInError.TooMany
    this is ApiError.Http && status == 501 -> SignInError.NoSms
    this is ApiError.Http && status == 422 -> if (code) SignInError.Code else SignInError.Phone
    else -> SignInError.Generic
}

private fun ApiError.Http.rowErrors(): List<RowError> = problem?.errors.orEmpty().mapNotNull { o ->
    val row = (o["row"] as? JsonPrimitive)?.intOrNull ?: return@mapNotNull null
    val message = (o["message"] as? JsonPrimitive)?.content.orEmpty()
    RowError(row, message)
}

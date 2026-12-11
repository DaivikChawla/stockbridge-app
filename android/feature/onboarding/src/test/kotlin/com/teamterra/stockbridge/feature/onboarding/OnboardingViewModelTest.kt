package com.teamterra.stockbridge.feature.onboarding

import androidx.lifecycle.SavedStateHandle
import com.teamterra.stockbridge.core.data.consent.ConsentRecord
import com.teamterra.stockbridge.core.data.onboarding.OnboardingPrefs
import com.teamterra.stockbridge.core.model.api.ConsentKind
import com.teamterra.stockbridge.core.model.api.ImportResult
import com.teamterra.stockbridge.core.model.api.Locale
import com.teamterra.stockbridge.core.model.api.Problem
import com.teamterra.stockbridge.core.model.api.Role
import com.teamterra.stockbridge.core.network.http.ApiError
import com.teamterra.stockbridge.core.network.http.ApiResult
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class OnboardingViewModelTest {
    @get:Rule val main = MainDispatcherRule()

    private val owner = me(Role.SHOP_OWNER)
    private val helper = me(Role.HELPER, helperOrg = "JanAI Café, JP Nagar")

    private fun vm(
        sessions: FakeSessions,
        consents: FakeConsents = FakeConsents(),
        store: FakeStore = FakeStore(),
        setup: FakeSetup = FakeSetup(),
        saved: SavedStateHandle = SavedStateHandle()
    ) = OnboardingViewModel(sessions, consents, store, setup, { Locale.EN }, saved)

    private fun signedIn(m: com.teamterra.stockbridge.core.model.api.Me) = FakeSessions(ApiResult.Ok(m)).apply {
        state.value =
            session(m.user.id)
    }

    private fun live(vararg kinds: ConsentKind, assisted: Boolean = false) =
        kinds.associateWith { ConsentRecord(it, "c-${it.name}", "2026-12-05T10:00:00Z", if (assisted) "helper" else null) }

    // ---------------------------------------------------------------- entry

    @Test
    fun `a fresh install asks for the language first`() {
        val v = vm(FakeSessions(ApiResult.Ok(owner)), store = FakeStore(OnboardingPrefs()))
        assertEquals(Step.Language, v.state.value.step)
        v.chooseLanguage("hi")
        assertEquals(Step.SignIn, v.state.value.step)
        assertEquals("hi", v.state.value.chosenLanguage)
    }

    /** Amogh's phone test: there was no way back from sign-in to the language (task 32b). */
    @Test
    fun `back from the phone number goes to the language and nowhere else`() {
        val v = vm(FakeSessions(ApiResult.Ok(owner)), store = FakeStore(OnboardingPrefs()))
        v.backToLanguage()
        assertEquals("only from sign-in", Step.Language, v.state.value.step)
        v.chooseLanguage("en")
        assertEquals(Step.SignIn, v.state.value.step)
        v.backToLanguage()
        assertEquals(Step.Language, v.state.value.step)
        v.chooseLanguage("hi")
        assertEquals(Step.SignIn, v.state.value.step)
        assertEquals("hi", v.state.value.chosenLanguage)
    }

    @Test
    fun `back never leaves a page whose answer is saved`() {
        val v = vm(signedIn(owner))
        val before = v.state.value.step
        v.backToLanguage()
        assertEquals(before, v.state.value.step)
    }

    @Test
    fun `an owner with every consent live goes straight to the shop`() {
        val v = vm(signedIn(owner), FakeConsents(live(*ConsentOrder.toTypedArray())))
        assertEquals(Step.Done, v.state.value.step)
    }

    @Test
    fun `office and delivery staff are told this app is for shops`() {
        val v = vm(signedIn(me(Role.DELIVERY_PARTNER)))
        assertEquals(Step.WrongRole, v.state.value.step)
    }

    @Test
    fun `an owner without a shop sees the no-shop page`() {
        val v = vm(signedIn(me(Role.SHOP_OWNER, shops = emptyList())))
        assertEquals(Step.NoShop, v.state.value.step)
    }

    @Test
    fun `an expired session goes back to sign in`() {
        val sessions = FakeSessions(ApiResult.Failure(ApiError.Unauthorized(null))).apply { state.value = session("u") }
        val v = vm(sessions)
        assertNull(sessions.state.value)
        assertEquals(Step.SignIn, v.state.value.step)
    }

    @Test
    fun `no network on start shows a retry, and retry recovers`() {
        val sessions = signedIn(owner).apply { meResult = ApiResult.Failure(ApiError.Offline) }
        val v = vm(sessions, FakeConsents(live(*ConsentOrder.toTypedArray())))
        assertEquals(Step.Failed(ApiError.Offline), v.state.value.step)
        sessions.meResult = ApiResult.Ok(owner)
        v.resolve()
        assertEquals(Step.Done, v.state.value.step)
    }

    @Test
    fun `a counter helper without data use waits for the owner`() {
        val v = vm(signedIn(me(Role.HELPER)))
        assertEquals(Step.NeedsOwner, v.state.value.step)
    }

    // ---------------------------------------------------------------- sign in

    @Test
    fun `sign in checks the number, sends a code, and signs in`() {
        val sessions = FakeSessions(ApiResult.Ok(owner))
        val v = vm(sessions, FakeConsents(live(*ConsentOrder.toTypedArray())))
        v.requestCode("12345")
        assertEquals(SignInError.Phone, v.state.value.signIn.error)
        v.requestCode("98450 12345")
        assertEquals(listOf("+919845012345"), sessions.requested)
        val phase = v.state.value.signIn.phase as SignInPhase.EnterCode
        assertTrue(phase.simulated)
        v.verifyCode("123456")
        assertEquals(Step.Done, v.state.value.step)
    }

    @Test
    fun `a wrong code and too many tries say so`() {
        val sessions = FakeSessions(ApiResult.Ok(owner))
        val v = vm(sessions)
        v.requestCode("9000000101")
        sessions.verifyResult = ApiResult.Failure(ApiError.Unauthorized(null))
        v.verifyCode("000000")
        assertEquals(SignInError.Code, v.state.value.signIn.error)
        assertTrue(v.state.value.signIn.phase is SignInPhase.EnterCode)
        sessions.otpResult = ApiResult.Failure(ApiError.Http(429, null))
        v.changeNumber()
        v.requestCode("9000000101")
        assertEquals(SignInError.TooMany, v.state.value.signIn.error)
    }

    @Test
    fun `phone numbers are read the way people type them`() {
        assertEquals("+919845012345", normalisePhone("+91 98450 12345"))
        assertEquals("+919845012345", normalisePhone("098450 12345"))
        assertNull(normalisePhone("5845012345"))
        assertNull(normalisePhone("98450"))
    }

    // ---------------------------------------------------------------- owner consent

    @Test
    fun `the owner is asked each missing consent in order, and a yes is stamped only after the server saves it`() {
        val consents = FakeConsents()
        val v = vm(signedIn(owner), consents)
        val first = v.state.value.step as Step.Consent
        assertEquals(ConsentKind.MICROPHONE, first.kind)
        assertEquals(1 to 3, first.number to first.total)
        assertEquals(ConsentPhase.Asking, first.phase)
        v.yes()
        assertEquals(ConsentPhase.Granted, (v.state.value.step as Step.Consent).phase)
        assertEquals(listOf(ConsentKind.MICROPHONE to false), consents.granted)
        v.next()
        assertEquals(ConsentKind.NOTIFICATION_ACCESS, (v.state.value.step as Step.Consent).kind)
        v.yes()
        v.next()
        v.yes()
        v.next()
        assertEquals(Step.Done, v.state.value.step)
    }

    @Test
    fun `a failed grant keeps the page and stamps nothing`() {
        val consents = FakeConsents().apply { grantFailure = ApiError.Offline }
        val v = vm(signedIn(owner), consents)
        v.yes()
        val step = v.state.value.step as Step.Consent
        assertEquals(ConsentPhase.Failed(ApiError.Offline), step.phase)
        assertTrue(consents.granted.isEmpty())
        assertTrue(!v.state.value.consents.micAllowed)
    }

    @Test
    fun `no to the microphone means manual mode, and is not asked again`() {
        val store = FakeStore()
        val v = vm(signedIn(owner), FakeConsents(live(ConsentKind.NOTIFICATION_ACCESS, ConsentKind.DATA_USE)), store)
        v.no()
        assertEquals(Step.ManualOnly(assisted = false), v.state.value.step)
        v.next()
        assertEquals(Step.Done, v.state.value.step)
        // Next start: the declined kind is not asked again.
        val again = vm(signedIn(owner), FakeConsents(live(ConsentKind.NOTIFICATION_ACCESS, ConsentKind.DATA_USE)), store)
        assertEquals(Step.Done, again.state.value.step)
    }

    @Test
    fun `no to data use explains that planning stays off`() {
        val v = vm(signedIn(owner), FakeConsents(live(ConsentKind.MICROPHONE, ConsentKind.NOTIFICATION_ACCESS)))
        v.no()
        assertEquals(Step.DataDeclined(assisted = false), v.state.value.step)
    }

    @Test
    fun `after a hand-off the owner checks what the helper recorded, can turn one off, then carries on`() {
        val consents = FakeConsents(live(ConsentKind.MICROPHONE, ConsentKind.DATA_USE, assisted = true))
        val store = FakeStore()
        val v = vm(signedIn(owner), consents, store)
        assertEquals(Step.Review, v.state.value.step)
        v.reviewTurnOff(ConsentKind.MICROPHONE)
        assertEquals(listOf(ConsentKind.MICROPHONE), consents.revoked)
        v.reviewDone()
        // The microphone was just turned off by the owner, so only payment alerts are asked.
        val step = v.state.value.step as Step.Consent
        assertEquals(ConsentKind.NOTIFICATION_ACCESS, step.kind)
        assertEquals(1, step.total)
    }

    // ---------------------------------------------------------------- helper mode

    @Test
    fun `a café helper sets up a shop end to end and hands the phone to the owner`() {
        val sessions = signedIn(helper)
        val consents = FakeConsents().apply { assistedGrants = true }
        val setup = FakeSetup()
        val v = vm(sessions, consents, setup = setup)
        assertEquals(Step.HelperShop, v.state.value.step)
        v.helperPickShop(SHOP_ID)
        assertEquals(Step.HelperOwner, v.state.value.step)
        v.helperOwnerHere()
        repeat(3) {
            assertTrue((v.state.value.step as Step.Consent).assisted)
            v.yes()
            v.next()
        }
        assertEquals(Step.Catalogue, v.state.value.step)
        v.readBill()
        val found = v.state.value.catalogue as CataloguePhase.Found
        assertEquals(SampleBill.lines.size, found.lines.size)
        v.loadBill()
        assertEquals(CataloguePhase.Loaded(found.lines, SampleBill.lines.size), v.state.value.catalogue)
        v.catalogueNext()
        v.budgetChange(BudgetUi.STEP_PAISE)
        v.budgetSave()
        assertEquals(BudgetUi.DEFAULT_BUDGET_PAISE + BudgetUi.STEP_PAISE, setup.setupCalls.single().first)
        assertEquals(Step.HandOff, v.state.value.step)
        v.handOver()
        assertNull(sessions.state.value)
        assertEquals(Step.SignIn, v.state.value.step)
        assertTrue(v.state.value.signIn.ownerNext)
        assertTrue(!v.state.value.consents.loaded)
    }

    @Test
    fun `a retried import keeps its key, so the stock is never loaded twice`() {
        val setup = FakeSetup().apply { importResult = ApiResult.Failure(ApiError.Timeout) }
        val saved = SavedStateHandle()
        val v = vm(signedIn(helper), FakeConsents(live(*ConsentOrder.toTypedArray())), setup = setup, saved = saved)
        v.helperPickShop(SHOP_ID)
        v.helperOwnerHere()
        v.readBill()
        v.loadBill()
        assertTrue(v.state.value.catalogue is CataloguePhase.Failed)
        setup.importResult = null
        v.loadBill()
        assertEquals(2, setup.importKeys.size)
        assertEquals(setup.importKeys[0], setup.importKeys[1])
    }

    @Test
    fun `a bill the server refuses shows each bad line and loads nothing`() {
        val problem = Problem(
            title = "The file has errors",
            status = 422,
            code = "import_invalid",
            errors = listOf(
                buildJsonObject {
                    put("row", JsonPrimitive(3))
                    put("message", JsonPrimitive("Not in the catalogue"))
                }
            )
        )
        val setup = FakeSetup().apply { importResult = ApiResult.Failure(ApiError.Http(422, problem)) }
        val v = vm(signedIn(helper), FakeConsents(live(*ConsentOrder.toTypedArray())), setup = setup)
        v.helperPickShop(SHOP_ID)
        v.helperOwnerHere()
        v.readBill()
        v.loadBill()
        val rejected = v.state.value.catalogue as CataloguePhase.Rejected
        assertEquals(listOf(RowError(3, "Not in the catalogue")), rejected.errors)
    }

    @Test
    fun `a shop that is already set up is not changed by the helper`() {
        val v = vm(signedIn(helper), setup = FakeSetup(onboardedAt = "2026-11-05T10:00:00Z"))
        v.helperPickShop(SHOP_ID)
        assertEquals(Step.HelperAlreadyDone(Shop.name), v.state.value.step)
    }

    @Test
    fun `the owner away means nothing is recorded`() {
        val consents = FakeConsents()
        val v = vm(signedIn(helper), consents)
        v.helperPickShop(SHOP_ID)
        v.helperOwnerLater()
        assertEquals(Step.HelperOwnerLater, v.state.value.step)
        assertTrue(consents.granted.isEmpty())
    }

    @Test
    fun `an owner account missing on the server is explained`() {
        val missing = ApiError.Http(422, Problem(title = "No owner", status = 422, code = "owner_missing"))
        val v = vm(signedIn(helper), FakeConsents().apply { grantFailure = missing })
        v.helperPickShop(SHOP_ID)
        v.helperOwnerHere()
        v.yes()
        assertEquals(ConsentPhase.Failed(missing), (v.state.value.step as Step.Consent).phase)
    }

    // ---------------------------------------------------------------- review fixes

    @Test
    fun `a second tap on Next does not skip the next unanswered page`() {
        val v = vm(signedIn(owner), FakeConsents())
        v.yes()
        v.next()
        v.next()
        val step = v.state.value.step as Step.Consent
        assertEquals(ConsentKind.NOTIFICATION_ACCESS, step.kind)
        assertEquals(ConsentPhase.Asking, step.phase)
    }

    @Test
    fun `a budget save that timed out is retried with the same key`() {
        val setup = FakeSetup().apply { setupResult = ApiResult.Failure(ApiError.Timeout) }
        val v = vm(signedIn(helper), FakeConsents(live(*ConsentOrder.toTypedArray())), setup = setup)
        v.helperPickShop(SHOP_ID)
        v.helperOwnerHere()
        v.catalogueNext()
        v.budgetSave()
        setup.setupResult = null
        v.budgetSave()
        assertEquals(setup.setupCalls[0].second, setup.setupCalls[1].second)
        assertEquals(Step.HandOff, v.state.value.step)
    }

    @Test
    fun `no stock is loaded when the owner said not now to data use`() {
        val setup = FakeSetup()
        val v = vm(signedIn(helper), FakeConsents(live(ConsentKind.MICROPHONE)), setup = setup)
        v.helperPickShop(SHOP_ID)
        v.helperOwnerHere()
        v.readBill()
        v.loadBill()
        assertTrue(setup.importKeys.isEmpty())
    }

    @Test
    fun `a helper reads live-or-not consent, not only the grants they witnessed`() {
        val consents = FakeConsents(live(ConsentKind.DATA_USE))
        val v = vm(signedIn(helper), consents)
        v.helperPickShop(SHOP_ID)
        assertEquals(1, consents.statusReads)
        assertTrue(v.state.value.consents.isLive(ConsentKind.DATA_USE))
    }

    @Test
    fun `the onboarding language is forgotten once onboarding is done`() {
        val sessions = FakeSessions(ApiResult.Ok(owner))
        val v = vm(sessions, FakeConsents(live(*ConsentOrder.toTypedArray())), FakeStore(OnboardingPrefs()))
        v.chooseLanguage("hi")
        sessions.state.value = session(owner.user.id)
        assertEquals(Step.Done, v.state.value.step)
        assertNull(v.state.value.chosenLanguage)
    }

    @Test
    fun `a tap on a consent page that is animating away does not answer the page now showing`() {
        val consents = FakeConsents()
        val v = vm(signedIn(owner), consents)
        val micPage = v.state.value.step as Step.Consent
        v.yes()
        v.next()
        // The microphone page is still sliding out; its buttons fire with its own step.
        v.consentYes(micPage)
        v.consentNo(micPage)
        v.consentNext(micPage.copy(phase = ConsentPhase.Granted))
        val now = v.state.value.step as Step.Consent
        assertEquals(ConsentKind.NOTIFICATION_ACCESS, now.kind)
        assertEquals(ConsentPhase.Asking, now.phase)
        assertEquals(listOf(ConsentKind.MICROPHONE to false), consents.granted)
    }

    @Test
    fun `an answer for another shop's page is ignored`() {
        val consents = FakeConsents()
        val v = vm(signedIn(owner), consents)
        val page = v.state.value.step as Step.Consent
        v.consentYes(page.copy(shopId = "another-shop"))
        assertTrue(consents.granted.isEmpty())
    }

    @Test
    fun `a sample bill already loaded for the shop says so and changes nothing`() {
        val setup = FakeSetup().apply {
            importResult =
                ApiResult.Ok(
                    ImportResult(
                        shopId = SHOP_ID,
                        rows = 0,
                        batchesCreated = 0,
                        batchesReused = 0,
                        lotsCreated = 0,
                        lotsToppedUp = 0,
                        alreadyLoaded = true
                    )
                )
        }
        val v = vm(signedIn(helper), FakeConsents(live(*ConsentOrder.toTypedArray())), setup = setup)
        v.helperPickShop(SHOP_ID)
        v.helperOwnerHere()
        v.readBill()
        v.loadBill()
        assertTrue((v.state.value.catalogue as CataloguePhase.Loaded).alreadyLoaded)
    }
}

private fun OnboardingViewModel.yes() = consentYes(state.value.step as Step.Consent)

private fun OnboardingViewModel.no() = consentNo(state.value.step as Step.Consent)

private fun OnboardingViewModel.next() = consentNext(state.value.step)

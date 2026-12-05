package com.teamterra.stockbridge.feature.onboarding

import com.teamterra.stockbridge.core.data.consent.ConsentRecord
import com.teamterra.stockbridge.core.data.onboarding.CounterMode
import com.teamterra.stockbridge.core.model.api.ConsentKind
import com.teamterra.stockbridge.core.model.api.Locale
import com.teamterra.stockbridge.core.model.api.Role
import com.teamterra.stockbridge.core.network.http.ApiResult
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class ShopSettingsViewModelTest {
    @get:Rule val main = MainDispatcherRule()

    private fun record(kind: ConsentKind) = ConsentRecord(kind, "c-${kind.name}", "2026-12-05T10:00:00Z", null)

    @Test
    fun `auto mode needs the microphone consent, and turning it off falls back to manual`() = runTest(main.dispatcher) {
        val consents = FakeConsents(mapOf(ConsentKind.MICROPHONE to record(ConsentKind.MICROPHONE)))
        val store = FakeStore()
        val sessions = FakeSessions(ApiResult.Ok(me(Role.SHOP_OWNER)))
        val vm = ShopSettingsViewModel(sessions, consents, store) { Locale.EN }
        val collected = backgroundScope.launchCollect(vm)
        vm.setCounterMode(CounterMode.Auto)
        assertEquals(CounterMode.Auto, vm.state.value.effectiveMode)
        vm.turnOff(ConsentKind.MICROPHONE)
        assertEquals(CounterMode.Manual, vm.state.value.effectiveMode)
        assertEquals(CounterMode.Manual, store.prefs.first().counterMode)
        // Without consent, choosing Auto does nothing.
        vm.setCounterMode(CounterMode.Auto)
        assertEquals(CounterMode.Manual, store.prefs.first().counterMode)
        collected.cancel()
    }

    @Test
    fun `turning a consent on goes through the API, then asks Android once`() = runTest(main.dispatcher) {
        val consents = FakeConsents()
        val vm = ShopSettingsViewModel(FakeSessions(ApiResult.Ok(me(Role.SHOP_OWNER))), consents, FakeStore()) { Locale.EN }
        val collected = backgroundScope.launchCollect(vm)
        vm.turnOn(ConsentKind.NOTIFICATION_ACCESS)
        assertEquals(listOf(ConsentKind.NOTIFICATION_ACCESS to false), consents.granted)
        assertEquals(ConsentKind.NOTIFICATION_ACCESS, vm.state.value.justGranted)
        vm.grantHandled()
        assertNull(vm.state.value.justGranted)
        collected.cancel()
    }

    @Test
    fun `a helper cannot change the owner's consent`() = runTest(main.dispatcher) {
        val consents = FakeConsents(mapOf(ConsentKind.DATA_USE to record(ConsentKind.DATA_USE)))
        val vm = ShopSettingsViewModel(FakeSessions(ApiResult.Ok(me(Role.HELPER))), consents, FakeStore()) { Locale.EN }
        val collected = backgroundScope.launchCollect(vm)
        vm.turnOff(ConsentKind.DATA_USE)
        assertTrue(consents.revoked.isEmpty())
        collected.cancel()
    }

    @Test
    fun `a withdrawal the server did not confirm stays off and can be tried again`() = runTest(main.dispatcher) {
        val consents = FakeConsents(mapOf(ConsentKind.MICROPHONE to record(ConsentKind.MICROPHONE))).apply {
            revokeFailure =
                com.teamterra.stockbridge.core.network.http.ApiError.Offline
        }
        val vm = ShopSettingsViewModel(FakeSessions(ApiResult.Ok(me(Role.SHOP_OWNER))), consents, FakeStore()) { Locale.EN }
        val collected = backgroundScope.launchCollect(vm)
        vm.turnOff(ConsentKind.MICROPHONE)
        assertTrue(ConsentKind.MICROPHONE in vm.state.value.consents.withdrawing)
        assertTrue(!vm.state.value.consents.micAllowed)
        consents.revokeFailure = null
        vm.turnOff(ConsentKind.MICROPHONE)
        assertEquals(2, consents.revoked.size)
        assertTrue(vm.state.value.consents.withdrawing.isEmpty())
        collected.cancel()
    }
}

private fun CoroutineScope.launchCollect(vm: ShopSettingsViewModel): Job = launch { vm.state.collect { } }

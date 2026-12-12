package com.teamterra.stockbridge.feature.counter

import com.teamterra.stockbridge.core.data.consent.ConsentState
import com.teamterra.stockbridge.core.data.onboarding.CounterMode
import com.teamterra.stockbridge.feature.counter.speech.ListenStatus
import com.teamterra.stockbridge.feature.counter.speech.StopReason

/**
 * How the counter service ends when something it needs goes away; null while it may go on listening.
 *
 * Only [StopReason.NoConsent] and [StopReason.NoPermission] may start again by themselves once that gate reopens
 * (`shouldAutoStart`), so neither is ever given for anything else (issue #56, consent):
 * - Manual mode is the owner's own choice to stop: plain Off, and only Start listens again.
 * - Another login or shop, or consents that were cleared (sign-out, a read that failed), never restart.
 * - [paused] by the owner: nothing that reopens may turn their Pause into listening, so it ends as Off too.
 */
internal fun gateEnd(shopId: String?, consents: ConsentState, mode: CounterMode, hasMic: Boolean, paused: Boolean = false): ListenStatus? =
    when {
        shopId == null -> ListenStatus.Stopped(StopReason.SignedOut)
        mode != CounterMode.Auto -> ListenStatus.Off
        consents.shopId == null || !consents.loaded -> ListenStatus.Stopped(StopReason.ConsentUnverified)
        consents.shopId != shopId -> ListenStatus.Stopped(StopReason.SignedOut)
        paused && (!consents.micAllowed || !hasMic) -> ListenStatus.Off
        !consents.micAllowed -> ListenStatus.Stopped(StopReason.NoConsent)
        !hasMic -> ListenStatus.Stopped(StopReason.NoPermission)
        else -> null
    }

package com.teamterra.stockbridge.feature.onboarding

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.teamterra.stockbridge.core.designsystem.component.GlideTransitions
import com.teamterra.stockbridge.core.designsystem.component.rememberGlide
import com.teamterra.stockbridge.core.designsystem.component.rememberReducedMotion
import com.teamterra.stockbridge.core.model.api.ConsentKind
import com.teamterra.stockbridge.core.ui.AppLanguage
import com.teamterra.stockbridge.core.ui.Speaker
import com.teamterra.stockbridge.core.ui.rememberSpeaker
import kotlinx.coroutines.delay

/**
 * The shop app's onboarding, step by step. Steps change with Glide (task 32c): the next step slides in over the last,
 * and going back reverses it, the leaving page on top. The app's language changes after that settles, so the page
 * re-draws in the new language without cutting the motion.
 */
@Composable
fun OnboardingHost(vm: OnboardingViewModel) {
    val ui by vm.state.collectAsStateWithLifecycle()
    val (speaker, speakerReady) = rememberSpeaker()
    val effects = rememberConsentEffects()
    val reduced = rememberReducedMotion()
    val glide = rememberGlide()

    // Apply the chosen language once the next page has glided in and settled.
    val chosen = ui.chosenLanguage
    LaunchedEffect(chosen, ui.step) {
        if (chosen != null && ui.step !is Step.Language && chosen != AppLanguage.current().tag) {
            if (!reduced) delay(LOCALE_AFTER_TRANSITION_MS)
            AppLanguage.entries.firstOrNull { it.tag == chosen }?.let { AppLanguage.set(it) }
        }
    }

    BackHandler(enabled = ui.step.backTarget() != null) { ui.step.backTarget()?.invoke(vm) }

    CompositionLocalProvider(LocalConsentEffects provides effects) {
        AnimatedContent(
            targetState = ui.step,
            contentKey = { it.key() },
            transitionSpec = { stepChange(initialState, targetState, glide) },
            label = "onboarding"
        ) { step ->
            // The page animating away still draws for a moment: it takes no taps, so nothing on it can answer.
            val leaving = transition.targetState != EnterExitState.Visible
            Box(Modifier.fillMaxSize()) {
                StepContent(vm, ui, step, speaker, speakerReady)
                if (leaving) Box(Modifier.matchParentSize().consumeAllTouches())
            }
        }
    }
}

@Composable
private fun StepContent(vm: OnboardingViewModel, ui: OnboardingUi, step: Step, speaker: Speaker, speakerReady: Boolean) {
    val helperOrg = ui.me?.user?.helperOrg
    val shopName = ui.shop?.name.orEmpty()
    val topLine: @Composable () -> Unit = { if (helperOrg != null) HelperBadge(helperOrg) }
    val tag = AppLanguage.current().tag
    val signOut = stringResource(R.string.ob_sign_out) to vm::signOut
    when (step) {
        Step.Loading, Step.Done -> LoadingScreen()

        Step.Language -> LanguageScreen(ui.chosenLanguage, vm::chooseLanguage, speaker, speakerReady)

        Step.SignIn ->
            SignInScreen(
                ui.signIn,
                vm::requestCode,
                vm::verifyCode,
                vm::changeNumber,
                topLine = { LanguageLine(ui.chosenLanguage ?: tag) },
                onBack = vm::backToLanguage
            )

        is Step.Consent ->
            ConsentScreen(
                step,
                distributorName = ui.me?.distributor?.name.orEmpty(),
                onYes = { vm.consentYes(step) },
                onNo = { vm.consentNo(step) },
                onNext = { vm.consentNext(step) },
                speaker = speaker,
                languageTag = tag,
                topLine = topLine
            )

        is Step.ManualOnly -> DeclinedScreen(dataUse = false, onContinue = { vm.consentNext(step) }, topLine = topLine)

        is Step.DataDeclined -> DeclinedScreen(dataUse = true, onContinue = { vm.consentNext(step) }, topLine = topLine)

        Step.Review -> ReviewScreen(ui.consents, ui.reviewError, vm::reviewTurnOff, vm::reviewDone)

        Step.HelperShop -> HelperShopScreen(ui.me?.shops.orEmpty(), ui.me?.user?.name.orEmpty(), vm::helperPickShop, vm::signOut, topLine)

        is Step.HelperAlreadyDone ->
            MessageScreen(
                stringResource(R.string.ob_helper_done_title, step.shopName),
                stringResource(R.string.ob_helper_done_body),
                stringResource(R.string.ob_back) to vm::helperBackToShops,
                signOut,
                topLine,
                onBack = vm::helperBackToShops
            )

        Step.HelperOwner -> HelperOwnerScreen(shopName, vm::helperOwnerHere, vm::helperOwnerLater, topLine, onBack = vm::helperBackToShops)

        Step.HelperOwnerLater ->
            MessageScreen(
                stringResource(R.string.ob_helper_owner_title),
                stringResource(R.string.ob_helper_owner_later),
                stringResource(R.string.ob_back) to vm::helperBackToShops,
                signOut,
                topLine,
                onBack = vm::helperBackToShops
            )

        Step.Catalogue -> CatalogueScreen(
            ui.catalogue,
            ui.consents.isLive(ConsentKind.DATA_USE),
            vm::readBill,
            vm::loadBill,
            vm::catalogueNext,
            topLine
        )

        Step.Budget -> BudgetScreen(
            ui.budget,
            ui.consents.isLive(ConsentKind.DATA_USE),
            vm::budgetChange,
            vm::budgetSave,
            vm::budgetSkip,
            topLine
        )

        Step.HandOff ->
            HandOffScreen(
                shopName,
                ui.consents,
                itemsLoaded = (ui.catalogue as? CataloguePhase.Loaded)?.rows,
                budgetPaise = ui.budget.paise.takeIf { ui.budget.saved },
                onHandOver = vm::handOver,
                topLine = topLine
            )

        Step.NoShop -> MessageScreen(stringResource(R.string.ob_no_shop_title), stringResource(R.string.ob_no_shop_body), signOut)

        Step.WrongRole -> MessageScreen(stringResource(R.string.ob_wrong_role_title), stringResource(R.string.ob_wrong_role_body), signOut)

        Step.NeedsOwner -> MessageScreen(
            stringResource(R.string.ob_needs_owner_title),
            stringResource(R.string.ob_needs_owner_body),
            signOut
        )

        is Step.Failed -> MessageScreen(
            stringResource(R.string.ob_err_generic),
            apiErrorText(step.error),
            stringResource(R.string.ob_try_again) to vm::resolve,
            signOut
        )
    }
}

/** The page identity for the transition: a consent page changing phase (asking, saving, stamped) does not slide. */
private fun Step.key(): Any = when (this) {
    is Step.Consent -> "consent-${kind.name}-$assisted"
    is Step.Failed -> "failed"
    else -> this::class
}

/**
 * Where a step sits in onboarding's order, for the direction of the Glide: a later step slides in over an earlier one,
 * an earlier one comes back from under it. Null for the pages that simply appear (loading, failures, the end
 * messages). The decline pages follow their consent: the microphone is always asked first, data use last.
 */
internal fun Step.rank(): Float? = when (this) {
    Step.Language -> 0f
    Step.SignIn -> 1f
    Step.HelperShop -> 2f
    is Step.HelperAlreadyDone, Step.HelperOwner -> 3f
    Step.HelperOwnerLater -> 4f
    is Step.Consent -> CONSENT_RANK + number
    is Step.ManualOnly -> CONSENT_RANK + DECLINE_AFTER_FIRST
    is Step.DataDeclined -> CONSENT_RANK + ConsentOrder.size + DECLINE_AFTER_FIRST - 1f
    Step.Review -> AFTER_CONSENT_RANK
    Step.Catalogue -> AFTER_CONSENT_RANK + 1f
    Step.Budget -> AFTER_CONSENT_RANK + 2f
    Step.HandOff -> AFTER_CONSENT_RANK + 3f
    Step.Loading, Step.Done, Step.NoShop, Step.WrongRole, Step.NeedsOwner, is Step.Failed -> null
}

/** Glide forwards or back by rank; equal ranks count as forwards. A page without a rank simply changes. */
internal fun stepDirection(from: Step, to: Step): StepMove? {
    val a = from.rank() ?: return null
    val b = to.rank() ?: return null
    return if (b < a) StepMove.Back else StepMove.Forward
}

internal enum class StepMove { Forward, Back }

private fun stepChange(from: Step, to: Step, glide: GlideTransitions): ContentTransform {
    val z = to.rank() ?: 0f
    return when (stepDirection(from, to)) {
        StepMove.Forward -> (glide.enter togetherWith glide.exit).apply { targetContentZIndex = z }
        StepMove.Back -> (glide.popEnter togetherWith glide.popExit).apply { targetContentZIndex = z }
        null -> EnterTransition.None togetherWith ExitTransition.None
    }
}

/**
 * System back inside onboarding: only where going back can't undo something already saved (sign-in handles its own:
 * code to number, number to language). A consent page never goes back: its answer is saved.
 */
private fun Step.backTarget(): ((OnboardingViewModel) -> Unit)? = when (this) {
    Step.HelperOwner, Step.HelperOwnerLater, is Step.HelperAlreadyDone -> { vm -> vm.helperBackToShops() }
    else -> null
}

/** Swallows every pointer event, so the page under it can't be tapped. */
private fun Modifier.consumeAllTouches(): Modifier = pointerInput(Unit) {
    awaitPointerEventScope {
        while (true) awaitPointerEvent(PointerEventPass.Initial).changes.forEach { it.consume() }
    }
}

private const val CONSENT_RANK = 10f
private const val AFTER_CONSENT_RANK = 20f

/** A decline page sits just after its consent page. */
private const val DECLINE_AFTER_FIRST = 1.5f

/** Glide settles in under 0.6 s (GlideTest): the language changes once the page is still. */
private const val LOCALE_AFTER_TRANSITION_MS = 700L

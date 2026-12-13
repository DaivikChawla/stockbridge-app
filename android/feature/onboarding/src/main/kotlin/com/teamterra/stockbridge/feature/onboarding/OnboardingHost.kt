@file:OptIn(ExperimentalSharedTransitionApi::class)

package com.teamterra.stockbridge.feature.onboarding

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.IntOffset
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.teamterra.stockbridge.core.designsystem.component.rememberReducedMotion
import com.teamterra.stockbridge.core.model.api.ConsentKind
import com.teamterra.stockbridge.core.ui.AppLanguage
import com.teamterra.stockbridge.core.ui.Speaker
import com.teamterra.stockbridge.core.ui.rememberSpeaker
import kotlinx.coroutines.delay

/**
 * The shop app's onboarding, step by step. Steps slide in on the M3 Expressive spatial spring; the chosen language
 * travels from its tile into the next page's header (a shared element); the app's language changes after that
 * transition settles, so the page re-draws in the new language without cutting the motion.
 */
@Composable
fun OnboardingHost(vm: OnboardingViewModel) {
    val ui by vm.state.collectAsStateWithLifecycle()
    val (speaker, speakerReady) = rememberSpeaker()
    val effects = rememberConsentEffects()
    val reduced = rememberReducedMotion()
    val spatial = MaterialTheme.motionScheme.defaultSpatialSpec<IntOffset>()
    val fade = MaterialTheme.motionScheme.defaultEffectsSpec<Float>()

    // Apply the chosen language once the tile has landed in the next header.
    val chosen = ui.chosenLanguage
    LaunchedEffect(chosen, ui.step) {
        if (chosen != null && ui.step !is Step.Language && chosen != AppLanguage.current().tag) {
            if (!reduced) delay(LOCALE_AFTER_TRANSITION_MS)
            AppLanguage.entries.firstOrNull { it.tag == chosen }?.let { AppLanguage.set(it) }
        }
    }

    BackHandler(enabled = ui.step.backTarget() != null) { ui.step.backTarget()?.invoke(vm) }

    CompositionLocalProvider(LocalConsentEffects provides effects) {
        SharedTransitionLayout {
            AnimatedContent(
                targetState = ui.step,
                contentKey = { it.key() },
                transitionSpec = {
                    if (reduced) {
                        fadeIn(fade) togetherWith fadeOut(fade)
                    } else {
                        (slideInHorizontally(spatial) { it / SLIDE_FRACTION } + fadeIn(fade)) togetherWith
                            (slideOutHorizontally(spatial) { -it / SLIDE_FRACTION } + fadeOut(fade))
                    }
                },
                label = "onboarding"
            ) { step ->
                val scopes = SharedScopes(this@SharedTransitionLayout, this@AnimatedContent)
                // The page animating away still draws for a moment: it takes no taps, so nothing on it can answer.
                val leaving = transition.targetState != EnterExitState.Visible
                Box(Modifier.fillMaxSize()) {
                    StepContent(vm, ui, step, speaker, speakerReady, scopes)
                    if (leaving) Box(Modifier.matchParentSize().consumeAllTouches())
                }
            }
        }
    }
}

@Composable
private fun StepContent(
    vm: OnboardingViewModel,
    ui: OnboardingUi,
    step: Step,
    speaker: Speaker,
    speakerReady: Boolean,
    scopes: SharedScopes
) {
    val helperOrg = ui.me?.user?.helperOrg
    val shopName = ui.shop?.name.orEmpty()
    val topLine: @Composable () -> Unit = { if (helperOrg != null) HelperBadge(helperOrg) }
    val tag = AppLanguage.current().tag
    val signOut = stringResource(R.string.ob_sign_out) to vm::signOut
    when (step) {
        Step.Loading, Step.Done -> LoadingScreen()

        Step.Language -> LanguageScreen(ui.chosenLanguage, vm::chooseLanguage, speaker, speakerReady, scopes)

        Step.SignIn ->
            SignInScreen(
                ui.signIn,
                vm::requestCode,
                vm::verifyCode,
                vm::changeNumber,
                topLine = { LanguageLine(ui.chosenLanguage ?: tag, scopes) },
                demoPhone = "90000 00101",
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

private const val SLIDE_FRACTION = 6
private const val LOCALE_AFTER_TRANSITION_MS = 700L

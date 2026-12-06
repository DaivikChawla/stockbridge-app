package com.teamterra.stockbridge.feature.onboarding

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.teamterra.stockbridge.core.data.consent.ConsentRecord
import com.teamterra.stockbridge.core.data.consent.ConsentState
import com.teamterra.stockbridge.core.data.onboarding.CounterMode
import com.teamterra.stockbridge.core.designsystem.component.StockbridgePreviews
import com.teamterra.stockbridge.core.designsystem.theme.StockbridgeTheme
import com.teamterra.stockbridge.core.model.api.ConsentKind
import com.teamterra.stockbridge.core.model.api.ShopBrief
import com.teamterra.stockbridge.core.ui.SilentSpeaker

// Every onboarding screen in light, dark, Hindi and 200% font (@StockbridgePreviews). Shop names are the
// Bengaluru demo route's; numbers come from the sample bill.

private val previewNames =
    listOf(
        "Parle-G ₹10",
        "Maggi 70 g",
        "Tata Salt 1 kg",
        "Surf Excel ₹10",
        "Dairy Milk ₹10",
        "Colgate 100 g",
        "Lay's ₹10",
        "Bournvita 500 g"
    )
private val previewMrp = listOf(1000, 1400, 2800, 1000, 1000, 5800, 1000, 24500)
private val previewLines =
    SampleBill.lines.mapIndexed { i, l -> BillLine(l.itemId, previewNames[i], previewMrp[i], l.batchCode, l.expiryOn, l.qty) }
private val record = ConsentRecord(ConsentKind.MICROPHONE, "c1", "2026-12-05T10:12:00Z", "helper")

@Composable
private fun Frame(content: @Composable () -> Unit) = StockbridgeTheme { content() }

@StockbridgePreviews
@Composable
private fun LanguagePreview() = Frame { LanguageScreen("en", {}, SilentSpeaker, false) }

@StockbridgePreviews
@Composable
private fun SignInPreview() = Frame { SignInScreen(SignInUi(), {}, {}, {}, topLine = { LanguageLine("en", null) }) }

@StockbridgePreviews
@Composable
private fun SignInCodePreview() = Frame {
    SignInScreen(SignInUi(SignInPhase.EnterCode("+919000000101", simulated = true, baseUrl = ""), ownerNext = true), {}, {}, {})
}

@StockbridgePreviews
@Composable
private fun ConsentMicPreview() = Frame {
    ConsentScreen(Step.Consent(ConsentKind.MICROPHONE, 1, 3, false, ConsentPhase.Asking), "Nandi Distributors", {
    }, {}, {}, SilentSpeaker, "en")
}

@StockbridgePreviews
@Composable
private fun ConsentAlertsGrantedPreview() = Frame {
    ConsentScreen(
        Step.Consent(ConsentKind.NOTIFICATION_ACCESS, 2, 3, true, ConsentPhase.Granted),
        "Nandi Distributors",
        {},
        {},
        {},
        SilentSpeaker,
        "en",
        topLine = { HelperBadge("JanAI Café, Jayanagar 9th Block") }
    )
}

@StockbridgePreviews
@Composable
private fun ConsentDataPreview() = Frame {
    ConsentScreen(Step.Consent(ConsentKind.DATA_USE, 3, 3, false, ConsentPhase.Asking), "Nandi Distributors", {
    }, {}, {}, SilentSpeaker, "en")
}

@StockbridgePreviews
@Composable
private fun ManualOnlyPreview() = Frame { DeclinedScreen(dataUse = false, onContinue = {}) }

@StockbridgePreviews
@Composable
private fun ReviewPreview() = Frame { ReviewScreen(ConsentState("s", true, mapOf(ConsentKind.MICROPHONE to record)), null, {}, {}) }

@StockbridgePreviews
@Composable
private fun HelperShopPreview() = Frame {
    HelperShopScreen(
        listOf(ShopBrief("a", "Balaji Kirana", "r"), ShopBrief("b", "Brindavan Super Mart", "r")),
        "Shalini M",
        {},
        {},
        topLine = { HelperBadge("JanAI Café, Jayanagar 9th Block") }
    )
}

@StockbridgePreviews
@Composable
private fun CatalogueFoundPreview() = Frame { CatalogueScreen(CataloguePhase.Found(previewLines), true, {}, {}, {}, topLine = {}) }

@StockbridgePreviews
@Composable
private fun CatalogueLoadedPreview() = Frame {
    CatalogueScreen(CataloguePhase.Loaded(previewLines, previewLines.size), true, {}, {}, {}, topLine = {})
}

@StockbridgePreviews
@Composable
private fun BudgetPreview() = Frame { BudgetScreen(BudgetUi(paise = 350_000L), dataUseLive = true, {}, {}, {}, topLine = {}) }

@StockbridgePreviews
@Composable
private fun HandOffPreview() = Frame {
    HandOffScreen(
        "Balaji Kirana",
        ConsentState("s", true, mapOf(ConsentKind.MICROPHONE to record, ConsentKind.DATA_USE to record.copy(kind = ConsentKind.DATA_USE))),
        itemsLoaded = 8,
        budgetPaise = 350_000L,
        onHandOver = {},
        topLine = {}
    )
}

@StockbridgePreviews
@Composable
private fun NoShopPreview() = Frame {
    MessageScreen(
        stringResource(R.string.ob_no_shop_title),
        stringResource(R.string.ob_no_shop_body),
        stringResource(R.string.ob_sign_out) to {}
    )
}

@StockbridgePreviews
@Composable
private fun SettingsSectionsPreview() = Frame {
    Column(Modifier.padding(StockbridgeTheme.spacing.gutter)) {
        ShopSettingsContent(
            ShopSettingsUi(
                consents = ConsentState(
                    "s",
                    true,
                    mapOf(ConsentKind.DATA_USE to record.copy(kind = ConsentKind.DATA_USE, assistedByUserId = null))
                ),
                counterMode = CounterMode.Manual
            ),
            {
            },
            {},
            {},
            {},
            {},
            {}
        )
    }
}

@StockbridgePreviews
@Composable
private fun AboutPreview() = Frame { Column(Modifier.padding(StockbridgeTheme.spacing.gutter)) { AboutContent() } }

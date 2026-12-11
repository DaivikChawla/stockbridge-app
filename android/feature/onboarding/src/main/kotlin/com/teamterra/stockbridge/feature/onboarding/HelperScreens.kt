package com.teamterra.stockbridge.feature.onboarding

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import com.teamterra.stockbridge.core.data.consent.ConsentState
import com.teamterra.stockbridge.core.designsystem.R as DsR
import com.teamterra.stockbridge.core.designsystem.component.AmountText
import com.teamterra.stockbridge.core.designsystem.component.ButtonKind
import com.teamterra.stockbridge.core.designsystem.component.LoadingState
import com.teamterra.stockbridge.core.designsystem.component.PaperChit
import com.teamterra.stockbridge.core.designsystem.component.RedHand
import com.teamterra.stockbridge.core.designsystem.component.RubberStamp
import com.teamterra.stockbridge.core.designsystem.component.SimulatedTag
import com.teamterra.stockbridge.core.designsystem.component.StampTone
import com.teamterra.stockbridge.core.designsystem.component.StatusTag
import com.teamterra.stockbridge.core.designsystem.component.StockbridgeButton
import com.teamterra.stockbridge.core.designsystem.component.TagTone
import com.teamterra.stockbridge.core.designsystem.component.formatRupees
import com.teamterra.stockbridge.core.designsystem.component.pressScale
import com.teamterra.stockbridge.core.designsystem.theme.StockbridgeShapeTokens
import com.teamterra.stockbridge.core.designsystem.theme.StockbridgeTextRoles
import com.teamterra.stockbridge.core.designsystem.theme.StockbridgeTheme
import com.teamterra.stockbridge.core.designsystem.theme.tabularFigures
import com.teamterra.stockbridge.core.model.api.ConsentKind
import com.teamterra.stockbridge.core.model.api.ShopBrief

/** "JanAI Café helper: Jayanagar 9th Block" under the wordmark on every helper page. */
@Composable
fun HelperBadge(org: String) {
    StatusTag(stringResource(R.string.ob_helper_badge, org), TagTone.Info, DsR.drawable.sb_ic_handshake)
}

@Composable
fun HelperShopScreen(
    shops: List<ShopBrief>,
    helperName: String,
    onPick: (String) -> Unit,
    onSignOut: () -> Unit,
    topLine: @Composable () -> Unit
) {
    val spacing = StockbridgeTheme.spacing
    OnboardingPage(topLine = topLine, buttons = { QuietButton(stringResource(R.string.ob_sign_out), onSignOut) }) {
        PageTitle(stringResource(R.string.ob_helper_shop_title))
        PageBody(stringResource(R.string.ob_helper_shop_body))
        shops.forEach { shop ->
            val source = remember { MutableInteractionSource() }
            Surface(
                onClick = { onPick(shop.id) },
                color = StockbridgeTheme.colors.card,
                contentColor = StockbridgeTheme.colors.ink,
                shape = StockbridgeShapeTokens.card,
                border = androidx.compose.foundation.BorderStroke(spacing.xxs / 2, StockbridgeTheme.colors.rule),
                modifier = Modifier.fillMaxWidth().heightIn(min = spacing.xxxl + spacing.l).pressScale(source).testTag("shop-${shop.id}"),
                interactionSource = source
            ) {
                Row(Modifier.padding(horizontal = spacing.l, vertical = spacing.m), verticalAlignment = Alignment.CenterVertically) {
                    Icon(painterResource(DsR.drawable.sb_ic_storefront), contentDescription = null, modifier = Modifier.size(spacing.xl))
                    Spacer(Modifier.width(spacing.m))
                    Text(shop.name, style = MaterialTheme.typography.headlineSmall, modifier = Modifier.weight(1f))
                    Icon(painterResource(DsR.drawable.sb_ic_chevron_right), contentDescription = null)
                }
            }
        }
        Text(
            stringResource(R.string.ob_helper_sign_out_note, helperName),
            style = MaterialTheme.typography.bodySmall,
            color = StockbridgeTheme.colors.inkSoft
        )
    }
}

@Composable
fun HelperOwnerScreen(
    shopName: String,
    onYes: () -> Unit,
    onLater: () -> Unit,
    topLine: @Composable () -> Unit,
    onBack: (() -> Unit)? = null
) {
    OnboardingPage(
        topLine = topLine,
        onBack = onBack,
        buttons = {
            MainButton(stringResource(R.string.ob_helper_owner_yes), onYes)
            QuietButton(stringResource(R.string.ob_helper_owner_no), onLater)
        }
    ) {
        Text(shopName, style = MaterialTheme.typography.titleLarge, color = StockbridgeTheme.colors.inkSoft)
        PageTitle(stringResource(R.string.ob_helper_owner_title))
        PageBody(stringResource(R.string.ob_helper_owner_body))
    }
}

/** Load the shop's items from a distributor bill. Reading the photo is Simulated: a sample bill is used. */
@Composable
fun CatalogueScreen(
    phase: CataloguePhase,
    dataUseLive: Boolean,
    onRead: () -> Unit,
    onLoad: () -> Unit,
    onNext: () -> Unit,
    topLine: @Composable () -> Unit
) {
    val spacing = StockbridgeTheme.spacing
    val lines =
        when (phase) {
            is CataloguePhase.Found -> phase.lines
            is CataloguePhase.Loading -> phase.lines
            is CataloguePhase.Loaded -> phase.lines
            is CataloguePhase.Rejected -> phase.lines
            is CataloguePhase.Failed -> phase.lines
            else -> null
        }
    OnboardingPage(
        stepText = null,
        topLine = topLine,
        buttons = {
            if (!dataUseLive) {
                MainButton(stringResource(R.string.ob_cat_skip), onNext)
                return@OnboardingPage
            }
            when (phase) {
                CataloguePhase.Ready, CataloguePhase.Reading -> {
                    StockbridgeButton(
                        stringResource(R.string.ob_cat_shoot),
                        onRead,
                        Modifier.fillMaxWidth(),
                        enabled =
                            phase == CataloguePhase.Ready
                    )
                    QuietButton(stringResource(R.string.ob_cat_skip), onNext)
                }

                is CataloguePhase.Found, is CataloguePhase.Loading -> {
                    MainButton(stringResource(R.string.ob_cat_load), onLoad, enabled = phase is CataloguePhase.Found, confirms = true)
                    QuietButton(stringResource(R.string.ob_cat_skip), onNext, enabled = phase is CataloguePhase.Found)
                }

                is CataloguePhase.Loaded -> MainButton(stringResource(R.string.ob_next), onNext)

                is CataloguePhase.Rejected -> QuietButton(stringResource(R.string.ob_cat_skip), onNext)

                is CataloguePhase.Failed -> {
                    MainButton(stringResource(R.string.ob_try_again), if (lines == null) onRead else onLoad)
                    QuietButton(stringResource(R.string.ob_cat_skip), onNext)
                }
            }
        }
    ) {
        PageTitle(stringResource(R.string.ob_cat_title))
        PageBody(stringResource(R.string.ob_cat_body))
        if (!dataUseLive) StatusTag(stringResource(R.string.ob_cat_needs_data), TagTone.Warning, DsR.drawable.sb_ic_info)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(spacing.s)) {
            SimulatedTag()
            Text(
                stringResource(R.string.ob_cat_sim_note),
                style = MaterialTheme.typography.bodySmall,
                color = StockbridgeTheme.colors.inkSoft,
                modifier = Modifier.weight(1f)
            )
        }
        if (phase == CataloguePhase.Reading || phase is CataloguePhase.Loading) LoadingState()
        if (lines != null) {
            PaperChit {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        pluralStringResource(R.plurals.ob_cat_found, lines.size, lines.size),
                        style = MaterialTheme.typography.titleLarge,
                        modifier = Modifier.weight(1f)
                    )
                    if (phase is CataloguePhase.Loaded) RubberStamp(stringResource(R.string.ob_stamp_yes), StampTone.Yes, land = true)
                }
                Spacer(Modifier.size(spacing.s))
                lines.forEachIndexed { i, line ->
                    if (i > 0) HorizontalDivider(color = StockbridgeTheme.colors.rule)
                    BillRow(line)
                }
            }
            if (phase is CataloguePhase.Found) Text(stringResource(R.string.ob_cat_check), style = MaterialTheme.typography.bodyMedium)
        }
        when (phase) {
            is CataloguePhase.Loaded ->
                RedHand(
                    if (phase.alreadyLoaded) {
                        stringResource(
                            R.string.ob_cat_already
                        )
                    } else {
                        pluralStringResource(R.plurals.ob_cat_loaded, phase.rows, phase.rows)
                    },
                    Modifier.semantics {
                        liveRegion =
                            LiveRegionMode.Polite
                    }
                )

            is CataloguePhase.Rejected -> {
                ErrorLine(stringResource(R.string.ob_cat_errors))
                phase.errors.forEach {
                    Text(stringResource(R.string.ob_cat_row_error, it.row, it.message), style = MaterialTheme.typography.bodyMedium)
                }
            }

            is CataloguePhase.Failed -> ErrorLine(apiErrorText(phase.error))

            else -> Unit
        }
    }
}

@Composable
private fun BillRow(line: BillLine) {
    val spacing = StockbridgeTheme.spacing
    Row(Modifier.padding(vertical = spacing.s), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(line.name, style = MaterialTheme.typography.titleMedium)
            Text(
                line.batchCode,
                style = StockbridgeTextRoles.code.copy(
                    fontSize = MaterialTheme.typography.labelLarge.fontSize,
                    lineHeight = MaterialTheme.typography.labelLarge.lineHeight
                ),
                color = StockbridgeTheme.colors.inkSoft
            )
            Text(
                stringResource(R.string.ob_cat_best_before, formatDay(line.expiryOn)),
                style = MaterialTheme.typography.bodySmall,
                color = StockbridgeTheme.colors.inkSoft
            )
        }
        Column(horizontalAlignment = Alignment.End) {
            Text(
                pluralStringResource(R.plurals.ob_cat_qty, line.qty, line.qty),
                style = MaterialTheme.typography.titleMedium.tabularFigures()
            )
            Text(
                formatRupees(line.mrpPaise.toLong()),
                style = MaterialTheme.typography.bodySmall.tabularFigures(),
                color = StockbridgeTheme.colors.inkSoft
            )
        }
    }
}

@Composable
fun BudgetScreen(
    budget: BudgetUi,
    dataUseLive: Boolean,
    onChange: (Long) -> Unit,
    onSave: () -> Unit,
    onSkip: () -> Unit,
    topLine: @Composable () -> Unit
) {
    val spacing = StockbridgeTheme.spacing
    OnboardingPage(
        topLine = topLine,
        buttons = {
            if (dataUseLive) {
                MainButton(stringResource(R.string.ob_budget_save), onSave, enabled = !budget.saving, confirms = true)
            } else {
                MainButton(stringResource(R.string.ob_budget_skip), onSkip)
            }
        }
    ) {
        PageTitle(stringResource(R.string.ob_budget_title))
        PageBody(stringResource(R.string.ob_budget_body))
        if (dataUseLive) {
            PaperChit {
                AmountText(
                    budget.paise,
                    style = StockbridgeTextRoles.numberHero.copy(
                        fontSize = MaterialTheme.typography.displayMedium.fontSize,
                        lineHeight = MaterialTheme.typography.displayMedium.lineHeight
                    ),
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }.testTag("budget")
                )
                Spacer(Modifier.size(spacing.m))
                Row(horizontalArrangement = Arrangement.spacedBy(spacing.s)) {
                    StockbridgeButton(
                        stringResource(R.string.ob_budget_less),
                        { onChange(-BudgetUi.STEP_PAISE) },
                        Modifier.weight(1f),
                        kind = ButtonKind.Outlined,
                        enabled = budget.paise > BudgetUi.MIN_PAISE && !budget.saving
                    )
                    StockbridgeButton(
                        stringResource(R.string.ob_budget_more),
                        { onChange(BudgetUi.STEP_PAISE) },
                        Modifier.weight(1f),
                        kind = ButtonKind.Outlined,
                        enabled = budget.paise < BudgetUi.MAX_PAISE && !budget.saving
                    )
                }
            }
            if (budget.saving) LoadingState()
            budget.error?.let { ErrorLine(apiErrorText(it)) }
        } else {
            StatusTag(stringResource(R.string.ob_budget_needs_data), TagTone.Warning, DsR.drawable.sb_ic_info)
        }
    }
}

@Composable
fun HandOffScreen(
    shopName: String,
    consents: ConsentState,
    itemsLoaded: Int?,
    budgetPaise: Long?,
    onHandOver: () -> Unit,
    topLine: @Composable () -> Unit
) {
    val spacing = StockbridgeTheme.spacing
    OnboardingPage(topLine = topLine, buttons = { MainButton(stringResource(R.string.ob_handoff_go), onHandOver, confirms = true) }) {
        PageTitle(stringResource(R.string.ob_handoff_title))
        PageBody(stringResource(R.string.ob_handoff_body, shopName))
        PaperChit {
            Text(shopName, style = MaterialTheme.typography.headlineSmall)
            Spacer(Modifier.size(spacing.s))
            ConsentOrder.forEach { kind -> SummaryStampRow(kind, consents.isLive(kind)) }
            HorizontalDivider(color = StockbridgeTheme.colors.rule)
            SummaryRow(stringResource(R.string.ob_handoff_items), itemsLoaded?.toString() ?: stringResource(R.string.ob_handoff_not_set))
            SummaryRow(
                stringResource(R.string.ob_handoff_budget),
                budgetPaise?.let { formatRupees(it) } ?: stringResource(R.string.ob_handoff_not_set)
            )
        }
    }
}

@Composable
private fun SummaryStampRow(kind: ConsentKind, yes: Boolean) {
    val spacing = StockbridgeTheme.spacing
    Row(Modifier.fillMaxWidth().padding(vertical = spacing.xs), verticalAlignment = Alignment.CenterVertically) {
        Icon(painterResource(consentIcon(kind)), contentDescription = null, modifier = Modifier.size(spacing.l + spacing.xs))
        Spacer(Modifier.width(spacing.m))
        Text(stringResource(kind.label()), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        RubberStamp(stringResource(if (yes) R.string.ob_stamp_yes else R.string.ob_stamp_no), if (yes) StampTone.Yes else StampTone.Refused)
    }
}

@Composable
private fun SummaryRow(label: String, value: String) {
    val spacing = StockbridgeTheme.spacing
    Row(Modifier.fillMaxWidth().padding(vertical = spacing.s), verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        Text(value, style = MaterialTheme.typography.headlineSmall.tabularFigures())
    }
}

/** "20 May 2027" from 2027-05-20. */
internal fun formatDay(iso: String): String = runCatching {
    java.time.LocalDate.parse(iso).format(java.time.format.DateTimeFormatter.ofPattern("d MMM yyyy"))
}.getOrDefault(iso)

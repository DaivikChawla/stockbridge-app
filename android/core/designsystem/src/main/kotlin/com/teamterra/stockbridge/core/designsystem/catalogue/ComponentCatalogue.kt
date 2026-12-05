package com.teamterra.stockbridge.core.designsystem.catalogue

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import com.teamterra.stockbridge.core.designsystem.R
import com.teamterra.stockbridge.core.designsystem.component.AmountText
import com.teamterra.stockbridge.core.designsystem.component.AnswerChips
import com.teamterra.stockbridge.core.designsystem.component.ButtonKind
import com.teamterra.stockbridge.core.designsystem.component.EmptyState
import com.teamterra.stockbridge.core.designsystem.component.ErrorState
import com.teamterra.stockbridge.core.designsystem.component.Fate
import com.teamterra.stockbridge.core.designsystem.component.FateTag
import com.teamterra.stockbridge.core.designsystem.component.LoadingState
import com.teamterra.stockbridge.core.designsystem.component.LotCode
import com.teamterra.stockbridge.core.designsystem.component.RedHand
import com.teamterra.stockbridge.core.designsystem.component.RubberStamp
import com.teamterra.stockbridge.core.designsystem.component.SimulatedTag
import com.teamterra.stockbridge.core.designsystem.component.StampTone
import com.teamterra.stockbridge.core.designsystem.component.StatusTag
import com.teamterra.stockbridge.core.designsystem.component.StockbridgeButton
import com.teamterra.stockbridge.core.designsystem.component.StockbridgePreviews
import com.teamterra.stockbridge.core.designsystem.component.TagTone
import com.teamterra.stockbridge.core.designsystem.component.Wordmark
import com.teamterra.stockbridge.core.designsystem.theme.StockbridgeShapeTokens
import com.teamterra.stockbridge.core.designsystem.theme.StockbridgeTheme
import com.teamterra.stockbridge.core.designsystem.theme.tabularFigures

/**
 * Every design-system component on one page, in the current theme and language. Both apps open it from Settings,
 * so the paper world can be checked on the phone in light, dark, English and Hindi.
 */
@Composable
fun ComponentCatalogue(modifier: Modifier = Modifier) {
    val spacing = StockbridgeTheme.spacing
    Column(
        modifier = modifier.verticalScroll(rememberScrollState()).padding(spacing.gutter),
        verticalArrangement = Arrangement.spacedBy(spacing.l)
    ) {
        Wordmark()
        Text(
            stringResource(R.string.sb_catalogue_shop),
            style = MaterialTheme.typography.headlineMedium,
            modifier = Modifier.semantics { heading() }
        )
        OfferCard()

        Section(R.string.sb_catalogue_section_stamps) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(spacing.xl),
                verticalArrangement = Arrangement.spacedBy(spacing.l),
                itemVerticalAlignment = Alignment.CenterVertically
            ) {
                RubberStamp(stringResource(R.string.sb_stamp_paid), StampTone.Yes, land = true)
                RubberStamp(stringResource(R.string.sb_stamp_waiting), StampTone.Waiting)
                RubberStamp(stringResource(R.string.sb_stamp_refused), StampTone.Refused)
            }
        }

        Section(R.string.sb_catalogue_section_tags) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(spacing.s), verticalArrangement = Arrangement.spacedBy(spacing.s)) {
                FateTag(Fate.SellsInTime)
                FateTag(Fate.CuttingClose)
                FateTag(Fate.WillExpire)
                FateTag(Fate.Claim)
                StatusTag(stringResource(R.string.sb_catalogue_saved), TagTone.Success, R.drawable.sb_ic_check_circle)
                StatusTag(stringResource(R.string.sb_catalogue_waiting_send), TagTone.Info, R.drawable.sb_ic_schedule)
                StatusTag(stringResource(R.string.sb_catalogue_couldnt_send), TagTone.Error, R.drawable.sb_ic_error)
                SimulatedTag()
            }
            LotCode(stringResource(R.string.sb_catalogue_lot_code))
        }

        Section(R.string.sb_catalogue_section_money) {
            AmountText(paise = 216_000)
            Text(
                com.teamterra.stockbridge.core.designsystem.component.formatRupees(12_345_650),
                style = MaterialTheme.typography.titleLarge.tabularFigures()
            )
        }

        Section(R.string.sb_catalogue_section_answers) {
            var selected by rememberSaveable { mutableStateOf<Int?>(0) }
            AnswerChips(
                options = listOf(stringResource(R.string.sb_catalogue_answer_10), stringResource(R.string.sb_catalogue_answer_20)),
                selected = selected,
                onSelect = { selected = it }
            )
        }

        Section(R.string.sb_catalogue_section_buttons) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(spacing.s), verticalArrangement = Arrangement.spacedBy(spacing.s)) {
                StockbridgeButton(stringResource(R.string.sb_catalogue_take_9), onClick = {}, confirms = true)
                StockbridgeButton(stringResource(R.string.sb_catalogue_not_now), onClick = {}, kind = ButtonKind.Tonal)
                StockbridgeButton(stringResource(R.string.sb_catalogue_details), onClick = {}, kind = ButtonKind.Outlined)
                StockbridgeButton(stringResource(R.string.sb_retry), onClick = {}, kind = ButtonKind.Text)
            }
        }

        Section(R.string.sb_catalogue_section_states) {
            EmptyState(stringResource(R.string.sb_catalogue_empty_title), stringResource(R.string.sb_catalogue_empty_body))
            ErrorState(stringResource(R.string.sb_catalogue_error_title), stringResource(R.string.sb_catalogue_error_body), onRetry = {})
            LoadingState()
        }
    }
}

/** A request card as the approvals inbox will show it: printed facts in ink, the agent's judgement in red hand. */
@Composable
private fun OfferCard() {
    val spacing = StockbridgeTheme.spacing
    Card(
        shape = StockbridgeShapeTokens.card,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest)
    ) {
        Column(Modifier.padding(spacing.l), verticalArrangement = Arrangement.spacedBy(spacing.m)) {
            FateTag(Fate.CuttingClose)
            Text(stringResource(R.string.sb_catalogue_offer), style = MaterialTheme.typography.bodyLarge)
            RedHand(stringResource(R.string.sb_catalogue_hand))
            Row(horizontalArrangement = Arrangement.spacedBy(spacing.s)) {
                StockbridgeButton(stringResource(R.string.sb_catalogue_yes_return), onClick = {}, confirms = true)
                StockbridgeButton(stringResource(R.string.sb_catalogue_not_now), onClick = {}, kind = ButtonKind.Outlined)
            }
        }
    }
}

@Composable
private fun Section(title: Int, content: @Composable () -> Unit) {
    val spacing = StockbridgeTheme.spacing
    Column(verticalArrangement = Arrangement.spacedBy(spacing.s)) {
        HorizontalDivider(color = StockbridgeTheme.colors.rule)
        Text(
            stringResource(title),
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.fillMaxWidth().semantics { heading() }
        )
        content()
    }
}

@StockbridgePreviews
@Composable
private fun ComponentCataloguePreview() {
    StockbridgeTheme {
        Surface(color = MaterialTheme.colorScheme.background) { ComponentCatalogue() }
    }
}

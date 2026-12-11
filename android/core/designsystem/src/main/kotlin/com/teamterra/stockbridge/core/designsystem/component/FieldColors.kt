package com.teamterra.stockbridge.core.designsystem.component

import androidx.compose.material3.IconButtonColors
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.SegmentedButtonColors
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.TextFieldColors
import androidx.compose.runtime.Composable
import com.teamterra.stockbridge.core.designsystem.theme.StockbridgeTheme

/** An outlined text field on the ledger page: filled with the card, so the ruled lines never run through what is typed. */
@Composable
fun paperFieldColors(): TextFieldColors {
    val card = StockbridgeTheme.colors.card
    return OutlinedTextFieldDefaults.colors(
        focusedContainerColor = card,
        unfocusedContainerColor = card,
        disabledContainerColor = card,
        errorContainerColor = card
    )
}

/** A segmented choice on the ledger page: the parts not chosen are filled with the card; the chosen part is unchanged. */
@Composable
fun paperSegmentColors(): SegmentedButtonColors = SegmentedButtonDefaults.colors(inactiveContainerColor = StockbridgeTheme.colors.card)

/** A stepper's outlined − and + on the ledger page, filled with the card. */
@Composable
fun paperStepperColors(): IconButtonColors = IconButtonDefaults.outlinedIconButtonColors(containerColor = StockbridgeTheme.colors.card)

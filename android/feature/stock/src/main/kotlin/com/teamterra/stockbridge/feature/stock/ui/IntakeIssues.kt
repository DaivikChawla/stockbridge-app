package com.teamterra.stockbridge.feature.stock.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import com.teamterra.stockbridge.core.designsystem.component.formatRupees
import com.teamterra.stockbridge.core.model.api.CatalogueItemOut
import com.teamterra.stockbridge.feature.stock.R
import java.time.LocalDate

private const val MAX_MONEY_TEXT = 12
private const val MAX_PAISE = 2_000_000_000L
private const val MAX_BATCH = 40
private val money = Regex("[0-9]+(?:\\.[0-9]{1,2})?")
private val grouped = Regex("[0-9]{1,3}(?:,[0-9]{3})+(?:\\.[0-9]{1,2})?|[0-9]{1,2}(?:,[0-9]{2})*,[0-9]{3}(?:\\.[0-9]{1,2})?")

/**
 * What keeps a stock-intake row (typed, voice note or bill photo) from being confirmed, one problem per field, so the
 * owner reads a plain sentence under the field instead of an API field name. The server's rules are unchanged: the
 * printed MRP must equal the pack's catalogue MRP.
 */
internal sealed interface IntakeIssue {
    data object DuplicateReview : IntakeIssue

    data object Pack : IntakeIssue

    data object UnitsPerCase : IntakeIssue

    data object Qty : IntakeIssue

    data object MrpMissing : IntakeIssue

    /** A printed MRP was entered, but it isn't this pack's MRP (often the wrong pack size was picked). */
    data class MrpMismatch(val enteredPaise: Int, val pack: CatalogueItemOut) : IntakeIssue

    data object Cost : IntakeIssue

    data object Batch : IntakeIssue

    data object Expiry : IntakeIssue
}

/**
 * Rupees as typed to paise, or null when it isn't an amount. Commas in Indian or international grouping are thousands
 * ("1,200", "1,20,000", "12,000.50"); any other single comma before one or two digits is a decimal comma ("8,20").
 */
internal fun moneyPaise(text: String): Int? {
    val typed = text.trim()
    val amount = if (grouped.matches(typed)) typed.replace(",", "") else typed.replace(',', '.')
    if (amount.length > MAX_MONEY_TEXT || !money.matches(amount)) return null
    return amount.toBigDecimal().movePointRight(2).toLong().takeIf { it in 0..MAX_PAISE }?.toInt()
}

internal fun mrpIssue(text: String, pack: CatalogueItemOut?): IntakeIssue? {
    val paise = moneyPaise(text) ?: return IntakeIssue.MrpMissing
    return if (pack != null && paise != pack.mrpPaise) IntakeIssue.MrpMismatch(paise, pack) else null
}

internal fun batchIssue(batch: String): IntakeIssue? =
    IntakeIssue.Batch.takeIf { batch.trim().isEmpty() || batch.trim().length > MAX_BATCH }

internal fun expiryIssue(expiry: String): IntakeIssue? =
    IntakeIssue.Expiry.takeIf { runCatching { LocalDate.parse(expiry.trim()) }.getOrNull()?.year !in 1..9999 }

/** The plain sentence for one problem. */
@Composable
internal fun intakeIssueText(issue: IntakeIssue): String = when (issue) {
    IntakeIssue.DuplicateReview -> stringResource(R.string.intake_issue_duplicate)

    IntakeIssue.Pack -> stringResource(R.string.intake_issue_pack)

    IntakeIssue.UnitsPerCase -> stringResource(R.string.intake_issue_units_per_case)

    IntakeIssue.Qty -> stringResource(R.string.intake_issue_qty)

    IntakeIssue.MrpMissing -> stringResource(R.string.intake_issue_mrp_missing)

    is IntakeIssue.MrpMismatch ->
        stringResource(
            R.string.intake_issue_mrp_mismatch,
            formatRupees(issue.enteredPaise.toLong()),
            issue.pack.name,
            issue.pack.pack,
            formatRupees(issue.pack.mrpPaise.toLong())
        )

    IntakeIssue.Cost -> stringResource(R.string.intake_issue_cost)

    IntakeIssue.Batch -> stringResource(R.string.intake_issue_batch)

    IntakeIssue.Expiry -> stringResource(R.string.intake_issue_expiry)
}

/** The problem with the field just above, in the error colour; nothing when the field is fine. */
@Composable
internal fun FieldIssue(issue: IntakeIssue?) {
    if (issue == null) return
    Text(
        intakeIssueText(issue),
        color = MaterialTheme.colorScheme.error,
        style = MaterialTheme.typography.bodySmall,
        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
    )
}

internal inline fun <reified T : IntakeIssue> List<IntakeIssue>.issue(): T? = filterIsInstance<T>().firstOrNull()

internal fun List<IntakeIssue>.mrp(): IntakeIssue? = firstOrNull { it is IntakeIssue.MrpMissing || it is IntakeIssue.MrpMismatch }

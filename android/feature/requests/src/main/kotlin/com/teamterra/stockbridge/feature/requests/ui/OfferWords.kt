package com.teamterra.stockbridge.feature.requests.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.teamterra.stockbridge.core.designsystem.component.Fate
import com.teamterra.stockbridge.core.designsystem.component.formatRupees
import com.teamterra.stockbridge.feature.counter.ui.ShopZone
import com.teamterra.stockbridge.feature.requests.R
import com.teamterra.stockbridge.feature.requests.data.DeclineReason
import com.teamterra.stockbridge.feature.requests.data.Offer
import com.teamterra.stockbridge.feature.requests.data.OfferKind
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

/** "Sun 6 Dec", in the app's language with Latin digits. */
fun dayLabel(date: LocalDate): String = date.format(DateTimeFormatter.ofPattern("EEE d MMM", Locale.getDefault()))

fun today(): LocalDate = LocalDate.now(ShopZone)

/** The verb on an inbox card: "Return 9", "Take 7", "Sell 13 to a nearby shop". */
@Composable
fun verbLine(o: Offer): String = when (o.kind) {
    OfferKind.Return -> stringResource(R.string.offer_verb_return, o.qty)

    OfferKind.SellClearance -> stringResource(R.string.offer_verb_sell, o.qty)

    OfferKind.Take -> stringResource(R.string.offer_verb_take, o.qty)

    OfferKind.TakeClearance -> stringResource(R.string.offer_verb_take_clearance, o.qty)

    OfferKind.Reschedule ->
        o.fromOn?.let { stringResource(R.string.reschedule_verb, o.qty, dayLabel(it)) }
            ?: stringResource(R.string.reschedule_verb_no_day, o.qty)
}

/** The consequence in one line: what the owner gets or pays. */
@Composable
fun consequenceLine(o: Offer, n: Int = o.qty): String {
    val each = formatRupees(o.unitPricePaise)
    return when (o.kind) {
        OfferKind.Reschedule -> rescheduleQuestion(o)

        OfferKind.Return -> stringResource(R.string.offer_get_credit, formatRupees(o.moneyFor(n)))

        OfferKind.SellClearance -> stringResource(R.string.offer_get_paid, formatRupees(o.moneyFor(n)), each)

        OfferKind.TakeClearance ->
            o.distributorPricePaise?.let { stringResource(R.string.offer_pay_instead, each, formatRupees(it)) }
                ?: stringResource(R.string.offer_pay, formatRupees(o.moneyFor(n)), each)

        OfferKind.Take -> stringResource(R.string.offer_pay, formatRupees(o.moneyFor(n)), each)
    }
}

/** The four fates: a take that sells in time is green, one cutting close is haldi; stock leaving this shop would expire here. */
fun fateOf(o: Offer, n: Int = o.qty, today: LocalDate = today()): Fate = if (o.kind.gives) {
    Fate.WillExpire
} else {
    val sells = o.sellsBeforeExpiry(today)
    if (sells != null && sells >= n) Fate.SellsInTime else Fate.CuttingClose
}

/** The agent's red-hand line: the arithmetic and the consequence, 12 words at most. */
@Composable
fun handLine(o: Offer, n: Int, today: LocalDate = today()): String? {
    val by = o.expiryOn?.let(::dayLabel)
    return when (o.kind) {
        OfferKind.Return -> by?.let { stringResource(R.string.hand_return, it) }

        OfferKind.SellClearance -> stringResource(R.string.hand_sell)

        OfferKind.Reschedule -> null

        OfferKind.Take, OfferKind.TakeClearance -> {
            val sells = o.sellsBeforeExpiry(today) ?: return null
            by ?: return null
            if (sells >= n) stringResource(R.string.hand_all_sell, n, by) else stringResource(R.string.hand_some_sell, sells, by)
        }
    }
}

@Composable
fun reasonWords(r: DeclineReason): String = when (r) {
    DeclineReason.NoSpace -> stringResource(R.string.reason_no_space)
    DeclineReason.NotSelling -> stringResource(R.string.reason_not_selling)
    DeclineReason.Price -> stringResource(R.string.reason_price)
    DeclineReason.HaveEnough -> stringResource(R.string.reason_have_enough)
}

/** The filled button rewrites itself: "Take all 12" until the stepper goes down, then "Take only 9". */
@Composable
fun answerButton(o: Offer, n: Int): String {
    val all = n >= o.qty
    return when (o.kind) {
        OfferKind.Return -> stringResource(if (all) R.string.offer_return_all else R.string.offer_return_only, n)
        OfferKind.SellClearance -> stringResource(if (all) R.string.offer_sell_all else R.string.offer_sell_only, n)
        OfferKind.Reschedule -> stringResource(R.string.reschedule_yes)
        else -> stringResource(if (all) R.string.offer_take_all else R.string.offer_take_only, n)
    }
}

@Composable
fun questionLine(o: Offer): String = when (o.kind) {
    OfferKind.Return -> stringResource(R.string.offer_q_return)
    OfferKind.SellClearance -> stringResource(R.string.offer_q_sell)
    OfferKind.Reschedule -> rescheduleQuestion(o)
    else -> stringResource(R.string.offer_q_take)
}

/** "Move it to Thu 10 Dec's van?" */
@Composable
fun rescheduleQuestion(o: Offer): String =
    o.vanOn?.let { stringResource(R.string.reschedule_question, dayLabel(it)) } ?: stringResource(R.string.reschedule_question_no_day)

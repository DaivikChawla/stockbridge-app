package com.teamterra.stockbridge.feature.requests.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedIconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.teamterra.stockbridge.core.designsystem.R as DsR
import com.teamterra.stockbridge.core.designsystem.component.AmountText
import com.teamterra.stockbridge.core.designsystem.component.AnswerChips
import com.teamterra.stockbridge.core.designsystem.component.ButtonKind
import com.teamterra.stockbridge.core.designsystem.component.ErrorState
import com.teamterra.stockbridge.core.designsystem.component.FateTag
import com.teamterra.stockbridge.core.designsystem.component.LedgerMargin
import com.teamterra.stockbridge.core.designsystem.component.LoadingState
import com.teamterra.stockbridge.core.designsystem.component.LotCode
import com.teamterra.stockbridge.core.designsystem.component.PaperChit
import com.teamterra.stockbridge.core.designsystem.component.RedHand
import com.teamterra.stockbridge.core.designsystem.component.RubberStamp
import com.teamterra.stockbridge.core.designsystem.component.SimulatedTag
import com.teamterra.stockbridge.core.designsystem.component.StampTone
import com.teamterra.stockbridge.core.designsystem.component.StepperShapes
import com.teamterra.stockbridge.core.designsystem.component.StockbridgeButton
import com.teamterra.stockbridge.core.designsystem.component.formatRupees
import com.teamterra.stockbridge.core.designsystem.component.ledgerPaper
import com.teamterra.stockbridge.core.designsystem.component.paperStepperColors
import com.teamterra.stockbridge.core.designsystem.component.rememberReducedMotion
import com.teamterra.stockbridge.core.designsystem.theme.StockbridgeTheme
import com.teamterra.stockbridge.core.designsystem.theme.tabularFigures
import com.teamterra.stockbridge.core.ui.SbTopBar
import com.teamterra.stockbridge.core.ui.rememberSpeaker
import com.teamterra.stockbridge.feature.counter.ui.packPhoto
import com.teamterra.stockbridge.feature.requests.R
import com.teamterra.stockbridge.feature.requests.data.AnswerResult
import com.teamterra.stockbridge.feature.requests.data.DeclineReason
import com.teamterra.stockbridge.feature.requests.data.LocalAnswer
import com.teamterra.stockbridge.feature.requests.data.Offer
import com.teamterra.stockbridge.feature.requests.data.OfferKind
import com.teamterra.stockbridge.feature.requests.data.OfferStatus
import java.util.Locale
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** What the offer screen can do. */
data class OfferActions(
    val onBack: () -> Unit,
    val onAnswer: (Offer, Int, DeclineReason?) -> Unit,
    val onListen: (() -> Unit)? = null,
    val onRetry: () -> Unit = {}
)

@Composable
fun OfferRoute(onBack: () -> Unit, vm: OfferViewModel = hiltViewModel()) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    val result by vm.answerResult.collectAsStateWithLifecycle()
    val (speaker, ready) = rememberSpeaker()
    val scope = rememberCoroutineScope()
    val listen: (() -> Unit)? =
        if (ready) {
            {
                scope.launch {
                    vm.spoken()?.let { speaker.speak(it, Locale.getDefault().language) }
                }
            }
        } else {
            null
        }
    // After a saved answer the stamp lands, then the inbox comes back.
    LaunchedEffect(result) {
        if (result == AnswerResult.Saved) {
            delay(RETURN_AFTER_MS)
            onBack()
        }
    }
    OfferScreen(ui, result, OfferActions(onBack, vm::answer, listen, vm::load))
}

private const val RETURN_AFTER_MS = 1_600L

@Composable
fun OfferScreen(ui: OfferUi, result: AnswerResult?, actions: OfferActions) {
    val spacing = StockbridgeTheme.spacing
    Scaffold(
        topBar = {
            SbTopBar(stringResource(R.string.offer_title), onBack = actions.onBack) {
                if (ui is OfferUi.Ready && actions.onListen != null) {
                    IconButton(onClick = actions.onListen) {
                        Icon(painterResource(DsR.drawable.sb_ic_volume_up), contentDescription = stringResource(R.string.offer_listen))
                    }
                }
            }
        }
    ) { padding ->
        val scroll = rememberScrollState()
        Column(
            Modifier
                .padding(padding)
                .navigationBarsPadding()
                .fillMaxSize()
                .ledgerPaper(scroll)
                .verticalScroll(scroll)
                .padding(start = LedgerMargin.contentStart, end = spacing.gutter, top = spacing.m, bottom = spacing.xxl),
            verticalArrangement = Arrangement.spacedBy(spacing.l)
        ) {
            when (ui) {
                OfferUi.Loading -> LoadingState()

                OfferUi.NotFound -> ErrorState(stringResource(R.string.offer_closed_title), stringResource(R.string.offer_not_found))

                OfferUi.Failed ->
                    ErrorState(
                        stringResource(R.string.offer_error_title),
                        stringResource(R.string.offer_error_body),
                        onRetry = actions.onRetry
                    )

                is OfferUi.Ready -> ReadyOffer(ui, result, actions)
            }
        }
    }
}

@Composable
private fun ReadyOffer(ui: OfferUi.Ready, result: AnswerResult?, actions: OfferActions) {
    val o = ui.offer
    var n by rememberSaveable(o.id, o.qty) { mutableIntStateOf(o.qty) }
    val answered = ui.local ?: o.acceptedQty?.let { LocalAnswer(it, o.declineReason) }
    if (o.kind == OfferKind.Reschedule) {
        RescheduleChit(o, answered)
    } else {
        StockChit(o, if (answered != null) answered.acceptedQty.coerceAtLeast(0) else n, answered)
    }
    when {
        answered != null -> AnsweredBlock(o, ui.local, actions.onBack)

        // Past its known deadline the offer can't be answered, even before the server marks it expired (#68).
        o.status == OfferStatus.Withdrawn || o.status == OfferStatus.Expired || result == AnswerResult.Closed || o.pastDeadline() ->
            ErrorState(
                stringResource(R.string.offer_closed_title),
                stringResource(
                    if (o.status == OfferStatus.Expired || o.pastDeadline()) R.string.offer_expired_body else R.string.offer_closed_body
                )
            )

        !ui.canAnswer -> Text(stringResource(R.string.offer_owner_only), style = MaterialTheme.typography.bodyLarge)

        o.kind == OfferKind.Reschedule -> RescheduleAnswer(o, actions.onAnswer)

        else -> AnswerBlock(o, n, onN = { n = it }, onAnswer = actions.onAnswer)
    }
    Text(stringResource(R.string.offer_privacy), style = MaterialTheme.typography.bodyMedium, color = StockbridgeTheme.colors.inkSoft)
}

/** The stock chit (board shop-offer): perforated top edge, the pack, the money and the agent's one red line. */
@Composable
fun StockChit(o: Offer, n: Int, answered: LocalAnswer?) {
    val spacing = StockbridgeTheme.spacing
    val colors = StockbridgeTheme.colors
    val paper = MaterialTheme.colorScheme.background
    // The perforation's half-holes and their pitch, from the spacing scale.
    val perfRadius = spacing.xs
    val perfStep = spacing.m + spacing.xxs
    Box {
        PaperChit(
            Modifier.drawWithContent {
                drawContent()
                // The perforation: small half-holes along the top, in the page's colour.
                val r = perfRadius.toPx()
                val step = perfStep.toPx()
                var x = step / 2
                while (x < size.width) {
                    drawCircle(paper, r, Offset(x, 0f))
                    x += step
                }
            }
        ) {
            Text(
                stringResource(R.string.chit_title),
                style = MaterialTheme.typography.headlineSmall,
                modifier = Modifier.semantics {
                    heading()
                }
            )
            if (answered == null) {
                Text(stringResource(R.string.chit_draft), style = MaterialTheme.typography.bodyMedium, color = colors.inkSoft)
            }
            HorizontalDivider(Modifier.padding(vertical = spacing.m), color = colors.rule)
            Row(verticalAlignment = Alignment.Top) {
                o.itemId?.let(::packPhoto)?.let {
                    Image(
                        painterResource(it),
                        contentDescription = null,
                        modifier = Modifier.size(spacing.xxxl + spacing.xl)
                    )
                    Spacer(Modifier.width(spacing.m))
                }
                Column(verticalArrangement = Arrangement.spacedBy(spacing.xs)) {
                    Text(o.item, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(spacing.s),
                        verticalArrangement = Arrangement.spacedBy(spacing.xs)
                    ) {
                        o.batch?.let { LotCode(it) }
                        o.expiryOn?.let {
                            Text(
                                stringResource(R.string.offer_expiry, dayLabel(it)),
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.inkSoft
                            )
                        }
                    }
                    FateTag(fateOf(o, n))
                }
            }
            LabelRow(
                stringResource(if (o.kind.gives) R.string.offer_to else R.string.offer_from),
                stringResource(
                    when (o.kind) {
                        OfferKind.Return -> R.string.offer_to_distributor
                        OfferKind.SellClearance -> R.string.offer_to_nearby
                        OfferKind.Take -> R.string.offer_from_distributor
                        OfferKind.TakeClearance, OfferKind.Reschedule -> R.string.offer_from_nearby
                    }
                )
            )
            HorizontalDivider(Modifier.padding(top = spacing.m), color = colors.ink)
            HorizontalDivider(Modifier.padding(top = spacing.xxs, bottom = spacing.m), color = colors.ink)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        stringResource(
                            when (o.kind) {
                                OfferKind.Return -> R.string.offer_credit_note
                                OfferKind.SellClearance -> R.string.offer_you_get
                                else -> R.string.offer_you_pay
                            }
                        ),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    if (o.kind != OfferKind.Return) {
                        val each = formatRupees(o.unitPricePaise)
                        Text(
                            o.distributorPricePaise?.let { stringResource(R.string.offer_instead, each, formatRupees(it)) }
                                ?: stringResource(R.string.offer_a_pack, each),
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.inkSoft
                        )
                    }
                }
                AmountText(o.moneyFor(n), Modifier.semantics { liveRegion = LiveRegionMode.Polite })
            }
            handLine(o, n)?.let { RedHand(it, Modifier.padding(top = spacing.s)) }
            o.weeklySales?.takeIf { it > 0 }?.let {
                Text(stringResource(R.string.offer_your_rate, it), style = MaterialTheme.typography.bodyMedium, color = colors.inkSoft)
            }
            FlowRow(
                Modifier.padding(top = spacing.s),
                horizontalArrangement = Arrangement.spacedBy(spacing.s),
                verticalArrangement = Arrangement.spacedBy(spacing.xs)
            ) {
                o.vanOn?.let { Text(stringResource(R.string.offer_van, dayLabel(it)), style = MaterialTheme.typography.bodyMedium) }
                if (o.simulated) SimulatedTag()
            }
        }
        answered?.let { a ->
            val (text, tone) =
                when {
                    a.acceptedQty == 0 -> stringResource(R.string.stamp_no) to StampTone.Refused
                    a.acceptedQty < o.qty -> stringResource(R.string.stamp_only, a.acceptedQty) to StampTone.Yes
                    else -> stringResource(R.string.stamp_yes, a.acceptedQty) to StampTone.Yes
                }
            RubberStamp(text, tone, Modifier.align(Alignment.TopEnd).padding(spacing.l), land = true)
        }
    }
}

@Composable
private fun LabelRow(label: String, value: String) {
    val spacing = StockbridgeTheme.spacing
    Row(Modifier.fillMaxWidth().padding(top = spacing.m), horizontalArrangement = Arrangement.spacedBy(spacing.m)) {
        Text(label, style = MaterialTheme.typography.bodyLarge, color = StockbridgeTheme.colors.inkSoft)
        Text(value, style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.End, modifier = Modifier.weight(1f))
    }
}

/** "How many will you take?": the big stepper, the button that rewrites itself, and Decline. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AnswerBlock(o: Offer, n: Int, onN: (Int) -> Unit, onAnswer: (Offer, Int, DeclineReason?) -> Unit) {
    val spacing = StockbridgeTheme.spacing
    var declining by rememberSaveable(o.id) { mutableStateOf(false) }
    Text(questionLine(o), style = MaterialTheme.typography.headlineSmall, modifier = Modifier.semantics { heading() })
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        OutlinedIconButton(shapes = StepperShapes, colors = paperStepperColors(), onClick = {
            onN(n - 1)
        }, enabled = n > 1, modifier = Modifier.size(spacing.xxxl + spacing.l).testTag("offer-less")) {
            Icon(painterResource(DsR.drawable.sb_ic_remove), contentDescription = stringResource(R.string.offer_less))
        }
        val count = stringResource(R.string.offer_count, n)
        Text(
            n.toString(),
            style = MaterialTheme.typography.displayLarge.tabularFigures(),
            textAlign = TextAlign.Center,
            modifier = Modifier.weight(1f).semantics {
                contentDescription = count
                liveRegion = LiveRegionMode.Polite
            }
        )
        OutlinedIconButton(shapes = StepperShapes, colors = paperStepperColors(), onClick = {
            onN(n + 1)
        }, enabled = n < o.qty, modifier = Modifier.size(spacing.xxxl + spacing.l).testTag("offer-more")) {
            Icon(painterResource(DsR.drawable.sb_ic_add), contentDescription = stringResource(R.string.offer_more))
        }
    }
    // The button rewrites itself ("Take only 9") on the expressive effects spring.
    val effects = MaterialTheme.motionScheme.fastEffectsSpec<Float>()
    val reduced = rememberReducedMotion()
    AnimatedContent(
        targetState = n,
        transitionSpec = {
            if (reduced) {
                EnterTransition.None togetherWith ExitTransition.None
            } else {
                fadeIn(effects) togetherWith
                    fadeOut(effects)
            }
        },
        label = "answer"
    ) { count ->
        StockbridgeButton(
            answerButton(o, count),
            onClick = { onAnswer(o, count, null) },
            modifier = Modifier.fillMaxWidth().testTag("offer-approve"),
            confirms = true
        )
    }
    StockbridgeButton(
        stringResource(R.string.offer_decline),
        onClick = { declining = true },
        modifier = Modifier.fillMaxWidth().testTag("offer-decline"),
        kind = ButtonKind.Outlined
    )
    if (declining) {
        DeclineSheet(onDismiss = { declining = false }, onDecline = { reason ->
            declining = false
            onAnswer(o, 0, reason)
        })
    }
}

/** Decline, with an optional reason. Nothing is sent until "Decline" in the sheet. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DeclineSheet(onDismiss: () -> Unit, onDecline: (DeclineReason?) -> Unit) {
    val spacing = StockbridgeTheme.spacing
    val state = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var picked by rememberSaveable { mutableStateOf<Int?>(null) }
    val reasons = DeclineReason.entries
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = state) {
        Column(
            Modifier.padding(horizontal = spacing.gutter).padding(bottom = spacing.xxl),
            verticalArrangement = Arrangement.spacedBy(spacing.m)
        ) {
            Text(
                stringResource(R.string.decline_title),
                style = MaterialTheme.typography.headlineSmall,
                modifier = Modifier.semantics {
                    heading()
                }
            )
            Text(stringResource(R.string.decline_why), style = MaterialTheme.typography.bodyLarge)
            AnswerChips(reasons.map { reasonWords(it) }, picked, onSelect = { picked = if (picked == it) null else it })
            StockbridgeButton(
                stringResource(R.string.decline_confirm),
                onClick = { onDecline(picked?.let { reasons[it] }) },
                modifier = Modifier.fillMaxWidth().testTag("decline-confirm"),
                confirms = true
            )
            StockbridgeButton(
                stringResource(R.string.decline_keep),
                onClick = onDismiss,
                modifier = Modifier.fillMaxWidth(),
                kind = ButtonKind.Text
            )
        }
    }
}

@Composable
private fun AnsweredBlock(o: Offer, local: LocalAnswer?, onBack: () -> Unit) {
    val spacing = StockbridgeTheme.spacing
    Column(verticalArrangement = Arrangement.spacedBy(spacing.s)) {
        LocalStateTag(local?.state, o.status)
        o.declineReason?.let { Text(reasonWords(it), style = MaterialTheme.typography.bodyLarge) }
        StockbridgeButton(
            stringResource(R.string.offer_back_to_inbox),
            onClick = onBack,
            modifier = Modifier.fillMaxWidth(),
            kind = ButtonKind.Tonal
        )
    }
}

/**
 * A failed stop's new van day (ADR-030): the item, the van it missed and the van it would go on. No money and no
 * other shop: both owners read the same words.
 */
@Composable
fun RescheduleChit(o: Offer, answered: LocalAnswer?) {
    val spacing = StockbridgeTheme.spacing
    val colors = StockbridgeTheme.colors
    Box {
        PaperChit {
            Text(
                stringResource(R.string.reschedule_title),
                style = MaterialTheme.typography.headlineSmall,
                modifier = Modifier.semantics {
                    heading()
                }
            )
            HorizontalDivider(Modifier.padding(vertical = spacing.m), color = colors.rule)
            Row(verticalAlignment = Alignment.Top) {
                o.itemId?.let(::packPhoto)?.let {
                    Image(
                        painterResource(it),
                        contentDescription = null,
                        modifier = Modifier.size(spacing.xxxl + spacing.xl)
                    )
                    Spacer(Modifier.width(spacing.m))
                }
                Column(verticalArrangement = Arrangement.spacedBy(spacing.xs)) {
                    Text(o.item, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    Text(verbLine(o), style = MaterialTheme.typography.bodyLarge)
                }
            }
            o.fromOn?.let { LabelRow(stringResource(R.string.reschedule_missed), dayLabel(it)) }
            o.vanOn?.let { LabelRow(stringResource(R.string.reschedule_new), dayLabel(it)) }
            Text(
                stringResource(R.string.reschedule_both),
                style = MaterialTheme.typography.bodyMedium,
                color = colors.inkSoft,
                modifier = Modifier.padding(top = spacing.m)
            )
            if (o.simulated) SimulatedTag()
        }
        answered?.let { a ->
            val (text, tone) =
                if (a.acceptedQty == 0) {
                    stringResource(R.string.stamp_no) to StampTone.Refused
                } else {
                    stringResource(R.string.reschedule_stamp_yes) to StampTone.Yes
                }
            RubberStamp(text, tone, Modifier.align(Alignment.TopEnd).padding(spacing.l), land = true)
        }
    }
}

/** Yes or No, nothing in between: a yes is the whole quantity, a no is 0 (the server takes nothing else). */
@Composable
private fun RescheduleAnswer(o: Offer, onAnswer: (Offer, Int, DeclineReason?) -> Unit) {
    Text(rescheduleQuestion(o), style = MaterialTheme.typography.headlineSmall, modifier = Modifier.semantics { heading() })
    StockbridgeButton(
        stringResource(R.string.reschedule_yes),
        onClick = { onAnswer(o, o.qty, null) },
        modifier = Modifier.fillMaxWidth().testTag("reschedule-yes"),
        confirms = true
    )
    StockbridgeButton(
        stringResource(R.string.reschedule_no),
        onClick = { onAnswer(o, 0, null) },
        modifier = Modifier.fillMaxWidth().testTag("reschedule-no"),
        kind = ButtonKind.Outlined
    )
}

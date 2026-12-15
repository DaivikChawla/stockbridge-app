package com.teamterra.stockbridge.feature.books.report

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.core.content.FileProvider
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.teamterra.stockbridge.core.designsystem.R as DsR
import com.teamterra.stockbridge.core.designsystem.component.AmountText
import com.teamterra.stockbridge.core.designsystem.component.ButtonKind
import com.teamterra.stockbridge.core.designsystem.component.EmptyState
import com.teamterra.stockbridge.core.designsystem.component.ErrorState
import com.teamterra.stockbridge.core.designsystem.component.LedgerMargin
import com.teamterra.stockbridge.core.designsystem.component.LoadingState
import com.teamterra.stockbridge.core.designsystem.component.PaperChit
import com.teamterra.stockbridge.core.designsystem.component.RedHand
import com.teamterra.stockbridge.core.designsystem.component.StockbridgeButton
import com.teamterra.stockbridge.core.designsystem.component.formatRupees
import com.teamterra.stockbridge.core.designsystem.component.ledgerPaper
import com.teamterra.stockbridge.core.designsystem.theme.StockbridgeTheme
import com.teamterra.stockbridge.core.designsystem.theme.tabularFigures
import com.teamterra.stockbridge.core.model.api.ReportItem
import com.teamterra.stockbridge.core.model.api.WeeklyReportOut
import com.teamterra.stockbridge.core.ui.AppLanguage
import com.teamterra.stockbridge.core.ui.SbTopBar
import com.teamterra.stockbridge.core.ui.rememberSpeaker
import com.teamterra.stockbridge.feature.books.Figure
import com.teamterra.stockbridge.feature.books.R
import java.io.File
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun ReportRoute(onBack: () -> Unit, openOffer: (String) -> Unit) {
    val vm: ReportViewModel = hiltViewModel()
    val ui by vm.ui.collectAsStateWithLifecycle()
    ReportScreen(ui, onBack, openOffer, vm::refresh)
}

@Composable
fun ReportScreen(ui: ReportUi, onBack: () -> Unit, openOffer: (String) -> Unit, retry: () -> Unit) {
    val spacing = StockbridgeTheme.spacing
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    val layer = rememberGraphicsLayer()
    val (speaker, _) = rememberSpeaker()
    val report = ui.report
    val spoken = report?.let { spokenReport(it) }
    val failed = stringResource(R.string.books_report_share_failed)
    val chooser = stringResource(R.string.books_report_share_chooser)
    Scaffold(
        topBar = {
            SbTopBar(stringResource(R.string.books_report_title), onBack = onBack) {
                if (spoken != null && ReportWords.state(report) == ReportState.Full) {
                    IconButton(onClick = { speaker.speak(spoken, AppLanguage.current().tag) }) {
                        Icon(painterResource(DsR.drawable.sb_ic_volume_up), contentDescription = stringResource(R.string.books_listen))
                    }
                }
            }
        },
        snackbarHost = { SnackbarHost(snackbar) }
    ) { padding ->
        val scroll = rememberScrollState()
        Column(Modifier.padding(padding).fillMaxSize().ledgerPaper(scroll).verticalScroll(scroll)) {
            val pad = Modifier.padding(start = LedgerMargin.contentStart, end = spacing.gutter, top = spacing.l, bottom = spacing.xxl)
            val statePad = Modifier.padding(start = LedgerMargin.contentStart, end = spacing.gutter, top = spacing.l, bottom = spacing.l)
            when {
                ui.load == ReportLoad.OwnerOnly ->
                    EmptyState(
                        stringResource(R.string.books_report_title),
                        stringResource(R.string.books_report_owner_only),
                        statePad
                    )

                ui.load == ReportLoad.Loading -> LoadingState(statePad)

                ui.load == ReportLoad.Failed || report == null ->
                    ErrorState(
                        stringResource(R.string.books_couldnt_load),
                        stringResource(R.string.books_couldnt_load_body),
                        statePad,
                        onRetry = retry
                    )

                ReportWords.state(report) == ReportState.FirstWeek ->
                    EmptyState(
                        stringResource(R.string.books_report_first_title),
                        stringResource(R.string.books_report_first_body),
                        statePad
                    )

                else -> Column(pad, verticalArrangement = Arrangement.spacedBy(spacing.l)) {
                    // The share card is drawn into a graphics layer as well as on screen, so "Share as image" sends
                    // exactly what the owner sees, demo-data footer included.
                    ShareCard(
                        report,
                        Modifier.drawWithContent {
                            layer.record { this@drawWithContent.drawContent() }
                            drawLayer(layer)
                        }
                    )
                    if (ReportWords.state(report) == ReportState.EmptyWeek) {
                        EmptyState(stringResource(R.string.books_report_empty_title), stringResource(R.string.books_report_empty_body))
                        // No bills, but the agent may still have saved money this week (task 24, #72): show it.
                        if (report.saved.isNotEmpty()) SavedSection(report)
                    } else {
                        Details(report, openOffer)
                    }
                    StockbridgeButton(
                        stringResource(R.string.books_report_share),
                        {
                            scope.launch {
                                val ok = runCatching { share(context, layer, chooser) }.isSuccess
                                if (!ok) snackbar.showSnackbar(failed)
                            }
                        },
                        Modifier.fillMaxWidth(),
                        kind = ButtonKind.Outlined
                    )
                }
            }
        }
    }
}

/** The week at a glance: the numbers and one bar per day. This card is the shared image. */
@Composable
fun ShareCard(r: WeeklyReportOut, modifier: Modifier = Modifier) {
    val spacing = StockbridgeTheme.spacing
    val fmt = DateTimeFormatter.ofPattern("EEE d MMM", LocalConfiguration.current.locales[0])
    PaperChit(modifier) {
        Column(verticalArrangement = Arrangement.spacedBy(spacing.s)) {
            Text(
                stringResource(R.string.books_report_range, fmt.format(LocalDate.parse(r.start)), fmt.format(LocalDate.parse(r.end))),
                style = MaterialTheme.typography.titleMedium
            )
            Text(
                stringResource(R.string.books_report_sales),
                style = MaterialTheme.typography.labelLarge,
                color = StockbridgeTheme.colors.inkSoft
            )
            AmountText(r.salesPaise.toLong())
            Row(horizontalArrangement = Arrangement.spacedBy(spacing.l)) {
                Figure(stringResource(R.string.books_report_bills), r.bills.toString())
                Figure(stringResource(R.string.books_report_upi), formatRupees(r.upiPaise.toLong()))
                Figure(stringResource(R.string.books_report_cash), formatRupees(r.cashPaise.toLong()))
            }
            if (r.khataPaise > 0) Figure(stringResource(R.string.books_report_khata), formatRupees(r.khataPaise.toLong()))
            Spacer(Modifier.height(spacing.s))
            Text(
                stringResource(R.string.books_report_by_day),
                style = MaterialTheme.typography.labelLarge,
                color = StockbridgeTheme.colors.inkSoft
            )
            DayBars(r)
            ReportWords.footer(r)?.let {
                Text(stringResource(it), style = MaterialTheme.typography.bodySmall, color = StockbridgeTheme.colors.inkSoft)
            }
        }
    }
}

/** One ruled bar per day with its value above it; today in primary. No gradients, no percentages. */
@Composable
private fun DayBars(r: WeeklyReportOut) {
    val spacing = StockbridgeTheme.spacing
    val shares = ReportWords.bars(r.days)
    val locale = LocalConfiguration.current.locales[0]
    val dayFmt = DateTimeFormatter.ofPattern("EEE", locale)
    val longFmt = DateTimeFormatter.ofPattern("EEEE d MMM", locale)
    Row(
        Modifier.fillMaxWidth().height(spacing.xxxl + spacing.xxxl + spacing.xl),
        horizontalArrangement = Arrangement.spacedBy(spacing.xs),
        verticalAlignment = Alignment.Bottom
    ) {
        r.days.forEachIndexed { i, d ->
            val date = LocalDate.parse(d.day)
            val today = i == r.days.lastIndex
            val value = formatRupees(d.salesPaise.toLong())
            val desc = stringResource(R.string.books_report_day_desc, longFmt.format(date), value)
            Column(
                Modifier.weight(1f).fillMaxHeight().clearAndSetSemantics { contentDescription = desc },
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Bottom
            ) {
                Text(
                    compactRupees(d.salesPaise.toLong()),
                    style = MaterialTheme.typography.labelSmall.tabularFigures(),
                    maxLines = 1,
                    textAlign = TextAlign.Center
                )
                Box(
                    Modifier
                        .fillMaxWidth()
                        .fillMaxHeight(BAR_MAX * shares[i] + BAR_MIN)
                        .background(
                            if (today) MaterialTheme.colorScheme.primary else StockbridgeTheme.colors.inkSoft.copy(alpha = OTHER_DAY_ALPHA)
                        )
                )
                Text(dayFmt.format(date), style = MaterialTheme.typography.labelSmall, maxLines = 1)
            }
        }
    }
}

/** ₹1.2k style for the narrow bar labels; the full amount is in the TalkBack label and the totals. */
private fun compactRupees(paise: Long): String {
    val rupees = paise / PAISE
    return if (rupees >= THOUSAND) "₹%.1fk".format(java.util.Locale.ROOT, rupees / THOUSAND.toDouble()) else "₹$rupees"
}

@Composable
private fun Details(r: WeeklyReportOut, openOffer: (String) -> Unit) {
    val spacing = StockbridgeTheme.spacing
    Column(verticalArrangement = Arrangement.spacedBy(spacing.m)) {
        ItemList(stringResource(R.string.books_report_top), r.top) { stringResource(R.string.books_report_sold_n, it.sold) }
        if (r.slow.isNotEmpty()) {
            ItemList(stringResource(R.string.books_report_slow), r.slow) {
                stringResource(R.string.books_report_slow_n, it.sold, it.onShelf)
            }
        }
        SavedSection(r)
        HorizontalDivider(color = StockbridgeTheme.colors.rule)
        // Both 0: one plain line instead of "0 bills needed one tap from you; 0 didn't add up" (task 24, #72).
        Text(
            if (r.tapped == 0 && r.flagged == 0) {
                stringResource(R.string.books_report_all_added_up)
            } else {
                stringResource(R.string.books_report_asked, r.tapped, r.flagged)
            },
            style = MaterialTheme.typography.bodyLarge
        )
        val advice = ReportWords.advice(r.suggestion)
        RedHand(if (advice.item != null) stringResource(advice.text, advice.item) else stringResource(advice.text))
        advice.requestId?.let { id ->
            StockbridgeButton(stringResource(R.string.books_report_see_offer), { openOffer(id) }, kind = ButtonKind.Tonal)
        }
    }
}

/** What the agent saved this week: credit notes and clearance bills. */
@Composable
private fun SavedSection(r: WeeklyReportOut) {
    Column(verticalArrangement = Arrangement.spacedBy(StockbridgeTheme.spacing.m)) {
        Section(stringResource(R.string.books_report_saved))
        if (r.saved.isEmpty()) {
            Text(stringResource(R.string.books_report_none_saved), style = MaterialTheme.typography.bodyLarge)
        } else {
            r.saved.forEach {
                Text(
                    stringResource(ReportWords.savedText(it.type), it.qty, it.itemName, formatRupees(it.amountPaise.toLong())),
                    style = MaterialTheme.typography.bodyLarge.tabularFigures()
                )
            }
            Text(
                stringResource(R.string.books_report_saved_note),
                style = MaterialTheme.typography.bodySmall,
                color = StockbridgeTheme.colors.inkSoft
            )
        }
    }
}

@Composable
private fun Section(title: String) {
    Text(title, style = MaterialTheme.typography.titleMedium)
}

@Composable
private fun ItemList(title: String, items: List<ReportItem>, line: @Composable (ReportItem) -> String) {
    val spacing = StockbridgeTheme.spacing
    Column(verticalArrangement = Arrangement.spacedBy(spacing.xs)) {
        Section(title)
        items.forEach {
            Row(Modifier.fillMaxWidth()) {
                Text(
                    stringResource(R.string.books_item_name_pack, it.name, it.pack).trim(),
                    Modifier.weight(1f),
                    style = MaterialTheme.typography.bodyLarge
                )
                Text(line(it), style = MaterialTheme.typography.bodyLarge.tabularFigures())
            }
        }
    }
}

@Composable
private fun spokenReport(r: WeeklyReportOut): String {
    val base = stringResource(
        R.string.books_report_spoken,
        formatRupees(r.salesPaise.toLong()),
        r.bills,
        formatRupees(r.upiPaise.toLong()),
        formatRupees(r.cashPaise.toLong()),
        formatRupees(r.khataPaise.toLong())
    )
    val advice = ReportWords.advice(r.suggestion)
    val tip = if (advice.item != null) stringResource(advice.text, advice.item) else stringResource(advice.text)
    return "$base $tip"
}

/** Writes the recorded card as a PNG in the cache's share folder and opens the share sheet with a read-only grant. */
private suspend fun share(context: Context, layer: GraphicsLayer, chooserTitle: String) {
    val bitmap = layer.toImageBitmap().asAndroidBitmap()
    val file =
        withContext(Dispatchers.IO) {
            val dir = File(context.cacheDir, "share").apply { mkdirs() }
            // A new name each time, and older cards removed: a grant on an earlier share never shows a later card.
            dir.listFiles()?.forEach { it.delete() }
            File(dir, "stockbridge-week-${System.currentTimeMillis()}.png").also { f ->
                f.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, PNG_QUALITY, it) }
            }
        }
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.books.share", file)
    context.startActivity(shareIntent(context, uri, chooserTitle))
}

/**
 * The share sheet for the card at [uri]. The picture also goes as the intent's clip, with the read grant: the
 * sheet shows it as a preview and the app chosen can read it on every Android version from 10 on (task 32b).
 */
internal fun shareIntent(context: Context, uri: Uri, chooserTitle: String): Intent {
    val send =
        Intent(Intent.ACTION_SEND).apply {
            type = "image/png"
            putExtra(Intent.EXTRA_STREAM, uri)
            clipData = ClipData.newUri(context.contentResolver, chooserTitle, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    return Intent.createChooser(send, chooserTitle).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
}

private const val BAR_MAX = 0.7f
private const val BAR_MIN = 0.02f
private const val OTHER_DAY_ALPHA = 0.45f
private const val PAISE = 100L
private const val THOUSAND = 1000L
private const val PNG_QUALITY = 100

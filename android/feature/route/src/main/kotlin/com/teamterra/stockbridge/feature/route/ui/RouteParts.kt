package com.teamterra.stockbridge.feature.route.ui

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import com.teamterra.stockbridge.core.designsystem.R as DsR
import com.teamterra.stockbridge.core.designsystem.component.ButtonKind
import com.teamterra.stockbridge.core.designsystem.component.StatusTag
import com.teamterra.stockbridge.core.designsystem.component.StockbridgeButton
import com.teamterra.stockbridge.core.designsystem.component.TagTone
import com.teamterra.stockbridge.core.designsystem.theme.StockbridgeShapeTokens
import com.teamterra.stockbridge.core.designsystem.theme.StockbridgeTheme
import com.teamterra.stockbridge.core.designsystem.theme.tabularFigures
import com.teamterra.stockbridge.feature.route.R
import com.teamterra.stockbridge.feature.route.data.Paper
import com.teamterra.stockbridge.feature.route.data.PaperType
import com.teamterra.stockbridge.feature.route.data.ReplanNote
import com.teamterra.stockbridge.feature.route.data.RouteFreshness
import com.teamterra.stockbridge.feature.route.data.StopAction
import com.teamterra.stockbridge.feature.route.data.StopChange
import com.teamterra.stockbridge.feature.route.data.StopProgress
import com.teamterra.stockbridge.feature.route.data.Visit
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle as JTextStyle
import java.util.Locale

/** Route 4 · Friday: the route's short name (before its comma) and the van day's weekday. */
@Composable
fun routeTitle(routeName: String, runOn: String): String =
    stringResource(R.string.rt_title, routeName.substringBefore(", "), weekday(runOn, LocalConfiguration.current.locales[0]))

/** The part of the route's name after its comma ("Jayanagar to JP Nagar"), and the date. */
@Composable
fun routeSubtitle(routeName: String, runOn: String): String {
    val area = routeName.substringAfter(", ", "")
    val locale = LocalConfiguration.current.locales[0]
    val date = runCatching { LocalDate.parse(runOn).format(DateTimeFormatter.ofPattern("d MMM", locale)) }.getOrDefault(runOn)
    return if (area.isBlank()) date else stringResource(R.string.rt_day_and_date, area, date)
}

fun weekday(runOn: String, locale: Locale): String =
    runCatching { LocalDate.parse(runOn).dayOfWeek.getDisplayName(JTextStyle.FULL, locale) }.getOrDefault(runOn)

/** The stop's number in a ruled square, the same number as its pin on the map. */
@Composable
fun NumberTile(number: Int, muted: Boolean, modifier: Modifier = Modifier) {
    val ink = if (muted) StockbridgeTheme.colors.inkSoft else MaterialTheme.colorScheme.onSurface
    Surface(
        shape = StockbridgeShapeTokens.chip,
        color = StockbridgeTheme.colors.card,
        contentColor = ink,
        border = BorderStroke(TILE_BORDER, ink),
        modifier = modifier.size(StockbridgeTheme.spacing.touchTarget - StockbridgeTheme.spacing.s)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(number.toString(), style = MaterialTheme.typography.titleLarge.tabularFigures())
        }
    }
}

/** "Pick up 20 Good Day, 8 Horlicks": the action word with its arrow, then the items. */
@Composable
fun actionLine(visit: Visit): String = stringResource(R.string.rt_line, actionWord(visit.action), itemsText(visit))

@Composable
fun actionWord(action: StopAction): String = stringResource(if (action == StopAction.PickUp) R.string.rt_pick_up else R.string.rt_drop)

fun actionIcon(action: StopAction): Int = if (action ==
    StopAction.PickUp
) {
    DsR.drawable.sb_ic_arrow_upward
} else {
    DsR.drawable.sb_ic_arrow_downward
}

private val UNIT_REGEX = Regex("(\\d+)\\s+(g|kg|ml|l|pcs)\\b", RegexOption.IGNORE_CASE)

/** Non-breaking space between number and unit (e.g. "500\u00A0g") so weights never orphan across lines. */
fun formatUnits(s: String): String = s.replace(UNIT_REGEX, "$1\u00A0$2")

@Composable
private fun itemsText(visit: Visit): String {
    val parts =
        visit.items.groupBy { formatUnits(it.name) }.map { (name, group) ->
            if (group.size == 1) {
                stringResource(R.string.rt_item, group[0].qty, name)
            } else {
                stringResource(R.string.rt_grouped_item, group.sumOf { it.qty }, name, group.joinToString(" + ") { it.qty.toString() })
            }
        }
    return joinWords(parts)
}

/** "a, b, c" with the separator from resources (a bare ", " resource loses its space). */
@Composable
fun joinWords(parts: List<String>): String {
    val join = stringResource(R.string.rt_join)
    return parts.reduceOrNull { acc, p -> join.format(acc, p) }.orEmpty()
}

/** The status tag for a row: word, icon and colour (never colour alone). Changes win over Later. */
@Composable
fun VisitTag(visit: Visit, modifier: Modifier = Modifier) {
    when {
        visit.progress == StopProgress.Done -> StatusTag(
            stringResource(R.string.rt_tag_done),
            TagTone.Success,
            DsR.drawable.sb_ic_check_circle,
            modifier
        )

        visit.progress == StopProgress.Skipped -> StatusTag(
            stringResource(R.string.rt_tag_skipped),
            TagTone.Neutral,
            DsR.drawable.sb_ic_remove,
            modifier
        )

        visit.change is StopChange.New -> StatusTag(stringResource(R.string.rt_tag_new), TagTone.Warning, DsR.drawable.sb_ic_add, modifier)

        visit.change != null -> StatusTag(stringResource(R.string.rt_tag_changed), TagTone.Warning, DsR.drawable.sb_ic_sync, modifier)

        visit.progress == StopProgress.Retry -> StatusTag(
            stringResource(R.string.rt_tag_retry),
            TagTone.Warning,
            DsR.drawable.sb_ic_schedule,
            modifier
        )

        visit.progress == StopProgress.Next -> StatusTag(
            stringResource(R.string.rt_tag_next),
            TagTone.Info,
            DsR.drawable.sb_ic_chevron_right,
            modifier
        )

        else -> StatusTag(stringResource(R.string.rt_tag_later), TagTone.Neutral, DsR.drawable.sb_ic_schedule, modifier)
    }
}

/**
 * One stop in the list: number, shop, action and items, status. The stop to go to now sits on a kraft slip.
 * Kraft is the same paper in both themes, so the slip always uses the light ink on it.
 */
@Composable
fun VisitRow(
    visit: Visit,
    highlighted: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    trailing: @Composable () -> Unit = { VisitTag(visit) }
) {
    if (highlighted) {
        StockbridgeTheme(darkTheme = false) { VisitRowBody(visit, true, onClick, modifier, trailing) }
    } else {
        VisitRowBody(visit, false, onClick, modifier, trailing)
    }
}

@Composable
private fun VisitRowBody(visit: Visit, highlighted: Boolean, onClick: () -> Unit, modifier: Modifier, trailing: @Composable () -> Unit) {
    val spacing = StockbridgeTheme.spacing
    val finished = visit.progress == StopProgress.Done || visit.progress == StopProgress.Skipped
    val a11y =
        stringResource(
            R.string.rt_row_a11y,
            visit.number,
            visit.shopName,
            actionLine(visit),
            tagWords(visit)
        )
    Surface(
        onClick = onClick,
        shape = StockbridgeShapeTokens.card,
        color = if (highlighted) StockbridgeTheme.colors.kraft else StockbridgeTheme.colors.card,
        contentColor = MaterialTheme.colorScheme.onSurface,
        border = BorderStroke(
            if (highlighted) TILE_BORDER else 1.dp,
            if (highlighted) MaterialTheme.colorScheme.onSurface else StockbridgeTheme.colors.rule
        ),
        modifier = modifier.fillMaxWidth().heightIn(min = StockbridgeTheme.spacing.touchTarget).clearAndSetSemantics {
            contentDescription =
                a11y
        }
    ) {
        Row(
            Modifier.padding(horizontal = spacing.m, vertical = spacing.m),
            horizontalArrangement = Arrangement.spacedBy(spacing.m),
            verticalAlignment = Alignment.CenterVertically
        ) {
            NumberTile(visit.number, muted = finished)
            Column(Modifier.weight(1f)) {
                Text(
                    visit.shopName,
                    style = MaterialTheme.typography.titleMedium,
                    color = if (finished) StockbridgeTheme.colors.inkSoft else MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                ActionText(visit, finished)
            }
            Box(Modifier.widthIn(max = TAG_MAX)) { trailing() }
        }
    }
}

/** The action and items, with a changed count written as the old number struck and the new one beside it. */
@Composable
fun ActionText(visit: Visit, muted: Boolean) {
    val spacing = StockbridgeTheme.spacing
    val color = if (muted) StockbridgeTheme.colors.inkSoft else MaterialTheme.colorScheme.onSurfaceVariant
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(spacing.xs)) {
        Icon(painterResource(actionIcon(visit.action)), contentDescription = null, tint = color, modifier = Modifier.size(ICON))
        // The struck number is the old total; it reads right only next to a single line.
        val change = (visit.change as? StopChange.Count)?.takeIf { visit.items.size == 1 }
        if (change == null) {
            Text(actionLine(visit), style = MaterialTheme.typography.bodyMedium, color = color)
        } else {
            val words = actionLine(visit)
            val struck = stringResource(R.string.rt_was, change.before)
            val munim = StockbridgeTheme.colors.munim
            Text(
                buildAnnotatedString {
                    withStyle(SpanStyle(textDecoration = TextDecoration.LineThrough, color = munim)) { append(change.before.toString()) }
                    append(" ")
                    append(words)
                },
                style = MaterialTheme.typography.bodyMedium,
                color = color,
                modifier = Modifier.semantics { contentDescription = "$words, $struck" }
            )
        }
    }
}

@Composable
private fun tagWords(visit: Visit): String = stringResource(
    when {
        visit.progress == StopProgress.Done -> R.string.rt_tag_done
        visit.progress == StopProgress.Skipped -> R.string.rt_tag_skipped
        visit.change is StopChange.New -> R.string.rt_tag_new
        visit.change != null -> R.string.rt_tag_changed
        visit.progress == StopProgress.Retry -> R.string.rt_tag_retry
        visit.progress == StopProgress.Next -> R.string.rt_tag_next
        else -> R.string.rt_tag_later
    }
)

@Composable
fun paperText(paper: Paper): String = stringResource(
    when (paper.type) {
        PaperType.CreditNote -> R.string.rt_paper_credit_note
        PaperType.Invoice -> R.string.rt_paper_invoice
        PaperType.ClearanceBill -> R.string.rt_paper_clearance
        PaperType.BrandClaim -> R.string.rt_paper_claim
    },
    paper.number
)

@Composable
fun noteText(n: ReplanNote): String = when (n) {
    is ReplanNote.Added -> stringResource(R.string.rt_note_added, n.number, n.shopName)
    is ReplanNote.Removed -> stringResource(R.string.rt_note_removed, n.shopName)
    is ReplanNote.Count -> stringResource(R.string.rt_note_count, n.shopName, n.item, n.now, n.before)
}

/** "Route v3 is in": a dark slip across the top when the plan changed while the app was open. */
@Composable
fun ChangedSlip(version: Int, changed: Int, onSeen: () -> Unit, modifier: Modifier = Modifier, notes: List<ReplanNote> = emptyList()) {
    val spacing = StockbridgeTheme.spacing
    Surface(
        shape = StockbridgeShapeTokens.card,
        color = MaterialTheme.colorScheme.inverseSurface,
        contentColor = MaterialTheme.colorScheme.inverseOnSurface,
        onClick = onSeen,
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            Modifier.padding(spacing.l),
            horizontalArrangement = Arrangement.spacedBy(spacing.m),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(painterResource(DsR.drawable.sb_ic_sync), contentDescription = null)
            Column(Modifier.weight(1f)) {
                Text(
                    stringResource(R.string.rt_changed_title, version),
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.semantics {
                        heading()
                    }
                )
                Text(pluralStringResource(R.plurals.rt_changed_body, changed, changed), style = MaterialTheme.typography.bodyMedium)
                // Why, in plain words: what the re-plan changed, worked out from the two plans.
                notes.forEach { Text(noteText(it), style = MaterialTheme.typography.bodyMedium) }
            }
            Text(stringResource(R.string.rt_got_it), style = MaterialTheme.typography.labelLarge)
        }
    }
}

/**
 * Hands the stop to Google Maps for turn-by-turn directions; any maps app if Google Maps is missing; the address in a
 * message if there is none.
 */
fun navigateTo(context: Context, visit: Visit, noAppText: String) {
    val google = Intent(Intent.ACTION_VIEW, "google.navigation:q=${visit.lat},${visit.lng}".toUri()).setPackage(GOOGLE_MAPS)
    val any =
        Intent(Intent.ACTION_VIEW, "geo:${visit.lat},${visit.lng}?q=${visit.lat},${visit.lng}(${Uri.encode(visit.shopName)})".toUri())
    for (intent in listOf(google, any)) {
        try {
            context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            return
        } catch (_: ActivityNotFoundException) {
            // try the next one
        }
    }
    Toast.makeText(context, noAppText, Toast.LENGTH_LONG).show()
}

private const val GOOGLE_MAPS = "com.google.android.apps.maps"
private val TILE_BORDER = 2.dp
private val ICON = 18.dp
private val TAG_MAX = 140.dp

/**
 * Says the day on screen is being replaced (a `route.updated` arrived) or could not be replaced (the read failed).
 * Route actions are held while it shows. Nothing while the day is current.
 */
@Composable
fun StaleSlip(freshness: RouteFreshness, onRetry: (() -> Unit)?, modifier: Modifier = Modifier) {
    if (freshness == RouteFreshness.Fresh) return
    val spacing = StockbridgeTheme.spacing
    val failed = freshness == RouteFreshness.OutOfDate
    Surface(
        shape = StockbridgeShapeTokens.card,
        color = StockbridgeTheme.colors.warningContainer,
        contentColor = StockbridgeTheme.colors.onWarningContainer,
        modifier = modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite }
    ) {
        Column(Modifier.padding(spacing.l), verticalArrangement = Arrangement.spacedBy(spacing.s)) {
            Row(horizontalArrangement = Arrangement.spacedBy(spacing.m), verticalAlignment = Alignment.CenterVertically) {
                Icon(painterResource(if (failed) DsR.drawable.sb_ic_warning else DsR.drawable.sb_ic_sync), contentDescription = null)
                Text(
                    stringResource(if (failed) R.string.rt_stale_failed_title else R.string.rt_stale_title),
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f).semantics { heading() }
                )
            }
            Text(
                stringResource(if (failed) R.string.rt_stale_failed_body else R.string.rt_stale_body),
                style = MaterialTheme.typography.bodyMedium
            )
            if (failed && onRetry != null) {
                StockbridgeButton(
                    stringResource(R.string.rt_try_again),
                    onRetry,
                    Modifier.heightIn(min = StockbridgeTheme.spacing.touchTarget),
                    kind = ButtonKind.Outlined
                )
            }
        }
    }
}

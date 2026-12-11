package com.teamterra.stockbridge.feature.counter.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import com.teamterra.stockbridge.core.designsystem.R as DsR
import com.teamterra.stockbridge.core.designsystem.component.ButtonKind
import com.teamterra.stockbridge.core.designsystem.component.RedHand
import com.teamterra.stockbridge.core.designsystem.component.StockbridgeButton
import com.teamterra.stockbridge.core.designsystem.component.formatRupees
import com.teamterra.stockbridge.core.designsystem.component.pressScale
import com.teamterra.stockbridge.core.designsystem.theme.StockbridgeTheme
import com.teamterra.stockbridge.core.designsystem.theme.animatedSelectionShape
import com.teamterra.stockbridge.core.designsystem.theme.tabularFigures
import com.teamterra.stockbridge.core.ui.AppLanguage
import com.teamterra.stockbridge.core.ui.rememberSpeaker
import com.teamterra.stockbridge.feature.counter.R
import kotlinx.coroutines.delay

/** One answer the owner can tap: the item, its pack photo and its price. */
data class OneTapOption(val itemId: String, val title: String, val pricePaise: Long?)

/**
 * The one-tap answer (task 21), shared by Auto's question, Manual's unclear packs and Bills: the question in the red
 * hand, read aloud once by the phone; large answers with the pack photo and price; the chosen one morphs squarer
 * (never a pill) with a haptic; Undo for [undoSeconds] while the answer can still be taken back.
 * [chosen]: the item picked, while its undo window runs. [onLater]: "Answer later" (never saved on a guess).
 */
@Composable
fun OneTapQuestion(
    question: String,
    options: List<OneTapOption>,
    chosen: String?,
    onPick: (String) -> Unit,
    onUndo: (() -> Unit)?,
    modifier: Modifier = Modifier,
    onLater: (() -> Unit)? = null,
    laterLabel: String = stringResource(R.string.onetap_later),
    undoSeconds: Int = UNDO_SECONDS,
    onSpoken: (String) -> Unit = {}
) {
    val spacing = StockbridgeTheme.spacing
    val haptics = LocalHapticFeedback.current
    SpeakOnce(question, onSpoken)
    Column(modifier.testTag("one-tap"), verticalArrangement = Arrangement.spacedBy(spacing.s)) {
        RedHand(question)
        Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(spacing.s)) {
            options.forEach { o ->
                val selected = o.itemId == chosen
                val source = remember { MutableInteractionSource() }
                Surface(
                    selected = selected,
                    onClick = {
                        if (chosen == null) {
                            haptics.performHapticFeedback(HapticFeedbackType.Confirm)
                            onPick(o.itemId)
                        }
                    },
                    shape = animatedSelectionShape(selected, spacing.xxxl + spacing.l),
                    color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHigh,
                    contentColor = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = spacing.xxxl + spacing.l)
                        .semantics { role = Role.RadioButton }
                        .pressScale(source)
                        .testTag("option-${o.itemId}"),
                    interactionSource = source
                ) {
                    Row(
                        Modifier.padding(horizontal = spacing.l, vertical = spacing.s),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(spacing.m)
                    ) {
                        packPhoto(o.itemId)?.let {
                            Image(painterResource(it), contentDescription = null, modifier = Modifier.size(spacing.xxxl))
                        }
                        Text(o.title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                        o.pricePaise?.let {
                            Text(
                                formatRupees(it),
                                style = MaterialTheme.typography.titleLarge.tabularFigures(),
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }
        if (chosen != null && onUndo != null) {
            UndoLine(undoSeconds, onUndo, key = chosen)
        } else if (chosen == null && onLater != null) {
            StockbridgeButton(laterLabel, onLater, kind = ButtonKind.Text)
        }
        if (chosen == null) {
            Text(
                stringResource(R.string.onetap_never_guess),
                style = MaterialTheme.typography.bodySmall,
                color = StockbridgeTheme.colors.inkSoft
            )
        }
    }
}

/** "Sending in 4 s · Undo": the seconds left to take the answer back. */
@Composable
fun UndoLine(seconds: Int, onUndo: () -> Unit, key: Any) {
    var left by remember(key) { mutableIntStateOf(seconds) }
    LaunchedEffect(key) {
        while (left > 0) {
            delay(SECOND_MS)
            left--
        }
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            if (left > 0) stringResource(R.string.onetap_undo_left, left) else stringResource(R.string.onetap_sent),
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Polite }
        )
        if (left > 0) {
            StockbridgeButton(stringResource(R.string.onetap_undo), onUndo, kind = ButtonKind.Text, modifier = Modifier.testTag("undo"))
        }
    }
}

/** A Listen button that reads [text] again. */
@Composable
fun ListenButton(text: String, modifier: Modifier = Modifier) {
    val (speaker, _) = rememberSpeaker()
    val tag = languageTag()
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        Icon(painterResource(DsR.drawable.sb_ic_volume_up), contentDescription = null)
        StockbridgeButton(stringResource(R.string.onetap_listen), { speaker.speak(text, tag) }, kind = ButtonKind.Text)
    }
}

/**
 * Reads [text] aloud once when it first shows (and again if it changes). Silent in previews and tests. [onSpoken] is
 * told as it starts, for a screen whose mic may be open.
 */
@Composable
fun SpeakOnce(text: String, onSpoken: (String) -> Unit = {}) {
    val (speaker, ready) = rememberSpeaker()
    val tag = languageTag()
    val told by rememberUpdatedState(onSpoken)
    LaunchedEffect(text, ready) {
        if (ready) {
            told(text)
            speaker.speak(text, tag)
        }
    }
}

/** The voice follows the app's language: Hindi or Indian English. */
private fun languageTag(): String = if (AppLanguage.current() == AppLanguage.Hindi) "hi-IN" else "en-IN"

private const val UNDO_SECONDS = 5
private const val SECOND_MS = 1_000L

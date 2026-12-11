package com.teamterra.stockbridge.feature.onboarding

import androidx.annotation.DrawableRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import com.teamterra.stockbridge.core.designsystem.R as DsR
import com.teamterra.stockbridge.core.designsystem.component.ButtonKind
import com.teamterra.stockbridge.core.designsystem.component.LedgerMargin
import com.teamterra.stockbridge.core.designsystem.component.StockbridgeButton
import com.teamterra.stockbridge.core.designsystem.component.Wordmark
import com.teamterra.stockbridge.core.designsystem.component.ledgerPaper
import com.teamterra.stockbridge.core.designsystem.theme.StockbridgeTheme

/**
 * One onboarding step on the ledger page: the wordmark and "Step 2 of 4" (text, never numbered circles), an
 * optional line under it (the helper badge, the chosen language), the page's one job, and its buttons at the bottom
 * where the thumb is. The content scrolls above the buttons, so 200% font never hides a button.
 * [onBack]: a back arrow at the top, for a step where going back undoes nothing saved. The step handles system back
 * itself, the same way.
 */
@Composable
fun OnboardingPage(
    modifier: Modifier = Modifier,
    stepText: String? = null,
    topLine: @Composable () -> Unit = {},
    onBack: (() -> Unit)? = null,
    onListen: (() -> Unit)? = null,
    buttons: @Composable ColumnScope.() -> Unit = {},
    content: @Composable ColumnScope.() -> Unit
) {
    val spacing = StockbridgeTheme.spacing
    Box(modifier.fillMaxSize().ledgerPaper()) {
        // Text on the bare page takes the theme's on-background colour (ink on paper, paper on the carbon sheet).
        CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onBackground) {
            Column(Modifier.fillMaxSize().safeDrawingPadding()) {
                val scroll = rememberScrollState()
                Column(
                    Modifier
                        .weight(1f)
                        .ledgerPaper(scroll)
                        .verticalScroll(scroll)
                        .padding(start = LedgerMargin.contentStart, end = spacing.gutter, top = spacing.l, bottom = spacing.l),
                    verticalArrangement = Arrangement.spacedBy(spacing.l)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (onBack != null) {
                            IconButton(onClick = onBack, modifier = Modifier.size(spacing.touchTarget).testTag("ob-back")) {
                                Icon(painterResource(DsR.drawable.sb_ic_arrow_back), contentDescription = stringResource(R.string.ob_back))
                            }
                            Spacer(Modifier.width(spacing.xs))
                        }
                        Wordmark(height = spacing.xl)
                        Spacer(Modifier.weight(1f))
                        if (stepText != null) {
                            Text(stepText, style = MaterialTheme.typography.labelLarge, color = StockbridgeTheme.colors.inkSoft)
                        }
                    }
                    topLine()
                    content()
                }
                Column(
                    Modifier.fillMaxWidth().padding(start = LedgerMargin.contentStart, end = spacing.gutter, bottom = spacing.l),
                    verticalArrangement = Arrangement.spacedBy(spacing.s)
                ) {
                    if (onListen != null) {
                        StockbridgeButton(stringResource(R.string.ob_listen), onListen, Modifier.fillMaxWidth(), kind = ButtonKind.Text)
                    }
                    buttons()
                }
            }
        }
    }
}

/** The page's question, in Anek wide. */
@Composable
fun PageTitle(text: String, modifier: Modifier = Modifier) {
    Text(text, style = MaterialTheme.typography.headlineLarge, modifier = modifier.semantics { heading() })
}

@Composable
fun PageBody(text: String, modifier: Modifier = Modifier) {
    Text(text, style = MaterialTheme.typography.bodyLarge, modifier = modifier)
}

/** A short fact with its icon: plain words, read in one glance. */
@Composable
fun Fact(@DrawableRes icon: Int, text: String) {
    val spacing = StockbridgeTheme.spacing
    Row(verticalAlignment = Alignment.Top) {
        Icon(painterResource(icon), contentDescription = null, tint = StockbridgeTheme.colors.inkSoft, modifier = Modifier.size(spacing.xl))
        Spacer(Modifier.width(spacing.m))
        Text(text, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
    }
}

/** A filled button that fills the width: the page's one main action. */
@Composable
fun MainButton(text: String, onClick: () -> Unit, enabled: Boolean = true, confirms: Boolean = false) {
    StockbridgeButton(text, onClick, Modifier.fillMaxWidth(), enabled = enabled, confirms = confirms)
}

@Composable
fun SecondButton(text: String, onClick: () -> Unit, enabled: Boolean = true) {
    StockbridgeButton(text, onClick, Modifier.fillMaxWidth(), kind = ButtonKind.Outlined, enabled = enabled)
}

@Composable
fun QuietButton(text: String, onClick: () -> Unit, enabled: Boolean = true) {
    StockbridgeButton(text, onClick, Modifier.fillMaxWidth(), kind = ButtonKind.Text, enabled = enabled)
}

/** Icon used for each consent kind, in pages, the review and settings. */
@DrawableRes
fun consentIcon(kind: com.teamterra.stockbridge.core.model.api.ConsentKind): Int = when (kind) {
    com.teamterra.stockbridge.core.model.api.ConsentKind.MICROPHONE -> DsR.drawable.sb_ic_mic
    com.teamterra.stockbridge.core.model.api.ConsentKind.NOTIFICATION_ACCESS -> DsR.drawable.sb_ic_notifications_active
    com.teamterra.stockbridge.core.model.api.ConsentKind.DATA_USE -> DsR.drawable.sb_ic_shield_person
}

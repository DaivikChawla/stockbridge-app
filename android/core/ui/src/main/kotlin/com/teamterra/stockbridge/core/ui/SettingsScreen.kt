package com.teamterra.stockbridge.core.ui

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import com.teamterra.stockbridge.core.data.settings.ThemeMode
import com.teamterra.stockbridge.core.designsystem.R as DsR
import com.teamterra.stockbridge.core.designsystem.component.AnswerChips
import com.teamterra.stockbridge.core.designsystem.component.StockbridgePreviews
import com.teamterra.stockbridge.core.designsystem.component.pressScale
import com.teamterra.stockbridge.core.designsystem.theme.StockbridgeTheme

/**
 * Settings: the app's language and theme, then the app's own [sections] (the shop app adds the counter mode,
 * consent and helper hand-off), then links to the component catalogue and (debug builds) the debug menu.
 */
@Composable
fun SettingsScreen(
    theme: ThemeMode,
    onTheme: (ThemeMode) -> Unit,
    onBack: () -> Unit,
    onOpenCatalogue: () -> Unit,
    onOpenDebug: (() -> Unit)?,
    modifier: Modifier = Modifier,
    onLanguage: (AppLanguage) -> Unit = {},
    sections: @Composable ColumnScope.() -> Unit = {}
) {
    var language by remember { mutableStateOf(AppLanguage.current()) }
    val spacing = StockbridgeTheme.spacing
    Scaffold(modifier = modifier, topBar = { SbTopBar(stringResource(R.string.ui_settings), onBack) }) { padding ->
        Column(
            Modifier.padding(padding).verticalScroll(rememberScrollState()).padding(spacing.gutter),
            verticalArrangement = Arrangement.spacedBy(spacing.l)
        ) {
            Heading(stringResource(R.string.ui_language))
            AnswerChips(
                options = listOf(stringResource(R.string.ui_language_english), stringResource(R.string.ui_language_hindi)),
                selected = AppLanguage.entries.indexOf(language),
                onSelect = { index ->
                    language = AppLanguage.entries[index]
                    onLanguage(language)
                    AppLanguage.set(language)
                }
            )
            Heading(stringResource(R.string.ui_theme))
            AnswerChips(
                options =
                    listOf(
                        stringResource(R.string.ui_theme_system),
                        stringResource(R.string.ui_theme_light),
                        stringResource(R.string.ui_theme_dark)
                    ),
                selected = ThemeMode.entries.indexOf(theme),
                onSelect = { onTheme(ThemeMode.entries[it]) }
            )
            sections()
            HorizontalDivider(color = StockbridgeTheme.colors.rule)
            LinkRow(stringResource(R.string.ui_catalogue), onOpenCatalogue)
            if (onOpenDebug != null) LinkRow(stringResource(R.string.ui_debug_menu), onOpenDebug)
        }
    }
}

@Composable
fun Heading(text: String) {
    Text(text, style = MaterialTheme.typography.titleMedium, modifier = Modifier.semantics { heading() })
}

/** A full-width row that opens another screen. */
@Composable
fun LinkRow(text: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val source = remember { MutableInteractionSource() }
    Surface(
        onClick = onClick,
        color = MaterialTheme.colorScheme.background,
        modifier = modifier.fillMaxWidth().pressScale(source),
        interactionSource = source
    ) {
        Row(
            Modifier.heightIn(min = StockbridgeTheme.spacing.touchTarget).padding(vertical = StockbridgeTheme.spacing.s),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(text, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
            Icon(painterResource(DsR.drawable.sb_ic_chevron_right), contentDescription = null)
        }
    }
}

@StockbridgePreviews
@Composable
private fun SettingsPreview() {
    StockbridgeTheme { SettingsScreen(ThemeMode.System, {}, {}, {}, onOpenDebug = {}) }
}

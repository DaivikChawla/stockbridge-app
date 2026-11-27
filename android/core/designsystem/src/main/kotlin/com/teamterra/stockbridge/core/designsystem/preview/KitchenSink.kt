package com.teamterra.stockbridge.core.designsystem.preview

import android.content.res.Configuration
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.tooling.preview.Preview
import com.teamterra.stockbridge.core.designsystem.theme.StockbridgeShapeTokens
import com.teamterra.stockbridge.core.designsystem.theme.StockbridgeTheme
import com.teamterra.stockbridge.core.designsystem.theme.animatedSelectionShape
import com.teamterra.stockbridge.core.designsystem.theme.tabularFigures

// Kitchen sink for the design system: the theme on a few real pieces before screens exist.
// The text below is preview sample data from BRAND.md section 8, not UI copy: app screens take
// every string from resources in en, hi and pa.
private data class Sample(
    val title: String,
    val body: String,
    val amount: String,
    val yes: String,
    val no: String,
    val answers: List<String>,
    val expiring: String,
    val saved: String,
)

private val English =
    Sample(
        title = "Kaur Provision Store",
        body = "9 Horlicks 500 g expire on 12 Dec and may not sell here. Return them with Tuesday's van?",
        amount = "₹2,160",
        yes = "Yes, return",
        no = "Not now",
        answers = listOf("₹10", "₹20"),
        expiring = "6 Amul Taaza 1 L expire in 2 days",
        saved = "Saved ₹50: 3 Parle-G, 1 Surf Excel",
    )

private val Hindi =
    Sample(
        title = "कौर प्रोविज़न स्टोर",
        body = "9 हॉर्लिक्स 500 ग्राम 12 दिसंबर को एक्सपायर, यहाँ शायद न बिकें। मंगलवार की गाड़ी से वापस भेजें?",
        amount = "₹2,160",
        yes = "हाँ, भेजें",
        no = "अभी नहीं",
        answers = listOf("₹10 वाला", "₹20 वाला"),
        expiring = "6 अमूल ताज़ा 1 लीटर 2 दिन में एक्सपायर होंगे",
        saved = "₹50 का बिल सेव: 3 पारले-जी, 1 सर्फ़ एक्सेल",
    )

private val Punjabi =
    Sample(
        title = "ਕੌਰ ਪ੍ਰੋਵੀਜ਼ਨ ਸਟੋਰ",
        body = "9 ਹੌਰਲਿਕਸ 500 ਗ੍ਰਾਮ 12 ਦਸੰਬਰ ਨੂੰ ਐਕਸਪਾਇਰ, ਇੱਥੇ ਸ਼ਾਇਦ ਨਾ ਵਿਕਣ। ਮੰਗਲਵਾਰ ਦੀ ਗੱਡੀ ਨਾਲ ਵਾਪਸ ਭੇਜੀਏ?",
        amount = "₹2,160",
        yes = "ਹਾਂ, ਭੇਜੋ",
        no = "ਹਾਲੇ ਨਹੀਂ",
        answers = listOf("₹10 ਵਾਲਾ", "₹20 ਵਾਲਾ"),
        expiring = "6 ਅਮੂਲ ਤਾਜ਼ਾ 1 ਲੀਟਰ 2 ਦਿਨਾਂ ਵਿੱਚ ਐਕਸਪਾਇਰ ਹੋਣਗੇ",
        saved = "₹50 ਦਾ ਬਿੱਲ ਸੇਵ: 3 ਪਾਰਲੇ-ਜੀ, 1 ਸਰਫ਼ ਐਕਸਲ",
    )

@Composable
private fun KitchenSink(sample: Sample) {
    val spacing = StockbridgeTheme.spacing
    Surface(color = MaterialTheme.colorScheme.surface) {
        Column(
            modifier = Modifier.verticalScroll(rememberScrollState()).padding(spacing.gutter),
            verticalArrangement = Arrangement.spacedBy(spacing.l),
        ) {
            Text(sample.title, style = MaterialTheme.typography.headlineMedium)
            RequestCard(sample)
            AnswerChips(sample.answers)
            StatusBanner(
                text = sample.expiring,
                container = StockbridgeTheme.colors.warningContainer,
                content = StockbridgeTheme.colors.onWarningContainer,
            )
            StatusBanner(
                text = sample.saved,
                container = StockbridgeTheme.colors.successContainer,
                content = StockbridgeTheme.colors.onSuccessContainer,
            )
            ChartSwatches()
        }
    }
}

@Composable
private fun RequestCard(sample: Sample) {
    val spacing = StockbridgeTheme.spacing
    Card(
        shape = StockbridgeShapeTokens.card,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
    ) {
        Column(Modifier.padding(spacing.l), verticalArrangement = Arrangement.spacedBy(spacing.m)) {
            Text(sample.body, style = MaterialTheme.typography.bodyLarge)
            Text(
                sample.amount,
                style = MaterialTheme.typography.headlineSmallEmphasized.tabularFigures(),
                color = MaterialTheme.colorScheme.primary,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(spacing.s)) {
                Button(onClick = {}, modifier = Modifier.heightIn(min = spacing.touchTarget)) {
                    Text(sample.yes)
                }
                OutlinedButton(onClick = {}, modifier = Modifier.heightIn(min = spacing.touchTarget)) {
                    Text(sample.no)
                }
            }
        }
    }
}

@Composable
private fun AnswerChips(answers: List<String>) {
    val spacing = StockbridgeTheme.spacing
    var selected by remember { mutableIntStateOf(0) }
    Row(horizontalArrangement = Arrangement.spacedBy(spacing.s)) {
        answers.forEachIndexed { index, label ->
            val isSelected = index == selected
            Surface(
                selected = isSelected,
                onClick = { selected = index },
                shape = animatedSelectionShape(isSelected, height = spacing.touchTarget),
                color =
                    if (isSelected) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.surfaceContainerHigh,
                contentColor =
                    if (isSelected) MaterialTheme.colorScheme.onPrimary
                    else MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.heightIn(min = spacing.touchTarget),
            ) {
                Text(
                    label,
                    style = MaterialTheme.typography.labelLarge,
                    modifier = Modifier.padding(horizontal = spacing.xl, vertical = spacing.m),
                )
            }
        }
    }
}

@Composable
private fun StatusBanner(text: String, container: Color, content: Color) {
    Surface(color = container, contentColor = content, shape = MaterialTheme.shapes.medium) {
        Text(
            text,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.fillMaxWidth().padding(StockbridgeTheme.spacing.m),
        )
    }
}

@Composable
private fun ChartSwatches() {
    Row(horizontalArrangement = Arrangement.spacedBy(StockbridgeTheme.spacing.xs)) {
        StockbridgeTheme.colors.chart.forEach { color ->
            Surface(color = color, shape = MaterialTheme.shapes.extraSmall) { Spacer(Modifier.size(StockbridgeTheme.spacing.xl)) }
        }
    }
}

@Preview(name = "Light, English", showBackground = true, widthDp = 360)
@Composable
private fun KitchenSinkLight() {
    StockbridgeTheme(darkTheme = false) { KitchenSink(English) }
}

@Preview(
    name = "Dark, English",
    showBackground = true,
    widthDp = 360,
    uiMode = Configuration.UI_MODE_NIGHT_YES,
)
@Composable
private fun KitchenSinkDark() {
    StockbridgeTheme(darkTheme = true) { KitchenSink(English) }
}

@Preview(name = "Light, Hindi", showBackground = true, widthDp = 360, locale = "hi")
@Composable
private fun KitchenSinkHindi() {
    StockbridgeTheme(darkTheme = false) { KitchenSink(Hindi) }
}

@Preview(
    name = "Dark, Punjabi",
    showBackground = true,
    widthDp = 360,
    locale = "pa",
    uiMode = Configuration.UI_MODE_NIGHT_YES,
)
@Composable
private fun KitchenSinkPunjabi() {
    StockbridgeTheme(darkTheme = true) { KitchenSink(Punjabi) }
}

@Preview(name = "Font scale 200%, Hindi", showBackground = true, widthDp = 360, locale = "hi", fontScale = 2f)
@Composable
private fun KitchenSinkLargeFont() {
    StockbridgeTheme(darkTheme = false) { KitchenSink(Hindi) }
}

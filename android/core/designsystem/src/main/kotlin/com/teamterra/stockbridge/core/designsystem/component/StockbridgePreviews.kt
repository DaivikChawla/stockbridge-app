package com.teamterra.stockbridge.core.designsystem.component

import android.content.res.Configuration
import androidx.compose.ui.tooling.preview.Preview

/** Light, dark, Hindi and 200% font in one annotation, for every component and screen preview. */
@Preview(name = "Light", showBackground = true, widthDp = 360)
@Preview(name = "Dark", showBackground = true, widthDp = 360, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Preview(name = "Hindi", showBackground = true, widthDp = 360, locale = "hi")
@Preview(name = "Hindi, dark", showBackground = true, widthDp = 360, locale = "hi", uiMode = Configuration.UI_MODE_NIGHT_YES)
@Preview(name = "Font 200%", showBackground = true, widthDp = 360, fontScale = 2f)
annotation class StockbridgePreviews

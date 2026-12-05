package com.teamterra.stockbridge.core.ui

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.teamterra.stockbridge.core.designsystem.catalogue.ComponentCatalogue
import com.teamterra.stockbridge.core.designsystem.R as DsR

@Composable
fun CatalogueScreen(onBack: () -> Unit, modifier: Modifier = Modifier) {
    Scaffold(modifier = modifier, topBar = { SbTopBar(stringResource(DsR.string.sb_catalogue_title), onBack) }) { padding ->
        ComponentCatalogue(Modifier.padding(padding))
    }
}

package com.teamterra.stockbridge.feature.stock.ui

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.teamterra.stockbridge.core.designsystem.component.ButtonKind
import com.teamterra.stockbridge.core.designsystem.component.PaperChit
import com.teamterra.stockbridge.core.designsystem.component.StockbridgeButton
import com.teamterra.stockbridge.core.designsystem.component.StockbridgePreviews
import com.teamterra.stockbridge.core.designsystem.component.ledgerPaper
import com.teamterra.stockbridge.core.designsystem.theme.StockbridgeTheme
import com.teamterra.stockbridge.feature.stock.R
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

@HiltViewModel
class SharedIntakeViewModel @Inject constructor(private val store: SharedIntakeStore) : ViewModel() {
    internal val pending = store.pending
    private val mutableSharePending = MutableStateFlow(false)
    val sharePending = mutableSharePending.asStateFlow()
    private var readJob: Job? = null

    fun handleShareIntent(context: Context, intent: Intent?) {
        if (intent == null || intent.action != Intent.ACTION_SEND) return
        readJob?.cancel()
        readJob = viewModelScope.launch {
            store.handleShareIntent(context, intent)
            mutableSharePending.value = true
        }
    }

    fun shareOpened() {
        mutableSharePending.value = false
    }

    internal fun dismiss() = store.dismiss()
}

/** Displays a shared WhatsApp/Files attachment inside Stock → + Add stock before manual/draft review (p80). */
@Composable
internal fun SharedIntakeBanner(result: SharedIntakeResult, onDismiss: () -> Unit, modifier: Modifier = Modifier) {
    val spacing = StockbridgeTheme.spacing
    PaperChit(modifier = modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(spacing.xs)) {
            when (result) {
                is SharedIntakeResult.Accepted -> {
                    val a = result.attachment
                    val heading = if (a.kind == SharedMediaKind.Image) {
                        R.string.shared_intake_image_title
                    } else {
                        R.string.shared_intake_audio_title
                    }
                    Text(stringResource(heading), style = MaterialTheme.typography.titleMedium)
                    val kb = ((a.sizeBytes + 1023) / 1024).coerceAtLeast(1)
                    Text(stringResource(R.string.shared_intake_meta, a.mimeType, kb), style = MaterialTheme.typography.bodySmall)
                    Text(stringResource(R.string.shared_intake_privacy), style = MaterialTheme.typography.bodySmall)
                    if (result.isDuplicate) {
                        Text(
                            stringResource(R.string.shared_intake_duplicate),
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
                        )
                    }
                    val guide = if (a.kind == SharedMediaKind.Image) {
                        R.string.shared_intake_image_guide
                    } else {
                        R.string.shared_intake_audio_guide
                    }
                    Text(stringResource(guide), style = MaterialTheme.typography.bodyMedium)
                }

                is SharedIntakeResult.Rejected -> {
                    val msg = when (result.error) {
                        SharedMediaError.UnsupportedType -> R.string.shared_intake_err_type
                        SharedMediaError.TooLarge -> R.string.shared_intake_err_size
                        SharedMediaError.Unreadable -> R.string.shared_intake_err_read
                    }
                    Text(
                        stringResource(msg),
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
                    )
                    Text(stringResource(R.string.shared_intake_manual_fallback), style = MaterialTheme.typography.bodySmall)
                }
            }
            StockbridgeButton(stringResource(R.string.shared_intake_dismiss), onClick = onDismiss, kind = ButtonKind.Text)
        }
    }
}

@StockbridgePreviews
@Composable
private fun SharedIntakePreview() {
    StockbridgeTheme {
        Column(Modifier.ledgerPaper().padding(StockbridgeTheme.spacing.gutter)) {
            SharedIntakeBanner(
                result = SharedIntakeResult.Accepted(
                    attachment = SharedIntakeAttachment(SharedMediaKind.Audio, "audio/ogg", 42_000, "abc123"),
                    isDuplicate = true
                ),
                onDismiss = {}
            )
        }
    }
}

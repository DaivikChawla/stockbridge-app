package com.teamterra.stockbridge.core.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.teamterra.stockbridge.core.designsystem.R as DsR
import com.teamterra.stockbridge.core.designsystem.component.StatusTag
import com.teamterra.stockbridge.core.designsystem.component.TagTone
import com.teamterra.stockbridge.core.network.realtime.StopReason
import com.teamterra.stockbridge.core.network.realtime.StreamState

/** One tag that says whether this phone is live with the server: word, icon and colour. */
@Composable
fun ConnectionStatus(stream: StreamState, online: Boolean, modifier: Modifier = Modifier) {
    when {
        !online -> StatusTag(stringResource(R.string.ui_status_offline), TagTone.Warning, DsR.drawable.sb_ic_wifi_off, modifier)

        stream is StreamState.Live -> StatusTag(
            stringResource(R.string.ui_status_live),
            TagTone.Success,
            DsR.drawable.sb_ic_check_circle,
            modifier
        )

        stream is StreamState.Connecting || stream is StreamState.Syncing || stream is StreamState.Waiting ->
            StatusTag(stringResource(R.string.ui_status_connecting), TagTone.Info, DsR.drawable.sb_ic_sync, modifier)

        stream is StreamState.Stopped && stream.reason == StopReason.SignedOut ->
            StatusTag(stringResource(R.string.ui_status_sign_in), TagTone.Error, DsR.drawable.sb_ic_error, modifier)

        stream is StreamState.Stopped && stream.reason == StopReason.BadHandshake ->
            StatusTag(stringResource(R.string.ui_status_cant_connect), TagTone.Error, DsR.drawable.sb_ic_error, modifier)

        stream is StreamState.Stopped && stream.reason == StopReason.NoAccess ->
            StatusTag(stringResource(R.string.ui_status_no_access), TagTone.Error, DsR.drawable.sb_ic_error, modifier)

        else -> StatusTag(stringResource(R.string.ui_status_not_signed_in), TagTone.Neutral, DsR.drawable.sb_ic_sync, modifier)
    }
}

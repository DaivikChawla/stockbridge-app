package com.teamterra.stockbridge.feature.books.report

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.teamterra.stockbridge.core.model.api.WeeklyReportOut
import com.teamterra.stockbridge.core.network.auth.TokenStore
import com.teamterra.stockbridge.core.network.http.ApiError
import com.teamterra.stockbridge.core.network.http.ApiResult
import com.teamterra.stockbridge.feature.books.BooksApi
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class ReportLoad { Loading, Ready, Failed, OwnerOnly }

data class ReportUi(val load: ReportLoad = ReportLoad.Loading, val report: WeeklyReportOut? = null)

/** The owner's week (task 23): every number from the server's own bills and drafts, none made up here. */
@HiltViewModel
class ReportViewModel
@Inject
constructor(private val api: BooksApi, private val tokens: TokenStore) : ViewModel() {
    private val state = MutableStateFlow(ReportUi())
    val ui: StateFlow<ReportUi> = state.asStateFlow()

    init {
        refresh()
    }

    fun refresh() {
        viewModelScope.launch {
            val session = tokens.current() ?: return@launch
            val shop = session.shopIds.firstOrNull()
            if (!session.role.equals(OWNER, ignoreCase = true) || shop == null) {
                state.update { it.copy(load = ReportLoad.OwnerOnly) }
                return@launch
            }
            if (state.value.report == null) state.update { it.copy(load = ReportLoad.Loading) }
            when (val r = api.weeklyReport(shop)) {
                is ApiResult.Ok -> state.update { ReportUi(ReportLoad.Ready, r.value) }

                is ApiResult.Failure -> state.update {
                    val notOurs = (r.error as? ApiError.Http)?.status == HTTP_NOT_FOUND
                    it.copy(
                        load = if (it.report != null) {
                            ReportLoad.Ready
                        } else if (notOurs) {
                            ReportLoad.OwnerOnly
                        } else {
                            ReportLoad.Failed
                        }
                    )
                }
            }
        }
    }

    private companion object {
        const val OWNER = "SHOP_OWNER"
        const val HTTP_NOT_FOUND = 404
    }
}

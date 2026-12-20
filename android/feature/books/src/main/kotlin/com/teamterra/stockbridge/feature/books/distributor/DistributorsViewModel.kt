package com.teamterra.stockbridge.feature.books.distributor

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.teamterra.stockbridge.core.model.api.CatalogueItemOut
import com.teamterra.stockbridge.core.model.api.DocumentOut
import com.teamterra.stockbridge.core.model.api.ReorderOut
import com.teamterra.stockbridge.core.network.auth.AuthApi
import com.teamterra.stockbridge.core.network.auth.TokenStore
import com.teamterra.stockbridge.core.network.http.ApiResult
import com.teamterra.stockbridge.core.network.shop.ShopApi
import com.teamterra.stockbridge.feature.books.BooksApi
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class DistributorsLoad { Loading, Ready, Failed, OwnerOnly }

/**
 * Who the shop buys from (p115, Amogh's ask): the distributor, the orders the owner sent it, the stock sent back with its
 * credit notes, and what it sells. Read only. Each part loads on its own: one that fails shows its own line, never a crash.
 */
data class DistributorsUi(
    val load: DistributorsLoad = DistributorsLoad.Loading,
    val name: String? = null,
    val synthetic: Boolean = false,
    /** Sent orders, newest van day first; null when they couldn't be read. */
    val orders: List<ReorderOut>? = null,
    /** Credit notes, invoices and bills for this shop, newest first (void drafts left out); null when unread. */
    val documents: List<DocumentOut>? = null,
    /** What the distributor sells, by category; null when unread. */
    val products: List<CatalogueItemOut>? = null
)

@HiltViewModel
class DistributorsViewModel
@Inject
constructor(
    private val books: BooksApi,
    private val shops: ShopApi,
    private val auth: AuthApi,
    private val tokens: TokenStore
) : ViewModel() {
    private val state = MutableStateFlow(DistributorsUi())
    val ui: StateFlow<DistributorsUi> = state.asStateFlow()

    init {
        load()
    }

    fun load() {
        viewModelScope.launch {
            val session = tokens.current()
            val shopId = session?.shopIds?.firstOrNull()
            if (session == null || shopId == null) {
                state.update { it.copy(load = DistributorsLoad.Failed) }
                return@launch
            }
            if (!session.role.equals(OWNER, ignoreCase = true)) {
                state.update { it.copy(load = DistributorsLoad.OwnerOnly) }
                return@launch
            }
            state.update { it.copy(load = DistributorsLoad.Loading) }
            coroutineScope {
                val me = async { auth.me() }
                val orders = async { books.reorders(shopId) }
                val docs = async { books.documents(shopId) }
                val products = async { shops.catalogue() }
                val who = (me.await() as? ApiResult.Ok)?.value?.distributor
                val sent = (orders.await() as? ApiResult.Ok)?.value?.items?.let(::sentOrders)
                val drafts = (docs.await() as? ApiResult.Ok)?.value?.items?.let(::shownDocuments)
                val sells = (products.await() as? ApiResult.Ok)?.value?.let(::onSale)
                val nothing = who == null && sent == null && drafts == null && sells == null
                state.update {
                    DistributorsUi(
                        load = if (nothing) DistributorsLoad.Failed else DistributorsLoad.Ready,
                        name = who?.name,
                        synthetic = who?.synthetic ?: false,
                        orders = sent,
                        documents = drafts,
                        products = sells
                    )
                }
            }
        }
    }

    companion object {
        const val OWNER = "SHOP_OWNER"

        fun sentOrders(all: List<ReorderOut>): List<ReorderOut> = all.filter { it.status == "sent" }.sortedByDescending { it.forOn }

        fun shownDocuments(all: List<DocumentOut>): List<DocumentOut> =
            all.filter { it.status != "void" }.sortedByDescending { it.createdAt }

        fun onSale(all: List<CatalogueItemOut>): List<CatalogueItemOut> =
            all.filter { it.active }.sortedWith(compareBy({ it.category }, { it.name }, { it.pack }))
    }
}

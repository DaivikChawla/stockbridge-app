package com.teamterra.stockbridge.shop.navigation

import androidx.lifecycle.ViewModel
import com.teamterra.stockbridge.core.network.auth.TokenStore
import com.teamterra.stockbridge.feature.stock.data.StockFilter
import com.teamterra.stockbridge.feature.stock.data.StockRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject

/** Checks a deep link against the signed-in login: a link for another shop opens nothing. */
@HiltViewModel
class ShopLinksViewModel
@Inject
constructor(private val tokens: TokenStore, private val stock: StockRepository) : ViewModel() {
    suspend fun allowed(link: DeepLink): Boolean = tokens.current()?.shopIds?.contains(link.shopId) == true

    /** The daily expiry alert: the Stock tab opens on Expiring. */
    fun showExpiring() = stock.askFilter(StockFilter.Expiring)
}

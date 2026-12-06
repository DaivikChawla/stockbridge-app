package com.teamterra.stockbridge.shop.navigation

import androidx.lifecycle.ViewModel
import com.teamterra.stockbridge.core.network.auth.TokenStore
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject

/** Checks a deep link against the signed-in login: a link for another shop opens nothing. */
@HiltViewModel
class ShopLinksViewModel
@Inject
constructor(private val tokens: TokenStore) : ViewModel() {
    suspend fun allowed(link: DeepLink): Boolean = tokens.current()?.shopIds?.contains(link.shopId) == true
}

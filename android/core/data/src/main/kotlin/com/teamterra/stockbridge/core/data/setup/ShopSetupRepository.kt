package com.teamterra.stockbridge.core.data.setup

import com.teamterra.stockbridge.core.model.api.CatalogueItemOut
import com.teamterra.stockbridge.core.model.api.ImportResult
import com.teamterra.stockbridge.core.model.api.ShopOut
import com.teamterra.stockbridge.core.network.http.ApiResult
import com.teamterra.stockbridge.core.network.shop.ShopApi

/** The helper's setup steps: the shop, the catalogue, the Simulated import of a bill, and the weekly budget. */
interface ShopSetupRepository {
    suspend fun shop(shopId: String): ApiResult<ShopOut>

    suspend fun catalogue(): ApiResult<List<CatalogueItemOut>>

    /** Simulated bill photo, once per shop on the server. [key] is kept by the caller across retries, so a retry after a timeout never loads the stock twice. */
    suspend fun importSampleBill(shopId: String, csv: ByteArray, key: String): ApiResult<ImportResult>

    suspend fun completeSetup(shopId: String, weeklyBudgetPaise: Long, key: String): ApiResult<ShopOut>
}

class ApiShopSetupRepository(private val api: ShopApi) : ShopSetupRepository {
    override suspend fun shop(shopId: String) = api.shop(shopId)

    override suspend fun catalogue() = api.catalogue()

    override suspend fun importSampleBill(shopId: String, csv: ByteArray, key: String) = api.importSampleBill(shopId, csv, key)

    override suspend fun completeSetup(shopId: String, weeklyBudgetPaise: Long, key: String) =
        api.completeSetup(shopId, weeklyBudgetPaise, key)
}

package com.teamterra.stockbridge.feature.books

import com.teamterra.stockbridge.core.model.api.CatalogueItemOut
import com.teamterra.stockbridge.core.model.api.ReorderOut
import com.teamterra.stockbridge.feature.books.distributor.DistributorsViewModel
import org.junit.Assert.assertEquals
import org.junit.Test

class DistributorsTest {
    private fun order(id: String, forOn: String, status: String) = ReorderOut(
        id = id,
        shopId = "s",
        forOn = forOn,
        lines = emptyList(),
        budgetLeftPaise = 0,
        totalPaise = 0,
        status = status,
        createdAt = "2026-12-01T10:00:00+05:30"
    )

    private fun item(id: String, category: String, active: Boolean = true) = CatalogueItemOut(
        id = id,
        name = id,
        pack = "1",
        category = category,
        mrpPaise = 1000,
        shelfLifeDays = 30,
        aliases = emptyList(),
        localNames = emptyMap(),
        active = active
    )

    @Test
    fun onlySentOrdersShowNewestVanDayFirst() {
        val all = listOf(order("a", "2026-12-10", "sent"), order("b", "2026-12-22", "suggested"), order("c", "2026-12-17", "sent"))
        assertEquals(listOf("c", "a"), DistributorsViewModel.sentOrders(all).map { it.id })
    }

    @Test
    fun productsAreTheActiveOnesByCategory() {
        val all = listOf(item("z", "snacks"), item("y", "biscuits"), item("x", "biscuits", active = false))
        assertEquals(listOf("y", "z"), DistributorsViewModel.onSale(all).map { it.id })
    }
}

package com.teamterra.stockbridge.shop.navigation

import androidx.annotation.StringRes
import com.teamterra.stockbridge.shop.R
import kotlinx.serialization.Serializable

/** Type-safe destinations: every shop screen in design/screens/shop/DESIGN.md, plus settings, catalogue and debug. */
@Serializable data object Home

@Serializable data object Counter

@Serializable data object Requests

@Serializable data object Stock

@Serializable data object Bills

@Serializable data object Manual

@Serializable data object Khata

@Serializable data object Reorder

@Serializable data object Report

@Serializable data object Settings

@Serializable data object Catalogue

@Serializable data object Debug

@Serializable data object About

/** One bill in Bills: its detail and its editor (task 21). */
@Serializable data class BillDetail(val saleId: String)

/** Settings: turn one consent back on, on its full page. [kind] is a ConsentKind name. */
@Serializable data class ConsentAgain(val kind: String)

/** A screen that is still a placeholder: its name, what it is for, and the prompt that builds it. */
data class Placeholder(val route: Any, @StringRes val title: Int, @StringRes val purpose: Int, val prompt: Int)

val ShopPlaceholders: List<Placeholder> =
    listOf(
        Placeholder(Counter, R.string.dest_counter, R.string.purpose_counter, 20),
        Placeholder(Requests, R.string.dest_requests, R.string.purpose_requests, 22),
        Placeholder(Stock, R.string.dest_stock, R.string.purpose_stock, 23),
        Placeholder(Bills, R.string.dest_bills, R.string.purpose_bills, 21),
        Placeholder(Manual, R.string.dest_manual, R.string.purpose_manual, 21),
        Placeholder(Khata, R.string.dest_khata, R.string.purpose_khata, 23),
        Placeholder(Reorder, R.string.dest_reorder, R.string.purpose_reorder, 23),
        Placeholder(Report, R.string.dest_report, R.string.purpose_report, 24)
    )

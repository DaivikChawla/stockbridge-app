package com.teamterra.stockbridge.feature.counter.data

import com.teamterra.stockbridge.core.data.onboarding.CounterMode
import com.teamterra.stockbridge.core.model.api.SaleOut

/** A one-line hint on the Counter: the other mode may suit the shop better today (task 21). */
enum class ModeHint { TryManual, TryAuto }

/**
 * - **Auto → Manual:** at least 4 Auto bills today, and at least half of them needed the owner (a one-tap answer, a
 *   bill that didn't add up, or one still waiting for an answer).
 * - **Manual → Auto:** the microphone consent is live and, of the shop's last 10 Auto bills, at least 8 were saved
 *   with no tap.
 * [bills] are the shop's recent bills, newest first; [today] says whether one was made today (shop time).
 */
fun suggestMode(mode: CounterMode, micConsent: Boolean, bills: List<SaleOut>, today: (SaleOut) -> Boolean): ModeHint? {
    val auto = bills.filter { it.mode == AUTO }
    return when (mode) {
        CounterMode.Auto -> {
            val todays = auto.filter(today)
            val helped = todays.count { it.needsOwner() }
            if (todays.size >= MIN_TODAY && helped * 2 >= todays.size) ModeHint.TryManual else null
        }

        CounterMode.Manual -> {
            val recent = auto.take(RECENT)
            val clean = recent.count { it.taps == 0 && it.status in SAVED }
            if (micConsent && recent.size >= RECENT && clean >= CLEAN) ModeHint.TryAuto else null
        }
    }
}

private fun SaleOut.needsOwner() = taps > 0 || status == "flagged" || status == "needs_answer"

private const val AUTO = "auto"
private const val MIN_TODAY = 4
private const val RECENT = 10
private const val CLEAN = 8
private val SAVED = setOf("saved", "cash_confirmed")

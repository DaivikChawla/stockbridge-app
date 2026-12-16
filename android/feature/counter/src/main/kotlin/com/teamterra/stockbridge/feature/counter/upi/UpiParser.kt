package com.teamterra.stockbridge.feature.counter.upi

import java.security.MessageDigest
import java.text.Normalizer
import java.util.Base64

/** The UPI apps whose "money received" alerts can close a bill. [wire] is the API's `upi_app` value. */
enum class UpiApp(val wire: String) {
    PhonePe("phonepe"),
    GooglePay("gpay"),
    Paytm("paytm"),
    Bhim("bhim"),

    /** A test notification posted with adb on a debug build, or the in-app Simulated payment. */
    Simulated("simulated")
}

/** What the listener read from one notification. Plain strings only, so the parser runs on the JVM. */
data class UpiAlert(
    val packageName: String,
    val title: String? = null,
    val titleBig: String? = null,
    val text: String? = null,
    val bigText: String? = null,
    val isGroupSummary: Boolean = false
) {
    /** The text can hold the payer's name: never printed, logged or kept in a crash report. */
    override fun toString(): String = "UpiAlert(package=$packageName, groupSummary=$isGroupSummary)"
}

/**
 * A credit: amount and app, and the UPI reference when the alert shows one. Never the payer's name or VPA.
 * [verified] is true only for a shape seen on a real phone (Google Pay so far): only those may close a bill on their
 * own. Any other credit is shown to the owner to confirm with one tap first.
 */
data class UpiCredit(val amountPaise: Long, val app: UpiApp, val ref: String? = null, val verified: Boolean = false)

/**
 * Reads a UPI "money received" notification (prompt 20). The server has its own copy of these rules
 * (`backend/capture/upi.py`).
 *
 * - **Google Pay, checked on a real Galaxy S24 (Android 17, 5 Dec):** the title is `"<name> paid you ₹1.00"` (also
 *   `android.title.big`) and the text `"Sent using Paytm UPI"` (the payer's app). At the same moment Google Pay posts
 *   an empty group summary, which is skipped so one payment never counts twice.
 * - **PhonePe, Paytm and BHIM are not yet checked on a device.** Their rules are tolerant: a credit word plus an
 *   amount, and no word that means money going out, a request, an offer or an OTP.
 *
 * The payer's name is matched over but never captured: nothing the parser returns comes from it.
 */
object UpiParser {
    private val packages =
        mapOf(
            "com.phonepe.app" to UpiApp.PhonePe,
            "com.phonepe.app.business" to UpiApp.PhonePe,
            "com.google.android.apps.nbu.paisa.user" to UpiApp.GooglePay,
            "com.google.android.apps.nbu.paisa.merchant" to UpiApp.GooglePay,
            "net.one97.paytm" to UpiApp.Paytm,
            "com.paytm.business" to UpiApp.Paytm,
            "in.org.npci.upiapp" to UpiApp.Bhim
        )

    /** `adb shell cmd notification post` posts as this package. Debug builds only; reported as [UpiApp.Simulated]. */
    const val SHELL_PACKAGE = "com.android.shell"

    /** True for the packages worth reading at all: everything else is dropped before any extra is touched. */
    fun watches(packageName: String, allowShell: Boolean): Boolean = packageName in packages || (allowShell && packageName == SHELL_PACKAGE)

    private const val NUMBER = "([0-9][0-9,]*(?:\\.[0-9]{1,2})?)"

    // Google Pay's own shape: anchored, the name is skipped (not captured), two decimals as captured.
    private val gpayReceived = Regex("^.+\\s+paid you\\s+₹\\s?$NUMBER\\s*$", RegexOption.IGNORE_CASE)

    private val amountBefore = Regex("(?:₹|rs\\.?|inr|रु\\.?|रुपये)\\s*$NUMBER")
    private val amountAfter = Regex("$NUMBER\\s*(?:₹|rs\\.?|inr|रुपये|रु\\.?)")

    // Clause breaks: a new line, "|", ";", or a full stop followed by a space (not "Rs. 50" or "No. 4123").
    private val clauseBreak = Regex("[\\n|;]+|(?<!rs)(?<!no)\\.\\s+")
    private val balance = Regex("balance|\\bbal\\b|\\bavl\\b|\\bavailable|बैलेंस|शेष")

    // Where the part of the text that holds the balance word starts: a clause break or a comma.
    // A comma between digits is part of an amount ("₹1,240"), not a break.
    private val fragmentBreak = Regex("[\\n|;]|,(?![0-9])|(?<!rs)(?<!no)\\.\\s+")
    private val credit = Regex("received|paid you|paid to you|credited|has sent you|sent you|प्राप्त|मिले|मिला|जमा")
    private val notCredit =
        Regex(
            "you paid|paid to(?!\\s+you\\b)|sent to|debited|request|collect|refund|cashback|offer|reward|failed|declined|pending|" +
                "reminder|\\bdue\\b|\\botp\\b|one time password|verification code|भुगतान किया|डेबिट|अनुरोध|" +
                "रिफंड|कैशबैक|विफल|ओटीपी"
        )
    private val ref =
        Regex("(?:upi\\s*ref(?:erence)?\\.?\\s*(?:no\\.?|number|id)?|ref\\.?\\s*(?:no\\.?)?|utr)\\s*[:#-]?\\s*([0-9]{10,16})")

    fun parse(alert: UpiAlert, allowShell: Boolean = false): UpiCredit? {
        val app =
            packages[alert.packageName]
                ?: if (allowShell && alert.packageName == SHELL_PACKAGE) UpiApp.Simulated else return null
        if (alert.isGroupSummary) return null
        val title = alert.title.orEmpty().ifBlank { alert.titleBig.orEmpty() }.trim()
        val body = alert.bigText.orEmpty().ifBlank { alert.text.orEmpty() }.trim()
        if (title.isEmpty() && body.isEmpty()) return null // Google Pay's empty group summary, posted with each payment

        if (app == UpiApp.GooglePay || app == UpiApp.Simulated) {
            gpayReceived.matchEntire(normalise(title))?.let { m ->
                return paise(m.groupValues[1])?.let { UpiCredit(it, app, findRef(body), verified = true) }
            }
        }
        val full = normalise("$title. $body").lowercase()
        if (notCredit.containsMatchIn(full) || !credit.containsMatchIn(full)) return null
        val amount = creditAmount(full) ?: return null
        return UpiCredit(amount, app, findRef(full))
    }

    /**
     * The amount of the credit itself, never a balance: the text is cut at the first balance word (balance, bal, avl,
     * available), so nothing from there on counts, across line breaks; the part of the credit clause before it still
     * does ("₹75 received, details available" is ₹75), except the fragment holding the balance word, back to the last
     * comma or clause break ("received, ₹1,240 closing balance" is null). The amount must be in the same fragment as
     * the word that says received or credited, and every such fragment must agree on it. No amount there, or two
     * different ones anywhere, means null: the alert never closes a bill and the owner enters it by hand.
     */
    private fun creditAmount(full: String): Long? {
        val beforeBalance =
            balance.find(full)?.let { b ->
                // Cut at the balance word, and drop the whole fragment it sits in (back to the last comma or clause
                // break): any amount there describes the balance ("received, ₹1,240 closing balance").
                val head = full.substring(0, b.range.first)
                fragmentBreak.findAll(head).lastOrNull()?.let { head.substring(0, it.range.last + 1) } ?: ""
            } ?: full
        // The amount must sit in the same fragment as the credit word ("₹75 received"), so an amount set off by a comma
        // before a balance ("received, ₹1,240, available balance") is never the credit.
        val clauses = beforeBalance.split(fragmentBreak).map { it.trim() }.filter { it.isNotEmpty() }
        // Every credit fragment left must agree on one amount: "received ₹240, credited ₹300" is null, not ₹240.
        val credited = clauses.filter { credit.containsMatchIn(it) }.flatMap { amountsIn(it) }.toSet()
        return credited.singleOrNull()
    }

    private fun amountsIn(text: String): Set<Long> =
        (amountBefore.findAll(text) + amountAfter.findAll(text)).mapNotNull { paise(it.groupValues[1]) }.toSet()

    private fun findRef(text: String): String? = ref.find(text.lowercase())?.groupValues?.get(1)

    private fun normalise(s: String) = Normalizer.normalize(s, Normalizer.Form.NFC).replace('\u00A0', ' ').replace('\u202F', ' ')

    /** ₹ text to paise; a counter sale is at most ₹1 lakh. */
    internal fun paise(raw: String): Long? {
        val clean = raw.replace(",", "")
        val rupees = clean.substringBefore('.').toLongOrNull() ?: return null
        val fraction = clean.substringAfter('.', "").padEnd(2, '0').take(2).toLongOrNull() ?: 0L
        val value = rupees * PAISE + fraction
        return value.takeIf { it in 1..MAX_PAISE }
    }

    private const val PAISE = 100L
    private const val MAX_PAISE = 10_000_000L
}

/**
 * The same notification twice (an update, a re-post after the listener reconnects) gives the same hash, so the
 * server returns the first result instead of a second bill. Built from the app, the amount, Android's notification
 * key and its `when` time: never from the text, so the payer's name is not in it.
 */
fun notificationHash(app: UpiApp, amountPaise: Long, key: String, whenMillis: Long): String {
    val digest = MessageDigest.getInstance("SHA-256").digest("${app.wire}|$amountPaise|$key|$whenMillis".toByteArray())
    return Base64.getUrlEncoder().withoutPadding().encodeToString(digest)
}

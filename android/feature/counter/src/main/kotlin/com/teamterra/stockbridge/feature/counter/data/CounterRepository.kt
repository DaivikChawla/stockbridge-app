package com.teamterra.stockbridge.feature.counter.data

import com.teamterra.stockbridge.core.data.consent.ConsentRepository
import com.teamterra.stockbridge.core.data.onboarding.CounterMode
import com.teamterra.stockbridge.core.data.outbox.Outbox
import com.teamterra.stockbridge.core.data.outbox.OutboxKind
import com.teamterra.stockbridge.core.data.outbox.OutboxScope
import com.teamterra.stockbridge.core.model.api.CatalogueItemOut
import com.teamterra.stockbridge.core.model.api.ConsentKind
import com.teamterra.stockbridge.core.model.api.CounterClose
import com.teamterra.stockbridge.core.model.api.CounterEdit
import com.teamterra.stockbridge.core.model.api.DemoLineOut
import com.teamterra.stockbridge.core.model.api.EventOut
import com.teamterra.stockbridge.core.model.api.EventType
import com.teamterra.stockbridge.core.model.api.HeardOut
import com.teamterra.stockbridge.core.model.api.Locale
import com.teamterra.stockbridge.core.model.api.ManualItem
import com.teamterra.stockbridge.core.model.api.ManualSaleIn
import com.teamterra.stockbridge.core.model.api.ParseIn
import com.teamterra.stockbridge.core.model.api.ParseOut
import com.teamterra.stockbridge.core.model.api.PaymentIn
import com.teamterra.stockbridge.core.model.api.SaleAnswer
import com.teamterra.stockbridge.core.model.api.SaleOut
import com.teamterra.stockbridge.core.model.api.TopItemOut
import com.teamterra.stockbridge.core.network.StockbridgeJson
import com.teamterra.stockbridge.core.network.auth.StoredSession
import com.teamterra.stockbridge.core.network.auth.TokenStore
import com.teamterra.stockbridge.core.network.http.ApiError
import com.teamterra.stockbridge.core.network.http.ApiResult
import com.teamterra.stockbridge.core.network.shop.ShopApi
import com.teamterra.stockbridge.feature.counter.speech.ListenStatus
import com.teamterra.stockbridge.feature.counter.speech.StopReason
import com.teamterra.stockbridge.feature.counter.upi.UpiApp
import com.teamterra.stockbridge.feature.counter.upi.UpiCredit
import com.teamterra.stockbridge.feature.counter.upi.notificationHash
import java.time.Instant
import java.util.UUID
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull

/** What the listener or the service needs to know before it captures anything. */
enum class Gate { Allowed, SignedOut, NoConsent }

/**
 * Who was signed in, for which shop, when an alert's or the mic's consent was verified; used under it only.
 * [login] is the server's id for that sign-in ([StoredSession.loginId], ADR-035), so a new sign-in by the same owner
 * is a different ticket, even within the same second.
 */
data class AlertTicket(val userId: String, val shopId: String, val baseUrl: String, val login: String = "") {
    companion object {
        /** The ticket for [session] on its first shop; null with no shop. */
        fun of(session: StoredSession): AlertTicket? =
            session.shopIds.firstOrNull()?.let { AlertTicket(session.userId, it, session.baseUrl, session.loginId) }
    }
}

/** A consent asked of the server now: it said yes, it said no (or the session changed), or it didn't answer. */
enum class Confirmed { Yes, No, NoAnswer }

/** Whether the mic may start: [Allowed.ticket] is the session and shop the server's yes was for. */
sealed interface MicStart {
    data class Allowed(val ticket: AlertTicket) : MicStart

    data class Blocked(val reason: StopReason) : MicStart
}

/** An alert cleared to be read under [ticket]. [late]: it was held while the server couldn't answer. */
data class CheckedAlert(val ticket: AlertTicket, val late: Boolean)

/** The counter's shelf and names: the shop, its catalogue and its packs left per item. */
data class CounterShop(
    val name: String? = null,
    val catalogue: Map<String, CatalogueItemOut> = emptyMap(),
    val packsLeft: Map<String, Int> = emptyMap()
)

/**
 * The Auto counter's live state, shared by the Counter screen, the counter service and the payment listener.
 *
 * - **Online, the server matches** (prompt 14): each final result goes to `/counter/{shop}/heard`, each payment to
 *   `/payments/notification`, and the server's answer is shown.
 * - **Offline, the phone pairs** (plan review): the server stamps words and payments on arrival, so replaying them
 *   later could join two customers. A payment with words held on the phone becomes one `POST /sales` in the outbox
 *   with the words, the amount and the notification hash; the server runs the same checksum when it arrives.
 *   Unpaired words stay in memory only, at most two minutes.
 *
 * Nothing here logs words or notification text.
 */
class CounterRepository(
    private val api: CounterApi,
    private val shopApi: ShopApi,
    private val tokens: TokenStore,
    private val consents: ConsentRepository,
    private val outbox: Outbox,
    private val scope: CoroutineScope,
    events: Flow<EventOut>,
    private val locale: () -> Locale,
    private val clock: () -> Long = System::currentTimeMillis,
    /** The saved counter mode, wherever it is changed (the Counter or Settings). */
    private val mode: Flow<CounterMode> = emptyFlow()
) {
    private val mutable = MutableStateFlow(CounterState())
    val state: StateFlow<CounterState> = mutable.asStateFlow()

    private val shopInfo = MutableStateFlow(CounterShop())
    val shop: StateFlow<CounterShop> = shopInfo.asStateFlow()

    private val topItemsFlow = MutableStateFlow<List<TopItemOut>>(emptyList())

    /** Manual's tiles: the shop's most-sold items, fixed for the day by the server. */
    val topItems: StateFlow<List<TopItemOut>> = topItemsFlow.asStateFlow()

    /** Set by the counter service: listening, paused, or stopped and why. */
    val listen = MutableStateFlow<ListenStatus>(ListenStatus.Off)

    /** The owner pressed Stop (screen or notification): nothing starts listening again until they press Start. */
    val stoppedByOwner = MutableStateFlow(false)

    /** Whether Android has the payment-alert listener bound now (granted in Settings is not the same as bound). */
    val listenerConnected = MutableStateFlow(false)

    private val pairing = Mutex()
    private val counterWrites = Mutex()

    /** Held payments that were sent, or paired into a queued bill, after all. Under [pairing]. */
    private val settledHeld = HashSet<String>()
    private val verifiedAt = mutableMapOf<String, Long>()
    private var closing = false
    private val alertIds = LinkedHashMap<String, Pair<Long, String>>()

    /** Each alert keeps the ticket it was read under, by its hash: retries, pairing and the owner's Yes use that one. */
    private val tickets = LinkedHashMap<String, AlertTicket>()

    /** Alerts held unread right now, waiting for the server to confirm consent. */
    private val held = AtomicInteger(0)
    private val undoLock = Any()
    private var undoSending = false

    private val recent = ArrayDeque<String>()
    private val clearedUtterances = LinkedHashSet<String>()
    private var undo: Job? = null

    /** The signed-in login the counter belongs to now (ADR-035). */
    @Volatile private var loginNow: String? = null

    @Volatile private var inManual = false

    /** Counts mode changes: a Start still being checked when the mode changed never opens the mic (#80 review). */
    @Volatile var modeChanges = 0
        private set

    /** The question the phone read aloud last, and when: its own voice is not a customer (task 32b). */
    @Volatile private var spoken: Pair<String, Long>? = null

    init {
        scope.launch {
            // A new login, even the same owner's on the same shop (ADR-035), starts a fresh counter: words heard for
            // the old login never reach the new one's bills (task 24b).
            tokens.session.map { it?.shopIds?.firstOrNull() to it?.loginId }.distinctUntilChanged().collect { (shopId, login) ->
                loginNow = login
                forgetStop()
                undo?.cancel()
                synchronized(recent) { recent.clear() }
                synchronized(clearedUtterances) { clearedUtterances.clear() }
                shopInfo.value = CounterShop()
                topItemsFlow.value = emptyList()
                dispatch(CounterEvent.ShopChanged(shopId, login))
                if (shopId != null) load(shopId)
            }
        }
        scope.launch { events.collect(::onEvent) }
        // Manual ends Auto's turn: coming back to Auto needs the owner's Start, whatever stopped it before. Either way
        // round, so a stop that lands just after the switch to Manual is forgotten on the way back.
        scope.launch {
            mode.distinctUntilChanged().collect {
                inManual = it != CounterMode.Auto
                modeChanges++
                forgetStop()
            }
        }
        scope.launch {
            while (true) {
                delay(PRUNE_MS)
                dispatch(CounterEvent.Prune(clock()))
            }
        }
    }

    fun dispatch(event: CounterEvent) = mutable.update { reduce(it, event) }

    /**
     * Why the counter stopped belongs to the login and the mode it stopped in. Some reasons start again by themselves
     * when their gate reopens, so after a sign-in or a switch to Manual the counter is simply off (issue #56, consent).
     */
    private fun forgetStop() = listen.update { if (it is ListenStatus.Stopped) ListenStatus.Off else it }

    /** The counter service ended as [status]. In Manual that is always plain Off, however late the reason arrives. */
    fun listenEnded(status: ListenStatus) {
        listen.value = if (inManual) ListenStatus.Off else status
    }

    private val shopId: String? get() = mutable.value.shopId

    /** Names, prices and shelf counts; the open counter. */
    suspend fun load(shopId: String) {
        (shopApi.shop(shopId) as? ApiResult.Ok)?.let { r -> shopInfo.update { it.copy(name = r.value.name) } }
        (shopApi.catalogue() as? ApiResult.Ok)?.let { r -> shopInfo.update { s -> s.copy(catalogue = r.value.associateBy { it.id }) } }
        loadShelf(shopId)
        (api.counter(shopId) as? ApiResult.Ok)?.let { dispatch(CounterEvent.CounterLoaded(it.value)) }
    }

    private suspend fun loadShelf(shopId: String) {
        (api.lots(shopId) as? ApiResult.Ok)?.let { r ->
            val left = r.value.groupBy { it.itemId }.mapValues { (_, lots) -> lots.sumOf { (it.qty - it.reservedQty).coerceAtLeast(0) } }
            shopInfo.update { it.copy(packsLeft = left) }
        }
    }

    /** Price per pack from the catalogue, for the basket chits. */
    fun priceOf(itemId: String): Long? = shopInfo.value.catalogue[itemId]?.mrpPaise?.toLong()

    // ---------------------------------------------------------------- gates

    /** Payment alerts may be read only with the owner's live notification consent, confirmed by the server now. */
    suspend fun alertsGate(): Gate {
        val session = tokens.current() ?: return Gate.SignedOut
        val shop = session.shopIds.firstOrNull() ?: return Gate.SignedOut
        return if (confirmNow(session, shop, ConsentKind.NOTIFICATION_ACCESS) == Confirmed.Yes) Gate.Allowed else Gate.NoConsent
    }

    /**
     * One snapshot of who is signed in and for which shop, taken before the alert's text is read, with the alerts
     * consent confirmed by the server for that shop now (never a cached grant: no answer means no ticket). The alert
     * is parsed and posted under this ticket only; if the session or the shop changes in between, it is dropped.
     */
    suspend fun alertTicket(): AlertTicket? = (checkAlert() as? TicketCheck.Granted)?.ticket

    private sealed interface TicketCheck {
        data class Granted(val ticket: AlertTicket) : TicketCheck

        data object Refused : TicketCheck

        /** [ticket]: the session as it was before the server was asked. */
        data class NoAnswer(val ticket: AlertTicket) : TicketCheck
    }

    /** [expected]: the session the alert arrived under; any other session (even for the same shop) is a no. */
    private suspend fun checkAlert(expected: AlertTicket? = null, timeoutMs: Long = GATE_TIMEOUT_MS): TicketCheck {
        val session = tokens.current() ?: return TicketCheck.Refused
        val shop = session.shopIds.firstOrNull() ?: return TicketCheck.Refused
        val ticket = AlertTicket.of(session) ?: return TicketCheck.Refused
        if (expected != null && ticket != expected) return TicketCheck.Refused
        return when (confirmNow(session, shop, ConsentKind.NOTIFICATION_ACCESS, timeoutMs)) {
            // The check suspends: the session or shop may have changed meanwhile. Same snapshot, or nothing.
            Confirmed.Yes -> if (still(ticket)) TicketCheck.Granted(ticket) else TicketCheck.Refused

            Confirmed.No -> TicketCheck.Refused

            Confirmed.NoAnswer -> TicketCheck.NoAnswer(ticket)
        }
    }

    /**
     * For the listener: clears an alert posted at [postedAtMillis] to be read, before any of its text is touched.
     * - The server says yes now: read it.
     * - It says no, or the session changes: dropped unread at once.
     * - No answer: held unread, under the session it arrived in, and the server asked again every few seconds until
     *   the alert is older than the server's window for a payment to meet its words. A yes in time clears it as
     *   [CheckedAlert.late]: the owner confirms it with one tap, since the server matches it on arrival and the
     *   customer may have gone. Past the window (or with too many held), it is dropped unread and the owner is told
     *   to add the bill in Manual.
     */
    suspend fun awaitAlertTicket(postedAtMillis: Long): CheckedAlert? {
        val first =
            when (val c = checkAlert()) {
                is TicketCheck.Granted -> return CheckedAlert(c.ticket, late = false)

                TicketCheck.Refused -> return null

                // Held under the session as it was before the first question, never a later one.
                is TicketCheck.NoAnswer -> c.ticket
            }
        val deadline = postedAtMillis + CounterRules.WORDS_AFTER_PAYMENT_MS
        if (held.incrementAndGet() > MAX_HELD) {
            held.decrementAndGet()
            dispatch(CounterEvent.Problem(CounterProblem.AlertUnchecked))
            return null
        }
        try {
            while (clock() + HELD_RETRY_MS <= deadline) {
                delay(HELD_RETRY_MS)
                // The question itself may not run past the deadline.
                when (val c = checkAlert(expected = first, timeoutMs = minOf(GATE_TIMEOUT_MS, deadline - clock()))) {
                    // The deadline is checked after the answer too, before anything is read.
                    is TicketCheck.Granted -> if (clock() <= deadline) return CheckedAlert(c.ticket, late = true) else break

                    TicketCheck.Refused -> return null

                    is TicketCheck.NoAnswer -> Unit
                }
            }
        } finally {
            held.decrementAndGet()
        }
        dispatch(CounterEvent.Problem(CounterProblem.AlertUnchecked))
        return null
    }

    /** The same login (token digest), user, server and shop as [ticket], and the counter is on that shop. */
    private suspend fun still(ticket: AlertTicket): Boolean = sessionOf(ticket) != null

    /** The signed-in session, if it is still exactly [ticket]'s login on the counter's shop; null otherwise. */
    private suspend fun sessionOf(ticket: AlertTicket): StoredSession? =
        tokens.current()?.takeIf { AlertTicket.of(it) == ticket && shopId == ticket.shopId }

    /**
     * Runs [read] (the listener reading a notification's extras) only if [ticket]'s login is still the one signed in,
     * checked immediately before, with no suspension between the check and the read. Null means dropped unread.
     */
    suspend fun <T> readUnder(ticket: AlertTicket, read: () -> T): T? = if (still(ticket)) read() else null

    /**
     * Before the mic opens: Android's permission, then the microphone consent confirmed by the server now (a cached
     * copy is never enough). Null means start; otherwise why not. If the server can't answer, the answer is no.
     */
    suspend fun micStartBlocker(hasPermission: Boolean): StopReason? = (micStart(hasPermission) as? MicStart.Blocked)?.reason

    /** As [micStartBlocker], with the session and shop the yes was given for: the engine starts for that shop only. */
    suspend fun micStart(hasPermission: Boolean): MicStart {
        if (!hasPermission) return MicStart.Blocked(StopReason.NoPermission)
        val session = tokens.current() ?: return MicStart.Blocked(StopReason.SignedOut)
        val shop = session.shopIds.firstOrNull() ?: return MicStart.Blocked(StopReason.SignedOut)
        val ticket = AlertTicket.of(session) ?: return MicStart.Blocked(StopReason.SignedOut)
        return when (confirmNow(session, shop, ConsentKind.MICROPHONE)) {
            // The yes is for this session and shop only: if either changed while the server was asked, no start.
            Confirmed.Yes -> if (still(ticket)) MicStart.Allowed(ticket) else MicStart.Blocked(StopReason.SignedOut)

            // That no is about this login only: after a sign-out it must not wait for the next owner's consent.
            Confirmed.No -> MicStart.Blocked(if (still(ticket)) StopReason.NoConsent else StopReason.SignedOut)

            Confirmed.NoAnswer -> MicStart.Blocked(StopReason.ConsentUnverified)
        }
    }

    /** Android notification identities reserved before their consent check, with when they were reserved. */
    private val claims = LinkedHashMap<String, Long>()

    /**
     * The listener's whole path for one notification (task 21, parent review). Its [identity] (Android's key, known
     * before any text is read) is reserved **before** the consent check, so a repost while the first is checked or
     * held never runs its own check, never gets a quick yes and never takes the Auto path or the outbox: the first
     * callback decides, and a held alert stays held (late) across reposts. The claim is kept when the alert was dropped
     * unread or was late, so a later repost can't revive it as an ordinary payment; an ordinary alert releases it
     * (later updates of it are deduplicated by digest in [onAlert]). [read] runs under the ticket, with no suspension
     * between the session check and the read. Returns whether the notification was read.
     */
    suspend fun admitAlert(identity: String, postedAtMillis: Long, read: (CheckedAlert) -> Unit): Boolean {
        if (!claim(identity)) return false
        val checked = awaitAlertTicket(postedAtMillis) ?: return false // claim kept: dropped unread stays dropped
        val done = readUnder(checked.ticket) { read(checked) } != null
        if (done && !checked.late) release(identity)
        return done
    }

    private fun claim(identity: String): Boolean = synchronized(claims) {
        val now = clock()
        claims.entries.removeAll { now - it.value > CounterRules.STALE_ALERT_MS }
        if (identity in claims) return false
        claims[identity] = now
        true
    }

    private fun release(identity: String) = synchronized(claims) { claims.remove(identity) }

    /** True while [ticket]'s user, server and shop are still the ones signed in and on the counter. */
    suspend fun isCurrent(ticket: AlertTicket): Boolean = still(ticket)

    /**
     * One read from the server, now. Yes only if the server's own answer for this shop says the consent is live and
     * no withdrawal is pending on this phone; no cached or remembered grant counts. A yes also refreshes [verify]'s record; a no clears it.
     */
    private suspend fun confirmNow(session: StoredSession, shop: String, kind: ConsentKind, timeoutMs: Long = GATE_TIMEOUT_MS): Confirmed {
        if (timeoutMs <= 0) return Confirmed.NoAnswer
        // Sent as the captured login (ADR-035): a sign-in meanwhile can't answer for it.
        val read = withTimeoutOrNull(timeoutMs) { consents.confirmLiveAs(session, shop, kind) }
        if (read !is ApiResult.Ok) return Confirmed.NoAnswer
        // This read's own answer; a read overtaken by a change on this phone is no answer.
        val live = read.value ?: return Confirmed.NoAnswer
        val key = "$shop:${kind.name}"
        synchronized(verifiedAt) { if (live) verifiedAt[key] = clock() else verifiedAt.remove(key) }
        return if (live) Confirmed.Yes else Confirmed.No
    }

    /** The microphone consent for a mic already open: the counter service calls this on a timer while it listens. */
    suspend fun micVerified(): Boolean {
        val shop = tokens.current()?.shopIds?.firstOrNull() ?: return false
        return verify(shop, ConsentKind.MICROPHONE)
    }

    /**
     * For a mic that is already open (the service's timer) and for words already heard: a read younger than
     * [CONSENT_FRESH_MS] is trusted, else the server is asked again. If the server can't be reached, it fails closed at
     * once (task 24: no 2-minute grace for an open mic). A read that says off clears the grant at once.
     * Never used to read an alert or to open the mic: those use [confirmNow].
     */
    private suspend fun verify(shop: String, kind: ConsentKind): Boolean {
        val now = clock()
        val key = "$shop:${kind.name}"
        val last = synchronized(verifiedAt) { verifiedAt[key] }
        val held = consents.state.value.let { it.shopId == shop && it.isLive(kind) }
        if (last != null && now - last <= CONSENT_FRESH_MS && held) return true
        val read = withTimeoutOrNull(GATE_TIMEOUT_MS) { consents.refresh(shop) }
        if (read is ApiResult.Ok) {
            val live = read.value.shopId == shop && read.value.isLive(kind)
            synchronized(verifiedAt) { if (live) verifiedAt[key] = clock() else verifiedAt.remove(key) }
            return live
        }
        return false
    }

    // ---------------------------------------------------------------- speech

    fun onPartial(text: String?) = dispatch(CounterEvent.Partial(text?.takeUnless(::isOwnVoice)))

    /** The screen is reading [question] aloud now (the one-tap question, beat F2). */
    fun onSpoken(question: String) {
        spoken = question to clock()
    }

    private fun isOwnVoice(text: String) = spoken?.let { (question, since) -> clock() - since <= ECHO_MS && isEcho(text, question) } == true

    /** A final result from the phone's own recognizer: the server parses and matches it. */
    fun onFinal(text: String, utteranceId: String = newUtteranceId(), ticket: AlertTicket? = null) {
        val shop = shopId ?: return
        // Heard for a login that is no longer this counter's: dropped before it reaches any state (task 24b).
        if (ticket != null && (ticket.shopId != shop || ticket.login != loginNow)) return
        val at = clock()
        // The phone asked its question aloud and heard itself: never a customer's words.
        if (isOwnVoice(text)) {
            dispatch(CounterEvent.Partial(null))
            return
        }
        dispatch(CounterEvent.WordsHeard(HeardWords(text, at, utteranceId)))
        scope.launch {
            // Sent only as the login the mic's yes was for (task 24b): a result that outlived it is dropped.
            val sender = ticket?.let { sessionOf(it) ?: return@launch }
            if (wasCleared(utteranceId)) return@launch
            val key = UUID.nameUUIDFromBytes("heard|$shop|$utteranceId".toByteArray()).toString()
            when (val r = api.heard(shop, text, utteranceId, locale(), key, sender)) {
                is ApiResult.Ok -> if (ticket == null || still(ticket)) applied(utteranceId, r.value)

                is ApiResult.Failure -> {
                    if (wasCleared(utteranceId)) return@launch
                    when (r.error) {
                        // Never reached the server: these words may go on a bill made on the phone.
                        ApiError.Offline -> {
                            dispatch(CounterEvent.Delivered(setOf(utteranceId), Delivery.NotDelivered))
                            pairOffline()
                        }

                        // A timeout may have landed: never paired; sent again with the same key and utterance id
                        // (the server ignores a repeat) until the server answers either way.
                        ApiError.Timeout -> {
                            dispatch(CounterEvent.Delivered(setOf(utteranceId), Delivery.Uncertain))
                            reconcile(shop, text, utteranceId, key, at, ticket)
                        }

                        else -> {
                            dispatch(CounterEvent.Delivered(setOf(utteranceId), Delivery.NotDelivered))
                            problem(r.error)
                        }
                    }
                }
            }
        }
    }

    private suspend fun reconcile(shop: String, text: String, utteranceId: String, key: String, at: Long, ticket: AlertTicket?) {
        while (clock() - at <= CounterRules.POOL_MS && shopId == shop && !wasCleared(utteranceId)) {
            delay(HELD_RETRY_MS)
            if (wasCleared(utteranceId)) return
            val sender = ticket?.let { sessionOf(it) ?: return }
            when (val r = api.heard(shop, text, utteranceId, locale(), key, sender)) {
                is ApiResult.Ok -> {
                    if (ticket == null || still(ticket)) applied(utteranceId, r.value)
                    return
                }

                is ApiResult.Failure -> if (!r.error.isNetwork()) return problem(r.error)
            }
        }
    }

    /** Sarvam path: the socket's final transcript; it counts as on the server once its `items.parsed` arrives. */
    fun onSocketFinal(text: String, utteranceId: String) =
        dispatch(CounterEvent.WordsHeard(HeardWords(text, clock(), utteranceId, Delivery.Sent)))

    fun onSocketParsed(utteranceId: String?, out: HeardOut) = applied(utteranceId, out)

    private fun wasCleared(utteranceId: String) = synchronized(clearedUtterances) { utteranceId in clearedUtterances }

    private fun applied(utteranceId: String?, out: HeardOut) {
        val stale = out.counter.lines.filter { it.utteranceId?.let(::wasCleared) == true }.map { it.id }.toSet()
        if (stale.isNotEmpty()) dispatch(CounterEvent.LinesCleared(stale))
        if (utteranceId?.let(::wasCleared) == true && out.sale == null) return
        dispatch(CounterEvent.HeardApplied(utteranceId, out))
        if (out.sale?.status in SAVED) shopId?.let { scope.launch { loadShelf(it) } }
    }

    // ---------------------------------------------------------------- payments

    /**
     * The same notification (an update that adds a UPI reference, a re-post) keeps the identity it had first: within
     * the alert window, the same Android key and amount give back the first digest.
     */
    fun alertHash(app: UpiApp, amountPaise: Long, key: String, whenMillis: Long): String = synchronized(alertIds) {
        val now = clock()
        alertIds.entries.removeAll { now - it.value.first > CounterRules.STALE_ALERT_MS }
        val id = "$key|${app.wire}|$amountPaise"
        alertIds[id]?.second ?: notificationHash(app, amountPaise, key, whenMillis).also { alertIds[id] = now to it }
    }

    /**
     * From the listener, already parsed under [ticket] (only app, amount, time and digest leave the callback). A
     * verified shape is posted at once; any other, or one held while consent couldn't be confirmed ([late]), waits for
     * the owner's Yes.
     */
    fun onAlert(credit: UpiCredit, postedAtMillis: Long, hash: String, ticket: AlertTicket, late: Boolean = false) {
        if (ticket.shopId != shopId) return // the session changed while the alert was checked
        if (!remember(hash)) return
        keepTicket(hash, ticket)
        if (!credit.verified || late) {
            // One question at a time on screen; the others wait in the state for their turn.
            dispatch(CounterEvent.UnverifiedArrived(UnverifiedPayment(credit.amountPaise, credit.app, postedAtMillis, hash, ticket, late)))
            return
        }
        post(PaymentView(credit.amountPaise, credit.app.wire, credit.app == UpiApp.Simulated, postedAtMillis, hash), ticket)
    }

    /** [hash]: the alert the owner saw when they tapped, so a second tap never answers the next one. */
    fun answerUnverified(yes: Boolean, hash: String? = null) {
        val u = mutable.value.unverified ?: return
        if (hash != null && u.hash != hash) return
        dispatch(CounterEvent.UnverifiedAnswered(u.hash))
        if (!yes) return
        // Posted only under the ticket the alert was read under: the same session and shop, with the consent confirmed
        // by the server again now (time has passed). No answer means not posted, and the owner is told.
        val ticket = u.ticket ?: return
        scope.launch {
            val session = sessionOf(ticket) ?: return@launch
            when (confirmNow(session, ticket.shopId, ConsentKind.NOTIFICATION_ACCESS)) {
                Confirmed.Yes -> Unit

                Confirmed.No -> return@launch

                // Not posted; the question comes back so the owner can try again once the server answers.
                Confirmed.NoAnswer -> return@launch askAgain(u)
            }
            if (!still(ticket)) return@launch
            // Again now: the next customer may have paid or spoken while the server was asked.
            if (u.late || mutable.value.overtook(u)) {
                // Never posted as a payment: the server would match it on arrival against whatever words are in the
                // pool, maybe the next customer's. Manual saves it with its own items only (task 21).
                dispatch(CounterEvent.HandedToManual(ManualPayment.Late(u.amountPaise, u.app, u.hash, u.postedAtMillis, ticket)))
                return@launch
            }
            post(PaymentView(u.amountPaise, u.app.wire, simulated = false, atMillis = u.postedAtMillis, hash = u.hash), ticket)
        }
    }

    private suspend fun askAgain(u: UnverifiedPayment) {
        // Only for the session the alert was read under: another owner never sees it.
        if (u.ticket == null || !still(u.ticket)) return
        dispatch(CounterEvent.UnverifiedReturned(u))
        dispatch(CounterEvent.Problem(CounterProblem.ServerError))
    }

    /** Demo mode only, behind the Simulated tag: a payment that no UPI app sent. */
    fun simulatePayment(amountPaise: Long) {
        val hash = UUID.randomUUID().toString().replace("-", "")
        scope.launch {
            val session = tokens.current() ?: return@launch
            val ticket = AlertTicket.of(session) ?: return@launch
            keepTicket(hash, ticket)
            post(PaymentView(amountPaise, UpiApp.Simulated.wire, simulated = true, atMillis = clock(), hash = hash), ticket)
        }
    }

    /** Demo mode only: the server's demo lines for the panel. */
    suspend fun demoLines(): ApiResult<List<DemoLineOut>> = api.demoLines()

    /**
     * Demo mode only: one of the server's demo lines ([line], by its number) and a Simulated amount become one Simulated
     * bill (`simulated_upi`). The server supplies the words, so nothing was captured on this phone: no mic consent is
     * needed, and no payment reference is sent (task 24c, ADR-036). The words never enter the live speech pool.
     */
    fun simulateSale(line: Int, amountPaise: Long) {
        val shop = shopId ?: return
        val request = UUID.randomUUID().toString()
        dispatch(CounterEvent.SimulationRequested(request))
        scope.launch {
            val created = iso(clock())
            val body =
                ManualSaleIn(
                    shopId = shop,
                    paidPaise = amountPaise.toInt(),
                    paymentSource = "simulated_upi",
                    upiApp = UpiApp.Simulated.wire,
                    clientCreatedAt = created,
                    demoLine = line
                )
            when (val r = api.createSale(body, UUID.randomUUID().toString())) {
                is ApiResult.Ok -> {
                    dispatch(
                        CounterEvent.SimulatedSale(
                            request,
                            PaymentView(amountPaise, UpiApp.Simulated.wire, true, clock(), "demo-$request"),
                            r.value
                        )
                    )
                    if (r.value.status in SAVED) loadShelf(shop)
                }

                is ApiResult.Failure -> problem(r.error)
            }
        }
    }

    private fun post(view: PaymentView, ticket: AlertTicket) {
        val shop = ticket.shopId
        scope.launch {
            if (!still(ticket)) return@launch
            flushChosenNow() // a new customer is paying: finish the last tap first
            val key = UUID.nameUUIDFromBytes("pay|$shop|${view.hash}".toByteArray()).toString()
            val body = PaymentIn(shop, view.amountPaise.toInt(), view.app, postedAt = iso(view.atMillis), notificationHash = view.hash)
            // Sent as the alert's own login and server, never whoever is signed in by the time the call runs (24b).
            val sender = sessionOf(ticket) ?: return@launch
            val r = counterWrites.withLock {
                if (!still(ticket)) return@launch
                api.payment(body, key, sender)
            }
            if (!still(ticket)) return@launch
            when (r) {
                is ApiResult.Ok -> {
                    dispatch(CounterEvent.PaymentPosted(view, r.value))
                    if (r.value.status == "waiting") expireWait(view, r.value.paymentId)
                    if (r.value.sale?.status in SAVED) loadShelf(shop)
                }

                is ApiResult.Failure ->
                    if (r.error.isNetwork()) {
                        dispatch(CounterEvent.PaymentHeld(view))
                        expireWait(view, paymentId = null)
                        pairOffline()
                        retryHeld(ticket, view, key, body)
                        val left = view.atMillis + CounterRules.WORDS_AFTER_PAYMENT_MS - clock()
                        if (left > 0) delay(left)
                        handOverUnheard(ticket, view)
                    } else {
                        forget(view.hash) // a refused post may be tried again if Android posts the alert again
                        problem(r.error)
                    }
            }
        }
    }

    /**
     * A payment held on the phone is sent again while the customer can still be at the counter (the server's 30 s
     * window). If words arrive offline first, [pairOffline] makes the bill instead; either way it is sent once.
     */
    private suspend fun retryHeld(ticket: AlertTicket, view: PaymentView, key: String, body: PaymentIn) {
        val shop = ticket.shopId
        while (clock() - view.atMillis <= CounterRules.WORDS_AFTER_PAYMENT_MS) {
            delay(HELD_RETRY_MS)
            // Under the alert's own ticket only: another session (even for the same shop) never posts it. A withdrawal
            // seen on this phone stops it too (the server checks the consent again on every post).
            if (!still(ticket) || withdrawn(shop, ConsentKind.NOTIFICATION_ACCESS)) return
            val held = pairing.withLock {
                val s = mutable.value
                s.shopId == shop && s.payment?.hash == view.hash && s.payment.paymentId == null && s.queued == null && s.sale == null
            }
            if (!held) return
            val r = counterWrites.withLock { api.payment(body, key, sessionOf(ticket) ?: return) }
            if (!still(ticket)) return
            if (r is ApiResult.Ok) {
                pairing.withLock {
                    settledHeld += view.hash
                    if (mutable.value.queued == null) dispatch(CounterEvent.PaymentPosted(view, r.value))
                }
                if (r.value.status == "waiting") expireWait(view, r.value.paymentId)
                if (r.value.sale?.status in SAVED) loadShelf(shop)
                return
            }
            if (r is ApiResult.Failure && !r.error.isNetwork()) {
                problem(r.error)
                return
            }
        }
    }

    private fun expireWait(view: PaymentView, paymentId: String?) {
        val window = if (paymentId == null) CounterRules.WORDS_AFTER_PAYMENT_MS else CounterRules.SERVER_LATE_WORDS_MS
        scope.launch {
            delay((view.atMillis + window - clock()).coerceAtLeast(0L))
            dispatch(CounterEvent.WaitExpired(view.hash, paymentId))
        }
    }

    /**
     * No network: a held payment and the words heard for it become one bill in the outbox. Only words the server never
     * got, heard from two minutes before the payment to 30 s after it, so a later customer's words never join it.
     * One pairing at a time; the screen says "Will send when online" only once the row is saved.
     */
    private suspend fun pairOffline() = pairing.withLock {
        val s = mutable.value
        val shop = s.shopId ?: return@withLock
        val pay = s.payment?.takeIf { it.paymentId == null && s.sale == null && s.queued == null } ?: return@withLock
        // The held payment's own ticket must still hold: same session, same shop.
        val ticket = ticketOf(pay.hash) ?: return@withLock
        if (ticket.shopId != shop || !still(ticket)) return@withLock
        val words =
            s.words.filter {
                it.delivery == Delivery.NotDelivered && it.atMillis >= pay.atMillis - CounterRules.POOL_MS &&
                    it.atMillis <= pay.atMillis + CounterRules.WORDS_AFTER_PAYMENT_MS
            }
        if (words.isEmpty()) return@withLock
        if (!pay.simulated && withdrawn(shop, ConsentKind.NOTIFICATION_ACCESS)) return@withLock
        // Words heard offline were never checked by the server: the mic consent must still verify (fail closed).
        if (!verify(shop, ConsentKind.MICROPHONE)) return@withLock
        // That check can suspend: the same session, the same held payment, and no withdrawal seen meanwhile.
        if (!still(ticket) || mutable.value.payment?.hash != pay.hash || mutable.value.queued != null) return@withLock
        if (!pay.simulated && withdrawn(shop, ConsentKind.NOTIFICATION_ACCESS)) return@withLock
        val text = words.joinToString(", ") { it.text }.take(MAX_TEXT)
        val created = iso(pay.atMillis)
        val body =
            ManualSaleIn(
                shopId = shop,
                text = text,
                paidPaise = pay.amountPaise.toInt(),
                paymentSource = if (pay.simulated) "simulated_upi" else "upi",
                notificationHash = pay.hash,
                upiApp = pay.app,
                clientCreatedAt = created
            )
        val key = UUID.nameUUIDFromBytes("sale|$shop|${pay.hash}".toByteArray()).toString()
        // Saved for the held payment's own login, so only that account sends it (task 24b).
        val owner = sessionOf(ticket) ?: return@withLock
        outbox.enqueueFor(owner, OutboxKind.Sale, CounterApi.SALES_PATH, json(body), OutboxScope.shop(shop), idempotencyKey = key)
        settledHeld += pay.hash
        dispatch(CounterEvent.Delivered(words.map { it.utteranceId }.toSet(), Delivery.Paired))
        dispatch(CounterEvent.SaleQueued(QueuedSale(pay.amountPaise, text, cash = false, createdAt = created)))
    }

    /**
     * A payment held offline that was neither sent nor paired with its words in its 30 s: it goes to Manual, as a late
     * alert does, so it is never lost (task 32b review). It is never sent as a bare payment: the server would match it
     * on arrival with whatever words are in its pool by then, maybe the next customer's. Manual saves it with its own
     * items, online, under the login it was read under. A Simulated payment is the demo's and stays as it is.
     */
    private suspend fun handOverUnheard(ticket: AlertTicket, view: PaymentView) = pairing.withLock {
        if (view.hash in settledHeld || view.simulated) return@withLock
        if (!still(ticket) || withdrawn(ticket.shopId, ConsentKind.NOTIFICATION_ACCESS)) return@withLock
        val app = UpiApp.entries.firstOrNull { it.wire == view.app } ?: return@withLock
        settledHeld += view.hash
        dispatch(CounterEvent.HandedToManual(ManualPayment.Late(view.amountPaise, app, view.hash, view.atMillis, ticket)))
    }

    // ---------------------------------------------------------------- the owner's taps

    /** A basket or Yes/No: shown as chosen at once, sent after the undo window (or sooner, see [sendChosenNow]). */
    fun choose(chosen: Chosen) = synchronized(undoLock) {
        undo?.cancel()
        dispatch(CounterEvent.Chose(chosen))
        undoSending = false
        undo =
            scope.launch {
                delay(CounterRules.UNDO_MS)
                if (startSending()) send(chosen)
            }
    }

    /** "Wrong one? Reopen": nothing was sent yet. Too late once the answer is on its way. */
    fun reopen() = synchronized(undoLock) {
        if (undoSending) return@synchronized
        undo?.cancel()
        undo = null
        dispatch(CounterEvent.Chose(null))
    }

    /** The screen is going away or a new payment came: send the pending tap now rather than lose it. */
    fun sendChosenNow() {
        startFlushChosen()
    }

    private suspend fun flushChosenNow() {
        startFlushChosen()?.join()
    }

    private fun startFlushChosen(): Job? = synchronized(undoLock) {
        val current = undo
        if (undoSending) return@synchronized current
        val c = mutable.value.chosen ?: return@synchronized null
        if (current?.isActive != true) return@synchronized null
        current.cancel()
        undoSending = true
        scope.launch { send(c) }.also { undo = it }
    }

    private fun startSending(): Boolean = synchronized(undoLock) {
        if (undoSending) return@synchronized false
        undoSending = true
        true
    }

    private suspend fun send(c: Chosen) {
        val key = UUID.nameUUIDFromBytes("answer|${c.saleId}|${c.atMillis}".toByteArray()).toString()
        val body = SaleAnswer(line = c.line, itemId = c.itemId, confirm = c.confirm, version = c.version)
        when (val r = api.answer(c.saleId, body, key)) {
            is ApiResult.Ok -> {
                dispatch(CounterEvent.SaleChanged(r.value))
                if (r.value.status in SAVED) shopId?.let { loadShelf(it) }
            }

            is ApiResult.Failure -> {
                val e = r.error
                when {
                    e.isNetwork() -> {
                        val shop = shopId ?: return
                        outbox.enqueue(
                            OutboxKind.Answer,
                            CounterApi.answerPath(c.saleId),
                            json(body),
                            OutboxScope.shop(shop),
                            idempotencyKey = key
                        )
                    }

                    e is ApiError.Http && e.status == CONFLICT -> refreshSale(c.saleId)

                    // answered elsewhere
                    else -> {
                        dispatch(CounterEvent.Chose(null))
                        problem(e)
                    }
                }
            }
        }
    }

    /** Words with no payment: the owner says it was cash, at the total the screen showed. */
    fun closeCash() {
        scope.launch { counterWrites.withLock { pairing.withLock { closeCashLocked() } } }
    }

    /**
     * One cash close at a time, claimed under the pairing lock: a second tap while one is on its way does nothing.
     * The server's lines are closed with one key made from the lines themselves, so a repeat of the same basket
     * (a second tap, a replay after a lost answer) returns the first bill. Words the server never got become one
     * owner-confirmed cash bill in the outbox and are marked as on it, so they can't be billed again.
     */
    private suspend fun closeCashLocked() {
        if (closing) return
        val s = mutable.value
        val shop = s.shopId ?: return
        val lines = s.counter?.lines.orEmpty()
        val total = s.counter?.cashTotalPaise
        val unsent = s.unsentWords(clock())
        closing = true
        try {
            if (unsent.isEmpty() && lines.isNotEmpty() && total != null) {
                val ids = lines.map { it.id }
                val key = UUID.nameUUIDFromBytes("close|$shop|${ids.sorted().joinToString(",")}|$total".toByteArray()).toString()
                val body = CounterClose(true, ids, total)
                // Claim the basket first, inside the lock: a later tap sees no open lines and does nothing.
                dispatch(CounterEvent.BasketClaimed(ids.toSet()))
                when (val r = api.closeCash(shop, body, key)) {
                    is ApiResult.Ok -> {
                        dispatch(CounterEvent.SaleShown(r.value))
                        // Read after the close: the server no longer lists the closed lines, so the claim can go.
                        (api.counter(shop) as? ApiResult.Ok)?.let {
                            dispatch(CounterEvent.CounterLoaded(it.value))
                            dispatch(CounterEvent.BasketClosed(ids.toSet()))
                        }
                        loadShelf(shop)
                    }

                    is ApiResult.Failure -> {
                        val e = r.error
                        when {
                            // The lines changed on the server: release them and show the server's counter.
                            e is ApiError.Http && e.status == CONFLICT -> {
                                dispatch(CounterEvent.BasketReleased(ids.toSet()))
                                (api.counter(shop) as? ApiResult.Ok)?.let { dispatch(CounterEvent.CounterLoaded(it.value)) }
                            }

                            e.isNetwork() -> {
                                val row =
                                    outbox.enqueue(
                                        OutboxKind.Sale,
                                        CounterApi.closePath(shop),
                                        StockbridgeJson.encodeToString(CounterClose.serializer(), body),
                                        OutboxScope.shop(shop),
                                        idempotencyKey = key
                                    )
                                if (row !=
                                    null
                                ) {
                                    dispatch(CounterEvent.SaleQueued(QueuedSale(null, "", cash = true, createdAt = iso(clock()))))
                                }
                            }

                            // A failed close releases its claim, so the basket comes back to close again (#63).
                            else -> {
                                dispatch(CounterEvent.BasketReleased(ids.toSet()))
                                (api.counter(shop) as? ApiResult.Ok)?.let { dispatch(CounterEvent.CounterLoaded(it.value)) }
                                problem(e)
                            }
                        }
                    }
                }
            } else if (unsent.isNotEmpty() && verify(shop, ConsentKind.MICROPHONE)) {
                val text = unsent.joinToString(", ") { it.text }.take(MAX_TEXT)
                val created = iso(clock())
                val body =
                    ManualSaleIn(shopId = shop, text = text, paymentSource = "cash", ownerConfirmed = true, clientCreatedAt = created)
                val key = UUID.nameUUIDFromBytes("cash|$shop|${unsent.joinToString(",") { it.utteranceId }}".toByteArray()).toString()
                val row = outbox.enqueue(OutboxKind.Sale, CounterApi.SALES_PATH, json(body), OutboxScope.shop(shop), idempotencyKey = key)
                if (row != null) {
                    dispatch(CounterEvent.Delivered(unsent.map { it.utteranceId }.toSet(), Delivery.Paired))
                    dispatch(CounterEvent.SaleQueued(QueuedSale(null, text, cash = true, createdAt = created)))
                }
            }
        } finally {
            closing = false
        }
    }

    fun nextCustomer() {
        sendChosenNow()
        dispatch(CounterEvent.NextCustomer)
    }

    /** Discard the open basket on the server before allowing the next payment to match. */
    fun clearCounter() = editCounter { current ->
        CounterEdit(clear = true, utteranceIds = current.words.takeLast(100).map { it.utteranceId })
    }

    /**
     * Reset the Auto counter screen (current bill, heard words, and swipe-deck history) for a fresh customer/demo
     * immediately on-device, and clear any unbilled server lines so they cannot match the next payment. Already-saved
     * bills stay in Bills, and unverified payment alerts / Manual handoffs are preserved.
     */
    fun clearSession() {
        synchronized(undoLock) {
            if (!undoSending) {
                undo?.cancel()
                undo = null
            }
        }
        val current = mutable.value
        val utteranceIds = current.words.map { it.utteranceId }.distinct().takeLast(100)
        val lineIds = current.claimed + current.counter?.lines.orEmpty().map { it.id }
        synchronized(clearedUtterances) {
            clearedUtterances.addAll(utteranceIds)
            while (clearedUtterances.size > 100) clearedUtterances.remove(clearedUtterances.first())
        }
        dispatch(CounterEvent.SessionCleared(lineIds, utteranceIds.toSet()))

        val shop = shopId ?: return
        val login = loginNow ?: return
        scope.launch {
            counterWrites.withLock {
                val session = tokens.current()?.takeIf { it.loginId == login && shop in it.shopIds } ?: return@withLock
                val body = CounterEdit(clear = true, utteranceIds = utteranceIds)
                val key = UUID.randomUUID().toString()
                val first = api.edit(shop, body, key, session)
                val result = if (first is ApiResult.Failure && first.error == ApiError.Timeout) {
                    api.edit(shop, body, key, session)
                } else {
                    first
                }
                if (shopId != shop || loginNow != login) return@withLock
                when (result) {
                    is ApiResult.Ok -> {
                        dispatch(CounterEvent.CounterLoaded(result.value))
                        dispatch(CounterEvent.Problem(null))
                    }

                    is ApiResult.Failure -> {
                        refreshCounter(shop)
                        problem(result.error)
                    }
                }
            }
        }
    }

    fun adjustLineQty(lineId: String, delta: Int) = editCounter { current ->
        current.counter?.lines?.firstOrNull { it.id == lineId }?.let { line ->
            CounterEdit(quantities = mapOf(lineId to (line.qty + delta).coerceIn(0, 50)))
        }
    }

    fun removeLine(lineId: String) = editCounter { current ->
        current.counter?.lines?.firstOrNull { it.id == lineId }?.let { CounterEdit(quantities = mapOf(lineId to 0)) }
    }

    private fun editCounter(edit: (CounterState) -> CounterEdit?) {
        val shop = shopId ?: return
        val login = loginNow ?: return
        scope.launch {
            counterWrites.withLock {
                val session = tokens.current()?.takeIf { it.loginId == login && shop in it.shopIds } ?: return@withLock
                val current = mutable.value
                val body = edit(current) ?: return@withLock
                val key = UUID.randomUUID().toString()
                val first = api.edit(shop, body, key, session)
                val result = if (first is ApiResult.Failure &&
                    first.error == ApiError.Timeout
                ) {
                    api.edit(shop, body, key, session)
                } else {
                    first
                }
                if (shopId != shop || loginNow != login) return@withLock
                when (result) {
                    is ApiResult.Ok -> {
                        if (body.clear) {
                            val discarded = body.utteranceIds.orEmpty().toSet()
                            synchronized(clearedUtterances) {
                                clearedUtterances.addAll(discarded)
                                while (clearedUtterances.size > 100) clearedUtterances.remove(clearedUtterances.first())
                            }
                            val lines = current.claimed + current.counter?.lines.orEmpty().map { it.id }
                            dispatch(CounterEvent.Cleared(lines, discarded))
                        } else {
                            dispatch(CounterEvent.LinesCleared(body.quantities.orEmpty().filterValues { it == 0 }.keys))
                        }
                        dispatch(CounterEvent.CounterLoaded(result.value))
                        dispatch(CounterEvent.Problem(null))
                    }

                    is ApiResult.Failure -> {
                        val error = result.error
                        if (error is ApiError.Http && error.status == CONFLICT) refreshCounter(shop)
                        problem(error)
                    }
                }
            }
        }
    }

    // ---------------------------------------------------------------- Manual mode (task 21)

    suspend fun loadTopItems() {
        val shop = shopId ?: return
        (api.topItems(shop) as? ApiResult.Ok)?.let { if (shopId == shop) topItemsFlow.value = it.value }
    }

    /**
     * The payment Manual should close, if any: a late alert the owner said yes to, or a payment the server holds with
     * no bill yet (Auto heard nothing for it).
     */
    fun paymentForManual(): ManualPayment? {
        val s = mutable.value
        val p = s.payment ?: return null
        val id = p.paymentId ?: return null
        val pick = manualPick
        // The owner opened Manual for a waiting hand-off: this payment is not the one.
        if (pick != null && pick != p.hash && s.handoffs.any { it.hash == pick }) return null
        if (s.sale != null || s.queued != null) return null
        if (pick == p.hash) manualPick = null
        return ManualPayment.Waiting(id, p.amountPaise, p.app, p.simulated)
    }

    /**
     * The payment whose button opened Manual (#80 review, money): "Add items" on a hand-off, or "Enter by hand" on the
     * payment on screen. Manual takes that one, never another payment that happens to be waiting too.
     */
    @Volatile private var manualPick: String? = null

    fun pickForManual(hash: String) {
        manualPick = hash
    }

    /**
     * Spoken items read back as lines (the server writes nothing). The words were heard through the mic gate; the
     * server checks the microphone consent again. Null when it can't be read now (offline, refused).
     */
    suspend fun parseSpoken(text: String): ApiResult<ParseOut>? {
        val shop = shopId ?: return null
        return api.parse(shop, ParseIn(text.take(MAX_TEXT), locale()))
    }

    /**
     * Manual's spoken words read back, sent as the login the mic's yes was for ([ticket], ADR-035). Null if that login
     * is no longer the one signed in: the words are dropped, never parsed for someone else.
     */
    suspend fun parseSpoken(text: String, ticket: AlertTicket): ApiResult<ParseOut>? {
        val session = sessionOf(ticket) ?: return null
        return api.parse(ticket.shopId, ParseIn(text.take(MAX_TEXT), locale()), session)
    }

    /** The shop's bills of the last 7 days, newest first (the Counter's mode hint). Null when they can't be read. */
    suspend fun recentBills(): List<SaleOut>? {
        val shop = shopId ?: return null
        val since = iso(clock() - WEEK_MS)
        return (api.sales(shop, since) as? ApiResult.Ok)?.value?.items
    }

    /** The khata's customer names, most owed first, for "On khata". */
    suspend fun khataNames(): List<String> {
        val shop = shopId ?: return emptyList()
        return (api.khata(shop) as? ApiResult.Ok)?.value?.balances?.map { it.customerLabel }.orEmpty()
    }

    /**
     * Saves a Manual bill. Tiles and spoken lines go as `items`; the server runs the same checksum as Auto.
     * - A waiting payment goes by its id (the server ties it to this bill).
     * - A late alert goes with its hash, online only, under the ticket it was read under, with the alerts consent
     *   confirmed by the server right before: no answer keeps the draft; a no or a new session drops the payment.
     * - Cash needs the total the owner saw; "On khata" travels in the same request.
     * Offline (not a late alert): one outbox row with the bill's own key.
     */
    suspend fun saveManual(draft: ManualDraft, close: ManualClose): ManualSave {
        val shop = shopId ?: return ManualSave.Failed(CounterProblem.SignedOut)
        if (draft.lines.isEmpty() || draft.asking.isNotEmpty()) return ManualSave.Failed(CounterProblem.ServerError)
        val late = (draft.payment as? ManualPayment.Late)?.takeIf { close is ManualClose.Upi }
        if (late != null) {
            val session = sessionOf(late.ticket)?.takeIf { late.ticket.shopId == shop } ?: return dropLate(late)
            when (confirmNow(session, shop, ConsentKind.NOTIFICATION_ACCESS)) {
                Confirmed.Yes -> Unit
                Confirmed.No -> return dropLate(late)
                Confirmed.NoAnswer -> return ManualSave.NeedsNetwork
            }
            if (!still(late.ticket)) return dropLate(late)
        }
        val body = manualBody(shop, draft, close) ?: return ManualSave.Failed(CounterProblem.ServerError)
        // One key per exact request: a retry of the same bill (same items, close and time) is the same bill.
        val key = UUID.nameUUIDFromBytes("manual|$shop|${draft.id}|${json(body)}".toByteArray()).toString()
        // Sent as the login that checked it (the late alert's, or the one signed in now) and no other (ADR-035).
        val sender = late?.let { sessionOf(it.ticket) ?: return dropLate(it) } ?: tokens.current()?.takeIf { shop in it.shopIds }
            ?: return ManualSave.Failed(CounterProblem.SignedOut)
        return when (val r = api.createSale(body, key, sender)) {
            is ApiResult.Ok -> {
                consumed(draft)
                if (r.value.status in SAVED) loadShelf(shop)
                ManualSave.Saved(r.value)
            }

            is ApiResult.Failure -> manualFailure(r.error, shop, draft, body, key, late, sender)
        }
    }

    private suspend fun manualFailure(
        e: ApiError,
        shop: String,
        draft: ManualDraft,
        body: ManualSaleIn,
        key: String,
        late: ManualPayment.Late?,
        sender: StoredSession
    ): ManualSave = when {
        e.isNetwork() && late != null -> ManualSave.NeedsNetwork

        e.isNetwork() -> {
            // Queued for the login that checked it, not whoever is signed in when the row is written (task 24b).
            outbox.enqueueFor(sender, OutboxKind.Sale, CounterApi.SALES_PATH, json(body), OutboxScope.shop(shop), idempotencyKey = key)
            consumed(draft)
            ManualSave.Queued
        }

        e is ApiError.Http && e.code == "payment_used" -> {
            val id = (draft.payment as? ManualPayment.Waiting)?.paymentId
            late?.let { dispatch(CounterEvent.HandoffDone(it.hash)) } // on another bill already: nothing left to add
            ManualSave.PaymentTaken(mutable.value.sale?.takeIf { id != null && mutable.value.payment?.paymentId == id }?.id)
        }

        e is ApiError.Http && e.code == "total_changed" -> ManualSave.TotalChanged

        e is ApiError.Http && e.code == "consent_missing" && late != null -> dropLate(late)

        else -> {
            problem(e)
            ManualSave.Failed(mutable.value.problem ?: CounterProblem.ServerError)
        }
    }

    /**
     * The bill is made (or queued): the payment it carried is used. A late alert is consumed even when the owner closed
     * the bill as cash, and a waiting payment leaves the counter, so neither is offered to the next customer.
     */
    private fun consumed(draft: ManualDraft) {
        when (val p = draft.payment) {
            is ManualPayment.Late -> dispatch(CounterEvent.HandoffDone(p.hash))
            is ManualPayment.Waiting -> if (mutable.value.payment?.paymentId == p.paymentId) dispatch(CounterEvent.NextCustomer)
            else -> Unit
        }
    }

    private fun dropLate(late: ManualPayment.Late): ManualSave {
        dispatch(CounterEvent.HandoffDone(late.hash))
        return ManualSave.PaymentDropped
    }

    /**
     * Binds the late alert the owner said yes to, to the draft [draftId]. Only the first draft to ask gets it (and the
     * same draft again); any other draft gets null. Never offered after a new customer started (see `nextCustomer`).
     */
    fun claimHandoff(draftId: String): ManualPayment.Late? {
        val h = mutable.value.handoff ?: return null
        val pick = manualPick
        // The owner opened Manual for the payment on screen, not for this hand-off.
        if (pick != null && pick != h.hash && mutable.value.payment?.hash == pick) return null
        if (pick == h.hash) manualPick = null
        dispatch(CounterEvent.HandoffClaimed(h.hash, draftId))
        val s = mutable.value
        return s.handoff?.takeIf { it.hash == h.hash && s.handoffDraft == draftId }
    }

    /** Manual went off screen before its bill was saved: the late alert is free for the next Manual that opens. */
    fun releaseHandoff(hash: String, draftId: String) = dispatch(CounterEvent.HandoffReleased(hash, draftId))

    /**
     * The draft that held the late alert was abandoned (back, cleared, a new customer) or the owner chose another way
     * to pay ([told] false): the alert is dropped, never posted, and when abandoned the owner is told.
     */
    fun dropHandoff(hash: String, told: Boolean = true) {
        if (mutable.value.handoffs.none { it.hash == hash }) return
        dispatch(CounterEvent.HandoffDone(hash))
        if (told) dispatch(CounterEvent.Problem(CounterProblem.LateDropped))
    }

    private fun manualBody(shop: String, draft: ManualDraft, close: ManualClose): ManualSaleIn? {
        val items = draft.lines.map { ManualItem(it.itemId, it.qty) }
        val created = iso(draft.stampedAt ?: clock())
        return when (close) {
            is ManualClose.Cash -> ManualSaleIn(
                shopId = shop,
                items = items,
                paymentSource = "cash",
                ownerConfirmed = true,
                clientCreatedAt = created,
                confirmedTotalPaise = close.confirmedPaise.toInt(),
                khataLabel = close.khataLabel?.trim()?.takeIf { it.isNotEmpty() }?.take(MAX_LABEL)
            )

            ManualClose.Upi -> when (val p = draft.payment) {
                null -> null

                is ManualPayment.Typed -> ManualSaleIn(
                    shopId = shop,
                    items = items,
                    paidPaise = p.amountPaise.toInt(),
                    paymentSource = "upi",
                    clientCreatedAt = created
                )

                is ManualPayment.Waiting -> ManualSaleIn(
                    shopId = shop,
                    items = items,
                    paidPaise = p.amountPaise.toInt(),
                    paymentSource = if (p.simulated) "simulated_upi" else "upi",
                    paymentId = p.paymentId,
                    clientCreatedAt = created
                )

                is ManualPayment.Late -> ManualSaleIn(
                    shopId = shop,
                    items = items,
                    paidPaise = p.amountPaise.toInt(),
                    paymentSource = "upi",
                    notificationHash = p.hash,
                    upiApp = p.app.wire,
                    clientCreatedAt = iso(p.postedAtMillis)
                )
            }
        }
    }

    // ---------------------------------------------------------------- live events

    private suspend fun onEvent(e: EventOut) {
        val shop = shopId ?: return
        when (e.type) {
            EventType.SALE_SAVED, EventType.SALE_NEEDS_ANSWER, EventType.SALE_UPDATED -> {
                val s = mutable.value
                val held = s.sale?.takeIf { it.id == e.entityId } ?: s.recentCards.firstOrNull { it.sale?.id == e.entityId }?.sale
                val v = e.version
                when {
                    // Refresh both the live bill and any archived swipe-deck card (e.g. Bills edit, reclaim, or paired
                    // split updates), skipping echoed events for a version we already hold.
                    held != null -> if (v == null || v > held.version) refreshSale(e.entityId)

                    // A bill the outbox just delivered: show what the server made of it.
                    s.queued != null -> (api.sale(e.entityId) as? ApiResult.Ok)?.let { dispatch(CounterEvent.QueuedDelivered(it.value)) }
                }
                counterWrites.withLock { refreshCounter(shop) }
            }

            EventType.COUNTER_CHANGED -> counterWrites.withLock { refreshCounter(shop) }

            EventType.STOCK_CHANGED -> loadShelf(shop)

            else -> Unit
        }
    }

    private suspend fun refreshCounter(shop: String) {
        (api.counter(shop) as? ApiResult.Ok)?.let { if (shopId == shop) dispatch(CounterEvent.CounterLoaded(it.value)) }
    }

    private suspend fun refreshSale(id: String) {
        (api.sale(id) as? ApiResult.Ok)?.let {
            cancelUndoIfStale(it.value)
            dispatch(CounterEvent.SaleChanged(it.value))
        }
    }

    /** The server updated or settled this bill while a tap was still in its undo window: drop the stale tap. */
    private fun cancelUndoIfStale(fresh: SaleOut) = synchronized(undoLock) {
        val pending = mutable.value.chosen
        if (pending == null || pending.saleId != fresh.id || undoSending) return@synchronized
        val versionChanged = pending.version != null && pending.version != fresh.version
        if (fresh.status != CounterState.STATUS_ASK || versionChanged) {
            undo?.cancel()
            undo = null
        }
    }

    private fun problem(e: ApiError) {
        val p =
            when {
                e is ApiError.Unauthorized -> CounterProblem.SignedOut
                e is ApiError.Http && e.status == FORBIDDEN && e.code == "consent_missing" -> CounterProblem.ConsentOff
                e is ApiError.Http && e.status == FORBIDDEN -> CounterProblem.NotAllowed
                e is ApiError.Http && e.code == "payment_used" -> CounterProblem.PaymentUsed
                else -> CounterProblem.ServerError
            }
        dispatch(CounterEvent.Problem(p))
        // The server says consent is off: read it again, so the counter service's gate stops the mic at once.
        if (p == CounterProblem.ConsentOff) shopId?.let { scope.launch { consents.refresh(it) } }
    }

    private fun forget(hash: String) = synchronized(recent) { recent.remove(hash) }

    /** The consent for [shop] is known to be off on this phone (withdrawn here, or the last server read said off). */
    private fun withdrawn(shop: String, kind: ConsentKind) = consents.state.value.let { it.shopId == shop && it.loaded && !it.isLive(kind) }

    private fun keepTicket(hash: String, ticket: AlertTicket) = synchronized(tickets) {
        tickets.remove(hash)
        tickets[hash] = ticket
        while (tickets.size > RECENT) tickets.remove(tickets.keys.first())
    }

    private fun ticketOf(hash: String): AlertTicket? = synchronized(tickets) { tickets[hash] }

    /** False if this notification was already handled (an update or a re-post). */
    private fun remember(hash: String): Boolean = synchronized(recent) {
        if (hash in recent) return false
        recent.addLast(hash)
        while (recent.size > RECENT) recent.removeFirst()
        true
    }

    private fun json(body: ManualSaleIn) = StockbridgeJson.encodeToString(ManualSaleIn.serializer(), body)

    private fun json(body: SaleAnswer) = StockbridgeJson.encodeToString(SaleAnswer.serializer(), body)

    companion object {
        private val SAVED = setOf("saved", "cash_confirmed")
        private const val CONFLICT = 409
        private const val FORBIDDEN = 403
        private const val RECENT = 64
        private const val MAX_TEXT = 500
        private const val MAX_LABEL = 60
        private const val WEEK_MS = 7L * 24 * 60 * 60 * 1000
        private const val PRUNE_MS = 30_000L
        private const val HELD_RETRY_MS = 5_000L
        private const val CONSENT_FRESH_MS = 30_000L
        private const val GATE_TIMEOUT_MS = 5_000L
        private const val MAX_HELD = 8
        private const val ECHO_MS = 12_000L

        fun newUtteranceId(): String = "dv-" + UUID.randomUUID().toString().replace("-", "").take(UTTERANCE_CHARS)

        private const val UTTERANCE_CHARS = 20

        fun iso(millis: Long): String = Instant.ofEpochMilli(millis).toString()
    }
}

/**
 * Whether [heard] is the phone's own [question] picked up by its mic: at least three words, nearly all of them the
 * question's. Anything more than that is kept, so a customer talking over the phone is still heard.
 */
internal fun isEcho(heard: String, question: String): Boolean {
    val words = heard.spokenWords()
    if (words.size < ECHO_MIN_WORDS) return false
    val own = question.spokenWords().toSet()
    return words.count { it in own } >= words.size * ECHO_SHARE
}

private fun String.spokenWords() = lowercase().split(NOT_A_WORD).filter { it.isNotEmpty() }

private val NOT_A_WORD = Regex("[^\\p{L}\\p{M}\\p{N}]+")
private const val ECHO_MIN_WORDS = 3
private const val ECHO_SHARE = 0.8

private fun ApiError.isNetwork() = this == ApiError.Offline || this == ApiError.Timeout

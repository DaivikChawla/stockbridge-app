package com.teamterra.stockbridge.feature.counter.data

import com.teamterra.stockbridge.core.data.consent.ConsentRepository
import com.teamterra.stockbridge.core.data.outbox.Outbox
import com.teamterra.stockbridge.core.data.outbox.OutboxKind
import com.teamterra.stockbridge.core.data.outbox.OutboxScope
import com.teamterra.stockbridge.core.model.api.CatalogueItemOut
import com.teamterra.stockbridge.core.model.api.CounterClose
import com.teamterra.stockbridge.core.model.api.EventOut
import com.teamterra.stockbridge.core.model.api.EventType
import com.teamterra.stockbridge.core.model.api.HeardOut
import com.teamterra.stockbridge.core.model.api.Locale
import com.teamterra.stockbridge.core.model.api.ManualSaleIn
import com.teamterra.stockbridge.core.model.api.PaymentIn
import com.teamterra.stockbridge.core.model.api.SaleAnswer
import com.teamterra.stockbridge.core.model.api.SaleOut
import com.teamterra.stockbridge.core.network.StockbridgeJson
import com.teamterra.stockbridge.core.network.auth.TokenStore
import com.teamterra.stockbridge.core.network.http.ApiError
import com.teamterra.stockbridge.core.network.http.ApiResult
import com.teamterra.stockbridge.core.network.shop.ShopApi
import com.teamterra.stockbridge.feature.counter.speech.ListenStatus
import com.teamterra.stockbridge.feature.counter.upi.UpiApp
import com.teamterra.stockbridge.feature.counter.upi.UpiCredit
import java.time.Instant
import java.util.UUID
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull

/** What the listener or the service needs to know before it captures anything. */
enum class Gate { Allowed, SignedOut, NoConsent }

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
    private val clock: () -> Long = System::currentTimeMillis
) {
    private val mutable = MutableStateFlow(CounterState())
    val state: StateFlow<CounterState> = mutable.asStateFlow()

    private val shopInfo = MutableStateFlow(CounterShop())
    val shop: StateFlow<CounterShop> = shopInfo.asStateFlow()

    /** Set by the counter service: listening, paused, or stopped and why. */
    val listen = MutableStateFlow<ListenStatus>(ListenStatus.Off)

    /** The owner pressed Stop (screen or notification): nothing starts listening again until they press Start. */
    val stoppedByOwner = MutableStateFlow(false)

    /** Whether Android has the payment-alert listener bound now (granted in Settings is not the same as bound). */
    val listenerConnected = MutableStateFlow(false)

    private val pairing = Mutex()
    private val waitingToAsk = ArrayDeque<UnverifiedPayment>()
    private val undoLock = Any()
    private var undoSending = false

    private val recent = ArrayDeque<String>()
    private var undo: Job? = null

    init {
        scope.launch {
            tokens.session.map { it?.shopIds?.firstOrNull() }.distinctUntilChanged().collect { shopId ->
                undo?.cancel()
                synchronized(recent) { recent.clear() }
                shopInfo.value = CounterShop()
                dispatch(CounterEvent.ShopChanged(shopId))
                if (shopId != null) load(shopId)
            }
        }
        scope.launch { events.collect(::onEvent) }
        scope.launch {
            while (true) {
                delay(PRUNE_MS)
                dispatch(CounterEvent.Prune(clock()))
            }
        }
    }

    fun dispatch(event: CounterEvent) = mutable.update { reduce(it, event) }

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

    /** Payment alerts may be read only with the owner's live notification consent, checked on the server. */
    suspend fun alertsGate(): Gate = gate { it.alertsAllowed }

    /** The shop the last [Gate.Allowed] answer was for: an alert is posted for that shop only. */
    suspend fun alertsShop(): String? = if (alertsGate() == Gate.Allowed) tokens.current()?.shopIds?.firstOrNull() else null

    private suspend fun gate(allowed: (com.teamterra.stockbridge.core.data.consent.ConsentState) -> Boolean): Gate {
        val shop = tokens.current()?.shopIds?.firstOrNull() ?: return Gate.SignedOut
        val now = consents.state.value
        if (now.loaded && now.shopId == shop) return if (allowed(now)) Gate.Allowed else Gate.NoConsent
        // Cold start (the listener woke the process): read once, briefly. Unknown, slow or offline means no.
        val read = withTimeoutOrNull(GATE_TIMEOUT_MS) { consents.refresh(shop) }
        return if (read is ApiResult.Ok && allowed(read.value)) Gate.Allowed else Gate.NoConsent
    }

    // ---------------------------------------------------------------- speech

    fun onPartial(text: String?) = dispatch(CounterEvent.Partial(text))

    /** A final result from the phone's own recognizer: the server parses and matches it. */
    fun onFinal(text: String, utteranceId: String = newUtteranceId()) {
        val shop = shopId ?: return
        dispatch(CounterEvent.WordsHeard(HeardWords(text, clock(), utteranceId)))
        scope.launch {
            val key = UUID.nameUUIDFromBytes("heard|$shop|$utteranceId".toByteArray()).toString()
            when (val r = api.heard(shop, text, utteranceId, locale(), key)) {
                is ApiResult.Ok -> applied(utteranceId, r.value)
                is ApiResult.Failure -> if (r.error.isNetwork()) pairOffline() else problem(r.error)
            }
        }
    }

    /** Sarvam path: the socket's final transcript; it counts as on the server once its `items.parsed` arrives. */
    fun onSocketFinal(text: String, utteranceId: String) = dispatch(CounterEvent.WordsHeard(HeardWords(text, clock(), utteranceId)))

    fun onSocketParsed(utteranceId: String?, out: HeardOut) = applied(utteranceId, out)

    private fun applied(utteranceId: String?, out: HeardOut) {
        dispatch(CounterEvent.HeardApplied(utteranceId, out))
        if (out.sale?.status in SAVED) shopId?.let { scope.launch { loadShelf(it) } }
    }

    // ---------------------------------------------------------------- payments

    /**
     * From the listener, already parsed (only app, amount, time and digest leave the callback). A verified shape is
     * posted at once; any other waits for the owner's Yes.
     */
    fun onAlert(credit: UpiCredit, postedAtMillis: Long, hash: String, forShop: String? = shopId) {
        if (forShop == null || forShop != shopId) return // the session changed while the alert was checked
        if (!remember(hash)) return
        if (!credit.verified) {
            val u = UnverifiedPayment(credit.amountPaise, credit.app, postedAtMillis, hash)
            // One question at a time; a second unverified credit waits for the owner's answer to the first.
            synchronized(waitingToAsk) {
                if (mutable.value.unverified ==
                    null
                ) {
                    dispatch(CounterEvent.UnverifiedArrived(u))
                } else {
                    waitingToAsk.addLast(u)
                }
            }
            return
        }
        post(PaymentView(credit.amountPaise, credit.app.wire, credit.app == UpiApp.Simulated, postedAtMillis, hash))
    }

    fun answerUnverified(yes: Boolean) {
        val u = mutable.value.unverified ?: return
        synchronized(waitingToAsk) {
            dispatch(CounterEvent.UnverifiedDismissed)
            waitingToAsk.removeFirstOrNull()?.let { dispatch(CounterEvent.UnverifiedArrived(it)) }
        }
        if (yes) post(PaymentView(u.amountPaise, u.app.wire, simulated = false, atMillis = u.postedAtMillis, hash = u.hash))
    }

    /** Demo mode only, behind the Simulated tag: a payment that no UPI app sent. */
    fun simulatePayment(amountPaise: Long) {
        val hash = UUID.randomUUID().toString().replace("-", "")
        post(PaymentView(amountPaise, UpiApp.Simulated.wire, simulated = true, atMillis = clock(), hash = hash))
    }

    private fun post(view: PaymentView) {
        val shop = shopId ?: return
        scope.launch {
            sendChosenNow() // a new customer is paying: the last tap is final
            val key = UUID.nameUUIDFromBytes("pay|$shop|${view.hash}".toByteArray()).toString()
            val body = PaymentIn(shop, view.amountPaise.toInt(), view.app, postedAt = iso(view.atMillis), notificationHash = view.hash)
            when (val r = api.payment(body, key)) {
                is ApiResult.Ok -> {
                    dispatch(CounterEvent.PaymentPosted(view, r.value))
                    if (r.value.status == "waiting") expireWait(view.hash)
                    if (r.value.sale?.status in SAVED) loadShelf(shop)
                }

                is ApiResult.Failure ->
                    if (r.error.isNetwork()) {
                        dispatch(CounterEvent.PaymentHeld(view))
                        expireWait(view.hash)
                        pairOffline()
                        retryHeld(shop, view, key, body)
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
    private suspend fun retryHeld(shop: String, view: PaymentView, key: String, body: PaymentIn) {
        while (clock() - view.atMillis <= CounterRules.WORDS_AFTER_PAYMENT_MS) {
            delay(HELD_RETRY_MS)
            val held = pairing.withLock {
                val s = mutable.value
                s.shopId == shop && s.payment?.hash == view.hash && s.payment.paymentId == null && s.queued == null && s.sale == null
            }
            if (!held) return
            val r = api.payment(body, key)
            if (r is ApiResult.Ok) {
                pairing.withLock { if (mutable.value.queued == null) dispatch(CounterEvent.PaymentPosted(view, r.value)) }
                if (r.value.sale?.status in SAVED) loadShelf(shop)
                return
            }
            if (r is ApiResult.Failure && !r.error.isNetwork()) {
                problem(r.error)
                return
            }
        }
    }

    private fun expireWait(hash: String) {
        scope.launch {
            delay(CounterRules.WORDS_AFTER_PAYMENT_MS)
            dispatch(CounterEvent.WaitExpired(hash))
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
        val words =
            s.words.filter {
                !it.sent && it.atMillis >= pay.atMillis - CounterRules.POOL_MS &&
                    it.atMillis <= pay.atMillis + CounterRules.WORDS_AFTER_PAYMENT_MS
            }
        if (words.isEmpty()) return@withLock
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
        val row = outbox.enqueue(OutboxKind.Sale, CounterApi.SALES_PATH, json(body), OutboxScope.shop(shop), idempotencyKey = key)
        if (row != null) dispatch(CounterEvent.SaleQueued(QueuedSale(pay.amountPaise, text, cash = false, createdAt = created)))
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
    fun sendChosenNow() = synchronized(undoLock) {
        val c = mutable.value.chosen ?: return@synchronized
        if (undo?.isActive != true || undoSending) return@synchronized
        undo?.cancel()
        undoSending = true
        undo = scope.launch { send(c) }
    }

    private fun startSending(): Boolean = synchronized(undoLock) {
        if (undoSending) return@synchronized false
        undoSending = true
        true
    }

    private suspend fun send(c: Chosen) {
        val key = UUID.nameUUIDFromBytes("answer|${c.saleId}|${c.atMillis}".toByteArray()).toString()
        val body = SaleAnswer(line = c.line, itemId = c.itemId, confirm = c.confirm)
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
        val s = mutable.value
        val shop = s.shopId ?: return
        scope.launch {
            val lines = s.counter?.lines.orEmpty()
            val total = s.counter?.cashTotalPaise
            val unsent = s.unsentWords(clock())
            if (unsent.isEmpty() && lines.isNotEmpty() && total != null) {
                // The server's own lines: close them, and on a lost answer replay the same call with the same key,
                // so a close that landed is never billed twice.
                val key = UUID.randomUUID().toString()
                val body = CounterClose(true, lines.map { it.id }, total)
                when (val r = api.closeCash(shop, body, key)) {
                    is ApiResult.Ok -> {
                        dispatch(CounterEvent.SaleShown(r.value))
                        loadShelf(shop)
                    }

                    is ApiResult.Failure -> {
                        val e = r.error
                        when {
                            e is ApiError.Http && e.status == CONFLICT ->
                                (api.counter(shop) as? ApiResult.Ok)?.let { dispatch(CounterEvent.CounterLoaded(it.value)) }

                            e.isNetwork() -> {
                                val created = iso(clock())
                                val row =
                                    outbox.enqueue(
                                        OutboxKind.Sale,
                                        CounterApi.closePath(shop),
                                        StockbridgeJson.encodeToString(CounterClose.serializer(), body),
                                        OutboxScope.shop(shop),
                                        idempotencyKey = key
                                    )
                                if (row != null) dispatch(CounterEvent.SaleQueued(QueuedSale(null, "", cash = true, createdAt = created)))
                            }

                            else -> problem(e)
                        }
                    }
                }
            } else if (unsent.isNotEmpty()) {
                queueCash(shop, unsent)
            }
        }
    }

    /** Words the server never got, said to be cash: one owner-confirmed cash bill in the outbox. */
    private suspend fun queueCash(shop: String, words: List<HeardWords>) = pairing.withLock {
        val text = words.joinToString(", ") { it.text }.take(MAX_TEXT)
        val created = iso(clock())
        val body = ManualSaleIn(shopId = shop, text = text, paymentSource = "cash", ownerConfirmed = true, clientCreatedAt = created)
        val row = outbox.enqueue(OutboxKind.Sale, CounterApi.SALES_PATH, json(body), OutboxScope.shop(shop))
        if (row != null) dispatch(CounterEvent.SaleQueued(QueuedSale(null, text, cash = true, createdAt = created)))
    }

    fun nextCustomer() {
        sendChosenNow()
        dispatch(CounterEvent.NextCustomer)
    }

    // ---------------------------------------------------------------- live events

    private suspend fun onEvent(e: EventOut) {
        val shop = shopId ?: return
        when (e.type) {
            EventType.SALE_SAVED, EventType.SALE_NEEDS_ANSWER, EventType.SALE_UPDATED -> {
                val s = mutable.value
                when {
                    s.sale?.id == e.entityId -> refreshSale(e.entityId)

                    // A bill the outbox just delivered: show what the server made of it.
                    s.queued != null -> (api.sale(e.entityId) as? ApiResult.Ok)?.let { dispatch(CounterEvent.QueuedDelivered(it.value)) }
                }
                (api.counter(shop) as? ApiResult.Ok)?.let { dispatch(CounterEvent.CounterLoaded(it.value)) }
            }

            EventType.STOCK_CHANGED -> loadShelf(shop)

            else -> Unit
        }
    }

    private suspend fun refreshSale(id: String) {
        (api.sale(id) as? ApiResult.Ok)?.let { dispatch(CounterEvent.SaleChanged(it.value)) }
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
        private const val PRUNE_MS = 30_000L
        private const val HELD_RETRY_MS = 5_000L
        private const val GATE_TIMEOUT_MS = 5_000L

        fun newUtteranceId(): String = "dv-" + UUID.randomUUID().toString().replace("-", "").take(UTTERANCE_CHARS)

        private const val UTTERANCE_CHARS = 20

        fun iso(millis: Long): String = Instant.ofEpochMilli(millis).toString()
    }
}

private fun ApiError.isNetwork() = this == ApiError.Offline || this == ApiError.Timeout

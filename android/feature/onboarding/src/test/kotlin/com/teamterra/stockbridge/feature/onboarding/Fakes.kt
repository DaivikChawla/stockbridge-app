package com.teamterra.stockbridge.feature.onboarding

import com.teamterra.stockbridge.core.data.consent.ConsentRecord
import com.teamterra.stockbridge.core.data.consent.ConsentRepository
import com.teamterra.stockbridge.core.data.consent.ConsentState
import com.teamterra.stockbridge.core.data.onboarding.CounterMode
import com.teamterra.stockbridge.core.data.onboarding.OnboardingPrefs
import com.teamterra.stockbridge.core.data.onboarding.OnboardingStore
import com.teamterra.stockbridge.core.data.session.Sessions
import com.teamterra.stockbridge.core.data.setup.ShopSetupRepository
import com.teamterra.stockbridge.core.model.api.CatalogueItemOut
import com.teamterra.stockbridge.core.model.api.ConsentKind
import com.teamterra.stockbridge.core.model.api.DistributorBrief
import com.teamterra.stockbridge.core.model.api.ImportResult
import com.teamterra.stockbridge.core.model.api.Locale
import com.teamterra.stockbridge.core.model.api.Me
import com.teamterra.stockbridge.core.model.api.OtpRequested
import com.teamterra.stockbridge.core.model.api.Role
import com.teamterra.stockbridge.core.model.api.ShopBrief
import com.teamterra.stockbridge.core.model.api.ShopOut
import com.teamterra.stockbridge.core.model.api.UserOut
import com.teamterra.stockbridge.core.network.auth.StoredSession
import com.teamterra.stockbridge.core.network.http.ApiError
import com.teamterra.stockbridge.core.network.http.ApiResult
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

const val SHOP_ID = "shop-vinayaka"
val Shop = ShopBrief(SHOP_ID, "Vinayaka Stores", "route-4")
val Distributor = DistributorBrief("dist-1", "Nandi Distributors", synthetic = true)

fun me(role: Role, helperOrg: String? = null, shops: List<ShopBrief> = listOf(Shop), id: String = "user-${role.name}") = Me(
    user = UserOut(id, "+919000000301", if (helperOrg != null) "Kavya R" else "Ramesh K", role, helperOrg, Locale.EN),
    distributor = Distributor,
    shops = shops,
    routes = emptyList()
)

fun session(userId: String) = StoredSession(
    token = "t",
    expiresAt = "2026-12-12T22:00:00Z",
    baseUrl = "http://local",
    userId = userId,
    role = "x",
    shopIds = listOf(SHOP_ID)
)

class FakeSessions(var meResult: ApiResult<Me>) : Sessions {
    val state = MutableStateFlow<StoredSession?>(null)
    override val session: Flow<StoredSession?> = state
    var otpResult: ApiResult<OtpRequested> = ApiResult.Ok(OtpRequested(simulated = true, label = "Simulated OTP"))
    var verifyResult: ApiResult<Unit> = ApiResult.Ok(Unit)
    val requested = mutableListOf<String>()

    override suspend fun signInServer() = "http://local"

    override suspend fun requestOtp(phone: String, baseUrl: String): ApiResult<OtpRequested> = otpResult.also { requested += phone }

    override suspend fun verifyOtp(phone: String, code: String, baseUrl: String): ApiResult<StoredSession> = when (val r = verifyResult) {
        is ApiResult.Failure -> r

        is ApiResult.Ok -> {
            val id = (meResult as? ApiResult.Ok)?.value?.user?.id ?: "u"
            ApiResult.Ok(session(id)).also { state.value = it.value }
        }
    }

    override suspend fun me(): ApiResult<Me> = meResult

    override suspend fun signOut() {
        state.value = null
    }
}

class FakeConsents(initial: Map<ConsentKind, ConsentRecord> = emptyMap()) : ConsentRepository {
    var server: Map<ConsentKind, ConsentRecord> = initial
    private val current = MutableStateFlow(ConsentState())
    override val state: StateFlow<ConsentState> = current.asStateFlow()
    var grantFailure: ApiError? = null
    val granted = mutableListOf<Pair<ConsentKind, Boolean>>()
    val revoked = mutableListOf<ConsentKind>()
    var assistedGrants = false

    // A test double: the session only matters to the real repository, which sends the read as it.

    override suspend fun confirmLiveAs(
        session: com.teamterra.stockbridge.core.network.auth.StoredSession,
        shopId: String,
        kind: com.teamterra.stockbridge.core.model.api.ConsentKind
    ) = confirmLive(shopId, kind)

    override suspend fun refresh(shopId: String): ApiResult<ConsentState> =
        ApiResult.Ok(ConsentState(shopId, loaded = true, live = server).also { current.value = it })

    var statusReads = 0

    override suspend fun refreshStatus(shopId: String): ApiResult<ConsentState> {
        statusReads++
        return ApiResult.Ok(
            ConsentState(
                shopId,
                loaded = true,
                live = server.mapValues {
                    it.value.copy(id = "", assistedByUserId = null)
                }
            ).also {
                current.value =
                    it
            }
        )
    }

    override suspend fun reload(): ApiResult<ConsentState>? = current.value.shopId?.let { refresh(it) }

    override suspend fun grant(shopId: String, kind: ConsentKind, locale: Locale): ApiResult<ConsentRecord> {
        grantFailure?.let { return ApiResult.Failure(it) }
        val record = ConsentRecord(kind, "c-${kind.name}", "2026-12-05T10:00:00Z", if (assistedGrants) "helper" else null)
        granted += kind to assistedGrants
        server = server + (kind to record)
        current.update { it.copy(live = it.live + (kind to record)) }
        return ApiResult.Ok(record)
    }

    var revokeFailure: ApiError? = null

    override suspend fun revoke(kind: ConsentKind): ApiResult<Unit> {
        revoked += kind
        revokeFailure?.let { e ->
            current.update { it.copy(live = it.live - kind, withdrawing = it.withdrawing + kind) }
            return ApiResult.Failure(e)
        }
        server = server - kind
        current.update { it.copy(live = it.live - kind, withdrawing = it.withdrawing - kind) }
        return ApiResult.Ok(Unit)
    }

    override fun clear() {
        current.value = ConsentState()
    }
}

class FakeStore(initial: OnboardingPrefs = OnboardingPrefs(languageChosen = true)) : OnboardingStore {
    val state = MutableStateFlow(initial)
    override val prefs: Flow<OnboardingPrefs> = state

    override suspend fun setLanguageChosen() = state.update { it.copy(languageChosen = true) }

    override suspend fun setDeclined(userId: String, shopId: String, kind: ConsentKind, declined: Boolean) = state.update {
        val k = "$userId:$shopId:${kind.name}"
        it.copy(declined = if (declined) it.declined + k else it.declined - k)
    }

    override suspend fun setReviewed(userId: String, shopId: String) = state.update { it.copy(reviewed = it.reviewed + "$userId:$shopId") }

    override suspend fun setCounterMode(mode: CounterMode) = state.update { it.copy(counterMode = mode) }

    override suspend fun setSpeechEngine(engine: com.teamterra.stockbridge.core.data.onboarding.SpeechEngineChoice) =
        state.update { it.copy(speechEngine = engine) }
}

class FakeSetup(var onboardedAt: String? = null) : ShopSetupRepository {
    var importResult: ApiResult<ImportResult>? = null
    val importKeys = mutableListOf<String>()
    var setupResult: ApiResult<ShopOut>? = null
    val setupCalls = mutableListOf<Pair<Long, String>>()

    private fun shopOut(budget: Long = 0) = ShopOut(
        SHOP_ID, "route-4", Shop.name, "kirana", "JP Nagar", 12.9, 77.5,
        listOf(
            Locale.EN
        ),
        budget.toInt(), 0, budget.toInt(), onboardedAt
    )

    override suspend fun shop(shopId: String): ApiResult<ShopOut> = ApiResult.Ok(shopOut())

    override suspend fun catalogue(): ApiResult<List<CatalogueItemOut>> = ApiResult.Ok(
        SampleBill.lines.map { CatalogueItemOut(it.itemId, "Item ${it.itemId}", "pack", "food", 1000, 180, emptyList(), emptyMap(), true) }
    )

    override suspend fun importSampleBill(shopId: String, csv: ByteArray, key: String): ApiResult<ImportResult> {
        importKeys += key
        return importResult
            ?: ApiResult.Ok(
                ImportResult(
                    shopId = shopId,
                    rows = SampleBill.lines.size,
                    batchesCreated = 8,
                    batchesReused = 0,
                    lotsCreated = 8,
                    lotsToppedUp = 0
                )
            )
    }

    override suspend fun completeSetup(shopId: String, weeklyBudgetPaise: Long, key: String): ApiResult<ShopOut> {
        setupCalls += weeklyBudgetPaise to key
        return setupResult ?: ApiResult.Ok(shopOut(weeklyBudgetPaise))
    }
}

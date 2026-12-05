package com.teamterra.stockbridge.feature.onboarding

import com.teamterra.stockbridge.core.data.consent.ConsentState
import com.teamterra.stockbridge.core.model.api.ConsentKind
import com.teamterra.stockbridge.core.model.api.Me
import com.teamterra.stockbridge.core.model.api.ShopBrief
import com.teamterra.stockbridge.core.network.http.ApiError

/** The order the owner is asked in: what the counter needs first, then what the agent needs. */
val ConsentOrder: List<ConsentKind> = listOf(ConsentKind.MICROPHONE, ConsentKind.NOTIFICATION_ACCESS, ConsentKind.DATA_USE)

/** Where onboarding is. [Done] hands over to the shop app's main screens. */
sealed interface Step {
    data object Loading : Step

    data object Language : Step

    data object SignIn : Step

    /** One consent page. [assisted]: a JanAI Café helper taps the owner's answer with the owner present. */
    data class Consent(
        val kind: ConsentKind,
        val number: Int,
        val total: Int,
        val assisted: Boolean,
        val phase: ConsentPhase,
        /** The shop this page asks for: an answer counts only for the page and shop it was shown for. */
        val shopId: String = ""
    ) : Step {
        /** Same page (kind, place in the queue, who taps, shop), whatever its phase. */
        fun samePage(other: Consent): Boolean =
            kind == other.kind && number == other.number && total == other.total && assisted == other.assisted && shopId == other.shopId
    }

    data class ManualOnly(val assisted: Boolean) : Step

    data class DataDeclined(val assisted: Boolean) : Step

    /** The owner checks what a helper recorded for them, after the hand-off. */
    data object Review : Step

    data object HelperShop : Step

    data class HelperAlreadyDone(val shopName: String) : Step

    data object HelperOwner : Step

    data object HelperOwnerLater : Step

    data object Catalogue : Step

    data object Budget : Step

    data object HandOff : Step

    data object NoShop : Step

    data object WrongRole : Step

    data object NeedsOwner : Step

    data class Failed(val error: ApiError) : Step

    data object Done : Step
}

sealed interface ConsentPhase {
    data object Asking : ConsentPhase

    data object Saving : ConsentPhase

    /** Saved on the server: the Yes stamp lands, and only now may the app ask Android for the microphone or open
     *  the notification settings. */
    data object Granted : ConsentPhase

    data class Failed(val error: ApiError) : ConsentPhase
}

sealed interface SignInPhase {
    data object EnterPhone : SignInPhase

    data object Sending : SignInPhase

    data class EnterCode(val phone: String, val simulated: Boolean, val baseUrl: String) : SignInPhase

    data class Verifying(val request: EnterCode) : SignInPhase
}

enum class SignInError { Phone, Code, TooMany, NoSms, Offline, Generic }

data class SignInUi(val phase: SignInPhase = SignInPhase.EnterPhone, val error: SignInError? = null, val ownerNext: Boolean = false)

/** A line of the bill the server refused (from the 422 problem's `errors`). */
data class RowError(val row: Int, val message: String)

/** One line read off the (sample) bill, with the catalogue's name and MRP. */
data class BillLine(val itemId: String, val name: String, val mrpPaise: Int, val batchCode: String, val expiryOn: String, val qty: Int)

sealed interface CataloguePhase {
    data object Ready : CataloguePhase

    data object Reading : CataloguePhase

    data class Found(val lines: List<BillLine>) : CataloguePhase

    data class Loading(val lines: List<BillLine>) : CataloguePhase

    /** [alreadyLoaded]: this shop had loaded its sample bill before; the server changed nothing. */
    data class Loaded(val lines: List<BillLine>, val rows: Int, val alreadyLoaded: Boolean = false) : CataloguePhase

    data class Rejected(val lines: List<BillLine>, val errors: List<RowError>) : CataloguePhase

    data class Failed(val lines: List<BillLine>?, val error: ApiError) : CataloguePhase
}

data class BudgetUi(
    val paise: Long = DEFAULT_BUDGET_PAISE,
    val saving: Boolean = false,
    val error: ApiError? = null,
    val saved: Boolean = false
) {
    companion object {
        const val DEFAULT_BUDGET_PAISE = 300_000L
        const val STEP_PAISE = 50_000L
        const val MIN_PAISE = 50_000L
        const val MAX_PAISE = 5_000_000L
    }
}

data class OnboardingUi(
    val step: Step = Step.Loading,
    val me: Me? = null,
    val shop: ShopBrief? = null,
    val consents: ConsentState = ConsentState(),
    val signIn: SignInUi = SignInUi(),
    val catalogue: CataloguePhase = CataloguePhase.Ready,
    val budget: BudgetUi = BudgetUi(),
    /** A review action (turn off) that failed, shown under the list. */
    val reviewError: ApiError? = null,
    /** The language just chosen, carried into the next screen's header (the shared element). */
    val chosenLanguage: String? = null
) {
    val isHelper: Boolean get() = me?.user?.helperOrg != null
}

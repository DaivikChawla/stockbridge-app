package com.teamterra.stockbridge.core.network.shop

import com.teamterra.stockbridge.core.model.api.CatalogueItemOut
import com.teamterra.stockbridge.core.model.api.ConsentGrant
import com.teamterra.stockbridge.core.model.api.ConsentKind
import com.teamterra.stockbridge.core.model.api.ConsentOut
import com.teamterra.stockbridge.core.model.api.ConsentStatus
import com.teamterra.stockbridge.core.model.api.ImportResult
import com.teamterra.stockbridge.core.model.api.Locale
import com.teamterra.stockbridge.core.model.api.ShopOut
import com.teamterra.stockbridge.core.model.api.ShopSetup
import com.teamterra.stockbridge.core.network.ApiEndpoint
import com.teamterra.stockbridge.core.network.http.ApiResult
import com.teamterra.stockbridge.core.network.http.safeApiCall
import com.teamterra.stockbridge.core.network.auth.StoredSession
import com.teamterra.stockbridge.core.network.auth.asSession
import com.teamterra.stockbridge.core.network.auth.v1
import io.ktor.client.HttpClient
import io.ktor.client.request.forms.formData
import io.ktor.client.request.forms.submitFormWithBinaryData
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.http.ContentType
import io.ktor.http.Headers
import io.ktor.http.HttpHeaders
import io.ktor.http.contentType

/**
 * The shop's own records for onboarding and settings: consents (granted and withdrawn with a timestamp), the shop,
 * the catalogue, the Simulated Tally import and the setup (weekly budget). Writes carry an `Idempotency-Key`, so a
 * retry after a timeout never applies twice.
 */
class ShopApi(private val client: HttpClient, private val endpoint: ApiEndpoint) {
    private suspend fun url(path: String) = "${endpoint.baseUrl().trimEnd('/')}/v1$path"

    suspend fun consents(shopId: String): ApiResult<List<ConsentOut>> = safeApiCall { client.get(url("/shops/$shopId/consents")) }

    /** The same read, sent as [session] to its own server: a consent check bound to the login it is for (ADR-035). */
    suspend fun consentsAs(session: StoredSession, shopId: String): ApiResult<List<ConsentOut>> =
        safeApiCall { client.get(session.v1("/shops/$shopId/consents")) { asSession(session) } }

    /** Whether each kind is live, for anyone who can see the shop (a café helper sees only its own grants in [consents]). */
    suspend fun consentStatus(shopId: String): ApiResult<List<ConsentStatus>> =
        safeApiCall { client.get(url("/shops/$shopId/consent-status")) }

    suspend fun grantConsent(shopId: String, kind: ConsentKind, textVersion: String, locale: Locale, key: String): ApiResult<ConsentOut> =
        safeApiCall {
            client.post(url("/shops/$shopId/consents")) {
                header(IDEMPOTENCY_KEY, key)
                contentType(ContentType.Application.Json)
                setBody(ConsentGrant(kind, textVersion, locale))
            }
        }

    suspend fun revokeConsent(consentId: String, key: String): ApiResult<ConsentOut> = safeApiCall {
        client.post(url("/consents/$consentId/revoke")) { header(IDEMPOTENCY_KEY, key) }
    }

    suspend fun shop(shopId: String): ApiResult<ShopOut> = safeApiCall { client.get(url("/shops/$shopId")) }

    suspend fun catalogue(): ApiResult<List<CatalogueItemOut>> = safeApiCall { client.get(url("/catalogue")) }

    /** The Simulated Tally/Busy import: `item_id,batch_code,expiry_on,mfg_on,qty`. All rows or none. */
    suspend fun importTally(shopId: String, csv: ByteArray, key: String): ApiResult<ImportResult> =
        importCsv("/shops/$shopId/imports/tally", csv, key)

    /**
     * The Simulated bill photo (demo mode only): the sample bill's lines, loaded once per shop. A repeat answers
     * `alreadyLoaded` and changes nothing.
     */
    suspend fun importSampleBill(shopId: String, csv: ByteArray, key: String): ApiResult<ImportResult> =
        importCsv("/shops/$shopId/imports/sample-bill", csv, key)

    private suspend fun importCsv(path: String, csv: ByteArray, key: String): ApiResult<ImportResult> = safeApiCall {
        client.submitFormWithBinaryData(
            url = url(path),
            formData =
                formData {
                    append(
                        "file",
                        csv,
                        Headers.build {
                            append(HttpHeaders.ContentType, "text/csv")
                            append(HttpHeaders.ContentDisposition, "filename=\"bill.csv\"")
                        }
                    )
                }
        ) { header(IDEMPOTENCY_KEY, key) }
    }

    suspend fun completeSetup(shopId: String, weeklyBudgetPaise: Long, key: String): ApiResult<ShopOut> = safeApiCall {
        client.post(url("/shops/$shopId/setup")) {
            header(IDEMPOTENCY_KEY, key)
            contentType(ContentType.Application.Json)
            setBody(ShopSetup(weeklyBudgetPaise.toInt()))
        }
    }

    private companion object {
        const val IDEMPOTENCY_KEY = "Idempotency-Key"
    }
}

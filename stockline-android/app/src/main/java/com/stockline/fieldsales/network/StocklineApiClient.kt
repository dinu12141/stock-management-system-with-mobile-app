package com.stockline.fieldsales.network

import android.os.Build
import com.stockline.fieldsales.BuildConfig
import com.stockline.fieldsales.data.BootstrapPayload
import com.stockline.fieldsales.data.CompanyProfile
import com.stockline.fieldsales.data.StocklineDatabase
import com.stockline.fieldsales.data.SyncItemResult
import com.stockline.fieldsales.data.SyncResponsePayload
import com.stockline.fieldsales.model.CollectionMethod
import com.stockline.fieldsales.model.CustomerRecord
import com.stockline.fieldsales.model.LocalCollectionRecord
import com.stockline.fieldsales.model.LocalSaleRecord
import com.stockline.fieldsales.model.PaymentMethod
import com.stockline.fieldsales.model.SaleLineRecord
import com.stockline.fieldsales.model.StockItem
import com.stockline.fieldsales.model.SyncStatus
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

class SessionExpiredApiException(message: String) : IOException(message)
class ApiRejectedException(val status: Int, message: String) : IOException(message)

data class SignInResult(
    val officerId: String,
    val username: String,
    val displayName: String,
    val token: String,
    val expiresAt: String,
)

object StocklineApiClient {

    fun resolveBaseUrl(database: StocklineDatabase): String {
        if (BuildConfig.DEBUG) {
            val override = database.getDebugApiUrlOverride()?.trim()?.trimEnd('/')
            if (!override.isNullOrEmpty()) return override
        }
        return BuildConfig.API_URL.trimEnd('/')
    }

    fun deviceLabel(): String =
        listOfNotNull(Build.MANUFACTURER?.trim(), Build.MODEL?.trim())
            .filter { it.isNotEmpty() }
            .joinToString(" ")
            .take(100)

    suspend fun signIn(baseUrl: String, username: String, password: String): SignInResult =
        withContext(Dispatchers.IO) {
            val body = JSONObject().put("username", username).put("password", password)
            val result = requestJson(baseUrl, "auth/sign-in", method = "POST", body = body)
            val account = result.getJSONObject("account")
            val token = result.getString("token")
            if (account.getString("role") != "officer") {
                runCatching { signOut(baseUrl, token) }
                throw ApiRejectedException(403, "Sign in with a sales officer account.")
            }
            SignInResult(
                officerId = account.getString("id"),
                username = account.getString("username"),
                displayName = account.getString("displayName"),
                token = token,
                expiresAt = result.getString("expiresAt"),
            )
        }

    suspend fun signOut(baseUrl: String, token: String) = withContext(Dispatchers.IO) {
        if (baseUrl.isBlank() || token.isBlank()) return@withContext
        val connection = openConnection("$baseUrl/auth/sign-out", "POST", token)
        try {
            val code = connection.responseCode
            if (code !in listOf(200, 204, 401)) {
                throw IOException("Sign-out failed with status $code.")
            }
        } finally {
            connection.disconnect()
        }
    }

    suspend fun changePassword(
        baseUrl: String,
        token: String,
        currentPassword: String,
        newPassword: String,
    ) = withContext(Dispatchers.IO) {
        val body = JSONObject()
            .put("currentPassword", currentPassword)
            .put("newPassword", newPassword)
        val connection = openConnection("$baseUrl/auth/change-password", "POST", token)
        try {
            connection.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
            val code = connection.responseCode
            if (code !in 200..299) {
                val errBody = runCatching {
                    (connection.errorStream ?: connection.inputStream)?.bufferedReader()?.use { it.readText() }
                }.getOrNull().orEmpty()
                val msg = runCatching { JSONObject(errBody).optString("message") }.getOrNull()
                    ?.takeIf { it.isNotBlank() } ?: "Could not update password ($code)."
                throw ApiRejectedException(code, msg)
            }
        } finally {
            connection.disconnect()
        }
    }

    suspend fun bootstrap(
        baseUrl: String,
        token: String,
        expiresAt: String,
        deviceId: String,
    ): BootstrapPayload = withContext(Dispatchers.IO) {
        val body = JSONObject()
            .put("deviceId", deviceId)
            .put("deviceName", deviceLabel())
        val json = requestJson(baseUrl, "mobile/bootstrap", method = "POST", token = token, body = body)
        val officer = json.getJSONObject("officer")
        val device = json.getJSONObject("device")

        BootstrapPayload(
            serverTime = json.getString("serverTime"),
            officerId = officer.getString("id"),
            username = officer.getString("username"),
            displayName = officer.getString("displayName"),
            token = token,
            expiresAt = expiresAt,
            route = officer.optString("route", ""),
            locationId = if (officer.isNull("locationId")) null else officer.getString("locationId"),
            locationName = officer.optString("locationName", ""),
            deviceId = device.getString("id"),
            deviceCode = device.getString("code"),
            nextReceiptSeq = device.getInt("nextReceiptSeq"),
            stock = parseStock(json.getJSONArray("stock")),
            customers = parseCustomers(json.getJSONArray("customers"), officer.getString("id")),
            recentInvoices = parseInvoices(json.optJSONArray("recentInvoices"), officer.getString("id")),
            company = parseCompany(json.optJSONObject("company")),
            routes = parseRoutes(json.optJSONArray("routes")),
        )
    }

    suspend fun syncBatch(
        baseUrl: String,
        token: String,
        officerId: String,
        deviceId: String,
        customers: List<CustomerRecord>,
        sales: List<LocalSaleRecord>,
        collections: List<LocalCollectionRecord>,
    ): SyncResponsePayload = withContext(Dispatchers.IO) {
        val customersJson = JSONArray().apply {
            for (c in customers) {
                put(
                    JSONObject()
                        .put("id", c.id)
                        .put("customerCode", c.customerCode)
                        .put("routeName", c.routeName)
                        .put("shopName", c.shopName)
                        .put("ownerName", c.ownerName)
                        .put("area", c.area)
                        .put("phone", c.phone),
                )
            }
        }
        val salesJson = JSONArray().apply {
            for (s in sales) {
                val linesJson = JSONArray().apply {
                    for (line in s.lines) {
                        put(
                            JSONObject()
                                .put("sku", line.sku)
                                .put("quantity", line.quantity)
                                .put("priceCents", line.priceCents),
                        )
                    }
                }
                put(
                    JSONObject()
                        .put("id", s.id)
                        .put("customerId", s.customerId)
                        .put("method", s.method.wireValue)
                        .put("paidCents", s.paidCents)
                        .put("receiptRef", s.receiptRef)
                        .put("receiptSeq", s.receiptSeq)
                        .put("occurredAt", s.occurredAt)
                        .put("lines", linesJson),
                )
            }
        }
        val collectionsJson = JSONArray().apply {
            for (col in collections) {
                put(
                    JSONObject()
                        .put("id", col.id)
                        .put("invoiceId", col.invoiceId)
                        .put("amountCents", col.amountCents)
                        .put("method", col.method.wireValue)
                        .put("collectedAt", col.collectedAt),
                )
            }
        }
        val body = JSONObject()
            .put("deviceId", deviceId)
            .put("customers", customersJson)
            .put("sales", salesJson)
            .put("collections", collectionsJson)

        val json = requestJson(baseUrl, "mobile/sync", method = "POST", token = token, body = body, timeoutMs = 20_000)

        val customerResults = mutableListOf<SyncItemResult>()
        val cr = json.optJSONArray("customerResults")
        if (cr != null) {
            for (i in 0 until cr.length()) {
                val obj = cr.getJSONObject(i)
                customerResults.add(
                    SyncItemResult(
                        id = obj.getString("id"),
                        synced = obj.getString("status") == "synced",
                        reason = if (obj.isNull("reason")) null else obj.optString("reason"),
                    ),
                )
            }
        }

        val saleResults = mutableListOf<SyncItemResult>()
        val sr = json.optJSONArray("saleResults")
        if (sr != null) {
            for (i in 0 until sr.length()) {
                val obj = sr.getJSONObject(i)
                val invoiceObj = obj.optJSONObject("invoice")
                saleResults.add(
                    SyncItemResult(
                        id = obj.getString("id"),
                        synced = obj.getString("status") == "synced",
                        reason = if (obj.isNull("reason")) null else obj.optString("reason"),
                        postedAt = invoiceObj?.optString("postedAt"),
                    ),
                )
            }
        }

        val collectionResults = mutableListOf<SyncItemResult>()
        val clr = json.optJSONArray("collectionResults")
        if (clr != null) {
            for (i in 0 until clr.length()) {
                val obj = clr.getJSONObject(i)
                collectionResults.add(
                    SyncItemResult(
                        id = obj.getString("id"),
                        synced = obj.getString("status") == "synced",
                        reason = if (obj.isNull("reason")) null else obj.optString("reason"),
                    ),
                )
            }
        }

        SyncResponsePayload(
            serverTime = json.getString("serverTime"),
            nextReceiptSeq = json.optInt("nextReceiptSeq", 1),
            updatedRoute = json.optJSONObject("officer")?.optString("route")?.takeIf { it.isNotBlank() },
            customerResults = customerResults,
            saleResults = saleResults,
            collectionResults = collectionResults,
            stock = parseStock(json.getJSONArray("stock")),
            customers = parseCustomers(json.getJSONArray("customers"), officerId),
            recentInvoices = parseInvoices(json.optJSONArray("recentInvoices"), officerId),
            company = json.optJSONObject("company")?.let { parseCompany(it) },
            routes = parseRoutes(json.optJSONArray("routes")),
        )
    }

    private fun parseRoutes(arr: JSONArray?): List<String> {
        if (arr == null) return emptyList()
        return List(arr.length()) { arr.optString(it).trim() }.filter { it.isNotBlank() }
    }

    private fun parseCompany(obj: JSONObject?): CompanyProfile = CompanyProfile(
        companyName = obj?.optString("companyName")?.takeIf { it.isNotBlank() } ?: "COSMO STOCK MANAGEMENT",
        address = obj?.optString("address").orEmpty().trim(),
        phone = obj?.optString("phone").orEmpty().trim(),
    )

    private fun parseStock(array: JSONArray): List<StockItem> = List(array.length()) { index ->
        val obj = array.getJSONObject(index)
        StockItem(
            sku = obj.getString("sku"),
            name = obj.getString("name"),
            barcode = if (obj.isNull("barcode")) null else obj.optString("barcode"),
            category = if (obj.isNull("category")) null else obj.optString("category"),
            packSize = obj.optInt("packSize", 1),
            serverAvailable = obj.getString("quantity").toLongOrNull() ?: 0L,
            pendingReserved = 0L,
            priceCents = if (obj.isNull("priceCents")) null else obj.getInt("priceCents"),
        )
    }

    private fun parseCustomers(array: JSONArray, officerId: String): List<CustomerRecord> =
        List(array.length()) { index ->
            val obj = array.getJSONObject(index)
            CustomerRecord(
                id = obj.getString("id"),
                officerId = officerId,
                customerCode = obj.optString("customerCode", ""),
                shopName = obj.getString("shopName"),
                ownerName = obj.optString("ownerName", ""),
                area = obj.optString("area", ""),
                phone = obj.getString("phone"),
                syncStatus = SyncStatus.SYNCED,
                syncError = null,
                createdAt = obj.optString("createdAt", ""),
                routeName = obj.optString("routeName", ""),
            )
        }

    private fun parseInvoices(array: JSONArray?, officerId: String): List<LocalSaleRecord> {
        if (array == null) return emptyList()
        return List(array.length()) { index ->
            val obj = array.getJSONObject(index)
            val linesArr = obj.optJSONArray("lines") ?: JSONArray()
            val lines = List(linesArr.length()) { li ->
                val lineObj = linesArr.getJSONObject(li)
                SaleLineRecord(
                    sku = lineObj.getString("sku"),
                    name = lineObj.getString("name"),
                    quantity = lineObj.getInt("quantity"),
                    priceCents = lineObj.getInt("priceCents"),
                )
            }
            val number = obj.optString("number", "0")
            val receiptRef = obj.optString("receiptRef", "").ifBlank { "INV-${number.padStart(5, '0')}" }
            val originalOfficerId = obj.optString("officerId", "")
            val isTransferred = originalOfficerId.isNotEmpty() && originalOfficerId != officerId
            val invoiceId = obj.getString("id")
            val shopName = obj.getString("shop")
            val paymentsArr = obj.optJSONArray("payments") ?: JSONArray()
            val payments = buildList {
                for (pi in 0 until paymentsArr.length()) {
                    val pObj = paymentsArr.getJSONObject(pi)
                    if (!pObj.optBoolean("initial", false)) {
                        add(
                            LocalCollectionRecord(
                                id = pObj.getString("id"),
                                invoiceId = invoiceId,
                                officerId = officerId,
                                receiptRef = receiptRef,
                                shopName = shopName,
                                amountCents = pObj.getString("amount").toLongOrNull() ?: 0L,
                                method = CollectionMethod.fromWire(pObj.optString("method")),
                                collectedAt = pObj.optString("collectedAt", ""),
                                syncStatus = SyncStatus.SYNCED,
                                syncError = null,
                            ),
                        )
                    }
                }
            }
            LocalSaleRecord(
                id = invoiceId,
                officerId = officerId,
                customerId = obj.optString("customerId", ""),
                shopName = shopName,
                shopArea = obj.optString("area", ""),
                method = PaymentMethod.fromWire(obj.optString("method")),
                totalCents = obj.getString("total").toLongOrNull() ?: 0L,
                paidCents = obj.optString("received", obj.optString("downPayment", "0")).toLongOrNull() ?: 0L,
                receiptRef = receiptRef,
                receiptSeq = 0,
                occurredAt = obj.optString("occurredAt", obj.optString("postedAt", "")),
                postedAt = obj.optString("postedAt", ""),
                syncStatus = SyncStatus.SYNCED,
                syncError = null,
                printCount = 0,
                lastPrintStatus = null,
                lines = lines,
                pendingCollectionCents = 0L,
                serverOutstandingCents = if (obj.has("outstanding")) obj.optString("outstanding").toLongOrNull() else null,
                isTransferredRecovery = isTransferred,
                originalSalesperson = obj.optString("salesperson", ""),
                payments = payments,
            )
        }
    }

    private fun requestJson(
        baseUrl: String,
        route: String,
        method: String,
        token: String? = null,
        body: JSONObject? = null,
        timeoutMs: Int = 30_000,
    ): JSONObject {
        if (baseUrl.isBlank()) throw IOException("API URL is missing.")
        val connection = openConnection("$baseUrl/$route", method, token, timeoutMs)
        try {
            if (body != null) {
                connection.doOutput = true
                connection.setRequestProperty("Content-Type", "application/json")
                connection.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
            }
            val status = connection.responseCode
            if (status in 200..299) {
                val raw = connection.inputStream.bufferedReader().use { it.readText() }
                return JSONObject(raw)
            }
            val errorText = connection.errorStream?.bufferedReader()?.use { it.readText() }
            val message = errorText?.let {
                runCatching {
                    val obj = JSONObject(it)
                    val m = obj.opt("message")
                    when (m) {
                        is JSONArray -> (0 until m.length()).joinToString(", ") { i -> m.getString(i) }
                        is String -> m
                        else -> null
                    }
                }.getOrNull()
            }
            when (status) {
                401 -> throw SessionExpiredApiException(message ?: "Session expired. Sign in again.")
                in 400..499 -> throw ApiRejectedException(status, message ?: "Request rejected.")
                else -> throw IOException("Server unavailable ($status).")
            }
        } finally {
            connection.disconnect()
        }
    }

    private fun openConnection(url: String, method: String, token: String?, timeoutMs: Int = 30_000): HttpURLConnection =
        (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = method
            instanceFollowRedirects = false
            connectTimeout = minOf(timeoutMs, 15_000)
            readTimeout = timeoutMs
            if (!token.isNullOrBlank()) {
                setRequestProperty("Authorization", "Bearer $token")
            }
        }
}

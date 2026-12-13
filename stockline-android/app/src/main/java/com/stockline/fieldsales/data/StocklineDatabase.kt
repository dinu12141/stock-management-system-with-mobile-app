package com.stockline.fieldsales.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import com.stockline.fieldsales.model.CollectionMethod
import com.stockline.fieldsales.model.CustomerRecord
import com.stockline.fieldsales.model.CustomerValidator
import com.stockline.fieldsales.model.LocalCollectionRecord
import com.stockline.fieldsales.model.LocalSaleRecord
import com.stockline.fieldsales.model.MoneyFormat
import com.stockline.fieldsales.model.OfficerSession
import com.stockline.fieldsales.model.PaymentMethod
import com.stockline.fieldsales.model.SaleLineRecord
import com.stockline.fieldsales.model.SavedPrinter
import com.stockline.fieldsales.model.StockItem
import com.stockline.fieldsales.model.SyncStatus
import com.stockline.fieldsales.model.SyncSummary
import com.stockline.fieldsales.receipt.ReceiptFormatter
import java.time.Instant
import java.util.UUID

data class CompanyProfile(
    val companyName: String = "COSMO STOCK MANAGEMENT",
    val address: String = "",
    val phone: String = "",
)

data class BootstrapPayload(
    val serverTime: String,
    val officerId: String,
    val username: String,
    val displayName: String,
    val token: String,
    val expiresAt: String,
    val route: String,
    val locationId: String?,
    val locationName: String,
    val deviceId: String,
    val deviceCode: String,
    val nextReceiptSeq: Int,
    val stock: List<StockItem>,
    val customers: List<CustomerRecord>,
    val recentInvoices: List<LocalSaleRecord>,
    val company: CompanyProfile = CompanyProfile(),
    val routes: List<String> = emptyList(),
)

data class SyncItemResult(
    val id: String,
    val synced: Boolean,
    val reason: String? = null,
    val postedAt: String? = null,
)

data class SyncResponsePayload(
    val serverTime: String,
    val nextReceiptSeq: Int,
    val updatedRoute: String? = null,
    val customerResults: List<SyncItemResult>,
    val saleResults: List<SyncItemResult>,
    val collectionResults: List<SyncItemResult>,
    val stock: List<StockItem>,
    val customers: List<CustomerRecord>,
    val recentInvoices: List<LocalSaleRecord>,
    val company: CompanyProfile? = null,
    val routes: List<String> = emptyList(),
)

class LocalSaleValidationException(message: String) : IllegalStateException(message)

class StocklineDatabase private constructor(context: Context) :
    SQLiteOpenHelper(context.applicationContext, DB_NAME, null, DB_VERSION) {

    init {
        setWriteAheadLoggingEnabled(true)
    }

    override fun onConfigure(db: SQLiteDatabase) {
        super.onConfigure(db)
        db.setForeignKeyConstraintsEnabled(true)
    }

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE active_state (
                key TEXT PRIMARY KEY,
                value TEXT NOT NULL
            )
            """.trimIndent(),
        )
        db.execSQL(
            """
            CREATE TABLE officer_sessions (
                officer_id TEXT PRIMARY KEY,
                username TEXT NOT NULL,
                display_name TEXT NOT NULL,
                token TEXT NOT NULL,
                expires_at TEXT NOT NULL,
                route TEXT NOT NULL,
                location_id TEXT,
                location_name TEXT NOT NULL,
                device_id TEXT NOT NULL,
                device_code TEXT NOT NULL,
                next_receipt_seq INTEGER NOT NULL,
                last_bootstrap_at TEXT,
                last_sync_at TEXT,
                session_expired INTEGER NOT NULL DEFAULT 0
            )
            """.trimIndent(),
        )
        db.execSQL(
            """
            CREATE TABLE cached_products (
                officer_id TEXT NOT NULL,
                sku TEXT NOT NULL,
                name TEXT NOT NULL,
                barcode TEXT,
                category TEXT,
                pack_size INTEGER NOT NULL,
                server_available INTEGER NOT NULL,
                price_cents INTEGER,
                PRIMARY KEY (officer_id, sku)
            )
            """.trimIndent(),
        )
        db.execSQL(
            """
            CREATE TABLE customers (
                id TEXT PRIMARY KEY,
                officer_id TEXT NOT NULL,
                customer_code TEXT NOT NULL DEFAULT '',
                shop_name TEXT NOT NULL,
                owner_name TEXT NOT NULL,
                area TEXT NOT NULL,
                phone TEXT NOT NULL,
                sync_status TEXT NOT NULL,
                sync_error TEXT,
                created_at TEXT NOT NULL,
                route_name TEXT NOT NULL DEFAULT ''
            )
            """.trimIndent(),
        )
        db.execSQL("CREATE INDEX idx_customers_officer ON customers(officer_id, shop_name)")
        db.execSQL(
            """
            CREATE TABLE local_sales (
                id TEXT PRIMARY KEY,
                officer_id TEXT NOT NULL,
                customer_id TEXT NOT NULL,
                shop_name TEXT NOT NULL,
                shop_area TEXT NOT NULL,
                method TEXT NOT NULL,
                total_cents INTEGER NOT NULL,
                paid_cents INTEGER NOT NULL,
                receipt_ref TEXT NOT NULL,
                receipt_seq INTEGER NOT NULL,
                occurred_at TEXT NOT NULL,
                posted_at TEXT,
                sync_status TEXT NOT NULL,
                sync_error TEXT,
                print_count INTEGER NOT NULL DEFAULT 0,
                last_print_status TEXT,
                server_outstanding_cents INTEGER,
                is_transferred_recovery INTEGER NOT NULL DEFAULT 0,
                original_salesperson TEXT NOT NULL DEFAULT ''
            )
            """.trimIndent(),
        )
        db.execSQL("CREATE INDEX idx_sales_officer_time ON local_sales(officer_id, occurred_at DESC)")
        db.execSQL(
            """
            CREATE TABLE local_sale_lines (
                sale_id TEXT NOT NULL REFERENCES local_sales(id) ON DELETE CASCADE,
                sku TEXT NOT NULL,
                name TEXT NOT NULL,
                quantity INTEGER NOT NULL,
                price_cents INTEGER NOT NULL,
                PRIMARY KEY (sale_id, sku)
            )
            """.trimIndent(),
        )
        db.execSQL(
            """
            CREATE TABLE local_collections (
                id TEXT PRIMARY KEY,
                invoice_id TEXT NOT NULL,
                officer_id TEXT NOT NULL,
                receipt_ref TEXT NOT NULL,
                shop_name TEXT NOT NULL,
                amount_cents INTEGER NOT NULL,
                method TEXT NOT NULL,
                collected_at TEXT NOT NULL,
                sync_status TEXT NOT NULL,
                sync_error TEXT
            )
            """.trimIndent(),
        )
        db.execSQL("CREATE INDEX idx_collections_invoice ON local_collections(invoice_id)")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) {
            db.execSQL("ALTER TABLE local_sales ADD COLUMN server_outstanding_cents INTEGER")
            db.execSQL("ALTER TABLE local_sales ADD COLUMN is_transferred_recovery INTEGER NOT NULL DEFAULT 0")
            db.execSQL("ALTER TABLE local_sales ADD COLUMN original_salesperson TEXT NOT NULL DEFAULT ''")
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS local_collections (
                    id TEXT PRIMARY KEY,
                    invoice_id TEXT NOT NULL,
                    officer_id TEXT NOT NULL,
                    receipt_ref TEXT NOT NULL,
                    shop_name TEXT NOT NULL,
                    amount_cents INTEGER NOT NULL,
                    method TEXT NOT NULL,
                    collected_at TEXT NOT NULL,
                    sync_status TEXT NOT NULL,
                    sync_error TEXT
                )
                """.trimIndent(),
            )
            db.execSQL("CREATE INDEX IF NOT EXISTS idx_collections_invoice ON local_collections(invoice_id)")
        }
        if (oldVersion < 3) {
            runCatching {
                db.execSQL("ALTER TABLE customers ADD COLUMN customer_code TEXT NOT NULL DEFAULT ''")
            }
        }
        if (oldVersion < 4) {
            runCatching {
                db.execSQL("ALTER TABLE customers ADD COLUMN route_name TEXT NOT NULL DEFAULT ''")
            }
        }
    }

    @Synchronized
    fun getAvailableRoutes(): List<String> {
        val raw = getState(KEY_AVAILABLE_ROUTES) ?: return emptyList()
        return runCatching {
            val arr = org.json.JSONArray(raw)
            List(arr.length()) { arr.optString(it) }.filter { it.isNotBlank() }
        }.getOrDefault(emptyList())
    }

    @Synchronized
    fun getActiveRoute(): String? = getState(KEY_ACTIVE_ROUTE)

    @Synchronized
    fun setActiveRoute(route: String) {
        writableDatabase.let { db ->
            putStateInDb(db, KEY_ACTIVE_ROUTE, route.trim())
        }
    }

    private fun saveRoutesInDb(db: SQLiteDatabase, routes: List<String>) {
        if (routes.isEmpty()) return
        val arr = org.json.JSONArray()
        routes.forEach { arr.put(it) }
        putStateInDb(db, KEY_AVAILABLE_ROUTES, arr.toString())
    }

    @Synchronized
    fun getOrCreateDeviceId(): String {
        val existing = getState(KEY_DEVICE_ID)
        if (!existing.isNullOrBlank()) return existing
        val created = UUID.randomUUID().toString()
        setState(KEY_DEVICE_ID, created)
        return created
    }

    @Synchronized
    fun getVaultValue(key: String): String? = getState(key)

    @Synchronized
    fun setVaultValue(key: String, value: String?) {
        if (value == null) {
            writableDatabase.delete("active_state", "key = ?", arrayOf(key))
        } else {
            setState(key, value)
        }
    }

    @Synchronized
    fun getDebugApiUrlOverride(): String? = getState(KEY_DEBUG_API_URL)

    @Synchronized
    fun setDebugApiUrlOverride(url: String?) {
        if (url.isNullOrBlank()) {
            writableDatabase.delete("active_state", "key = ?", arrayOf(KEY_DEBUG_API_URL))
        } else {
            setState(KEY_DEBUG_API_URL, url.trim())
        }
    }

    @Synchronized
    fun getSavedPrinter(): SavedPrinter? {
        val address = getState(KEY_PRINTER_ADDRESS) ?: return null
        val name = getState(KEY_PRINTER_NAME) ?: "Saved printer"
        return loadPrinterProfile(name, address)
    }

    @Synchronized
    fun getPrinterProfile(name: String, address: String): SavedPrinter =
        loadPrinterProfile(name, address)

    private fun loadPrinterProfile(name: String, address: String): SavedPrinter {
        val perDeviceRaw = getState(printerProfileKey(address))
        if (!perDeviceRaw.isNullOrBlank()) {
            val parsed = runCatching { org.json.JSONObject(perDeviceRaw) }.getOrNull()
            if (parsed != null) {
                return SavedPrinter(
                    name = name,
                    address = address,
                    paperColumns = parsed.optInt("paperColumns", com.stockline.fieldsales.model.PaperWidth.guessForPrinterName(name).columns),
                    escPosStyled = parsed.optBoolean("escPosStyled", true),
                    autoCut = parsed.optBoolean("autoCut", false),
                    extraFeedLines = parsed.optInt("extraFeedLines", 3).coerceIn(1, 8),
                    transport = parsed.optString("transport", com.stockline.fieldsales.model.PrinterTransport.AUTO.key),
                )
            }
        }
        val sameSavedDevice = address.equals(getState(KEY_PRINTER_ADDRESS), ignoreCase = true)
        return SavedPrinter(
            name = name,
            address = address,
            paperColumns = (if (sameSavedDevice) getState(KEY_PRINTER_COLUMNS)?.toIntOrNull() else null)
                ?: com.stockline.fieldsales.model.PaperWidth.guessForPrinterName(name).columns,
            escPosStyled = if (sameSavedDevice) getState(KEY_PRINTER_STYLED)?.toBooleanStrictOrNull() ?: true else true,
            autoCut = if (sameSavedDevice) getState(KEY_PRINTER_AUTO_CUT)?.toBooleanStrictOrNull() ?: false else false,
            extraFeedLines = (if (sameSavedDevice) getState(KEY_PRINTER_FEED)?.toIntOrNull() else null)?.coerceIn(1, 8) ?: 3,
            transport = (if (sameSavedDevice) getState(KEY_PRINTER_TRANSPORT) else null)
                ?: com.stockline.fieldsales.model.PrinterTransport.AUTO.key,
        )
    }

    @Synchronized
    fun savePrinter(name: String, address: String) {
        val existing = loadPrinterProfile(name, address)
        savePrinterConfig(existing.copy(name = name, address = address))
    }

    @Synchronized
    fun savePrinterConfig(printer: SavedPrinter) {
        val json = org.json.JSONObject().apply {
            put("paperColumns", printer.paperColumns)
            put("escPosStyled", printer.escPosStyled)
            put("autoCut", printer.autoCut)
            put("extraFeedLines", printer.extraFeedLines.coerceIn(1, 8))
            put("transport", printer.transport)
        }.toString()
        inTransaction { db ->
            putStateInDb(db, KEY_PRINTER_NAME, printer.name)
            putStateInDb(db, KEY_PRINTER_ADDRESS, printer.address)
            putStateInDb(db, KEY_PRINTER_COLUMNS, printer.paperColumns.toString())
            putStateInDb(db, KEY_PRINTER_STYLED, printer.escPosStyled.toString())
            putStateInDb(db, KEY_PRINTER_AUTO_CUT, printer.autoCut.toString())
            putStateInDb(db, KEY_PRINTER_FEED, printer.extraFeedLines.coerceIn(1, 8).toString())
            putStateInDb(db, KEY_PRINTER_TRANSPORT, printer.transport)
            putStateInDb(db, printerProfileKey(printer.address), json)
        }
    }

    private fun printerProfileKey(address: String): String =
        "printer_profile_${address.uppercase()}"

    @Synchronized
    fun getCompanyProfile(): CompanyProfile = CompanyProfile(
        companyName = getState(KEY_COMPANY_NAME)?.takeIf { it.isNotBlank() } ?: "COSMO STOCK MANAGEMENT",
        address = getState(KEY_COMPANY_ADDRESS).orEmpty(),
        phone = getState(KEY_COMPANY_PHONE).orEmpty(),
    )

    private fun saveCompanyProfileInDb(db: SQLiteDatabase, profile: CompanyProfile) {
        putStateInDb(db, KEY_COMPANY_NAME, profile.companyName.ifBlank { "COSMO STOCK MANAGEMENT" })
        putStateInDb(db, KEY_COMPANY_ADDRESS, profile.address.trim())
        putStateInDb(db, KEY_COMPANY_PHONE, profile.phone.trim())
    }

    @Synchronized
    fun getActiveSession(): OfficerSession? {
        val officerId = getState(KEY_CURRENT_OFFICER_ID) ?: return null
        return getSessionByOfficer(officerId)
    }

    @Synchronized
    fun getSessionByOfficer(officerId: String): OfficerSession? {
        readableDatabase.rawQuery(
            """
            SELECT officer_id, username, display_name, token, expires_at, route, location_id,
                   location_name, device_id, device_code, next_receipt_seq, last_bootstrap_at,
                   last_sync_at, session_expired
            FROM officer_sessions WHERE officer_id = ?
            """.trimIndent(),
            arrayOf(officerId),
        ).use { cursor ->
            if (!cursor.moveToFirst()) return null
            return OfficerSession(
                officerId = cursor.getString(0),
                username = cursor.getString(1),
                displayName = cursor.getString(2),
                token = cursor.getString(3),
                expiresAt = cursor.getString(4),
                route = cursor.getString(5),
                locationId = if (cursor.isNull(6)) null else cursor.getString(6),
                locationName = cursor.getString(7),
                deviceId = cursor.getString(8),
                deviceCode = cursor.getString(9),
                nextReceiptSeq = cursor.getInt(10),
                lastBootstrapAt = if (cursor.isNull(11)) null else cursor.getString(11),
                lastSyncAt = if (cursor.isNull(12)) null else cursor.getString(12),
                sessionExpired = cursor.getInt(13) != 0,
            )
        }
    }

    @Synchronized
    fun saveBootstrap(payload: BootstrapPayload) {
        inTransaction { db ->
            val existingSeq = queryInt(
                db,
                "SELECT next_receipt_seq FROM officer_sessions WHERE officer_id = ?",
                arrayOf(payload.officerId),
            ) ?: 1
            val effectiveSeq = maxOf(existingSeq, payload.nextReceiptSeq)

            val sessionValues = ContentValues().apply {
                put("officer_id", payload.officerId)
                put("username", payload.username)
                put("display_name", payload.displayName)
                put("token", payload.token)
                put("expires_at", payload.expiresAt)
                put("route", payload.route)
                if (payload.locationId != null) put("location_id", payload.locationId) else putNull("location_id")
                put("location_name", payload.locationName)
                put("device_id", payload.deviceId)
                put("device_code", payload.deviceCode)
                put("next_receipt_seq", effectiveSeq)
                put("last_bootstrap_at", payload.serverTime)
                put("last_sync_at", payload.serverTime)
                put("session_expired", 0)
            }
            db.insertWithOnConflict("officer_sessions", null, sessionValues, SQLiteDatabase.CONFLICT_REPLACE)
            putStateInDb(db, KEY_CURRENT_OFFICER_ID, payload.officerId)

            replaceStockInDb(db, payload.officerId, payload.stock)
            mergeCustomersInDb(db, payload.officerId, payload.customers)
            mergeServerInvoicesInDb(db, payload.officerId, payload.recentInvoices)
            saveCompanyProfileInDb(db, payload.company)
            saveRoutesInDb(db, payload.routes)
            db.delete("active_state", "key = ?", arrayOf(KEY_ACTIVE_ROUTE))
        }
    }

    @Synchronized
    fun updateSessionToken(officerId: String, token: String, expiresAt: String) {
        inTransaction { db ->
            val values = ContentValues().apply {
                put("token", token)
                put("expires_at", expiresAt)
                put("session_expired", 0)
            }
            db.update("officer_sessions", values, "officer_id = ?", arrayOf(officerId))
            putStateInDb(db, KEY_CURRENT_OFFICER_ID, officerId)
        }
    }

    @Synchronized
    fun markSessionExpired(officerId: String, expired: Boolean) {
        val values = ContentValues().apply { put("session_expired", if (expired) 1 else 0) }
        writableDatabase.update("officer_sessions", values, "officer_id = ?", arrayOf(officerId))
    }

    @Synchronized
    fun clearActiveSession(officerId: String) {
        inTransaction { db ->
            val values = ContentValues().apply {
                put("token", "")
                put("session_expired", 1)
            }
            db.update("officer_sessions", values, "officer_id = ?", arrayOf(officerId))
            db.delete("active_state", "key = ?", arrayOf(KEY_CURRENT_OFFICER_ID))
            db.delete("active_state", "key = ?", arrayOf(KEY_ACTIVE_ROUTE))
        }
    }

    @Synchronized
    fun getStockForOfficer(officerId: String): List<StockItem> {
        val pendingBySku = getUnresolvedQuantitiesBySku(readableDatabase, officerId)
        val items = mutableListOf<StockItem>()
        readableDatabase.rawQuery(
            """
            SELECT sku, name, barcode, category, pack_size, server_available, price_cents
            FROM cached_products
            WHERE officer_id = ?
            ORDER BY lower(name), sku
            """.trimIndent(),
            arrayOf(officerId),
        ).use { cursor ->
            while (cursor.moveToNext()) {
                val sku = cursor.getString(0)
                items.add(
                    StockItem(
                        sku = sku,
                        name = cursor.getString(1),
                        barcode = if (cursor.isNull(2)) null else cursor.getString(2),
                        category = if (cursor.isNull(3)) null else cursor.getString(3),
                        packSize = cursor.getInt(4),
                        serverAvailable = cursor.getLong(5),
                        pendingReserved = pendingBySku[sku] ?: 0L,
                        priceCents = if (cursor.isNull(6)) null else cursor.getInt(6),
                    ),
                )
            }
        }
        return items
    }

    @Synchronized
    fun getCustomersForOfficer(officerId: String, query: String = ""): List<CustomerRecord> {
        val q = query.trim().lowercase()
        val all = mutableListOf<CustomerRecord>()
        readableDatabase.rawQuery(
            """
            SELECT id, officer_id, customer_code, shop_name, owner_name, area, phone, sync_status, sync_error, created_at, route_name
            FROM customers
            WHERE officer_id = ?
            ORDER BY CASE WHEN sync_status = 'PENDING' THEN 0 ELSE 1 END, lower(shop_name), created_at DESC
            """.trimIndent(),
            arrayOf(officerId),
        ).use { cursor ->
            while (cursor.moveToNext()) {
                val record = CustomerRecord(
                    id = cursor.getString(0),
                    officerId = cursor.getString(1),
                    customerCode = cursor.getString(2),
                    shopName = cursor.getString(3),
                    ownerName = cursor.getString(4),
                    area = cursor.getString(5),
                    phone = cursor.getString(6),
                    syncStatus = SyncStatus.fromStorage(cursor.getString(7)),
                    syncError = if (cursor.isNull(8)) null else cursor.getString(8),
                    createdAt = cursor.getString(9),
                    routeName = cursor.getString(10),
                )
                if (q.isEmpty() ||
                    record.customerCode.lowercase().contains(q) ||
                    record.shopName.lowercase().contains(q) ||
                    record.ownerName.lowercase().contains(q) ||
                    record.area.lowercase().contains(q) ||
                    record.phone.filter(Char::isDigit).contains(q.filter(Char::isDigit).ifEmpty { q })
                ) {
                    all.add(record)
                }
            }
        }
        return all.sortedWith(CustomerRecord.CODE_ORDER)
    }

    @Synchronized
    fun saveCustomerOffline(
        officerId: String,
        id: String,
        shopName: String,
        ownerName: String,
        area: String,
        phone: String,
        customerCode: String = "",
        routeName: String = "",
    ): CustomerRecord {
        val cleanCode = customerCode.trim().take(40)
        val cleanRouteName = routeName.trim().take(100)
        val cleanShop = shopName.trim().take(100)
        val cleanOwner = ownerName.trim().take(100)
        val cleanArea = area.trim().take(100)
        val cleanPhone = phone.trim().take(100)
        if (cleanShop.isEmpty() || !CustomerValidator.isValidPhone(cleanPhone)) {
            throw LocalSaleValidationException("Enter a valid shop name and 7–15 digit phone number.")
        }
        val now = Instant.now().toString()
        inTransaction { db ->
            val values = ContentValues().apply {
                put("id", id)
                put("officer_id", officerId)
                put("customer_code", cleanCode)
                put("shop_name", cleanShop)
                put("owner_name", cleanOwner)
                put("area", cleanArea)
                put("phone", cleanPhone)
                put("sync_status", SyncStatus.PENDING.name)
                putNull("sync_error")
                put("created_at", now)
                put("route_name", cleanRouteName)
            }
            db.insertWithOnConflict("customers", null, values, SQLiteDatabase.CONFLICT_IGNORE)
        }
        return CustomerRecord(
            id = id,
            officerId = officerId,
            customerCode = cleanCode,
            shopName = cleanShop,
            ownerName = cleanOwner,
            area = cleanArea,
            phone = cleanPhone,
            syncStatus = SyncStatus.PENDING,
            syncError = null,
            createdAt = now,
            routeName = cleanRouteName,
        )
    }

    @Synchronized
    fun confirmSaleOffline(
        officerId: String,
        saleId: String,
        customerId: String,
        method: PaymentMethod,
        paidCents: Long,
        requestedLines: List<Pair<String, Int>>,
    ): LocalSaleRecord {
        if (requestedLines.isEmpty() || requestedLines.size > 50) {
            throw LocalSaleValidationException("Select between 1 and 50 products.")
        }
        var created: LocalSaleRecord? = null
        inTransaction { db ->
            getSaleByIdInDb(db, saleId)?.let { existing ->
                created = existing
                return@inTransaction
            }

            val session = getSessionByOfficerInDb(db, officerId)
                ?: throw LocalSaleValidationException("Officer session missing. Sign in online first.")
            if (session.locationId.isNullOrBlank()) {
                throw LocalSaleValidationException("No van/stock location assigned to this officer.")
            }

            val customer = getCustomerByIdInDb(db, customerId, officerId)
                ?: throw LocalSaleValidationException("Selected customer is missing.")

            val pendingBySku = getUnresolvedQuantitiesBySku(db, officerId)
            val resolvedLines = mutableListOf<SaleLineRecord>()
            var totalCents = 0L

            for ((sku, qty) in requestedLines.sortedBy { it.first }) {
                if (qty <= 0) throw LocalSaleValidationException("Quantity must be greater than zero.")
                val product = getProductInDb(db, officerId, sku)
                    ?: throw LocalSaleValidationException("Product $sku is not in your assigned stock.")
                val price = product.priceCents
                    ?: throw LocalSaleValidationException("${product.name} does not have a selling price.")
                val available = (product.serverAvailable - (pendingBySku[sku] ?: 0L)).coerceAtLeast(0L)
                if (qty.toLong() > available) {
                    throw LocalSaleValidationException("Insufficient stock for ${product.name} ($available available).")
                }
                val lineTotal = qty.toLong() * price.toLong()
                if (lineTotal > MoneyFormat.MONEY_LIMIT_CENTS || totalCents > MoneyFormat.MONEY_LIMIT_CENTS - lineTotal) {
                    throw LocalSaleValidationException("Sale total exceeds the supported limit.")
                }
                totalCents += lineTotal
                resolvedLines.add(SaleLineRecord(sku = sku, name = product.name, quantity = qty, priceCents = price))
            }

            if (paidCents < 0 || paidCents > totalCents || (method == PaymentMethod.CASH && paidCents != totalCents)) {
                throw LocalSaleValidationException("Payment amount does not match the sale total.")
            }

            val receiptSeq = session.nextReceiptSeq
            val receiptRef = ReceiptFormatter.formatReceiptNumber(session.deviceCode, receiptSeq)
            val occurredAt = Instant.now().toString()

            val seqValues = ContentValues().apply { put("next_receipt_seq", receiptSeq + 1) }
            db.update("officer_sessions", seqValues, "officer_id = ?", arrayOf(officerId))

            val saleValues = ContentValues().apply {
                put("id", saleId)
                put("officer_id", officerId)
                put("customer_id", customer.id)
                put("shop_name", customer.shopName)
                put("shop_area", customer.area)
                put("method", method.wireValue)
                put("total_cents", totalCents)
                put("paid_cents", paidCents)
                put("receipt_ref", receiptRef)
                put("receipt_seq", receiptSeq)
                put("occurred_at", occurredAt)
                putNull("posted_at")
                put("sync_status", SyncStatus.PENDING.name)
                putNull("sync_error")
                put("print_count", 0)
                putNull("last_print_status")
            }
            db.insertOrThrow("local_sales", null, saleValues)

            for (line in resolvedLines) {
                val lineValues = ContentValues().apply {
                    put("sale_id", saleId)
                    put("sku", line.sku)
                    put("name", line.name)
                    put("quantity", line.quantity)
                    put("price_cents", line.priceCents)
                }
                db.insertOrThrow("local_sale_lines", null, lineValues)
            }

            created = LocalSaleRecord(
                id = saleId,
                officerId = officerId,
                customerId = customer.id,
                shopName = customer.shopName,
                shopArea = customer.area,
                method = method,
                totalCents = totalCents,
                paidCents = paidCents,
                receiptRef = receiptRef,
                receiptSeq = receiptSeq,
                occurredAt = occurredAt,
                postedAt = null,
                syncStatus = SyncStatus.PENDING,
                syncError = null,
                printCount = 0,
                lastPrintStatus = null,
                lines = resolvedLines,
            )
        }
        return created!!
    }

    @Synchronized
    fun recordPrintAttempt(saleId: String, statusText: String, succeeded: Boolean) {
        inTransaction { db ->
            val currentCount = queryInt(db, "SELECT print_count FROM local_sales WHERE id = ?", arrayOf(saleId)) ?: 0
            val values = ContentValues().apply {
                put("print_count", if (succeeded) currentCount + 1 else currentCount)
                put("last_print_status", statusText)
            }
            db.update("local_sales", values, "id = ?", arrayOf(saleId))
        }
    }

    @Synchronized
    fun recordCreditCollectionOffline(
        officerId: String,
        collectionId: String,
        invoiceId: String,
        amountCents: Long,
        method: CollectionMethod,
        collectedAtIso: String = Instant.now().toString(),
    ): LocalCollectionRecord {
        if (amountCents <= 0L) {
            throw LocalSaleValidationException("Enter a valid collection amount greater than zero.")
        }
        var created: LocalCollectionRecord? = null
        inTransaction { db ->
            getCollectionByIdInDb(db, collectionId)?.let { existing ->
                created = existing
                return@inTransaction
            }
            val sale = getSaleByIdInDb(db, invoiceId)
                ?: throw LocalSaleValidationException("Invoice not found.")
            if (sale.officerId != officerId) {
                throw LocalSaleValidationException("This invoice belongs to another officer.")
            }
            if (sale.method != PaymentMethod.CREDIT) {
                throw LocalSaleValidationException("Only credit invoices accept balance collections.")
            }
            if (amountCents > sale.outstandingCents) {
                throw LocalSaleValidationException("Amount exceeds remaining credit balance (${MoneyFormat.formatLkr(sale.outstandingCents)}).")
            }

            val collectedAt = collectedAtIso
            val values = ContentValues().apply {
                put("id", collectionId)
                put("invoice_id", invoiceId)
                put("officer_id", officerId)
                put("receipt_ref", sale.receiptRef)
                put("shop_name", sale.shopName)
                put("amount_cents", amountCents)
                put("method", method.wireValue)
                put("collected_at", collectedAt)
                put("sync_status", SyncStatus.PENDING.name)
                putNull("sync_error")
            }
            db.insertOrThrow("local_collections", null, values)

            created = LocalCollectionRecord(
                id = collectionId,
                invoiceId = invoiceId,
                officerId = officerId,
                receiptRef = sale.receiptRef,
                shopName = sale.shopName,
                amountCents = amountCents,
                method = method,
                collectedAt = collectedAt,
                syncStatus = SyncStatus.PENDING,
                syncError = null,
            )
        }
        return created!!
    }

    @Synchronized
    fun getSalesForOfficer(officerId: String): List<LocalSaleRecord> {
        val pendingByInvoice = getPendingCollectionSumsByInvoice(readableDatabase, officerId)
        val result = mutableListOf<LocalSaleRecord>()
        readableDatabase.rawQuery(
            """
            SELECT id, officer_id, customer_id, shop_name, shop_area, method, total_cents, paid_cents,
                   receipt_ref, receipt_seq, occurred_at, posted_at, sync_status, sync_error,
                   print_count, last_print_status, server_outstanding_cents, is_transferred_recovery,
                   original_salesperson
            FROM local_sales
            WHERE officer_id = ?
            ORDER BY occurred_at DESC, receipt_seq DESC
            """.trimIndent(),
            arrayOf(officerId),
        ).use { cursor ->
            while (cursor.moveToNext()) {
                val id = cursor.getString(0)
                result.add(
                    LocalSaleRecord(
                        id = id,
                        officerId = cursor.getString(1),
                        customerId = cursor.getString(2),
                        shopName = cursor.getString(3),
                        shopArea = cursor.getString(4),
                        method = PaymentMethod.fromWire(cursor.getString(5)),
                        totalCents = cursor.getLong(6),
                        paidCents = cursor.getLong(7),
                        receiptRef = cursor.getString(8),
                        receiptSeq = cursor.getInt(9),
                        occurredAt = cursor.getString(10),
                        postedAt = if (cursor.isNull(11)) null else cursor.getString(11),
                        syncStatus = SyncStatus.fromStorage(cursor.getString(12)),
                        syncError = if (cursor.isNull(13)) null else cursor.getString(13),
                        printCount = cursor.getInt(14),
                        lastPrintStatus = if (cursor.isNull(15)) null else cursor.getString(15),
                        lines = loadSaleLines(readableDatabase, id),
                        pendingCollectionCents = pendingByInvoice[id] ?: 0L,
                        serverOutstandingCents = if (cursor.isNull(16)) null else cursor.getLong(16),
                        isTransferredRecovery = cursor.getInt(17) != 0,
                        originalSalesperson = cursor.getString(18),
                    ),
                )
            }
        }
        return result
    }

    @Synchronized
    fun getCollectionsForOfficer(officerId: String): List<LocalCollectionRecord> {
        val result = mutableListOf<LocalCollectionRecord>()
        readableDatabase.rawQuery(
            """
            SELECT id, invoice_id, officer_id, receipt_ref, shop_name, amount_cents, method,
                   collected_at, sync_status, sync_error
            FROM local_collections
            WHERE officer_id = ?
            ORDER BY collected_at DESC
            """.trimIndent(),
            arrayOf(officerId),
        ).use { cursor ->
            while (cursor.moveToNext()) {
                result.add(
                    LocalCollectionRecord(
                        id = cursor.getString(0),
                        invoiceId = cursor.getString(1),
                        officerId = cursor.getString(2),
                        receiptRef = cursor.getString(3),
                        shopName = cursor.getString(4),
                        amountCents = cursor.getLong(5),
                        method = CollectionMethod.fromWire(cursor.getString(6)),
                        collectedAt = cursor.getString(7),
                        syncStatus = SyncStatus.fromStorage(cursor.getString(8)),
                        syncError = if (cursor.isNull(9)) null else cursor.getString(9),
                    ),
                )
            }
        }
        return result
    }

    @Synchronized
    fun getPendingCollections(officerId: String): List<LocalCollectionRecord> =
        getCollectionsForOfficer(officerId).filter { it.syncStatus == SyncStatus.PENDING }.sortedBy { it.collectedAt }

    @Synchronized
    fun retryConflictCollection(collectionId: String) {
        val values = ContentValues().apply {
            put("sync_status", SyncStatus.PENDING.name)
            putNull("sync_error")
        }
        writableDatabase.update("local_collections", values, "id = ?", arrayOf(collectionId))
    }

    @Synchronized
    fun getSaleById(saleId: String): LocalSaleRecord? = getSaleByIdInDb(readableDatabase, saleId)

    @Synchronized
    fun getPendingCustomers(officerId: String): List<CustomerRecord> =
        getCustomersForOfficer(officerId).filter { it.syncStatus == SyncStatus.PENDING }

    @Synchronized
    fun getPendingSales(officerId: String): List<LocalSaleRecord> =
        getSalesForOfficer(officerId).filter { it.syncStatus == SyncStatus.PENDING }.sortedBy { it.receiptSeq }

    @Synchronized
    fun retryConflictSale(saleId: String) {
        val values = ContentValues().apply {
            put("sync_status", SyncStatus.PENDING.name)
            putNull("sync_error")
        }
        writableDatabase.update("local_sales", values, "id = ?", arrayOf(saleId))
    }

    @Synchronized
    fun getSyncSummary(officerId: String): SyncSummary {
        val session = getSessionByOfficer(officerId)
        val db = readableDatabase
        val pendingCustomers = queryInt(
            db,
            "SELECT count(*) FROM customers WHERE officer_id = ? AND sync_status = 'PENDING'",
            arrayOf(officerId),
        ) ?: 0
        val pendingSales = queryInt(
            db,
            "SELECT count(*) FROM local_sales WHERE officer_id = ? AND sync_status = 'PENDING'",
            arrayOf(officerId),
        ) ?: 0
        val pendingCollections = queryInt(
            db,
            "SELECT count(*) FROM local_collections WHERE officer_id = ? AND sync_status = 'PENDING'",
            arrayOf(officerId),
        ) ?: 0
        val needsReview = (queryInt(
            db,
            "SELECT count(*) FROM local_sales WHERE officer_id = ? AND sync_status = 'NEEDS_REVIEW'",
            arrayOf(officerId),
        ) ?: 0) + (queryInt(
            db,
            "SELECT count(*) FROM customers WHERE officer_id = ? AND sync_status = 'NEEDS_REVIEW'",
            arrayOf(officerId),
        ) ?: 0) + (queryInt(
            db,
            "SELECT count(*) FROM local_collections WHERE officer_id = ? AND sync_status = 'NEEDS_REVIEW'",
            arrayOf(officerId),
        ) ?: 0)
        val syncedSales = queryInt(
            db,
            "SELECT count(*) FROM local_sales WHERE officer_id = ? AND sync_status = 'SYNCED'",
            arrayOf(officerId),
        ) ?: 0
        return SyncSummary(
            pendingCustomers = pendingCustomers,
            pendingSales = pendingSales,
            pendingCollections = pendingCollections,
            needsReviewCount = needsReview,
            syncedSalesCount = syncedSales,
            lastSyncAt = session?.lastSyncAt,
            sessionExpired = session?.sessionExpired ?: false,
        )
    }

    @Synchronized
    fun applySyncResult(officerId: String, payload: SyncResponsePayload) {
        inTransaction { db ->
            if (!payload.updatedRoute.isNullOrBlank()) {
                val routeValues = ContentValues().apply { put("route", payload.updatedRoute) }
                db.update("officer_sessions", routeValues, "officer_id = ?", arrayOf(officerId))
            }
            payload.company?.let { saveCompanyProfileInDb(db, it) }
            saveRoutesInDb(db, payload.routes)
            for (result in payload.customerResults) {
                val values = ContentValues().apply {
                    if (result.synced) {
                        put("sync_status", SyncStatus.SYNCED.name)
                        putNull("sync_error")
                    } else {
                        put("sync_status", SyncStatus.NEEDS_REVIEW.name)
                        put("sync_error", result.reason ?: "Sync conflict.")
                    }
                }
                db.update("customers", values, "id = ? AND officer_id = ?", arrayOf(result.id, officerId))
            }

            for (result in payload.saleResults) {
                val values = ContentValues().apply {
                    if (result.synced) {
                        put("sync_status", SyncStatus.SYNCED.name)
                        putNull("sync_error")
                        if (result.postedAt != null) put("posted_at", result.postedAt)
                    } else {
                        put("sync_status", SyncStatus.NEEDS_REVIEW.name)
                        put("sync_error", result.reason ?: "Sync conflict.")
                    }
                }
                db.update("local_sales", values, "id = ? AND officer_id = ?", arrayOf(result.id, officerId))
            }

            for (result in payload.collectionResults) {
                val values = ContentValues().apply {
                    if (result.synced) {
                        put("sync_status", SyncStatus.SYNCED.name)
                        putNull("sync_error")
                    } else {
                        put("sync_status", SyncStatus.NEEDS_REVIEW.name)
                        put("sync_error", result.reason ?: "Collection conflict.")
                    }
                }
                db.update("local_collections", values, "id = ? AND officer_id = ?", arrayOf(result.id, officerId))
            }

            replaceStockInDb(db, officerId, payload.stock)
            mergeCustomersInDb(db, officerId, payload.customers)
            mergeServerInvoicesInDb(db, officerId, payload.recentInvoices)

            val existingSeq = queryInt(
                db,
                "SELECT next_receipt_seq FROM officer_sessions WHERE officer_id = ?",
                arrayOf(officerId),
            ) ?: 1
            val sessionValues = ContentValues().apply {
                put("next_receipt_seq", maxOf(existingSeq, payload.nextReceiptSeq))
                put("last_sync_at", payload.serverTime)
                put("session_expired", 0)
            }
            db.update("officer_sessions", sessionValues, "officer_id = ?", arrayOf(officerId))
        }
    }

    private fun replaceStockInDb(db: SQLiteDatabase, officerId: String, stock: List<StockItem>) {
        db.delete("cached_products", "officer_id = ?", arrayOf(officerId))
        for (item in stock) {
            val values = ContentValues().apply {
                put("officer_id", officerId)
                put("sku", item.sku)
                put("name", item.name)
                if (item.barcode != null) put("barcode", item.barcode) else putNull("barcode")
                if (item.category != null) put("category", item.category) else putNull("category")
                put("pack_size", item.packSize)
                put("server_available", item.serverAvailable)
                if (item.priceCents != null) put("price_cents", item.priceCents) else putNull("price_cents")
            }
            db.insertWithOnConflict("cached_products", null, values, SQLiteDatabase.CONFLICT_REPLACE)
        }
    }

    private fun mergeCustomersInDb(db: SQLiteDatabase, officerId: String, serverCustomers: List<CustomerRecord>) {
        val serverIds = serverCustomers.map { it.id }.toSet()
        db.rawQuery(
            "SELECT id FROM customers WHERE officer_id = ? AND sync_status = ?",
            arrayOf(officerId, SyncStatus.SYNCED.name),
        ).use { cursor ->
            while (cursor.moveToNext()) {
                val localId = cursor.getString(0)
                if (localId !in serverIds) {
                    db.delete("customers", "id = ?", arrayOf(localId))
                }
            }
        }
        for (customer in serverCustomers) {
            val localStatus = queryString(
                db,
                "SELECT sync_status FROM customers WHERE id = ?",
                arrayOf(customer.id),
            )
            if (localStatus != null && localStatus != SyncStatus.SYNCED.name) {
                continue
            }
            val existingCode = queryString(
                db,
                "SELECT customer_code FROM customers WHERE id = ?",
                arrayOf(customer.id),
            )
            val values = ContentValues().apply {
                put("id", customer.id)
                put("officer_id", officerId)
                put("customer_code", customer.customerCode.ifBlank { existingCode.orEmpty() })
                put("shop_name", customer.shopName)
                put("owner_name", customer.ownerName)
                put("area", customer.area)
                put("phone", customer.phone)
                put("sync_status", SyncStatus.SYNCED.name)
                putNull("sync_error")
                put("created_at", customer.createdAt)
                put("route_name", customer.routeName)
            }
            db.insertWithOnConflict("customers", null, values, SQLiteDatabase.CONFLICT_REPLACE)
        }
    }

    private fun mergeServerInvoicesInDb(db: SQLiteDatabase, officerId: String, serverInvoices: List<LocalSaleRecord>) {
        val serverIds = serverInvoices.map { it.id }.toSet()
        for (invoice in serverInvoices) {
            val existingStatus = queryString(
                db,
                "SELECT sync_status FROM local_sales WHERE id = ?",
                arrayOf(invoice.id),
            )
            if (existingStatus != null) {
                val patch = ContentValues().apply {
                    if (existingStatus == SyncStatus.PENDING.name && invoice.syncStatus == SyncStatus.SYNCED) {
                        put("sync_status", SyncStatus.SYNCED.name)
                        putNull("sync_error")
                    }
                    put("paid_cents", invoice.paidCents)
                    if (invoice.serverOutstandingCents != null) {
                        put("server_outstanding_cents", invoice.serverOutstandingCents)
                    }
                    put("is_transferred_recovery", if (invoice.isTransferredRecovery) 1 else 0)
                    put("original_salesperson", invoice.originalSalesperson)
                    if (invoice.postedAt != null) put("posted_at", invoice.postedAt)
                }
                db.update("local_sales", patch, "id = ?", arrayOf(invoice.id))
                continue
            }

            val values = ContentValues().apply {
                put("id", invoice.id)
                put("officer_id", officerId)
                put("customer_id", invoice.customerId)
                put("shop_name", invoice.shopName)
                put("shop_area", invoice.shopArea)
                put("method", invoice.method.wireValue)
                put("total_cents", invoice.totalCents)
                put("paid_cents", invoice.paidCents)
                put("receipt_ref", invoice.receiptRef)
                put("receipt_seq", invoice.receiptSeq)
                put("occurred_at", invoice.occurredAt)
                if (invoice.postedAt != null) put("posted_at", invoice.postedAt) else putNull("posted_at")
                put("sync_status", SyncStatus.SYNCED.name)
                putNull("sync_error")
                put("print_count", 0)
                putNull("last_print_status")
                if (invoice.serverOutstandingCents != null) {
                    put("server_outstanding_cents", invoice.serverOutstandingCents)
                } else {
                    putNull("server_outstanding_cents")
                }
                put("is_transferred_recovery", if (invoice.isTransferredRecovery) 1 else 0)
                put("original_salesperson", invoice.originalSalesperson)
            }
            db.insertWithOnConflict("local_sales", null, values, SQLiteDatabase.CONFLICT_IGNORE)
            for (line in invoice.lines) {
                val lineValues = ContentValues().apply {
                    put("sale_id", invoice.id)
                    put("sku", line.sku)
                    put("name", line.name)
                    put("quantity", line.quantity)
                    put("price_cents", line.priceCents)
                }
                db.insertWithOnConflict("local_sale_lines", null, lineValues, SQLiteDatabase.CONFLICT_IGNORE)
            }
            for (payment in invoice.payments) {
                val colValues = ContentValues().apply {
                    put("id", payment.id)
                    put("invoice_id", invoice.id)
                    put("officer_id", officerId)
                    put("receipt_ref", invoice.receiptRef)
                    put("shop_name", invoice.shopName)
                    put("amount_cents", payment.amountCents)
                    put("method", payment.method.wireValue)
                    put("collected_at", payment.collectedAt)
                    put("sync_status", SyncStatus.SYNCED.name)
                    putNull("sync_error")
                }
                db.insertWithOnConflict("local_collections", null, colValues, SQLiteDatabase.CONFLICT_REPLACE)
            }
        }

        // Remove transferred-away recovery invoices that are no longer assigned to this officer.
        db.rawQuery(
            """
            SELECT id FROM local_sales
            WHERE officer_id = ? AND sync_status = 'SYNCED' AND is_transferred_recovery = 1
              AND id NOT IN (SELECT invoice_id FROM local_collections WHERE sync_status IN ('PENDING', 'NEEDS_REVIEW'))
            """.trimIndent(),
            arrayOf(officerId),
        ).use { cursor ->
            while (cursor.moveToNext()) {
                val id = cursor.getString(0)
                if (id !in serverIds) {
                    db.delete("local_sales", "id = ?", arrayOf(id))
                }
            }
        }
    }

    private fun getUnresolvedQuantitiesBySku(db: SQLiteDatabase, officerId: String): Map<String, Long> {
        val map = mutableMapOf<String, Long>()
        db.rawQuery(
            """
            SELECT l.sku, COALESCE(sum(l.quantity), 0)
            FROM local_sale_lines l
            JOIN local_sales s ON s.id = l.sale_id
            WHERE s.officer_id = ? AND s.sync_status IN ('PENDING', 'NEEDS_REVIEW')
            GROUP BY l.sku
            """.trimIndent(),
            arrayOf(officerId),
        ).use { cursor ->
            while (cursor.moveToNext()) {
                map[cursor.getString(0)] = cursor.getLong(1)
            }
        }
        return map
    }

    private fun getSessionByOfficerInDb(db: SQLiteDatabase, officerId: String): OfficerSession? {
        db.rawQuery(
            """
            SELECT officer_id, username, display_name, token, expires_at, route, location_id,
                   location_name, device_id, device_code, next_receipt_seq, last_bootstrap_at,
                   last_sync_at, session_expired
            FROM officer_sessions WHERE officer_id = ?
            """.trimIndent(),
            arrayOf(officerId),
        ).use { cursor ->
            if (!cursor.moveToFirst()) return null
            return OfficerSession(
                officerId = cursor.getString(0),
                username = cursor.getString(1),
                displayName = cursor.getString(2),
                token = cursor.getString(3),
                expiresAt = cursor.getString(4),
                route = cursor.getString(5),
                locationId = if (cursor.isNull(6)) null else cursor.getString(6),
                locationName = cursor.getString(7),
                deviceId = cursor.getString(8),
                deviceCode = cursor.getString(9),
                nextReceiptSeq = cursor.getInt(10),
                lastBootstrapAt = if (cursor.isNull(11)) null else cursor.getString(11),
                lastSyncAt = if (cursor.isNull(12)) null else cursor.getString(12),
                sessionExpired = cursor.getInt(13) != 0,
            )
        }
    }

    private fun getCustomerByIdInDb(db: SQLiteDatabase, customerId: String, officerId: String): CustomerRecord? {
        db.rawQuery(
            """
            SELECT id, officer_id, customer_code, shop_name, owner_name, area, phone, sync_status, sync_error, created_at, route_name
            FROM customers WHERE id = ? AND officer_id = ?
            """.trimIndent(),
            arrayOf(customerId, officerId),
        ).use { cursor ->
            if (!cursor.moveToFirst()) return null
            return CustomerRecord(
                id = cursor.getString(0),
                officerId = cursor.getString(1),
                customerCode = cursor.getString(2),
                shopName = cursor.getString(3),
                ownerName = cursor.getString(4),
                area = cursor.getString(5),
                phone = cursor.getString(6),
                syncStatus = SyncStatus.fromStorage(cursor.getString(7)),
                syncError = if (cursor.isNull(8)) null else cursor.getString(8),
                createdAt = cursor.getString(9),
                routeName = cursor.getString(10),
            )
        }
    }

    private fun getProductInDb(db: SQLiteDatabase, officerId: String, sku: String): StockItem? {
        db.rawQuery(
            """
            SELECT sku, name, barcode, category, pack_size, server_available, price_cents
            FROM cached_products WHERE officer_id = ? AND sku = ?
            """.trimIndent(),
            arrayOf(officerId, sku),
        ).use { cursor ->
            if (!cursor.moveToFirst()) return null
            return StockItem(
                sku = cursor.getString(0),
                name = cursor.getString(1),
                barcode = if (cursor.isNull(2)) null else cursor.getString(2),
                category = if (cursor.isNull(3)) null else cursor.getString(3),
                packSize = cursor.getInt(4),
                serverAvailable = cursor.getLong(5),
                pendingReserved = 0L,
                priceCents = if (cursor.isNull(6)) null else cursor.getInt(6),
            )
        }
    }

    private fun getSaleByIdInDb(db: SQLiteDatabase, saleId: String): LocalSaleRecord? {
        db.rawQuery(
            """
            SELECT id, officer_id, customer_id, shop_name, shop_area, method, total_cents, paid_cents,
                   receipt_ref, receipt_seq, occurred_at, posted_at, sync_status, sync_error,
                   print_count, last_print_status, server_outstanding_cents, is_transferred_recovery,
                   original_salesperson
            FROM local_sales WHERE id = ?
            """.trimIndent(),
            arrayOf(saleId),
        ).use { cursor ->
            if (!cursor.moveToFirst()) return null
            val officerId = cursor.getString(1)
            val pendingSum = getPendingCollectionSumsByInvoice(db, officerId)[saleId] ?: 0L
            return LocalSaleRecord(
                id = cursor.getString(0),
                officerId = officerId,
                customerId = cursor.getString(2),
                shopName = cursor.getString(3),
                shopArea = cursor.getString(4),
                method = PaymentMethod.fromWire(cursor.getString(5)),
                totalCents = cursor.getLong(6),
                paidCents = cursor.getLong(7),
                receiptRef = cursor.getString(8),
                receiptSeq = cursor.getInt(9),
                occurredAt = cursor.getString(10),
                postedAt = if (cursor.isNull(11)) null else cursor.getString(11),
                syncStatus = SyncStatus.fromStorage(cursor.getString(12)),
                syncError = if (cursor.isNull(13)) null else cursor.getString(13),
                printCount = cursor.getInt(14),
                lastPrintStatus = if (cursor.isNull(15)) null else cursor.getString(15),
                lines = loadSaleLines(db, saleId),
                pendingCollectionCents = pendingSum,
                serverOutstandingCents = if (cursor.isNull(16)) null else cursor.getLong(16),
                isTransferredRecovery = cursor.getInt(17) != 0,
                originalSalesperson = cursor.getString(18),
            )
        }
    }

    private fun getCollectionByIdInDb(db: SQLiteDatabase, collectionId: String): LocalCollectionRecord? {
        db.rawQuery(
            """
            SELECT id, invoice_id, officer_id, receipt_ref, shop_name, amount_cents, method,
                   collected_at, sync_status, sync_error
            FROM local_collections WHERE id = ?
            """.trimIndent(),
            arrayOf(collectionId),
        ).use { cursor ->
            if (!cursor.moveToFirst()) return null
            return LocalCollectionRecord(
                id = cursor.getString(0),
                invoiceId = cursor.getString(1),
                officerId = cursor.getString(2),
                receiptRef = cursor.getString(3),
                shopName = cursor.getString(4),
                amountCents = cursor.getLong(5),
                method = CollectionMethod.fromWire(cursor.getString(6)),
                collectedAt = cursor.getString(7),
                syncStatus = SyncStatus.fromStorage(cursor.getString(8)),
                syncError = if (cursor.isNull(9)) null else cursor.getString(9),
            )
        }
    }

    private fun getPendingCollectionSumsByInvoice(db: SQLiteDatabase, officerId: String): Map<String, Long> {
        val map = mutableMapOf<String, Long>()
        db.rawQuery(
            """
            SELECT invoice_id, COALESCE(sum(amount_cents), 0)
            FROM local_collections
            WHERE officer_id = ? AND sync_status IN ('PENDING', 'NEEDS_REVIEW')
            GROUP BY invoice_id
            """.trimIndent(),
            arrayOf(officerId),
        ).use { cursor ->
            while (cursor.moveToNext()) {
                map[cursor.getString(0)] = cursor.getLong(1)
            }
        }
        return map
    }

    private fun loadSaleLines(db: SQLiteDatabase, saleId: String): List<SaleLineRecord> {
        val lines = mutableListOf<SaleLineRecord>()
        db.rawQuery(
            "SELECT sku, name, quantity, price_cents FROM local_sale_lines WHERE sale_id = ? ORDER BY sku",
            arrayOf(saleId),
        ).use { cursor ->
            while (cursor.moveToNext()) {
                lines.add(
                    SaleLineRecord(
                        sku = cursor.getString(0),
                        name = cursor.getString(1),
                        quantity = cursor.getInt(2),
                        priceCents = cursor.getInt(3),
                    ),
                )
            }
        }
        return lines
    }

    private fun getState(key: String): String? =
        queryString(readableDatabase, "SELECT value FROM active_state WHERE key = ?", arrayOf(key))

    private fun setState(key: String, value: String) {
        putStateInDb(writableDatabase, key, value)
    }

    private fun putStateInDb(db: SQLiteDatabase, key: String, value: String) {
        val values = ContentValues().apply {
            put("key", key)
            put("value", value)
        }
        db.insertWithOnConflict("active_state", null, values, SQLiteDatabase.CONFLICT_REPLACE)
    }

    private fun queryInt(db: SQLiteDatabase, sql: String, args: Array<String>): Int? =
        db.rawQuery(sql, args).use { if (it.moveToFirst() && !it.isNull(0)) it.getInt(0) else null }

    private fun queryString(db: SQLiteDatabase, sql: String, args: Array<String>): String? =
        db.rawQuery(sql, args).use { if (it.moveToFirst() && !it.isNull(0)) it.getString(0) else null }

    private inline fun inTransaction(block: (SQLiteDatabase) -> Unit) {
        val db = writableDatabase
        db.beginTransactionNonExclusive()
        try {
            block(db)
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    companion object {
        private const val DB_NAME = "stockline_field_sales.db"
        private const val DB_VERSION = 4
        private const val KEY_CURRENT_OFFICER_ID = "current_officer_id"
        private const val KEY_AVAILABLE_ROUTES = "available_routes"
        private const val KEY_ACTIVE_ROUTE = "active_route"
        private const val KEY_DEVICE_ID = "device_id"
        private const val KEY_PRINTER_ADDRESS = "saved_printer_address"
        private const val KEY_PRINTER_NAME = "saved_printer_name"
        private const val KEY_PRINTER_COLUMNS = "saved_printer_columns"
        private const val KEY_PRINTER_STYLED = "saved_printer_styled"
        private const val KEY_PRINTER_AUTO_CUT = "saved_printer_auto_cut"
        private const val KEY_PRINTER_FEED = "saved_printer_feed"
        private const val KEY_PRINTER_TRANSPORT = "saved_printer_transport"
        private const val KEY_COMPANY_NAME = "company_name"
        private const val KEY_COMPANY_ADDRESS = "company_address"
        private const val KEY_COMPANY_PHONE = "company_phone"
        private const val KEY_DEBUG_API_URL = "debug_api_url"

        @Volatile
        private var instance: StocklineDatabase? = null

        fun getInstance(context: Context): StocklineDatabase =
            instance ?: synchronized(this) {
                instance ?: StocklineDatabase(context.applicationContext).also { instance = it }
            }
    }
}

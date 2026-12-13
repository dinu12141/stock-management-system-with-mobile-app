package com.stockline.fieldsales.model

import java.math.BigDecimal
import java.text.NumberFormat
import java.util.Locale

enum class SyncStatus {
    PENDING,
    SYNCED,
    NEEDS_REVIEW,
    ;

    companion object {
        fun fromStorage(value: String?): SyncStatus =
            entries.firstOrNull { it.name == value } ?: PENDING
    }
}

enum class PaymentMethod(val wireValue: String, val label: String) {
    CASH("cash", "Cash"),
    CREDIT("credit", "Credit"),
    ;

    companion object {
        fun fromWire(value: String?): PaymentMethod =
            if (value == "credit") CREDIT else CASH
    }
}

enum class CollectionMethod(val wireValue: String, val label: String) {
    CASH("cash", "Cash"),
    BANK("bank", "Bank transfer"),
    ;

    companion object {
        fun fromWire(value: String?): CollectionMethod =
            if (value == "bank") BANK else CASH
    }
}

data class OfficerSession(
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
    val lastBootstrapAt: String?,
    val lastSyncAt: String?,
    val sessionExpired: Boolean,
)

data class StockItem(
    val sku: String,
    val name: String,
    val barcode: String?,
    val category: String?,
    val packSize: Int,
    val serverAvailable: Long,
    val pendingReserved: Long,
    val priceCents: Int?,
) {
    val sellableQuantity: Long
        get() = (serverAvailable - pendingReserved).coerceAtLeast(0L)
}

data class CustomerRecord(
    val id: String,
    val officerId: String,
    val customerCode: String = "",
    val shopName: String,
    val ownerName: String,
    val area: String,
    val phone: String,
    val syncStatus: SyncStatus,
    val syncError: String?,
    val createdAt: String,
    val routeName: String = "",
) {
    companion object {
        val CODE_ORDER: Comparator<CustomerRecord> = Comparator { a, b ->
            val aCode = a.customerCode.trim()
            val bCode = b.customerCode.trim()
            val aHas = aCode.isNotEmpty()
            val bHas = bCode.isNotEmpty()
            if (aHas != bHas) return@Comparator if (aHas) -1 else 1
            val aNum = aCode.filter(Char::isDigit).toLongOrNull()
            val bNum = bCode.filter(Char::isDigit).toLongOrNull()
            if (aNum != null && bNum != null && aNum != bNum) {
                return@Comparator aNum.compareTo(bNum)
            }
            if (aNum != null && bNum == null) return@Comparator -1
            if (aNum == null && bNum != null) return@Comparator 1
            val codeCmp = aCode.lowercase().compareTo(bCode.lowercase())
            if (codeCmp != 0) return@Comparator codeCmp
            a.shopName.lowercase().compareTo(b.shopName.lowercase())
        }
    }
}

data class SaleLineRecord(
    val sku: String,
    val name: String,
    val quantity: Int,
    val priceCents: Int,
) {
    val lineTotalCents: Long
        get() = quantity.toLong() * priceCents.toLong()
}

data class LocalSaleRecord(
    val id: String,
    val officerId: String,
    val customerId: String,
    val shopName: String,
    val shopArea: String,
    val method: PaymentMethod,
    val totalCents: Long,
    val paidCents: Long,
    val receiptRef: String,
    val receiptSeq: Int,
    val occurredAt: String,
    val postedAt: String?,
    val syncStatus: SyncStatus,
    val syncError: String?,
    val printCount: Int,
    val lastPrintStatus: String?,
    val lines: List<SaleLineRecord>,
    val pendingCollectionCents: Long = 0L,
    val serverOutstandingCents: Long? = null,
    val isTransferredRecovery: Boolean = false,
    val originalSalesperson: String = "",
    val payments: List<LocalCollectionRecord> = emptyList(),
) {
    val effectivePaidCents: Long
        get() = paidCents + pendingCollectionCents

    val outstandingCents: Long
        get() = ((serverOutstandingCents ?: (totalCents - paidCents)) - pendingCollectionCents).coerceAtLeast(0L)
}

data class LocalCollectionRecord(
    val id: String,
    val invoiceId: String,
    val officerId: String,
    val receiptRef: String,
    val shopName: String,
    val amountCents: Long,
    val method: CollectionMethod,
    val collectedAt: String,
    val syncStatus: SyncStatus,
    val syncError: String?,
)

data class SyncSummary(
    val pendingCustomers: Int = 0,
    val pendingSales: Int = 0,
    val pendingCollections: Int = 0,
    val needsReviewCount: Int = 0,
    val syncedSalesCount: Int = 0,
    val lastSyncAt: String? = null,
    val sessionExpired: Boolean = false,
) {
    val totalPending: Int
        get() = pendingCustomers + pendingSales + pendingCollections
}

enum class PaperWidth(
    val columns: Int,
    val label: String,
    val summary: String,
) {
    MM_58(32, "58mm", "32 cols · 2\" pocket thermal"),
    MM_76(42, "76mm", "42 cols · 3\" compact / impact"),
    MM_80(48, "80mm", "48 cols · 3\" standard thermal"),
    MM_110(64, "110mm", "64 cols · 4\" wide mobile"),
    ;

    companion object {
        fun fromColumns(columns: Int): PaperWidth =
            entries.minByOrNull { kotlin.math.abs(it.columns - columns) } ?: MM_58

        fun guessForPrinterName(name: String): PaperWidth {
            val n = name.uppercase()
            return when {
                listOf("58", "2INCH", "2\"", "MPT-II", "MTP-II", "MTP-2", "POS58", "POS-58", "XP-58", "ZJ-58", "RPP02", "PT-210", "PT210", "GOOJPRT").any { n.contains(it) } -> MM_58
                listOf("110", "410", "ZQ5", "4INCH", "4\"", "R410", "SP40").any { n.contains(it) } -> MM_110
                listOf("80MM", "-80", " 80", "P80", "T300", "T88", "R310", "Q200", "N160", "TM-T", "TM-P8", "TSP").any { n.contains(it) } -> MM_80
                listOf("76", "U220", "SP7", "42COL").any { n.contains(it) } -> MM_76
                else -> MM_58
            }
        }
    }
}

enum class PrinterTransport(val key: String, val label: String) {
    AUTO("AUTO", "Auto (Classic + BLE)"),
    CLASSIC("CLASSIC", "Classic SPP"),
    BLE("BLE", "BLE GATT"),
    ;

    companion object {
        fun fromKey(key: String?): PrinterTransport =
            entries.firstOrNull { it.key.equals(key, ignoreCase = true) } ?: AUTO
    }
}

data class SavedPrinter(
    val name: String,
    val address: String,
    val paperColumns: Int = 32,
    val escPosStyled: Boolean = true,
    val autoCut: Boolean = false,
    val extraFeedLines: Int = 3,
    val transport: String = PrinterTransport.AUTO.key,
)

object MoneyFormat {
    const val MONEY_LIMIT_CENTS = 100_000_000_000_000L

    fun formatLkr(cents: Long): String {
        val number = NumberFormat.getNumberInstance(Locale.US).apply {
            minimumFractionDigits = 2
            maximumFractionDigits = 2
        }.format(cents / 100.0)
        return "LKR $number"
    }

    fun parseLkrToCents(input: String): Long? {
        val trimmed = input.trim()
        if (trimmed.isEmpty()) return 0L
        val decimal = trimmed.toBigDecimalOrNull() ?: return null
        if (decimal < BigDecimal.ZERO) return null
        return runCatching { decimal.movePointRight(2).longValueExact() }
            .getOrNull()
            ?.takeIf { it <= MONEY_LIMIT_CENTS }
    }
}

object CustomerValidator {
    private val allowedChars = Regex("^\\+?[0-9() .-]+$")
    private val digitsOnly = Regex("\\D")

    fun isValidPhone(phone: String): Boolean {
        val trimmed = phone.trim()
        if (trimmed.isEmpty() || trimmed.length > 100 || !allowedChars.matches(trimmed)) return false
        val digits = trimmed.replace(digitsOnly, "")
        return digits.length in 7..15
    }
}

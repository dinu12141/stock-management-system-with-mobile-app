package com.stockline.fieldsales.receipt

import com.stockline.fieldsales.model.CollectionMethod
import com.stockline.fieldsales.model.LocalCollectionRecord
import com.stockline.fieldsales.model.LocalSaleRecord
import com.stockline.fieldsales.model.MoneyFormat
import com.stockline.fieldsales.model.PaymentMethod
import com.stockline.fieldsales.model.SyncStatus
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

object ReceiptFormatter {
    private val colomboZone = ZoneId.of("Asia/Colombo")
    private val dateFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm").withZone(colomboZone)
    private val ctrlChars = Regex("[\\p{Cntrl}]")

    fun formatReceipt(
        sale: LocalSaleRecord,
        officerName: String,
        isReprint: Boolean = false,
    ): String = buildString {
        appendLine("COSMO STOCK MANAGEMENT")
        if (isReprint) {
            appendLine("*** COPY / REPRINT ***")
        }
        appendLine(cleanLine(sale.receiptRef))
        appendLine("Date: ${formatTimestamp(sale.occurredAt)}")
        appendLine("Officer: ${cleanLine(officerName, 23)}")
        appendLine("Shop: ${cleanLine(sale.shopName, 26)}")
        if (sale.shopArea.isNotBlank()) {
            appendLine("Area: ${cleanLine(sale.shopArea, 26)}")
        }
        appendLine("--------------------------------")
        for (line in sale.lines) {
            appendLine(cleanLine(line.name))
            val qtyPrice = "${line.quantity} x ${MoneyFormat.formatLkr(line.priceCents.toLong())}"
            val lineTotal = MoneyFormat.formatLkr(line.lineTotalCents)
            appendLine(formatLeftRight(qtyPrice, lineTotal))
        }
        appendLine("--------------------------------")
        appendLine(formatLeftRight("Method:", sale.method.label.uppercase()))
        appendLine(formatLeftRight("Total:", MoneyFormat.formatLkr(sale.totalCents)))
        val paidLabel = if (sale.method == PaymentMethod.CASH) "Paid:" else "Paid so far:"
        appendLine(formatLeftRight(paidLabel, MoneyFormat.formatLkr(sale.effectivePaidCents)))
        if (sale.outstandingCents > 0L) {
            appendLine(formatLeftRight("Balance:", MoneyFormat.formatLkr(sale.outstandingCents)))
        }
        appendLine("--------------------------------")
        val syncNote = when (sale.syncStatus) {
            SyncStatus.SYNCED -> "Status: Synced"
            SyncStatus.PENDING -> "Status: Offline (Pending Sync)"
            SyncStatus.NEEDS_REVIEW -> "Status: Needs Review"
        }
        appendLine(syncNote)
        appendLine("Thank you!")
        appendLine()
        appendLine()
        appendLine()
    }

    fun formatCollectionReceipt(
        collection: LocalCollectionRecord,
        remainingBalanceCents: Long,
        officerName: String,
    ): String = buildString {
        appendLine("COSMO STOCK CREDIT COLLECTION")
        appendLine(cleanLine(collection.receiptRef))
        appendLine("Date: ${formatTimestamp(collection.collectedAt)}")
        appendLine("Officer: ${cleanLine(officerName, 23)}")
        appendLine("Shop: ${cleanLine(collection.shopName, 26)}")
        appendLine("--------------------------------")
        appendLine(formatLeftRight("Method:", collection.method.label.uppercase()))
        appendLine(formatLeftRight("Collected:", MoneyFormat.formatLkr(collection.amountCents)))
        appendLine(formatLeftRight("Remaining:", MoneyFormat.formatLkr(remainingBalanceCents)))
        appendLine("--------------------------------")
        appendLine(
            when (collection.syncStatus) {
                SyncStatus.SYNCED -> "Status: Synced"
                SyncStatus.PENDING -> "Status: Offline (Pending Sync)"
                SyncStatus.NEEDS_REVIEW -> "Status: Needs Review"
            },
        )
        appendLine("Thank you!")
        appendLine()
        appendLine()
        appendLine()
    }

    fun toEscPosBytes(receiptText: String): ByteArray =
        byteArrayOf(0x1B, 0x40) + receiptText.toByteArray(Charsets.US_ASCII)

    fun formatReceiptNumber(deviceCode: String, sequence: Int): String =
        "INV-${deviceCode.uppercase()}-${sequence.toString().padStart(5, '0')}"

    private fun cleanLine(text: String, maxLen: Int = 32): String =
        text.replace(ctrlChars, " ").trim().take(maxLen)

    private fun formatLeftRight(left: String, right: String): String {
        val cleanLeft = cleanLine(left, 32)
        val cleanRight = cleanLine(right, 32)
        val spaces = 32 - cleanLeft.length - cleanRight.length
        return if (spaces >= 1) {
            cleanLeft + " ".repeat(spaces) + cleanRight
        } else {
            "$cleanLeft $cleanRight".take(32)
        }
    }

    private fun formatTimestamp(isoString: String): String =
        runCatching { dateFormatter.format(Instant.parse(isoString)) }
            .getOrElse { isoString.take(16) }
}

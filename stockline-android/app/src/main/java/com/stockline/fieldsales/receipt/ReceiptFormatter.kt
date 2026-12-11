package com.stockline.fieldsales.receipt

import com.stockline.fieldsales.model.CollectionMethod
import com.stockline.fieldsales.model.LocalCollectionRecord
import com.stockline.fieldsales.model.LocalSaleRecord
import com.stockline.fieldsales.model.MoneyFormat
import com.stockline.fieldsales.model.PaymentMethod
import com.stockline.fieldsales.model.SyncStatus
import java.io.ByteArrayOutputStream
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

object ReceiptFormatter {
    const val POWERED_BY_FOOTER = "Powered by Cosmo Solutions - 0717266563"
    private val colomboZone = ZoneId.of("Asia/Colombo")
    private val dateFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm").withZone(colomboZone)
    private val ctrlChars = Regex("[\\p{Cntrl}]")

    fun formatReceipt(
        sale: LocalSaleRecord,
        officerName: String,
        isReprint: Boolean = false,
        columns: Int = 32,
        companyName: String = "COSMO STOCK MANAGEMENT",
        companyAddress: String = "",
        companyPhone: String = "",
    ): String {
        val width = columns.coerceIn(24, 80)
        val dash = "-".repeat(width)
        val doubleDash = if (width >= 40) "=".repeat(width) else dash
        val effectiveCompany = companyName.ifBlank { "COSMO STOCK MANAGEMENT" }
        return buildString {
            appendLine(centerText(effectiveCompany, width))
            if (companyAddress.isNotBlank()) {
                wrapWords(companyAddress.trim(), width).forEach { appendLine(centerText(it, width)) }
            }
            if (companyPhone.isNotBlank()) {
                appendLine(centerText("Tel: ${companyPhone.trim()}", width))
            }
            if (isReprint) {
                appendLine(centerText("*** COPY / REPRINT ***", width))
            }
            if (width >= 40) {
                appendLine(doubleDash)
                appendLine(formatLeftRight("Invoice:", sale.receiptRef, width))
                appendLine(formatLeftRight("Date:", formatTimestamp(sale.occurredAt), width))
            } else {
                appendLine(dash)
                appendLine(formatLeftRight("Invoice:", sale.receiptRef, width))
                appendLine(formatLeftRight("Date:", formatTimestamp(sale.occurredAt), width))
            }
            wrapPrefixed("Officer: ", officerName, width).forEach { appendLine(it) }
            wrapPrefixed("Shop: ", sale.shopName, width).forEach { appendLine(it) }
            if (sale.shopArea.isNotBlank()) {
                wrapPrefixed("Area: ", sale.shopArea, width).forEach { appendLine(it) }
            }
            appendLine(doubleDash)
            appendLine(formatLeftRight("Item  Qty x Price", "Amount", width))
            appendLine(dash)
            for (line in sale.lines) {
                val itemName = sanitizeText(line.name)
                val qtyPrice = "${line.quantity} x ${MoneyFormat.formatLkr(line.priceCents.toLong())}"
                val lineTotal = MoneyFormat.formatLkr(line.lineTotalCents)
                val hasNonAscii = itemName.any { it.code >= 128 }
                if (!hasNonAscii && width >= 48 && itemName.length + 2 + qtyPrice.length + 2 + lineTotal.length <= width) {
                    val leftGap = (width - itemName.length - qtyPrice.length - lineTotal.length)
                    val qtyPad = (leftGap * 0.45).toInt().coerceAtLeast(2)
                    val amtPad = (leftGap - qtyPad).coerceAtLeast(2)
                    appendLine(itemName + " ".repeat(qtyPad) + qtyPrice + " ".repeat(amtPad) + lineTotal)
                } else {
                    wrapWords(itemName, width).forEach { appendLine(it) }
                    val indentedQty = if (width >= 40) "  $qtyPrice" else qtyPrice
                    appendLine(formatLeftRight(indentedQty, lineTotal, width))
                }
            }
            appendLine(doubleDash)
            appendLine(formatLeftRight("Method:", sale.method.label.uppercase(), width))
            appendLine(formatLeftRight("Total:", MoneyFormat.formatLkr(sale.totalCents), width))
            val paidLabel = if (sale.method == PaymentMethod.CASH) "Paid:" else "Paid so far:"
            appendLine(formatLeftRight(paidLabel, MoneyFormat.formatLkr(sale.effectivePaidCents), width))
            if (sale.outstandingCents > 0L) {
                appendLine(formatLeftRight("Balance:", MoneyFormat.formatLkr(sale.outstandingCents), width))
            }
            appendLine(dash)
            val syncNote = when (sale.syncStatus) {
                SyncStatus.SYNCED -> "Status: Synced"
                SyncStatus.PENDING -> "Status: Offline (Pending Sync)"
                SyncStatus.NEEDS_REVIEW -> "Status: Needs Review"
            }
            appendLine(cleanLine(syncNote, width))
            appendLine(centerText("Thank you!", width))
            appendPoweredByFooter(width)
            appendLine()
            appendLine()
            appendLine()
        }
    }

    fun formatSalesReport(
        sales: List<LocalSaleRecord>,
        officerName: String,
        routeFilter: String = "",
        columns: Int = 32,
        companyName: String = "COSMO STOCK MANAGEMENT",
        companyAddress: String = "",
        companyPhone: String = "",
    ): String {
        val width = columns.coerceIn(24, 80)
        val dash = "-".repeat(width)
        val doubleDash = if (width >= 40) "=".repeat(width) else dash
        val effectiveCompany = companyName.ifBlank { "COSMO STOCK MANAGEMENT" }
        val totalSalesCents = sales.sumOf { it.totalCents }
        val cashTotalCents = sales.filter { it.method == PaymentMethod.CASH }.sumOf { it.totalCents }
        val creditDueCents = sales.sumOf { it.outstandingCents }

        data class ItemTotal(val name: String, var qty: Int, var totalCents: Long)
        val itemTotals = linkedMapOf<String, ItemTotal>()
        var totalUnits = 0
        for (sale in sales) {
            for (line in sale.lines) {
                totalUnits += line.quantity
                val key = "${line.sku}::${line.name}"
                val entry = itemTotals.getOrPut(key) { ItemTotal(line.name, 0, 0L) }
                entry.qty += line.quantity
                entry.totalCents += line.lineTotalCents
            }
        }

        return buildString {
            appendLine(centerText(effectiveCompany, width))
            if (companyAddress.isNotBlank()) {
                wrapWords(companyAddress.trim(), width).forEach { appendLine(centerText(it, width)) }
            }
            if (companyPhone.isNotBlank()) {
                appendLine(centerText("Tel: ${companyPhone.trim()}", width))
            }
            appendLine(doubleDash)
            appendLine(centerText("FIELD SALES SUMMARY", width))
            appendLine(formatLeftRight("Date:", dateFormatter.format(Instant.now()), width))
            wrapPrefixed("Officer: ", officerName, width).forEach { appendLine(it) }
            if (routeFilter.isNotBlank()) {
                wrapPrefixed("Route: ", routeFilter, width).forEach { appendLine(it) }
            }
            appendLine(formatLeftRight("Invoices:", "${sales.size}", width))
            appendLine(formatLeftRight("Total Sales:", MoneyFormat.formatLkr(totalSalesCents), width))
            appendLine(formatLeftRight("Cash Sales:", MoneyFormat.formatLkr(cashTotalCents), width))
            appendLine(formatLeftRight("Credit Due:", MoneyFormat.formatLkr(creditDueCents), width))
            appendLine(doubleDash)
            appendLine(cleanLine("SHOPS & ITEMS SOLD", width))
            appendLine(dash)
            for (sale in sales) {
                wrapWords("${sale.receiptRef} - ${sale.shopName}", width).forEach { appendLine(it) }
                for (line in sale.lines) {
                    wrapWords("  ${sanitizeText(line.name)}", width).forEach { appendLine(it) }
                    val qtyPrice = "  ${line.quantity} x ${MoneyFormat.formatLkr(line.priceCents.toLong())}"
                    appendLine(formatLeftRight(qtyPrice, MoneyFormat.formatLkr(line.lineTotalCents), width))
                }
                appendLine(formatLeftRight("  Bill Total:", MoneyFormat.formatLkr(sale.totalCents), width))
                appendLine(dash)
            }
            appendLine(cleanLine("TOTAL ITEMS SOLD", width))
            appendLine(doubleDash)
            for (entry in itemTotals.values) {
                wrapWords(sanitizeText(entry.name), width).forEach { appendLine(it) }
                appendLine(formatLeftRight("  Qty: ${entry.qty} pcs", MoneyFormat.formatLkr(entry.totalCents), width))
            }
            appendLine(doubleDash)
            appendLine(formatLeftRight("Total Units:", "$totalUnits pcs", width))
            appendLine(formatLeftRight("Grand Total:", MoneyFormat.formatLkr(totalSalesCents), width))
            appendLine(dash)
            appendPoweredByFooter(width)
            appendLine()
            appendLine()
            appendLine()
        }
    }

    fun formatCollectionReceipt(
        collection: LocalCollectionRecord,
        remainingBalanceCents: Long,
        officerName: String,
        columns: Int = 32,
        companyName: String = "COSMO STOCK MANAGEMENT",
        companyAddress: String = "",
        companyPhone: String = "",
    ): String {
        val width = columns.coerceIn(24, 80)
        val dash = "-".repeat(width)
        val doubleDash = if (width >= 40) "=".repeat(width) else dash
        val effectiveCompany = companyName.ifBlank { "COSMO STOCK MANAGEMENT" }
        return buildString {
            appendLine(centerText(effectiveCompany, width))
            if (companyAddress.isNotBlank()) {
                wrapWords(companyAddress.trim(), width).forEach { appendLine(centerText(it, width)) }
            }
            if (companyPhone.isNotBlank()) {
                appendLine(centerText("Tel: ${companyPhone.trim()}", width))
            }
            appendLine(centerText("CREDIT COLLECTION", width))
            if (width >= 40) {
                appendLine(doubleDash)
                appendLine(formatLeftRight("Invoice:", collection.receiptRef, width))
                appendLine(formatLeftRight("Date:", formatTimestamp(collection.collectedAt), width))
            } else {
                appendLine(cleanLine(collection.receiptRef, width))
                appendLine(cleanLine("Date: ${formatTimestamp(collection.collectedAt)}", width))
            }
            wrapPrefixed("Officer: ", officerName, width).forEach { appendLine(it) }
            wrapPrefixed("Shop: ", collection.shopName, width).forEach { appendLine(it) }
            appendLine(dash)
            appendLine(formatLeftRight("Method:", collection.method.label.uppercase(), width))
            appendLine(formatLeftRight("Collected:", MoneyFormat.formatLkr(collection.amountCents), width))
            appendLine(formatLeftRight("Remaining:", MoneyFormat.formatLkr(remainingBalanceCents), width))
            appendLine(doubleDash)
            appendLine(
                cleanLine(
                    when (collection.syncStatus) {
                        SyncStatus.SYNCED -> "Status: Synced"
                        SyncStatus.PENDING -> "Status: Offline (Pending Sync)"
                        SyncStatus.NEEDS_REVIEW -> "Status: Needs Review"
                    },
                    width,
                ),
            )
            appendLine(centerText("Thank you!", width))
            appendPoweredByFooter(width)
            appendLine()
            appendLine()
            appendLine()
        }
    }

    fun formatSampleReceipt(
        columns: Int = 32,
        printerName: String = "",
        companyName: String = "COSMO STOCK MANAGEMENT",
        companyAddress: String = "",
        companyPhone: String = "",
    ): String {
        val width = columns.coerceIn(24, 80)
        val dash = "-".repeat(width)
        val doubleDash = if (width >= 40) "=".repeat(width) else dash
        val effectiveCompany = companyName.ifBlank { "COSMO STOCK MANAGEMENT" }
        return buildString {
            appendLine(centerText(effectiveCompany, width))
            if (companyAddress.isNotBlank()) {
                wrapWords(companyAddress.trim(), width).forEach { appendLine(centerText(it, width)) }
            }
            if (companyPhone.isNotBlank()) {
                appendLine(centerText("Tel: ${companyPhone.trim()}", width))
            }
            appendLine(centerText("PRINTER ALIGNMENT TEST (${width}c)", width))
            if (printerName.isNotBlank()) {
                appendLine(centerText(cleanLine(printerName, width), width))
            }
            appendLine(doubleDash)
            appendLine(formatLeftRight("Item  Qty x Price", "Amount", width))
            appendLine(dash)
            appendLine("ජෙලි 10")
            appendLine(formatLeftRight("  2 x LKR 10.00", "LKR 20.00", width))
            appendLine("මුරුක්කු 10")
            appendLine(formatLeftRight("  1 x LKR 10.00", "LKR 10.00", width))
            appendLine(doubleDash)
            appendLine(formatLeftRight("Total:", "LKR 30.00", width))
            appendLine(dash)
            appendLine(centerText("Bluetooth printer ready.", width))
            appendPoweredByFooter(width)
            appendLine()
            appendLine()
            appendLine()
        }
    }

    fun toEscPosBytes(receiptText: String): ByteArray =
        byteArrayOf(0x1B, 0x40) + sanitizeAscii(receiptText).toByteArray(Charsets.US_ASCII)

    fun toAdaptiveEscPosBytes(
        receiptText: String,
        columns: Int = 32,
        styled: Boolean = true,
        autoCut: Boolean = false,
        extraFeedLines: Int = 3,
    ): ByteArray {
        val out = ByteArrayOutputStream()
        out.write(byteArrayOf(0x1B, 0x40)) // ESC @ initialize
        if (styled) {
            out.write(byteArrayOf(0x1B, 0x74, 0x00)) // ESC t 0 PC437
        }
        val lines = sanitizeAscii(receiptText).trimEnd('\r', '\n').split("\n")
        for ((index, rawLine) in lines.withIndex()) {
            val line = rawLine.trimEnd('\r')
            val isHeaderBrand = index == 0 || line.contains("COSMO STOCK")
            val isTotalRow = line.trimStart().startsWith("Total:") ||
                line.trimStart().startsWith("Balance:") ||
                line.trimStart().startsWith("Collected:") ||
                line.trimStart().startsWith("Remaining:")
            val isReprintLine = line.contains("COPY / REPRINT")

            if (styled && (isHeaderBrand || isTotalRow || isReprintLine)) {
                out.write(byteArrayOf(0x1B, 0x45, 0x01)) // Bold on
                if (isHeaderBrand && columns >= 40) {
                    out.write(byteArrayOf(0x1D, 0x21, 0x01)) // Double height
                }
                out.write(line.toByteArray(Charsets.US_ASCII))
                out.write('\n'.code)
                if (isHeaderBrand && columns >= 40) {
                    out.write(byteArrayOf(0x1D, 0x21, 0x00)) // Normal size
                }
                out.write(byteArrayOf(0x1B, 0x45, 0x00)) // Bold off
            } else {
                out.write(line.toByteArray(Charsets.US_ASCII))
                out.write('\n'.code)
            }
        }
        repeat(extraFeedLines.coerceIn(1, 8)) {
            out.write('\n'.code)
        }
        if (autoCut) {
            // GS V 66 0: standard partial feed-and-cut (ignored cleanly on printers without cutters)
            out.write(byteArrayOf(0x1D, 0x56, 0x42, 0x00))
        }
        return out.toByteArray()
    }

    fun formatReceiptNumber(deviceCode: String, sequence: Int): String =
        "INV-${deviceCode.uppercase()}-${sequence.toString().padStart(5, '0')}"

    private fun sanitizeText(text: String): String =
        text.replace(ctrlChars, " ")
            .replace('\u00B7', '-')
            .replace('\u2013', '-')
            .replace('\u2014', '-')
            .replace('\u2018', '\'')
            .replace('\u2019', '\'')
            .replace('\u201C', '"')
            .replace('\u201D', '"')
            .trim()

    private fun sanitizeAscii(text: String): String =
        text.replace('\u00B7', '-')
            .replace('\u2013', '-')
            .replace('\u2014', '-')
            .replace('\u2018', '\'')
            .replace('\u2019', '\'')
            .replace('\u201C', '"')
            .replace('\u201D', '"')
            .map { ch ->
                if (ch == '\n' || ch == '\r' || ch.code in 0x20..0x7E) ch else '?'
            }
            .joinToString("")

    private fun StringBuilder.appendPoweredByFooter(width: Int) {
        appendLine(centerText("Powered by Cosmo Solutions", width))
        appendLine(centerText("0717266563", width))
    }

    private fun cleanLine(text: String, maxLen: Int): String =
        sanitizeText(text).take(maxLen)

    private fun centerText(text: String, width: Int): String {
        val clean = cleanLine(text, width)
        val leftPad = ((width - clean.length) / 2).coerceAtLeast(0)
        return " ".repeat(leftPad) + clean
    }

    private fun formatLeftRight(left: String, right: String, width: Int): String {
        val cleanRight = cleanLine(right, width)
        val maxLeft = (width - cleanRight.length - 1).coerceAtLeast(1)
        val cleanLeft = cleanLine(left, maxLeft)
        val spaces = width - cleanLeft.length - cleanRight.length
        return if (spaces >= 1) {
            cleanLeft + " ".repeat(spaces) + cleanRight
        } else {
            cleanLine("$cleanLeft $cleanRight", width)
        }
    }

    private fun wrapPrefixed(prefix: String, value: String, width: Int): List<String> {
        val cleanVal = sanitizeText(value)
        if (cleanVal.isEmpty()) return emptyList()
        val full = "$prefix$cleanVal"
        if (full.length <= width) return listOf(full)
        val indent = " ".repeat(prefix.length.coerceAtMost(8))
        val firstChunkWidth = (width - prefix.length).coerceAtLeast(8)
        val restWidth = (width - indent.length).coerceAtLeast(8)
        val words = cleanVal.split(Regex("\\s+")).filter { it.isNotEmpty() }
        val lines = mutableListOf<String>()
        var currentPrefix = prefix
        var currentWidth = firstChunkWidth
        val current = StringBuilder()

        for (word in words) {
            if (current.isEmpty()) {
                if (word.length <= currentWidth) {
                    current.append(word)
                } else {
                    var idx = 0
                    while (idx < word.length) {
                        val end = (idx + currentWidth).coerceAtMost(word.length)
                        lines.add((currentPrefix + word.substring(idx, end)).take(width))
                        currentPrefix = indent
                        currentWidth = restWidth
                        idx = end
                    }
                }
            } else if (current.length + 1 + word.length <= currentWidth) {
                current.append(' ').append(word)
            } else {
                lines.add((currentPrefix + current.toString()).take(width))
                current.clear()
                currentPrefix = indent
                currentWidth = restWidth
                if (word.length <= currentWidth) {
                    current.append(word)
                } else {
                    var idx = 0
                    while (idx < word.length) {
                        val end = (idx + currentWidth).coerceAtMost(word.length)
                        if (end - idx == currentWidth && end < word.length) {
                            lines.add((currentPrefix + word.substring(idx, end)).take(width))
                        } else {
                            current.append(word.substring(idx, end))
                        }
                        idx = end
                    }
                }
            }
        }
        if (current.isNotEmpty()) {
            lines.add((currentPrefix + current.toString()).take(width))
        }
        return lines
    }

    private fun wrapWords(text: String, width: Int): List<String> {
        val clean = sanitizeText(text)
        if (clean.length <= width) return listOf(clean)
        val words = clean.split(Regex("\\s+")).filter { it.isNotEmpty() }
        val lines = mutableListOf<String>()
        val current = StringBuilder()
        for (word in words) {
            if (current.isEmpty()) {
                if (word.length <= width) {
                    current.append(word)
                } else {
                    word.chunked(width).forEachIndexed { i, chunk ->
                        if (i < (word.length - 1) / width) lines.add(chunk) else current.append(chunk)
                    }
                }
            } else if (current.length + 1 + word.length <= width) {
                current.append(' ').append(word)
            } else {
                lines.add(current.toString())
                current.clear()
                if (word.length <= width) {
                    current.append(word)
                } else {
                    word.chunked(width).forEachIndexed { i, chunk ->
                        if (i < (word.length - 1) / width) lines.add(chunk) else current.append(chunk)
                    }
                }
            }
        }
        if (current.isNotEmpty()) lines.add(current.toString())
        return lines
    }

    private fun formatTimestamp(isoString: String): String =
        runCatching { dateFormatter.format(Instant.parse(isoString)) }
            .getOrElse { isoString.take(16) }
}

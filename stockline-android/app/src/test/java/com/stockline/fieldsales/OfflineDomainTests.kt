package com.stockline.fieldsales

import com.stockline.fieldsales.model.CollectionMethod
import com.stockline.fieldsales.model.CustomerValidator
import com.stockline.fieldsales.model.LocalCollectionRecord
import com.stockline.fieldsales.model.LocalSaleRecord
import com.stockline.fieldsales.model.MoneyFormat
import com.stockline.fieldsales.model.PaperWidth
import com.stockline.fieldsales.model.PaymentMethod
import com.stockline.fieldsales.model.SaleLineRecord
import com.stockline.fieldsales.model.StockItem
import com.stockline.fieldsales.model.SyncStatus
import com.stockline.fieldsales.receipt.ReceiptFormatter
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class OfflineDomainTests {

    @Test
    fun calculatesSellableStockAfterPendingDeductions() {
        val item = StockItem(
            sku = "TEA-100",
            name = "Ceylon Tea 100g",
            barcode = null,
            category = "Beverages",
            packSize = 24,
            serverAvailable = 50L,
            pendingReserved = 12L,
            priceCents = 25000,
        )
        assertEquals(38L, item.sellableQuantity)

        val overReserved = item.copy(pendingReserved = 60L)
        assertEquals(0L, overReserved.sellableQuantity)
    }

    @Test
    fun parsesAndFormatsLkrAmountsSafely() {
        assertEquals(12550L, MoneyFormat.parseLkrToCents("125.50"))
        assertEquals(0L, MoneyFormat.parseLkrToCents(""))
        assertNull(MoneyFormat.parseLkrToCents("-10"))
        assertNull(MoneyFormat.parseLkrToCents("abc"))
        assertTrue(MoneyFormat.formatLkr(12550L).contains("125.50"))
    }

    @Test
    fun validatesCustomerPhonesConsistentWithBackend() {
        assertTrue(CustomerValidator.isValidPhone("0771234567"))
        assertTrue(CustomerValidator.isValidPhone("+94 77 123 4567"))
        assertFalse(CustomerValidator.isValidPhone("12345"))
        assertFalse(CustomerValidator.isValidPhone("077-ABC-1234"))
    }

    @Test
    fun formatsOfflineReceiptWithNumberingAndReprintCopyLabel() {
        val ref = ReceiptFormatter.formatReceiptNumber("D001", 7)
        assertEquals("INV-D001-00007", ref)

        val sale = LocalSaleRecord(
            id = "00000000-0000-0000-0000-000000000001",
            officerId = "00000000-0000-0000-0000-000000000002",
            customerId = "00000000-0000-0000-0000-000000000003",
            shopName = "Monaragala Stores",
            shopArea = "Town",
            method = PaymentMethod.CREDIT,
            totalCents = 50000L,
            paidCents = 20000L,
            receiptRef = ref,
            receiptSeq = 7,
            occurredAt = "2026-12-04T06:30:00Z",
            postedAt = null,
            syncStatus = SyncStatus.PENDING,
            syncError = null,
            printCount = 0,
            lastPrintStatus = null,
            lines = listOf(SaleLineRecord("TEA-100", "Ceylon Tea 100g", 2, 25000)),
        )

        val firstPrint = ReceiptFormatter.formatReceipt(sale, "Kasun", isReprint = false)
        assertTrue(firstPrint.contains("INV-D001-00007"))
        assertTrue(firstPrint.contains("Offline (Pending Sync)"))
        assertFalse(firstPrint.contains("COPY / REPRINT"))
        assertTrue(firstPrint.lineSequence().all { it.length <= 32 })

        val reprint = ReceiptFormatter.formatReceipt(sale, "Kasun", isReprint = true)
        assertTrue(reprint.contains("*** COPY / REPRINT ***"))

        val escPos = ReceiptFormatter.toEscPosBytes(firstPrint)
        assertArrayEquals(byteArrayOf(0x1B, 0x40), escPos.copyOfRange(0, 2))
    }

    @Test
    fun calculatesCreditBalanceWithPendingCollectionsAndFormatsCollectionReceipt() {
        val sale = LocalSaleRecord(
            id = "00000000-0000-0000-0000-000000000010",
            officerId = "officer-2",
            customerId = "cust-1",
            shopName = "Kandy Traders",
            shopArea = "Kandy",
            method = PaymentMethod.CREDIT,
            totalCents = 100000L,
            paidCents = 25000L,
            receiptRef = "INV-D001-00002",
            receiptSeq = 2,
            occurredAt = "2026-12-05T07:00:00Z",
            postedAt = "2026-12-05T07:05:00Z",
            syncStatus = SyncStatus.SYNCED,
            syncError = null,
            printCount = 1,
            lastPrintStatus = null,
            lines = emptyList(),
            pendingCollectionCents = 30000L,
            serverOutstandingCents = 75000L,
            isTransferredRecovery = true,
            originalSalesperson = "Original Officer",
        )
        assertEquals(55000L, sale.effectivePaidCents)
        assertEquals(45000L, sale.outstandingCents)

        val collection = LocalCollectionRecord(
            id = "col-1",
            invoiceId = sale.id,
            officerId = "officer-2",
            receiptRef = sale.receiptRef,
            shopName = sale.shopName,
            amountCents = 30000L,
            method = CollectionMethod.CASH,
            collectedAt = "2026-12-05T08:00:00Z",
            syncStatus = SyncStatus.PENDING,
            syncError = null,
        )
        val text = ReceiptFormatter.formatCollectionReceipt(collection, sale.outstandingCents, "Kasun")
        assertTrue(text.contains("CREDIT COLLECTION"))
        assertTrue(text.contains("INV-D001-00002"))
        assertTrue(text.contains("300.00"))
        assertTrue(text.contains("450.00"))
        assertTrue(text.lineSequence().all { it.length <= 32 })
    }

    @Test
    fun adaptsReceiptWidthFor58mm76mm80mmAnd110mmPrinters() {
        assertEquals(PaperWidth.MM_58, PaperWidth.guessForPrinterName("MPT-II"))
        assertEquals(PaperWidth.MM_76, PaperWidth.guessForPrinterName("Epson TM-U220"))
        assertEquals(PaperWidth.MM_80, PaperWidth.guessForPrinterName("Xprinter XP-80"))
        assertEquals(PaperWidth.MM_110, PaperWidth.guessForPrinterName("Bixolon SPP-R410"))

        val sale = LocalSaleRecord(
            id = "00000000-0000-0000-0000-000000000020",
            officerId = "officer-1",
            customerId = "cust-1",
            shopName = "Monaragala Super Stores & Wholesale",
            shopArea = "Monaragala",
            method = PaymentMethod.CREDIT,
            totalCents = 150000L,
            paidCents = 50000L,
            receiptRef = "INV-D001-00020",
            receiptSeq = 20,
            occurredAt = "2026-12-05T09:00:00Z",
            postedAt = null,
            syncStatus = SyncStatus.PENDING,
            syncError = null,
            printCount = 0,
            lastPrintStatus = null,
            lines = listOf(SaleLineRecord("TEA-100", "Ceylon Black Tea 100g", 6, 25000)),
        )

        for (cols in listOf(32, 42, 48, 64)) {
            val formatted = ReceiptFormatter.formatReceipt(sale, "Kasun Perera", isReprint = false, columns = cols)
            assertTrue("All lines must fit $cols cols", formatted.lineSequence().all { it.length <= cols })
            assertTrue(formatted.contains("COSMO STOCK MANAGEMENT"))
            assertTrue(formatted.contains("LKR 1,500.00"))
        }

        val styledCutPayload = ReceiptFormatter.toAdaptiveEscPosBytes(
            receiptText = ReceiptFormatter.formatReceipt(sale, "Kasun Perera", columns = 48),
            columns = 48,
            styled = true,
            autoCut = true,
        )
        assertArrayEquals(byteArrayOf(0x1B, 0x40), styledCutPayload.copyOfRange(0, 2))
        val tail = styledCutPayload.copyOfRange(styledCutPayload.size - 4, styledCutPayload.size)
        assertArrayEquals(byteArrayOf(0x1D, 0x56, 0x42, 0x00), tail)
    }

    @Test
    fun formatsSinhalaItemsCleanlyInReceipt() {
        val sale = LocalSaleRecord(
            id = "sale-si-1",
            officerId = "officer-1",
            customerId = "cust-1",
            shopName = "රත්නායක ස්ටෝර්ස්",
            shopArea = "මොණරාගල",
            method = PaymentMethod.CASH,
            totalCents = 8500L,
            paidCents = 8500L,
            receiptRef = "INV-D001-00001",
            receiptSeq = 1,
            occurredAt = "2026-12-05T10:30:00Z",
            postedAt = null,
            syncStatus = SyncStatus.PENDING,
            syncError = null,
            printCount = 0,
            lastPrintStatus = null,
            lines = listOf(
                SaleLineRecord("JELLY-10", "ජෙලි 10", 2, 1000),
                SaleLineRecord("MURUKU-05", "මුරුක්කු 05", 3, 500),
                SaleLineRecord("LOLLIPOP-50", "ලොලිපොප් 50", 1, 5000),
            ),
        )
        val receipt58 = ReceiptFormatter.formatReceipt(sale, officerName = "Kasun Perera", columns = 32)
        val receipt80 = ReceiptFormatter.formatReceipt(sale, officerName = "Kasun Perera", columns = 48)
        assertTrue(receipt58.contains("ජෙලි 10"))
        assertTrue(receipt58.contains("මුරුක්කු 05"))
        assertTrue(receipt58.contains("ලොලිපොප් 50"))
        assertTrue(receipt58.contains("0717266563"))
        assertTrue(receipt80.contains("ජෙලි 10"))
        assertTrue(receipt80.contains("0717266563"))
        assertTrue(receipt80.contains("LKR 85.00"))
    }
}

package com.stockline.fieldsales.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import com.stockline.fieldsales.model.CustomerRecord
import com.stockline.fieldsales.model.LocalSaleRecord
import com.stockline.fieldsales.model.OfficerSession
import com.stockline.fieldsales.model.PaymentMethod
import com.stockline.fieldsales.model.SaleLineRecord
import com.stockline.fieldsales.model.SavedPrinter
import com.stockline.fieldsales.model.StockItem
import com.stockline.fieldsales.model.SyncStatus
import com.stockline.fieldsales.model.SyncSummary
import com.stockline.fieldsales.sync.SyncRuntimeState

private val previewSession = OfficerSession(
    officerId = "officer-1",
    username = "testofficer",
    displayName = "Kasun Perera",
    token = "token",
    expiresAt = "2026-12-05T00:00:00Z",
    route = "Kandy · Central",
    locationId = "van-02",
    locationName = "Van 02",
    deviceId = "device-1",
    deviceCode = "D001",
    nextReceiptSeq = 4,
    lastBootstrapAt = "2026-12-04T06:00:00Z",
    lastSyncAt = "2026-12-04T06:30:00Z",
    sessionExpired = false,
)

private val previewStock = listOf(
    StockItem("DEMO-TEA", "Ceylon Black Tea 100 g", "4790001001", "Beverages", 24, 48, 6, 25000),
    StockItem("SUGAR-1KG", "Brown Sugar 1 kg", "4790001002", "Dry Goods", 10, 20, 0, 38000),
)

private val previewCustomers = listOf(
    CustomerRecord("c1", "officer-1", "C001", "Monaragala Super", "Nimal", "Town", "0771234567", SyncStatus.SYNCED, null, "2026-12-04T05:00:00Z"),
    CustomerRecord("c2", "officer-1", "C002", "Lanka Stores", "Sunil", "Wellawaya", "0719876543", SyncStatus.PENDING, null, "2026-12-04T06:15:00Z"),
)

private val previewSales = listOf(
    LocalSaleRecord(
        id = "s1",
        officerId = "officer-1",
        customerId = "c2",
        shopName = "Lanka Stores",
        shopArea = "Wellawaya",
        method = PaymentMethod.CREDIT,
        totalCents = 150000,
        paidCents = 50000,
        receiptRef = "INV-D001-00003",
        receiptSeq = 3,
        occurredAt = "2026-12-04T06:20:00Z",
        postedAt = null,
        syncStatus = SyncStatus.PENDING,
        syncError = null,
        printCount = 1,
        lastPrintStatus = "Printed",
        lines = listOf(SaleLineRecord("DEMO-TEA", "Ceylon Black Tea 100 g", 6, 25000)),
    ),
)

@Preview(showBackground = true, name = "1. Stock")
@Composable
private fun PreviewStockScreen() {
    StocklineTheme {
        StockScreen(
            session = previewSession,
            stock = previewStock,
            isSyncing = false,
            onSyncNow = {},
            onStartNewSale = {},
        )
    }
}

@Preview(showBackground = true, name = "2. New Sale")
@Composable
private fun PreviewNewSaleScreen() {
    StocklineTheme {
        NewSaleScreen(
            stock = previewStock,
            customers = previewCustomers,
            preselectedCustomer = previewCustomers.first(),
            onClearPreselectedCustomer = {},
            onRegisterCustomer = { _, _, _, _, _, _, _ -> null },
            onConfirmSale = { _, _, _, _, _ -> Result.failure(IllegalStateException("Preview")) },
            onPrintReceipt = {},
        )
    }
}

@Preview(showBackground = true, name = "3. Customers")
@Composable
private fun PreviewCustomersScreen() {
    StocklineTheme {
        CustomersScreen(
            customers = previewCustomers,
            onRegisterCustomer = { _, _, _, _, _, _, _ -> },
            onSelectForSale = {},
        )
    }
}

@Preview(showBackground = true, name = "4. Receipts & Sync")
@Composable
private fun PreviewReceiptsScreen() {
    StocklineTheme {
        ReceiptsAndSyncScreen(
            session = previewSession,
            sales = previewSales,
            collections = emptyList(),
            summary = SyncSummary(pendingCustomers = 1, pendingSales = 1, needsReviewCount = 0, syncedSalesCount = 2, lastSyncAt = "2026-12-04T06:30:00Z"),
            syncState = SyncRuntimeState(isSyncing = false, isOnline = false, statusMessage = "Offline — queued for sync"),
            savedPrinter = SavedPrinter("MPT-II Thermal", "00:11:22:33:44:55"),
            onSyncNow = {},
            onRetryConflict = {},
            onRetryCollectionConflict = {},
            onCollectCredit = { _, _, _, _, _ -> Result.failure(IllegalStateException("Preview")) },
            onReprintSale = {},
            onPrintCollection = { _, _ -> },
            onOpenPrinterTest = {},
            onReauthenticate = { _, done -> done(null) },
            onChangePassword = { _, _ -> null },
            onSignOut = {},
        )
    }
}

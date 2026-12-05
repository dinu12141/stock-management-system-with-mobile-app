package com.stockline.fieldsales.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.stockline.fieldsales.model.CollectionMethod
import com.stockline.fieldsales.model.LocalCollectionRecord
import com.stockline.fieldsales.model.LocalSaleRecord
import com.stockline.fieldsales.model.MoneyFormat
import com.stockline.fieldsales.model.OfficerSession
import com.stockline.fieldsales.model.PaymentMethod
import com.stockline.fieldsales.model.SavedPrinter
import com.stockline.fieldsales.model.SyncStatus
import com.stockline.fieldsales.model.SyncSummary
import com.stockline.fieldsales.sync.SyncRuntimeState
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.UUID

private enum class MethodFilter(val label: String) {
    ALL("All sales"),
    CASH("Cash"),
    CREDIT("Credit"),
    DUE_CREDIT("Credit due"),
}

private enum class ReceiptFilter(val label: String) {
    ALL("All status"),
    PENDING("Pending"),
    SYNCED("Synced"),
    NEEDS_REVIEW("Needs review"),
}

private val colomboZone = ZoneId.of("Asia/Colombo")
private val colomboTimeFormatter = DateTimeFormatter.ofPattern("dd MMM yyyy, HH:mm")
    .withZone(colomboZone)
private val colomboDateFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd")
    .withZone(colomboZone)

@Composable
fun ReceiptsAndSyncScreen(
    session: OfficerSession,
    sales: List<LocalSaleRecord>,
    collections: List<LocalCollectionRecord>,
    summary: SyncSummary,
    syncState: SyncRuntimeState,
    savedPrinter: SavedPrinter?,
    onSyncNow: () -> Unit,
    onRetryConflict: (String) -> Unit,
    onRetryCollectionConflict: (String) -> Unit,
    onCollectCredit: (
        collectionId: String,
        invoiceId: String,
        amountCents: Long,
        method: CollectionMethod,
        collectedAtIso: String,
    ) -> Result<LocalCollectionRecord>,
    onReprintSale: (LocalSaleRecord) -> Unit,
    onPrintCollection: (LocalCollectionRecord, Long) -> Unit,
    onOpenPrinterTest: () -> Unit,
    onReauthenticate: (password: String, onDone: (String?) -> Unit) -> Unit,
    onSignOut: () -> Unit,
) {
    var methodFilter by remember { mutableStateOf(MethodFilter.ALL) }
    var syncFilter by remember { mutableStateOf(ReceiptFilter.ALL) }
    var selectedSale by remember { mutableStateOf<LocalSaleRecord?>(null) }
    var collectingForSale by remember { mutableStateOf<LocalSaleRecord?>(null) }
    var justCollected by remember { mutableStateOf<Pair<LocalCollectionRecord, Long>?>(null) }
    var showReauthDialog by remember { mutableStateOf(false) }
    var showSignOutConfirm by remember { mutableStateOf(false) }

    val filteredSales = remember(sales, methodFilter, syncFilter) {
        sales.filter { sale ->
            val methodOk = when (methodFilter) {
                MethodFilter.ALL -> true
                MethodFilter.CASH -> sale.method == PaymentMethod.CASH
                MethodFilter.CREDIT -> sale.method == PaymentMethod.CREDIT
                MethodFilter.DUE_CREDIT -> sale.method == PaymentMethod.CREDIT && sale.outstandingCents > 0L
            }
            val syncOk = when (syncFilter) {
                ReceiptFilter.ALL -> true
                ReceiptFilter.PENDING -> sale.syncStatus == SyncStatus.PENDING
                ReceiptFilter.SYNCED -> sale.syncStatus == SyncStatus.SYNCED
                ReceiptFilter.NEEDS_REVIEW -> sale.syncStatus == SyncStatus.NEEDS_REVIEW
            }
            methodOk && syncOk
        }
    }

    val cashTotal = remember(filteredSales) {
        filteredSales.filter { it.method == PaymentMethod.CASH }.sumOf { it.totalCents }
    }
    val creditOutstandingTotal = remember(filteredSales) {
        filteredSales.filter { it.method == PaymentMethod.CREDIT }.sumOf { it.outstandingCents }
    }
    val unresolvedCollections = remember(collections) {
        collections.filter { it.syncStatus != SyncStatus.SYNCED }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = StocklineColors.CardWhite),
                border = BorderStroke(1.dp, StocklineColors.BorderSoft),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(
                                imageVector = if (syncState.isOnline) Icons.Default.CloudDone else Icons.Default.CloudOff,
                                contentDescription = null,
                                tint = if (syncState.isOnline) StocklineColors.PrimaryGreen else StocklineColors.WarningFg,
                            )
                            Text(
                                text = if (syncState.isOnline) "Online · Auto-sync active" else "Offline mode",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                        StatusPill(
                            text = "Device ${session.deviceCode}",
                            background = StocklineColors.SurfaceBg,
                            foreground = StocklineColors.DarkText,
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        SyncStatBox("Pending", "${summary.totalPending}", StocklineColors.WarningBg, StocklineColors.WarningFg, Modifier.weight(1f))
                        SyncStatBox("Needs review", "${summary.needsReviewCount}", StocklineColors.ErrorBg, StocklineColors.ErrorFg, Modifier.weight(1f))
                        SyncStatBox("Synced", "${summary.syncedSalesCount}", StocklineColors.SuccessBg, StocklineColors.SuccessFg, Modifier.weight(1f))
                    }

                    Text(
                        text = "Last sync: ${formatTime(summary.lastSyncAt)} · Printer: ${savedPrinter?.name ?: "Not selected yet"}",
                        style = MaterialTheme.typography.bodySmall,
                        color = StocklineColors.MutedText,
                    )

                    if (!syncState.statusMessage.isNullOrBlank()) {
                        Text(
                            text = syncState.statusMessage,
                            style = MaterialTheme.typography.bodySmall,
                            color = StocklineColors.PrimaryGreen,
                        )
                    }

                    if (summary.sessionExpired) {
                        Surface(
                            color = StocklineColors.ErrorBg,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.weight(1f),
                                ) {
                                    Icon(Icons.Default.Warning, contentDescription = null, tint = StocklineColors.ErrorFg)
                                    Text(
                                        "Session expired. Re-enter password to sync.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = StocklineColors.ErrorFg,
                                    )
                                }
                                TextButton(onClick = { showReauthDialog = true }) {
                                    Text("Sign in")
                                }
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Button(
                            onClick = {
                                if (summary.sessionExpired) showReauthDialog = true else onSyncNow()
                            },
                            enabled = !syncState.isSyncing,
                            modifier = Modifier.weight(1f),
                        ) {
                            Icon(Icons.Default.Sync, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.size(6.dp))
                            Text(if (syncState.isSyncing) "Syncing…" else "Sync Now")
                        }
                        OutlinedButton(
                            onClick = onOpenPrinterTest,
                            modifier = Modifier.weight(1f),
                        ) {
                            Icon(Icons.Default.Bluetooth, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.size(6.dp))
                            Text("Printer")
                        }
                    }
                }
            }
        }

        if (unresolvedCollections.isNotEmpty()) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = StocklineColors.CardWhite),
                    border = BorderStroke(1.dp, StocklineColors.BorderSoft),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            "Credit collections waiting (${unresolvedCollections.size})",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                        )
                        unresolvedCollections.forEach { col ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text("${col.receiptRef} · ${col.shopName}", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                                    Text(
                                        "${formatTime(col.collectedAt)} · ${MoneyFormat.formatLkr(col.amountCents)} (${col.method.label})",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = StocklineColors.MutedText,
                                    )
                                    if (!col.syncError.isNullOrBlank()) {
                                        Text(col.syncError, style = MaterialTheme.typography.labelSmall, color = StocklineColors.ErrorFg)
                                    }
                                }
                                if (col.syncStatus == SyncStatus.NEEDS_REVIEW) {
                                    TextButton(onClick = { onRetryCollectionConflict(col.id) }) {
                                        Text("Retry")
                                    }
                                } else {
                                    SyncStatusBadge(col.syncStatus)
                                }
                            }
                        }
                    }
                }
            }
        }

        item {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    MethodFilter.entries.forEach { item ->
                        FilterChip(
                            selected = methodFilter == item,
                            onClick = { methodFilter = item },
                            label = { Text(item.label) },
                        )
                    }
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    ReceiptFilter.entries.forEach { item ->
                        FilterChip(
                            selected = syncFilter == item,
                            onClick = { syncFilter = item },
                            label = { Text(item.label) },
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    SyncStatBox(
                        label = "Cash (${filteredSales.count { it.method == PaymentMethod.CASH }})",
                        value = MoneyFormat.formatLkr(cashTotal),
                        bg = StocklineColors.SuccessBg,
                        fg = StocklineColors.SuccessFg,
                        modifier = Modifier.weight(1f),
                    )
                    SyncStatBox(
                        label = "Credit due (${filteredSales.count { it.method == PaymentMethod.CREDIT && it.outstandingCents > 0L }})",
                        value = MoneyFormat.formatLkr(creditOutstandingTotal),
                        bg = StocklineColors.WarningBg,
                        fg = StocklineColors.WarningFg,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }

        if (filteredSales.isEmpty()) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = StocklineColors.CardWhite),
                    border = BorderStroke(1.dp, StocklineColors.BorderSoft),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = "No receipts match the selected filters.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = StocklineColors.MutedText,
                        modifier = Modifier.padding(20.dp),
                    )
                }
            }
        }

        items(filteredSales, key = { it.id }) { sale ->
            Card(
                colors = CardDefaults.cardColors(containerColor = StocklineColors.CardWhite),
                border = BorderStroke(1.dp, StocklineColors.BorderSoft),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { selectedSale = sale },
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text(sale.receiptRef, fontWeight = FontWeight.Bold, color = StocklineColors.ForestGreen)
                            StatusPill(
                                text = sale.method.label,
                                background = if (sale.method == PaymentMethod.CASH) StocklineColors.SuccessBg else StocklineColors.WarningBg,
                                foreground = if (sale.method == PaymentMethod.CASH) StocklineColors.SuccessFg else StocklineColors.WarningFg,
                            )
                        }
                        SyncStatusBadge(sale.syncStatus)
                    }
                    Text(
                        text = listOf(sale.shopName, sale.shopArea).filter { it.isNotBlank() }.joinToString(" · "),
                        style = MaterialTheme.typography.titleSmall,
                    )
                    if (sale.isTransferredRecovery) {
                        Text(
                            text = if (sale.originalSalesperson.isNotBlank()) {
                                "Assigned for recovery (sold by ${sale.originalSalesperson})"
                            } else {
                                "Assigned for credit recovery"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = StocklineColors.PrimaryGreen,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = formatTime(sale.occurredAt),
                            style = MaterialTheme.typography.bodySmall,
                            color = StocklineColors.MutedText,
                        )
                        Text(
                            text = MoneyFormat.formatLkr(sale.totalCents),
                            fontWeight = FontWeight.Bold,
                            color = StocklineColors.PrimaryGreen,
                        )
                    }
                    if (sale.method == PaymentMethod.CREDIT && sale.outstandingCents > 0L) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column {
                                Text(
                                    text = "Paid: ${MoneyFormat.formatLkr(sale.effectivePaidCents)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = StocklineColors.MutedText,
                                )
                                Text(
                                    text = "Balance due: ${MoneyFormat.formatLkr(sale.outstandingCents)}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = StocklineColors.WarningFg,
                                )
                            }
                            Button(
                                onClick = { collectingForSale = sale },
                            ) {
                                Icon(Icons.Default.Payments, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.size(6.dp))
                                Text("Collect")
                            }
                        }
                    } else if (sale.method == PaymentMethod.CREDIT) {
                        Text(
                            text = "Credit settled (${MoneyFormat.formatLkr(sale.effectivePaidCents)})",
                            style = MaterialTheme.typography.bodySmall,
                            color = StocklineColors.SuccessFg,
                        )
                    }
                    if (!sale.syncError.isNullOrBlank()) {
                        Surface(
                            color = StocklineColors.ErrorBg,
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier.padding(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    text = sale.syncError,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = StocklineColors.ErrorFg,
                                    modifier = Modifier.weight(1f),
                                )
                                TextButton(onClick = { onRetryConflict(sale.id) }) {
                                    Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.size(4.dp))
                                    Text("Retry")
                                }
                            }
                        }
                    }
                }
            }
        }

        item {
            OutlinedButton(
                onClick = {
                    if (summary.totalPending > 0 || summary.needsReviewCount > 0) {
                        showSignOutConfirm = true
                    } else {
                        onSignOut()
                    }
                },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.size(8.dp))
                Text("Sign out (${session.username})")
            }
        }
    }

    selectedSale?.let { sale ->
        AlertDialog(
            onDismissRequest = { selectedSale = null },
            title = { Text("${sale.receiptRef} · ${sale.shopName}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Date: ${formatTime(sale.occurredAt)}", style = MaterialTheme.typography.bodySmall)
                    Text("Method: ${sale.method.label} · Prints: ${sale.printCount}", style = MaterialTheme.typography.bodySmall)
                    if (sale.isTransferredRecovery) {
                        Text("Assigned for credit recovery", style = MaterialTheme.typography.bodySmall, color = StocklineColors.PrimaryGreen)
                    }
                    HorizontalDivider(color = StocklineColors.BorderSoft)
                    sale.lines.forEach { line ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("${line.name} (${line.quantity}×)", modifier = Modifier.weight(1f))
                            Text(MoneyFormat.formatLkr(line.lineTotalCents))
                        }
                    }
                    HorizontalDivider(color = StocklineColors.BorderSoft)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Total", fontWeight = FontWeight.Bold)
                        Text(MoneyFormat.formatLkr(sale.totalCents), fontWeight = FontWeight.Bold)
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Paid so far")
                        Text(MoneyFormat.formatLkr(sale.effectivePaidCents))
                    }
                    if (sale.outstandingCents > 0L) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Balance due", color = StocklineColors.WarningFg)
                            Text(MoneyFormat.formatLkr(sale.outstandingCents), color = StocklineColors.WarningFg, fontWeight = FontWeight.Bold)
                        }
                    }
                    val saleCollections = collections.filter { it.invoiceId == sale.id }
                    if (saleCollections.isNotEmpty()) {
                        HorizontalDivider(color = StocklineColors.BorderSoft)
                        Text("Collection dates", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                        saleCollections.forEach { col ->
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("${formatTime(col.collectedAt)} (${col.method.label})", style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                                Text(MoneyFormat.formatLkr(col.amountCents), style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (sale.method == PaymentMethod.CREDIT && sale.outstandingCents > 0L) {
                        OutlinedButton(onClick = {
                            selectedSale = null
                            collectingForSale = sale
                        }) {
                            Text("Collect")
                        }
                    }
                    Button(onClick = {
                        selectedSale = null
                        onReprintSale(sale)
                    }) {
                        Icon(Icons.Default.Print, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.size(6.dp))
                        Text(if (sale.printCount > 0) "Reprint (Copy)" else "Print")
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = { selectedSale = null }) { Text("Close") }
            },
        )
    }

    collectingForSale?.let { sale ->
        val todayStr = remember { colomboDateFormatter.format(Instant.now()) }
        val yesterdayStr = remember { colomboDateFormatter.format(Instant.now().minusSeconds(86_400)) }
        var draftCollectionId by remember(sale.id) { mutableStateOf(UUID.randomUUID().toString()) }
        var amountInput by remember(sale.id) { mutableStateOf("") }
        var collectionDate by remember(sale.id) { mutableStateOf(todayStr) }
        var method by remember(sale.id) { mutableStateOf(CollectionMethod.CASH) }
        var error by remember(sale.id) { mutableStateOf<String?>(null) }

        val parsedCents = MoneyFormat.parseLkrToCents(amountInput)
        val parsedDate = remember(collectionDate) { runCatching { LocalDate.parse(collectionDate.trim()) }.getOrNull() }
        val valid = parsedCents != null && parsedCents in 1L..sale.outstandingCents && parsedDate != null

        AlertDialog(
            onDismissRequest = { collectingForSale = null },
            title = { Text("Collect credit balance") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("${sale.receiptRef} · ${sale.shopName}", fontWeight = FontWeight.SemiBold)
                    Text(
                        "Remaining balance: ${MoneyFormat.formatLkr(sale.outstandingCents)}",
                        color = StocklineColors.WarningFg,
                        fontWeight = FontWeight.Bold,
                    )
                    OutlinedButton(
                        onClick = {
                            amountInput = String.format(java.util.Locale.US, "%.2f", sale.outstandingCents / 100.0)
                            error = null
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("Fill full balance (${MoneyFormat.formatLkr(sale.outstandingCents)})")
                    }
                    OutlinedTextField(
                        value = amountInput,
                        onValueChange = {
                            amountInput = it
                            error = null
                        },
                        label = { Text("Collected amount (LKR)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = collectionDate,
                        onValueChange = {
                            collectionDate = it
                            error = null
                        },
                        label = { Text("Collection date (YYYY-MM-DD)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = collectionDate == todayStr,
                            onClick = { collectionDate = todayStr },
                            label = { Text("Today") },
                        )
                        FilterChip(
                            selected = collectionDate == yesterdayStr,
                            onClick = { collectionDate = yesterdayStr },
                            label = { Text("Yesterday") },
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        CollectionMethod.entries.forEach { m ->
                            FilterChip(
                                selected = method == m,
                                onClick = { method = m },
                                label = { Text(m.label) },
                            )
                        }
                    }
                    if (error != null) {
                        Text(error!!, color = StocklineColors.ErrorFg, style = MaterialTheme.typography.bodySmall)
                    }
                }
            },
            confirmButton = {
                Button(
                    enabled = valid,
                    onClick = {
                        val cents = parsedCents ?: return@Button
                        val dateObj = parsedDate ?: return@Button
                        val collectedAtIso = if (collectionDate.trim() == todayStr) {
                            Instant.now().toString()
                        } else {
                            dateObj.atTime(12, 0).atZone(colomboZone).toInstant().toString()
                        }
                        onCollectCredit(draftCollectionId, sale.id, cents, method, collectedAtIso)
                            .onSuccess { record ->
                                val remaining = (sale.outstandingCents - cents).coerceAtLeast(0L)
                                collectingForSale = null
                                justCollected = record to remaining
                            }
                            .onFailure { err ->
                                error = err.message ?: "Could not save collection."
                            }
                    },
                ) {
                    Text("Save collection")
                }
            },
            dismissButton = {
                TextButton(onClick = { collectingForSale = null }) { Text("Cancel") }
            },
        )
    }

    justCollected?.let { (collection, remaining) ->
        AlertDialog(
            onDismissRequest = { justCollected = null },
            title = { Text("Collection saved") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("${collection.receiptRef} · ${collection.shopName}", fontWeight = FontWeight.SemiBold)
                    Text("Date: ${formatTime(collection.collectedAt)}", style = MaterialTheme.typography.bodySmall)
                    Text("Collected: ${MoneyFormat.formatLkr(collection.amountCents)} (${collection.method.label})")
                    Text("New balance due: ${MoneyFormat.formatLkr(remaining)}", fontWeight = FontWeight.Bold)
                }
            },
            confirmButton = {
                Button(onClick = {
                    justCollected = null
                    onPrintCollection(collection, remaining)
                }) {
                    Icon(Icons.Default.Print, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.size(6.dp))
                    Text("Print receipt")
                }
            },
            dismissButton = {
                TextButton(onClick = { justCollected = null }) { Text("Done") }
            },
        )
    }

    if (showReauthDialog) {
        var password by remember { mutableStateOf("") }
        var busy by remember { mutableStateOf(false) }
        var err by remember { mutableStateOf<String?>(null) }
        AlertDialog(
            onDismissRequest = { if (!busy) showReauthDialog = false },
            title = { Text("Refresh session") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Enter password for ${session.username} to sync your pending offline data.")
                    OutlinedTextField(
                        value = password,
                        onValueChange = { password = it },
                        label = { Text("Password") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        enabled = !busy,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    if (err != null) {
                        Text(err!!, color = StocklineColors.ErrorFg, style = MaterialTheme.typography.bodySmall)
                    }
                }
            },
            confirmButton = {
                Button(
                    enabled = !busy && password.isNotEmpty(),
                    onClick = {
                        busy = true
                        err = null
                        onReauthenticate(password) { error ->
                            busy = false
                            if (error == null) {
                                showReauthDialog = false
                            } else {
                                err = error
                            }
                        }
                    },
                ) {
                    Text(if (busy) "Signing in…" else "Sign in & Sync")
                }
            },
            dismissButton = {
                TextButton(enabled = !busy, onClick = { showReauthDialog = false }) { Text("Cancel") }
            },
        )
    }

    if (showSignOutConfirm) {
        AlertDialog(
            onDismissRequest = { showSignOutConfirm = false },
            title = { Text("Unsynced offline data") },
            text = {
                Text(
                    "You still have ${summary.totalPending} pending item(s) and ${summary.needsReviewCount} item(s) needing review on this phone. " +
                        "Signing out keeps them safely on this device for when you sign back in as ${session.username}, or you can cancel and sync first.",
                )
            },
            confirmButton = {
                Button(onClick = {
                    showSignOutConfirm = false
                    onSignOut()
                }) {
                    Text("Sign out anyway")
                }
            },
            dismissButton = {
                TextButton(onClick = { showSignOutConfirm = false }) { Text("Stay signed in") }
            },
        )
    }
}

@Composable
private fun SyncStatBox(
    label: String,
    value: String,
    bg: Color,
    fg: Color,
    modifier: Modifier = Modifier,
) {
    Surface(
        color = bg,
        shape = RoundedCornerShape(10.dp),
        modifier = modifier,
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(value, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = fg)
            Text(label, style = MaterialTheme.typography.labelSmall, color = fg)
        }
    }
}

private fun formatTime(iso: String?): String {
    if (iso.isNullOrBlank()) return "Never"
    return runCatching { colomboTimeFormatter.format(Instant.parse(iso)) }.getOrElse { iso }
}

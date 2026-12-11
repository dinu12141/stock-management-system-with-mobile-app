package com.stockline.fieldsales.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircleOutline
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.CreditCard
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.FilterAlt
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.PersonOutline
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
import kotlinx.coroutines.launch

private enum class MethodFilter(val label: String) {
    ALL("All Sales"),
    CASH("Cash"),
    CREDIT("Credit"),
    DUE_CREDIT("Credit Due"),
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

@OptIn(ExperimentalMaterial3Api::class)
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
    onCollectCredit: suspend (
        collectionId: String,
        invoiceId: String,
        amountCents: Long,
        method: CollectionMethod,
        collectedAtIso: String,
    ) -> Result<LocalCollectionRecord>,
    onReprintSale: (LocalSaleRecord) -> Unit,
    onPrintCollection: (LocalCollectionRecord, Long) -> Unit,
    onPrintReport: (List<LocalSaleRecord>) -> Unit = {},
    onOpenPrinterTest: () -> Unit,
    onReauthenticate: (password: String, onDone: (String?) -> Unit) -> Unit,
    onChangePassword: suspend (currentPassword: String, newPassword: String) -> String? = { _, _ -> null },
    onSignOut: () -> Unit,
    onBackToStock: () -> Unit = {},
) {
    val scope = rememberCoroutineScope()
    var savingCollection by remember { mutableStateOf(false) }
    var showChangePasswordDialog by remember { mutableStateOf(false) }
    var passwordChangedBanner by remember { mutableStateOf(false) }
    var methodFilter by remember { mutableStateOf(MethodFilter.ALL) }
    var syncFilter by remember { mutableStateOf(ReceiptFilter.ALL) }
    var searchQuery by remember { mutableStateOf("") }
    var filterMenuOpen by remember { mutableStateOf(false) }
    var showSalesReportDialog by remember { mutableStateOf(false) }
    var selectedSale by remember { mutableStateOf<LocalSaleRecord?>(null) }
    var collectingForSale by remember { mutableStateOf<LocalSaleRecord?>(null) }
    var justCollected by remember { mutableStateOf<Pair<LocalCollectionRecord, Long>?>(null) }
    var showReauthDialog by remember { mutableStateOf(false) }
    var showSignOutConfirm by remember { mutableStateOf(false) }

    val filteredSales = remember(sales, methodFilter, syncFilter, searchQuery) {
        val q = searchQuery.trim().lowercase()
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
            val queryOk = q.isEmpty() ||
                sale.receiptRef.lowercase().contains(q) ||
                sale.shopName.lowercase().contains(q) ||
                sale.shopArea.lowercase().contains(q) ||
                MoneyFormat.formatLkr(sale.totalCents).lowercase().contains(q)
            methodOk && syncOk && queryOk
        }
    }

    val totalSalesAmount = remember(filteredSales) { filteredSales.sumOf { it.totalCents } }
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
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFFEAF3ED)),
        contentPadding = PaddingValues(bottom = 18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(StocklineColors.ForestGreen, Color(0xFF0E4B39), Color(0xFFEAF3ED)),
                        ),
                    )
                    .padding(horizontal = 16.dp, vertical = 8.dp),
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
                        modifier = Modifier.weight(1f),
                    ) {
                        IconButton(
                            onClick = onBackToStock,
                            modifier = Modifier.size(34.dp),
                        ) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = Color.White)
                        }
                        Column {
                            Text(
                                text = "Receipts & Sales",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                color = Color.White,
                            )
                            Text(
                                text = "Sales, payments and credit collection",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color(0xFFC5DFD2),
                            )
                        }
                    }

                    Surface(
                        color = StocklineColors.LimeAccent,
                        shape = RoundedCornerShape(999.dp),
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .clickable(onClick = onOpenPrinterTest),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            Icon(Icons.Default.Print, contentDescription = null, tint = StocklineColors.ForestGreen, modifier = Modifier.size(16.dp))
                            Text("Printer", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = StocklineColors.ForestGreen)
                        }
                    }
                }

                Card(
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    border = BorderStroke(1.dp, StocklineColors.BorderSoft),
                    elevation = CardDefaults.cardElevation(defaultElevation = 4.dp),
                    shape = RoundedCornerShape(20.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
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
                                    modifier = Modifier.size(18.dp),
                                )
                                Text(
                                    text = if (syncState.isOnline) "Online · Auto-sync active" else "Offline mode",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = StocklineColors.ForestGreen,
                                )
                            }
                            StatusPill(
                                text = "Device ${session.deviceCode}",
                                background = Color(0xFFEAF2ED),
                                foreground = StocklineColors.DarkText,
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            ReceiptMetricCard(
                                icon = Icons.Default.ShoppingCart,
                                label = "Total Sales",
                                value = MoneyFormat.formatLkr(totalSalesAmount),
                                bg = Color(0xFFE5F5EC),
                                fg = StocklineColors.ForestGreen,
                                iconTint = StocklineColors.PrimaryGreen,
                                modifier = Modifier.weight(1.15f),
                            )
                            ReceiptMetricCard(
                                icon = Icons.Default.Payments,
                                label = "Credit Due",
                                value = MoneyFormat.formatLkr(creditOutstandingTotal),
                                bg = Color(0xFFFDF2DA),
                                fg = Color(0xFF834713),
                                iconTint = Color(0xFFC47A16),
                                modifier = Modifier.weight(1.15f),
                            )
                            ReceiptMetricCard(
                                icon = Icons.Default.CheckCircleOutline,
                                label = if (summary.totalPending > 0) "Synced (${summary.totalPending} pend)" else "Synced",
                                value = "${summary.syncedSalesCount}",
                                bg = Color(0xFFE5F5EC),
                                fg = StocklineColors.ForestGreen,
                                iconTint = Color(0xFF1A8754),
                                modifier = Modifier.weight(0.8f),
                            )
                        }

                        if (!syncState.statusMessage.isNullOrBlank()) {
                            Text(
                                text = "${syncState.statusMessage} · Last sync: ${formatTime(summary.lastSyncAt)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = StocklineColors.MutedText,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        } else {
                            Text(
                                text = "Last sync: ${formatTime(summary.lastSyncAt)} · Printer: ${savedPrinter?.name ?: "Not set"}",
                                style = MaterialTheme.typography.labelSmall,
                                color = StocklineColors.MutedText,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }

                        if (summary.sessionExpired) {
                            Surface(
                                color = StocklineColors.ErrorBg,
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Row(
                                    modifier = Modifier.padding(10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        modifier = Modifier.weight(1f),
                                    ) {
                                        Icon(Icons.Default.Warning, contentDescription = null, tint = StocklineColors.ErrorFg, modifier = Modifier.size(18.dp))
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
                            val syncBrush = Brush.horizontalGradient(listOf(Color(0xFF198D60), Color(0xFF0A543E)))
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(42.dp)
                                    .clip(RoundedCornerShape(22.dp))
                                    .background(syncBrush)
                                    .clickable(enabled = !syncState.isSyncing) {
                                        if (summary.sessionExpired) showReauthDialog = true else onSyncNow()
                                    },
                                contentAlignment = Alignment.Center,
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Icon(Icons.Default.Sync, contentDescription = null, tint = Color.White, modifier = Modifier.size(17.dp))
                                    Text(
                                        text = if (syncState.isSyncing) "Syncing…" else "Sync Now",
                                        color = Color.White,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 13.sp,
                                    )
                                }
                            }

                            OutlinedButton(
                                onClick = { showSalesReportDialog = true },
                                shape = RoundedCornerShape(22.dp),
                                border = BorderStroke(1.dp, StocklineColors.BorderSoft),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(42.dp),
                            ) {
                                Icon(Icons.Default.BarChart, contentDescription = null, tint = StocklineColors.PrimaryGreen, modifier = Modifier.size(17.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Sales Report", color = StocklineColors.ForestGreen, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                            }
                        }
                    }
                }
            }
        }

        if (unresolvedCollections.isNotEmpty()) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    border = BorderStroke(1.dp, StocklineColors.BorderSoft),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            "Credit collections waiting (${unresolvedCollections.size})",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = StocklineColors.ForestGreen,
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
            Column(
                modifier = Modifier.padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    MethodFilter.entries.forEach { item ->
                        val selected = methodFilter == item
                        val chipIcon = when (item) {
                            MethodFilter.ALL -> Icons.Default.Check
                            MethodFilter.CASH -> Icons.Default.Payments
                            MethodFilter.CREDIT -> Icons.Default.CreditCard
                            MethodFilter.DUE_CREDIT -> Icons.Default.Schedule
                        }
                        Surface(
                            color = if (selected) Color(0xFFDDF5E6) else Color.White,
                            border = BorderStroke(
                                width = if (selected) 1.5.dp else 1.dp,
                                color = if (selected) StocklineColors.PrimaryGreen else StocklineColors.BorderSoft,
                            ),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { methodFilter = item },
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                            ) {
                                Icon(
                                    imageVector = chipIcon,
                                    contentDescription = null,
                                    tint = if (selected) StocklineColors.ForestGreen else StocklineColors.MutedText,
                                    modifier = Modifier.size(15.dp),
                                )
                                Text(
                                    text = item.label,
                                    fontSize = 12.sp,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                    color = if (selected) StocklineColors.ForestGreen else StocklineColors.DarkText,
                                )
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = { Text("Search by invoice no., shop or amount", color = StocklineColors.MutedText) },
                        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = StocklineColors.MutedText) },
                        shape = RoundedCornerShape(26.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            unfocusedContainerColor = Color.White,
                            focusedContainerColor = Color.White,
                            unfocusedBorderColor = StocklineColors.BorderSoft,
                            focusedBorderColor = StocklineColors.PrimaryGreen,
                        ),
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )

                    Box {
                        Surface(
                            color = if (syncFilter == ReceiptFilter.ALL) Color.White else StocklineColors.SuccessBg,
                            border = BorderStroke(
                                1.dp,
                                if (syncFilter == ReceiptFilter.ALL) StocklineColors.BorderSoft else StocklineColors.PrimaryGreen,
                            ),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .size(52.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .clickable { filterMenuOpen = true },
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Default.FilterAlt,
                                    contentDescription = "Filter status",
                                    tint = StocklineColors.PrimaryGreen,
                                    modifier = Modifier.size(22.dp),
                                )
                            }
                        }

                        DropdownMenu(
                            expanded = filterMenuOpen,
                            onDismissRequest = { filterMenuOpen = false },
                        ) {
                            ReceiptFilter.entries.forEach { statusOption ->
                                DropdownMenuItem(
                                    text = { Text(statusOption.label) },
                                    onClick = {
                                        syncFilter = statusOption
                                        filterMenuOpen = false
                                    },
                                )
                            }
                        }
                    }
                }
            }
        }

        if (filteredSales.isEmpty()) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    border = BorderStroke(1.dp, StocklineColors.BorderSoft),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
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
                colors = CardDefaults.cardColors(containerColor = Color.White),
                border = BorderStroke(1.dp, StocklineColors.BorderSoft),
                elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .clickable { selectedSale = sale },
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(Color(0xFFDDF5E6)),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Description,
                                    contentDescription = null,
                                    tint = StocklineColors.PrimaryGreen,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                            Text(
                                text = sale.receiptRef,
                                fontWeight = FontWeight.Bold,
                                color = StocklineColors.ForestGreen,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            StatusPill(
                                text = sale.method.label,
                                background = if (sale.method == PaymentMethod.CASH) StocklineColors.SuccessBg else StocklineColors.WarningBg,
                                foreground = if (sale.method == PaymentMethod.CASH) StocklineColors.SuccessFg else StocklineColors.WarningFg,
                            )
                        }
                        SyncStatusBadge(sale.syncStatus)
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(Icons.Default.Storefront, contentDescription = null, tint = StocklineColors.MutedText, modifier = Modifier.size(15.dp))
                        Text(
                            text = listOf(sale.shopName, sale.shopArea).filter { it.isNotBlank() }.joinToString(" · "),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Medium,
                            color = StocklineColors.DarkText,
                        )
                    }

                    if (sale.isTransferredRecovery) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(Icons.Default.PersonOutline, contentDescription = null, tint = StocklineColors.PrimaryGreen, modifier = Modifier.size(15.dp))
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
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(Icons.Default.CalendarToday, contentDescription = null, tint = StocklineColors.MutedText, modifier = Modifier.size(14.dp))
                            Text(
                                text = formatTime(sale.occurredAt),
                                style = MaterialTheme.typography.bodySmall,
                                color = StocklineColors.MutedText,
                            )
                        }
                        Text(
                            text = MoneyFormat.formatLkr(sale.totalCents),
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp,
                            color = StocklineColors.PrimaryGreen,
                        )
                    }

                    if (sale.method == PaymentMethod.CREDIT) {
                        HorizontalDivider(color = Color(0xFFEAF2ED))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.weight(1f),
                            ) {
                                Text(
                                    text = "Paid: ${MoneyFormat.formatLkr(sale.effectivePaidCents)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = StocklineColors.MutedText,
                                )
                                VerticalDivider(color = StocklineColors.BorderSoft, modifier = Modifier.height(14.dp))
                                Text(
                                    text = "Balance due: ${MoneyFormat.formatLkr(sale.outstandingCents)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.Bold,
                                    color = if (sale.outstandingCents > 0L) StocklineColors.WarningFg else StocklineColors.SuccessFg,
                                )
                            }

                            if (sale.outstandingCents > 0L) {
                                val collectBrush = Brush.horizontalGradient(listOf(Color(0xFF198D60), Color(0xFF0A543E)))
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(18.dp))
                                        .background(collectBrush)
                                        .clickable { collectingForSale = sale }
                                        .padding(horizontal = 14.dp, vertical = 7.dp),
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                                    ) {
                                        Icon(Icons.Default.Payments, contentDescription = null, tint = Color.White, modifier = Modifier.size(15.dp))
                                        Text("Collect", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                    }
                                }
                            }
                        }
                    }

                    if (!sale.syncError.isNullOrBlank()) {
                        Surface(
                            color = StocklineColors.ErrorBg,
                            shape = RoundedCornerShape(10.dp),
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
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (passwordChangedBanner) {
                    Surface(
                        color = Color(0xFFDDF5E6),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = "Password updated successfully.",
                            color = StocklineColors.PrimaryGreen,
                            fontWeight = FontWeight.SemiBold,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        )
                    }
                }
                OutlinedButton(
                    onClick = { showChangePasswordDialog = true },
                    shape = RoundedCornerShape(22.dp),
                    border = BorderStroke(1.dp, StocklineColors.BorderSoft),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(Icons.Default.Lock, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.size(8.dp))
                    Text("Change Password")
                }
                OutlinedButton(
                    onClick = {
                        if (summary.totalPending > 0 || summary.needsReviewCount > 0) {
                            showSignOutConfirm = true
                        } else {
                            onSignOut()
                        }
                    },
                    shape = RoundedCornerShape(22.dp),
                    border = BorderStroke(1.dp, StocklineColors.BorderSoft),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.size(8.dp))
                    Text("Sign out (${session.username})")
                }
            }
        }
    }

    if (showChangePasswordDialog) {
        var currentPw by remember { mutableStateOf("") }
        var newPw by remember { mutableStateOf("") }
        var confirmPw by remember { mutableStateOf("") }
        var pwError by remember { mutableStateOf<String?>(null) }
        var savingPw by remember { mutableStateOf(false) }
        AlertDialog(
            onDismissRequest = { if (!savingPw) showChangePasswordDialog = false },
            title = { Text("Change Password") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Update password for ${session.username} (requires internet).",
                        style = MaterialTheme.typography.bodySmall,
                        color = StocklineColors.MutedText,
                    )
                    OutlinedTextField(
                        value = currentPw,
                        onValueChange = { currentPw = it; pwError = null },
                        label = { Text("Current password") },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = newPw,
                        onValueChange = { newPw = it; pwError = null },
                        label = { Text("New password (min 6 chars)") },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = confirmPw,
                        onValueChange = { confirmPw = it; pwError = null },
                        label = { Text("Confirm new password") },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    if (pwError != null) {
                        Text(pwError!!, color = StocklineColors.ErrorFg, style = MaterialTheme.typography.bodySmall)
                    }
                }
            },
            confirmButton = {
                Button(
                    enabled = !savingPw,
                    onClick = {
                        when {
                            currentPw.isBlank() -> pwError = "Enter your current password."
                            newPw.length < 6 -> pwError = "New password must be at least 6 characters."
                            newPw != confirmPw -> pwError = "New passwords do not match."
                            else -> {
                                savingPw = true
                                scope.launch {
                                    val err = onChangePassword(currentPw, newPw)
                                    savingPw = false
                                    if (err == null) {
                                        showChangePasswordDialog = false
                                        passwordChangedBanner = true
                                    } else {
                                        pwError = err
                                    }
                                }
                            }
                        }
                    },
                ) {
                    Text(if (savingPw) "Saving…" else "Update Password")
                }
            },
            dismissButton = {
                TextButton(enabled = !savingPw, onClick = { showChangePasswordDialog = false }) {
                    Text("Cancel")
                }
            },
        )
    }

    if (showSalesReportDialog) {
        val itemTotals = remember(filteredSales) {
            val map = linkedMapOf<String, Triple<String, Int, Long>>()
            for (sale in filteredSales) {
                for (line in sale.lines) {
                    val key = "${line.sku}::${line.name}"
                    val prev = map[key]
                    if (prev == null) {
                        map[key] = Triple(line.name, line.quantity, line.lineTotalCents)
                    } else {
                        map[key] = Triple(prev.first, prev.second + line.quantity, prev.third + line.lineTotalCents)
                    }
                }
            }
            map.values.toList()
        }
        val totalUnitsSold = remember(itemTotals) { itemTotals.sumOf { it.second } }

        AlertDialog(
            onDismissRequest = { showSalesReportDialog = false },
            title = { Text("Field sales summary") },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 420.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Invoices shown")
                        Text("${filteredSales.size}", fontWeight = FontWeight.Bold)
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Total sales value")
                        Text(MoneyFormat.formatLkr(totalSalesAmount), fontWeight = FontWeight.Bold, color = StocklineColors.PrimaryGreen)
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Cash sales total")
                        Text(MoneyFormat.formatLkr(cashTotal), fontWeight = FontWeight.SemiBold)
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Credit balance due")
                        Text(MoneyFormat.formatLkr(creditOutstandingTotal), fontWeight = FontWeight.Bold, color = StocklineColors.WarningFg)
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Pending offline sync")
                        Text("${summary.totalPending}", fontWeight = FontWeight.SemiBold)
                    }

                    if (filteredSales.isNotEmpty()) {
                        androidx.compose.material3.HorizontalDivider()
                        Text(
                            text = "Shops & Items Sold",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = StocklineColors.ForestGreen,
                        )
                        filteredSales.forEach { sale ->
                            Surface(
                                color = StocklineColors.SurfaceBg,
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.dp, StocklineColors.BorderSoft),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Column(
                                    modifier = Modifier.padding(10.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                        Text(
                                            text = "${sale.receiptRef} · ${sale.shopName}",
                                            fontWeight = FontWeight.SemiBold,
                                            style = MaterialTheme.typography.bodySmall,
                                            modifier = Modifier.weight(1f),
                                        )
                                        Text(
                                            text = MoneyFormat.formatLkr(sale.totalCents),
                                            fontWeight = FontWeight.Bold,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = StocklineColors.PrimaryGreen,
                                        )
                                    }
                                    sale.lines.forEach { line ->
                                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                            Text(
                                                text = "  ${line.name} (${line.quantity} pcs)",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = StocklineColors.MutedText,
                                                modifier = Modifier.weight(1f),
                                            )
                                            Text(
                                                text = MoneyFormat.formatLkr(line.lineTotalCents),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = StocklineColors.MutedText,
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        androidx.compose.material3.HorizontalDivider()
                        Text(
                            text = "Total Quantity Sold by Item ($totalUnitsSold pcs)",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = StocklineColors.ForestGreen,
                        )
                        itemTotals.forEach { (name, qty, amountCents) ->
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(
                                    text = "$name ($qty pcs)",
                                    style = MaterialTheme.typography.bodySmall,
                                    modifier = Modifier.weight(1f),
                                )
                                Text(
                                    text = MoneyFormat.formatLkr(amountCents),
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    enabled = filteredSales.isNotEmpty(),
                    onClick = {
                        showSalesReportDialog = false
                        onPrintReport(filteredSales)
                    },
                ) {
                    Text("Print Report")
                }
            },
            dismissButton = {
                TextButton(onClick = { showSalesReportDialog = false }) { Text("Close") }
            },
        )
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
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        val todayStr = remember { colomboDateFormatter.format(Instant.now()) }
        val yesterdayStr = remember { colomboDateFormatter.format(Instant.now().minusSeconds(86_400)) }
        var draftCollectionId by remember(sale.id) { mutableStateOf(UUID.randomUUID().toString()) }
        var amountInput by remember(sale.id) { mutableStateOf("") }
        var collectionDate by remember(sale.id) { mutableStateOf(todayStr) }
        var method by remember(sale.id) { mutableStateOf(CollectionMethod.CASH) }
        var noteInput by remember(sale.id) { mutableStateOf("") }
        var error by remember(sale.id) { mutableStateOf<String?>(null) }

        val parsedCents = MoneyFormat.parseLkrToCents(amountInput)
        val parsedDate = remember(collectionDate) { runCatching { LocalDate.parse(collectionDate.trim()) }.getOrNull() }
        val valid = parsedCents != null && parsedCents in 1L..sale.outstandingCents && parsedDate != null

        ModalBottomSheet(
            onDismissRequest = { collectingForSale = null },
            sheetState = sheetState,
            containerColor = Color.White,
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(start = 20.dp, end = 20.dp, bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(Color(0xFFDDF5E6)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(Icons.Default.Payments, contentDescription = null, tint = StocklineColors.PrimaryGreen, modifier = Modifier.size(22.dp))
                        }
                        Column {
                            Text("Collect Credit Balance", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = StocklineColors.ForestGreen)
                            Text("Record a payment against a credit sale", style = MaterialTheme.typography.bodySmall, color = StocklineColors.MutedText)
                        }
                    }
                    IconButton(onClick = { collectingForSale = null }) {
                        Icon(Icons.Default.Close, contentDescription = "Close", tint = StocklineColors.MutedText)
                    }
                }

                Surface(
                    color = Color(0xFFF3FAF5),
                    border = BorderStroke(1.dp, StocklineColors.BorderSoft),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.weight(1f),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(36.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(Color(0xFFD9F3E3)),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(Icons.Default.Description, contentDescription = null, tint = StocklineColors.PrimaryGreen, modifier = Modifier.size(18.dp))
                                }
                                Column {
                                    Text(sale.receiptRef, fontWeight = FontWeight.Bold, color = StocklineColors.ForestGreen)
                                    Text(
                                        text = listOf(sale.shopName, sale.shopArea).filter { it.isNotBlank() }.joinToString(" · "),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = StocklineColors.MutedText,
                                    )
                                }
                            }
                            StatusPill(text = "Credit", background = StocklineColors.WarningBg, foreground = StocklineColors.WarningFg)
                        }

                        HorizontalDivider(color = Color(0xFFDDEBE2))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text("Balance Due", style = MaterialTheme.typography.labelSmall, color = StocklineColors.MutedText)
                                Text(
                                    text = MoneyFormat.formatLkr(sale.outstandingCents),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = StocklineColors.WarningFg,
                                )
                            }
                            VerticalDivider(color = StocklineColors.BorderSoft, modifier = Modifier.height(34.dp))
                            Column(Modifier.weight(1f).padding(start = 14.dp)) {
                                Text("Invoice Total", style = MaterialTheme.typography.labelSmall, color = StocklineColors.MutedText)
                                Text(
                                    text = MoneyFormat.formatLkr(sale.totalCents),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = StocklineColors.ForestGreen,
                                )
                            }
                        }
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(Icons.Default.Payments, contentDescription = null, tint = StocklineColors.MutedText, modifier = Modifier.size(15.dp))
                        Text("Collected Amount (LKR)", style = MaterialTheme.typography.labelMedium, color = StocklineColors.DarkText, fontWeight = FontWeight.SemiBold)
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        OutlinedTextField(
                            value = amountInput,
                            onValueChange = {
                                amountInput = it
                                error = null
                            },
                            placeholder = { Text("0.00") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f),
                        )
                        listOf(25 to "25%", 50 to "50%", 100 to "100%").forEach { (pct, lbl) ->
                            val pctCents = ((sale.outstandingCents * pct) / 100L).coerceIn(1L, sale.outstandingCents)
                            Surface(
                                color = Color(0xFFE5F5EC),
                                border = BorderStroke(1.dp, StocklineColors.BorderSoft),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable {
                                        amountInput = String.format(java.util.Locale.US, "%.2f", pctCents / 100.0)
                                        error = null
                                    },
                            ) {
                                Text(
                                    text = lbl,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = StocklineColors.PrimaryGreen,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
                                )
                            }
                        }
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(Icons.Default.CalendarToday, contentDescription = null, tint = StocklineColors.MutedText, modifier = Modifier.size(15.dp))
                        Text("Collection Date", style = MaterialTheme.typography.labelMedium, color = StocklineColors.DarkText, fontWeight = FontWeight.SemiBold)
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        OutlinedTextField(
                            value = collectionDate,
                            onValueChange = {
                                collectionDate = it
                                error = null
                            },
                            trailingIcon = { Icon(Icons.Default.CalendarToday, contentDescription = null, tint = StocklineColors.MutedText, modifier = Modifier.size(16.dp)) },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f),
                        )
                        listOf(todayStr to "Today", yesterdayStr to "Yesterday").forEach { (dateVal, lbl) ->
                            val isSelected = collectionDate == dateVal
                            Surface(
                                color = if (isSelected) Color(0xFFDDF5E6) else Color.White,
                                border = BorderStroke(1.dp, if (isSelected) StocklineColors.PrimaryGreen else StocklineColors.BorderSoft),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable { collectionDate = dateVal },
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    if (isSelected) {
                                        Icon(Icons.Default.Check, contentDescription = null, tint = StocklineColors.PrimaryGreen, modifier = Modifier.size(14.dp))
                                    }
                                    Text(lbl, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = StocklineColors.ForestGreen)
                                }
                            }
                        }
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(Icons.Default.CreditCard, contentDescription = null, tint = StocklineColors.MutedText, modifier = Modifier.size(15.dp))
                        Text("Payment Method", style = MaterialTheme.typography.labelMedium, color = StocklineColors.DarkText, fontWeight = FontWeight.SemiBold)
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        CollectionMethod.entries.forEach { m ->
                            val selected = method == m
                            val mIcon = when (m) {
                                CollectionMethod.CASH -> Icons.Default.Payments
                                CollectionMethod.BANK -> Icons.Default.AccountBalance
                            }
                            Surface(
                                color = if (selected) Color(0xFFDDF5E6) else Color.White,
                                border = BorderStroke(if (selected) 1.5.dp else 1.dp, if (selected) StocklineColors.PrimaryGreen else StocklineColors.BorderSoft),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(42.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable { method = m },
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.Center,
                                    modifier = Modifier.padding(horizontal = 6.dp),
                                ) {
                                    Icon(
                                        imageVector = if (selected) Icons.Default.Check else mIcon,
                                        contentDescription = null,
                                        tint = if (selected) StocklineColors.PrimaryGreen else StocklineColors.MutedText,
                                        modifier = Modifier.size(15.dp),
                                    )
                                    Spacer(Modifier.width(5.dp))
                                    Text(
                                        text = if (m == CollectionMethod.BANK) "Bank Transfer" else m.label,
                                        fontSize = 12.sp,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                        color = StocklineColors.ForestGreen,
                                    )
                                }
                            }
                        }
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(Icons.Default.EditNote, contentDescription = null, tint = StocklineColors.MutedText, modifier = Modifier.size(16.dp))
                        Text("Note (optional)", style = MaterialTheme.typography.labelMedium, color = StocklineColors.DarkText, fontWeight = FontWeight.SemiBold)
                    }
                    OutlinedTextField(
                        value = noteInput,
                        onValueChange = { noteInput = it },
                        placeholder = { Text("e.g. Partial payment received") },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }

                if (error != null) {
                    Text(error!!, color = StocklineColors.ErrorFg, style = MaterialTheme.typography.bodySmall)
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    OutlinedButton(
                        onClick = { collectingForSale = null },
                        shape = RoundedCornerShape(24.dp),
                        border = BorderStroke(1.dp, StocklineColors.BorderSoft),
                        modifier = Modifier
                            .weight(0.9f)
                            .height(48.dp),
                    ) {
                        Text("Cancel", color = StocklineColors.DarkText, fontWeight = FontWeight.SemiBold)
                    }

                    val saveBrush = if (valid) {
                        Brush.horizontalGradient(listOf(Color(0xFF198D60), Color(0xFF0A543E)))
                    } else {
                        Brush.horizontalGradient(listOf(Color(0xFF93B3A5), Color(0xFF7B9D8F)))
                    }
                    Box(
                        modifier = Modifier
                            .weight(1.3f)
                            .height(48.dp)
                            .clip(RoundedCornerShape(24.dp))
                            .background(saveBrush)
                            .clickable(enabled = valid && !savingCollection) {
                                val cents = parsedCents ?: return@clickable
                                val dateObj = parsedDate ?: return@clickable
                                val collectedAtIso = if (collectionDate.trim() == todayStr) {
                                    Instant.now().toString()
                                } else {
                                    dateObj.atTime(12, 0).atZone(colomboZone).toInstant().toString()
                                }
                                savingCollection = true
                                scope.launch {
                                    onCollectCredit(draftCollectionId, sale.id, cents, method, collectedAtIso)
                                        .onSuccess { record ->
                                            val remaining = (sale.outstandingCents - cents).coerceAtLeast(0L)
                                            collectingForSale = null
                                            justCollected = record to remaining
                                        }
                                        .onFailure { err ->
                                            error = err.message ?: "Could not save collection."
                                        }
                                    savingCollection = false
                                }
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(Icons.Default.Check, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                            Text("Save Collection", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                        }
                    }
                }
            }
        }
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
private fun ReceiptMetricCard(
    icon: ImageVector,
    label: String,
    value: String,
    bg: Color,
    fg: Color,
    iconTint: Color,
    modifier: Modifier = Modifier,
) {
    Surface(
        color = bg,
        shape = RoundedCornerShape(14.dp),
        modifier = modifier,
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Icon(icon, contentDescription = null, tint = iconTint, modifier = Modifier.size(18.dp))
            Text(
                text = label,
                fontSize = 10.sp,
                color = fg.copy(alpha = 0.85f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = value,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                color = fg,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

private fun formatTime(iso: String?): String {
    if (iso.isNullOrBlank()) return "Never"
    return runCatching { colomboTimeFormatter.format(Instant.parse(iso)) }.getOrElse { iso }
}

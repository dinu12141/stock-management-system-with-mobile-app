package com.stockline.fieldsales.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.filled.AddShoppingCart
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.NotificationsNone
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material3.Surface
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.stockline.fieldsales.R
import com.stockline.fieldsales.ReceiptPrinterScreen
import com.stockline.fieldsales.StocklineScreen
import com.stockline.fieldsales.data.CredentialVault
import com.stockline.fieldsales.data.StocklineDatabase
import com.stockline.fieldsales.model.CustomerRecord
import com.stockline.fieldsales.model.LocalCollectionRecord
import com.stockline.fieldsales.model.LocalSaleRecord
import com.stockline.fieldsales.model.OfficerSession
import com.stockline.fieldsales.model.SavedPrinter
import com.stockline.fieldsales.model.StockItem
import com.stockline.fieldsales.model.SyncSummary
import com.stockline.fieldsales.network.StocklineApiClient
import com.stockline.fieldsales.sync.SyncCoordinator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private enum class AppTab(val label: String) {
    STOCK("Stock"),
    NEW_SALE("New Sale"),
    CUSTOMERS("Customers"),
    RECEIPTS("Receipts"),
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StocklineApp() {
    val context = LocalContext.current
    val database = remember(context) { StocklineDatabase.getInstance(context) }
    val scope = rememberCoroutineScope()
    val syncState by SyncCoordinator.state.collectAsState()

    var refreshTick by remember { mutableIntStateOf(0) }
    var session by remember { mutableStateOf<OfficerSession?>(null) }
    var stock by remember { mutableStateOf<List<StockItem>>(emptyList()) }
    var customers by remember { mutableStateOf<List<CustomerRecord>>(emptyList()) }
    var sales by remember { mutableStateOf<List<LocalSaleRecord>>(emptyList()) }
    var collections by remember { mutableStateOf<List<LocalCollectionRecord>>(emptyList()) }
    var syncSummary by remember { mutableStateOf(SyncSummary()) }
    var savedPrinter by remember { mutableStateOf<SavedPrinter?>(null) }

    var activeTab by remember { mutableStateOf(AppTab.STOCK) }
    var preselectedCustomer by remember { mutableStateOf<CustomerRecord?>(null) }
    var printerTestOpen by remember { mutableStateOf(false) }
    var printingSale by remember { mutableStateOf<LocalSaleRecord?>(null) }
    var printingCollection by remember { mutableStateOf<Pair<LocalCollectionRecord, Long>?>(null) }

    fun reloadLocal() {
        refreshTick++
    }

    LaunchedEffect(Unit) {
        SyncCoordinator.startMonitoringNetwork(context)
    }

    LaunchedEffect(refreshTick, syncState.lastCompletedEpochMs) {
        val loaded = withContext(Dispatchers.IO) {
            val active = database.getActiveSession()
            val printer = database.getSavedPrinter()
            if (active != null) {
                listOf(
                    active,
                    printer,
                    database.getStockForOfficer(active.officerId),
                    database.getCustomersForOfficer(active.officerId),
                    database.getSalesForOfficer(active.officerId),
                    database.getCollectionsForOfficer(active.officerId),
                    database.getSyncSummary(active.officerId),
                )
            } else {
                listOf(active, printer)
            }
        }
        @Suppress("UNCHECKED_CAST")
        val active = loaded[0] as OfficerSession?
        session = active
        savedPrinter = loaded[1] as SavedPrinter?
        if (active != null) {
            @Suppress("UNCHECKED_CAST")
            stock = loaded[2] as List<StockItem>
            @Suppress("UNCHECKED_CAST")
            customers = loaded[3] as List<CustomerRecord>
            @Suppress("UNCHECKED_CAST")
            sales = loaded[4] as List<LocalSaleRecord>
            @Suppress("UNCHECKED_CAST")
            collections = loaded[5] as List<LocalCollectionRecord>
            syncSummary = loaded[6] as SyncSummary
        } else {
            stock = emptyList()
            customers = emptyList()
            sales = emptyList()
            collections = emptyList()
            syncSummary = SyncSummary()
        }
    }

    if (printerTestOpen) {
        BackHandler {
            printerTestOpen = false
            reloadLocal()
        }
        StocklineScreen(
            onBack = {
                printerTestOpen = false
                reloadLocal()
            },
        )
        return
    }

    val currentSession = session
    val activeCollectionPrint = printingCollection
    if (activeCollectionPrint != null && currentSession != null) {
        BackHandler {
            printingCollection = null
            reloadLocal()
        }
        ReceiptPrinterScreen(
            collection = activeCollectionPrint.first,
            collectionRemainingCents = activeCollectionPrint.second,
            officerName = currentSession.displayName,
            sample = false,
            saleId = null,
            onBack = {
                printingCollection = null
                reloadLocal()
            },
        )
        return
    }

    val activePrintSale = printingSale
    if (activePrintSale != null && currentSession != null) {
        BackHandler {
            printingSale = null
            reloadLocal()
        }
        ReceiptPrinterScreen(
            sale = activePrintSale,
            officerName = currentSession.displayName,
            sample = false,
            saleId = activePrintSale.id,
            onBack = {
                printingSale = null
                reloadLocal()
            },
            onPrinted = {
                scope.launch {
                    val refreshed = withContext(Dispatchers.IO) {
                        database.getSaleById(activePrintSale.id) ?: activePrintSale
                    }
                    printingSale = refreshed
                    reloadLocal()
                }
            },
        )
        return
    }

    if (currentSession == null) {
        SignInScreen(
            database = database,
            onSignedIn = { reloadLocal() },
            onOpenPrinterTest = { printerTestOpen = true },
        )
        return
    }

    Scaffold(
        containerColor = StocklineColors.SurfaceBg,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = StocklineColors.ForestGreen,
                    titleContentColor = Color.White,
                    actionIconContentColor = Color.White,
                ),
                title = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(Color.White)
                                .padding(3.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Image(
                                painter = painterResource(R.drawable.cosmo_icon),
                                contentDescription = null,
                                modifier = Modifier.fillMaxSize(),
                                contentScale = ContentScale.Fit,
                            )
                        }
                        Column {
                            Text(
                                text = "Cosmo Stock",
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Text(
                                    text = currentSession.displayName,
                                    style = androidx.compose.material3.MaterialTheme.typography.labelSmall,
                                    color = Color(0xFFD0E2DA),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Icon(
                                    imageVector = Icons.Default.CheckCircle,
                                    contentDescription = null,
                                    tint = Color(0xFF66E493),
                                    modifier = Modifier.size(12.dp),
                                )
                            }
                        }
                    }
                },
                actions = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.padding(end = 8.dp),
                    ) {
                        Surface(
                            color = if (syncState.isOnline) Color(0xFF154739) else StocklineColors.WarningBg,
                            border = BorderStroke(1.dp, if (syncState.isOnline) Color(0x389CEFB8) else StocklineColors.WarningFg.copy(alpha = 0.35f)),
                            shape = RoundedCornerShape(999.dp),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(7.dp)
                                        .clip(CircleShape)
                                        .background(if (syncState.isOnline) Color(0xFF6EEB9B) else StocklineColors.WarningFg),
                                )
                                Text(
                                    text = if (syncState.isOnline) "Online" else "Offline",
                                    style = androidx.compose.material3.MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = if (syncState.isOnline) Color.White else StocklineColors.WarningFg,
                                )
                            }
                        }
                        IconButton(
                            onClick = { scope.launch { SyncCoordinator.syncNow(context) } },
                            enabled = !syncState.isSyncing,
                        ) {
                            BadgedBox(
                                badge = {
                                    if (syncSummary.totalPending > 0) {
                                        Badge(containerColor = StocklineColors.LimeAccent, contentColor = StocklineColors.ForestGreen) {
                                            Text("${syncSummary.totalPending}")
                                        }
                                    }
                                },
                            ) {
                                Icon(Icons.Default.NotificationsNone, contentDescription = "Sync now")
                            }
                        }
                    }
                },
            )
        },
        bottomBar = {
            NavigationBar(containerColor = StocklineColors.CardWhite) {
                AppTab.entries.forEach { tab ->
                    val icon = when (tab) {
                        AppTab.STOCK -> Icons.Default.Inventory2
                        AppTab.NEW_SALE -> Icons.Default.AddShoppingCart
                        AppTab.CUSTOMERS -> Icons.Default.Storefront
                        AppTab.RECEIPTS -> Icons.AutoMirrored.Filled.ReceiptLong
                    }
                    NavigationBarItem(
                        selected = activeTab == tab,
                        onClick = { activeTab = tab },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = StocklineColors.ForestGreen,
                            selectedTextColor = StocklineColors.ForestGreen,
                            unselectedIconColor = StocklineColors.MutedText,
                            unselectedTextColor = StocklineColors.MutedText,
                            indicatorColor = Color(0xFFDFF7A8),
                        ),
                        icon = {
                            if (tab == AppTab.RECEIPTS && (syncSummary.totalPending + syncSummary.needsReviewCount) > 0) {
                                BadgedBox(
                                    badge = {
                                        Badge(
                                            containerColor = if (syncSummary.needsReviewCount > 0) StocklineColors.ErrorFg else StocklineColors.WarningFg,
                                        ) {
                                            Text("${syncSummary.totalPending + syncSummary.needsReviewCount}")
                                        }
                                    },
                                ) {
                                    Icon(icon, contentDescription = tab.label, modifier = Modifier.size(22.dp))
                                }
                            } else {
                                Icon(icon, contentDescription = tab.label, modifier = Modifier.size(22.dp))
                            }
                        },
                        label = { Text(tab.label) },
                    )
                }
            }
        },
    ) { insets ->
        val tabStateHolder = rememberSaveableStateHolder()
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(insets),
        ) {
            tabStateHolder.SaveableStateProvider(activeTab.name) {
                when (activeTab) {
                AppTab.STOCK -> StockScreen(
                    session = currentSession,
                    stock = stock,
                    isSyncing = syncState.isSyncing,
                    onSyncNow = { scope.launch { SyncCoordinator.syncNow(context) } },
                    onStartNewSale = { activeTab = AppTab.NEW_SALE },
                    onOpenPrinter = { printerTestOpen = true },
                )

                AppTab.NEW_SALE -> NewSaleScreen(
                    stock = stock,
                    customers = customers,
                    preselectedCustomer = preselectedCustomer,
                    onClearPreselectedCustomer = { preselectedCustomer = null },
                    onRegisterCustomer = { id, shopName, ownerName, area, phone ->
                        val created = withContext(Dispatchers.IO) {
                            runCatching {
                                database.saveCustomerOffline(currentSession.officerId, id, shopName, ownerName, area, phone)
                            }.getOrNull()
                        }
                        if (created != null) {
                            SyncCoordinator.scheduleBackgroundSync(context)
                            if (syncState.isOnline) {
                                scope.launch { SyncCoordinator.syncNow(context) }
                            }
                            reloadLocal()
                        }
                        created
                    },
                    onConfirmSale = { saleId, customerId, method, paidCents, lines ->
                        val result = withContext(Dispatchers.IO) {
                            runCatching {
                                database.confirmSaleOffline(
                                    officerId = currentSession.officerId,
                                    saleId = saleId,
                                    customerId = customerId,
                                    method = method,
                                    paidCents = paidCents,
                                    requestedLines = lines,
                                )
                            }
                        }
                        if (result.isSuccess) {
                            SyncCoordinator.scheduleBackgroundSync(context)
                            if (syncState.isOnline && !currentSession.sessionExpired) {
                                scope.launch { SyncCoordinator.syncNow(context) }
                            }
                            reloadLocal()
                        }
                        result
                    },
                    onPrintReceipt = { sale ->
                        scope.launch {
                            printingSale = withContext(Dispatchers.IO) {
                                database.getSaleById(sale.id) ?: sale
                            }
                        }
                    },
                    onBackToStock = { activeTab = AppTab.STOCK },
                    onOpenPrinter = { printerTestOpen = true },
                )

                AppTab.CUSTOMERS -> CustomersScreen(
                    customers = customers,
                    onRegisterCustomer = { id, shopName, ownerName, area, phone ->
                        scope.launch {
                            val result = withContext(Dispatchers.IO) {
                                runCatching {
                                    database.saveCustomerOffline(currentSession.officerId, id, shopName, ownerName, area, phone)
                                }
                            }
                            if (result.isSuccess) {
                                SyncCoordinator.scheduleBackgroundSync(context)
                                if (syncState.isOnline && !currentSession.sessionExpired) {
                                    SyncCoordinator.syncNow(context)
                                }
                                reloadLocal()
                            }
                        }
                    },
                    onSelectForSale = { customer ->
                        preselectedCustomer = customer
                        activeTab = AppTab.NEW_SALE
                    },
                    onBackToStock = { activeTab = AppTab.STOCK },
                )

                AppTab.RECEIPTS -> ReceiptsAndSyncScreen(
                    session = currentSession,
                    sales = sales,
                    collections = collections,
                    summary = syncSummary,
                    syncState = syncState,
                    savedPrinter = savedPrinter,
                    onSyncNow = { scope.launch { SyncCoordinator.syncNow(context) } },
                    onRetryConflict = { saleId ->
                        scope.launch {
                            withContext(Dispatchers.IO) { database.retryConflictSale(saleId) }
                            reloadLocal()
                            SyncCoordinator.scheduleBackgroundSync(context)
                            SyncCoordinator.syncNow(context)
                        }
                    },
                    onRetryCollectionConflict = { collectionId ->
                        scope.launch {
                            withContext(Dispatchers.IO) { database.retryConflictCollection(collectionId) }
                            reloadLocal()
                            SyncCoordinator.scheduleBackgroundSync(context)
                            SyncCoordinator.syncNow(context)
                        }
                    },
                    onCollectCredit = { collectionId, invoiceId, amountCents, method, collectedAtIso ->
                        val result = withContext(Dispatchers.IO) {
                            runCatching {
                                database.recordCreditCollectionOffline(
                                    officerId = currentSession.officerId,
                                    collectionId = collectionId,
                                    invoiceId = invoiceId,
                                    amountCents = amountCents,
                                    method = method,
                                    collectedAtIso = collectedAtIso,
                                )
                            }
                        }
                        if (result.isSuccess) {
                            SyncCoordinator.scheduleBackgroundSync(context)
                            if (syncState.isOnline && !currentSession.sessionExpired) {
                                scope.launch { SyncCoordinator.syncNow(context) }
                            }
                            reloadLocal()
                        }
                        result
                    },
                    onReprintSale = { sale ->
                        scope.launch {
                            printingSale = withContext(Dispatchers.IO) {
                                database.getSaleById(sale.id) ?: sale
                            }
                        }
                    },
                    onPrintCollection = { collection, remaining ->
                        printingCollection = collection to remaining
                    },
                    onOpenPrinterTest = { printerTestOpen = true },
                    onReauthenticate = { password, onDone ->
                        scope.launch {
                            try {
                                val baseUrl = StocklineApiClient.resolveBaseUrl(database)
                                val auth = StocklineApiClient.signIn(baseUrl, currentSession.username, password)
                                database.updateSessionToken(currentSession.officerId, auth.token, auth.expiresAt)
                                reloadLocal()
                                SyncCoordinator.syncNow(context)
                                onDone(null)
                            } catch (error: Exception) {
                                onDone(error.message ?: "Sign-in failed.")
                            }
                        }
                    },
                    onChangePassword = { currentPassword, newPassword ->
                        withContext(Dispatchers.IO) {
                            try {
                                val baseUrl = StocklineApiClient.resolveBaseUrl(database)
                                StocklineApiClient.changePassword(baseUrl, currentSession.token, currentPassword, newPassword)
                                if (CredentialVault.load(database) != null) {
                                    CredentialVault.save(database, currentSession.username, newPassword)
                                }
                                null
                            } catch (error: Exception) {
                                error.message ?: "Could not change password."
                            }
                        }
                    },
                    onSignOut = {
                        scope.launch {
                            withContext(Dispatchers.IO) {
                                val baseUrl = StocklineApiClient.resolveBaseUrl(database)
                                runCatching { StocklineApiClient.signOut(baseUrl, currentSession.token) }
                                database.clearActiveSession(currentSession.officerId)
                            }
                            reloadLocal()
                        }
                    },
                    onBackToStock = { activeTab = AppTab.STOCK },
                )
                }
            }
        }
    }
}

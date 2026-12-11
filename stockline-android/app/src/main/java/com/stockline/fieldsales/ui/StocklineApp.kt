package com.stockline.fieldsales.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.AddShoppingCart
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.NotificationsNone
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.delay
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
import com.stockline.fieldsales.receipt.ReceiptFormatter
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
    var printingReportText by remember { mutableStateOf<String?>(null) }
    var availableRoutes by remember { mutableStateOf<List<String>>(emptyList()) }
    var activeRoute by remember { mutableStateOf<String?>(null) }
    var showRoutePickerDialog by remember { mutableStateOf(false) }
    var profileSheetOpen by remember { mutableStateOf(false) }
    var showChangePasswordDialog by remember { mutableStateOf(false) }
    var showSignOutConfirmDialog by remember { mutableStateOf(false) }
    var passwordChangedSuccess by remember { mutableStateOf(false) }

    fun reloadLocal() {
        refreshTick++
    }

    fun performSignOut() {
        val active = session ?: return
        profileSheetOpen = false
        showSignOutConfirmDialog = false
        scope.launch {
            withContext(Dispatchers.IO) {
                val baseUrl = StocklineApiClient.resolveBaseUrl(database)
                runCatching { StocklineApiClient.signOut(baseUrl, active.token) }
                database.clearActiveSession(active.officerId)
            }
            session = null
            reloadLocal()
        }
    }

    LaunchedEffect(Unit) {
        SyncCoordinator.startMonitoringNetwork(context)
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME && session != null && SyncCoordinator.state.value.isOnline) {
                scope.launch { SyncCoordinator.syncNow(context) }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(session?.officerId, syncState.isOnline) {
        val active = session ?: return@LaunchedEffect
        if (!syncState.isOnline || active.sessionExpired) return@LaunchedEffect
        while (true) {
            delay(25_000L)
            if (SyncCoordinator.state.value.isOnline && session != null) {
                SyncCoordinator.syncNow(context)
            }
        }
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
                    database.getAvailableRoutes(),
                    database.getActiveRoute(),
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
            @Suppress("UNCHECKED_CAST")
            val routesLoaded = loaded[7] as List<String>
            val savedRoute = loaded[8] as String?
            availableRoutes = routesLoaded
            activeRoute = savedRoute
        } else {
            stock = emptyList()
            customers = emptyList()
            sales = emptyList()
            collections = emptyList()
            syncSummary = SyncSummary()
            availableRoutes = emptyList()
            activeRoute = null
            showRoutePickerDialog = false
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

    val activeReportText = printingReportText
    if (activeReportText != null && currentSession != null) {
        BackHandler {
            printingReportText = null
            reloadLocal()
        }
        ReceiptPrinterScreen(
            receiptText = activeReportText,
            officerName = currentSession.displayName,
            sample = false,
            saleId = null,
            onBack = {
                printingReportText = null
                reloadLocal()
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

    val routeOptions = remember(availableRoutes, currentSession.route) {
        (availableRoutes + listOf(currentSession.route))
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .distinct()
            .sorted()
    }

    if (activeRoute == null) {
        RouteSelectionScreen(
            officerName = currentSession.displayName,
            routes = routeOptions,
            isSyncing = syncState.isSyncing,
            onRefreshRoutes = { scope.launch { SyncCoordinator.syncNow(context) } },
            onSelectRoute = { chosen ->
                scope.launch {
                    withContext(Dispatchers.IO) {
                        database.setActiveRoute(chosen)
                    }
                    reloadLocal()
                }
            },
            onSignOut = {
                if (syncSummary.totalPending > 0 || syncSummary.needsReviewCount > 0) {
                    showSignOutConfirmDialog = true
                } else {
                    performSignOut()
                }
            },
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
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .clickable {
                                passwordChangedSuccess = false
                                profileSheetOpen = true
                            }
                            .padding(vertical = 4.dp, horizontal = 4.dp),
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
                                    text = if (!activeRoute.isNullOrBlank()) "${currentSession.displayName} · $activeRoute" else currentSession.displayName,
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
                        IconButton(
                            onClick = {
                                passwordChangedSuccess = false
                                profileSheetOpen = true
                            },
                        ) {
                            Icon(
                                imageVector = Icons.Default.AccountCircle,
                                contentDescription = "Profile & Account",
                                modifier = Modifier.size(26.dp),
                            )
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
        val routeFilteredCustomers = remember(customers, activeRoute) {
            val route = activeRoute?.trim().orEmpty()
            if (route.isBlank()) {
                customers
            } else {
                val tokens = route
                    .split(Regex("[-/,\\s]+"))
                    .map { it.trim() }
                    .filter { it.length >= 4 }
                customers.filter { customer ->
                    val area = customer.area.trim()
                    customer.routeName.trim().equals(route, ignoreCase = true) ||
                        area.equals(route, ignoreCase = true) ||
                        tokens.any { token -> area.contains(token, ignoreCase = true) }
                }
            }
        }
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
                    customers = routeFilteredCustomers,
                    activeRoute = activeRoute,
                    preselectedCustomer = preselectedCustomer,
                    onClearPreselectedCustomer = { preselectedCustomer = null },
                    onRegisterCustomer = { id, shopName, ownerName, area, phone, customerCode ->
                        val created = withContext(Dispatchers.IO) {
                            runCatching {
                                database.saveCustomerOffline(
                                    officerId = currentSession.officerId,
                                    id = id,
                                    shopName = shopName,
                                    ownerName = ownerName,
                                    area = area,
                                    phone = phone,
                                    customerCode = customerCode,
                                    routeName = activeRoute.orEmpty(),
                                )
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
                    customers = routeFilteredCustomers,
                    activeRoute = activeRoute,
                    onRegisterCustomer = { id, shopName, ownerName, area, phone, customerCode ->
                        scope.launch {
                            val result = withContext(Dispatchers.IO) {
                                runCatching {
                                    database.saveCustomerOffline(
                                        officerId = currentSession.officerId,
                                        id = id,
                                        shopName = shopName,
                                        ownerName = ownerName,
                                        area = area,
                                        phone = phone,
                                        customerCode = customerCode,
                                        routeName = activeRoute.orEmpty(),
                                    )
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
                    onPrintReport = { reportSales ->
                        scope.launch {
                            val (profile, cols) = withContext(Dispatchers.IO) {
                                database.getCompanyProfile() to (database.getSavedPrinter()?.paperColumns ?: 32)
                            }
                            printingReportText = ReceiptFormatter.formatSalesReport(
                                sales = reportSales,
                                officerName = currentSession.displayName,
                                routeFilter = activeRoute.orEmpty(),
                                columns = cols,
                                companyName = profile.companyName,
                                companyAddress = profile.address,
                                companyPhone = profile.phone,
                            )
                        }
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
                        if (syncSummary.totalPending > 0 || syncSummary.needsReviewCount > 0) {
                            showSignOutConfirmDialog = true
                        } else {
                            performSignOut()
                        }
                    },
                    onBackToStock = { activeTab = AppTab.STOCK },
                )
                }
            }
        }
    }

    if (profileSheetOpen) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        val initials = currentSession.displayName
            .split(Regex("\\s+"))
            .filter { it.isNotBlank() }
            .take(2)
            .joinToString("") { it.first().uppercaseChar().toString() }
            .ifBlank { "O" }

        ModalBottomSheet(
            onDismissRequest = { profileSheetOpen = false },
            sheetState = sheetState,
            containerColor = StocklineColors.CardWhite,
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                // Officer profile header card
                Surface(
                    color = StocklineColors.SurfaceBg,
                    border = BorderStroke(1.dp, StocklineColors.BorderSoft),
                    shape = RoundedCornerShape(20.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(50.dp)
                                .clip(CircleShape)
                                .background(StocklineColors.ForestGreen),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = initials,
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                                style = MaterialTheme.typography.titleMedium,
                            )
                        }
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Text(
                                    text = currentSession.displayName,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = StocklineColors.ForestGreen,
                                )
                                Icon(
                                    imageVector = Icons.Default.CheckCircle,
                                    contentDescription = null,
                                    tint = StocklineColors.PrimaryGreen,
                                    modifier = Modifier.size(16.dp),
                                )
                            }
                            Text(
                                text = listOfNotNull(
                                    "@${currentSession.username}",
                                    currentSession.route.takeIf { it.isNotBlank() },
                                    currentSession.deviceCode.takeIf { it.isNotBlank() },
                                ).joinToString(" · "),
                                style = MaterialTheme.typography.bodySmall,
                                color = StocklineColors.MutedText,
                            )
                        }
                    }
                }

                if (passwordChangedSuccess) {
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

                // Select Route / Location option
                Surface(
                    color = StocklineColors.CardWhite,
                    border = BorderStroke(1.dp, StocklineColors.BorderSoft),
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .clickable {
                            profileSheetOpen = false
                            showRoutePickerDialog = true
                        },
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(Color(0xFFDDF5E6)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Default.LocationOn,
                                contentDescription = null,
                                tint = StocklineColors.PrimaryGreen,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Active Route / Location",
                                fontWeight = FontWeight.SemiBold,
                                color = StocklineColors.ForestGreen,
                            )
                            Text(
                                text = activeRoute?.takeIf { it.isNotBlank() } ?: "All Locations",
                                style = MaterialTheme.typography.bodySmall,
                                color = StocklineColors.MutedText,
                            )
                        }
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            contentDescription = null,
                            tint = StocklineColors.MutedText,
                        )
                    }
                }

                // Change Password option
                Surface(
                    color = StocklineColors.CardWhite,
                    border = BorderStroke(1.dp, StocklineColors.BorderSoft),
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .clickable {
                            profileSheetOpen = false
                            showChangePasswordDialog = true
                        },
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(Color(0xFFDDF5E6)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Default.Lock,
                                contentDescription = null,
                                tint = StocklineColors.PrimaryGreen,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Change Password",
                                fontWeight = FontWeight.SemiBold,
                                color = StocklineColors.ForestGreen,
                            )
                            Text(
                                text = "Update your login password",
                                style = MaterialTheme.typography.bodySmall,
                                color = StocklineColors.MutedText,
                            )
                        }
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            contentDescription = null,
                            tint = StocklineColors.MutedText,
                        )
                    }
                }

                HorizontalDivider(color = StocklineColors.BorderSoft)

                // Sign Out button
                Button(
                    onClick = {
                        profileSheetOpen = false
                        if (syncSummary.totalPending > 0 || syncSummary.needsReviewCount > 0) {
                            showSignOutConfirmDialog = true
                        } else {
                            performSignOut()
                        }
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color(0xFFFBECE9),
                        contentColor = Color(0xFF9E2A1F),
                    ),
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp),
                ) {
                    Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Sign Out", fontWeight = FontWeight.Bold)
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
                        text = "Update password for ${currentSession.username} (requires internet).",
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
                                    val err = withContext(Dispatchers.IO) {
                                        try {
                                            val baseUrl = StocklineApiClient.resolveBaseUrl(database)
                                            StocklineApiClient.changePassword(baseUrl, currentSession.token, currentPw, newPw)
                                            if (CredentialVault.load(database) != null) {
                                                CredentialVault.save(database, currentSession.username, newPw)
                                            }
                                            null
                                        } catch (error: Exception) {
                                            error.message ?: "Could not change password."
                                        }
                                    }
                                    savingPw = false
                                    if (err == null) {
                                        showChangePasswordDialog = false
                                        passwordChangedSuccess = true
                                        profileSheetOpen = true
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

    if (showSignOutConfirmDialog) {
        AlertDialog(
            onDismissRequest = { showSignOutConfirmDialog = false },
            title = { Text("Unsynced records on phone") },
            text = {
                Text("You have ${syncSummary.totalPending + syncSummary.needsReviewCount} pending/review records. Signing out will return to the login screen until you sign back in.")
            },
            confirmButton = {
                Button(
                    onClick = { performSignOut() },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFB42318), contentColor = Color.White),
                ) {
                    Text("Sign out anyway")
                }
            },
            dismissButton = {
                TextButton(onClick = { showSignOutConfirmDialog = false }) {
                    Text("Cancel")
                }
            },
        )
    }

    if (showRoutePickerDialog) {
        var picked by remember(activeRoute) { mutableStateOf(activeRoute.orEmpty()) }
        AlertDialog(
            onDismissRequest = {
                showRoutePickerDialog = false
                if (activeRoute == null) {
                    scope.launch {
                        withContext(Dispatchers.IO) { database.setActiveRoute("") }
                        reloadLocal()
                    }
                }
            },
            title = { Text("Select Route / Location") },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 360.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = "Choose today's route to show only shops in that location.",
                        style = MaterialTheme.typography.bodySmall,
                        color = StocklineColors.MutedText,
                    )
                    Surface(
                        color = if (picked.isBlank()) Color(0xFFDDF5E6) else StocklineColors.SurfaceBg,
                        border = BorderStroke(1.dp, if (picked.isBlank()) StocklineColors.PrimaryGreen else StocklineColors.BorderSoft),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { picked = "" },
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            RadioButton(selected = picked.isBlank(), onClick = { picked = "" })
                            Text("All Locations", fontWeight = FontWeight.SemiBold, color = StocklineColors.ForestGreen)
                        }
                    }
                    routeOptions.forEach { routeName ->
                        val selected = picked.equals(routeName, ignoreCase = true)
                        Surface(
                            color = if (selected) Color(0xFFDDF5E6) else StocklineColors.SurfaceBg,
                            border = BorderStroke(1.dp, if (selected) StocklineColors.PrimaryGreen else StocklineColors.BorderSoft),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { picked = routeName },
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                RadioButton(selected = selected, onClick = { picked = routeName })
                                Text(routeName, fontWeight = FontWeight.Medium, color = StocklineColors.ForestGreen)
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showRoutePickerDialog = false
                        scope.launch {
                            withContext(Dispatchers.IO) {
                                database.setActiveRoute(picked)
                            }
                            reloadLocal()
                        }
                    },
                ) {
                    Text("Apply Route")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        showRoutePickerDialog = false
                        if (activeRoute == null) {
                            scope.launch {
                                withContext(Dispatchers.IO) { database.setActiveRoute("") }
                                reloadLocal()
                            }
                        }
                    },
                ) {
                    Text("Cancel")
                }
            },
        )
    }
}

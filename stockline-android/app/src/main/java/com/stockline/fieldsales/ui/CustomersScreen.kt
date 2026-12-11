package com.stockline.fieldsales.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AddShoppingCart
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.FilterAlt
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PersonOutline
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.stockline.fieldsales.model.CustomerRecord
import com.stockline.fieldsales.model.CustomerValidator
import com.stockline.fieldsales.model.SyncStatus
import java.util.UUID

private enum class CustomerSyncFilter(val label: String) {
    ALL("All"),
    SYNCED("Synced"),
    PENDING("Pending"),
    NEEDS_REVIEW("Needs Review"),
}

@Composable
fun CustomersScreen(
    customers: List<CustomerRecord>,
    activeRoute: String? = null,
    availableRoutes: List<String> = emptyList(),
    onRegisterCustomer: (id: String, shopName: String, ownerName: String, area: String, phone: String, customerCode: String, routeName: String) -> Unit,
    onSelectForSale: (CustomerRecord) -> Unit,
    onBackToStock: () -> Unit = {},
) {
    var query by remember { mutableStateOf("") }
    var statusFilter by remember { mutableStateOf(CustomerSyncFilter.ALL) }
    var filterMenuOpen by remember { mutableStateOf(false) }
    var showRegisterDialog by remember { mutableStateOf(false) }

    val syncedCount = remember(customers) { customers.count { it.syncStatus == SyncStatus.SYNCED } }
    val pendingCount = remember(customers) { customers.count { it.syncStatus == SyncStatus.PENDING } }
    val reviewCount = remember(customers) { customers.count { it.syncStatus == SyncStatus.NEEDS_REVIEW } }

    val filtered = remember(customers, query, statusFilter) {
        val q = query.trim().lowercase()
        val codeQ = q.removePrefix("#")
        val digits = q.filter(Char::isDigit)
        val exactCodeMatches = if (codeQ.isNotEmpty()) {
            customers.filter {
                val statusOk = when (statusFilter) {
                    CustomerSyncFilter.ALL -> true
                    CustomerSyncFilter.SYNCED -> it.syncStatus == SyncStatus.SYNCED
                    CustomerSyncFilter.PENDING -> it.syncStatus == SyncStatus.PENDING
                    CustomerSyncFilter.NEEDS_REVIEW -> it.syncStatus == SyncStatus.NEEDS_REVIEW
                }
                statusOk && it.customerCode.isNotBlank() && it.customerCode.trim().equals(codeQ, ignoreCase = true)
            }
        } else {
            emptyList()
        }
        if (exactCodeMatches.isNotEmpty()) {
            exactCodeMatches
        } else {
            customers.filter { customer ->
                val statusOk = when (statusFilter) {
                    CustomerSyncFilter.ALL -> true
                    CustomerSyncFilter.SYNCED -> customer.syncStatus == SyncStatus.SYNCED
                    CustomerSyncFilter.PENDING -> customer.syncStatus == SyncStatus.PENDING
                    CustomerSyncFilter.NEEDS_REVIEW -> customer.syncStatus == SyncStatus.NEEDS_REVIEW
                }
                val queryOk = q.isEmpty() ||
                    customer.customerCode.lowercase().contains(codeQ) ||
                    customer.shopName.lowercase().contains(q) ||
                    customer.ownerName.lowercase().contains(q) ||
                    customer.area.lowercase().contains(q) ||
                    (digits.isNotEmpty() && customer.phone.filter(Char::isDigit).contains(digits))
                statusOk && queryOk
            }
        }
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
                verticalArrangement = Arrangement.spacedBy(12.dp),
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
                                text = "Customers (${customers.size})",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                color = Color.White,
                            )
                            Text(
                                text = "Manage shops, contacts and sales",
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
                            .clickable { showRegisterDialog = true },
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            Icon(Icons.Default.Storefront, contentDescription = null, tint = StocklineColors.ForestGreen, modifier = Modifier.size(16.dp))
                            Text("Add Shop", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = StocklineColors.ForestGreen)
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    CustomerSummaryTile(
                        icon = Icons.Default.Group,
                        label = "Total\nCustomers",
                        count = "${customers.size}",
                        bg = Color(0xFFF3FAF5),
                        fg = StocklineColors.ForestGreen,
                        iconTint = StocklineColors.PrimaryGreen,
                        selected = statusFilter == CustomerSyncFilter.ALL,
                        onClick = { statusFilter = CustomerSyncFilter.ALL },
                        modifier = Modifier.weight(1.1f),
                    )
                    CustomerSummaryTile(
                        icon = Icons.Default.CheckCircle,
                        label = "Synced",
                        count = "$syncedCount",
                        bg = Color(0xFFE3F4EA),
                        fg = StocklineColors.SuccessFg,
                        iconTint = Color(0xFF1A8754),
                        selected = statusFilter == CustomerSyncFilter.SYNCED,
                        onClick = { statusFilter = CustomerSyncFilter.SYNCED },
                        modifier = Modifier.weight(0.95f),
                    )
                    CustomerSummaryTile(
                        icon = Icons.Default.Schedule,
                        label = "Pending",
                        count = "$pendingCount",
                        bg = Color(0xFFFDF2DA),
                        fg = StocklineColors.WarningFg,
                        iconTint = Color(0xFFC47A16),
                        selected = statusFilter == CustomerSyncFilter.PENDING,
                        onClick = { statusFilter = CustomerSyncFilter.PENDING },
                        modifier = Modifier.weight(0.95f),
                    )
                    CustomerSummaryTile(
                        icon = Icons.Default.Warning,
                        label = "Needs Review",
                        count = "$reviewCount",
                        bg = Color(0xFFFBEAE8),
                        fg = StocklineColors.ErrorFg,
                        iconTint = Color(0xFFC63D2F),
                        selected = statusFilter == CustomerSyncFilter.NEEDS_REVIEW,
                        onClick = { statusFilter = CustomerSyncFilter.NEEDS_REVIEW },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }

        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text("Search shop, owner, area or phone", color = StocklineColors.MutedText) },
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
                        color = if (statusFilter == CustomerSyncFilter.ALL) Color.White else StocklineColors.SuccessBg,
                        border = BorderStroke(
                            1.dp,
                            if (statusFilter == CustomerSyncFilter.ALL) StocklineColors.BorderSoft else StocklineColors.PrimaryGreen,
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
                                contentDescription = "Filter customers",
                                tint = StocklineColors.PrimaryGreen,
                                modifier = Modifier.size(22.dp),
                            )
                        }
                    }

                    DropdownMenu(
                        expanded = filterMenuOpen,
                        onDismissRequest = { filterMenuOpen = false },
                    ) {
                        CustomerSyncFilter.entries.forEach { option ->
                            DropdownMenuItem(
                                text = { Text(option.label) },
                                onClick = {
                                    statusFilter = option
                                    filterMenuOpen = false
                                },
                            )
                        }
                    }
                }
            }
        }

        if (filtered.isEmpty()) {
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
                        text = if (customers.isEmpty()) {
                            "No customers yet. Tap Add Shop to register one offline or online."
                        } else {
                            "No customers match your current filter."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = StocklineColors.MutedText,
                        modifier = Modifier.padding(20.dp),
                    )
                }
            }
        }

        items(filtered, key = { it.id }) { customer ->
            val (badgeBg, badgeTint) = when (customer.syncStatus) {
                SyncStatus.SYNCED -> Color(0xFFDFF4E7) to StocklineColors.PrimaryGreen
                SyncStatus.PENDING -> Color(0xFFFDF0D4) to Color(0xFF9A5C12)
                SyncStatus.NEEDS_REVIEW -> Color(0xFFFBE7E5) to StocklineColors.ErrorFg
            }
            Card(
                colors = CardDefaults.cardColors(containerColor = Color.White),
                border = BorderStroke(1.dp, StocklineColors.BorderSoft),
                elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.Top,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(badgeBg),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Default.Storefront,
                                contentDescription = null,
                                tint = badgeTint,
                                modifier = Modifier.size(22.dp),
                            )
                        }

                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    text = if (customer.customerCode.isNotBlank()) "#${customer.customerCode} · ${customer.shopName}" else customer.shopName,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = StocklineColors.ForestGreen,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )
                                Spacer(Modifier.width(6.dp))
                                SyncStatusBadge(customer.syncStatus)
                            }

                            if (customer.ownerName.isNotBlank()) {
                                CustomerMetaRow(icon = Icons.Default.PersonOutline, text = customer.ownerName)
                            }
                            if (customer.area.isNotBlank()) {
                                CustomerMetaRow(icon = Icons.Default.LocationOn, text = customer.area)
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                CustomerMetaRow(
                                    icon = Icons.Default.Phone,
                                    text = customer.phone,
                                    modifier = Modifier.weight(1f),
                                )
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    OutlinedButton(
                                        onClick = { onSelectForSale(customer) },
                                        shape = RoundedCornerShape(20.dp),
                                        border = BorderStroke(1.dp, Color(0xFFBBD6C6)),
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                                        modifier = Modifier.height(34.dp),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.AddShoppingCart,
                                            contentDescription = null,
                                            tint = StocklineColors.PrimaryGreen,
                                            modifier = Modifier.size(15.dp),
                                        )
                                        Spacer(Modifier.width(5.dp))
                                        Text("New Sale", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = StocklineColors.ForestGreen)
                                    }
                                    IconButton(
                                        onClick = { onSelectForSale(customer) },
                                        modifier = Modifier.size(28.dp),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.MoreVert,
                                            contentDescription = "Select shop",
                                            tint = StocklineColors.MutedText,
                                            modifier = Modifier.size(18.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }

                    if (!customer.syncError.isNullOrBlank()) {
                        Text(
                            text = customer.syncError,
                            style = MaterialTheme.typography.bodySmall,
                            color = StocklineColors.ErrorFg,
                        )
                    }
                }
            }
        }
    }

    if (showRegisterDialog) {
        RegisterCustomerDialog(
            defaultRoute = activeRoute.orEmpty(),
            availableRoutes = availableRoutes,
            onDismiss = { showRegisterDialog = false },
            onConfirm = { shopName, ownerName, area, phone, customerCode, routeName ->
                onRegisterCustomer(UUID.randomUUID().toString(), shopName, ownerName, area, phone, customerCode, routeName)
                showRegisterDialog = false
            },
        )
    }
}

@Composable
private fun CustomerSummaryTile(
    icon: ImageVector,
    label: String,
    count: String,
    bg: Color,
    fg: Color,
    iconTint: Color,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        color = bg,
        border = BorderStroke(
            width = if (selected) 1.8.dp else 1.dp,
            color = if (selected) StocklineColors.PrimaryGreen else Color(0x22092E25),
        ),
        shape = RoundedCornerShape(14.dp),
        shadowElevation = 2.dp,
        modifier = modifier
            .height(92.dp)
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Icon(icon, contentDescription = null, tint = iconTint, modifier = Modifier.size(18.dp))
            Text(
                text = label,
                fontSize = 10.sp,
                lineHeight = 12.sp,
                fontWeight = FontWeight.Medium,
                color = fg.copy(alpha = 0.85f),
                maxLines = 2,
            )
            Text(
                text = count,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                color = StocklineColors.ForestGreen,
            )
        }
    }
}

@Composable
private fun CustomerMetaRow(
    icon: ImageVector,
    text: String,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Icon(icon, contentDescription = null, tint = StocklineColors.MutedText, modifier = Modifier.size(14.dp))
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall,
            color = StocklineColors.MutedText,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
fun RegisterCustomerDialog(
    defaultRoute: String = "",
    availableRoutes: List<String> = emptyList(),
    onDismiss: () -> Unit,
    onConfirm: (shopName: String, ownerName: String, area: String, phone: String, customerCode: String, routeName: String) -> Unit,
) {
    var customerCode by remember { mutableStateOf("") }
    var selectedRoute by remember(defaultRoute) { mutableStateOf(defaultRoute) }
    var routeMenuOpen by remember { mutableStateOf(false) }
    var shopName by remember { mutableStateOf("") }
    var ownerName by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }
    var area by remember { mutableStateOf("") }

    val routeChoices = remember(availableRoutes, defaultRoute) {
        (availableRoutes + listOf(defaultRoute))
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .distinct()
    }
    val valid = shopName.isNotBlank() && CustomerValidator.isValidPhone(phone)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Register shop") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(modifier = Modifier.fillMaxWidth()) {
                    OutlinedTextField(
                        value = selectedRoute.ifBlank { "Unassigned" },
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Route *") },
                        trailingIcon = {
                            Icon(Icons.Default.KeyboardArrowDown, contentDescription = "Choose route")
                        },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Box(
                        modifier = Modifier
                            .matchParentSize()
                            .clickable { routeMenuOpen = true },
                    )
                    DropdownMenu(
                        expanded = routeMenuOpen,
                        onDismissRequest = { routeMenuOpen = false },
                    ) {
                        DropdownMenuItem(
                            text = { Text("Unassigned") },
                            onClick = {
                                selectedRoute = ""
                                routeMenuOpen = false
                            },
                        )
                        routeChoices.forEach { route ->
                            DropdownMenuItem(
                                text = { Text(route) },
                                onClick = {
                                    selectedRoute = route
                                    routeMenuOpen = false
                                },
                            )
                        }
                    }
                }
                OutlinedTextField(
                    value = customerCode,
                    onValueChange = { customerCode = it },
                    label = { Text("Shop code / number (optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = shopName,
                    onValueChange = { shopName = it },
                    label = { Text("Shop name *") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = ownerName,
                    onValueChange = { ownerName = it },
                    label = { Text("Owner name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = phone,
                    onValueChange = { phone = it },
                    label = { Text("Phone (7–15 digits) *") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = area,
                    onValueChange = { area = it },
                    label = { Text("Area / address") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            Button(
                enabled = valid,
                onClick = {
                    onConfirm(
                        shopName,
                        ownerName,
                        area,
                        phone,
                        customerCode.trim(),
                        selectedRoute.trim(),
                    )
                },
            ) {
                Text("Save offline & sync")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}

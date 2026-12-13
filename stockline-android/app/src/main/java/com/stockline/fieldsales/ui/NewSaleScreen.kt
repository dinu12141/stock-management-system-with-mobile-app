package com.stockline.fieldsales.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AddCircleOutline
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.stockline.fieldsales.model.CustomerRecord
import com.stockline.fieldsales.model.LocalSaleRecord
import com.stockline.fieldsales.model.MoneyFormat
import com.stockline.fieldsales.model.PaymentMethod
import com.stockline.fieldsales.model.StockItem
import java.util.UUID
import kotlinx.coroutines.launch

@Composable
fun NewSaleScreen(
    stock: List<StockItem>,
    customers: List<CustomerRecord>,
    activeRoute: String? = null,
    availableRoutes: List<String> = emptyList(),
    preselectedCustomer: CustomerRecord?,
    onClearPreselectedCustomer: () -> Unit,
    onRegisterCustomer: suspend (id: String, shopName: String, ownerName: String, area: String, phone: String, customerCode: String, routeName: String) -> CustomerRecord?,
    onConfirmSale: suspend (
        saleId: String,
        customerId: String,
        method: PaymentMethod,
        paidCents: Long,
        lines: List<Pair<String, Int>>,
    ) -> Result<LocalSaleRecord>,
    onPrintReceipt: (LocalSaleRecord) -> Unit,
    onBackToStock: () -> Unit = {},
    onOpenPrinter: () -> Unit = {},
) {
    val scope = rememberCoroutineScope()
    var savingSale by remember { mutableStateOf(false) }
    var draftSaleId by remember { mutableStateOf(UUID.randomUUID().toString()) }
    var selectedCustomer by remember { mutableStateOf(preselectedCustomer) }
    var customerSearch by remember { mutableStateOf("") }
    var customerPickerExpanded by remember { mutableStateOf(preselectedCustomer == null) }
    var showRegisterDialog by remember { mutableStateOf(false) }

    var productSearch by remember { mutableStateOf("") }
    var quantities by remember { mutableStateOf<Map<String, Int>>(emptyMap()) }
    var paymentMethod by remember { mutableStateOf(PaymentMethod.CASH) }
    var downPaymentInput by remember { mutableStateOf("") }
    var creditTerm by remember { mutableStateOf("30 Days") }
    var creditTermMenuOpen by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var confirmedReceipt by remember { mutableStateOf<LocalSaleRecord?>(null) }
    val productSearchFocus = remember { FocusRequester() }

    LaunchedEffect(preselectedCustomer) {
        if (preselectedCustomer != null) {
            selectedCustomer = preselectedCustomer
            customerPickerExpanded = false
            confirmedReceipt = null
            onClearPreselectedCustomer()
        }
    }

    val billableProducts = remember(stock) {
        stock.filter { it.priceCents != null && it.sellableQuantity > 0 }
    }
    val filteredProducts = remember(billableProducts, productSearch) {
        val q = productSearch.trim().lowercase()
        if (q.isEmpty()) billableProducts
        else billableProducts.filter {
            it.name.lowercase().contains(q) ||
                it.sku.lowercase().contains(q) ||
                (it.barcode?.lowercase()?.contains(q) == true) ||
                (it.category?.lowercase()?.contains(q) == true)
        }
    }

    val filteredCustomers = remember(customers, customerSearch) {
        val q = customerSearch.trim().lowercase()
        val list = if (q.isEmpty()) customers
        else {
            val digits = q.filter(Char::isDigit)
            val codeQ = q.removePrefix("#")
            val exactCodeMatch = customers.firstOrNull {
                it.customerCode.isNotBlank() && it.customerCode.trim().equals(codeQ, ignoreCase = true)
            }
            if (exactCodeMatch != null) {
                listOf(exactCodeMatch)
            } else {
                customers.filter {
                    it.customerCode.lowercase().contains(codeQ) ||
                        it.shopName.lowercase().contains(q) ||
                        it.ownerName.lowercase().contains(q) ||
                        it.area.lowercase().contains(q) ||
                        (digits.isNotEmpty() && it.phone.filter(Char::isDigit).contains(digits))
                }
            }
        }
        list.take(100)
    }

    val selectedLines = remember(billableProducts, quantities) {
        billableProducts.mapNotNull { product ->
            val qty = quantities[product.sku] ?: 0
            if (qty > 0) product to qty else null
        }
    }

    val totalCents = remember(selectedLines) {
        selectedLines.fold(0L) { acc, (product, qty) ->
            val line = qty.toLong() * (product.priceCents ?: 0).toLong()
            if (line > MoneyFormat.MONEY_LIMIT_CENTS || acc > MoneyFormat.MONEY_LIMIT_CENTS - line) {
                Long.MAX_VALUE
            } else {
                acc + line
            }
        }
    }

    val paidCents = remember(paymentMethod, downPaymentInput, totalCents) {
        if (paymentMethod == PaymentMethod.CASH) {
            totalCents
        } else {
            MoneyFormat.parseLkrToCents(downPaymentInput)
        }
    }

    val canConfirm = selectedCustomer != null &&
        selectedLines.size in 1..50 &&
        totalCents in 1..MoneyFormat.MONEY_LIMIT_CENTS &&
        selectedLines.all { (product, qty) -> qty.toLong() <= product.sellableQuantity } &&
        paidCents != null &&
        paidCents in 0L..totalCents

    confirmedReceipt?.let { receipt ->
        ConfirmedReceiptView(
            receipt = receipt,
            onPrint = { onPrintReceipt(receipt) },
            onStartNextSale = {
                confirmedReceipt = null
                selectedCustomer = null
                customerPickerExpanded = true
                quantities = emptyMap()
                paymentMethod = PaymentMethod.CASH
                downPaymentInput = ""
                errorMessage = null
                draftSaleId = UUID.randomUUID().toString()
            },
        )
        return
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
                    ) {
                        IconButton(
                            onClick = onBackToStock,
                            modifier = Modifier.size(34.dp),
                        ) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = Color.White)
                        }
                        Column {
                            Text(
                                text = "New Sale",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                color = Color.White,
                            )
                            Text(
                                text = "Create a sale (works offline)",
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
                            .clickable { runCatching { productSearchFocus.requestFocus() } },
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            Icon(Icons.Default.QrCodeScanner, contentDescription = null, tint = StocklineColors.ForestGreen, modifier = Modifier.size(16.dp))
                            Text("Scan", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = StocklineColors.ForestGreen)
                        }
                    }
                }

                Card(
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    border = BorderStroke(1.dp, StocklineColors.BorderSoft),
                    elevation = CardDefaults.cardElevation(defaultElevation = 4.dp),
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        val activeCustomer = selectedCustomer
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable { customerPickerExpanded = !customerPickerExpanded },
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(40.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(Color(0xFFDDF5E6)),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(Icons.Default.Storefront, contentDescription = null, tint = StocklineColors.PrimaryGreen, modifier = Modifier.size(20.dp))
                                }
                                Column(Modifier.weight(1f)) {
                                    Text("1. Customer", style = MaterialTheme.typography.labelSmall, color = StocklineColors.MutedText)
                                    Text(
                                        text = when {
                                            activeCustomer == null -> "Select a customer shop"
                                            activeCustomer.customerCode.isNotBlank() -> "#${activeCustomer.customerCode} · ${activeCustomer.shopName}"
                                            else -> activeCustomer.shopName
                                        },
                                        fontWeight = FontWeight.Bold,
                                        color = StocklineColors.ForestGreen,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    if (activeCustomer != null) {
                                        Text(
                                            text = listOf(activeCustomer.area, activeCustomer.phone).filter { it.isNotBlank() }.joinToString(" · "),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = StocklineColors.MutedText,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                                Icon(
                                    imageVector = Icons.Default.KeyboardArrowDown,
                                    contentDescription = "Choose customer",
                                    tint = StocklineColors.MutedText,
                                )
                            }

                            Spacer(Modifier.width(6.dp))

                            OutlinedButton(
                                onClick = { showRegisterDialog = true },
                                shape = RoundedCornerShape(20.dp),
                                border = BorderStroke(1.dp, Color(0xFFBBD6C6)),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                modifier = Modifier.height(36.dp),
                            ) {
                                Text("+ Register Shop", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = StocklineColors.ForestGreen)
                            }
                        }

                        if (customerPickerExpanded || activeCustomer == null) {
                            OutlinedTextField(
                                value = customerSearch,
                                onValueChange = { next ->
                                    customerSearch = next
                                    val trimmed = next.trim().removePrefix("#")
                                    if (trimmed.isNotEmpty()) {
                                        val exact = customers.firstOrNull {
                                            it.customerCode.isNotBlank() && it.customerCode.trim().equals(trimmed, ignoreCase = true)
                                        }
                                        if (exact != null) {
                                            selectedCustomer = exact
                                            customerPickerExpanded = false
                                            errorMessage = null
                                        }
                                    }
                                },
                                placeholder = { Text("Enter shop code, name or phone") },
                                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                                singleLine = true,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth(),
                            )
                            if (filteredCustomers.isEmpty()) {
                                Text(
                                    text = "No matching shops. Tap + Register Shop to add one.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = StocklineColors.MutedText,
                                )
                            } else {
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    filteredCustomers.forEach { customer ->
                                        val isCurrent = customer.id == activeCustomer?.id
                                        Surface(
                                            color = if (isCurrent) StocklineColors.SuccessBg else StocklineColors.SurfaceBg,
                                            border = BorderStroke(1.dp, if (isCurrent) StocklineColors.PrimaryGreen else StocklineColors.BorderSoft),
                                            shape = RoundedCornerShape(10.dp),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clickable {
                                                    selectedCustomer = customer
                                                    customerPickerExpanded = false
                                                    errorMessage = null
                                                },
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(10.dp),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically,
                                            ) {
                                                Column(Modifier.weight(1f)) {
                                                    Text(
                                                        text = if (customer.customerCode.isNotBlank()) "#${customer.customerCode} · ${customer.shopName}" else customer.shopName,
                                                        fontWeight = FontWeight.SemiBold,
                                                        color = StocklineColors.ForestGreen,
                                                    )
                                                    Text(
                                                        listOf(customer.area, customer.phone).filter { it.isNotBlank() }.joinToString(" · "),
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = StocklineColors.MutedText,
                                                    )
                                                }
                                                SyncStatusBadge(customer.syncStatus)
                                            }
                                        }
                                    }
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
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "2. Select Products",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = StocklineColors.ForestGreen,
                    )
                    OutlinedButton(
                        onClick = {
                            productSearch = ""
                            runCatching { productSearchFocus.requestFocus() }
                        },
                        shape = RoundedCornerShape(20.dp),
                        border = BorderStroke(1.dp, Color(0xFFBBD6C6)),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                        modifier = Modifier.height(34.dp),
                    ) {
                        Icon(Icons.Default.AddCircleOutline, contentDescription = null, tint = StocklineColors.PrimaryGreen, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(5.dp))
                        Text("Add Item", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = StocklineColors.ForestGreen)
                    }
                }

                OutlinedTextField(
                    value = productSearch,
                    onValueChange = { productSearch = it },
                    placeholder = { Text("Search product, SKU or barcode", color = StocklineColors.MutedText) },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = StocklineColors.MutedText) },
                    trailingIcon = {
                        Box(
                            modifier = Modifier
                                .padding(end = 6.dp)
                                .size(34.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(Color(0xFFE3F5EB))
                                .clickable { runCatching { productSearchFocus.requestFocus() } },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(Icons.Default.QrCodeScanner, contentDescription = "Barcode", tint = StocklineColors.PrimaryGreen, modifier = Modifier.size(18.dp))
                        }
                    },
                    shape = RoundedCornerShape(26.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        unfocusedContainerColor = Color.White,
                        focusedContainerColor = Color.White,
                        unfocusedBorderColor = StocklineColors.BorderSoft,
                        focusedBorderColor = StocklineColors.PrimaryGreen,
                    ),
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRequester(productSearchFocus),
                )
            }
        }

        if (filteredProducts.isEmpty()) {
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
                        text = if (billableProducts.isEmpty()) "No priced products with available stock." else "No products match \"$productSearch\".",
                        style = MaterialTheme.typography.bodyMedium,
                        color = StocklineColors.MutedText,
                        modifier = Modifier.padding(16.dp),
                    )
                }
            }
        }

        items(filteredProducts, key = { it.sku }) { product ->
            val currentQty = quantities[product.sku] ?: 0
            val maxQty = product.sellableQuantity.coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = if (currentQty > 0) Color(0xFFF6FCF8) else Color.White,
                ),
                border = BorderStroke(
                    width = if (currentQty > 0) 1.5.dp else 1.dp,
                    color = if (currentQty > 0) StocklineColors.PrimaryGreen else StocklineColors.BorderSoft,
                ),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    ProductCategoryThumbnail(category = product.category, productName = product.name)

                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = product.name,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = StocklineColors.ForestGreen,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = buildString {
                                append("SKU: ${product.sku}")
                                if (!product.category.isNullOrBlank()) append(" · ${product.category}")
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = StocklineColors.MutedText,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = "${MoneyFormat.formatLkr((product.priceCents ?: 0).toLong())} / pc",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Bold,
                            color = StocklineColors.PrimaryGreen,
                        )
                    }

                    Column(
                        horizontalAlignment = Alignment.End,
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(28.dp)
                                    .clip(CircleShape)
                                    .border(1.dp, StocklineColors.BorderSoft, CircleShape)
                                    .background(Color.White)
                                    .clickable(enabled = currentQty > 0) {
                                        val next = (currentQty - 1).coerceAtLeast(0)
                                        quantities = if (next == 0) quantities - product.sku else quantities + (product.sku to next)
                                    },
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    Icons.Default.Remove,
                                    contentDescription = "Decrease quantity",
                                    tint = if (currentQty > 0) StocklineColors.DarkText else Color(0xFFB5C7BF),
                                    modifier = Modifier.size(16.dp),
                                )
                            }

                            Box(
                                modifier = Modifier
                                    .width(42.dp)
                                    .height(30.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .border(
                                        1.dp,
                                        if (currentQty > 0) StocklineColors.PrimaryGreen else StocklineColors.BorderSoft,
                                        RoundedCornerShape(8.dp),
                                    )
                                    .background(Color.White),
                                contentAlignment = Alignment.Center,
                            ) {
                                BasicTextField(
                                    value = if (currentQty == 0) "" else currentQty.toString(),
                                    onValueChange = { raw ->
                                        val digits = raw.filter(Char::isDigit)
                                        val parsed = digits.toIntOrNull() ?: 0
                                        val clamped = parsed.coerceIn(0, maxQty)
                                        quantities = if (clamped == 0) quantities - product.sku else quantities + (product.sku to clamped)
                                    },
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    textStyle = TextStyle(
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 14.sp,
                                        color = StocklineColors.ForestGreen,
                                        textAlign = TextAlign.Center,
                                    ),
                                    decorationBox = { inner ->
                                        Box(contentAlignment = Alignment.Center) {
                                            if (currentQty == 0) {
                                                Text("0", fontSize = 14.sp, color = Color(0xFF9EB3A8))
                                            }
                                            inner()
                                        }
                                    },
                                )
                            }

                            Box(
                                modifier = Modifier
                                    .size(28.dp)
                                    .clip(CircleShape)
                                    .border(1.dp, StocklineColors.BorderSoft, CircleShape)
                                    .background(Color.White)
                                    .clickable(enabled = currentQty < maxQty) {
                                        val next = (currentQty + 1).coerceAtMost(maxQty)
                                        quantities = quantities + (product.sku to next)
                                    },
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    Icons.Default.Add,
                                    contentDescription = "Increase quantity",
                                    tint = if (currentQty < maxQty) StocklineColors.DarkText else Color(0xFFB5C7BF),
                                    modifier = Modifier.size(16.dp),
                                )
                            }

                            IconButton(
                                onClick = { quantities = quantities - product.sku },
                                enabled = currentQty > 0,
                                modifier = Modifier.size(26.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Default.DeleteOutline,
                                    contentDescription = "Remove item",
                                    tint = if (currentQty > 0) StocklineColors.PrimaryGreen else Color(0xFFB5C7BF),
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }

                        if (currentQty > 0) {
                            Text(
                                text = "Line: ${MoneyFormat.formatLkr(currentQty.toLong() * (product.priceCents ?: 0).toLong())}",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = StocklineColors.PrimaryGreen,
                            )
                        }
                    }
                }
            }
        }

        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = Color.White),
                border = BorderStroke(1.dp, StocklineColors.BorderSoft),
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text("3. Payment & Confirm", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = StocklineColors.ForestGreen)

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        PaymentModeTile(
                            selected = paymentMethod == PaymentMethod.CASH,
                            label = "Cash (Full)",
                            isCheckSelected = false,
                            onClick = { paymentMethod = PaymentMethod.CASH },
                            modifier = Modifier.weight(1f),
                        )
                        PaymentModeTile(
                            selected = paymentMethod == PaymentMethod.CREDIT,
                            label = "Credit",
                            isCheckSelected = true,
                            onClick = { paymentMethod = PaymentMethod.CREDIT },
                            modifier = Modifier.weight(1f),
                        )
                    }

                    if (paymentMethod == PaymentMethod.CREDIT) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.Top,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text("Down Payment (LKR)", fontSize = 11.sp, color = StocklineColors.MutedText)
                                OutlinedTextField(
                                    value = downPaymentInput,
                                    onValueChange = { downPaymentInput = it },
                                    placeholder = { Text("0.00") },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                    singleLine = true,
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                            VerticalDivider(color = StocklineColors.BorderSoft, modifier = Modifier.height(68.dp))
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text("Credit Terms (optional)", fontSize = 11.sp, color = StocklineColors.MutedText)
                                Box {
                                    Surface(
                                        color = Color(0xFFF6FAF7),
                                        border = BorderStroke(1.dp, Color(0xFFD2E2D8)),
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(54.dp)
                                            .clip(RoundedCornerShape(12.dp))
                                            .clickable { creditTermMenuOpen = true },
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 12.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                            ) {
                                                Icon(Icons.Default.CalendarToday, contentDescription = null, tint = StocklineColors.MutedText, modifier = Modifier.size(14.dp))
                                                Text(creditTerm, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                                            }
                                            Icon(Icons.Default.KeyboardArrowDown, contentDescription = null, tint = StocklineColors.MutedText, modifier = Modifier.size(18.dp))
                                        }
                                    }
                                    DropdownMenu(
                                        expanded = creditTermMenuOpen,
                                        onDismissRequest = { creditTermMenuOpen = false },
                                    ) {
                                        listOf("7 Days", "15 Days", "30 Days", "45 Days", "60 Days").forEach { term ->
                                            DropdownMenuItem(
                                                text = { Text(term) },
                                                onClick = {
                                                    creditTerm = term
                                                    creditTermMenuOpen = false
                                                },
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    Surface(
                        color = Color(0xFFF3FAF5),
                        border = BorderStroke(1.dp, Color(0xFFDDEBE2)),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.Top,
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(32.dp)
                                    .clip(RoundedCornerShape(9.dp))
                                    .background(Color(0xFFD9F3E3)),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(Icons.AutoMirrored.Filled.ReceiptLong, contentDescription = null, tint = StocklineColors.PrimaryGreen, modifier = Modifier.size(18.dp))
                            }
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text("Items (${selectedLines.size} SKU)", color = StocklineColors.MutedText, fontSize = 13.sp)
                                    Text("${selectedLines.sumOf { it.second }} pcs", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                                }
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text("Total", fontWeight = FontWeight.Bold, fontSize = 15.sp, color = StocklineColors.ForestGreen)
                                    Text(
                                        text = if (totalCents == Long.MAX_VALUE) "Limit exceeded" else MoneyFormat.formatLkr(totalCents),
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 15.sp,
                                        color = StocklineColors.PrimaryGreen,
                                    )
                                }
                                if (paymentMethod == PaymentMethod.CREDIT && paidCents != null && totalCents in 1..MoneyFormat.MONEY_LIMIT_CENTS) {
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                        Text("Down Payment", color = StocklineColors.MutedText, fontSize = 13.sp)
                                        Text(MoneyFormat.formatLkr(paidCents), fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                                    }
                                    Surface(
                                        color = Color(0xFFFCF2DA),
                                        shape = RoundedCornerShape(8.dp),
                                        modifier = Modifier.fillMaxWidth(),
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 10.dp, vertical = 7.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                        ) {
                                            Text("Credit Balance", fontWeight = FontWeight.Bold, color = Color(0xFF834713), fontSize = 13.sp)
                                            Text(
                                                text = MoneyFormat.formatLkr((totalCents - paidCents).coerceAtLeast(0L)),
                                                fontWeight = FontWeight.Bold,
                                                color = Color(0xFF834713),
                                                fontSize = 14.sp,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    if (errorMessage != null) {
                        Surface(
                            color = StocklineColors.ErrorBg,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                text = errorMessage!!,
                                color = StocklineColors.ErrorFg,
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.padding(10.dp),
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        val ctaBrush = if (canConfirm) {
                            Brush.horizontalGradient(listOf(Color(0xFF198D60), Color(0xFF0A543E)))
                        } else {
                            Brush.horizontalGradient(listOf(Color(0xFF93B3A5), Color(0xFF7B9D8F)))
                        }
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(50.dp)
                                .clip(RoundedCornerShape(25.dp))
                                .background(ctaBrush)
                                .clickable(enabled = canConfirm && !savingSale) {
                                    val customer = selectedCustomer ?: return@clickable
                                    val amount = paidCents ?: return@clickable
                                    val lines = selectedLines.map { (product, qty) -> product.sku to qty }
                                    savingSale = true
                                    scope.launch {
                                        onConfirmSale(draftSaleId, customer.id, paymentMethod, amount, lines)
                                            .onSuccess { record ->
                                                errorMessage = null
                                                confirmedReceipt = record
                                            }
                                            .onFailure { err ->
                                                errorMessage = err.message ?: "Could not confirm sale."
                                            }
                                        savingSale = false
                                    }
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Icon(Icons.Default.Check, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                                Text("Confirm & Save Offline", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                            }
                        }

                        Surface(
                            color = Color(0xFFDDF5E6),
                            border = BorderStroke(1.dp, StocklineColors.BorderSoft),
                            shape = CircleShape,
                            modifier = Modifier
                                .size(50.dp)
                                .clip(CircleShape)
                                .clickable(onClick = onOpenPrinter),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Default.Print,
                                    contentDescription = "Open Bluetooth printer",
                                    tint = StocklineColors.PrimaryGreen,
                                    modifier = Modifier.size(22.dp),
                                )
                            }
                        }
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
                scope.launch {
                    val created = onRegisterCustomer(UUID.randomUUID().toString(), shopName, ownerName, area, phone, customerCode, routeName)
                    if (created != null) {
                        selectedCustomer = created
                        customerPickerExpanded = false
                    }
                    showRegisterDialog = false
                }
            },
        )
    }
}

@Composable
private fun PaymentModeTile(
    selected: Boolean,
    label: String,
    isCheckSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        color = if (selected) Color(0xFFDDF5E6) else Color(0xFFF6FAF7),
        border = BorderStroke(if (selected) 1.5.dp else 1.dp, if (selected) StocklineColors.PrimaryGreen else StocklineColors.BorderSoft),
        shape = RoundedCornerShape(12.dp),
        modifier = modifier
            .height(42.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
            modifier = Modifier.padding(horizontal = 10.dp),
        ) {
            Icon(
                imageVector = if (selected && isCheckSelected) Icons.Default.Check else Icons.Default.Payments,
                contentDescription = null,
                tint = if (selected) StocklineColors.ForestGreen else StocklineColors.MutedText,
                modifier = Modifier.size(16.dp),
            )
            Spacer(Modifier.width(6.dp))
            Text(
                text = label,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                color = if (selected) StocklineColors.ForestGreen else StocklineColors.DarkText,
                fontSize = 13.sp,
            )
        }
    }
}

@Composable
private fun ConfirmedReceiptView(
    receipt: LocalSaleRecord,
    onPrint: () -> Unit,
    onStartNextSale: () -> Unit,
) {
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFFEAF3ED)),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = Color.White),
                border = BorderStroke(1.dp, StocklineColors.BorderSoft),
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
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
                            Icon(Icons.Default.CheckCircle, contentDescription = null, tint = StocklineColors.PrimaryGreen)
                            Text("Sale confirmed", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                        }
                        SyncStatusBadge(receipt.syncStatus)
                    }

                    Text(receipt.receiptRef, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, color = StocklineColors.ForestGreen)
                    Text(
                        text = listOf(receipt.shopName, receipt.shopArea).filter { it.isNotBlank() }.joinToString(" · "),
                        style = MaterialTheme.typography.bodyLarge,
                    )
                    HorizontalDivider(color = StocklineColors.BorderSoft)

                    receipt.lines.forEach { line ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(line.name, fontWeight = FontWeight.Medium)
                                Text(
                                    "${line.quantity} × ${MoneyFormat.formatLkr(line.priceCents.toLong())}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = StocklineColors.MutedText,
                                )
                            }
                            Text(MoneyFormat.formatLkr(line.lineTotalCents), fontWeight = FontWeight.SemiBold)
                        }
                    }

                    HorizontalDivider(color = StocklineColors.BorderSoft)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Total", fontWeight = FontWeight.Bold)
                        Text(MoneyFormat.formatLkr(receipt.totalCents), fontWeight = FontWeight.Bold)
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(if (receipt.method == PaymentMethod.CASH) "Paid (Cash)" else "Down payment")
                        Text(MoneyFormat.formatLkr(receipt.paidCents))
                    }
                    if (receipt.outstandingCents > 0L) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Outstanding", color = StocklineColors.WarningFg)
                            Text(MoneyFormat.formatLkr(receipt.outstandingCents), color = StocklineColors.WarningFg, fontWeight = FontWeight.Bold)
                        }
                    }

                    Button(
                        onClick = onPrint,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp),
                    ) {
                        Icon(Icons.Default.Print, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.size(8.dp))
                        Text(if (receipt.printCount > 0) "Reprint Receipt (Copy)" else "Print Bluetooth Receipt")
                    }

                    OutlinedButton(
                        onClick = onStartNextSale,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("Start Next Sale")
                    }
                }
            }
        }
    }
}

package com.stockline.fieldsales.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.stockline.fieldsales.model.CustomerRecord
import com.stockline.fieldsales.model.LocalSaleRecord
import com.stockline.fieldsales.model.MoneyFormat
import com.stockline.fieldsales.model.PaymentMethod
import com.stockline.fieldsales.model.StockItem
import java.util.UUID

@Composable
fun NewSaleScreen(
    stock: List<StockItem>,
    customers: List<CustomerRecord>,
    preselectedCustomer: CustomerRecord?,
    onClearPreselectedCustomer: () -> Unit,
    onRegisterCustomer: (id: String, shopName: String, ownerName: String, area: String, phone: String) -> CustomerRecord?,
    onConfirmSale: (
        saleId: String,
        customerId: String,
        method: PaymentMethod,
        paidCents: Long,
        lines: List<Pair<String, Int>>,
    ) -> Result<LocalSaleRecord>,
    onPrintReceipt: (LocalSaleRecord) -> Unit,
) {
    var draftSaleId by remember { mutableStateOf(UUID.randomUUID().toString()) }
    var selectedCustomer by remember { mutableStateOf(preselectedCustomer) }
    var customerSearch by remember { mutableStateOf("") }
    var showRegisterDialog by remember { mutableStateOf(false) }

    var productSearch by remember { mutableStateOf("") }
    var quantities by remember { mutableStateOf<Map<String, Int>>(emptyMap()) }
    var paymentMethod by remember { mutableStateOf(PaymentMethod.CASH) }
    var downPaymentInput by remember { mutableStateOf("") }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var confirmedReceipt by remember { mutableStateOf<LocalSaleRecord?>(null) }

    LaunchedEffect(preselectedCustomer) {
        if (preselectedCustomer != null) {
            selectedCustomer = preselectedCustomer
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
                (it.barcode?.lowercase()?.contains(q) == true)
        }
    }

    val filteredCustomers = remember(customers, customerSearch) {
        val q = customerSearch.trim().lowercase()
        val list = if (q.isEmpty()) customers
        else {
            val digits = q.filter(Char::isDigit)
            customers.filter {
                it.shopName.lowercase().contains(q) ||
                    it.ownerName.lowercase().contains(q) ||
                    it.area.lowercase().contains(q) ||
                    (digits.isNotEmpty() && it.phone.filter(Char::isDigit).contains(digits))
            }
        }
        list.take(8)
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
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = StocklineColors.CardWhite),
                border = BorderStroke(1.dp, StocklineColors.BorderSoft),
                shape = RoundedCornerShape(14.dp),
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
                        Text("1. Customer", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        TextButton(onClick = { showRegisterDialog = true }) {
                            Icon(Icons.Default.PersonAdd, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.size(4.dp))
                            Text("Register shop")
                        }
                    }

                    val activeCustomer = selectedCustomer
                    if (activeCustomer != null) {
                        Surface(
                            color = StocklineColors.SuccessBg,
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
                                    Icon(Icons.Default.Storefront, contentDescription = null, tint = StocklineColors.SuccessFg)
                                    Column {
                                        Text(activeCustomer.shopName, fontWeight = FontWeight.Bold, color = StocklineColors.ForestGreen)
                                        Text(
                                            listOf(activeCustomer.area, activeCustomer.phone).filter { it.isNotBlank() }.joinToString(" · "),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = StocklineColors.SuccessFg,
                                        )
                                    }
                                }
                                IconButton(onClick = { selectedCustomer = null }) {
                                    Icon(Icons.Default.Close, contentDescription = "Change customer")
                                }
                            }
                        }
                    } else {
                        OutlinedTextField(
                            value = customerSearch,
                            onValueChange = { customerSearch = it },
                            label = { Text("Find shop or phone (works offline)") },
                            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        if (filteredCustomers.isEmpty()) {
                            Text(
                                text = "No matching shops. Tap Register shop above to add one.",
                                style = MaterialTheme.typography.bodySmall,
                                color = StocklineColors.MutedText,
                            )
                        } else {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                filteredCustomers.forEach { customer ->
                                    Surface(
                                        color = StocklineColors.SurfaceBg,
                                        border = BorderStroke(1.dp, StocklineColors.BorderSoft),
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable {
                                                selectedCustomer = customer
                                                errorMessage = null
                                            },
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(10.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Column(Modifier.weight(1f)) {
                                                Text(customer.shopName, fontWeight = FontWeight.SemiBold)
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

        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("2. Select products", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                OutlinedTextField(
                    value = productSearch,
                    onValueChange = { productSearch = it },
                    label = { Text("Search assigned stock") },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }

        if (filteredProducts.isEmpty()) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = StocklineColors.CardWhite),
                    border = BorderStroke(1.dp, StocklineColors.BorderSoft),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth(),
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
                    containerColor = if (currentQty > 0) Color(0xFFF6FBF8) else StocklineColors.CardWhite,
                ),
                border = BorderStroke(1.dp, if (currentQty > 0) StocklineColors.PrimaryGreen else StocklineColors.BorderSoft),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(product.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                        Text(
                            text = "${MoneyFormat.formatLkr((product.priceCents ?: 0).toLong())} · ${product.sellableQuantity} pcs left",
                            style = MaterialTheme.typography.bodySmall,
                            color = StocklineColors.MutedText,
                        )
                        if (currentQty > 0) {
                            Text(
                                text = "Line: ${MoneyFormat.formatLkr(currentQty.toLong() * (product.priceCents ?: 0).toLong())}",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = StocklineColors.PrimaryGreen,
                            )
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        IconButton(
                            onClick = {
                                val next = (currentQty - 1).coerceAtLeast(0)
                                quantities = if (next == 0) quantities - product.sku else quantities + (product.sku to next)
                            },
                            enabled = currentQty > 0,
                        ) {
                            Icon(Icons.Default.Remove, contentDescription = "Decrease quantity")
                        }
                        OutlinedTextField(
                            value = if (currentQty == 0) "" else currentQty.toString(),
                            onValueChange = { raw ->
                                val digits = raw.filter(Char::isDigit)
                                val parsed = digits.toIntOrNull() ?: 0
                                val clamped = parsed.coerceIn(0, maxQty)
                                quantities = if (clamped == 0) quantities - product.sku else quantities + (product.sku to clamped)
                            },
                            placeholder = { Text("0") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.width(68.dp),
                        )
                        IconButton(
                            onClick = {
                                val next = (currentQty + 1).coerceAtMost(maxQty)
                                quantities = quantities + (product.sku to next)
                            },
                            enabled = currentQty < maxQty,
                        ) {
                            Icon(Icons.Default.Add, contentDescription = "Increase quantity")
                        }
                    }
                }
            }
        }

        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = StocklineColors.CardWhite),
                border = BorderStroke(1.dp, StocklineColors.BorderSoft),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text("3. Payment & confirm", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        FilterChip(
                            selected = paymentMethod == PaymentMethod.CASH,
                            onClick = { paymentMethod = PaymentMethod.CASH },
                            label = { Text("Cash (Full)") },
                        )
                        FilterChip(
                            selected = paymentMethod == PaymentMethod.CREDIT,
                            onClick = { paymentMethod = PaymentMethod.CREDIT },
                            label = { Text("Credit") },
                        )
                    }

                    if (paymentMethod == PaymentMethod.CREDIT) {
                        OutlinedTextField(
                            value = downPaymentInput,
                            onValueChange = { downPaymentInput = it },
                            label = { Text("Down payment (LKR, optional)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }

                    HorizontalDivider(color = StocklineColors.BorderSoft)

                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Items (${selectedLines.size} SKUs)", color = StocklineColors.MutedText)
                        Text("${selectedLines.sumOf { it.second }} pcs", fontWeight = FontWeight.SemiBold)
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Total", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text(
                            text = if (totalCents == Long.MAX_VALUE) "Limit exceeded" else MoneyFormat.formatLkr(totalCents),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = StocklineColors.PrimaryGreen,
                        )
                    }
                    if (paymentMethod == PaymentMethod.CREDIT && paidCents != null && totalCents in 1..MoneyFormat.MONEY_LIMIT_CENTS) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Credit balance", color = StocklineColors.MutedText)
                            Text(
                                text = MoneyFormat.formatLkr((totalCents - paidCents).coerceAtLeast(0L)),
                                fontWeight = FontWeight.SemiBold,
                                color = StocklineColors.WarningFg,
                            )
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

                    Button(
                        enabled = canConfirm,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp),
                        onClick = {
                            val customer = selectedCustomer ?: return@Button
                            val amount = paidCents ?: return@Button
                            val lines = selectedLines.map { (product, qty) -> product.sku to qty }
                            onConfirmSale(draftSaleId, customer.id, paymentMethod, amount, lines)
                                .onSuccess { record ->
                                    errorMessage = null
                                    confirmedReceipt = record
                                }
                                .onFailure { err ->
                                    errorMessage = err.message ?: "Could not confirm sale."
                                }
                        },
                    ) {
                        Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.size(8.dp))
                        Text("Confirm Sale & Issue Receipt")
                    }
                }
            }
        }
    }

    if (showRegisterDialog) {
        RegisterCustomerDialog(
            onDismiss = { showRegisterDialog = false },
            onConfirm = { shopName, ownerName, area, phone ->
                val created = onRegisterCustomer(UUID.randomUUID().toString(), shopName, ownerName, area, phone)
                if (created != null) {
                    selectedCustomer = created
                }
                showRegisterDialog = false
            },
        )
    }
}

@Composable
private fun ConfirmedReceiptView(
    receipt: LocalSaleRecord,
    onPrint: () -> Unit,
    onStartNextSale: () -> Unit,
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = StocklineColors.CardWhite),
                border = BorderStroke(1.dp, StocklineColors.BorderSoft),
                shape = RoundedCornerShape(16.dp),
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

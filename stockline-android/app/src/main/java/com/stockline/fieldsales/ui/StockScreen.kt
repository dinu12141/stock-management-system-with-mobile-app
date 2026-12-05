package com.stockline.fieldsales.ui

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddShoppingCart
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.stockline.fieldsales.model.MoneyFormat
import com.stockline.fieldsales.model.OfficerSession
import com.stockline.fieldsales.model.StockItem

@Composable
fun StockScreen(
    session: OfficerSession,
    stock: List<StockItem>,
    isSyncing: Boolean,
    onSyncNow: () -> Unit,
    onStartNewSale: () -> Unit,
) {
    var query by remember { mutableStateOf("") }
    val filtered = remember(stock, query) {
        val q = query.trim().lowercase()
        if (q.isEmpty()) stock
        else stock.filter {
            it.name.lowercase().contains(q) ||
                it.sku.lowercase().contains(q) ||
                (it.barcode?.lowercase()?.contains(q) == true) ||
                (it.category?.lowercase()?.contains(q) == true)
        }
    }

    val totalSellable = remember(stock) { stock.sumOf { it.sellableQuantity } }
    val totalPendingReserved = remember(stock) { stock.sumOf { it.pendingReserved } }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = StocklineColors.ForestGreen),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = session.locationName.ifBlank { "No van assigned" },
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                    )
                    Text(
                        text = buildString {
                            append(session.displayName)
                            if (session.route.isNotBlank()) append(" · ${session.route}")
                            append(" · Device ${session.deviceCode}")
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = Color(0xFFD0E2DA),
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text("Sellable units", style = MaterialTheme.typography.labelSmall, color = StocklineColors.LimeAccent)
                            Text(
                                text = "$totalSellable pcs",
                                style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.Bold,
                                color = Color.White,
                            )
                        }
                        Column(Modifier.weight(1f)) {
                            Text("Offline reserved", style = MaterialTheme.typography.labelSmall, color = StocklineColors.LimeAccent)
                            Text(
                                text = "$totalPendingReserved pcs",
                                style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.Bold,
                                color = Color.White,
                            )
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Button(
                            onClick = onStartNewSale,
                            modifier = Modifier.weight(1f),
                        ) {
                            Icon(Icons.Default.AddShoppingCart, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.size(6.dp))
                            Text("New Sale")
                        }
                        OutlinedButton(
                            onClick = onSyncNow,
                            enabled = !isSyncing,
                            border = BorderStroke(1.dp, StocklineColors.LimeAccent),
                            modifier = Modifier.weight(1f),
                        ) {
                            Icon(Icons.Default.Refresh, contentDescription = null, tint = StocklineColors.LimeAccent, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.size(6.dp))
                            Text(if (isSyncing) "Syncing…" else "Refresh", color = StocklineColors.LimeAccent)
                        }
                    }
                }
            }
        }

        item {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                label = { Text("Search product, SKU or barcode") },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
        }

        if (filtered.isEmpty()) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = StocklineColors.CardWhite),
                    border = BorderStroke(1.dp, StocklineColors.BorderSoft),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = if (stock.isEmpty()) "No stock assigned to your van yet. Transfer stock in Web Admin and tap Refresh." else "No products match \"$query\".",
                        style = MaterialTheme.typography.bodyMedium,
                        color = StocklineColors.MutedText,
                        modifier = Modifier.padding(20.dp),
                    )
                }
            }
        }

        items(filtered, key = { it.sku }) { item ->
            Card(
                colors = CardDefaults.cardColors(containerColor = StocklineColors.CardWhite),
                border = BorderStroke(1.dp, StocklineColors.BorderSoft),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(item.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        Text(
                            text = buildString {
                                append("SKU: ${item.sku}")
                                if (!item.category.isNullOrBlank()) append(" · ${item.category}")
                                append(" · ${item.packSize} pcs/ctn")
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = StocklineColors.MutedText,
                        )
                        Text(
                            text = item.priceCents?.let { MoneyFormat.formatLkr(it.toLong()) + " / pc" } ?: "Price not set by admin",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium,
                            color = if (item.priceCents != null) StocklineColors.PrimaryGreen else StocklineColors.ErrorFg,
                        )
                    }
                    Column(
                        horizontalAlignment = Alignment.End,
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        StatusPill(
                            text = "${item.sellableQuantity} pcs",
                            background = if (item.sellableQuantity > 0) StocklineColors.SuccessBg else StocklineColors.ErrorBg,
                            foreground = if (item.sellableQuantity > 0) StocklineColors.SuccessFg else StocklineColors.ErrorFg,
                        )
                        if (item.pendingReserved > 0) {
                            Text(
                                text = "-${item.pendingReserved} pending",
                                style = MaterialTheme.typography.labelSmall,
                                color = StocklineColors.WarningFg,
                            )
                        }
                    }
                }
            }
        }
    }
}

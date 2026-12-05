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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.AddCircleOutline
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.LocalShipping
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
    onOpenPrinter: () -> Unit = {},
) {
    var query by remember { mutableStateOf("") }
    var onlyInStock by remember { mutableStateOf(false) }
    val searchFocusRequester = remember { FocusRequester() }

    val filtered = remember(stock, query, onlyInStock) {
        val q = query.trim().lowercase()
        stock.filter { item ->
            val stockOk = !onlyInStock || item.sellableQuantity > 0L
            val queryOk = q.isEmpty() ||
                item.name.lowercase().contains(q) ||
                item.sku.lowercase().contains(q) ||
                (item.barcode?.lowercase()?.contains(q) == true) ||
                (item.category?.lowercase()?.contains(q) == true)
            stockOk && queryOk
        }
    }

    val totalSellable = remember(stock) { stock.sumOf { it.sellableQuantity } }
    val totalPendingReserved = remember(stock) { stock.sumOf { it.pendingReserved } }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFFEAF3ED)),
        contentPadding = PaddingValues(bottom = 18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            // Smooth emerald top curve backdrop behind Van hero card
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(StocklineColors.ForestGreen, Color(0xFF0E4B39), Color(0xFFEAF3ED)),
                        ),
                    )
                    .padding(horizontal = 16.dp, vertical = 10.dp),
            ) {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    shadowElevation = 6.dp,
                    border = BorderStroke(1.dp, Color(0x389CEFB8)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Box(
                        modifier = Modifier
                            .background(
                                Brush.linearGradient(
                                    colors = listOf(Color(0xFF072D22), Color(0xFF0D4E3B), Color(0xFF14654C)),
                                ),
                            )
                            .padding(16.dp),
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(5.dp),
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(34.dp)
                                                .clip(RoundedCornerShape(10.dp))
                                                .background(Color(0xFF1A644E)),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.LocalShipping,
                                                contentDescription = null,
                                                tint = StocklineColors.LimeAccent,
                                                modifier = Modifier.size(18.dp),
                                            )
                                        }
                                        Text(
                                            text = session.locationName.ifBlank { "No van assigned" },
                                            style = MaterialTheme.typography.titleLarge,
                                            fontWeight = FontWeight.Bold,
                                            color = Color.White,
                                        )
                                        Icon(
                                            imageVector = Icons.Default.KeyboardArrowDown,
                                            contentDescription = null,
                                            tint = Color(0xFFD0E2DA),
                                            modifier = Modifier.size(18.dp),
                                        )
                                    }
                                    Text(
                                        text = buildString {
                                            append(session.displayName)
                                            if (session.route.isNotBlank()) append(" · ${session.route}")
                                            append(" · Device ${session.deviceCode}")
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = Color(0xFFD0E2DA),
                                    )
                                }

                                CosmoDeliveryVanBadge(
                                    modifier = Modifier.size(width = 112.dp, height = 62.dp),
                                )
                            }

                            HorizontalDivider(color = Color(0x28FFFFFF))

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Row(
                                    modifier = Modifier.weight(1f),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(28.dp)
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(Color(0x28B9E66B)),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(Icons.Default.Inventory2, contentDescription = null, tint = StocklineColors.LimeAccent, modifier = Modifier.size(16.dp))
                                    }
                                    Column {
                                        Text("Sellable Units", style = MaterialTheme.typography.labelSmall, color = Color(0xFFD0E2DA))
                                        Text(
                                            text = "$totalSellable pcs",
                                            style = MaterialTheme.typography.headlineSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = Color.White,
                                        )
                                    }
                                }

                                VerticalDivider(color = Color(0x28FFFFFF), modifier = Modifier.height(38.dp))

                                Row(
                                    modifier = Modifier
                                        .weight(1f)
                                        .padding(start = 14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(28.dp)
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(Color(0x28FFFFFF)),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(Icons.Default.BookmarkBorder, contentDescription = null, tint = Color(0xFFB5DFCA), modifier = Modifier.size(16.dp))
                                    }
                                    Column {
                                        Text("Offline Reserved", style = MaterialTheme.typography.labelSmall, color = Color(0xFFD0E2DA))
                                        Text(
                                            text = "$totalPendingReserved pcs",
                                            style = MaterialTheme.typography.headlineSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = Color.White,
                                        )
                                    }
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Surface(
                                    color = StocklineColors.LimeAccent,
                                    shape = RoundedCornerShape(24.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(44.dp)
                                        .clip(RoundedCornerShape(24.dp))
                                        .clickable(onClick = onStartNewSale),
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.Center,
                                    ) {
                                        Icon(Icons.Default.AddCircleOutline, contentDescription = null, tint = StocklineColors.ForestGreen, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.size(6.dp))
                                        Text("New Sale", fontWeight = FontWeight.Bold, color = StocklineColors.ForestGreen)
                                    }
                                }

                                OutlinedButton(
                                    onClick = onSyncNow,
                                    enabled = !isSyncing,
                                    shape = RoundedCornerShape(24.dp),
                                    border = BorderStroke(1.dp, Color(0x55FFFFFF)),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(44.dp),
                                ) {
                                    Icon(Icons.Default.Refresh, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.size(6.dp))
                                    Text(if (isSyncing) "Syncing…" else "Refresh", color = Color.White, fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }
                    }
                }
            }
        }

        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = Color.White),
                border = BorderStroke(1.dp, StocklineColors.BorderSoft),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                ) {
                    QuickActionTile(
                        icon = Icons.Default.Inventory2,
                        label = if (onlyInStock) "All Stock" else "In Stock",
                        highlighted = onlyInStock,
                        onClick = { onlyInStock = !onlyInStock },
                        modifier = Modifier.weight(1f),
                    )
                    QuickActionTile(
                        icon = Icons.Default.QrCodeScanner,
                        label = "Scan Item",
                        onClick = { runCatching { searchFocusRequester.requestFocus() } },
                        modifier = Modifier.weight(1f),
                    )
                    QuickActionTile(
                        icon = Icons.Default.Print,
                        label = "Printer",
                        onClick = onOpenPrinter,
                        modifier = Modifier.weight(1f),
                    )
                    QuickActionTile(
                        icon = Icons.Default.SwapVert,
                        label = if (isSyncing) "Syncing" else "Sync Data",
                        onClick = { if (!isSyncing) onSyncNow() },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }

        item {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text("Search product, SKU or barcode", color = StocklineColors.MutedText) },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = StocklineColors.MutedText) },
                trailingIcon = {
                    Box(
                        modifier = Modifier
                            .padding(end = 6.dp)
                            .size(36.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color(0xFFE3F5EB))
                            .clickable { runCatching { searchFocusRequester.requestFocus() } },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Default.QrCodeScanner,
                            contentDescription = "Search barcode",
                            tint = StocklineColors.PrimaryGreen,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                },
                shape = RoundedCornerShape(28.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    unfocusedContainerColor = Color.White,
                    focusedContainerColor = Color.White,
                    unfocusedBorderColor = StocklineColors.BorderSoft,
                    focusedBorderColor = StocklineColors.PrimaryGreen,
                ),
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .focusRequester(searchFocusRequester),
            )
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
                        text = if (stock.isEmpty()) {
                            "No stock assigned to your van yet. Transfer stock in Web Admin and tap Refresh."
                        } else {
                            "No products match your filter."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = StocklineColors.MutedText,
                        modifier = Modifier.padding(20.dp),
                    )
                }
            }
        }

        items(filtered, key = { it.sku }) { item ->
            Card(
                colors = CardDefaults.cardColors(containerColor = Color.White),
                border = BorderStroke(1.dp, StocklineColors.BorderSoft),
                elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .clickable(onClick = onStartNewSale),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    ProductCategoryThumbnail(category = item.category, productName = item.name)

                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(3.dp),
                    ) {
                        Text(
                            text = item.name,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = StocklineColors.ForestGreen,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = buildString {
                                append("SKU: ${item.sku}")
                                if (!item.category.isNullOrBlank()) append(" | ${item.category}")
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = StocklineColors.MutedText,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = item.priceCents?.let { MoneyFormat.formatLkr(it.toLong()) + " / pc" } ?: "Price not set by admin",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Bold,
                            color = if (item.priceCents != null) StocklineColors.PrimaryGreen else StocklineColors.ErrorFg,
                        )
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Column(
                            horizontalAlignment = Alignment.End,
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Surface(
                                color = if (item.sellableQuantity > 0) Color(0xFFDDF5E6) else StocklineColors.ErrorBg,
                                shape = RoundedCornerShape(999.dp),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Inventory2,
                                        contentDescription = null,
                                        tint = if (item.sellableQuantity > 0) StocklineColors.PrimaryGreen else StocklineColors.ErrorFg,
                                        modifier = Modifier.size(13.dp),
                                    )
                                    Text(
                                        text = "${item.sellableQuantity} pcs",
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (item.sellableQuantity > 0) StocklineColors.ForestGreen else StocklineColors.ErrorFg,
                                    )
                                }
                            }
                            if (item.pendingReserved > 0) {
                                Text(
                                    text = "-${item.pendingReserved} pending",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = StocklineColors.WarningFg,
                                )
                            }
                        }
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            contentDescription = null,
                            tint = StocklineColors.MutedText,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun QuickActionTile(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    highlighted: Boolean = false,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(
            modifier = Modifier
                .size(44.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(if (highlighted) StocklineColors.LimeAccent else Color(0xFFEBF5EE)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = StocklineColors.PrimaryGreen,
                modifier = Modifier.size(22.dp),
            )
        }
        Text(
            text = label,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            color = StocklineColors.DarkText,
            maxLines = 1,
        )
    }
}

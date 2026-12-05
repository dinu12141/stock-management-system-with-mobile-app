package com.stockline.fieldsales

import androidx.compose.runtime.Composable

@Composable
internal fun StocklineScreen(onBack: (() -> Unit)? = null) {
    ReceiptPrinterScreen(sample = true, onBack = onBack)
}

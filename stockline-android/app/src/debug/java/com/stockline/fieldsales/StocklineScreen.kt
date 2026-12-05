package com.stockline.fieldsales

import androidx.compose.runtime.Composable

@Composable
internal fun StocklineScreen(onBack: (() -> Unit)? = null) {
    ReceiptPrinterScreen(receiptText = SampleReceipt.text, sample = true, onBack = onBack)
}

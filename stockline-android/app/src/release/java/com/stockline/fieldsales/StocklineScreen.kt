package com.stockline.fieldsales

import androidx.compose.runtime.Composable

@Composable
internal fun StocklineScreen(onBack: (() -> Unit)? = null) {
    val sample = """
        STOCKLINE FIELD SALES
        PRINTER SETUP TEST
        ------------------------------
        Sample Item
        1 x LKR 250.00      LKR 250.00
        ------------------------------
        Printer ready for field sales.
    """.trimIndent() + "\n\n\n"
    ReceiptPrinterScreen(receiptText = sample, sample = true, onBack = onBack)
}

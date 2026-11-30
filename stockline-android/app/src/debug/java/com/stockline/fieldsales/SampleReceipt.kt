package com.stockline.fieldsales

internal object SampleReceipt {
    val text = """
        STOCKLINE
        SAMPLE RECEIPT
        Printer connection test
        ------------------------------
        Sample item       1 x   250.00
        Total             LKR   250.00
        ------------------------------
    """.trimIndent() + "\n\n\n"

    fun bytes(): ByteArray = byteArrayOf(0x1B, 0x40) + text.toByteArray(Charsets.US_ASCII)
}

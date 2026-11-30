package com.stockline.fieldsales

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SampleReceiptTest {
    @Test
    fun formatsAsciiSampleWithPrinterInitializationAndPaperFeed() {
        val bytes = SampleReceipt.bytes()
        assertArrayEquals(byteArrayOf(0x1B, 0x40), bytes.copyOfRange(0, 2))
        val body = bytes.copyOfRange(2, bytes.size).toString(Charsets.US_ASCII)
        assertTrue(body.contains("SAMPLE RECEIPT"))
        assertTrue(body.endsWith("\n\n\n"))
        assertTrue(body.lineSequence().all { it.length <= 32 })
    }
}

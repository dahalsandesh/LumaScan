package com.lumascan.scanner.engine

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ScanDeduplicatorTest {

  @Test
  fun `suppresses identical barcode during cooldown and accepts after cooldown`() {
    val dedup = ScanDeduplicator(initialCooldownMs = 1200L)

    assertTrue(dedup.shouldAccept("4902430840200", "EAN-13", nowMs = 1000L))
    assertFalse(dedup.shouldAccept("4902430840200", "EAN-13", nowMs = 1500L))
    assertFalse(dedup.shouldAccept("4902430840200", "EAN-13", nowMs = 2199L))
    assertTrue(dedup.shouldAccept("4902430840200", "EAN-13", nowMs = 2200L))
  }

  @Test
  fun `accepts distinct barcodes immediately with zero delay`() {
    val dedup = ScanDeduplicator(initialCooldownMs = 1200L)

    assertTrue(dedup.shouldAccept("4902430840200", "EAN-13", nowMs = 1000L))
    assertTrue(dedup.shouldAccept("036000291452", "UPC-A", nowMs = 1010L))
    // Different format with same payload also accepted immediately
    assertTrue(dedup.shouldAccept("036000291452", "QR", nowMs = 1020L))
  }

  @Test
  fun `rejects blank barcodes and respects dynamic cooldown updates`() {
    val dedup = ScanDeduplicator(initialCooldownMs = 1200L)
    assertFalse(dedup.shouldAccept("   ", "QR", nowMs = 100L))

    assertTrue(dedup.shouldAccept("SKU-99", "CODE-128", nowMs = 1000L))
    dedup.updateCooldown(400L)
    assertFalse(dedup.shouldAccept("SKU-99", "CODE-128", nowMs = 1350L))
    assertTrue(dedup.shouldAccept("SKU-99", "CODE-128", nowMs = 1400L))
  }
}

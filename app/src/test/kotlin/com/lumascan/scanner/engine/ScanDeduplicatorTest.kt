package com.lumascan.scanner.engine

import com.lumascan.scanner.model.DuplicateGateMode
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ScanDeduplicatorTest {

  @Test
  fun `scene clear gate suppresses duplicate even after long hold and allows re-scan once removed`() {
    val dedup = ScanDeduplicator(
      initialCooldownMs = 1800L,
      initialGateMode = DuplicateGateMode.SCENE_CLEAR,
      requiredAbsentFrames = 4,
      minClearDurationMs = 450L,
    )

    assertTrue(dedup.shouldAccept("4902430840200", "EAN-13", nowMs = 1000L))
    // Item remains in camera view 5 seconds later -> MUST NOT duplicate scan
    dedup.notifyFrameBarcodes(setOf("4902430840200" to "EAN-13"), nowMs = 6000L)
    assertFalse(dedup.shouldAccept("4902430840200", "EAN-13", nowMs = 6000L))

    // Item pulled away across 4 empty frames spanning >= 450ms
    dedup.notifyFrameBarcodes(emptySet(), nowMs = 6150L)
    dedup.notifyFrameBarcodes(emptySet(), nowMs = 6300L)
    dedup.notifyFrameBarcodes(emptySet(), nowMs = 6400L)
    assertFalse(dedup.shouldAccept("4902430840200", "EAN-13", nowMs = 6400L))
    dedup.notifyFrameBarcodes(emptySet(), nowMs = 6500L)

    // Now the next unit of the exact same product scans cleanly
    assertTrue(dedup.shouldAccept("4902430840200", "EAN-13", nowMs = 6550L))
  }

  @Test
  fun `timed cooldown mode suppresses identical barcode during cooldown and accepts after`() {
    val dedup = ScanDeduplicator(
      initialCooldownMs = 1200L,
      initialGateMode = DuplicateGateMode.TIMED_COOLDOWN,
    )

    assertTrue(dedup.shouldAccept("4902430840200", "EAN-13", nowMs = 1000L))
    assertFalse(dedup.shouldAccept("4902430840200", "EAN-13", nowMs = 1500L))
    assertFalse(dedup.shouldAccept("4902430840200", "EAN-13", nowMs = 2199L))
    assertTrue(dedup.shouldAccept("4902430840200", "EAN-13", nowMs = 2200L))
  }

  @Test
  fun `accepts distinct barcodes immediately with zero delay`() {
    val dedup = ScanDeduplicator()

    assertTrue(dedup.shouldAccept("4902430840200", "EAN-13", nowMs = 1000L))
    assertTrue(dedup.shouldAccept("036000291452", "UPC-A", nowMs = 1010L))
    assertTrue(dedup.shouldAccept("036000291452", "QR", nowMs = 1020L))
  }

  @Test
  fun `rejects blank barcodes and respects dynamic cooldown updates`() {
    val dedup = ScanDeduplicator(
      initialCooldownMs = 1200L,
      initialGateMode = DuplicateGateMode.TIMED_COOLDOWN,
    )
    assertFalse(dedup.shouldAccept("   ", "QR", nowMs = 100L))

    assertTrue(dedup.shouldAccept("SKU-99", "CODE-128", nowMs = 1000L))
    dedup.updateConfig(newCooldownMs = 400L, newGateMode = DuplicateGateMode.TIMED_COOLDOWN)
    assertFalse(dedup.shouldAccept("SKU-99", "CODE-128", nowMs = 1350L))
    assertTrue(dedup.shouldAccept("SKU-99", "CODE-128", nowMs = 1400L))
  }
}

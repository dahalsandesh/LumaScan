package com.lumascan.scanner.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BarcodeConsensusGateTest {

  @Test
  fun `strong retail format rejects 1-frame double-digit substitution and accepts 2-frame match`() {
    val gate = BarcodeConsensusGate()

    // Single noisy checksum-colliding read (6966... instead of 6937...) must NOT lock
    val firstBad = gate.submit("6966544341594", "EAN-13", nowMs = 100L)
    assertFalse(firstBad.accepted)
    assertEquals(1, firstBad.hits)

    val trueFirst = gate.submit("6937544341594", "EAN-13", nowMs = 155L)
    assertFalse(trueFirst.accepted)

    val trueSecond = gate.submit("6937544341594", "EAN-13", nowMs = 210L)
    assertTrue(trueSecond.accepted)
    assertEquals(2, trueSecond.hits)
  }

  @Test
  fun `weak check-digitless formats reject tiny partial reads and require 3 matching frames`() {
    val gate = BarcodeConsensusGate()

    // Cropped < 4 char slice from ITF / Code-39 must be rejected as too short
    val shortSlice = gate.submit("123", "ITF", nowMs = 100L)
    assertFalse(shortSlice.accepted)
    assertTrue(shortSlice.rejectedTooShort)

    assertFalse(gate.submit("123456", "ITF", nowMs = 200L).accepted)
    assertFalse(gate.submit("123456", "ITF", nowMs = 260L).accepted)
    assertTrue(gate.submit("123456", "ITF", nowMs = 320L).accepted)
  }

  @Test
  fun `expired samples do not combine across stale time windows and bypass allows instant pairing QR`() {
    val gate = BarcodeConsensusGate()

    assertFalse(gate.submit("8901234567890", "EAN-13", nowMs = 1_000L).accepted)
    // Beyond 650ms strong window -> previous hit expires cleanly
    assertFalse(gate.submit("8901234567890", "EAN-13", nowMs = 1_800L).accepted)
    assertTrue(gate.submit("8901234567890", "EAN-13", nowMs = 1_855L).accepted)

    assertTrue(gate.submit("lumascan://pair?url=http://192.168.18.82:8080/scan", "QR", nowMs = 2_000L, bypass = true).accepted)
  }
}

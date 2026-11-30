package com.lumascan.scanner.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PairingQrParserTest {

  @Test
  fun `parses lumascan pairing URI with plain and URL-encoded endpoints`() {
    assertEquals(
      "http://192.168.1.50:8080/scan",
      PairingQrParser.parseEndpoint("lumascan://pair?url=http://192.168.1.50:8080/scan"),
    )
    assertEquals(
      "ws://192.168.1.50:8080/ws",
      PairingQrParser.parseEndpoint("lumascan://pair?url=ws%3A%2F%2F192.168.1.50%3A8080%2Fws"),
    )
  }

  @Test
  fun `parses direct HTTP and WebSocket URLs and rejects unsupported payloads`() {
    assertEquals(
      "https://pos.local:8443/scan",
      PairingQrParser.parseEndpoint("https://pos.local:8443/scan"),
    )
    assertNull(PairingQrParser.parseEndpoint("4902430840200"))
    assertNull(PairingQrParser.parseEndpoint("lumascan://pair?url=ftp://bad"))
  }
}

package com.lumascan.scanner.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class Gs1CountryDecoderTest {

  @Test
  fun `decodes major Asian, European, North American, and In-Store GS1 prefixes offline`() {
    assertEquals("India", Gs1CountryDecoder.decode("8901058851234", "EAN-13")?.countryName)
    assertEquals("🇮🇳", Gs1CountryDecoder.decode("8901058851234", "EAN-13")?.flagEmoji)

    assertEquals("China", Gs1CountryDecoder.decode("6901234567892", "EAN-13")?.countryName)
    assertEquals("Thailand", Gs1CountryDecoder.decode("8850123456789", "EAN-13")?.countryName)
    assertEquals("Vietnam", Gs1CountryDecoder.decode("8934567890123", "EAN-13")?.countryName)
    assertEquals("South Korea", Gs1CountryDecoder.decode("8801043014847", "EAN-13")?.countryName)
    assertEquals("Japan", Gs1CountryDecoder.decode("4902430840200", "EAN-13")?.countryName)
    assertEquals("Japan", Gs1CountryDecoder.decode("4512345678901", "EAN-13")?.countryName)
    assertEquals("Germany", Gs1CountryDecoder.decode("4006381333931", "EAN-13")?.countryName)
    assertEquals("United Kingdom", Gs1CountryDecoder.decode("5000159461122", "EAN-13")?.countryName)
    assertEquals("In-Store / Internal", Gs1CountryDecoder.decode("2101234567890", "EAN-13")?.countryName)
    assertEquals("Book (ISBN-13)", Gs1CountryDecoder.decode("9780134685991", "EAN-13")?.countryName)
  }

  @Test
  fun `normalizes 12-digit UPC-A codes into GS1 USA Canada namespace`() {
    val origin = Gs1CountryDecoder.decode("036000291452", "UPC-A")
    assertEquals("USA / Canada", origin?.countryName)
    assertEquals("🇺🇸", origin?.flagEmoji)
  }

  @Test
  fun `ignores QR codes and non-numeric values`() {
    assertNull(Gs1CountryDecoder.decode("https://lumascan.dev", "QR"))
    assertNull(Gs1CountryDecoder.decode("8901058851234", "QR"))
    assertNull(Gs1CountryDecoder.decode("ABC1234567890", "CODE-128"))
  }
}

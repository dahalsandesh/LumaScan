package com.lumascan.scanner.engine

import java.net.URLDecoder
import java.nio.charset.StandardCharsets

/**
 * Parses desktop billing pairing QR payloads such as:
 * - lumascan://pair?url=ws://192.168.1.50:8080/ws
 * - lumascan://pair?url=http%3A%2F%2F192.168.1.50%3A8080%2Fscan
 * - http://192.168.1.50:8080/scan or ws://192.168.1.50:8080/ws
 */
object PairingQrParser {
  fun parseEndpoint(rawPayload: String): String? {
    val trimmed = rawPayload.trim()
    if (trimmed.isEmpty()) return null

    if (trimmed.startsWith("lumascan://", ignoreCase = true)) {
      val queryIdx = trimmed.indexOf('?')
      if (queryIdx < 0 || queryIdx >= trimmed.lastIndex) return null
      val query = trimmed.substring(queryIdx + 1)
      for (part in query.split('&')) {
        val eqIdx = part.indexOf('=')
        if (eqIdx <= 0) continue
        val key = part.substring(0, eqIdx)
        if (key.equals("url", ignoreCase = true)) {
          val rawUrl = part.substring(eqIdx + 1)
          val decoded = runCatching {
            URLDecoder.decode(rawUrl, StandardCharsets.UTF_8.name())
          }.getOrDefault(rawUrl).trim()
          return decoded.takeIf(::isSupportedScheme)
        }
      }
      return null
    }

    return trimmed.takeIf(::isSupportedScheme)
  }

  private fun isSupportedScheme(url: String): Boolean =
    url.startsWith("http://", ignoreCase = true) ||
      url.startsWith("https://", ignoreCase = true) ||
      url.startsWith("ws://", ignoreCase = true) ||
      url.startsWith("wss://", ignoreCase = true)
}

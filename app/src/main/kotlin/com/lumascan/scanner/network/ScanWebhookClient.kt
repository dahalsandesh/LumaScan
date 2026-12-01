package com.lumascan.scanner.network

import com.lumascan.scanner.model.MappedItem
import com.lumascan.scanner.model.ScanRecord
import com.lumascan.scanner.model.WebhookDeliveryState
import com.lumascan.scanner.model.WebhookPayload
import com.lumascan.scanner.model.WebhookStatus
import java.io.IOException
import java.util.ArrayDeque
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledFuture
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.Call
import okhttp3.Callback
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener

/**
 * Optional local-LAN HTTP Webhook / WebSocket real-time forwarding client.
 * Completely idle when disabled so offline scanning uses zero network resources.
 */
class ScanWebhookClient {
  private val json = Json { encodeDefaults = true }
  private val client = OkHttpClient.Builder()
    .connectTimeout(3, TimeUnit.SECONDS)
    .readTimeout(5, TimeUnit.SECONDS)
    .writeTimeout(5, TimeUnit.SECONDS)
    .build()

  private val _deliveryState = MutableStateFlow(WebhookDeliveryState())
  val deliveryState: StateFlow<WebhookDeliveryState> = _deliveryState.asStateFlow()

  private val retryLock = Any()
  private val retryQueue = ArrayDeque<Pair<String, String>>(MAX_QUEUED_RETRY)
  private val retryScheduler = Executors.newSingleThreadScheduledExecutor()
  private val drainingRetryQueue = AtomicBoolean(false)
  private var pendingRetryTask: ScheduledFuture<*>? = null
  private var activeWebSocket: WebSocket? = null
  private var activeWsUrl: String? = null

  fun forwardScan(
    enabled: Boolean,
    rawUrl: String,
    record: ScanRecord,
    mappedItem: MappedItem? = null,
  ) {
    if (!enabled) {
      clearRetryQueue()
      closeWebSocketIfAny()
      _deliveryState.value = WebhookDeliveryState(WebhookStatus.IDLE, "Disabled")
      return
    }
    val url = rawUrl.trim()
    if (url.isBlank()) {
      _deliveryState.value = WebhookDeliveryState(WebhookStatus.ERROR, "Endpoint URL is empty")
      return
    }

    val payloadJson = json.encodeToString(
      WebhookPayload(
        code = record.code,
        format = record.format,
        timestamp = record.timestampMs,
        latencyMs = record.decodeLatencyMs,
        itemName = mappedItem?.name.orEmpty(),
        categoryOrSku = mappedItem?.categoryOrSku.orEmpty(),
        unitOrPrice = mappedItem?.unitOrPrice.orEmpty(),
      ),
    )

    if (url.startsWith("ws://", ignoreCase = true) || url.startsWith("wss://", ignoreCase = true)) {
      sendViaWebSocket(url, payloadJson)
    } else if (url.startsWith("http://", ignoreCase = true) || url.startsWith("https://", ignoreCase = true)) {
      closeWebSocketIfAny()
      sendViaHttpPost(url, payloadJson)
    } else {
      _deliveryState.value = WebhookDeliveryState(
        WebhookStatus.ERROR,
        "URL must start with http://, https://, ws://, or wss://",
      )
    }
  }

  fun sendTestPing(url: String) {
    val sample = ScanRecord(
      id = "test-ping",
      code = "4902430840200",
      format = "EAN-13",
      timestampMs = System.currentTimeMillis(),
      decodeLatencyMs = 12L,
    )
    forwardScan(enabled = true, rawUrl = url, record = sample)
  }

  fun shutdown() {
    clearRetryQueue()
    retryScheduler.shutdownNow()
    closeWebSocketIfAny()
    client.dispatcher.executorService.shutdown()
    client.connectionPool.evictAll()
  }

  private fun sendViaHttpPost(
    url: String,
    payloadJson: String,
    requeueOnFailure: Boolean = true,
  ) {
    val body = payloadJson.toRequestBody(JSON_MEDIA_TYPE)
    val request = runCatching {
      Request.Builder().url(url).post(body).build()
    }.getOrElse { err ->
      _deliveryState.value = WebhookDeliveryState(WebhookStatus.ERROR, err.message ?: "Invalid URL")
      return
    }

    _deliveryState.value = WebhookDeliveryState(WebhookStatus.CONNECTING, "POST $url")
    client.newCall(request).enqueue(
      object : Callback {
        override fun onFailure(call: Call, e: IOException) {
          if (requeueOnFailure) {
            val queued = enqueueForRetry(url, payloadJson)
            scheduleRetryDrain()
            _deliveryState.value = WebhookDeliveryState(
              WebhookStatus.ERROR,
              "Retry queued ($queued) · ${e.message ?: "offline"}",
            )
          } else {
            _deliveryState.value = WebhookDeliveryState(
              WebhookStatus.ERROR,
              e.message ?: "HTTP connection failed",
            )
          }
        }

        override fun onResponse(call: Call, response: Response) {
          response.use { res ->
            if (res.isSuccessful) {
              _deliveryState.value = WebhookDeliveryState(
                WebhookStatus.SENT,
                "HTTP ${res.code} OK",
              )
              drainRetryQueueAsync()
            } else {
              _deliveryState.value = WebhookDeliveryState(
                WebhookStatus.ERROR,
                "HTTP ${res.code} ${res.message}",
              )
            }
          }
        }
      },
    )
  }

  private fun enqueueForRetry(url: String, payloadJson: String): Int = synchronized(retryLock) {
    if (retryQueue.size >= MAX_QUEUED_RETRY) {
      retryQueue.removeFirst()
    }
    retryQueue.addLast(url to payloadJson)
    retryQueue.size
  }

  private fun clearRetryQueue() {
    synchronized(retryLock) {
      retryQueue.clear()
      pendingRetryTask?.cancel(false)
      pendingRetryTask = null
    }
  }

  private fun scheduleRetryDrain() {
    synchronized(retryLock) {
      val existing = pendingRetryTask
      if (existing != null && !existing.isDone) return
      if (retryScheduler.isShutdown) return
      pendingRetryTask = retryScheduler.schedule(
        { drainRetryQueueAsync() },
        RETRY_DELAY_MS,
        TimeUnit.MILLISECONDS,
      )
    }
  }

  private fun drainRetryQueueAsync() {
    if (!drainingRetryQueue.compareAndSet(false, true)) return
    try {
      while (true) {
        val next = synchronized(retryLock) { retryQueue.pollFirst() } ?: break
        val (url, payload) = next
        val req = runCatching {
          Request.Builder().url(url).post(payload.toRequestBody(JSON_MEDIA_TYPE)).build()
        }.getOrNull() ?: continue

        try {
          client.newCall(req).execute().use { res ->
            if (!res.isSuccessful) {
              enqueueForRetry(url, payload)
              return
            }
          }
        } catch (_: IOException) {
          synchronized(retryLock) {
            if (retryQueue.size < MAX_QUEUED_RETRY) {
              retryQueue.addFirst(url to payload)
            }
          }
          scheduleRetryDrain()
          return
        }
      }
      _deliveryState.value = WebhookDeliveryState(WebhookStatus.SENT, "HTTP 200 OK (synced)")
    } finally {
      drainingRetryQueue.set(false)
    }
  }

  private fun sendViaWebSocket(url: String, payloadJson: String) {
    val existing = activeWebSocket
    if (existing != null && activeWsUrl == url) {
      val queued = existing.send(payloadJson)
      if (queued) {
        _deliveryState.value = WebhookDeliveryState(WebhookStatus.SENT, "WS sent")
        return
      }
      closeWebSocketIfAny()
    } else if (existing != null) {
      closeWebSocketIfAny()
    }

    val request = runCatching {
      Request.Builder().url(url).build()
    }.getOrElse { err ->
      _deliveryState.value = WebhookDeliveryState(WebhookStatus.ERROR, err.message ?: "Invalid WS URL")
      return
    }

    _deliveryState.value = WebhookDeliveryState(WebhookStatus.CONNECTING, "Connecting WS...")
    activeWsUrl = url
    activeWebSocket = client.newWebSocket(
      request,
      object : WebSocketListener() {
        override fun onOpen(webSocket: WebSocket, response: Response) {
          val ok = webSocket.send(payloadJson)
          _deliveryState.value = if (ok) {
            WebhookDeliveryState(WebhookStatus.CONNECTED, "WS connected & sent")
          } else {
            WebhookDeliveryState(WebhookStatus.ERROR, "WS send failed")
          }
        }

        override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
          if (activeWebSocket === webSocket) {
            activeWebSocket = null
            activeWsUrl = null
          }
          _deliveryState.value = WebhookDeliveryState(
            WebhookStatus.ERROR,
            t.message ?: "WebSocket failure",
          )
        }

        override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
          if (activeWebSocket === webSocket) {
            activeWebSocket = null
            activeWsUrl = null
          }
          _deliveryState.value = WebhookDeliveryState(WebhookStatus.IDLE, "WS closed ($code)")
        }
      },
    )
  }

  private fun closeWebSocketIfAny() {
    activeWebSocket?.close(1000, "Client reset")
    activeWebSocket = null
    activeWsUrl = null
  }

  companion object {
    private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
    private const val MAX_QUEUED_RETRY = 50
    private const val RETRY_DELAY_MS = 2500L
  }
}

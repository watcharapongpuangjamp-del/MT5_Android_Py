package com.example.data.remote

import com.example.data.model.WsStreamEnvelope
import com.squareup.moshi.Moshi
import java.util.concurrent.TimeUnit
import kotlin.math.min
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.isActive
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory

sealed interface WsStreamEvent {
  data object Connected : WsStreamEvent
  data class Reconnecting(val attempt: Int, val delayMs: Long) : WsStreamEvent
  data class Disconnected(val reason: String) : WsStreamEvent
  data class Message(val envelope: WsStreamEnvelope) : WsStreamEvent
  data class Failure(val message: String) : WsStreamEvent
}

object Mt5NetworkFactory {

  fun createMoshi(): Moshi = Moshi.Builder().build()

  fun createOkHttpClient(): OkHttpClient {
    val logging =
      HttpLoggingInterceptor().apply {
        level = HttpLoggingInterceptor.Level.BASIC
      }
    return OkHttpClient.Builder()
      .connectTimeout(15, TimeUnit.SECONDS)
      .readTimeout(30, TimeUnit.SECONDS)
      .pingInterval(20, TimeUnit.SECONDS)
      .addInterceptor(logging)
      .build()
  }

  fun createApiService(baseUrl: String): Mt5ApiService {
    val normalizedUrl = if (baseUrl.endsWith("/")) baseUrl else "$baseUrl/"
    return Retrofit.Builder()
      .baseUrl(normalizedUrl)
      .client(createOkHttpClient())
      .addConverterFactory(MoshiConverterFactory.create(createMoshi()))
      .build()
      .create(Mt5ApiService::class.java)
  }

  fun httpToWsBaseUrl(httpUrl: String): String {
    val trimmed = httpUrl.trim().trimEnd('/')
    return when {
      trimmed.startsWith("https://", ignoreCase = true) -> "wss://" + trimmed.drop(8)
      trimmed.startsWith("http://", ignoreCase = true) -> "ws://" + trimmed.drop(7)
      trimmed.startsWith("wss://", ignoreCase = true) ||
        trimmed.startsWith("ws://", ignoreCase = true) -> trimmed
      else -> "ws://$trimmed"
    }
  }
}

/**
 * OkHttp WebSocket client with automatic reconnection and exponential backoff (1s..30s).
 */
class Mt5WebSocketClient(
  private val okHttpClient: OkHttpClient,
  private val moshi: Moshi,
) {
  private val envelopeAdapter = moshi.adapter(WsStreamEnvelope::class.java)

  fun observeStreamWithReconnect(
    httpOrWsBaseUrl: String,
    bearerToken: String,
    symbols: List<String> = listOf("EURUSD", "GBPUSD", "USDJPY", "XAUUSD", "BTCUSD"),
    initialBackoffMs: Long = 1_000L,
    maxBackoffMs: Long = 30_000L,
  ): Flow<WsStreamEvent> = flow {
    var attempt = 0
    var backoffMs = initialBackoffMs

    while (currentCoroutineContext().isActive) {
      if (attempt > 0) {
        emit(WsStreamEvent.Reconnecting(attempt = attempt, delayMs = backoffMs))
        delay(backoffMs)
        backoffMs = min(backoffMs * 2, maxBackoffMs)
      }

      var shouldReconnect = true
      openSingleSession(httpOrWsBaseUrl, bearerToken, symbols).collect { event ->
        emit(event)
        if (event is WsStreamEvent.Connected) {
          attempt = 0
          backoffMs = initialBackoffMs
        } else if (event is WsStreamEvent.Disconnected && event.reason == "POLICY_VIOLATION") {
          shouldReconnect = false
        }
      }

      if (!shouldReconnect) {
        break
      }
      attempt += 1
    }
  }

  private fun openSingleSession(
    httpOrWsBaseUrl: String,
    bearerToken: String,
    symbols: List<String>,
  ): Flow<WsStreamEvent> = callbackFlow {
    val wsBase = Mt5NetworkFactory.httpToWsBaseUrl(httpOrWsBaseUrl)
    val symbolQuery = symbols.joinToString(",")
    val request =
      Request.Builder()
        .url("$wsBase/api/v1/ws/stream?symbols=$symbolQuery")
        .addHeader("Authorization", "Bearer $bearerToken")
        .build()

    val socket =
      okHttpClient.newWebSocket(
        request,
        object : WebSocketListener() {
          override fun onOpen(webSocket: WebSocket, response: Response) {
            trySend(WsStreamEvent.Connected)
          }

          override fun onMessage(webSocket: WebSocket, text: String) {
            runCatching { envelopeAdapter.fromJson(text) }
              .onSuccess { envelope ->
                if (envelope != null) {
                  trySend(WsStreamEvent.Message(envelope))
                }
              }
              .onFailure { err ->
                trySend(WsStreamEvent.Failure(err.message ?: "Malformed WebSocket message"))
              }
          }

          override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
            trySend(WsStreamEvent.Failure(t.message ?: "WebSocket transport failure"))
            close()
          }

          override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
            val tag = if (code == 1008) "POLICY_VIOLATION" else reason.ifBlank { "Closed ($code)" }
            trySend(WsStreamEvent.Disconnected(tag))
            close()
          }
        },
      )

    awaitClose { socket.close(1000, "Client closed stream") }
  }
}

package com.example.data.remote

import com.example.data.model.WsStreamEnvelope
import com.squareup.moshi.Moshi
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory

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
}

/**
 * OkHttp WebSocket client contract for WS /api/v1/ws/stream.
 */
class Mt5WebSocketClient(
  private val okHttpClient: OkHttpClient,
  private val moshi: Moshi,
) {
  private val envelopeAdapter = moshi.adapter(WsStreamEnvelope::class.java)

  fun observeStream(
    wsBaseUrl: String,
    bearerToken: String,
    symbols: List<String> = listOf("EURUSD", "XAUUSD"),
  ): Flow<Result<WsStreamEnvelope>> = callbackFlow {
    val cleanBase = wsBaseUrl.trimEnd('/')
    val symbolQuery = symbols.joinToString(",")
    val request =
      Request.Builder()
        .url("$cleanBase/api/v1/ws/stream?symbols=$symbolQuery")
        .addHeader("Authorization", "Bearer $bearerToken")
        .build()

    val socket =
      okHttpClient.newWebSocket(
        request,
        object : WebSocketListener() {
          override fun onMessage(webSocket: WebSocket, text: String) {
            val parsed = runCatching {
              envelopeAdapter.fromJson(text)
                ?: throw IllegalStateException("Null WsStreamEnvelope payload")
            }
            trySend(parsed)
          }

          override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
            trySend(Result.failure(t))
            close(t)
          }

          override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
            close()
          }
        },
      )

    awaitClose { socket.close(1000, "Client closed stream") }
  }
}

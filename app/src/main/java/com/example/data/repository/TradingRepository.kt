package com.example.data.repository

import com.example.data.model.AccountSummaryResponse
import com.example.data.model.ApiError
import com.example.data.model.CandleTimeframe
import com.example.data.model.LoginRequest
import com.example.data.model.MarketHistoryResponse
import com.example.data.model.OrderCloseResponse
import com.example.data.model.OrderExecuteRequest
import com.example.data.model.OrderModifyRequest
import com.example.data.model.OrderResponse
import com.example.data.model.PositionDto
import com.example.data.model.TelegramAlertPreferences
import com.example.data.model.TelegramStatusResponse
import com.example.data.model.TelegramTestRequest
import com.example.data.model.TelegramTestResponse
import com.example.data.model.TokenResponse
import com.example.data.remote.Mt5ApiService
import com.example.data.remote.Mt5NetworkFactory
import com.example.data.remote.Mt5WebSocketClient
import com.example.data.remote.WsStreamEvent
import com.squareup.moshi.Moshi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.emptyFlow
import retrofit2.Response

data class AuthSession(
  val baseUrl: String,
  val accountId: Long,
  val server: String,
  val accessToken: String,
  val expiresInSeconds: Int,
)

interface TradingRepository {
  val session: StateFlow<AuthSession?>

  suspend fun login(
    baseUrl: String,
    accountId: Long,
    password: String,
    server: String,
  ): Result<TokenResponse>

  fun logout()

  suspend fun getAccountSummary(): Result<AccountSummaryResponse>

  suspend fun executeOrder(request: OrderExecuteRequest): Result<OrderResponse>

  suspend fun modifyPosition(ticket: Long, sl: Double?, tp: Double?): Result<PositionDto>

  suspend fun closePosition(ticket: Long, volume: Double? = null): Result<OrderCloseResponse>

  suspend fun getTelegramSettings(): Result<TelegramStatusResponse>

  suspend fun updateTelegramSettings(
    preferences: TelegramAlertPreferences
  ): Result<TelegramStatusResponse>

  suspend fun sendTelegramTest(message: String? = null): Result<TelegramTestResponse>

  suspend fun getMarketHistory(
    symbol: String,
    timeframe: CandleTimeframe,
    count: Int = 60,
  ): Result<MarketHistoryResponse>

  fun observeMarketStream(symbols: List<String>): Flow<WsStreamEvent>
}

class Mt5TradingRepository(
  private val moshi: Moshi = Mt5NetworkFactory.createMoshi(),
  private val serviceFactory: (String) -> Mt5ApiService = Mt5NetworkFactory::createApiService,
  private val webSocketClient: Mt5WebSocketClient =
    Mt5WebSocketClient(Mt5NetworkFactory.createOkHttpClient(), moshi),
) : TradingRepository {

  private val errorAdapter = moshi.adapter(ApiError::class.java)
  private val _session = MutableStateFlow<AuthSession?>(null)
  override val session: StateFlow<AuthSession?> = _session.asStateFlow()

  private var activeApiService: Mt5ApiService? = null

  override suspend fun login(
    baseUrl: String,
    accountId: Long,
    password: String,
    server: String,
  ): Result<TokenResponse> {
    val cleanUrl = baseUrl.trim().trimEnd('/')
    if (!cleanUrl.startsWith("http://") && !cleanUrl.startsWith("https://")) {
      return Result.failure(IllegalArgumentException("Base URL must start with http:// or https://"))
    }
    val service = serviceFactory(cleanUrl)
    return safeApiCall {
      service.login(LoginRequest(accountId = accountId, password = password, server = server))
    }.onSuccess { token ->
      activeApiService = service
      _session.value =
        AuthSession(
          baseUrl = cleanUrl,
          accountId = token.accountId,
          server = server,
          accessToken = token.accessToken,
          expiresInSeconds = token.expiresIn,
        )
    }
  }

  override fun logout() {
    _session.value = null
    activeApiService = null
  }

  override suspend fun getAccountSummary(): Result<AccountSummaryResponse> {
    val current = _session.value ?: return Result.failure(IllegalStateException("Not authenticated"))
    val service = activeApiService ?: serviceFactory(current.baseUrl).also { activeApiService = it }
    return safeApiCall { service.getAccountSummary("Bearer ${current.accessToken}") }
  }

  override suspend fun executeOrder(request: OrderExecuteRequest): Result<OrderResponse> {
    val current = _session.value ?: return Result.failure(IllegalStateException("Not authenticated"))
    val service = activeApiService ?: serviceFactory(current.baseUrl).also { activeApiService = it }
    return safeApiCall { service.executeOrder("Bearer ${current.accessToken}", request) }
  }

  override suspend fun modifyPosition(
    ticket: Long,
    sl: Double?,
    tp: Double?,
  ): Result<PositionDto> {
    val current = _session.value ?: return Result.failure(IllegalStateException("Not authenticated"))
    val service = activeApiService ?: serviceFactory(current.baseUrl).also { activeApiService = it }
    return safeApiCall {
      service.modifyOrder("Bearer ${current.accessToken}", ticket, OrderModifyRequest(sl = sl, tp = tp))
    }
  }

  override suspend fun closePosition(ticket: Long, volume: Double?): Result<OrderCloseResponse> {
    val current = _session.value ?: return Result.failure(IllegalStateException("Not authenticated"))
    val service = activeApiService ?: serviceFactory(current.baseUrl).also { activeApiService = it }
    return safeApiCall { service.closeOrder("Bearer ${current.accessToken}", ticket, volume) }
  }

  override suspend fun getTelegramSettings(): Result<TelegramStatusResponse> {
    val current = _session.value ?: return Result.failure(IllegalStateException("Not authenticated"))
    val service = activeApiService ?: serviceFactory(current.baseUrl).also { activeApiService = it }
    return safeApiCall { service.getTelegramSettings("Bearer ${current.accessToken}") }
  }

  override suspend fun updateTelegramSettings(
    preferences: TelegramAlertPreferences
  ): Result<TelegramStatusResponse> {
    val current = _session.value ?: return Result.failure(IllegalStateException("Not authenticated"))
    val service = activeApiService ?: serviceFactory(current.baseUrl).also { activeApiService = it }
    return safeApiCall {
      service.updateTelegramSettings("Bearer ${current.accessToken}", preferences)
    }
  }

  override suspend fun sendTelegramTest(message: String?): Result<TelegramTestResponse> {
    val current = _session.value ?: return Result.failure(IllegalStateException("Not authenticated"))
    val service = activeApiService ?: serviceFactory(current.baseUrl).also { activeApiService = it }
    return safeApiCall {
      service.sendTelegramTest(
        "Bearer ${current.accessToken}",
        TelegramTestRequest(message = message),
      )
    }
  }

  override suspend fun getMarketHistory(
    symbol: String,
    timeframe: CandleTimeframe,
    count: Int,
  ): Result<MarketHistoryResponse> {
    val current = _session.value ?: return Result.failure(IllegalStateException("Not authenticated"))
    val service = activeApiService ?: serviceFactory(current.baseUrl).also { activeApiService = it }
    return safeApiCall {
      service.getMarketHistory(
        bearerToken = "Bearer ${current.accessToken}",
        symbol = symbol,
        timeframe = timeframe.name,
        count = count,
      )
    }
  }

  override fun observeMarketStream(symbols: List<String>): Flow<WsStreamEvent> {
    val current = _session.value ?: return emptyFlow()
    return webSocketClient.observeStreamWithReconnect(
      httpOrWsBaseUrl = current.baseUrl,
      bearerToken = current.accessToken,
      symbols = symbols,
    )
  }

  private suspend fun <T> safeApiCall(call: suspend () -> Response<T>): Result<T> {
    return try {
      val response = call()
      if (response.isSuccessful) {
        val body = response.body()
        if (body != null) {
          Result.success(body)
        } else {
          Result.failure(IllegalStateException("Empty response body (${response.code()})"))
        }
      } else {
        val rawError = response.errorBody()?.string()
        val parsedMsg =
          runCatching { rawError?.let { errorAdapter.fromJson(it)?.message } }.getOrNull()
        Result.failure(
          IllegalStateException(parsedMsg ?: "Request failed with HTTP ${response.code()}")
        )
      }
    } catch (exc: Exception) {
      Result.failure(exc)
    }
  }
}

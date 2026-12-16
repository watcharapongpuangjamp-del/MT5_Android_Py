package com.example.ui.trading

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.model.AccountSummaryResponse
import com.example.data.model.CandleDto
import com.example.data.model.CandleTimeframe
import com.example.data.model.MarketTickDto
import com.example.data.model.OrderExecuteRequest
import com.example.data.model.OrderSide
import com.example.data.model.OrderType
import com.example.data.model.PositionDto
import com.example.data.model.TelegramAlertPreferences
import com.example.data.model.TelegramStatusResponse
import com.example.data.model.WsEventType
import com.example.data.remote.WsStreamEvent
import com.example.data.repository.Mt5TradingRepository
import com.example.data.repository.TradingRepository
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class ConnectionStatus {
  DISCONNECTED,
  CONNECTING,
  CONNECTED,
  RECONNECTING,
}

enum class ChartMode {
  CANDLESTICK,
  LINE,
}

data class TradingUiState(
  val baseUrlInput: String = "http://10.0.2.2:8000",
  val accountIdInput: String = "",
  val passwordInput: String = "",
  val serverInput: String = "MetaQuotes-Demo",
  val isAuthenticated: Boolean = false,
  val isConnecting: Boolean = false,
  val connectionStatus: ConnectionStatus = ConnectionStatus.DISCONNECTED,
  val reconnectAttempt: Int = 0,
  val accountSummary: AccountSummaryResponse? = null,
  val marketTicks: Map<String, MarketTickDto> = emptyMap(),
  val watchlistSymbols: List<String> = listOf("EURUSD", "GBPUSD", "USDJPY", "XAUUSD", "BTCUSD"),
  val selectedSymbol: String = "EURUSD",
  val chartMode: ChartMode = ChartMode.CANDLESTICK,
  val selectedTimeframe: CandleTimeframe = CandleTimeframe.H1,
  val candles: List<CandleDto> = emptyList(),
  val isLoadingChart: Boolean = false,
  val inspectedCandleIndex: Int? = null,
  val lotSizeInput: String = "0.10",
  val orderType: OrderType = OrderType.MARKET,
  val pendingPriceInput: String = "",
  val slInput: String = "",
  val tpInput: String = "",
  val pendingConfirmSide: OrderSide? = null,
  val editingPosition: PositionDto? = null,
  val closingPosition: PositionDto? = null,
  val isSubmittingOrder: Boolean = false,
  val telegramStatus: TelegramStatusResponse? = null,
  val showTelegramSheet: Boolean = false,
  val isUpdatingTelegram: Boolean = false,
  val isSendingTelegramTest: Boolean = false,
  val statusMessage: String? = null,
  val errorMessage: String? = null,
)

class TradingViewModel(
  private val repository: TradingRepository = Mt5TradingRepository(),
) : ViewModel() {

  private val _uiState = MutableStateFlow(TradingUiState())
  val uiState: StateFlow<TradingUiState> = _uiState.asStateFlow()

  private var streamJob: Job? = null
  private var chartJob: Job? = null

  fun onBaseUrlChange(value: String) {
    _uiState.update { it.copy(baseUrlInput = value, errorMessage = null) }
  }

  fun onAccountIdChange(value: String) {
    _uiState.update { it.copy(accountIdInput = value.filter(Char::isDigit), errorMessage = null) }
  }

  fun onPasswordChange(value: String) {
    _uiState.update { it.copy(passwordInput = value, errorMessage = null) }
  }

  fun onServerChange(value: String) {
    _uiState.update { it.copy(serverInput = value, errorMessage = null) }
  }

  fun selectSymbol(symbol: String) {
    if (_uiState.value.selectedSymbol == symbol && _uiState.value.candles.isNotEmpty()) return
    _uiState.update { it.copy(selectedSymbol = symbol, inspectedCandleIndex = null) }
    if (_uiState.value.isAuthenticated) {
      fetchMarketHistory(symbol, _uiState.value.selectedTimeframe)
    }
  }

  fun selectChartMode(mode: ChartMode) {
    _uiState.update { it.copy(chartMode = mode) }
  }

  fun selectTimeframe(timeframe: CandleTimeframe) {
    if (_uiState.value.selectedTimeframe == timeframe && _uiState.value.candles.isNotEmpty()) return
    _uiState.update { it.copy(selectedTimeframe = timeframe, inspectedCandleIndex = null) }
    if (_uiState.value.isAuthenticated) {
      fetchMarketHistory(_uiState.value.selectedSymbol, timeframe)
    }
  }

  fun setInspectedCandle(index: Int?) {
    _uiState.update { it.copy(inspectedCandleIndex = index) }
  }

  fun onLotSizeChange(value: String) {
    _uiState.update { it.copy(lotSizeInput = value, errorMessage = null) }
  }

  fun selectOrderType(type: OrderType) {
    _uiState.update { it.copy(orderType = type, errorMessage = null) }
  }

  fun onPendingPriceChange(value: String) {
    _uiState.update { it.copy(pendingPriceInput = value, errorMessage = null) }
  }

  fun onSlChange(value: String) {
    _uiState.update { it.copy(slInput = value, errorMessage = null) }
  }

  fun onTpChange(value: String) {
    _uiState.update { it.copy(tpInput = value, errorMessage = null) }
  }

  fun clearMessages() {
    _uiState.update { it.copy(statusMessage = null, errorMessage = null) }
  }

  fun connect() {
    val state = _uiState.value
    val accountId = state.accountIdInput.toLongOrNull()
    if (accountId == null || accountId <= 0L) {
      _uiState.update { it.copy(errorMessage = "Enter a valid numeric MT5 Account ID.") }
      return
    }
    if (state.passwordInput.isBlank()) {
      _uiState.update { it.copy(errorMessage = "Enter your MT5 account password.") }
      return
    }
    if (state.serverInput.isBlank()) {
      _uiState.update { it.copy(errorMessage = "Enter your broker MT5 server name.") }
      return
    }

    viewModelScope.launch {
      _uiState.update {
        it.copy(
          isConnecting = true,
          connectionStatus = ConnectionStatus.CONNECTING,
          errorMessage = null,
          statusMessage = null,
        )
      }
      val loginResult =
        repository.login(
          baseUrl = state.baseUrlInput,
          accountId = accountId,
          password = state.passwordInput,
          server = state.serverInput.trim(),
        )

      loginResult
        .onSuccess {
          _uiState.update {
            it.copy(
              isAuthenticated = true,
              isConnecting = false,
              passwordInput = "",
              statusMessage = "Authenticated with MT5 Gateway",
            )
          }
          refreshAccountSummary()
          fetchTelegramStatus()
          fetchMarketHistory(_uiState.value.selectedSymbol, _uiState.value.selectedTimeframe)
          startMarketStream()
        }
        .onFailure { err ->
          _uiState.update {
            it.copy(
              isAuthenticated = false,
              isConnecting = false,
              connectionStatus = ConnectionStatus.DISCONNECTED,
              errorMessage = err.message ?: "Connection failed",
            )
          }
        }
    }
  }

  fun disconnect() {
    streamJob?.cancel()
    streamJob = null
    chartJob?.cancel()
    chartJob = null
    repository.logout()
    _uiState.update {
      it.copy(
        isAuthenticated = false,
        connectionStatus = ConnectionStatus.DISCONNECTED,
        reconnectAttempt = 0,
        accountSummary = null,
        telegramStatus = null,
        showTelegramSheet = false,
        marketTicks = emptyMap(),
        candles = emptyList(),
        isLoadingChart = false,
        inspectedCandleIndex = null,
        statusMessage = "Disconnected from MT5 Gateway",
      )
    }
  }

  fun refreshAccountSummary() {
    viewModelScope.launch {
      repository
        .getAccountSummary()
        .onSuccess { summary ->
          _uiState.update { it.copy(accountSummary = summary) }
        }
        .onFailure { err ->
          _uiState.update { it.copy(errorMessage = err.message ?: "Failed to refresh account") }
        }
    }
  }

  fun refreshChart() {
    val state = _uiState.value
    if (state.isAuthenticated) {
      fetchMarketHistory(state.selectedSymbol, state.selectedTimeframe)
    }
  }

  private fun fetchMarketHistory(symbol: String, timeframe: CandleTimeframe) {
    chartJob?.cancel()
    chartJob =
      viewModelScope.launch {
        _uiState.update { it.copy(isLoadingChart = true) }
        repository
          .getMarketHistory(symbol = symbol, timeframe = timeframe, count = 60)
          .onSuccess { history ->
            _uiState.update { state ->
              if (state.selectedSymbol == history.symbol && state.selectedTimeframe == history.timeframe) {
                state.copy(
                  candles = history.candles,
                  isLoadingChart = false,
                  inspectedCandleIndex = null,
                )
              } else {
                state.copy(isLoadingChart = false)
              }
            }
          }
          .onFailure { err ->
            _uiState.update {
              it.copy(
                isLoadingChart = false,
                errorMessage = err.message ?: "Failed to load chart history",
              )
            }
          }
      }
  }

  fun fetchTelegramStatus() {
    viewModelScope.launch {
      repository
        .getTelegramSettings()
        .onSuccess { status -> _uiState.update { it.copy(telegramStatus = status) } }
    }
  }

  fun openTelegramSheet() {
    _uiState.update { it.copy(showTelegramSheet = true) }
    fetchTelegramStatus()
  }

  fun dismissTelegramSheet() {
    _uiState.update { it.copy(showTelegramSheet = false) }
  }

  fun updateTelegramPreferences(preferences: TelegramAlertPreferences) {
    viewModelScope.launch {
      _uiState.update { it.copy(isUpdatingTelegram = true, errorMessage = null) }
      repository
        .updateTelegramSettings(preferences)
        .onSuccess { updated ->
          _uiState.update {
            it.copy(
              isUpdatingTelegram = false,
              telegramStatus = updated,
              statusMessage = "Telegram alert preferences saved",
            )
          }
        }
        .onFailure { err ->
          _uiState.update {
            it.copy(
              isUpdatingTelegram = false,
              errorMessage = err.message ?: "Failed to update Telegram preferences",
            )
          }
        }
    }
  }

  fun sendTelegramTestMessage(customMessage: String? = null) {
    viewModelScope.launch {
      _uiState.update { it.copy(isSendingTelegramTest = true, errorMessage = null) }
      repository
        .sendTelegramTest(customMessage?.takeIf { it.isNotBlank() })
        .onSuccess { res ->
          _uiState.update {
            it.copy(
              isSendingTelegramTest = false,
              statusMessage = if (res.sent) res.message else null,
              errorMessage = if (!res.sent) res.message else null,
            )
          }
        }
        .onFailure { err ->
          _uiState.update {
            it.copy(
              isSendingTelegramTest = false,
              errorMessage = err.message ?: "Failed to send Telegram test ping",
            )
          }
        }
    }
  }

  private fun startMarketStream() {
    streamJob?.cancel()
    val symbols = _uiState.value.watchlistSymbols
    streamJob =
      viewModelScope.launch {
        repository.observeMarketStream(symbols).collect { event ->
          when (event) {
            is WsStreamEvent.Connected -> {
              _uiState.update {
                it.copy(connectionStatus = ConnectionStatus.CONNECTED, reconnectAttempt = 0)
              }
            }
            is WsStreamEvent.Reconnecting -> {
              _uiState.update {
                it.copy(
                  connectionStatus = ConnectionStatus.RECONNECTING,
                  reconnectAttempt = event.attempt,
                )
              }
            }
            is WsStreamEvent.Disconnected -> {
              _uiState.update {
                it.copy(connectionStatus = ConnectionStatus.DISCONNECTED)
              }
            }
            is WsStreamEvent.Failure -> {
              _uiState.update {
                it.copy(
                  connectionStatus = ConnectionStatus.RECONNECTING,
                  errorMessage = event.message,
                )
              }
            }
            is WsStreamEvent.Message -> handleStreamEnvelope(event)
          }
        }
      }
  }

  private fun handleStreamEnvelope(event: WsStreamEvent.Message) {
    val env = event.envelope
    when (env.eventType) {
      WsEventType.TICK -> {
        val tick = env.tick ?: return
        _uiState.update { state ->
          val updatedCandles =
            if (tick.symbol == state.selectedSymbol && state.candles.isNotEmpty()) {
              applyTickToCandles(state.candles, tick, state.selectedTimeframe)
            } else {
              state.candles
            }
          state.copy(
            marketTicks = state.marketTicks + (tick.symbol to tick),
            candles = updatedCandles,
          )
        }
      }
      WsEventType.POSITION_UPDATE -> {
        val updatedPos = env.position ?: return
        _uiState.update { state ->
          val summary = state.accountSummary ?: return@update state
          val updatedList =
            if (summary.openPositions.any { it.ticket == updatedPos.ticket }) {
              summary.openPositions.map { if (it.ticket == updatedPos.ticket) updatedPos else it }
            } else {
              summary.openPositions + updatedPos
            }
          val totalProfit = updatedList.sumOf { it.profit }
          val newEquity = env.accountEquity ?: (summary.balance + totalProfit)
          state.copy(
            accountSummary =
              summary.copy(
                openPositions = updatedList,
                profit = totalProfit,
                equity = newEquity,
              )
          )
        }
      }
      WsEventType.ACCOUNT_HEARTBEAT -> {
        val equity = env.accountEquity ?: return
        _uiState.update { state ->
          val summary = state.accountSummary ?: return@update state
          state.copy(accountSummary = summary.copy(equity = equity))
        }
      }
      WsEventType.ERROR -> {
        val msg = env.error?.message ?: "Stream error"
        _uiState.update { it.copy(errorMessage = msg) }
      }
    }
  }

  fun requestOrderConfirmation(side: OrderSide) {
    val state = _uiState.value
    val volume = state.lotSizeInput.toDoubleOrNull()
    if (volume == null || volume <= 0.0 || volume > 100.0) {
      _uiState.update { it.copy(errorMessage = "Lot size must be between 0.01 and 100.0") }
      return
    }
    if (state.orderType != OrderType.MARKET) {
      val price = state.pendingPriceInput.toDoubleOrNull()
      if (price == null || price <= 0.0) {
        _uiState.update { it.copy(errorMessage = "Entry price is required for pending orders") }
        return
      }
    }
    _uiState.update { it.copy(pendingConfirmSide = side, errorMessage = null) }
  }

  fun dismissOrderConfirmation() {
    _uiState.update { it.copy(pendingConfirmSide = null) }
  }

  fun confirmAndSubmitOrder() {
    val state = _uiState.value
    val side = state.pendingConfirmSide ?: return
    val volume = state.lotSizeInput.toDoubleOrNull() ?: return
    val price =
      if (state.orderType == OrderType.MARKET) null else state.pendingPriceInput.toDoubleOrNull()
    val sl = state.slInput.takeIf { it.isNotBlank() }?.toDoubleOrNull()
    val tp = state.tpInput.takeIf { it.isNotBlank() }?.toDoubleOrNull()

    viewModelScope.launch {
      _uiState.update { it.copy(pendingConfirmSide = null, isSubmittingOrder = true) }
      val req =
        OrderExecuteRequest(
          symbol = state.selectedSymbol,
          side = side,
          volume = volume,
          orderType = state.orderType,
          price = price,
          sl = sl,
          tp = tp,
        )
      repository
        .executeOrder(req)
        .onSuccess { res ->
          _uiState.update {
            it.copy(
              isSubmittingOrder = false,
              statusMessage =
                "${res.side.name} ${res.volume} ${res.symbol} (#${res.ticket}) ${res.status.name}",
            )
          }
          refreshAccountSummary()
        }
        .onFailure { err ->
          _uiState.update {
            it.copy(
              isSubmittingOrder = false,
              errorMessage = err.message ?: "Order execution failed",
            )
          }
        }
    }
  }

  fun openModifyDialog(position: PositionDto) {
    _uiState.update { it.copy(editingPosition = position) }
  }

  fun dismissModifyDialog() {
    _uiState.update { it.copy(editingPosition = null) }
  }

  fun submitModifyPosition(ticket: Long, sl: Double?, tp: Double?) {
    viewModelScope.launch {
      _uiState.update { it.copy(editingPosition = null, isSubmittingOrder = true) }
      repository
        .modifyPosition(ticket = ticket, sl = sl, tp = tp)
        .onSuccess {
          _uiState.update {
            it.copy(isSubmittingOrder = false, statusMessage = "Updated SL/TP for #$ticket")
          }
          refreshAccountSummary()
        }
        .onFailure { err ->
          _uiState.update {
            it.copy(
              isSubmittingOrder = false,
              errorMessage = err.message ?: "Failed to modify position",
            )
          }
        }
    }
  }

  fun openCloseDialog(position: PositionDto) {
    _uiState.update { it.copy(closingPosition = position) }
  }

  fun dismissCloseDialog() {
    _uiState.update { it.copy(closingPosition = null) }
  }

  fun submitClosePosition(ticket: Long, partialVolume: Double? = null) {
    viewModelScope.launch {
      _uiState.update { it.copy(closingPosition = null, isSubmittingOrder = true) }
      repository
        .closePosition(ticket = ticket, volume = partialVolume)
        .onSuccess { res ->
          _uiState.update {
            it.copy(isSubmittingOrder = false, statusMessage = res.message)
          }
          refreshAccountSummary()
        }
        .onFailure { err ->
          _uiState.update {
            it.copy(
              isSubmittingOrder = false,
              errorMessage = err.message ?: "Failed to close position",
            )
          }
        }
    }
  }

  fun cancelPendingOrder(ticket: Long) {
    submitClosePosition(ticket = ticket, partialVolume = null)
  }

  override fun onCleared() {
    super.onCleared()
    streamJob?.cancel()
    chartJob?.cancel()
  }

  private fun applyTickToCandles(
    candles: List<CandleDto>,
    tick: MarketTickDto,
    timeframe: CandleTimeframe,
  ): List<CandleDto> {
    if (candles.isEmpty()) return candles
    val last = candles.last()
    val price = tick.bid
    val bucketSec = timeframe.durationSeconds
    val tickEpoch = parseUtcEpochSeconds(tick.timestamp)
    val lastEpoch = parseUtcEpochSeconds(last.timestamp)

    return if (tickEpoch != null && lastEpoch != null && (tickEpoch / bucketSec) > (lastEpoch / bucketSec)) {
      val newBucketIso = formatUtcEpochSeconds((tickEpoch / bucketSec) * bucketSec)
      val newBar =
        CandleDto(
          timestamp = newBucketIso,
          open = last.close,
          high = maxOf(last.close, price),
          low = minOf(last.close, price),
          close = price,
          volume = 1,
        )
      (candles + newBar).takeLast(120)
    } else {
      val updatedLast =
        last.copy(
          high = maxOf(last.high, price),
          low = minOf(last.low, price),
          close = price,
          volume = last.volume + 1,
        )
      candles.dropLast(1) + updatedLast
    }
  }

  private fun parseUtcEpochSeconds(iso: String): Long? {
    val clean = iso.substringBefore(".").removeSuffix("Z").substringBefore("+")
    return runCatching {
      val fmt =
        SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.US).apply {
          timeZone = TimeZone.getTimeZone("UTC")
        }
      (fmt.parse(clean)?.time ?: return null) / 1000L
    }.getOrNull()
  }

  private fun formatUtcEpochSeconds(epochSeconds: Long): String {
    val fmt =
      SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US).apply {
        timeZone = TimeZone.getTimeZone("UTC")
      }
    return fmt.format(Date(epochSeconds * 1000L))
  }
}

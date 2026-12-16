package com.example

import com.example.data.model.AccountSummaryResponse
import com.example.data.model.CandleDto
import com.example.data.model.CandleTimeframe
import com.example.data.model.MarketHistoryResponse
import com.example.data.model.MarketTickDto
import com.example.data.model.OrderCloseResponse
import com.example.data.model.OrderExecuteRequest
import com.example.data.model.OrderResponse
import com.example.data.model.OrderSide
import com.example.data.model.OrderStatus
import com.example.data.model.OrderType
import com.example.data.model.PositionDto
import com.example.data.model.TelegramAlertPreferences
import com.example.data.model.TelegramStatusResponse
import com.example.data.model.TelegramTestResponse
import com.example.data.model.TokenResponse
import com.example.data.model.WsEventType
import com.example.data.model.WsStreamEnvelope
import com.example.data.remote.WsStreamEvent
import com.example.data.repository.AuthSession
import com.example.data.repository.TradingRepository
import com.example.ui.trading.ChartMode
import com.example.ui.trading.ConnectionStatus
import com.example.ui.trading.TradingViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class TradingViewModelTest {

  private val testDispatcher = StandardTestDispatcher()

  @Before
  fun setUp() {
    Dispatchers.setMain(testDispatcher)
  }

  @After
  fun tearDown() {
    Dispatchers.resetMain()
  }

  @Test
  fun connectLoadsSummaryAndProcessesLiveWebSocketTicksAndPositions() =
    runTest(testDispatcher) {
      val repo = FakeTradingRepository()
      val viewModel = TradingViewModel(repo)

      viewModel.onAccountIdChange("10020030")
      viewModel.onPasswordChange("valid-pass")
      viewModel.onServerChange("MetaQuotes-Demo")
      viewModel.connect()
      advanceUntilIdle()

      assertTrue(viewModel.uiState.value.isAuthenticated)
      assertEquals(25000.0, viewModel.uiState.value.accountSummary?.balance ?: 0.0, 0.01)

      repo.streamFlow.emit(WsStreamEvent.Connected)
      advanceUntilIdle()
      assertEquals(ConnectionStatus.CONNECTED, viewModel.uiState.value.connectionStatus)

      repo.streamFlow.emit(
        WsStreamEvent.Message(
          WsStreamEnvelope(
            eventType = WsEventType.TICK,
            timestamp = "2026-12-16T10:00:01Z",
            tick = MarketTickDto("EURUSD", 1.0860, 1.0862, 2, "2026-12-16T10:00:01Z"),
          )
        )
      )
      advanceUntilIdle()
      assertEquals(1.0860, viewModel.uiState.value.marketTicks["EURUSD"]?.bid ?: 0.0, 0.0001)

      repo.streamFlow.emit(
        WsStreamEvent.Message(
          WsStreamEnvelope(
            eventType = WsEventType.POSITION_UPDATE,
            timestamp = "2026-12-16T10:00:02Z",
            position =
              PositionDto(
                ticket = 700101L,
                symbol = "EURUSD",
                side = OrderSide.BUY,
                volume = 0.25,
                priceOpen = 1.0850,
                priceCurrent = 1.0860,
                profit = 25.0,
                openedAt = "2026-12-16T09:55:00Z",
              ),
            accountEquity = 25025.0,
          )
        )
      )
      advanceUntilIdle()
      assertEquals(25025.0, viewModel.uiState.value.accountSummary?.equity ?: 0.0, 0.01)
      assertEquals(25.0, viewModel.uiState.value.accountSummary?.openPositions?.first()?.profit ?: 0.0, 0.01)

      repo.streamFlow.emit(WsStreamEvent.Reconnecting(attempt = 2, delayMs = 2000L))
      advanceUntilIdle()
      assertEquals(ConnectionStatus.RECONNECTING, viewModel.uiState.value.connectionStatus)
      assertEquals(2, viewModel.uiState.value.reconnectAttempt)

      viewModel.disconnect()
      assertFalse(viewModel.uiState.value.isAuthenticated)
    }

  @Test
  fun orderExecutionModifyAndCloseFlowsUpdateState() =
    runTest(testDispatcher) {
      val repo = FakeTradingRepository()
      val viewModel = TradingViewModel(repo)

      viewModel.onAccountIdChange("10020030")
      viewModel.onPasswordChange("valid-pass")
      viewModel.connect()
      advanceUntilIdle()

      viewModel.selectSymbol("XAUUSD")
      viewModel.onLotSizeChange("0.50")
      viewModel.onSlChange("2620.0")
      viewModel.onTpChange("2680.0")
      viewModel.requestOrderConfirmation(OrderSide.BUY)
      assertEquals(OrderSide.BUY, viewModel.uiState.value.pendingConfirmSide)

      viewModel.confirmAndSubmitOrder()
      advanceUntilIdle()
      assertNull(viewModel.uiState.value.pendingConfirmSide)
      assertEquals("BUY 0.5 XAUUSD (#700102) FILLED", viewModel.uiState.value.statusMessage)
      assertEquals(2, viewModel.uiState.value.accountSummary?.openPositions?.size)

      viewModel.submitModifyPosition(ticket = 700102L, sl = 2630.0, tp = 2700.0)
      advanceUntilIdle()
      assertEquals("Updated SL/TP for #700102", viewModel.uiState.value.statusMessage)

      viewModel.submitClosePosition(ticket = 700102L, partialVolume = 0.20)
      advanceUntilIdle()
      assertEquals("Partial close executed", viewModel.uiState.value.statusMessage)
      assertEquals(0.30, repo.positions.first { it.ticket == 700102L }.volume, 0.001)
    }

  @Test
  fun invalidLotSizeSetsErrorMessageWithoutSubmitting() =
    runTest(testDispatcher) {
      val repo = FakeTradingRepository()
      val viewModel = TradingViewModel(repo)

      viewModel.onLotSizeChange("0")
      viewModel.requestOrderConfirmation(OrderSide.SELL)

      assertNull(viewModel.uiState.value.pendingConfirmSide)
      assertEquals("Lot size must be between 0.01 and 100.0", viewModel.uiState.value.errorMessage)
    }

  @Test
  fun telegramSettingsLoadUpdateAndTestPingUpdateState() =
    runTest(testDispatcher) {
      val repo = FakeTradingRepository()
      val viewModel = TradingViewModel(repo)

      viewModel.onAccountIdChange("10020030")
      viewModel.onPasswordChange("valid-pass")
      viewModel.connect()
      advanceUntilIdle()

      assertTrue(viewModel.uiState.value.telegramStatus?.botConfigured == true)
      assertEquals(1, viewModel.uiState.value.telegramStatus?.allowedChatCount)

      viewModel.openTelegramSheet()
      assertTrue(viewModel.uiState.value.showTelegramSheet)

      val updatedPrefs =
        TelegramAlertPreferences(
          notifyOrderOpen = true,
          notifyOrderClose = false,
          notifyMarginWarning = true,
          notifyDailySummary = false,
          marginWarningThresholdPct = 125.0,
        )
      viewModel.updateTelegramPreferences(updatedPrefs)
      advanceUntilIdle()

      assertEquals(false, viewModel.uiState.value.telegramStatus?.preferences?.notifyOrderClose)
      assertEquals(
        125.0,
        viewModel.uiState.value.telegramStatus?.preferences?.marginWarningThresholdPct ?: 0.0,
        0.01,
      )
      assertEquals("Telegram alert preferences saved", viewModel.uiState.value.statusMessage)

      viewModel.sendTelegramTestMessage("Check connection")
      advanceUntilIdle()
      assertEquals("Test ping delivered to 1 chat(s).", viewModel.uiState.value.statusMessage)
    }

  @Test
  fun chartLoadsHistorySwitchesTimeframeAndUpdatesLiveCandleFromTicks() =
    runTest(testDispatcher) {
      val repo = FakeTradingRepository()
      val viewModel = TradingViewModel(repo)

      viewModel.onAccountIdChange("10020030")
      viewModel.onPasswordChange("valid-pass")
      viewModel.connect()
      advanceUntilIdle()

      assertEquals(ChartMode.CANDLESTICK, viewModel.uiState.value.chartMode)
      assertEquals(CandleTimeframe.H1, viewModel.uiState.value.selectedTimeframe)
      assertEquals(3, viewModel.uiState.value.candles.size)

      // Live tick updates last candle close/high within same hour bucket
      repo.streamFlow.emit(
        WsStreamEvent.Message(
          WsStreamEnvelope(
            eventType = WsEventType.TICK,
            timestamp = "2026-12-16T10:15:00Z",
            tick = MarketTickDto("EURUSD", 1.0910, 1.0912, 2, "2026-12-16T10:15:00Z"),
          )
        )
      )
      advanceUntilIdle()
      val updatedLast = viewModel.uiState.value.candles.last()
      assertEquals(1.0910, updatedLast.close, 0.0001)
      assertEquals(1.0910, updatedLast.high, 0.0001)

      // Next hour bucket opens a new candle
      repo.streamFlow.emit(
        WsStreamEvent.Message(
          WsStreamEnvelope(
            eventType = WsEventType.TICK,
            timestamp = "2026-12-16T11:02:00Z",
            tick = MarketTickDto("EURUSD", 1.0925, 1.0927, 2, "2026-12-16T11:02:00Z"),
          )
        )
      )
      advanceUntilIdle()
      assertEquals(4, viewModel.uiState.value.candles.size)
      assertEquals(1.0910, viewModel.uiState.value.candles.last().open, 0.0001)
      assertEquals(1.0925, viewModel.uiState.value.candles.last().close, 0.0001)

      viewModel.selectChartMode(ChartMode.LINE)
      assertEquals(ChartMode.LINE, viewModel.uiState.value.chartMode)

      viewModel.selectTimeframe(CandleTimeframe.M15)
      advanceUntilIdle()
      assertEquals(CandleTimeframe.M15, viewModel.uiState.value.selectedTimeframe)
      assertEquals(3, viewModel.uiState.value.candles.size)
    }
}

private class FakeTradingRepository : TradingRepository {
  private val _session = MutableStateFlow<AuthSession?>(null)
  override val session: StateFlow<AuthSession?> = _session.asStateFlow()

  val streamFlow = MutableSharedFlow<WsStreamEvent>()

  val positions =
    mutableListOf(
      PositionDto(
        ticket = 700101L,
        symbol = "EURUSD",
        side = OrderSide.BUY,
        volume = 0.25,
        priceOpen = 1.0850,
        priceCurrent = 1.0855,
        profit = 12.5,
        openedAt = "2026-12-16T09:55:00Z",
      )
    )

  override suspend fun login(
    baseUrl: String,
    accountId: Long,
    password: String,
    server: String,
  ): Result<TokenResponse> {
    _session.value = AuthSession(baseUrl, accountId, server, "fake-jwt", 3600)
    return Result.success(TokenResponse("fake-jwt", "bearer", 3600, accountId))
  }

  override fun logout() {
    _session.value = null
  }

  override suspend fun getAccountSummary(): Result<AccountSummaryResponse> {
    val totalProfit = positions.sumOf { it.profit }
    return Result.success(
      AccountSummaryResponse(
        accountId = 10020030L,
        server = "MetaQuotes-Demo",
        currency = "USD",
        balance = 25000.0,
        equity = 25000.0 + totalProfit,
        margin = 125.0,
        freeMargin = 24875.0 + totalProfit,
        marginLevel = 20000.0,
        profit = totalProfit,
        leverage = 100,
        openPositions = positions.toList(),
        updatedAt = "2026-12-16T10:00:00Z",
      )
    )
  }

  override suspend fun executeOrder(request: OrderExecuteRequest): Result<OrderResponse> {
    val newPos =
      PositionDto(
        ticket = 700102L,
        symbol = request.symbol,
        side = request.side,
        volume = request.volume,
        priceOpen = 2645.50,
        priceCurrent = 2645.50,
        sl = request.sl,
        tp = request.tp,
        profit = 0.0,
        openedAt = "2026-12-16T10:01:00Z",
      )
    positions.add(newPos)
    return Result.success(
      OrderResponse(
        ticket = 700102L,
        symbol = request.symbol,
        side = request.side,
        volume = request.volume,
        priceOpen = 2645.50,
        sl = request.sl,
        tp = request.tp,
        status = OrderStatus.FILLED,
        executedAt = "2026-12-16T10:01:00Z",
        message = "Filled",
      )
    )
  }

  override suspend fun modifyPosition(ticket: Long, sl: Double?, tp: Double?): Result<PositionDto> {
    val idx = positions.indexOfFirst { it.ticket == ticket }
    val updated = positions[idx].copy(sl = sl, tp = tp)
    positions[idx] = updated
    return Result.success(updated)
  }

  override suspend fun closePosition(ticket: Long, volume: Double?): Result<OrderCloseResponse> {
    val idx = positions.indexOfFirst { it.ticket == ticket }
    val current = positions[idx]
    if (volume != null && volume < current.volume) {
      positions[idx] = current.copy(volume = current.volume - volume)
    } else {
      positions.removeAt(idx)
    }
    return Result.success(
      OrderCloseResponse(
        ticket = ticket,
        closed = true,
        closePrice = current.priceCurrent,
        profit = current.profit,
        closedAt = "2026-12-16T10:05:00Z",
        message = "Partial close executed",
      )
    )
  }

  private var telegramPreferences = TelegramAlertPreferences()

  override suspend fun getTelegramSettings(): Result<TelegramStatusResponse> =
    Result.success(
      TelegramStatusResponse(
        enabled = true,
        botConfigured = true,
        pollingActive = true,
        allowedChatCount = 1,
        preferences = telegramPreferences,
      )
    )

  override suspend fun updateTelegramSettings(
    preferences: TelegramAlertPreferences
  ): Result<TelegramStatusResponse> {
    telegramPreferences = preferences
    return getTelegramSettings()
  }

  override suspend fun sendTelegramTest(message: String?): Result<TelegramTestResponse> =
    Result.success(
      TelegramTestResponse(
        sent = true,
        deliveredChatCount = 1,
        message = "Test ping delivered to 1 chat(s).",
      )
    )

  override suspend fun getMarketHistory(
    symbol: String,
    timeframe: CandleTimeframe,
    count: Int,
  ): Result<MarketHistoryResponse> =
    Result.success(
      MarketHistoryResponse(
        symbol = symbol,
        timeframe = timeframe,
        candles =
          listOf(
            CandleDto("2026-12-16T08:00:00Z", 1.0830, 1.0850, 1.0820, 1.0845, 120),
            CandleDto("2026-12-16T09:00:00Z", 1.0845, 1.0865, 1.0840, 1.0855, 150),
            CandleDto("2026-12-16T10:00:00Z", 1.0855, 1.0870, 1.0848, 1.0860, 180),
          ),
        updatedAt = "2026-12-16T10:00:00Z",
      )
    )

  override fun observeMarketStream(symbols: List<String>): Flow<WsStreamEvent> = streamFlow
}

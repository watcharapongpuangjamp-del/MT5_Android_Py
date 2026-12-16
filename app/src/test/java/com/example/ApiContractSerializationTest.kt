package com.example

import com.example.data.model.AccountSummaryResponse
import com.example.data.model.CandleTimeframe
import com.example.data.model.LoginRequest
import com.example.data.model.MarketHistoryResponse
import com.example.data.model.MarketTickDto
import com.example.data.model.OrderCloseResponse
import com.example.data.model.OrderExecuteRequest
import com.example.data.model.OrderModifyRequest
import com.example.data.model.OrderResponse
import com.example.data.model.OrderSide
import com.example.data.model.OrderStatus
import com.example.data.model.OrderType
import com.example.data.model.PendingOrderDto
import com.example.data.model.TelegramAlertPreferences
import com.example.data.model.TelegramStatusResponse
import com.example.data.model.TelegramTestRequest
import com.example.data.model.TelegramTestResponse
import com.example.data.model.TokenResponse
import com.example.data.model.WsEventType
import com.example.data.model.WsStreamEnvelope
import com.squareup.moshi.Moshi
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ApiContractSerializationTest {

  private val moshi = Moshi.Builder().build()

  @Test
  fun loginRequestAndTokenResponseMatchFastApiSnakeCaseKeys() {
    val reqAdapter = moshi.adapter(LoginRequest::class.java)
    val jsonReq = reqAdapter.toJson(LoginRequest(10020030L, "secret", "MetaQuotes-Demo"))
    assertTrue(jsonReq.contains("\"account_id\":10020030"))
    assertTrue(jsonReq.contains("\"server\":\"MetaQuotes-Demo\""))

    val tokenJson =
      """{"access_token":"eyJhbGciOi","token_type":"bearer","expires_in":3600,"account_id":10020030}"""
    val parsedToken = moshi.adapter(TokenResponse::class.java).fromJson(tokenJson)
    assertNotNull(parsedToken)
    assertEquals(3600, parsedToken?.expiresIn)
    assertEquals(10020030L, parsedToken?.accountId)
  }

  @Test
  fun orderExecuteModifyAndCloseContractsDeserializeCorrectly() {
    val orderReq =
      OrderExecuteRequest(
        symbol = "EURUSD",
        side = OrderSide.BUY,
        volume = 0.25,
        orderType = OrderType.MARKET,
        sl = 1.0800,
        tp = 1.0950,
      )
    val orderReqJson = moshi.adapter(OrderExecuteRequest::class.java).toJson(orderReq)
    assertTrue(orderReqJson.contains("\"order_type\":\"MARKET\""))

    val modifyJson = moshi.adapter(OrderModifyRequest::class.java).toJson(OrderModifyRequest(1.0820, 1.0980))
    assertTrue(modifyJson.contains("\"sl\":1.082"))
    assertTrue(modifyJson.contains("\"tp\":1.098"))

    val orderResJson =
      """{"ticket":550011,"symbol":"EURUSD","side":"BUY","volume":0.25,"price_open":1.085,"status":"FILLED","executed_at":"2026-12-16T10:00:00Z"}"""
    val orderRes = moshi.adapter(OrderResponse::class.java).fromJson(orderResJson)
    assertEquals(OrderStatus.FILLED, orderRes?.status)
    assertEquals(550011L, orderRes?.ticket)

    val closeJson =
      """{"ticket":550011,"closed":true,"close_price":1.0865,"profit":37.5,"closed_at":"2026-12-16T10:05:00Z","message":"Closed"}"""
    val closeRes = moshi.adapter(OrderCloseResponse::class.java).fromJson(closeJson)
    assertEquals(true, closeRes?.closed)
  }

  @Test
  fun accountSummaryPendingOrdersAndWebSocketEnvelopeRoundTrip() {
    val pendingJson =
      """{"ticket":700199,"symbol":"EURUSD","side":"BUY","order_type":"LIMIT","volume":0.10,"price_open":1.075,"price_current":1.085,"placed_at":"2026-12-16T10:00:00Z"}"""
    val pending = moshi.adapter(PendingOrderDto::class.java).fromJson(pendingJson)
    assertEquals(OrderType.LIMIT, pending?.orderType)

    val summaryJson =
      """{"account_id":10020030,"server":"MetaQuotes-Demo","currency":"USD","balance":10000.0,"equity":10120.5,"margin":250.0,"free_margin":9870.5,"margin_level":4048.2,"profit":120.5,"leverage":100,"open_positions":[],"pending_orders":[$pendingJson],"updated_at":"2026-12-16T10:00:00Z"}"""
    val summary = moshi.adapter(AccountSummaryResponse::class.java).fromJson(summaryJson)
    assertEquals("USD", summary?.currency)
    assertEquals(1, summary?.pendingOrders?.size)
    assertEquals(10120.5, summary?.equity ?: 0.0, 0.001)

    val wsEnvelope =
      WsStreamEnvelope(
        eventType = WsEventType.TICK,
        timestamp = "2026-12-16T10:00:01Z",
        tick = MarketTickDto("EURUSD", 1.0851, 1.0853, 2, "2026-12-16T10:00:01Z"),
      )
    val wsJson = moshi.adapter(WsStreamEnvelope::class.java).toJson(wsEnvelope)
    assertTrue(wsJson.contains("\"event_type\":\"TICK\""))
    assertTrue(wsJson.contains("\"spread_points\":2"))
  }

  @Test
  fun telegramContractsSerializeAndDeserializeWithSnakeCase() {
    val prefs =
      TelegramAlertPreferences(
        notifyOrderOpen = true,
        notifyOrderClose = false,
        notifyMarginWarning = true,
        notifyDailySummary = false,
        marginWarningThresholdPct = 135.0,
      )
    val prefsJson = moshi.adapter(TelegramAlertPreferences::class.java).toJson(prefs)
    assertTrue(prefsJson.contains("\"notify_order_close\":false"))
    assertTrue(prefsJson.contains("\"margin_warning_threshold_pct\":135.0"))

    val statusJson =
      """{"enabled":true,"bot_configured":true,"polling_active":true,"allowed_chat_count":2,"preferences":$prefsJson}"""
    val status = moshi.adapter(TelegramStatusResponse::class.java).fromJson(statusJson)
    assertEquals(true, status?.enabled)
    assertEquals(2, status?.allowedChatCount)
    assertEquals(false, status?.preferences?.notifyOrderClose)

    val testReqJson =
      moshi.adapter(TelegramTestRequest::class.java).toJson(TelegramTestRequest("Ping!"))
    assertTrue(testReqJson.contains("\"message\":\"Ping!\""))

    val testResJson =
      """{"sent":true,"delivered_chat_count":2,"message":"Test ping delivered to 2 chat(s)."}"""
    val testRes = moshi.adapter(TelegramTestResponse::class.java).fromJson(testResJson)
    assertEquals(true, testRes?.sent)
    assertEquals(2, testRes?.deliveredChatCount)
  }

  @Test
  fun marketHistoryCandlesDeserializeAndSerializeWithSnakeCase() {
    val json =
      """{"symbol":"XAUUSD","timeframe":"M15","candles":[{"timestamp":"2026-12-16T09:00:00Z","open":2640.0,"high":2648.5,"low":2638.2,"close":2645.5,"volume":412}],"updated_at":"2026-12-16T09:15:00Z"}"""
    val history = moshi.adapter(MarketHistoryResponse::class.java).fromJson(json)
    assertNotNull(history)
    assertEquals("XAUUSD", history?.symbol)
    assertEquals(CandleTimeframe.M15, history?.timeframe)
    assertEquals(1, history?.candles?.size)
    assertEquals(2645.5, history?.candles?.first()?.close ?: 0.0, 0.01)
    assertEquals(412, history?.candles?.first()?.volume)
  }
}

package com.example.data.model

import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass

enum class OrderSide {
  @Json(name = "BUY") BUY,
  @Json(name = "SELL") SELL,
}

enum class OrderType {
  @Json(name = "MARKET") MARKET,
  @Json(name = "LIMIT") LIMIT,
  @Json(name = "STOP") STOP,
}

enum class OrderStatus {
  @Json(name = "FILLED") FILLED,
  @Json(name = "PENDING") PENDING,
  @Json(name = "PARTIAL") PARTIAL,
  @Json(name = "REJECTED") REJECTED,
  @Json(name = "CANCELLED") CANCELLED,
}

enum class WsEventType {
  @Json(name = "TICK") TICK,
  @Json(name = "POSITION_UPDATE") POSITION_UPDATE,
  @Json(name = "ACCOUNT_HEARTBEAT") ACCOUNT_HEARTBEAT,
  @Json(name = "ERROR") ERROR,
}

@JsonClass(generateAdapter = true)
data class ApiError(
  @Json(name = "code") val code: String,
  @Json(name = "message") val message: String,
  @Json(name = "detail") val detail: String? = null,
)

@JsonClass(generateAdapter = true)
data class LoginRequest(
  @Json(name = "account_id") val accountId: Long,
  @Json(name = "password") val password: String,
  @Json(name = "server") val server: String,
)

@JsonClass(generateAdapter = true)
data class TokenResponse(
  @Json(name = "access_token") val accessToken: String,
  @Json(name = "token_type") val tokenType: String = "bearer",
  @Json(name = "expires_in") val expiresIn: Int,
  @Json(name = "account_id") val accountId: Long,
)

@JsonClass(generateAdapter = true)
data class PositionDto(
  @Json(name = "ticket") val ticket: Long,
  @Json(name = "symbol") val symbol: String,
  @Json(name = "side") val side: OrderSide,
  @Json(name = "volume") val volume: Double,
  @Json(name = "price_open") val priceOpen: Double,
  @Json(name = "price_current") val priceCurrent: Double,
  @Json(name = "sl") val sl: Double? = null,
  @Json(name = "tp") val tp: Double? = null,
  @Json(name = "profit") val profit: Double,
  @Json(name = "swap") val swap: Double = 0.0,
  @Json(name = "magic") val magic: Int = 0,
  @Json(name = "comment") val comment: String? = null,
  @Json(name = "opened_at") val openedAt: String,
)

@JsonClass(generateAdapter = true)
data class PendingOrderDto(
  @Json(name = "ticket") val ticket: Long,
  @Json(name = "symbol") val symbol: String,
  @Json(name = "side") val side: OrderSide,
  @Json(name = "order_type") val orderType: OrderType,
  @Json(name = "volume") val volume: Double,
  @Json(name = "price_open") val priceOpen: Double,
  @Json(name = "price_current") val priceCurrent: Double,
  @Json(name = "sl") val sl: Double? = null,
  @Json(name = "tp") val tp: Double? = null,
  @Json(name = "magic") val magic: Int = 0,
  @Json(name = "comment") val comment: String? = null,
  @Json(name = "placed_at") val placedAt: String,
)

@JsonClass(generateAdapter = true)
data class AccountSummaryResponse(
  @Json(name = "account_id") val accountId: Long,
  @Json(name = "server") val server: String,
  @Json(name = "currency") val currency: String,
  @Json(name = "balance") val balance: Double,
  @Json(name = "equity") val equity: Double,
  @Json(name = "margin") val margin: Double,
  @Json(name = "free_margin") val freeMargin: Double,
  @Json(name = "margin_level") val marginLevel: Double,
  @Json(name = "profit") val profit: Double,
  @Json(name = "leverage") val leverage: Int,
  @Json(name = "open_positions") val openPositions: List<PositionDto> = emptyList(),
  @Json(name = "pending_orders") val pendingOrders: List<PendingOrderDto> = emptyList(),
  @Json(name = "updated_at") val updatedAt: String,
)

@JsonClass(generateAdapter = true)
data class OrderExecuteRequest(
  @Json(name = "symbol") val symbol: String,
  @Json(name = "side") val side: OrderSide,
  @Json(name = "volume") val volume: Double,
  @Json(name = "order_type") val orderType: OrderType = OrderType.MARKET,
  @Json(name = "price") val price: Double? = null,
  @Json(name = "sl") val sl: Double? = null,
  @Json(name = "tp") val tp: Double? = null,
  @Json(name = "deviation") val deviation: Int = 20,
  @Json(name = "magic") val magic: Int = 1001,
  @Json(name = "comment") val comment: String? = null,
)

@JsonClass(generateAdapter = true)
data class OrderModifyRequest(
  @Json(name = "sl") val sl: Double? = null,
  @Json(name = "tp") val tp: Double? = null,
)

@JsonClass(generateAdapter = true)
data class OrderResponse(
  @Json(name = "ticket") val ticket: Long,
  @Json(name = "symbol") val symbol: String,
  @Json(name = "side") val side: OrderSide,
  @Json(name = "volume") val volume: Double,
  @Json(name = "price_open") val priceOpen: Double,
  @Json(name = "sl") val sl: Double? = null,
  @Json(name = "tp") val tp: Double? = null,
  @Json(name = "status") val status: OrderStatus,
  @Json(name = "executed_at") val executedAt: String,
  @Json(name = "message") val message: String? = null,
)

@JsonClass(generateAdapter = true)
data class OrderCloseResponse(
  @Json(name = "ticket") val ticket: Long,
  @Json(name = "closed") val closed: Boolean,
  @Json(name = "close_price") val closePrice: Double? = null,
  @Json(name = "profit") val profit: Double? = null,
  @Json(name = "closed_at") val closedAt: String,
  @Json(name = "message") val message: String,
)

@JsonClass(generateAdapter = true)
data class MarketTickDto(
  @Json(name = "symbol") val symbol: String,
  @Json(name = "bid") val bid: Double,
  @Json(name = "ask") val ask: Double,
  @Json(name = "spread_points") val spreadPoints: Int,
  @Json(name = "timestamp") val timestamp: String,
)

@JsonClass(generateAdapter = true)
data class WsStreamEnvelope(
  @Json(name = "event_type") val eventType: WsEventType,
  @Json(name = "timestamp") val timestamp: String,
  @Json(name = "tick") val tick: MarketTickDto? = null,
  @Json(name = "position") val position: PositionDto? = null,
  @Json(name = "account_equity") val accountEquity: Double? = null,
  @Json(name = "error") val error: ApiError? = null,
)

@JsonClass(generateAdapter = true)
data class TelegramAlertPreferences(
  @Json(name = "notify_order_open") val notifyOrderOpen: Boolean = true,
  @Json(name = "notify_order_close") val notifyOrderClose: Boolean = true,
  @Json(name = "notify_margin_warning") val notifyMarginWarning: Boolean = true,
  @Json(name = "notify_daily_summary") val notifyDailySummary: Boolean = true,
  @Json(name = "margin_warning_threshold_pct") val marginWarningThresholdPct: Double = 150.0,
)

@JsonClass(generateAdapter = true)
data class TelegramStatusResponse(
  @Json(name = "enabled") val enabled: Boolean,
  @Json(name = "bot_configured") val botConfigured: Boolean,
  @Json(name = "polling_active") val pollingActive: Boolean,
  @Json(name = "allowed_chat_count") val allowedChatCount: Int,
  @Json(name = "preferences") val preferences: TelegramAlertPreferences,
)

@JsonClass(generateAdapter = true)
data class TelegramTestRequest(
  @Json(name = "message") val message: String? = null,
)

@JsonClass(generateAdapter = true)
data class TelegramTestResponse(
  @Json(name = "sent") val sent: Boolean,
  @Json(name = "delivered_chat_count") val deliveredChatCount: Int,
  @Json(name = "message") val message: String,
)

enum class CandleTimeframe(val label: String, val durationSeconds: Long) {
  @Json(name = "M1") M1("M1", 60L),
  @Json(name = "M5") M5("M5", 300L),
  @Json(name = "M15") M15("M15", 900L),
  @Json(name = "M30") M30("M30", 1800L),
  @Json(name = "H1") H1("H1", 3600L),
  @Json(name = "H4") H4("H4", 14400L),
  @Json(name = "D1") D1("D1", 86400L),
}

@JsonClass(generateAdapter = true)
data class CandleDto(
  @Json(name = "timestamp") val timestamp: String,
  @Json(name = "open") val open: Double,
  @Json(name = "high") val high: Double,
  @Json(name = "low") val low: Double,
  @Json(name = "close") val close: Double,
  @Json(name = "volume") val volume: Int = 0,
)

@JsonClass(generateAdapter = true)
data class MarketHistoryResponse(
  @Json(name = "symbol") val symbol: String,
  @Json(name = "timeframe") val timeframe: CandleTimeframe,
  @Json(name = "candles") val candles: List<CandleDto> = emptyList(),
  @Json(name = "updated_at") val updatedAt: String,
)


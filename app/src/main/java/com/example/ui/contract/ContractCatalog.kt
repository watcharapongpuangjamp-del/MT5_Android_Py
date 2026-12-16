package com.example.ui.contract

enum class HttpMethodBadge(val label: String) {
  POST("POST"),
  GET("GET"),
  PUT("PUT"),
  PATCH("PATCH"),
  DELETE("DELETE"),
  WS("WS"),
}

data class EndpointSpec(
  val id: String,
  val method: HttpMethodBadge,
  val path: String,
  val title: String,
  val authRequired: Boolean,
  val summary: String,
  val requestSchema: String,
  val responseSchema: String,
  val statusCodes: List<String>,
)

data class ModelFieldSpec(
  val jsonKey: String,
  val kotlinType: String,
  val pythonType: String,
)

data class ModelSpec(
  val id: String,
  val name: String,
  val role: String,
  val fields: List<ModelFieldSpec>,
)

data class CiJobSpec(
  val id: String,
  val name: String,
  val runner: String,
  val steps: List<String>,
)

object ContractCatalog {

  val endpoints: List<EndpointSpec> =
    listOf(
      EndpointSpec(
        id = "auth_login",
        method = HttpMethodBadge.POST,
        path = "/api/v1/auth/login",
        title = "Authenticate MT5 Account",
        authRequired = false,
        summary = "Validates broker login credentials and returns a signed HS256 Bearer JWT.",
        requestSchema =
          """
          {
            "account_id": 10020030,
            "password": "<string>",
            "server": "MetaQuotes-Demo"
          }
          """
            .trimIndent(),
        responseSchema =
          """
          {
            "access_token": "<jwt>",
            "token_type": "bearer",
            "expires_in": 3600,
            "account_id": 10020030
          }
          """
            .trimIndent(),
        statusCodes = listOf("200 OK", "401 Unauthorized", "501 Phase 1 Stub"),
      ),
      EndpointSpec(
        id = "account_summary",
        method = HttpMethodBadge.GET,
        path = "/api/v1/account/summary",
        title = "Account & Portfolio Summary",
        authRequired = true,
        summary = "Returns balance, equity, margin metrics, leverage, and active open positions.",
        requestSchema = "Authorization: Bearer <access_token>",
        responseSchema =
          """
          {
            "account_id": 10020030,
            "server": "MetaQuotes-Demo",
            "currency": "USD",
            "balance": 10000.00,
            "equity": 10120.50,
            "margin": 250.00,
            "free_margin": 9870.50,
            "margin_level": 4048.20,
            "profit": 120.50,
            "leverage": 100,
            "open_positions": [ ...PositionDto ],
            "updated_at": "ISO-8601 UTC"
          }
          """
            .trimIndent(),
        statusCodes = listOf("200 OK", "401 Unauthorized", "501 Phase 1 Stub"),
      ),
      EndpointSpec(
        id = "order_execute",
        method = HttpMethodBadge.POST,
        path = "/api/v1/orders",
        title = "Execute Market or Pending Order",
        authRequired = true,
        summary = "Submits BUY/SELL order with volume, optional SL/TP, slippage deviation, and magic ID.",
        requestSchema =
          """
          {
            "symbol": "EURUSD",
            "side": "BUY | SELL",
            "volume": 0.25,
            "order_type": "MARKET | LIMIT | STOP",
            "price": 1.0850,
            "sl": 1.0800,
            "tp": 1.0950,
            "deviation": 20,
            "magic": 1001,
            "comment": "mobile-order"
          }
          """
            .trimIndent(),
        responseSchema =
          """
          {
            "ticket": 550011,
            "symbol": "EURUSD",
            "side": "BUY",
            "volume": 0.25,
            "price_open": 1.0850,
            "status": "FILLED | PENDING | REJECTED",
            "executed_at": "ISO-8601 UTC",
            "message": "string?"
          }
          """
            .trimIndent(),
        statusCodes = listOf("201 Created", "401 Unauthorized", "422 Validation Error"),
      ),
      EndpointSpec(
        id = "order_close",
        method = HttpMethodBadge.DELETE,
        path = "/api/v1/orders/{ticket}",
        title = "Close Position / Cancel Order",
        authRequired = true,
        summary = "Closes an active MT5 position or cancels a pending order by ticket ID.",
        requestSchema = "Path: ticket (int > 0)\nAuthorization: Bearer <access_token>",
        responseSchema =
          """
          {
            "ticket": 550011,
            "closed": true,
            "close_price": 1.0865,
            "profit": 37.50,
            "closed_at": "ISO-8601 UTC",
            "message": "Position closed"
          }
          """
            .trimIndent(),
        statusCodes = listOf("200 OK", "401 Unauthorized", "404 Not Found"),
      ),
      EndpointSpec(
        id = "market_history",
        method = HttpMethodBadge.GET,
        path = "/api/v1/market/history",
        title = "Historical OHLCV Candles",
        authRequired = true,
        summary = "Returns historical OHLCV bars for Candlestick and Line charts (M1–D1).",
        requestSchema = "Query: ?symbol=EURUSD&timeframe=M15&count=40\nAuthorization: Bearer <access_token>",
        responseSchema =
          """
          {
            "symbol": "EURUSD",
            "timeframe": "M15",
            "candles": [
              {
                "timestamp": "ISO-8601 UTC",
                "open": 1.0842,
                "high": 1.0856,
                "low": 1.0838,
                "close": 1.0851,
                "volume": 312
              }
            ]
          }
          """
            .trimIndent(),
        statusCodes = listOf("200 OK", "401 Unauthorized", "422 Validation Error"),
      ),
      EndpointSpec(
        id = "ws_stream",
        method = HttpMethodBadge.WS,
        path = "/api/v1/ws/stream",
        title = "Real-time Tick & Position Stream",
        authRequired = true,
        summary = "Full-duplex WebSocket pushing live Bid/Ask ticks, position PnL updates, and heartbeats.",
        requestSchema = "WS ?symbols=EURUSD,XAUUSD\nHeader: Authorization: Bearer <token>",
        responseSchema =
          """
          {
            "event_type": "TICK | POSITION_UPDATE | ACCOUNT_HEARTBEAT | ERROR",
            "timestamp": "ISO-8601 UTC",
            "tick": { "symbol": "EURUSD", "bid": 1.0851, "ask": 1.0853, "spread_points": 2 },
            "position": { ...PositionDto? },
            "account_equity": 10120.50,
            "error": { "code": "...", "message": "..." }
          }
          """
            .trimIndent(),
        statusCodes = listOf("101 Switching Protocols", "1008 Policy Violation"),
      ),
      EndpointSpec(
        id = "telegram_settings_get",
        method = HttpMethodBadge.GET,
        path = "/api/v1/telegram/settings",
        title = "Get Two-Way Telegram Bot Status",
        authRequired = true,
        summary = "Returns Telegram Bot status, whitelisted chat count, and active alert preferences.",
        requestSchema = "Authorization: Bearer <access_token>",
        responseSchema =
          """
          {
            "enabled": true,
            "bot_configured": true,
            "polling_active": true,
            "allowed_chat_count": 1,
            "preferences": { ...TelegramAlertPreferences }
          }
          """
            .trimIndent(),
        statusCodes = listOf("200 OK", "401 Unauthorized"),
      ),
      EndpointSpec(
        id = "telegram_settings_put",
        method = HttpMethodBadge.PUT,
        path = "/api/v1/telegram/settings",
        title = "Update Telegram Alert Preferences",
        authRequired = true,
        summary = "Toggles open/close/margin/daily alerts and margin warning threshold.",
        requestSchema =
          """
          {
            "notify_order_open": true,
            "notify_order_close": true,
            "notify_margin_warning": true,
            "notify_daily_summary": true,
            "margin_warning_threshold_pct": 150.0
          }
          """
            .trimIndent(),
        responseSchema = "{ \"enabled\": true, \"bot_configured\": true, ... }",
        statusCodes = listOf("200 OK", "401 Unauthorized", "422 Validation Error"),
      ),
      EndpointSpec(
        id = "telegram_test",
        method = HttpMethodBadge.POST,
        path = "/api/v1/telegram/test",
        title = "Send Telegram Test Ping",
        authRequired = true,
        summary = "Delivers a test notification to all whitelisted Telegram chats.",
        requestSchema = "{ \"message\": \"Optional custom ping\" }",
        responseSchema =
          "{ \"sent\": true, \"delivered_chat_count\": 1, \"message\": \"Test ping delivered\" }",
        statusCodes = listOf("200 OK", "401 Unauthorized"),
      ),
    )

  val models: List<ModelSpec> =
    listOf(
      ModelSpec(
        id = "login_request",
        name = "LoginRequest",
        role = "Auth credentials payload",
        fields =
          listOf(
            ModelFieldSpec("account_id", "Long", "int (> 0)"),
            ModelFieldSpec("password", "String", "str (masked repr)"),
            ModelFieldSpec("server", "String", "str"),
          ),
      ),
      ModelSpec(
        id = "token_response",
        name = "TokenResponse",
        role = "JWT session response",
        fields =
          listOf(
            ModelFieldSpec("access_token", "String", "str"),
            ModelFieldSpec("token_type", "String", "str = 'bearer'"),
            ModelFieldSpec("expires_in", "Int", "int (seconds)"),
            ModelFieldSpec("account_id", "Long", "int"),
          ),
      ),
      ModelSpec(
        id = "account_summary",
        name = "AccountSummaryResponse",
        role = "Portfolio & margin snapshot",
        fields =
          listOf(
            ModelFieldSpec("account_id", "Long", "int"),
            ModelFieldSpec("currency", "String", "str"),
            ModelFieldSpec("balance / equity", "Double", "float"),
            ModelFieldSpec("margin / free_margin", "Double", "float"),
            ModelFieldSpec("margin_level / profit", "Double", "float"),
            ModelFieldSpec("leverage", "Int", "int"),
            ModelFieldSpec("open_positions", "List<PositionDto>", "list[PositionDto]"),
            ModelFieldSpec("updated_at", "String", "datetime"),
          ),
      ),
      ModelSpec(
        id = "order_execute",
        name = "OrderExecuteRequest",
        role = "Market & pending order request",
        fields =
          listOf(
            ModelFieldSpec("symbol", "String", "str"),
            ModelFieldSpec("side", "OrderSide", "BUY | SELL"),
            ModelFieldSpec("volume", "Double", "float (0 < v <= 100)"),
            ModelFieldSpec("order_type", "OrderType", "MARKET | LIMIT | STOP"),
            ModelFieldSpec("price / sl / tp", "Double?", "Optional[float]"),
            ModelFieldSpec("deviation / magic", "Int", "int"),
            ModelFieldSpec("comment", "String?", "Optional[str]"),
          ),
      ),
      ModelSpec(
        id = "market_history",
        name = "MarketHistoryResponse",
        role = "OHLCV candlestick history payload",
        fields =
          listOf(
            ModelFieldSpec("symbol", "String", "str"),
            ModelFieldSpec("timeframe", "CandleTimeframe", "M1 | M5 | M15 | M30 | H1 | H4 | D1"),
            ModelFieldSpec("candles", "List<CandleDto>", "list[CandleDto]"),
          ),
      ),
      ModelSpec(
        id = "ws_envelope",
        name = "WsStreamEnvelope",
        role = "WebSocket event union envelope",
        fields =
          listOf(
            ModelFieldSpec("event_type", "WsEventType", "TICK | POSITION_UPDATE | ..."),
            ModelFieldSpec("timestamp", "String", "datetime"),
            ModelFieldSpec("tick", "MarketTickDto?", "Optional[MarketTickDto]"),
            ModelFieldSpec("position", "PositionDto?", "Optional[PositionDto]"),
            ModelFieldSpec("account_equity", "Double?", "Optional[float]"),
            ModelFieldSpec("error", "ApiError?", "Optional[ApiError]"),
          ),
      ),
      ModelSpec(
        id = "telegram_status",
        name = "TelegramStatusResponse",
        role = "Two-way Telegram bot state & preferences",
        fields =
          listOf(
            ModelFieldSpec("enabled", "Boolean", "bool"),
            ModelFieldSpec("bot_configured", "Boolean", "bool"),
            ModelFieldSpec("polling_active", "Boolean", "bool"),
            ModelFieldSpec("allowed_chat_count", "Int", "int"),
            ModelFieldSpec("preferences", "TelegramAlertPreferences", "TelegramAlertPreferences"),
          ),
      ),
    )

  val ciJobs: List<CiJobSpec> =
    listOf(
      CiJobSpec(
        id = "backend_ci",
        name = "backend-ci",
        runner = "ubuntu-latest • Python 3.11",
        steps =
          listOf(
            "Install requirements.txt (FastAPI, Pydantic v2, PyJWT, httpx)",
            "Lint syntax with flake8 src tests --max-line-length=100",
            "Verify formatting with black --check src tests",
            "Execute pytest with MT5_MOCK_MODE=true (Contract, Gateway, Telegram)",
          ),
      ),
      CiJobSpec(
        id = "android_ci",
        name = "android-ci",
        runner = "ubuntu-latest • JDK 17 + Gradle",
        steps =
          listOf(
            "Run Android Lint (./gradlew lint)",
            "Run JVM & Robolectric Tests (./gradlew testDebugUnitTest)",
            "Assemble Debug APK (./gradlew assembleDebug)",
            "Upload app-debug.apk artifact via actions/upload-artifact@v6",
          ),
      ),
    )

  val monorepoTree: String =
    """
    /
    ├── .github/workflows/ci.yml
    ├── .gitignore                 (Python + Android/Gradle)
    ├── README.md                  (Architecture & Setup Guide)
    ├── docs/PROJECT_STRUCTURE.md  (Thai Full Documentation)
    ├── backend/
    │   ├── .env.example
    │   ├── pyproject.toml         (Black 100 & Pytest config)
    │   ├── requirements.txt
    │   ├── src/
    │   │   ├── config.py          (Env settings & logging)
    │   │   ├── schemas.py         (Pydantic v2 contract)
    │   │   ├── security.py        (HS256 JWT auth)
    │   │   ├── mt5_gateway.py     (RealMt5Gateway + Mock)
    │   │   ├── telegram_service.py(Two-way Telegram Bot)
    │   │   └── main.py            (FastAPI REST + WS)
    │   └── tests/
    │       ├── test_contract.py
    │       ├── test_trading_gateway.py
    │       └── test_telegram.py
    └── app/                       (Android Jetpack Compose)
        ├── build.gradle.kts
        └── src/main/java/com/example/
            ├── data/model/ApiModels.kt
            ├── data/remote/Mt5ApiService.kt
            ├── data/remote/Mt5WebSocketClient.kt
            ├── data/repository/TradingRepository.kt
            └── ui/trading/TradingChartCard.kt (Vico Charts)
    """
      .trimIndent()
}

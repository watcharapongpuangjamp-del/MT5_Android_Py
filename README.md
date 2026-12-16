# MT5 Mobile Engine & Trading Ecosystem (Phase 2)

A full-stack MetaTrader 5 mobile trading system pairing a **Python FastAPI + MetaTrader5 SDK Gateway** with a **Kotlin Jetpack Compose Android Client** and **Two-Way Telegram Bot Control**.

> **Detailed Project Documentation (Thai + English Technical Terms):** See [docs/PROJECT_STRUCTURE.md](docs/PROJECT_STRUCTURE.md) for the complete module breakdown, REST/WebSocket/Telegram data flows, Pydantic ↔ Moshi schema parity table, and CI/CD pipeline details.

---

## 1. System Architecture (Text Diagram)

```text
+-----------------------------------+       HTTPS / REST (JSON + JWT)       +-----------------------------------+
|         Android Client            | ------------------------------------> |      Python FastAPI Gateway       |
|  (Kotlin + Jetpack Compose + M3)  |                                       |      (Pydantic v2 + PyJWT)        |
|                                   | <------------------------------------ |                                   |
|  - Mt5TradingRepository           |         WSS / WebSocket Stream        |  - /api/v1/auth/login             |
|  - Mt5ApiService (Retrofit)       | <===================================> |  - /api/v1/account/summary        |
|  - Mt5WebSocketClient (OkHttp     |   Live Ticks, Positions & Equity      |  - /api/v1/orders (+ PATCH/DEL)   |
|    with Exponential Backoff)      |                                       |  - /api/v1/market/history         |
|  - TradingChartCard (Vico M3      |                                       |  - /api/v1/ws/stream              |
|    Candlestick & Line Charts)     |                                       |  - /api/v1/telegram/{settings,test}|
+-----------------------------------+                                       +--------+----------------+---------+
                                                                                     |                |
                                                  +----------------------------------+                |
                                                  v                                                   v
                              +-----------------------------------+               +-----------------------------------+
                              |     Mt5GatewayProtocol Driver     |               |    Two-Way Telegram Bot Service   |
                              |  - RealMt5Gateway (Windows SDK)   |               |  - Whitelisted Chat ID Gatekeeper |
                              |  - SimulationMt5Gateway (Mock)    |               |  - Outbound HTML Alerts & Summary |
                              +-----------------+-----------------+               |  - Inbound /status /buy /closeall |
                                                |                                 +-----------------+-----------------+
                                                v                                                   |
                              +-----------------------------------+                                 v
                              |     MetaTrader 5 Terminal         |                       Telegram Bot API
                              |  (Broker Execution & Market Feed) |                       (Whitelisted User Chat)
                              +-----------------------------------+
```

---

## 2. Monorepo Structure

```text
/
├── .github/
│   └── workflows/
│       └── ci.yml                       # GitHub Actions CI (backend-ci + android-ci)
├── docs/
│   └── PROJECT_STRUCTURE.md             # Full Thai + EN architecture, module & flow reference
├── backend/
│   ├── .env.example                     # Backend + Telegram environment variable placeholders
│   ├── pyproject.toml                   # Black (line-length=100) & pytest config
│   ├── requirements.txt                 # FastAPI, Pydantic v2, PyJWT, httpx, MetaTrader5 (win32)
│   ├── src/
│   │   ├── __init__.py
│   │   ├── config.py                    # Settings (MT5_MOCK_MODE, credentials, Telegram, WS interval)
│   │   ├── schemas.py                   # Pydantic v2 API contract models
│   │   ├── security.py                  # HS256 JWT issuance & Bearer verification
│   │   ├── mt5_gateway.py               # RealMt5Gateway (MetaTrader5 SDK) + SimulationMt5Gateway
│   │   ├── telegram_service.py          # Async Two-Way Telegram Bot (polling, alerts, risk monitor)
│   │   └── main.py                      # FastAPI lifespan, REST endpoints & live WS streaming
│   └── tests/
│       ├── test_contract.py             # OpenAPI, auth, and contract round-trip tests
│       ├── test_trading_gateway.py      # Execution, validation, SL/TP modify, partial close & WS tests
│       └── test_telegram.py             # Whitelist gatekeeper, commands, callbacks & Telegram API tests
├── app/                                 # Android Client (Jetpack Compose / Kotlin)
│   ├── build.gradle.kts
│   └── src/
│       ├── main/res/xml/network_security_config.xml   # Release HTTPS + loopback cleartext
│       ├── debug/res/xml/network_security_config.xml  # Debug local LAN IP support
│       ├── main/java/com/example/
│       │   ├── data/model/ApiModels.kt                # Moshi DTOs (1:1 parity with Pydantic)
│       │   ├── data/remote/Mt5ApiService.kt           # Retrofit REST interface
│       │   ├── data/remote/Mt5WebSocketClient.kt      # OkHttp WebSocket + exponential backoff
│       │   ├── data/repository/TradingRepository.kt   # In-memory JWT session + API wrapper
│       │   └── ui/                                    # Vico Charts, Dashboard, Orders, Telegram & Contract
│       └── test/java/com/example/
│           ├── ApiContractSerializationTest.kt
│           └── TradingViewModelTest.kt
├── .env.example
├── .gitignore
└── README.md
```

---

## 3. API Contract (`/api/v1`)

| Method | Path | Auth | Request Model | Response Model |
| :--- | :--- | :--- | :--- | :--- |
| `POST` | `/api/v1/auth/login` | Public | `LoginRequest` | `TokenResponse` |
| `GET` | `/api/v1/account/summary` | Bearer JWT | — | `AccountSummaryResponse` |
| `POST` | `/api/v1/orders` | Bearer JWT | `OrderExecuteRequest` | `OrderResponse` |
| `PATCH` | `/api/v1/orders/{ticket}` | Bearer JWT | `OrderModifyRequest` | `PositionDto` |
| `DELETE` | `/api/v1/orders/{ticket}` | Bearer JWT | Optional `?volume=` | `OrderCloseResponse` |
| `GET` | `/api/v1/market/history` | Bearer JWT | `?symbol=&timeframe=&count=` | `MarketHistoryResponse` |
| `GET` | `/api/v1/telegram/settings` | Bearer JWT | — | `TelegramStatusResponse` |
| `PUT` | `/api/v1/telegram/settings` | Bearer JWT | `TelegramAlertPreferences` | `TelegramStatusResponse` |
| `POST` | `/api/v1/telegram/test` | Bearer JWT | `TelegramTestRequest` | `TelegramTestResponse` |
| `WS` | `/api/v1/ws/stream` | Bearer JWT / `?token=` | `?symbols=&interval_ms=` | `WsStreamEnvelope` |

---

## 4. Configuring MT5 Terminal, Telegram Bot & Running Locally

### A. Setting Up the Two-Way Telegram Bot (`@BotFather` + Chat ID)

1. **Create a Bot Token**:
   - Open Telegram and start a chat with **[@BotFather](https://t.me/BotFather)**.
   - Run `/newbot`, choose a display name and bot username (ending in `bot`), and copy the HTTP API token.
2. **Find Your Numeric Chat ID**:
   - Start a chat with your newly created bot and send any message (e.g. `hello`), **or** message `@userinfobot` to see your numeric user ID.
   - Alternatively, query `https://api.telegram.org/bot<YOUR_TOKEN>/getUpdates` in a browser/curl and copy `"chat": {"id": 123456789}`.
3. **Configure `backend/.env`**:
   ```env
   TELEGRAM_ENABLED=true
   TELEGRAM_BOT_TOKEN=<paste-botfather-token>
   TELEGRAM_ALLOWED_CHAT_IDS=123456789
   TELEGRAM_MARGIN_WARNING_PCT=150.0
   TELEGRAM_DAILY_REPORT_HOUR_UTC=21
   ```
   > **Security Gatekeeper**: `TelegramBotService` enforces a fail-closed whitelist on `TELEGRAM_ALLOWED_CHAT_IDS`. Any command or inline button callback from an unlisted Chat ID is rejected and logged.
4. **Supported Bot Commands**:
   - `/status` — Account Balance, Equity, Margin Level, Floating PnL & MT5 connection status
   - `/positions` — Lists open trades with inline **[Close #ticket]** -> **[Confirm Close #ticket]** buttons
   - `/buy <SYMBOL> <LOT> [SL] [TP]` & `/sell <SYMBOL> <LOT> [SL] [TP]` — Execute market orders from Telegram
   - `/closeall` — Emergency close-all with inline **[Confirm Close All]** safety check

### B. Python Backend (`backend/`)

```bash
cd backend
python -m venv .venv
source .venv/bin/activate        # On Windows: .venv\Scripts\activate
pip install -r requirements.txt
cp .env.example .env
```

Edit `backend/.env`:
- **Windows with MetaTrader 5 Terminal installed**:
  - Set `MT5_MOCK_MODE=false`
  - Optionally set `MT5_TERMINAL_PATH=C:\Program Files\MetaTrader 5\terminal64.exe`
  - Set `MT5_LOGIN`, `MT5_PASSWORD`, `MT5_SERVER` (needed by background Telegram monitoring & remote commands)
  - Set a strong `JWT_SECRET_KEY` (32+ random characters)
- **Linux / macOS / CI Development (Simulation Fallback Mode)**:
  - Set `MT5_MOCK_MODE=true` to run the stateful `SimulationMt5Gateway` with live tick streaming, order execution, SL/TP modification, and partial closes without the Windows-only `MetaTrader5` binary.

Start the FastAPI server:

```bash
uvicorn src.main:app --reload --host 0.0.0.0 --port 8000
```

Run backend linters & tests:

```bash
flake8 src tests --max-line-length=100 --extend-ignore=E203
black --check src tests
MT5_MOCK_MODE=true pytest -v
```

### C. Connecting the Android App to Your Local Backend

1. Ensure the backend is listening on `0.0.0.0:8000`.
2. In the Android app's **Connect to MT5 Gateway** screen:
   - **Android Emulator**: use `http://10.0.2.2:8000` (pre-filled default).
   - **Physical Android Device on same Wi-Fi/LAN**: use `http://<YOUR_MACHINE_LAN_IP>:8000` (e.g., `http://192.168.1.50:8000`). Debug builds allow local cleartext HTTP via `app/src/debug/res/xml/network_security_config.xml`.
3. Enter your MT5 numeric Account ID, Broker Server (e.g. `MetaQuotes-Demo`), and Password, then tap **Connect & Start Stream**.
4. Switch between **Candlestick** (with SMA-8 overlay) and **Line** (gradient area) chart modes, select timeframes (`M1`–`D1`), pinch to zoom, scroll horizontally, or drag across bars to inspect OHLC values updated live by WebSocket ticks.
5. Tap the **TG** status badge in the account header to open the **Two-Way Telegram Bot** sheet, toggle alert categories (`Order Open`, `Position Closed`, `Margin & Disconnect`, `Daily Summary`), adjust the margin threshold, and tap **Test Ping**.

Run Android verification from repository root:

```bash
./gradlew lint
./gradlew testDebugUnitTest
./gradlew assembleDebug
```

# เอกสารโครงสร้างและสถาปัตยกรรมโปรเจค MT5 Mobile Engine (`PROJECT_STRUCTURE.md`)

เอกสารฉบับนี้อธิบายสถาปัตยกรรมระดับโมดูล โครงสร้างไฟล์ Monorepo การไหลของข้อมูล (Data Flow) ระหว่าง Android Client, Python FastAPI Gateway, MetaTrader 5 Terminal และระบบ Two-Way Telegram Bot รวมถึงการตั้งค่า Environment และ CI/CD Pipeline

---

## 1. ผังสถาปัตยกรรมและโครงสร้างไฟล์ทั้งหมด (Architecture & Monorepo Tree)

### 1.1 System Architecture Diagram

```text
+-----------------------------------+       HTTPS / REST (JSON + JWT)       +-----------------------------------+
|         Android Client            | ------------------------------------> |      Python FastAPI Gateway       |
|  (Kotlin + Jetpack Compose + M3)  |                                       |      (Pydantic v2 + PyJWT)        |
|                                   | <------------------------------------ |                                   |
|  - AppShell / TradingDashboard    |         WSS / WebSocket Stream        |  - /api/v1/auth/login             |
|  - TradingChartCard (Vico M3)     | <===================================> |  - /api/v1/account/summary        |
|  - Mt5TradingRepository           |   Market Ticks, Positions & Equity    |  - /api/v1/orders (+ PATCH/DEL)   |
|  - Mt5ApiService (Retrofit)       |                                       |  - /api/v1/market/history         |
|  - Mt5WebSocketClient (OkHttp)    |                                       |  - /api/v1/ws/stream              |
|  - TelegramSettingsSheet          |                                       |  - /api/v1/telegram/*             |
+-----------------------------------+                                       +--------+----------------+---------+
                                                                                     |                |
                                                  +----------------------------------+                |
                                                  v                                                   v
                              +-----------------------------------+               +-----------------------------------+
                              |     Mt5GatewayProtocol Driver     |               |    Two-Way Telegram Bot Service   |
                              |  - RealMt5Gateway (Windows SDK)   |               |  - Strict Chat ID Whitelist       |
                              |  - SimulationMt5Gateway (Mock)    |               |  - Outbound HTML Alerts & Summary |
                              +-----------------+-----------------+               |  - Inbound /status /buy /closeall |
                                                |                                 +-----------------+-----------------+
                                                v                                                   |
                              +-----------------------------------+                                 v
                              |     MetaTrader 5 Terminal         |                        Telegram Bot API
                              |  (Broker Execution & Market Feed) |                     (api.telegram.org/bot...)
                              +-----------------------------------+
```

> **หมายเหตุสำคัญด้านโครงสร้าง Root:** โปรเจค Android อยู่ที่ Root (`/app`, `/build.gradle.kts`, `/settings.gradle.kts`) เพื่อให้เข้ากันได้กับมาตรฐาน Gradle / Google AI Studio Build โดยไม่มีการย้ายเข้าโฟลเดอร์ย่อย `android/`

### 1.2 Monorepo File Structure

```text
/
├── .env.example                                  # ตัวแปรอ้างอิงหลักสำหรับ Backend & Telegram
├── .gitignore                                    # กฎละเว้นไฟล์สำหรับ Python, Gradle/Android และ Secrets (.env, keystore)
├── .github/
│   └── workflows/
│       └── ci.yml                                # GitHub Actions CI (backend-ci + android-ci)
├── docs/
│   └── PROJECT_STRUCTURE.md                      # เอกสารโครงสร้างโปรเจคฉบับละเอียด (ไฟล์นี้)
├── README.md                                     # คู่มือเริ่มต้นใช้งานและการเชื่อมต่ออุปกรณ์
├── build.gradle.kts                              # Root Gradle build script
├── settings.gradle.kts                           # Gradle module settings (rootProject.name = "MT5 Terminal")
├── gradle/
│   └── libs.versions.toml                        # Version Catalog กลางสำหรับ Android libraries & plugins
├── metadata.json                                 # AI Studio platform metadata
├── backend/
│   ├── .env.example                              # Template ตัวแปร Environment ของ FastAPI, MT5 และ Telegram
│   ├── pyproject.toml                            # ตั้งค่า Black (line-length = 100) และ pytest
│   ├── requirements.txt                          # Python dependencies (FastAPI, PyJWT, httpx, MetaTrader5 win32)
│   ├── src/
│   │   ├── __init__.py
│   │   ├── config.py                             # Pydantic BaseSettings & Structured Logging
│   │   ├── schemas.py                            # Pydantic v2 API Contract Models
│   │   ├── security.py                           # HS256 JWT Token creation & Bearer verification
│   │   ├── mt5_gateway.py                        # RealMt5Gateway (Windows SDK) & SimulationMt5Gateway
│   │   ├── telegram_service.py                   # Async Two-Way Telegram Bot Service & Background Monitor
│   │   └── main.py                               # FastAPI App, Lifespan, Exception Handlers, REST & WebSocket
│   └── tests/
│       ├── __init__.py
│       ├── test_contract.py                      # ทดสอบ OpenAPI routes, 401 Auth Guard และ Round-trip
│       ├── test_trading_gateway.py               # ทดสอบ Validation, Order Execution, Modify SL/TP, Partial Close, WS
│       └── test_telegram.py                      # ทดสอบ Chat ID Whitelist, Bot Commands, Callbacks และ Telegram API
└── app/
    ├── build.gradle.kts                          # Android app module dependencies (Compose M3, Retrofit, OkHttp, Moshi)
    └── src/
        ├── main/
        │   ├── AndroidManifest.xml               # INTERNET permission & Network Security Config reference
        │   ├── res/
        │   │   ├── font/                         # Local fonts (space_grotesk, plus_jakarta_sans, jetbrains_mono)
        │   │   ├── values/strings.xml            # App strings และ labels
        │   │   └── xml/network_security_config.xml # Release: บังคับ HTTPS (ยกเว้น loopback 10.0.2.2/localhost)
        │   └── java/com/example/
        │       ├── MainActivity.kt               # Edge-to-Edge Compose entrypoint
        │       ├── data/
        │       │   ├── model/ApiModels.kt        # Moshi DTOs (1:1 Parity กับ backend/src/schemas.py)
        │       │   ├── remote/Mt5ApiService.kt   # Retrofit REST endpoints
        │       │   ├── remote/Mt5WebSocketClient.kt # OkHttp WebSocket client + Exponential Backoff
        │       │   └── repository/TradingRepository.kt # จัดการ JWT Session ในหน่วยความจำ และ Safe API calls
        │       └── ui/
        │           ├── AppShell.kt               # Navigation Bar / Navigation Rail แบบ Adaptive (Trade, Orders, Contract)
        │           ├── theme/{Color,Theme,Type}.kt # Obsidian & Emerald/Gold Material 3 Theme
        │           ├── trading/
        │           │   ├── TradingViewModel.kt   # StateFlow, WS tick candle aggregation & Telegram state
        │           │   ├── TradingChartCard.kt   # Interactive Vico Candlestick (SMA-8) & Line Chart
        │           │   ├── TradingDashboardScreen.kt # หน้าจอหลัก (Login / Portfolio / Chart / Market Watch / Positions)
        │           │   └── TradingComponents.kt  # Reusable UI Cards, Dialogs และ TelegramSettingsSheet
        │           └── contract/
        │               ├── ContractCatalog.kt    # Metadata สำหรับ Contract Explorer tab
        │               ├── ContractViewModel.kt  # Tab & Expandable card state
        │               └── ContractConsoleScreen.kt # หน้าจอสำรวจ API Contract & CI/CD
        ├── debug/
        │   └── res/xml/network_security_config.xml # Debug: อนุญาต HTTP Cleartext สำหรับ LAN dev server
        └── test/java/com/example/
            ├── ApiContractSerializationTest.kt   # ทดสอบ Moshi snake_case serialization parity
            ├── TradingViewModelTest.kt           # ทดสอบ TradingViewModel, WS stream & Telegram flows
            └── ExampleRobolectricTest.kt         # Robolectric UI template test
```

---

## 2. หน้าที่ของแต่ละโมดูล (Module Responsibilities)

### 2.1 Python Backend (`backend/src/`)

| โมดูล | หน้าที่ความรับผิดชอบ (Responsibilities) |
| :--- | :--- |
| **`config.py`** | โหลดค่า Environment จาก `.env` ผ่าน `pydantic-settings` จัดการค่าเริ่มต้นของ `MT5_MOCK_MODE`, `JWT_SECRET_KEY`, `ALLOWED_ORIGINS` (กรอง wildcard `*`), `WS_STREAM_INTERVAL_MS` และค่าตั้งค่า Telegram (`TELEGRAM_ENABLED`, `TELEGRAM_BOT_TOKEN`, `allowed_telegram_chat_ids`) พร้อม `configure_logging` |
| **`schemas.py`** | กำหนด Data Contract ด้วย Pydantic v2 (`ConfigDict(extra="forbid")`) ครอบคลุม Enum (`OrderSide`, `OrderType`, `OrderStatus`, `CandleTimeframe`, `WsEventType`), Auth (`LoginRequest`, `TokenResponse`), Trading (`AccountSummaryResponse`, `PositionDto`, `PendingOrderDto`, `OrderExecuteRequest`, `OrderModifyRequest`, `OrderResponse`, `OrderCloseResponse`), Market History (`CandleDto`, `MarketHistoryResponse`), Streaming (`MarketTickDto`, `WsStreamEnvelope`) และ Telegram (`TelegramAlertPreferences`, `TelegramStatusResponse`, `TelegramTestRequest`, `TelegramTestResponse`) |
| **`security.py`** | ออกและตรวจสอบ JWT ด้วย PyJWT (`HS256`) โดยฝัง `sub` (`account_id`), `server`, `iat`, `exp` และมี FastAPI dependency `get_current_account` สำหรับตรวจสอบ Bearer Token ในทุก Protected Endpoint |
| **`mt5_gateway.py`** | กำหนด Interface `Mt5GatewayProtocol` พร้อม Driver 2 ตัว:<br>1. **`RealMt5Gateway`**: เรียกใช้ `MetaTrader5` Python SDK บน Windows (หุ้มด้วย `asyncio.to_thread` เพื่อไม่ให้ Block event loop) รองรับ Lifecycle (`startup`, `authenticate`, `shutdown`), Historical OHLCV (`copy_rates_from_pos`), Order execution (`TRADE_ACTION_DEAL` / `PENDING`), Modify SL/TP (`TRADE_ACTION_SLTP`) และการปิด Position ทั้งหมดหรือบางส่วน<br>2. **`SimulationMt5Gateway`**: ทำงานเมื่อ `MT5_MOCK_MODE=true` จำลอง Bid/Ask ticks, Historical OHLCV candles ที่เชื่อมกับราคาปัจจุบัน, Account equity, Position PnL, Partial close และ Error states สำหรับ Linux CI/CD และเครื่องพัฒนาที่ไม่มี MT5 |
| **`telegram_service.py`** | จัดการ Two-Way Telegram Bot แบบ Asynchronous ด้วย `httpx.AsyncClient`:<br>• **Gatekeeper**: ตรวจสอบทุก Inbound message/callback แบบ Fail-closed ให้ผ่านเฉพาะ `TELEGRAM_ALLOWED_CHAT_IDS`<br>• **Outbound Alerts**: ส่ง HTML notification (พร้อม `html.escape`) เมื่อเปิด/ปิดออเดอร์, Margin ต่ำกว่าเกณฑ์ (พร้อม Cooldown 300 วินาที), MT5 หลุด/ต่อกลับ และสรุปผลรายวัน<br>• **Inbound Commands**: รองรับ `/status`, `/positions` (พร้อมปุ่ม Inline Close + Confirm), `/buy`, `/sell` และ `/closeall` (พร้อมปุ่มยืนยัน) |
| **`main.py`** | จุดเริ่มต้น FastAPI จัดการ `lifespan` (เปิด/ปิด MT5 Gateway และ Telegram Polling), CORS middleware, Exception Handlers แปลง Gateway errors เป็น `ApiError` JSON มาตรฐาน และประกาศ REST Endpoints (`/market/history`, `/orders`, `/telegram/*`) + WebSocket `/api/v1/ws/stream` |

### 2.2 Android Client (`app/src/main/java/com/example/`)

| โมดูล | หน้าที่ความรับผิดชอบ (Responsibilities) |
| :--- | :--- |
| **`data/model/ApiModels.kt`** | Moshi DTOs (`@JsonClass(generateAdapter = true)`) ที่ Map ชื่อ Field แบบ `snake_case` ตรงกับ `backend/src/schemas.py` 1:1 ทุกตัว (รวมถึง `CandleDto`, `CandleTimeframe` และ `MarketHistoryResponse`) |
| **`data/remote/Mt5ApiService.kt`** | Retrofit Interface สำหรับ REST API ทั้งหมด (`/auth/login`, `/account/summary`, `/market/history`, `/orders`, `/orders/{ticket}`, `/telegram/settings`, `/telegram/test`) |
| **`data/remote/Mt5WebSocketClient.kt`** | OkHttp WebSocket Client ที่เชื่อมต่อ `/api/v1/ws/stream` พร้อมส่ง Bearer Token, Parse `WsStreamEnvelope` เป็น `WsStreamEvent` Flow และทำ **Exponential Backoff Reconnect** อัตโนมัติเมื่อสัญญาณหลุด |
| **`data/repository/TradingRepository.kt`** | เก็บ `AuthSession` (รวม `accessToken`) ไว้ในหน่วยความจำ (`StateFlow`) ห้ามบันทึกลง Disk แบบ Plaintext และจัดการ `safeApiCall` แปลง Error Body เป็นข้อความที่เข้าใจง่าย |
| **`ui/AppShell.kt`** | โครงหลักแบบ Responsive ใช้ `WindowWidthSizeClass` สลับระหว่าง `NavigationBar` (มือถือ) และ `NavigationRail` (แท็บเล็ต) พร้อม Tab: **Trade**, **Orders**, และ **Contract** |
| **`ui/trading/TradingViewModel.kt`** | จัดการ `TradingUiState` ด้วย `StateFlow`, Validate input ก่อนส่งคำสั่ง, โหลดข้อมูลกราฟย้อนหลัง (`fetchMarketHistory`), รวม Tick/Position updates จาก WebSocket เพื่ออัปเดตแท่งเทียนล่าสุดแบบ Real-time และจัดการ State ของ `TelegramSettingsSheet` |
| **`ui/trading/TradingChartCard.kt`** | กราฟการเงิน Interactive ด้วย **Vico Compose M3** รองรับสลับโหมด **Candlestick** (พร้อมเส้น SMA-8) และ **Line** (Gradient Area), ตัวเลือก Timeframe (`M1`–`D1`), Pinch-to-Zoom, Scroll แนวนอน และ Crosshair Marker แสดง OHLC แบบละเอียด |
| **`ui/trading/TradingDashboardScreen.kt` & `TradingComponents.kt`** | แสดงหน้า Login, Account Header (พร้อม Badge สถานะ **MT5** และ **Telegram**), Interactive Chart, Market Watch Ticker, Order Ticket (`MARKET`/`LIMIT`/`STOP` + Presets), Open Positions, Dialogs ยืนยัน/แก้ไข/ปิดออเดอร์ และ `TelegramSettingsSheet` (`ModalBottomSheet`) |
| **`ui/contract/*`** | หน้า Contract Explorer แสดงสเปค Endpoints, Data Models (Kotlin ↔ Python), Monorepo Tree และ CI Jobs |

---

## 3. Data Flow & API Contract Parity

### 3.1 REST & Authentication Flow

1. ผู้ใช้กรอก Gateway URL, Account ID, Server และ Password ใน `GatewayLoginCard`
2. Android เรียก `POST /api/v1/auth/login` -> FastAPI ตรวจสอบสิทธิ์ผ่าน `Mt5GatewayProtocol.authenticate()` -> ออก HS256 JWT (`TokenResponse`)
3. `Mt5TradingRepository` เก็บ Token ไว้ใน `MutableStateFlow<AuthSession?>` (In-Memory)
4. ทุก Request ถัดไป (`GET /account/summary`, `POST/PATCH/DELETE /orders`, `GET/PUT /telegram/settings`, `POST /telegram/test`) จะแนบ `Authorization: Bearer <token>`
5. เมื่อส่งหรือปิดออเดอร์ผ่าน REST สำเร็จ FastAPI (`main.py`) จะเรียก `TelegramBotService.notify_order_executed()` หรือ `notify_position_closed()` เพื่อแจ้งเตือนเข้า Telegram ทันที

### 3.2 Real-Time WebSocket Flow (`WS /api/v1/ws/stream`)

1. หลัง Login สำเร็จ `TradingViewModel.startMarketStream()` เปิด WebSocket พร้อม `Authorization: Bearer <token>` และ Query params `?symbols=EURUSD,...&interval_ms=1000`
2. Backend ตรวจสอบ JWT ใน Handshake (หากไม่ถูกต้องปิดด้วย Code `1008 Policy Violation`)
3. Backend Push JSON Envelope (`WsStreamEnvelope`) ตามลำดับ:
   - `TICK`: ราคา `bid`, `ask`, `spread_points` ของแต่ละ Symbol
   - `POSITION_UPDATE`: อัปเดต Floating PnL ของแต่ละ Position พร้อม `account_equity`
   - `ACCOUNT_HEARTBEAT`: ยืนยัน Equity ล่าสุด
   - `ERROR`: กรณี Gateway ขาดการเชื่อมต่อชั่วคราว
4. Android `Mt5WebSocketClient` อัปเดต `marketTicks`, `accountSummary` และ `TradingViewModel.applyTickToCandles()` เพื่ออัปเดต High/Low/Close ของแท่งเทียนปัจจุบันหรือเปิดแท่งใหม่ตาม Timeframe แบบ Real-time หากหลุดการเชื่อมต่อจะ Reconnect ด้วย Exponential Backoff (`1s -> 2s -> 4s -> ... -> 30s`)

### 3.3 Two-Way Telegram Flow

1. **Outbound Notifications**:
   - Event-driven จาก FastAPI (`create_order`, `close_order`)
   - Background monitor loop (`_monitor_loop` ทุก 30 วินาที) ตรวจสอบสถานะ MT5 Terminal Connect/Disconnect, `margin_level < margin_warning_threshold_pct` (Cooldown 5 นาที) และเวลาส่ง `Daily Trading Summary` (UTC)
2. **Inbound Commands & Callbacks**:
   - `_poll_loop` ดึง `getUpdates` แบบ Long Polling -> ตรวจสอบ `chat_id in TELEGRAM_ALLOWED_CHAT_IDS`
   - หากไม่ผ่าน Whitelist: ปฏิเสธด้วยข้อความ `Access Denied` และบันทึก Warning Log
   - หากผ่าน Whitelist: ประมวลผล `/status`, `/positions`, `/buy`, `/sell`, `/closeall` รวมถึง Callback (`close_ask:<ticket>` -> `close_confirm:<ticket>`, `closeall_confirm`) ผ่าน `Mt5GatewayProtocol`

### 3.4 ตารางเปรียบเทียบ API Contract (Pydantic v2 ↔ Moshi)

| Pydantic Schema (`schemas.py`) | Kotlin Moshi Model (`ApiModels.kt`) | Endpoint / Event ที่ใช้งาน |
| :--- | :--- | :--- |
| `LoginRequest` / `TokenResponse` | `LoginRequest` / `TokenResponse` | `POST /api/v1/auth/login` |
| `AccountSummaryResponse` | `AccountSummaryResponse` | `GET /api/v1/account/summary` |
| `PositionDto` / `PendingOrderDto` | `PositionDto` / `PendingOrderDto` | Summary, `PATCH /orders/{ticket}`, WS |
| `OrderExecuteRequest` / `OrderResponse` | `OrderExecuteRequest` / `OrderResponse` | `POST /api/v1/orders` |
| `OrderModifyRequest` / `OrderCloseResponse` | `OrderModifyRequest` / `OrderCloseResponse` | `PATCH` / `DELETE /api/v1/orders/{ticket}` |
| `CandleTimeframe` / `CandleDto` / `MarketHistoryResponse` | `CandleTimeframe` / `CandleDto` / `MarketHistoryResponse` | `GET /api/v1/market/history` |
| `MarketTickDto` / `WsStreamEnvelope` | `MarketTickDto` / `WsStreamEnvelope` | `WS /api/v1/ws/stream` |
| `TelegramAlertPreferences` / `TelegramStatusResponse` | `TelegramAlertPreferences` / `TelegramStatusResponse` | `GET` / `PUT /api/v1/telegram/settings` |
| `TelegramTestRequest` / `TelegramTestResponse` | `TelegramTestRequest` / `TelegramTestResponse` | `POST /api/v1/telegram/test` |

---

## 4. Environment Variables & Security Configuration

### 4.1 รายการตัวแปร Environment (`backend/.env.example`)

| ตัวแปร (Variable) | ค่าเริ่มต้น (Default) | หน้าที่การใช้งาน |
| :--- | :--- | :--- |
| `MT5_ENVIRONMENT` | `development` | ระบุโหมดการทำงานของ Gateway (`development` / `production`) |
| `LOG_LEVEL` | `INFO` | ระดับของ Structured Logging (`DEBUG`, `INFO`, `WARNING`, `ERROR`) |
| `ALLOWED_ORIGINS` | `http://localhost:3000,http://127.0.0.1:3000` | รายชื่อ Origin ที่อนุญาตสำหรับ CORS (ระบบจะกรอง `*` ออกอัตโนมัติ) |
| `JWT_SECRET_KEY` | *(สุ่มอัตโนมัติหากว่าง)* | Secret Key สำหรับลงนาม HS256 JWT (ควรตั้งค่าความยาว 32+ ตัวอักษรใน Production) |
| `JWT_ALGORITHM` / `JWT_EXPIRE_MINUTES` | `HS256` / `60` | อัลกอริทึมและอายุของ Access Token (5–1440 นาที) |
| `MT5_MOCK_MODE` | `false` (`true` ใน `.env.example`/CI) | เปิด `SimulationMt5Gateway` เมื่อรันบน Linux/macOS/CI ที่ไม่มี MT5 Terminal |
| `MT5_TERMINAL_PATH` | *(ว่าง)* | Path ไปยัง `terminal64.exe` บน Windows (เช่น `C:\Program Files\MetaTrader 5\terminal64.exe`) |
| `MT5_SERVER` / `MT5_LOGIN` / `MT5_PASSWORD` | *(ว่าง)* | บัญชีหลักที่ใช้เชื่อมต่อ Terminal และให้ Telegram Monitor/Commands ทำงานเบื้องหลัง |
| `WS_STREAM_INTERVAL_MS` | `1000` | ความถี่ในการ Push ข้อมูลตลาดและ PnL ผ่าน WebSocket (มิลลิวินาที) |
| `MT5_DEFAULT_SYMBOLS` | `EURUSD,GBPUSD,USDJPY,XAUUSD,BTCUSD` | รายชื่อ Symbol เริ่มต้นเมื่อ Client ไม่ระบุ `?symbols=` |
| `TELEGRAM_ENABLED` | `false` | เปิด/ปิดการทำงานของ Two-Way Telegram Bot (`true` / `false`) |
| `TELEGRAM_BOT_TOKEN` | *(ว่าง)* | Bot Token ที่ได้จาก `@BotFather` (เก็บเป็นความลับใน `.env` เท่านั้น) |
| `TELEGRAM_ALLOWED_CHAT_IDS` | *(ว่าง)* | รายชื่อ Numeric Chat ID ที่อนุญาตคั่นด้วยลูกน้ำ เช่น `123456789,987654321` |
| `TELEGRAM_MARGIN_WARNING_PCT` | `150.0` | เกณฑ์ Margin Level (%) ที่จะแจ้งเตือนความเสี่ยงอัตโนมัติ |
| `TELEGRAM_DAILY_REPORT_HOUR_UTC` | `21` | เวลา UTC (0–23) สำหรับส่ง Daily Trading Summary |

### 4.2 Android Network Security Config

- **Release (`app/src/main/res/xml/network_security_config.xml`)**: บังคับใช้ HTTPS (`cleartextTrafficPermitted="false"`) โดยอนุญาต HTTP เฉพาะ Loopback (`10.0.2.2`, `localhost`, `127.0.0.1`)
- **Debug (`app/src/debug/res/xml/network_security_config.xml`)**: อนุญาต Cleartext HTTP ชั่วคราวระหว่างพัฒนาเพื่อเชื่อมต่อไปยังเครื่อง Local FastAPI ใน LAN เดียวกัน

---

## 5. CI/CD Pipeline (`.github/workflows/ci.yml`)

Pipeline ทำงานอัตโนมัติเมื่อ **Push** หรือ **Pull Request** ไปยัง Branch `main` หรือ `develop` โดยแบ่งออกเป็น 2 Jobs แบบคู่ขนาน:

### Job 1: `backend-ci` (Ubuntu + Python 3.11)
1. Checkout โค้ดด้วย `actions/checkout@v6` และติดตั้ง Python 3.11 (`actions/setup-python@v6` พร้อม pip cache)
2. ติดตั้ง Dependencies จาก `backend/requirements.txt` (ข้ามแพ็กเกจ `MetaTrader5` บน Linux ด้วย environment marker `; sys_platform == "win32"`)
3. ตรวจสอบ Syntax และ Style ด้วย `flake8 src tests --max-line-length=100 --extend-ignore=E203`
4. ตรวจสอบการจัดรูปแบบโค้ดด้วย `black --check src tests` (อิงค่า `line-length = 100` จาก `backend/pyproject.toml`)
5. รัน Automated Test Suite ด้วย `pytest -v --tb=short` ภายใต้ `MT5_MOCK_MODE=true` ครอบคลุม `test_contract.py`, `test_trading_gateway.py` และ `test_telegram.py`

### Job 2: `android-ci` (Ubuntu + JDK 17 + Gradle)
1. Checkout โค้ดและติดตั้ง JDK 17 (`actions/setup-java@v5`) พร้อม `gradle/actions/setup-gradle@v6`
2. เตรียม Gradle Wrapper (Bootstrap หากไม่มี) และสร้าง Ephemeral `debug.keystore` ด้วย `keytool` หากยังไม่มีไฟล์บน Runner
3. รัน Android Lint (`./gradlew lint --no-daemon`)
4. รัน JVM & Robolectric Unit Tests (`./gradlew testDebugUnitTest --no-daemon`)
5. Build Debug APK (`./gradlew assembleDebug --no-daemon`) และอัปโหลดไฟล์ `app/build/outputs/apk/debug/app-debug.apk` เป็น Workflow Artifact ผ่าน `actions/upload-artifact@v6` (เก็บไว้ 7 วัน)

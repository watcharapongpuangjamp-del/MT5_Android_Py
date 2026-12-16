# MT5 Mobile Engine & Trading Ecosystem (Phase 2)

A full-stack MetaTrader 5 mobile trading system pairing a **Python FastAPI + MetaTrader5 SDK Gateway** with a **Kotlin Jetpack Compose Android Client**.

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
|    with Exponential Backoff)      |                                       |  - /api/v1/ws/stream              |
+-----------------------------------+                                       +-----------------+-----------------+
                                                                                              |
                                                                            +-----------------+-----------------+
                                                                            |     Mt5GatewayProtocol Driver     |
                                                                            |  - RealMt5Gateway (Windows SDK)   |
                                                                            |  - SimulationMt5Gateway (Mock)    |
                                                                            +-----------------+-----------------+
                                                                                              |
                                                                                              v
                                                                            +-----------------------------------+
                                                                            |     MetaTrader 5 Terminal         |
                                                                            |  (Broker Execution & Market Feed) |
                                                                            +-----------------------------------+
```

---

## 2. Monorepo Structure

```text
/
├── .github/
│   └── workflows/
│       └── ci.yml                       # GitHub Actions CI (backend-ci + android-ci)
├── backend/
│   ├── .env.example                     # Backend environment variable placeholders
│   ├── requirements.txt                 # FastAPI, Pydantic v2, PyJWT, MetaTrader5 (win32), pytest
│   ├── src/
│   │   ├── __init__.py
│   │   ├── config.py                    # Settings (MT5_MOCK_MODE, credentials, WS interval)
│   │   ├── schemas.py                   # Pydantic v2 API contract models
│   │   ├── security.py                  # HS256 JWT issuance & Bearer verification
│   │   ├── mt5_gateway.py               # RealMt5Gateway (MetaTrader5 SDK) + SimulationMt5Gateway
│   │   └── main.py                      # FastAPI lifespan, REST endpoints & live WS streaming
│   └── tests/
│       ├── test_contract.py             # OpenAPI, auth, and contract round-trip tests
│       └── test_trading_gateway.py      # Execution, validation, SL/TP modify, partial close & WS tests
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
│       │   └── ui/                                    # Trading Dashboard, Orders & Contract Console
│       └── test/java/com/example/
│           ├── ApiContractSerializationTest.kt
│           └── TradingViewModelTest.kt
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
| `WS` | `/api/v1/ws/stream` | Bearer JWT / `?token=` | `?symbols=&interval_ms=` | `WsStreamEnvelope` |

---

## 4. Configuring MT5 Terminal & Running Locally

### A. Python Backend (`backend/`)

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
  - Set `MT5_LOGIN`, `MT5_PASSWORD`, `MT5_SERVER` (or authenticate dynamically from Android)
  - Set a strong `JWT_SECRET_KEY` (32+ random characters)
- **Linux / macOS / CI Development (Simulation Fallback Mode)**:
  - Set `MT5_MOCK_MODE=true` to run the stateful `SimulationMt5Gateway` with live tick streaming, order execution, SL/TP modification, and partial closes without the Windows-only `MetaTrader5` binary.

Start the FastAPI server:

```bash
uvicorn src.main:app --reload --host 0.0.0.0 --port 8000
```

Run backend linters & tests:

```bash
flake8 src tests --max-line-length=100
black --check src tests
MT5_MOCK_MODE=true pytest -v
```

### B. Connecting the Android App to Your Local Backend

1. Ensure the backend is listening on `0.0.0.0:8000`.
2. In the Android app's **Connect to MT5 Gateway** screen:
   - **Android Emulator**: use `http://10.0.2.2:8000` (pre-filled default).
   - **Physical Android Device on same Wi-Fi/LAN**: use `http://<YOUR_MACHINE_LAN_IP>:8000` (e.g., `http://192.168.1.50:8000`). Debug builds allow local cleartext HTTP via `app/src/debug/res/xml/network_security_config.xml`.
3. Enter your MT5 numeric Account ID, Broker Server (e.g. `MetaQuotes-Demo`), and Password, then tap **Connect & Start Stream**.

Run Android verification from repository root:

```bash
./gradlew lint
./gradlew testDebugUnitTest
./gradlew assembleDebug
```

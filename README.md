# MT5 Mobile Engine & Trading Ecosystem (Phase 1)

Phase 1 establishes the **Monorepo structure**, **CI/CD pipeline**, **Environment configuration**, and **1:1 API Contract** between the **Python FastAPI Gateway** and the **Android Jetpack Compose Client**.

---

## 1. System Architecture (Text Diagram)

```text
+-----------------------------------+       HTTPS / REST (JSON + JWT)       +-----------------------------------+
|         Android Client            | ------------------------------------> |      Python FastAPI Gateway       |
|  (Kotlin + Jetpack Compose + M3)  |                                       |      (Pydantic v2 + PyJWT)        |
|                                   | <------------------------------------ |                                   |
|  - Retrofit (Mt5ApiService)       |         WSS / WebSocket Stream        |  - /api/v1/auth/login             |
|  - OkHttp (Mt5WebSocketClient)    | <===================================> |  - /api/v1/account/summary        |
|  - Moshi Models (ApiModels.kt)    |   Ticks, Positions & Heartbeat JSON   |  - /api/v1/orders                 |
+-----------------------------------+                                       |  - /api/v1/ws/stream              |
                                                                            +-----------------+-----------------+
                                                                                              |
                                                                                              | Mt5GatewayProtocol
                                                                                              | (Phase 2 Bridge)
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
│   ├── requirements.txt                 # FastAPI, Pydantic v2, PyJWT, flake8, black, pytest
│   ├── src/
│   │   ├── __init__.py
│   │   ├── config.py                    # Settings & structured logging
│   │   ├── schemas.py                   # Pydantic v2 API contract models
│   │   ├── security.py                  # HS256 JWT issuance & Bearer dependency
│   │   ├── mt5_gateway.py               # Mt5GatewayProtocol + Phase 1 stub
│   │   └── main.py                      # FastAPI REST & WebSocket endpoints
│   └── tests/
│       └── test_contract.py             # OpenAPI, auth, and schema contract tests
├── app/                                 # Android Client (Jetpack Compose / Kotlin)
│   ├── build.gradle.kts
│   └── src/
│       ├── main/java/com/example/
│       │   ├── data/model/ApiModels.kt          # Moshi DTOs (1:1 parity with Pydantic)
│       │   ├── data/remote/Mt5ApiService.kt     # Retrofit REST contract
│       │   ├── data/remote/Mt5WebSocketClient.kt# OkHttp WebSocket stream client
│       │   └── ui/                              # Material 3 Contract Console UI
│       └── test/java/com/example/
│           └── ApiContractSerializationTest.kt  # Moshi JSON contract tests
├── build.gradle.kts                     # Root Android Gradle build config
├── settings.gradle.kts
├── .gitignore                           # Python + Android/Kotlin/Gradle exclusions
└── README.md
```

> **Note:** The Android Gradle module (`app/`, `build.gradle.kts`, `settings.gradle.kts`) remains at the repository root alongside `backend/` so Android Studio, Gradle CLI, and AI Studio incremental builds work without extra path remapping.

---

## 3. API Contract Overview (`/api/v1`)

| Method | Path | Auth | Request Model | Response Model |
| :--- | :--- | :--- | :--- | :--- |
| `POST` | `/api/v1/auth/login` | Public | `LoginRequest` | `TokenResponse` |
| `GET` | `/api/v1/account/summary` | Bearer JWT | — | `AccountSummaryResponse` |
| `POST` | `/api/v1/orders` | Bearer JWT | `OrderExecuteRequest` | `OrderResponse` |
| `DELETE` | `/api/v1/orders/{ticket}` | Bearer JWT | Path: `ticket` | `OrderCloseResponse` |
| `WS` | `/api/v1/ws/stream` | Bearer JWT / `?token=` | Query: `symbols` | `WsStreamEnvelope` |

### Key Security Rules
- No hardcoded API keys, MT5 credentials, or static fallback secrets.
- `JWT_SECRET_KEY` is read from environment variables (with an ephemeral random key fallback for local development).
- CORS origins are explicitly configured via `ALLOWED_ORIGINS` (wildcard `*` is disallowed).
- All protected REST routes enforce `Authorization: Bearer <token>`, and WebSocket connections reject missing or invalid tokens with code `1008`.

---

## 4. Local Environment Setup

### Python Backend (FastAPI)

```bash
cd backend
python -m venv .venv
source .venv/bin/activate        # On Windows: .venv\Scripts\activate
pip install -r requirements.txt
cp .env.example .env             # Configure JWT_SECRET_KEY & ALLOWED_ORIGINS

# Start API server & inspect OpenAPI docs at http://127.0.0.1:8000/docs
uvicorn src.main:app --reload --host 0.0.0.0 --port 8000

# Run linters & contract tests
flake8 src tests --max-line-length=100
black --check src tests
pytest -v
```

### Android Client (Kotlin / Jetpack Compose)

```bash
# Run Android Lint, Unit Tests, and Debug APK Build from repository root
./gradlew lint
./gradlew testDebugUnitTest
./gradlew assembleDebug
```

---

## 5. CI/CD Workflow (`.github/workflows/ci.yml`)

Triggered automatically on `push` and `pull_request` to `main` and `develop`:
1. **`backend-ci`**: Python 3.11 setup, `flake8`, `black --check`, and `pytest`.
2. **`android-ci`**: JDK 17 + Gradle setup, `./gradlew lint`, `./gradlew testDebugUnitTest`, `./gradlew assembleDebug`, and Debug APK artifact upload.

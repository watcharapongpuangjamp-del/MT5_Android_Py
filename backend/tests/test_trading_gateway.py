"""Unit and integration tests for MT5 gateway execution, error handling, and WebSocket ticks."""

from fastapi.testclient import TestClient
from starlette.websockets import WebSocketDisconnect

from src.config import Settings
from src.main import app
from src.mt5_gateway import SimulationMt5Gateway, get_mt5_gateway
from src.schemas import OrderSide, OrderType, WsEventType

client = TestClient(app)


def _make_gateway() -> SimulationMt5Gateway:
    return SimulationMt5Gateway(Settings(MT5_MOCK_MODE=True))


def _auth_headers(account_id: int = 20030040) -> dict[str, str]:
    res = client.post(
        "/api/v1/auth/login",
        json={
            "account_id": account_id,
            "password": "valid-password",
            "server": "MetaQuotes-Demo",
        },
    )
    assert res.status_code == 200
    return {"Authorization": f"Bearer {res.json()['access_token']}"}


def test_invalid_login_returns_401() -> None:
    gateway = _make_gateway()
    app.dependency_overrides[get_mt5_gateway] = lambda: gateway
    try:
        res = client.post(
            "/api/v1/auth/login",
            json={
                "account_id": 20030040,
                "password": "invalid",
                "server": "MetaQuotes-Demo",
            },
        )
        assert res.status_code == 401
        assert res.json()["code"] == "HTTP_401"
    finally:
        app.dependency_overrides.clear()


def test_order_validation_and_market_closed_errors() -> None:
    gateway = _make_gateway()
    app.dependency_overrides[get_mt5_gateway] = lambda: gateway
    try:
        headers = _auth_headers()

        # Invalid volume step (0.005)
        bad_vol = client.post(
            "/api/v1/orders",
            headers=headers,
            json={"symbol": "EURUSD", "side": "BUY", "volume": 0.005},
        )
        assert bad_vol.status_code == 422
        assert bad_vol.json()["code"] == "ORDER_VALIDATION_ERROR"

        # Simulated market closed
        closed_mkt = client.post(
            "/api/v1/orders",
            headers=headers,
            json={
                "symbol": "EURUSD",
                "side": "SELL",
                "volume": 0.10,
                "comment": "SIM_MARKET_CLOSED",
            },
        )
        assert closed_mkt.status_code == 422
        assert "closed" in closed_mkt.json()["message"].lower()

        # Disconnected MT5 terminal returns 503
        gateway.connected = False
        disconnected = client.get("/api/v1/account/summary", headers=headers)
        assert disconnected.status_code == 503
        assert disconnected.json()["code"] == "MT5_DISCONNECTED"
    finally:
        app.dependency_overrides.clear()


def test_modify_sl_tp_partial_close_and_pending_order_lifecycle() -> None:
    gateway = _make_gateway()
    app.dependency_overrides[get_mt5_gateway] = lambda: gateway
    try:
        headers = _auth_headers()

        # 1. Open market position
        opened = client.post(
            "/api/v1/orders",
            headers=headers,
            json={
                "symbol": "XAUUSD",
                "side": OrderSide.BUY.value,
                "volume": 0.50,
                "order_type": OrderType.MARKET.value,
                "sl": 2620.0,
                "tp": 2680.0,
            },
        )
        assert opened.status_code == 201
        ticket = opened.json()["ticket"]

        # 2. Modify SL/TP
        modified = client.patch(
            f"/api/v1/orders/{ticket}",
            headers=headers,
            json={"sl": 2630.0, "tp": 2700.0},
        )
        assert modified.status_code == 200
        assert modified.json()["sl"] == 2630.0
        assert modified.json()["tp"] == 2700.0

        # 3. Partial close 0.20 lots -> 0.30 remaining
        partial = client.delete(f"/api/v1/orders/{ticket}?volume=0.20", headers=headers)
        assert partial.status_code == 200
        assert partial.json()["closed"] is True

        summary = client.get("/api/v1/account/summary", headers=headers).json()
        assert len(summary["open_positions"]) == 1
        assert summary["open_positions"][0]["volume"] == 0.30

        # 4. Full close remaining 0.30 lots
        full_close = client.delete(f"/api/v1/orders/{ticket}", headers=headers)
        assert full_close.status_code == 200

        # 5. Place & cancel pending LIMIT order
        pending = client.post(
            "/api/v1/orders",
            headers=headers,
            json={
                "symbol": "EURUSD",
                "side": "BUY",
                "volume": 0.10,
                "order_type": "LIMIT",
                "price": 1.0750,
            },
        )
        assert pending.status_code == 201
        assert pending.json()["status"] == "PENDING"
        pending_ticket = pending.json()["ticket"]

        summary_after = client.get("/api/v1/account/summary", headers=headers).json()
        assert len(summary_after["pending_orders"]) == 1

        cancelled = client.delete(f"/api/v1/orders/{pending_ticket}", headers=headers)
        assert cancelled.status_code == 200
    finally:
        app.dependency_overrides.clear()


def test_websocket_stream_auth_and_live_ticks() -> None:
    gateway = _make_gateway()
    app.dependency_overrides[get_mt5_gateway] = lambda: gateway
    try:
        # Unauthenticated WebSocket rejected with 1008
        try:
            with client.websocket_connect("/api/v1/ws/stream?symbols=EURUSD"):
                assert False, "Expected WebSocketDisconnect for missing token"
        except WebSocketDisconnect as exc:
            assert exc.code == 1008

        headers = _auth_headers()
        token = headers["Authorization"].split(" ")[1]

        with client.websocket_connect(
            f"/api/v1/ws/stream?token={token}&symbols=EURUSD,XAUUSD&interval_ms=100"
        ) as ws:
            msg1 = ws.receive_json()
            msg2 = ws.receive_json()
            msg3 = ws.receive_json()

            events = [msg1["event_type"], msg2["event_type"], msg3["event_type"]]
            assert WsEventType.TICK.value in events
            assert WsEventType.ACCOUNT_HEARTBEAT.value in events
            assert msg1["tick"]["symbol"] == "EURUSD"
            assert msg1["tick"]["ask"] > msg1["tick"]["bid"]
    finally:
        app.dependency_overrides.clear()


def test_market_history_candles_and_validation() -> None:
    gateway = _make_gateway()
    app.dependency_overrides[get_mt5_gateway] = lambda: gateway
    try:
        headers = _auth_headers()
        res = client.get(
            "/api/v1/market/history?symbol=XAUUSD&timeframe=M15&count=40",
            headers=headers,
        )
        assert res.status_code == 200
        body = res.json()
        assert body["symbol"] == "XAUUSD"
        assert body["timeframe"] == "M15"
        candles = body["candles"]
        assert len(candles) == 40
        for bar in candles:
            assert bar["high"] >= max(bar["open"], bar["close"])
            assert bar["low"] <= min(bar["open"], bar["close"])

        bad_sym = client.get(
            "/api/v1/market/history?symbol=UNKNOWN&timeframe=H1&count=20",
            headers=headers,
        )
        assert bad_sym.status_code == 422
    finally:
        app.dependency_overrides.clear()


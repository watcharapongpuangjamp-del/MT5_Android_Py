"""Contract & schema verification tests for MT5 FastAPI Gateway."""

from fastapi.testclient import TestClient

from src.config import get_settings
from src.main import app
from src.mt5_gateway import SimulationMt5Gateway, get_mt5_gateway
from src.schemas import OrderSide, OrderType
from src.security import create_access_token

client = TestClient(app)


def test_health_and_openapi_contract_routes_registered() -> None:
    health = client.get("/health")
    assert health.status_code == 200
    assert health.json()["status"] == "ok"

    schema = client.get("/api/v1/openapi.json").json()
    paths = schema["paths"]
    assert "/api/v1/auth/login" in paths
    assert "/api/v1/account/summary" in paths
    assert "/api/v1/orders" in paths
    assert "/api/v1/orders/{ticket}" in paths
    assert "patch" in paths["/api/v1/orders/{ticket}"]
    assert "delete" in paths["/api/v1/orders/{ticket}"]
    assert "/api/v1/market/history" in paths


def test_protected_routes_reject_unauthenticated_requests() -> None:
    assert client.get("/api/v1/account/summary").status_code == 401
    assert (
        client.post(
            "/api/v1/orders",
            json={"symbol": "EURUSD", "side": "BUY", "volume": 0.1},
        ).status_code
        == 401
    )
    assert (
        client.patch(
            "/api/v1/orders/700101",
            json={"sl": 1.0800, "tp": 1.0900},
        ).status_code
        == 401
    )
    assert client.delete("/api/v1/orders/700101").status_code == 401
    assert client.get("/api/v1/market/history?symbol=EURUSD").status_code == 401


def test_pending_order_requires_price_validation() -> None:
    token, _ = create_access_token(10020030, "MetaQuotes-Demo", get_settings())
    response = client.post(
        "/api/v1/orders",
        headers={"Authorization": f"Bearer {token}"},
        json={
            "symbol": "EURUSD",
            "side": "BUY",
            "volume": 0.1,
            "order_type": OrderType.LIMIT.value,
        },
    )
    assert response.status_code == 422


def test_authenticated_contract_round_trip() -> None:
    sim_gateway = SimulationMt5Gateway(get_settings())
    app.dependency_overrides[get_mt5_gateway] = lambda: sim_gateway
    try:
        login_res = client.post(
            "/api/v1/auth/login",
            json={
                "account_id": 10020030,
                "password": "demo-password",
                "server": "MetaQuotes-Demo",
            },
        )
        assert login_res.status_code == 200
        token = login_res.json()["access_token"]
        headers = {"Authorization": f"Bearer {token}"}

        summary = client.get("/api/v1/account/summary", headers=headers)
        assert summary.status_code == 200
        assert summary.json()["account_id"] == 10020030

        order = client.post(
            "/api/v1/orders",
            headers=headers,
            json={
                "symbol": "EURUSD",
                "side": OrderSide.BUY.value,
                "volume": 0.25,
                "order_type": OrderType.MARKET.value,
            },
        )
        assert order.status_code == 201
        ticket = order.json()["ticket"]

        closed = client.delete(f"/api/v1/orders/{ticket}", headers=headers)
        assert closed.status_code == 200
        assert closed.json()["closed"] is True
    finally:
        app.dependency_overrides.clear()

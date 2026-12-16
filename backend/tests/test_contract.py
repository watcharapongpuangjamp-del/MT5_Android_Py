"""Contract & schema verification tests for Phase 1 MT5 FastAPI Gateway."""

from datetime import datetime, timezone

from fastapi.testclient import TestClient

from src.config import get_settings
from src.main import app
from src.mt5_gateway import get_mt5_gateway
from src.schemas import (
    AccountSummaryResponse,
    LoginRequest,
    OrderCloseResponse,
    OrderExecuteRequest,
    OrderResponse,
    OrderSide,
    OrderStatus,
    OrderType,
)
from src.security import create_access_token


class FakeContractGateway:
    """In-memory test double verifying API contract serialization end-to-end."""

    async def authenticate(self, request: LoginRequest) -> bool:
        return request.account_id == 10020030 and request.password == "test-pass"

    async def get_account_summary(self, account_id: int, server: str) -> AccountSummaryResponse:
        return AccountSummaryResponse(
            account_id=account_id,
            server=server,
            currency="USD",
            balance=10000.0,
            equity=10000.0,
            margin=0.0,
            free_margin=10000.0,
            margin_level=0.0,
            profit=0.0,
            leverage=100,
            open_positions=[],
            updated_at=datetime.now(timezone.utc),
        )

    async def execute_order(
        self, account_id: int, request: OrderExecuteRequest
    ) -> OrderResponse:
        return OrderResponse(
            ticket=550011,
            symbol=request.symbol,
            side=request.side,
            volume=request.volume,
            price_open=request.price or 1.0850,
            sl=request.sl,
            tp=request.tp,
            status=OrderStatus.FILLED,
            executed_at=datetime.now(timezone.utc),
            message="Contract verified",
        )

    async def close_order(self, account_id: int, ticket: int) -> OrderCloseResponse:
        return OrderCloseResponse(
            ticket=ticket,
            closed=True,
            close_price=1.0865,
            profit=15.0,
            closed_at=datetime.now(timezone.utc),
            message="Position closed",
        )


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


def test_protected_routes_reject_unauthenticated_requests() -> None:
    assert client.get("/api/v1/account/summary").status_code == 401
    assert (
        client.post(
            "/api/v1/orders",
            json={"symbol": "EURUSD", "side": "BUY", "volume": 0.1},
        ).status_code
        == 401
    )
    assert client.delete("/api/v1/orders/550011").status_code == 401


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
    app.dependency_overrides[get_mt5_gateway] = lambda: FakeContractGateway()
    try:
        login_res = client.post(
            "/api/v1/auth/login",
            json={
                "account_id": 10020030,
                "password": "test-pass",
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

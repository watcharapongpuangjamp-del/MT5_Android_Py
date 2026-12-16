"""Unit and integration tests for Two-Way Telegram Bot service and FastAPI routes."""

import asyncio
import json
from typing import Any, Dict, List

from fastapi.testclient import TestClient
import httpx

from src.config import Settings
from src.main import app
from src.mt5_gateway import SimulationMt5Gateway, get_mt5_gateway
from src.schemas import (
    OrderCloseResponse,
    OrderExecuteRequest,
    OrderSide,
    OrderType,
)
from src.telegram_service import TelegramBotService, get_telegram_service

client = TestClient(app)


def _make_mock_transport(captured: List[Dict[str, Any]]) -> httpx.MockTransport:
    def handler(request: httpx.Request) -> httpx.Response:
        body: Dict[str, Any] = {}
        if request.content:
            body = json.loads(request.content.decode("utf-8"))
        captured.append({"url": str(request.url), "body": body})
        return httpx.Response(200, json={"ok": True, "result": {"message_id": len(captured)}})

    return httpx.MockTransport(handler)


def _build_service(
    captured: List[Dict[str, Any]],
    allowed_ids: str = "111222333",
    enabled: bool = True,
) -> tuple[TelegramBotService, SimulationMt5Gateway]:
    settings = Settings(
        MT5_MOCK_MODE=True,
        TELEGRAM_ENABLED=enabled,
        TELEGRAM_BOT_TOKEN="123456:TEST_BOT_TOKEN",
        TELEGRAM_ALLOWED_CHAT_IDS=allowed_ids,
        TELEGRAM_MARGIN_WARNING_PCT=150.0,
    )
    gateway = SimulationMt5Gateway(settings)
    http_client = httpx.AsyncClient(transport=_make_mock_transport(captured))
    service = TelegramBotService(settings=settings, gateway=gateway, http_client=http_client)
    return service, gateway


def _auth_headers(account_id: int = 10020030) -> dict[str, str]:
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


def test_unauthorized_chat_id_blocked_and_logged() -> None:
    captured: List[Dict[str, Any]] = []
    service, _ = _build_service(captured, allowed_ids="111222333")

    assert service.is_authorized_chat(111222333) is True
    assert service.is_authorized_chat(999888777) is False

    asyncio.run(
        service.process_update(
            {
                "update_id": 1,
                "message": {"chat": {"id": 999888777}, "text": "/status"},
            }
        )
    )
    assert len(captured) == 1
    assert captured[0]["body"]["chat_id"] == 999888777
    assert "Access Denied" in captured[0]["body"]["text"]


def test_inbound_commands_and_inline_close_callbacks() -> None:
    captured: List[Dict[str, Any]] = []
    service, gateway = _build_service(captured, allowed_ids="111222333")

    async def scenario() -> None:
        # 1. /status
        await service.process_update(
            {"update_id": 10, "message": {"chat": {"id": 111222333}, "text": "/status"}}
        )
        assert "MT5 Account Status" in captured[-1]["body"]["text"]

        # 2. Invalid /buy volume rejected cleanly
        await service.process_update(
            {
                "update_id": 11,
                "message": {"chat": {"id": 111222333}, "text": "/buy EURUSD 999"},
            }
        )
        assert "Invalid parameters" in captured[-1]["body"]["text"]

        # 3. Valid /buy and /sell execution
        await service.process_update(
            {
                "update_id": 12,
                "message": {
                    "chat": {"id": 111222333},
                    "text": "/buy XAUUSD 0.20 2620.0 2680.0",
                },
            }
        )
        assert "BUY XAUUSD" in captured[-1]["body"]["text"]

        summary = await gateway.get_account_summary(10020030, "MetaQuotes-Demo")
        assert len(summary.open_positions) == 1
        ticket = summary.open_positions[0].ticket

        # 4. /positions renders inline close button
        await service.process_update(
            {"update_id": 13, "message": {"chat": {"id": 111222333}, "text": "/positions"}}
        )
        pos_msg = captured[-1]["body"]
        assert "Active Positions" in pos_msg["text"]
        assert pos_msg["reply_markup"]["inline_keyboard"][0][0]["callback_data"] == (
            f"close_ask:{ticket}"
        )

        # 5. Inline close_ask -> close_confirm flow
        await service.process_update(
            {
                "update_id": 14,
                "callback_query": {
                    "id": "cb-1",
                    "message": {"chat": {"id": 111222333}},
                    "data": f"close_ask:{ticket}",
                },
            }
        )
        assert "Confirm closing ticket" in captured[-1]["body"]["text"]

        await service.process_update(
            {
                "update_id": 15,
                "callback_query": {
                    "id": "cb-2",
                    "message": {"chat": {"id": 111222333}},
                    "data": f"close_confirm:{ticket}",
                },
            }
        )
        assert f"Closed #{ticket}" in captured[-1]["body"]["text"]

        summary_after = await gateway.get_account_summary(10020030, "MetaQuotes-Demo")
        assert len(summary_after.open_positions) == 0

        # 6. /sell then /closeall + closeall_confirm
        await service.process_update(
            {"update_id": 16, "message": {"chat": {"id": 111222333}, "text": "/sell EURUSD 0.10"}}
        )
        await service.process_update(
            {"update_id": 17, "message": {"chat": {"id": 111222333}, "text": "/closeall"}}
        )
        assert "Emergency Close All" in captured[-1]["body"]["text"]

        await service.process_update(
            {
                "update_id": 18,
                "callback_query": {
                    "id": "cb-3",
                    "message": {"chat": {"id": 111222333}},
                    "data": "closeall_confirm",
                },
            }
        )
        assert "Close All Completed" in captured[-1]["body"]["text"]
        final_summary = await gateway.get_account_summary(10020030, "MetaQuotes-Demo")
        assert len(final_summary.open_positions) == 0

    asyncio.run(scenario())


def test_outbound_html_notifications_and_html_escaping() -> None:
    captured: List[Dict[str, Any]] = []
    service, gateway = _build_service(captured, allowed_ids="111222333")

    async def scenario() -> None:
        order = await gateway.execute_order(
            10020030,
            OrderExecuteRequest(
                symbol="EURUSD",
                side=OrderSide.BUY,
                volume=0.25,
                order_type=OrderType.MARKET,
                sl=1.08,
                tp=1.095,
            ),
        )
        delivered = await service.notify_order_executed(order)
        assert delivered == 1
        assert "Order Executed" in captured[-1]["body"]["text"]
        assert "EURUSD" in captured[-1]["body"]["text"]

        close_res = OrderCloseResponse(
            ticket=order.ticket,
            closed=True,
            close_price=1.0865,
            profit=37.5,
            closed_at=order.executed_at,
            message="Closed",
        )
        await service.notify_position_closed(
            close_res,
            symbol="EURUSD",
            duration_text="5m",
            updated_balance=10037.5,
        )
        assert "Position Closed" in captured[-1]["body"]["text"]
        assert "+37.50" in captured[-1]["body"]["text"]
        assert "10037.50" in captured[-1]["body"]["text"]

        await service.notify_risk_or_system_alert("Low <Margin>", "Check <account> & equity")
        assert "Low &lt;Margin&gt;" in captured[-1]["body"]["text"]
        assert "Check &lt;account&gt; &amp; equity" in captured[-1]["body"]["text"]

        await service.send_daily_summary(
            total_trades=4,
            win_rate_pct=75.0,
            net_pnl=215.5,
            balance=10215.5,
        )
        assert "Daily Trading Summary" in captured[-1]["body"]["text"]
        assert "75.0%" in captured[-1]["body"]["text"]

    asyncio.run(scenario())


def test_telegram_rest_endpoints_require_jwt_and_update_preferences() -> None:
    captured: List[Dict[str, Any]] = []
    service, gateway = _build_service(captured, allowed_ids="111222333")
    app.dependency_overrides[get_mt5_gateway] = lambda: gateway
    app.dependency_overrides[get_telegram_service] = lambda: service
    try:
        # Unauthenticated requests rejected with 401
        assert client.get("/api/v1/telegram/settings").status_code == 401
        assert client.post("/api/v1/telegram/test", json={}).status_code == 401

        headers = _auth_headers()

        status_res = client.get("/api/v1/telegram/settings", headers=headers)
        assert status_res.status_code == 200
        status_json = status_res.json()
        assert status_json["enabled"] is True
        assert status_json["bot_configured"] is True
        assert status_json["allowed_chat_count"] == 1

        updated = client.put(
            "/api/v1/telegram/settings",
            headers=headers,
            json={
                "notify_order_open": True,
                "notify_order_close": False,
                "notify_margin_warning": True,
                "notify_daily_summary": False,
                "margin_warning_threshold_pct": 120.0,
            },
        )
        assert updated.status_code == 200
        assert updated.json()["preferences"]["notify_order_close"] is False
        assert updated.json()["preferences"]["margin_warning_threshold_pct"] == 120.0

        ping = client.post(
            "/api/v1/telegram/test",
            headers=headers,
            json={"message": "Android Ping"},
        )
        assert ping.status_code == 200
        assert ping.json()["sent"] is True
        assert ping.json()["delivered_chat_count"] == 1
        assert "Android Ping" in captured[-1]["body"]["text"]
    finally:
        app.dependency_overrides.clear()

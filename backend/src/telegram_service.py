"""Asynchronous two-way Telegram Bot service with strict Chat ID whitelisting."""

import asyncio
from datetime import datetime, timezone
from functools import lru_cache
import html
import logging
from typing import Any, Dict, List, Optional, Set

import httpx

from .config import Settings, get_settings
from .mt5_gateway import (
    GatewayDisconnectedError,
    Mt5GatewayProtocol,
    OrderNotFoundError,
    OrderRejectedError,
    OrderValidationError,
    get_mt5_gateway,
)
from .schemas import (
    OrderCloseResponse,
    OrderExecuteRequest,
    OrderResponse,
    OrderSide,
    OrderType,
    TelegramAlertPreferences,
    TelegramStatusResponse,
    TelegramTestResponse,
)

logger = logging.getLogger("mt5_gateway.telegram")


class TelegramBotService:
    """Two-way Telegram Bot managing outbound alerts and whitelisted inbound commands."""

    def __init__(
        self,
        settings: Settings,
        gateway: Mt5GatewayProtocol,
        http_client: Optional[httpx.AsyncClient] = None,
    ) -> None:
        self._settings = settings
        self._gateway = gateway
        self._external_client = http_client is not None
        self._http = http_client or httpx.AsyncClient(timeout=35.0)
        self._allowed_chat_ids: Set[int] = settings.allowed_telegram_chat_ids
        self._preferences = TelegramAlertPreferences(
            margin_warning_threshold_pct=settings.telegram_margin_warning_pct,
        )
        self._polling_task: Optional[asyncio.Task[None]] = None
        self._monitor_task: Optional[asyncio.Task[None]] = None
        self._running = False
        self._update_offset = 0
        self._last_margin_alert_at: Optional[datetime] = None
        self._last_daily_report_date: Optional[str] = None
        self._last_mt5_connected: Optional[bool] = None
        self._daily_trades = 0
        self._daily_wins = 0
        self._daily_net_pnl = 0.0

    @property
    def is_configured(self) -> bool:
        return bool(self._settings.telegram_bot_token) and bool(self._allowed_chat_ids)

    @property
    def is_polling(self) -> bool:
        return self._running and self._polling_task is not None and not self._polling_task.done()

    def get_status(self) -> TelegramStatusResponse:
        return TelegramStatusResponse(
            enabled=self._settings.telegram_enabled,
            bot_configured=self.is_configured,
            polling_active=self.is_polling,
            allowed_chat_count=len(self._allowed_chat_ids),
            preferences=self._preferences,
        )

    def update_preferences(self, prefs: TelegramAlertPreferences) -> TelegramStatusResponse:
        self._preferences = prefs
        return self.get_status()

    def is_authorized_chat(self, chat_id: int) -> bool:
        """Fail-closed whitelist check for incoming Telegram chats."""
        if chat_id in self._allowed_chat_ids:
            return True
        logger.warning("Unauthorized Telegram access blocked from chat_id=%s", chat_id)
        return False

    async def start(self) -> None:
        if not self._settings.telegram_enabled or not self.is_configured:
            logger.info(
                "Telegram polling inactive (enabled=%s configured=%s)",
                self._settings.telegram_enabled,
                self.is_configured,
            )
            return
        self._running = True
        self._polling_task = asyncio.create_task(self._poll_loop())
        self._monitor_task = asyncio.create_task(self._monitor_loop())
        logger.info(
            "TelegramBotService started for %d whitelisted chat(s)",
            len(self._allowed_chat_ids),
        )

    async def stop(self) -> None:
        self._running = False
        for task in (self._polling_task, self._monitor_task):
            if task is not None:
                task.cancel()
                try:
                    await task
                except asyncio.CancelledError:
                    pass
        if not self._external_client:
            await self._http.aclose()
        logger.info("TelegramBotService stopped")

    def _api_url(self, method: str) -> str:
        token = self._settings.telegram_bot_token or ""
        return f"https://api.telegram.org/bot{token}/{method}"

    async def send_message(
        self,
        chat_id: int,
        text: str,
        reply_markup: Optional[Dict[str, Any]] = None,
    ) -> bool:
        if not self._settings.telegram_bot_token:
            return False
        payload: Dict[str, Any] = {
            "chat_id": chat_id,
            "text": text,
            "parse_mode": "HTML",
            "disable_web_page_preview": True,
        }
        if reply_markup is not None:
            payload["reply_markup"] = reply_markup
        try:
            response = await self._http.post(self._api_url("sendMessage"), json=payload)
            if response.status_code != 200:
                logger.warning("Telegram sendMessage failed status=%s", response.status_code)
                return False
            return True
        except httpx.HTTPError as exc:
            logger.warning("Telegram sendMessage transport error: %s", type(exc).__name__)
            return False

    async def _answer_callback(self, callback_id: str, text: Optional[str] = None) -> None:
        if not self._settings.telegram_bot_token:
            return
        payload: Dict[str, Any] = {"callback_query_id": callback_id}
        if text:
            payload["text"] = text
        try:
            await self._http.post(self._api_url("answerCallbackQuery"), json=payload)
        except httpx.HTTPError:
            pass

    async def broadcast(self, text: str) -> int:
        if not self._settings.telegram_enabled or not self.is_configured:
            return 0
        delivered = 0
        for chat_id in sorted(self._allowed_chat_ids):
            if await self.send_message(chat_id, text):
                delivered += 1
        return delivered

    async def send_test_message(self, custom_text: Optional[str] = None) -> TelegramTestResponse:
        if not self.is_configured:
            return TelegramTestResponse(
                sent=False,
                delivered_chat_count=0,
                message="Configure TELEGRAM_BOT_TOKEN and TELEGRAM_ALLOWED_CHAT_IDS first.",
            )
        note = html.escape(custom_text or "Two-way MT5 Telegram connection verified.")
        body = "\n".join(
            [
                "<b>MT5 Terminal Test Ping</b>",
                "Status: <code>Connected</code>",
                f"Message: {note}",
            ]
        )
        delivered = 0
        for chat_id in sorted(self._allowed_chat_ids):
            if await self.send_message(chat_id, body):
                delivered += 1
        return TelegramTestResponse(
            sent=delivered > 0,
            delivered_chat_count=delivered,
            message=(
                f"Test ping delivered to {delivered} chat(s)."
                if delivered > 0
                else "Telegram API delivery failed."
            ),
        )

    async def notify_order_executed(self, order: OrderResponse) -> int:
        if not self._preferences.notify_order_open:
            return 0
        sl_text = f"{order.sl}" if order.sl is not None else "—"
        tp_text = f"{order.tp}" if order.tp is not None else "—"
        msg = (
            "<b>Order Executed</b>\n"
            f"Ticket: <code>#{order.ticket}</code>\n"
            f"Symbol: <b>{html.escape(order.symbol)}</b> ({order.side.value})\n"
            f"Volume: <code>{order.volume}</code> lots\n"
            f"Entry: <code>{order.price_open}</code>\n"
            f"SL / TP: <code>{sl_text}</code> / <code>{tp_text}</code>"
        )
        return await self.broadcast(msg)

    async def notify_position_closed(
        self,
        close_res: OrderCloseResponse,
        symbol: str = "POSITION",
        duration_text: str = "—",
        updated_balance: Optional[float] = None,
    ) -> int:
        pnl = close_res.profit or 0.0
        self._daily_trades += 1
        if pnl > 0:
            self._daily_wins += 1
        self._daily_net_pnl += pnl

        if not self._preferences.notify_order_close:
            return 0
        bal_line = ""
        if updated_balance is not None:
            bal_line = f"\nUpdated Balance: <code>{updated_balance:.2f}</code>"
        sign = "+" if pnl >= 0 else ""
        msg = (
            "<b>Position Closed</b>\n"
            f"Ticket: <code>#{close_res.ticket}</code> ({html.escape(symbol)})\n"
            f"PnL: <b>{sign}{pnl:.2f}</b>\n"
            f"Duration: <code>{html.escape(duration_text)}</code>"
            f"{bal_line}"
        )
        return await self.broadcast(msg)

    async def notify_risk_or_system_alert(self, title: str, detail: str) -> int:
        if not self._preferences.notify_margin_warning:
            return 0
        msg = f"<b>MT5 Alert: {html.escape(title)}</b>\n{html.escape(detail)}"
        return await self.broadcast(msg)

    async def send_daily_summary(
        self,
        total_trades: int,
        win_rate_pct: float,
        net_pnl: float,
        balance: float,
    ) -> int:
        if not self._preferences.notify_daily_summary:
            return 0
        sign = "+" if net_pnl >= 0 else ""
        msg = (
            "<b>Daily Trading Summary</b>\n"
            f"Total Trades: <code>{total_trades}</code>\n"
            f"Win Rate: <code>{win_rate_pct:.1f}%</code>\n"
            f"Net PnL: <b>{sign}{net_pnl:.2f}</b>\n"
            f"Current Balance: <code>{balance:.2f}</code>"
        )
        return await self.broadcast(msg)

    async def process_update(self, update: Dict[str, Any]) -> None:
        """Process a single Telegram Bot API update (message command or inline callback)."""
        if "callback_query" in update:
            await self._handle_callback_query(update["callback_query"])
            return

        message = update.get("message")
        if not isinstance(message, dict):
            return
        chat = message.get("chat") or {}
        chat_id = chat.get("id")
        text = str(message.get("text") or "").strip()
        if not isinstance(chat_id, int) or not text:
            return

        if not self.is_authorized_chat(chat_id):
            await self.send_message(
                chat_id,
                "<b>Access Denied</b>: Your Chat ID is not whitelisted.",
            )
            return

        await self._handle_command(chat_id, text)

    def _default_account_tuple(self) -> tuple[int, str]:
        return (
            self._settings.mt5_login or 10020030,
            self._settings.mt5_server or "MetaQuotes-Demo",
        )

    async def _handle_command(self, chat_id: int, text: str) -> None:
        parts = text.split()
        cmd = parts[0].split("@")[0].lower()
        account_id, server = self._default_account_tuple()

        if cmd == "/status":
            try:
                summary = await self._gateway.get_account_summary(account_id, server)
                sign = "+" if summary.profit >= 0 else ""
                body = (
                    "<b>MT5 Account Status</b>\n"
                    f"Connection: <code>ONLINE</code> ({html.escape(summary.server)})\n"
                    f"Balance: <code>{summary.balance:.2f} {summary.currency}</code>\n"
                    f"Equity: <code>{summary.equity:.2f}</code>\n"
                    f"Margin Level: <code>{summary.margin_level:.1f}%</code>\n"
                    f"Floating PnL: <b>{sign}{summary.profit:.2f}</b>"
                )
            except GatewayDisconnectedError as exc:
                body = f"<b>MT5 Status: DISCONNECTED</b>\n{html.escape(str(exc))}"
            await self.send_message(chat_id, body)
            return

        if cmd == "/positions":
            try:
                summary = await self._gateway.get_account_summary(account_id, server)
                if not summary.open_positions:
                    await self.send_message(chat_id, "No open positions.")
                    return
                lines: List[str] = ["<b>Active Positions</b>"]
                keyboard_rows: List[List[Dict[str, str]]] = []
                for pos in summary.open_positions:
                    sign = "+" if pos.profit >= 0 else ""
                    lines.append(
                        f"• <code>#{pos.ticket}</code> <b>{html.escape(pos.symbol)}</b> "
                        f"{pos.side.value} {pos.volume} | PnL: <b>{sign}{pos.profit:.2f}</b>"
                    )
                    keyboard_rows.append(
                        [
                            {
                                "text": f"Close #{pos.ticket} ({pos.symbol})",
                                "callback_data": f"close_ask:{pos.ticket}",
                            }
                        ]
                    )
                await self.send_message(
                    chat_id,
                    "\n".join(lines),
                    reply_markup={"inline_keyboard": keyboard_rows},
                )
            except GatewayDisconnectedError as exc:
                err_text = html.escape(str(exc))
                await self.send_message(chat_id, f"<b>MT5 Disconnected</b>: {err_text}")
            return

        if cmd in ("/buy", "/sell"):
            side = OrderSide.BUY if cmd == "/buy" else OrderSide.SELL
            await self._handle_trade_command(chat_id, account_id, side, parts[1:])
            return

        if cmd == "/closeall":
            markup = {
                "inline_keyboard": [
                    [
                        {"text": "Confirm Close All", "callback_data": "closeall_confirm"},
                        {"text": "Cancel", "callback_data": "cancel"},
                    ]
                ]
            }
            await self.send_message(
                chat_id,
                "<b>Emergency Close All</b>\nConfirm closing every open position?",
                reply_markup=markup,
            )
            return

        await self.send_message(
            chat_id,
            "<b>Available Commands</b>\n"
            "/status — Account &amp; MT5 state\n"
            "/positions — Open trades with close buttons\n"
            "/buy &lt;SYMBOL&gt; &lt;LOT&gt; [SL] [TP]\n"
            "/sell &lt;SYMBOL&gt; &lt;LOT&gt; [SL] [TP]\n"
            "/closeall — Close all open positions",
        )

    async def _handle_trade_command(
        self,
        chat_id: int,
        account_id: int,
        side: OrderSide,
        args: List[str],
    ) -> None:
        if len(args) < 2 or len(args) > 4:
            await self.send_message(
                chat_id,
                f"Usage: <code>/{side.value.lower()} &lt;SYMBOL&gt; &lt;LOT&gt; [SL] [TP]</code>",
            )
            return
        symbol = args[0].strip().upper()
        if not symbol.isalnum() or len(symbol) < 2 or len(symbol) > 24:
            await self.send_message(chat_id, "Invalid symbol format.")
            return
        try:
            volume = float(args[1])
            sl = float(args[2]) if len(args) >= 3 else None
            tp = float(args[3]) if len(args) == 4 else None
            if volume <= 0 or volume > 100.0:
                raise ValueError("Lot must be between 0.01 and 100.0")
        except ValueError as exc:
            await self.send_message(chat_id, f"Invalid parameters: {html.escape(str(exc))}")
            return

        req = OrderExecuteRequest(
            symbol=symbol,
            side=side,
            volume=volume,
            order_type=OrderType.MARKET,
            sl=sl,
            tp=tp,
            comment="telegram-bot",
        )
        try:
            res = await self._gateway.execute_order(account_id=account_id, request=req)
            await self.send_message(
                chat_id,
                f"<b>{res.side.value} {res.symbol}</b> #{res.ticket} {res.status.value} "
                f"@ <code>{res.price_open}</code>",
            )
        except (
            OrderValidationError,
            OrderRejectedError,
            GatewayDisconnectedError,
        ) as exc:
            await self.send_message(chat_id, f"<b>Order Failed</b>: {html.escape(str(exc))}")

    async def _handle_callback_query(self, query: Dict[str, Any]) -> None:
        callback_id = str(query.get("id") or "")
        msg = query.get("message") or {}
        chat = msg.get("chat") or {}
        chat_id = chat.get("id")
        data = str(query.get("data") or "")

        if not isinstance(chat_id, int):
            return
        if not self.is_authorized_chat(chat_id):
            await self._answer_callback(callback_id, "Unauthorized chat")
            return

        await self._answer_callback(callback_id)
        account_id, server = self._default_account_tuple()

        if data == "cancel":
            await self.send_message(chat_id, "Action cancelled.")
            return

        if data.startswith("close_ask:"):
            ticket_raw = data.split(":", 1)[1]
            markup = {
                "inline_keyboard": [
                    [
                        {
                            "text": f"Confirm Close #{ticket_raw}",
                            "callback_data": f"close_confirm:{ticket_raw}",
                        },
                        {"text": "Cancel", "callback_data": "cancel"},
                    ]
                ]
            }
            await self.send_message(
                chat_id,
                f"Confirm closing ticket <code>#{html.escape(ticket_raw)}</code>?",
                reply_markup=markup,
            )
            return

        if data.startswith("close_confirm:"):
            try:
                ticket = int(data.split(":", 1)[1])
                res = await self._gateway.close_order(account_id=account_id, ticket=ticket)
                pnl = res.profit or 0.0
                await self.send_message(
                    chat_id,
                    f"<b>Closed #{res.ticket}</b> | PnL: <code>{pnl:.2f}</code>",
                )
            except (
                ValueError,
                OrderNotFoundError,
                OrderRejectedError,
                GatewayDisconnectedError,
            ) as exc:
                await self.send_message(chat_id, f"<b>Close Error</b>: {html.escape(str(exc))}")
            return

        if data == "closeall_confirm":
            try:
                summary = await self._gateway.get_account_summary(account_id, server)
                if not summary.open_positions:
                    await self.send_message(chat_id, "No open positions to close.")
                    return
                closed_count = 0
                total_pnl = 0.0
                for pos in summary.open_positions:
                    res = await self._gateway.close_order(account_id=account_id, ticket=pos.ticket)
                    closed_count += 1
                    total_pnl += res.profit or 0.0
                await self.send_message(
                    chat_id,
                    f"<b>Close All Completed</b>\nClosed: <code>{closed_count}</code> "
                    f"| Realized PnL: <b>{total_pnl:.2f}</b>",
                )
            except (GatewayDisconnectedError, OrderRejectedError, OrderNotFoundError) as exc:
                err_text = html.escape(str(exc))
                await self.send_message(chat_id, f"<b>Close All Failed</b>: {err_text}")

    async def _poll_loop(self) -> None:
        while self._running:
            try:
                response = await self._http.get(
                    self._api_url("getUpdates"),
                    params={"offset": self._update_offset, "timeout": 25},
                )
                if response.status_code == 200:
                    payload = response.json()
                    for upd in payload.get("result", []):
                        self._update_offset = max(self._update_offset, int(upd["update_id"]) + 1)
                        await self.process_update(upd)
            except asyncio.CancelledError:
                raise
            except Exception as exc:
                logger.warning("Telegram poll cycle error: %s", type(exc).__name__)
                await asyncio.sleep(3.0)

    async def _monitor_loop(self) -> None:
        while self._running:
            await asyncio.sleep(30.0)
            account_id, server = self._default_account_tuple()
            now = datetime.now(timezone.utc)
            try:
                summary = await self._gateway.get_account_summary(account_id, server)
                if self._last_mt5_connected is False:
                    await self.notify_risk_or_system_alert(
                        "MT5 Reconnected",
                        f"Terminal restored on {summary.server}",
                    )
                self._last_mt5_connected = True

                threshold = self._preferences.margin_warning_threshold_pct
                if 0 < summary.margin_level < threshold:
                    can_alert = (
                        self._last_margin_alert_at is None
                        or (now - self._last_margin_alert_at).total_seconds() >= 300
                    )
                    if can_alert:
                        self._last_margin_alert_at = now
                        await self.notify_risk_or_system_alert(
                            "Low Margin Level",
                            f"Margin Level {summary.margin_level:.1f}% is below {threshold:.1f}%",
                        )

                today_key = now.strftime("%Y-%m-%d")
                if (
                    now.hour == self._settings.telegram_daily_report_hour_utc
                    and self._last_daily_report_date != today_key
                ):
                    self._last_daily_report_date = today_key
                    win_rate = (
                        (self._daily_wins / self._daily_trades) * 100.0
                        if self._daily_trades > 0
                        else 0.0
                    )
                    await self.send_daily_summary(
                        total_trades=self._daily_trades,
                        win_rate_pct=win_rate,
                        net_pnl=self._daily_net_pnl,
                        balance=summary.balance,
                    )
                    self._daily_trades = 0
                    self._daily_wins = 0
                    self._daily_net_pnl = 0.0
            except GatewayDisconnectedError:
                if self._last_mt5_connected is not False:
                    self._last_mt5_connected = False
                    await self.notify_risk_or_system_alert(
                        "MT5 Disconnected",
                        "Connection to MetaTrader 5 terminal lost.",
                    )
            except asyncio.CancelledError:
                raise
            except Exception as exc:
                logger.warning("Monitor loop error: %s", type(exc).__name__)


@lru_cache(maxsize=1)
def get_telegram_service() -> TelegramBotService:
    """Singleton dependency provider for TelegramBotService."""
    return TelegramBotService(settings=get_settings(), gateway=get_mt5_gateway())

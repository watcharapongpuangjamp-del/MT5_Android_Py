"""Real MetaTrader 5 terminal driver and simulation fallback gateway."""

import asyncio
import logging
import random
from dataclasses import dataclass
from datetime import datetime, timedelta, timezone
from functools import lru_cache
from typing import Dict, List, Optional, Protocol

from .config import Settings, get_settings
from .schemas import (
    AccountSummaryResponse,
    CandleDto,
    CandleTimeframe,
    LoginRequest,
    MarketHistoryResponse,
    MarketTickDto,
    OrderCloseResponse,
    OrderExecuteRequest,
    OrderModifyRequest,
    OrderResponse,
    OrderSide,
    OrderStatus,
    OrderType,
    PendingOrderDto,
    PositionDto,
)

try:
    import MetaTrader5 as mt5  # type: ignore[import-not-found]
except ImportError:
    mt5 = None  # Available on Windows MT5 hosts; mocked/guarded in Linux CI

logger = logging.getLogger("mt5_gateway.driver")


class GatewayDisconnectedError(RuntimeError):
    """Raised when the MetaTrader 5 terminal is unreachable or uninitialized."""


class OrderValidationError(ValueError):
    """Raised when order parameters fail symbol, volume, or market-state checks."""


class OrderRejectedError(RuntimeError):
    """Raised when MetaTrader 5 rejects an order execution request."""


class OrderNotFoundError(LookupError):
    """Raised when a target position or pending order ticket does not exist."""


class Mt5GatewayProtocol(Protocol):
    """Interface contract for MetaTrader 5 execution engines."""

    async def startup(self) -> None:
        """Initialize terminal bridge resources on server startup."""
        ...

    async def shutdown(self) -> None:
        """Gracefully close terminal bridge resources on server shutdown."""
        ...

    async def authenticate(self, request: LoginRequest) -> bool:
        """Verify MT5 account credentials against the broker terminal."""
        ...

    async def get_account_summary(self, account_id: int, server: str) -> AccountSummaryResponse:
        """Fetch live balance, equity, margin, open positions, and pending orders."""
        ...

    async def execute_order(self, account_id: int, request: OrderExecuteRequest) -> OrderResponse:
        """Submit a market or pending order to MetaTrader 5."""
        ...

    async def modify_order(
        self,
        account_id: int,
        ticket: int,
        request: OrderModifyRequest,
    ) -> PositionDto:
        """Modify SL/TP on an open position or pending order."""
        ...

    async def close_order(
        self,
        account_id: int,
        ticket: int,
        volume: Optional[float] = None,
    ) -> OrderCloseResponse:
        """Close an open position (full or partial) or cancel a pending order."""
        ...

    async def get_market_tick(self, symbol: str) -> MarketTickDto:
        """Fetch latest Bid/Ask tick and spread in points for a symbol."""
        ...

    async def get_market_history(
        self,
        symbol: str,
        timeframe: CandleTimeframe = CandleTimeframe.H1,
        count: int = 60,
    ) -> MarketHistoryResponse:
        """Fetch historical OHLCV candles for a symbol and timeframe."""
        ...


class RealMt5Gateway:
    """Production MetaTrader 5 driver powered by the official MetaTrader5 Python SDK."""

    def __init__(self, settings: Settings) -> None:
        self._settings = settings
        self._initialized = False

    def _require_sdk(self) -> None:
        if mt5 is None:
            raise GatewayDisconnectedError(
                "MetaTrader5 package is unavailable on this OS. "
                "Enable MT5_MOCK_MODE=true for non-Windows environments."
            )

    def _ensure_initialized_sync(self) -> None:
        self._require_sdk()
        if self._initialized and mt5.terminal_info() is not None:
            return
        ok = (
            mt5.initialize(path=self._settings.mt5_terminal_path)
            if self._settings.mt5_terminal_path
            else mt5.initialize()
        )
        if not ok:
            code, message = mt5.last_error()
            raise GatewayDisconnectedError(f"MT5 initialize failed ({code}): {message}")
        self._initialized = True
        if self._settings.mt5_login and self._settings.mt5_password and self._settings.mt5_server:
            mt5.login(
                login=self._settings.mt5_login,
                password=self._settings.mt5_password,
                server=self._settings.mt5_server,
            )

    async def startup(self) -> None:
        try:
            await asyncio.to_thread(self._ensure_initialized_sync)
            logger.info("RealMt5Gateway initialized successfully")
        except GatewayDisconnectedError as exc:
            logger.warning("MT5 terminal not ready on startup: %s", exc)

    async def shutdown(self) -> None:
        if mt5 is not None and self._initialized:
            await asyncio.to_thread(mt5.shutdown)
            self._initialized = False
            logger.info("RealMt5Gateway shut down cleanly")

    async def authenticate(self, request: LoginRequest) -> bool:
        def _login() -> bool:
            self._ensure_initialized_sync()
            authorized = mt5.login(
                login=request.account_id,
                password=request.password,
                server=request.server,
            )
            if not authorized:
                code, desc = mt5.last_error()
                logger.warning(
                    "MT5 login failed account=%s code=%s (%s)",
                    request.account_id,
                    code,
                    desc,
                )
                return False
            return True

        return await asyncio.to_thread(_login)

    async def get_account_summary(self, account_id: int, server: str) -> AccountSummaryResponse:
        def _fetch() -> AccountSummaryResponse:
            self._ensure_initialized_sync()
            info = mt5.account_info()
            if info is None:
                raise GatewayDisconnectedError("MT5 account_info() returned None")

            raw_positions = mt5.positions_get() or []
            positions: List[PositionDto] = []
            for pos in raw_positions:
                side = OrderSide.BUY if pos.type == mt5.POSITION_TYPE_BUY else OrderSide.SELL
                positions.append(
                    PositionDto(
                        ticket=int(pos.ticket),
                        symbol=str(pos.symbol),
                        side=side,
                        volume=float(pos.volume),
                        price_open=float(pos.price_open),
                        price_current=float(pos.price_current),
                        sl=float(pos.sl) if pos.sl else None,
                        tp=float(pos.tp) if pos.tp else None,
                        profit=float(pos.profit),
                        swap=float(pos.swap),
                        magic=int(pos.magic),
                        comment=str(pos.comment) if pos.comment else None,
                        opened_at=datetime.fromtimestamp(pos.time, tz=timezone.utc),
                    )
                )

            raw_orders = mt5.orders_get() or []
            pending: List[PendingOrderDto] = []
            for ord_item in raw_orders:
                is_buy = ord_item.type in (
                    mt5.ORDER_TYPE_BUY_LIMIT,
                    mt5.ORDER_TYPE_BUY_STOP,
                    mt5.ORDER_TYPE_BUY,
                )
                is_limit = ord_item.type in (mt5.ORDER_TYPE_BUY_LIMIT, mt5.ORDER_TYPE_SELL_LIMIT)
                pending.append(
                    PendingOrderDto(
                        ticket=int(ord_item.ticket),
                        symbol=str(ord_item.symbol),
                        side=OrderSide.BUY if is_buy else OrderSide.SELL,
                        order_type=OrderType.LIMIT if is_limit else OrderType.STOP,
                        volume=float(ord_item.volume_current),
                        price_open=float(ord_item.price_open),
                        price_current=float(ord_item.price_current),
                        sl=float(ord_item.sl) if ord_item.sl else None,
                        tp=float(ord_item.tp) if ord_item.tp else None,
                        magic=int(ord_item.magic),
                        comment=str(ord_item.comment) if ord_item.comment else None,
                        placed_at=datetime.fromtimestamp(ord_item.time_setup, tz=timezone.utc),
                    )
                )

            return AccountSummaryResponse(
                account_id=int(info.login or account_id),
                server=str(info.server or server),
                currency=str(info.currency or "USD"),
                balance=float(info.balance),
                equity=float(info.equity),
                margin=float(info.margin),
                free_margin=float(info.margin_free),
                margin_level=float(info.margin_level),
                profit=float(info.profit),
                leverage=int(info.leverage or 1),
                open_positions=positions,
                pending_orders=pending,
                updated_at=datetime.now(timezone.utc),
            )

        return await asyncio.to_thread(_fetch)

    async def execute_order(self, account_id: int, request: OrderExecuteRequest) -> OrderResponse:
        def _send() -> OrderResponse:
            self._ensure_initialized_sync()
            symbol = request.symbol.upper()
            sym_info = mt5.symbol_info(symbol)
            if sym_info is None:
                raise OrderValidationError(f"Unknown MT5 symbol: {symbol}")
            if not sym_info.visible and not mt5.symbol_select(symbol, True):
                raise OrderValidationError(f"Failed to subscribe symbol in Market Watch: {symbol}")
            if sym_info.trade_mode == mt5.SYMBOL_TRADE_MODE_DISABLED:
                raise OrderValidationError(f"Market is closed or trading disabled for {symbol}")
            if request.volume < sym_info.volume_min or request.volume > sym_info.volume_max:
                raise OrderValidationError(
                    f"Volume {request.volume} outside allowed range "
                    f"[{sym_info.volume_min}, {sym_info.volume_max}]"
                )

            tick = mt5.symbol_info_tick(symbol)
            if tick is None:
                raise GatewayDisconnectedError(f"No live tick available for {symbol}")

            if request.order_type == OrderType.MARKET:
                action = mt5.TRADE_ACTION_DEAL
                if request.side == OrderSide.BUY:
                    mt5_type = mt5.ORDER_TYPE_BUY
                    price = float(tick.ask)
                else:
                    mt5_type = mt5.ORDER_TYPE_SELL
                    price = float(tick.bid)
            else:
                action = mt5.TRADE_ACTION_PENDING
                if request.order_type == OrderType.LIMIT:
                    if request.side == OrderSide.BUY:
                        mt5_type = mt5.ORDER_TYPE_BUY_LIMIT
                    else:
                        mt5_type = mt5.ORDER_TYPE_SELL_LIMIT
                else:
                    if request.side == OrderSide.BUY:
                        mt5_type = mt5.ORDER_TYPE_BUY_STOP
                    else:
                        mt5_type = mt5.ORDER_TYPE_SELL_STOP
                price = float(request.price or tick.ask)

            mt5_request = {
                "action": action,
                "symbol": symbol,
                "volume": float(request.volume),
                "type": mt5_type,
                "price": price,
                "deviation": int(request.deviation),
                "magic": int(request.magic),
                "comment": request.comment or "mt5-android-client",
                "type_time": mt5.ORDER_TIME_GTC,
                "type_filling": mt5.ORDER_FILLING_IOC,
            }
            if request.sl is not None:
                mt5_request["sl"] = float(request.sl)
            if request.tp is not None:
                mt5_request["tp"] = float(request.tp)

            result = mt5.order_send(mt5_request)
            if result is None:
                code, desc = mt5.last_error()
                raise GatewayDisconnectedError(f"order_send returned None ({code}): {desc}")

            if result.retcode not in (mt5.TRADE_RETCODE_DONE, mt5.TRADE_RETCODE_PLACED):
                if result.retcode == mt5.TRADE_RETCODE_MARKET_CLOSED:
                    raise OrderValidationError(f"Market closed for {symbol}")
                if result.retcode == mt5.TRADE_RETCODE_INVALID_VOLUME:
                    raise OrderValidationError(f"Invalid order volume: {request.volume}")
                raise OrderRejectedError(
                    f"MT5 rejected order retcode={result.retcode}: {result.comment}"
                )

            if request.order_type == OrderType.MARKET:
                status = OrderStatus.FILLED
            else:
                status = OrderStatus.PENDING
            return OrderResponse(
                ticket=int(result.order or result.deal),
                symbol=symbol,
                side=request.side,
                volume=float(result.volume or request.volume),
                price_open=float(result.price or price),
                sl=request.sl,
                tp=request.tp,
                status=status,
                executed_at=datetime.now(timezone.utc),
                message=str(result.comment or "Executed"),
            )

        return await asyncio.to_thread(_send)

    async def modify_order(
        self,
        account_id: int,
        ticket: int,
        request: OrderModifyRequest,
    ) -> PositionDto:
        def _modify() -> PositionDto:
            self._ensure_initialized_sync()
            positions = mt5.positions_get(ticket=ticket) or []
            if positions:
                pos = positions[0]
                sl_val = float(request.sl) if request.sl is not None else float(pos.sl)
                tp_val = float(request.tp) if request.tp is not None else float(pos.tp)
                mod_req = {
                    "action": mt5.TRADE_ACTION_SLTP,
                    "symbol": pos.symbol,
                    "position": int(pos.ticket),
                    "sl": sl_val,
                    "tp": tp_val,
                }
                res = mt5.order_send(mod_req)
                if res is None or res.retcode != mt5.TRADE_RETCODE_DONE:
                    raise OrderRejectedError(
                        f"Modify SL/TP failed: {getattr(res, 'comment', 'no response')}"
                    )
                side = OrderSide.BUY if pos.type == mt5.POSITION_TYPE_BUY else OrderSide.SELL
                return PositionDto(
                    ticket=int(pos.ticket),
                    symbol=str(pos.symbol),
                    side=side,
                    volume=float(pos.volume),
                    price_open=float(pos.price_open),
                    price_current=float(pos.price_current),
                    sl=sl_val if sl_val > 0 else None,
                    tp=tp_val if tp_val > 0 else None,
                    profit=float(pos.profit),
                    swap=float(pos.swap),
                    magic=int(pos.magic),
                    comment=str(pos.comment) if pos.comment else None,
                    opened_at=datetime.fromtimestamp(pos.time, tz=timezone.utc),
                )
            raise OrderNotFoundError(f"Open position ticket {ticket} not found")

        return await asyncio.to_thread(_modify)

    async def close_order(
        self,
        account_id: int,
        ticket: int,
        volume: Optional[float] = None,
    ) -> OrderCloseResponse:
        def _close() -> OrderCloseResponse:
            self._ensure_initialized_sync()
            positions = mt5.positions_get(ticket=ticket) or []
            if positions:
                pos = positions[0]
                close_vol = float(volume) if volume is not None else float(pos.volume)
                if close_vol <= 0 or close_vol > float(pos.volume):
                    raise OrderValidationError(
                        f"Close volume {close_vol} must be between 0 and {pos.volume}"
                    )
                tick = mt5.symbol_info_tick(pos.symbol)
                if tick is None:
                    raise GatewayDisconnectedError(f"No live tick for {pos.symbol}")
                is_buy = pos.type == mt5.POSITION_TYPE_BUY
                close_type = mt5.ORDER_TYPE_SELL if is_buy else mt5.ORDER_TYPE_BUY
                close_price = float(tick.bid if is_buy else tick.ask)
                close_req = {
                    "action": mt5.TRADE_ACTION_DEAL,
                    "symbol": pos.symbol,
                    "volume": close_vol,
                    "type": close_type,
                    "position": int(pos.ticket),
                    "price": close_price,
                    "deviation": 20,
                    "magic": int(pos.magic),
                    "comment": "mt5-android-close",
                    "type_filling": mt5.ORDER_FILLING_IOC,
                }
                res = mt5.order_send(close_req)
                if res is None or res.retcode != mt5.TRADE_RETCODE_DONE:
                    raise OrderRejectedError(
                        f"Close failed: {getattr(res, 'comment', 'no response')}"
                    )
                if close_vol == float(pos.volume):
                    close_msg = "Position closed"
                else:
                    close_msg = "Partial close executed"
                return OrderCloseResponse(
                    ticket=ticket,
                    closed=True,
                    close_price=float(res.price or close_price),
                    profit=float(pos.profit * (close_vol / float(pos.volume))),
                    closed_at=datetime.now(timezone.utc),
                    message=close_msg,
                )

            orders = mt5.orders_get(ticket=ticket) or []
            if orders:
                cancel_req = {"action": mt5.TRADE_ACTION_REMOVE, "order": int(ticket)}
                res = mt5.order_send(cancel_req)
                if res is None or res.retcode != mt5.TRADE_RETCODE_DONE:
                    raise OrderRejectedError(
                        f"Cancel order failed: {getattr(res, 'comment', 'no response')}"
                    )
                return OrderCloseResponse(
                    ticket=ticket,
                    closed=True,
                    close_price=None,
                    profit=0.0,
                    closed_at=datetime.now(timezone.utc),
                    message="Pending order cancelled",
                )

            raise OrderNotFoundError(f"Ticket {ticket} not found")

        return await asyncio.to_thread(_close)

    async def get_market_tick(self, symbol: str) -> MarketTickDto:
        def _tick() -> MarketTickDto:
            self._ensure_initialized_sync()
            sym = symbol.upper()
            mt5.symbol_select(sym, True)
            info = mt5.symbol_info(sym)
            tick = mt5.symbol_info_tick(sym)
            if info is None or tick is None:
                raise OrderValidationError(f"Symbol {sym} unavailable")
            point = float(info.point or 0.00001)
            spread_pts = int(round((float(tick.ask) - float(tick.bid)) / point))
            return MarketTickDto(
                symbol=sym,
                bid=float(tick.bid),
                ask=float(tick.ask),
                spread_points=max(spread_pts, 0),
                timestamp=datetime.now(timezone.utc),
            )

        return await asyncio.to_thread(_tick)

    async def get_market_history(
        self,
        symbol: str,
        timeframe: CandleTimeframe = CandleTimeframe.H1,
        count: int = 60,
    ) -> MarketHistoryResponse:
        def _history() -> MarketHistoryResponse:
            self._ensure_initialized_sync()
            sym = symbol.upper()
            mt5.symbol_select(sym, True)
            tf_map = {
                CandleTimeframe.M1: mt5.TIMEFRAME_M1,
                CandleTimeframe.M5: mt5.TIMEFRAME_M5,
                CandleTimeframe.M15: mt5.TIMEFRAME_M15,
                CandleTimeframe.M30: mt5.TIMEFRAME_M30,
                CandleTimeframe.H1: mt5.TIMEFRAME_H1,
                CandleTimeframe.H4: mt5.TIMEFRAME_H4,
                CandleTimeframe.D1: mt5.TIMEFRAME_D1,
            }
            rates = mt5.copy_rates_from_pos(sym, tf_map[timeframe], 0, count)
            if rates is None or len(rates) == 0:
                raise OrderValidationError(f"Historical bars unavailable for {sym}")
            candles: List[CandleDto] = []
            for bar in rates:
                candles.append(
                    CandleDto(
                        timestamp=datetime.fromtimestamp(int(bar["time"]), tz=timezone.utc),
                        open=float(bar["open"]),
                        high=float(bar["high"]),
                        low=float(bar["low"]),
                        close=float(bar["close"]),
                        volume=int(bar["tick_volume"]),
                    )
                )
            return MarketHistoryResponse(
                symbol=sym,
                timeframe=timeframe,
                candles=candles,
                updated_at=datetime.now(timezone.utc),
            )

        return await asyncio.to_thread(_history)


@dataclass
class _SimSymbolSpec:
    bid: float
    spread_points: int
    point: float
    digits: int
    contract_size: float


class SimulationMt5Gateway:
    """
    Deterministic + live-tick simulation gateway activated via MT5_MOCK_MODE=true.
    Enables full trading flows, WebSocket streaming, and pytest execution on Linux/macOS CI.
    """

    def __init__(self, settings: Settings) -> None:
        self._settings = settings
        self.connected = True
        self._next_ticket = 700100
        self._balance: Dict[int, float] = {}
        self._positions: Dict[int, Dict[int, PositionDto]] = {}
        self._pending: Dict[int, Dict[int, PendingOrderDto]] = {}
        self._quotes: Dict[str, _SimSymbolSpec] = {
            "EURUSD": _SimSymbolSpec(1.08520, 12, 0.00001, 5, 100000.0),
            "GBPUSD": _SimSymbolSpec(1.26840, 15, 0.00001, 5, 100000.0),
            "USDJPY": _SimSymbolSpec(153.420, 18, 0.001, 3, 1000.0),
            "XAUUSD": _SimSymbolSpec(2645.50, 28, 0.01, 2, 100.0),
            "BTCUSD": _SimSymbolSpec(96420.0, 150, 0.1, 1, 1.0),
        }

    def _ensure_connected(self) -> None:
        if not self.connected:
            raise GatewayDisconnectedError("Simulated MT5 terminal is disconnected")

    def _init_account(self, account_id: int) -> None:
        if account_id not in self._balance:
            self._balance[account_id] = 25000.00
            self._positions[account_id] = {}
            self._pending[account_id] = {}

    async def startup(self) -> None:
        self.connected = True
        logger.info("SimulationMt5Gateway started (MT5_MOCK_MODE=true)")

    async def shutdown(self) -> None:
        self.connected = False
        logger.info("SimulationMt5Gateway stopped")

    async def authenticate(self, request: LoginRequest) -> bool:
        self._ensure_connected()
        if (
            self._settings.mt5_login
            and self._settings.mt5_password
            and (
                request.account_id != self._settings.mt5_login
                or request.password != self._settings.mt5_password
            )
        ):
            return False
        if request.password == "invalid":
            return False
        self._init_account(request.account_id)
        return True

    def _recalc_position(self, pos: PositionDto) -> PositionDto:
        spec = self._quotes.get(pos.symbol)
        if spec is None:
            return pos
        ask = round(spec.bid + spec.spread_points * spec.point, spec.digits)
        current = spec.bid if pos.side == OrderSide.BUY else ask
        direction = 1.0 if pos.side == OrderSide.BUY else -1.0
        if pos.symbol.endswith("JPY"):
            pnl = (current - pos.price_open) * direction * pos.volume * 1000.0
        else:
            pnl = (current - pos.price_open) * direction * pos.volume * spec.contract_size
        return pos.model_copy(update={"price_current": current, "profit": round(pnl, 2)})

    async def get_account_summary(self, account_id: int, server: str) -> AccountSummaryResponse:
        self._ensure_connected()
        self._init_account(account_id)
        updated_positions: List[PositionDto] = []
        total_profit = 0.0
        used_margin = 0.0
        leverage = 100

        for ticket, pos in list(self._positions[account_id].items()):
            recalced = self._recalc_position(pos)
            self._positions[account_id][ticket] = recalced
            updated_positions.append(recalced)
            total_profit += recalced.profit
            used_margin += round((recalced.volume * 100000.0) / leverage * 0.1, 2)

        balance = round(self._balance[account_id], 2)
        equity = round(balance + total_profit, 2)
        free_margin = round(equity - used_margin, 2)
        margin_level = round((equity / used_margin) * 100.0, 2) if used_margin > 0 else 0.0

        return AccountSummaryResponse(
            account_id=account_id,
            server=server or self._settings.mt5_server or "MetaQuotes-Demo",
            currency="USD",
            balance=balance,
            equity=equity,
            margin=round(used_margin, 2),
            free_margin=free_margin,
            margin_level=margin_level,
            profit=round(total_profit, 2),
            leverage=leverage,
            open_positions=updated_positions,
            pending_orders=list(self._pending[account_id].values()),
            updated_at=datetime.now(timezone.utc),
        )

    async def execute_order(self, account_id: int, request: OrderExecuteRequest) -> OrderResponse:
        self._ensure_connected()
        self._init_account(account_id)
        symbol = request.symbol.upper()
        if symbol == "CLOSED" or (request.comment and "SIM_MARKET_CLOSED" in request.comment):
            raise OrderValidationError(f"Market is closed for {symbol}")
        spec = self._quotes.get(symbol)
        if spec is None:
            raise OrderValidationError(f"Unsupported symbol: {symbol}")
        if request.volume < 0.01 or round(request.volume * 100, 6) % 1 != 0:
            raise OrderValidationError("Volume must be >= 0.01 in 0.01 lot increments")

        ask = round(spec.bid + spec.spread_points * spec.point, spec.digits)
        now = datetime.now(timezone.utc)
        self._next_ticket += 1
        ticket = self._next_ticket

        if request.order_type == OrderType.MARKET:
            fill_price = ask if request.side == OrderSide.BUY else spec.bid
            pos = PositionDto(
                ticket=ticket,
                symbol=symbol,
                side=request.side,
                volume=request.volume,
                price_open=fill_price,
                price_current=fill_price,
                sl=request.sl,
                tp=request.tp,
                profit=0.0,
                swap=0.0,
                magic=request.magic,
                comment=request.comment,
                opened_at=now,
            )
            self._positions[account_id][ticket] = pos
            return OrderResponse(
                ticket=ticket,
                symbol=symbol,
                side=request.side,
                volume=request.volume,
                price_open=fill_price,
                sl=request.sl,
                tp=request.tp,
                status=OrderStatus.FILLED,
                executed_at=now,
                message="Simulation market order filled",
            )

        pending_price = float(request.price or ask)
        pending = PendingOrderDto(
            ticket=ticket,
            symbol=symbol,
            side=request.side,
            order_type=request.order_type,
            volume=request.volume,
            price_open=pending_price,
            price_current=ask if request.side == OrderSide.BUY else spec.bid,
            sl=request.sl,
            tp=request.tp,
            magic=request.magic,
            comment=request.comment,
            placed_at=now,
        )
        self._pending[account_id][ticket] = pending
        return OrderResponse(
            ticket=ticket,
            symbol=symbol,
            side=request.side,
            volume=request.volume,
            price_open=pending_price,
            sl=request.sl,
            tp=request.tp,
            status=OrderStatus.PENDING,
            executed_at=now,
            message=f"Simulation {request.order_type.value} order placed",
        )

    async def modify_order(
        self,
        account_id: int,
        ticket: int,
        request: OrderModifyRequest,
    ) -> PositionDto:
        self._ensure_connected()
        self._init_account(account_id)
        positions = self._positions[account_id]
        if ticket in positions:
            pos = positions[ticket]
            updated = pos.model_copy(
                update={
                    "sl": request.sl if request.sl != 0 else None,
                    "tp": request.tp if request.tp != 0 else None,
                }
            )
            positions[ticket] = updated
            return updated
        raise OrderNotFoundError(f"Open position ticket {ticket} not found")

    async def close_order(
        self,
        account_id: int,
        ticket: int,
        volume: Optional[float] = None,
    ) -> OrderCloseResponse:
        self._ensure_connected()
        self._init_account(account_id)
        positions = self._positions[account_id]
        now = datetime.now(timezone.utc)

        if ticket in positions:
            pos = self._recalc_position(positions[ticket])
            close_vol = float(volume) if volume is not None else pos.volume
            if close_vol <= 0 or close_vol > pos.volume:
                raise OrderValidationError(
                    f"Close volume {close_vol} must be between 0.01 and {pos.volume}"
                )
            ratio = close_vol / pos.volume
            realized_profit = round(pos.profit * ratio, 2)
            self._balance[account_id] = round(self._balance[account_id] + realized_profit, 2)

            if close_vol >= pos.volume - 1e-6:
                del positions[ticket]
                msg = "Simulation position closed"
            else:
                remaining = round(pos.volume - close_vol, 2)
                updated_profit = round(pos.profit - realized_profit, 2)
                positions[ticket] = pos.model_copy(
                    update={"volume": remaining, "profit": updated_profit}
                )
                msg = f"Simulation partial close ({close_vol} lots); {remaining} remaining"

            return OrderCloseResponse(
                ticket=ticket,
                closed=True,
                close_price=pos.price_current,
                profit=realized_profit,
                closed_at=now,
                message=msg,
            )

        pending = self._pending[account_id]
        if ticket in pending:
            del pending[ticket]
            return OrderCloseResponse(
                ticket=ticket,
                closed=True,
                close_price=None,
                profit=0.0,
                closed_at=now,
                message="Simulation pending order cancelled",
            )

        raise OrderNotFoundError(f"Ticket {ticket} not found")

    async def get_market_tick(self, symbol: str) -> MarketTickDto:
        self._ensure_connected()
        sym = symbol.upper()
        spec = self._quotes.get(sym)
        if spec is None:
            raise OrderValidationError(f"Unsupported symbol: {sym}")

        delta_points = random.randint(-4, 4)
        spec.bid = round(max(spec.point, spec.bid + delta_points * spec.point), spec.digits)
        ask = round(spec.bid + spec.spread_points * spec.point, spec.digits)
        return MarketTickDto(
            symbol=sym,
            bid=spec.bid,
            ask=ask,
            spread_points=spec.spread_points,
            timestamp=datetime.now(timezone.utc),
        )

    async def get_market_history(
        self,
        symbol: str,
        timeframe: CandleTimeframe = CandleTimeframe.H1,
        count: int = 60,
    ) -> MarketHistoryResponse:
        self._ensure_connected()
        sym = symbol.upper()
        spec = self._quotes.get(sym)
        if spec is None:
            raise OrderValidationError(f"Unsupported symbol: {sym}")

        tf_minutes = {
            CandleTimeframe.M1: 1,
            CandleTimeframe.M5: 5,
            CandleTimeframe.M15: 15,
            CandleTimeframe.M30: 30,
            CandleTimeframe.H1: 60,
            CandleTimeframe.H4: 240,
            CandleTimeframe.D1: 1440,
        }[timeframe]
        step_delta = timedelta(minutes=tf_minutes)
        now = datetime.now(timezone.utc)
        bucket_epoch = int(now.timestamp()) // (tf_minutes * 60) * (tf_minutes * 60)
        latest_ts = datetime.fromtimestamp(bucket_epoch, tz=timezone.utc)

        rng = random.Random(f"{sym}:{timeframe.value}")
        scale = max(spec.point * 18.0, spec.bid * 0.0008 * (tf_minutes**0.35))
        closes: List[float] = [spec.bid]
        for _ in range(count - 1):
            prev_close = closes[-1]
            delta = rng.uniform(-scale, scale)
            closes.append(round(max(spec.point * 10, prev_close - delta), spec.digits))
        closes.reverse()
        closes[-1] = spec.bid

        candles: List[CandleDto] = []
        for idx in range(count):
            bar_ts = latest_ts - step_delta * (count - 1 - idx)
            bar_close = closes[idx]
            bar_open = closes[idx - 1] if idx > 0 else round(bar_close - scale * 0.25, spec.digits)
            wick_up = abs(rng.uniform(0.15, 0.85) * scale)
            wick_down = abs(rng.uniform(0.15, 0.85) * scale)
            bar_high = round(max(bar_open, bar_close) + wick_up, spec.digits)
            bar_low = round(max(spec.point, min(bar_open, bar_close) - wick_down), spec.digits)
            candles.append(
                CandleDto(
                    timestamp=bar_ts,
                    open=round(bar_open, spec.digits),
                    high=bar_high,
                    low=bar_low,
                    close=round(bar_close, spec.digits),
                    volume=rng.randint(80, 950),
                )
            )

        return MarketHistoryResponse(
            symbol=sym,
            timeframe=timeframe,
            candles=candles,
            updated_at=now,
        )


@lru_cache(maxsize=1)
def get_mt5_gateway() -> Mt5GatewayProtocol:
    """Provide either SimulationMt5Gateway or RealMt5Gateway based on MT5_MOCK_MODE."""
    settings = get_settings()
    if settings.mt5_mock_mode or mt5 is None:
        return SimulationMt5Gateway(settings)
    return RealMt5Gateway(settings)

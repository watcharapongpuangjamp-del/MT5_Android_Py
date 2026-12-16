"""Shared Pydantic v2 API Contract schemas aligned 1:1 with Android Kotlin Moshi models."""

from datetime import datetime
from enum import Enum
from typing import List, Optional

from pydantic import BaseModel, ConfigDict, Field, model_validator


class OrderSide(str, Enum):
    BUY = "BUY"
    SELL = "SELL"


class OrderType(str, Enum):
    MARKET = "MARKET"
    LIMIT = "LIMIT"
    STOP = "STOP"


class OrderStatus(str, Enum):
    FILLED = "FILLED"
    PENDING = "PENDING"
    PARTIAL = "PARTIAL"
    REJECTED = "REJECTED"
    CANCELLED = "CANCELLED"


class WsEventType(str, Enum):
    TICK = "TICK"
    POSITION_UPDATE = "POSITION_UPDATE"
    ACCOUNT_HEARTBEAT = "ACCOUNT_HEARTBEAT"
    ERROR = "ERROR"


class ApiError(BaseModel):
    """Standard error envelope returned across REST and WebSocket endpoints."""

    model_config = ConfigDict(extra="forbid")

    code: str = Field(..., min_length=2, max_length=64, examples=["UNAUTHORIZED"])
    message: str = Field(..., min_length=1, max_length=256)
    detail: Optional[str] = Field(default=None, max_length=512)


class LoginRequest(BaseModel):
    """POST /api/v1/auth/login request payload."""

    model_config = ConfigDict(extra="forbid")

    account_id: int = Field(..., gt=0, description="MT5 numeric trading account login ID")
    password: str = Field(..., min_length=1, max_length=128, repr=False)
    server: str = Field(..., min_length=2, max_length=128, description="Broker MT5 server name")


class TokenResponse(BaseModel):
    """POST /api/v1/auth/login response payload."""

    model_config = ConfigDict(extra="forbid")

    access_token: str = Field(..., repr=False)
    token_type: str = Field(default="bearer")
    expires_in: int = Field(..., gt=0, description="Token lifetime in seconds")
    account_id: int = Field(..., gt=0)


class PositionDto(BaseModel):
    """Open position representation shared by Account Summary and WebSocket stream."""

    model_config = ConfigDict(extra="forbid")

    ticket: int = Field(..., gt=0)
    symbol: str = Field(..., min_length=2, max_length=24)
    side: OrderSide
    volume: float = Field(..., gt=0.0)
    price_open: float = Field(..., gt=0.0)
    price_current: float = Field(..., gt=0.0)
    sl: Optional[float] = Field(default=None, ge=0.0)
    tp: Optional[float] = Field(default=None, ge=0.0)
    profit: float
    swap: float = 0.0
    magic: int = Field(default=0, ge=0)
    comment: Optional[str] = Field(default=None, max_length=64)
    opened_at: datetime


class PendingOrderDto(BaseModel):
    """Pending order representation returned inside Account Summary."""

    model_config = ConfigDict(extra="forbid")

    ticket: int = Field(..., gt=0)
    symbol: str = Field(..., min_length=2, max_length=24)
    side: OrderSide
    order_type: OrderType
    volume: float = Field(..., gt=0.0)
    price_open: float = Field(..., gt=0.0)
    price_current: float = Field(..., gt=0.0)
    sl: Optional[float] = Field(default=None, ge=0.0)
    tp: Optional[float] = Field(default=None, ge=0.0)
    magic: int = Field(default=0, ge=0)
    comment: Optional[str] = Field(default=None, max_length=64)
    placed_at: datetime


class AccountSummaryResponse(BaseModel):
    """GET /api/v1/account/summary response payload."""

    model_config = ConfigDict(extra="forbid")

    account_id: int = Field(..., gt=0)
    server: str = Field(..., min_length=2, max_length=128)
    currency: str = Field(..., min_length=3, max_length=8)
    balance: float
    equity: float
    margin: float = Field(..., ge=0.0)
    free_margin: float
    margin_level: float = Field(..., ge=0.0)
    profit: float
    leverage: int = Field(..., ge=1)
    open_positions: List[PositionDto] = Field(default_factory=list)
    pending_orders: List[PendingOrderDto] = Field(default_factory=list)
    updated_at: datetime


class OrderExecuteRequest(BaseModel):
    """POST /api/v1/orders request payload."""

    model_config = ConfigDict(extra="forbid")

    symbol: str = Field(..., min_length=2, max_length=24, examples=["EURUSD"])
    side: OrderSide
    volume: float = Field(..., gt=0.0, le=100.0, description="Lot size (e.g. 0.01 - 100.0)")
    order_type: OrderType = OrderType.MARKET
    price: Optional[float] = Field(
        default=None,
        gt=0.0,
        description="Required for LIMIT and STOP pending orders",
    )
    sl: Optional[float] = Field(default=None, gt=0.0, description="Stop Loss price")
    tp: Optional[float] = Field(default=None, gt=0.0, description="Take Profit price")
    deviation: int = Field(default=20, ge=0, le=500, description="Max slippage in points")
    magic: int = Field(default=1001, ge=0)
    comment: Optional[str] = Field(default=None, max_length=64)

    @model_validator(mode="after")
    def validate_pending_order_price(self) -> "OrderExecuteRequest":
        if self.order_type in (OrderType.LIMIT, OrderType.STOP) and self.price is None:
            raise ValueError("price is required when order_type is LIMIT or STOP")
        return self


class OrderModifyRequest(BaseModel):
    """PATCH /api/v1/orders/{ticket} request payload for updating SL/TP."""

    model_config = ConfigDict(extra="forbid")

    sl: Optional[float] = Field(default=None, ge=0.0, description="Updated Stop Loss price")
    tp: Optional[float] = Field(default=None, ge=0.0, description="Updated Take Profit price")


class OrderResponse(BaseModel):
    """POST /api/v1/orders response payload."""

    model_config = ConfigDict(extra="forbid")

    ticket: int = Field(..., gt=0)
    symbol: str
    side: OrderSide
    volume: float = Field(..., gt=0.0)
    price_open: float = Field(..., gt=0.0)
    sl: Optional[float] = None
    tp: Optional[float] = None
    status: OrderStatus
    executed_at: datetime
    message: Optional[str] = None


class OrderCloseResponse(BaseModel):
    """DELETE /api/v1/orders/{ticket} response payload."""

    model_config = ConfigDict(extra="forbid")

    ticket: int = Field(..., gt=0)
    closed: bool
    close_price: Optional[float] = Field(default=None, gt=0.0)
    profit: Optional[float] = None
    closed_at: datetime
    message: str


class MarketTickDto(BaseModel):
    """Real-time bid/ask tick payload streamed over WebSocket."""

    model_config = ConfigDict(extra="forbid")

    symbol: str = Field(..., min_length=2, max_length=24)
    bid: float = Field(..., gt=0.0)
    ask: float = Field(..., gt=0.0)
    spread_points: int = Field(..., ge=0)
    timestamp: datetime


class CandleTimeframe(str, Enum):
    M1 = "M1"
    M5 = "M5"
    M15 = "M15"
    M30 = "M30"
    H1 = "H1"
    H4 = "H4"
    D1 = "D1"


class CandleDto(BaseModel):
    """Single OHLCV historical bar aligned 1:1 with Android Vico chart models."""

    model_config = ConfigDict(extra="forbid")

    timestamp: datetime
    open: float = Field(..., gt=0.0)
    high: float = Field(..., gt=0.0)
    low: float = Field(..., gt=0.0)
    close: float = Field(..., gt=0.0)
    volume: int = Field(default=0, ge=0)


class MarketHistoryResponse(BaseModel):
    """GET /api/v1/market/history response payload."""

    model_config = ConfigDict(extra="forbid")

    symbol: str = Field(..., min_length=2, max_length=24)
    timeframe: CandleTimeframe
    candles: List[CandleDto] = Field(default_factory=list)
    updated_at: datetime


class WsStreamEnvelope(BaseModel):
    """WS /api/v1/ws/stream typed message envelope."""

    model_config = ConfigDict(extra="forbid")

    event_type: WsEventType
    timestamp: datetime
    tick: Optional[MarketTickDto] = None
    position: Optional[PositionDto] = None
    account_equity: Optional[float] = None
    error: Optional[ApiError] = None


class TelegramAlertPreferences(BaseModel):
    """Configurable Telegram alert notification toggles."""

    model_config = ConfigDict(extra="forbid")

    notify_order_open: bool = True
    notify_order_close: bool = True
    notify_margin_warning: bool = True
    notify_daily_summary: bool = True
    margin_warning_threshold_pct: float = Field(default=150.0, ge=10.0, le=1000.0)


class TelegramStatusResponse(BaseModel):
    """GET/PUT /api/v1/telegram/settings response payload."""

    model_config = ConfigDict(extra="forbid")

    enabled: bool
    bot_configured: bool
    polling_active: bool
    allowed_chat_count: int = Field(..., ge=0)
    preferences: TelegramAlertPreferences


class TelegramTestRequest(BaseModel):
    """POST /api/v1/telegram/test request payload."""

    model_config = ConfigDict(extra="forbid")

    message: Optional[str] = Field(default=None, max_length=256)


class TelegramTestResponse(BaseModel):
    """POST /api/v1/telegram/test response payload."""

    model_config = ConfigDict(extra="forbid")

    sent: bool
    delivered_chat_count: int = Field(..., ge=0)
    message: str

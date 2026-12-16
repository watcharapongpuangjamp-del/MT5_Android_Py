"""FastAPI entrypoint for MT5 Trading Gateway (REST + WebSocket + Telegram Bot)."""

import asyncio
from contextlib import asynccontextmanager
from datetime import datetime, timezone
import json
from typing import AsyncIterator, List, Optional

from fastapi import Depends, FastAPI, HTTPException, Path, Query, Request, WebSocket, status
from fastapi.middleware.cors import CORSMiddleware
from fastapi.responses import JSONResponse
from starlette.websockets import WebSocketDisconnect

from .config import Settings, configure_logging, get_settings
from .mt5_gateway import (
    GatewayDisconnectedError,
    Mt5GatewayProtocol,
    OrderNotFoundError,
    OrderRejectedError,
    OrderValidationError,
    get_mt5_gateway,
)
from .schemas import (
    AccountSummaryResponse,
    ApiError,
    CandleTimeframe,
    LoginRequest,
    MarketHistoryResponse,
    OrderCloseResponse,
    OrderExecuteRequest,
    OrderModifyRequest,
    OrderResponse,
    PositionDto,
    TelegramAlertPreferences,
    TelegramStatusResponse,
    TelegramTestRequest,
    TelegramTestResponse,
    TokenResponse,
    WsEventType,
    WsStreamEnvelope,
)
from .security import create_access_token, decode_access_token, get_current_account
from .telegram_service import TelegramBotService, get_telegram_service

settings = get_settings()
logger = configure_logging(settings.log_level)


@asynccontextmanager
async def lifespan(_app: FastAPI) -> AsyncIterator[None]:
    """Manage MetaTrader 5 terminal and Telegram Bot polling lifecycle."""
    gateway = get_mt5_gateway()
    telegram = get_telegram_service()
    await gateway.startup()
    await telegram.start()
    try:
        yield
    finally:
        await telegram.stop()
        await gateway.shutdown()


app = FastAPI(
    title=settings.app_name,
    version=settings.app_version,
    description="REST, WebSocket & Two-Way Telegram Gateway for MetaTrader 5 Mobile Engine.",
    openapi_url="/api/v1/openapi.json",
    docs_url="/docs",
    redoc_url="/redoc",
    lifespan=lifespan,
)

app.add_middleware(
    CORSMiddleware,
    allow_origins=settings.allowed_origins,
    allow_credentials=True,
    allow_methods=["GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"],
    allow_headers=["Authorization", "Content-Type"],
)


@app.exception_handler(GatewayDisconnectedError)
async def gateway_disconnected_handler(
    _request: Request,
    exc: GatewayDisconnectedError,
) -> JSONResponse:
    error = ApiError(code="MT5_DISCONNECTED", message=str(exc))
    return JSONResponse(
        status_code=status.HTTP_503_SERVICE_UNAVAILABLE,
        content=error.model_dump(),
    )


@app.exception_handler(OrderValidationError)
async def order_validation_handler(_request: Request, exc: OrderValidationError) -> JSONResponse:
    error = ApiError(code="ORDER_VALIDATION_ERROR", message=str(exc))
    return JSONResponse(
        status_code=status.HTTP_422_UNPROCESSABLE_ENTITY,
        content=error.model_dump(),
    )


@app.exception_handler(OrderRejectedError)
async def order_rejected_handler(_request: Request, exc: OrderRejectedError) -> JSONResponse:
    error = ApiError(code="ORDER_REJECTED", message=str(exc))
    return JSONResponse(
        status_code=status.HTTP_400_BAD_REQUEST,
        content=error.model_dump(),
    )


@app.exception_handler(OrderNotFoundError)
async def order_not_found_handler(_request: Request, exc: OrderNotFoundError) -> JSONResponse:
    error = ApiError(code="ORDER_NOT_FOUND", message=str(exc))
    return JSONResponse(
        status_code=status.HTTP_404_NOT_FOUND,
        content=error.model_dump(),
    )


@app.exception_handler(HTTPException)
async def http_exception_handler(_request: Request, exc: HTTPException) -> JSONResponse:
    error = ApiError(code=f"HTTP_{exc.status_code}", message=str(exc.detail))
    return JSONResponse(
        status_code=exc.status_code,
        content=error.model_dump(),
        headers=exc.headers,
    )


@app.get("/health", tags=["System"])
async def health_check() -> dict[str, object]:
    """Liveness check exposing active MT5 mode and Telegram status."""
    return {
        "status": "ok",
        "service": settings.app_name,
        "version": settings.app_version,
        "mock_mode": settings.mt5_mock_mode,
        "telegram_enabled": settings.telegram_enabled,
    }


@app.post(
    f"{settings.api_v1_prefix}/auth/login",
    response_model=TokenResponse,
    responses={401: {"model": ApiError}, 503: {"model": ApiError}},
    tags=["Authentication"],
)
async def login(
    payload: LoginRequest,
    gateway: Mt5GatewayProtocol = Depends(get_mt5_gateway),
    app_settings: Settings = Depends(get_settings),
) -> TokenResponse:
    """Authenticate MT5 account credentials and issue a Bearer JWT token."""
    logger.info(
        "Authentication requested account_id=%s server=%s",
        payload.account_id,
        payload.server,
    )
    authenticated = await gateway.authenticate(payload)
    if not authenticated:
        raise HTTPException(
            status_code=status.HTTP_401_UNAUTHORIZED,
            detail="Invalid MT5 account credentials",
        )
    token, expires_in = create_access_token(payload.account_id, payload.server, app_settings)
    return TokenResponse(
        access_token=token,
        token_type="bearer",
        expires_in=expires_in,
        account_id=payload.account_id,
    )


@app.get(
    f"{settings.api_v1_prefix}/account/summary",
    response_model=AccountSummaryResponse,
    responses={401: {"model": ApiError}, 503: {"model": ApiError}},
    tags=["Account"],
)
async def get_account_summary(
    account: tuple[int, str] = Depends(get_current_account),
    gateway: Mt5GatewayProtocol = Depends(get_mt5_gateway),
) -> AccountSummaryResponse:
    """Retrieve live balance, equity, margin metrics, open positions, and pending orders."""
    account_id, server = account
    return await gateway.get_account_summary(account_id=account_id, server=server)


@app.post(
    f"{settings.api_v1_prefix}/orders",
    response_model=OrderResponse,
    status_code=status.HTTP_201_CREATED,
    responses={
        400: {"model": ApiError},
        401: {"model": ApiError},
        422: {"model": ApiError},
        503: {"model": ApiError},
    },
    tags=["Orders"],
)
async def create_order(
    payload: OrderExecuteRequest,
    account: tuple[int, str] = Depends(get_current_account),
    gateway: Mt5GatewayProtocol = Depends(get_mt5_gateway),
    telegram: TelegramBotService = Depends(get_telegram_service),
) -> OrderResponse:
    """Submit a BUY/SELL market or pending order to MetaTrader 5 and notify Telegram."""
    account_id, _ = account
    logger.info(
        "Order requested account_id=%s symbol=%s side=%s type=%s volume=%s",
        account_id,
        payload.symbol,
        payload.side.value,
        payload.order_type.value,
        payload.volume,
    )
    order_res = await gateway.execute_order(account_id=account_id, request=payload)
    await telegram.notify_order_executed(order_res)
    return order_res


@app.patch(
    f"{settings.api_v1_prefix}/orders/{{ticket}}",
    response_model=PositionDto,
    responses={
        400: {"model": ApiError},
        401: {"model": ApiError},
        404: {"model": ApiError},
        503: {"model": ApiError},
    },
    tags=["Orders"],
)
async def modify_order(
    payload: OrderModifyRequest,
    ticket: int = Path(..., gt=0, description="Open MT5 position ticket number"),
    account: tuple[int, str] = Depends(get_current_account),
    gateway: Mt5GatewayProtocol = Depends(get_mt5_gateway),
) -> PositionDto:
    """Modify Stop Loss (SL) and/or Take Profit (TP) on an active position."""
    account_id, _ = account
    logger.info("Modify SL/TP requested account_id=%s ticket=%s", account_id, ticket)
    return await gateway.modify_order(account_id=account_id, ticket=ticket, request=payload)


@app.delete(
    f"{settings.api_v1_prefix}/orders/{{ticket}}",
    response_model=OrderCloseResponse,
    responses={
        401: {"model": ApiError},
        404: {"model": ApiError},
        422: {"model": ApiError},
        503: {"model": ApiError},
    },
    tags=["Orders"],
)
async def close_order(
    ticket: int = Path(..., gt=0, description="MT5 order/position ticket number"),
    volume: Optional[float] = Query(
        default=None,
        gt=0.0,
        description="Optional partial close volume; omit for full close",
    ),
    account: tuple[int, str] = Depends(get_current_account),
    gateway: Mt5GatewayProtocol = Depends(get_mt5_gateway),
    telegram: TelegramBotService = Depends(get_telegram_service),
) -> OrderCloseResponse:
    """Close an active position (full or partial) or cancel a pending order by ticket."""
    account_id, server = account
    logger.info(
        "Close order requested account_id=%s ticket=%s volume=%s",
        account_id,
        ticket,
        volume,
    )
    close_res = await gateway.close_order(account_id=account_id, ticket=ticket, volume=volume)
    updated_balance: Optional[float] = None
    try:
        summary = await gateway.get_account_summary(account_id=account_id, server=server)
        updated_balance = summary.balance
    except GatewayDisconnectedError:
        pass
    await telegram.notify_position_closed(close_res, updated_balance=updated_balance)
    return close_res


@app.get(
    f"{settings.api_v1_prefix}/market/history",
    response_model=MarketHistoryResponse,
    responses={401: {"model": ApiError}, 422: {"model": ApiError}, 503: {"model": ApiError}},
    tags=["Market"],
)
async def get_market_history(
    symbol: str = Query(..., min_length=2, max_length=24, description="MT5 symbol e.g. EURUSD"),
    timeframe: CandleTimeframe = Query(default=CandleTimeframe.H1),
    count: int = Query(default=60, ge=10, le=300),
    _account: tuple[int, str] = Depends(get_current_account),
    gateway: Mt5GatewayProtocol = Depends(get_mt5_gateway),
) -> MarketHistoryResponse:
    """Retrieve historical OHLCV bars for interactive candlestick and line charts."""
    return await gateway.get_market_history(symbol=symbol, timeframe=timeframe, count=count)


@app.get(
    f"{settings.api_v1_prefix}/telegram/settings",
    response_model=TelegramStatusResponse,
    responses={401: {"model": ApiError}},
    tags=["Telegram"],
)
async def get_telegram_settings(
    _account: tuple[int, str] = Depends(get_current_account),
    telegram: TelegramBotService = Depends(get_telegram_service),
) -> TelegramStatusResponse:
    """Retrieve Telegram Bot status and active notification preferences."""
    return telegram.get_status()


@app.put(
    f"{settings.api_v1_prefix}/telegram/settings",
    response_model=TelegramStatusResponse,
    responses={401: {"model": ApiError}},
    tags=["Telegram"],
)
async def update_telegram_settings(
    payload: TelegramAlertPreferences,
    _account: tuple[int, str] = Depends(get_current_account),
    telegram: TelegramBotService = Depends(get_telegram_service),
) -> TelegramStatusResponse:
    """Update Telegram notification preferences (open, close, margin, daily summary)."""
    return telegram.update_preferences(payload)


@app.post(
    f"{settings.api_v1_prefix}/telegram/test",
    response_model=TelegramTestResponse,
    responses={401: {"model": ApiError}},
    tags=["Telegram"],
)
async def send_telegram_test(
    payload: Optional[TelegramTestRequest] = None,
    _account: tuple[int, str] = Depends(get_current_account),
    telegram: TelegramBotService = Depends(get_telegram_service),
) -> TelegramTestResponse:
    """Send a test ping message to all whitelisted Telegram chats."""
    msg = payload.message if payload is not None else None
    return await telegram.send_test_message(msg)


def _resolve_ws_gateway() -> Mt5GatewayProtocol:
    provider = app.dependency_overrides.get(get_mt5_gateway, get_mt5_gateway)
    return provider()


@app.websocket(f"{settings.api_v1_prefix}/ws/stream")
async def market_stream_ws(
    websocket: WebSocket,
    token: Optional[str] = Query(default=None, description="JWT access token"),
    symbols: Optional[str] = Query(default=None, description="Comma-separated symbol feed"),
    interval_ms: Optional[int] = Query(default=None, ge=100, le=10000),
) -> None:
    """Real-time market tick, open position PnL, and account equity WebSocket stream."""
    auth_header = websocket.headers.get("authorization", "")
    resolved_token = token
    if not resolved_token and auth_header.lower().startswith("bearer "):
        resolved_token = auth_header[7:].strip()

    if not resolved_token:
        await websocket.close(code=status.WS_1008_POLICY_VIOLATION, reason="Missing token")
        return

    try:
        payload = decode_access_token(resolved_token, settings)
        account_id = int(payload["sub"])
        server = str(payload.get("server", ""))
    except (HTTPException, KeyError, ValueError):
        await websocket.close(code=status.WS_1008_POLICY_VIOLATION, reason="Invalid token")
        return

    await websocket.accept()
    subscribed_symbols: List[str] = (
        [s.strip().upper() for s in symbols.split(",") if s.strip()]
        if symbols
        else list(settings.default_symbols)
    )
    stream_delay = (interval_ms or settings.ws_stream_interval_ms) / 1000.0
    gateway = _resolve_ws_gateway()

    logger.info(
        "WebSocket stream started account_id=%s symbols=%s interval=%.2fs",
        account_id,
        ",".join(subscribed_symbols),
        stream_delay,
    )

    try:
        while True:
            now = datetime.now(timezone.utc)
            try:
                for sym in subscribed_symbols:
                    tick = await gateway.get_market_tick(sym)
                    envelope = WsStreamEnvelope(
                        event_type=WsEventType.TICK,
                        timestamp=now,
                        tick=tick,
                    )
                    await websocket.send_json(envelope.model_dump(mode="json"))

                summary = await gateway.get_account_summary(account_id=account_id, server=server)
                for position in summary.open_positions:
                    pos_env = WsStreamEnvelope(
                        event_type=WsEventType.POSITION_UPDATE,
                        timestamp=now,
                        position=position,
                        account_equity=summary.equity,
                    )
                    await websocket.send_json(pos_env.model_dump(mode="json"))

                heartbeat = WsStreamEnvelope(
                    event_type=WsEventType.ACCOUNT_HEARTBEAT,
                    timestamp=now,
                    account_equity=summary.equity,
                )
                await websocket.send_json(heartbeat.model_dump(mode="json"))
            except (GatewayDisconnectedError, OrderValidationError) as exc:
                err_env = WsStreamEnvelope(
                    event_type=WsEventType.ERROR,
                    timestamp=now,
                    error=ApiError(code="STREAM_ERROR", message=str(exc)),
                )
                await websocket.send_json(err_env.model_dump(mode="json"))

            try:
                inbound = await asyncio.wait_for(websocket.receive_text(), timeout=stream_delay)
                try:
                    cmd = json.loads(inbound)
                    if isinstance(cmd, dict) and isinstance(cmd.get("symbols"), list):
                        subscribed_symbols = [
                            str(item).strip().upper()
                            for item in cmd["symbols"]
                            if str(item).strip()
                        ]
                except json.JSONDecodeError:
                    pass
            except asyncio.TimeoutError:
                continue
    except WebSocketDisconnect:
        logger.info("WebSocket stream closed account_id=%s", account_id)

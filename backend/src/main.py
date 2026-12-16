"""FastAPI entrypoint defining Phase 1 REST and WebSocket API contracts."""

from datetime import datetime, timezone
from typing import Optional

from fastapi import Depends, FastAPI, HTTPException, Path, Query, Request, WebSocket, status
from fastapi.middleware.cors import CORSMiddleware
from fastapi.responses import JSONResponse
from starlette.websockets import WebSocketDisconnect

from .config import Settings, configure_logging, get_settings
from .mt5_gateway import GatewayNotReadyError, Mt5GatewayProtocol, get_mt5_gateway
from .schemas import (
    AccountSummaryResponse,
    ApiError,
    LoginRequest,
    OrderCloseResponse,
    OrderExecuteRequest,
    OrderResponse,
    TokenResponse,
    WsEventType,
    WsStreamEnvelope,
)
from .security import create_access_token, decode_access_token, get_current_account

settings = get_settings()
logger = configure_logging(settings.log_level)

app = FastAPI(
    title=settings.app_name,
    version=settings.app_version,
    description="Phase 1 REST & WebSocket API Contract for MetaTrader 5 Mobile Engine.",
    openapi_url="/api/v1/openapi.json",
    docs_url="/docs",
    redoc_url="/redoc",
)

app.add_middleware(
    CORSMiddleware,
    allow_origins=settings.allowed_origins,
    allow_credentials=True,
    allow_methods=["GET", "POST", "DELETE", "OPTIONS"],
    allow_headers=["Authorization", "Content-Type"],
)


@app.exception_handler(GatewayNotReadyError)
async def gateway_not_ready_handler(
    _request: Request, exc: GatewayNotReadyError
) -> JSONResponse:
    error = ApiError(
        code="GATEWAY_NOT_IMPLEMENTED",
        message=str(exc),
        detail="Phase 1 defines config, security, and API schemas only.",
    )
    return JSONResponse(
        status_code=status.HTTP_501_NOT_IMPLEMENTED,
        content=error.model_dump(),
    )


@app.exception_handler(HTTPException)
async def http_exception_handler(_request: Request, exc: HTTPException) -> JSONResponse:
    error = ApiError(
        code=f"HTTP_{exc.status_code}",
        message=str(exc.detail),
    )
    return JSONResponse(
        status_code=exc.status_code,
        content=error.model_dump(),
        headers=exc.headers,
    )


@app.get("/health", tags=["System"])
async def health_check() -> dict[str, str]:
    """Liveness check for container and CI verification."""
    return {
        "status": "ok",
        "service": settings.app_name,
        "version": settings.app_version,
    }


@app.post(
    f"{settings.api_v1_prefix}/auth/login",
    response_model=TokenResponse,
    responses={401: {"model": ApiError}, 501: {"model": ApiError}},
    tags=["Authentication"],
)
async def login(
    payload: LoginRequest,
    gateway: Mt5GatewayProtocol = Depends(get_mt5_gateway),
    app_settings: Settings = Depends(get_settings),
) -> TokenResponse:
    """Authenticate MT5 account credentials and issue a Bearer JWT token."""
    logger.info("Authentication requested for account_id=%s server=%s", payload.account_id, payload.server)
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
    responses={401: {"model": ApiError}, 501: {"model": ApiError}},
    tags=["Account"],
)
async def get_account_summary(
    account: tuple[int, str] = Depends(get_current_account),
    gateway: Mt5GatewayProtocol = Depends(get_mt5_gateway),
) -> AccountSummaryResponse:
    """Retrieve balance, equity, margin metrics, and active open positions."""
    account_id, server = account
    return await gateway.get_account_summary(account_id=account_id, server=server)


@app.post(
    f"{settings.api_v1_prefix}/orders",
    response_model=OrderResponse,
    status_code=status.HTTP_201_CREATED,
    responses={401: {"model": ApiError}, 422: {"model": ApiError}, 501: {"model": ApiError}},
    tags=["Orders"],
)
async def create_order(
    payload: OrderExecuteRequest,
    account: tuple[int, str] = Depends(get_current_account),
    gateway: Mt5GatewayProtocol = Depends(get_mt5_gateway),
) -> OrderResponse:
    """Submit a BUY/SELL market or pending order to MetaTrader 5."""
    account_id, _ = account
    logger.info(
        "Order submission requested account_id=%s symbol=%s side=%s volume=%s",
        account_id,
        payload.symbol,
        payload.side.value,
        payload.volume,
    )
    return await gateway.execute_order(account_id=account_id, request=payload)


@app.delete(
    f"{settings.api_v1_prefix}/orders/{{ticket}}",
    response_model=OrderCloseResponse,
    responses={401: {"model": ApiError}, 404: {"model": ApiError}, 501: {"model": ApiError}},
    tags=["Orders"],
)
async def close_order(
    ticket: int = Path(..., gt=0, description="MT5 order/position ticket number"),
    account: tuple[int, str] = Depends(get_current_account),
    gateway: Mt5GatewayProtocol = Depends(get_mt5_gateway),
) -> OrderCloseResponse:
    """Close an active position or cancel a pending order by ticket ID."""
    account_id, _ = account
    logger.info("Order close requested account_id=%s ticket=%s", account_id, ticket)
    return await gateway.close_order(account_id=account_id, ticket=ticket)


@app.websocket(f"{settings.api_v1_prefix}/ws/stream")
async def market_stream_ws(
    websocket: WebSocket,
    token: Optional[str] = Query(default=None, description="JWT access token"),
    symbols: str = Query(default="EURUSD,XAUUSD", description="Comma-separated symbol feed"),
) -> None:
    """Real-time market tick and position update WebSocket contract."""
    auth_header = websocket.headers.get("authorization", "")
    resolved_token = token
    if not resolved_token and auth_header.lower().startswith("bearer "):
        resolved_token = auth_header[7:].strip()

    if not resolved_token:
        await websocket.close(code=status.WS_1008_POLICY_VIOLATION, reason="Missing token")
        return

    try:
        payload = decode_access_token(resolved_token, settings)
    except HTTPException:
        await websocket.close(code=status.WS_1008_POLICY_VIOLATION, reason="Invalid token")
        return

    await websocket.accept()
    logger.info(
        "WebSocket contract stream opened account_id=%s symbols=%s",
        payload.get("sub"),
        symbols,
    )
    try:
        heartbeat = WsStreamEnvelope(
            event_type=WsEventType.ACCOUNT_HEARTBEAT,
            timestamp=datetime.now(timezone.utc),
        )
        await websocket.send_json(heartbeat.model_dump(mode="json"))
        while True:
            _ = await websocket.receive_text()
    except WebSocketDisconnect:
        logger.info("WebSocket contract stream closed account_id=%s", payload.get("sub"))

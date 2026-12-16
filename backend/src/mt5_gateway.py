"""Abstract gateway interface decoupling FastAPI routes from the Phase 2 MT5 terminal driver."""

from typing import Protocol

from .schemas import (
    AccountSummaryResponse,
    LoginRequest,
    OrderCloseResponse,
    OrderExecuteRequest,
    OrderResponse,
)


class GatewayNotReadyError(RuntimeError):
    """Raised in Phase 1 before the MetaTrader 5 terminal bridge is attached."""


class Mt5GatewayProtocol(Protocol):
    """Interface contract for MetaTrader 5 execution engines."""

    async def authenticate(self, request: LoginRequest) -> bool:
        """Verify MT5 account credentials against the broker terminal."""
        ...

    async def get_account_summary(self, account_id: int, server: str) -> AccountSummaryResponse:
        """Fetch live balance, equity, margin, and open positions."""
        ...

    async def execute_order(
        self, account_id: int, request: OrderExecuteRequest
    ) -> OrderResponse:
        """Submit a market or pending order to MetaTrader 5."""
        ...

    async def close_order(self, account_id: int, ticket: int) -> OrderCloseResponse:
        """Close an open position or cancel a pending order by ticket."""
        ...


class Phase1StubGateway:
    """Default Phase 1 contract placeholder until Phase 2 MT5 terminal implementation."""

    async def authenticate(self, request: LoginRequest) -> bool:
        raise GatewayNotReadyError(
            "MT5 terminal engine bridge is scheduled for Phase 2 implementation."
        )

    async def get_account_summary(self, account_id: int, server: str) -> AccountSummaryResponse:
        raise GatewayNotReadyError(
            "MT5 terminal engine bridge is scheduled for Phase 2 implementation."
        )

    async def execute_order(
        self, account_id: int, request: OrderExecuteRequest
    ) -> OrderResponse:
        raise GatewayNotReadyError(
            "MT5 terminal engine bridge is scheduled for Phase 2 implementation."
        )

    async def close_order(self, account_id: int, ticket: int) -> OrderCloseResponse:
        raise GatewayNotReadyError(
            "MT5 terminal engine bridge is scheduled for Phase 2 implementation."
        )


def get_mt5_gateway() -> Mt5GatewayProtocol:
    """FastAPI dependency provider for the MT5 gateway implementation."""
    return Phase1StubGateway()

"""Environment-backed configuration and structured logging for MT5 Gateway."""

import logging
import os
import secrets
from functools import lru_cache
from typing import List, Optional

from pydantic import Field
from pydantic_settings import BaseSettings, SettingsConfigDict


class Settings(BaseSettings):
    """Application settings loaded from environment variables."""

    model_config = SettingsConfigDict(
        env_file=".env",
        env_file_encoding="utf-8",
        extra="ignore",
    )

    app_name: str = "MT5 Trading Gateway API"
    app_version: str = "2.0.0"
    api_v1_prefix: str = "/api/v1"
    mt5_environment: str = Field(default="development", alias="MT5_ENVIRONMENT")
    log_level: str = Field(default="INFO", alias="LOG_LEVEL")

    allowed_origins_raw: str = Field(
        default="http://localhost:3000,http://127.0.0.1:3000",
        alias="ALLOWED_ORIGINS",
    )

    jwt_secret_key: str = Field(
        default_factory=lambda: os.getenv("JWT_SECRET_KEY") or secrets.token_urlsafe(32),
        alias="JWT_SECRET_KEY",
    )
    jwt_algorithm: str = Field(default="HS256", alias="JWT_ALGORITHM")
    jwt_expire_minutes: int = Field(default=60, ge=5, le=1440, alias="JWT_EXPIRE_MINUTES")

    mt5_mock_mode: bool = Field(default=False, alias="MT5_MOCK_MODE")
    mt5_terminal_path: Optional[str] = Field(default=None, alias="MT5_TERMINAL_PATH")
    mt5_server: Optional[str] = Field(default=None, alias="MT5_SERVER")
    mt5_login: Optional[int] = Field(default=None, alias="MT5_LOGIN")
    mt5_password: Optional[str] = Field(default=None, alias="MT5_PASSWORD", repr=False)

    ws_stream_interval_ms: int = Field(
        default=1000,
        ge=100,
        le=30000,
        alias="WS_STREAM_INTERVAL_MS",
    )
    mt5_default_symbols_raw: str = Field(
        default="EURUSD,GBPUSD,USDJPY,XAUUSD,BTCUSD",
        alias="MT5_DEFAULT_SYMBOLS",
    )

    @property
    def allowed_origins(self) -> List[str]:
        """Parse comma-separated CORS origins, filtering empty strings and wildcards."""
        return [
            origin.strip()
            for origin in self.allowed_origins_raw.split(",")
            if origin.strip() and origin.strip() != "*"
        ]

    @property
    def default_symbols(self) -> List[str]:
        """Parse comma-separated default market watch symbols."""
        return [s.strip().upper() for s in self.mt5_default_symbols_raw.split(",") if s.strip()]


@lru_cache(maxsize=1)
def get_settings() -> Settings:
    """Return cached application settings."""
    return Settings()


def configure_logging(level: str = "INFO") -> logging.Logger:
    """Configure application-wide structured logging without credential leakage."""
    logging.basicConfig(
        level=getattr(logging, level.upper(), logging.INFO),
        format="%(asctime)s | %(levelname)s | %(name)s | %(message)s",
    )
    return logging.getLogger("mt5_gateway")

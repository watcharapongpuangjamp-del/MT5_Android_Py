"""Environment-backed configuration and structured logging for MT5 Gateway."""

import logging
import os
import secrets
from functools import lru_cache
from typing import List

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
    app_version: str = "1.0.0-phase1"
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

    @property
    def allowed_origins(self) -> List[str]:
        """Parse comma-separated CORS origins, filtering empty strings."""
        return [
            origin.strip()
            for origin in self.allowed_origins_raw.split(",")
            if origin.strip() and origin.strip() != "*"
        ]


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

"""Production secret guard (publish-readiness fix).

The dev defaults (JWT ``dev-secret-change-me`` and the ``fortress`` /
``fortress`` Postgres password) are committed in app/config.py, so anyone
reading the repo knows them. In production the server must refuse to
start with them; development and tests keep working with the defaults.
"""
import pytest

from app.config import Settings, validate_production_settings

REAL_DB = "postgresql://fortress:Str0ng-Pw-9@postgres:5432/fortress"


def _prod(**overrides):
    kwargs = {
        "environment": "production",
        "jwt_secret": "a-real-secret-value",
        "database_url": REAL_DB,
    }
    kwargs.update(overrides)
    return Settings(**kwargs)


def test_production_guard_rejects_default_jwt_secret():
    with pytest.raises(RuntimeError, match="JWT_SECRET"):
        validate_production_settings(_prod(jwt_secret="dev-secret-change-me"))


def test_production_guard_rejects_empty_jwt_secret():
    with pytest.raises(RuntimeError, match="JWT_SECRET"):
        validate_production_settings(_prod(jwt_secret=""))


def test_production_guard_rejects_default_db_password():
    with pytest.raises(RuntimeError, match="Postgres password"):
        validate_production_settings(
            _prod(database_url="postgresql://fortress:fortress@postgres:5432/fortress")
        )


def test_production_guard_rejects_empty_db_password():
    with pytest.raises(RuntimeError, match="Postgres password"):
        validate_production_settings(
            _prod(database_url="postgresql://fortress@postgres:5432/fortress")
        )


def test_production_guard_accepts_real_secrets():
    validate_production_settings(_prod())  # must not raise


def test_dev_allows_defaults():
    validate_production_settings(Settings(environment="development"))  # no raise

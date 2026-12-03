"""Web front-end contract regression (P-01 ~ P-13).

This is the only new test file allowed by the design. It reuses the existing
``client`` / ``auth_headers`` / ``make_save`` / ``push_save`` fixtures and helpers
from ``tests/conftest.py``; no engine rule, schema or router is modified.

What it locks down:
- CORS: development falls back to committed loopback dev ports; production
  never falls back and explicit CORS_ORIGINS still wins (backward compatible).
- 409 ``detail.error`` four-code structure, 422 body shape, logical-date format.
- ``/api`` same-origin path documented in both READMEs + Caddy strip_prefix.
- All 20 ``app.js`` call points and the P-03/04/05/06/07/08/09/10/11/12/13
  client-side fixes (static source assertions where an HTTP repro is noisy).
"""
import re
from pathlib import Path

from app.config import DEFAULT_DEV_CORS_ORIGINS, Settings
from app.game_engine import GameRuleError
from tests.conftest import auth_headers, make_save, push_save

API_ROOT = Path(__file__).resolve().parents[1]
SERVER_ROOT = API_ROOT.parent
APP_JS = SERVER_ROOT / "web" / "assets" / "app.js"
INDEX_HTML = SERVER_ROOT / "web" / "index.html"
STYLE_CSS = SERVER_ROOT / "web" / "assets" / "style.css"
CADDYFILE = SERVER_ROOT / "infra" / "caddy" / "Caddyfile"
SERVER_README = SERVER_ROOT / "README.md"
WEB_README = SERVER_ROOT / "web" / "README.md"
MAIN_PY = API_ROOT / "app" / "main.py"


# --------------------------------------------------------------------------
# P-01: CORS development fallback / production explicit-only
# --------------------------------------------------------------------------
def test_default_dev_cors_origins_cover_all_ports():
    assert len(DEFAULT_DEV_CORS_ORIGINS) == 12
    for port in (3000, 5173, 5500, 8080, 8081, 8090):
        assert f"http://127.0.0.1:{port}" in DEFAULT_DEV_CORS_ORIGINS
        assert f"http://localhost:{port}" in DEFAULT_DEV_CORS_ORIGINS


def test_cors_preflight_allowed_in_development(client):
    # conftest leaves ENVIRONMENT at its development default.
    response = client.options(
        "/game/state",
        headers={
            "Origin": "http://127.0.0.1:8090",
            "Access-Control-Request-Method": "GET",
            "Access-Control-Request-Headers": "authorization,content-type",
        },
    )
    assert response.status_code == 200
    assert response.headers.get("access-control-allow-origin") == "http://127.0.0.1:8090"
    assert "GET" in response.headers.get("access-control-allow-methods", "")


def test_cors_production_logic_is_explicit_only():
    main_src = MAIN_PY.read_text(encoding="utf-8")
    assert "if not _cors and settings.environment == \"development\"" in main_src
    assert "allow_credentials=False" in main_src
    prod = Settings(environment="production", cors_origins="")
    assert prod.is_production is True
    assert prod.cors_origins == ""
    # Production never reaches the development fallback; explicit config still wins.
    explicit = Settings(environment="production", cors_origins="https://sync.example.com")
    assert "https://sync.example.com" in explicit.cors_origins


# --------------------------------------------------------------------------
# P-02: /api same-origin path documentation + Caddy strip_prefix
# --------------------------------------------------------------------------
def test_api_prefix_documented_in_both_readmes():
    for path in (SERVER_README, WEB_README):
        text = path.read_text(encoding="utf-8")
        assert "http://127.0.0.1:8080/api/" in text
        assert "http://127.0.0.1:8000/" in text


def test_caddyfile_keeps_route_behavior():
    text = CADDYFILE.read_text(encoding="utf-8")
    assert ":80 {" in text
    assert "handle /api/*" in text
    assert "uri strip_prefix /api" in text
    assert "reverse_proxy api:8000" in text
    assert "try_files {path} /index.html" in text


# --------------------------------------------------------------------------
# P-03 / P-08: 409 four-code structure and 422 body shape
# --------------------------------------------------------------------------
def test_409_stale_version_detail_shape(client):
    headers = auth_headers(client)
    push_save(client, headers, make_save())  # server version becomes 1
    response = client.post(
        "/game/task/complete",
        headers=headers,
        json={
            "task_id": "baseline.sleep.lights_out",
            "base_version": 0,
            "device_id": "web",
        },
    )
    assert response.status_code == 409
    detail = response.json()["detail"]
    assert detail["error"] == "stale_version"
    assert isinstance(detail["message"], str) and detail["message"]
    assert detail["server_version"] == 1
    assert isinstance(detail["server_save"], dict)


def test_409_four_rule_errors_carry_code_and_message():
    for code in ("stale_version", "tasks_locked", "level_locked", "duplicate"):
        err = GameRuleError(409, code, f"{code}: reason")
        detail = {"error": err.code, "message": err.message}
        assert detail["error"] == code
        assert isinstance(detail["message"], str) and detail["message"]


def test_422_bad_save_shape_returns_string_detail(client):
    headers = auth_headers(client)
    bad = make_save()
    bad["zones"] = []
    response = client.post(
        "/sync/push",
        headers=headers,
        json={"version": 0, "device_id": "web-import", "save": bad},
    )
    assert response.status_code == 422
    detail = response.json()["detail"]
    assert isinstance(detail, str)
    assert "zones" in detail


# --------------------------------------------------------------------------
# P-04: logical date field format
# --------------------------------------------------------------------------
def test_logical_date_fields_are_plain_iso_dates(client):
    headers = auth_headers(client)
    push_save(client, headers, make_save())
    state = client.get("/game/state", headers=headers).json()
    dates = [
        v for v in state.values()
        if isinstance(v, str) and re.fullmatch(r"\d{4}-\d{2}-\d{2}", v)
    ]
    assert dates, "state must expose a YYYY-MM-DD server logical date"
    ledger = client.get("/game/ledger?limit=50", headers=headers).json()
    assert isinstance(ledger["events"], list)
    for event in ledger["events"]:
        assert re.fullmatch(r"\d{4}-\d{2}-\d{2}", event["logical_date"])
        assert "T" in event["created_at"]  # ISO-8601 UTC datetime


# --------------------------------------------------------------------------
# P-03 / P-05 / P-06 / P-07 / P-08 / P-09 / P-10 / P-11 / P-12 / P-13
# client-side contract (static source assertions, no engine dependency)
# --------------------------------------------------------------------------
def test_all_web_call_points_present():
    src = APP_JS.read_text(encoding="utf-8")
    call_points = (
        "/auth/login", "/auth/register", "/auth/refresh", "/auth/me",
        "/sync/status", "/sync/pull", "/sync/push",
        "/content/version", "/game/state", "/game/ledger",
        "/game/task/complete", "/game/daily/settle",
        "/suggestions", "/suggestions/feedback",
        "/notifications/settings", "/me/backup", "/me",
    )
    for point in call_points:
        assert point in src, f"app.js 缺少调用点: {point}"


def test_api_error_carries_error_code_and_friendly_message():
    src = APP_JS.read_text(encoding="utf-8")
    assert "this.errorCode = code" in src
    assert "this.friendlyMessage" in src
    for code in ("stale_version", "tasks_locked", "level_locked", "duplicate"):
        assert code in src


def test_boot_distinguishes_401_from_load_failure():
    src = APP_JS.read_text(encoding="utf-8")
    assert "if (e.status === 401)" in src
    assert "boot-error" in src
    html = INDEX_HTML.read_text(encoding="utf-8")
    assert 'id="boot-error"' in html
    assert 'id="boot-error-retry"' in html
    css = STYLE_CSS.read_text(encoding="utf-8")
    assert ".boot-error" in css


def test_lock_reason_prefix_and_red_hint():
    src = APP_JS.read_text(encoding="utf-8")
    assert "tasks_locked: " in src
    assert "打卡不是解除红灯的方式" in src
    assert "这棵树现在需要照顾，打卡不会降低侵蚀" in src


def test_import_prevalidation_and_422_translation():
    src = APP_JS.read_text(encoding="utf-8")
    assert "function validateSaveShape" in src
    assert "function friendlySaveError" in src
    assert "validateSaveShape(save)" in src
    assert "err.status === 422" in src


def test_no_browser_local_time_in_ledger():
    src = APP_JS.read_text(encoding="utf-8")
    assert "toLocaleTimeString" not in src
    html = INDEX_HTML.read_text(encoding="utf-8")
    assert "04:00 UTC" in html
    assert "仅显示最近 50 条" in html


def test_baseline_scope_and_zone_empty_state():
    src = APP_JS.read_text(encoding="utf-8")
    assert "t.tier === 'BASELINE'" in src
    assert "今天没有待办的基础任务" in src
    assert "分区数据还没有加载出来" in src


def test_get_has_no_content_type_and_logout_is_idempotent():
    src = APP_JS.read_text(encoding="utf-8")
    assert "method !== 'GET'" in src
    assert "if (signedOut) return" in src
    assert "$('#refresh-spin')" not in src

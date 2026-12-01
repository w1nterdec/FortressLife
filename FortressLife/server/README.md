# FortressLife — Backend Phase 0: cloud sync foundation

Opt-in sync backend for the FortressLife Android app
(`FortressLife/02_Source/fortresslife`, Kotlin + Jetpack Compose).
Phase 0 only: accounts, versioned GameSave sync, bundled content
serving, data export / account deletion. No personalised
suggestions, no remote content authoring, no push notifications —
those are later phases.

## Important: the app stays offline

The app's own design red line is **zero-network / zero-account**
(repo `README.md`, `FortressLife/02_Source/fortresslife/CLAUDE.md`):
no `INTERNET` permission, a `verifyOffline` build gate, and a
static-scan test. **Phase 0 does not modify the Android app at all**
and does not relax that gate. This server is a separate, opt-in
backend that a future app version *may* talk to — wiring a sync
client into the app (INTERNET permission, a sync client, a login
screen) is a later phase and a deliberate product decision by the
owner, not something this phase does quietly.

## Layout

```
FortressLife/server/
├── .env.example            # copy to .env, fill in secrets
├── docker-compose.yml      # postgres + redis + api + worker + caddy
├── README.md               # this file
├── api/                    # FastAPI app
│   ├── Dockerfile
│   ├── alembic.ini / alembic/   # migrations (0001: users, user_saves, sync_history, audit_logs)
│   ├── app/
│   │   ├── config.py       # env-based settings, no secrets committed
│   │   ├── database.py     # SQLAlchemy engine/session (Postgres; SQLite fallback)
│   │   ├── security.py     # bcrypt + JWT access (30 min) / refresh (30 d)
│   │   ├── deps.py         # get_current_user + scoped_query (user_id on every business query)
│   │   ├── models.py       # User, UserSave, SyncHistory, AuditLog
│   │   ├── game_save.py    # GameSave top-level shape validation (422 on bad shape)
│   │   ├── content.py      # bundled content.json loader + sha256
│   │   ├── main.py         # FastAPI entrypoint
│   │   └── routers/        # auth, health, sync, content, account
│   ├── content/content.json  # bundled v1 content, VERBATIM from
│   │                         # FortressLife/02_Source/.../assets/content/content.json
│   │                         # (14 tasks, 10 events, 6 levels, 12 achievements,
│   │                         #  47 knowledge, 7 exercises, 12 suggestion rules)
│   ├── scripts/seed_dev.py # dev-only test account
│   └── tests/              # pytest (auth, sync, content, account, migrations)
├── worker/                 # Phase 0 stub: starts, pings Redis, idles (no jobs yet)
└── infra/                  # Caddyfile (127.0.0.1:8080, plain HTTP) + local-up.sh
```

## Stack

FastAPI + PostgreSQL 16 + Redis 7 + Caddy, Docker Compose.
Python 3.12. Single-machine start; no cloud.

## Run locally (Docker — the supported path)

```bash
cp .env.example .env        # set JWT_SECRET (and Postgres password)
./infra/deploy/local-up.sh  # docker compose up --build -d (migrates, then serves)
curl http://127.0.0.1:8080/health
```

Seed a dev account (dev only, never production):

```bash
docker compose exec api python scripts/seed_dev.py
# dev@example.com / dev-password-123
```

## API (Phase 0)

| Method | Path | Auth | Notes |
|---|---|---|---|
| GET | `/health` | – | liveness + DB/Redis checks (`ok`/`degraded`/`error`) |
| POST | `/auth/register` | – | email + password (≥8 chars) → tokens, 409 on duplicate |
| POST | `/auth/login` | – | → access (30 min) + refresh (30 d) JWTs |
| POST | `/auth/refresh` | refresh JWT | rotates both tokens; access tokens rejected here |
| GET | `/auth/me` | access JWT | current user; 401 without/invalid token |
| GET | `/sync/status` | access JWT | has_save, server version, device, updated_at |
| GET | `/sync/pull` | access JWT | latest GameSave verbatim; 404 if never synced |
| POST | `/sync/push` | access JWT | upload full GameSave; see conflict rule below |
| GET | `/content/version` | access JWT | content version (1), sha256, byte size, counts |
| GET | `/content/bundle` | access JWT | the bundled content.json, verbatim |
| GET | `/me/export` | access JWT | full JSON export (account, save, sync history) |
| DELETE | `/me` | access JWT | delete account + all its data; needs `{"confirm": "<email>"}` |

## Sync / conflict rule

The GameSave is **one opaque JSON document per user**. The server
stores it verbatim and never interprets, normalises or "fixes" game
fields. Every user has a server-side integer `version`:

- No save yet = version 0. The first accepted push must carry
  `version: 0` and becomes version 1.
- Each accepted push must carry `version` equal to the current
  server version, and becomes version + 1.
- A push whose `version` is **behind** the server is a stale write:
  rejected with **409**, and the response body carries the current
  server copy (`server_version` + `server_save`) so the client can
  rebase and retry. The rejected attempt is recorded in
  `sync_history` as `stale_rejected`.
- A push whose `version` is **ahead** of the server is also
  rejected with 409 — the client is on a fork the server has never
  seen; overwriting would lose data.

This is last-write-wins **by version, not by wall clock**: a client
whose clock is wrong cannot win a conflict by lying about its time
(the app's own `ClockState` exists precisely because device clocks
get tampered with).

Shape validation runs **before** the version check: a document
that is not a GameSave (missing `schemaVersion`/`saveId`/
`createdAt`/`lastSavedAt`/`profile`/`clock`/`zones`/`wallet`/
`levels`, zones not exactly the six known zones, or any erosion
outside 0..100) is rejected with **422** and never overwrites a
good save. Documents larger than 8 MiB (the app's
`Balance.MAX_BACKUP_BYTES`) are rejected with **413**.

Curl example:

```bash
# register
curl -s -X POST http://127.0.0.1:8080/auth/register \
  -H 'Content-Type: application/json' \
  -d '{"email":"you@example.com","password":"a-strong-password-123"}'
# push a save (TOKEN from register/login, SAVE = GameSave JSON)
curl -s -X POST http://127.0.0.1:8080/sync/push \
  -H "Authorization: Bearer <access_token>" -H 'Content-Type: application/json' \
  -d "{\"version\":0,\"device_id\":\"pixel-8\",\"save\":$(cat save.json)}"
# pull it back
curl -s http://127.0.0.1:8080/sync/pull -H "Authorization: Bearer <access_token>"
```

## Tests

```bash
cd api
pip install -r requirements.txt
pytest -q        # auth + sync + content + account + migrations (SQLite scratch DB)
```

## Local verification without Docker

This sandbox has no Docker/Postgres/Redis, so the same checks were
run against SQLite instead — see "Verification" below. The code is
unchanged; only `DATABASE_URL` differs. Do not use SQLite in
production.

## Decisions / TODOs

- **GameSave is opaque in Phase 0.** It is not shredded into
  columns: the app owns the schema
  (`FortressLife/04_Docs/FortressLife_GameModels.kt`), and a sync
  service must store it faithfully, not re-implement game rules.
- **No fake game data.** No seed save exists; the only dev account
  comes from `scripts/seed_dev.py` and starts with no save.
- **No deployment.** Nothing in this repo touches Vultr or any
  cloud; Caddy is bound to `127.0.0.1:8080`, plain HTTP, local only.
- **No Android app changes.** The app's offline red line is
  untouched; client integration is a later phase.

## Verification (this environment, 2026-12-01, Phase 0)

- Docker is **not available** in this sandbox (`docker: command
  not found`; no podman/Postgres/Redis either), so `docker compose
  up` could **not** be run here. The Compose file is provided and
  is the supported path on a real machine.
- Fallback verification actually run (venv, SQLite):
  `pytest -q` — **24 passed** (7 auth + 9 sync + 3 content + 4
  account + 1 migrations); Alembic `upgrade head` /
  `downgrade base` / `upgrade head` creates all 4 tables and drops
  them cleanly; a live uvicorn server passed **13/13 checks**:
  register → push a real GameSave-shaped document (version 1) →
  pull it back verbatim → second push (version 2) → stale push
  rejected with 409 carrying the server copy → stored save
  untouched → content version/bundle match the repo's v1 →
  export → account delete → login then fails. Worker stub
  verified separately (starts, logs Redis unreachable, idles
  without crashing).
- Exact test count and live-check results are in the delivery
  report.

## Next: Phase 1 (not started)

Remote content authoring/versioning (beyond serving the bundled
v1), personalised suggestions, push notifications, and — the
prerequisite for all of it — a sync client in the Android app,
which requires a deliberate decision on the app's offline red line.

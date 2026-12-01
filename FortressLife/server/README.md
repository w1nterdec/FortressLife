# FortressLife — Backend Phase 1: remote content + personalised suggestions

Opt-in sync backend for the FortressLife Android app
(`FortressLife/02_Source/fortresslife`, Kotlin + Jetpack Compose).
Phase 0 built the foundation (accounts, versioned GameSave sync,
bundled content serving, data export / account deletion). Phase 1
adds two backend tracks: **remote content delivery** (versioned
content bundles, admin publish flow) and **personalised
suggestions** (deterministic rules over the user's own save data).
No push notifications yet — those are a later phase.

## Important: the app stays offline

The app's own design red line is **zero-network / zero-account**
(repo `README.md`, `FortressLife/02_Source/fortresslife/CLAUDE.md`):
no `INTERNET` permission, a `verifyOffline` build gate, and a
static-scan test. **Phases 0–1 do not modify the Android app at all**
and do not relax that gate. This server is a separate, opt-in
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
│   ├── alembic.ini / alembic/   # migrations (0001: users, user_saves, sync_history, audit_logs;
│   │                         #  0002: content_versions, suggestion_feedback + seed bundled v1)
│   ├── app/
│   │   ├── config.py       # env-based settings, no secrets committed
│   │   ├── database.py     # SQLAlchemy engine/session (Postgres; SQLite fallback)
│   │   ├── security.py     # bcrypt + JWT access (30 min) / refresh (30 d)
│   │   ├── deps.py         # get_current_user + scoped_query (user_id on every business query)
│   │   │                   # + require_admin (email listed in ADMIN_EMAILS)
│   │   ├── models.py       # User, UserSave, SyncHistory, AuditLog,
│   │   │                   # ContentVersion, SuggestionFeedback
│   │   ├── game_save.py    # GameSave top-level shape validation (422 on bad shape)
│   │   ├── content.py      # bundled content.json loader + sha256
│   │   ├── content_validation.py  # content bundle schema validation (422 + error list)
│   │   ├── content_store.py     # content_versions store: seed v1, publish, fetch
│   │   ├── suggestions.py  # personalised suggestion engine (pure, deterministic)
│   │   ├── main.py         # FastAPI entrypoint
│   │   └── routers/        # auth, health, sync, content, suggestions, account
│   ├── content/content.json  # bundled v1 content, VERBATIM from
│   │                         # FortressLife/02_Source/.../assets/content/content.json
│   │                         # (14 tasks, 10 events, 6 levels, 12 achievements,
│   │                         #  47 knowledge, 7 exercises, 12 suggestion rules)
│   ├── scripts/seed_dev.py # dev-only test account
│   └── tests/              # pytest (auth, sync, content, account, migrations,
│                           # content_phase1, suggestions)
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

## API (Phase 0 + Phase 1)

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
| GET | `/content/version` | access JWT | latest PUBLISHED content version, sha256, byte size, counts |
| GET | `/content/bundle` | access JWT | latest published bundle, verbatim |
| GET | `/content/bundle?version=N` | access JWT | one specific published version; 404 if unpublished/missing |
| POST | `/content/publish` | admin JWT | publish a new bundle version; see below |
| GET | `/suggestions` | access JWT | up to 5 personalised suggestions; 404 if no save yet |
| POST | `/suggestions/feedback` | access JWT | record acted / dismissed for a suggestion |
| GET | `/me/export` | access JWT | full JSON export (account, save, sync history, suggestion feedback) |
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

## Remote content delivery (Phase 1)

Content bundles live in the `content_versions` table, one row per
version, **append-only**. Version 1 is the app's bundled
content.json, seeded verbatim from `api/content/content.json`
(migration 0002 seeds it on the Postgres path; the API also seeds
lazily on first use, so a scratch DB gets the same v1). Publishing
never overwrites a published version: every publish creates a new
row with the next integer version, and old versions stay fetchable
via `GET /content/bundle?version=N`.

### Publishing

Admin = an account whose email is listed in the `ADMIN_EMAILS`
environment variable (comma-separated, set in `.env`). There is no
separate admin role and no API key; empty `ADMIN_EMAILS` means
nobody can publish. Non-admin accounts get **403**.

```bash
# ADMIN_EMAILS=owner@example.com in .env; ADMIN_TOKEN = that account's access JWT
curl -s -X POST http://127.0.0.1:8080/content/publish \
  -H "Authorization: Bearer <ADMIN_TOKEN>" -H 'Content-Type: application/json' \
  -d '{"bundle": {...full content JSON...}, "changelog": "v2: add one scenario event"}'
# -> 201 {"version": 2, "sha256": "...", "bytes": ..., "counts": {...}, "published": true, ...}
```

The server assigns the version number (max + 1) and stamps it into
the stored bundle, so the served bundle's `version` field always
matches its row. The bundle's own `version` field is ignored for
numbering.

### Bundle validation (422 with an error list)

A submitted bundle must match the v1 schema: the same top-level
keys (`version`, `tasks`, `events`, `levels`, `achievements`,
`knowledge`, `exercises`, `suggestionRules`), every collection
entry present with its required fields, ids unique within each
collection, task `erosionMilli` within ±100_000 (the full 0..100
scale in milli units), event option deltas within −100..100,
`minGapDays >= 0`. Two v1 facts the validator knows: `MEDICAL` /
`KEEP` suggestion rules (e.g. `rule.medical.referral`,
`rule.keep.rhythm`) legitimately carry no metric/threshold/score
fields — only `STANDARD` rules must have them. A rejected publish
returns **422** with `{"detail": {"errors": [...]}}` and publishes
nothing.

### No published v2 yet

This phase ships **no published v2**: the latest published version
in production stays v1. The publish flow is demonstrated in tests
(`tests/test_content_phase1.py`) with a minimal valid bundle (v1
plus one extra scenario event). Publishing real v2 content is the
owner's call — write the bundle, publish it as an admin, and the
clients that check `/content/version` will see the bump.

## Personalised suggestions (Phase 1)

`GET /suggestions` returns up to 5 suggestions built by
`app/suggestions.py` — a pure, deterministic function over the
user's **latest GameSave + their sync history**. No LLM, no
external API calls. Each suggestion carries `id`, `zone`,
`headline`, `reason` (with the actual personal numbers), `action`,
`confidence` (`low`/`medium`/`high`) and `source`
(`personal_baseline` or `generic_fallback`).

### How the personal baseline works

- **Window:** the last 14 days present in the save's
  `dailyRecords` (by `logicalDate`, most recent first). Only days
  that actually exist in the save count; missing days are never
  treated as zero-activity days.
- **Per-zone baseline:** a zone's baseline-task completion rate
  over the window (fraction of recorded days on which at least one
  `BASELINE` item in that zone was done), plus the trend — recent
  7 days vs the 7 before them (e.g. sleep 0% recently vs 57%
  before = falling).
- **Strength** also counts the user's own `training` records inside
  the window; **mind** also uses their own mean energy / stress
  scores (1..5).
- **Red zones first:** erosion ≥ 80 gets a safety suggestion
  before anything else. It states plainly that check-ins cannot
  lower erosion during the red hold and points at medical
  follow-up (72h hold + medical confirmation), instead of telling
  the user to grind more check-ins.
- **Confidence:** `high` with a full 14 days of history, `medium`
  with 7–13 days.
- **Nothing to fix:** when every metric looks fine the engine
  returns one maintenance suggestion with the numbers, instead of
  inventing a problem.

### The honest fallback

With **fewer than 7 days** of history the engine does not pretend
to personalise: it returns up to 3 generic suggestions taken
verbatim from the bundled content's own `suggestionRules`, with
`source="generic_fallback"`, `confidence="low"`, and a reason that
says exactly how many days of history exist. If the user has **no
save at all**, `GET /suggestions` returns **404** — the server
never invents a profile.

### Feedback

`POST /suggestions/feedback` records `{"suggestion_id", "zone",
"outcome": "acted" | "dismissed", "note"?}` in the
`suggestion_feedback` table (one row per reaction, no fake rows
ever seeded). It exists so the engine can be tuned later from
which suggestions get acted on vs dismissed. Feedback is included
in `/me/export` and deleted with the account.

### Limits (read before trusting it)

- The engine only sees what the app syncs: completion rates are
  computed from check-in records, not from measured sleep hours or
  real training volume — the save has no sleep-hours field.
- Baselines need history: under 7 days everything is generic, and
  under 14 days confidence is capped at `medium`.
- Rules are fixed and deterministic; they do not learn from
  feedback yet (the feedback table is the data that would feed
  that, in a later phase).
- Suggestions are advisory text, never game-state changes: nothing
  here writes to the save, lowers erosion, or touches the app.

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

## Verification (this environment, 2026-12-01, Phase 1)

- Docker is **not available** in this sandbox (`docker: command
  not found`; no podman/Postgres/Redis either), so `docker compose
  up` could **not** be run here. The Compose file is provided and
  is the supported path on a real machine.
- Fallback verification actually run (venv, SQLite):
  `pytest -q` — **48 passed** (7 auth + 9 sync + 3 content +
  4 account + 1 migrations + 7 content_phase1 + 17 suggestions);
  Alembic `upgrade head` / `downgrade base` / `upgrade head`
  creates all 6 tables, seeds the bundled v1 verbatim (sha256
  matches the file byte-for-byte, and the file matches the repo's
  bundled content.json on GitHub), and drops them cleanly; a live
  uvicorn server passed **20/20 checks**: register user + admin →
  content version/bundle match the repo's v1 → suggestions 404
  with no save → push a real GameSave-shaped document with 14 days
  of history → personalised suggestions with real numbers
  (red-zone suggestion first citing 85/100, sleep suggestion
  quoting "4 天 … 29%" with the recent-vs-earlier trend) →
  feedback recorded and visible in export → non-admin publish 403
  → bad bundle 422 with an error list → admin publish of a test
  bundle bumps the version to 2 (11 events) → v1 still fetchable
  and unchanged → missing version 404 → export → account delete →
  login then fails. Worker stub unchanged from Phase 0.
- Exact test count and live-check results are in the delivery
  report.

## Next: Phase 2 (not started)

Push notifications, feedback-driven tuning of the suggestion
engine, and — the prerequisite for all of it — a sync client in
the Android app, which requires a deliberate decision on the
app's offline red line.

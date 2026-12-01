# FortressLife — Backend Phase 2: server-authoritative game engine

Opt-in sync backend for the FortressLife Android app
(`FortressLife/02_Source/fortresslife`, Kotlin + Jetpack Compose).
Phase 0 built the foundation (accounts, versioned GameSave sync,
bundled content serving, data export / account deletion). Phase 1
adds two backend tracks: **remote content delivery** (versioned
content bundles, admin publish flow) and **personalised
suggestions** (deterministic rules over the user's own save data).
Phase 2 moves the game's core rules server-side: **a
server-authoritative game engine** (task completion, event
resolution, daily settlement, levels, economy ledger,
achievements) computed from the published content and the user's
latest save, with the server clock as the only trusted time.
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
│   │                         #  0002: content_versions, suggestion_feedback + seed bundled v1;
│   │                         #  0003: game_events)
│   ├── app/
│   │   ├── config.py       # env-based settings, no secrets committed
│   │   ├── database.py     # SQLAlchemy engine/session (Postgres; SQLite fallback)
│   │   ├── security.py     # bcrypt + JWT access (30 min) / refresh (30 d)
│   │   ├── deps.py         # get_current_user + scoped_query (user_id on every business query)
│   │   │                   # + require_admin (email listed in ADMIN_EMAILS)
│   │   ├── models.py       # User, UserSave, SyncHistory, AuditLog,
│   │   │                   # ContentVersion, SuggestionFeedback, GameEvent
│   │   ├── game_save.py    # GameSave top-level shape validation (422 on bad shape)
│   │   ├── content.py      # bundled content.json loader + sha256
│   │   ├── content_validation.py  # content bundle schema validation (422 + error list)
│   │   ├── content_store.py     # content_versions store: seed v1, publish, fetch
│   │   ├── suggestions.py  # personalised suggestion engine (pure, deterministic)
│   │   ├── game_engine.py  # server-authoritative game engine (pure, deterministic)
│   │   ├── main.py         # FastAPI entrypoint
│   │   └── routers/        # auth, health, sync, content, suggestions, account, game
│   ├── content/content.json  # bundled v1 content, VERBATIM from
│   │                         # FortressLife/02_Source/.../assets/content/content.json
│   │                         # (14 tasks, 10 events, 6 levels, 12 achievements,
│   │                         #  47 knowledge, 7 exercises, 12 suggestion rules)
│   ├── scripts/seed_dev.py # dev-only test account
│   └── tests/              # pytest (auth, sync, content, account, migrations,
│                           # content_phase1, suggestions, game_engine, game_api)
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

## API (Phase 0 + Phase 1 + Phase 2)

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
| POST | `/game/task/complete` | access JWT | complete one task (today only); see engine rules below |
| POST | `/game/event/resolve` | access JWT | resolve one scenario event choice |
| POST | `/game/daily/settle` | access JWT | daily erosion settlement; idempotent per logical date |
| GET | `/game/state` | access JWT | derived game state (read-only) |
| GET | `/game/ledger` | access JWT | stone / erosion audit trail (newest first) |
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

## Server-authoritative game engine (Phase 2)

`app/game_engine.py` is pure and deterministic: it takes a
GameSave dict + the latest **published** content bundle + an
explicit server `now`, and returns a mutated save copy + a result
with a human-readable `explanation` of why every number changed.
All numbers come from the published content (task `erosionMilli`
/ `stones`, event option `deltas`, `minGapDays`) and the app's own
`Balance` constants (`GameModels.kt`); nothing is invented. The
endpoints in `app/routers/game.py` run the engine on the user's
latest synced save and write it back through the same versioned
path as `/sync/push` (version +1, optimistic concurrency, stale
write → 409 with the server copy). Every action writes one row to
the `game_events` table (migration `0003`) with the full result
payload — that is the stone/erosion audit trail behind
`GET /game/ledger`, and it is also what makes daily settlement
idempotent (a repeat replays the stored payload).

### Rules enforced server-side

- **Erosion math:** 0..100 per zone with a 0..999
  `fractionCarry` for sub-point changes (task −3000 milli = −3;
  emergency drift +30 milli = +0.03). Clamped at 0 and 100.
  Zone state uses the app's hysteresis: YELLOW at ≥ 40, RED at
  ≥ 80, back to GREEN only below 35.
- **Task completion** (`POST /game/task/complete`, today only —
  the logical date must equal the server logical date, UTC 04:00
  cut; backfilling old days is rejected): validates the task
  exists in the published content, rejects a second completion
  of the same task on the same day (409), awards the content's
  `stones` (3 baseline / 5 advanced) subject to the 40/day cap,
  records the check-in in the day's `DailyTaskRecord`, and bumps
  the save version. BASELINE tasks are always allowed; ADVANCED
  tasks need the zone's level unlocked (not LOCKED) — skipped
  entirely for saves that carry no level state.
- **Red rules** (from `ZoneStateMachine` / `DeltaSource`): while
  a zone is red, task reductions are 0 and event-choice negative
  deltas are zeroed; settlement charges still apply (they are
  penalties). Any unacknowledged red zone locks ALL task
  check-ins (409 `tasks_locked`) until the user reads the medical
  guidance. A red zone clears only when 72h have passed since it
  triggered AND medical follow-up is confirmed — then erosion
  clamps to 79. Check-ins are never a way out of red.
- **Event resolution** (`POST /game/event/resolve`): the option
  must exist; enforces the template's `minGapDays`, a global 8h
  minimum gap between any two events, and at most 2 events per
  logical day (409 on violation). Applies the option's deltas
  per zone (with the red rule above) and records an `EventRecord`.
- **Daily settlement** (`POST /game/daily/settle`): charges
  missed BASELINE tasks +3 per zone per day (capped at 3), plus
  +0.3/zone emergency drift (shared period cap +6). Done tasks
  are NOT re-charged — their reductions were already applied at
  completion time (or by the client before sync) and the day
  record carries them as evidence. Marks the day settled,
  updates the level tally, and re-evaluates pass/fail/grace.
  Repeating the same date returns the stored result with
  `already_settled: true` and no version bump.
- **Levels:** 14-day windows, pass at 80% attainment over the
  window's daily tallies, 7 grace days to recover, then
  `FAILED_RETRYABLE`. Passing level 6 enters the MAINTENANCE era.
- **Economy:** stones live in the wallet (`stones`,
  `lifetimeEarned`, `spent`); every stone change is a ledger row
  with a reason. There is no spend endpoint yet — `spent` stays 0.
- **Achievements:** all 12 are evaluated from the save data
  only (first task, 7-day comeback, emergency use, red cleared,
  sharp-pain record, first review, one-suggestion report, 10
  weeks recorded, training-volume PR, 5 stories, maintenance era,
  extra skin). `GET /game/state` lists already-unlocked ones plus
  `would_unlock` (computed, not persisted); actions persist
  unlocks. Nothing is granted without evidence in the data.
- **Anti-cheat (honest limits):** server time is authoritative
  for settlement dates and the logical-day cut; device time is
  never trusted for progression; every action is logged with the
  server timestamp and device id. But the client still holds the
  save locally and can keep playing offline — full server
  authority only applies once the in-app sync client routes
  completions through these endpoints (a later, owner-decided
  step). Until then these endpoints are the authority for any
  save that flows through them.

### Examples

```bash
# complete today's sleep baseline (TOKEN = access JWT)
curl -s -X POST http://127.0.0.1:8080/game/task/complete \
  -H "Authorization: Bearer <TOKEN>" -H 'Content-Type: application/json' \
  -d '{"task_id":"baseline.sleep.lights_out"}'
# -> {"version": 2, "erosion": {"before": 10, "after": 7, "delta": -3, ...},
#     "stones_awarded": 3, "explanation": [...], ...}
# settle today (idempotent — repeat returns already_settled: true)
curl -s -X POST http://127.0.0.1:8080/game/daily/settle \
  -H "Authorization: Bearer <TOKEN>" -H 'Content-Type: application/json' -d '{}'
# derived state + ledger
curl -s http://127.0.0.1:8080/game/state -H "Authorization: Bearer <TOKEN>"
curl -s "http://127.0.0.1:8080/game/ledger?limit=50" -H "Authorization: Bearer <TOKEN>"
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

## Verification (this environment, 2026-12-01, Phase 2)

- Docker is **not available** in this sandbox (`docker: command
  not found`; no podman/Postgres/Redis either), so `docker compose
  up` could **not** be run here. The Compose file is provided and
  is the supported path on a real machine.
- Fallback verification actually run (venv, SQLite):
  `pytest -q` — **90 passed** (7 auth + 9 sync + 3 content +
  4 account + 1 migrations + 7 content_phase1 + 17 suggestions +
  32 game engine + 10 game API); Alembic `upgrade head` /
  `downgrade base` / `upgrade head` creates all 7 tables
  (including `game_events`), seeds the bundled v1 verbatim, and
  drops them cleanly; a live uvicorn server passed **22/22
  checks**: register → game state 404 with no save → push a
  GameSave with level state → state shows level 1 + 14 tasks →
  complete sleep baseline (erosion 10 → 7, +3 stones, FIRST_TASK
  unlocked, version 2) → double completion 409 → advanced task
  in locked level 409 → stale base_version 409 → resolve
  exam_night/sleep (sleep 7 → 5) → same event again 409
  (minGapDays) → settle today (sleep not charged, strength 10 →
  13) → repeat settle is a no-op (version unchanged, no double
  charge) → state + ledger show 3 events → export includes game
  events → account delete → login then fails.
- Exact test count and live-check results are in the delivery
  report.

## Next (not started)

Push notifications, feedback-driven tuning of the suggestion
engine, and — the prerequisite for all of it — a sync client in
the Android app (INTERNET permission, a sync client that routes
check-ins through `/game/*`, a login screen), which requires a
deliberate decision on the app's offline red line.

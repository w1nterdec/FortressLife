# FortressLife — Backend (finished: Phases 0–3)

Opt-in sync + game backend for the FortressLife Android app
(`FortressLife/02_Source/fortresslife`, Kotlin + Jetpack Compose).
The backend is **finished** as a server: accounts, versioned
GameSave sync, remote content delivery (v1 → v2 published),
personalised suggestions, a server-authoritative game engine,
push notifications (server side), backup/restore, auth rate
limiting, and a Grove-style forest state. What is **not** done —
deliberately, by the owner's decision — is wiring the Android app
to it: the app is still offline, and the in-app sync client +
real deployment are the two remaining owner-decided steps (see
"What's left" at the end).

## Direction: health first, gentle like Finch / Forest

The owner decided the product direction on 2026-12-01: FortressLife
is a check-in record app today, not a game yet. The refactor moves
it toward a game **without forgetting it is a health app**. The
reference points are Finch (a pet you care for, never punished)
and Forest (one visible living thing), not Habitica's harsh RPG:
one visible forest, gentle copy, no shaming, no streak threats,
no perfectionism achievements (the app's own red line already
forbids STREAK / PERFECT / ZERO_EROSION achievements). The
six zones map to six trees — see "Grove forest state" below.

## Important: the app stays offline (for now)

The app's own design red line is **zero-network / zero-account**
(repo `README.md`, `FortressLife/02_Source/fortresslife/CLAUDE.md`):
no `INTERNET` permission, a `verifyOffline` build gate, and a
static-scan test. **Phases 0–3 do not modify the Android app at
all** and do not relax that gate. This server is a separate, opt-in
backend that a future app version *may* talk to. Wiring a sync
client into the app (INTERNET permission, a sync client, a login
screen) is a later phase and a deliberate product decision by the
owner, not something any backend phase does quietly.

## Layout

```
FortressLife/server/
├── .env.example            # copy to .env, fill in secrets
├── docker-compose.yml      # postgres + redis + api + worker + caddy
├── README.md               # this file
├── api/                    # FastAPI app
│   ├── Dockerfile
│   ├── alembic.ini / alembic/   # migrations:
│   │                         #  0001: users, user_saves, sync_history, audit_logs
│   │                         #  0002: content_versions, suggestion_feedback + seed v1
│   │                         #  0003: game_events
│   │                         #  0004: notification_devices/settings/outbox + seed v2
│   ├── app/
│   │   ├── config.py       # env-based settings, no secrets committed
│   │   ├── database.py     # SQLAlchemy engine/session (Postgres; SQLite fallback)
│   │   ├── security.py     # bcrypt + JWT access (30 min) / refresh (30 d)
│   │   ├── deps.py         # get_current_user + scoped_query (user_id on every
│   │   │                   # business query) + require_admin (ADMIN_EMAILS)
│   │   ├── models.py       # User, UserSave, SyncHistory, AuditLog,
│   │   │                   # ContentVersion, SuggestionFeedback, GameEvent,
│   │   │                   # NotificationDevice/Setting/Outbox
│   │   ├── game_save.py    # GameSave top-level shape validation (422 on bad shape)
│   │   ├── content.py      # bundled content.json (v1) + content_v2.json (v2) loaders
│   │   ├── content_validation.py  # content bundle schema validation (422 + error list)
│   │   ├── content_store.py     # content_versions store: seed v1+v2, publish, fetch
│   │   ├── suggestions.py  # personalised suggestion engine (pure, deterministic)
│   │   ├── game_engine.py  # server-authoritative game engine (pure, deterministic)
│   │   ├── grove.py        # Grove forest derivation: one tree per zone (pure)
│   │   ├── notifications.py  # notification decision + provider interface (pure)
│   │   ├── rate_limit.py   # per-IP auth rate limiting (in-memory)
│   │   ├── logging_config.py  # structured JSON logging (one object per line)
│   │   ├── main.py         # FastAPI entrypoint (version 0.4.0)
│   │   └── routers/        # auth, health, sync, content, suggestions,
│   │                       # account, game, notifications
│   ├── content/
│   │   ├── content.json    # bundled v1, VERBATIM from the Android app's
│   │   │                   # assets/content/content.json (14 tasks, 10 events,
│   │   │                   # 6 levels, 12 achievements, 47 knowledge,
│   │   │                   # 7 exercises, 12 suggestion rules)
│   │   └── content_v2.json # published v2 (18 tasks, 16 events, 53 knowledge;
│   │                       # built by scripts/build_content_v2.py, see below)
│   ├── scripts/
│   │   ├── seed_dev.py        # dev-only test account
│   │   └── build_content_v2.py  # builds content_v2.json from v1 + additions,
│   │                       # validates it, refuses to touch any v1 item
│   └── tests/              # pytest (auth, sync, content, account, migrations,
│                           # content_phase1, suggestions, game_engine, game_api,
│                           # grove, notifications, phase3)
├── worker/                 # notification scheduler: every 15 min, decides
│   │                       # due notifications for every user with a save
│   └── main.py
└── infra/
    ├── caddy/Caddyfile     # 127.0.0.1:8080 plain HTTP locally; production
    │                       # block is commented in the file (see Deployment)
    ├── deploy/local-up.sh  # docker compose up --build -d (local only)
    ├── backup.sh           # machine backup: DB dump + content + manifest
    └── restore.sh          # restore drill (overwrites live data — see below)
```

## Stack

FastAPI + PostgreSQL 16 + Redis 7 + Caddy, Docker Compose.
Python 3.12. Single-machine start; no cloud.

## Run locally (Docker — the supported path)

```bash
cp .env.example .env        # set JWT_SECRET (and Postgres password)
./infra/deploy/local-up.sh  # docker compose up --build -d (migrates, then serves)
curl http://127.0.0.1:8080/api/health
```

Seed a dev account (dev only, never production):

```bash
docker compose exec api python scripts/seed_dev.py
# dev@example.com / dev-password-123
```

## API — all endpoints

All endpoints except `/health` and `/` require a JWT access token
(`Authorization: Bearer <token>`), and every business query is
scoped by `user_id`. Auth endpoints are rate-limited per IP (see
"Rate limiting").

| Method | Path | Auth | Notes |
|---|---|---|---|
| GET | `/health` | – | liveness + DB/Redis/content/backup checks (see below) |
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
| GET | `/game/state` | access JWT | derived game state, including the `grove` forest |
| GET | `/game/ledger` | access JWT | stone / erosion audit trail (newest first) |
| POST | `/notifications/register-device` | access JWT | register a push device (token hashed, never stored) |
| GET | `/notifications/settings` | access JWT | notification preferences |
| PATCH | `/notifications/settings` | access JWT | opt in/out per type, change timezone |
| GET | `/notifications/outbox` | access JWT | what was queued/sent for this user |
| POST | `/notifications/run-due` | access JWT | compute what is due now and queue it |
| GET | `/me/export` | access JWT | full JSON export (account, save, sync history, suggestion feedback, game events) |
| GET | `/me/backup` | access JWT | export + notification devices/settings/outbox |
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

### Base path: two valid local URLs

Every API example below uses one of two equivalent paths:

- **Same-origin (recommended, Caddy on `127.0.0.1:8080`)**: `http://127.0.0.1:8080/api/<path>`.
  Caddy strips the `/api` prefix before proxying to `api:8000`, so the API itself
  still sees `/<path>`. This is what `server/web/` uses in production and needs no CORS.
- **Cross-port direct (dev only, uvicorn on `127.0.0.1:8000`)**: `http://127.0.0.1:8000/<path>`.
  Use this only for local development from a static page served on another port;
  it needs `CORS_ORIGINS` (see `.env.example`).

Both forms reach the same router — there is no `/api` prefix inside FastAPI.

Curl example:

```bash
# register
curl -s -X POST http://127.0.0.1:8080/api/auth/register \
  -H 'Content-Type: application/json' \
  -d '{"email":"you@example.com","password":"a-strong-password-123"}'
# push a save (TOKEN from register/login, SAVE = GameSave JSON)
curl -s -X POST http://127.0.0.1:8080/api/sync/push \
  -H "Authorization: Bearer <access_token>" -H 'Content-Type: application/json' \
  -d "{\"version\":0,\"device_id\":\"pixel-8\",\"save\":$(cat save.json)}"
# pull it back
curl -s http://127.0.0.1:8080/api/sync/pull -H "Authorization: Bearer <access_token>"
```

## Remote content delivery (Phases 1 + 3)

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
curl -s -X POST http://127.0.0.1:8080/api/content/publish \
  -H "Authorization: Bearer <ADMIN_TOKEN>" -H 'Content-Type: application/json' \
  -d '{"bundle": {...full content JSON...}, "changelog": "v3: ..."}'
# -> 201 {"version": 3, "sha256": "...", "bytes": ..., "counts": {...}, "published": true, ...}
```

The server assigns the version number (max + 1) and stamps it into
the stored bundle, so the served bundle's `version` field always
matches its row. The bundle's own `version` field is ignored for
numbering. A subtle rule, fixed in Phase 3: `publish_bundle`
seeds v1 **and** the published v2 before numbering, so a publish
on a fresh database can never steal version 2 — version numbers
do not depend on which endpoint was called first.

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

### Content v2 — published (Phase 3)

The latest published version is **v2**. It was built by
`scripts/build_content_v2.py` from the bundled v1 **verbatim** —
the script asserts every v1 entry is present unchanged — plus:

- **6 new scenario events, one per zone** (each 3 options, deltas
  in the same ranges as v1, `minGapDays` 3–6):
  `event.sleepless_night` (sleep — lying awake at 2am),
  `event.gym_crowded` (strength — the squat rack is taken),
  `event.milk_tea` (nutrition — second cup half price),
  `event.no_shade` (surface — strong sun, no umbrella),
  `event.group_chat` (mind — 99+ unread messages),
  `event.long_train` (posture — five hours on a high-speed train).
- **4 new ADVANCED tasks**, one each for the four zones that had
  only one advanced task in v1 (nutrition, surface, posture, mind;
  strength and sleep already had two):
  `advanced.nutrition.protein_breakfast`,
  `advanced.surface.moisturize`,
  `advanced.posture.desk_setup`, `advanced.mind.journal`
  (all −2000 milli, 5 stones, like the other advanced tasks).
- **6 new knowledge entries**: 2 MYTH (`myth.protein_kidney`,
  `myth.sunscreen_indoors`), 2 REDLINE
  (`redline.alcohol_sleep`, `redline.painkiller_train`),
  2 MEDICAL (`medical.sleep_apnea`, `medical.back_pain_redflag`).

Counts: v1 = 14 tasks / 10 events / 6 levels / 12 achievements /
47 knowledge / 7 exercises / 12 suggestion rules.
**v2 = 18 tasks / 16 events / 6 levels / 12 achievements /
53 knowledge / 7 exercises / 12 suggestion rules.**
v1 stays fetchable verbatim via `GET /content/bundle?version=1`.
The v2 changelog is stored on the row:
"v2: +6 scenario events (one per zone), +4 advanced tasks
(nutrition/surface/posture/mind), +6 knowledge entries (2 MYTH,
2 REDLINE, 2 MEDICAL); no v1 item changed or removed".

To build a v3 later: edit `scripts/build_content_v2.py`'s pattern
(or write a new bundle by hand), validate it with the Phase 1
validator, and publish it as an admin. Never edit a published row.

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
never seeded). It exists so the engine can be tuned later from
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
- **Task completion** (`POST /game/task/complete`, today only — the
  logical date must equal the server logical date, UTC 04:00 cut;
  backfilling old days is rejected): validates the task exists in
  the published content, rejects a second completion of the same
  task on the same day (409), awards the content's `stones`
  (3 baseline / 5 advanced) subject to the 40/day cap, records the
  check-in in the day's `DailyTaskRecord`, and bumps the save
  version. BASELINE tasks are always allowed; ADVANCED tasks need
  the zone's level unlocked (not LOCKED) — skipped entirely for
  saves that carry no level state.
- **Red rules** (from `ZoneStateMachine` / `DeltaSource`): while a
  zone is red, task reductions are 0 and event-choice negative
  deltas are zeroed; settlement charges still apply (they are
  penalties). Any unacknowledged red zone locks ALL task check-ins
  (409 `tasks_locked`) until the user reads the medical guidance.
  A red zone clears only when 72h have passed since it triggered
  AND medical follow-up is confirmed — then erosion clamps to 79.
  Check-ins are never a way out of red.
- **Event resolution** (`POST /game/event/resolve`): the option
  must exist; enforces the template's `minGapDays`, a global 8h
  minimum gap between any two events, and at most 2 events per
  logical day (409 on violation). Applies the option's deltas per
  zone (with the red rule above) and records an `EventRecord`.
- **Daily settlement** (`POST /game/daily/settle`): charges missed
  BASELINE tasks +3 per zone per day (capped at 3), plus +0.3/zone
  emergency drift (shared period cap +6). Done tasks are NOT
  re-charged — their reductions were already applied at completion
  time (or by the client before sync) and the day record carries
  them as evidence. Marks the day settled, updates the level tally,
  and re-evaluates pass/fail/grace. Repeating the same date returns
  the stored result with `already_settled: true` and no version bump.
- **Levels:** 14-day windows, pass at 80% attainment over the
  window's daily tallies, 7 grace days to recover, then
  `FAILED_RETRYABLE`. Passing level 6 enters the MAINTENANCE era.
- **Economy:** stones live in the wallet (`stones`,
  `lifetimeEarned`, `spent`); every stone change is a ledger row
  with a reason. There is no spend endpoint yet — `spent` stays 0.
- **Achievements:** all 12 are evaluated from the save data only
  (first task, 7-day comeback, emergency use, red cleared,
  sharp-pain record, first review, one-suggestion report, 10 weeks
  recorded, training-volume PR, 5 stories, maintenance era, extra
  skin). `GET /game/state` lists already-unlocked ones plus
  `would_unlock` (computed, not persisted); actions persist
  unlocks. Nothing is granted without evidence in the data.
- **Anti-cheat (honest limits):** server time is authoritative for
  settlement dates and the logical-day cut; device time is never
  trusted for progression; every action is logged with the server
  timestamp and device id. But the client still holds the save
  locally and can keep playing offline — full server authority
  only applies once the in-app sync client routes completions
  through these endpoints (a later, owner-decided step). Until then
  these endpoints are the authority for any save that flows
  through them.

### Examples

```bash
# complete today's sleep baseline (TOKEN = access JWT)
curl -s -X POST http://127.0.0.1:8080/api/game/task/complete \
  -H "Authorization: Bearer <TOKEN>" -H 'Content-Type: application/json' \
  -d '{"task_id":"baseline.sleep.lights_out"}'
# -> {"version": 2, "erosion": {"before": 10, "after": 7, "delta": -3, ...},
#     "stones_awarded": 3, "explanation": [...], ...}
# settle today (idempotent — repeat returns already_settled: true)
curl -s -X POST http://127.0.0.1:8080/api/game/daily/settle \
  -H "Authorization: Bearer <TOKEN>" -H 'Content-Type: application/json' -d '{}'
# derived state + ledger (+ the Grove forest, see below)
curl -s http://127.0.0.1:8080/api/game/state -H "Authorization: Bearer <TOKEN>"
curl -s "http://127.0.0.1:8080/api/game/ledger?limit=50" -H "Authorization: Bearer <TOKEN>"
```

## Grove forest state (Phase 3)

`GET /game/state` carries a `grove` object: one tree per zone,
derived purely from the latest save + the published content
(`app/grove.py`). No new storage, no new writes — the client
draws the forest from this; the server only computes it.

- **health** = 100 − erosion (erosion is 0..100 per zone).
- **streak_days** = consecutive calendar days ending on the latest
  recorded day on which the zone's BASELINE task was done. A
  missing day breaks the streak; days with no record at all count
  as not done. Streaks come from `dailyRecords`, never invented.
- **last_tended** = the latest logical date on which the zone's
  BASELINE task was done, or `null` if never.
- **stage**, one of five:
  - `withered`: erosion ≥ 80 (the app's RED threshold);
  - `flourishing`: erosion ≤ 20 and streak ≥ 7;
  - `growing`: erosion ≤ 40 and streak ≥ 3;
  - `sapling`: erosion ≤ 60 and streak ≥ 1;
  - `seedling`: everything else (new, neglected, or recovering).

The tone follows the Finch/Forest direction: a tree never "dies"
as a punishment — `withered` means "needs care", and the very next
tended day starts it growing again. There is no PERFECT/STREAK
achievement anywhere in this mapping (the app's own red line
forbids perfectionism achievements). The `grove.summary` reports
how many trees are flourishing / withered and the average health.

## Push notifications (Phase 3)

The server **decides** what is due and **queues** it; it does not
talk to FCM/APNs directly. Delivery goes through a provider
interface (`app/notifications.py`), and the only provider shipped
is a **log provider**: it records what WOULD be sent (title, body,
device hash) in the structured JSON logs and marks the row `sent`.
A real FCM provider is a later, owner-decided step and needs a
real service-account key — none is committed here. The scheduler
(`worker/main.py`, every 15 minutes) and the manual endpoint
(`POST /notifications/run-due`) share the same decision function,
so the worker and the API can never disagree.

### Policy (enforced in `decide_due`, not configurable by clients)

- At most **2 notifications per user per day**.
- **Quiet hours 23:00–07:00** in the user's own timezone
  (default Asia/Shanghai) — nothing is due then.
- Per-type opt-out in notification settings is always respected;
  disabling notifications entirely stops everything.
- Copy is gentle: a red zone is "needs care", a comeback is "the
  fortress is still here, the light is still on" — never guilt,
  never "you failed", never a streak threat.

### Types, in priority order

1. `red_zone` — any zone at erosion ≥ 80.
2. `level_up` — a level entry whose `passedAt` is within the last 24h.
3. `comeback` — the save has dailyRecords, but none in the last
   7 days. (No history at all → no comeback; the server never
   invents a relationship.)
4. `reminder` — it is 18:00 or later (user-local) and today's
   BASELINE tasks are not all done yet.

### Device tokens (privacy)

`POST /notifications/register-device` takes a device token and
stores **only its SHA-256 hash (for dedup) and its last 4
characters** (so the user can tell devices apart). The full token
is never stored — a leaked database cannot yield a usable token.
That is stronger than "encrypted at rest", and it is why no
encryption key exists for tokens.

### Endpoints

```bash
curl -s -X POST http://127.0.0.1:8080/api/notifications/register-device \
  -H "Authorization: Bearer <TOKEN>" -H 'Content-Type: application/json' \
  -d '{"device_token":"<fcm-or-apns-token>","platform":"android"}'
# -> 201 {"id": "...", "platform": "android", "token_last4": "9876", ...}
curl -s http://127.0.0.1:8080/api/notifications/settings -H "Authorization: Bearer <TOKEN>"
curl -s -X PATCH http://127.0.0.1:8080/api/notifications/settings \
  -H "Authorization: Bearer <TOKEN>" -H 'Content-Type: application/json' \
  -d '{"disabled_types":["reminder"]}'
curl -s http://127.0.0.1:8080/api/notifications/outbox -H "Authorization: Bearer <TOKEN>"
curl -s -X POST http://127.0.0.1:8080/api/notifications/run-due \
  -H "Authorization: Bearer <TOKEN>" -H 'Content-Type: application/json' -d '{}'
```

## Backup & restore (Phase 3)

Two levels, and they are different tools:

- **User backup** — `GET /me/backup`: everything `/me/export`
  has (account, save, sync history, suggestion feedback, game
  events) plus notification devices (hashes only), notification
  settings and the notification outbox. No passwords, no tokens.
- **Machine backup** — `infra/backup.sh`: a timestamped
  `fortresslife-backup-<UTC-timestamp>.tar.gz` in `BACKUP_DIR`
  (default `./backups`) containing the database dump (Postgres
  `pg_dump`, or the SQLite file on the fallback path), a copy of
  the content bundles, and a `manifest.json`. Content versions
  live **in** the database, so the dump already contains every
  published bundle; the content/ copy is only for inspection.
  Retention: archives older than `BACKUP_RETENTION_DAYS`
  (default 7) are pruned after a successful run.
- **Restore drill** — `infra/restore.sh <archive>`: replaces the
  database with the backed-up one (SQLite: file copy; Postgres:
  restore into an **empty** database — stop the api + worker
  first). This **overwrites live data**; it is a disaster-recovery
  tool, not a merge. A backup that has never been restored is not
  a backup — run the drill before you need it. The drill is
  covered by a test (`tests/test_phase3.py`) on the SQLite
  fallback: backup → wipe → restore → same users + content rows.

## Rate limiting (Phase 3)

Per-IP, in-memory, on the auth endpoints (`app/rate_limit.py`):

| Endpoint | Limit |
|---|---|
| POST `/auth/register` | 30 / hour / IP |
| POST `/auth/login` | 60 / hour / IP |
| POST `/auth/refresh` | 120 / hour / IP |

Over the limit → **429** with a `Retry-After` header (seconds
until the window resets) and `{"detail": {"error":
"rate_limited", ...}}`. Limits are overridable by env
(`RATE_LIMIT_REGISTER_PER_HOUR`, `RATE_LIMIT_LOGIN_PER_HOUR`,
`RATE_LIMIT_REFRESH_PER_HOUR`). This is a brute-force brake, not
a billing meter; in production the same limits can also be
enforced by Caddy. Tests reset the limiter between cases.

Request-size limits (unchanged from Phase 0): GameSave documents
larger than 8 MiB are rejected with 413; all JSON bodies go
through FastAPI/Pydantic validation.

## Logging & health (Phases 0 + 3)

Structured JSON logging (`app/logging_config.py`): one JSON object
per line (timestamp, level, logger, message), so logs filter with
`jq`. No third-party monitoring service is used. The notification
log provider, the worker scheduler and all new modules log through
the same formatter.

`GET /health` reports four real checks:

```json
{"status": "degraded", "service": "fortresslife-sync-api", "version": "0.4.0", "phase": 3,
 "checks": {"database": {"status": "ok"},
            "redis": {"status": "unavailable", "detail": "..."},
            "content": {"status": "ok", "version": 2, "sha256": "df7ca3a8c3c3"},
            "backup": {"status": "never", "detail": "no backup archive yet"}}}
```

`status` is `ok` only when the database **and** Redis answer;
Redis down is `degraded` (sync does not need Redis); a dead
database is `error`. The backup check reports the newest
`fortresslife-backup-*.tar.gz` in `BACKUP_DIR` (`never` when none
exists, `stale` when it is older than 7 days) — backups are the
owner's job, and health tells the truth about whether they exist.

## Deployment guide (prepared, NOT executed)

Nothing in Phase 3 was deployed. This is the checklist for the
day the owner decides to deploy it on a real machine (e.g. their
Vultr box). Do not run this from the sandbox — it has no Docker.

### 1. Machine

- One Linux machine with Docker + Docker Compose v2, 2 GB RAM
  minimum. Ports: only 80/443 public (via Caddy); Postgres and
  Redis stay on the private `fortress` network.
- The owner's own domain (they have one) pointing at the machine
  (A/AAAA record). No domain → Caddy serves plain HTTP on
  127.0.0.1:8080 only, as in the local setup.

### 2. Environment (`.env`, never committed)

```bash
POSTGRES_USER=fortress
POSTGRES_PASSWORD=<redacted>
POSTGRES_DB=fortress
JWT_SECRET=<redacted>   # python -c "import secrets; print(secrets.token_urlsafe(32))"
ENVIRONMENT=production
FORTRESS_DOMAIN=sync.example.com   # the owner's real domain
ADMIN_EMAILS=owner@example.com     # who may POST /content/publish
# RATE_LIMIT_REGISTER_PER_HOUR=30  # defaults are fine
# BACKUP_DIR=./backups
```

### 3. Caddy HTTPS

Replace the `:80` block in `infra/caddy/Caddyfile` with:

```caddy
{$FORTRESS_DOMAIN} {
    reverse_proxy api:8000
}
```

Caddy issues and renews a real certificate automatically (Let's
Encrypt). The Compose file already passes `FORTRESS_DOMAIN`
through; the local `:80` block is only for development.

### 4. First run

```bash
cp .env.example .env   # fill in the values above
./infra/deploy/local-up.sh   # docker compose up --build -d (runs alembic upgrade head)
curl https://$FORTRESS_DOMAIN/health
# -> {"status": "ok", "checks": {"database": {"status": "ok"}, "redis": {"status": "ok"},
#     "content": {"status": "ok", "version": 2}, "backup": {"status": "never"}}}
```

### 5. First-run checklist

1. `GET /health` is `ok` (all four checks).
2. Register an admin account (an `ADMIN_EMAILS` address), confirm
   `GET /content/version` returns version 2.
3. Run the backup drill once: `./infra/backup.sh`, then
   `./infra/restore.sh` on a scratch database — confirm it restores.
4. Set up a cron/systemd timer for `./infra/backup.sh` (daily).
   The server does not schedule its own backups.
5. Watch the logs once (`docker compose logs -f api worker`) and
   confirm the worker's 15-minute notification passes appear.
6. Do **not** seed a dev account in production (`scripts/seed_dev.py`
   is dev-only).

## Tests

```bash
cd api
pip install -r requirements.txt
pytest -q        # auth + sync + content + account + migrations (SQLite scratch DB)
```

## Verification (Phase 3, honest numbers)

Run 2026-12-01 in this sandbox (no Docker, no Postgres/Redis,
no FCM, no real Android client — see "NOT verified" below):

- **pytest: 108 passed** (7 auth + 9 sync + 3 content + 4 account
  + 1 migrations + 8 content_phase1 + 17 suggestions + 32 game
  engine + 10 game API + 4 grove + 9 notifications + 4 phase3).
  New coverage: all five grove stages reachable, streak breaks on
  a gap, quiet hours block everything, max 2/day, red-zone and
  comeback cases, opt-out respected, device token stored as hash
  only, v2 validation + publish + v1 still retrievable,
  backup/restore round-trip on the SQLite fallback, login rate
  limit 429 with `Retry-After`, level-up decision.
- **Live uvicorn + SQLite fallback: 19/19 checks passed** —
  register → push save → content version 2 (18 tasks / 16 events /
  53 knowledge) → v1 still retrievable (10 events) → v2 bundle
  (16 events) → `GET /game/state` grove with 6 trees (sleep tree
  `withered` at erosion 85) → register device (last4 only) →
  run-due queues red_zone + evening reminder (2) → outbox shows
  both → `GET /me/backup` (save + devices, no full token) →
  export → delete account → login fails afterwards.
- **Worker scheduler: verified by a direct run** — one pass over
  a scratch DB with a red-zone save queued 2 notifications
  (red_zone + reminder) and marked them `sent` through the log
  provider.
- **Alembic up/down/up** on a scratch SQLite DB creates all
  tables (including the three notification tables) and seeds v1
  **and** v2 verbatim; downgrade removes them.
- **Bugs found and fixed during Phase 3:**
  - `publish_bundle` only seeded v1, so an admin publish on a
    fresh database would have stolen version 2 — it now seeds v1
    **and** v2 before numbering.
  - `game_engine.derive_state` imported the grove module with a
    wrong relative import (`..grove`); fixed to `.grove`.

### NOT verified (do these before any real use)

- Docker Compose on a real machine (no Docker in this sandbox;
  the Compose file is only YAML-parsed here).
- Real PostgreSQL 16 / Redis 7 behaviour (all DB checks above
  ran on the SQLite fallback).
- Real FCM/APNs delivery (the log provider only records what
  WOULD be sent).
- Real Android client sync / in-app game actions (no client is
  wired up yet — see below).
- Real deployment (the guide above is prepared, not executed).

## Decisions / TODOs

- **GameSave is opaque in Phase 0.** It is not shredded into
  columns: the app owns the schema
  (`FortressLife/04_Docs/FortressLife_GameModels.kt`), and a sync
  service must store it faithfully, not re-implement game rules.
  The engine (Phase 2) reads the document; it never rewrites
  fields it does not own.
- **Notifications are server-decided, log-delivered.** The
  decision logic is the product; the provider is a plug. Do not
  add a real FCM key until the owner decides to ship push.
- **Content v3+ is the owner's call.** The publish flow is
  admin-only and append-only; nothing in the server invents
  content.

## What's left (owner-decided next steps)

1. **In-app sync client** — INTERNET permission, a sync client
   routing check-ins through `/game/*` and `/sync/*`, and a login
   screen. It touches the app's zero-network/zero-account red line,
   so it needs the owner's explicit decision. Until then the app
   keeps working exactly as before, offline.
2. **Real deployment** — follow "Deployment guide" above on the
   owner's machine; run the backup drill there; then one week of
   real-device internal testing with no data loss.
3. **Frontend (Grove forest view)** — **built**: `server/web/` is a zero-dependency
   static SPA (login, six-tree grove, zone cards, tasks, suggestions, ledger,
   notification settings, import/export) served by Caddy with `/api` reverse-proxied.
   See `server/web/README.md`. It reads `GET /game/state` → `grove.trees`
   (stage / health / streak / last tended per zone); nothing new is stored.

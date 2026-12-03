"""Content bundle validation — Backend Phase 1.

A content bundle is the app's full content.json. The server never
invents content: it validates a submitted bundle against the shape
of the bundled v1 (same top-level keys, same collections, ids unique
within each collection, erosion deltas in range, minGapDays >= 0)
and refuses anything else with 422 and a concrete error list.

Validation is deliberately structural, not a second implementation
of the game's rules: it checks that the bundle is well-formed and
internally consistent, not whether a task is a good idea.
"""
from .game_save import ZONE_IDS

# Erosion is stored in milli-units inside tasks (deltaMilli): -3000
# milli = -3 points. A single task must never move a zone by more
# than the full 0..100 scale.
EROSION_MILLI_MIN = -100_000
EROSION_MILLI_MAX = 100_000
# Event option deltas are whole erosion points (0..100 scale).
EVENT_DELTA_MIN = -100
EVENT_DELTA_MAX = 100

REQUIRED_TOP_LEVEL = {
    "version": int,
    "tasks": list,
    "events": list,
    "levels": list,
    "achievements": list,
    "knowledge": list,
    "exercises": list,
    "suggestionRules": list,
}

TASK_TIERS = {"BASELINE", "ADVANCED"}


def _is_int(value: object) -> bool:
    return isinstance(value, int) and not isinstance(value, bool)


def _is_number(value: object) -> bool:
    return (isinstance(value, (int, float)) and not isinstance(value, bool))


def _check_required(item: object, fields: dict[str, str], where: str, errors: list[str]) -> dict | None:
    """Check ``item`` is a dict with the required fields; return it or None."""
    if not isinstance(item, dict):
        errors.append(f"{where}: must be an object")
        return None
    for field, kind in fields.items():
        if field not in item:
            errors.append(f"{where}: missing required field: {field}")
        elif kind == "str" and not isinstance(item[field], str):
            errors.append(f"{where}: field {field} must be a string")
        elif kind == "int" and not _is_int(item[field]):
            errors.append(f"{where}: field {field} must be an integer")
        elif kind == "number" and not _is_number(item[field]):
            errors.append(f"{where}: field {field} must be a number")
        elif kind == "list" and not isinstance(item[field], list):
            errors.append(f"{where}: field {field} must be a list")
        elif kind == "dict" and not isinstance(item[field], dict):
            errors.append(f"{where}: field {field} must be an object")
    return item


def _check_unique_ids(items: list, where: str, errors: list[str]) -> None:
    seen: set[str] = set()
    for item in items:
        if not isinstance(item, dict):
            continue
        item_id = item.get("id")
        if not isinstance(item_id, (str, int)):
            continue
        if item_id in seen:
            errors.append(f"{where}: duplicate id: {item_id!r}")
        seen.add(item_id)


def _check_zone(value: object, where: str, errors: list[str]) -> None:
    if value not in ZONE_IDS:
        errors.append(f"{where}: unknown zone: {value!r} (expected one of {sorted(ZONE_IDS)})")


def validate_content_bundle(bundle: object) -> list[str]:
    """Return a list of validation errors; empty means the bundle is valid."""
    errors: list[str] = []
    if not isinstance(bundle, dict):
        return ["bundle must be a JSON object"]
    for field, kind in REQUIRED_TOP_LEVEL.items():
        if field not in bundle:
            errors.append(f"bundle is missing required top-level key: {field}")
        elif kind is int and not _is_int(bundle[field]):
            errors.append(f"bundle field {field} must be an integer")
        elif kind is list and not isinstance(bundle[field], list):
            errors.append(f"bundle field {field} must be a list")
    if errors:
        return errors

    # --- tasks ---
    tasks = bundle["tasks"]
    for i, task in enumerate(tasks):
        where = f"tasks[{i}]"
        item = _check_required(task, {"id": "str", "tier": "str", "zone": "str", "title": "str",
                                      "erosionMilli": "int", "stones": "int"}, where, errors)
        if item is None:
            continue
        if item["tier"] not in TASK_TIERS:
            errors.append(f"{where}: unknown tier: {item['tier']!r} (expected BASELINE or ADVANCED)")
        _check_zone(item["zone"], where, errors)
        if _is_int(item.get("erosionMilli")) and not EROSION_MILLI_MIN <= item["erosionMilli"] <= EROSION_MILLI_MAX:
            errors.append(f"{where}: erosionMilli must be an integer in {EROSION_MILLI_MIN}..{EROSION_MILLI_MAX}")
        if _is_int(item.get("stones")) and item["stones"] < 0:
            errors.append(f"{where}: stones must be >= 0")
        if isinstance(item.get("title"), str) and not item["title"].strip():
            errors.append(f"{where}: title must not be empty")
    _check_unique_ids(tasks, "tasks", errors)

    # --- events ---
    events = bundle["events"]
    for i, event in enumerate(events):
        where = f"events[{i}]"
        item = _check_required(event, {"id": "str", "title": "str", "zone": "str",
                                      "minGapDays": "int", "options": "list"}, where, errors)
        if item is None:
            continue
        _check_zone(item["zone"], where, errors)
        if _is_int(item.get("minGapDays")) and item["minGapDays"] < 0:
            errors.append(f"{where}: minGapDays must be >= 0")
        if not item["options"]:
            errors.append(f"{where}: options must not be empty")
        for j, option in enumerate(item["options"]):
            owhere = f"{where}.options[{j}]"
            opt = _check_required(option, {"id": "str", "deltas": "dict"}, owhere, errors)
            if opt is None:
                continue
            for zone, delta in opt["deltas"].items():
                if zone not in ZONE_IDS:
                    errors.append(f"{owhere}.deltas: unknown zone: {zone!r}")
                elif not _is_int(delta) or not EVENT_DELTA_MIN <= delta <= EVENT_DELTA_MAX:
                    errors.append(f"{owhere}.deltas[{zone}]: must be an integer in {EVENT_DELTA_MIN}..{EVENT_DELTA_MAX}")
    _check_unique_ids(events, "events", errors)

    # --- levels ---
    for i, level in enumerate(bundle["levels"]):
        where = f"levels[{i}]"
        item = _check_required(level, {"id": "int", "name": "str", "zone": "str"}, where, errors)
        if item is not None:
            _check_zone(item["zone"], where, errors)
    _check_unique_ids(bundle["levels"], "levels", errors)

    # --- achievements ---
    for i, ach in enumerate(bundle["achievements"]):
        _check_required(ach, {"id": "str", "name": "str", "condition": "str"}, f"achievements[{i}]", errors)
    _check_unique_ids(bundle["achievements"], "achievements", errors)

    # --- knowledge ---
    for i, entry in enumerate(bundle["knowledge"]):
        _check_required(entry, {"id": "str", "tab": "str", "title": "str", "body": "str"},
                        f"knowledge[{i}]", errors)
    _check_unique_ids(bundle["knowledge"], "knowledge", errors)

    # --- exercises ---
    for i, ex in enumerate(bundle["exercises"]):
        where = f"exercises[{i}]"
        item = _check_required(ex, {"id": "str", "name": "str", "session": "str",
                                    "sets": "int", "reps": "int"}, where, errors)
        if item is not None:
            if _is_int(item.get("sets")) and item["sets"] < 1:
                errors.append(f"{where}: sets must be >= 1")
            if _is_int(item.get("reps")) and item["reps"] < 1:
                errors.append(f"{where}: reps must be >= 1")
    _check_unique_ids(bundle["exercises"], "exercises", errors)

    # --- suggestionRules ---
    # STANDARD rules carry metric/threshold/scoring fields; MEDICAL and
    # KEEP rules (e.g. rule.medical.referral, rule.keep.rhythm in v1)
    # legitimately do not — they are always-on, not metric-triggered.
    for i, rule in enumerate(bundle["suggestionRules"]):
        where = f"suggestionRules[{i}]"
        item = _check_required(rule, {"id": "str", "zone": "str", "headline": "str",
                                      "role": "str"}, where, errors)
        if item is None:
            continue
        _check_zone(item["zone"], where, errors)
        if item["role"] == "STANDARD":
            for field, kind in {"metric": "str", "threshold": "number",
                                "baseScore": "int", "perUnitScore": "int"}.items():
                if field not in item:
                    errors.append(f"{where}: missing required field: {field} (STANDARD rule)")
                elif kind == "str" and not isinstance(item[field], str):
                    errors.append(f"{where}: field {field} must be a string")
                elif kind == "number" and not _is_number(item[field]):
                    errors.append(f"{where}: field {field} must be a number")
                elif kind == "int" and not _is_int(item[field]):
                    errors.append(f"{where}: field {field} must be an integer")
        else:
            # Metric fields are optional for non-STANDARD rules, but
            # if present they must still be well-typed.
            for field, kind in {"metric": "str", "threshold": "number",
                                "baseScore": "int", "perUnitScore": "int"}.items():
                if field in item:
                    if kind == "str" and not isinstance(item[field], str):
                        errors.append(f"{where}: field {field} must be a string")
                    elif kind == "number" and not _is_number(item[field]):
                        errors.append(f"{where}: field {field} must be a number")
                    elif kind == "int" and not _is_int(item[field]):
                        errors.append(f"{where}: field {field} must be an integer")
    _check_unique_ids(bundle["suggestionRules"], "suggestionRules", errors)

    return errors


def bundle_counts(bundle: dict) -> dict[str, int]:
    """Counts per collection, as reported by GET /content/version."""
    return {k: len(v) for k, v in bundle.items() if isinstance(v, list)}

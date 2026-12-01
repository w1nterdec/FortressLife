"""GameSave shape validation (Backend Phase 0).

The server stores the GameSave as opaque JSON and never normalises
game data — but it must refuse documents that are not a GameSave at
all, otherwise a corrupt or wrong-shaped upload would silently
overwrite a good save on every other device.

Validation is deliberately shallow: it checks the top-level shape
defined in FortressLife/04_Docs/FortressLife_GameModels.kt
(GameSave: schemaVersion, saveId, createdAt, lastSavedAt, profile,
clock, zones, wallet, levels, ...; zones is a list of six entries,
one per ZoneId, each with an erosion int in 0..100). It does NOT
validate deeper fields (daily records, achievements, audit entries)
— those belong to the app, and the server must not become a second
implementation of the game's rules.
"""
from fastapi import HTTPException, status

ZONE_IDS = {"sleep", "strength", "nutrition", "surface", "mind", "posture"}

REQUIRED_TOP_LEVEL = {
    "schemaVersion": int,
    "saveId": str,
    "createdAt": int,
    "lastSavedAt": int,
    "profile": dict,
    "clock": dict,
    "zones": list,
    "wallet": dict,
    "levels": dict,
}


def _fail(detail: str) -> HTTPException:
    return HTTPException(status_code=status.HTTP_422_UNPROCESSABLE_ENTITY, detail=detail)


def validate_game_save(save: object) -> dict:
    """Return the save if it has a valid GameSave top-level shape, else raise 422."""
    if not isinstance(save, dict):
        raise _fail("save must be a JSON object (GameSave)")
    for field, kind in REQUIRED_TOP_LEVEL.items():
        if field not in save:
            raise _fail(f"save is missing required GameSave field: {field}")
        # bool is a subclass of int in Python; a boolean is never a valid epoch/timestamp.
        if kind is int and isinstance(save[field], bool):
            raise _fail(f"save field {field} must be an integer")
        if not isinstance(save[field], kind):
            raise _fail(f"save field {field} must be a {kind.__name__}")
    zones = save["zones"]
    if len(zones) != 6:
        raise _fail("save.zones must contain exactly 6 entries (one per zone)")
    seen: set[str] = set()
    for zone in zones:
        if not isinstance(zone, dict):
            raise _fail("each save.zones entry must be an object")
        zone_id = zone.get("zoneId")
        if zone_id not in ZONE_IDS:
            raise _fail(f"save.zones entry has unknown zoneId: {zone_id!r}")
        if zone_id in seen:
            raise _fail(f"save.zones contains duplicate zoneId: {zone_id!r}")
        seen.add(zone_id)
        erosion = zone.get("erosion")
        if not isinstance(erosion, int) or isinstance(erosion, bool) or not 0 <= erosion <= 100:
            raise _fail(f"save.zones[{zone_id}].erosion must be an integer in 0..100")
    if seen != ZONE_IDS:
        raise _fail(f"save.zones is missing zones: {sorted(ZONE_IDS - seen)}")
    return save

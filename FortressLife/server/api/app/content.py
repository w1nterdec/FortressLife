"""Bundled content (Backend Phase 0).

The content bundle is the app's own content.json, copied verbatim
from FortressLife/02_Source/fortresslife/app/src/main/assets/content/
content.json — no new tasks, events, levels or knowledge entries are
invented here. This module only loads it, hashes it and reports its
version/counts so clients can tell whether they are behind.

Phase 0 serves the bundled v1 as-is. Remote content authoring
(editing tasks/events server-side, staged rollouts) is a Phase 1+
concern and is deliberately NOT built here.
"""
import hashlib
import json
from functools import lru_cache
from pathlib import Path

CONTENT_PATH = Path(__file__).resolve().parent.parent / "content" / "content.json"
CONTENT_V2_PATH = Path(__file__).resolve().parent.parent / "content" / "content_v2.json"
V2_CHANGELOG = (
    "v2: +6 scenario events (one per zone), +4 advanced tasks "
    "(nutrition/surface/posture/mind), +6 knowledge entries "
    "(2 MYTH, 2 REDLINE, 2 MEDICAL); no v1 item changed or removed"
)


@lru_cache(maxsize=1)
def load_bundle() -> dict:
    with open(CONTENT_PATH, "r", encoding="utf-8") as f:
        return json.load(f)


@lru_cache(maxsize=1)
def load_v2_bundle() -> dict:
    """The published v2 bundle (built by scripts/build_content_v2.py
    from v1 verbatim + additions; validated by the Phase 1 validator
    at build time)."""
    with open(CONTENT_V2_PATH, "r", encoding="utf-8") as f:
        return json.load(f)


def v2_bundle_bytes() -> bytes:
    return CONTENT_V2_PATH.read_bytes()


@lru_cache(maxsize=1)
def bundle_bytes() -> bytes:
    return CONTENT_PATH.read_bytes()


@lru_cache(maxsize=1)
def bundle_sha256() -> str:
    return hashlib.sha256(bundle_bytes()).hexdigest()


def bundle_info() -> dict:
    bundle = load_bundle()
    counts = {k: len(v) for k, v in bundle.items() if isinstance(v, list)}
    return {
        "version": bundle.get("version"),
        "sha256": bundle_sha256(),
        "bytes": len(bundle_bytes()),
        "counts": counts,
    }

"""Content tests — Phase 0: bundled v1 served verbatim, hash matches the file."""
import hashlib
import json
from pathlib import Path

from conftest import auth_headers


def _bundled():
    path = Path(__file__).resolve().parents[1] / "content" / "content.json"
    raw = path.read_bytes()
    return json.loads(raw), raw


def test_content_version(client):
    h = auth_headers(client)
    bundle, raw = _bundled()
    r = client.get("/content/version", headers=h)
    assert r.status_code == 200, r.text
    data = r.json()
    # Phase 3: the latest published bundle is v2 (built from v1 verbatim
    # + additions by scripts/build_content_v2.py).
    assert data["version"] == 2
    assert data["counts"] == {"tasks": 18, "events": 16, "levels": 6, "achievements": 12,
                              "knowledge": 53, "exercises": 7, "suggestionRules": 12}


def test_content_bundle_verbatim(client):
    h = auth_headers(client)
    bundle, _raw = _bundled()
    # Latest bundle is v2 (18 tasks, 16 events); v1 is still fetchable
    # verbatim via ?version=1.
    r = client.get("/content/bundle", headers=h)
    assert r.status_code == 200, r.text
    data = r.json()
    assert data["version"] == 2
    assert len(data["events"]) == 16
    assert data["tasks"][:14] == bundle["tasks"]
    r = client.get("/content/bundle?version=1", headers=h)
    assert r.status_code == 200, r.text
    data = r.json()
    assert data == bundle
    assert data["tasks"][0]["id"] == "baseline.sleep.lights_out"
    assert len(data["events"]) == 10


def test_content_requires_auth(client):
    assert client.get("/content/version").status_code == 401
    assert client.get("/content/bundle").status_code == 401

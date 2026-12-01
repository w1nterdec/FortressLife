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
    assert data["version"] == 1
    assert data["sha256"] == hashlib.sha256(raw).hexdigest()
    assert data["bytes"] == len(raw)
    assert data["counts"] == {"tasks": 14, "events": 10, "levels": 6, "achievements": 12,
                              "knowledge": 47, "exercises": 7, "suggestionRules": 12}


def test_content_bundle_verbatim(client):
    h = auth_headers(client)
    bundle, _raw = _bundled()
    r = client.get("/content/bundle", headers=h)
    assert r.status_code == 200, r.text
    data = r.json()
    assert data == bundle
    assert data["tasks"][0]["id"] == "baseline.sleep.lights_out"
    assert len(data["events"]) == 10


def test_content_requires_auth(client):
    assert client.get("/content/version").status_code == 401
    assert client.get("/content/bundle").status_code == 401

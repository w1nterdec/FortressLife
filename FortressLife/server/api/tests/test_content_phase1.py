"""Content delivery tests — Phase 1, updated for Phase 3.

Covers: v1 seeded verbatim from the bundled file (still fetchable
via ?version=1), the real published v2 (Phase 3), publish
validation (good bundle accepted, bad bundles 422), non-admin 403,
old versions immutable, unpublished / missing versions 404.
"""
import copy
import hashlib
import json
from pathlib import Path

from conftest import admin_headers, auth_headers


def _bundled():
    path = Path(__file__).resolve().parents[1] / "content" / "content.json"
    raw = path.read_bytes()
    return json.loads(raw), raw


def _bundled_v2():
    path = Path(__file__).resolve().parents[1] / "content" / "content_v2.json"
    raw = path.read_bytes()
    return json.loads(raw), raw


def _publish(client, headers, bundle, changelog="test publish"):
    return client.post("/content/publish", headers=headers,
                       json={"bundle": bundle, "changelog": changelog})


def test_v1_seeded_verbatim(client):
    h = auth_headers(client)
    bundle, raw = _bundled()
    # Phase 3: latest published is v2; v1 is still fetchable verbatim.
    r = client.get("/content/bundle?version=1", headers=h)
    assert r.status_code == 200, r.text
    assert r.json() == bundle
    r = client.get("/content/version", headers=h)
    assert r.status_code == 200, r.text
    data = r.json()
    assert data["version"] == 2
    assert data["published"] is True
    assert data["counts"] == {"tasks": 18, "events": 16, "levels": 6, "achievements": 12,
                              "knowledge": 53, "exercises": 7, "suggestionRules": 12}


def test_v2_seeded_verbatim(client):
    h = auth_headers(client)
    bundle, raw = _bundled_v2()
    r = client.get("/content/bundle", headers=h)
    assert r.status_code == 200, r.text
    assert r.json()["version"] == 2
    assert r.json()["tasks"] == bundle["tasks"]
    assert r.json()["events"] == bundle["events"]
    assert r.json()["knowledge"] == bundle["knowledge"]


def test_publish_good_bundle_bumps_version(client):
    h = admin_headers(client)
    bundle, _raw = _bundled()
    # Minimal valid v2: v1 plus one new scenario event (test-only draft).
    v2 = copy.deepcopy(bundle)
    v2["events"].append({
        "id": "event.test_late_night_snack", "title": "深夜加餐抉择", "zone": "nutrition",
        "illustration": "event_test", "searchKeyword": "test", "tags": ["night"],
        "description": "测试事件：深夜想吃夜宵。",
        "manualHint": "测试用事件，仅用于验证发布流程。",
        "minGapDays": 5,
        "options": [
            {"id": "skip", "label": "忍住不吃", "resultText": "忍住了。",
             "deltas": {"nutrition": -2}},
            {"id": "eat", "label": "吃一点", "resultText": "吃了。",
             "deltas": {"nutrition": 3}},
        ],
    })
    r = _publish(client, h, v2, changelog="test: add one scenario event")
    assert r.status_code == 201, r.text
    data = r.json()
    # Phase 3: v1 and the real v2 are already published, so an admin
    # publish creates version 3.
    assert data["version"] == 3
    assert data["published"] is True
    assert data["counts"]["events"] == 11
    assert data["changelog"] == "test: add one scenario event"

    # Latest is now v3; v1 and v2 are still fetchable and unchanged.
    r = client.get("/content/version", headers=h)
    assert r.json()["version"] == 3
    r = client.get("/content/bundle", headers=h)
    assert r.json()["version"] == 3
    assert len(r.json()["events"]) == 11
    r = client.get("/content/bundle?version=1", headers=h)
    assert r.status_code == 200
    assert r.json() == bundle
    assert len(r.json()["events"]) == 10
    r = client.get("/content/bundle?version=2", headers=h)
    assert r.status_code == 200
    assert len(r.json()["events"]) == 16


def test_publish_rejects_bad_bundles(client):
    h = admin_headers(client)
    bundle, _raw = _bundled()

    cases = {}

    missing_key = copy.deepcopy(bundle)
    del missing_key["suggestionRules"]
    cases["missing top-level key"] = missing_key

    dup_ids = copy.deepcopy(bundle)
    dup_ids["tasks"].append(copy.deepcopy(dup_ids["tasks"][0]))
    cases["duplicate task id"] = dup_ids

    bad_erosion = copy.deepcopy(bundle)
    bad_erosion["tasks"][0]["erosionMilli"] = -200_000
    cases["erosionMilli out of range"] = bad_erosion

    bad_delta = copy.deepcopy(bundle)
    bad_delta["events"][0]["options"][0]["deltas"]["sleep"] = 150
    cases["event delta out of range"] = bad_delta

    bad_gap = copy.deepcopy(bundle)
    bad_gap["events"][0]["minGapDays"] = -1
    cases["negative minGapDays"] = bad_gap

    missing_field = copy.deepcopy(bundle)
    del missing_field["tasks"][0]["title"]
    cases["missing task field"] = missing_field

    bad_zone = copy.deepcopy(bundle)
    bad_zone["tasks"][0]["zone"] = "luck"
    cases["unknown zone"] = bad_zone

    for name, bad in cases.items():
        r = _publish(client, h, bad)
        assert r.status_code == 422, (name, r.text)
        errors = r.json()["detail"]["errors"]
        assert isinstance(errors, list) and errors, (name, r.text)

    # Nothing was published: latest is still the real v2.
    r = client.get("/content/version", headers=h)
    assert r.json()["version"] == 2


def test_publish_non_admin_forbidden(client):
    h = auth_headers(client)  # dev@example.com is not in ADMIN_EMAILS
    bundle, _raw = _bundled()
    r = _publish(client, h, bundle)
    assert r.status_code == 403, r.text
    # No auth at all -> 401, not 403.
    r = _publish(client, {}, bundle)
    assert r.status_code == 401


def test_bundle_version_404(client):
    h = auth_headers(client)
    assert client.get("/content/bundle?version=99", headers=h).status_code == 404
    assert client.get("/content/bundle?version=0", headers=h).status_code == 422


def test_unpublished_version_is_404(tmp_path):
    """A row with published=False must never be served (store layer)."""
    from sqlalchemy import create_engine
    from sqlalchemy.orm import sessionmaker

    from app.content_store import get_published_version, publish_bundle
    from app.database import Base

    engine = create_engine(f"sqlite:///{tmp_path}/store.db", connect_args={"check_same_thread": False})
    Base.metadata.create_all(bind=engine)
    Session = sessionmaker(bind=engine)
    db = Session()
    bundle, _raw = _bundled()
    row = publish_bundle(db, bundle, changelog="t", created_by="admin@example.com")
    assert row.version == 3  # v1 and the real v2 were seeded first by publish_bundle
    # Flip v3 to an unpublished draft: it must now be invisible, v1/v2 stay.
    row.published = False
    db.commit()
    assert get_published_version(db, 3) is None
    assert get_published_version(db, 1) is not None
    assert get_published_version(db, 2) is not None
    db.close()
    engine.dispose()


def test_publish_twice_bumps_twice(client):
    h = admin_headers(client)
    bundle, _raw = _bundled()
    assert _publish(client, h, bundle).json()["version"] == 3
    assert _publish(client, h, bundle).json()["version"] == 4
    r = client.get("/content/bundle?version=3", headers=h)
    assert r.status_code == 200
    assert r.json()["version"] == 3

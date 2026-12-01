"""Sync tests — Phase 0: push/pull round-trip, stale-write 409, isolation."""
from conftest import auth_headers, make_save, register


def _push(client, headers, version, save, device_id="device-a"):
    return client.post("/sync/push", json={
        "version": version, "device_id": device_id,
        "client_updated_at": save.get("lastSavedAt"), "save": save,
    }, headers=headers)


def test_status_empty_then_pull_404(client):
    h = auth_headers(client)
    r = client.get("/sync/status", headers=h)
    assert r.status_code == 200
    assert r.json() == {"has_save": False, "version": 0, "device_id": None, "save_id": None,
                        "schema_version": None, "client_updated_at": None, "updated_at": None, "size_bytes": 0}
    assert client.get("/sync/pull", headers=h).status_code == 404


def test_push_pull_round_trip_verbatim(client):
    h = auth_headers(client)
    save = make_save()
    r = _push(client, h, 0, save)
    assert r.status_code == 200, r.text
    assert r.json()["version"] == 1
    assert r.json()["save_id"] == "save-1"
    assert r.json()["schema_version"] == 1

    r = client.get("/sync/pull", headers=h)
    assert r.status_code == 200, r.text
    data = r.json()
    assert data["version"] == 1
    assert data["save"] == save  # byte-identical round-trip

    r = client.get("/sync/status", headers=h)
    assert r.json()["has_save"] is True
    assert r.json()["version"] == 1
    assert r.json()["device_id"] == "device-a"


def test_push_second_version_accepted(client):
    h = auth_headers(client)
    assert _push(client, h, 0, make_save()).status_code == 200
    save2 = make_save(save_id="save-1", last_saved_at=1_700_000_001_000, erosion=5)
    r = _push(client, h, 1, save2)
    assert r.status_code == 200, r.text
    assert r.json()["version"] == 2
    assert client.get("/sync/pull", headers=h).json()["save"]["zones"][0]["erosion"] == 5


def test_stale_push_rejected_with_server_copy(client):
    h = auth_headers(client)
    assert _push(client, h, 0, make_save()).status_code == 200
    assert _push(client, h, 1, make_save(erosion=5)).status_code == 200  # server now at 2
    stale = make_save(erosion=40)
    r = _push(client, h, 1, stale)
    assert r.status_code == 409, r.text
    detail = r.json()["detail"]
    assert detail["error"] == "stale_version"
    assert detail["server_version"] == 2
    assert detail["server_save"]["zones"][0]["erosion"] == 5  # server copy, not the stale write
    # The stale write did not touch the stored save.
    assert client.get("/sync/pull", headers=h).json()["save"]["zones"][0]["erosion"] == 5


def test_version_ahead_rejected(client):
    h = auth_headers(client)
    r = _push(client, h, 3, make_save())
    assert r.status_code == 409, r.text
    assert r.json()["detail"]["server_version"] == 0


def test_first_push_must_be_version_zero(client):
    h = auth_headers(client)
    r = _push(client, h, 1, make_save())
    assert r.status_code == 409


def test_invalid_save_rejected(client):
    h = auth_headers(client)
    bad = make_save()
    del bad["zones"]
    assert _push(client, h, 0, bad).status_code == 422
    bad = make_save(erosion=101)
    assert _push(client, h, 0, bad).status_code == 422
    bad = make_save()
    bad["zones"] = bad["zones"][:5]
    assert _push(client, h, 0, bad).status_code == 422
    assert _push(client, h, 0, {"not": "a save"}).status_code == 422
    # Nothing was stored by the rejected pushes.
    assert client.get("/sync/status", headers=h).json()["version"] == 0


def test_sync_requires_auth(client):
    assert client.get("/sync/status").status_code == 401
    assert client.get("/sync/pull").status_code == 401
    assert client.post("/sync/push", json={"version": 0, "save": make_save()}).status_code == 401


def test_user_isolation(client):
    h_a = auth_headers(client, email="a@example.com")
    h_b = auth_headers(client, email="b@example.com")
    assert _push(client, h_a, 0, make_save()).status_code == 200
    # B sees nothing of A's save and can start its own version chain at 0.
    assert client.get("/sync/status", headers=h_b).json()["has_save"] is False
    assert client.get("/sync/pull", headers=h_b).status_code == 404
    assert _push(client, h_b, 0, make_save(save_id="save-b")).status_code == 200
    assert client.get("/sync/pull", headers=h_a).json()["save"]["saveId"] == "save-1"
    assert client.get("/sync/pull", headers=h_b).json()["save"]["saveId"] == "save-b"

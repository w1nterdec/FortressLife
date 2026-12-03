"""Account tests — Phase 0: export completeness, delete with confirmation."""
from conftest import auth_headers, make_save


def test_export_contains_save_and_history(client):
    h = auth_headers(client)
    assert client.post("/sync/push", json={"version": 0, "device_id": "device-a",
                                           "client_updated_at": make_save()["lastSavedAt"],
                                           "save": make_save()}, headers=h).status_code == 200
    r = client.get("/me/export", headers=h)
    assert r.status_code == 200, r.text
    data = r.json()
    assert data["user"]["email"] == "dev@example.com"
    assert "password_hash" not in str(data)
    assert data["save"]["version"] == 1
    assert data["save"]["save"]["saveId"] == "save-1"
    assert len(data["sync_history"]) == 1
    assert data["sync_history"][0]["result"] == "accepted"


def test_export_without_save(client):
    h = auth_headers(client)
    r = client.get("/me/export", headers=h)
    assert r.status_code == 200
    assert r.json()["save"] is None
    assert r.json()["sync_history"] == []


def test_delete_requires_matching_email(client):
    h = auth_headers(client)
    r = client.request("DELETE", "/me", json={"confirm": "someone-else@example.com"}, headers=h)
    assert r.status_code == 400
    # Account is untouched.
    assert client.get("/auth/me", headers=h).status_code == 200


def test_delete_removes_everything(client):
    h = auth_headers(client)
    save = make_save()
    assert client.post("/sync/push", json={"version": 0, "save": save}, headers=h).status_code == 200
    r = client.request("DELETE", "/me", json={"confirm": "dev@example.com"}, headers=h)
    assert r.status_code == 200, r.text
    assert r.json()["deleted"] is True
    # Old token no longer works; login fails; the email can register again.
    assert client.get("/auth/me", headers=h).status_code == 401
    assert client.post("/auth/login", json={"email": "dev@example.com", "password": "dev-password-123"}).status_code == 401
    assert client.post("/auth/register", json={"email": "dev@example.com", "password": "dev-password-123"}).status_code == 201

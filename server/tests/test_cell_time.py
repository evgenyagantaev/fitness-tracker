"""v1.19: board cells and distances keep their time `t` (ms) through the API; older entries without `t` stay as they are."""


def test_cell_time_roundtrip(client):
    day = "2026-12-20"
    body = {"sets": {"pullups": {"cells": [{"reps": 4, "id": "pl-1797000000000-001", "src": "auto", "t": 1797000000000},
                                           {"reps": 6, "src": "manual", "t": 1797003600000},
                                           {"reps": 3, "src": "manual"}]}},
            "distance": {"run": {"done": True, "km": 5.2, "t": 1797010000000}, "walk": {"done": True, "km": 1.0}},
            "updated_at": 1797010000000}
    r = client.put(f"/api/days/{day}", json=body)
    assert r.status_code == 200, r.text
    got = client.get(f"/api/days/{day}").json()
    cells = got["sets"]["pullups"]["cells"]
    assert cells[0]["t"] == 1797000000000 and cells[1]["t"] == 1797003600000
    assert cells[2].get("t") is None
    assert got["distance"]["run"]["t"] == 1797010000000
    assert got["distance"]["walk"].get("t") is None


def test_cell_time_in_sync(client):
    day = "2026-12-21"
    rec = {"date": day, "sets": {"pushups": {"cells": [{"reps": 20, "src": "manual", "t": 1797100000000}]}},
           "distance": {}, "updated_at": 1797100000000}
    r = client.post("/api/sync", json={"since": 0, "records": [rec], "workouts": []})
    assert r.status_code == 200, r.text
    got = [d for d in r.json()["records"] if d["date"] == day][0]
    assert got["sets"]["pushups"]["cells"][0]["t"] == 1797100000000
    # an older client that re-sends the day without t (it never loaded t) — only if it is newer; here just confirm stored
    assert client.get(f"/api/days/{day}").json()["sets"]["pushups"]["cells"][0]["t"] == 1797100000000

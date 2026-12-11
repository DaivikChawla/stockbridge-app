"""Local timings of the endpoints the apps and the dashboard call, and of the plan (task 32, docs/PERF.md).

Synthetic data on a disposable local Postgres: it resets the demo and runs agent cycles, so it refuses any other host.

    DATABASE_URL=postgresql://postgres@127.0.0.1:5432/sbperf uv run alembic upgrade head
    DATABASE_URL=... DEMO_MODE=true DEMO_RESET_ENABLED=true JWT_SECRET=... NVIDIA_API_KEY= SARVAM_API_KEY= \
        LYZR_API_KEY= FCM_CREDENTIALS_FILE= uv run python -m evals.perf_local [--n 100] [--json out.json]

The API runs in its own process (one worker, as in production) with one addition made here only: an ASGI wrapper
that counts the SQL statements of each request and returns the count in an `X-Sql-Count` header. The connection
pool's ping, BEGIN and COMMIT are not statements; over a network they add about three more round trips a request.
"""
from __future__ import annotations

import argparse
import contextvars
import json
import math
import os
import platform
import statistics
import subprocess
import sys
import time
import uuid
from datetime import UTC, datetime
from urllib.parse import urlparse

PORT = int(os.environ.get("PERF_PORT", "8010"))
_count: contextvars.ContextVar[list[int] | None] = contextvars.ContextVar("sql_count", default=None)


def make_app():
    """`uvicorn --factory evals.perf_local:make_app`: the real app behind the statement counter."""
    from sqlalchemy import Engine, event

    from app.main import app

    @event.listens_for(Engine, "before_cursor_execute")
    def _before(*_args) -> None:
        box = _count.get()
        if box is not None:
            box[0] += 1

    async def counted(scope, receive, send):
        if scope["type"] != "http":
            return await app(scope, receive, send)
        box = [0]
        _count.set(box)

        async def send_with_count(message):
            if message["type"] == "http.response.start":
                message["headers"] = [*message["headers"], (b"x-sql-count", str(box[0]).encode())]
            await send(message)

        await app(scope, receive, send_with_count)

    return counted


def local_only() -> None:
    host = urlparse(os.environ.get("DATABASE_URL", "")).hostname
    if host not in ("127.0.0.1", "localhost"):
        raise SystemExit("DATABASE_URL must be a disposable Postgres on this machine.")


def p95(xs: list[float]) -> float:
    return sorted(xs)[max(0, math.ceil(0.95 * len(xs)) - 1)]


class Bench:
    def __init__(self, http, n: int) -> None:
        self.http, self.n, self.rows = http, n, []

    def login(self, phone: str) -> dict:
        r = self.http.post("/v1/auth/otp/verify", json={"phone": phone, "code": os.environ.get("DEMO_OTP", "123456")})
        r.raise_for_status()
        return {"h": {"Authorization": f"Bearer {r.json()['token']}"}, "me": r.json()["me"]}

    def call(self, method: str, url: str, who: dict, **kw):
        headers = dict(who["h"])
        if method != "GET":
            headers["Idempotency-Key"] = str(uuid.uuid4())
        t = time.perf_counter()
        r = self.http.request(method, url, headers=headers, **kw)
        ms = (time.perf_counter() - t) * 1000
        if r.status_code >= 400:
            raise SystemExit(f"{method} {url}: {r.status_code} {r.text[:300]}")
        return r, ms, int(r.headers.get("x-sql-count", 0))

    def record(self, name: str, who: str, samples: list[tuple[float, int]]) -> None:
        ms, sql = [a for a, _ in samples], [b for _, b in samples]
        row = {"endpoint": name, "as": who, "n": len(ms), "p50_ms": round(statistics.median(ms), 1),
               "p95_ms": round(p95(ms), 1), "max_ms": round(max(ms), 1), "sql": int(statistics.median(sql)),
               "sql_max": max(sql)}
        self.rows.append(row)
        print(f"{row['p95_ms']:>8} ms p95  {row['p50_ms']:>7} p50  {row['sql']:>3} sql  n={row['n']:<4} {name} ({who})",
              flush=True)

    def get(self, name: str, who_name: str, who: dict, url: str, method: str = "GET", n: int | None = None, **kw):
        for _ in range(3):  # warm
            r, *_ = self.call(method, url, who, **kw)
        self.record(name, who_name, [self.call(method, url, who, **kw)[1:] for _ in range(n or self.n)])
        return r


def run(n: int) -> dict:
    import httpx

    from app.seed.load import SHOP_ORDER, owner_phone, sid

    http = httpx.Client(base_url=f"http://127.0.0.1:{PORT}", timeout=60)
    for _ in range(100):
        try:
            if http.get("/v1/readyz").status_code == 200:
                break
        except httpx.HTTPError:
            pass
        time.sleep(0.2)
    b = Bench(http, n)
    admin, driver, sri_sai = (b.login(p) for p in ("+919000000001", "+919000000003", "+919000000101"))
    rid, shop = admin["me"]["routes"][0]["id"], sri_sai["me"]["shops"][0]["id"]

    # Plan times: ten full agent cycles from a reset, answered as in DEMO_SCRIPT through the Simulated sheet's
    # endpoint: Manjunatha takes 3 Horlicks, Mahaveer says no to Bournvita, the rest yes. So each has a re-plan.
    said = {(str(sid("shop", "bansal")), "horlicks_500"): 3, (str(sid("shop", "arora")), "bournvita_500"): 0}
    plans, starts, answers, resets = [], [], [], []
    for _ in range(10):
        resets.append(b.call("POST", "/v1/demo/reset", admin)[1:])
        t0 = time.perf_counter()
        r, ms, sql = b.call("POST", f"/v1/routes/{rid}/agent-cycles", admin)
        starts.append((ms, sql))
        cid, asked_ms = r.json()["id"], None
        while True:
            c = b.call("GET", f"/v1/agent-cycles/{cid}", admin)[0].json()
            if c["status"] in ("done", "failed"):
                break
            waiting = [q for q in c["requests"] if q["status"] == "pending"]
            if waiting and asked_ms is None:
                asked_ms = (time.perf_counter() - t0) * 1000
            for q in waiting:
                want = said.get((q["shop_id"], q["message_params"]["item_id"]), q["qty"]) if q["kind"] == "take" \
                    else q["qty"]
                answers.append(b.call("POST", f"/v1/demo/requests/{q['id']}/answer", admin,
                                      json={"accepted_qty": min(q["qty"], want)})[1:])
            if not waiting:
                time.sleep(0.02)
        assert c["status"] == "done", c["status"]
        solves = [x["data"]["solve_ms"] for x in c["trace"] if x["step"] == "plan"]
        plans.append({"solve_ms": solves, "run_to_asked_ms": round(asked_ms or 0)})
    b.record("POST /demo/reset", "admin", resets)
    b.record("POST /routes/{id}/agent-cycles", "admin", starts)
    b.record("POST /demo/requests/{id}/answer", "admin", answers)

    doc = b.call("GET", "/v1/documents?limit=500", admin)[0].json()["items"][0]["id"]
    ask = b.call("GET", f"/v1/shops/{shop}/requests?status=all", sri_sai)[0].json()["items"][0]["id"]
    sale = b.call("GET", f"/v1/sales?shop_id={shop}", sri_sai)[0].json()["items"][0]["id"]
    route, sh = f"/v1/routes/{rid}", f"/v1/shops/{shop}"
    for name, url in [
        ("/me", "/v1/me"), ("/distributor", "/v1/distributor"), ("/users", "/v1/users"),
        ("/catalogue", "/v1/catalogue"), ("/evals", "/v1/evals"),
        ("/routes/{id}", route), ("/shops?route_id", f"/v1/shops?route_id={rid}"),
        ("/routes/{id}/twin", f"{route}/twin"), ("/routes/{id}/moves", f"{route}/moves"),
        ("/routes/{id}/plan", f"{route}/plan"), ("/routes/{id}/recoveries", f"{route}/recoveries?limit=10"),
        ("/routes/{id}/reorders", f"{route}/reorders"),
        ("/routes/{id}/agent-cycles", f"{route}/agent-cycles?limit=5"), ("/agent-cycles/{id}", f"/v1/agent-cycles/{cid}"),
        ("/documents?limit=500", "/v1/documents?limit=500"), ("/documents/{id}", f"/v1/documents/{doc}"),
        ("/documents/{id}/pdf", f"/v1/documents/{doc}/pdf"),
        ("/audit-events?limit=500", "/v1/audit-events?action=stop.failed&limit=500"),
        ("/shops/{id}/consent-status", f"{sh}/consent-status"),
    ]:
        b.get(f"GET {name}", "admin", admin, url)
    b.get("POST /routes/{id}/what-if", "admin", admin, f"{route}/what-if", method="POST",
          json={"demand_pct": -20, "delay_days": 1, "closed_shop_id": None}, n=min(n, 30))
    for name, url in [
        ("/shops/{id}", sh), ("/shops/{id}/requests?status=all", f"{sh}/requests?status=all"), ("/requests/{id}", f"/v1/requests/{ask}"),
        ("/requests/{id}/message", f"/v1/requests/{ask}/message"), ("/shops/{id}/deliveries", f"{sh}/deliveries"),
        ("/shops/{id}/stock", f"{sh}/stock"), ("/shops/{id}/lots", f"{sh}/lots"),
        ("/shops/{id}/weekly-report", f"{sh}/weekly-report"), ("/shops/{id}/khata", f"{sh}/khata"),
        ("/shops/{id}/memory", f"{sh}/memory"), ("/shops/{id}/top-items", f"{sh}/top-items"),
        ("/shops/{id}/consents", f"{sh}/consents"), ("/shops/{id}/events", f"{sh}/events"),
        ("/counter/{id}", f"/v1/counter/{shop}"), ("/counter/demo-lines", "/v1/counter/demo-lines"),
        ("/sales", f"/v1/sales?shop_id={shop}"), ("/sales/{id}", f"/v1/sales/{sale}"),
        ("/shops/{id}/reorder-suggestions", f"{sh}/reorder-suggestions"),
    ]:
        b.get(f"GET {name}", "owner", sri_sai, url)
    b.get("POST /shops/{id}/reorder-suggestions", "owner", sri_sai, f"{sh}/reorder-suggestions", method="POST",
          n=min(n, 30))
    b.get("GET /routes/{id}/delivery-plan", "driver", driver, f"{route}/delivery-plan")

    # The door: every stop of the day counted by the driver and confirmed by the shop's owner.
    counts, confirms = [], []
    owners = {str(sid("shop", key)): b.login(owner_phone(i)) for i, key in enumerate(SHOP_ORDER, start=1)}
    while True:
        plan = b.call("GET", f"{route}/delivery-plan", driver)[0].json()
        stop = next((s for s in plan["stops"] if s["status"] == "pending"), None)
        if stop is None:
            break
        counts.append(b.call("POST", f"/v1/stops/{stop['id']}/count", driver, json={
            "plan_version": plan["version"], "batch_checked": True, "handed_over_document_ids": [],
            "lines": [{"move_id": i["move_id"], "counted_qty": i["qty"]} for i in stop["items"]]})[1:])
        who = owners[stop["shop_id"]]
        waiting = b.call("GET", f"/v1/shops/{stop['shop_id']}/deliveries", who)[0].json()["items"]
        confirms.append(b.call("POST", f"/v1/stops/{stop['id']}/owner-answer", who, json={
            "accept": True, "submission_id": waiting[0]["submission_id"]})[1:])
    b.record("POST /stops/{id}/count", "driver", counts)
    b.record("POST /stops/{id}/owner-answer", "owner", confirms)

    # The counter: words heard, then the payment that closes the bill; and a Manual bill. A reset before each round:
    # `/heard` looks at every payment of the last 30 s, and a loop would pile up dozens no real counter has.
    heard, paid, manual = [], [], []
    for _ in range(n):
        b.call("POST", "/v1/demo/reset", admin)
        heard.append(b.call("POST", f"/v1/counter/{shop}/heard", sri_sai,
                            json={"text": "bhaiya ek tata namak dena", "utterance_id": uuid.uuid4().hex})[1:])
        r, ms, sql = b.call("POST", "/v1/payments/notification", sri_sai, json={
            "shop_id": shop, "amount_paise": 2800, "upi_app": "phonepe", "posted_at": datetime.now(UTC).isoformat(),
            "notification_hash": uuid.uuid4().hex})
        assert r.json()["status"] == "saved", r.text[:300]
        paid.append((ms, sql))
        manual.append(b.call("POST", "/v1/sales", sri_sai, json={
            "shop_id": shop, "items": [{"item_id": "tata_salt_1kg", "qty": 1}], "payment_source": "cash",
            "owner_confirmed": True, "client_created_at": datetime.now(UTC).isoformat()})[1:])
    b.record("POST /counter/{id}/heard (rule parser)", "owner", heard)
    b.record("POST /payments/notification (saves the bill)", "owner", paid)
    b.record("POST /sales", "owner", manual)

    solves = [x for p in plans for x in p["solve_ms"]]
    asked = [p["run_to_asked_ms"] for p in plans]
    return {"when": datetime.now(UTC).isoformat(timespec="seconds"), "machine": f"{platform.system()} {platform.machine()}",
            "python": platform.python_version(), "endpoints": sorted(b.rows, key=lambda r: -r["p95_ms"]),
            "plan": {"cycles": len(plans), "solve_ms": solves, "solve_p95_ms": p95(solves), "solve_max_ms": max(solves),
                     "run_to_owners_asked_ms": asked, "run_to_owners_asked_max_ms": max(asked)}}


def main() -> None:
    ap = argparse.ArgumentParser(description=__doc__.splitlines()[0])
    ap.add_argument("--n", type=int, default=100)
    ap.add_argument("--json", default="")
    a = ap.parse_args()
    local_only()
    subprocess.run([sys.executable, "-m", "app.seed.load"], check=True)
    api = subprocess.Popen([sys.executable, "-m", "uvicorn", "--factory", "evals.perf_local:make_app", "--port",
                            str(PORT), "--log-level", "warning"])
    try:
        out = run(a.n)
    finally:
        api.terminate()
        api.wait(timeout=20)
    print(json.dumps(out["plan"]))
    if a.json:
        with open(a.json, "w") as f:
            json.dump(out, f, indent=1)


if __name__ == "__main__":
    main()

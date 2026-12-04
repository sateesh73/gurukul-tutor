#!/usr/bin/env bash
set -euo pipefail

# ==============================================================================
# Gurukul Platform — Observability, Availability, Circuit Breaker & Perf Test
# ==============================================================================
# Tests all 7 microservices + UI:
#   1. Actuator /health, /metrics, /circuitbreakers availability
#   2. X-Correlation-Id propagation across gatway-service
#   3. Circuit breaker state & /fallback/<service> graceful 503 response
#   4. Concurrent load & latency benchmarks (avg, p50, p95, p99, throughput)
# ==============================================================================

python3 - <<'PY'
import concurrent.futures
import json
import os
import statistics
import sys
import time
import urllib.error
import urllib.parse
import urllib.request
import uuid

GATEWAY = os.environ.get("GATEWAY_URL", "http://localhost:8080")
KEYCLOAK_URL = os.environ.get("KEYCLOAK_URL", "http://localhost:8081")
REQUESTS_PER_TARGET = int(os.environ.get("PERF_REQUESTS", "40"))
CONCURRENCY = int(os.environ.get("PERF_CONCURRENCY", "8"))

SERVICES = [
    ("registry-service", "http://localhost:8761", False),
    ("gatway-service",   "http://localhost:8080", True),
    ("auth-service",     "http://localhost:8040", False),
    ("course-service",   "http://localhost:8041", True),
    ("subscription-service", "http://localhost:8042", True),
    ("quiz-service",     "http://localhost:8043", True),
    ("resource-service", "http://localhost:8044", True),
]

passed = 0
failed = 0

def ok(msg):
    global passed
    passed += 1
    print(f"  [PASS] {msg}")

def fail(msg):
    global failed
    failed += 1
    print(f"  [FAIL] {msg}")

def http_get(url, headers=None, timeout=5):
    req = urllib.request.Request(url, headers=headers or {}, method="GET")
    start = time.perf_counter()
    try:
        with urllib.request.urlopen(req, timeout=timeout) as resp:
            body = resp.read().decode("utf-8", errors="replace")
            ms = (time.perf_counter() - start) * 1000.0
            return resp.status, dict(resp.headers), body, ms
    except urllib.error.HTTPError as e:
        body = e.read().decode("utf-8", errors="replace")
        ms = (time.perf_counter() - start) * 1000.0
        return e.code, dict(e.headers), body, ms
    except Exception as e:
        ms = (time.perf_counter() - start) * 1000.0
        return 0, {}, str(e), ms

def get_token():
    data = urllib.parse.urlencode({
        "client_id": "gurukul-ui",
        "grant_type": "password",
        "username": os.environ.get("PERF_USER", "sateesh"),
        "password": os.environ.get("PERF_PASS", "admin123"),
    }).encode("utf-8")
    req = urllib.request.Request(
        f"{KEYCLOAK_URL}/realms/gurukul/protocol/openid-connect/token",
        data=data,
        headers={"Content-Type": "application/x-www-form-urlencoded"},
        method="POST",
    )
    try:
        with urllib.request.urlopen(req, timeout=5) as resp:
            payload = json.loads(resp.read().decode("utf-8"))
            return payload.get("access_token")
    except Exception:
        return None

print("=== 1. Obtaining Keycloak JWT & Checking Availability, Metrics & Circuit Breakers ===")
token = get_token()
auth_headers = {"Authorization": f"Bearer {token}"} if token else {}
if token:
    ok("Obtained Keycloak JWT for authenticated observability & load tests")
else:
    print("  [WARN] Could not obtain Keycloak JWT; authenticated checks may return 401")

for name, base, has_cb in SERVICES:
    status, _, body, ms = http_get(f"{base}/actuator/health")
    if status == 200 and '"UP"' in body:
        ok(f"{name} /actuator/health is UP ({ms:.1f} ms)")
    else:
        fail(f"{name} /actuator/health returned status={status}")

    m_status, _, m_body, _ = http_get(f"{base}/actuator/metrics", headers=auth_headers)
    if m_status == 200 and '"names"' in m_body:
        ok(f"{name} /actuator/metrics exposed")
    else:
        fail(f"{name} /actuator/metrics unavailable (status={m_status})")

    if has_cb:
        cb_status, _, cb_body, _ = http_get(f"{base}/actuator/circuitbreakers", headers=auth_headers)
        if cb_status == 200 and "circuitBreakers" in cb_body:
            ok(f"{name} /actuator/circuitbreakers active")
        else:
            fail(f"{name} /actuator/circuitbreakers unavailable (status={cb_status})")

print("\n=== 2. Correlation ID Propagation & Gateway Fallback Check ===")
corr_id = f"perf-{uuid.uuid4().hex[:10]}"
fb_status, fb_headers, fb_body, _ = http_get(
    f"{GATEWAY}/fallback/course-service",
    headers={"X-Correlation-Id": corr_id},
)
fb_json = json.loads(fb_body) if fb_body.startswith("{") else {}
if fb_status == 503 and fb_json.get("error") == "SERVICE_UNAVAILABLE" and fb_json.get("correlationId") == corr_id:
    ok(f"Gateway fallback returns 503 SERVICE_UNAVAILABLE with corrId={corr_id}")
else:
    fail(f"Gateway fallback check failed (status={fb_status}, body={fb_body})")

print(f"\n=== 3. Concurrent Performance Benchmarks ({REQUESTS_PER_TARGET} reqs @ concurrency={CONCURRENCY}) ===")
BENCH_TARGETS = [
    ("registry-service",     "http://localhost:8761/actuator/health", False),
    ("gatway-service",       f"{GATEWAY}/actuator/health",            False),
    ("gurukul-ui",           "http://localhost:3000/",                False),
]
if token:
    BENCH_TARGETS.extend([
        ("auth-service (gw)",         f"{GATEWAY}/api/v1/companies",     True),
        ("course-service (gw)",       f"{GATEWAY}/api/v1/courses",       True),
        ("subscription-service (gw)", f"{GATEWAY}/api/v1/products",      True),
        ("quiz-service (gw)",         f"{GATEWAY}/api/v1/quizzes",       True),
        ("resource-service (gw)",     f"{GATEWAY}/api/v1/resources",     True),
        ("notes-api (gw)",            f"{GATEWAY}/api/v1/notes",         True),
    ])

header = f"{'Target':<26} {'Reqs':>5} {'OK%':>6} {'RPS':>7} {'Avg':>7} {'p50':>7} {'p95':>7} {'p99':>7} {'Max':>7}"
print(header)
print("-" * len(header))

for label, url, use_auth in BENCH_TARGETS:
    hdrs = dict(auth_headers) if use_auth else {}
    def one_call(_):
        h = dict(hdrs)
        h["X-Correlation-Id"] = f"bench-{uuid.uuid4().hex[:8]}"
        status, _, _, ms = http_get(url, headers=h)
        return status, ms

    wall_start = time.perf_counter()
    with concurrent.futures.ThreadPoolExecutor(max_workers=CONCURRENCY) as pool:
        results = list(pool.map(one_call, range(REQUESTS_PER_TARGET)))
    wall_s = max(time.perf_counter() - wall_start, 0.001)

    latencies = sorted(r[1] for r in results)
    ok_count = sum(1 for r in results if 200 <= r[0] < 400)
    err_5xx = sum(1 for r in results if r[0] == 0 or r[0] >= 500)
    ok_pct = (ok_count / len(results)) * 100.0
    rps = len(results) / wall_s
    avg_ms = statistics.mean(latencies)
    p50_ms = latencies[int(0.50 * (len(latencies) - 1))]
    p95_ms = latencies[int(0.95 * (len(latencies) - 1))]
    p99_ms = latencies[int(0.99 * (len(latencies) - 1))]
    max_ms = latencies[-1]

    print(f"{label:<26} {len(results):>5} {ok_pct:>5.1f}% {rps:>7.1f} {avg_ms:>6.1f}ms {p50_ms:>6.1f}ms {p95_ms:>6.1f}ms {p99_ms:>6.1f}ms {max_ms:>6.1f}ms")

    if err_5xx == 0 and p95_ms < 1000.0:
        passed += 1
    else:
        fail(f"{label} SLA failed (5xx/net={err_5xx}, p95={p95_ms:.1f}ms)")

print(f"\n=== Summary: {passed} passed, {failed} failed ===")
sys.exit(1 if failed > 0 else 0)
PY

# Gurukul Tutor - Microservices Platform

A modular, multi-tenant Java 27 & Spring Boot 4 microservices monorepo with React/Vite UI (`gurukul-ui`), API Gateway rate limiting & bot protection, Testcontainers + REST Assured functional tests, Grafana k6 load testing, and profile-based local/VPS deployment.

---

## Architecture Overview

```mermaid
flowchart TD
    Browser["Browser / Mobile Client"]
    Tunnel["Cloudflare Tunnel / VPS Reverse Proxy"]
    UI["Gurukul UI (Nginx :3000 / :80)<br/>Proxies /api/v1, /realms, /wbo, /minio"]
    GW["Gateway Service (:8080)<br/>Redis Rate Limiter + Bot Guard + JWT Revocation + Circuit Breakers"]
    Eureka["Registry Service (Eureka :8761)"]
    Keycloak["Keycloak IAM (:8081)<br/>Realm: gurukul"]
    Auth["Auth Service (:8040)<br/>PostgreSQL: authdb"]
    Course["Course Service (:8041)<br/>PostgreSQL: coursedb + MinIO"]
    Sub["Subscription Service (:8042)<br/>PostgreSQL: subscriptiondb"]
    Quiz["Quiz Service (:8043)<br/>MongoDB: quizdb"]
    Resource["Resource Service (:8044)<br/>MongoDB: resourcedb + Meilisearch + WBO + Sandbox"]
    Redis["Redis 7 (Cache, Rate Limit, Bot Guard, Token Revocation)"]
    Rabbit["RabbitMQ 4 (Async Domain Events)"]

    Browser --> Tunnel --> UI
    UI --> GW
    UI --> Resource
    GW -- "lb:// service discovery" --> Eureka
    GW --> Redis
    GW --> Keycloak
    GW --> Auth
    GW --> Course
    GW --> Sub
    GW --> Quiz
    GW --> Resource
    Auth --> Rabbit
    Course --> Rabbit
    Sub --> Rabbit
    Quiz --> Rabbit
    Resource --> Rabbit
```

### Core Services & Infrastructure

1. **`registry-service` (Port `8761`)**: Netflix Eureka service discovery server used by `gatway-service` (`lb://<service-name>`).
2. **`gatway-service` (Port `8080`)**: Spring Cloud Gateway (WebFlux) edge layer:
   - **Multi-Tenant Redis Rate Limiting (`RateLimitConfig`)**: Token-bucket isolation per `tenant:<company>:user:<principal>` (`100 req/s`, burst `200`) and strict per-IP rate limiting on `/api/v1/auth/**` & `/realms/**` (`5 req/s`, burst `15`), with fail-open fallback if Redis restarts.
   - **Bot & Brute-Force Login Guard (`LoginBruteForceGuardFilter`)**: Rejects missing/scanner `User-Agent` requests and blocks IPs exceeding failed login thresholds (`bot:block:ip:<ip>`) with `429 Too Many Requests` + `Retry-After` at the edge before traffic reaches Keycloak or `auth-service`.
   - **Redis Token Security (`RedisTokenSecurityFilter` & `POST /api/v1/gateway/session/revoke`)**: Instant JWT revocation check (`auth:revoked:<tokenKey>`) and short-lived session caching without hitting `auth-service` DB.
   - **Resilience4j Circuit Breakers & Bulkhead**: Per-service circuit breakers with `/fallback/{service}` (`503`) and `maxConcurrentCalls: 250`.
3. **`auth-service` (Port `8040`, PostgreSQL `authdb`)**: Multi-tenant companies, users, `Access` levels `1..5`, context switching, audit logs, and Keycloak sync.
4. **`course-service` (Port `8041`, PostgreSQL `coursedb`, MinIO)**: Company-isolated courses, modules, lessons, video uploads/streaming (`/media/**`), progress & certificates (`CERT-*`), and code sandbox.
5. **`subscription-service` (Port `8042`, PostgreSQL `subscriptiondb`)**: Platform products (`COURSE`, `NOTES`, etc.), B2B company enrollment, B2C student packages/items, and immutable `PurchaseOrder` audit history.
6. **`quiz-service` (Port `8043`, MongoDB `quizdb`)**: Quizzes, timed attempts, scoring/analytics, and reviews.
7. **`resource-service` (Port `8044`, MongoDB `resourcedb`)**: Notes & folders, course study materials (MinIO), attendance & calendar + 1-on-1 doubt slots, chat rooms (Rocket.Chat integration), search (Meilisearch), collaborative whiteboard (WBO), code sandbox, video signaling, and notifications.
8. **`gurukul-ui` (Port `3000` local / `80` prod)**: React + Vite SPA served by Nginx, with relative reverse proxies for `/api/v1/`, `/media/`, `/realms/`, `/wbo/`, and `/minio/`.
9. **Infrastructure (`infra/docker-compose.yml`)**: PostgreSQL 18, MongoDB 8, Redis 7, RabbitMQ 4, Keycloak 26.8.2, Meilisearch, MinIO, WBO Whiteboard, and Code Sandbox.

---

## Prerequisites

- **Java 27 SDK**
- **Docker** and **Docker Compose v2+**
- **Maven 3.9+** (or each service's `./mvnw` wrapper)
- **curl**, **jq**, **python3** (for smoke & performance scripts)

---

## Project Structure

```
gurukul-tutor/
├── Makefile                        # Automation: local-up, prod-up, test, smoke-test, perf-test, load-test
├── .env.local.example              # Local/dev environment profile template
├── .env.prod.example               # Production/VPS environment profile template
├── apps/
│   ├── docker-compose.yml          # Parameterized app stack + cloudflared
│   └── docker-compose.prod.yml     # Production override (closes internal ports, exposes UI only)
├── infra/
│   ├── docker-compose.yml          # Postgres, MongoDB, Redis, RabbitMQ, Keycloak, Meilisearch, MinIO, WBO, Sandbox
│   ├── k6/load-test.js             # Grafana k6 multi-tenant, rate-limit & bot-flood load test
│   ├── smoke-test.sh               # Infra, DB isolation & service health smoke tests
│   └── perf-test.sh                # Observability, circuit-breaker & concurrency benchmarks
├── gurukul-ui/
│   ├── Dockerfile                  # Nginx template with KEYCLOAK_PUBLIC_HOST envsubst
│   └── nginx.conf                  # Relative proxies (/api/v1, /realms, /wbo, /minio, /media)
├── registry-service/               # Port 8761 (Eureka)
├── gatway-service/                 # Port 8080 (Spring Cloud Gateway + Redis + Resilience4j)
├── auth-service/                   # Port 8040 (PostgreSQL: authdb)
├── course-service/                 # Port 8041 (PostgreSQL: coursedb)
├── subscription-service/           # Port 8042 (PostgreSQL: subscriptiondb)
├── quiz-service/                   # Port 8043 (MongoDB: quizdb)
└── resource-service/               # Port 8044 (MongoDB: resourcedb)
```

---

## Makefile Command Reference

### 1. Stack & Profile Lifecycle

| Command | Description |
| :--- | :--- |
| `make local-up` | Starts infra + all microservices + Cloudflare Tunnel (`https://gurukul73.dpdns.org`). |
| `make local-down` | Stops Cloudflare Tunnel + all microservices + infra. |
| `make local-prune` | Prunes local images, containers, and build cache (keeps DB volumes), then rebuilds via `local-up`. |
| `make local-reset` | Wipes all local containers, images, build cache, **and DB volumes**, then rebuilds from scratch via `local-up`. |
| `make up` / `make down` | Starts/stops infra + all microservices (without Cloudflare Tunnel). |
| `make prod-up` / `make prod-down` | Starts/stops the production stack using `.env.prod` + `apps/docker-compose.prod.yml`. |
| `make tunnel-up` / `make tunnel-down` / `make tunnel-logs` | Manage and inspect the `gurukul-cloudflare-service` container. |
| `make ps` / `make health` | Shows container status and `/actuator/health` across all services. |

### Docker Image & Container Naming Convention

| Layer | Image Pattern | Container Pattern | Examples |
| :--- | :--- | :--- | :--- |
| **Application Services** | `apps-<name>-service:latest` | `gurukul-<name>-service` | `apps-gatway-service` / `gurukul-gatway-service`, `apps-ui-service` / `gurukul-ui-service` |
| **Core Infrastructure** | `infra-<name>-service:latest` | `gurukul-<name>-service` | `infra-postgres-service` / `gurukul-postgres-service`, `infra-redis-service` / `gurukul-redis-service` |
| **Open-Source Add-ons** | `open-<name>-service:latest` | `gurukul-<name>-service` | `open-meilisearch-service` / `gurukul-meilisearch-service`, `open-cloudflare-service` / `gurukul-cloudflare-service` |

### 2. Testing, Observability & Load Testing

| Command | Description |
| :--- | :--- |
| `make test` | Runs unit, Testcontainers, and REST Assured functional tests across all services (`SERVICE=<name>` for one). |
| `make smoke-test` | Verifies Postgres, MongoDB per-service user isolation, Redis, RabbitMQ, Keycloak, MinIO, Meilisearch, WBO, and all services. |
| `make perf-test` | Checks `/actuator/metrics`, `/actuator/circuitbreakers`, correlation IDs, and concurrent throughput across all routes. |
| `make load-test` | Runs **Grafana k6** (`grafana/k6:latest` Docker) with 5,000 requests testing multi-tenant APIs, noisy-tenant `429` throttling, and bot login blocking. |
| `make load-test-100k` | Runs the full **1 lakh (100,000) request** Grafana k6 stress test (`TOTAL_REQUESTS=100000 VUS=100`). |

### 3. Testing with REST Assured & Testcontainers

Each API service (`auth-service`, `course-service`, `subscription-service`, `quiz-service`, `resource-service`, `gatway-service`) includes a package-protected `RestAssuredApiClient` and `*RestAssuredIntegrationTest` in `src/test/` covering all REST endpoints against ephemeral Testcontainers (`postgres:18-alpine`, `mongo:8`, `rabbitmq:4-management-alpine`, `cgr.dev/chainguard/minio:latest`, `quay.io/keycloak/keycloak:26.8.2`):

```bash
make auth-service-test
make course-service-test
make subscription-service-test
make quiz-service-test
make resource-service-test
make gatway-service-test
```

---

## Deploying to a Private VPS (Hostinger, DigitalOcean, Hetzner, etc.)

### Step 1: Prepare the VPS
1. Provision an Ubuntu/Debian VPS (recommended: **4 vCPU / 8 GB RAM+** for all microservices + infra) with Docker & Docker Compose v2 installed.
2. Clone the repository on the VPS:
   ```bash
   git clone <your-repo-url> gurukul-tutor
   cd gurukul-tutor
   ```

### Step 2: Configure the Production Environment (`.env.prod`)
1. Copy the production template and edit all secrets and your domain:
   ```bash
   cp .env.prod.example .env.prod
   nano .env.prod
   ```
2. Set your domain and strong passwords in `.env.prod`:
   - `PUBLIC_DOMAIN=yourdomain.com`
   - `KEYCLOAK_HOSTNAME=yourdomain.com`
   - `KEYCLOAK_PUBLIC_HOST=yourdomain.com`
   - `KEYCLOAK_ISSUER_URI=https://yourdomain.com/realms/gurukul`
   - `CORS_ALLOWED_ORIGINS=https://yourdomain.com`
   - Replace every `CHANGE_ME_*` secret (`KEYCLOAK_ADMIN_PASSWORD`, `MEDIA_SIGNING_SECRET`, `MINIO_ROOT_PASSWORD`, `MEILI_MASTER_KEY`, `WBO_AUTH_SECRET`, `JITSI_APP_SECRET`).

### Step 3: Choose How to Expose HTTPS

#### Option A: Using Cloudflare Tunnel (Recommended — Zero Open Inbound Ports)
1. Keep your VPS firewall locked down (only SSH port `22` open via `ufw allow 22 && ufw enable`).
2. Add your Cloudflare Tunnel token (`CLOUDFLARE_TUNNEL_TOKEN=...`) to `.env.prod`.
3. In Cloudflare Zero Trust → Tunnels → Routes, point `yourdomain.com` → `http://gurukul-ui:80`.
4. Start the stack and tunnel:
   ```bash
   make prod-up
   ENV_FILE=.env.prod docker compose --env-file .env.prod -f apps/docker-compose.yml -f apps/docker-compose.prod.yml up -d cloudflared
   ```

#### Option B: Direct VPS Public IP with Caddy / Nginx + Let's Encrypt
1. Point your domain's DNS `A` record to your VPS public IP (`80` and `443` open in `ufw`).
2. Start the production stack (which binds `gurukul-ui` on port `80` and keeps all DBs, Redis, RabbitMQ, and backend services private on `gurukul-net`):
   ```bash
   make prod-up
   ```
3. Put **Caddy** (automatic HTTPS) or **Nginx + Certbot** on the host in front of `http://127.0.0.1:80` (or bind `gurukul-ui` behind your host reverse proxy) so all traffic terminates TLS cleanly on `https://yourdomain.com`.

### Step 4: Verify the Deployment
```bash
make smoke-test
make perf-test
```
Then open `https://yourdomain.com` and confirm login (`/realms/gurukul/...`), APIs (`/api/v1/...`), Whiteboard (`/wbo/`), and MinIO media (`/minio/...`) all load over HTTPS.

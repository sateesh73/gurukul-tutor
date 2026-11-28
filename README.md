# Gurukul Tutor - Microservices Platform

A modular, multi-tenant Java 27 & Spring Boot 4 microservices monorepo designed for the **Gurukul Tutor** educational and learning platform.

---

## Architecture Overview

```mermaid
flowchart TD
    Client["Client / API Consumer / Postman"]
    Keycloak["Keycloak IAM (Port 8081)<br/>Realm: gurukul"]
    AuthService["Auth Service (Port 8040)<br/>Spring Boot 4.1.2 / Java 27"]
    CourseService["Course Service (Port 8041)<br/>Spring Boot 4.2.0 / Java 27"]
    SubService["Subscription Service (Port 8042)<br/>Spring Boot 4.2.0 / Java 27"]
    Postgres["PostgreSQL 18 (Port 5432)<br/>DB: authdb"]
    MongoCourse["MongoDB 8 (Port 27017)<br/>DB: coursedb (courseuser)"]
    MongoSub["MongoDB 8 (Port 27017)<br/>DB: subscriptiondb (subscriptionuser)"]
    Testcontainers["Testcontainers (Docker)<br/>postgres:18-alpine, mongo:8, keycloak:26.8.2"]

    Client -- "1. Authenticate (Password / Client Credentials)" --> Keycloak
    Keycloak -- "2. Signed JWT (sub, roles, company_id)" --> Client
    Client -- "3. Bearer JWT" --> AuthService
    Client -- "3. Bearer JWT" --> CourseService
    Client -- "3. Bearer JWT" --> SubService
    AuthService -- "Validates Token via JWKS" --> Keycloak
    CourseService -- "Validates Token via JWKS" --> Keycloak
    SubService -- "Validates Token via JWKS" --> Keycloak
    AuthService --> Postgres
    CourseService --> MongoCourse
    SubService --> MongoSub
    AuthService -. "Tests" .-> Testcontainers
    CourseService -. "Tests" .-> Testcontainers
    SubService -. "Tests" .-> Testcontainers
```

### Core Backend Services

1. **`auth-service` (Port `8040`)**:
   - **Spring Boot 4.1.2** on **Java 27** with **PostgreSQL 18**.
   - Package-by-feature structure (`company`, `user`, `security`, `config`, `web`, `dto`, `exception`) with package-protected internals.
   - Multi-tenant company & user management, `Access` levels `1..5` (`ADMIN`, `ASSOCIATE`, `TEACHER`, `STUDENT`, `TEMP`), and automatic company admin provisioning via `CompanyCreatedEvent`.
   - Dual-channel JWT validation and custom JSON `401` / `403` error handlers.

2. **`course-service` (Port `8041`)**:
   - **Spring Boot 4.2.0** on **Java 27** with **MongoDB 8** (`coursedb` / `courseuser`).
   - Package-by-feature structure (`course`, `progress`, `security`, `web`, `dto`, `exception`) with package-protected internals.
   - Company-isolated Course CRUD, lifecycle (`DRAFT`, `PUBLISHED`, `ARCHIVED`), curriculum modules & lessons (`TEXT`, `VIDEO`, `PDF`, `QUIZ`, `LIVE`), multipart video upload & storage (`LessonStorageService`), batch/cohort filtering, instructor ownership scoping, and student progress & certificate generation (`CERT-*`).
   - Hardened security with `RoleHierarchy`, explicit CORS, security headers, and `/actuator/health` & `/actuator/info` public access.

3. **`subscription-service` (Port `8042`)**:
   - **Spring Boot 4.2.0** on **Java 27** with **MongoDB 8** (`subscriptiondb` / `subscriptionuser`).
   - Package-by-feature structure (`product`, `subscription`, `security`, `web`, `dto`, `exception`) with package-protected internals.
   - **Platform Products** (`COURSE`, `NOTES`, `ONLINE_VIDEO`, etc.) managed exclusively by **Gurukul Admin** (`ROLE_GURUKUL_ADMIN` or `ROLE_ADMIN` in company `1`).
   - **Two-Tier Subscriptions**:
     - **Company (B2B)**: Companies enroll in platform products; Gurukul Admin manages/cancels platform subscriptions.
     - **Student (B2C)**: Students subscribe to `SILVER`/`GOLD`/`PLATINUM` packages or purchase standalone items (`NONE`) only after their company has acquired that product.
   - Immutable `PurchaseOrder` audit trail, `[AUDIT]` logging, `Cache-Control: no-store`, CSP, `Referrer-Policy: no-referrer`, and `sub` claim validation.

4. **Infrastructure (`infra/`)**:
   - **PostgreSQL 18** (`postgres:18-alpine`): relational storage for `auth-service` (`init-db/01-init.sql`).
   - **MongoDB 8** (`mongo:8`): isolated per-service databases and least-privilege users (`init-mongo/01-init.js` creates `courseuser` on `coursedb` and `subscriptionuser` on `subscriptiondb`).
   - **Keycloak 26.8.2** (`quay.io/keycloak/keycloak:26.8.2`): OIDC identity and access management on port `8081`.
   - **Smoke Test (`infra/smoke-test.sh`)**: verifies PostgreSQL, MongoDB per-service user authentication & cross-DB isolation, Keycloak OIDC discovery, and service `/actuator/health` endpoints.

---

## Prerequisites

- **Java 27 SDK** (managed via SDKMAN recommended)
- **Docker** and **Docker Compose v2+**
- **Maven 3.9+** (or use each service's `./mvnw` wrapper)
- **curl** and **jq** (for API & health testing)

---

## Project Structure

```
gurukul-tutor/
├── Makefile                       # Root automation for build, test, smoke-test, and docker operations
├── README.md                      # Platform documentation
├── apps/
│   └── docker-compose.yml         # Backend services deployment (8040, 8041, 8042)
├── infra/
│   ├── docker-compose.yml         # PostgreSQL 18, MongoDB 8, Keycloak 26.8.2
│   ├── init-db/
│   │   └── 01-init.sql            # PostgreSQL DDL schema initialization
│   ├── init-mongo/
│   │   └── 01-init.js             # MongoDB per-service DBs & least-privilege users
│   ├── smoke-test.sh              # Infra & service health/isolation smoke tests
│   └── README.md                  # Infrastructure guide
├── auth-service/                  # Port 8040 (PostgreSQL)
│   ├── Dockerfile
│   ├── pom.xml
│   └── src/
├── course-service/                # Port 8041 (MongoDB: coursedb)
│   ├── Dockerfile
│   ├── pom.xml
│   └── src/
└── subscription-service/          # Port 8042 (MongoDB: subscriptiondb)
    ├── Dockerfile
    ├── pom.xml
    └── src/
```

---

## Monorepo Microservices & Makefile Architecture

The root [Makefile](file:///home/sateesh/Projects/gurukul-tutor/Makefile) auto-detects every Maven microservice containing a `pom.xml` (`auth-service`, `course-service`, `subscription-service`) and generates lifecycle targets (`<service>-up`, `<service>-down`, `<service>-build`, `<service>-test`, `<service>-clean`, `<service>-run`, `<service>-logs`, `<service>-restart`).

### Command Reference

#### 1. Global Commands

| Command | Description |
| :--- | :--- |
| `make up` | Starts infrastructure (PostgreSQL, MongoDB, Keycloak) and all application containers. |
| `make down` | Stops and removes all application and infrastructure containers. |
| `make restart` | Clean restart of the entire stack. |
| `make test` | Runs Testcontainers unit, integration, and E2E tests across **all** backend services. |
| `make build` | Packages JARs and builds Docker images across **all** microservices. |
| `make clean` | Cleans `target/` directories across **all** microservices. |
| `make ps` | Displays status of all infrastructure and application containers. |
| `make health` | Queries `/actuator/health` on ports `8040`, `8041`, and `8042`. |

#### 2. Infrastructure Commands

| Command | Description |
| :--- | :--- |
| `make infra-up` / `make infra` | Starts `gurukul-postgres`, `gurukul-mongodb`, and `gurukul-keycloak`. |
| `make infra-down` | Stops infrastructure containers. |
| `make infra-restart` | Restarts infrastructure containers. |
| `make infra-logs` | Streams live logs from infrastructure containers. |
| `make infra-ps` | Displays status of infrastructure containers. |
| `make smoke-test` | Verifies PostgreSQL, MongoDB per-service user isolation, Keycloak OIDC, and service health. |

#### 3. Per-Service Lifecycle Commands (`<service>-<action>`)

Replace `<service>` with `auth-service`, `course-service`, or `subscription-service`:

```bash
make course-service-test          # Run course-service Testcontainers suite
make subscription-service-test    # Run subscription-service Testcontainers suite
make auth-service-up              # Start auth-service container (and infra)
make test SERVICE=course-service  # Run tests for a specific service
```

#### 4. Developer & Token Helpers

| Command | Description |
| :--- | :--- |
| `make keycloak-token-client` | Fetches a signed Keycloak JWT using `client_credentials` grant. |
| `make keycloak-token-user` | Fetches a signed Keycloak JWT using `password` grant for user `sateesh`. |
| `make keycloak-init-user` | Provisions default admin user `sateesh` with `ADMIN` & `GURUKUL_ADMIN` roles in Keycloak. |

---

## Authentication, Role Hierarchy & Multi-Tenancy

### Role Hierarchy & Access Levels

- `GURUKUL_ADMIN` (Platform Superadmin — manages partner companies, platform products, and cross-company subscriptions)
- `ADMIN (1)` > `ASSOCIATE (2)` > `TEACHER (3)` > `STUDENT (4)` > `TEMP (5)`

### Company Data Isolation

- Every service extracts the immutable user ID from the JWT `sub` claim and tenant boundary from the `company_id` claim.
- **`auth-service`**: Users and companies are isolated per `company_id`; only Gurukul Admin can register or list all companies.
- **`course-service`**: Courses, lessons, and student progress are strictly scoped by `companyId`. Access levels `1..3` (`ADMIN`, `ASSOCIATE`, `TEACHER`) can mutate courses/lessons; `TEACHER` mutations are further scoped to assigned `instructorIds`; students only see `PUBLISHED` courses within their own company.
- **`subscription-service`**: Only Gurukul Admin can create/update platform `Product`s or cancel company subscriptions. Company Admins enroll their company in a product; students under that company can only subscribe to packages or purchase items under products their company has actively acquired.

---

## API Endpoints

### `auth-service` (`http://localhost:8040`)

| Method | Endpoint | Description | Access |
| :--- | :--- | :--- | :--- |
| `GET` | `/actuator/health`, `/actuator/info` | Health & metadata | Public |
| `GET` | `/api/v1/auth/me` | Current user profile from JWT claims | Authenticated |
| `GET`, `POST`, `PUT`, `DELETE` | `/api/v1/users/**` | Company-scoped user management | Authenticated |
| `GET`, `POST`, `PUT`, `DELETE` | `/api/v1/companies/**` | Company management (`POST`/`DELETE`: Gurukul Admin) | Authenticated |

### `course-service` (`http://localhost:8041`)

| Method | Endpoint | Description | Access |
| :--- | :--- | :--- | :--- |
| `GET` | `/actuator/health`, `/actuator/info` | Health & metadata (`ADMIN` for other `/actuator/**`) | Public |
| `GET` | `/api/v1/courses`, `/api/v1/courses/page`, `/api/v1/courses/{courseId}` | List/get company courses (filters: `?subscriptionPackage=`, `?batchId=`) | Authenticated |
| `POST`, `PUT`, `DELETE` | `/api/v1/courses/**` | Create, update, delete company courses | `TEACHER`+ (levels 1–3) |
| `PATCH` | `/api/v1/courses/{courseId}/status?status=PUBLISHED\|DRAFT\|ARCHIVED` | Transition course lifecycle status | `TEACHER`+ (levels 1–3) |
| `GET` | `/api/v1/courses/{courseId}/lessons/{lessonId}/content` | Fetch text content & media access URL | Authenticated |
| `GET` | `/api/v1/courses/{courseId}/modules/{moduleId}/lessons/**` | List or fetch lessons in a module | Authenticated |
| `POST`, `PUT`, `DELETE` | `/api/v1/courses/{courseId}/modules/{moduleId}/lessons/**` | Create/update/delete `TEXT` or `VIDEO` lessons | `TEACHER`+ (levels 1–3) |
| `POST` | `/api/v1/courses/{courseId}/modules/{moduleId}/lessons/upload` | Multipart video upload (`file`, `title`, `durationMinutes`, `preview`, `textContent`) | `TEACHER`+ (levels 1–3) |
| `POST` | `/api/v1/courses/{courseId}/modules/{moduleId}/lessons/{lessonId}/video` | Replace video on an existing lesson | `TEACHER`+ (levels 1–3) |
| `POST` | `/api/v1/progress/courses/{courseId}/lessons/{lessonId}/complete` | Mark lesson complete & issue `CERT-*` at 100% | Authenticated |
| `GET` | `/api/v1/progress/courses/{courseId}`, `/api/v1/progress/me` | View course or overall student progress | Authenticated |

### `subscription-service` (`http://localhost:8042`)

| Method | Endpoint | Description | Access |
| :--- | :--- | :--- | :--- |
| `GET` | `/actuator/health`, `/actuator/info` | Health & metadata (`ADMIN` for other `/actuator/**`) | Public |
| `GET` | `/api/v1/products` | List active platform products (all for Gurukul Admin) | Authenticated |
| `POST`, `PUT` | `/api/v1/products/**` | Create or update platform products & pricing | **Gurukul Admin** |
| `POST` | `/api/v1/subscriptions/companies/enroll` | Enroll caller's company in a platform product | `ADMIN` |
| `GET` | `/api/v1/subscriptions/companies/me`, `.../products/{code}/active` | View caller's company product subscriptions | Authenticated |
| `GET`, `DELETE` | `/api/v1/subscriptions/admin/companies/{companyId}/**` | Inspect or cancel any company's product subscription | **Gurukul Admin** |
| `POST` | `/api/v1/subscriptions/students/packages` | Student subscribes to `SILVER`/`GOLD`/`PLATINUM` for a product | Authenticated |
| `POST` | `/api/v1/subscriptions/students/items` | Student purchases standalone item (e.g., `NONE` course) | Authenticated |
| `DELETE` | `/api/v1/subscriptions/students/products/{code}/package` | Cancel student package (retains purchased items) | Authenticated |
| `GET` | `/api/v1/subscriptions/students/me`, `.../access` | View student subscriptions & check item access | Authenticated |
| `GET` | `/api/v1/subscriptions/me/orders` | View user's `PurchaseOrder` audit history | Authenticated |

---

## Live Testing with Keycloak Tokens

```bash
# 1. Test unauthenticated request (expect 401)
curl -i http://localhost:8040/api/v1/users

# 2. Obtain a JWT token
TOKEN=$(make keycloak-token-client)
USER_TOKEN=$(make keycloak-token-user)

# 3. Call protected endpoints across services
curl -i -H "Authorization: Bearer $USER_TOKEN" http://localhost:8040/api/v1/auth/me
curl -i -H "Authorization: Bearer $USER_TOKEN" http://localhost:8041/api/v1/courses
curl -i -H "Authorization: Bearer $USER_TOKEN" http://localhost:8042/api/v1/products
```

---

## Testing with Testcontainers

All three backend services run unit, integration, and real-Keycloak E2E functional tests against ephemeral Docker containers via Testcontainers (`postgres:18-alpine`, `mongo:8`, `quay.io/keycloak/keycloak:26.8.2`):

```bash
# Run all backend test suites
make test

# Or per service
make auth-service-test
make course-service-test
make subscription-service-test

# Verify running Docker infrastructure & MongoDB per-service user isolation
make smoke-test
```

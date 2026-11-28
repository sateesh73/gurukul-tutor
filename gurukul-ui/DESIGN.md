# Gurukul Tutor UI — Architecture & Design Document

## 1. Design System (Google Stitch — *Clarity Academic*)

Extracted directly from `stitch_gurukul_tutor_dashboard/gurukul_tutor_design_system.md`:

- **Theme**: Light-first **Warm Editorial Minimalism** with full **Espresso-Plum Dark Mode** (`class="dark"`).
  - **Light Palette**: Canvas `#FFF8F8`, Surface Lowest `#FFFFFF`, Surface Low `#FEF0F2`, Primary `#400D21` / `#5B2336`, Secondary `#76555E`, Outline Variant `#D6C1C5`, Text `#201A1B` / `#524346`.
  - **Dark Palette**: Canvas `#181213`, Surface Lowest `#120D0E`, Surface Low `#201A1B`, Primary `#FFB1C6` (`on-primary: #541D30`), Primary Container `#5B2336`, Outline Variant `#524346`, Text `#ECDFE1` / `#D6C1C5`.
  - **Semantic Status**: Success `#15803D` (`#DCFCE7`), Warning `#B45309` (`#FEF3C7`), Error `#BA1A1A` (`#FFDAD6`).
- **Typography**:
  - `Mulish` (`font-display`) for KPIs and page headlines (`tabular-nums`).
  - `Instrument Sans` (`font-sans`) for body copy, tables, and form controls.
  - `Source Code Pro` (`font-mono`) for service ports, IDs, and API paths.
- **Layout**: Persistent `240px` left navigation rail on `lg+` (slide-over drawer on mobile), max-width `1440px` workspace, `24px` grid gutters, tonal elevation over heavy shadows.

---

## 2. Frontend Modular Architecture (Microservice-Aligned)

```
gurukul-ui/src/
├── shared/
│   ├── api/
│   │   └── apiClient.ts          # Common HTTP client for all microservices (Bearer JWT, 401/403, multipart)
│   ├── components/               # Reusable Stitch UI primitives (Button, Card, Badge, Input, ThemeToggle)
│   ├── layout/
│   │   └── DashboardLayout.tsx   # 240px role-aware navigation rail + header + mobile drawer
│   └── theme/
│       └── ThemeProvider.tsx     # Light/dark theme state persisted in localStorage
└── modules/
    ├── auth/                     # Phase 1: auth-service (:8040) + Keycloak (:8081)
    │   ├── types.ts
    │   ├── authApi.ts
    │   ├── AuthContext.tsx       # JWT decoding, Access levels 1..5, Gurukul Admin vs Company Admin
    │   ├── ProtectedRoute.tsx    # Route & role/access-level guards
    │   ├── LoginPage.tsx         # Sign In page
    │   ├── SignUpPage.tsx        # Sign Up / Registration page
    │   ├── GurukulAdminDashboardPage.tsx   # Platform Superadmin dashboard
    │   └── CompanyAdminDashboardPage.tsx   # Tenant Company Admin dashboard
    ├── courses/                  # Phase 2: course-service (:8041)
    └── subscriptions/            # Phase 3: subscription-service (:8042)
```

---

## 3. Role-Based Access & Dashboards

| Role / Access Level | Landing Dashboard | Capabilities |
| :--- | :--- | :--- |
| **Gurukul Admin** (`ROLE_GURUKUL_ADMIN` or `ROLE_ADMIN` in `company_id=1`) | `/admin/dashboard` | Manage all partner companies, register new institutions, manage platform products & pricing, monitor all microservices. |
| **Company Admin** (`ROLE_ADMIN` in `company_id != 1`) | `/company/dashboard` | Manage own institution's users (Associate/Teacher/Student), enroll in platform products, oversee company courses. |
| **Associate / Teacher** (`Access 2..3`) | `/courses` | Create/publish courses, upload text/video lessons, manage assigned batches. |
| **Student / Temp** (`Access 4..5`) | `/courses` | Browse published company courses, subscribe to packages, complete lessons & earn certificates. |

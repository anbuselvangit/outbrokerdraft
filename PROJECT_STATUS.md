# OUTBROKER — Project Status & Engineering Audit

> **Document Policy**: This report reflects verified repository state based on direct source-code inspection and executed builds/tests. Automation (`.github/workflows/update-project-status.yml` via `scripts/update-project-status.mjs`) updates **only** the four `AUTO-STATUS` marker blocks (`META`, `CI_EVIDENCE`, `RECENT_COMMITS`, `AUDIT_HISTORY`). All curated engineering sections below are strictly preserved and **features are never automatically promoted to Completed without implementation and verification evidence**.

<!-- AUTO-STATUS:META:START -->
| Metadata Field | Value |
| :--- | :--- |
| **Report Last Updated (UTC)** | `2026-12-08T16:24:27Z` |
| **Git Branch** | `main` |
| **Inspected Git Commit Hash** | `87b19288a9fb860652d4ef5c64c21ac454c49f01` |
| **Inspected Commit Date (UTC)** | `2026-12-08T21:49:37+05:30` |
| **Inspected Commit Author** | `Anbuselvan sundar` |
| **Last Recorded Upstream Baseline Commit** | `0e374dde5b8ae7c152538434f113fb18983347cd` (`2026-12-07`, from `OUTBROKER_PHASE2_TEST_REPORT.md`) |
| **Update Source** | [GitHub Actions Run #48104545078](https://github.com/anbuselvangit/outbrokerdraft/actions/runs/48104545078) |

### Component Versions (Parsed From Repository Manifests)

| Component | Manifest Source | Version / Runtime |
| :--- | :--- | :--- |
| **Backend Artifact** | `outbroker-backend/pom.xml` | `0.2.0-SNAPSHOT` (Spring Boot `3.4.2`, Java `21`) |
| **Backend Runtime Tag** | `outbroker-backend/src/main/resources/application.yml` | `0.5.0-live-verification` |
| **Admin Web Console** | `outbroker-admin-web/package.json` | `1.0.0` (React `19.0.0`, Vite `7.3.0`, TypeScript `5.8.3`, Vitest `5.1.2`) |
| **Android Customer App** | `app/build.gradle.kts` | `versionName = "1.0"` (`versionCode = 1`, `applicationId = com.aistudio.outbroker.rqvknm`, `compileSdk = 36`, `minSdk = 24`) |
<!-- AUTO-STATUS:META:END -->

---

## Project Overview

**OUTBROKER** is a zero-brokerage, multi-platform real estate marketplace and moderation platform structured as a three-tier monorepo:

1. **Android Customer Application (`app/`)**: Kotlin + Jetpack Compose + Material 3 + Room + Retrofit/Moshi + CameraX app for buyers, tenants, and property owners (`BUYER`, `TENANT`, `OWNER`). Supports property browsing, listing creation, and live on-site CameraX photo verification with GPS geofence telemetry. Admin functionality is intentionally isolated out of the customer APK.
2. **Spring Boot Backend API (`outbroker-backend/`)**: Java 21 + Spring Boot 3.4.2 REST API with PostgreSQL + PostGIS, Flyway migrations (`V1`–`V6`), JWT access/refresh token authentication with strict `CUSTOMER` vs `ADMIN` audience separation, optional Cloudflare Access RS256 verification on `/api/v1/admin/**`, private S3/R2 (and non-prod local) photo/document storage, live verification challenge/upload validation, single-designated-ADMIN approval governance, and database-driven Dynamic Moderator RBAC.
3. **Admin Web Console (`outbroker-admin-web/`)**: React 19 + TypeScript + Vite + Tailwind CSS + Leaflet PWA for the designated `ADMIN` and authorized `MODERATOR` accounts. Provides KPI dashboard, property approval queue, live verification photo/GPS review, user management, reported listing moderation, analytics, audit logs, dynamic moderator permission management, and permission request workflows.

---

## Current Development Status

### Verification Taxonomy (Used Strictly Throughout This Report)

Every capability in this report is classified using five distinct, non-overlapping verification levels:

| Verification Tier | Definition |
| :--- | :--- |
| **Implemented** | Source code, schema, or UI exists in the repository, but automated execution has not yet proven it works. |
| **Unit Tested** | Verified by isolated JVM/Robolectric/Vitest/JUnit unit tests (mocked network, storage, or database boundaries explicitly noted). |
| **Integration Tested** | Verified against real Spring context, Flyway migrations, and PostgreSQL/PostGIS (e.g., Testcontainers). |
| **Runtime Verified** | Verified end-to-end across running Android/Admin Web clients talking to a live Spring Boot backend and database. |
| **Not Tested** | Blocked by missing environment toolchain/runtime, compile failure in test suite, or missing automated tests. |

### Overall Status Summary

| Subsystem | Implementation Status | Highest Verified Tier | Current Blocker / Risk |
| :--- | :--- | :--- | :--- |
| **Android Customer App (`app/`)** | Substantially implemented (8 Compose screens, CameraX live verification, Moshi error parsing, Room local DB) | **Unit Tested** (`38/38` JVM/Robolectric tests PASS; debug APK compiles) | **Not Runtime Verified** against live backend; several customer workflows (enquiries, visits, favourites, password reset) remain local Room-only; `GET /properties/{id}` missing on backend. |
| **Admin Web Console (`outbroker-admin-web/`)** | Substantially implemented (15 pages including V6 Moderator RBAC & Verification Review) | **Unit Tested** (`19/19` Vitest tests PASS with mocked `fetch`; `tsc -b && vite build` PASS) | **Critical API contract drift** between `adminModeratorApi.ts` and `AdminModeratorController.java` masked by mocked unit tests; **Not Runtime Verified**. |
| **Spring Boot Backend (`outbroker-backend/`)** | Core + V5 live verification + V6 dynamic moderator RBAC implemented | **Not Tested** locally (`mvn` & `docker` unavailable in workspace) | **Confirmed compile-breaking test drift** in `ModeratorPermissionServiceTest.java`; missing `/admin/documents/{id}/content`, `/properties/{id}`, and account erasure endpoints. |
| **Database & Flyway Migrations** | PostgreSQL `V1`–`V6` & `postgres-local` `V1/V5/V6` written | **Not Tested** locally (no Docker/PostgreSQL in workspace) | `mysql/` and `sqlserver/` migrations remain at `V1` only; V5/V6 schema and triggers have not yet been executed against a live PostgreSQL instance in this environment. |

### Module-by-Module Status & Verification Matrix

| Module / Capability | Backend (`outbroker-backend`) | Admin Web (`outbroker-admin-web`) | Android (`app`) | Highest Verification Tier | Gap Summary |
| :--- | :--- | :--- | :--- | :--- | :--- |
| **Customer Auth (JWT + Refresh)** | Implemented (`CustomerAuthController`, `AuthService`) | N/A | Implemented (`AuthScreens`, `OutbrokerSpringApi`) | **Unit Tested** (Android) / **Not Tested** (Backend) | Backend tests not executed; password reset is local-only on Android. |
| **Admin Auth, Bootstrap & Single-ADMIN Enforcement** | Implemented (`AdminAuthController`, `AdminSecurityService`, DB partial unique index) | Implemented (`AdminLoginPage`, `AdminSetupPage`, `AdminAuthContext`) | Excluded by design (`CustomerAppIsolationTest`) | **Unit Tested** (Admin Web mocked + Android isolation) | Backend `AdminSecurityAndApprovalTest` not executed locally. |
| **Cloudflare Access RS256 Edge Guard** | Implemented (`CloudflareAccessFilter`) | N/A (header/cookie transparent) | N/A | **Not Tested** locally (`CloudflareAccessFilterTest` not run) | Requires live Cloudflare Access team domain & audience in prod. |
| **Property Listing CRUD & Public Search** | Partial (`POST/PUT/DELETE/mine/search`; missing `GET /properties/{id}` & `propertyType` filter) | Implemented (`PropertiesPage`, `PropertyReviewPage`) | Implemented (`MarketplaceScreens`, `PropertyDetailScreen`, `PostPropertyScreen`) | **Unit Tested** (Android & Admin Web mocked) | `GET /api/v1/properties/{id}` missing on backend; search ignores `propertyType`. |
| **Live CameraX Photo & GPS Geofence Verification (V5)** | Implemented (`VerificationController`, `LiveVerificationService`, `GeofenceValidationService`) | Implemented (`VerificationReviewPage` with Leaflet map & signed image stream) | Implemented (`LiveVerificationScreen`, CameraX-only, no gallery upload, Moshi error parsing) | **Unit Tested** (Android `GeofenceAndSecurityUnitTest` + `LivePhotoVerificationSecurityTest`; Admin Web `AdminVerificationReview.test.tsx` mocked) | Backend `GeofenceValidationServiceTest` & `LiveVerificationPostgresIntegrationTest` not executed locally; **Not Runtime Verified**. |
| **Manual Property Approval Queue (Single-ADMIN Only)** | Implemented (`AdminApprovalController`, `AdminPropertyApprovalService`) | Implemented (`PendingApprovalPage`, `PropertyReviewPage`) | Displays status badges only | **Unit Tested** (Admin Web mocked) | Missing `GET /api/v1/admin/documents/{documentId}/content` binary streaming handler. |
| **Dynamic Moderator RBAC & Permission Requests (V6)** | Implemented (`AdminModeratorController`, `ModeratorPermissionService`, `DynamicPermissionEvaluator`, V6 tables/triggers) | Implemented (`ModeratorsPage`, `PermissionRequestsPage`, `MyPermissionRequestsPage`, `adminModeratorApi.ts`) | N/A | **Unit Tested** (Admin Web mocked **only** — backend test has compile errors) | **Severe route & DTO mismatch** between `adminModeratorApi.ts` and `AdminModeratorController.java`; `ModeratorPermissionServiceTest.java` has compile errors. |
| **User Management, Reports, Analytics & Audit Logs** | Implemented (`AdminUserController`, `AdminReportController`, `AdminAnalyticsController`, `AdminAuditController`, `AdminSettingsController`) | Implemented (`UsersPage`, `ReportedPropertiesPage`, `AnalyticsPage`, `ActivityLogsPage`, `SettingsPage`) | Report submission implemented | **Unit Tested** (Admin Web mocked) | No live end-to-end backend verification. |
| **Favourites, Enquiries, Visit Scheduling, Ownership Docs** | **Not Implemented** (no REST controllers or sync APIs) | Not applicable | Implemented in **local Room SQLite only** | **Unit Tested** (Android local Room) | Zero backend persistence or cross-device sync. |
| **Account Erasure (GDPR / Play Data Deletion)** | Service implemented (`AccountErasureService`), **no HTTP controller** | Not implemented | Not implemented | **Implemented** (service only) / **Not Tested** | No REST endpoint, no UI trigger. |

---

## Completed Tasks

> Only items supported by both actual implementation in the repository and executed verification evidence are listed here. Each entry explicitly states its highest achieved verification tier.

1. **Android Debug Build & Customer Isolation Architecture** — **Unit Tested** (`compile_applet` PASS; `CustomerAppIsolationTest` 5/5 PASS). Customer app cleanly excludes admin UI/routes from navigation and manifest flows.
2. **Android Live CameraX Verification UI & Client-Side Security Checks** — **Unit Tested** (`GeofenceAndSecurityUnitTest` 10/10 PASS; `LivePhotoVerificationSecurityTest` 4/4 PASS). Enforces CameraX-only capture (no gallery picker), GPS accuracy/freshness checks, haversine distance validation, and Moshi structured HTTP error parsing (`400`, `401`, `403`, `413`, `415`, `500`).
3. **Android Core Local Audit, Password Visibility & Room Test Suite** — **Unit Tested** (`OutbrokerAuditTest` 12/12 PASS; `PasswordVisibilityTest` 5/5 PASS; `ExampleRobolectricTest` 1/1 PASS; `ExampleUnitTest` 1/1 PASS).
4. **Admin Web Production Bundle & TypeScript Compilation** — **Unit Tested** (`tsc -b && vite build` PASS in `5.21s`, 1,627 modules transformed).
5. **Admin Web PWA Security, Session Hardening & Single-Flight Refresh** — **Unit Tested** (`AdminPwaAndSecurity.test.tsx` 8/8 PASS; `AdminModule1.test.tsx` 3/3 PASS — mocked `fetch`). Covers in-memory token storage, proactive refresh, single-flight 401 deduplication, immediate state wipe on 401/403, and deferred SW reload during open approval modals.
6. **Admin Web Approval Queue, Governance Modules & Verification Review UI** — **Unit Tested** (`AdminApprovalQueue.test.tsx` 2/2 PASS; `AdminGovernanceModules.test.tsx` 1/1 PASS; `AdminVerificationReview.test.tsx` 2/2 PASS — mocked `fetch`). Includes private photo Bearer fetch with `no-store`, Leaflet GPS map, and strict single-ADMIN approval controls.
7. **Admin Web Dynamic Moderator RBAC UI Components** — **Unit Tested** (`AdminModeratorRbac.test.tsx` 3/3 PASS — mocked `fetch`; note API contract mismatch with backend documented in *Bugs and Known Issues*).

---

## Partially Completed Tasks

1. **Dynamic Moderator RBAC & Permission Request System (V6)** — **Implemented** (Backend + DB V6 + Admin Web) / **Unit Tested** (Admin Web mocked only):
   - Backend entities, Flyway `V6`, `ModeratorPermissionService`, `DynamicPermissionEvaluator`, and `AdminModeratorController` exist.
   - Admin Web pages (`ModeratorsPage`, `PermissionRequestsPage`, `MyPermissionRequestsPage`) exist and pass mocked UI tests.
   - **Gaps**: Endpoint paths, HTTP verbs, and JSON response shapes in `adminModeratorApi.ts` and `LiveVerificationPostgresIntegrationTest.java` do not match `AdminModeratorController.java`; `ModeratorPermissionServiceTest.java` does not match current constructor/DTO/method signatures.
2. **Live Verification Backend & End-to-End Integration (V5/V6)** — **Implemented** / **Not Tested** (Backend & Integration):
   - Backend challenge issuance, one-time nonce consumption, JPEG magic-byte validation, SHA-256 hashing, haversine geofence check, private object storage, and HTTP status codes (`201`/`400`/`401`/`403`/`413`/`415`/`500`) are implemented in `LiveVerificationService` and `VerificationController`.
   - **Gaps**: Neither unit tests nor `LiveVerificationPostgresIntegrationTest` have been executed locally (no Maven/Docker); zero runtime end-to-end verification between Android CameraX client and Spring Boot server.
3. **Private Document Access Flow** — **Implemented** (partial) / **Not Tested**:
   - `AdminPropertyApprovalService.generateSignedDocumentAccess` generates signed URLs pointing to `/api/v1/admin/documents/{id}/content?exp=...&sig=...`.
   - **Gap**: `AdminApprovalController.java` exposes `/documents/{documentId}/access` but has **no** `GET /documents/{documentId}/content` endpoint to validate the signature and stream file bytes.
4. **Customer Property Discovery & Detail API Parity** — **Implemented** (partial) / **Unit Tested** (Android client only):
   - Android `OutbrokerSpringApi.kt` calls `GET /api/v1/properties/{id}` and sends `propertyType` to `GET /api/v1/search/properties`.
   - **Gap**: `CustomerPropertyController.java` lacks `GET /api/v1/properties/{propertyId}` and does not accept/filter `propertyType`.
5. **Android Customer Marketplace Features** — **Implemented** (local Room only) / **Unit Tested** (local Room):
   - Favourites, Property Enquiries & Replies, Visit Scheduling, Ownership Document Uploads, Password Reset, and Demo Quick Login work strictly in local Room SQLite (`OutbrokerRepository.kt`) with no Spring Boot backend sync.
6. **Account Erasure / Data Deletion** — **Implemented** (backend service only) / **Not Tested**:
   - `AccountErasureService.java` exists in the backend, but no REST controller or Android/Admin UI exposes it.
7. **Multi-Database Flyway Support** — **Implemented** (PostgreSQL complete; MySQL/SQL Server `V1` only) / **Not Tested**:
   - `db/migration/` has `V1`–`V6` and `db/migration/postgres-local/` has `V1`, `V5`, `V6`. `mysql/` and `sqlserver/` only have `V1`.

---

## Pending Tasks

1. **Fix `ModeratorPermissionServiceTest.java` Compile Errors & Execute Full Backend Maven Suite**: Align constructor (`ObjectMapper`), entity setters (`setModeratorUserId`), repository stubbing (`findByModeratorUserIdAndModuleKey`), DTO names (`UpdateModulePermissionsRequest`, `SubmitPermissionRequestDto`), and principal type (`Long`), then execute `mvn test` and PostgreSQL Testcontainers integration tests in CI or local Docker environment.
2. **Align Admin Web `adminModeratorApi.ts` & Integration Tests With `AdminModeratorController.java`**: Reconcile mismatched routes, HTTP methods, and DTO shapes across all moderator management, permission assignment/revocation, audit history, and permission request endpoints.
3. **Implement Missing Backend Endpoints**:
   - `GET /api/v1/admin/documents/{documentId}/content` (HMAC/signature verification + `Cache-Control: no-store` streaming).
   - `GET /api/v1/properties/{propertyId}` and `propertyType` query filter on `GET /api/v1/search/properties`.
   - Authenticated user/admin account erasure endpoint wired to `AccountErasureService`.
4. **Execute Flyway `V1`–`V6` Against Live PostgreSQL/PostGIS**: Validate clean migration startup, append-only triggers, zero-grandfathering reset, and JPA `ddl-auto: validate` schema matching.
5. **End-to-End Runtime Verification**: Verify live flows across Android APK ↔ Spring Boot ↔ PostgreSQL ↔ Admin Web Console (registration, property creation, CameraX live verification upload, ADMIN review/approval, MODERATOR read-only & permission-request lifecycle).
6. **Stabilize Slow Admin Web DOM Tests & Build Warnings**: Address React `act(...)` warnings in `AdminPwaAndSecurity.test.tsx`, add explicit timeouts or split heavy multi-module scenarios in `AdminGovernanceModules.test.tsx` and `AdminApprovalQueue.test.tsx`, code-split the 936 kB Vite bundle, and fix Android Room FK index (`Entities.kt:336`) and deprecated Material icon warnings.

---

## Not Started

1. **Backend REST APIs & PostgreSQL Sync for Customer Engagement Modules**: Server-side endpoints, tables/sync for Favourites, Property Enquiries & Messaging, Visit Scheduling, Ownership Document Uploads from Android, and Customer Email/OTP Password Reset.
2. **Real Push / Email / SMS Notification Delivery**: Transactional alerts for verification status decisions, enquiries, visit confirmations, and permission request decisions.
3. **Production Deployment Verification**: Live Railway/Cloudflare Access/S3-R2/managed PostgreSQL deployment smoke tests, secret rotation runbooks, and TLS/CORS verification.
4. **Android Release Signing & Play Console Readiness**: Release keystore configuration, ProGuard/R8 shrinking rules verification, Play Store Data Safety / account deletion link integration, and Firebase/Google Services configuration cleanup (currently warning about missing `google-services.json`).
5. **Automated End-to-End (E2E) Browser & Mobile Contract Tests**: Playwright/Cypress tests against a real running Spring Boot backend (replacing mocked `fetch` as sole verification).
6. **MySQL / SQL Server Parity for V2–V6**: Not started (if PostgreSQL + PostGIS is the sole supported production database, deprecating unused `mysql/` and `sqlserver/` folders is an alternative decision).

---

## Bugs and Known Issues

### Active Bugs & Technical Issues (Verified by Direct Source Inspection)

| ID | Severity | Component | Issue & Concrete Evidence |
| :--- | :--- | :--- | :--- |
| **BUG-01** | **Critical** | Backend Tests (`ModeratorPermissionServiceTest.java`) | **Guaranteed Maven test-compile failure**: Calls 8-arg `ModeratorPermissionService(...)` (service requires 9 args with `ObjectMapper`), `perm.setModeratorId(...)` (entity uses `setModeratorUserId`), `permissionRepository.findByModeratorIdAndModuleKeyAndActiveTrue(...)` (service uses `findByModeratorUserIdAndModuleKey`), `UpdateModulePermissionRequest` / `service.updateModulePermission(...)` (actual: `UpdateModulePermissionsRequest` / `updateModeratorModulePermissions`), `SubmitPermissionRequest` (actual: `SubmitPermissionRequestDto`), and `JwtTokenProvider.AuthenticatedPrincipal` (actual `DynamicPermissionEvaluator` requires `Long` principal). |
| **BUG-02** | **Critical** | Admin Web ↔ Backend (`adminModeratorApi.ts` vs `AdminModeratorController.java`) | **Live HTTP 404/405 & JSON contract mismatches** (masked by mocked Vitest tests):<br>• `GET /admin/permission-requests/mine` (web) vs `GET /api/v1/admin/permission-requests/my` (backend)<br>• `POST /admin/moderators/{id}/permissions/assign-modules` (web & integration test) vs `POST /api/v1/admin/moderators/{id}/modules` (backend)<br>• `DELETE /admin/moderators/{id}/permissions/{moduleKey}` & `DELETE .../permissions` (web & integration test) vs `POST /api/v1/admin/moderators/{id}/permissions/revoke` & `POST .../revoke-all` (backend)<br>• `GET /admin/moderators/{id}/audit-logs` (web) vs `GET /api/v1/admin/moderators/{id}/audit-history` (backend)<br>• `GET /admin/permissions/my` returns `List<EffectiveModulePermissionDto>` on backend but `adminModeratorApi.ts` expects a `MyEffectivePermissionsResponse` wrapper object; `POST /admin/moderators` returns `ModeratorSummaryDto` but web expects `ModeratorDetail`. |
| **BUG-03** | **High** | Backend (`AdminApprovalController.java`) | **Missing private document streaming endpoint**: `AdminPropertyApprovalService.generateSignedDocumentAccess` emits `/api/v1/admin/documents/{id}/content?exp=...&sig=...`, but no `@GetMapping("/documents/{documentId}/content")` handler exists in `AdminApprovalController`. |
| **BUG-04** | **High** | Backend ↔ Android (`CustomerPropertyController.java` vs `OutbrokerSpringApi.kt`) | **Missing customer detail endpoint & search filter**: Android declares `@GET("properties/{id}")` and passes `propertyType` to `GET search/properties`, but `CustomerPropertyController` neither implements `GET /api/v1/properties/{propertyId}` nor accepts `propertyType`. |
| **BUG-05** | **Medium** | Backend (`AccountErasureService.java`) | **Unwired service**: Account erasure logic exists only as a service bean with no REST controller endpoint. |
| **BUG-06** | **Medium** | Admin Web Tests (`AdminApprovalQueue.test.tsx`, `AdminGovernanceModules.test.tsx`, `AdminPwaAndSecurity.test.tsx`) | **CPU-sensitive 5000ms timeouts & React `act(...)` warnings**: Under concurrent CPU load, `AdminApprovalQueue.test.tsx` (2.05s standalone) and `AdminGovernanceModules.test.tsx` (3.65s standalone) hit Vitest's default `5000ms` timeout; `AdminPwaAndSecurity.test.tsx` logs React `act(...)` warnings on `AdminAuthProvider`. |
| **BUG-07** | **Low** | Android Build (`app/`) | **Build & schema warnings**: `:app:processDebugGoogleServicesFile` warns `google-services.json is missing`; Room KSP warns `Entities.kt:336` `reporter_id` foreign key lacks an index; Kotlin compiler emits deprecation warnings (`Icons.Filled.CompareArrows`, `Icons.Filled.ViewList`, `Locale` constructor). |
| **BUG-08** | **Low** | Admin Web & Android Legacy Files | Unused/legacy files remain in repository (`app/.../AdminScreens.kt`, `outbroker-admin-web/src/components/ModuleScheduledView.tsx`), and Vite emits a `>500 kB` single-chunk warning (`dist/assets/index-*.js` = `936.94 kB`). |

### Resolved Issues History

> Preserved permanently across automated updates so resolved issues remain auditable over time.

| Resolved Date | Issue Summary | Resolution Evidence |
| :--- | :--- | :--- |
| `2026-12-07` | Phase 2 admin authentication hardening, Cloudflare Access RS256 verification, and 11-module Admin Web PWA baseline | Documented in `OUTBROKER_PHASE2_TEST_REPORT.md` (baseline commit `0e374dde5b8ae7c152538434f113fb18983347cd`). |
| `2026-12-08` | Zero-grandfathering reset for pre-V5 approvals and strict single-ADMIN approval enforcement in V6 migration & Android Moshi error-body parsing | Implemented in `V6__dynamic_moderator_permissions_and_verification_hardening.sql` and Android client (`LivePhotoVerificationSecurityTest` 4/4 PASS, `GeofenceAndSecurityUnitTest` 10/10 PASS). |

---

## Testing and Build Status

<!-- AUTO-STATUS:CI_EVIDENCE:START -->
### Latest Verified Execution Summary (`2026-12-08T16:24:27Z` — Automated CI Verification)

| Suite / Check | Verification Tier | Status | Exact Executed Evidence / Constraint |
| :--- | :--- | :--- | :--- |
| **Android Kotlin Compile (`./gradlew :app:compileDebugKotlin`)** | Unit Tested (Build) | **PASS** | ./gradlew :app:compileDebugKotlin succeeded |
| **Android JVM & Robolectric Tests (`./gradlew :app:testDebugUnitTest`)** | Unit Tested | **PASS** | ./gradlew :app:testDebugUnitTest passed (JVM + Robolectric) |
| **Admin Web Vitest Suite (`npm test -- --run`)** | Unit Tested (mocked `fetch`) | **PASS** | Vitest suite passed (mocked fetch layer) |
| **Admin Web Production Build (`tsc -b && vite build`)** | Unit Tested (Build) | **PASS** | tsc -b && vite build succeeded |
| **Backend Maven Compile (`mvn -B test-compile`)** | Unit Tested (Build) | **FAIL** | mvn -B test-compile failed (check workflow logs) |
| **Backend Unit Tests (`mvn -B test -Dtest=!*IntegrationTest`)** | Unit Tested | **BLOCKED** | Blocked because mvn test-compile failed |
| **Backend Integration Tests (`mvn -B test -Dtest=*IntegrationTest`)** | Integration Tested | **BLOCKED** | Blocked because mvn test-compile failed |
| **End-to-End Runtime Verification (Android + Admin Web + Live Backend)** | Runtime Verified | **NOT EXECUTED** | Requires live running Android client, Admin Web client, and deployed Spring Boot + PostgreSQL stack |
<!-- AUTO-STATUS:CI_EVIDENCE:END -->

### Detailed Test Inventory by File

| Test File | Subsystem | Tier | Latest Observed Result |
| :--- | :--- | :--- | :--- |
| `app/src/test/java/com/example/CustomerAppIsolationTest.kt` | Android | Unit Tested | **PASS** (`5/5`, `16.89s`) |
| `app/src/test/java/com/example/ExampleRobolectricTest.kt` | Android | Unit Tested | **PASS** (`1/1`, `0.08s`) |
| `app/src/test/java/com/example/ExampleUnitTest.kt` | Android | Unit Tested | **PASS** (`1/1`, `0.001s`) |
| `app/src/test/java/com/example/GeofenceAndSecurityUnitTest.kt` | Android | Unit Tested | **PASS** (`10/10`, `0.13s`) |
| `app/src/test/java/com/example/LivePhotoVerificationSecurityTest.kt` | Android | Unit Tested | **PASS** (`4/4`, `0.88s`) |
| `app/src/test/java/com/example/OutbrokerAuditTest.kt` | Android | Unit Tested | **PASS** (`12/12`, `1.47s`) |
| `app/src/test/java/com/example/PasswordVisibilityTest.kt` | Android | Unit Tested | **PASS** (`5/5`, `1.93s`) |
| `outbroker-admin-web/src/test/AdminPwaAndSecurity.test.tsx` | Admin Web | Unit Tested (mocked) | **PASS** (`8/8`, `3.02s`) |
| `outbroker-admin-web/src/test/AdminModule1.test.tsx` | Admin Web | Unit Tested (mocked) | **PASS** (`3/3`, `2.21s`) |
| `outbroker-admin-web/src/test/AdminModeratorRbac.test.tsx` | Admin Web | Unit Tested (mocked) | **PASS** (`3/3`, `1.22s`) |
| `outbroker-admin-web/src/test/AdminApprovalQueue.test.tsx` | Admin Web | Unit Tested (mocked) | **PASS** (`2/2`, `3.21s` standalone) |
| `outbroker-admin-web/src/test/AdminVerificationReview.test.tsx` | Admin Web | Unit Tested (mocked) | **PASS** (`2/2`, `0.84s`) |
| `outbroker-admin-web/src/test/AdminGovernanceModules.test.tsx` | Admin Web | Unit Tested (mocked) | **PASS** (`1/1`, `3.65s` standalone) |
| `outbroker-backend/src/test/java/com/outbroker/AdminSecurityAndApprovalTest.java` | Backend | Not Tested locally | **NOT EXECUTED** (`mvn` unavailable) |
| `outbroker-backend/src/test/java/com/outbroker/HealthControllerTest.java` | Backend | Not Tested locally | **NOT EXECUTED** (`mvn` unavailable) |
| `outbroker-backend/src/test/java/com/outbroker/security/CloudflareAccessFilterTest.java` | Backend | Not Tested locally | **NOT EXECUTED** (`mvn` unavailable) |
| `outbroker-backend/src/test/java/com/outbroker/service/GeofenceValidationServiceTest.java` | Backend | Not Tested locally | **NOT EXECUTED** (`mvn` unavailable) |
| `outbroker-backend/src/test/java/com/outbroker/service/ModeratorPermissionServiceTest.java` | Backend | Not Tested locally | **BLOCKED** (`mvn` unavailable; confirmed compile errors on inspection) |
| `outbroker-backend/src/test/java/com/outbroker/integration/LiveVerificationPostgresIntegrationTest.java` | Backend | Not Tested locally | **NOT EXECUTED** (`mvn` & `docker` unavailable; also affected by `BUG-02` route drift) |

### Historical Audit Log

<!-- AUTO-STATUS:AUDIT_HISTORY:START -->
| Date (UTC) | Commit SHA | Versions (Backend / Web / Android) | Backend CI | Admin Web CI | Android CI | Notes |
| :--- | :--- | :--- | :--- | :--- | :--- | :--- |
| `2026-12-08T16:24:27Z` | `87b1928` | `0.2.0-SNAPSHOT` (`0.5.0-live-verification`) / `1.0.0` / `1.0` | `FAIL` (compile: FAIL, unit: BLOCKED) | `PASS` (test: PASS, build: PASS) | `PASS` (compile: PASS, unit: PASS) | Automated CI run #48104545078 (Integration: BLOCKED). |
| `2026-12-08T16:04:11Z` | `local-snapshot` | `0.2.0-SNAPSHOT` (`0.5.0-live-verification`) / `1.0.0` / `1.0` | `BLOCKED` (no `mvn`/`docker`) | `PASS` (`19/19` mocked + build) | `PASS` (`38/38` unit + compile) | Initial comprehensive repository audit; logged `BUG-01`–`BUG-08` and enabled GitHub Actions automation. |
| `2026-12-07T00:00:00Z` | `0e374dd` | `0.2.0-SNAPSHOT` / `1.0.0` / `1.0` | `HISTORICAL` (Phase 2 report) | `HISTORICAL` (Phase 2 report) | `HISTORICAL` (Phase 2 report) | Baseline commit recorded in `OUTBROKER_PHASE2_TEST_REPORT.md` prior to V5/V6 live verification & moderator RBAC work. |
<!-- AUTO-STATUS:AUDIT_HISTORY:END -->

---

## Database and Migration Status

- **Primary Database Engine**: PostgreSQL + PostGIS (`spring.jpa.hibernate.ddl-auto: validate`, Flyway enabled by default at `classpath:db/migration`).
- **Execution Verification**: **Not Tested** in this workspace (Docker and PostgreSQL are unavailable locally; automated via GitHub Actions integration test job).

### Flyway Migration Matrix

| Dialect Directory | Migration Files Present | Schema Scope | Status |
| :--- | :--- | :--- | :--- |
| `outbroker-backend/src/main/resources/db/migration/` (Primary PostgreSQL + PostGIS) | `V1__enable_postgis.sql`<br>`V2__outbroker_schema.sql`<br>`V3__auth_tokens_and_reset.sql`<br>`V4__approval_queue_and_security_hardening.sql`<br>`V5__verification_submissions_and_hardening.sql`<br>`V6__dynamic_moderator_permissions_and_verification_hardening.sql` | PostGIS, core tables, refresh tokens, approval queue & single-ADMIN partial unique index, live photo verification submissions + append-only triggers + `ON DELETE RESTRICT`, dynamic moderator RBAC tables (`permission_modules`, `moderator_module_permissions`, `moderator_permission_requests`, `moderator_permission_audit_logs` immutability trigger) + zero-grandfathering reset for pre-V5 listings. | **Implemented** (`V1`–`V6` additive; `V1`–`V4` preserved untouched); **Not Tested** locally. |
| `outbroker-backend/src/main/resources/db/migration/postgres-local/` | `V1__outbroker_postgres_local.sql`<br>`V5__verification_submissions_and_hardening.sql`<br>`V6__dynamic_moderator_permissions_and_verification_hardening.sql` | Local PostgreSQL without PostGIS extension. | **Implemented**; **Not Tested** locally. |
| `outbroker-backend/src/main/resources/db/migration/mysql/` | `V1__outbroker_mysql_schema.sql` | Initial base schema only (**missing V5 & V6**). | **Outdated / Behind PostgreSQL**. |
| `outbroker-backend/src/main/resources/db/migration/sqlserver/` | `V1__outbroker_sqlserver_schema.sql` | Initial base schema only (**missing V5 & V6**). | **Outdated / Behind PostgreSQL**. |

---

## Latest Changes

### Curated Summary of Most Recent Engineering Work
- **V6 Dynamic Moderator RBAC & Verification Hardening**: Added PostgreSQL `V6` migration, database-backed moderator permission entities/services/evaluator (`ModeratorPermissionService`, `DynamicPermissionEvaluator`), `AdminModeratorController`, and Admin Web pages (`ModeratorsPage`, `PermissionRequestsPage`, `MyPermissionRequestsPage`) with mocked Vitest coverage.
- **Verification HTTP Status Contract & Android Client Parsing**: Added explicit `201`/`400`/`401`/`403`/`413`/`415`/`500` handling and Moshi error-body parsing on Android (`LivePhotoVerificationSecurityTest`).
- **Automated Repository Status Maintenance**: Added `PROJECT_STATUS.md`, `scripts/update-project-status.mjs`, and least-privilege GitHub Actions workflow `.github/workflows/update-project-status.yml` to continuously record Git commits, versions, and real CI test evidence without overwriting curated audit sections.

<!-- AUTO-STATUS:RECENT_COMMITS:START -->
### Recent Commits on `main`

| Commit SHA | Date (UTC) | Author | Subject |
| :--- | :--- | :--- | :--- |
| `87b1928` | `2026-12-08T21:49:37+05:30` | `Anbuselvan sundar` | chore: implement automated project status reporting |
| `1876f41` | `2026-12-08T20:56:27+05:30` | `Anbuselvan sundar` | feat(verification): handle server-side errors |
| `956e7ea` | `2026-12-08T19:23:22+05:30` | `Anbuselvan sundar` | feat: implement property verification infrastructure |
| `10e3b4a` | `2026-12-08T02:07:35+05:30` | `Anbuselvan sundar` | Add Phase 2 test execution report (runtime blocked) |
| `0e374dd` | `2026-12-08T01:36:08+05:30` | `Anbuselvan sundar` | feat(admin): implement secure in-memory auth lifecycle |
| `2e916ce` | `2026-12-07T01:41:20+05:30` | `Anbuselvan sundar` | feat: add backend sync and expand role system |
| `0e8fd02` | `2026-12-04T05:00:05+05:30` | `Anbuselvan sundar` | refactor: enforce strict admin moderation isolation |
| `720908c` | `2026-12-03T10:39:13+05:30` | `Anbuselvan sundar` | refactor: restrict admin login to web dashboard |
| `593960a` | `2026-12-03T08:24:22+05:30` | `Anbuselvan sundar` | feat(ui): add password visibility toggle |
| `2efec22` | `2026-12-03T08:06:13+05:30` | `Anbuselvan sundar` | feat(auth): implement JWT authentication and user model |
<!-- AUTO-STATUS:RECENT_COMMITS:END -->

---

## Next Steps

1. **P0 — Unblock Backend Compilation & Align Moderator RBAC Contract (`BUG-01`, `BUG-02`)**:
   - Fix `ModeratorPermissionServiceTest.java` constructor, repository, DTO, and principal mismatches.
   - Align routes, HTTP methods, and response DTOs across `AdminModeratorController.java`, `outbroker-admin-web/src/services/adminModeratorApi.ts`, and `LiveVerificationPostgresIntegrationTest.java`.
   - Run the full Maven unit + PostgreSQL Testcontainers suite via GitHub Actions (or local Docker) and verify green execution.
2. **P1 — Close Missing Backend Endpoints (`BUG-03`, `BUG-04`, `BUG-05`)**:
   - Implement `GET /api/v1/admin/documents/{documentId}/content` with signed URL validation and `no-store` streaming.
   - Implement `GET /api/v1/properties/{propertyId}` and `propertyType` search filtering in `CustomerPropertyController`.
   - Expose an authenticated REST endpoint for `AccountErasureService`.
3. **P1 — Execute True Runtime End-to-End Verification**:
   - Boot PostgreSQL + Spring Boot (`V1`–`V6`), Admin Web, and Android against the same backend and verify real HTTP flows (removing reliance on mocked `fetch` alone).
4. **P2 — Backend Sync for Remaining Android Local-Only Modules & Quality Cleanup**:
   - Migrate Favourites, Enquiries, Visit Scheduling, Ownership Documents, and Password Reset from Room-only storage to Spring Boot + PostgreSQL APIs.
   - Resolve `BUG-06`, `BUG-07`, and `BUG-08` (Vitest timeouts/`act()` warnings, Room FK index, Vite chunk splitting, unused legacy files, and MySQL/SQL Server migration decision).

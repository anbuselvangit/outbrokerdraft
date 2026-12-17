# OUTBROKER — Project Status & Engineering Audit

> **Document Policy**: This report reflects verified repository state based on direct source-code inspection and executed builds/tests. Automation (`.github/workflows/update-project-status.yml` via `scripts/update-project-status.mjs`) updates **only** the four `AUTO-STATUS` marker blocks (`META`, `CI_EVIDENCE`, `RECENT_COMMITS`, `AUDIT_HISTORY`). All curated engineering sections below are strictly preserved and **features are never automatically promoted to Completed without implementation and verification evidence**.

<!-- AUTO-STATUS:META:START -->
| Metadata Field | Value |
| :--- | :--- |
| **Report Last Updated (UTC)** | `2026-12-17T18:58:51Z` |
| **Git Branch** | `main` |
| **Inspected Git Commit Hash** | `c36c5ba701dc0eedcfc873c9faa15ca77266b6b6` |
| **Inspected Commit Date (UTC)** | `2026-12-18T00:27:13+05:30` |
| **Inspected Commit Author** | `Anbuselvan sundar` |
| **Last Recorded Upstream Baseline Commit** | `0e374dde5b8ae7c152538434f113fb18983347cd` (`2026-12-07`, from `OUTBROKER_PHASE2_TEST_REPORT.md`) |
| **Update Source** | [GitHub Actions Run #50132169043](https://github.com/anbuselvangit/outbrokerdraft/actions/runs/50132169043) |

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

1. **Android Customer Application (`app/`)**: Kotlin + Jetpack Compose + Material 3 + Room + Retrofit/Moshi + CameraX + Google Tink AEAD app for buyers, tenants, and property owners (`BUYER`, `TENANT`, `OWNER`). Uses strictly backend-authoritative authentication with Keystore-backed Tink AEAD encrypted token storage, Email OTP verification, Forgot/Reset Password flows, property browsing, listing creation, and live on-site CameraX photo verification with GPS geofence telemetry. Admin functionality and demo accounts/quick-login are intentionally excluded from the customer APK.
2. **Spring Boot Backend API (`outbroker-backend/`)**: Java 21 + Spring Boot 3.4.2 REST API with PostgreSQL + PostGIS, Flyway migrations (`V1`–`V7`), JWT access/refresh token authentication with strict `CUSTOMER` vs `ADMIN` audience separation, customer forgot/reset password, SMTP email OTP verification, dual IP+account customer auth rate limiting, optional Cloudflare Access RS256 verification on `/api/v1/admin/**`, private S3/R2 (and non-prod local) photo/document storage, live verification challenge/upload validation, single-designated-ADMIN approval governance, and database-driven Dynamic Moderator RBAC.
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
| **Android Customer App (`app/`)** | Substantially implemented (10 Compose screens incl. Email OTP & Forgot/Reset Password, Keystore Tink AEAD token encryption, zero demo accounts/quick-login, CameraX live verification) | **Unit Tested** (`45/45` JVM/Robolectric tests PASS; debug APK compiles) | **Not Runtime Verified** against live backend; favourites, enquiries, visit scheduling, and ownership document uploads remain local Room-only; phone OTP awaits an SMS provider. |
| **Admin Web Console (`outbroker-admin-web/`)** | Substantially implemented (15 pages including V6 Moderator RBAC & Verification Review) | **Unit Tested** (`19/19` Vitest tests PASS with mocked `fetch`; `tsc -b && vite build` PASS — unchanged in this pass) | **Critical API contract drift** between `adminModeratorApi.ts` and `AdminModeratorController.java` masked by mocked unit tests; **Not Runtime Verified**. |
| **Spring Boot Backend (`outbroker-backend/`)** | Core + V5 live verification + V6 dynamic moderator RBAC + V7 customer auth/OTP/forgot-password/rate-limit/lat-lng/property-detail implemented | **Not Tested** locally (`mvn` & `docker` unavailable in workspace) | **Confirmed compile-breaking test drift** in `ModeratorPermissionServiceTest.java` (untouched per ground rules); missing `/admin/documents/{id}/content`, `propertyType` search filter, and account erasure endpoints. |
| **Database & Flyway Migrations** | Reconfigured for local Windows 11 **PostgreSQL 19 + PostGIS 3.7** (`outbroker_db3`, default `dev` profile, split `DB_HOST`/`DB_PORT`/`DB_NAME`/`DB_USERNAME`/`DB_PASSWORD` + `DATABASE_URL` fallback); `V1`–`V7` & `postgres-local` `V1/V5/V6/V7` preserved untouched; Docker/Testcontainers kept on PostgreSQL 16 | **Not Tested** locally (`mvn`, `psql`, `docker`, & Windows PG 19 unavailable in workspace) | Flyway `10.x` (managed by Spring Boot `3.4.2`) awaits live startup verification against PostgreSQL 19; `mysql/` & `sqlserver/` remain at `V1` only. |

### Module-by-Module Status & Verification Matrix

| Module / Capability | Backend (`outbroker-backend`) | Admin Web (`outbroker-admin-web`) | Android (`app`) | Highest Verification Tier | Gap Summary |
| :--- | :--- | :--- | :--- | :--- | :--- |
| **Customer Auth, Forgot/Reset Password, Email OTP & Rate Limiting (V7)** | Implemented (`CustomerAuthController`, `CustomerAuthService`, `CustomerAuthRateLimitFilter`, `SmtpEmailOtpSender`, `NoOpPhoneOtpSender`, `V7` migration; >=8 char letter+digit password policy) | N/A | Implemented (`AuthScreens`, `ForgotResetPasswordScreen`, `OtpVerificationScreen`, `TinkAeadTokenEncryptor`, `SessionManager`; zero demo accounts or offline auth fallbacks) | **Unit Tested** (Android `AuthSecurityAndEncryptionTest` 7/7 PASS) / **Not Tested** (Backend — `mvn`/`docker` BLOCKED locally) | Backend `CustomerAuthAndSecurityUnitTest` & `CustomerAuthPostgresIntegrationTest` written but blocked locally; Phone OTP uses honest `NoOpPhoneOtpSender` (`phoneVerified = false`) until an SMS gateway is integrated. |
| **Admin Auth, Bootstrap & Single-ADMIN Enforcement** | Implemented (`AdminAuthController`, `AdminSecurityService`, DB partial unique index) | Implemented (`AdminLoginPage`, `AdminSetupPage`, `AdminAuthContext`) | Excluded by design (`CustomerAppIsolationTest`) | **Unit Tested** (Admin Web mocked + Android isolation) | Backend `AdminSecurityAndApprovalTest` not executed locally. |
| **Cloudflare Access RS256 Edge Guard** | Implemented (`CloudflareAccessFilter`) | N/A (header/cookie transparent) | N/A | **Not Tested** locally (`CloudflareAccessFilterTest` not run) | Requires live Cloudflare Access team domain & audience in prod. |
| **Property Listing CRUD, Detail & Public Search** | Implemented (`POST/PUT/DELETE/mine/search`, `GET /properties/{id}` owner-all/public-APPROVED-only, email-verified gate on submit/edit/delete/report, lat/lng bounds check); `propertyType` search filter still missing | Implemented (`PropertiesPage`, `PropertyReviewPage`) | Implemented (`MarketplaceScreens`, `PropertyDetailScreen`, `PostPropertyScreen`) | **Unit Tested** (Android & Admin Web mocked) / **Not Tested** (Backend) | `GET /api/v1/search/properties` still ignores `propertyType`; backend endpoints need Maven/PostgreSQL execution. |
| **Live CameraX Photo & GPS Geofence Verification (V5)** | Implemented (`VerificationController`, `GpsVerificationController`, `LiveVerificationService`, `PhotoVerificationService`, `GeofenceValidationService` + lat/lng range check returning `400`) | Implemented (`VerificationReviewPage` with Leaflet map & signed image stream) | Implemented (`LiveVerificationScreen`, CameraX-only, no gallery upload, Moshi error parsing) | **Unit Tested** (Android `GeofenceAndSecurityUnitTest` + `LivePhotoVerificationSecurityTest`; Admin Web `AdminVerificationReview.test.tsx` mocked) | Backend `GeofenceValidationServiceTest` & `LiveVerificationPostgresIntegrationTest` not executed locally; **Not Runtime Verified**. |
| **Manual Property Approval Queue (Single-ADMIN Only)** | Implemented (`AdminApprovalController`, `AdminPropertyApprovalService`) | Implemented (`PendingApprovalPage`, `PropertyReviewPage`) | Displays status badges only | **Unit Tested** (Admin Web mocked) | Missing `GET /api/v1/admin/documents/{documentId}/content` binary streaming handler. |
| **Dynamic Moderator RBAC & Permission Requests (V6)** | Implemented (`AdminModeratorController`, `ModeratorPermissionService`, `DynamicPermissionEvaluator`, V6 tables/triggers) | Implemented (`ModeratorsPage`, `PermissionRequestsPage`, `MyPermissionRequestsPage`, `adminModeratorApi.ts`) | N/A | **Unit Tested** (Admin Web mocked **only** — backend test has compile errors) | **Severe route & DTO mismatch** between `adminModeratorApi.ts` and `AdminModeratorController.java`; `ModeratorPermissionServiceTest.java` has compile errors. |
| **User Management, Reports, Analytics & Audit Logs** | Implemented (`AdminUserController`, `AdminReportController`, `AdminAnalyticsController`, `AdminAuditController`, `AdminSettingsController`) | Implemented (`UsersPage`, `ReportedPropertiesPage`, `AnalyticsPage`, `ActivityLogsPage`, `SettingsPage`) | Report submission implemented (requires verified email) | **Unit Tested** (Admin Web mocked) | No live end-to-end backend verification. |
| **Favourites, Enquiries, Visit Scheduling, Ownership Docs** | **Not Implemented** (no REST controllers or sync APIs) | Not applicable | Implemented in **local Room SQLite only** | **Unit Tested** (Android local Room) | Zero backend persistence or cross-device sync. |
| **Account Erasure (GDPR / Play Data Deletion)** | Service implemented (`AccountErasureService`), **no HTTP controller** | Not implemented | Not implemented | **Implemented** (service only) / **Not Tested** | No REST endpoint, no UI trigger. |

---

## Completed Tasks

> Only items supported by both actual implementation in the repository and executed verification evidence are listed here. Each entry explicitly states its highest achieved verification tier.

1. **Android Debug Build & Customer Isolation Architecture** — **Unit Tested** (`compile_applet` PASS; `CustomerAppIsolationTest` 5/5 PASS). Customer app cleanly excludes admin UI/routes from navigation and manifest flows.
2. **Android Live CameraX Verification UI & Client-Side Security Checks** — **Unit Tested** (`GeofenceAndSecurityUnitTest` 10/10 PASS; `LivePhotoVerificationSecurityTest` 4/4 PASS). Enforces CameraX-only capture (no gallery picker), GPS accuracy/freshness checks, haversine distance validation, and Moshi structured HTTP error parsing (`400`, `401`, `403`, `413`, `415`, `500`).
3. **Android Core Local Audit, Password Visibility & Room Test Suite** — **Unit Tested** (`OutbrokerAuditTest` 12/12 PASS; `PasswordVisibilityTest` 5/5 PASS; `ExampleRobolectricTest` 1/1 PASS; `ExampleUnitTest` 1/1 PASS).
4. **Android Auth Hardening, Tink AEAD Token Encryption & Dedicated Auth Screens** — **Unit Tested** (`AuthSecurityAndEncryptionTest` 7/7 PASS; `compile_applet` PASS). Tokens are encrypted in `SessionManager` with Android Keystore-backed Google Tink AEAD (`AES256_GCM`, fail-closed on tampering), all demo seeding/quick-login/prefilled credentials/offline auth fallbacks are removed, and dedicated Compose screens exist for Email OTP Verification and Forgot/Reset Password.
5. **Admin Web Production Bundle & TypeScript Compilation** — **Unit Tested** (`tsc -b && vite build` PASS in `5.21s`, 1,627 modules transformed).
6. **Admin Web PWA Security, Session Hardening & Single-Flight Refresh** — **Unit Tested** (`AdminPwaAndSecurity.test.tsx` 8/8 PASS; `AdminModule1.test.tsx` 3/3 PASS — mocked `fetch`). Covers in-memory token storage, proactive refresh, single-flight 401 deduplication, immediate state wipe on 401/403, and deferred SW reload during open approval modals.
7. **Admin Web Approval Queue, Governance Modules & Verification Review UI** — **Unit Tested** (`AdminApprovalQueue.test.tsx` 2/2 PASS; `AdminGovernanceModules.test.tsx` 1/1 PASS; `AdminVerificationReview.test.tsx` 2/2 PASS — mocked `fetch`). Includes private photo Bearer fetch with `no-store`, Leaflet GPS map, and strict single-ADMIN approval controls.
8. **Admin Web Dynamic Moderator RBAC UI Components** — **Unit Tested** (`AdminModeratorRbac.test.tsx` 3/3 PASS — mocked `fetch`; note API contract mismatch with backend documented in *Bugs and Known Issues*).

---

## Partially Completed Tasks

1. **Backend Customer Auth Hardening, Forgot/Reset Password, Email OTP, Rate Limiting, Lat/Lng Validation & `GET /properties/{id}` (V7)** — **Implemented** (Backend + DB V7) / **Not Tested** locally (`mvn` & `docker` unavailable):
   - **Implemented in code**:
     - `POST /api/v1/auth/forgot-password` & `/reset-password` (hashed 6-digit `SecureRandom` code, 10-min expiry, max 5 attempts via V7 `attempt_count`, single use, generic response, revokes all `refresh_tokens`).
     - `spring-boot-starter-mail` SMTP configuration (`application.yml`, `.env.example`), `POST /api/v1/auth/email-otp/send` & `/verify`, and `403` verified-email enforcement on property `submit`, `edit`, `soft-delete`, and `report`.
     - Honest phone verification (`PhoneOtpSender` + `NoOpPhoneOtpSender`; signup no longer sets `phoneVerified = true`).
     - `CustomerAuthRateLimitFilter` rate-limiting customer auth/OTP routes by **both IP and account** (`429` + `Retry-After`) without modifying `AdminRateLimitFilter`.
     - Customer password policy (`>= 8` chars with at least one letter and one digit; admin remains `12`).
     - Latitude (`-90..90`) & longitude (`-180..180`) validation in `PropertyDtos`, `CustomerPropertyService`, `GpsVerificationController`, and `PhotoVerificationService`.
     - `GET /api/v1/properties/{propertyId}` (owner sees own listing in any status; public/non-owner sees `APPROVED` only, otherwise `404`).
   - **Remaining gap**: Backend unit test (`CustomerAuthAndSecurityUnitTest.java`) and PostgreSQL/Flyway Testcontainers test (`CustomerAuthPostgresIntegrationTest.java`) are written, but could not be executed locally because `mvn` and `docker` are not installed in this container (**BLOCKED** until run in CI or a local Maven/Docker environment). Phone SMS delivery requires plugging a real SMS provider into `PhoneOtpSender`.
2. **Dynamic Moderator RBAC & Permission Request System (V6)** — **Implemented** (Backend + DB V6 + Admin Web) / **Unit Tested** (Admin Web mocked only):
   - Backend entities, Flyway `V6`, `ModeratorPermissionService`, `DynamicPermissionEvaluator`, and `AdminModeratorController` exist.
   - Admin Web pages (`ModeratorsPage`, `PermissionRequestsPage`, `MyPermissionRequestsPage`) exist and pass mocked UI tests.
   - **Gaps**: Endpoint paths, HTTP verbs, and JSON response shapes in `adminModeratorApi.ts` and `LiveVerificationPostgresIntegrationTest.java` do not match `AdminModeratorController.java`; `ModeratorPermissionServiceTest.java` does not match current constructor/DTO/method signatures.
3. **Live Verification Backend & End-to-End Integration (V5/V6)** — **Implemented** / **Not Tested** (Backend & Integration):
   - Backend challenge issuance, one-time nonce consumption, JPEG magic-byte validation, SHA-256 hashing, haversine geofence check, private object storage, and HTTP status codes (`201`/`400`/`401`/`403`/`413`/`415`/`500`) are implemented in `LiveVerificationService` and `VerificationController`.
   - **Gaps**: Neither unit tests nor `LiveVerificationPostgresIntegrationTest` have been executed locally (no Maven/Docker); zero runtime end-to-end verification between Android CameraX client and Spring Boot server.
4. **Private Document Access Flow** — **Implemented** (partial) / **Not Tested**:
   - `AdminPropertyApprovalService.generateSignedDocumentAccess` generates signed URLs pointing to `/api/v1/admin/documents/{id}/content?exp=...&sig=...`.
   - **Gap**: `AdminApprovalController.java` exposes `/documents/{documentId}/access` but has **no** `GET /documents/{documentId}/content` endpoint to validate the signature and stream file bytes.
5. **Customer Property Discovery Search Parity** — **Implemented** (partial) / **Unit Tested** (Android client only):
   - `GET /api/v1/properties/{propertyId}` is now implemented on the backend.
   - **Gap**: `GET /api/v1/search/properties` still does not accept or filter by `propertyType`.
6. **Android Customer Marketplace Features** — **Implemented** (local Room only) / **Unit Tested** (local Room):
   - Favourites, Property Enquiries & Replies, Visit Scheduling, and Ownership Document Uploads work strictly in local Room SQLite (`OutbrokerRepository.kt`) with no Spring Boot backend sync. (Auth, Email OTP, and Forgot/Reset Password are now backend-only.)
7. **Account Erasure / Data Deletion** — **Implemented** (backend service only) / **Not Tested**:
   - `AccountErasureService.java` exists in the backend, but no REST controller or Android/Admin UI exposes it.
8. **Multi-Database Flyway Support** — **Implemented** (PostgreSQL `V1`–`V7` complete; MySQL/SQL Server `V1` only) / **Not Tested**:
   - `db/migration/` has `V1`–`V7` and `db/migration/postgres-local/` has `V1`, `V5`, `V6`, `V7`. `mysql/` and `sqlserver/` only have `V1`.

---

## Pending Tasks

1. **Run Backend Maven & PostgreSQL Testcontainers Suites (CI / Local Docker)**: Execute `CustomerAuthAndSecurityUnitTest`, `CustomerAuthPostgresIntegrationTest`, and all backend tests against PostgreSQL/PostGIS (`V1`–`V7`) once `mvn` and `docker` are available.
2. **Fix `ModeratorPermissionServiceTest.java` Compile Errors & Align Moderator RBAC Contract (`BUG-01`, `BUG-02`)**: Align constructor (`ObjectMapper`), entity setters (`setModeratorUserId`), repository stubbing (`findByModeratorUserIdAndModuleKey`), DTO names (`UpdateModulePermissionsRequest`, `SubmitPermissionRequestDto`), principal type (`Long`), and `adminModeratorApi.ts` routes/DTOs.
3. **Implement Remaining Missing Backend Endpoints**:
   - `GET /api/v1/admin/documents/{documentId}/content` (authenticated streaming with `Cache-Control: no-store`).
   - `propertyType` query filter on `GET /api/v1/search/properties`.
   - Authenticated user/admin account erasure endpoint wired to `AccountErasureService`.
4. **Integrate Real SMS OTP Provider**: Implement a production `PhoneOtpSender` bean (e.g., Twilio/MSG91/AWS SNS) to replace `NoOpPhoneOtpSender` and enable real phone verification.
5. **End-to-End Runtime Verification**: Verify live flows across Android APK ↔ Spring Boot ↔ PostgreSQL ↔ Admin Web Console (registration, SMTP email OTP, forgot/reset password, property creation, CameraX live verification upload, ADMIN review/approval, MODERATOR read-only & permission-request lifecycle).
6. **Stabilize Slow Admin Web DOM Tests & Build Warnings**: Address React `act(...)` warnings in `AdminPwaAndSecurity.test.tsx`, add explicit timeouts or split heavy multi-module scenarios in `AdminGovernanceModules.test.tsx` and `AdminApprovalQueue.test.tsx`, code-split the 936 kB Vite bundle, and fix Android Room FK index (`Entities.kt:336`) and deprecated Material icon warnings.

---

## Not Started

1. **Backend REST APIs & PostgreSQL Sync for Remaining Customer Engagement Modules**: Server-side endpoints and sync for Favourites, Property Enquiries & Messaging, Visit Scheduling, and Ownership Document Uploads from Android.
2. **Real Push & SMS Notification Delivery**: Transactional push/SMS alerts for phone OTP, verification status decisions, enquiries, visit confirmations, and permission request decisions (SMTP Email OTP delivery is now implemented).
3. **Production Deployment Verification**: Live Railway/Cloudflare Access/S3-R2/SMTP/managed PostgreSQL deployment smoke tests, secret rotation runbooks, and TLS/CORS verification.
4. **Android Release Signing & Play Console Readiness**: Release keystore configuration, ProGuard/R8 shrinking rules verification, Play Store Data Safety / account deletion link integration, and Firebase/Google Services configuration cleanup (currently warning about missing `google-services.json`).
5. **Automated End-to-End (E2E) Browser & Mobile Contract Tests**: Playwright/Cypress tests against a real running Spring Boot backend (replacing mocked `fetch` as sole verification).
6. **MySQL / SQL Server Parity for V2–V7**: Not started (if PostgreSQL + PostGIS is the sole supported production database, deprecating unused `mysql/` and `sqlserver/` folders is an alternative decision).

---

## Bugs and Known Issues

### Active Bugs & Technical Issues (Verified by Direct Source Inspection)

| ID | Severity | Component | Issue & Concrete Evidence |
| :--- | :--- | :--- | :--- |
| **BUG-01** | **Critical** | Backend Tests (`ModeratorPermissionServiceTest.java`) | **Guaranteed Maven test-compile failure**: Calls 8-arg `ModeratorPermissionService(...)` (service requires 9 args with `ObjectMapper`), `perm.setModeratorId(...)` (entity uses `setModeratorUserId`), `permissionRepository.findByModeratorIdAndModuleKeyAndActiveTrue(...)` (service uses `findByModeratorUserIdAndModuleKey`), `UpdateModulePermissionRequest` / `service.updateModulePermission(...)` (actual: `UpdateModulePermissionsRequest` / `updateModeratorModulePermissions`), `SubmitPermissionRequest` (actual: `SubmitPermissionRequestDto`), and `JwtTokenProvider.AuthenticatedPrincipal` (actual `DynamicPermissionEvaluator` requires `Long` principal). |
| **BUG-02** | **Critical** | Admin Web ↔ Backend (`adminModeratorApi.ts` vs `AdminModeratorController.java`) | **Live HTTP 404/405 & JSON contract mismatches** (masked by mocked Vitest tests):<br>• `GET /admin/permission-requests/mine` (web) vs `GET /api/v1/admin/permission-requests/my` (backend)<br>• `POST /admin/moderators/{id}/permissions/assign-modules` (web & integration test) vs `POST /api/v1/admin/moderators/{id}/modules` (backend)<br>• `DELETE /admin/moderators/{id}/permissions/{moduleKey}` & `DELETE .../permissions` (web & integration test) vs `POST /api/v1/admin/moderators/{id}/permissions/revoke` & `POST .../revoke-all` (backend)<br>• `GET /admin/moderators/{id}/audit-logs` (web) vs `GET /api/v1/admin/moderators/{id}/audit-history` (backend)<br>• `GET /admin/permissions/my` returns `List<EffectiveModulePermissionDto>` on backend but `adminModeratorApi.ts` expects a `MyEffectivePermissionsResponse` wrapper object; `POST /admin/moderators` returns `ModeratorSummaryDto` but web expects `ModeratorDetail`. |
| **BUG-03** | **High** | Backend (`AdminApprovalController.java`) | **Missing private document streaming endpoint**: `AdminPropertyApprovalService.generateSignedDocumentAccess` emits `/api/v1/admin/documents/{id}/content?exp=...&sig=...`, but no `@GetMapping("/documents/{documentId}/content")` handler exists in `AdminApprovalController`. |
| **BUG-04** | **Medium** | Backend ↔ Android (`CustomerPropertyController.java` vs `OutbrokerSpringApi.kt`) | **Partial — `propertyType` search filter still missing**: `GET /api/v1/properties/{propertyId}` is now implemented (owner sees any status; public sees `APPROVED` only), but `GET /api/v1/search/properties` still does not accept or filter by `propertyType`. |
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
| `2026-12-08` | Android demo account seeding, quick-login bypasses, plaintext token DataStore storage, local-only password reset, and missing customer forgot-password / email OTP / rate limiting / lat-lng bounds / `GET /properties/{id}` | Android hardened & **Unit Tested** (`compile_applet` PASS; `AuthSecurityAndEncryptionTest` 7/7 PASS; `45/45` Android tests PASS). Backend + `V7` migration **Implemented** (`CustomerAuthAndSecurityUnitTest` & `CustomerAuthPostgresIntegrationTest` written; local execution `BLOCKED` by missing `mvn`/`docker`). |

---

## Testing and Build Status

<!-- AUTO-STATUS:CI_EVIDENCE:START -->
### Latest Verified Execution Summary (`2026-12-17T18:58:51Z` — Automated CI Verification)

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
| `app/src/test/java/com/example/AuthSecurityAndEncryptionTest.kt` | Android | Unit Tested | **PASS** (`7/7`, `19.31s`) |
| `app/src/test/java/com/example/CustomerAppIsolationTest.kt` | Android | Unit Tested | **PASS** (`5/5`, `1.48s`) |
| `app/src/test/java/com/example/ExampleRobolectricTest.kt` | Android | Unit Tested | **PASS** (`1/1`, `0.04s`) |
| `app/src/test/java/com/example/ExampleUnitTest.kt` | Android | Unit Tested | **PASS** (`1/1`, `0.001s`) |
| `app/src/test/java/com/example/GeofenceAndSecurityUnitTest.kt` | Android | Unit Tested | **PASS** (`10/10`, `0.12s`) |
| `app/src/test/java/com/example/LivePhotoVerificationSecurityTest.kt` | Android | Unit Tested | **PASS** (`4/4`, `0.82s`) |
| `app/src/test/java/com/example/OutbrokerAuditTest.kt` | Android | Unit Tested | **PASS** (`12/12`, `1.05s`) |
| `app/src/test/java/com/example/PasswordVisibilityTest.kt` | Android | Unit Tested | **PASS** (`5/5`, `1.91s`) |
| `outbroker-admin-web/src/test/AdminPwaAndSecurity.test.tsx` | Admin Web | Unit Tested (mocked) | **PASS** (`8/8`, `3.02s`) |
| `outbroker-admin-web/src/test/AdminModule1.test.tsx` | Admin Web | Unit Tested (mocked) | **PASS** (`3/3`, `2.21s`) |
| `outbroker-admin-web/src/test/AdminModeratorRbac.test.tsx` | Admin Web | Unit Tested (mocked) | **PASS** (`3/3`, `1.22s`) |
| `outbroker-admin-web/src/test/AdminApprovalQueue.test.tsx` | Admin Web | Unit Tested (mocked) | **PASS** (`2/2`, `3.21s` standalone) |
| `outbroker-admin-web/src/test/AdminVerificationReview.test.tsx` | Admin Web | Unit Tested (mocked) | **PASS** (`2/2`, `0.84s`) |
| `outbroker-admin-web/src/test/AdminGovernanceModules.test.tsx` | Admin Web | Unit Tested (mocked) | **PASS** (`1/1`, `3.65s` standalone) |
| `outbroker-backend/src/test/java/com/outbroker/service/CustomerAuthAndSecurityUnitTest.java` | Backend | Not Tested locally | **BLOCKED** (`mvn` unavailable) |
| `outbroker-backend/src/test/java/com/outbroker/integration/CustomerAuthPostgresIntegrationTest.java` | Backend | Not Tested locally | **BLOCKED** (`mvn` & `docker` unavailable) |
| `outbroker-backend/src/test/java/com/outbroker/AdminSecurityAndApprovalTest.java` | Backend | Not Tested locally | **BLOCKED** (`mvn` unavailable) |
| `outbroker-backend/src/test/java/com/outbroker/HealthControllerTest.java` | Backend | Not Tested locally | **BLOCKED** (`mvn` unavailable) |
| `outbroker-backend/src/test/java/com/outbroker/security/CloudflareAccessFilterTest.java` | Backend | Not Tested locally | **BLOCKED** (`mvn` unavailable) |
| `outbroker-backend/src/test/java/com/outbroker/service/GeofenceValidationServiceTest.java` | Backend | Not Tested locally | **BLOCKED** (`mvn` unavailable) |
| `outbroker-backend/src/test/java/com/outbroker/service/ModeratorPermissionServiceTest.java` | Backend | Not Tested locally | **BLOCKED** (`mvn` unavailable; confirmed compile errors on inspection) |
| `outbroker-backend/src/test/java/com/outbroker/integration/LiveVerificationPostgresIntegrationTest.java` | Backend | Not Tested locally | **BLOCKED** (`mvn` & `docker` unavailable; also affected by `BUG-02` route drift) |

### Historical Audit Log

<!-- AUTO-STATUS:AUDIT_HISTORY:START -->
| Date (UTC) | Commit SHA | Versions (Backend / Web / Android) | Backend CI | Admin Web CI | Android CI | Notes |
| :--- | :--- | :--- | :--- | :--- | :--- | :--- |
| `2026-12-17T18:58:51Z` | `c36c5ba` | `0.2.0-SNAPSHOT` (`0.5.0-live-verification`) / `1.0.0` / `1.0` | `FAIL` (compile: FAIL, unit: BLOCKED) | `PASS` (test: PASS, build: PASS) | `PASS` (compile: PASS, unit: PASS) | Automated CI run #50132169043 (Integration: BLOCKED). |
| `2026-12-11T21:14:56Z` | `fac9ef9` | `0.2.0-SNAPSHOT` (`0.5.0-live-verification`) / `1.0.0` / `1.0` | `FAIL` (compile: FAIL, unit: BLOCKED) | `PASS` (test: PASS, build: PASS) | `PASS` (compile: PASS, unit: PASS) | Automated CI run #48876706473 (Integration: BLOCKED). |
| `2026-12-11T18:56:23Z` | `7f42c63` | `0.2.0-SNAPSHOT` (`0.5.0-live-verification`) / `1.0.0` / `1.0` | `FAIL` (compile: FAIL, unit: BLOCKED) | `PASS` (test: PASS, build: PASS) | `PASS` (compile: PASS, unit: PASS) | Automated CI run #48852249923 (Integration: BLOCKED). |
| `2026-12-10T15:55:17Z` | `3d11af5` | `0.2.0-SNAPSHOT` (`0.5.0-live-verification`) / `1.0.0` / `1.0` | `FAIL` (compile: FAIL, unit: BLOCKED) | `PASS` (test: PASS, build: PASS) | `PASS` (compile: PASS, unit: PASS) | Automated CI run #48585860636 (Integration: BLOCKED). |
| `2026-12-08T18:37:34Z` | `e081a37` | `0.2.0-SNAPSHOT` (`0.5.0-live-verification`) / `1.0.0` / `1.0` | `FAIL` (compile: FAIL, unit: BLOCKED) | `PASS` (test: PASS, build: PASS) | `FAIL` (compile: PASS, unit: FAIL) | Automated CI run #48132102337 (Integration: BLOCKED). |
| `2026-12-08T16:55:30Z` | `a7ce674` | `0.2.0-SNAPSHOT` (`0.5.0-live-verification`) / `1.0.0` / `1.0` | `FAIL` (compile: FAIL, unit: BLOCKED) | `PASS` (test: PASS, build: PASS) | `PASS` (compile: PASS, unit: PASS) | Automated CI run #48111351539 (Integration: BLOCKED). |
| `2026-12-08T16:43:30Z` | `local-snapshot` | `0.2.0-SNAPSHOT` (`0.5.0-live-verification`) / `1.0.0` / `1.0` | `BLOCKED` (no `mvn`/`docker`) | `PASS` (`19/19` mocked + build, unchanged) | `PASS` (`45/45` unit + compile) | Implemented V7 migration, forgot/reset password, SMTP email OTP + verified-email gate, honest phone OTP, IP+account customer auth rate limiting, lat/lng bounds validation, `GET /properties/{id}`, Android Tink AEAD token encryption, removed demo accounts/quick-login, and added OTP & Forgot/Reset screens. |
| `2026-12-08T16:04:11Z` | `local-snapshot` | `0.2.0-SNAPSHOT` (`0.5.0-live-verification`) / `1.0.0` / `1.0` | `BLOCKED` (no `mvn`/`docker`) | `PASS` (`19/19` mocked + build) | `PASS` (`38/38` unit + compile) | Initial comprehensive repository audit; logged `BUG-01`–`BUG-08` and enabled GitHub Actions automation. |
| `2026-12-07T00:00:00Z` | `0e374dd` | `0.2.0-SNAPSHOT` / `1.0.0` / `1.0` | `HISTORICAL` (Phase 2 report) | `HISTORICAL` (Phase 2 report) | `HISTORICAL` (Phase 2 report) | Baseline commit recorded in `OUTBROKER_PHASE2_TEST_REPORT.md` prior to V5/V6 live verification & moderator RBAC work. |
<!-- AUTO-STATUS:AUDIT_HISTORY:END -->

---

## Database and Migration Status

- **Local Windows 11 Target Engine**: PostgreSQL **19** + PostGIS **3.7** on `localhost:5432`, database **`outbroker_db3`**, default Spring profile **`dev`** (`spring.jpa.hibernate.ddl-auto: validate`, Flyway enabled at `classpath:db/migration`). Explicit non-PostGIS fallback profile `postgres-local` remains available (`classpath:db/migration/postgres-local`).
- **Docker & Testcontainers Separation**: `docker-compose.yml` (`postgis/postgis:16-3.4-alpine`), `CustomerAuthPostgresIntegrationTest` (`postgis/postgis:16-3.4`), and `LiveVerificationPostgresIntegrationTest` (`postgres:16-alpine`) remain isolated on **PostgreSQL 16** as intended.
- **Execution Verification**: **Not Runtime Verified** against PostgreSQL 19 in this workspace (`mvn`, `psql`, `pwsh`, and PostgreSQL 19 are unavailable inside this cloud container). Preflight script `scripts/preflight-postgres19.ps1` and launcher checks are ready for Windows 11 execution.

### Flyway Migration Matrix

| Dialect Directory | Migration Files Present | Schema Scope | Status |
| :--- | :--- | :--- | :--- |
| `outbroker-backend/src/main/resources/db/migration/` (Primary PostgreSQL + PostGIS) | `V1__enable_postgis.sql`<br>`V2__outbroker_schema.sql`<br>`V3__auth_tokens_and_reset.sql`<br>`V4__approval_queue_and_security_hardening.sql`<br>`V5__verification_submissions_and_hardening.sql`<br>`V6__dynamic_moderator_permissions_and_verification_hardening.sql`<br>`V7__password_reset_attempts_and_email_otp.sql` | PostGIS, core tables, refresh & reset tokens, approval queue & single-ADMIN partial unique index, live photo verification submissions + append-only triggers + `ON DELETE RESTRICT`, dynamic moderator RBAC tables + zero-grandfathering reset, and V7 additive `password_reset_tokens.attempt_count` + `email_otp_tokens` table (zero data deletion/reset). | **Implemented** (`V1`–`V7` additive; `V1`–`V6` untouched); **Not Tested** locally. |
| `outbroker-backend/src/main/resources/db/migration/postgres-local/` | `V1__outbroker_postgres_local_schema.sql`<br>`V5__verification_submissions_and_hardening.sql`<br>`V6__dynamic_moderator_permissions_and_verification_hardening.sql`<br>`V7__password_reset_attempts_and_email_otp.sql` | Explicit fallback PostgreSQL without PostGIS extension (opt-in only via `postgres-local`). | **Preserved Untouched**; **Not Executed** locally. |
| `outbroker-backend/src/main/resources/db/migration/mysql/` | `V1__outbroker_mysql_schema.sql` | Initial base schema only (**missing V5–V7**). | **Outdated / Behind PostgreSQL**. |
| `outbroker-backend/src/main/resources/db/migration/sqlserver/` | `V1__outbroker_sqlserver_schema.sql` | Initial base schema only (**missing V5–V7**). | **Outdated / Behind PostgreSQL**. |

---

## Latest Changes

### PostgreSQL 19 + PostGIS 3.7 Local Development Reconfiguration (`2026-12-17`)

1. **Changes Implemented**:
   - Reconfigured Spring Boot datasource properties (`application.yml`, `application-postgres-local.yml`) to compose `jdbc:postgresql://${DB_HOST:localhost}:${DB_PORT:5432}/${DB_NAME:outbroker_db3}` from split environment variables while preserving optional `DATABASE_URL` override for cloud/container deployments.
   - Switched default local Windows/shell startup profile to **`dev`** (PostGIS track `V1`–`V7`) targeting **`outbroker_db3`**, retaining `postgres-local` as an explicit non-PostGIS fallback and preserving `application-prod.yml`.
   - Added `<postgresql.version>42.7.15</postgresql.version>` in `outbroker-backend/pom.xml` while keeping Spring Boot `3.4.2` BOM management for Flyway (`10.x` with `flyway-core` + `flyway-database-postgresql`) and Hibernate `6.6` (`PostgreSQLDialect`).
   - Built a strictly read-only preflight verification script (`scripts/preflight-postgres19.ps1`) and integrated it into `scripts/start-local.ps1` and `start-outbroker.bat` so startup checks Java 21, PostgreSQL 19 major version, port `5432`, `outbroker_db3` existence, PostGIS extension availability, and Flyway history without exposing passwords or mutating databases.
2. **Files Modified**: `outbroker-backend/pom.xml`, `outbroker-backend/src/main/resources/application.yml`, `outbroker-backend/src/main/resources/application-dev.yml`, `outbroker-backend/src/main/resources/application-postgres-local.yml`, `outbroker-backend/.env.example`, `start-outbroker.bat`, `scripts/start-local.ps1`, `scripts/start-local.sh`, `PROJECT_STATUS.md`.
3. **Files Created**: `scripts/preflight-postgres19.ps1`.
4. **Dependency Changes**: Added `<postgresql.version>42.7.15</postgresql.version>` in `outbroker-backend/pom.xml` (compatible with Java 21, Spring Boot `3.4.2`, Hibernate `6.6`, PostgreSQL 19). Preserved Spring Boot `3.4.2` BOM-managed Flyway `10.x` (`flyway-core` + `flyway-database-postgresql`) rather than forcing Flyway `11`/`12` (which breaks Spring Boot `3.4.x` `FlywayAutoConfiguration` via removed `cleanOnValidationError`).
5. **PostgreSQL 19 Configuration**: `DB_HOST=localhost`, `DB_PORT=5432`, `DB_NAME=outbroker_db3`, `DB_USERNAME=postgres`, `DB_PASSWORD` read securely from `outbroker-backend/.env` or environment (never hardcoded or printed); default profile is `dev`.
6. **PostGIS Verification**: `V1__enable_postgis.sql` (`CREATE EXTENSION IF NOT EXISTS postgis`) and `V2__outbroker_schema.sql` (`GEOGRAPHY(Point, 4326)` generated column + `GIST` index) are intact. `scripts/preflight-postgres19.ps1` inspects `pg_available_extensions` and `PostGIS_Version()` read-only on Windows 11.
7. **Flyway Migration Status**: `V1`–`V7` SQL scripts in `db/migration/` (and fallback `postgres-local/`) remain 100% untouched with checksums intact. No `V8` migration was needed.
8. **Docker / Testcontainers Separation**: `docker-compose.yml` (`postgis/postgis:16-3.4-alpine`), `CustomerAuthPostgresIntegrationTest.java` (`postgis/postgis:16-3.4`), and `LiveVerificationPostgresIntegrationTest.java` (`postgres:16-alpine`) remain unchanged on PostgreSQL 16.
9. **Commands to Start the Backend (Windows 11)**:
   - Preflight only (read-only): `powershell -NoProfile -ExecutionPolicy Bypass -File .\scripts\preflight-postgres19.ps1`
   - Full local launcher (Backend + Admin Web): `.\start-outbroker.bat` (or `powershell -NoProfile -ExecutionPolicy Bypass -File .\scripts\start-local.ps1 -DbProfile dev`)
   - Backend standalone (inside `outbroker-backend\` with `.env` configured): `mvn spring-boot:run`
10. **Commands to Start the Frontend (Admin Web React/Vite)**:
    - Automated via `.\start-outbroker.bat`, or standalone inside `outbroker-admin-web\`: `npm ci` (first run) then `npm run dev` (`http://localhost:5173`).
11. **Remaining Manual Verification (Windows 11 Laptop)**:
    - Install PostgreSQL 19 + pgAdmin 4 + Stack Builder PostGIS 3.7 bundle on port `5432`.
    - Create empty database `outbroker_db3` owned by `postgres` in pgAdmin 4 or `psql`.
    - Configure `outbroker-backend/.env` (or let `start-local.ps1` prompt securely) and execute `.\scripts\preflight-postgres19.ps1`.
    - Execute `mvn clean compile`, `mvn package`, and `mvn spring-boot:run` in `outbroker-backend\`, verify Flyway `V1`–`V7`, `GET http://localhost:8080/api/v1/health`, Admin Web (`http://localhost:5173`), and Android emulator (`http://10.0.2.2:8080/api/v1/`) communication.
12. **Known Issues & Unresolved Compatibility Risks**:
    - **Flyway `10.x` vs PostgreSQL 19**: Spring Boot `3.4.2` bundles Flyway `10.x` (`10.20.x`) predating PostgreSQL 19 (Nov 2026); at live startup against PG 19 it may emit `Flyway upgrade recommended` or refuse PG 19 depending on strictness. Verify on Windows 11 before bumping `<flyway.version>` or Spring Boot parent.
    - **Pre-existing Backend Test Compile Drift (`BUG-01`)**: `ModeratorPermissionServiceTest.java` has pre-existing signature mismatches unrelated to PostgreSQL 19, blocking `mvn test-compile` until fixed.
    - **Cloud Sandbox Tooling Boundary**: `mvn`, `psql`, `pwsh`, and `docker` are unavailable inside this container; only static checks (`pom.xml` XML check, `bash -n`, PowerShell brace/paren checks, Android `compile_applet`, and repo-wide grep) executed here.

### Curated Summary of Most Recent Engineering Work
- **Customer Auth, Security Hardening & Property Detail (V7)**:
  - Implemented backend Forgot/Reset Password (`password_reset_tokens` with hashed 6-digit `SecureRandom` code, 10-min expiry, max 5 attempts, single use, generic response, refresh token revocation) and SMTP Email OTP (`spring-boot-starter-mail`, `email_otp_tokens`, `403` verified-email enforcement on property submit/edit/delete/report).
  - Removed fake signup phone verification (`PhoneOtpSender` + `NoOpPhoneOtpSender` leaves `phone_verified = false` honestly), added separate IP+account `CustomerAuthRateLimitFilter` (`429` + `Retry-After`), enforced `>= 8` char letter+digit customer passwords, added `-90..90` / `-180..180` lat/lng validation on property DTOs and verification inputs, and added `GET /api/v1/properties/{propertyId}` (owner sees any status; public sees `APPROVED` only).
  - Hardened Android customer app: added Keystore-backed Google Tink AEAD (`AES256_GCM`) encryption in `SessionManager`, removed all demo seeding/quick-login/prefilled credentials/offline auth fallbacks, and added dedicated `OtpVerificationScreen` and `ForgotResetPasswordScreen` (`45/45` Android tests PASS).
- **V6 Dynamic Moderator RBAC & Verification Hardening**: Added PostgreSQL `V6` migration, database-backed moderator permission entities/services/evaluator (`ModeratorPermissionService`, `DynamicPermissionEvaluator`), `AdminModeratorController`, and Admin Web pages (`ModeratorsPage`, `PermissionRequestsPage`, `MyPermissionRequestsPage`) with mocked Vitest coverage.
- **Automated Repository Status Maintenance**: Added `PROJECT_STATUS.md`, `scripts/update-project-status.mjs`, and least-privilege GitHub Actions workflow `.github/workflows/update-project-status.yml` to continuously record Git commits, versions, and real CI test evidence without overwriting curated audit sections.

<!-- AUTO-STATUS:RECENT_COMMITS:START -->
### Recent Commits on `main`

| Commit SHA | Date (UTC) | Author | Subject |
| :--- | :--- | :--- | :--- |
| `c36c5ba` | `2026-12-18T00:27:13+05:30` | `Anbuselvan sundar` | chore(backend): update database configuration and default profile |
| `e961943` | `2026-12-11T21:14:56Z` | `github-actions[bot]` | chore(docs): update PROJECT_STATUS.md [skip ci] |
| `fac9ef9` | `2026-12-12T02:42:01+05:30` | `Anbuselvan sundar` | feat(auth): add debug admin sandbox session and preview UI |
| `bcbd396` | `2026-12-11T18:56:24Z` | `github-actions[bot]` | chore(docs): update PROJECT_STATUS.md [skip ci] |
| `7f42c63` | `2026-12-12T00:23:24+05:30` | `Anbuselvan sundar` | feat(auth): add debug admin sandbox and dev login support |
| `e39a2ad` | `2026-12-10T15:55:17Z` | `github-actions[bot]` | chore(docs): update PROJECT_STATUS.md [skip ci] |
| `3d11af5` | `2026-12-10T21:23:48+05:30` | `Anbuselvan sundar` | docs: add comprehensive Windows local setup guide |
| `cb38e06` | `2026-12-08T18:37:35Z` | `github-actions[bot]` | chore(docs): update PROJECT_STATUS.md [skip ci] |
| `e081a37` | `2026-12-09T00:05:49+05:30` | `Anbuselvan sundar` | fix(auth): standardize DTO field names and enhance security filters |
| `28df3f0` | `2026-12-08T16:55:31Z` | `github-actions[bot]` | chore(docs): update PROJECT_STATUS.md [skip ci] |
<!-- AUTO-STATUS:RECENT_COMMITS:END -->

---

## Next Steps

1. **P0 — Execute Backend Maven & PostgreSQL Testcontainers Suites (CI / Local Docker) & Fix `BUG-01`/`BUG-02`**:
   - Run `CustomerAuthAndSecurityUnitTest` and `CustomerAuthPostgresIntegrationTest` against real PostgreSQL/PostGIS (`V1`–`V7`) in CI or a Docker-enabled host.
   - Fix `ModeratorPermissionServiceTest.java` constructor, repository, DTO, and principal mismatches, and align `adminModeratorApi.ts` with `AdminModeratorController.java`.
2. **P1 — Close Remaining Backend Endpoints (`BUG-03`, `BUG-04`, `BUG-05`)**:
   - Implement authenticated private document streaming (`GET /api/v1/admin/documents/{documentId}/content` with `no-store`) and property ownership document upload from Android.
   - Add `propertyType` query filtering to `GET /api/v1/search/properties`.
   - Expose an authenticated REST endpoint for `AccountErasureService`.
3. **P1 — Execute True Runtime End-to-End Verification & Configure SMTP/SMS**:
   - Boot PostgreSQL + Spring Boot (`V1`–`V7`), Admin Web, and Android against the same backend with real SMTP credentials, verify live customer auth/OTP/property/verification/admin flows, and plug an SMS gateway into `PhoneOtpSender`.
4. **P2 — Backend Sync for Remaining Android Local-Only Modules & Quality Cleanup**:
   - Migrate Favourites, Enquiries, Visit Scheduling, and Ownership Document Uploads from Room-only storage to Spring Boot + PostgreSQL APIs.
   - Resolve `BUG-06`, `BUG-07`, and `BUG-08` (Vitest timeouts/`act()` warnings, Room FK index, Vite chunk splitting, unused legacy files, and MySQL/SQL Server migration decision).

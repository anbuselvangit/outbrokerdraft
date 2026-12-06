# OUTBROKER Local Setup, Multi-SQL Engine & Production Deployment Guide

This guide covers running the complete **OUTBROKER** full-stack platform locally (PostgreSQL, MySQL, or SQL Server + Spring Boot API + React Admin Web Dashboard + Android Customer App) and deploying safely to production (Railway + PostgreSQL/PostGIS + Cloudflare Access Zero Trust + MFA).

---

## 1. Prerequisites

| Component | Required Version |
| :--- | :--- |
| Java (JDK) | 21 (Eclipse Temurin / OpenJDK) |
| Apache Maven | 3.9+ |
| Node.js & npm | Node 20+ (tested on Node 22) |
| Database (Primary) | PostgreSQL 15/16 (local vanilla or Docker PostGIS) |
| Database (Optional) | MySQL 8.0+ or Microsoft SQL Server 2019/2022 |
| Android Studio | Iguana / Koala+ with Android SDK 34+ |

---

## 2. Local Setup with Standard PostgreSQL (`postgres-local`)

Use this when you installed **standard PostgreSQL locally** on Windows/macOS/Linux **without** the PostGIS extension.

### Step 1: Create the local database
In `psql` or pgAdmin:
```sql
CREATE DATABASE outbroker;
```

### Step 2: Configure backend environment variables
Copy `outbroker-backend/.env.example` to `outbroker-backend/.env` and fill in your local values (never commit `.env`):
```env
SPRING_PROFILES_ACTIVE=postgres-local
DATABASE_URL=jdbc:postgresql://localhost:5432/outbroker
DB_USERNAME=postgres
DB_PASSWORD=<your-local-postgres-password>
JWT_SECRET=<generate-a-random-string-at-least-32-characters-long>
ALLOWED_ORIGINS=http://localhost:5173,http://localhost:3000

OUTBROKER_ADMIN_EMAIL=admin@yourdomain.com
OUTBROKER_ADMIN_PASSWORD=<strong-initial-password-min-12-chars>
OUTBROKER_ADMIN_NAME=OUTBROKER Platform Admin
OUTBROKER_ADMIN_PHONE=+910000000001
OUTBROKER_ADMIN_PASSWORD_RESET=false
CLOUDFLARE_ACCESS_ENABLED=false
```

### Step 3: Start Backend + Admin Web Dashboard
**Windows (PowerShell):**
```powershell
.\scripts\start-local.ps1 -DbProfile postgres-local
```

**macOS / Linux:**
```bash
chmod +x scripts/start-local.sh
./scripts/start-local.sh postgres-local
```

- **Spring Boot API**: `http://localhost:8080/api/v1/health`
- **Admin Web Dashboard**: `http://localhost:5173`
- Flyway automatically executes `db/migration/postgres-local/V1__outbroker_postgres_local_schema.sql`.

### Step 4: Rotate the Initial Administrator Password
1. Open `http://localhost:5173` and sign in with `OUTBROKER_ADMIN_EMAIL` / `OUTBROKER_ADMIN_PASSWORD`.
2. Notice the amber **"Initial Administrator Password Rotation Required"** security banner on the Overview page.
3. Click **Rotate Initial Password** (opens **Settings & Security**), enter your current password and a new strong password (≥12 characters), and click **Update Administrator Password**.
4. Subsequent backend restarts will **never** overwrite your rotated password.

---

## 3. Local Setup with PostgreSQL + PostGIS (Docker — Production Parity)

If you want exact production spatial PostGIS parity locally:
1. Ensure `DB_PASSWORD` is exported (or set in `.env` at the repository root).
2. Start PostgreSQL 16 + PostGIS:
   ```bash
   docker compose up -d postgres
   ```
3. Run the local launcher with the `default` (PostGIS) profile:
   ```powershell
   .\scripts\start-local.ps1 -DbProfile default
   ```
   Flyway executes the original untouched `V1`–`V3` migrations plus additive `V4__approval_queue_and_security_hardening.sql`.

---

## 4. Switching to Optional MySQL 8+ or Microsoft SQL Server

Both optional engines use completely independent Flyway migration folders and enforce the same 6 canonical roles (`TENANT`, `BUYER`, `OWNER`, `SELLER`, `BROKER`, `ADMIN`), single-admin database uniqueness lock, offline `client_submission_id` deduplication, `ON DELETE RESTRICT`/`NO ACTION` audit protection, and immutable `admin_activity_logs` triggers.

### Option A: MySQL 8+
1. Create database: `CREATE DATABASE outbroker CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;`
2. Set in `outbroker-backend/.env`:
   ```env
   SPRING_PROFILES_ACTIVE=mysql
   DATABASE_URL=jdbc:mysql://localhost:3306/outbroker?useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=UTC
   DB_USERNAME=root
   DB_PASSWORD=<your-mysql-password>
   ```
3. Run: `./scripts/start-local.sh mysql` (or `.\scripts\start-local.ps1 -DbProfile mysql`).

### Option B: Microsoft SQL Server 2019/2022
1. Create database: `CREATE DATABASE outbroker;`
2. Set in `outbroker-backend/.env`:
   ```env
   SPRING_PROFILES_ACTIVE=sqlserver
   DATABASE_URL=jdbc:sqlserver://localhost:1433;databaseName=outbroker;encrypt=true;trustServerCertificate=true
   DB_USERNAME=sa
   DB_PASSWORD=<your-mssql-password>
   ```
3. Run: `./scripts/start-local.sh sqlserver` (or `.\scripts\start-local.ps1 -DbProfile sqlserver`).

---

## 5. Connecting the Android App to Your Local Backend

The Android app supports runtime backend switching right inside **Profile → Live Backend & Sync** (stored in DataStore; defaults to `http://10.0.2.2:8080/api/v1/`).

### Option A: Android Emulator
1. Keep the default URL: `http://10.0.2.2:8080/api/v1/`.
2. Open **Profile → Live Backend & Sync** and tap **Test Health** (should confirm `Backend Connected`).
3. Register or sign in as `OWNER`, `SELLER`, or `BROKER`, submit a property, and tap **Sync Now**.
4. Open the React Admin Web Dashboard (`http://localhost:5173`) → **Property Approval Queue** → review documents/GPS → click **Approve**.
5. Tap **Sync Now** (or reopen Discover) in the Android app as a `TENANT`/`BUYER` — only backend-`APPROVED` listings appear.

### Option B: Physical Android Device (USB)
Run:
```bash
adb reverse tcp:8080 tcp:8080
```
Then set Backend URL in Android **Profile → Live Backend & Sync** to `http://127.0.0.1:8080/api/v1/`.

### Option C: Physical Android Device (Same Wi-Fi LAN)
Find your computer's LAN IP (e.g., `192.168.1.42`), allow TCP port `8080` through your OS firewall, and set Backend URL in Android **Profile → Live Backend & Sync** to `http://192.168.1.42:8080/api/v1/`.

---

## 6. Production Deployment (Railway + PostgreSQL/PostGIS + Cloudflare Access)

### Step 1: Deploy Spring Boot Backend on Railway
1. Provision a **PostgreSQL with PostGIS** database in Railway (or Neon/Supabase with PostGIS enabled).
2. Deploy `outbroker-backend/` using `outbroker-backend/railway.json` and `outbroker-backend/Dockerfile`.
3. Configure Railway Environment Variables:
   - `SPRING_PROFILES_ACTIVE=prod`
   - `DATABASE_URL=jdbc:postgresql://<host>:<port>/<db>?sslmode=require`
   - `DB_USERNAME=<db-user>`
   - `DB_PASSWORD=<db-password>`
   - `JWT_SECRET=<strong-random-64-char-secret>`
   - `ALLOWED_ORIGINS=https://admin.yourdomain.com`
   - `OUTBROKER_ADMIN_EMAIL=admin@yourdomain.com`
   - `OUTBROKER_ADMIN_PASSWORD=<strong-bootstrap-password>`
   - `OUTBROKER_ADMIN_PASSWORD_RESET=false`
   - `CLOUDFLARE_ACCESS_ENABLED=true`
   - `CLOUDFLARE_TEAM_DOMAIN=<your-team>.cloudflareaccess.com`
   - `CLOUDFLARE_ACCESS_AUD=<cloudflare-application-aud-tag>`
   - `CLOUDFLARE_ALLOWED_ADMIN_EMAILS=admin@yourdomain.com`
   > **Note:** In `prod`, `POST /api/v1/admin/auth/setup` is unconditionally disabled (HTTP `403`).

### Step 2: Deploy React Admin Web Dashboard
Deploy `outbroker-admin-web/` via Cloudflare Pages or `outbroker-admin-web/Dockerfile` with build-time variable:
```env
VITE_API_BASE_URL=https://api.yourdomain.com/api/v1
```

### Step 3: Enforce Cloudflare Access Zero Trust + MFA on BOTH Frontend & Backend Admin API
1. Route your custom API domain (`api.yourdomain.com`) through Cloudflare DNS (Proxied / Orange Cloud) pointing to your Railway service, and restrict direct Railway public URL access (or keep `CLOUDFLARE_ACCESS_ENABLED=true` so Spring Boot strictly rejects any `/api/v1/admin/**` request lacking a valid RS256 Cloudflare Access JWT signed by your team JWKS!).
2. In **Cloudflare Zero Trust → Access → Applications**:
   - Protect `https://admin.yourdomain.com/*` AND `https://api.yourdomain.com/api/v1/admin/*` with an **Allow** policy restricted to your single administrator email AND **Require MFA** (WebAuthn/Hardware Key or TOTP).
   - Keep `https://api.yourdomain.com/api/v1/auth/*`, `/api/v1/properties/*`, `/api/v1/search/*`, and `/api/v1/health` accessible to the Android customer app.
3. Copy the Application Audience (`AUD`) tag into `CLOUDFLARE_ACCESS_AUD` in Railway.
4. `CloudflareAccessJwtFilter` validates RS256 signature via `https://<team>.cloudflareaccess.com/cdn-cgi/access/certs`, issuer, audience, expiry, and `email` allowlist **before** Spring Security evaluates the `ADMIN_WEB` JWT, `ROLE_ADMIN`, and active `session_jti`.

---

## 7. Single-Administrator Emergency Recovery Runbook

If the designated administrator loses their password:
1. In your Railway / server environment, temporarily set:
   - `OUTBROKER_ADMIN_PASSWORD=<new-temporary-strong-password>`
   - `OUTBROKER_ADMIN_PASSWORD_RESET=true`
2. Restart the backend once. `AdminAuthService` hashes the new password with BCrypt, revokes all existing admin refresh tokens/sessions, and sets `must_change_password = true`.
3. Immediately set `OUTBROKER_ADMIN_PASSWORD_RESET=false` in Railway and redeploy.
4. Sign in via Cloudflare Access + MFA and immediately rotate the password in **Settings & Security**.

---

## 8. Local Verification Commands

Run these on your local workstation (where Maven and PostgreSQL are installed):
```bash
# Backend unit & security test suite
cd outbroker-backend && mvn test

# React Admin Dashboard production build & Vitest suite
cd outbroker-admin-web && npm run build && npm test -- --run

# Android compilation & Robolectric unit tests
gradle :app:compileDebugKotlin :app:testDebugUnitTest
```

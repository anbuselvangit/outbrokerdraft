package com.example.data.blueprint

object BlueprintDataPart2 {
    val sections: List<BlueprintSection> = listOf(
        BlueprintSection(
            number = 10,
            deliverableCode = "Deliverables H & I",
            title = "10. Complete PostgreSQL Database Design & ER Diagram",
            category = "Backend & Data",
            overview = "Normalized 13-table relational schema with primary/foreign keys, check constraints, PostGIS geometry, and composite indexes.",
            blocks = listOf(
                BlueprintBlock(
                    heading = "Mermaid Entity-Relationship Diagram",
                    tag = EvidenceTag.OUTBROKER_SPEC,
                    summary = "Illustrates every primary relationship across Users, Properties, Media, Interactions, Approval History, Reports, and Audit Logs.",
                    codeTitle = "Mermaid ER Diagram",
                    codeSnippet = """
erDiagram
    USERS ||--o{ PROPERTIES : owns
    USERS ||--o{ FAVOURITES : saves
    USERS ||--o{ ENQUIRIES : sends
    USERS ||--o{ VISIT_SCHEDULES : books
    USERS ||--o{ NOTIFICATIONS : receives
    USERS ||--o{ PROPERTY_REPORTS : files
    USERS ||--o{ ADMIN_ACTIVITY_LOGS : performs
    PROPERTIES ||--o{ PROPERTY_IMAGES : has
    PROPERTIES ||--o{ PROPERTY_AMENITIES : includes
    PROPERTIES ||--o{ FAVOURITES : saved_in
    PROPERTIES ||--o{ ENQUIRIES : receives
    PROPERTIES ||--o{ VISIT_SCHEDULES : hosts
    PROPERTIES ||--o{ PROPERTY_APPROVAL_HISTORY : tracks
    PROPERTIES ||--o{ PROPERTY_REPORTS : flagged_by
                    """.trimIndent()
                ),
                BlueprintBlock(
                    heading = "Production PostgreSQL + PostGIS DDL",
                    tag = EvidenceTag.OUTBROKER_SPEC,
                    summary = "Executable PostgreSQL 16 schema with PostGIS extension, strict status check constraints, and GIST/B-Tree indexes.",
                    codeTitle = "schema_outbroker_postgres.sql",
                    codeSnippet = """
CREATE EXTENSION IF NOT EXISTS postgis;
CREATE EXTENSION IF NOT EXISTS pg_trgm;

CREATE TABLE users (
    id BIGSERIAL PRIMARY KEY,
    full_name VARCHAR(120) NOT NULL,
    email VARCHAR(160) NOT NULL UNIQUE,
    phone VARCHAR(20) NOT NULL,
    password_hash VARCHAR(255) NOT NULL,
    role VARCHAR(20) NOT NULL CHECK (role IN ('TENANT','BUYER','OWNER','ADMIN')),
    status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE' CHECK (status IN ('ACTIVE','SUSPENDED')),
    otp_verified BOOLEAN NOT NULL DEFAULT FALSE,
    city VARCHAR(80),
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE properties (
    id BIGSERIAL PRIMARY KEY,
    owner_id BIGINT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    title VARCHAR(160) NOT NULL,
    description TEXT NOT NULL,
    purpose VARCHAR(10) NOT NULL CHECK (purpose IN ('RENT','SALE')),
    property_type VARCHAR(30) NOT NULL,
    price_amount BIGINT NOT NULL CHECK (price_amount > 0),
    deposit_amount BIGINT NOT NULL DEFAULT 0,
    maintenance_amount BIGINT NOT NULL DEFAULT 0,
    bhk SMALLINT NOT NULL CHECK (bhk BETWEEN 1 AND 12),
    bathrooms SMALLINT NOT NULL CHECK (bathrooms BETWEEN 1 AND 12),
    area_sqft INT NOT NULL CHECK (area_sqft > 50),
    furnishing VARCHAR(25) NOT NULL,
    tenant_preference VARCHAR(20) NOT NULL DEFAULT 'ANY',
    availability_date VARCHAR(40) NOT NULL,
    city VARCHAR(80) NOT NULL,
    locality VARCHAR(120) NOT NULL,
    address TEXT NOT NULL,
    location GEOGRAPHY(Point, 4326) NOT NULL,
    status VARCHAR(25) NOT NULL DEFAULT 'PENDING_APPROVAL'
        CHECK (status IN ('PENDING_APPROVAL','APPROVED','CHANGES_REQUESTED','REJECTED','DEACTIVATED','EXPIRED')),
    verified_badge BOOLEAN NOT NULL DEFAULT FALSE,
    rejection_reason TEXT,
    reviewed_by_admin_id BIGINT REFERENCES users(id),
    reviewed_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_properties_public_search ON properties(status, purpose, city, price_amount);
CREATE INDEX idx_properties_location_gist ON properties USING GIST(location);
CREATE INDEX idx_properties_locality_trgm ON properties USING GIN(locality gin_trgm_ops);

CREATE TABLE property_approval_history (
    id BIGSERIAL PRIMARY KEY,
    property_id BIGINT NOT NULL REFERENCES properties(id) ON DELETE CASCADE,
    admin_id BIGINT REFERENCES users(id),
    previous_status VARCHAR(25) NOT NULL,
    new_status VARCHAR(25) NOT NULL,
    decision_note TEXT NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE admin_activity_logs (
    id BIGSERIAL PRIMARY KEY,
    admin_id BIGINT NOT NULL REFERENCES users(id),
    action_type VARCHAR(40) NOT NULL,
    target_type VARCHAR(30) NOT NULL,
    target_id BIGINT NOT NULL,
    summary TEXT NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);
                    """.trimIndent()
                )
            )
        ),
        BlueprintSection(
            number = 11,
            deliverableCode = "Deliverable J",
            title = "11. Complete REST API Documentation (12 Groups)",
            category = "Backend & Data",
            overview = "Full REST endpoint catalog covering methods, authentication/RBAC rules, payloads, and DB operations.",
            blocks = listOf(
                BlueprintBlock(
                    heading = "Core Public, User, Property & Interaction APIs",
                    tag = EvidenceTag.OUTBROKER_SPEC,
                    summary = "All endpoints return consistent JSON envelopes with HTTP 400/401/403/404/409/429 error contracts.",
                    tableHeaders = listOf("Group & Endpoint", "Auth / Role", "Purpose & DB Action"),
                    tableRows = listOf(
                        listOf("POST /api/v1/auth/register", "Public", "Create user (Tenant/Buyer/Owner), hash password, emit OTP"),
                        listOf("POST /api/v1/auth/login", "Public", "Verify BCrypt + ACTIVE status -> return JWT + refresh token"),
                        listOf("POST /api/v1/auth/verify-otp", "Public", "Confirm 6-digit OTP -> set otp_verified=true"),
                        listOf("GET /api/v1/users/me", "Authenticated", "Return authenticated user profile & role permissions"),
                        listOf("POST /api/v1/properties", "OWNER", "Create listing forced to PENDING_APPROVAL + history log"),
                        listOf("PUT /api/v1/properties/{id}", "OWNER (Own)", "Update listing; critical diff triggers PENDING_APPROVAL"),
                        listOf("POST /api/v1/properties/{id}/images/presign", "OWNER (Own)", "Issue S3/R2 presigned upload URL + save image metadata"),
                        listOf("GET /api/v1/search/properties", "Public / All", "Search ONLY status=APPROVED with multi-facet + pagination"),
                        listOf("GET /api/v1/search/nearby", "Public / All", "PostGIS ST_DWithin radius search + ST_Distance sorting"),
                        listOf("POST/DELETE /api/v1/favourites/{propId}", "TENANT/BUYER", "Idempotent toggle on favourites composite PK"),
                        listOf("POST /api/v1/enquiries", "TENANT/BUYER", "Create enquiry on APPROVED listing + notify Owner"),
                        listOf("PATCH /api/v1/enquiries/{id}/reply", "OWNER (Own)", "Persist owner_reply -> status=REPLIED + notify sender"),
                        listOf("POST /api/v1/visits", "TENANT/BUYER", "Schedule property visit slot + notify Owner"),
                        listOf("GET /api/v1/notifications", "Authenticated", "Fetch user notifications ordered by created_at DESC"),
                        listOf("POST /api/v1/reports", "TENANT/BUYER", "Flag suspicious listing -> inserts property_reports(OPEN)")
                    )
                ),
                BlueprintBlock(
                    heading = "Admin & Dashboard REST APIs",
                    tag = EvidenceTag.OUTBROKER_SPEC,
                    summary = "Strictly guarded by Spring Security `@PreAuthorize(\"hasRole('ADMIN')\")`.",
                    tableHeaders = listOf("Endpoint", "Validation", "Transactional DB Effect"),
                    tableRows = listOf(
                        listOf("GET /api/v1/admin/dashboard", "ADMIN JWT", "Aggregate KPIs: pending, approved, rejected, reports, users"),
                        listOf("GET /api/v1/admin/properties/pending", "ADMIN JWT", "Queue of PENDING_APPROVAL + duplicate candidate flags"),
                        listOf("PATCH /api/v1/admin/properties/{id}/approve", "ADMIN JWT", "Set APPROVED + verified_badge=true + history + log + notify"),
                        listOf("PATCH /api/v1/admin/properties/{id}/reject", "ADMIN + non-blank reason", "Set REJECTED + rejection_reason + history + log + notify"),
                        listOf("PATCH /api/v1/admin/properties/{id}/request-changes", "ADMIN + non-blank note", "Set CHANGES_REQUESTED + note + history + log + notify"),
                        listOf("PATCH /api/v1/admin/users/{id}/status", "ADMIN + non-self", "Toggle ACTIVE/SUSPENDED + revoke tokens + audit log"),
                        listOf("PATCH /api/v1/admin/reports/{id}/resolve", "ADMIN", "Resolve/Dismiss report + optional listing unpublish + log"),
                        listOf("GET /api/v1/admin/activity-logs", "ADMIN", "Paginated immutable admin_activity_logs table")
                    )
                )
            )
        ),
        BlueprintSection(
            number = 12,
            deliverableCode = "Deliverable K",
            title = "12. Security & Spring Security RBAC Architecture",
            category = "Security",
            overview = "Defense-in-depth security preventing URL tampering, privilege escalation, unapproved listing leaks, and injection attacks.",
            blocks = listOf(
                BlueprintBlock(
                    heading = "Spring Security RBAC & Method-Level Guards",
                    tag = EvidenceTag.OUTBROKER_SPEC,
                    summary = "Authorization is enforced server-side on every controller and service method — never relying solely on frontend route hiding.",
                    codeTitle = "SecurityConfig.java (Spring Boot 3)",
                    codeSnippet = """
@Configuration
@EnableWebSecurity
@EnableMethodSecurity
public class SecurityConfig {
    @Bean
    SecurityFilterChain filterChain(HttpSecurity http, JwtAuthFilter jwtFilter) throws Exception {
        return http
            .csrf(AbstractHttpConfigurer::disable)
            .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            .authorizeHttpRequests(auth -> auth
                .requestMatchers("/api/v1/auth/**", "/api/v1/search/**").permitAll()
                .requestMatchers("/api/v1/admin/**").hasRole("ADMIN")
                .requestMatchers(HttpMethod.POST, "/api/v1/properties/**").hasRole("OWNER")
                .requestMatchers("/api/v1/favourites/**", "/api/v1/visits/**").hasAnyRole("TENANT", "BUYER")
                .anyRequest().authenticated()
            )
            .addFilterBefore(jwtFilter, UsernamePasswordAuthenticationFilter.class)
            .build();
    }
}
                    """.trimIndent(),
                    bullets = listOf(
                        "JWT Authentication: Short-lived HS256/RS256 access tokens (15m) + rotating HTTP-only refresh tokens; secret injected via Railway environment variable.",
                        "Password Hashing: BCrypt (cost 12) or Argon2id; never plaintext or unsalted hashes.",
                        "OTP Protection: 6-digit CSPRNG OTP with 5-minute TTL, max 5 attempts, and IP/phone rate limiting (Bucket4j).",
                        "Secure Image Uploads: Validate MIME magic bytes (JPEG/PNG/WebP), max 5MB per photo, strip EXIF GPS metadata, upload via short-lived presigned URLs.",
                        "SQLi & XSS Defense: Exclusively parameterized JPA/JPQL/native bindings; React auto-escaping + strict CSP headers.",
                        "Account Suspension & Audit: JWT filter checks live user status (cached in Redis with instant invalidation on suspend); all admin actions append to `admin_activity_logs`."
                    )
                )
            )
        ),
        BlueprintSection(
            number = 13,
            deliverableCode = "Deliverable G-Geo",
            title = "13. Location, PostGIS & Map System",
            category = "Backend & Data",
            overview = "Exact geospatial storage, radius queries, distance sorting, and duplicate proximity detection in PostgreSQL/PostGIS.",
            blocks = listOf(
                BlueprintBlock(
                    heading = "PostGIS Radius Search & Duplicate Proximity Queries",
                    tag = EvidenceTag.OUTBROKER_SPEC,
                    summary = "Uses WGS-84 `GEOGRAPHY(Point, 4326)` so meter-accurate spherical distances work natively with GIST spatial indexing.",
                    codeTitle = "postgis_queries.sql",
                    codeSnippet = """
-- 1. Nearby Approved Rental Search within 5km sorted by distance
SELECT p.id, p.title, p.price_amount, p.locality,
       ROUND((ST_Distance(
           p.location,
           ST_SetSRID(ST_MakePoint(:lng, :lat), 4326)::geography
       ) / 1000.0)::numeric, 2) AS distance_km
FROM properties p
WHERE p.status = 'APPROVED'
  AND p.purpose = 'RENT'
  AND ST_DWithin(
      p.location,
      ST_SetSRID(ST_MakePoint(:lng, :lat), 4326)::geography,
      :radiusMeters
  )
ORDER BY distance_km ASC
LIMIT 20 OFFSET :offset;

-- 2. Admin Duplicate Listing Detection within 250 meters
SELECT candidate.id, candidate.title,
       ST_Distance(candidate.location, target.location) AS dist_meters
FROM properties candidate
JOIN properties target ON target.id = :submittedPropertyId
WHERE candidate.id <> target.id
  AND candidate.purpose = target.purpose
  AND candidate.bhk = target.bhk
  AND ST_DWithin(candidate.location, target.location, 250);
                    """.trimIndent()
                )
            )
        ),
        BlueprintSection(
            number = 14,
            deliverableCode = "Deliverable UI",
            title = "14. OUTBROKER Independent Red & White UI Design System",
            category = "UI/UX Analysis",
            overview = "Complete visual token specification ensuring a clean, modern Red & White identity without copying NoBroker branding or assets.",
            blocks = listOf(
                BlueprintBlock(
                    heading = "Color, Typography & Component Tokens",
                    tag = EvidenceTag.OUTBROKER_SPEC,
                    summary = "Applied uniformly across Tenant, Buyer, Owner, Admin, and Blueprint modules on mobile, tablet, and desktop.",
                    tableHeaders = listOf("Token / Component", "Specification", "Usage Rule"),
                    tableRows = listOf(
                        listOf("Primary Red", "#C62828 / #D32F2F (OnPrimary #FFFFFF)", "Primary CTAs, active nav highlights, key icons — never full-screen red walls"),
                        listOf("Headings & Ink", "Deep Red #8E0000 / Ink #18181B", "High-contrast readable headings and price figures"),
                        listOf("Surfaces & Canvas", "Pure White #FFFFFF cards on #F5F6F8 canvas", "1dp hairline #E4E4E7 borders + subtle elevation"),
                        listOf("Status Badges", "Green (Approved), Orange (Pending), Amber (Changes), Red (Rejected)", "Accessible high-contrast pill badges on every listing"),
                        listOf("Typography", "Plus Jakarta Sans (Display/Prices) + Inter (UI) + JetBrains Mono (Code)", "Strict typographic hierarchy with sp accessibility scaling"),
                        listOf("Responsive Layout", "Bottom NavBar (<600dp), NavigationRail (>=600dp), Max-width containers", "Seamless phone, foldable, tablet, and web adaptation")
                    )
                )
            )
        ),
        BlueprintSection(
            number = 15,
            deliverableCode = "Deliverable L",
            title = "15. Testing & Quality Assurance (14 Scenarios)",
            category = "QA & DevOps",
            overview = "Verification test matrix covering happy paths, mandatory approval isolation, security boundaries, and edge cases.",
            blocks = listOf(
                BlueprintBlock(
                    heading = "Comprehensive QA Test Matrix",
                    tag = EvidenceTag.OUTBROKER_SPEC,
                    summary = "Automated via JUnit 5 + Spring MockMvc + Testcontainers (PostgreSQL/PostGIS) + React/Compose UI tests.",
                    tableHeaders = listOf("Scenario", "Test Input / Action", "Expected Verification Result"),
                    tableRows = listOf(
                        listOf("1. Registration", "Valid Owner signup + OTP", "User persisted with BCrypt hash; Admin role rejected if tampered"),
                        listOf("2. Login", "Valid vs Suspended user", "Active receives JWT; Suspended receives 403 Forbidden"),
                        listOf("3. Property Submit", "Owner submits valid 2BHK", "Forced PENDING_APPROVAL; NOT returned in Tenant/Buyer search"),
                        listOf("4. Critical Edit", "Owner changes rent on Approved flat", "Auto-reverts to PENDING_APPROVAL; hidden from search; history logged"),
                        listOf("5. Image Upload", "Valid JPG vs 12MB EXE spoof", "JPG uploads via presigned URL; spoofed file rejected 400"),
                        listOf("6. Search & Filters", "City + BHK + Budget + Amenities", "Returns ONLY APPROVED listings matching all predicates"),
                        listOf("7. Nearby PostGIS", "Lat/Lng + 5km radius", "Returns accurate Haversine/ST_DWithin results sorted by distance"),
                        listOf("8. Favourites", "Tenant saves & relogs", "Favourite persists in PostgreSQL/Room across logout/restart"),
                        listOf("9. Enquiries", "Tenant sends; Owner replies", "Persisted in enquiries; notifications created for both parties"),
                        listOf("10. Admin Approval", "Admin approves pending flat", "Status=APPROVED, visible in search, audit log & owner notification"),
                        listOf("11. Admin Rejection", "Reject without vs with reason", "Blank reason blocked 400; valid reason sets REJECTED + notifies owner"),
                        listOf("12. Unauthorized Access", "Tenant calls /admin/properties/approve", "Spring Security blocks with 403 Forbidden; DB unchanged"),
                        listOf("13. Invalid Inputs", "Negative price, SQL payload in query", "Bean Validation rejects 400; parameterized SQL neutralizes payload"),
                        listOf("14. Duplicate Listings", "2nd flat 60m away with same BHK", "Admin Approval Center flags DuplicateMatch warning before approval")
                    )
                )
            )
        ),
        BlueprintSection(
            number = 16,
            deliverableCode = "Deliverable M",
            title = "16. Performance, Caching & Railway Deployment",
            category = "QA & DevOps",
            overview = "Production hardening, query tuning, CDN media optimization, backups, observability, and Railway CI/CD topology.",
            blocks = listOf(
                BlueprintBlock(
                    heading = "Optimization & Railway Cloud Deployment Plan",
                    tag = EvidenceTag.OUTBROKER_SPEC,
                    summary = "Separates stateless Spring Boot compute on Railway from managed PostgreSQL/PostGIS and external S3/R2 object storage.",
                    bullets = listOf(
                        "Database Optimization: Composite B-Tree index `(status, purpose, city, price_amount)`, PostGIS GIST spatial index on `location`, HikariCP connection pooling, and Flyway versioned migrations.",
                        "Caching: Redis cache for hot city/locality autocomplete and public search pages (30–60s TTL), evicted immediately on Admin Approval/Rejection events.",
                        "Image Optimization: WebP/AVIF transcoding + responsive thumbnails (400w card / 1200w detail) served via Cloudflare R2 / CloudFront CDN with immutable cache headers.",
                        "Railway Deployment: Separate Railway services for `outbroker-api` (Dockerfile multi-stage Java 21 Spring Boot), `outbroker-web` (React Vite static/Node), and managed PostgreSQL with PostGIS.",
                        "Environment & Security: Secrets (`JWT_SECRET`, `DATABASE_URL`, `R2_ACCESS_KEY`, `SMTP_PASS`) injected exclusively via Railway Variables; automatic TLS/HTTPS enforced.",
                        "Observability & Backups: Structured JSON logging (Logback), Spring Boot Actuator `/actuator/health` & Micrometer metrics, automated daily `pg_dump` backups to off-site encrypted bucket."
                    )
                )
            )
        ),
        BlueprintSection(
            number = 17,
            deliverableCode = "Deliverable A-Comp",
            title = "17. Competitive Analysis (NoBroker vs. Market)",
            category = "Product Teardown",
            overview = "Fact-based comparison of NoBroker against 99acres, Magicbricks, and Housing.com, highlighting OUTBROKER's strategic opportunities.",
            blocks = listOf(
                BlueprintBlock(
                    heading = "Market Comparison Matrix",
                    tag = EvidenceTag.VERIFIED_FACT,
                    summary = "Synthesizes verified public capabilities across India's top four real estate portals.",
                    tableHeaders = listOf("Dimension", "NoBroker", "99acres / Magicbricks", "Housing.com", "OUTBROKER Opportunity"),
                    tableRows = listOf(
                        listOf("Brokerage Model", "Zero brokerage (Owner-direct)", "Heavy broker & builder inventory", "Mixed brokers & owners", "Strict verified Owner-direct"),
                        listOf("Listing Verification", "Phone OTP + 12–24h tele-check", "Geotagged photos / paid verify", "GPS photo + tele-verify", "Mandatory pre-publish Admin Verification + Duplicate Radar"),
                        listOf("Search Depth", "Strong tenant prefs (veg/family)", "Deep price trends & commercial", "Clean map heatmaps & UI", "PostGIS radius + Buyer Side-by-Side Comparison"),
                        listOf("Weaknesses", "Aggressive paid-plan upsells; occasional rogue brokers", "Broker spam calls & duplicate listings", "Strict owner lead-unlock paywalls", "Clean transparent UX, zero spam, full approval audit trail")
                    )
                )
            )
        ),
        BlueprintSection(
            number = 18,
            deliverableCode = "Deliverables N & O",
            title = "18. OUTBROKER 13-Phase Development Roadmap & Checklist",
            category = "Roadmap",
            overview = "Interactive 13-phase engineering execution blueprint with persistent task completion tracking saved in the local database.",
            blocks = listOf(
                BlueprintBlock(
                    heading = "How to Use the Interactive Checklist Below",
                    tag = EvidenceTag.OUTBROKER_SPEC,
                    summary = "Check off milestones across all 13 phases as your team ships the React.js + Spring Boot + PostgreSQL/PostGIS production platform. Progress saves automatically.",
                    bullets = listOf(
                        "Phases 1–3 establish domain rules, Red & White design tokens, and PostgreSQL/PostGIS Flyway migrations.",
                        "Phases 4–8 deliver Spring Boot APIs, JWT/RBAC, mandatory Admin Approval Gate, PostGIS search, and R2/S3 image storage.",
                        "Phases 9–13 complete User & 11-Module Admin Dashboards, full integration, Testcontainers QA, and Railway production go-live."
                    )
                )
            )
        )
    )

    val roadmapPhases: List<RoadmapPhase> = listOf(
        RoadmapPhase(1, "Phase 1: Requirements & Planning", "None", "PRD, Role Matrix, Approval SLA Spec", "Sign-off on 4 roles & approval rules", listOf("Finalize 4-role RBAC permission matrix", "Lock mandatory PENDING_APPROVAL publishing rule", "Define duplicate detection thresholds & expiry policy")),
        RoadmapPhase(2, "Phase 2: UI/UX Design (Red & White)", "Phase 1", "Figma Red & White Design System & 20 screens", "WCAG contrast pass & responsive frames", listOf("Define Red (#C62828) & White design tokens", "Design Tenant, Buyer, Owner & 11-module Admin views", "Specify empty, loading, error & status badge states")),
        RoadmapPhase(3, "Phase 3: Database Design (PostgreSQL + PostGIS)", "Phase 1", "Flyway V1–V3 SQL migrations & ER Diagram", "All 13 tables, FKs, GIST & trigram indexes verified", listOf("Enable PostGIS & pg_trgm extensions", "Create 13 relational tables with status CHECK constraints", "Add spatial GIST & composite search indexes")),
        RoadmapPhase(4, "Phase 4: Backend Core (Spring Boot 3)", "Phase 3", "Bootstrapped layered Spring Boot service", "Clean build + /actuator/health passing", listOf("Set up Controller, Service, Repository & DTO layers", "Configure global exception handler & Bean Validation", "Wire HikariCP & Flyway migrations")),
        RoadmapPhase(5, "Phase 5: Authentication & Spring Security RBAC", "Phase 4", "JWT Auth, OTP verification, Role Guards", "401/403 verified for unauthorized endpoints", listOf("Implement BCrypt password hashing & JWT filter", "Build 6-digit OTP verification with rate limiting", "Enforce @PreAuthorize across Tenant/Buyer/Owner/Admin")),
        RoadmapPhase(6, "Phase 6: Property Management & Approval Engine", "Phase 5", "Owner CRUD + Critical-Edit Re-Approval Service", "No listing leaks without Admin APPROVED status", listOf("Force PENDING_APPROVAL on every POST /properties", "Implement critical-field diff trigger on PUT edits", "Build transactional Approve/Reject/Request Changes engine")),
        RoadmapPhase(7, "Phase 7: Search, Filters & PostGIS Geospatial", "Phase 6", "Multi-facet Search + Nearby Map Endpoints", "Sub-50ms spatial & filtered pagination queries", listOf("Hard-enforce status='APPROVED' in all public queries", "Implement ST_DWithin & ST_Distance PostGIS queries", "Add locality trigram autocomplete & sorting")),
        RoadmapPhase(8, "Phase 8: External Object Storage (S3 / R2)", "Phase 6", "Presigned image upload & CDN delivery", "Verified MIME validation & WebP serving", listOf("Configure Cloudflare R2 / AWS S3 bucket & CORS", "Build presigned PUT endpoint with MIME & size checks", "Store cover/order metadata in property_images")),
        RoadmapPhase(9, "Phase 9: User Dashboards (Tenant, Buyer, Owner)", "Phases 5–8", "React.js + Android Tenant/Buyer/Owner flows", "All end-to-end user journeys A–J working", listOf("Build Tenant Rent discovery, filters, map & visits", "Build Buyer Sale search & side-by-side comparison", "Build Owner listing wizard, status tracker & leads desk")),
        RoadmapPhase(10, "Phase 10: Admin Dashboard (11 Modules)", "Phases 6 & 9", "Full 11-section Admin Verification Control Center", "Approval, Duplicate Check & Audit Logs verified", listOf("Implement Property Approval & Verification workbench", "Wire Duplicate Detection & User Suspension controls", "Build Analytics, Reported Queue & immutable Audit Logs")),
        RoadmapPhase(11, "Phase 11: Full-Stack Integration", "Phases 9 & 10", "Connected Frontend, Android & Spring Boot API", "Zero mock endpoints; live real-time notifications", listOf("Connect React & Android Retrofit client to Spring API", "Verify Owner Submit -> Admin Approve -> Tenant Live flow", "End-to-end notification delivery across all 4 roles")),
        RoadmapPhase(12, "Phase 12: Testing & QA", "Phase 11", "Automated JUnit, Testcontainers & E2E suites", "All 14 QA scenarios passing with zero blockers", listOf("Run Spring Security RBAC & negative access tests", "Validate PostGIS accuracy & duplicate detection tests", "Perform responsive QA on mobile, tablet & desktop")),
        RoadmapPhase(13, "Phase 13: Production Deployment (Railway)", "Phase 12", "Live HTTPS OUTBROKER platform on Railway", "Zero-downtime deploy, backups & monitoring active", listOf("Provision Railway PostgreSQL+PostGIS & Spring service", "Configure env secrets, custom domain & TLS/HTTPS", "Enable automated daily DB backups & health alerts"))
    )

    val allSections: List<BlueprintSection> = BlueprintDataPart1.sections + sections
}

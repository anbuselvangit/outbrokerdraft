package com.example.data.blueprint

object BlueprintDataPart1 {
    val sections: List<BlueprintSection> = listOf(
        BlueprintSection(
            number = 1,
            deliverableCode = "Deliverable A",
            title = "1. NoBroker Application Overview & Ecosystem",
            category = "Product Teardown",
            overview = "Complete analysis of NoBroker.in's zero-brokerage PropTech purpose, freemium hybrid business model, audiences, and multi-app ecosystem.",
            blocks = listOf(
                BlueprintBlock(
                    heading = "Purpose, Target Audience & Core Value Proposition",
                    tag = EvidenceTag.VERIFIED_FACT,
                    summary = "NoBroker eliminates real estate middlemen/brokers across major Indian metros by enabling direct owner-to-tenant and owner-to-buyer connections.",
                    bullets = listOf(
                        "Target Audiences: Urban Tenants seeking commission-free rentals, Home Buyers looking for direct resale/primary deals, Property Owners/Sellers wanting fast closure, and Gated Society RWAs (via NoBrokerHood).",
                        "Core Value Proposition: Eliminates 1–2 months' rent brokerage and 1–2% sale commission while bundling relocation, legal agreements, and home services in one funnel.",
                        "Business Model (Freemium Hybrid): Free listing & capped free owner contacts; monetized via Tenant/Owner/Buyer/Seller subscription plans (Relax, Super Relax, MoneyBack), PayRent credit-card processing fees, rental agreements, packers & movers, home cleaning/painting, and home loan referrals.",
                        "Ecosystem Modules: Core Residential Rent/Buy/Commercial/Plots marketplace + NoBrokerHood (visitor/society ERP) + PayRent (credit-card rent fintech) + Home Services & Interiors."
                    )
                ),
                BlueprintBlock(
                    heading = "OUTBROKER Strategic Differentiation",
                    tag = EvidenceTag.OUTBROKER_SPEC,
                    summary = "OUTBROKER adopts the direct zero-brokerage model while replacing reactive post-listing moderation with a mandatory pre-publication Admin Approval & Verification Gate.",
                    bullets = listOf(
                        "Four strictly isolated RBAC roles (Tenant, Buyer, Owner, Admin) running on a unified React.js + Spring Boot + PostgreSQL/PostGIS stack.",
                        "Zero unverified listings ever reach public Tenant/Buyer search (enforced at both Spring Security and PostgreSQL SQL query layers).",
                        "Transparent rejection reasons, change-request loops, duplicate geospatial detection, and immutable admin audit logs."
                    )
                )
            )
        ),
        BlueprintSection(
            number = 2,
            deliverableCode = "Deliverable B",
            title = "2. Complete Feature Inventory (All 11 Categories)",
            category = "Product Teardown",
            overview = "Exhaustive categorized inventory of discoverable NoBroker features paired with what happens before/after each action and required backend operations.",
            blocks = listOf(
                BlueprintBlock(
                    heading = "Role-Based & Platform Feature Matrix",
                    tag = EvidenceTag.VERIFIED_FACT,
                    summary = "Every feature maps to a user persona, trigger state, post-action outcome, and backend service call.",
                    tableHeaders = listOf("Category", "Core Features", "Backend / DB Operation"),
                    tableRows = listOf(
                        listOf("Tenant", "Rent search, BHK/budget/food/furnishing filters, Save Shortlist, Get Owner Contact, Schedule Visit, Report Broker/Fake", "Indexed PostGIS query (status=APPROVED), insert favourites/enquiries/visits, notify owner"),
                        listOf("Owner", "Multi-step Post Property wizard, Photo upload, Edit listing, Manage Leads/Visits, Subscription boost plans", "Insert properties(PENDING_APPROVAL), S3/R2 signed image upload, critical-field re-approval trigger"),
                        listOf("Buyer", "Resale/New home search, Price/sqft & EMI indicators, Side-by-side comparison, Seller contact, Legal/Loan help", "Sale catalog query, comparison aggregation, enquiry & visit creation"),
                        listOf("Seller", "Sale property listing, Pricing/carpet area/title metadata, Buyer lead management, Assisted closing", "Property lifecycle management, document/verification audit, enquiry replies"),
                        listOf("Guest", "Homepage browse, City/Locality search, Filter preview; gated contact reveal requiring OTP login", "Public read-only search endpoint with contact masking & rate limiting"),
                        listOf("Admin", "11-module Verification Desk: Pending queue, Approve/Reject/Request Changes, Duplicate check, User suspend, Report moderation", "RBAC @PreAuthorize(ADMIN), @Transactional status update + approval_history + admin_activity_logs"),
                        listOf("Super Admin", "Admin role provisioning, System config (expiry days, duplicate radius, re-approval toggles), Global audit exports", "Role elevation audit, system_settings upsert, immutable log export"),
                        listOf("Property Mgmt", "Draft, Pending, Changes Requested, Approved, Expired, Deactivated, Deleted lifecycle + photo reordering", "State machine validator + scheduled Spring @Scheduled expiry job"),
                        listOf("Communication", "Masked/Direct owner contact, In-app enquiry threads, Visit slot confirmation, Push/Email/SMS notifications", "Enquiry & Visit entities + async notification dispatcher (FCM/SMTP/SMS)"),
                        listOf("Payments", "Freemium contact quota, Subscription plans (Relax/MoneyBack), PayRent credit-card rent transfer", "Payment gateway webhooks (Razorpay/Stripe), idempotent ledger & entitlement table"),
                        listOf("Ancillary Services", "Online Rental Agreements, Packers & Movers, Home Cleaning/Painting, Home Loans, NoBrokerHood society sync", "Modular partner-fulfillment service endpoints decoupled via event bus")
                    )
                )
            )
        ),
        BlueprintSection(
            number = 3,
            deliverableCode = "Deliverable C",
            title = "3. Screen-by-Screen UI/UX Teardown (20 Screens)",
            category = "UI/UX Analysis",
            overview = "Detailed reverse engineering of all 20 core screens covering purpose, components, validations, empty/loading/error states, API calls, and DB effects.",
            blocks = listOf(
                BlueprintBlock(
                    heading = "Onboarding, Discovery & Property Screens (1–10)",
                    tag = EvidenceTag.TECHNICAL_INFERENCE,
                    summary = "Publicly observable NoBroker screen architecture translated into OUTBROKER's deterministic API and state contracts.",
                    tableHeaders = listOf("Screen", "Key UI & Validation", "Expected API & DB Ops"),
                    tableRows = listOf(
                        listOf("1. Splash", "Brand crest, session token check, loading pulse", "GET /auth/me -> validate JWT & user status"),
                        listOf("2. Login", "Email/Phone + Password, suspended-user error banner", "POST /auth/login -> verify BCrypt, issue JWT"),
                        listOf("3. Registration", "Name, Email, Phone, Role (Tenant/Buyer/Owner), Password >= 6 chars", "POST /auth/register -> unique email check, send OTP"),
                        listOf("4. OTP Verify", "6-digit numeric inputs, resend cooldown timer, invalid OTP state", "POST /auth/verify-otp -> set otp_verified=true"),
                        listOf("5. Home", "Rent/Buy mode, City selector, Locality search bar, verified cards", "GET /search/properties?status=APPROVED&page=0"),
                        listOf("6. Search", "Autocomplete locality input, recent searches, quick BHK chips", "GET /search/autocomplete?q=... -> trigram index"),
                        listOf("7. Filters", "Budget range, Property type, BHK, Furnishing, Amenities, Radius km, Sort", "Client filter DTO -> GET /search/properties"),
                        listOf("8. Results", "Card list/grid, count badge, empty-reset CTA, skeleton loader", "Paginated Slice/Page from properties + cover image"),
                        listOf("9. Property Details", "Carousel, Price/Deposit/Sqft, Specs, Amenities, Owner CTA, Report", "GET /properties/{id} (approved or owner/admin only)"),
                        listOf("10. Image Gallery", "Fullscreen swipe pager, caption, zoom, photo index badge", "Loads CDN/Object-Storage URLs from property_images")
                    )
                ),
                BlueprintBlock(
                    heading = "Map, Owner Workflow, User Hub & Admin Screens (11–20)",
                    tag = EvidenceTag.OUTBROKER_SPEC,
                    summary = "Complete state and API mapping for geospatial map, owner listing forms, enquiries, notifications, and Admin verification.",
                    tableHeaders = listOf("Screen", "Key UI & Validation", "Expected API & DB Ops"),
                    tableRows = listOf(
                        listOf("11. Map View", "Interactive pin markers with price pills, radius overlay, preview card", "GET /search/nearby?lat=&lng=&radiusKm= (PostGIS)"),
                        listOf("12. Add Property", "Multi-step wizard, Photo Picker upload, Lat/Lng picker, strict validation", "POST /properties -> forces status=PENDING_APPROVAL"),
                        listOf("13. Edit Property", "Pre-filled form, critical-edit re-approval banner", "PUT /properties/{id} -> diffs critical fields"),
                        listOf("14. My Properties", "Owner list with Green/Orange/Red status pills, rejection reason banner", "GET /owner/properties -> scoped by JWT userId"),
                        listOf("15. Saved", "Favourite property cards, unsave toggle, empty browse CTA", "GET /favourites + DELETE /favourites/{propertyId}"),
                        listOf("16. Enquiries", "Sent/Received threads, inline owner reply input, status chip", "GET /enquiries + PATCH /enquiries/{id}/reply"),
                        listOf("17. Notifications", "Unread crimson dot, Mark All Read, tap-to-property deep link", "GET /notifications + PATCH /notifications/read"),
                        listOf("18. Profile", "User details, role badge, verification status, logout", "GET /users/me + PUT /users/me"),
                        listOf("19. Settings", "Notification prefs, account security, backend API status", "GET/PUT /users/preferences"),
                        listOf("20. Admin Dashboard", "11-section nav rail/drawer, KPI cards, Approval Queue, Audit Logs", "GET /admin/dashboard + /admin/properties/pending")
                    )
                )
            )
        ),
        BlueprintSection(
            number = 4,
            deliverableCode = "Deliverable D",
            title = "4. Complete User Journeys (A through N)",
            category = "Workflows",
            overview = "End-to-end step-by-step operational flows for all 14 critical journeys across Tenants, Buyers, Owners, and Administrators.",
            blocks = listOf(
                BlueprintBlock(
                    heading = "Journeys A–G: Discovery, Listing & Contact",
                    tag = EvidenceTag.OUTBROKER_SPEC,
                    summary = "Maps starting point, user actions, backend transactions, DB changes, and notifications.",
                    bullets = listOf(
                        "A. New User Registration: Splash -> Register -> Choose Role (Tenant/Buyer/Owner) -> Submit -> Validate unique email & hash password -> OTP Verify -> Save session -> Role Dashboard.",
                        "B. Tenant Searching Rental: Tenant Home -> Enter Locality/BHK/Budget/Furnishing -> GET /search?purpose=RENT (SQL enforces status=APPROVED) -> Open Property Details -> Verified listing displayed.",
                        "C. Buyer Searching & Comparing: Buyer Home -> Filter SALE properties -> Tap 'Compare' on 2–3 listings -> Side-by-side Compare Screen (Total Price, Rs/sqft, Area, Amenities) -> Contact Seller.",
                        "D. Owner Posting Property: Owner Dashboard -> Add Property Wizard -> Attach photos via Photo Picker -> Submit -> Backend forces status=PENDING_APPROVAL + writes approval_history + notifies Admin & Owner.",
                        "E. Owner Editing Property: My Properties -> Edit -> Change price/location/BHK -> Backend detects critical field diff -> Auto-reverts status from APPROVED to PENDING_APPROVAL + hides from public search until re-verified.",
                        "F. Owner Managing Enquiries: Owner Leads -> Open incoming Tenant/Buyer enquiry -> Enter reply -> Updates enquiries(REPLIED) -> Notifies Tenant/Buyer.",
                        "G. Tenant Contacting Owner: Property Details -> Contact Owner -> Enter message -> Inserts enquiries(OPEN) -> Dispatches real-time notification to Owner."
                    )
                ),
                BlueprintBlock(
                    heading = "Journeys H–N: Visits, Reports & Mandatory Admin Governance",
                    tag = EvidenceTag.OUTBROKER_SPEC,
                    summary = "Covers visit scheduling, favourites, abuse reporting, and full Admin approval/rejection/moderation journeys.",
                    bullets = listOf(
                        "H. Scheduling Property Visit: Property Details -> Schedule Visit -> Pick date & time slot -> Inserts visit_schedules(REQUESTED) -> Owner notified -> Owner confirms -> Visitor notified.",
                        "I. Saving Favourite: Property Card/Detail -> Tap Heart -> Toggle row in favourites(user_id, property_id) -> Persists across logout/restarts.",
                        "J. Reporting Suspicious Listing: Property Details -> Report -> Choose category & details -> Inserts property_reports(OPEN) -> Appears in Admin Reported Properties queue.",
                        "K. Admin Reviewing Property: Admin Panel -> Pending Properties / Approval Center -> Inspect images, coordinates, price sanity, owner account, and automatic Duplicate Detection alert.",
                        "L. Admin Approving Property: Approval Center -> Approve -> @Transactional sets status=APPROVED & verified_badge=true -> Logs property_approval_history & admin_activity_logs -> Notifies Owner -> Immediately appears in Tenant/Buyer search.",
                        "M. Admin Rejecting / Requesting Changes: Approval Center -> Reject or Request Changes -> Mandatory reason dialog -> Sets status=REJECTED/CHANGES_REQUESTED (remains hidden) -> Logs audit trail -> Notifies Owner with exact reason.",
                        "N. Admin Managing Users: Admin -> User Management -> Suspend/Reactivate account with reason -> Updates users.status -> Logs admin_activity_logs -> Blocks suspended user's JWT/login."
                    )
                )
            )
        ),
        BlueprintSection(
            number = 5,
            deliverableCode = "Deliverable E",
            title = "5. Property Listing Management & Status Lifecycle",
            category = "Workflows",
            overview = "State machine design ensuring zero unverified listings can ever leak into public discovery.",
            blocks = listOf(
                BlueprintBlock(
                    heading = "Enforced Status State Machine",
                    tag = EvidenceTag.OUTBROKER_SPEC,
                    summary = "Transitions are validated on the Spring Boot service layer and mirrored in OUTBROKER's repository layer.",
                    codeTitle = "Mermaid Property Lifecycle Diagram",
                    codeSnippet = """
stateDiagram-v2
    [*] --> DRAFT
    DRAFT --> PENDING_APPROVAL: Owner Submits (Auto-Forced)
    PENDING_APPROVAL --> APPROVED: Admin Approves (Live in Search)
    PENDING_APPROVAL --> CHANGES_REQUESTED: Admin Requests Changes + Note
    PENDING_APPROVAL --> REJECTED: Admin Rejects + Mandatory Reason
    CHANGES_REQUESTED --> PENDING_APPROVAL: Owner Updates & Resubmits
    REJECTED --> PENDING_APPROVAL: Owner Fixes Issues & Resubmits
    APPROVED --> PENDING_APPROVAL: Critical Edit (Price/Location/Type/BHK)
    APPROVED --> EXPIRED: Auto-Expiry Cron (90 Days)
    APPROVED --> DEACTIVATED: Owner/Admin Deactivates
    DEACTIVATED --> PENDING_APPROVAL: Owner Reactivates
    REJECTED --> DELETED: Permanent Removal
    DEACTIVATED --> DELETED: Permanent Removal
                    """.trimIndent()
                )
            )
        ),
        BlueprintSection(
            number = 6,
            deliverableCode = "Deliverable G-Search",
            title = "6. Property Search Engine Architecture",
            category = "Backend & Data",
            overview = "Multi-facet filtering, geospatial radius search, sorting, pagination, and recommendation strategy.",
            blocks = listOf(
                BlueprintBlock(
                    heading = "Filter Pipeline & Technical Implementation",
                    tag = EvidenceTag.OUTBROKER_SPEC,
                    summary = "Combines PostgreSQL B-Tree indexes, GIN/trigram text search, and PostGIS GIST spatial indexes with mandatory APPROVED-only predicate.",
                    bullets = listOf(
                        "Mandatory Visibility Guard: Every public Specification / CriteriaQuery injects `p.status = 'APPROVED'` at the repository root—cannot be overridden by client query params.",
                        "Location & Locality Autocomplete: PostgreSQL `pg_trgm` GIN index on `(city, locality, address)` for sub-15ms typo-tolerant prefix search.",
                        "Multi-Facet Filtering: Dynamic JPA Specifications combining purpose, city, property_type, bhk, furnishing, tenant_preference, min/max budget, and amenity EXISTS subquery.",
                        "Nearby & Map Viewport Search: PostGIS `ST_DWithin(location, ST_MakePoint(:lng, :lat)::geography, :radiusMeters)` and bounding-box `ST_MakeEnvelope` for map panning.",
                        "Pagination & Sorting: Keyset or Spring Data `Pageable` (default size=20) supporting NEWEST, PRICE_ASC, PRICE_DESC, AREA_DESC, and DISTANCE_ASC.",
                        "Recommendations: Weighted scoring over user's saved/enquired locality, ±20% budget band, and matching BHK."
                    )
                )
            )
        ),
        BlueprintSection(
            number = 7,
            deliverableCode = "Deliverable H-Model",
            title = "7. Comprehensive Property Data Model",
            category = "Backend & Data",
            overview = "Canonical property attribute schema capturing pricing, spatial coordinates, verification metadata, and owner relations.",
            blocks = listOf(
                BlueprintBlock(
                    heading = "Core Property Fields & Constraints",
                    tag = EvidenceTag.OUTBROKER_SPEC,
                    summary = "Every listing stores full physical, commercial, geospatial, and verification audit attributes.",
                    tableHeaders = listOf("Attribute Group", "Fields", "Validation / Notes"),
                    tableRows = listOf(
                        listOf("Classification", "property_type, purpose (RENT/SALE), title, description", "Enum-constrained; title 10–140 chars"),
                        listOf("Financials", "price_amount, deposit_amount, maintenance_amount", "BIGINT INR; price > 0; price/sqft derived"),
                        listOf("Specifications", "bhk, bathrooms, area_sqft, furnishing, availability_date", "area_sqft > 100; bhk 1..10"),
                        listOf("Geospatial", "city, locality, address, latitude, longitude, location_geog", "PostGIS GEOGRAPHY(Point, 4326) + GIST index"),
                        listOf("Relations", "owner_id (FK users), property_images[], property_amenities[]", "Cascade delete; min 1 cover photo"),
                        listOf("Verification", "status, verified_badge, rejection_reason, reviewed_by_admin_id, reviewed_at", "Defaults to PENDING_APPROVAL; verified_badge=false")
                    )
                )
            )
        ),
        BlueprintSection(
            number = 8,
            deliverableCode = "Deliverable F",
            title = "8. Admin Panel Deep Analysis (11 Mandatory Modules)",
            category = "Admin & Governance",
            overview = "Dedicated moderation and governance control plane ensuring listing authenticity, duplicate prevention, and full auditability.",
            blocks = listOf(
                BlueprintBlock(
                    heading = "11-Section Admin Panel Architecture",
                    tag = EvidenceTag.OUTBROKER_SPEC,
                    summary = "Mirrors the live 11-module Admin Panel implemented right inside this OUTBROKER Android app.",
                    bullets = listOf(
                        "1. Dashboard: Real-time KPI cards (Pending Queue, Live Approved, Rejected, Open Reports, Active Users) & recent audit feed.",
                        "2. User Management: Inspect Tenant/Buyer/Owner accounts, verify OTP status, suspend/reactivate abusive users with mandatory reason.",
                        "3. Property Management: Master listing table across all lifecycle statuses with force-deactivate and delete actions.",
                        "4. Property Approval & Verification: Deep inspection workbench — photo gallery audit, coordinate/map check, price-per-sqft sanity check, owner profile inspection, automated Duplicate Detection engine, verification checklist, and Approve / Reject / Request Changes actions.",
                        "5. Pending Properties: Prioritized SLA queue for newly submitted and critically edited re-approval listings.",
                        "6. Approved Properties: Active public catalog showing verifying Admin ID and approval timestamp.",
                        "7. Rejected Properties: Historical rejection registry displaying mandatory rejection reasons and timestamps.",
                        "8. Reported Properties: User-submitted suspicious/fake/broker reports with Dismiss or Unpublish-for-Reverification workflows.",
                        "9. Analytics: Status distribution, Rent vs. Sale ratio, city inventory breakdown, and enquiry/visit conversion metrics.",
                        "10. Admin Activity Logs: Immutable append-only audit ledger (`admin_id`, `action_type`, `target_type`, `target_id`, `summary`, `timestamp`).",
                        "11. Settings: Configurable expiry window (days), duplicate detection radius (meters), critical-edit re-approval switch, and API base URL."
                    )
                )
            )
        ),
        BlueprintSection(
            number = 9,
            deliverableCode = "Deliverable G",
            title = "9. OUTBROKER Full-Stack Backend Architecture",
            category = "Architecture",
            overview = "Production architecture for React.js, Java Spring Boot 3, PostgreSQL + PostGIS, External Object Storage (Cloudflare R2 / AWS S3), and Railway deployment.",
            blocks = listOf(
                BlueprintBlock(
                    heading = "Layered Spring Boot + React + Railway Topology",
                    tag = EvidenceTag.OUTBROKER_SPEC,
                    summary = "Clean layered architecture separating presentation, security filters, business orchestration, and spatial persistence.",
                    codeTitle = "Mermaid System Architecture Diagram",
                    codeSnippet = """
flowchart TD
    Web[React.js Web + Tailwind Red/White] -->|HTTPS + JWT| Gateway[Railway HTTPS Edge]
    Mobile[OUTBROKER Android Compose App] -->|HTTPS + JWT| Gateway
    Gateway --> Security[Spring Security Filter Chain + JWT + Rate Limiter]
    Security --> Controllers[REST Controllers: Auth / Property / Search / Admin]
    Controllers --> Services[Service Layer: ApprovalWorkflowService, DuplicateDetector, SearchService]
    Services --> Repos[Spring Data JPA + PostGIS Spatial Repositories]
    Repos --> PG[(Railway PostgreSQL 16 + PostGIS)]
    Services --> S3[(External Object Storage: Cloudflare R2 / AWS S3 + CDN)]
    Services --> Notify[Notification Service: In-App DB + Email/SMS/FCM]
                    """.trimIndent(),
                    bullets = listOf(
                        "Controller Layer: Thin REST endpoints validating DTOs via Jakarta `@Valid` and enforcing `@PreAuthorize` role rules.",
                        "Service Layer: `@Transactional` orchestration — enforces `PENDING_APPROVAL` on create, critical-field diffing on edit, atomic approve/reject + audit log + owner notification.",
                        "Repository Layer: Spring Data JPA interfaces + native PostGIS spatial queries + Specifications.",
                        "DTO & Mapper Layer: Strictly decouples JPA Entities from HTTP payloads (MapStruct) so sensitive columns (`password_hash`, internal notes) never leak.",
                        "External Object Storage: Presigned PUT URLs (S3/R2) keep binary media off Railway container disk for stateless horizontal scaling."
                    )
                )
            )
        )
    )
}

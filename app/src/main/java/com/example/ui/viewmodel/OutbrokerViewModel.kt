package com.example.ui.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.DatabaseSeeder
import com.example.data.local.OutbrokerDatabase
import com.example.data.local.SessionManager
import com.example.data.model.AdminActivityLogEntity
import com.example.data.model.AdminAnalytics
import com.example.data.model.AdminSection
import com.example.data.model.ApprovalHistoryEntity
import com.example.data.model.DocumentType
import com.example.data.model.DocumentVerificationStatus
import com.example.data.model.DuplicateMatch
import com.example.data.model.EnquiryWithDetails
import com.example.data.model.GpsVerificationLogEntity
import com.example.data.model.GpsVerificationResult
import com.example.data.model.ListingPurpose
import com.example.data.model.NotificationEntity
import com.example.data.model.PropertyDocumentEntity
import com.example.data.model.PropertyEntity
import com.example.data.model.PropertyFull
import com.example.data.model.PropertyLocationHistoryEntity
import com.example.data.model.PropertyReportEntity
import com.example.data.model.PropertyStatus
import com.example.data.model.ReportStatus
import com.example.data.model.ReportWithDetails
import com.example.data.model.SearchFilter
import com.example.data.model.SortOption
import com.example.data.model.SystemSettingEntity
import com.example.data.model.UserEntity
import com.example.data.model.UserRole
import com.example.data.model.UserStatus
import com.example.data.model.VisitStatus
import com.example.data.model.VisitWithDetails
import com.example.data.remote.NetworkModule
import com.example.data.repository.DeviceGpsReading
import com.example.data.repository.GeofenceEvaluation
import com.example.data.repository.OutbrokerRepository
import com.example.data.repository.SecurityUtils
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

import java.io.File

data class EmailOtpUiState(
    val isLoading: Boolean = false,
    val codeSent: Boolean = false,
    val maskedDestination: String? = null,
    val expiresInSeconds: Long = 600,
    val statusMessage: String? = null,
    val errorMessage: String? = null,
    val phoneStatusNote: String? = null,
    val smsProviderConfigured: Boolean = false
)

data class PasswordResetUiState(
    val step: Int = 1,
    val isLoading: Boolean = false,
    val email: String = "",
    val infoMessage: String? = null,
    val errorMessage: String? = null
)

enum class VerificationFlowStage {
    READY,
    CAPTURING,
    UPLOADING,
    PENDING_ADMIN_REVIEW,
    APPROVED,
    REJECTED
}

data class VerificationFlowUiState(
    val stage: VerificationFlowStage = VerificationFlowStage.READY,
    val statusMessage: String? = null,
    val errorMessage: String? = null,
    val rejectionReason: String? = null,
    val distanceMeters: Double? = null,
    val accuracyMeters: Float? = null,
    val geofenceRadiusMeters: Double = 50.0,
    val maxAccuracyMeters: Double = 20.0,
    val activeNonce: String? = null,
    val challengeNotice: String? = null
)

data class SessionUiState(
    val user: UserEntity? = null,
    val isDebugAdminSandbox: Boolean = false
)

@OptIn(ExperimentalCoroutinesApi::class)
class OutbrokerViewModel(application: Application) : AndroidViewModel(application) {
    private val db = OutbrokerDatabase.getInstance(application)
    private val sessionManager = SessionManager(application)
    private val repository = OutbrokerRepository(db, sessionManager, application.applicationContext)

    private val _isDbReady = MutableStateFlow(false)
    val isDbReady: StateFlow<Boolean> = _isDbReady.asStateFlow()

    private val _snackbarMessage = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val snackbarMessage: SharedFlow<String> = _snackbarMessage.asSharedFlow()

    private val _emailOtpUiState = MutableStateFlow(EmailOtpUiState())
    val emailOtpUiState: StateFlow<EmailOtpUiState> = _emailOtpUiState.asStateFlow()

    private val _showEmailOtpScreen = MutableStateFlow(false)
    val showEmailOtpScreen: StateFlow<Boolean> = _showEmailOtpScreen.asStateFlow()

    private val _passwordResetUiState = MutableStateFlow(PasswordResetUiState())
    val passwordResetUiState: StateFlow<PasswordResetUiState> = _passwordResetUiState.asStateFlow()

    // Search & Comparison state
    private val _searchFilter = MutableStateFlow(SearchFilter())
    val searchFilter: StateFlow<SearchFilter> = _searchFilter.asStateFlow()

    private val _comparePropertyIds = MutableStateFlow<Set<Long>>(emptySet())
    val comparePropertyIds: StateFlow<Set<Long>> = _comparePropertyIds.asStateFlow()

    // Reference coordinate (Bengaluru Central by default for nearby distance calculations)
    private val _userReferenceCoords = MutableStateFlow(12.9716 to 77.5946)
    val userReferenceCoords: StateFlow<Pair<Double, Double>> = _userReferenceCoords.asStateFlow()

    // Admin active section (11 mandatory modules)
    private val _activeAdminSection = MutableStateFlow(AdminSection.DASHBOARD)
    val activeAdminSection: StateFlow<AdminSection> = _activeAdminSection.asStateFlow()

    private val _backendHealthStatus = MutableStateFlow<String?>(null)
    val backendHealthStatus: StateFlow<String?> = _backendHealthStatus.asStateFlow()

    private val _isSyncingBackend = MutableStateFlow(false)
    val isSyncingBackend: StateFlow<Boolean> = _isSyncingBackend.asStateFlow()

    private val _lastGpsEvaluation = MutableStateFlow<GeofenceEvaluation?>(null)
    val lastGpsEvaluation: StateFlow<GeofenceEvaluation?> = _lastGpsEvaluation.asStateFlow()

    private val _verificationUiState = MutableStateFlow(VerificationFlowUiState())
    val verificationUiState: StateFlow<VerificationFlowUiState> = _verificationUiState.asStateFlow()

    val backendBaseUrl: StateFlow<String> = repository.backendBaseUrlFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), com.example.BuildConfig.OUTBROKER_API_BASE_URL)

    val hasBackendToken: StateFlow<Boolean> = repository.hasBackendTokenFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    val isDebugAdminSandbox: StateFlow<Boolean> = repository.isDebugAdminSandboxFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    init {
        viewModelScope.launch {
            repository.initializeDatabase()
            _isDbReady.value = true
        }
    }

    val currentUser: StateFlow<UserEntity?> = repository.activeUserIdFlow
        .flatMapLatest { id -> if (id != null) repository.observeUser(id) else flowOf(null) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val activeSessionState: StateFlow<SessionUiState> = combine(
        currentUser,
        repository.isDebugAdminSandboxFlow
    ) { user, sandbox ->
        SessionUiState(user = user, isDebugAdminSandbox = sandbox)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), SessionUiState())

    val allUsers: StateFlow<List<UserEntity>> = repository.allUsersFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val favouriteIds: StateFlow<Set<Long>> = currentUser
        .flatMapLatest { user ->
            if (user != null) repository.observeFavouriteIds(user.id).map { it.toSet() }
            else flowOf(emptySet())
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptySet())

    val notifications: StateFlow<List<NotificationEntity>> = currentUser
        .flatMapLatest { user ->
            if (user != null) repository.observeNotifications(user.id) else flowOf(emptyList())
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val unreadNotificationCount: StateFlow<Int> = notifications
        .map { list -> list.count { !it.isRead } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    // Hydrated master list (used internally to derive role-scoped views cleanly)
    private val allHydratedProperties: StateFlow<List<PropertyFull>> = combine(
        repository.allPropertiesAdminFlow,
        repository.allImagesFlow,
        repository.allAmenitiesFlow,
        allUsers,
        favouriteIds
    ) { properties, images, amenities, users, favIds ->
        val imagesByProp = images.groupBy { it.propertyId }
        val amenitiesByProp = amenities.groupBy { it.propertyId }
        val usersById = users.associateBy { it.id }
        val (refLat, refLng) = _userReferenceCoords.value

        properties.map { prop ->
            val owner = usersById[prop.ownerId]
            PropertyFull(
                property = prop,
                images = imagesByProp[prop.id].orEmpty(),
                amenities = amenitiesByProp[prop.id].orEmpty().map { it.amenityName },
                ownerName = owner?.fullName ?: "Verified Owner",
                ownerPhone = owner?.phone ?: "+91 90000 00000",
                ownerEmail = owner?.email ?: "",
                isFavourited = favIds.contains(prop.id),
                distanceKm = SecurityUtils.distanceKm(refLat, refLng, prop.latitude, prop.longitude)
            )
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // STRICTLY APPROVED-ONLY PUBLIC LISTINGS (Tenant = RENT, Buyer = SALE)
    val publicDiscoveryProperties: StateFlow<List<PropertyFull>> = combine(
        currentUser,
        allHydratedProperties,
        searchFilter
    ) { user, allProps, filter ->
        val purpose = if (user?.roleEnum == UserRole.BUYER) ListingPurpose.SALE else ListingPurpose.RENT
        allProps
            .filter { it.property.statusEnum == PropertyStatus.APPROVED && it.property.purposeEnum == purpose }
            .filter { item ->
                val p = item.property
                val matchesQuery = filter.query.isBlank() ||
                    p.title.contains(filter.query, ignoreCase = true) ||
                    p.locality.contains(filter.query, ignoreCase = true) ||
                    p.city.contains(filter.query, ignoreCase = true) ||
                    p.address.contains(filter.query, ignoreCase = true)
                val matchesCity = filter.city == "All Cities" || p.city.equals(filter.city, ignoreCase = true)
                val matchesType = filter.propertyType == null || p.typeEnum == filter.propertyType
                val matchesBhk = filter.bhk == null || p.bhk == filter.bhk
                val matchesFurnishing = filter.furnishing == null || p.furnishingEnum == filter.furnishing
                val matchesTenantPref = filter.tenantPreference == null || p.tenantPrefEnum == filter.tenantPreference
                val matchesMin = filter.minPrice == null || p.priceAmount >= filter.minPrice
                val matchesMax = filter.maxPrice == null || p.priceAmount <= filter.maxPrice
                val matchesAmenities = filter.selectedAmenities.isEmpty() ||
                    filter.selectedAmenities.all { req -> item.amenities.any { it.equals(req, ignoreCase = true) } }
                val matchesRadius = filter.maxRadiusKm == null || (item.distanceKm ?: 999.0) <= filter.maxRadiusKm

                matchesQuery && matchesCity && matchesType && matchesBhk && matchesFurnishing &&
                    matchesTenantPref && matchesMin && matchesMax && matchesAmenities && matchesRadius
            }
            .let { list ->
                when (filter.sortOption) {
                    SortOption.NEWEST -> list.sortedByDescending { it.property.updatedAt }
                    SortOption.PRICE_LOW_HIGH -> list.sortedBy { it.property.priceAmount }
                    SortOption.PRICE_HIGH_LOW -> list.sortedByDescending { it.property.priceAmount }
                    SortOption.AREA_HIGH_LOW -> list.sortedByDescending { it.property.areaSqft }
                }
            }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val savedProperties: StateFlow<List<PropertyFull>> = combine(
        allHydratedProperties,
        favouriteIds
    ) { allProps, favIds ->
        allProps.filter { it.property.statusEnum == PropertyStatus.APPROVED && favIds.contains(it.property.id) }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val compareProperties: StateFlow<List<PropertyFull>> = combine(
        allHydratedProperties,
        comparePropertyIds
    ) { allProps, ids ->
        allProps.filter { it.property.statusEnum == PropertyStatus.APPROVED && ids.contains(it.property.id) }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // OWNER SCOPED LISTINGS
    val ownerProperties: StateFlow<List<PropertyFull>> = combine(
        currentUser,
        allHydratedProperties
    ) { user, allProps ->
        if (user == null) emptyList() else allProps.filter { it.property.ownerId == user.id }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // ADMIN FULL LISTINGS
    val adminAllProperties: StateFlow<List<PropertyFull>> = allHydratedProperties

    val approvalHistoryList: StateFlow<List<ApprovalHistoryEntity>> = repository.allApprovalHistoryFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val gpsLogs: StateFlow<List<GpsVerificationLogEntity>> = repository.allGpsLogsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val locationHistory: StateFlow<List<PropertyLocationHistoryEntity>> = repository.allLocationHistoryFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val propertyDocuments: StateFlow<List<PropertyDocumentEntity>> = combine(
        currentUser,
        repository.allDocumentsFlow,
        allHydratedProperties
    ) { user, docs, props ->
        if (user == null) emptyList()
        else if (user.roleEnum == UserRole.ADMIN) docs
        else {
            val ownedIds = props.filter { it.property.ownerId == user.id }.map { it.property.id }.toSet()
            docs.filter { ownedIds.contains(it.propertyId) }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val adminActivityLogs: StateFlow<List<AdminActivityLogEntity>> = repository.activityLogsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val systemSettings: StateFlow<Map<String, String>> = repository.settingsFlow
        .map { list -> list.associate { it.key to it.value } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyMap())

    val enquiriesWithDetails: StateFlow<List<EnquiryWithDetails>> = combine(
        repository.allEnquiriesFlow,
        allHydratedProperties,
        allUsers
    ) { enquiries, props, users ->
        val propsById = props.associateBy { it.property.id }
        val usersById = users.associateBy { it.id }
        enquiries.map { e ->
            val p = propsById[e.propertyId]?.property
            EnquiryWithDetails(
                enquiry = e,
                propertyTitle = p?.title ?: "Property #${e.propertyId}",
                propertyLocality = p?.let { "${it.locality}, ${it.city}" } ?: "",
                senderName = usersById[e.senderId]?.fullName ?: "User",
                senderPhone = usersById[e.senderId]?.phone ?: "",
                ownerName = usersById[e.ownerId]?.fullName ?: "Owner"
            )
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val visitsWithDetails: StateFlow<List<VisitWithDetails>> = combine(
        repository.allVisitsFlow,
        allHydratedProperties,
        allUsers
    ) { visits, props, users ->
        val propsById = props.associateBy { it.property.id }
        val usersById = users.associateBy { it.id }
        visits.map { v ->
            val p = propsById[v.propertyId]?.property
            VisitWithDetails(
                visit = v,
                propertyTitle = p?.title ?: "Property #${v.propertyId}",
                propertyLocality = p?.let { "${it.locality}, ${it.city}" } ?: "",
                visitorName = usersById[v.visitorId]?.fullName ?: "Visitor",
                visitorPhone = usersById[v.visitorId]?.phone ?: "",
                ownerName = usersById[v.ownerId]?.fullName ?: "Owner"
            )
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val reportsWithDetails: StateFlow<List<ReportWithDetails>> = combine(
        repository.allReportsFlow,
        allHydratedProperties,
        allUsers
    ) { reports, props, users ->
        val propsById = props.associateBy { it.property.id }
        val usersById = users.associateBy { it.id }
        reports.map { r ->
            val p = propsById[r.propertyId]?.property
            ReportWithDetails(
                report = r,
                propertyTitle = p?.title ?: "Property #${r.propertyId}",
                propertyStatus = p?.statusEnum ?: PropertyStatus.PENDING_APPROVAL,
                reporterName = usersById[r.reporterId]?.fullName ?: "User"
            )
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val adminAnalytics: StateFlow<AdminAnalytics> = combine(
        allUsers,
        allHydratedProperties,
        repository.allReportsFlow,
        combine(repository.allEnquiriesFlow, repository.allVisitsFlow) { e, v -> e to v },
        combine(repository.allGpsLogsFlow, repository.allDocumentsFlow) { g, d -> g to d }
    ) { users, props, reports, ev, gd ->
        val (enquiries, visits) = ev
        val (logs, docs) = gd
        AdminAnalytics(
            totalUsers = users.size,
            activeUsers = users.count { it.statusEnum == UserStatus.ACTIVE },
            suspendedUsers = users.count { it.statusEnum == UserStatus.SUSPENDED },
            totalProperties = props.size,
            pendingProperties = props.count {
                it.property.statusEnum == PropertyStatus.PENDING_APPROVAL ||
                    it.property.statusEnum == PropertyStatus.RESUBMITTED ||
                    it.property.statusEnum == PropertyStatus.PENDING_LOCATION_VERIFICATION
            },
            changesRequestedProperties = props.count { it.property.statusEnum == PropertyStatus.CHANGES_REQUESTED },
            approvedProperties = props.count { it.property.statusEnum == PropertyStatus.APPROVED },
            rejectedProperties = props.count { it.property.statusEnum == PropertyStatus.REJECTED },
            rentCount = props.count { it.property.purposeEnum == ListingPurpose.RENT },
            saleCount = props.count { it.property.purposeEnum == ListingPurpose.SALE },
            openReports = reports.count { it.status == ReportStatus.OPEN.name },
            totalEnquiries = enquiries.size,
            totalVisits = visits.size,
            verifiedGpsLogs = logs.count { it.resultEnum == GpsVerificationResult.VERIFIED },
            rejectedGpsLogs = logs.count { it.resultEnum != GpsVerificationResult.VERIFIED },
            pendingDocuments = docs.count { it.statusEnum == DocumentVerificationStatus.PENDING },
            cityCounts = props.groupingBy { it.property.city }.eachCount()
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), AdminAnalytics())

    val blueprintProgressMap: StateFlow<Map<Int, Set<Int>>> = repository.blueprintProgressFlow
        .map { list ->
            list.associate { entity ->
                val set = entity.completedTasksCsv.split(",")
                    .mapNotNull { it.trim().toIntOrNull() }
                    .toSet()
                entity.phaseId to set
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyMap())

    // --- Helper Queries ---
    fun findPropertyById(id: Long): PropertyFull? {
        val user = currentUser.value
        val candidate = allHydratedProperties.value.firstOrNull { it.property.id == id } ?: return null
        // Role-based read isolation: Tenant/Buyer can only view APPROVED listings
        if (user != null && (user.roleEnum == UserRole.TENANT || user.roleEnum == UserRole.BUYER)) {
            if (candidate.property.statusEnum != PropertyStatus.APPROVED) return null
        }
        return candidate
    }

    fun getDuplicateMatchesFor(property: PropertyEntity): List<DuplicateMatch> {
        val radius = systemSettings.value[DatabaseSeeder.KEY_DUPLICATE_RADIUS_M]?.toDoubleOrNull() ?: 250.0
        return SecurityUtils.detectPotentialDuplicates(
            target = property,
            allProperties = allHydratedProperties.value.map { it.property },
            radiusMeters = radius
        )
    }

    // --- Actions ---
    fun emitMessage(msg: String) {
        _snackbarMessage.tryEmit(msg)
    }

    fun login(email: String, password: String, onError: (String) -> Unit) {
        viewModelScope.launch {
            repository.loginWithBackend(email, password).fold(
                onSuccess = { session ->
                    _searchFilter.value = SearchFilter()
                    _showEmailOtpScreen.value = false
                    _emailOtpUiState.value = EmailOtpUiState(
                        phoneStatusNote = session.phoneVerificationNote,
                        smsProviderConfigured = session.smsProviderConfigured
                    )
                    if (com.example.BuildConfig.DEBUG && session.user.roleEnum == UserRole.ADMIN) {
                        _activeAdminSection.value = AdminSection.APPROVAL_VERIFICATION
                        emitMessage("Debug Emulator Admin Sandbox opened. Tap Approve & Publish Live on pending listings.")
                    } else {
                        emitMessage("Welcome back, ${session.user.fullName} (${session.user.roleEnum.label})")
                        repository.syncWithBackend(session.user)
                    }
                },
                onFailure = { onError(it.message ?: "Login failed.") }
            )
        }
    }

    fun devDummyLogin(email: String, password: String, role: UserRole, onError: (String) -> Unit) {
        if (!com.example.BuildConfig.DEBUG) {
            onError("Development sign-in is only available in debug builds.")
            return
        }
        viewModelScope.launch {
            repository.devLoginWithBackend(email, password, role).fold(
                onSuccess = { session ->
                    _searchFilter.value = SearchFilter()
                    _showEmailOtpScreen.value = false
                    _emailOtpUiState.value = EmailOtpUiState(
                        phoneStatusNote = session.phoneVerificationNote,
                        smsProviderConfigured = session.smsProviderConfigured
                    )
                    emitMessage("Dev Mode Sign In: ${session.user.fullName} (${session.user.roleEnum.label})")
                    repository.syncWithBackend(session.user)
                },
                onFailure = { onError(it.message ?: "Development sign-in failed.") }
            )
        }
    }

    fun openDebugAdminSandbox(onError: (String) -> Unit = { emitMessage(it) }) {
        if (!com.example.BuildConfig.DEBUG) {
            onError("Administrator access is only available on the OUTBROKER Admin Web Dashboard.")
            return
        }
        viewModelScope.launch {
            repository.openDebugAdminSandbox().fold(
                onSuccess = {
                    _searchFilter.value = SearchFilter()
                    _showEmailOtpScreen.value = false
                    _activeAdminSection.value = AdminSection.APPROVAL_VERIFICATION
                    emitMessage("Debug Admin Approval Dashboard opened.")
                },
                onFailure = { onError(it.message ?: "Could not open Admin Sandbox.") }
            )
        }
    }

    fun registerAccount(
        fullName: String,
        email: String,
        phone: String,
        password: String,
        role: UserRole,
        city: String,
        onError: (String) -> Unit
    ) {
        if (fullName.trim().length < 2) return onError("Full name must be at least 2 characters.")
        if (!SecurityUtils.isValidEmail(email)) return onError("Enter a valid email address.")
        if (!SecurityUtils.isValidPhone(phone)) return onError("Enter a valid 10-digit mobile number.")
        if (!SecurityUtils.isValidCustomerPassword(password)) {
            return onError("Password must be at least 8 characters and include at least one letter and one digit.")
        }
        if (role == UserRole.ADMIN) return onError("Admin accounts cannot be self-registered.")

        viewModelScope.launch {
            repository.registerUserWithBackend(
                fullName = fullName,
                email = email,
                phone = phone,
                password = password,
                role = role,
                city = city
            ).fold(
                onSuccess = { session ->
                    _searchFilter.value = SearchFilter()
                    _emailOtpUiState.value = EmailOtpUiState(
                        phoneStatusNote = session.phoneVerificationNote,
                        smsProviderConfigured = session.smsProviderConfigured
                    )
                    _showEmailOtpScreen.value = !session.user.emailVerified
                    emitMessage("Account created! Verify your email address via OTP to unlock listing actions.")
                    if (!session.user.emailVerified) {
                        sendEmailOtp()
                    }
                },
                onFailure = { onError(it.message ?: "Registration failed.") }
            )
        }
    }

    fun openEmailOtpScreen() {
        _emailOtpUiState.value = _emailOtpUiState.value.copy(errorMessage = null)
        _showEmailOtpScreen.value = true
    }

    fun closeEmailOtpScreen() {
        _showEmailOtpScreen.value = false
    }

    fun sendEmailOtp() {
        viewModelScope.launch {
            _emailOtpUiState.value = _emailOtpUiState.value.copy(
                isLoading = true,
                errorMessage = null,
                statusMessage = null
            )
            repository.sendEmailOtp().fold(
                onSuccess = { dispatch ->
                    _emailOtpUiState.value = _emailOtpUiState.value.copy(
                        isLoading = false,
                        codeSent = true,
                        maskedDestination = dispatch.destinationMasked,
                        expiresInSeconds = dispatch.expiresInSeconds,
                        statusMessage = "A 6-digit verification code has been sent to ${dispatch.destinationMasked}.",
                        errorMessage = null
                    )
                    emitMessage("Email verification code sent.")
                },
                onFailure = { err ->
                    val msg = err.message ?: "Failed to send email OTP."
                    _emailOtpUiState.value = _emailOtpUiState.value.copy(
                        isLoading = false,
                        errorMessage = msg
                    )
                    emitMessage(msg)
                }
            )
        }
    }

    fun verifyEmailOtp(code: String) {
        viewModelScope.launch {
            _emailOtpUiState.value = _emailOtpUiState.value.copy(
                isLoading = true,
                errorMessage = null
            )
            repository.verifyEmailOtp(code).fold(
                onSuccess = {
                    _emailOtpUiState.value = _emailOtpUiState.value.copy(
                        isLoading = false,
                        statusMessage = "Email verified successfully!",
                        errorMessage = null
                    )
                    _showEmailOtpScreen.value = false
                    emitMessage("Email verified! All customer features are now unlocked.")
                },
                onFailure = { err ->
                    _emailOtpUiState.value = _emailOtpUiState.value.copy(
                        isLoading = false,
                        errorMessage = err.message ?: "Email OTP verification failed."
                    )
                }
            )
        }
    }

    fun checkPhoneVerificationStatus() {
        viewModelScope.launch {
            _emailOtpUiState.value = _emailOtpUiState.value.copy(isLoading = true, errorMessage = null)
            repository.requestPhoneOtpStatus().fold(
                onSuccess = { status ->
                    _emailOtpUiState.value = _emailOtpUiState.value.copy(
                        isLoading = false,
                        smsProviderConfigured = status.smsProviderConfigured,
                        phoneStatusNote = status.message
                    )
                    emitMessage(status.message)
                },
                onFailure = { err ->
                    _emailOtpUiState.value = _emailOtpUiState.value.copy(
                        isLoading = false,
                        errorMessage = err.message ?: "Could not check phone verification status."
                    )
                }
            )
        }
    }

    fun resetPasswordResetState(prefillEmail: String = "") {
        _passwordResetUiState.value = PasswordResetUiState(
            step = 1,
            email = prefillEmail.trim()
        )
    }

    fun requestPasswordResetCode(email: String) {
        viewModelScope.launch {
            _passwordResetUiState.value = _passwordResetUiState.value.copy(
                isLoading = true,
                email = email.trim(),
                errorMessage = null,
                infoMessage = null
            )
            repository.requestPasswordReset(email).fold(
                onSuccess = { msg ->
                    _passwordResetUiState.value = _passwordResetUiState.value.copy(
                        step = 2,
                        isLoading = false,
                        email = email.trim(),
                        infoMessage = msg,
                        errorMessage = null
                    )
                },
                onFailure = { err ->
                    _passwordResetUiState.value = _passwordResetUiState.value.copy(
                        isLoading = false,
                        errorMessage = err.message ?: "Could not request password reset code."
                    )
                }
            )
        }
    }

    fun confirmPasswordReset(
        email: String,
        code: String,
        newPassword: String,
        onSuccess: () -> Unit
    ) {
        viewModelScope.launch {
            _passwordResetUiState.value = _passwordResetUiState.value.copy(
                isLoading = true,
                errorMessage = null
            )
            repository.confirmPasswordReset(email, code, newPassword).fold(
                onSuccess = { msg ->
                    _passwordResetUiState.value = PasswordResetUiState()
                    emitMessage(msg)
                    onSuccess()
                },
                onFailure = { err ->
                    _passwordResetUiState.value = _passwordResetUiState.value.copy(
                        isLoading = false,
                        errorMessage = err.message ?: "Could not reset password."
                    )
                }
            )
        }
    }

    fun logout() {
        viewModelScope.launch {
            repository.logout()
            _showEmailOtpScreen.value = false
            _emailOtpUiState.value = EmailOtpUiState()
            _comparePropertyIds.value = emptySet()
            _searchFilter.value = SearchFilter()
            _lastGpsEvaluation.value = null
            emitMessage("Signed out securely.")
        }
    }

    fun updateSearchFilter(transform: (SearchFilter) -> SearchFilter) {
        _searchFilter.value = transform(_searchFilter.value)
    }

    fun resetSearchFilter() {
        _searchFilter.value = SearchFilter()
    }

    fun toggleCompare(propertyId: Long) {
        val current = _comparePropertyIds.value
        if (current.contains(propertyId)) {
            _comparePropertyIds.value = current - propertyId
        } else {
            if (current.size >= 3) {
                emitMessage("You can compare up to 3 properties side-by-side.")
            } else {
                _comparePropertyIds.value = current + propertyId
                emitMessage("Added to Buyer Comparison (${current.size + 1}/3)")
            }
        }
    }

    fun toggleFavourite(propertyId: Long) {
        val user = currentUser.value ?: return
        viewModelScope.launch {
            repository.toggleFavourite(user, propertyId).fold(
                onSuccess = { saved -> emitMessage(if (saved) "Saved to Favourites" else "Removed from Favourites") },
                onFailure = { emitMessage(it.message ?: "Action failed") }
            )
        }
    }

    fun sendEnquiry(propertyId: Long, message: String, onSuccess: () -> Unit) {
        val user = currentUser.value ?: return
        viewModelScope.launch {
            repository.sendEnquiry(user, propertyId, message).fold(
                onSuccess = {
                    emitMessage("Enquiry sent directly to the Owner!")
                    onSuccess()
                },
                onFailure = { emitMessage(it.message ?: "Failed to send enquiry") }
            )
        }
    }

    fun replyToEnquiry(enquiryId: Long, senderId: Long, propertyId: Long, reply: String) {
        val user = currentUser.value ?: return
        viewModelScope.launch {
            repository.replyToEnquiry(user, enquiryId, senderId, propertyId, reply).fold(
                onSuccess = { emitMessage("Reply sent to prospective tenant/buyer.") },
                onFailure = { emitMessage(it.message ?: "Could not send reply") }
            )
        }
    }

    fun scheduleVisit(propertyId: Long, date: String, slot: String, notes: String, onSuccess: () -> Unit) {
        val user = currentUser.value ?: return
        viewModelScope.launch {
            repository.scheduleVisit(user, propertyId, date, slot, notes).fold(
                onSuccess = {
                    emitMessage("Property visit requested for $date ($slot)")
                    onSuccess()
                },
                onFailure = { emitMessage(it.message ?: "Could not schedule visit") }
            )
        }
    }

    fun updateVisitStatus(visitId: Long, visitorId: Long, propertyId: Long, status: VisitStatus) {
        val user = currentUser.value ?: return
        viewModelScope.launch {
            repository.updateVisitStatus(user, visitId, visitorId, propertyId, status).fold(
                onSuccess = { emitMessage("Visit marked as ${status.label}") },
                onFailure = { emitMessage(it.message ?: "Could not update visit") }
            )
        }
    }

    fun reportProperty(propertyId: Long, category: String, details: String, onSuccess: () -> Unit) {
        val user = currentUser.value ?: return
        viewModelScope.launch {
            repository.reportProperty(user, propertyId, category, details).fold(
                onSuccess = {
                    emitMessage("Suspicious listing reported to Admin Moderation.")
                    onSuccess()
                },
                onFailure = { emitMessage(it.message ?: "Could not submit report") }
            )
        }
    }

    // --- Owner Listing Actions ---
    fun submitProperty(
        draft: PropertyEntity,
        imageRefs: List<String>,
        amenities: List<String>,
        saveAsDraft: Boolean = false,
        onSuccess: () -> Unit
    ) {
        val user = currentUser.value ?: return
        viewModelScope.launch {
            repository.submitNewProperty(user, draft, imageRefs, amenities, saveAsDraft).fold(
                onSuccess = {
                    val syncReport = repository.lastSubmissionSyncResult
                    val msg = when {
                        saveAsDraft -> "Saved as DRAFT. Complete live GPS photo verification and submit when ready."
                        syncReport != null && syncReport.syncedToBackend && syncReport.uploadedPhotoCount > 0 ->
                            "Submitted (PENDING_APPROVAL) with ${syncReport.uploadedPhotoCount} house photo(s) uploaded! Next: complete Live CameraX GPS Verification."
                        syncReport != null && syncReport.syncedToBackend && syncReport.failedPhotoCount > 0 ->
                            "Property submitted (PENDING_APPROVAL), but ${syncReport.failedPhotoCount} house photo(s) failed to upload."
                        syncReport != null && syncReport.syncedToBackend ->
                            "Submitted to backend (PENDING_APPROVAL). Add house photos & complete Live CameraX GPS Verification for Admin review."
                        else -> "Submitted! Status set to PENDING_APPROVAL awaiting backend sync & Admin review."
                    }
                    emitMessage(msg)
                    onSuccess()
                },
                onFailure = { emitMessage(it.message ?: "Submission failed") }
            )
        }
    }

    fun editProperty(
        updated: PropertyEntity,
        imageRefs: List<String>,
        amenities: List<String>,
        submitFromDraft: Boolean = false,
        onSuccess: () -> Unit
    ) {
        val user = currentUser.value ?: return
        viewModelScope.launch {
            repository.editProperty(user, updated, imageRefs, amenities, submitFromDraft).fold(
                onSuccess = { reapprovalTriggered ->
                    val msg = if (reapprovalTriggered) {
                        "Listing updated & queued for mandatory Admin verification."
                    } else {
                        "Listing details updated."
                    }
                    emitMessage(msg)
                    onSuccess()
                },
                onFailure = { emitMessage(it.message ?: "Update failed") }
            )
        }
    }

    fun clearLastGpsEvaluation() {
        _lastGpsEvaluation.value = null
        _verificationUiState.value = VerificationFlowUiState()
    }

    fun refreshVerificationStatus(propertyId: Long) {
        val user = currentUser.value ?: return
        viewModelScope.launch {
            repository.fetchServerVerificationStatus(user, propertyId).onSuccess { status ->
                val stage = when {
                    status.locationVerified || status.status.equals("APPROVED", ignoreCase = true) -> VerificationFlowStage.APPROVED
                    status.status.equals("PENDING_ADMIN_REVIEW", ignoreCase = true) -> VerificationFlowStage.PENDING_ADMIN_REVIEW
                    status.status.equals("REJECTED", ignoreCase = true) -> VerificationFlowStage.REJECTED
                    else -> VerificationFlowStage.READY
                }
                _verificationUiState.value = _verificationUiState.value.copy(
                    stage = stage,
                    distanceMeters = status.distanceMeters,
                    accuracyMeters = status.accuracyMeters,
                    geofenceRadiusMeters = status.geofenceRadiusMeters,
                    maxAccuracyMeters = status.maxAccuracyMeters,
                    rejectionReason = status.rejectionReason,
                    errorMessage = null
                )
            }
            repository.syncCustomerNotificationsFromServer(user.id)
        }
    }

    fun startCameraVerificationFlow(propertyId: Long) {
        val user = currentUser.value ?: return
        viewModelScope.launch {
            _verificationUiState.value = _verificationUiState.value.copy(
                stage = VerificationFlowStage.UPLOADING,
                statusMessage = "Requesting single-use server verification challenge...",
                errorMessage = null
            )
            repository.requestVerificationChallenge(user, propertyId).fold(
                onSuccess = { challenge ->
                    _verificationUiState.value = _verificationUiState.value.copy(
                        stage = VerificationFlowStage.CAPTURING,
                        activeNonce = challenge.nonce,
                        geofenceRadiusMeters = challenge.geofenceRadiusMeters,
                        maxAccuracyMeters = challenge.maxAccuracyMeters,
                        challengeNotice = challenge.notice,
                        statusMessage = null,
                        errorMessage = null
                    )
                },
                onFailure = { err ->
                    _verificationUiState.value = _verificationUiState.value.copy(
                        stage = VerificationFlowStage.READY,
                        statusMessage = null,
                        errorMessage = err.message ?: "Unable to request verification challenge."
                    )
                    emitMessage(err.message ?: "Unable to request verification challenge.")
                }
            )
        }
    }

    fun cancelCameraCapture() {
        _verificationUiState.value = _verificationUiState.value.copy(
            stage = VerificationFlowStage.READY,
            statusMessage = null
        )
    }

    fun submitCapturedLivePhoto(
        propertyId: Long,
        photoFile: File,
        freshReading: DeviceGpsReading?
    ) {
        val user = currentUser.value ?: return
        val nonce = _verificationUiState.value.activeNonce
        if (nonce.isNullOrBlank()) {
            photoFile.delete()
            _verificationUiState.value = _verificationUiState.value.copy(
                stage = VerificationFlowStage.READY,
                errorMessage = "Verification challenge expired. Start capture again."
            )
            return
        }
        if (freshReading == null) {
            photoFile.delete()
            _verificationUiState.value = _verificationUiState.value.copy(
                stage = VerificationFlowStage.READY,
                errorMessage = "Could not acquire a fresh high-accuracy GPS fix. Move outdoors and try again."
            )
            emitMessage("Fresh high-accuracy GPS fix required. Cached locations are not accepted.")
            return
        }

        viewModelScope.launch {
            _verificationUiState.value = _verificationUiState.value.copy(
                stage = VerificationFlowStage.UPLOADING,
                statusMessage = "Uploading live photo & GPS telemetry to server...",
                errorMessage = null
            )
            repository.submitLivePhotoVerificationToServer(
                actor = user,
                localPropertyId = propertyId,
                photoFile = photoFile,
                gpsReading = freshReading,
                nonce = nonce
            ).fold(
                onSuccess = { result ->
                    photoFile.delete()
                    val nextStage = when {
                        result.passed && result.status.equals("APPROVED", ignoreCase = true) -> VerificationFlowStage.APPROVED
                        result.passed -> VerificationFlowStage.PENDING_ADMIN_REVIEW
                        else -> VerificationFlowStage.REJECTED
                    }
                    _verificationUiState.value = _verificationUiState.value.copy(
                        stage = nextStage,
                        activeNonce = null,
                        distanceMeters = result.distanceMeters,
                        accuracyMeters = result.accuracyMeters,
                        geofenceRadiusMeters = result.geofenceRadiusMeters,
                        maxAccuracyMeters = result.maxAccuracyMeters,
                        statusMessage = if (result.passed) result.message else null,
                        rejectionReason = if (!result.passed) result.message else null,
                        errorMessage = if (!result.passed) result.message else null
                    )
                    emitMessage(result.message)
                },
                onFailure = { err ->
                    photoFile.delete()
                    _verificationUiState.value = _verificationUiState.value.copy(
                        stage = VerificationFlowStage.READY,
                        activeNonce = null,
                        statusMessage = null,
                        errorMessage = err.message ?: "Live verification upload failed."
                    )
                    emitMessage(err.message ?: "Live verification upload failed.")
                }
            )
        }
    }

    fun uploadPropertyDocument(
        propertyId: Long,
        docType: DocumentType,
        fileName: String,
        mimeType: String,
        fileSizeBytes: Long,
        documentUri: String
    ) {
        val user = currentUser.value ?: return
        viewModelScope.launch {
            repository.uploadPropertyDocument(user, propertyId, docType, fileName, mimeType, fileSizeBytes, documentUri).fold(
                onSuccess = { emitMessage("Document '$fileName' uploaded privately for Admin verification.") },
                onFailure = { emitMessage(it.message ?: "Document upload failed") }
            )
        }
    }

    fun adminVerifyDocument(documentId: Long, decision: DocumentVerificationStatus, note: String) {
        val admin = currentUser.value ?: return
        viewModelScope.launch {
            repository.adminVerifyDocument(admin, documentId, decision, note).fold(
                onSuccess = { emitMessage("Document marked ${decision.label}. Owner notified & audit logged.") },
                onFailure = { emitMessage(it.message ?: "Document review failed") }
            )
        }
    }

    fun ownerRemoveProperty(propertyId: Long, deletePermanently: Boolean) {
        val user = currentUser.value ?: return
        viewModelScope.launch {
            repository.ownerDeactivateOrDeleteProperty(user, propertyId, deletePermanently).fold(
                onSuccess = { emitMessage(if (deletePermanently) "Property deleted permanently." else "Property deactivated.") },
                onFailure = { emitMessage(it.message ?: "Action failed") }
            )
        }
    }

    // --- Admin Panel Actions ---
    fun selectAdminSection(section: AdminSection) {
        _activeAdminSection.value = section
    }

    fun adminDecideProperty(propertyId: Long, decision: PropertyStatus, reason: String, onSuccess: () -> Unit = {}) {
        val admin = currentUser.value ?: return
        viewModelScope.launch {
            repository.adminDecideProperty(admin, propertyId, decision, reason).fold(
                onSuccess = {
                    emitMessage("Property ${decision.label}. Owner notified & audit log recorded.")
                    onSuccess()
                },
                onFailure = { emitMessage(it.message ?: "Admin action failed") }
            )
        }
    }

    fun debugSandboxDecideProperty(propertyId: Long, decision: PropertyStatus, reason: String, onSuccess: () -> Unit = {}) {
        val admin = currentUser.value ?: return
        viewModelScope.launch {
            repository.debugSandboxDecideProperty(admin, propertyId, decision, reason).fold(
                onSuccess = {
                    val msg = if (decision == PropertyStatus.APPROVED) {
                        "Listing #$propertyId Approved & Published Live to Marketplace!"
                    } else {
                        "Listing #$propertyId marked ${decision.label}. Owner notified."
                    }
                    emitMessage(msg)
                    onSuccess()
                },
                onFailure = { emitMessage(it.message ?: "Sandbox admin action failed") }
            )
        }
    }

    fun debugSandboxVerifyDocument(documentId: Long, decision: DocumentVerificationStatus, note: String) {
        val admin = currentUser.value ?: return
        viewModelScope.launch {
            repository.debugSandboxVerifyDocument(admin, documentId, decision, note).fold(
                onSuccess = { emitMessage("Document marked ${decision.label}.") },
                onFailure = { emitMessage(it.message ?: "Document verification failed") }
            )
        }
    }

    fun debugSandboxDeleteProperty(propertyId: Long) {
        val admin = currentUser.value ?: return
        viewModelScope.launch {
            repository.debugSandboxDeleteProperty(admin, propertyId).fold(
                onSuccess = { emitMessage("Listing #$propertyId removed from local sandbox.") },
                onFailure = { emitMessage(it.message ?: "Delete failed") }
            )
        }
    }

    fun adminToggleUserStatus(targetUserId: Long, reason: String) {
        val admin = currentUser.value ?: return
        viewModelScope.launch {
            repository.adminToggleUserStatus(admin, targetUserId, reason).fold(
                onSuccess = { emitMessage("User account status updated & logged.") },
                onFailure = { emitMessage(it.message ?: "Failed to update user") }
            )
        }
    }

    fun adminResolveReport(reportId: Long, propertyId: Long, status: ReportStatus, suspendListing: Boolean, note: String) {
        val admin = currentUser.value ?: return
        viewModelScope.launch {
            repository.adminResolveReport(admin, reportId, propertyId, status, suspendListing, note).fold(
                onSuccess = { emitMessage("Report ${status.label} & logged in audit trail.") },
                onFailure = { emitMessage(it.message ?: "Could not resolve report") }
            )
        }
    }

    fun adminUpdateSetting(key: String, value: String) {
        val admin = currentUser.value ?: return
        viewModelScope.launch {
            repository.adminUpdateSetting(admin, key, value).fold(
                onSuccess = { emitMessage("Platform setting saved.") },
                onFailure = { emitMessage(it.message ?: "Failed to save setting") }
            )
        }
    }

    fun updateBackendBaseUrl(baseUrl: String) {
        viewModelScope.launch {
            val normalized = NetworkModule.normalizeBaseUrl(baseUrl)
            repository.saveBackendBaseUrl(normalized)
            emitMessage("Backend URL saved: $normalized")
        }
    }

    fun syncWithBackend() {
        viewModelScope.launch {
            _isSyncingBackend.value = true
            repository.syncWithBackend(currentUser.value).fold(
                onSuccess = { summary ->
                    _backendHealthStatus.value = summary
                    emitMessage(summary)
                },
                onFailure = { err ->
                    val msg = "Sync failed: ${err.localizedMessage ?: "Start outbroker-backend on port 8080"}"
                    _backendHealthStatus.value = msg
                    emitMessage(msg)
                }
            )
            _isSyncingBackend.value = false
        }
    }

    fun syncWithBackendQuiet() {
        viewModelScope.launch {
            if (_isSyncingBackend.value) return@launch
            _isSyncingBackend.value = true
            repository.syncWithBackend(currentUser.value).onSuccess { summary ->
                _backendHealthStatus.value = summary
            }
            _isSyncingBackend.value = false
        }
    }

    fun checkBackendHealth(baseUrl: String) {
        viewModelScope.launch {
            val normalized = NetworkModule.normalizeBaseUrl(baseUrl)
            repository.saveBackendBaseUrl(normalized)
            _backendHealthStatus.value = "Checking ${normalized}health ..."
            runCatching {
                val api = NetworkModule.createApi(normalized)
                val response = api.checkHealth()
                if (response.isSuccessful) {
                    val body = response.body()
                    val status = body?.data?.status ?: "UP"
                    val service = body?.data?.service ?: "outbroker-api"
                    val version = body?.data?.version ?: "0.1.0"
                    "Connected ($status) • $service v$version"
                } else {
                    "HTTP ${response.code()} — ${response.message()}"
                }
            }.onSuccess { msg ->
                _backendHealthStatus.value = msg
                emitMessage(msg)
            }.onFailure { err ->
                val msg = "Backend unreachable: ${err.localizedMessage ?: "Start outbroker-backend on port 8080"}"
                _backendHealthStatus.value = msg
                emitMessage(msg)
            }
        }
    }

    fun markNotificationRead(id: Long) {
        viewModelScope.launch { repository.markNotificationRead(id) }
    }

    fun markAllNotificationsRead() {
        val user = currentUser.value ?: return
        viewModelScope.launch { repository.markAllNotificationsRead(user.id) }
    }

    fun toggleBlueprintTask(phaseId: Int, taskIndex: Int) {
        val current = blueprintProgressMap.value[phaseId].orEmpty()
        val updated = if (current.contains(taskIndex)) current - taskIndex else current + taskIndex
        viewModelScope.launch {
            repository.saveBlueprintProgress(phaseId, updated)
        }
    }
}

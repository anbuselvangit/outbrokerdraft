package com.example.data.model

enum class UserRole(val label: String, val badge: String) {
    TENANT("Tenant", "RENTER"),
    BUYER("Buyer", "BUYER"),
    OWNER("Owner", "OWNER"),
    SELLER("Seller", "SELLER"),
    BROKER("Broker", "BROKER"),
    ADMIN("Admin", "ADMIN");

    val canSubmitListings: Boolean
        get() = this == OWNER || this == SELLER || this == BROKER

    val isCustomerRole: Boolean
        get() = this != ADMIN
}

enum class UserStatus(val label: String) {
    ACTIVE("Active"),
    SUSPENDED("Suspended")
}

enum class ListingPurpose(val label: String, val priceSuffix: String) {
    RENT("Rent", "/mo"),
    SALE("Sale", "")
}

enum class PropertyType(val label: String) {
    APARTMENT("Apartment"),
    VILLA("Villa"),
    INDEPENDENT_HOUSE("Independent House"),
    PLOT("Land / Plot"),
    COMMERCIAL("Commercial")
}

enum class FurnishingType(val label: String) {
    UNFURNISHED("Unfurnished"),
    SEMI_FURNISHED("Semi-Furnished"),
    FULLY_FURNISHED("Fully Furnished")
}

enum class TenantPreference(val label: String) {
    ANY("All Allowed"),
    FAMILY("Family Only"),
    BACHELORS("Bachelors Allowed")
}

enum class PropertyStatus(val label: String) {
    DRAFT("Draft"),
    PENDING_LOCATION_VERIFICATION("Pending GPS Check"),
    PENDING_APPROVAL("Pending Approval"),
    UNDER_REVIEW("Under Review"),
    RESUBMITTED("Resubmitted"),
    APPROVED("Approved"),
    CHANGES_REQUESTED("Changes Requested"),
    REJECTED("Rejected"),
    SUSPENDED("Suspended"),
    SOLD_RENTED("Sold / Rented"),
    DEACTIVATED("Deactivated"),
    EXPIRED("Expired"),
    DELETED("Archived")
}

enum class PhotoVerificationStatus(val label: String) {
    VERIFIED("GPS Verified"),
    UNVERIFIED("Unverified"),
    REJECTED("Rejected")
}

enum class GpsVerificationResult(val label: String) {
    VERIFIED("Verified Inside Geofence"),
    REJECTED_OUTSIDE_GEOFENCE("Outside Geofence"),
    REJECTED_POOR_ACCURACY("Low GPS Accuracy"),
    REJECTED_MOCK_GPS("Mock GPS Detected"),
    REJECTED_PERMISSION_DENIED("GPS Permission Denied"),
    REJECTED_SUSPICIOUS_JUMP("Suspicious Location Jump"),
    REJECTED_REUSED_PHOTO("Reused Photo Rejected")
}

enum class DocumentType(val label: String) {
    OWNERSHIP_DEED("Ownership Deed"),
    PROPERTY_REGISTRATION("Property Registration"),
    SUPPORTING_LEGAL("Supporting Legal Doc")
}

enum class DocumentVerificationStatus(val label: String) {
    PENDING("Pending Review"),
    APPROVED("Verified"),
    REJECTED("Rejected")
}

enum class EnquiryStatus(val label: String) {
    OPEN("Open"),
    REPLIED("Replied"),
    CLOSED("Closed")
}

enum class VisitStatus(val label: String) {
    REQUESTED("Requested"),
    CONFIRMED("Confirmed"),
    COMPLETED("Completed"),
    CANCELLED("Cancelled")
}

enum class ReportStatus(val label: String) {
    OPEN("Open"),
    RESOLVED("Resolved"),
    DISMISSED("Dismissed")
}

enum class NotificationType {
    APPROVAL,
    REJECTION,
    CHANGES_REQUESTED,
    GPS_VERIFICATION,
    DOCUMENT_VERIFICATION,
    ENQUIRY,
    VISIT,
    REPORT,
    SYSTEM
}

enum class SortOption(val label: String) {
    NEWEST("Newest First"),
    PRICE_LOW_HIGH("Price: Low to High"),
    PRICE_HIGH_LOW("Price: High to Low"),
    AREA_HIGH_LOW("Largest Area")
}

enum class AdminSection(val number: Int, val title: String, val shortTitle: String) {
    DASHBOARD(1, "Dashboard", "Dashboard"),
    USER_MANAGEMENT(2, "User Management", "Users"),
    PROPERTY_MANAGEMENT(3, "Property Management", "Properties"),
    APPROVAL_VERIFICATION(4, "Property Approval & Verification", "Approval Center"),
    PENDING_PROPERTIES(5, "Pending Properties", "Pending"),
    APPROVED_PROPERTIES(6, "Approved Properties", "Approved"),
    REJECTED_PROPERTIES(7, "Rejected Properties", "Rejected"),
    REPORTED_PROPERTIES(8, "Reported Properties", "Reports"),
    ANALYTICS(9, "Analytics", "Analytics"),
    ACTIVITY_LOGS(10, "Admin Activity Logs", "Audit Logs"),
    SETTINGS(11, "Settings", "Settings")
}

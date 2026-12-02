package com.example.data.model

enum class UserRole(val label: String, val badge: String) {
    TENANT("Tenant", "RENTER"),
    BUYER("Buyer", "BUYER"),
    OWNER("Owner", "OWNER / SELLER"),
    ADMIN("Admin", "ADMIN")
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
    PLOT("Residential Plot"),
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
    PENDING_APPROVAL("Pending Approval"),
    APPROVED("Approved"),
    CHANGES_REQUESTED("Changes Requested"),
    REJECTED("Rejected"),
    DEACTIVATED("Deactivated"),
    EXPIRED("Expired")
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

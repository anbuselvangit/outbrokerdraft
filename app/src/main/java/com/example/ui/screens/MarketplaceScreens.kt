package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.CompareArrows
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.ViewList
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.EnquiryWithDetails
import com.example.data.model.FurnishingType
import com.example.data.model.ListingPurpose
import com.example.data.model.PropertyFull
import com.example.data.model.PropertyType
import com.example.data.model.SearchFilter
import com.example.data.model.SortOption
import com.example.data.model.TenantPreference
import com.example.data.model.UserRole
import com.example.data.model.VisitWithDetails
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.PropertyListingCard
import com.example.ui.components.PropertyMediaImage
import com.example.ui.components.SectionHeaderRow
import com.example.ui.components.formatInrPrice
import com.example.ui.theme.BorderHairline
import com.example.ui.theme.CanvasGrey
import com.example.ui.theme.InkMuted
import com.example.ui.theme.InkPrimary
import com.example.ui.theme.InkSecondary
import com.example.ui.theme.OutbrokerRed
import com.example.ui.theme.OutbrokerRedContainer
import com.example.ui.theme.OutbrokerRedDark
import com.example.ui.theme.PureWhite
import com.example.ui.theme.StatusApprovedBg
import com.example.ui.theme.StatusApprovedText
import com.example.ui.theme.StatusPendingBg
import com.example.ui.theme.StatusPendingText
import com.example.ui.theme.SurfaceMuted
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun MarketplaceDiscoverScreen(
    role: UserRole,
    properties: List<PropertyFull>,
    filter: SearchFilter,
    comparedIds: Set<Long>,
    onUpdateFilter: ((SearchFilter) -> SearchFilter) -> Unit,
    onResetFilter: () -> Unit,
    onOpenProperty: (Long) -> Unit,
    onToggleFavourite: (Long) -> Unit,
    onToggleCompare: (Long) -> Unit,
    onOpenCompareScreen: () -> Unit,
    onRefresh: () -> Unit = {},
    isRefreshing: Boolean = false
) {
    var showMapMode by remember { mutableStateOf(false) }
    var showFilterSheet by remember { mutableStateOf(false) }
    val isBuyer = role == UserRole.BUYER

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(CanvasGrey)
    ) {
        // Search + Quick Filters Header Surface
        Surface(
            color = PureWhite,
            shadowElevation = 2.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = filter.query,
                        onValueChange = { q -> onUpdateFilter { it.copy(query = q) } },
                        placeholder = { Text(if (isBuyer) "Search city, locality to buy..." else "Search city, locality to rent...") },
                        leadingIcon = { Icon(Icons.Filled.Search, contentDescription = "Search", tint = OutbrokerRed) },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f).testTag("marketplace_search_input")
                    )
                    Surface(
                        color = OutbrokerRedContainer,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .size(52.dp)
                            .testTag("marketplace_refresh_button")
                            .clickable(enabled = !isRefreshing) { onRefresh() }
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Filled.Refresh,
                                contentDescription = "Refresh approved listings from server",
                                tint = OutbrokerRed
                            )
                        }
                    }
                    Surface(
                        color = if (showMapMode) OutbrokerRed else OutbrokerRedContainer,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .size(52.dp)
                            .testTag("toggle_map_button")
                            .clickable { showMapMode = !showMapMode }
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = if (showMapMode) Icons.Filled.ViewList else Icons.Filled.Map,
                                contentDescription = if (showMapMode) "Switch to list view" else "Switch to map view",
                                tint = if (showMapMode) PureWhite else OutbrokerRed
                            )
                        }
                    }
                }

                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    FilterChip(
                        selected = showFilterSheet,
                        onClick = { showFilterSheet = true },
                        label = { Text("Filters & Sort") },
                        leadingIcon = { Icon(Icons.Filled.FilterList, contentDescription = null, modifier = Modifier.size(16.dp)) },
                        colors = FilterChipDefaults.filterChipColors(
                            containerColor = OutbrokerRedContainer,
                            labelColor = OutbrokerRed,
                            iconColor = OutbrokerRed
                        ),
                        modifier = Modifier.testTag("open_filters_chip")
                    )
                    listOf("All Cities", "Bengaluru", "Mumbai").forEach { city ->
                        FilterChip(
                            selected = filter.city == city,
                            onClick = { onUpdateFilter { it.copy(city = city) } },
                            label = { Text(city) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = OutbrokerRed,
                                selectedLabelColor = PureWhite
                            )
                        )
                    }
                    listOf(1, 2, 3, 4).forEach { bhk ->
                        FilterChip(
                            selected = filter.bhk == bhk,
                            onClick = { onUpdateFilter { it.copy(bhk = if (it.bhk == bhk) null else bhk) } },
                            label = { Text("${bhk} BHK") },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = OutbrokerRed,
                                selectedLabelColor = PureWhite
                            )
                        )
                    }
                }

                if (isBuyer && comparedIds.isNotEmpty()) {
                    Spacer(Modifier.height(10.dp))
                    Surface(
                        color = OutbrokerRedContainer,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "${comparedIds.size} properties selected for comparison",
                                style = MaterialTheme.typography.labelLarge,
                                color = OutbrokerRedDark
                            )
                            Button(
                                onClick = onOpenCompareScreen,
                                colors = ButtonDefaults.buttonColors(containerColor = OutbrokerRed, contentColor = PureWhite),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                            ) {
                                Icon(Icons.Filled.CompareArrows, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Compare")
                            }
                        }
                    }
                }
            }
        }

        if (showMapMode) {
            InteractivePropertyMapView(
                properties = properties,
                onOpenProperty = onOpenProperty
            )
        } else {
            LazyColumn(
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                item {
                    SectionHeaderRow(
                        title = if (isBuyer) "Verified Homes for Sale" else "Verified Homes for Rent",
                        subtitle = "${properties.size} Admin-approved direct-owner listings • Zero brokerage",
                        actionLabel = if (filter != SearchFilter()) "Reset" else null,
                        onAction = onResetFilter
                    )
                }
                if (properties.isEmpty()) {
                    item {
                        EmptyStatePanel(
                            icon = Icons.Filled.Search,
                            title = "No Verified Listings Match",
                            message = "Only Admin-approved listings appear here. Try adjusting your filters or clearing search criteria.",
                            ctaLabel = "Reset Filters",
                            onCta = onResetFilter
                        )
                    }
                } else {
                    items(properties, key = { it.property.id }) { item ->
                        PropertyListingCard(
                            item = item,
                            onClick = { onOpenProperty(item.property.id) },
                            showFavourite = true,
                            onToggleFavourite = { onToggleFavourite(item.property.id) },
                            showCompare = isBuyer,
                            isCompared = comparedIds.contains(item.property.id),
                            onToggleCompare = { onToggleCompare(item.property.id) }
                        )
                    }
                }
            }
        }
    }

    if (showFilterSheet) {
        ModalBottomSheet(
            onDismissRequest = { showFilterSheet = false },
            containerColor = PureWhite
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 8.dp)
            ) {
                Text("Advanced Search Filters", style = MaterialTheme.typography.titleLarge, color = OutbrokerRedDark)
                Spacer(Modifier.height(14.dp))

                Text("Sort Results", style = MaterialTheme.typography.titleSmall, color = InkPrimary)
                Spacer(Modifier.height(6.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    SortOption.entries.forEach { sort ->
                        FilterChip(
                            selected = filter.sortOption == sort,
                            onClick = { onUpdateFilter { it.copy(sortOption = sort) } },
                            label = { Text(sort.label) },
                            colors = FilterChipDefaults.filterChipColors(selectedContainerColor = OutbrokerRed, selectedLabelColor = PureWhite)
                        )
                    }
                }

                Spacer(Modifier.height(14.dp))
                Text("Property Category", style = MaterialTheme.typography.titleSmall, color = InkPrimary)
                Spacer(Modifier.height(6.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    PropertyType.entries.forEach { type ->
                        FilterChip(
                            selected = filter.propertyType == type,
                            onClick = { onUpdateFilter { it.copy(propertyType = if (it.propertyType == type) null else type) } },
                            label = { Text(type.label) },
                            colors = FilterChipDefaults.filterChipColors(selectedContainerColor = OutbrokerRed, selectedLabelColor = PureWhite)
                        )
                    }
                }

                Spacer(Modifier.height(14.dp))
                Text("Furnishing Status", style = MaterialTheme.typography.titleSmall, color = InkPrimary)
                Spacer(Modifier.height(6.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    FurnishingType.entries.forEach { furn ->
                        FilterChip(
                            selected = filter.furnishing == furn,
                            onClick = { onUpdateFilter { it.copy(furnishing = if (it.furnishing == furn) null else furn) } },
                            label = { Text(furn.label) },
                            colors = FilterChipDefaults.filterChipColors(selectedContainerColor = OutbrokerRed, selectedLabelColor = PureWhite)
                        )
                    }
                }

                if (!isBuyer) {
                    Spacer(Modifier.height(14.dp))
                    Text("Tenant Preference", style = MaterialTheme.typography.titleSmall, color = InkPrimary)
                    Spacer(Modifier.height(6.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TenantPreference.entries.forEach { pref ->
                            FilterChip(
                                selected = filter.tenantPreference == pref,
                                onClick = { onUpdateFilter { it.copy(tenantPreference = if (it.tenantPreference == pref) null else pref) } },
                                label = { Text(pref.label) },
                                colors = FilterChipDefaults.filterChipColors(selectedContainerColor = OutbrokerRed, selectedLabelColor = PureWhite)
                            )
                        }
                    }
                }

                Spacer(Modifier.height(14.dp))
                Text("Nearby Radius (PostGIS / Haversine)", style = MaterialTheme.typography.titleSmall, color = InkPrimary)
                Spacer(Modifier.height(6.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(null to "Any Distance", 5.0 to "Within 5 km", 10.0 to "Within 10 km", 25.0 to "Within 25 km").forEach { (km, lbl) ->
                        FilterChip(
                            selected = filter.maxRadiusKm == km,
                            onClick = { onUpdateFilter { it.copy(maxRadiusKm = km) } },
                            label = { Text(lbl) },
                            colors = FilterChipDefaults.filterChipColors(selectedContainerColor = OutbrokerRed, selectedLabelColor = PureWhite)
                        )
                    }
                }

                Spacer(Modifier.height(14.dp))
                Text("Must-Have Amenities", style = MaterialTheme.typography.titleSmall, color = InkPrimary)
                Spacer(Modifier.height(6.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("Covered Parking", "Lift", "Power Backup", "24/7 Security", "Gym", "Gated Society", "Swimming Pool").forEach { amenity ->
                        val selected = filter.selectedAmenities.contains(amenity)
                        FilterChip(
                            selected = selected,
                            onClick = {
                                onUpdateFilter {
                                    val next = if (selected) it.selectedAmenities - amenity else it.selectedAmenities + amenity
                                    it.copy(selectedAmenities = next)
                                }
                            },
                            label = { Text(amenity) },
                            colors = FilterChipDefaults.filterChipColors(selectedContainerColor = OutbrokerRed, selectedLabelColor = PureWhite)
                        )
                    }
                }

                Spacer(Modifier.height(20.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = { onResetFilter(); showFilterSheet = false },
                        modifier = Modifier.weight(1f).height(48.dp)
                    ) {
                        Text("Clear All", color = InkPrimary)
                    }
                    Button(
                        onClick = { showFilterSheet = false },
                        colors = ButtonDefaults.buttonColors(containerColor = OutbrokerRed, contentColor = PureWhite),
                        modifier = Modifier.weight(1f).height(48.dp)
                    ) {
                        Text("Apply Filters")
                    }
                }
                Spacer(Modifier.height(24.dp))
            }
        }
    }
}

@Composable
private fun InteractivePropertyMapView(
    properties: List<PropertyFull>,
    onOpenProperty: (Long) -> Unit
) {
    var selectedProperty by remember(properties) { mutableStateOf(properties.firstOrNull()) }

    Column(modifier = Modifier.fillMaxSize()) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .padding(16.dp)
        ) {
            Card(
                shape = RoundedCornerShape(18.dp),
                border = BorderStroke(1.dp, BorderHairline),
                colors = CardDefaults.cardColors(containerColor = PureWhite),
                modifier = Modifier.fillMaxSize()
            ) {
                Box(modifier = Modifier.fillMaxSize()) {
                    // Clean editorial street-grid + geospatial radius overlay canvas
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val step = 56.dp.toPx()
                        var x = 0f
                        while (x < size.width) {
                            drawLine(Color(0xFFECEEF2), Offset(x, 0f), Offset(x, size.height), strokeWidth = 1.5f)
                            x += step
                        }
                        var y = 0f
                        while (y < size.height) {
                            drawLine(Color(0xFFECEEF2), Offset(0f, y), Offset(size.width, y), strokeWidth = 1.5f)
                            y += step
                        }
                        // Search Radius ring
                        drawCircle(
                            color = OutbrokerRed.copy(alpha = 0.08f),
                            radius = size.minDimension * 0.36f,
                            center = center
                        )
                        drawCircle(
                            color = OutbrokerRed.copy(alpha = 0.35f),
                            radius = size.minDimension * 0.36f,
                            center = center,
                            style = androidx.compose.ui.graphics.drawscope.Stroke(
                                width = 2.dp.toPx(),
                                pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 10f))
                            )
                        )
                    }

                    // Header badge
                    Surface(
                        color = PureWhite.copy(alpha = 0.94f),
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, BorderHairline),
                        modifier = Modifier.align(Alignment.TopStart).padding(12.dp)
                    ) {
                        Text(
                            text = "Geospatial Pin View • ${properties.size} Approved Listings",
                            style = MaterialTheme.typography.labelMedium,
                            color = InkPrimary,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        )
                    }

                    // Interactive coordinate markers
                    properties.forEachIndexed { idx, item ->
                        val isSelected = selectedProperty?.property?.id == item.property.id
                        val xOffset = (36 + (idx * 78) % 210).dp
                        val yOffset = (64 + (idx * 64) % 190).dp
                        Surface(
                            color = if (isSelected) OutbrokerRed else PureWhite,
                            shape = RoundedCornerShape(20.dp),
                            border = BorderStroke(1.5.dp, OutbrokerRed),
                            shadowElevation = if (isSelected) 6.dp else 2.dp,
                            modifier = Modifier
                                .offset(x = xOffset, y = yOffset)
                                .clickable { selectedProperty = item }
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            ) {
                                Icon(
                                    Icons.Filled.LocationOn,
                                    contentDescription = item.property.locality,
                                    tint = if (isSelected) PureWhite else OutbrokerRed,
                                    modifier = Modifier.size(14.dp)
                                )
                                Spacer(Modifier.width(4.dp))
                                Text(
                                    text = formatInrPrice(item.property.priceAmount, item.property.purposeEnum),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (isSelected) PureWhite else InkPrimary,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            }
        }

        selectedProperty?.let { sel ->
            Card(
                shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
                colors = CardDefaults.cardColors(containerColor = PureWhite),
                elevation = CardDefaults.cardElevation(defaultElevation = 8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onOpenProperty(sel.property.id) }
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    PropertyMediaImage(
                        imageRef = sel.images.firstOrNull()?.imageRef ?: "drawable:apartment",
                        contentDescription = sel.property.title,
                        modifier = Modifier.size(72.dp).background(SurfaceMuted, RoundedCornerShape(10.dp))
                    )
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = formatInrPrice(sel.property.priceAmount, sel.property.purposeEnum),
                            style = MaterialTheme.typography.titleMedium,
                            color = OutbrokerRed,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = sel.property.title,
                            style = MaterialTheme.typography.titleSmall,
                            color = InkPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${sel.property.locality}, ${sel.property.city} • %.4f, %.4f"
                                .format(Locale.US, sel.property.latitude, sel.property.longitude),
                            style = MaterialTheme.typography.bodySmall,
                            color = InkSecondary
                        )
                    }
                    Button(
                        onClick = { onOpenProperty(sel.property.id) },
                        colors = ButtonDefaults.buttonColors(containerColor = OutbrokerRed, contentColor = PureWhite)
                    ) {
                        Text("View")
                    }
                }
            }
        }
    }
}

@Composable
fun BuyerCompareScreen(
    comparedProperties: List<PropertyFull>,
    onRemoveCompare: (Long) -> Unit,
    onOpenProperty: (Long) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(CanvasGrey)
            .verticalScroll(rememberScrollState())
            .padding(16.dp)
    ) {
        SectionHeaderRow(
            title = "Buyer Side-by-Side Comparison",
            subtitle = "Compare price, price/sq.ft., carpet area, furnishing & amenities"
        )
        Spacer(Modifier.height(14.dp))
        if (comparedProperties.isEmpty()) {
            EmptyStatePanel(
                icon = Icons.Filled.CompareArrows,
                title = "No Properties Selected to Compare",
                message = "Tap 'Compare' on up to 3 sale listings in Discover to inspect prices per sq.ft. and features side-by-side."
            )
        } else {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                comparedProperties.forEach { item ->
                    val p = item.property
                    Card(
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = PureWhite),
                        border = BorderStroke(1.dp, BorderHairline),
                        modifier = Modifier.width(240.dp)
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            PropertyMediaImage(
                                imageRef = item.images.firstOrNull()?.imageRef ?: "drawable:apartment",
                                contentDescription = p.title,
                                modifier = Modifier.fillMaxWidth().height(120.dp)
                            )
                            Spacer(Modifier.height(10.dp))
                            Text(p.title, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            Spacer(Modifier.height(6.dp))
                            Text(
                                formatInrPrice(p.priceAmount, ListingPurpose.SALE),
                                style = MaterialTheme.typography.titleLarge,
                                color = OutbrokerRed,
                                fontWeight = FontWeight.Bold
                            )
                            HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp), color = BorderHairline)
                            CompareRow("Price / sq.ft.", "₹${p.pricePerSqft}")
                            CompareRow("Locality", "${p.locality}, ${p.city}")
                            CompareRow("Config", "${p.bhk} BHK • ${p.bathrooms} Bath")
                            CompareRow("Area", "${p.areaSqft} sq.ft.")
                            CompareRow("Furnishing", p.furnishingEnum.label)
                            CompareRow("Amenities", "${item.amenities.size} verified")
                            CompareRow("Seller", item.ownerName)
                            Spacer(Modifier.height(12.dp))
                            Button(
                                onClick = { onOpenProperty(p.id) },
                                colors = ButtonDefaults.buttonColors(containerColor = OutbrokerRed, contentColor = PureWhite),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("View Details")
                            }
                            Spacer(Modifier.height(6.dp))
                            OutlinedButton(
                                onClick = { onRemoveCompare(p.id) },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("Remove", color = InkSecondary)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CompareRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = InkMuted)
        Text(value, style = MaterialTheme.typography.bodySmall, color = InkPrimary, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
fun SavedFavouritesScreen(
    savedProperties: List<PropertyFull>,
    onOpenProperty: (Long) -> Unit,
    onToggleFavourite: (Long) -> Unit
) {
    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        modifier = Modifier.fillMaxSize().background(CanvasGrey)
    ) {
        item {
            SectionHeaderRow(
                title = "Saved Favourites",
                subtitle = "Persisted in your account across logout & app restarts"
            )
        }
        if (savedProperties.isEmpty()) {
            item {
                EmptyStatePanel(
                    icon = Icons.Filled.Favorite,
                    title = "No Saved Properties Yet",
                    message = "Tap the heart icon on any verified listing to shortlist homes here."
                )
            }
        } else {
            items(savedProperties, key = { it.property.id }) { item ->
                PropertyListingCard(
                    item = item,
                    onClick = { onOpenProperty(item.property.id) },
                    showFavourite = true,
                    onToggleFavourite = { onToggleFavourite(item.property.id) }
                )
            }
        }
    }
}

@Composable
fun UserActivityScreen(
    userId: Long,
    enquiries: List<EnquiryWithDetails>,
    visits: List<VisitWithDetails>,
    onOpenProperty: (Long) -> Unit
) {
    val myEnquiries = enquiries.filter { it.enquiry.senderId == userId }
    val myVisits = visits.filter { it.visit.visitorId == userId }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize().background(CanvasGrey)
    ) {
        item {
            SectionHeaderRow(
                title = "Scheduled Property Visits",
                subtitle = "${myVisits.size} visit appointments"
            )
        }
        if (myVisits.isEmpty()) {
            item {
                EmptyStatePanel(
                    icon = Icons.Filled.CalendarMonth,
                    title = "No Visits Scheduled",
                    message = "Open any approved property and tap 'Schedule Visit' to book a walkthrough with the owner."
                )
            }
        } else {
            items(myVisits, key = { "visit_${it.visit.id}" }) { item ->
                Card(
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = PureWhite),
                    border = BorderStroke(1.dp, BorderHairline),
                    modifier = Modifier.fillMaxWidth().clickable { onOpenProperty(item.visit.propertyId) }
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(item.propertyTitle, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                            Surface(
                                color = if (item.visit.status == "CONFIRMED") StatusApprovedBg else StatusPendingBg,
                                shape = RoundedCornerShape(50)
                            ) {
                                Text(
                                    text = item.visit.status,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (item.visit.status == "CONFIRMED") StatusApprovedText else StatusPendingText,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                        }
                        Spacer(Modifier.height(4.dp))
                        Text("${item.visit.visitDate} • ${item.visit.timeSlot}", style = MaterialTheme.typography.bodyMedium, color = OutbrokerRed, fontWeight = FontWeight.SemiBold)
                        Text("Owner: ${item.ownerName} • ${item.propertyLocality}", style = MaterialTheme.typography.bodySmall, color = InkSecondary)
                    }
                }
            }
        }

        item {
            Spacer(Modifier.height(8.dp))
            SectionHeaderRow(
                title = "Direct Owner Enquiries",
                subtitle = "${myEnquiries.size} conversations"
            )
        }
        if (myEnquiries.isEmpty()) {
            item {
                EmptyStatePanel(
                    icon = Icons.Filled.Forum,
                    title = "No Enquiries Sent",
                    message = "Contact owners directly on any verified property with zero broker fees."
                )
            }
        } else {
            items(myEnquiries, key = { "enq_${it.enquiry.id}" }) { item ->
                Card(
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = PureWhite),
                    border = BorderStroke(1.dp, BorderHairline),
                    modifier = Modifier.fillMaxWidth().clickable { onOpenProperty(item.enquiry.propertyId) }
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Text(item.propertyTitle, style = MaterialTheme.typography.titleSmall, color = InkPrimary)
                        Text("To ${item.ownerName}", style = MaterialTheme.typography.bodySmall, color = InkMuted)
                        Spacer(Modifier.height(6.dp))
                        Text("You: ${item.enquiry.message}", style = MaterialTheme.typography.bodyMedium, color = InkPrimary)
                        if (!item.enquiry.ownerReply.isNullOrBlank()) {
                            Spacer(Modifier.height(8.dp))
                            Surface(color = StatusApprovedBg, shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth()) {
                                Text(
                                    text = "Owner Reply: ${item.enquiry.ownerReply}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = StatusApprovedText,
                                    modifier = Modifier.padding(10.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

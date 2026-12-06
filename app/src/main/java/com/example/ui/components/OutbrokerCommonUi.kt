package com.example.ui.components

import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bathtub
import androidx.compose.material.icons.filled.Bed
import androidx.compose.material.icons.filled.CompareArrows
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.HomeWork
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.SquareFoot
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.model.ListingPurpose
import com.example.data.model.PropertyFull
import com.example.data.model.PropertyStatus
import com.example.ui.theme.BorderHairline
import com.example.ui.theme.InkMuted
import com.example.ui.theme.InkPrimary
import com.example.ui.theme.InkSecondary
import com.example.ui.theme.OutbrokerOnRed
import com.example.ui.theme.OutbrokerRed
import com.example.ui.theme.OutbrokerRedContainer
import com.example.ui.theme.OutbrokerRedDark
import com.example.ui.theme.PureWhite
import com.example.ui.theme.StatusApprovedBg
import com.example.ui.theme.StatusApprovedBorder
import com.example.ui.theme.StatusApprovedText
import com.example.ui.theme.StatusChangesBg
import com.example.ui.theme.StatusChangesBorder
import com.example.ui.theme.StatusChangesText
import com.example.ui.theme.StatusNeutralBg
import com.example.ui.theme.StatusNeutralText
import com.example.ui.theme.StatusPendingBg
import com.example.ui.theme.StatusPendingBorder
import com.example.ui.theme.StatusPendingText
import com.example.ui.theme.StatusRejectedBg
import com.example.ui.theme.StatusRejectedBorder
import com.example.ui.theme.StatusRejectedText
import com.example.ui.theme.SurfaceMuted
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

fun formatInrPrice(amount: Long, purpose: ListingPurpose): String {
    return when {
        purpose == ListingPurpose.SALE && amount >= 10_000_000L -> {
            val cr = amount / 10_000_000.0
            "₹%.2f Cr".format(Locale.US, cr)
        }
        purpose == ListingPurpose.SALE && amount >= 100_000L -> {
            val lakh = amount / 100_000.0
            "₹%.1f L".format(Locale.US, lakh)
        }
        else -> {
            val nf = NumberFormat.getNumberInstance(Locale("en", "IN"))
            "₹${nf.format(amount)}${purpose.priceSuffix}"
        }
    }
}

fun formatTimestamp(millis: Long?): String {
    if (millis == null || millis <= 0L) return "—"
    return SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.US).format(Date(millis))
}

@Composable
fun PropertyMediaImage(
    imageRef: String,
    contentDescription: String,
    modifier: Modifier = Modifier
) {
    val drawableRes = when (imageRef) {
        "drawable:apartment" -> R.drawable.img_prop_apartment_1796239256318
        "drawable:villa" -> R.drawable.img_prop_villa_1796239257597
        "drawable:penthouse" -> R.drawable.img_prop_penthouse_1796239256434
        "drawable:studio" -> R.drawable.img_prop_studio_1796239257631
        else -> null
    }
    if (drawableRes != null) {
        Image(
            painter = painterResource(id = drawableRes),
            contentDescription = contentDescription,
            contentScale = ContentScale.Crop,
            modifier = modifier
        )
    } else {
        AsyncImage(
            model = runCatching { Uri.parse(imageRef) }.getOrNull(),
            contentDescription = contentDescription,
            contentScale = ContentScale.Crop,
            placeholder = painterResource(id = R.drawable.img_prop_apartment_1796239256318),
            error = painterResource(id = R.drawable.img_prop_apartment_1796239256318),
            modifier = modifier
        )
    }
}

@Composable
fun OutbrokerBrandWordmark(modifier: Modifier = Modifier) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(RoundedCornerShape(9.dp))
                .background(OutbrokerRed),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Filled.HomeWork,
                contentDescription = "OUTBROKER emblem",
                tint = PureWhite,
                modifier = Modifier.size(20.dp)
            )
        }
        Spacer(Modifier.width(10.dp))
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "OUT",
                    style = MaterialTheme.typography.titleLarge,
                    color = OutbrokerRed,
                    fontWeight = FontWeight.ExtraBold
                )
                Text(
                    text = "BROKER",
                    style = MaterialTheme.typography.titleLarge,
                    color = InkPrimary,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

@Composable
fun PropertyStatusBadge(
    status: PropertyStatus,
    modifier: Modifier = Modifier
) {
    val (bg, text, border) = when (status) {
        PropertyStatus.APPROVED -> Triple(StatusApprovedBg, StatusApprovedText, StatusApprovedBorder)
        PropertyStatus.PENDING_APPROVAL,
        PropertyStatus.UNDER_REVIEW,
        PropertyStatus.RESUBMITTED,
        PropertyStatus.PENDING_LOCATION_VERIFICATION -> Triple(StatusPendingBg, StatusPendingText, StatusPendingBorder)
        PropertyStatus.CHANGES_REQUESTED,
        PropertyStatus.DRAFT -> Triple(StatusChangesBg, StatusChangesText, StatusChangesBorder)
        PropertyStatus.REJECTED,
        PropertyStatus.SUSPENDED -> Triple(StatusRejectedBg, StatusRejectedText, StatusRejectedBorder)
        PropertyStatus.SOLD_RENTED,
        PropertyStatus.DEACTIVATED,
        PropertyStatus.EXPIRED,
        PropertyStatus.DELETED -> Triple(StatusNeutralBg, StatusNeutralText, BorderHairline)
    }
    Surface(
        color = bg,
        shape = RoundedCornerShape(50),
        border = BorderStroke(1.dp, border),
        modifier = modifier
    ) {
        Text(
            text = status.label.uppercase(Locale.US),
            style = MaterialTheme.typography.labelSmall,
            color = text,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PropertyListingCard(
    item: PropertyFull,
    onClick: () -> Unit,
    showFavourite: Boolean = true,
    onToggleFavourite: (() -> Unit)? = null,
    showCompare: Boolean = false,
    isCompared: Boolean = false,
    onToggleCompare: (() -> Unit)? = null,
    showStatusBadge: Boolean = false,
    modifier: Modifier = Modifier
) {
    val prop = item.property
    val coverRef = item.images.firstOrNull()?.imageRef ?: "drawable:apartment"

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = PureWhite),
        border = BorderStroke(1.dp, BorderHairline),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = modifier
            .fillMaxWidth()
            .testTag("property_card_${prop.id}")
            .clickable(onClick = onClick)
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 9f)
            ) {
                PropertyMediaImage(
                    imageRef = coverRef,
                    contentDescription = prop.title,
                    modifier = Modifier.fillMaxSize()
                )
                // Top Left badges
                Row(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(10.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Surface(
                        color = OutbrokerRed,
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text(
                            text = prop.purposeEnum.label.uppercase(Locale.US),
                            style = MaterialTheme.typography.labelSmall,
                            color = PureWhite,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                    if (prop.verifiedBadge && !showStatusBadge) {
                        Surface(
                            color = PureWhite.copy(alpha = 0.95f),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Verified,
                                    contentDescription = "Admin Verified",
                                    tint = StatusApprovedText,
                                    modifier = Modifier.size(14.dp)
                                )
                                Spacer(Modifier.width(4.dp))
                                Text(
                                    text = if (prop.locationVerified) "GPS & Admin Verified" else "Admin Verified",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = StatusApprovedText,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                    if (showStatusBadge) {
                        PropertyStatusBadge(status = prop.statusEnum)
                    }
                }

                // Top Right Favourite button
                if (showFavourite && onToggleFavourite != null) {
                    Surface(
                        color = PureWhite.copy(alpha = 0.92f),
                        shape = CircleShape,
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(8.dp)
                    ) {
                        IconButton(
                            onClick = onToggleFavourite,
                            modifier = Modifier.testTag("fav_button_${prop.id}")
                        ) {
                            Icon(
                                imageVector = if (item.isFavourited) Icons.Filled.Favorite else Icons.Outlined.FavoriteBorder,
                                contentDescription = if (item.isFavourited) "Remove from favourites" else "Save to favourites",
                                tint = if (item.isFavourited) OutbrokerRed else InkSecondary
                            )
                        }
                    }
                }

                // Bottom Left Price pill
                Surface(
                    color = InkPrimary.copy(alpha = 0.86f),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(10.dp)
                ) {
                    Text(
                        text = formatInrPrice(prop.priceAmount, prop.purposeEnum),
                        style = MaterialTheme.typography.titleMedium,
                        color = PureWhite,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                    )
                }
            }

            Column(modifier = Modifier.padding(14.dp)) {
                Text(
                    text = prop.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = InkPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(4.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Filled.LocationOn,
                        contentDescription = "Location",
                        tint = OutbrokerRed,
                        modifier = Modifier.size(15.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = "${prop.locality}, ${prop.city}" +
                            (item.distanceKm?.let { " • %.1f km".format(Locale.US, it) } ?: ""),
                        style = MaterialTheme.typography.bodySmall,
                        color = InkSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Spacer(Modifier.height(10.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    SpecPill(Icons.Filled.Bed, "${prop.bhk} BHK")
                    SpecPill(Icons.Filled.Bathtub, "${prop.bathrooms} Bath")
                    SpecPill(Icons.Filled.SquareFoot, "${prop.areaSqft} sq.ft")
                    Surface(
                        color = SurfaceMuted,
                        shape = RoundedCornerShape(6.dp),
                        border = BorderStroke(1.dp, BorderHairline)
                    ) {
                        Text(
                            text = prop.furnishingEnum.label,
                            style = MaterialTheme.typography.labelSmall,
                            color = InkSecondary,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }

                if (showCompare && onToggleCompare != null) {
                    Spacer(Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "₹${prop.pricePerSqft}/sq.ft • Direct Seller",
                            style = MaterialTheme.typography.labelMedium,
                            color = InkMuted
                        )
                        OutlinedButton(
                            onClick = onToggleCompare,
                            border = BorderStroke(1.dp, if (isCompared) OutbrokerRed else BorderHairline),
                            colors = ButtonDefaults.outlinedButtonColors(
                                containerColor = if (isCompared) OutbrokerRedContainer else PureWhite,
                                contentColor = if (isCompared) OutbrokerRed else InkPrimary
                            ),
                            modifier = Modifier.testTag("compare_btn_${prop.id}")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.CompareArrows,
                                contentDescription = "Compare property",
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(if (isCompared) "Compared" else "Compare")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SpecPill(icon: ImageVector, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, contentDescription = label, tint = InkSecondary, modifier = Modifier.size(15.dp))
        Spacer(Modifier.width(4.dp))
        Text(label, style = MaterialTheme.typography.labelMedium, color = InkPrimary)
    }
}

@Composable
fun KpiMetricCard(
    title: String,
    value: String,
    accentColor: Color = OutbrokerRed,
    subtitle: String? = null,
    onClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = PureWhite),
        border = BorderStroke(1.dp, BorderHairline),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        modifier = modifier.then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelMedium,
                color = InkSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.headlineMedium,
                color = accentColor,
                fontWeight = FontWeight.Bold
            )
            if (subtitle != null) {
                Spacer(Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = InkMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
fun SectionHeaderRow(
    title: String,
    subtitle: String? = null,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                color = OutbrokerRedDark
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = InkSecondary
                )
            }
        }
        if (actionLabel != null && onAction != null) {
            OutlinedButton(
                onClick = onAction,
                border = BorderStroke(1.dp, OutbrokerRed),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = OutbrokerRed)
            ) {
                Text(actionLabel, style = MaterialTheme.typography.labelMedium)
            }
        }
    }
}

@Composable
fun EmptyStatePanel(
    icon: ImageVector,
    title: String,
    message: String,
    ctaLabel: String? = null,
    onCta: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = PureWhite),
        border = BorderStroke(1.dp, BorderHairline),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(28.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(CircleShape)
                    .background(OutbrokerRedContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = title, tint = OutbrokerRed, modifier = Modifier.size(28.dp))
            }
            Spacer(Modifier.height(14.dp))
            Text(title, style = MaterialTheme.typography.titleMedium, color = InkPrimary)
            Spacer(Modifier.height(6.dp))
            Text(message, style = MaterialTheme.typography.bodyMedium, color = InkSecondary)
            if (ctaLabel != null && onCta != null) {
                Spacer(Modifier.height(16.dp))
                Button(
                    onClick = onCta,
                    colors = ButtonDefaults.buttonColors(containerColor = OutbrokerRed, contentColor = OutbrokerOnRed)
                ) {
                    Text(ctaLabel)
                }
            }
        }
    }
}

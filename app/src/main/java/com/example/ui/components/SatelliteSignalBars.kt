package com.example.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.GnssSummary
import com.example.model.SatelliteInfo
import com.example.ui.theme.ColorBeidou
import com.example.ui.theme.ColorGalileo
import com.example.ui.theme.ColorGlonass
import com.example.ui.theme.ColorGps
import com.example.ui.theme.ColorOther
import com.example.ui.theme.ColorQzss
import com.example.ui.theme.SignalMedium
import com.example.ui.theme.SignalStrong
import com.example.ui.theme.SignalWeak
import com.example.util.AppStrings
import com.example.util.StringsZh
import java.util.Locale

@Composable
fun SatelliteSignalBars(
    gnssSummary: GnssSummary,
    selectedFilter: String,
    onFilterSelected: (String) -> Unit,
    strings: AppStrings = StringsZh,
    modifier: Modifier = Modifier
) {
    val filterItems = listOf(
        "ALL" to strings.filterAll,
        "GPS" to "GPS",
        "BeiDou" to if (strings.filterAll == "全部") "北斗" else "BeiDou",
        "GLONASS" to if (strings.filterAll == "全部") "格洛纳斯" else "GLONASS",
        "Galileo" to if (strings.filterAll == "全部") "伽利略" else "Galileo"
    )

    val filteredList = when (selectedFilter) {
        "ALL" -> gnssSummary.satellites
        else -> gnssSummary.satellites.filter { it.constellationName.equals(selectedFilter, ignoreCase = true) }
    }

    Column(modifier = modifier.fillMaxWidth()) {
        // Constellation Filter Chips
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            filterItems.forEach { (filterKey, displayLabel) ->
                val count = if (filterKey == "ALL") gnssSummary.satellites.size
                else gnssSummary.satellites.count { it.constellationName.equals(filterKey, ignoreCase = true) }

                FilterChip(
                    selected = selectedFilter == filterKey,
                    onClick = { onFilterSelected(filterKey) },
                    label = { Text("$displayLabel ($count)") },
                    shape = RoundedCornerShape(20.dp)
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // C/N0 Overview Metrics (Avg, Peak, Used in Fix) - displaying decimals without dB-Hz
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            SummaryBadge(
                label = strings.avgCn0,
                value = String.format(Locale.US, "%.1f", gnssSummary.avgCn0),
                color = getCn0Color(gnssSummary.avgCn0),
                modifier = Modifier.weight(1f)
            )
            SummaryBadge(
                label = strings.peakCn0,
                value = String.format(Locale.US, "%.1f", gnssSummary.maxCn0),
                color = getCn0Color(gnssSummary.maxCn0),
                modifier = Modifier.weight(1f)
            )
            SummaryBadge(
                label = strings.usedInFix,
                value = "${gnssSummary.satellitesUsedInFix} / ${gnssSummary.satellitesInView}",
                color = SignalStrong,
                modifier = Modifier.weight(1f)
            )
        }

        Spacer(modifier = Modifier.height(12.dp))

        if (filteredList.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(32.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "${strings.noSatsFound}: '$selectedFilter'",
                    style = MaterialTheme.typography.bodyMedium.copy(
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                )
            }
        } else {
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("satellite_list")
            ) {
                items(filteredList, key = { "${it.constellationType}-${it.svid}" }) { sat ->
                    SatelliteItemCard(satellite = sat, strings = strings)
                }
            }
        }
    }
}

@Composable
private fun SummaryBadge(
    label: String,
    value: String,
    color: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = 10.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.bodyMedium.copy(
                    fontWeight = FontWeight.Bold,
                    color = color,
                    fontFamily = FontFamily.Monospace
                )
            )
        }
    }
}

@Composable
fun SatelliteItemCard(
    satellite: SatelliteInfo,
    strings: AppStrings = StringsZh,
    modifier: Modifier = Modifier
) {
    val constColor = getConstellationColor(satellite.constellationName)
    val cn0Color = getCn0Color(satellite.cn0DbHz)
    val progress = (satellite.cn0DbHz / 50f).coerceIn(0f, 1f)
    val animatedProgress by animateFloatAsState(targetValue = progress, label = "cn0_progress")

    Card(
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                // SVID & Constellation Badge
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = constColor.copy(alpha = 0.15f)
                    ) {
                        Text(
                            text = getConstellationCode(satellite.constellationName) + String.format(Locale.US, "%02d", satellite.svid),
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp),
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontWeight = FontWeight.Bold,
                                color = constColor,
                                fontFamily = FontFamily.Monospace
                            )
                        )
                    }

                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = satellite.constellationName,
                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium)
                    )

                    if (satellite.usedInFix) {
                        Spacer(modifier = Modifier.width(6.dp))
                        Icon(
                            imageVector = Icons.Default.Star,
                            contentDescription = strings.usedInFix,
                            tint = Color(0xFFFBBF24),
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }

                // C/N0 value (decimal, without -dB-Hz)
                Text(
                    text = String.format(Locale.US, "%.1f", satellite.cn0DbHz),
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontWeight = FontWeight.Bold,
                        color = cn0Color,
                        fontFamily = FontFamily.Monospace
                    )
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Progress Bar for C/N0 (0 to 50 dB-Hz)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surfaceVariant)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(animatedProgress)
                        .fillMaxHeight()
                        .clip(CircleShape)
                        .background(cn0Color)
                )
            }

            Spacer(modifier = Modifier.height(6.dp))

            // Azimuth & Elevation Details
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = String.format(Locale.US, strings.azimuthElevationFormat, satellite.azimuthDegrees, satellite.elevationDegrees),
                    style = MaterialTheme.typography.labelSmall.copy(
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                )
                Text(
                    text = if (satellite.usedInFix) strings.usedInFix else strings.inView,
                    style = MaterialTheme.typography.labelSmall.copy(
                        color = if (satellite.usedInFix) SignalStrong else MaterialTheme.colorScheme.onSurfaceVariant,
                        fontWeight = FontWeight.SemiBold
                    )
                )
            }
        }
    }
}

fun getCn0Color(cn0: Float): Color {
    return when {
        cn0 >= 35f -> SignalStrong
        cn0 >= 25f -> SignalMedium
        else -> SignalWeak
    }
}

fun getConstellationColor(name: String): Color {
    return when (name.lowercase()) {
        "gps" -> ColorGps
        "beidou" -> ColorBeidou
        "glonass" -> ColorGlonass
        "galileo" -> ColorGalileo
        "qzss" -> ColorQzss
        else -> ColorOther
    }
}

fun getConstellationCode(name: String): String {
    return when (name.lowercase()) {
        "gps" -> "G"
        "beidou" -> "B"
        "glonass" -> "R"
        "galileo" -> "E"
        "qzss" -> "J"
        else -> "U"
    }
}

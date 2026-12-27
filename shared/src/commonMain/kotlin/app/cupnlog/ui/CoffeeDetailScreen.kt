package app.cupnlog.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.LocalCafe
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.cupnlog.data.CoffeeIdentityKey
import app.cupnlog.data.CoffeeRatingScope
import app.cupnlog.data.CoffeeSessionOccurrence
import app.cupnlog.data.RatingAverages
import app.cupnlog.data.RatingField
import app.cupnlog.data.SessionOrigin
import app.cupnlog.data.aggregateTopDescriptors
import app.cupnlog.data.isRated
import app.cupnlog.ui.components.AttributeMiniGrid
import app.cupnlog.ui.components.DescriptorSummarySection
import app.cupnlog.ui.components.DescriptorTagPill
import app.cupnlog.ui.components.SectionEyebrow
import app.cupnlog.ui.components.SwatchCircle
import app.cupnlog.ui.components.formatDateTime

/** Detail view for one coffee across all completed visible sessions. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CoffeeDetailScreen(vm: CuppingViewModel, coffeeKey: CoffeeIdentityKey) {
    val entries by vm.coffeeLibrary.collectAsState()
    val screen by vm.screen.collectAsState()
    val currentDetailScreen = (screen as? Screen.CoffeeDetail)
        ?.takeIf { it.key == coffeeKey }
        ?: Screen.CoffeeDetail(coffeeKey)
    val entry = entries.firstOrNull { it.key == coffeeKey }

    if (entry == null) {
        LaunchedEffect(Unit) { vm.handleBack() }
        return
    }

    var selectedScope by remember(entry.key, entry.defaultScope) {
        mutableStateOf(entry.defaultScope)
    }
    val effectiveScope = if (entry.hasOtherRaters) selectedScope else entry.defaultScope
    val scopeRatings = entry.ratingsFor(effectiveScope)
    val hasScopeRatings = scopeRatings.any { it.isRated }
    val averageOverall = entry.averageOverall(effectiveScope)
    val spreadLabel = entry.spreadLabel(effectiveScope)
    val descriptorsByField = remember(entry, effectiveScope) {
        entry.descriptorsByField(effectiveScope)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Coffee details") },
                navigationIcon = {
                    IconButton(onClick = { vm.handleBack() }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
            )
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 20.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Spacer(modifier = Modifier.height(2.dp))

            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLowest,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        SwatchCircle(
                            colorArgb = entry.lastColorArgb,
                            size = 40.dp,
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = entry.name,
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                            if (entry.roaster.isNotBlank()) {
                                Text(
                                    text = entry.roaster,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Medium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            Text(
                                text = "Cupped ${entry.cuppedCount} time${if (entry.cuppedCount == 1) "" else "s"} \u00b7 Last ${formatDateTime(entry.lastCuppedAtMs)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }

                    FilledTonalButton(
                        onClick = { vm.startCuppingWithCoffee(entry, returnTo = currentDetailScreen) },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(46.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Default.LocalCafe,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Cup this coffee", fontWeight = FontWeight.SemiBold)
                    }
                }
            }

            if (entry.hasOtherRaters) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    CoffeeRatingScope.entries.forEach { scope ->
                        val selected = effectiveScope == scope
                        Surface(
                            onClick = { selectedScope = scope },
                            shape = CircleShape,
                            color = if (selected) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.surfaceContainer
                            },
                            contentColor = if (selected) {
                                MaterialTheme.colorScheme.onPrimary
                            } else {
                                MaterialTheme.colorScheme.onSurface
                            },
                            border = BorderStroke(
                                width = 1.dp,
                                color = if (selected) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.outlineVariant
                                },
                            ),
                        ) {
                            Text(
                                text = scope.label,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            )
                        }
                    }
                }
            }

            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLowest,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        SectionEyebrow("Average scores")
                        if (spreadLabel != null) {
                            Text(
                                text = spreadLabel,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }

                    if (!hasScopeRatings) {
                        Text(
                            text = if (effectiveScope == CoffeeRatingScope.MINE) {
                                "You haven't rated this coffee yet."
                            } else {
                                "No ratings recorded for this coffee yet."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    } else {
                        AttributeMiniGrid(
                            values = listOf(
                                "Dry" to RatingAverages.formatAverage(entry.averageField(RatingField.DRY_AROMA, effectiveScope)),
                                "Aroma" to RatingAverages.formatAverage(entry.averageField(RatingField.AROMA, effectiveScope)),
                                "Flavor" to RatingAverages.formatAverage(entry.averageField(RatingField.FLAVOR, effectiveScope)),
                                "Body" to RatingAverages.formatAverage(entry.averageField(RatingField.MOUTHFEEL, effectiveScope)),
                                "After." to RatingAverages.formatAverage(entry.averageField(RatingField.AFTERTASTE, effectiveScope)),
                                "Acidity" to RatingAverages.formatAverage(entry.averageField(RatingField.ACIDITY, effectiveScope)),
                                "Sweet." to RatingAverages.formatAverage(entry.averageField(RatingField.SWEETNESS, effectiveScope)),
                            ),
                            overallValue = RatingAverages.formatAverage(averageOverall),
                        )

                        if (descriptorsByField.isNotEmpty()) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerLow,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                DescriptorSummarySection(
                                    byField = descriptorsByField,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                )
                            }
                        }
                    }
                }
            }

            SectionEyebrow("Past sessions (${entry.occurrences.size})")

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                entry.occurrences.forEach { occ ->
                    CoffeeOccurrenceCard(
                        occurrence = occ,
                        scope = effectiveScope,
                        onClick = {
                            vm.openSessionDetail(
                                sessionId = occ.sessionId,
                                returnTo = currentDetailScreen,
                            )
                        },
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CoffeeOccurrenceCard(
    occurrence: CoffeeSessionOccurrence,
    scope: CoffeeRatingScope,
    onClick: () -> Unit,
) {
    val hasSessionName = occurrence.sessionName.isNotBlank()
    val ratingsForCard = when (scope) {
        CoffeeRatingScope.MINE -> listOfNotNull(occurrence.myRating).ifEmpty { occurrence.allRatings }
        CoffeeRatingScope.ALL -> occurrence.allRatings
    }
    val scoreText = when {
        scope == CoffeeRatingScope.MINE && occurrence.myRating?.overall != null -> {
            occurrence.myRating.overall.toString()
        }
        else -> RatingAverages.formatAverage(RatingAverages.averageOverall(ratingsForCard))
    }
    val spreadText = remember(ratingsForCard) {
        RatingAverages.formatSpreadLabel(ratingsForCard)
    }
    val topDescriptors = remember(ratingsForCard) {
        aggregateTopDescriptors(ratingsForCard, limit = 3)
    }
    val metaText = buildString {
        if (hasSessionName) {
            append(formatDateTime(occurrence.createdAtMs))
            append(" \u00b7 ")
        }
        append("${occurrence.cupSizeMl} ml")
        if (occurrence.blind) append(" \u00b7 Blind")
        if (occurrence.origin == SessionOrigin.JOINED) append(" \u00b7 Joined")
    }

    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 11.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (hasSessionName) {
                            occurrence.sessionName
                        } else {
                            formatDateTime(occurrence.createdAtMs)
                        },
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = metaText,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (spreadText != null && ratingsForCard.size > 1) {
                        Text(
                            text = spreadText,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = scoreText,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.ExtraBold,
                    color = if (scoreText != "-") {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                )
                Spacer(modifier = Modifier.width(2.dp))
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp),
                )
            }
            if (topDescriptors.isNotEmpty()) {
                Spacer(modifier = Modifier.height(7.dp))
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    topDescriptors.forEach { item ->
                        DescriptorTagPill(
                            descriptorId = item.id,
                            count = item.count,
                        )
                    }
                }
            }
        }
    }
}

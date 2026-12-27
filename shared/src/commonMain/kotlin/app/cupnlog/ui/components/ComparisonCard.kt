package app.cupnlog.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.cupnlog.data.CoffeeEntry
import app.cupnlog.data.CupRating
import app.cupnlog.data.RatingAverages
import app.cupnlog.data.RatingField
import app.cupnlog.data.isRated
import app.cupnlog.data.scoreFor
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

private sealed interface ComparisonDetailSource {
    data object GroupAverage : ComparisonDetailSource
    data class Rater(val raterId: String) : ComparisonDetailSource
}

private val RADAR_AXES: List<Pair<RatingField, String>> = listOf(
    RatingField.DRY_AROMA to "Dry Ar.",
    RatingField.AROMA to "Aroma",
    RatingField.FLAVOR to "Flavor",
    RatingField.AFTERTASTE to "After.",
    RatingField.ACIDITY to "Acidity",
    RatingField.SWEETNESS to "Sweet.",
    RatingField.MOUTHFEEL to "Body",
)

/**
 * Rater-aware comparison for a completed session: a 7-axis sensory radar chart
 * with interactive cup toggles above clickable coffee cards that unfold
 * per-guest attribute mini-grids and descriptors.
 *
 * Blind unrevealed sessions pass [cupLabel] / [cupColor] that render positions
 * only ("Cup N", neutral strokes and swatches) with no coffee metadata.
 */
@Composable
fun ComparisonCard(
    coffees: List<CoffeeEntry>,
    ratingsByCup: Map<Int, List<CupRating>>,
    raterOrder: List<Pair<String, String>>,
    myId: String,
    @Suppress("UNUSED_PARAMETER")
    title: String = "Table comparison",
    cupLabel: ((Int) -> String)? = null,
    cupColor: ((Int) -> Long)? = null,
) {
    val blindHidden = cupLabel != null
    val isMultiRater = raterOrder.size > 1
    val orderedRaters = remember(raterOrder, myId) {
        raterOrder.sortedWith(
            compareBy<Pair<String, String>>(
                { it.first == myId },
                { it.second.ifBlank { it.first }.lowercase() },
                { it.first },
            ),
        )
    }

    val hasAnyRadarScore = remember(coffees.size, ratingsByCup) {
        coffees.indices.any { cupIdx ->
            val entries = ratingsByCup[cupIdx].orEmpty()
            RADAR_AXES.any { (field, _) -> RatingAverages.averageField(entries, field) != null }
        }
    }

    val defaultRadarCups = remember(coffees.size, ratingsByCup) {
        val ranked = coffees.indices
            .map { idx ->
                val entries = ratingsByCup[idx].orEmpty()
                val avgOverall = RatingAverages.averageOverall(entries) ?: -1.0
                val ratedAxes = RADAR_AXES.count { (f, _) ->
                    RatingAverages.averageField(entries, f) != null
                }
                Triple(idx, avgOverall, ratedAxes)
            }
            .filter { it.third > 0 }
            .sortedWith(compareByDescending<Triple<Int, Double, Int>> { it.second }.thenByDescending { it.third })
            .map { it.first }
            .take(2)
        ranked.ifEmpty { listOfNotNull(coffees.indices.firstOrNull()) }
    }
    var selectedRadarCups by remember(coffees.size, defaultRadarCups) {
        mutableStateOf(defaultRadarCups)
    }

    val firstRatedCup = remember(coffees.size, ratingsByCup) {
        coffees.indices.firstOrNull { idx -> ratingsByCup[idx].orEmpty().any { it.isRated } }
    }
    var expandedCoffeeIdx by remember(coffees.size, firstRatedCup) {
        mutableStateOf(firstRatedCup)
    }
    var selectedSource by remember(isMultiRater, orderedRaters, myId) {
        mutableStateOf<ComparisonDetailSource>(
            if (isMultiRater) {
                ComparisonDetailSource.GroupAverage
            } else {
                ComparisonDetailSource.Rater(orderedRaters.firstOrNull()?.first ?: myId)
            },
        )
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (hasAnyRadarScore && coffees.isNotEmpty()) {
            SensoryRadarCard(
                coffees = coffees,
                ratingsByCup = ratingsByCup,
                blindHidden = blindHidden,
                cupLabel = cupLabel,
                selectedCups = selectedRadarCups,
                onToggleCup = { idx ->
                    selectedRadarCups = if (idx in selectedRadarCups) {
                        if (selectedRadarCups.size > 1) selectedRadarCups - idx else selectedRadarCups
                    } else {
                        selectedRadarCups + idx
                    }
                },
            )
        }

        Text(
            text = if (isMultiRater) {
                "TAP ANY COFFEE TO INSPECT INDIVIDUAL GUEST RATINGS"
            } else {
                "TAP ANY COFFEE TO INSPECT ATTRIBUTES"
            },
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.5.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 2.dp),
        )

        coffees.forEachIndexed { index, coffee ->
            val entries = ratingsByCup[index].orEmpty()
            val label = cupLabel?.invoke(index) ?: coffee.displayName
            val subtitle = if (blindHidden) null else coffee.displayRoaster.ifBlank { null }
            val colorArgb = cupColor?.invoke(index) ?: coffee.colorArgb
            val insideText = if (blindHidden) null else coffee.displayLabel
            val isOpen = expandedCoffeeIdx == index

            CoffeeResultAccordionCard(
                label = label,
                subtitle = subtitle,
                colorArgb = colorArgb,
                insideText = insideText,
                blindHidden = blindHidden,
                entries = entries,
                raterOrder = orderedRaters,
                myId = myId,
                isOpen = isOpen,
                selectedSource = selectedSource,
                onToggleOpen = {
                    expandedCoffeeIdx = if (isOpen) null else index
                },
                onSelectSource = { selectedSource = it },
            )
        }
    }
}

@Composable
private fun SensoryRadarCard(
    coffees: List<CoffeeEntry>,
    ratingsByCup: Map<Int, List<CupRating>>,
    blindHidden: Boolean,
    cupLabel: ((Int) -> String)?,
    selectedCups: List<Int>,
    onToggleCup: (Int) -> Unit,
) {
    val themeBlindStrokes = listOf(
        MaterialTheme.colorScheme.primary,
        MaterialTheme.colorScheme.tertiary,
        MaterialTheme.colorScheme.secondary,
        MaterialTheme.colorScheme.outline,
        MaterialTheme.colorScheme.onSurfaceVariant,
        MaterialTheme.colorScheme.onSurface,
        MaterialTheme.colorScheme.primary.copy(alpha = 0.65f),
        MaterialTheme.colorScheme.tertiary.copy(alpha = 0.65f),
    )
    val gridColor = MaterialTheme.colorScheme.outlineVariant
    val labelColor = MaterialTheme.colorScheme.onSurfaceVariant
    val textMeasurer = rememberTextMeasurer()

    fun strokeForCup(idx: Int): Color = if (blindHidden) {
        themeBlindStrokes[idx % themeBlindStrokes.size]
    } else {
        Color(coffees.getOrNull(idx)?.colorArgb ?: CoffeeEntry.FALLBACK_COLOR)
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
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "7-Axis Sensory Radar",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                )
                Spacer(modifier = Modifier.width(8.dp))
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    coffees.forEachIndexed { idx, coffee ->
                        val isOn = idx in selectedCups
                        val stroke = strokeForCup(idx)
                        val chipText = if (blindHidden) {
                            cupLabel?.invoke(idx) ?: "Cup ${idx + 1}"
                        } else {
                            coffee.displayName.substringBefore(" ").ifBlank { "Cup ${idx + 1}" }
                        }
                        Surface(
                            onClick = { onToggleCup(idx) },
                            shape = CircleShape,
                            color = if (isOn) stroke else Color.Transparent,
                            contentColor = if (isOn) {
                                if (stroke.luminance() > 0.55f) Color(0xFF231917) else Color.White
                            } else {
                                MaterialTheme.colorScheme.onSurface
                            },
                            border = BorderStroke(1.5.dp, stroke),
                        ) {
                            Text(
                                text = chipText,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                            )
                        }
                    }
                }
            }

            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(156.dp),
            ) {
                val cx = size.width / 2f
                val cy = size.height / 2f + 2.dp.toPx()
                val maxR = min(size.width * 0.30f, size.height * 0.36f)
                val axisCount = RADAR_AXES.size

                fun vertex(axisIdx: Int, fraction: Float): Offset {
                    val angle = -PI / 2.0 + (axisIdx * 2.0 * PI) / axisCount
                    val r = maxR * fraction
                    return Offset(
                        x = cx + (r * cos(angle)).toFloat(),
                        y = cy + (r * sin(angle)).toFloat(),
                    )
                }

                // Concentric 50% and 100% heptagon rings.
                listOf(0.5f, 1.0f).forEach { scale ->
                    val ringPath = Path().apply {
                        for (i in 0 until axisCount) {
                            val p = vertex(i, scale)
                            if (i == 0) moveTo(p.x, p.y) else lineTo(p.x, p.y)
                        }
                        close()
                    }
                    drawPath(ringPath, color = gridColor, style = Stroke(width = 1.dp.toPx()))
                }

                // Radial spokes and outer axis labels.
                RADAR_AXES.forEachIndexed { idx, (_, shortLabel) ->
                    val tip = vertex(idx, 1.0f)
                    drawLine(
                        color = gridColor,
                        start = Offset(cx, cy),
                        end = tip,
                        strokeWidth = 0.9.dp.toPx(),
                    )
                    val angle = -PI / 2.0 + (idx * 2.0 * PI) / axisCount
                    val cosA = cos(angle).toFloat()
                    val sinA = sin(angle).toFloat()
                    val labelLayout = textMeasurer.measure(
                        text = shortLabel,
                        style = TextStyle(
                            fontSize = 9.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = labelColor,
                        ),
                        maxLines = 1,
                    )
                    val padX = maxR + 18.dp.toPx()
                    val padY = maxR + 12.dp.toPx()
                    val lx = cx + padX * cosA - labelLayout.size.width / 2f
                    val ly = cy + padY * sinA - labelLayout.size.height / 2f
                    drawText(
                        textLayoutResult = labelLayout,
                        topLeft = Offset(
                            lx.coerceIn(0f, (size.width - labelLayout.size.width).coerceAtLeast(0f)),
                            ly.coerceIn(0f, (size.height - labelLayout.size.height).coerceAtLeast(0f)),
                        ),
                    )
                }

                // Translucent filled polygons for each selected cup.
                selectedCups.forEach { cupIdx ->
                    val entries = ratingsByCup[cupIdx].orEmpty()
                    val stroke = strokeForCup(cupIdx)
                    val polyPath = Path().apply {
                        RADAR_AXES.forEachIndexed { axisIdx, (field, _) ->
                            val avg = RatingAverages.averageField(entries, field) ?: 0.0
                            val p = vertex(axisIdx, (avg / 10.0).toFloat().coerceIn(0f, 1f))
                            if (axisIdx == 0) moveTo(p.x, p.y) else lineTo(p.x, p.y)
                        }
                        close()
                    }
                    drawPath(polyPath, color = stroke.copy(alpha = 0.22f))
                    drawPath(polyPath, color = stroke, style = Stroke(width = 2.dp.toPx()))
                }
            }
        }
    }
}

@Composable
private fun CoffeeResultAccordionCard(
    label: String,
    subtitle: String?,
    colorArgb: Long,
    insideText: String?,
    blindHidden: Boolean,
    entries: List<CupRating>,
    raterOrder: List<Pair<String, String>>,
    myId: String,
    isOpen: Boolean,
    selectedSource: ComparisonDetailSource,
    onToggleOpen: () -> Unit,
    onSelectSource: (ComparisonDetailSource) -> Unit,
) {
    val average = RatingAverages.averageOverall(entries)
    val spreadText = RatingAverages.formatSpreadLabel(entries) ?: "No rating"
    val canExpand = entries.any { it.isRated }
    val isMultiRater = raterOrder.size > 1
    val accentColor = if (blindHidden) MaterialTheme.colorScheme.primary else Color(colorArgb)

    val activeSource = when {
        !isMultiRater -> ComparisonDetailSource.Rater(
            raterOrder.firstOrNull()?.first ?: entries.firstOrNull()?.raterId ?: myId,
        )
        selectedSource is ComparisonDetailSource.Rater &&
            raterOrder.none { it.first == selectedSource.raterId } -> ComparisonDetailSource.GroupAverage
        else -> selectedSource
    }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = if (isOpen && canExpand) {
            MaterialTheme.colorScheme.surfaceContainerLowest
        } else {
            MaterialTheme.colorScheme.surfaceContainerLow
        },
        border = BorderStroke(
            width = if (isOpen && canExpand) 1.5.dp else 1.dp,
            color = if (isOpen && canExpand) accentColor else MaterialTheme.colorScheme.outlineVariant,
        ),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(if (canExpand) Modifier.clickable(onClick = onToggleOpen) else Modifier)
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                SwatchCircle(
                    colorArgb = colorArgb,
                    insideText = insideText,
                    size = 30.dp,
                )
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (!subtitle.isNullOrBlank()) {
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Text(
                        text = spreadText,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = RatingAverages.formatAverage(average),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.ExtraBold,
                    color = MaterialTheme.colorScheme.primary,
                )
                if (canExpand) {
                    Spacer(modifier = Modifier.width(2.dp))
                    Icon(
                        imageVector = if (isOpen) {
                            Icons.Default.KeyboardArrowDown
                        } else {
                            Icons.AutoMirrored.Filled.KeyboardArrowRight
                        },
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }

            AnimatedVisibility(visible = isOpen && canExpand) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 12.dp, end = 12.dp, bottom = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (isMultiRater) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            RaterSelectorChip(
                                text = "Group Avg \u00b7 ${RatingAverages.formatAverage(average)}",
                                selected = activeSource == ComparisonDetailSource.GroupAverage,
                                onClick = { onSelectSource(ComparisonDetailSource.GroupAverage) },
                            )
                            raterOrder.forEach { (raterId, raterName) ->
                                val r = entries.firstOrNull { it.raterId == raterId }
                                val displayName = if (raterId == myId) {
                                    raterName.ifBlank { "You" }
                                } else {
                                    raterName.ifBlank { "Guest" }
                                }
                                val source = ComparisonDetailSource.Rater(raterId)
                                RaterSelectorChip(
                                    text = "$displayName \u00b7 ${r?.overall?.toString() ?: "-"}",
                                    selected = activeSource == source,
                                    onClick = { onSelectSource(source) },
                                )
                            }
                        }
                    }

                    when (activeSource) {
                        ComparisonDetailSource.GroupAverage -> {
                            AttributeMiniGrid(
                                values = listOf(
                                    "Dry" to RatingAverages.formatAverage(RatingAverages.averageField(entries, RatingField.DRY_AROMA)),
                                    "Aroma" to RatingAverages.formatAverage(RatingAverages.averageField(entries, RatingField.AROMA)),
                                    "Flavor" to RatingAverages.formatAverage(RatingAverages.averageField(entries, RatingField.FLAVOR)),
                                    "Body" to RatingAverages.formatAverage(RatingAverages.averageField(entries, RatingField.MOUTHFEEL)),
                                    "After." to RatingAverages.formatAverage(RatingAverages.averageField(entries, RatingField.AFTERTASTE)),
                                    "Acidity" to RatingAverages.formatAverage(RatingAverages.averageField(entries, RatingField.ACIDITY)),
                                    "Sweet." to RatingAverages.formatAverage(RatingAverages.averageField(entries, RatingField.SWEETNESS)),
                                ),
                                overallValue = RatingAverages.formatAverage(average),
                            )
                            val consensus = remember(entries) {
                                RatingAverages.aggregateDescriptorsByField(entries)
                            }
                            if (consensus.isNotEmpty()) {
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    DescriptorSummarySection(
                                        byField = consensus,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                    )
                                }
                            }
                        }

                        is ComparisonDetailSource.Rater -> {
                            val rating = entries.firstOrNull { it.raterId == activeSource.raterId }
                            if (rating == null || !rating.isRated) {
                                Text(
                                    "No ratings from this taster for this cup.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            } else {
                                AttributeMiniGrid(
                                    values = listOf(
                                        "Dry" to (rating.scoreFor(RatingField.DRY_AROMA)?.toString() ?: "-"),
                                        "Aroma" to (rating.scoreFor(RatingField.AROMA)?.toString() ?: "-"),
                                        "Flavor" to (rating.scoreFor(RatingField.FLAVOR)?.toString() ?: "-"),
                                        "Body" to (rating.scoreFor(RatingField.MOUTHFEEL)?.toString() ?: "-"),
                                        "After." to (rating.scoreFor(RatingField.AFTERTASTE)?.toString() ?: "-"),
                                        "Acidity" to (rating.scoreFor(RatingField.ACIDITY)?.toString() ?: "-"),
                                        "Sweet." to (rating.scoreFor(RatingField.SWEETNESS)?.toString() ?: "-"),
                                    ),
                                    overallValue = rating.overall?.toString() ?: "-",
                                )
                                val descriptors = remember(rating) {
                                    RatingAverages.descriptorsByField(rating)
                                }
                                if (descriptors.isNotEmpty()) {
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                                        modifier = Modifier.fillMaxWidth(),
                                    ) {
                                        DescriptorSummarySection(
                                            byField = descriptors,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RaterSelectorChip(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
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
            text = text,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
        )
    }
}

@Composable
internal fun AttributeMiniGrid(
    values: List<Pair<String, String>>,
    overallValue: String,
) {
    val row1 = values.take(4)
    val row2 = values.drop(4).take(3)

    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            row1.forEach { (label, score) ->
                MiniScoreCell(
                    label = label,
                    value = score,
                    highlighted = false,
                    modifier = Modifier.weight(1f),
                )
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            row2.forEach { (label, score) ->
                MiniScoreCell(
                    label = label,
                    value = score,
                    highlighted = false,
                    modifier = Modifier.weight(1f),
                )
            }
            MiniScoreCell(
                label = "Overall",
                value = overallValue,
                highlighted = true,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun MiniScoreCell(
    label: String,
    value: String,
    highlighted: Boolean,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = RoundedCornerShape(9.dp),
        color = if (highlighted) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainer
        },
        contentColor = if (highlighted) {
            MaterialTheme.colorScheme.onPrimaryContainer
        } else {
            MaterialTheme.colorScheme.onSurface
        },
        modifier = modifier,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp, vertical = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = if (highlighted) {
                    MaterialTheme.colorScheme.onPrimaryContainer
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

package app.cupnlog.ui.components

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.cupnlog.data.CoffeeEntry
import app.cupnlog.data.CupRating
import app.cupnlog.data.RatingAverages
import app.cupnlog.data.RatingField
import app.cupnlog.data.isRated
import app.cupnlog.data.scoreFor

private sealed interface ComparisonDetailSource {
    data object GroupAverage : ComparisonDetailSource
    data class Rater(val raterId: String) : ComparisonDetailSource
}

/**
 * Rater-aware comparison for a done session's detail screen. Per cup: a bold
 * average of the manual Overall scores and one box per rater with its score
 * (or a quiet dash).
 *
 * Tapping the cup header, the Average box, or any rater box unfolds that
 * breakdown:
 *  - Average: per-attribute group averages across raters + dry aroma average +
 *    every participant's shared tasting notes attributed by name.
 *  - Any rater: that taster's individual attribute scores, dry aroma, and notes.
 *
 * Blind sessions that have not been revealed pass [cupLabel] / [cupColor] that
 * render positions only ("Cup N", a neutral swatch); never a name, label or
 * colour from the plan. Revealed (and non-blind) rows use the default identity.
 */
@Composable
fun ComparisonCard(
    coffees: List<CoffeeEntry>,
    ratingsByCup: Map<Int, List<CupRating>>,
    /** (raterId, displayName) in a stable order. */
    raterOrder: List<Pair<String, String>>,
    myId: String,
    title: String = "Group comparison",
    cupLabel: ((Int) -> String)? = null,
    cupColor: ((Int) -> Long)? = null,
) {
    OutlinedCard(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
            Text(
                title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )
            if (raterOrder.size > 1) {
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    "Tap Average or any taster to inspect attributes and notes.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(modifier = Modifier.height(12.dp))
            coffees.forEachIndexed { index, coffee ->
                CupComparisonRow(
                    label = cupLabel?.invoke(index) ?: coffee.displayName,
                    colorArgb = cupColor?.invoke(index) ?: coffee.colorArgb,
                    insideText = cupLabel?.let { "" } ?: coffee.displayLabel,
                    entries = ratingsByCup[index].orEmpty(),
                    raterOrder = raterOrder,
                    myId = myId,
                )
                if (index != coffees.size - 1) {
                    Spacer(modifier = Modifier.height(16.dp))
                }
            }
        }
    }
}

@Composable
private fun CupComparisonRow(
    label: String,
    colorArgb: Long,
    insideText: String,
    entries: List<CupRating>,
    raterOrder: List<Pair<String, String>>,
    myId: String,
) {
    val average = RatingAverages.averageOverall(entries)
    val canExpand = entries.any { it.isRated }
    val isMultiRater = raterOrder.size > 1
    var selectedSource by remember { mutableStateOf<ComparisonDetailSource?>(null) }
    val expanded = selectedSource != null

    fun toggleDefault() {
        if (!canExpand) return
        selectedSource = if (expanded) {
            null
        } else if (isMultiRater) {
            ComparisonDetailSource.GroupAverage
        } else {
            val soleId = raterOrder.firstOrNull()?.first ?: entries.firstOrNull()?.raterId ?: myId
            ComparisonDetailSource.Rater(soleId)
        }
    }

    fun toggleSource(source: ComparisonDetailSource) {
        if (!canExpand) return
        selectedSource = if (selectedSource == source) null else source
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .animateContentSize(),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .then(if (canExpand) Modifier.clickable { toggleDefault() } else Modifier),
        ) {
            SwatchCircle(
                colorArgb = colorArgb,
                insideText = insideText,
                size = 40.dp,
            )
            Spacer(modifier = Modifier.width(12.dp))
            Text(
                label,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f),
            )
            if (canExpand) {
                Spacer(modifier = Modifier.width(4.dp))
                Icon(
                    imageVector = if (expanded) {
                        Icons.Default.KeyboardArrowDown
                    } else {
                        Icons.AutoMirrored.Filled.KeyboardArrowRight
                    },
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
        // Average first, then one overall box per rater (scrollable if many).
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            val averageSelected = selectedSource == ComparisonDetailSource.GroupAverage
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                border = if (averageSelected) {
                    BorderStroke(2.dp, MaterialTheme.colorScheme.primary)
                } else {
                    null
                },
                modifier = Modifier
                    .width(72.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .then(
                        if (canExpand) {
                            Modifier.clickable {
                                if (isMultiRater) {
                                    toggleSource(ComparisonDetailSource.GroupAverage)
                                } else {
                                    toggleDefault()
                                }
                            }
                        } else {
                            Modifier
                        }
                    ),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        RatingAverages.formatAverage(average),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                    )
                    Text("Average", style = MaterialTheme.typography.labelSmall)
                }
            }
            raterOrder.forEach { (raterId, raterName) ->
                val rating = entries.firstOrNull { it.raterId == raterId }
                val source = ComparisonDetailSource.Rater(raterId)
                OverallBox(
                    name = raterName.ifBlank { "Rater" },
                    score = rating?.overall,
                    isMine = raterId == myId,
                    selected = selectedSource == source,
                    onClick = if (canExpand) {
                        { toggleSource(source) }
                    } else {
                        null
                    },
                )
            }
        }
        when (val source = selectedSource) {
            ComparisonDetailSource.GroupAverage -> {
                Spacer(modifier = Modifier.height(10.dp))
                GroupAverageBreakdown(
                    entries = entries,
                    raterOrder = raterOrder,
                    myId = myId,
                )
            }
            is ComparisonDetailSource.Rater -> {
                val raterName = raterOrder
                    .firstOrNull { it.first == source.raterId }
                    ?.second
                    ?.ifBlank { "Rater" }
                    ?: "Rater"
                val rating = entries.firstOrNull { it.raterId == source.raterId }
                Spacer(modifier = Modifier.height(10.dp))
                RaterBreakdown(
                    header = if (source.raterId == myId) "Your ratings" else "$raterName's ratings",
                    rating = rating,
                )
            }
            null -> {
                if (!canExpand) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        "No rating",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun GroupAverageBreakdown(
    entries: List<CupRating>,
    raterOrder: List<Pair<String, String>>,
    myId: String,
) {
    val brewedFields = RatingField.entries.filter {
        it != RatingField.OVERALL && it != RatingField.DRY_AROMA
    }
    Text(
        "Group average",
        style = MaterialTheme.typography.labelMedium,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Spacer(modifier = Modifier.height(6.dp))
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        brewedFields.forEach { field ->
            val avg = RatingAverages.averageField(entries, field)
            MiniChip(
                label = field.label,
                scoreText = RatingAverages.formatAverage(avg),
                compactValue = avg != null,
                modifier = Modifier.weight(1f),
            )
        }
    }
    val dryAvg = RatingAverages.averageField(entries, RatingField.DRY_AROMA)
    Spacer(modifier = Modifier.height(6.dp))
    Text(
        "Dry aroma avg: " + (dryAvg?.let { "${RatingAverages.formatAverage(it)} / 10" } ?: "not rated"),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    val notesByRater = raterOrder.mapNotNull { (raterId, raterName) ->
        val note = entries.firstOrNull { it.raterId == raterId }?.notes?.trim().orEmpty()
        if (note.isBlank()) null
        else {
            val display = if (raterId == myId) {
                raterName.ifBlank { "You" }
            } else {
                raterName.ifBlank { "Rater" }
            }
            display to note
        }
    }
    if (notesByRater.isNotEmpty()) {
        Spacer(modifier = Modifier.height(8.dp))
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            notesByRater.forEach { (author, note) ->
                Text(
                    buildAnnotatedString {
                        withStyle(SpanStyle(fontWeight = FontWeight.SemiBold)) {
                            append("$author: ")
                        }
                        append(note)
                    },
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }
    }
}

@Composable
private fun RaterBreakdown(
    header: String,
    rating: CupRating?,
) {
    val brewedFields = RatingField.entries.filter {
        it != RatingField.OVERALL && it != RatingField.DRY_AROMA
    }
    Text(
        header,
        style = MaterialTheme.typography.labelMedium,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Spacer(modifier = Modifier.height(6.dp))
    if (rating == null || !rating.isRated) {
        Text(
            "No ratings from this taster for this cup.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        return
    }
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        brewedFields.forEach { field ->
            MiniChip(
                label = field.label,
                scoreText = rating.scoreFor(field)?.toString() ?: "-",
                compactValue = false,
                modifier = Modifier.weight(1f),
            )
        }
    }
    Spacer(modifier = Modifier.height(6.dp))
    Text(
        "Dry aroma: " + (rating.dryAroma?.let { "$it / 10" } ?: "not rated"),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    if (rating.notes.isNotBlank()) {
        Spacer(modifier = Modifier.height(6.dp))
        Text(rating.notes, style = MaterialTheme.typography.bodySmall)
    }
}

/** One rater's Overall box (score or a quiet dash) with the rater's name. */
@Composable
private fun OverallBox(
    name: String,
    score: Int?,
    isMine: Boolean,
    selected: Boolean,
    onClick: (() -> Unit)?,
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = if (isMine) {
            MaterialTheme.colorScheme.secondaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceVariant
        },
        contentColor = if (isMine) {
            MaterialTheme.colorScheme.onSecondaryContainer
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant
        },
        border = if (selected) {
            BorderStroke(2.dp, MaterialTheme.colorScheme.primary)
        } else {
            null
        },
        modifier = Modifier
            .width(64.dp)
            .clip(RoundedCornerShape(10.dp))
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp, vertical = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                score?.toString() ?: "-",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
            )
            Text(
                name,
                style = MaterialTheme.typography.labelSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** One attribute chip: the score or formatted average with its label underneath. */
@Composable
private fun MiniChip(
    label: String,
    scoreText: String,
    compactValue: Boolean,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier.aspectRatio(1f),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 2.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Text(
                scoreText,
                fontSize = if (compactValue) 12.sp else 16.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
            )
            Text(
                label,
                fontSize = 9.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

package app.cupnlog.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

/**
 * Discrete 1–10 score selector designed for one-handed cupping entry.
 *
 * Unlike a slider sitting visually at 5 when unrated, every pill stays neutral
 * until a score is chosen, tapping any number sets it directly (including 5),
 * and tapping the currently selected number clears the score back to null.
 */
@Composable
fun ScorePickerBar(
    value: Int?,
    onValueChange: (Int?) -> Unit,
    labelForAccessibility: String,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        for (score in 1..10) {
            val isSelected = value == score
            val isFilled = value != null && score < value
            val isSpecialtyZone = score >= 6
            val containerColor = when {
                isSelected -> MaterialTheme.colorScheme.primary
                isFilled -> MaterialTheme.colorScheme.primaryContainer
                isSpecialtyZone -> MaterialTheme.colorScheme.primary.copy(alpha = 0.09f)
                else -> MaterialTheme.colorScheme.surfaceContainer
            }
            val contentColor = when {
                isSelected -> MaterialTheme.colorScheme.onPrimary
                isFilled -> MaterialTheme.colorScheme.onPrimaryContainer
                isSpecialtyZone -> MaterialTheme.colorScheme.onSurface
                else -> MaterialTheme.colorScheme.onSurfaceVariant
            }
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = containerColor,
                contentColor = contentColor,
                modifier = Modifier
                    .weight(1f)
                    .height(38.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .semantics {
                        role = Role.Button
                        selected = isSelected
                        contentDescription = "$labelForAccessibility, $score out of 10"
                        stateDescription = if (isSelected) "Selected, tap to clear" else "Not selected"
                    }
                    .clickable {
                        onValueChange(if (isSelected) null else score)
                    },
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        text = "$score",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

/**
 * Top 2-segment switcher shared between the live timeline/summary screen and
 * the Ratings screen so tasters can jump between timing and scoring with one tap.
 */
@Composable
fun LiveSessionModeSwitcher(
    isRatingTab: Boolean,
    finished: Boolean,
    onSelectTimeline: () -> Unit,
    onSelectRate: () -> Unit,
    modifier: Modifier = Modifier,
    timelineLabel: String = "Timeline",
) {
    val leftLabel = if (finished) "Summary" else timelineLabel

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        modifier = modifier
            .fillMaxWidth()
            .height(44.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            SegmentTab(
                label = leftLabel,
                selected = !isRatingTab,
                onClick = onSelectTimeline,
                modifier = Modifier.weight(1f),
            )
            SegmentTab(
                label = "Scorecard",
                selected = isRatingTab,
                onClick = onSelectRate,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun SegmentTab(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = RoundedCornerShape(9.dp),
        color = if (selected) MaterialTheme.colorScheme.primary else Color.Transparent,
        contentColor = if (selected) {
            MaterialTheme.colorScheme.onPrimary
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant
        },
        modifier = modifier
            .fillMaxHeight()
            .clip(RoundedCornerShape(9.dp))
            .semantics {
                role = Role.Tab
                this.selected = selected
            }
            .clickable(enabled = !selected, onClick = onClick),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                maxLines = 1,
            )
        }
    }
}

package app.cupnlog.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import app.cupnlog.data.DescriptorConsensus
import app.cupnlog.data.FlavorFamily
import app.cupnlog.data.FlavorSearchMatch
import app.cupnlog.data.QualityOption
import app.cupnlog.data.RatingField
import app.cupnlog.data.SensoryLexicon
import app.cupnlog.ui.platformDialogProperties
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.sin

/**
 * Compact pill displaying one resolved SCA/WCR descriptor.
 * Flavour Wheel descriptors carry a subtle tint and dot from their official
 * SCA family colour; fixed-vocabulary descriptors use secondaryContainer.
 */
@Composable
fun DescriptorTagPill(
    descriptorId: String,
    modifier: Modifier = Modifier,
    count: Int? = null,
    onRemove: (() -> Unit)? = null,
    onClick: (() -> Unit)? = null,
) {
    val info = SensoryLexicon.descriptorById(descriptorId) ?: return
    val wheelColor = info.colorArgb?.let(::Color)
    val bgColor = wheelColor?.copy(alpha = 0.14f) ?: MaterialTheme.colorScheme.secondaryContainer
    val contentColor = if (wheelColor != null) {
        MaterialTheme.colorScheme.onSurface
    } else {
        MaterialTheme.colorScheme.onSecondaryContainer
    }
    val border = wheelColor?.let { BorderStroke(1.dp, it.copy(alpha = 0.45f)) }

    val clickHandler = onRemove ?: onClick
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = bgColor,
        contentColor = contentColor,
        border = border,
        modifier = modifier
            .clip(RoundedCornerShape(999.dp))
            .then(if (clickHandler != null) Modifier.clickable(onClick = clickHandler) else Modifier),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (wheelColor != null) {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(wheelColor),
                )
                Spacer(modifier = Modifier.width(5.dp))
            }
            Text(
                text = if (count != null && count > 1) "${info.label} \u00d7$count" else info.label,
                style = MaterialTheme.typography.labelMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (onRemove != null) {
                Spacer(modifier = Modifier.width(4.dp))
                Icon(
                    imageVector = Icons.Default.Close,
                    contentDescription = "Remove ${info.label}",
                    modifier = Modifier.size(13.dp),
                )
            }
        }
    }
}

/**
 * Read-only grouped display of quality descriptors for a cup.
 * Each non-empty attribute renders a header followed by tinted pills;
 * counts > 1 display a consensus badge (e.g. `Blueberry ×3`).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DescriptorSummarySection(
    byField: List<Pair<RatingField, List<DescriptorConsensus>>>,
    modifier: Modifier = Modifier,
) {
    if (byField.isEmpty()) return
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        byField.forEach { (field, items) ->
            Column(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = field.label,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(modifier = Modifier.height(3.dp))
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    verticalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    items.forEach { item ->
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

/**
 * Compact wrap row of selected descriptor pills, optionally followed by a
 * dashed primary prompt chip (e.g. "+ Pick Flavour Wheel").
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DescriptorChipRow(
    selectedIds: List<String>,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onActionClick: (() -> Unit)? = null,
    onRemove: ((String) -> Unit)? = null,
) {
    val validIds = selectedIds.filter { SensoryLexicon.descriptorById(it) != null }
    if (validIds.isEmpty() && (actionLabel == null || onActionClick == null)) return

    val primaryColor = MaterialTheme.colorScheme.primary
    val promptBg = MaterialTheme.colorScheme.surfaceContainerLowest

    FlowRow(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        validIds.forEach { id ->
            DescriptorTagPill(
                descriptorId = id,
                onRemove = onRemove?.let { cb -> { cb(id) } },
                onClick = if (onRemove == null) onActionClick else null,
            )
        }
        if (actionLabel != null && onActionClick != null) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .background(promptBg)
                    .drawBehind {
                        drawRoundRect(
                            color = primaryColor,
                            cornerRadius = CornerRadius(size.height / 2f, size.height / 2f),
                            style = Stroke(
                                width = 1.dp.toPx(),
                                pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 6f), 0f),
                            ),
                        )
                    }
                    .clickable(onClick = onActionClick)
                    .padding(horizontal = 10.dp, vertical = 5.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.Add,
                        contentDescription = null,
                        tint = primaryColor,
                        modifier = Modifier.size(13.dp),
                    )
                    Spacer(modifier = Modifier.width(3.dp))
                    Text(
                        text = actionLabel,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = primaryColor,
                    )
                }
            }
        }
    }
}

/**
 * Full-screen SCA / WCR Coffee Taster's Flavour Wheel picker used for
 * Dry Aroma, Brewed Aroma, and Flavor. Renders a radial 180-degree half-wheel
 * sunburst above the active family's subcategories and notes on one sheet.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun FlavorWheelPickerDialog(
    field: RatingField,
    cupTitle: String,
    selectedIds: List<String>,
    onToggle: (String) -> Unit,
    onClear: () -> Unit,
    onDismiss: () -> Unit,
    @Suppress("UNUSED_PARAMETER")
    showScaTerms: Boolean = false,
) {
    val families = SensoryLexicon.flavorWheelFamilies
    val initialFamilyId = remember {
        selectedIds.firstNotNullOfOrNull { SensoryLexicon.descriptorById(it)?.familyId }
            ?: families.first().id
    }
    var query by remember { mutableStateOf("") }
    var activeFamilyId by remember { mutableStateOf(initialFamilyId) }
    val activeFamily = remember(activeFamilyId) {
        families.firstOrNull { it.id == activeFamilyId } ?: families.first()
    }
    val selectedSet = remember(selectedIds) { selectedIds.toSet() }
    val atCap = selectedIds.size >= SensoryLexicon.MAX_DESCRIPTORS_PER_FIELD

    val countsByFamily = remember(selectedSet) {
        val counts = HashMap<String, Int>()
        for (id in selectedSet) {
            val famId = SensoryLexicon.descriptorById(id)?.familyId ?: continue
            counts[famId] = (counts[famId] ?: 0) + 1
        }
        counts
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = platformDialogProperties(),
    ) {
        Scaffold(
            modifier = Modifier.imePadding(),
            topBar = {
                TopAppBar(
                    title = {
                        Text(
                            "${field.label} \u00b7 $cupTitle",
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    },
                    navigationIcon = {
                        IconButton(onClick = onDismiss) {
                            Icon(Icons.Default.Close, contentDescription = "Close")
                        }
                    },
                )
            },
            bottomBar = {
                Surface(color = MaterialTheme.colorScheme.surfaceContainerLow) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .navigationBarsPadding()
                                .padding(horizontal = 20.dp, vertical = 10.dp),
                        ) {
                            AnimatedVisibility(visible = selectedIds.isNotEmpty()) {
                                Column(modifier = Modifier.padding(bottom = 10.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text(
                                            "Selected (${selectedIds.size}/${SensoryLexicon.MAX_DESCRIPTORS_PER_FIELD})",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.weight(1f),
                                        )
                                        TextButton(
                                            onClick = onClear,
                                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                                            modifier = Modifier.height(30.dp),
                                        ) {
                                            Text("Clear")
                                        }
                                    }
                                    Spacer(modifier = Modifier.height(4.dp))
                                    FlowRow(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(max = 88.dp)
                                            .verticalScroll(rememberScrollState()),
                                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                                        verticalArrangement = Arrangement.spacedBy(5.dp),
                                    ) {
                                        selectedIds.forEach { id ->
                                            DescriptorTagPill(
                                                descriptorId = id,
                                                onRemove = { onToggle(id) },
                                            )
                                        }
                                    }
                                    if (atCap) {
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Text(
                                            "Maximum ${SensoryLexicon.MAX_DESCRIPTORS_PER_FIELD} descriptors per attribute.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                            }
                            Button(
                                onClick = onDismiss,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp),
                            ) {
                                Text(
                                    "Done (${selectedIds.size}/${SensoryLexicon.MAX_DESCRIPTORS_PER_FIELD})",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                        }
                    }
                }
            },
        ) { innerPadding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .padding(horizontal = 16.dp),
            ) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = {
                        Text(
                            "Search flavours",
                            style = MaterialTheme.typography.bodyMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    trailingIcon = {
                        if (query.isNotEmpty()) {
                            IconButton(onClick = { query = "" }) {
                                Icon(Icons.Default.Close, contentDescription = "Clear search")
                            }
                        }
                    },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )

                Spacer(modifier = Modifier.height(8.dp))

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(bottom = 12.dp),
                ) {
                    if (query.isNotBlank()) {
                        val matches = remember(query) {
                            SensoryLexicon.searchFlavorWheel(query)
                        }
                        if (matches.isEmpty()) {
                            Text(
                                "No matching flavours.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(vertical = 16.dp),
                            )
                        } else {
                            matches.forEach { match ->
                                FlavorSearchRow(
                                    match = match,
                                    selected = match.id in selectedSet,
                                    enabled = match.id in selectedSet || !atCap,
                                    onClick = { onToggle(match.id) },
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                            }
                        }
                    } else {
                        HalfWheelSunburstCard(
                            families = families,
                            activeFamily = activeFamily,
                            countsByFamily = countsByFamily,
                            onSelectFamily = { activeFamilyId = it.id },
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        FlavorFamilyDetail(
                            family = activeFamily,
                            selectedIds = selectedSet,
                            atCap = atCap,
                            onToggle = onToggle,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun HalfWheelSunburstCard(
    families: List<FlavorFamily>,
    activeFamily: FlavorFamily,
    countsByFamily: Map<String, Int>,
    onSelectFamily: (FlavorFamily) -> Unit,
) {
    val cardBg = MaterialTheme.colorScheme.surfaceContainerLowest
    val activeColor = Color(activeFamily.colorArgb)
    val textMeasurer = rememberTextMeasurer()

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = cardBg,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                "Tap a flavour wheel wedge to browse",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(modifier = Modifier.height(4.dp))
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(158.dp)
                    .pointerInput(families) {
                        detectTapGestures { offset ->
                            val cx = size.width / 2f
                            val cy = size.height - 10.dp.toPx()
                            val outerR = min(cx - 8.dp.toPx(), cy - 10.dp.toPx())
                            val innerR = outerR * 0.40f
                            val dx = offset.x - cx
                            val dy = offset.y - cy
                            val dist = hypot(dx, dy)
                            if (dy <= 14.dp.toPx() && dist >= innerR * 0.65f && dist <= outerR * 1.18f) {
                                var deg = atan2(dy.toDouble(), dx.toDouble()) * 180.0 / PI
                                if (deg < 0.0) deg += 360.0
                                if (deg < 90.0) deg = 360.0
                                if (deg < 180.0) deg = 180.0
                                val idx = ((deg - 180.0) / (180.0 / families.size))
                                    .toInt()
                                    .coerceIn(0, families.lastIndex)
                                onSelectFamily(families[idx])
                            }
                        }
                    },
            ) {
                val cx = size.width / 2f
                val cy = size.height - 10.dp.toPx()
                val baseOuterR = min(cx - 10.dp.toPx(), cy - 12.dp.toPx())
                val baseInnerR = baseOuterR * 0.42f
                val stepAngle = 180f / families.size
                val gap = 1.4f

                families.forEachIndexed { index, family ->
                    val isSelected = family.id == activeFamily.id
                    val rOut = if (isSelected) baseOuterR + 6.dp.toPx() else baseOuterR
                    val rIn = if (isSelected) baseInnerR - 4.dp.toPx() else baseInnerR
                    val startDeg = 180f + index * stepAngle + gap / 2f
                    val sweepDeg = stepAngle - gap

                    val path = Path().apply {
                        val outerRect = Rect(cx - rOut, cy - rOut, cx + rOut, cy + rOut)
                        val innerRect = Rect(cx - rIn, cy - rIn, cx + rIn, cy + rIn)
                        arcTo(outerRect, startDeg, sweepDeg, forceMoveTo = true)
                        arcTo(innerRect, startDeg + sweepDeg, -sweepDeg, forceMoveTo = false)
                        close()
                    }
                    val fillColor = Color(family.colorArgb).copy(alpha = if (isSelected) 1f else 0.74f)
                    drawPath(path = path, color = fillColor)
                    drawPath(path = path, color = cardBg, style = Stroke(width = 1.5.dp.toPx()))

                    val midRad = ((startDeg + sweepDeg / 2f) * PI / 180.0)
                    val labelR = (rIn + rOut) * 0.52f
                    val lx = cx + (labelR * cos(midRad)).toFloat()
                    val ly = cy + (labelR * sin(midRad)).toFloat()
                    val emojiLayout = textMeasurer.measure(
                        text = family.emoji,
                        style = TextStyle(fontSize = if (isSelected) 15.sp else 13.sp),
                    )
                    drawText(
                        textLayoutResult = emojiLayout,
                        topLeft = Offset(
                            lx - emojiLayout.size.width / 2f,
                            ly - emojiLayout.size.height / 2f,
                        ),
                    )
                }

                // Center cutout showing the selected family emoji and name.
                drawCircle(
                    color = cardBg,
                    radius = baseInnerR - 6.dp.toPx(),
                    center = Offset(cx, cy),
                )
                val centerEmoji = textMeasurer.measure(
                    text = activeFamily.emoji,
                    style = TextStyle(fontSize = 18.sp),
                )
                drawText(
                    textLayoutResult = centerEmoji,
                    topLeft = Offset(
                        cx - centerEmoji.size.width / 2f,
                        cy - centerEmoji.size.height - 16.dp.toPx(),
                    ),
                )
                val centerLabel = textMeasurer.measure(
                    text = activeFamily.label,
                    style = TextStyle(
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = activeColor,
                    ),
                    maxLines = 1,
                )
                drawText(
                    textLayoutResult = centerLabel,
                    topLeft = Offset(
                        cx - centerLabel.size.width / 2f,
                        cy - centerLabel.size.height - 1.dp.toPx(),
                    ),
                )
            }

            Spacer(modifier = Modifier.height(6.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                families.forEach { family ->
                    val isSelected = family.id == activeFamily.id
                    val count = countsByFamily[family.id] ?: 0
                    val wheelColor = Color(family.colorArgb)
                    Surface(
                        onClick = { onSelectFamily(family) },
                        shape = CircleShape,
                        color = if (isSelected) wheelColor else MaterialTheme.colorScheme.surfaceContainer,
                        contentColor = if (isSelected) {
                            if (wheelColor.luminance() > 0.55f) Color(0xFF231917) else Color.White
                        } else {
                            MaterialTheme.colorScheme.onSurface
                        },
                        border = BorderStroke(
                            width = 1.dp,
                            color = if (isSelected) wheelColor else wheelColor.copy(alpha = 0.45f),
                        ),
                    ) {
                        Text(
                            text = buildString {
                                append(family.emoji).append(' ').append(family.label)
                                if (count > 0) append(" ($count)")
                            },
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                            maxLines = 1,
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FlavorFamilyDetail(
    family: FlavorFamily,
    selectedIds: Set<String>,
    atCap: Boolean,
    onToggle: (String) -> Unit,
) {
    val wheelColor = Color(family.colorArgb)

    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            family.emoji,
            style = MaterialTheme.typography.titleMedium,
        )
        Spacer(modifier = Modifier.width(6.dp))
        Box(
            modifier = Modifier
                .size(9.dp)
                .clip(CircleShape)
                .background(wheelColor),
        )
        Spacer(modifier = Modifier.width(7.dp))
        Text(
            family.label,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
        )
    }
    Spacer(modifier = Modifier.height(6.dp))

    val leafSubs = family.subcategories.filter { it.notes.isEmpty() }
    val groupedSubs = family.subcategories.filter { it.notes.isNotEmpty() }

    FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        WheelFilterChip(
            label = "${family.label} (general)",
            emoji = family.emoji,
            selected = family.id in selectedIds,
            enabled = family.id in selectedIds || !atCap,
            wheelColor = wheelColor,
            onClick = { onToggle(family.id) },
        )
        leafSubs.forEach { sub ->
            WheelFilterChip(
                label = sub.label,
                emoji = sub.emoji,
                selected = sub.id in selectedIds,
                enabled = sub.id in selectedIds || !atCap,
                wheelColor = wheelColor,
                onClick = { onToggle(sub.id) },
            )
        }
    }

    Spacer(modifier = Modifier.height(10.dp))

    groupedSubs.forEachIndexed { index, sub ->
        val subSelected = sub.id in selectedIds
        val subEnabled = subSelected || !atCap
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            border = BorderStroke(
                width = if (subSelected) 1.5.dp else 1.dp,
                color = if (subSelected) wheelColor else wheelColor.copy(alpha = 0.35f),
            ),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(wheelColor.copy(alpha = 0.14f))
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = sub.emoji,
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = sub.label,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f),
                    )
                    val onWheelColor = if (wheelColor.luminance() > 0.55f) {
                        Color(0xFF231917)
                    } else {
                        Color.White
                    }
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = if (subSelected) wheelColor else MaterialTheme.colorScheme.surfaceContainerLowest,
                        contentColor = if (subSelected) onWheelColor else MaterialTheme.colorScheme.onSurface,
                        border = BorderStroke(
                            width = 1.dp,
                            color = if (subSelected) wheelColor else wheelColor.copy(alpha = 0.55f),
                        ),
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .clickable(enabled = subEnabled) { onToggle(sub.id) },
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            if (subSelected) {
                                Icon(
                                    imageVector = Icons.Default.Check,
                                    contentDescription = null,
                                    modifier = Modifier.size(14.dp),
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                            }
                            Text(
                                text = "General",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }
                }
                HorizontalDivider(color = wheelColor.copy(alpha = 0.22f))
                FlowRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    sub.notes.forEach { note ->
                        WheelFilterChip(
                            label = note.label,
                            selected = note.id in selectedIds,
                            enabled = note.id in selectedIds || !atCap,
                            wheelColor = wheelColor,
                            onClick = { onToggle(note.id) },
                        )
                    }
                }
            }
        }
        if (index != groupedSubs.lastIndex) {
            Spacer(modifier = Modifier.height(10.dp))
        }
    }
}

@Composable
private fun WheelFilterChip(
    label: String,
    selected: Boolean,
    enabled: Boolean,
    wheelColor: Color,
    onClick: () -> Unit,
    emoji: String? = null,
) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        enabled = enabled,
        label = {
            Text(
                if (emoji != null) "$emoji $label" else label,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            )
        },
        leadingIcon = if (selected) {
            {
                Icon(
                    imageVector = Icons.Default.Check,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                )
            }
        } else {
            null
        },
        colors = FilterChipDefaults.filterChipColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
            labelColor = MaterialTheme.colorScheme.onSurface,
            selectedContainerColor = wheelColor.copy(alpha = 0.24f),
            selectedLabelColor = MaterialTheme.colorScheme.onSurface,
            selectedLeadingIconColor = wheelColor,
        ),
        border = FilterChipDefaults.filterChipBorder(
            enabled = enabled,
            selected = selected,
            borderColor = MaterialTheme.colorScheme.outlineVariant,
            selectedBorderColor = wheelColor,
            selectedBorderWidth = 1.5.dp,
        ),
    )
}

@Composable
private fun FlavorSearchRow(
    match: FlavorSearchMatch,
    selected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val wheelColor = Color(match.colorArgb)
    val breadcrumb = when (match.tier) {
        1 -> "Family"
        2 -> match.familyLabel
        else -> "${match.familyLabel} \u203a ${match.subcategoryLabel.orEmpty()}"
    }
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = if (selected) wheelColor.copy(alpha = 0.20f) else Color.Transparent,
        border = BorderStroke(
            width = if (selected) 1.5.dp else 1.dp,
            color = if (selected) wheelColor else MaterialTheme.colorScheme.outlineVariant,
        ),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .clickable(enabled = enabled, onClick = onClick),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (match.emoji != null) {
                Text(
                    text = match.emoji,
                    style = MaterialTheme.typography.titleMedium,
                )
                Spacer(modifier = Modifier.width(8.dp))
            }
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(wheelColor),
            )
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    match.label,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    breadcrumb,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (selected) {
                Icon(
                    imageVector = Icons.Default.Check,
                    contentDescription = "Selected",
                    tint = wheelColor,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}

/**
 * Inline quality descriptor selector for the four fixed-vocabulary attributes:
 * Body, Aftertaste, Acidity, and Sweetness. Already-selected `scaOnly` chips
 * stay visible even when detailed SCA wording is turned off.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AttributeQualityPicker(
    field: RatingField,
    selectedIds: List<String>,
    onToggle: (String) -> Unit,
    modifier: Modifier = Modifier,
    showScaTerms: Boolean = false,
) {
    val selectedSet = remember(selectedIds) { selectedIds.toSet() }
    val atCap = selectedIds.size >= SensoryLexicon.MAX_DESCRIPTORS_PER_FIELD

    Column(modifier = modifier.fillMaxWidth()) {
        when (field) {
            RatingField.MOUTHFEEL -> {
                val topOptions = SensoryLexicon.mouthfeelOptions.filter {
                    showScaTerms || !it.scaOnly || it.id in selectedSet
                }
                QualityOptionFlow(
                    options = topOptions,
                    selectedSet = selectedSet,
                    atCap = atCap,
                    onToggle = onToggle,
                )
                topOptions.forEach { parent ->
                    val visibleSubs = parent.subOptions.filter {
                        showScaTerms || !it.scaOnly || it.id in selectedSet
                    }
                    if (visibleSubs.isNotEmpty()) {
                        val expanded = parent.id in selectedSet ||
                            visibleSubs.any { it.id in selectedSet }
                        AnimatedVisibility(visible = expanded) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 12.dp, top = 6.dp),
                            ) {
                                Text(
                                    "${parent.label} texture (optional)",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                QualityOptionFlow(
                                    options = visibleSubs,
                                    selectedSet = selectedSet,
                                    atCap = atCap,
                                    onToggle = onToggle,
                                )
                            }
                        }
                    }
                }
            }

            RatingField.AFTERTASTE -> {
                QualityOptionFlow(
                    options = SensoryLexicon.aftertasteOptions.filter {
                        showScaTerms || !it.scaOnly || it.id in selectedSet
                    },
                    selectedSet = selectedSet,
                    atCap = atCap,
                    onToggle = onToggle,
                )
            }

            RatingField.ACIDITY -> {
                val visibleGroups = SensoryLexicon.acidityGroups
                    .mapNotNull { group ->
                        val options = group.options.filter {
                            showScaTerms || !it.scaOnly || it.id in selectedSet
                        }
                        val groupVisible = showScaTerms || !group.scaOnly ||
                            group.options.any { it.id in selectedSet }
                        if (!groupVisible || options.isEmpty()) null else group.copy(options = options)
                    }
                val showGroupHeaders = visibleGroups.size > 1
                visibleGroups.forEachIndexed { index, group ->
                    if (index > 0) Spacer(modifier = Modifier.height(8.dp))
                    if (showGroupHeaders) {
                        Text(
                            group.title,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                    }
                    QualityOptionFlow(
                        options = group.options,
                        selectedSet = selectedSet,
                        atCap = atCap,
                        onToggle = onToggle,
                    )
                }
            }

            RatingField.SWEETNESS -> {
                QualityOptionFlow(
                    options = SensoryLexicon.sweetnessOptions.filter {
                        showScaTerms || !it.scaOnly || it.id in selectedSet
                    },
                    selectedSet = selectedSet,
                    atCap = atCap,
                    onToggle = onToggle,
                )
            }

            else -> Unit
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun QualityOptionFlow(
    options: List<QualityOption>,
    selectedSet: Set<String>,
    atCap: Boolean,
    onToggle: (String) -> Unit,
) {
    val chipColors = FilterChipDefaults.filterChipColors(
        selectedContainerColor = MaterialTheme.colorScheme.primary,
        selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
        selectedLeadingIconColor = MaterialTheme.colorScheme.onPrimary,
    )
    FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        options.forEach { option ->
            val selected = option.id in selectedSet
            FilterChip(
                selected = selected,
                onClick = { onToggle(option.id) },
                enabled = selected || !atCap,
                colors = chipColors,
                label = { Text(option.label) },
                leadingIcon = if (selected) {
                    {
                        Icon(
                            imageVector = Icons.Default.Check,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                } else {
                    null
                },
            )
        }
    }
}

/**
 * Compact modal dialog wrapping [AttributeQualityPicker] for picking Body,
 * Aftertaste, Acidity, or Sweetness descriptors.
 */
@Composable
fun AttributeQualityDialog(
    field: RatingField,
    cupTitle: String,
    selectedIds: List<String>,
    onToggle: (String) -> Unit,
    onClear: () -> Unit,
    onDismiss: () -> Unit,
    showScaTerms: Boolean = false,
) {
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLowest,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(18.dp)
                    .verticalScroll(rememberScrollState()),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        "${field.label} \u00b7 $cupTitle",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        "Selected (${selectedIds.size}/${SensoryLexicon.MAX_DESCRIPTORS_PER_FIELD})",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Spacer(modifier = Modifier.height(10.dp))
                AttributeQualityPicker(
                    field = field,
                    selectedIds = selectedIds,
                    onToggle = onToggle,
                    showScaTerms = showScaTerms,
                )
                Spacer(modifier = Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (selectedIds.isNotEmpty()) {
                        TextButton(onClick = onClear) {
                            Text("Clear")
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                    }
                    Button(onClick = onDismiss) {
                        Text("Done")
                    }
                }
            }
        }
    }
}

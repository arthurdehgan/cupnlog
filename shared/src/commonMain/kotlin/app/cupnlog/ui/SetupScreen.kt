package app.cupnlog.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.cupnlog.data.CoffeeEntry
import app.cupnlog.data.CupColors
import app.cupnlog.data.CuppingDraft
import app.cupnlog.data.CuppingMath
import app.cupnlog.data.invalidLabelIndices
import app.cupnlog.ui.components.SwatchCircle

/**
 * Unified single-screen cupping setup: session name, blind toggle, cup size
 * stepper, water/per-cup metrics, and expandable coffee accordion cards with
 * ACME ceramic glazes.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SetupScreen(vm: CuppingViewModel) {
    val draft by vm.draft.collectAsState()
    val history by vm.history.collectAsState()
    val visibleCoffees = draft.coffees.take(draft.cupCount)
    val invalidLabels = visibleCoffees.invalidLabelIndices()
    var activeIndex by remember { mutableStateOf(0) }
    val clampedActive = activeIndex.coerceIn(0, (draft.cupCount - 1).coerceAtLeast(0))

    val knownCoffeeNames = remember(history) {
        history.asSequence()
            .filter { !it.blind || it.revealedAtMs != null }
            .flatMap { it.plan.coffees.asSequence() }
            .map { it.name.trim() }
            .filter { it.isNotBlank() }
            .distinctBy { it.lowercase() }
            .take(30)
            .toList()
    }

    Scaffold(
        modifier = Modifier.imePadding(),
        topBar = {
            TopAppBar(
                title = { Text("Set up cupping") },
                navigationIcon = {
                    IconButton(onClick = { vm.handleBack() }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    Text(
                        text = "${draft.cupCount} coffee${if (draft.cupCount == 1) "" else "s"}",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(end = 16.dp),
                    )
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
                            .padding(horizontal = 20.dp, vertical = 12.dp),
                    ) {
                        if (invalidLabels.isNotEmpty()) {
                            Text(
                                "Every cup needs a unique short label.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error,
                                modifier = Modifier.padding(bottom = 8.dp),
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            FilledTonalButton(
                                onClick = { vm.saveSetup() },
                                enabled = invalidLabels.isEmpty(),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(50.dp),
                            ) {
                                Text(
                                    "Save for later",
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            Button(
                                onClick = { vm.startLiveSession() },
                                enabled = invalidLabels.isEmpty(),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .weight(1.25f)
                                    .height(50.dp),
                            ) {
                                Text(
                                    "Continue (${draft.cupCount} cup${if (draft.cupCount == 1) "" else "s"}) \u2192",
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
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
                .padding(horizontal = 20.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp),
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
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        OutlinedTextField(
                            value = draft.sessionName,
                            onValueChange = { vm.setSessionName(it) },
                            label = { Text("Session name (optional)") },
                            placeholder = { Text("e.g. Saturday Washed Lots") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(
                                capitalization = KeyboardCapitalization.Words,
                                imeAction = ImeAction.Next,
                            ),
                            modifier = Modifier.weight(1f),
                        )
                        Surface(
                            onClick = { vm.setBlind(!draft.blind) },
                            shape = RoundedCornerShape(10.dp),
                            color = if (draft.blind) {
                                MaterialTheme.colorScheme.primaryContainer
                            } else {
                                MaterialTheme.colorScheme.surfaceContainerLow
                            },
                            contentColor = if (draft.blind) {
                                MaterialTheme.colorScheme.onPrimaryContainer
                            } else {
                                MaterialTheme.colorScheme.onSurface
                            },
                            border = BorderStroke(
                                width = if (draft.blind) 1.5.dp else 1.dp,
                                color = if (draft.blind) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.outlineVariant
                                },
                            ),
                            modifier = Modifier
                                .height(64.dp)
                                .widthIn(min = 66.dp),
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 12.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center,
                            ) {
                                Text(
                                    "Blind",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (draft.blind) {
                                        MaterialTheme.colorScheme.onPrimaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                )
                                Text(
                                    if (draft.blind) "ON" else "OFF",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            "Cup size",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            StepCircleButton(
                                icon = Icons.Default.Remove,
                                contentDescription = "Decrease cup size",
                                enabled = draft.cupSizeMl > CuppingDraft.MIN_CUP_SIZE,
                                onClick = { vm.setCupSize(draft.cupSizeMl - 5) },
                            )
                            Text(
                                "${draft.cupSizeMl} ml",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.widthIn(min = 62.dp),
                            )
                            StepCircleButton(
                                icon = Icons.Default.Add,
                                contentDescription = "Increase cup size",
                                enabled = draft.cupSizeMl < CuppingDraft.MAX_CUP_SIZE,
                                onClick = { vm.setCupSize(draft.cupSizeMl + 5) },
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        RecipeMetricPill(
                            label = "Water to boil",
                            value = CuppingMath.formatWaterMl(
                                CuppingMath.waterTotalMl(draft.cupSizeMl, draft.cupCount),
                            ),
                            modifier = Modifier.weight(1f),
                        )
                        RecipeMetricPill(
                            label = "Coffee / cup",
                            value = CuppingMath.formatGrams(
                                CuppingMath.coffeePerCupG(draft.cupSizeMl),
                            ),
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }

            Text(
                "COFFEES ON TABLE (${draft.cupCount} OF ${CuppingDraft.MAX_CUPS})",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.5.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 2.dp),
            )

            visibleCoffees.forEachIndexed { idx, coffee ->
                val isExpanded = idx == clampedActive
                val isInvalid = idx in invalidLabels
                val canRemove = draft.cupCount > CuppingDraft.MIN_CUPS
                val glazeName = CupColors.glazeName(coffee.colorArgb)

                if (!isExpanded) {
                    CollapsedCoffeeCard(
                        coffee = coffee,
                        glazeName = glazeName,
                        isInvalid = isInvalid,
                        canRemove = canRemove,
                        onExpand = { activeIndex = idx },
                        onRemove = {
                            vm.removeDraftCoffee(idx)
                            if (activeIndex >= draft.cupCount - 1) {
                                activeIndex = (draft.cupCount - 2).coerceAtLeast(0)
                            }
                        },
                    )
                } else {
                    val usedNames = visibleCoffees
                        .mapIndexedNotNull { i, entry ->
                            if (i == idx) null else entry.name.trim().lowercase().takeIf { it.isNotEmpty() }
                        }
                        .toSet()
                    val query = coffee.name.trim()
                    val suggestions = remember(knownCoffeeNames, query, usedNames) {
                        knownCoffeeNames.filter { candidate ->
                            val lower = candidate.lowercase()
                            lower !in usedNames &&
                                !candidate.equals(query, ignoreCase = true) &&
                                (query.isEmpty() || candidate.contains(query, ignoreCase = true))
                        }.take(5)
                    }

                    ExpandedCoffeeCard(
                        index = idx,
                        cupCount = draft.cupCount,
                        coffee = coffee,
                        isInvalid = isInvalid,
                        canRemove = canRemove,
                        suggestions = suggestions,
                        onNameChange = { vm.setCoffeeName(idx, it) },
                        onLabelChange = { vm.setCoffeeLabel(idx, it.take(CoffeeEntry.MAX_LABEL_LENGTH)) },
                        onColorSelect = { vm.setCoffeeColor(idx, it) },
                        onRemove = {
                            vm.removeDraftCoffee(idx)
                            if (activeIndex >= draft.cupCount - 1) {
                                activeIndex = (draft.cupCount - 2).coerceAtLeast(0)
                            }
                        },
                    )
                }
            }

            if (draft.cupCount < CuppingDraft.MAX_CUPS) {
                val primaryColor = MaterialTheme.colorScheme.primary
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(46.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .drawBehind {
                            drawRoundRect(
                                color = primaryColor,
                                cornerRadius = CornerRadius(12.dp.toPx(), 12.dp.toPx()),
                                style = Stroke(
                                    width = 1.5.dp.toPx(),
                                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 8f), 0f),
                                ),
                            )
                        }
                        .clickable { activeIndex = vm.addDraftCoffee() },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "Add coffee",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = primaryColor,
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

@Composable
private fun StepCircleButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceContainer,
        contentColor = if (enabled) {
            MaterialTheme.colorScheme.onSurface
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
        },
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.size(34.dp),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

@Composable
private fun RecipeMetricPill(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        contentColor = MaterialTheme.colorScheme.onSurface,
        modifier = modifier,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                value,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun CollapsedCoffeeCard(
    coffee: CoffeeEntry,
    glazeName: String,
    isInvalid: Boolean,
    canRemove: Boolean,
    onExpand: () -> Unit,
    onRemove: () -> Unit,
) {
    Surface(
        onClick = onExpand,
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(
            width = 1.dp,
            color = if (isInvalid) {
                MaterialTheme.colorScheme.error
            } else {
                MaterialTheme.colorScheme.outlineVariant
            },
        ),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            SwatchCircle(
                colorArgb = coffee.colorArgb,
                insideText = coffee.displayLabel,
                size = 34.dp,
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    coffee.displayName,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = if (isInvalid) {
                        MaterialTheme.colorScheme.error
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    "$glazeName \u00b7 Label ${coffee.displayLabel.ifBlank { "?" }}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (canRemove) {
                Surface(
                    onClick = onRemove,
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.size(28.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Remove coffee",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(14.dp),
                        )
                    }
                }
            }
            Text(
                "Edit \u25b8",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
            )
        }
    }
}

@Composable
private fun ExpandedCoffeeCard(
    index: Int,
    cupCount: Int,
    coffee: CoffeeEntry,
    isInvalid: Boolean,
    canRemove: Boolean,
    suggestions: List<String>,
    onNameChange: (String) -> Unit,
    onLabelChange: (String) -> Unit,
    onColorSelect: (Long) -> Unit,
    onRemove: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    SwatchCircle(
                        colorArgb = coffee.colorArgb,
                        insideText = coffee.displayLabel,
                        size = 32.dp,
                    )
                    Text(
                        "Cup ${index + 1}",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (canRemove) {
                    Surface(
                        onClick = onRemove,
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    ) {
                        Text(
                            "Remove",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedTextField(
                    value = coffee.name,
                    onValueChange = onNameChange,
                    label = { Text("Coffee name") },
                    placeholder = { Text("Coffee ${coffee.displayLabel.ifBlank { "${index + 1}" }}") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.Words,
                        imeAction = ImeAction.Next,
                    ),
                    modifier = Modifier.weight(1f),
                )
                OutlinedTextField(
                    value = coffee.label,
                    onValueChange = onLabelChange,
                    label = { Text("Label") },
                    placeholder = { Text("${index + 1}") },
                    isError = isInvalid,
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(
                        imeAction = if (index < cupCount - 1) ImeAction.Next else ImeAction.Done,
                    ),
                    modifier = Modifier.width(86.dp),
                )
            }

            if (suggestions.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    suggestions.forEach { suggestion ->
                        Surface(
                            onClick = { onNameChange(suggestion) },
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        ) {
                            Text(
                                text = suggestion,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                            )
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CupColors.palette.forEach { color ->
                    SwatchCircle(
                        colorArgb = color,
                        selected = coffee.colorArgb == color,
                        size = 30.dp,
                        onClick = { onColorSelect(color) },
                    )
                }
            }
        }
    }
}

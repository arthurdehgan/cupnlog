package app.cupnlog.ui

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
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
import app.cupnlog.data.CoffeeLibrary
import app.cupnlog.data.CoffeeLibraryEntry
import app.cupnlog.data.CoffeeLibrarySort
import app.cupnlog.data.CoffeeRatingScope
import app.cupnlog.data.RatingAverages
import app.cupnlog.ui.components.DescriptorTagPill
import app.cupnlog.ui.components.SwatchCircle
import app.cupnlog.ui.components.formatDateTime

/** Cupped Coffees Directory derived from completed visible sessions. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CoffeeLibraryScreen(vm: CuppingViewModel) {
    val entries by vm.coffeeLibrary.collectAsState()
    val screen by vm.screen.collectAsState()
    val currentScreen = (screen as? Screen.CoffeeLibrary) ?: Screen.CoffeeLibrary()

    var query by remember { mutableStateOf("") }
    var sort by remember { mutableStateOf(CoffeeLibrarySort.RECENT) }
    var ratedOnly by remember { mutableStateOf(false) }
    var roasterFilter by remember { mutableStateOf<String?>(null) }
    var roasterMenuOpen by remember { mutableStateOf(false) }

    val availableRoasters = remember(entries) {
        entries.mapNotNull { it.roaster.takeIf { r -> r.isNotBlank() } }
            .distinctBy { CoffeeLibrary.normalizeKeyPart(it) }
            .sortedBy { it.lowercase() }
    }
    val effectiveRoasterFilter = roasterFilter?.takeIf { filter ->
        val norm = CoffeeLibrary.normalizeKeyPart(filter)
        availableRoasters.any { CoffeeLibrary.normalizeKeyPart(it) == norm }
    }

    val filtered = remember(entries, query, effectiveRoasterFilter, ratedOnly, sort) {
        CoffeeLibrary.filterAndSort(
            entries = entries,
            query = query,
            roasterFilter = effectiveRoasterFilter,
            ratedOnly = ratedOnly,
            sort = sort,
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Coffees") },
                navigationIcon = {
                    IconButton(onClick = { vm.handleBack() }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    if (entries.isNotEmpty()) {
                        Text(
                            text = "${filtered.size} of ${entries.size}",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(end = 16.dp),
                        )
                    }
                },
            )
        },
    ) { innerPadding ->
        if (entries.isEmpty()) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .padding(horizontal = 20.dp, vertical = 12.dp),
            ) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 16.dp)) {
                        Text(
                            "No cupped coffees yet",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            "Named coffees from completed sessions appear here with their ratings and descriptors.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
            ) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text("Search coffee, roaster, or flavour") },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    trailingIcon = {
                        if (query.isNotEmpty()) {
                            IconButton(onClick = { query = "" }) {
                                Icon(Icons.Default.Close, contentDescription = "Clear search")
                            }
                        }
                    },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 6.dp),
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 20.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    CoffeeLibrarySort.entries.forEach { option ->
                        LibraryFilterPill(
                            text = option.label,
                            selected = sort == option,
                            onClick = { sort = option },
                        )
                    }
                    LibraryFilterPill(
                        text = "Rated only",
                        selected = ratedOnly,
                        onClick = { ratedOnly = !ratedOnly },
                    )
                    if (availableRoasters.size >= 2) {
                        Box {
                            Surface(
                                onClick = { roasterMenuOpen = true },
                                shape = CircleShape,
                                color = if (effectiveRoasterFilter != null) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.surfaceContainer
                                },
                                contentColor = if (effectiveRoasterFilter != null) {
                                    MaterialTheme.colorScheme.onPrimary
                                } else {
                                    MaterialTheme.colorScheme.onSurface
                                },
                                border = BorderStroke(
                                    width = 1.dp,
                                    color = if (effectiveRoasterFilter != null) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.outlineVariant
                                    },
                                ),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                                ) {
                                    Text(
                                        text = effectiveRoasterFilter ?: "Roaster",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                    )
                                    Icon(
                                        imageVector = Icons.Default.KeyboardArrowDown,
                                        contentDescription = null,
                                        modifier = Modifier.size(14.dp),
                                    )
                                }
                            }
                            DropdownMenu(
                                expanded = roasterMenuOpen,
                                onDismissRequest = { roasterMenuOpen = false },
                            ) {
                                DropdownMenuItem(
                                    text = { Text("All roasters") },
                                    onClick = {
                                        roasterFilter = null
                                        roasterMenuOpen = false
                                    },
                                )
                                availableRoasters.forEach { roaster ->
                                    DropdownMenuItem(
                                        text = { Text(roaster) },
                                        onClick = {
                                            roasterFilter = roaster
                                            roasterMenuOpen = false
                                        },
                                    )
                                }
                            }
                        }
                    }
                }

                if (filtered.isEmpty()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 14.dp),
                    ) {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(modifier = Modifier.padding(16.dp)) {
                                Text(
                                    "No matching coffees",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    "Try clearing your search or filters.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Spacer(modifier = Modifier.height(8.dp))
                                TextButton(
                                    onClick = {
                                        query = ""
                                        ratedOnly = false
                                        roasterFilter = null
                                    },
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                                ) {
                                    Text("Reset filters")
                                }
                            }
                        }
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        items(
                            items = filtered,
                            key = { "${it.key.normalizedName}|${it.key.normalizedRoaster}" },
                        ) { entry ->
                            CoffeeLibraryCard(
                                entry = entry,
                                onClick = {
                                    vm.openCoffeeDetail(entry.key, returnTo = currentScreen)
                                },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LibraryFilterPill(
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
            modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp),
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CoffeeLibraryCard(
    entry: CoffeeLibraryEntry,
    onClick: () -> Unit,
) {
    val myOverall = entry.averageOverall(CoffeeRatingScope.MINE)
    val displayOverall = entry.displayOverallAverage()
    val usingTableFallback = myOverall == null && displayOverall != null
    val topDescriptors = remember(entry) { entry.displayTopDescriptors(limit = 3) }

    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                SwatchCircle(
                    colorArgb = entry.lastColorArgb,
                    size = 34.dp,
                )
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = entry.name,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (entry.roaster.isNotBlank()) {
                        Text(
                            text = entry.roaster,
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Text(
                        text = "${entry.cuppedCount} cupping${if (entry.cuppedCount == 1) "" else "s"} \u00b7 ${formatDateTime(entry.lastCuppedAtMs)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = RatingAverages.formatAverage(displayOverall),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.ExtraBold,
                        color = if (displayOverall != null) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                    )
                    if (displayOverall != null) {
                        Text(
                            text = if (usingTableFallback) "Table avg" else "Avg",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            if (topDescriptors.isNotEmpty()) {
                Spacer(modifier = Modifier.height(8.dp))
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

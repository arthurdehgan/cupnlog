package app.cupnlog.ui

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.LocalCafe
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.unit.sp
import app.cupnlog.data.DescriptorConsensus
import app.cupnlog.data.RatingAverages
import app.cupnlog.data.RatingField
import app.cupnlog.data.SavedSession
import app.cupnlog.data.SensoryLexicon
import app.cupnlog.data.SessionOrigin
import app.cupnlog.data.SessionStatus
import app.cupnlog.data.canDuplicateSetup
import app.cupnlog.data.descriptorsFor
import app.cupnlog.data.isBlindHidden
import app.cupnlog.ui.components.ConfirmDialog
import app.cupnlog.ui.components.DescriptorTagPill
import app.cupnlog.ui.components.SavedSetupCard
import app.cupnlog.ui.components.formatDateTime
import app.cupnlog.ui.components.sessionSummary

/**
 * Home screen: compact brand header, pinned and saved setups with inline QR/+
 * actions, last completed session summary with inline History shortcut, and a
 * single primary Start Cupping action pinned at the bottom.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(vm: CuppingViewModel) {
    val history by vm.history.collectAsState()
    val plannedSetups = remember(history) {
        history
            .filter { it.status == SessionStatus.PLANNED }
            .sortedWith(
                compareByDescending<SavedSession> { it.pinned }
                    .thenByDescending { it.createdAtMs },
            )
    }
    val visibleSetups = plannedSetups.take(MAX_HOME_SAVED_SETUPS)
    val lastDone = remember(history) {
        history.firstOrNull { it.status == SessionStatus.DONE }
    }
    var pendingDelete by remember { mutableStateOf<SavedSession?>(null) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        PlatformAppIcon(modifier = Modifier.size(34.dp))
                        Column {
                            Text(
                                "Cup 'n Log",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                            )
                            Text(
                                "Guided SCA coffee cupping",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                },
                actions = {
                    IconButton(onClick = { vm.openSettings(Screen.Home) }) {
                        Icon(Icons.Default.Settings, contentDescription = "Settings")
                    }
                },
            )
        },
        bottomBar = {
            Surface(color = MaterialTheme.colorScheme.surfaceContainerLow) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .padding(horizontal = 20.dp)
                            .padding(top = 12.dp, bottom = 16.dp),
                    ) {
                        Button(
                            onClick = { vm.quickStartCupping() },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(54.dp),
                        ) {
                            Text(
                                "Start Cupping",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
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
                .padding(horizontal = 20.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Spacer(modifier = Modifier.height(2.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "PINNED & SAVED SETUPS",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.6.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (platformSupportsSetupSharing) {
                        Surface(
                            onClick = { vm.openScanner() },
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            contentColor = MaterialTheme.colorScheme.primary,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.size(34.dp),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Default.QrCodeScanner,
                                    contentDescription = "Join a cupping",
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                    }
                    Surface(
                        onClick = { vm.openSetup() },
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.size(34.dp),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Default.Add,
                                contentDescription = "Set up cupping",
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                }
            }

            if (visibleSetups.isEmpty()) {
                Surface(
                    onClick = { vm.openSetup() },
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
                        Text(
                            "No saved setups yet",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Spacer(modifier = Modifier.height(3.dp))
                        Text(
                            if (platformSupportsSetupSharing) {
                                "Tap + to set up coffees, or tap the QR button to join a table."
                            } else {
                                "Tap + to set up coffees and cup labels."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            } else {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    visibleSetups.forEach { session ->
                        HomeSavedSetupItem(
                            session = session,
                            onRun = { vm.startPlannedRun(session.id) },
                            onTogglePin = { vm.togglePinSetup(session.id) },
                            onEdit = { vm.editPlannedSetup(session.id) },
                            onDuplicate = { vm.duplicateSetup(session.id, returnTo = Screen.Home) },
                            onShare = { vm.openShareSetup(session.id) },
                            onRequestDelete = { pendingDelete = session },
                        )
                    }
                }
                if (plannedSetups.size > MAX_HOME_SAVED_SETUPS) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                    ) {
                        TextButton(
                            onClick = { vm.openHistory() },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                        ) {
                            Text("See all (${plannedSetups.size})")
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "LAST COMPLETED SESSION",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.6.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Surface(
                        onClick = { vm.openCoffeeLibrary(Screen.Home) },
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        contentColor = MaterialTheme.colorScheme.onSurface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Default.LocalCafe,
                                contentDescription = null,
                                modifier = Modifier.size(15.dp),
                            )
                            Text(
                                "Coffees",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }
                    Surface(
                        onClick = { vm.openHistory() },
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        contentColor = MaterialTheme.colorScheme.onSurface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Default.History,
                                contentDescription = null,
                                modifier = Modifier.size(15.dp),
                            )
                            Text(
                                "History",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }
                }
            }

            if (lastDone == null) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        "No completed sessions yet.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                    )
                }
            } else {
                LastCompletedSessionCard(
                    session = lastDone,
                    onClick = { vm.openSessionDetail(lastDone.id) },
                )
            }

            Spacer(modifier = Modifier.height(12.dp))
        }
    }

    pendingDelete?.let { session ->
        val label = session.plan.sessionName.ifBlank { "this saved setup" }
        ConfirmDialog(
            title = "Delete saved setup?",
            text = "Remove $label? Its coffee list will be deleted.",
            confirmLabel = "Delete",
            onConfirm = {
                vm.deleteSession(session.id)
                pendingDelete = null
            },
            onDismiss = { pendingDelete = null },
        )
    }
}

private const val MAX_HOME_SAVED_SETUPS = 3

@Composable
private fun HomeSavedSetupItem(
    session: SavedSession,
    onRun: () -> Unit,
    onTogglePin: () -> Unit,
    onEdit: () -> Unit,
    onDuplicate: () -> Unit,
    onShare: () -> Unit,
    onRequestDelete: () -> Unit,
) {
    var menuOpen by remember { mutableStateOf(false) }

    SavedSetupCard(
        session = session,
        onClick = onRun,
        trailing = {
            Box {
                IconButton(onClick = { menuOpen = true }) {
                    Icon(
                        imageVector = Icons.Default.MoreVert,
                        contentDescription = "Saved setup options",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                DropdownMenu(
                    expanded = menuOpen,
                    onDismissRequest = { menuOpen = false },
                ) {
                    DropdownMenuItem(
                        text = { Text(if (session.pinned) "Unpin" else "Pin") },
                        leadingIcon = {
                            Icon(
                                imageVector = if (session.pinned) Icons.Outlined.PushPin else Icons.Filled.PushPin,
                                contentDescription = null,
                            )
                        },
                        onClick = {
                            menuOpen = false
                            onTogglePin()
                        },
                    )
                    if (session.origin == SessionOrigin.OWN) {
                        DropdownMenuItem(
                            text = { Text("Edit") },
                            leadingIcon = { Icon(Icons.Default.Edit, contentDescription = null) },
                            onClick = {
                                menuOpen = false
                                onEdit()
                            },
                        )
                    }
                    if (session.canDuplicateSetup()) {
                        DropdownMenuItem(
                            text = { Text("Duplicate") },
                            leadingIcon = { Icon(Icons.Default.ContentCopy, contentDescription = null) },
                            onClick = {
                                menuOpen = false
                                onDuplicate()
                            },
                        )
                    }
                    if (platformSupportsSetupSharing) {
                        DropdownMenuItem(
                            text = { Text("Share") },
                            leadingIcon = { Icon(Icons.Default.Share, contentDescription = null) },
                            onClick = {
                                menuOpen = false
                                onShare()
                            },
                        )
                    }
                    DropdownMenuItem(
                        text = { Text("Delete") },
                        leadingIcon = { Icon(Icons.Default.Delete, contentDescription = null) },
                        onClick = {
                            menuOpen = false
                            onRequestDelete()
                        },
                    )
                }
            }
        },
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LastCompletedSessionCard(
    session: SavedSession,
    onClick: () -> Unit,
) {
    val isBlindHidden = session.isBlindHidden
    val title = session.plan.sessionName.ifBlank { formatDateTime(session.createdAtMs) }
    val summaryText = remember(session, isBlindHidden) {
        when {
            session.plan.coffees.isEmpty() -> "Empty Cupping Session"
            isBlindHidden -> {
                val count = session.plan.cupCount
                "Blind cupping \u00b7 $count cup${if (count == 1) "" else "s"}"
            }
            else -> {
                val byCup = session.ratings.groupBy { it.cup }
                val ranked = session.plan.coffees.mapIndexedNotNull { idx, coffee ->
                    val avg = RatingAverages.averageOverall(byCup[idx].orEmpty()) ?: return@mapIndexedNotNull null
                    Triple(idx, coffee.displayName, avg)
                }.sortedByDescending { it.third }.take(2)
                if (ranked.isNotEmpty()) {
                    ranked.mapIndexed { rank, (_, name, avg) ->
                        "#${rank + 1} $name (${RatingAverages.formatAverage(avg)})"
                    }.joinToString(" \u00b7 ")
                } else {
                    sessionSummary(session.plan.cupCount, session.plan.cupSizeMl)
                }
            }
        }
    }
    val topDescriptors = remember(session, isBlindHidden) {
        if (isBlindHidden) {
            emptyList()
        } else {
            topSessionDescriptors(session, limit = 2)
        }
    }

    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
            }
            Spacer(modifier = Modifier.height(5.dp))
            Text(
                text = summaryText,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (topDescriptors.isNotEmpty()) {
                    FlowRow(
                        modifier = Modifier.weight(1f),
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
                    Spacer(modifier = Modifier.width(8.dp))
                } else {
                    Spacer(modifier = Modifier.weight(1f))
                }
                Text(
                    text = "View results \u2192",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        }
    }
}

private fun topSessionDescriptors(session: SavedSession, limit: Int): List<DescriptorConsensus> {
    val counts = LinkedHashMap<String, Int>()
    for (rating in session.ratings) {
        val seenInRating = HashSet<String>()
        for (field in RatingField.entries) {
            if (!SensoryLexicon.supportsDescriptors(field)) continue
            for (id in rating.descriptorsFor(field)) {
                if (SensoryLexicon.isValidFor(field, id) && seenInRating.add(id)) {
                    counts[id] = (counts[id] ?: 0) + 1
                }
            }
        }
    }
    return counts.entries
        .map { (id, count) -> DescriptorConsensus(id = id, count = count) }
        .sortedWith(
            compareByDescending<DescriptorConsensus> { it.count }
                .thenBy { SensoryLexicon.descriptorById(it.id)?.order ?: Int.MAX_VALUE },
        )
        .take(limit)
}

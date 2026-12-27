package app.cupnlog.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import app.cupnlog.data.CoffeeEntry
import app.cupnlog.data.CuppingMath
import app.cupnlog.data.SessionOrigin
import app.cupnlog.data.SessionStatus
import app.cupnlog.data.canDuplicateSetup
import app.cupnlog.data.isBlindHidden
import app.cupnlog.ui.components.BlindCoffeeListCard
import app.cupnlog.ui.components.CoffeeListCard
import app.cupnlog.ui.components.ComparisonCard
import app.cupnlog.ui.components.ConfirmDialog
import app.cupnlog.ui.components.formatDateTime

/** Detail view for a saved setup or completed session, reachable from History or Home. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SessionDetailScreen(vm: CuppingViewModel, sessionId: String) {
    val history by vm.history.collectAsState()
    val myId by vm.myId.collectAsState()
    val screen by vm.screen.collectAsState()
    val currentDetailScreen = (screen as? Screen.SessionDetail)
        ?.takeIf { it.sessionId == sessionId }
        ?: Screen.SessionDetail(sessionId)
    val session = history.firstOrNull { it.id == sessionId }
    var confirmDelete by remember { mutableStateOf(false) }
    var confirmReveal by remember { mutableStateOf(false) }

    if (session == null) {
        LaunchedEffect(Unit) { vm.handleBack() }
        return
    }

    val planned = session.status == SessionStatus.PLANNED
    val hasSessionName = session.plan.sessionName.isNotBlank()
    val myRatingsByCup = session.ratings
        .filter { it.raterId == myId }
        .associateBy { it.cup }
    val ratingsByCup = session.ratings.groupBy { it.cup }
    val raterOrder = session.ratings
        .groupBy { it.raterId }
        .map { (id, entries) ->
            id to entries.firstOrNull { it.rater.isNotBlank() }?.rater.orEmpty()
        }
        .sortedWith(compareBy({ it.second.ifBlank { it.first } }, { it.first }))

    val brewSubtitle = if (session.plan.cupCount > 0) {
        buildString {
            append(session.plan.cupCount)
            append(" cup")
            if (session.plan.cupCount != 1) append('s')
            append(" \u00b7 ")
            append(session.plan.cupSizeMl)
            append(" ml \u00b7 ")
            append(CuppingMath.formatGrams(CuppingMath.coffeePerCupG(session.plan.cupSizeMl)))
            append("/cup")
            if (raterOrder.size > 1) {
                append(" \u00b7 ")
                append(raterOrder.size)
                append(" tasters")
            }
        }
    } else {
        null
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (planned) "Saved setup" else "Past session") },
                navigationIcon = {
                    IconButton(onClick = { vm.handleBack() }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    if (!planned && session.plan.cupCount > 0) {
                        Surface(
                            onClick = { vm.openEditSavedRatings(session.id, currentDetailScreen) },
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            contentColor = MaterialTheme.colorScheme.onSurface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.padding(end = 4.dp),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Edit,
                                    contentDescription = null,
                                    modifier = Modifier.size(14.dp),
                                )
                                Text(
                                    "Edit mine",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                        }
                    }
                    IconButton(onClick = { confirmDelete = true }) {
                        Icon(
                            Icons.Outlined.Delete,
                            contentDescription = "Delete this session",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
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
        ) {
            Text(
                if (hasSessionName) session.plan.sessionName else formatDateTime(session.createdAtMs),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 6.dp, bottom = 2.dp),
            )
            if (hasSessionName) {
                Text(
                    formatDateTime(session.createdAtMs),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (brewSubtitle != null) {
                Text(
                    brewSubtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 2.dp, bottom = 10.dp),
                )
            } else {
                Spacer(modifier = Modifier.height(10.dp))
            }

            if (session.plan.coffees.isEmpty()) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        "Empty Cupping Session.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(16.dp),
                    )
                }
            } else if (session.isBlindHidden) {
                if (session.ratings.isNotEmpty()) {
                    Text(
                        if (session.origin == SessionOrigin.JOINED) {
                            "Identify the cups on this device or accept a host reveal. " +
                                "Scores stay tied to cup positions."
                        } else {
                            "Identify the cups to reveal their names. Scores stay tied " +
                                "to cup positions."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    ComparisonCard(
                        coffees = session.plan.coffees,
                        ratingsByCup = ratingsByCup,
                        raterOrder = raterOrder,
                        myId = myId,
                        cupLabel = { "Cup ${it + 1}" },
                        cupColor = { CoffeeEntry.FALLBACK_COLOR },
                    )
                } else {
                    BlindCoffeeListCard(cupCount = session.plan.cupCount)
                }
            } else if (session.ratings.isNotEmpty()) {
                ComparisonCard(
                    coffees = session.plan.coffees,
                    ratingsByCup = ratingsByCup,
                    raterOrder = raterOrder,
                    myId = myId,
                )
            } else {
                CoffeeListCard(
                    coffees = session.plan.coffees,
                    ratingsByCup = myRatingsByCup,
                )
            }

            Spacer(modifier = Modifier.height(16.dp))
            if (session.blind) {
                when {
                    session.status == SessionStatus.DONE && session.revealedAtMs == null -> {
                        Button(
                            onClick = {
                                vm.openIdentifyCups(
                                    session.id,
                                    currentDetailScreen,
                                )
                            },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(52.dp),
                        ) {
                            Text("Identify the cups", fontWeight = FontWeight.Bold)
                        }
                    }
                    session.status == SessionStatus.DONE -> {
                        Button(
                            onClick = {
                                vm.openIdentifyCups(
                                    session.id,
                                    currentDetailScreen,
                                )
                            },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(52.dp),
                        ) {
                            Text("Edit identification", fontWeight = FontWeight.Bold)
                        }
                    }
                    session.origin == SessionOrigin.OWN && session.revealedAtMs == null -> {
                        Button(
                            onClick = { confirmReveal = true },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(52.dp),
                        ) {
                            Text("Reveal identities", fontWeight = FontWeight.Bold)
                        }
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
            }
            if (platformSupportsRatingsExchange && !planned && session.plan.coffees.isNotEmpty()) {
                Button(
                    onClick = {
                        if (session.origin == SessionOrigin.JOINED) {
                            vm.openSendRatings(session.id, currentDetailScreen)
                        } else {
                            vm.openCollectRatings(session.id, currentDetailScreen)
                        }
                    },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp),
                ) {
                    Text(
                        if (session.origin == SessionOrigin.JOINED) "Send my ratings"
                        else "Collect ratings",
                        fontWeight = FontWeight.Bold,
                    )
                }
                Spacer(modifier = Modifier.height(10.dp))
            }
            if (planned) {
                Button(
                    onClick = { vm.startPlannedRun(session.id, backTo = Screen.History) },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp),
                ) {
                    Icon(Icons.Default.PlayArrow, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Run this setup", fontWeight = FontWeight.Bold)
                }
                Spacer(modifier = Modifier.height(10.dp))
            }
            if (session.canDuplicateSetup()) {
                FilledTonalButton(
                    onClick = {
                        vm.duplicateSetup(session.id, returnTo = currentDetailScreen)
                    },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp),
                ) {
                    Icon(Icons.Default.ContentCopy, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Duplicate setup", fontWeight = FontWeight.SemiBold)
                }
                Spacer(modifier = Modifier.height(10.dp))
            }
            OutlinedButton(
                onClick = { confirmDelete = true },
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp),
            ) {
                Icon(Icons.Outlined.Delete, contentDescription = null)
                Spacer(modifier = Modifier.width(8.dp))
                Text("Delete this session", fontWeight = FontWeight.SemiBold)
            }
            Spacer(modifier = Modifier.height(24.dp))
        }
    }

    if (confirmDelete) {
        ConfirmDialog(
            title = "Delete session?",
            text = "Its coffee list and ratings will be gone.",
            confirmLabel = "Delete",
            onConfirm = { vm.deleteSession(session.id) },
            onDismiss = { confirmDelete = false },
        )
    }

    if (confirmReveal) {
        ConfirmDialog(
            title = "Reveal coffee names?",
            text = "Coffee names become visible. This cannot be undone.",
            confirmLabel = "Reveal",
            onConfirm = { vm.revealBlind(session.id); confirmReveal = false },
            onDismiss = { confirmReveal = false },
        )
    }
}

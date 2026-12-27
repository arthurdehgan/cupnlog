package app.cupnlog.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.cupnlog.data.CoffeeEntry
import app.cupnlog.data.CupRating
import app.cupnlog.data.SavedSession
import app.cupnlog.data.SensoryLexicon
import app.cupnlog.ui.components.BottomActionBar
import app.cupnlog.ui.components.ConfirmDialog
import app.cupnlog.ui.components.SectionEyebrow
import app.cupnlog.ui.components.SwatchCircle

/**
 * Blind identification: the user lifts each cup, reads the label beneath it,
 * and assigns that label to the position the cup was cupped at. Own blind
 * impressions stay visible beside each position, and already-assigned coffees
 * can be swapped in one tap.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun IdentifyCupsScreen(vm: CuppingViewModel, sessionId: String) {
    val history by vm.history.collectAsState()
    val pendingMatch by vm.pendingMatch.collectAsState()
    val myId by vm.myId.collectAsState()
    val session = history.firstOrNull { it.id == sessionId }
    var pickingCup by remember { mutableStateOf<Int?>(null) }
    var confirmMatchDialog by remember { mutableStateOf(false) }

    if (session == null) {
        LaunchedEffect(Unit) { vm.handleBack() }
        return
    }

    val alreadyRevealed = session.revealedAtMs != null
    val cupCount = session.plan.cupCount
    val assigned = pendingMatch.filterKeys { it in 0 until cupCount }
    val complete = cupCount > 0 &&
        assigned.size == cupCount &&
        assigned.values.distinct().size == cupCount

    val myRatingsByCup = remember(session.ratings, myId) {
        session.ratings
            .filter { it.raterId == myId }
            .associateBy { it.cup }
    }

    val remainingPos = (0 until cupCount).firstOrNull { it !in assigned.keys }
    val remainingCoffee = session.plan.coffees.indices.firstOrNull { it !in assigned.values }

    val autoFillTarget = if (cupCount > 1 && assigned.size == cupCount - 1) {
        if (remainingPos != null && remainingCoffee != null) {
            remainingPos to remainingCoffee
        } else {
            null
        }
    } else {
        null
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Identify the cups") },
                navigationIcon = {
                    IconButton(onClick = { vm.handleBack() }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
            )
        },
        bottomBar = {
            BottomActionBar {
                if (autoFillTarget != null) {
                    FilledTonalButton(
                        onClick = { vm.assignCupToCoffee(autoFillTarget.first, autoFillTarget.second) },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp),
                    ) {
                        Text("Auto-fill final cup", fontWeight = FontWeight.SemiBold)
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                }
                Button(
                    onClick = { confirmMatchDialog = true },
                    enabled = complete,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp),
                ) {
                    Text(
                        if (alreadyRevealed) "Save matching" else "Confirm & reveal",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                    )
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
        ) {
            Text(
                "Look under each cup and read its label, then assign it to the " +
                    "position that cup was in.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 6.dp, bottom = 14.dp),
            )
            SectionEyebrow(
                "${assigned.size} of $cupCount identified",
                modifier = Modifier.padding(bottom = 10.dp),
            )
            repeat(cupCount) { position ->
                CupAssignRow(
                    position = position,
                    myRating = myRatingsByCup[position],
                    assignedCoffee = assigned[position]?.let { session.plan.coffees.getOrNull(it) },
                    onClick = { pickingCup = position },
                    onClear = { vm.clearCupAssignment(position) },
                )
                Spacer(modifier = Modifier.height(8.dp))
            }
            Spacer(modifier = Modifier.height(16.dp))
        }
    }

    pickingCup?.let { cup ->
        CoffeePickerDialog(
            session = session,
            cup = cup,
            pendingMatch = pendingMatch,
            onPick = { coffeeIndex ->
                vm.assignCupToCoffee(cup, coffeeIndex)
                pickingCup = null
            },
            onDismiss = { pickingCup = null },
        )
    }

    if (confirmMatchDialog) {
        ConfirmDialog(
            title = if (alreadyRevealed) "Update the identification?" else "Reveal the coffee names?",
            text = if (alreadyRevealed) {
                "The coffees are re-assigned to the cups. Ratings stay with their " +
                    "cup positions."
            } else {
                "Each name is attached to the cup it was in, and the names stay " +
                    "visible from now on."
            },
            confirmLabel = if (alreadyRevealed) "Save" else "Reveal",
            onConfirm = {
                confirmMatchDialog = false
                vm.confirmMatch(sessionId)
            },
            onDismiss = { confirmMatchDialog = false },
        )
    }
}

/** One cup position: blind-safe score/notes on the left, assigned coffee or prompt on the right. */
@Composable
private fun CupAssignRow(
    position: Int,
    myRating: CupRating?,
    assignedCoffee: CoffeeEntry?,
    onClick: () -> Unit,
    onClear: () -> Unit,
) {
    val descriptorPreview = remember(myRating) {
        myRating?.descriptors?.values
            ?.flatten()
            ?.distinct()
            ?.mapNotNull { SensoryLexicon.descriptorById(it)?.label }
            ?.take(3)
            ?.joinToString(" \u00b7 ")
            .orEmpty()
    }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = if (assignedCoffee != null) {
            MaterialTheme.colorScheme.surfaceContainerLowest
        } else {
            MaterialTheme.colorScheme.surfaceContainerLow
        },
        border = BorderStroke(
            width = if (assignedCoffee != null) 1.5.dp else 1.dp,
            color = if (assignedCoffee != null) {
                Color(assignedCoffee.colorArgb)
            } else {
                MaterialTheme.colorScheme.outlineVariant
            },
        ),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
    ) {
        Row(
            modifier = Modifier.padding(start = 12.dp, end = 4.dp, top = 10.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                    ) {
                        Text(
                            "Cup ${position + 1}",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                        )
                    }
                    if (myRating?.overall != null) {
                        Text(
                            "Overall ${myRating.overall}",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
                if (descriptorPreview.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(3.dp))
                    Text(
                        descriptorPreview,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Spacer(modifier = Modifier.height(6.dp))
                if (assignedCoffee != null) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        SwatchCircle(
                            colorArgb = assignedCoffee.colorArgb,
                            insideText = assignedCoffee.displayLabel,
                            size = 26.dp,
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                assignedCoffee.displayName,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            if (assignedCoffee.displayRoaster.isNotBlank()) {
                                Text(
                                    assignedCoffee.displayRoaster,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                } else {
                    Text(
                        "Tap to match",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
            if (assignedCoffee != null) {
                IconButton(onClick = onClear) {
                    Icon(
                        Icons.Default.Close,
                        contentDescription = "Clear assignment",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            } else {
                Icon(
                    Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(end = 8.dp),
                )
            }
        }
    }
}

/**
 * Picks the coffee for one cup position. Coffees already assigned elsewhere
 * stay tappable for one-tap swaps.
 */
@Composable
private fun CoffeePickerDialog(
    session: SavedSession,
    cup: Int,
    pendingMatch: Map<Int, Int>,
    onPick: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Which coffee was cup ${cup + 1}?") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                session.plan.coffees.forEachIndexed { index, coffee ->
                    val otherPos = pendingMatch.entries
                        .firstOrNull { (pos, c) -> pos != cup && c == index }
                        ?.key
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .alpha(if (otherPos != null) 0.78f else 1f)
                            .clickable { onPick(index) }
                            .padding(vertical = 8.dp),
                    ) {
                        SwatchCircle(
                            colorArgb = coffee.colorArgb,
                            insideText = coffee.displayLabel,
                            size = 36.dp,
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                if (otherPos != null) {
                                    "${coffee.displayName} (Cup ${otherPos + 1} \u00b7 tap to move)"
                                } else {
                                    coffee.displayName
                                },
                                style = MaterialTheme.typography.bodyLarge,
                            )
                            if (coffee.displayRoaster.isNotBlank()) {
                                Text(
                                    coffee.displayRoaster,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}

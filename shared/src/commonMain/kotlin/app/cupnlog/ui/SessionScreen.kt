package app.cupnlog.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.cupnlog.data.CuppingMath
import app.cupnlog.data.CoffeeEntry
import app.cupnlog.data.CupRating
import app.cupnlog.data.CuppingPlan
import app.cupnlog.data.CuppingStep
import app.cupnlog.data.CuppingTimeline
import app.cupnlog.data.RatingField
import app.cupnlog.data.SavedSession
import app.cupnlog.data.SessionOrigin
import app.cupnlog.data.SessionStatus
import app.cupnlog.data.blindDoneInstruction
import app.cupnlog.data.blindedByPosition
import app.cupnlog.data.descriptorsFor
import app.cupnlog.data.isRated
import app.cupnlog.ui.components.BlindCoffeeListCard
import app.cupnlog.ui.components.CoffeeListCard
import app.cupnlog.ui.components.ConfirmDialog
import app.cupnlog.ui.components.DescriptorChipRow
import app.cupnlog.ui.components.FlavorWheelPickerDialog
import app.cupnlog.ui.components.LiveSessionModeSwitcher
import app.cupnlog.ui.components.ScorePickerBar
import app.cupnlog.ui.components.SwatchCircle
import app.cupnlog.ui.components.displaySessionName

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SessionScreen(vm: CuppingViewModel) {
    val live by vm.live.collectAsState()
    val elapsedMs by vm.elapsedMs.collectAsState()
    val showLeaveDialog by vm.showLeaveDialog.collectAsState()
    val history by vm.history.collectAsState()
    val myId by vm.myId.collectAsState()
    val myRatings by vm.myRatings.collectAsState()
    val scaQualityTerms by vm.scaQualityTerms.collectAsState()
    val plannedSetups = history.filter { it.status == SessionStatus.PLANNED }
    val session = live

    if (session == null) {
        // Should only happen transiently during navigation; recover gracefully.
        LaunchedEffect(Unit) { vm.handleBack() }
        return
    }

    val running = session.startedAtMs != null
    val finished = session.finished
    val elapsedSec = elapsedMs / 1000
    val current = CuppingTimeline.stepAt(elapsedSec)
    val next = CuppingTimeline.nextStep(current)

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        when {
                            finished -> "Session complete"
                            running -> "Cupping in progress"
                            session.plan.cupCount > 0 -> "Preparation"
                            else -> "Cupping"
                        }
                    )
                },
                navigationIcon = {
                    IconButton(onClick = { vm.handleBack() }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    if (!running && !finished && session.plan.cupCount > 0 && !session.isGuest) {
                        if (session.plannedSessionId == null) {
                            IconButton(onClick = { vm.saveSetup() }) {
                                Icon(Icons.Default.Save, contentDescription = "Save setup")
                            }
                        }
                        if (platformSupportsSetupSharing) {
                            IconButton(onClick = { vm.shareSetupFromPreparation() }) {
                                Icon(Icons.Default.Share, contentDescription = "Share setup")
                            }
                        }
                    }
                    IconButton(onClick = { vm.openSettings() }) {
                        Icon(Icons.Default.Settings, contentDescription = "Settings")
                    }
                },
            )
        },
        bottomBar = {
            when {
                !running && !finished -> {
                    Surface(tonalElevation = 3.dp) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .navigationBarsPadding()
                                .padding(horizontal = 20.dp, vertical = 12.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            if (!session.isGuest) {
                                Text(
                                    "Press as water first hits the grounds (0:00)",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Spacer(modifier = Modifier.height(8.dp))
                            }
                            Button(
                                onClick = { vm.beginTimer() },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(56.dp),
                            ) {
                                Icon(Icons.Default.PlayArrow, contentDescription = null)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    if (session.isGuest) "Start tasting" else "Start cupping",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                        }
                    }
                }
                running && !finished && session.isGuest -> {
                    val stages = CuppingTimeline.guestStages
                    val roundIndex = session.guestRoundIndex.coerceIn(0, stages.lastIndex)
                    val nextStage = stages.getOrNull(roundIndex + 1)
                    Surface(tonalElevation = 3.dp) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .navigationBarsPadding()
                                .padding(horizontal = 20.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            if (roundIndex > 0) {
                                OutlinedButton(onClick = { vm.previousGuestRound() }) {
                                    Text("Back")
                                }
                            }
                            Button(
                                onClick = { vm.advanceGuestRound() },
                                modifier = Modifier.weight(1f),
                            ) {
                                Text(
                                    if (nextStage != null) {
                                        "Next round \u2192 ${nextStage.title}"
                                    } else {
                                        "Finish cupping"
                                    },
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
                running && !finished && !current.isLast -> {
                    Surface(tonalElevation = 3.dp) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .navigationBarsPadding()
                                .padding(horizontal = 20.dp, vertical = 12.dp)
                        ) {
                            Button(
                                onClick = { vm.skipStep() },
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(
                                    if (current.title.contains("third", ignoreCase = true)) {
                                        "Skip third round"
                                    } else {
                                        "Skip step \u2192 ${next?.title ?: "done"}"
                                    }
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
        ) {
            if (running && session.plan.cupCount > 0) {
                LiveSessionModeSwitcher(
                    isRatingTab = false,
                    finished = finished,
                    onSelectTimeline = {},
                    onSelectRate = { vm.openRatings() },
                    timelineLabel = if (session.isGuest) "Guide" else "Timeline",
                )
                Spacer(modifier = Modifier.height(12.dp))
            }
            when {
                finished -> {
                    // The Finished screen reads the reveal state from the saved
                    // history row (see onCuppingComplete's savedSessionId).
                    val savedRow = history.firstOrNull { it.id == session.savedSessionId }
                    val origin = savedRow?.origin
                        ?: history.firstOrNull { it.id == session.plannedSessionId }?.origin
                        ?: SessionOrigin.OWN
                    // This device's ratings keyed by cup position, shown inline
                    // on the identification card; the VM-held ratings cover the
                    // brief window before the Done save has landed.
                    val ratingsByCup = savedRow?.ratings
                        ?.filter { it.raterId == myId }
                        ?.associateBy { it.cup }
                        ?: myRatings
                    FinishedContent(
                        vm = vm,
                        plan = session.plan,
                        sessionId = session.savedSessionId ?: session.plannedSessionId,
                        blindRevealed = savedRow?.revealedAtMs != null,
                        sessionOrigin = origin,
                        // After a confirmed identification the saved row's
                        // coffees are the ones reordered into cup positions;
                        // the live plan keeps the setup order.
                        revealedCoffees = savedRow?.plan?.coffees,
                        ratingsByCup = ratingsByCup,
                    )
                }
                !running -> ReadyToStartContent(
                    vm = vm,
                    plan = session.plan,
                    isGuest = session.isGuest,
                    showScaTerms = scaQualityTerms,
                    myRatings = myRatings,
                    blindCupsShuffled = session.blindCupsShuffled,
                    plannedSetups = plannedSetups,
                    selectedSetupId = session.plannedSessionId,
                    // The picker is a quick-start convenience: a run started
                    // through the setup flow already IS a setup, and a
                    // planned run already has its row.
                    showSetupPicker = session.fromQuickStart,
                )
                session.isGuest -> GuestTastingContent(
                    plan = session.plan,
                    roundIndex = session.guestRoundIndex,
                    ratings = myRatings,
                    showScaTerms = scaQualityTerms,
                    onScore = { cup, field, value -> vm.setCupRatingScore(cup, field, value) },
                    onToggleDescriptor = { cup, field, id -> vm.toggleCupDescriptor(cup, field, id) },
                    onSetDescriptors = { cup, field, ids -> vm.setCupDescriptors(cup, field, ids) },
                )
                else -> RunningContent(plan = session.plan, elapsedSec = elapsedSec, current = current)
            }
            Spacer(modifier = Modifier.height(24.dp))
        }
    }

    if (showLeaveDialog) {
        // Ratings captured so far are the only thing lost with an unfinished run.
        val hasRatings = myRatings.values.any { it.isRated }
        ConfirmDialog(
            title = "End session?",
            text = if (hasRatings) {
                "Leave before the cupping is finished? Your ratings for this unfinished " +
                    "session will be lost."
            } else {
                "Leave before the cupping is finished? Nothing will be saved."
            },
            confirmLabel = "End & discard",
            onConfirm = { vm.discardLiveSession() },
            onDismiss = { vm.dismissLeaveDialog() },
        )
    }
}

/** Timer not running yet: unified pre-pour Preparation screen with setup
 *  summary (water/dose + cup swatches, blind-safe), optional blind shuffle,
 *  optional dry aroma, save/share actions, and saved-setup picker on
 *  quick-start. The single Start cupping CTA stays pinned in the Scaffold
 *  bottomBar so it is always reachable without scrolling. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ReadyToStartContent(
    vm: CuppingViewModel,
    plan: CuppingPlan,
    isGuest: Boolean,
    showScaTerms: Boolean,
    myRatings: Map<Int, CupRating>,
    blindCupsShuffled: Boolean,
    plannedSetups: List<SavedSession>,
    selectedSetupId: String?,
    showSetupPicker: Boolean,
) {
    if (showSetupPicker && plannedSetups.isNotEmpty()) {
        Text(
            "Saved setups",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(modifier = Modifier.height(8.dp))
        LazyRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(plannedSetups.size, key = { plannedSetups[it].id }) { index ->
                SavedSetupPickerChip(
                    session = plannedSetups[index],
                    selected = plannedSetups[index].id == selectedSetupId,
                    onSelect = {
                        val id = plannedSetups[index].id
                        if (id == selectedSetupId) {
                            vm.clearSelectedSetupForLive()
                        } else {
                            vm.selectPlannedSetupForLive(id)
                        }
                    },
                )
            }
        }
        Spacer(modifier = Modifier.height(16.dp))
    }

    if (plan.cupCount > 0) {
        OutlinedCard(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        plan.sessionName.ifBlank {
                            "${plan.cupCount} cup${if (plan.cupCount == 1) "" else "s"}"
                        },
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    val metaText = if (isGuest) {
                        buildList {
                            if (plan.sessionName.isNotBlank()) {
                                add("${plan.cupCount} cup${if (plan.cupCount == 1) "" else "s"}")
                            }
                            if (plan.blind) add("Blind")
                        }.joinToString(" \u00b7 ")
                    } else {
                        buildString {
                            if (plan.sessionName.isNotBlank()) {
                                append(plan.cupCount).append(" cup")
                                if (plan.cupCount != 1) append('s')
                                append(" \u00b7 ")
                            }
                            append(plan.cupSizeMl).append(" ml")
                            if (plan.blind) append(" \u00b7 Blind")
                        }
                    }
                    if (metaText.isNotEmpty()) {
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            metaText,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                if (!isGuest) {
                    Spacer(modifier = Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        PrepMetricTile(
                            label = "Water to boil",
                            value = CuppingMath.formatWaterMl(
                                CuppingMath.waterTotalMl(plan.cupSizeMl, plan.cupCount),
                            ),
                            modifier = Modifier.weight(1f),
                        )
                        PrepMetricTile(
                            label = "Coffee per cup",
                            value = CuppingMath.formatGrams(
                                CuppingMath.coffeePerCupG(plan.cupSizeMl),
                            ),
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    when {
                        isGuest && plan.blind -> "Cups on the table (positions only):"
                        isGuest -> "Cups on the table:"
                        plan.blind -> "Make sure each cup is labeled correctly."
                        else -> "Your cups on the table:"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(modifier = Modifier.height(8.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (plan.blind) {
                        plan.coffees.blindedByPosition().forEach { cup ->
                            Surface(
                                modifier = Modifier.height(36.dp),
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.surfaceVariant,
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier.padding(horizontal = 8.dp),
                                ) {
                                    Text(
                                        cup.label,
                                        style = MaterialTheme.typography.labelSmall,
                                    )
                                }
                            }
                        }
                    } else {
                        plan.coffees.forEach { coffee ->
                            SwatchCircle(
                                colorArgb = coffee.colorArgb,
                                insideText = coffee.displayLabel,
                                size = 36.dp,
                            )
                        }
                    }
                }
            }
        }
        Spacer(modifier = Modifier.height(12.dp))
        if (plan.blind && !isGuest) {
            OutlinedCard(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            "Shuffle the cups",
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            "Mix the labeled cups without looking at the labels.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Checkbox(
                        checked = blindCupsShuffled,
                        onCheckedChange = vm::setBlindCupsShuffled,
                    )
                }
            }
            Spacer(modifier = Modifier.height(12.dp))
        }
        OutlinedCard(modifier = Modifier.fillMaxWidth()) {
            var dryAromaExpanded by remember(plan) { mutableStateOf(false) }
            var dryAromaWheelCup by remember(plan) { mutableStateOf<Int?>(null) }
            val dryRatedCount = (0 until plan.cupCount).count { cup ->
                val rating = myRatings[cup]
                rating?.dryAroma != null ||
                    rating?.descriptorsFor(RatingField.DRY_AROMA)?.isNotEmpty() == true
            }
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { dryAromaExpanded = !dryAromaExpanded }
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            "Dry aroma (optional)",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                        )
                        if (!dryAromaExpanded) {
                            Text(
                                if (isGuest) {
                                    "Rate dry-ground intensity and flavour descriptors before tasting."
                                } else {
                                    "Rate dry-ground intensity and flavour descriptors before pouring."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    if (dryRatedCount > 0) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer,
                            contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                        ) {
                            Text(
                                "$dryRatedCount/${plan.cupCount}",
                                style = MaterialTheme.typography.labelLarge,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                            )
                        }
                    }
                    Spacer(modifier = Modifier.width(4.dp))
                    Icon(
                        imageVector = if (dryAromaExpanded) {
                            Icons.Default.KeyboardArrowDown
                        } else {
                            Icons.AutoMirrored.Filled.KeyboardArrowRight
                        },
                        contentDescription = if (dryAromaExpanded) "Collapse dry aroma" else "Expand dry aroma",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp),
                    )
                }
                AnimatedVisibility(visible = dryAromaExpanded) {
                    Column(
                        modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 14.dp),
                    ) {
                        Text(
                            "Smell the dry grounds and optionally rate intensity (1 to 10) and pick " +
                                "flavour wheel descriptors. This is separate from brewed aroma.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        repeat(plan.cupCount) { cup ->
                            DryAromaPreparationRow(
                                label = if (plan.blind) "Cup ${cup + 1}"
                                else plan.coffees.getOrNull(cup)?.displayName ?: "Cup ${cup + 1}",
                                score = myRatings[cup]?.dryAroma,
                                descriptors = myRatings[cup]?.descriptorsFor(RatingField.DRY_AROMA).orEmpty(),
                                onScore = { vm.setCupRatingScore(cup, RatingField.DRY_AROMA, it) },
                                onOpenWheel = { dryAromaWheelCup = cup },
                            )
                        }
                    }
                }
            }
            dryAromaWheelCup?.takeIf { it in 0 until plan.cupCount }?.let { cup ->
                val cupTitle = if (plan.blind) "Cup ${cup + 1}"
                else plan.coffees.getOrNull(cup)?.displayName ?: "Cup ${cup + 1}"
                FlavorWheelPickerDialog(
                    field = RatingField.DRY_AROMA,
                    cupTitle = cupTitle,
                    selectedIds = myRatings[cup]?.descriptorsFor(RatingField.DRY_AROMA).orEmpty(),
                    onToggle = { vm.toggleCupDescriptor(cup, RatingField.DRY_AROMA, it) },
                    onClear = { vm.setCupDescriptors(cup, RatingField.DRY_AROMA, emptyList()) },
                    onDismiss = { dryAromaWheelCup = null },
                    showScaTerms = showScaTerms,
                )
            }
        }
    } else {
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(
                    "Get everything ready",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    "\u2022 Heat water while you set up the cups and grind the coffee.\n" +
                        "\u2022 Place your cups in a row.\n" +
                        "\u2022 Press Start cupping as water first hits the grounds of the first coffee.",
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }
    }
}

@Composable
private fun PrepMetricTile(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
        modifier = modifier,
    ) {
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
            Text(
                label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                value,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
            )
        }
    }
}

@Composable
private fun DryAromaPreparationRow(
    label: String,
    score: Int?,
    descriptors: List<String>,
    onScore: (Int?) -> Unit,
    onOpenWheel: () -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth().padding(top = 10.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
            Text(
                score?.let { "$it / 10" } ?: "Not rated",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(modifier = Modifier.height(6.dp))
        ScorePickerBar(
            value = score,
            onValueChange = onScore,
            labelForAccessibility = "Dry aroma intensity for $label",
        )
        Spacer(modifier = Modifier.height(6.dp))
        DescriptorChipRow(
            selectedIds = descriptors,
            actionLabel = if (descriptors.isEmpty()) "Flavour wheel" else "Edit",
            onActionClick = onOpenWheel,
        )
    }
}

/** One saved setup on the pre-start "Cupping" screen: tap loads it into the
 *  session that is about to start (its planned row converts to done on Done).
 *  Blind, un-revealed rows show a crossed-eye icon after the subtitle; names,
 *  labels and colours are never rendered here. */
@Composable
private fun SavedSetupPickerChip(
    session: SavedSession,
    selected: Boolean,
    onSelect: () -> Unit,
) {
    val blind = session.blind && session.revealedAtMs == null
    val label = if (session.plan.sessionName.isNotBlank()) {
        // The session name never leaks cup identity, so blind setups show it too.
        displaySessionName(session.plan.sessionName)
    } else {
        "Unnamed setup"
    }

    Surface(
        shape = RoundedCornerShape(12.dp),
        tonalElevation = 2.dp,
        border = if (selected) {
            BorderStroke(2.dp, MaterialTheme.colorScheme.primary)
        } else {
            null
        },
        modifier = Modifier.clickable(onClick = onSelect),
    ) {
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    label,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "${session.plan.cupSizeMl} ml per cup",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
                if (blind) {
                    Spacer(modifier = Modifier.width(4.dp))
                    Icon(
                        Icons.Filled.VisibilityOff,
                        contentDescription = "Blind setup",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
        }
    }
}

/** Guest tasting guide (joined session): manual SCA-aligned stages with no
 *  clock, countdown ring, or host pouring timeline, plus collapsible inline
 *  CategoryRow cards for the current round's suggested attributes. */
@Composable
private fun GuestTastingContent(
    plan: CuppingPlan,
    roundIndex: Int,
    ratings: Map<Int, CupRating>,
    showScaTerms: Boolean,
    onScore: (cup: Int, field: RatingField, value: Int?) -> Unit,
    onToggleDescriptor: (cup: Int, field: RatingField, id: String) -> Unit,
    onSetDescriptors: (cup: Int, field: RatingField, ids: List<String>) -> Unit,
) {
    val stages = CuppingTimeline.guestStages
    val safeIndex = roundIndex.coerceIn(0, stages.lastIndex)
    val current = stages[safeIndex]
    val next = stages.getOrNull(safeIndex + 1)
    var expandedField by remember(safeIndex) { mutableStateOf<RatingField?>(null) }
    var descriptorTarget by remember(safeIndex) { mutableStateOf<Pair<Int, RatingField>?>(null) }

    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "Step ${safeIndex + 1} of ${stages.size}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    current.tempHint,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                current.title,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
            )
            Spacer(modifier = Modifier.height(8.dp))
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = MaterialTheme.colorScheme.secondaryContainer,
                contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
            ) {
                Text(
                    current.focusLabel,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                )
            }
            Spacer(modifier = Modifier.height(12.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                current.instruction,
                style = MaterialTheme.typography.bodyMedium,
            )
        }
    }

    if (plan.cupCount > 0 && current.suggestedFields.isNotEmpty()) {
        Spacer(modifier = Modifier.height(16.dp))
        Text(
            "Suggested ratings",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(modifier = Modifier.height(8.dp))
        current.suggestedFields.forEachIndexed { index, field ->
            CategoryRow(
                plan = plan,
                field = field,
                ratings = ratings,
                expanded = expandedField == field,
                onToggle = {
                    expandedField = if (expandedField == field) null else field
                },
                onScore = { cup, value -> onScore(cup, field, value) },
                onEditDescriptors = { cup -> descriptorTarget = cup to field },
            )
            if (index != current.suggestedFields.lastIndex) {
                Spacer(modifier = Modifier.height(8.dp))
            }
        }
    }

    if (next != null) {
        Spacer(modifier = Modifier.height(16.dp))
        OutlinedCard(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        "Up next \u00b7 ${next.title}",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.weight(1f),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        next.tempHint,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    next.focusLabel,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    next.instruction,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }

    descriptorTarget?.let { (cup, field) ->
        DescriptorPickerModal(
            plan = plan,
            cup = cup,
            field = field,
            selectedIds = ratings[cup]?.descriptorsFor(field).orEmpty(),
            showScaTerms = showScaTerms,
            onToggle = { onToggleDescriptor(cup, field, it) },
            onClear = { onSetDescriptors(cup, field, emptyList()) },
            onDismiss = { descriptorTarget = null },
        )
    }
}

/** Timer running: hero card with the current step's title, countdown ring and
 *  active instructions, followed by the full step timeline and a quieter
 *  "Up next" preview card. */
@Composable
private fun RunningContent(plan: CuppingPlan, elapsedSec: Long, current: CuppingStep) {
    val next = CuppingTimeline.nextStep(current)
    val currentInstruction = if (plan.blind && current.isLast) {
        blindDoneInstruction(plan.cupCount)
    } else {
        current.instruction
    }

    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        "Current step",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        current.title,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                    )
                }
                if (next != null) {
                    Spacer(modifier = Modifier.width(12.dp))
                    Box(
                        modifier = Modifier.size(92.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        CircularProgressIndicator(
                            progress = {
                                CuppingTimeline.countdownFraction(elapsedSec, current, next)
                            },
                            strokeWidth = 6.dp,
                            modifier = Modifier.size(92.dp),
                        )
                        Text(
                            CuppingMath.formatClock(CuppingTimeline.secondsUntil(elapsedSec, next)),
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(12.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                currentInstruction,
                style = MaterialTheme.typography.bodyMedium,
            )
        }
    }

    Spacer(modifier = Modifier.height(16.dp))
    StepsCard(elapsedSec = elapsedSec, currentStep = current)

    if (next != null) {
        Spacer(modifier = Modifier.height(16.dp))
        OutlinedCard(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        "Up next \u00b7 ${next.title}",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.weight(1f),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        CuppingMath.formatClock(next.startSec),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Spacer(modifier = Modifier.height(6.dp))
                val nextInstruction = if (plan.blind && next.isLast) {
                    blindDoneInstruction(plan.cupCount)
                } else {
                    next.instruction
                }
                Text(
                    nextInstruction,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/** The list of steps with timestamps; the current one is highlighted. */
@Composable
private fun StepsCard(elapsedSec: Long, currentStep: CuppingStep?) {
    OutlinedCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp)
        ) {
            CuppingTimeline.steps.forEachIndexed { index, step ->
                StepRow(
                    step = step,
                    index = index,
                    elapsedSec = elapsedSec,
                    isCurrent = currentStep != null && step.startSec == currentStep.startSec,
                )
                if (index != CuppingTimeline.steps.size - 1) {
                    Spacer(modifier = Modifier.height(8.dp))
                }
            }
        }
    }
}

@Composable
private fun StepRow(step: CuppingStep, index: Int, elapsedSec: Long, isCurrent: Boolean) {
    val completed = when {
        step.isLast -> isCurrent
        else -> elapsedSec >= (step.endSec ?: Long.MAX_VALUE)
    }
    Surface(
        color = if (isCurrent) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent,
        contentColor = if (isCurrent) {
            MaterialTheme.colorScheme.onSecondaryContainer
        } else {
            MaterialTheme.colorScheme.onSurface
        },
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            StepLeadIcon(completed = completed, isCurrent = isCurrent, index = index + 1)
            Spacer(modifier = Modifier.width(10.dp))
            // The current step shows the live elapsed clock; other rows keep
            // their fixed start timestamps.
            Text(
                CuppingMath.formatClock(if (isCurrent) elapsedSec else step.startSec),
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.width(48.dp),
            )
            Spacer(modifier = Modifier.width(10.dp))
            Text(
                step.title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = if (isCurrent) FontWeight.SemiBold else FontWeight.Normal,
                modifier = Modifier.weight(1f),
            )
            if (isCurrent && step.isLast) {
                Text(
                    "Now",
                    style = MaterialTheme.typography.labelSmall,
                )
            }
        }
    }
}

/** Completed rows get a check; running rows a filled dot; later rows a number badge. */
@Composable
private fun StepLeadIcon(completed: Boolean, isCurrent: Boolean, index: Int) {
    Box(
        modifier = Modifier.size(22.dp),
        contentAlignment = Alignment.Center,
    ) {
        when {
            completed -> Icon(
                Icons.Default.Check,
                contentDescription = "Completed step",
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(22.dp),
            )
            isCurrent -> Box(
                modifier = Modifier
                    .size(10.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary)
            )
            else -> Text(
                "$index",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** Done screen: coffee identification, unless this was an empty quick-start session.
 *  Blind, un-identified sessions show positions only and offer the "Identify
 *  the cups" flow (label under each cup → position). Revealed sessions list
 *  the coffees in cup positions: [revealedCoffees] from the saved row, not
 *  the live plan, with this device's ratings inline ([ratingsByCup]). */
@Composable
private fun FinishedContent(
    vm: CuppingViewModel,
    plan: CuppingPlan,
    sessionId: String?,
    blindRevealed: Boolean,
    sessionOrigin: SessionOrigin,
    revealedCoffees: List<CoffeeEntry>? = null,
    ratingsByCup: Map<Int, CupRating> = emptyMap(),
) {
    if (plan.coffees.isEmpty()) {
        Text(
            "Empty Cupping Session",
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            "This session was started without a setup, no cups were labelled. " +
                "It was saved to your history.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    } else {
        Text(
            "Cupping complete",
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
        )
        Spacer(modifier = Modifier.height(4.dp))
        when {
            plan.blind && !blindRevealed -> {
                Text(
                    if (sessionOrigin == SessionOrigin.JOINED) {
                        "You can identify the cups on this device or accept a reveal " +
                            "from the host. The session was saved to your history."
                    } else {
                        "Coffee names stay hidden until you identify the cups. The session " +
                            "was saved to your history."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(modifier = Modifier.height(16.dp))
                BlindCoffeeListCard(cupCount = plan.cupCount)
            }
            else -> {
                Text(
                    if (plan.blind) {
                        "Coffee names are revealed. The session was saved to your history."
                    } else {
                        "Identify each cup below by its colour and number. " +
                            "The session was saved to your history."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(modifier = Modifier.height(16.dp))
                CoffeeListCard(
                    coffees = revealedCoffees ?: plan.coffees,
                    ratingsByCup = ratingsByCup,
                )
            }
        }
    }
    // Bottom actions as one full-width stack: exactly one primary filled
    // Button for the immediate next step, with secondary actions stepped down
    // to FilledTonalButton / OutlinedButton.
    Spacer(modifier = Modifier.height(24.dp))
    val showIdentify = plan.blind && !blindRevealed && sessionId != null
    val showExchange = platformSupportsRatingsExchange && sessionId != null && plan.coffees.isNotEmpty()
    if (showIdentify) {
        Button(
            onClick = { vm.openIdentifyCups(sessionId, Screen.LiveSession) },
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp),
        ) {
            Text("Identify the cups", fontWeight = FontWeight.SemiBold)
        }
        Spacer(modifier = Modifier.height(8.dp))
    }
    // Straight from Done into the phase-4 exchange: the host collects, a guest
    // sends. Same entry points as the past-session detail screen.
    if (showExchange) {
        val exchangeLabel = if (sessionOrigin == SessionOrigin.JOINED) {
            "Send my ratings"
        } else {
            "Collect ratings"
        }
        val onExchange = {
            if (sessionOrigin == SessionOrigin.JOINED) {
                vm.openSendRatings(sessionId, Screen.LiveSession)
            } else {
                vm.openCollectRatings(sessionId, Screen.LiveSession)
            }
        }
        if (!showIdentify) {
            Button(
                onClick = onExchange,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp),
            ) {
                Text(exchangeLabel, fontWeight = FontWeight.SemiBold)
            }
        } else {
            FilledTonalButton(
                onClick = onExchange,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(exchangeLabel)
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
    }
    when {
        !showIdentify && !showExchange -> {
            Button(
                onClick = { vm.goHomeAfterSession() },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp),
            ) {
                Text("New cupping", fontWeight = FontWeight.SemiBold)
            }
        }
        showIdentify && showExchange -> {
            OutlinedButton(
                onClick = { vm.goHomeAfterSession() },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("New cupping")
            }
        }
        else -> {
            FilledTonalButton(
                onClick = { vm.goHomeAfterSession() },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("New cupping")
            }
        }
    }
    Spacer(modifier = Modifier.height(8.dp))
    OutlinedButton(
        onClick = { vm.goHistoryAfterSession() },
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text("History")
    }
}

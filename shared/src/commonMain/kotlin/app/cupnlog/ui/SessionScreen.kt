package app.cupnlog.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.cupnlog.data.CuppingMath
import app.cupnlog.data.CoffeeEntry
import app.cupnlog.data.CupRating
import app.cupnlog.data.CuppingPlan
import app.cupnlog.data.CuppingStep
import app.cupnlog.data.CuppingTimeline
import app.cupnlog.data.RatingField
import app.cupnlog.data.SavedSession
import app.cupnlog.data.SensoryLexicon
import app.cupnlog.data.SessionOrigin
import app.cupnlog.data.SessionStatus
import app.cupnlog.data.blindDoneInstruction
import app.cupnlog.data.blindedByPosition
import app.cupnlog.data.descriptorsFor
import app.cupnlog.data.isRated
import app.cupnlog.data.scoreFor
import app.cupnlog.ui.components.BlindCoffeeListCard
import app.cupnlog.ui.components.BottomActionBar
import app.cupnlog.ui.components.CoffeeListCard
import app.cupnlog.ui.components.ComparisonCard
import app.cupnlog.ui.components.ConfirmDialog
import app.cupnlog.ui.components.DescriptorChipRow
import app.cupnlog.ui.components.FlavorWheelPickerDialog
import app.cupnlog.ui.components.LiveSessionModeSwitcher
import app.cupnlog.ui.components.SavedSetupCard
import app.cupnlog.ui.components.ScorePickerBar
import app.cupnlog.ui.components.SectionEyebrow
import app.cupnlog.ui.components.SwatchCircle

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SessionScreen(vm: CuppingViewModel) {
    val live by vm.live.collectAsState()
    val elapsedMs by vm.elapsedMs.collectAsState()
    val showLeaveDialog by vm.showLeaveDialog.collectAsState()
    val history by vm.history.collectAsState()
    val myId by vm.myId.collectAsState()
    val myName by vm.myName.collectAsState()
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
    var confirmFinishSkip by remember { mutableStateOf(false) }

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
                    BottomActionBar {
                        if (!session.isGuest) {
                            Text(
                                "Press as water first hits the grounds (0:00)",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.fillMaxWidth(),
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                        }
                        Button(
                            onClick = { vm.beginTimer() },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(54.dp),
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
                running && !finished && session.isGuest -> {
                    val stages = CuppingTimeline.guestStages
                    val roundIndex = session.guestRoundIndex.coerceIn(0, stages.lastIndex)
                    val nextStage = stages.getOrNull(roundIndex + 1)
                    BottomActionBar {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            if (roundIndex > 0) {
                                OutlinedButton(
                                    onClick = { vm.previousGuestRound() },
                                    shape = RoundedCornerShape(12.dp),
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                    modifier = Modifier.height(50.dp),
                                ) {
                                    Text("Back", fontWeight = FontWeight.SemiBold)
                                }
                            }
                            Button(
                                onClick = { vm.advanceGuestRound() },
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(50.dp),
                            ) {
                                Text(
                                    if (nextStage != null) {
                                        "Next round \u2192 ${nextStage.title}"
                                    } else {
                                        "Finish cupping"
                                    },
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
                running && !finished && !current.isLast -> {
                    BottomActionBar {
                        FilledTonalButton(
                            onClick = {
                                if (next?.isLast == true) {
                                    confirmFinishSkip = true
                                } else {
                                    vm.skipStep()
                                }
                            },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp),
                        ) {
                            Text(
                                if (current.title.contains("third", ignoreCase = true)) {
                                    "Skip third round"
                                } else {
                                    "Skip step \u2192 ${next?.title ?: "done"}"
                                },
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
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
                    // The Finished screen reads ratings and reveal state from the
                    // saved history row so collected/shared results show immediately.
                    val savedRow = history.firstOrNull { it.id == session.savedSessionId }
                    val origin = savedRow?.origin
                        ?: history.firstOrNull { it.id == session.plannedSessionId }?.origin
                        ?: SessionOrigin.OWN
                    val allRatings = savedRow?.ratings ?: myRatings.entries
                        .sortedBy { it.key }
                        .map { (cup, rating) -> rating.copy(cup = cup, raterId = myId, rater = myName) }
                        .filter { it.isRated }
                    FinishedContent(
                        vm = vm,
                        plan = session.plan,
                        sessionId = session.savedSessionId ?: session.plannedSessionId,
                        blindRevealed = savedRow?.revealedAtMs != null,
                        sessionOrigin = origin,
                        myId = myId,
                        // After a confirmed identification the saved row's
                        // coffees are reordered into cup positions.
                        revealedCoffees = savedRow?.plan?.coffees,
                        allRatings = allRatings,
                    )
                }
                !running -> ReadyToStartContent(
                    vm = vm,
                    plan = session.plan,
                    isGuest = session.isGuest,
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
                else -> RunningContent(
                    plan = session.plan,
                    elapsedSec = elapsedSec,
                    current = current,
                    ratings = myRatings,
                    showScaTerms = scaQualityTerms,
                    onScore = { cup, field, value -> vm.setCupRatingScore(cup, field, value) },
                    onToggleDescriptor = { cup, field, id -> vm.toggleCupDescriptor(cup, field, id) },
                    onSetDescriptors = { cup, field, ids -> vm.setCupDescriptors(cup, field, ids) },
                )
            }
            Spacer(modifier = Modifier.height(24.dp))
        }
    }

    if (confirmFinishSkip) {
        ConfirmDialog(
            title = "Finish cupping now?",
            text = "Skip the optional third round and save this session to your history?",
            confirmLabel = "Finish",
            onConfirm = {
                confirmFinishSkip = false
                vm.skipStep()
            },
            onDismiss = { confirmFinishSkip = false },
        )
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
    myRatings: Map<Int, CupRating>,
    blindCupsShuffled: Boolean,
    plannedSetups: List<SavedSession>,
    selectedSetupId: String?,
    showSetupPicker: Boolean,
) {
    if (showSetupPicker && plannedSetups.isNotEmpty()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SectionEyebrow("Saved setups")
            if (selectedSetupId != null) {
                Text(
                    "Tap to load \u00b7 tap again to clear",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            plannedSetups.forEach { setup ->
                val isSelected = setup.id == selectedSetupId
                SavedSetupCard(
                    session = setup,
                    selected = isSelected,
                    onClick = {
                        if (isSelected) {
                            vm.clearSelectedSetupForLive()
                        } else {
                            vm.selectPlannedSetupForLive(setup.id)
                        }
                    },
                    trailing = if (isSelected) {
                        {
                            Icon(
                                imageVector = Icons.Default.Check,
                                contentDescription = "Selected",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(end = 8.dp),
                            )
                        }
                    } else {
                        null
                    },
                )
            }
        }
        Spacer(modifier = Modifier.height(16.dp))
    }

    if (plan.cupCount > 0) {
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLowest,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth(),
        ) {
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
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLowest,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth(),
            ) {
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
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLowest,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth(),
        ) {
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
                )
            }
        }
    } else {
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLowest,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(
                    "Get everything ready",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    "\u2022 Heat water while you set up the cups and grind the coffee.\n" +
                        "\u2022 Place your cups in a row.\n" +
                        "\u2022 Press Start cupping as water first hits the grounds of the first coffee.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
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

/** Guest tasting guide (joined session): manual SCA-aligned stages with 4 sage
 *  progress dashes, collapsible instructions, and separate inline rating cards. */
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
    var instructionsExpanded by remember { mutableStateOf(true) }

    StepProgressDashes(
        totalSteps = stages.size,
        activeIndex = safeIndex,
        previewIndex = null,
        subtitleLeft = "Step ${safeIndex + 1} of ${stages.size} \u00b7 ${current.tempHint}",
        subtitleRight = "Host runs clock",
        onSelectDash = null,
    )
    Spacer(modifier = Modifier.height(10.dp))

    CollapsibleStepCard(
        title = current.title,
        subtitle = current.focusLabel,
        instruction = current.instruction,
        countdownText = null,
        expanded = instructionsExpanded,
        onToggleExpanded = { instructionsExpanded = !instructionsExpanded },
    )

    if (plan.cupCount > 0) {
        Spacer(modifier = Modifier.height(10.dp))
        StepSuggestedRatingsSection(
            plan = plan,
            stepKey = "guest_$safeIndex",
            suggestedFields = current.suggestedFields,
            ratings = ratings,
            showScaTerms = showScaTerms,
            onScore = onScore,
            onToggleDescriptor = onToggleDescriptor,
            onSetDescriptors = onSetDescriptors,
        )
    }
}

/** Host live timer: 6 tappable sage step dashes, collapsible top step card with
 *  countdown, and step-matched inline rating cards. */
@Composable
private fun RunningContent(
    plan: CuppingPlan,
    elapsedSec: Long,
    current: CuppingStep,
    ratings: Map<Int, CupRating>,
    showScaTerms: Boolean,
    onScore: (cup: Int, field: RatingField, value: Int?) -> Unit,
    onToggleDescriptor: (cup: Int, field: RatingField, id: String) -> Unit,
    onSetDescriptors: (cup: Int, field: RatingField, ids: List<String>) -> Unit,
) {
    val activeSteps = remember { CuppingTimeline.steps.filterNot { it.isLast } }
    val liveStepIndex = activeSteps
        .indexOfFirst { it.startSec == current.startSec }
        .coerceAtLeast(0)
    var previewStepIndex by remember { mutableStateOf<Int?>(null) }
    LaunchedEffect(current.startSec) {
        previewStepIndex = null
    }
    var instructionsExpanded by remember { mutableStateOf(true) }

    val displayIndex = previewStepIndex?.coerceIn(0, activeSteps.lastIndex) ?: liveStepIndex
    val displayedStep = activeSteps[displayIndex]
    val isPreviewing = previewStepIndex != null && displayIndex != liveStepIndex
    val next = CuppingTimeline.nextStep(current)

    StepProgressDashes(
        totalSteps = activeSteps.size,
        activeIndex = liveStepIndex,
        previewIndex = if (isPreviewing) displayIndex else null,
        subtitleLeft = "Step ${displayIndex + 1} of ${activeSteps.size} \u00b7 ${displayedStep.tempHint}",
        subtitleRight = "Elapsed ${CuppingMath.formatClock(elapsedSec)}",
        onSelectDash = { tapped ->
            previewStepIndex = if (tapped == liveStepIndex) null else tapped
        },
    )

    if (isPreviewing) {
        Spacer(modifier = Modifier.height(6.dp))
        Surface(
            onClick = { previewStepIndex = null },
            shape = CircleShape,
            color = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
        ) {
            Text(
                text = "Previewing step ${displayIndex + 1} \u00b7 Return to active step",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            )
        }
    }

    Spacer(modifier = Modifier.height(10.dp))

    val displayedInstruction = if (plan.blind && displayedStep.isLast) {
        blindDoneInstruction(plan.cupCount)
    } else {
        displayedStep.instruction
    }
    val windowEnd = displayedStep.endSec ?: displayedStep.startSec
    val windowLabel = "Window ${CuppingMath.formatClock(displayedStep.startSec)}\u2013${CuppingMath.formatClock(windowEnd)}"
    val countdownText = if (!isPreviewing && next != null) {
        CuppingMath.formatClock(CuppingTimeline.secondsUntil(elapsedSec, next))
    } else {
        null
    }

    CollapsibleStepCard(
        title = displayedStep.title,
        subtitle = windowLabel,
        instruction = displayedInstruction,
        countdownText = countdownText,
        expanded = instructionsExpanded,
        onToggleExpanded = { instructionsExpanded = !instructionsExpanded },
    )

    if (plan.cupCount > 0) {
        Spacer(modifier = Modifier.height(10.dp))
        StepSuggestedRatingsSection(
            plan = plan,
            stepKey = "host_${displayedStep.startSec}",
            suggestedFields = displayedStep.suggestedFields,
            ratings = ratings,
            showScaTerms = showScaTerms,
            onScore = onScore,
            onToggleDescriptor = onToggleDescriptor,
            onSetDescriptors = onSetDescriptors,
        )
    }
}

@Composable
private fun StepProgressDashes(
    totalSteps: Int,
    activeIndex: Int,
    previewIndex: Int?,
    subtitleLeft: String,
    subtitleRight: String,
    onSelectDash: ((Int) -> Unit)?,
) {
    val sageColor = MaterialTheme.colorScheme.tertiary
    val futureColor = MaterialTheme.colorScheme.surfaceContainerHigh
    val previewColor = MaterialTheme.colorScheme.primary

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            repeat(totalSteps) { idx ->
                val dashColor = when {
                    previewIndex == idx -> previewColor
                    idx < activeIndex -> sageColor.copy(alpha = 0.68f)
                    idx == activeIndex -> sageColor
                    else -> futureColor
                }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(6.dp)
                        .clip(CircleShape)
                        .background(dashColor)
                        .then(
                            if (onSelectDash != null) {
                                Modifier.clickable { onSelectDash(idx) }
                            } else {
                                Modifier
                            },
                        ),
                )
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = subtitleLeft,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = subtitleRight,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun CollapsibleStepCard(
    title: String,
    subtitle: String,
    instruction: String,
    countdownText: String?,
    expanded: Boolean,
    onToggleExpanded: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(3.dp)
                    .background(MaterialTheme.colorScheme.tertiary),
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onToggleExpanded)
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Spacer(modifier = Modifier.width(10.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (countdownText != null) {
                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                text = countdownText,
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.ExtraBold,
                            )
                            Text(
                                text = "left",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.size(28.dp),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = if (expanded) {
                                    Icons.Default.KeyboardArrowUp
                                } else {
                                    Icons.Default.KeyboardArrowDown
                                },
                                contentDescription = if (expanded) "Hide instructions" else "Show instructions",
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }
            }
            AnimatedVisibility(visible = expanded) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    HorizontalDivider(
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f),
                        modifier = Modifier.padding(horizontal = 14.dp),
                    )
                    Text(
                        text = instruction,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.9f),
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun StepSuggestedRatingsSection(
    plan: CuppingPlan,
    stepKey: String,
    suggestedFields: List<RatingField>,
    ratings: Map<Int, CupRating>,
    showScaTerms: Boolean,
    onScore: (cup: Int, field: RatingField, value: Int?) -> Unit,
    onToggleDescriptor: (cup: Int, field: RatingField, id: String) -> Unit,
    onSetDescriptors: (cup: Int, field: RatingField, ids: List<String>) -> Unit,
) {
    if (suggestedFields.isEmpty()) {
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 14.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    "Hands-on step (no rating box for this phase)",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    textAlign = TextAlign.Center,
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    "Open Scorecard above anytime to review Dry Aroma or earlier notes.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
            }
        }
        return
    }

    var expandedFields by remember(stepKey) {
        mutableStateOf(setOfNotNull(suggestedFields.firstOrNull()))
    }
    val selectedCups = remember(stepKey) { mutableStateMapOf<RatingField, Int>() }
    var descriptorTarget by remember(stepKey) { mutableStateOf<Pair<Int, RatingField>?>(null) }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            "RATE IN THIS ROUND",
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.5.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            "${suggestedFields.size} ${if (suggestedFields.size == 1) "category" else "categories"}",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
    Spacer(modifier = Modifier.height(6.dp))

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        suggestedFields.forEach { field ->
            val isExpanded = field in expandedFields
            val safeCup = (selectedCups[field] ?: 0)
                .coerceIn(0, (plan.cupCount - 1).coerceAtLeast(0))
            val ratedCount = (0 until plan.cupCount).count { cup ->
                val rating = ratings[cup]
                rating?.scoreFor(field) != null || rating?.descriptorsFor(field)?.isNotEmpty() == true
            }

            Surface(
                shape = RoundedCornerShape(14.dp),
                color = if (isExpanded) {
                    MaterialTheme.colorScheme.surfaceContainerLowest
                } else {
                    MaterialTheme.colorScheme.surfaceContainerLow
                },
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                expandedFields = if (isExpanded) {
                                    expandedFields - field
                                } else {
                                    expandedFields + field
                                }
                            }
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = field.label,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Text(
                                text = "$ratedCount/${plan.cupCount} rated",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.primary,
                            )
                            Icon(
                                imageVector = if (isExpanded) {
                                    Icons.Default.KeyboardArrowDown
                                } else {
                                    Icons.AutoMirrored.Filled.KeyboardArrowRight
                                },
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }

                    AnimatedVisibility(visible = isExpanded) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 12.dp, end = 12.dp, bottom = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                repeat(plan.cupCount) { cup ->
                                    val coffee = plan.coffees.getOrNull(cup)
                                    val score = ratings[cup]?.scoreFor(field)
                                    val isSelected = cup == safeCup
                                    val accentColor = if (plan.blind) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        androidx.compose.ui.graphics.Color(
                                            coffee?.colorArgb ?: CoffeeEntry.FALLBACK_COLOR,
                                        )
                                    }
                                    Surface(
                                        onClick = { selectedCups[field] = cup },
                                        shape = RoundedCornerShape(10.dp),
                                        color = if (isSelected) {
                                            MaterialTheme.colorScheme.surfaceContainerLowest
                                        } else {
                                            MaterialTheme.colorScheme.surfaceContainerLow
                                        },
                                        border = BorderStroke(
                                            width = if (isSelected) 1.5.dp else 1.dp,
                                            color = if (isSelected) {
                                                accentColor
                                            } else {
                                                MaterialTheme.colorScheme.outlineVariant
                                            },
                                        ),
                                        modifier = Modifier.widthIn(min = 60.dp),
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        ) {
                                            if (plan.blind) {
                                                Text(
                                                    text = "Cup ${cup + 1}",
                                                    style = MaterialTheme.typography.labelMedium,
                                                    fontWeight = FontWeight.SemiBold,
                                                )
                                            } else {
                                                SwatchCircle(
                                                    colorArgb = coffee?.colorArgb ?: CoffeeEntry.FALLBACK_COLOR,
                                                    insideText = coffee?.displayLabel,
                                                    size = 20.dp,
                                                )
                                            }
                                            Surface(
                                                shape = RoundedCornerShape(6.dp),
                                                color = if (score != null) {
                                                    MaterialTheme.colorScheme.primaryContainer
                                                } else {
                                                    MaterialTheme.colorScheme.surfaceContainerHigh
                                                },
                                                contentColor = if (score != null) {
                                                    MaterialTheme.colorScheme.onPrimaryContainer
                                                } else {
                                                    MaterialTheme.colorScheme.onSurfaceVariant
                                                },
                                            ) {
                                                Text(
                                                    text = score?.let { "$it/10" } ?: "-",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontWeight = FontWeight.Bold,
                                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            val cupLabelForA11y = if (plan.blind) {
                                "Cup ${safeCup + 1}"
                            } else {
                                plan.coffees.getOrNull(safeCup)?.displayName ?: "Cup ${safeCup + 1}"
                            }
                            ScorePickerBar(
                                value = ratings[safeCup]?.scoreFor(field),
                                onValueChange = { onScore(safeCup, field, it) },
                                labelForAccessibility = "${field.label} for $cupLabelForA11y",
                            )

                            if (SensoryLexicon.supportsDescriptors(field)) {
                                val selectedIds = ratings[safeCup]?.descriptorsFor(field).orEmpty()
                                val promptLabel = if (SensoryLexicon.usesFlavorWheel(field)) {
                                    "Pick Flavour Wheel descriptors"
                                } else {
                                    "Pick ${field.label} descriptors"
                                }
                                DescriptorChipRow(
                                    selectedIds = selectedIds,
                                    actionLabel = promptLabel,
                                    onActionClick = { descriptorTarget = safeCup to field },
                                    onRemove = { onToggleDescriptor(safeCup, field, it) },
                                )
                            }
                        }
                    }
                }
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

/** Done screen: immediate session summary (radar, per-cup scores, and group
 *  comparison when ratings exist) with blind redaction preserved until reveal. */
@Composable
private fun FinishedContent(
    vm: CuppingViewModel,
    plan: CuppingPlan,
    sessionId: String?,
    blindRevealed: Boolean,
    sessionOrigin: SessionOrigin,
    myId: String,
    revealedCoffees: List<CoffeeEntry>? = null,
    allRatings: List<CupRating> = emptyList(),
) {
    val displayCoffees = revealedCoffees ?: plan.coffees
    val ratingsByCup = allRatings.groupBy { it.cup }
    val raterOrder = allRatings
        .groupBy { it.raterId }
        .map { (id, entries) ->
            id to entries.firstOrNull { it.rater.isNotBlank() }?.rater.orEmpty()
        }
        .sortedWith(compareBy({ it.second.ifBlank { it.first } }, { it.first }))
    val isBlindHidden = plan.blind && !blindRevealed
    val hasGroupResults = raterOrder.size > 1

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
        val metaLine = buildString {
            append(plan.cupCount).append(" cup")
            if (plan.cupCount != 1) append('s')
            append(" \u00b7 ").append(plan.cupSizeMl).append(" ml")
            if (hasGroupResults) {
                append(" \u00b7 ").append(raterOrder.size).append(" tasters")
            }
            append(" \u00b7 Saved to history")
        }
        Text(
            metaLine,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (isBlindHidden) {
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                if (sessionOrigin == SessionOrigin.JOINED) {
                    "Identify the cups on this device or accept a host reveal. " +
                        "Scores stay tied to cup positions."
                } else {
                    "Identify the cups to reveal their names. Scores stay tied " +
                        "to cup positions."
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(modifier = Modifier.height(14.dp))
        when {
            isBlindHidden && allRatings.isNotEmpty() -> {
                ComparisonCard(
                    coffees = displayCoffees,
                    ratingsByCup = ratingsByCup,
                    raterOrder = raterOrder,
                    myId = myId,
                    cupLabel = { "Cup ${it + 1}" },
                    cupColor = { CoffeeEntry.FALLBACK_COLOR },
                )
            }
            isBlindHidden -> {
                BlindCoffeeListCard(cupCount = plan.cupCount)
            }
            allRatings.isNotEmpty() -> {
                ComparisonCard(
                    coffees = displayCoffees,
                    ratingsByCup = ratingsByCup,
                    raterOrder = raterOrder,
                    myId = myId,
                )
            }
            else -> {
                CoffeeListCard(
                    coffees = displayCoffees,
                    ratingsByCup = emptyMap(),
                )
            }
        }
    }
    // Bottom actions as one full-width stack: one primary filled Button for
    // the immediate next step, with secondary actions stepped down.
    Spacer(modifier = Modifier.height(20.dp))
    val showIdentify = plan.blind && !blindRevealed && sessionId != null
    val showExchange = platformSupportsRatingsExchange && sessionId != null && plan.coffees.isNotEmpty()
    val exchangeIsPrimary = showExchange && !showIdentify && !hasGroupResults
    val newCuppingIsPrimary = !showIdentify && !exchangeIsPrimary
    if (showIdentify) {
        Button(
            onClick = { vm.openIdentifyCups(sessionId, Screen.LiveSession) },
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp),
        ) {
            Text("Identify the cups", fontWeight = FontWeight.Bold)
        }
        Spacer(modifier = Modifier.height(10.dp))
    }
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
        if (exchangeIsPrimary) {
            Button(
                onClick = onExchange,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp),
            ) {
                Text(exchangeLabel, fontWeight = FontWeight.Bold)
            }
        } else {
            FilledTonalButton(
                onClick = onExchange,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp),
            ) {
                Text(exchangeLabel, fontWeight = FontWeight.SemiBold)
            }
        }
        Spacer(modifier = Modifier.height(10.dp))
    }
    when {
        newCuppingIsPrimary -> {
            Button(
                onClick = { vm.goHomeAfterSession() },
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp),
            ) {
                Text("New cupping", fontWeight = FontWeight.Bold)
            }
        }
        showIdentify && showExchange -> {
            OutlinedButton(
                onClick = { vm.goHomeAfterSession() },
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp),
            ) {
                Text("New cupping", fontWeight = FontWeight.SemiBold)
            }
        }
        else -> {
            FilledTonalButton(
                onClick = { vm.goHomeAfterSession() },
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp),
            ) {
                Text("New cupping", fontWeight = FontWeight.SemiBold)
            }
        }
    }
    Spacer(modifier = Modifier.height(10.dp))
    OutlinedButton(
        onClick = { vm.goHistoryAfterSession() },
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .height(48.dp),
    ) {
        Text("History", fontWeight = FontWeight.SemiBold)
    }
}

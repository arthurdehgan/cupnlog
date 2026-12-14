package app.cupnlog.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import app.cupnlog.data.CoffeeEntry
import app.cupnlog.data.CupRating
import app.cupnlog.data.CuppingMath
import app.cupnlog.data.CuppingPlan
import app.cupnlog.data.CuppingStep
import app.cupnlog.data.CuppingTimeline
import app.cupnlog.data.GuestTastingStage
import app.cupnlog.data.RatingField
import app.cupnlog.data.SensoryLexicon
import app.cupnlog.data.descriptorsFor
import app.cupnlog.data.isRated
import app.cupnlog.data.scoreFor
import app.cupnlog.ui.components.AttributeQualityDialog
import app.cupnlog.ui.components.AttributeQualityPicker
import app.cupnlog.ui.components.DescriptorChipRow
import app.cupnlog.ui.components.FlavorWheelPickerDialog
import app.cupnlog.ui.components.LiveSessionModeSwitcher
import app.cupnlog.ui.components.ScorePickerBar
import app.cupnlog.ui.components.SwatchCircle

/**
 * Per-cup ratings, reachable from the live session's top Timeline | Rate switcher.
 * Rating is optional and never gates Done; edits live in the view model and are
 * persisted at Done (or on leaving this screen after Done).
 *
 * Two entry modes, toggled with filter chips and defaulting to "By category" at
 * the start of each session:
 *  - By category: tap a category, score all cups side by side for that attribute.
 *  - By cup: tap a cup, score all its categories with 1–10 score pills.
 *
 * Blind sessions render positions only ("Cup N"), with no names, colours or
 * labels anywhere (see `Blind.kt`); the session shell keeps chimes, keep-screen-on
 * and the Done save active while this screen is on top.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RatingsScreen(vm: CuppingViewModel) {
    val live by vm.live.collectAsState()
    val elapsedMs by vm.elapsedMs.collectAsState()
    val ratings by vm.myRatings.collectAsState()
    val ratingMode by vm.ratingMode.collectAsState()
    val scaQualityTerms by vm.scaQualityTerms.collectAsState()
    val session = live

    // Reachable only while a session with cups exists; recover otherwise.
    if (session == null || session.plan.cupCount == 0) {
        LaunchedEffect(Unit) { vm.handleBack() }
        return
    }

    val plan = session.plan
    val elapsedSec = elapsedMs / 1000
    val current = CuppingTimeline.stepAt(elapsedSec)
    var editingCup by remember { mutableStateOf<Int?>(null) }
    // The entry mode itself lives in the view model (session-scoped). The
    // expanded category is screen-local: returning re-collapses the list.
    var expandedField by rememberSaveable { mutableStateOf<String?>(null) }
    var descriptorTarget by remember { mutableStateOf<Pair<Int, RatingField>?>(null) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Rate the cups") },
                navigationIcon = {
                    IconButton(onClick = { vm.handleBack() }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    IconButton(onClick = { vm.openSettings(Screen.Ratings) }) {
                        Icon(Icons.Default.Settings, contentDescription = "Settings")
                    }
                },
            )
        },
        bottomBar = {
            // After Done, surface an explicit Save CTA so editing post-session
            // ratings has a clear confirmation; mid-session edits stay live in
            // the VM and the top Timeline | Rate switcher handles navigation.
            if (session.finished) {
                Surface(tonalElevation = 3.dp) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .padding(horizontal = 20.dp, vertical = 12.dp)
                    ) {
                        Button(
                            onClick = { vm.handleBack() },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text("Save ratings")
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
            LiveSessionModeSwitcher(
                isRatingTab = true,
                finished = session.finished,
                onSelectTimeline = { vm.handleBack() },
                onSelectRate = {},
                timelineLabel = if (session.isGuest) "Guide" else "Timeline",
            )
            Spacer(modifier = Modifier.height(12.dp))
            // Cupping complete: no "Current step" and no clock any more;
            // the timer stopped when Done was reached.
            if (!session.finished) {
                if (session.isGuest) {
                    val stages = CuppingTimeline.guestStages
                    val safeIndex = session.guestRoundIndex.coerceIn(0, stages.lastIndex)
                    GuestRoundBanner(
                        stage = stages[safeIndex],
                        stepNumber = safeIndex + 1,
                        totalSteps = stages.size,
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                } else if (!current.isLast) {
                    CompactTimerCard(elapsedSec = elapsedSec, current = current)
                    Spacer(modifier = Modifier.height(8.dp))
                }
            }
            // Rating entry mode. The choice is session-scoped VM state, so
            // it survives leaving and re-entering this screen; both modes
            // edit the same view-model ratings.
            val modeChipColors = FilterChipDefaults.filterChipColors(
                selectedContainerColor = MaterialTheme.colorScheme.primary,
                selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = ratingMode == RatingMode.BY_CATEGORY,
                    onClick = {
                        vm.setRatingMode(RatingMode.BY_CATEGORY)
                        expandedField = null
                    },
                    label = { Text(RatingMode.BY_CATEGORY.label) },
                    colors = modeChipColors,
                    modifier = Modifier.weight(1f),
                )
                FilterChip(
                    selected = ratingMode == RatingMode.BY_CUP,
                    onClick = { vm.setRatingMode(RatingMode.BY_CUP) },
                    label = { Text(RatingMode.BY_CUP.label) },
                    colors = modeChipColors,
                    modifier = Modifier.weight(1f),
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                if (ratingMode == RatingMode.BY_CUP) {
                    "Tap a cup to score it."
                } else {
                    "Tap a category to compare all cups. Tap a selected score again to clear it."
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(modifier = Modifier.height(8.dp))
            if (ratingMode == RatingMode.BY_CUP) {
                repeat(plan.cupCount) { cup ->
                    CupRow(
                        cup = cup,
                        plan = plan,
                        rating = ratings[cup],
                        onClick = { editingCup = cup },
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                }
            } else {
                RatingField.entries.filter { it != RatingField.DRY_AROMA }.forEach { field ->
                    CategoryRow(
                        plan = plan,
                        field = field,
                        ratings = ratings,
                        expanded = expandedField == field.name,
                        onToggle = {
                            expandedField =
                                if (expandedField == field.name) null else field.name
                        },
                        onScore = { cup, value -> vm.setCupRatingScore(cup, field, value) },
                        onEditDescriptors = { cup -> descriptorTarget = cup to field },
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                }
            }
            Spacer(modifier = Modifier.height(24.dp))
        }
    }

    editingCup?.let { cup ->
        CupRatingEditor(
            vm = vm,
            plan = plan,
            cup = cup,
            rating = ratings[cup],
            elapsedSec = elapsedSec,
            current = current,
            isGuest = session.isGuest,
            guestRoundIndex = session.guestRoundIndex,
            finished = session.finished,
            showScaTerms = scaQualityTerms,
            onDismiss = { editingCup = null },
        )
    }

    descriptorTarget?.let { (cup, field) ->
        DescriptorPickerModal(
            plan = plan,
            cup = cup,
            field = field,
            selectedIds = ratings[cup]?.descriptorsFor(field).orEmpty(),
            showScaTerms = scaQualityTerms,
            onToggle = { vm.toggleCupDescriptor(cup, field, it) },
            onClear = { vm.setCupDescriptors(cup, field, emptyList()) },
            onDismiss = { descriptorTarget = null },
        )
    }
}

/** Shared descriptor picker modal (Flavour Wheel or fixed-attribute quality dialog),
 *  strictly blind-safe and reused by both RatingsScreen and the guest guide. */
@Composable
internal fun DescriptorPickerModal(
    plan: CuppingPlan,
    cup: Int,
    field: RatingField,
    selectedIds: List<String>,
    showScaTerms: Boolean,
    onToggle: (String) -> Unit,
    onClear: () -> Unit,
    onDismiss: () -> Unit,
) {
    val coffee = plan.coffees.getOrNull(cup)
    val cupTitle = if (plan.blind) "Cup ${cup + 1}" else coffee?.displayName ?: "Cup ${cup + 1}"
    if (SensoryLexicon.usesFlavorWheel(field)) {
        FlavorWheelPickerDialog(
            field = field,
            cupTitle = cupTitle,
            selectedIds = selectedIds,
            onToggle = onToggle,
            onClear = onClear,
            onDismiss = onDismiss,
            showScaTerms = showScaTerms,
        )
    } else if (SensoryLexicon.supportsDescriptors(field)) {
        AttributeQualityDialog(
            field = field,
            cupTitle = cupTitle,
            selectedIds = selectedIds,
            onToggle = onToggle,
            onClear = onClear,
            onDismiss = onDismiss,
            showScaTerms = showScaTerms,
        )
    }
}

/** Compact timer summary: the person rating sees where the session is without
 *  leaving the Ratings tab. */
@Composable
private fun CompactTimerCard(elapsedSec: Long, current: CuppingStep) {
    val next = CuppingTimeline.nextStep(current)
    Card(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    "Current step",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    current.title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                next?.let {
                    Text(
                        "Next: ${it.title} in " +
                            CuppingMath.formatClock(CuppingTimeline.secondsUntil(elapsedSec, it)),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Text(
                CuppingMath.formatClock(elapsedSec),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.SemiBold,
            )
        }
    }
}

/** Slim live timer strip kept pinned at the top of the full-screen per-cup
 *  editor so the countdown stays visible while scoring or picking descriptors. */
@Composable
private fun EditorTimerStrip(elapsedSec: Long, current: CuppingStep) {
    val next = CuppingTimeline.nextStep(current)
    Surface(
        color = MaterialTheme.colorScheme.secondaryContainer,
        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    current.title,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                next?.let {
                    Text(
                        "Next in ${CuppingMath.formatClock(CuppingTimeline.secondsUntil(elapsedSec, it))}",
                        style = MaterialTheme.typography.labelSmall,
                    )
                }
            }
            Spacer(modifier = Modifier.width(12.dp))
            Text(
                CuppingMath.formatClock(elapsedSec),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
            )
        }
    }
}

/** Slim clock-free round reminder for a guest rating a joined session. */
@Composable
private fun GuestRoundBanner(
    stage: GuestTastingStage,
    stepNumber: Int,
    totalSteps: Int,
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "Step $stepNumber of $totalSteps",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    stage.tempHint,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                stage.title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                stage.focusLabel,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** Slim clock-free strip pinned at the top of the per-cup editor during a guest run. */
@Composable
private fun GuestRoundStrip(stage: GuestTastingStage) {
    Surface(
        color = MaterialTheme.colorScheme.secondaryContainer,
        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 8.dp),
        ) {
            Text(
                stage.title,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                stage.focusLabel,
                style = MaterialTheme.typography.labelSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** One cup in the timeline order. Blind rows show "Cup N" with a neutral,
 *  label-less swatch; content descriptions carry no identity either. */
@Composable
private fun CupRow(cup: Int, plan: CuppingPlan, rating: CupRating?, onClick: () -> Unit) {
    val coffee = plan.coffees.getOrNull(cup)
    Surface(
        shape = RoundedCornerShape(12.dp),
        tonalElevation = 2.dp,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (plan.blind) {
                SwatchCircle(colorArgb = CoffeeEntry.FALLBACK_COLOR, size = 40.dp)
            } else {
                SwatchCircle(
                    colorArgb = coffee?.colorArgb ?: CoffeeEntry.FALLBACK_COLOR,
                    insideText = coffee?.displayLabel,
                    size = 40.dp,
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    if (plan.blind) "Cup ${cup + 1}" else coffee?.displayName ?: "Cup ${cup + 1}",
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.SemiBold,
                )
                if (!plan.blind) {
                    Text(
                        "Position ${cup + 1}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            if (rating?.isRated == true) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                ) {
                    Text(
                        "Overall ${rating.overall ?: "-"}",
                        style = MaterialTheme.typography.labelLarge,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    )
                }
            } else {
                Text(
                    "Not rated",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/**
 * Full-screen per-cup editor: slim live timer strip, six informational 1–10
 * intensity bars with SCA/WCR quality descriptors, and the strictly manual
 * Overall (1–10). Tapping an unrated score sets it directly; tapping the
 * selected score clears it.
 */
@Composable
@OptIn(ExperimentalMaterial3Api::class)
private fun CupRatingEditor(
    vm: CuppingViewModel,
    plan: CuppingPlan,
    cup: Int,
    rating: CupRating?,
    elapsedSec: Long,
    current: CuppingStep,
    isGuest: Boolean,
    guestRoundIndex: Int,
    finished: Boolean,
    showScaTerms: Boolean,
    onDismiss: () -> Unit,
) {
    val coffee = plan.coffees.getOrNull(cup)
    val cupTitle = if (plan.blind) "Cup ${cup + 1}" else coffee?.displayName ?: "Cup ${cup + 1}"
    var wheelField by remember { mutableStateOf<RatingField?>(null) }
    var expandedQualityFields by remember { mutableStateOf<Set<RatingField>>(emptySet()) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = platformDialogProperties(),
    ) {
        Scaffold(
            modifier = Modifier.imePadding(),
            topBar = {
                Column {
                    TopAppBar(
                        title = { Text(cupTitle) },
                        navigationIcon = {
                            IconButton(onClick = onDismiss) {
                                Icon(Icons.Default.Close, contentDescription = "Close")
                            }
                        },
                    )
                    if (!finished) {
                        if (isGuest) {
                            val stages = CuppingTimeline.guestStages
                            val stage = stages[guestRoundIndex.coerceIn(0, stages.lastIndex)]
                            GuestRoundStrip(stage = stage)
                        } else if (!current.isLast) {
                            EditorTimerStrip(elapsedSec = elapsedSec, current = current)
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
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    "Attributes",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    "Dry aroma from preparation: " +
                        (rating?.dryAroma?.let { "$it / 10" } ?: "not rated"),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp),
                )
                val dryDescriptors = rating?.descriptorsFor(RatingField.DRY_AROMA).orEmpty()
                if (dryDescriptors.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(4.dp))
                    DescriptorChipRow(selectedIds = dryDescriptors)
                }
                Text(
                    "Tap a score to set intensity, or tap again to clear.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp, bottom = 8.dp),
                )
                RatingField.entries
                    .filter { it != RatingField.DRY_AROMA && it != RatingField.OVERALL }
                    .forEach { field ->
                        val selectedDescriptors = rating?.descriptorsFor(field).orEmpty()
                        AttributeScoreRow(
                            label = field.label,
                            value = rating?.scoreFor(field),
                            onValueChange = { vm.setCupRatingScore(cup, field, it) },
                        )
                        if (SensoryLexicon.usesFlavorWheel(field)) {
                            DescriptorChipRow(
                                selectedIds = selectedDescriptors,
                                actionLabel = if (selectedDescriptors.isEmpty()) "Flavour wheel" else "Edit",
                                onActionClick = { wheelField = field },
                                modifier = Modifier.padding(bottom = 8.dp),
                            )
                        } else if (SensoryLexicon.supportsDescriptors(field)) {
                            val isExpanded = field in expandedQualityFields
                            if (!isExpanded) {
                                DescriptorChipRow(
                                    selectedIds = selectedDescriptors,
                                    actionLabel = if (selectedDescriptors.isEmpty()) "Quality" else "Edit",
                                    onActionClick = { expandedQualityFields = expandedQualityFields + field },
                                    modifier = Modifier.padding(bottom = 8.dp),
                                )
                            } else {
                                Column(modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text(
                                            "Quality descriptors",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.weight(1f),
                                        )
                                        TextButton(
                                            onClick = { expandedQualityFields = expandedQualityFields - field },
                                        ) {
                                            Text("Done")
                                        }
                                    }
                                    AttributeQualityPicker(
                                        field = field,
                                        selectedIds = selectedDescriptors,
                                        onToggle = { vm.toggleCupDescriptor(cup, field, it) },
                                        showScaTerms = showScaTerms,
                                    )
                                }
                            }
                        }
                    }
                Spacer(modifier = Modifier.height(16.dp))
                Text(
                    "Overall",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                AttributeScoreRow(
                    label = "Overall",
                    value = rating?.scoreFor(RatingField.OVERALL),
                    onValueChange = { vm.setCupRatingScore(cup, RatingField.OVERALL, it) },
                )
                Spacer(modifier = Modifier.height(16.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { vm.clearCupRating(cup) }) {
                        Text("Clear rating")
                    }
                    Button(onClick = onDismiss) {
                        Text("Done")
                    }
                }
                Spacer(modifier = Modifier.height(24.dp))
            }
        }
    }

    wheelField?.let { field ->
        FlavorWheelPickerDialog(
            field = field,
            cupTitle = cupTitle,
            selectedIds = rating?.descriptorsFor(field).orEmpty(),
            onToggle = { vm.toggleCupDescriptor(cup, field, it) },
            onClear = { vm.setCupDescriptors(cup, field, emptyList()) },
            onDismiss = { wheelField = null },
            showScaTerms = showScaTerms,
        )
    }
}

@Composable
private fun AttributeScoreRow(
    label: String,
    value: Int?,
    onValueChange: (Int?) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                label,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.weight(1f),
            )
            Text(
                value?.let { "$it / 10" } ?: "Not rated",
                style = MaterialTheme.typography.labelMedium,
                color = if (value != null) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                fontWeight = if (value != null) FontWeight.SemiBold else FontWeight.Normal,
            )
        }
        Spacer(modifier = Modifier.height(6.dp))
        ScorePickerBar(
            value = value,
            onValueChange = onValueChange,
            labelForAccessibility = label,
        )
    }
}

/**
 * One category in "By category" mode (also reused on the guest tasting guide
 * for each round's suggested attributes). Collapsed, it shows the category
 * name and how many cups already have a score or descriptor; expanding reveals
 * one 1–10 score bar and quality picker per cup so a single attribute can be
 * compared across cups.
 */
@Composable
internal fun CategoryRow(
    plan: CuppingPlan,
    field: RatingField,
    ratings: Map<Int, CupRating>,
    expanded: Boolean,
    onToggle: () -> Unit,
    onScore: (cup: Int, value: Int?) -> Unit,
    onEditDescriptors: (cup: Int) -> Unit,
) {
    val ratedCount = (0 until plan.cupCount).count { cup ->
        val r = ratings[cup]
        r?.scoreFor(field) != null || r?.descriptorsFor(field)?.isNotEmpty() == true
    }
    Surface(
        shape = RoundedCornerShape(12.dp),
        tonalElevation = 2.dp,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onToggle),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    field.label,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f),
                )
                if (ratedCount == 0) {
                    Text(
                        "Not rated",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                    ) {
                        Text(
                            "$ratedCount/${plan.cupCount}",
                            style = MaterialTheme.typography.labelLarge,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        )
                    }
                }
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
            AnimatedVisibility(visible = expanded) {
                Column(
                    modifier = Modifier.padding(start = 12.dp, end = 12.dp, bottom = 12.dp),
                ) {
                    repeat(plan.cupCount) { cup ->
                        val coffee = plan.coffees.getOrNull(cup)
                        val name = if (plan.blind) "Cup ${cup + 1}"
                        else coffee?.displayName ?: "Cup ${cup + 1}"
                        CategoryCupPicker(
                            name = name,
                            field = field,
                            value = ratings[cup]?.scoreFor(field),
                            descriptors = ratings[cup]?.descriptorsFor(field).orEmpty(),
                            onValueChange = { onScore(cup, it) },
                            onEditDescriptors = if (SensoryLexicon.supportsDescriptors(field)) {
                                { onEditDescriptors(cup) }
                            } else {
                                null
                            },
                            swatch = {
                                // Blind rows keep the neutral, label-less swatch.
                                if (plan.blind) {
                                    SwatchCircle(CoffeeEntry.FALLBACK_COLOR, size = 32.dp)
                                } else {
                                    SwatchCircle(
                                        colorArgb = coffee?.colorArgb
                                            ?: CoffeeEntry.FALLBACK_COLOR,
                                        insideText = coffee?.displayLabel,
                                        size = 32.dp,
                                    )
                                }
                            },
                        )
                    }
                }
            }
        }
    }
}

/** One cup's row inside an expanded category: swatch, name, score summary,
 *  full-width 1–10 score picker bar, and per-attribute quality chips. */
@Composable
private fun CategoryCupPicker(
    name: String,
    field: RatingField,
    value: Int?,
    descriptors: List<String>,
    onValueChange: (Int?) -> Unit,
    onEditDescriptors: (() -> Unit)?,
    swatch: @Composable () -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            swatch()
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                name,
                style = MaterialTheme.typography.bodyLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                value?.let { "$it / 10" } ?: "-",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = if (value != null) FontWeight.SemiBold else FontWeight.Normal,
                color = if (value != null) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
            )
        }
        Spacer(modifier = Modifier.height(6.dp))
        ScorePickerBar(
            value = value,
            onValueChange = onValueChange,
            labelForAccessibility = "${field.label} for $name",
        )
        if (onEditDescriptors != null) {
            Spacer(modifier = Modifier.height(6.dp))
            DescriptorChipRow(
                selectedIds = descriptors,
                actionLabel = if (descriptors.isEmpty()) {
                    if (SensoryLexicon.usesFlavorWheel(field)) "Flavour wheel" else "Quality"
                } else {
                    "Edit"
                },
                onActionClick = onEditDescriptors,
            )
        }
    }
}

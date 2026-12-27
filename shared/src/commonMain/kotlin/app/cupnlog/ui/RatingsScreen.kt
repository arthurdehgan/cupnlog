package app.cupnlog.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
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
import app.cupnlog.ui.components.DescriptorChipRow
import app.cupnlog.ui.components.FlavorWheelPickerDialog
import app.cupnlog.ui.components.LiveSessionModeSwitcher
import app.cupnlog.ui.components.ScorePickerBar
import app.cupnlog.ui.components.SwatchCircle

/**
 * Full Scorecard for a live or just-finished session, reachable via the top
 * `Timeline | Scorecard` or `Summary | Scorecard` switcher.
 */
@Composable
fun RatingsScreen(vm: CuppingViewModel) {
    val live by vm.live.collectAsState()
    val elapsedMs by vm.elapsedMs.collectAsState()
    val ratings by vm.myRatings.collectAsState()
    val ratingMode by vm.ratingMode.collectAsState()
    val scaQualityTerms by vm.scaQualityTerms.collectAsState()
    val history by vm.history.collectAsState()
    val session = live

    if (session == null || session.plan.cupCount == 0) {
        LaunchedEffect(Unit) { vm.handleBack() }
        return
    }

    val savedRow = history.firstOrNull { it.id == session.savedSessionId }
    val blindHidden = session.plan.blind && savedRow?.revealedAtMs == null
    val effectivePlan = if (savedRow != null) {
        session.plan.copy(coffees = savedRow.plan.coffees)
    } else {
        session.plan
    }
    val elapsedSec = elapsedMs / 1000
    val currentStep = CuppingTimeline.stepAt(elapsedSec)

    ScorecardScaffold(
        title = "Scorecard",
        plan = effectivePlan,
        blindHidden = blindHidden,
        ratings = ratings,
        ratingMode = ratingMode,
        showScaTerms = scaQualityTerms,
        showLiveSwitcher = true,
        finished = session.finished,
        isGuest = session.isGuest,
        timerStarted = session.startedAtMs != null,
        guestRoundIndex = session.guestRoundIndex,
        elapsedSec = elapsedSec,
        currentStep = currentStep,
        bannerText = null,
        showSaveButton = session.finished,
        onBack = { vm.handleBack() },
        onOpenSettings = { vm.openSettings(Screen.Ratings) },
        onSelectMode = { vm.setRatingMode(it) },
        onScore = { cup, field, value -> vm.setCupRatingScore(cup, field, value) },
        onToggleDescriptor = { cup, field, id -> vm.toggleCupDescriptor(cup, field, id) },
        onSetDescriptors = { cup, field, ids -> vm.setCupDescriptors(cup, field, ids) },
        onClearCup = { vm.clearCupRating(it) },
        onSave = { vm.handleBack() },
    )
}

/**
 * Post-session Scorecard for editing this device's own ratings on a completed
 * session from History Detail (`Edit mine`).
 */
@Composable
fun EditSavedRatingsScreen(vm: CuppingViewModel, sessionId: String) {
    val history by vm.history.collectAsState()
    val ratings by vm.editingSavedRatings.collectAsState()
    val ratingMode by vm.ratingMode.collectAsState()
    val scaQualityTerms by vm.scaQualityTerms.collectAsState()
    val screen by vm.screen.collectAsState()
    val currentEditScreen = (screen as? Screen.EditSavedRatings)
        ?.takeIf { it.sessionId == sessionId }
        ?: Screen.EditSavedRatings(sessionId)
    val session = history.firstOrNull { it.id == sessionId }

    if (session == null || session.plan.cupCount == 0) {
        LaunchedEffect(Unit) { vm.handleBack() }
        return
    }

    val blindHidden = session.blind && session.revealedAtMs == null
    val cupCount = session.plan.cupCount

    ScorecardScaffold(
        title = "Scorecard",
        plan = session.plan,
        blindHidden = blindHidden,
        ratings = ratings,
        ratingMode = ratingMode,
        showScaTerms = scaQualityTerms,
        showLiveSwitcher = false,
        finished = true,
        isGuest = false,
        timerStarted = true,
        guestRoundIndex = 0,
        elapsedSec = 0L,
        currentStep = CuppingTimeline.steps.last(),
        bannerText = "Editing saved ratings",
        showSaveButton = true,
        onBack = { vm.handleBack() },
        onOpenSettings = { vm.openSettings(currentEditScreen) },
        onSelectMode = { vm.setRatingMode(it) },
        onScore = { cup, field, value -> vm.setSavedRatingScore(cupCount, cup, field, value) },
        onToggleDescriptor = { cup, field, id -> vm.toggleSavedRatingDescriptor(cupCount, cup, field, id) },
        onSetDescriptors = { cup, field, ids -> vm.setSavedRatingDescriptors(cupCount, cup, field, ids) },
        onClearCup = { vm.clearSavedRating(it) },
        onSave = { vm.saveEditedRatings(sessionId) },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ScorecardScaffold(
    title: String,
    plan: CuppingPlan,
    blindHidden: Boolean,
    ratings: Map<Int, CupRating>,
    ratingMode: RatingMode,
    showScaTerms: Boolean,
    showLiveSwitcher: Boolean,
    finished: Boolean,
    isGuest: Boolean,
    timerStarted: Boolean,
    guestRoundIndex: Int,
    elapsedSec: Long,
    currentStep: CuppingStep,
    bannerText: String?,
    showSaveButton: Boolean,
    onBack: () -> Unit,
    onOpenSettings: () -> Unit,
    onSelectMode: (RatingMode) -> Unit,
    onScore: (cup: Int, field: RatingField, value: Int?) -> Unit,
    onToggleDescriptor: (cup: Int, field: RatingField, id: String) -> Unit,
    onSetDescriptors: (cup: Int, field: RatingField, ids: List<String>) -> Unit,
    onClearCup: (cup: Int) -> Unit,
    onSave: () -> Unit,
) {
    var selectedCup by rememberSaveable { mutableStateOf(0) }
    val safeCup = selectedCup.coerceIn(0, (plan.cupCount - 1).coerceAtLeast(0))
    var expandedField by rememberSaveable { mutableStateOf<String?>(null) }
    var descriptorTarget by remember { mutableStateOf<Pair<Int, RatingField>?>(null) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(title) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    IconButton(onClick = onOpenSettings) {
                        Icon(Icons.Default.Settings, contentDescription = "Settings")
                    }
                },
            )
        },
        bottomBar = {
            if (showSaveButton) {
                Surface(color = MaterialTheme.colorScheme.surfaceContainerLow) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .navigationBarsPadding()
                                .padding(horizontal = 20.dp, vertical = 12.dp),
                        ) {
                            Button(
                                onClick = onSave,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(50.dp),
                            ) {
                                Text("Save ratings", fontWeight = FontWeight.Bold)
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
                .padding(horizontal = 16.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (showLiveSwitcher) {
                LiveSessionModeSwitcher(
                    isRatingTab = true,
                    finished = finished,
                    onSelectTimeline = onBack,
                    onSelectRate = {},
                    timelineLabel = if (isGuest) "Guide" else "Timeline",
                )
            }

            if (bannerText != null) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = bannerText,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                    )
                }
            }

            if (!finished) {
                if (isGuest) {
                    val stages = CuppingTimeline.guestStages
                    val safeIndex = guestRoundIndex.coerceIn(0, stages.lastIndex)
                    GuestRoundBanner(
                        stage = stages[safeIndex],
                        stepNumber = safeIndex + 1,
                        totalSteps = stages.size,
                    )
                } else if (!timerStarted) {
                    PrePourBanner()
                } else if (!currentStep.isLast) {
                    CompactTimerCard(elapsedSec = elapsedSec, current = currentStep)
                }
            }

            val modeChipColors = FilterChipDefaults.filterChipColors(
                selectedContainerColor = MaterialTheme.colorScheme.primary,
                selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                FilterChip(
                    selected = ratingMode == RatingMode.BY_CUP,
                    onClick = { onSelectMode(RatingMode.BY_CUP) },
                    label = {
                        Text(
                            RatingMode.BY_CUP.label,
                            modifier = Modifier.fillMaxWidth(),
                            textAlign = TextAlign.Center,
                        )
                    },
                    colors = modeChipColors,
                    modifier = Modifier.weight(1f),
                )
                FilterChip(
                    selected = ratingMode == RatingMode.BY_CATEGORY,
                    onClick = {
                        onSelectMode(RatingMode.BY_CATEGORY)
                        expandedField = null
                    },
                    label = {
                        Text(
                            RatingMode.BY_CATEGORY.label,
                            modifier = Modifier.fillMaxWidth(),
                            textAlign = TextAlign.Center,
                        )
                    },
                    colors = modeChipColors,
                    modifier = Modifier.weight(1f),
                )
            }

            if (ratingMode == RatingMode.BY_CUP) {
                PinnedCupSwitcherRow(
                    plan = plan,
                    blindHidden = blindHidden,
                    selectedCup = safeCup,
                    ratings = ratings,
                    onSelectCup = { selectedCup = it },
                )

                val rating = ratings[safeCup]
                val cupLabelForA11y = if (blindHidden) {
                    "Cup ${safeCup + 1}"
                } else {
                    plan.coffees.getOrNull(safeCup)?.displayName ?: "Cup ${safeCup + 1}"
                }

                RatingField.entries
                    .filter { it != RatingField.OVERALL }
                    .forEach { field ->
                        InlineAttributeCard(
                            field = field,
                            score = rating?.scoreFor(field),
                            descriptors = rating?.descriptorsFor(field).orEmpty(),
                            cupLabelForA11y = cupLabelForA11y,
                            onScore = { onScore(safeCup, field, it) },
                            onOpenDescriptors = { descriptorTarget = safeCup to field },
                            onRemoveDescriptor = { onToggleDescriptor(safeCup, field, it) },
                        )
                    }

                // Overall is strictly manual and displayed in its own primary-bordered card.
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLowest,
                    border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 11.dp, vertical = 9.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                "Overall (Manual)",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                            )
                            Text(
                                text = rating?.overall?.let { "$it / 10" } ?: "- / 10",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                        ScorePickerBar(
                            value = rating?.overall,
                            onValueChange = { onScore(safeCup, RatingField.OVERALL, it) },
                            labelForAccessibility = "Overall for $cupLabelForA11y",
                        )
                    }
                }

                if (rating?.isRated == true) {
                    OutlinedButton(
                        onClick = { onClearCup(safeCup) },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("Clear rating for $cupLabelForA11y")
                    }
                }
            } else {
                Text(
                    "Tap a category to compare all cups. Tap a selected score again to clear it.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                RatingField.entries.forEach { field ->
                    CategoryRow(
                        plan = plan,
                        blindHidden = blindHidden,
                        field = field,
                        ratings = ratings,
                        expanded = expandedField == field.name,
                        onToggle = {
                            expandedField = if (expandedField == field.name) null else field.name
                        },
                        onScore = { cup, value -> onScore(cup, field, value) },
                        onEditDescriptors = { cup -> descriptorTarget = cup to field },
                        onRemoveDescriptor = { cup, id -> onToggleDescriptor(cup, field, id) },
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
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
            blindHidden = blindHidden,
        )
    }
}

@Composable
private fun PinnedCupSwitcherRow(
    plan: CuppingPlan,
    blindHidden: Boolean,
    selectedCup: Int,
    ratings: Map<Int, CupRating>,
    onSelectCup: (Int) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        repeat(plan.cupCount) { cup ->
            val coffee = plan.coffees.getOrNull(cup)
            val rating = ratings[cup]
            val isSelected = cup == selectedCup
            val accentColor = if (blindHidden) {
                MaterialTheme.colorScheme.primary
            } else {
                Color(coffee?.colorArgb ?: CoffeeEntry.FALLBACK_COLOR)
            }
            Surface(
                onClick = { onSelectCup(cup) },
                shape = RoundedCornerShape(12.dp),
                color = if (isSelected) {
                    MaterialTheme.colorScheme.surfaceContainerLowest
                } else {
                    MaterialTheme.colorScheme.surfaceContainerLow
                },
                border = BorderStroke(
                    width = if (isSelected) 2.dp else 1.dp,
                    color = if (isSelected) accentColor else MaterialTheme.colorScheme.outlineVariant,
                ),
                modifier = Modifier.widthIn(min = 78.dp),
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    val overall = rating?.overall
                    if (blindHidden) {
                        Text(
                            text = "Cup ${cup + 1}",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                        )
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = if (overall != null) {
                                MaterialTheme.colorScheme.primaryContainer
                            } else {
                                MaterialTheme.colorScheme.surfaceContainerHigh
                            },
                            contentColor = if (overall != null) {
                                MaterialTheme.colorScheme.onPrimaryContainer
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                        ) {
                            Text(
                                text = overall?.let { "$it/10" } ?: "-",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                            )
                        }
                    } else {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            SwatchCircle(
                                colorArgb = coffee?.colorArgb ?: CoffeeEntry.FALLBACK_COLOR,
                                insideText = coffee?.displayLabel,
                                size = 20.dp,
                            )
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = if (overall != null) {
                                    MaterialTheme.colorScheme.primaryContainer
                                } else {
                                    MaterialTheme.colorScheme.surfaceContainerHigh
                                },
                                contentColor = if (overall != null) {
                                    MaterialTheme.colorScheme.onPrimaryContainer
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                            ) {
                                Text(
                                    text = overall?.let { "$it/10" } ?: "-",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                )
                            }
                        }
                        Text(
                            text = coffee?.displayName?.substringBefore(" ").orEmpty().ifBlank { "Cup ${cup + 1}" },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun InlineAttributeCard(
    field: RatingField,
    score: Int?,
    descriptors: List<String>,
    cupLabelForA11y: String,
    onScore: (Int?) -> Unit,
    onOpenDescriptors: () -> Unit,
    onRemoveDescriptor: (String) -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = field.label,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = score?.let { "$it / 10" } ?: "Not rated",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = if (score != null) FontWeight.Bold else FontWeight.Normal,
                    color = if (score != null) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                )
            }
            ScorePickerBar(
                value = score,
                onValueChange = onScore,
                labelForAccessibility = "${field.label} for $cupLabelForA11y",
            )
            if (SensoryLexicon.supportsDescriptors(field)) {
                val promptLabel = if (SensoryLexicon.usesFlavorWheel(field)) {
                    "Pick Flavour Wheel"
                } else {
                    "Pick ${field.label} quality"
                }
                DescriptorChipRow(
                    selectedIds = descriptors,
                    actionLabel = promptLabel,
                    onActionClick = onOpenDescriptors,
                    onRemove = onRemoveDescriptor,
                )
            }
        }
    }
}

/** Shared descriptor picker modal (Flavour Wheel or fixed-attribute quality dialog),
 *  strictly blind-safe and reused across live timeline and scorecard screens. */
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
    blindHidden: Boolean = plan.blind,
) {
    val coffee = plan.coffees.getOrNull(cup)
    val cupTitle = if (blindHidden) "Cup ${cup + 1}" else coffee?.displayName ?: "Cup ${cup + 1}"
    if (SensoryLexicon.usesFlavorWheel(field)) {
        FlavorWheelPickerDialog(
            field = field,
            cupTitle = cupTitle,
            selectedIds = selectedIds,
            onToggle = onToggle,
            onClear = onClear,
            onDismiss = onDismiss,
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

@Composable
private fun PrePourBanner() {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    CuppingTimeline.dryAromaStep.title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    "Timer starts when you pour (0:00)",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Text(
                "Untimed",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun CompactTimerCard(elapsedSec: Long, current: CuppingStep) {
    val next = CuppingTimeline.nextStep(current)
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    current.title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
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
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
            )
        }
    }
}

@Composable
private fun GuestRoundBanner(
    stage: GuestTastingStage,
    stepNumber: Int,
    totalSteps: Int,
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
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

@Composable
internal fun CategoryRow(
    plan: CuppingPlan,
    field: RatingField,
    ratings: Map<Int, CupRating>,
    expanded: Boolean,
    onToggle: () -> Unit,
    onScore: (cup: Int, value: Int?) -> Unit,
    onEditDescriptors: (cup: Int) -> Unit,
    onRemoveDescriptor: ((cup: Int, id: String) -> Unit)? = null,
    blindHidden: Boolean = plan.blind,
) {
    val ratedCount = (0 until plan.cupCount).count { cup ->
        val r = ratings[cup]
        r?.scoreFor(field) != null || r?.descriptorsFor(field)?.isNotEmpty() == true
    }
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = if (expanded) {
            MaterialTheme.colorScheme.surfaceContainerLowest
        } else {
            MaterialTheme.colorScheme.surfaceContainerLow
        },
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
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
                    style = MaterialTheme.typography.titleSmall,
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
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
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
                    modifier = Modifier.padding(start = 12.dp, end = 12.dp, bottom = 10.dp),
                ) {
                    repeat(plan.cupCount) { cup ->
                        val coffee = plan.coffees.getOrNull(cup)
                        val name = if (blindHidden) "Cup ${cup + 1}"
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
                            onRemoveDescriptor = onRemoveDescriptor?.let { cb -> { id -> cb(cup, id) } },
                            swatch = {
                                if (blindHidden) {
                                    SwatchCircle(CoffeeEntry.FALLBACK_COLOR, size = 28.dp)
                                } else {
                                    SwatchCircle(
                                        colorArgb = coffee?.colorArgb ?: CoffeeEntry.FALLBACK_COLOR,
                                        insideText = coffee?.displayLabel,
                                        size = 28.dp,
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

@Composable
private fun CategoryCupPicker(
    name: String,
    field: RatingField,
    value: Int?,
    descriptors: List<String>,
    onValueChange: (Int?) -> Unit,
    onEditDescriptors: (() -> Unit)?,
    onRemoveDescriptor: ((String) -> Unit)?,
    swatch: @Composable () -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth().padding(vertical = 5.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            swatch()
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                name,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                value?.let { "$it / 10" } ?: "-",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = if (value != null) FontWeight.Bold else FontWeight.Normal,
                color = if (value != null) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
            )
        }
        Spacer(modifier = Modifier.height(5.dp))
        ScorePickerBar(
            value = value,
            onValueChange = onValueChange,
            labelForAccessibility = "${field.label} for $name",
        )
        if (onEditDescriptors != null) {
            Spacer(modifier = Modifier.height(5.dp))
            DescriptorChipRow(
                selectedIds = descriptors,
                actionLabel = if (SensoryLexicon.usesFlavorWheel(field)) "Pick Flavour Wheel" else "Pick ${field.label} quality",
                onActionClick = onEditDescriptors,
                onRemove = onRemoveDescriptor,
            )
        }
    }
}

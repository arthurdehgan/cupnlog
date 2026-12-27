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
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.cupnlog.data.CoffeeEntry
import app.cupnlog.data.ShareCodec
import app.cupnlog.data.isRated
import app.cupnlog.ui.components.BottomActionBar
import app.cupnlog.ui.components.SectionEyebrow
import app.cupnlog.ui.components.SwatchCircle
import app.cupnlog.ui.components.sessionSummary

/**
 * Phase 3 confirm preview: shows exactly what an incoming link / scan / paste
 * carries: host name when known, what would be saved, and asks. Nothing is
 * auto-saved, auto-started or auto-revealed, ever. Blind previews render
 * "Cup 1…N" only; the payload carries identities, but showing them here
 * would spoil the joiner's own blind tasting before it starts.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ImportPreviewScreen(vm: CuppingViewModel) {
    val incoming by vm.incoming.collectAsState()
    val history by vm.history.collectAsState()

    val topBarTitle = when (incoming) {
        is CuppingViewModel.IncomingShare.Setup -> "Incoming setup"
        is CuppingViewModel.IncomingShare.Ratings -> "Incoming ratings"
        is CuppingViewModel.IncomingShare.GroupResults -> "Merged results"
        is CuppingViewModel.IncomingShare.Error, null -> "Import code"
    }

    val confirmLabel = when (val share = incoming) {
        is CuppingViewModel.IncomingShare.Setup -> "Add to saved setups"
        is CuppingViewModel.IncomingShare.Ratings -> {
            val matched = history.any {
                it.id == share.ratings.hostSessionId || it.sessionRef == share.ratings.hostSessionId
            }
            if (matched) "Add to this session" else null
        }
        is CuppingViewModel.IncomingShare.GroupResults -> {
            val matched = history.any {
                it.id == share.results.hostSessionId || it.sessionRef == share.results.hostSessionId
            }
            if (matched) "Add to my session" else null
        }
        is CuppingViewModel.IncomingShare.Error, null -> null
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(topBarTitle) },
                navigationIcon = {
                    IconButton(onClick = { vm.dismissImport() }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
            )
        },
        bottomBar = {
            if (incoming != null) {
                BottomActionBar {
                    if (confirmLabel != null) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            FilledTonalButton(
                                onClick = { vm.dismissImport() },
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(50.dp),
                            ) {
                                Text("Cancel", fontWeight = FontWeight.SemiBold)
                            }
                            Button(
                                onClick = { vm.confirmImport() },
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .weight(1.4f)
                                    .height(50.dp),
                            ) {
                                Text(
                                    confirmLabel,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    } else {
                        Button(
                            onClick = { vm.dismissImport() },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp),
                        ) {
                            Text("OK", fontWeight = FontWeight.Bold)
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
            Spacer(modifier = Modifier.height(6.dp))
            when (val share = incoming) {
                null -> {
                    // Transient (navigating away); nothing to confirm.
                }

                is CuppingViewModel.IncomingShare.Error -> {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Text(
                                "Can't open this code",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                share.error.message,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }

                is CuppingViewModel.IncomingShare.Setup -> {
                    val setup = share.setup
                    if (setup.hostName.isNotBlank()) {
                        SectionEyebrow("From ${setup.hostName}")
                        Spacer(modifier = Modifier.height(4.dp))
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            if (setup.blind) {
                                "Blind setup \u00b7 ${setup.cupCount} cup" +
                                    if (setup.cupCount == 1) "" else "s"
                            } else {
                                setup.sessionName.ifBlank {
                                    "Cupping \u00b7 ${setup.cupCount} cup" +
                                        if (setup.cupCount == 1) "" else "s"
                                }
                            },
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.weight(1f),
                        )
                        if (setup.blind) {
                            Spacer(modifier = Modifier.width(8.dp))
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.secondaryContainer,
                                contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.VisibilityOff,
                                        contentDescription = null,
                                        modifier = Modifier.size(12.dp),
                                    )
                                    Text(
                                        "Blind",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                    )
                                }
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        sessionSummary(setup.cupCount, setup.cupSizeMl),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(modifier = Modifier.height(16.dp))

                    SectionEyebrow("Coffees on table (${setup.cupCount})")
                    Spacer(modifier = Modifier.height(8.dp))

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
                            if (setup.blind) {
                                // The payload carries identities, but the
                                // preview deliberately shows positions only:
                                // reading the names here would spoil the
                                // joiner's own blind tasting before it starts.
                                Text(
                                    "Names stay hidden until after the cupping.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Spacer(modifier = Modifier.height(12.dp))
                                repeat(setup.cupCount) { index ->
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        SwatchCircle(
                                            colorArgb = CoffeeEntry.FALLBACK_COLOR,
                                            size = 32.dp,
                                        )
                                        Spacer(modifier = Modifier.width(12.dp))
                                        Text(
                                            "Cup ${index + 1}",
                                            style = MaterialTheme.typography.bodyLarge,
                                            fontWeight = FontWeight.Medium,
                                        )
                                    }
                                    if (index != setup.cupCount - 1) {
                                        HorizontalDivider(
                                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                                            modifier = Modifier.padding(vertical = 10.dp),
                                        )
                                    }
                                }
                            } else {
                                setup.coffees.forEachIndexed { index, coffee ->
                                    CupPreviewLine(index = index, coffee = coffee)
                                    if (index != setup.coffees.size - 1) {
                                        HorizontalDivider(
                                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                                            modifier = Modifier.padding(vertical = 10.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                is CuppingViewModel.IncomingShare.Ratings -> {
                    val ratings = share.ratings
                    val session = history.firstOrNull {
                        it.id == ratings.hostSessionId || it.sessionRef == ratings.hostSessionId
                    }
                    if (session == null) {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(modifier = Modifier.padding(16.dp)) {
                                Text(
                                    "Can't add these ratings",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    ShareCodec.ShareError.DIFFERENT_EVENT.message,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    } else {
                        if (ratings.raterName.isNotBlank()) {
                            SectionEyebrow("From ${ratings.raterName}")
                            Spacer(modifier = Modifier.height(4.dp))
                        }
                        Text(
                            session.plan.sessionName.ifBlank {
                                "Cupping \u00b7 ${session.plan.cupCount} cup" +
                                    if (session.plan.cupCount == 1) "" else "s"
                            },
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold,
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        val cups = ratings.ratings.count { it.isRated }
                        val descriptorCount = ratings.ratings.sumOf { r ->
                            r.descriptors.values.sumOf { it.size }
                        }
                        Text(
                            buildString {
                                append(cups).append(" cup").append(if (cups == 1) "" else "s")
                                    .append(" rated")
                                if (descriptorCount > 0) {
                                    append(" \u00b7 ").append(descriptorCount)
                                        .append(" descriptor").append(if (descriptorCount == 1) "" else "s")
                                }
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(modifier = Modifier.height(16.dp))
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                "These scores replace any earlier set from ${ratings.raterName.ifBlank { "this taster" }}.",
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.padding(16.dp),
                            )
                        }
                    }
                }

                is CuppingViewModel.IncomingShare.GroupResults -> {
                    val results = share.results
                    val session = history.firstOrNull {
                        it.id == results.hostSessionId || it.sessionRef == results.hostSessionId
                    }
                    if (session == null) {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(modifier = Modifier.padding(16.dp)) {
                                Text(
                                    "Can't add these results",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    ShareCodec.ShareError.DIFFERENT_EVENT.message,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    } else {
                        val raterCount = results.ratings.map { it.raterId }.distinct().size
                        Text(
                            "Merged results",
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold,
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            "$raterCount rater${if (raterCount == 1) "" else "s"}" +
                                " \u00b7 ${results.ratings.size} score entr${if (results.ratings.size == 1) "y" else "ies"}" +
                                if (results.revealed) " \u00b7 identities included" else "",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(modifier = Modifier.height(16.dp))
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                if (results.revealed) {
                                    "Coffee identities from the host will be added unless " +
                                        "you have already identified this copy."
                                } else {
                                    "You can identify cups on your own; the host may also " +
                                        "include a reveal."
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.padding(16.dp),
                            )
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(20.dp))
        }
    }
}

/** One preview line with colour swatch and name (non-blind setups only). */
@Composable
private fun CupPreviewLine(index: Int, coffee: CoffeeEntry) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        SwatchCircle(
            colorArgb = coffee.colorArgb,
            insideText = coffee.displayLabel,
            size = 32.dp,
        )
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                if (coffee.name.isBlank()) "Unnamed coffee" else coffee.name,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.SemiBold,
                color = if (coffee.name.isBlank()) {
                    MaterialTheme.colorScheme.onSurfaceVariant
                } else {
                    MaterialTheme.colorScheme.onSurface
                },
            )
            Text(
                if (coffee.displayRoaster.isNotBlank()) {
                    "${coffee.displayRoaster} \u00b7 Cup ${index + 1}"
                } else {
                    "Cup ${index + 1}"
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

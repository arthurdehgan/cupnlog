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
import androidx.compose.material.icons.filled.QrCodeScanner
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
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.cupnlog.data.NearbyExchange
import app.cupnlog.data.rememberNearbyExchange
import app.cupnlog.data.ShareCodec
import app.cupnlog.data.isRated
import app.cupnlog.data.nearbyRuntimePermissions
import app.cupnlog.ui.components.BottomActionBar
import app.cupnlog.ui.components.SectionEyebrow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.flow.updateAndGet

/**
 * Phase 4 host side: collect each taster's ratings over the wireless exchange
 * (Nearby). The host advertises, tasters connect and send their ratings once at
 * the end of the cupping, and the host confirms each one into the session.
 * The QR scanner / paste is always available as the fallback, and "Show merged
 * results" broadcasts the comparison back to any still-connected tasters (plus
 * a QR for those that dropped off).
 *
 * Confirm rule (same invariant as the ImportPreview path, different surface):
 * a wireless payload is never applied on arrival; it lands in a card and is
 * merged only when the host taps Add. Re-submission replaces the pending set
 * for that rater (replace-per-`raterId`, matching the merge itself).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CollectRatingsScreen(vm: CuppingViewModel, sessionId: String, returnTo: Screen) {
    val history by vm.history.collectAsState()
    val myName by vm.myName.collectAsState()
    val session = history.firstOrNull { it.id == sessionId }

    val state = vm.hostExchangeState
    val exchange = rememberNearbyExchange()
    val status by state.status.collectAsState()
    val connected by state.connected.collectAsState()
    val pending by state.pending.collectAsState()
    val results by state.resultsEncode.collectAsState()

    val listener = remember(sessionId) {
        object : NearbyExchange.Listener {
            override fun onEndpointConnected(endpointId: String, name: String) {
                val count = state.connected.updateAndGet { it + 1 }
                state.status.value = "Tasters connected: $count"
            }

            override fun onEndpointDisconnected(endpointId: String) {
                val remaining = state.connected.updateAndGet { (it - 1).coerceAtLeast(0) }
                state.status.value = if (remaining > 0) {
                    "Tasters connected: $remaining"
                } else {
                    "Waiting for tasters…"
                }
            }

            override fun onPayload(endpointId: String, bytes: ByteArray) {
                when (val decoded = ShareCodec.decode(bytes.decodeToString())) {
                    is ShareCodec.DecodeResult.Ratings -> {
                        val incoming = decoded.ratings
                        val activeSessionId =
                            (vm.screen.value as? Screen.CollectRatings)?.sessionId
                        val selected = vm.history.value.firstOrNull { it.id == sessionId }
                        // A nearby host accepts only ratings for the session
                        // this screen is currently collecting.
                        if (activeSessionId != sessionId ||
                            selected?.sharedSessionId != incoming.hostSessionId
                        ) {
                            state.status.value = ShareCodec.ShareError.DIFFERENT_EVENT.message
                            return
                        }
                        val replaces = state.pending.value.any { it.raterId == incoming.raterId }
                        // Replace-first: a re-submission is the taster's latest
                        // set, so it wins over the earlier one.
                        state.pending.update { list ->
                            list.filterNot { it.raterId == incoming.raterId } + incoming
                        }
                        if (replaces) {
                            state.status.value =
                                "${incoming.raterName.ifBlank { "A taster" }} sent updated ratings."
                        }
                    }
                    is ShareCodec.DecodeResult.Failure -> {
                        state.status.value = decoded.error.message
                    }
                    else -> Unit
                }
            }

            override fun onFailure(message: String) {
                state.status.value = message
            }
        }
    }

    val permissions = remember { nearbyRuntimePermissions() }
    var permissionNote by remember { mutableStateOf(false) }

    val sharedSessionId = session?.sharedSessionId.orEmpty()

    val permissionLauncher = rememberPlatformPermissionsLauncher { result ->
        if (permissions.all { result[it] == true } && sharedSessionId.isNotBlank()) {
            exchange.startHosting(myName, sharedSessionId, listener)
            state.status.value = "Waiting for tasters…"
        } else {
            permissionNote = true
            state.status.value = "Wireless sharing needs these permissions."
        }
    }

    val permissionsGranted = rememberArePermissionsGranted(permissions)

    LaunchedEffect(sharedSessionId) {
        vm.ensureMyId()
        if (sharedSessionId.isBlank()) return@LaunchedEffect
        val granted = permissions.isEmpty() || permissionsGranted
        if (granted) {
            exchange.startHosting(myName, sharedSessionId, listener)
            state.status.value = "Waiting for tasters…"
        } else {
            permissionLauncher(permissions.toTypedArray())
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            exchange.stop()
            state.connected.value = 0
        }
    }

    PlatformKeepScreenOn()

    if (session == null) {
        LaunchedEffect(Unit) { vm.handleBack() }
        return
    }

    val mergedRaters = remember(session.ratings) {
        session.ratings
            .groupBy { it.raterId }
            .map { (id, entries) -> entries.firstOrNull { it.rater.isNotBlank() }?.rater ?: id }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Collect ratings") },
                navigationIcon = {
                    IconButton(onClick = { vm.handleBack() }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
            )
        },
        bottomBar = {
            BottomActionBar {
                if (results != null) {
                    Button(
                        onClick = { vm.handleBack() },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp),
                    ) {
                        Text("View summary", fontWeight = FontWeight.Bold)
                    }
                } else {
                    FilledTonalButton(
                        onClick = { vm.handleBack() },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp),
                    ) {
                        Text("View summary", fontWeight = FontWeight.SemiBold)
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
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLowest,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            status,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.weight(1f),
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Surface(
                            shape = CircleShape,
                            color = if (connected > 0) {
                                MaterialTheme.colorScheme.tertiaryContainer
                            } else {
                                MaterialTheme.colorScheme.secondaryContainer
                            },
                            contentColor = if (connected > 0) {
                                MaterialTheme.colorScheme.onTertiaryContainer
                            } else {
                                MaterialTheme.colorScheme.onSecondaryContainer
                            },
                        ) {
                            Text(
                                if (connected > 0) "$connected live" else "Nearby",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        "Keep this screen open. Each taster sends their ratings once, at the " +
                            "end of the cupping: nothing is shared until then.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (mergedRaters.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            "${mergedRaters.size} rater${if (mergedRaters.size == 1) "" else "s"} in session",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
            }

            if (permissionNote) {
                Spacer(modifier = Modifier.height(10.dp))
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        "Some wireless permissions weren't granted. You can still collect by " +
                            "scanning each taster's QR.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    )
                }
            }

            if (pending.isNotEmpty()) {
                Spacer(modifier = Modifier.height(18.dp))
                SectionEyebrow("Ratings received (${pending.size})")
                Spacer(modifier = Modifier.height(8.dp))
                pending.forEach { ratings ->
                    PendingRatingsCard(
                        ratings = ratings,
                        onAdd = {
                            vm.confirmNearbyRatings(
                                selectedSessionId = sessionId,
                                ratings = ratings,
                                onDone = {
                                    state.pending.update { list ->
                                        list.filterNot { it.raterId == ratings.raterId }
                                    }
                                },
                                onRejected = {
                                    state.status.value = ShareCodec.ShareError.DIFFERENT_EVENT.message
                                }
                            )
                        },
                        onSkip = {
                            state.pending.update { list ->
                                list.filterNot { it.raterId == ratings.raterId }
                            }
                        },
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                }
            }

            Spacer(modifier = Modifier.height(18.dp))
            SectionEyebrow("Share & QR fallback")
            Spacer(modifier = Modifier.height(10.dp))

            val onBroadcastMerged = {
                val current = vm.history.value.firstOrNull { it.id == sessionId }
                if (current != null) {
                    val full = ShareCodec.encodeGroupResults(current)
                    exchange.broadcast(full.code.encodeToByteArray())
                    state.resultsEncode.value = full
                    state.status.value = if (connected > 0) {
                        "Merged results shared with $connected taster${if (connected == 1) "" else "s"}."
                    } else {
                        "Merged results ready to share."
                    }
                }
            }
            if (results == null) {
                Button(
                    onClick = onBroadcastMerged,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp),
                ) { Text("Share merged results", fontWeight = FontWeight.SemiBold) }
            } else {
                FilledTonalButton(
                    onClick = onBroadcastMerged,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp),
                ) { Text("Resend merged results", fontWeight = FontWeight.SemiBold) }
            }

            results?.let { encode ->
                Spacer(modifier = Modifier.height(10.dp))
                OutlinedButton(
                    onClick = {
                        vm.openQrShare(
                            encode = encode,
                            title = "Merged results",
                            subtitle = "Tasters still connected get this wirelessly; " +
                                "others can scan this QR.",
                            returnTo = Screen.CollectRatings(sessionId, returnTo),
                        )
                    },
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp),
                ) { Text("Show merged-results QR", fontWeight = FontWeight.SemiBold) }
            }

            Spacer(modifier = Modifier.height(10.dp))
            OutlinedButton(
                onClick = { vm.openScanner(Screen.CollectRatings(sessionId, returnTo)) },
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp),
            ) {
                Icon(
                    imageVector = Icons.Default.QrCodeScanner,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text("Scan a taster's QR instead", fontWeight = FontWeight.SemiBold)
            }
            Spacer(modifier = Modifier.height(20.dp))
        }
    }
}

internal class HostExchangeState {
    val status = MutableStateFlow("Starting…")
    val connected = MutableStateFlow(0)
    val pending = MutableStateFlow<List<ShareCodec.SharedRatings>>(emptyList())
    val resultsEncode = MutableStateFlow<ShareCodec.ShareEncode?>(null)

    fun reset() {
        status.value = "Starting…"
        connected.value = 0
        pending.value = emptyList()
        resultsEncode.value = null
    }
}

@Composable
private fun PendingRatingsCard(
    ratings: ShareCodec.SharedRatings,
    onAdd: () -> Unit,
    onSkip: () -> Unit,
) {
    val cups = ratings.ratings.count { it.isRated }
    val descriptorCount = ratings.ratings.sumOf { r -> r.descriptors.values.sumOf { it.size } }
    val cupLine = buildString {
        append(cups).append(" cup").append(if (cups == 1) "" else "s").append(" rated")
        if (descriptorCount > 0) {
            append(" · ").append(descriptorCount)
                .append(" descriptor").append(if (descriptorCount == 1) "" else "s")
        }
    }
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                ratings.raterName.ifBlank { "A taster" },
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                cupLine,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(modifier = Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(
                    onClick = onSkip,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier
                        .weight(1f)
                        .height(44.dp),
                ) { Text("Skip", fontWeight = FontWeight.SemiBold) }
                Button(
                    onClick = onAdd,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(44.dp),
                ) { Text("Add", fontWeight = FontWeight.SemiBold) }
            }
        }
    }
}

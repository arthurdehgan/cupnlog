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
import androidx.compose.material3.TextButton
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
import app.cupnlog.ui.components.NamePromptDialog
import app.cupnlog.ui.components.SectionEyebrow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update

/**
 * Phase 4 guest side: send this device's own ratings to the host over the
 * wireless exchange, then receive the host's merged results. A guest's ratings
 * stay on its own device until it taps send, at the end of the cupping. The QR
 * fallback ("share my ratings code") is always available below.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SendRatingsScreen(vm: CuppingViewModel, sessionId: String, returnTo: Screen) {
    val history by vm.history.collectAsState()
    val session = history.firstOrNull { it.id == sessionId }

    val state = vm.guestExchangeState
    val exchange = rememberNearbyExchange()
    val status by state.status.collectAsState()
    val sent by state.sent.collectAsState()
    val received by state.received.collectAsState()
    val myName by vm.myName.collectAsState()
    var resolvedMyId by remember { mutableStateOf("") }

    LaunchedEffect(Unit) {
        resolvedMyId = vm.awaitMyId()
    }

    val sharedSessionId = session?.sharedSessionId.orEmpty()

    val listener = remember(sessionId) {
        object : NearbyExchange.Listener {
            override fun onEndpointConnected(endpointId: String, name: String) {
                // Send this device's ratings as soon as the host is connected.
                if ((vm.screen.value as? Screen.SendRatings)?.sessionId != sessionId) return
                val current = vm.history.value.firstOrNull { it.id == sessionId }
                if (current == null) {
                    state.status.value = "This session no longer exists."
                    return
                }
                // A name is required: it is stamped into the shared ratings so
                // the host knows whose scores are whose.
                if (vm.myName.value.isBlank()) {
                    state.status.value = "Enter your name to send your ratings."
                    return
                }
                val raterId = resolvedMyId.ifBlank { vm.myId.value }
                if (raterId.isBlank() || current.ratings.none { it.raterId == raterId && it.isRated }) {
                    state.status.value = "Rate at least one cup first."
                    return
                }
                val payload = ShareCodec.encodeRatings(
                    session = current,
                    raterId = raterId,
                    raterName = vm.myName.value,
                )
                exchange.send(endpointId, payload.code.encodeToByteArray())
                state.sent.value = true
                state.status.value = "Ratings sent. Waiting for the host's results…"
            }

            override fun onEndpointDisconnected(endpointId: String) {
                if (state.received.value == null) {
                    state.status.value =
                        "Disconnected from the host. Use the QR options below or retry."
                }
            }

            override fun onPayload(endpointId: String, bytes: ByteArray) {
                when (val decoded = ShareCodec.decode(bytes.decodeToString())) {
                    is ShareCodec.DecodeResult.GroupResults -> {
                        val activeSessionId =
                            (vm.screen.value as? Screen.SendRatings)?.sessionId
                        val selected = vm.history.value.firstOrNull { it.id == sessionId }
                        if (activeSessionId != sessionId ||
                            selected?.sharedSessionId != decoded.results.hostSessionId
                        ) {
                            state.status.value = ShareCodec.ShareError.DIFFERENT_EVENT.message
                            return
                        }
                        state.received.value = decoded.results
                        state.status.value = "Results received."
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

    val permissionLauncher = rememberPlatformPermissionsLauncher { result ->
        if (permissions.all { result[it] == true } && sharedSessionId.isNotBlank()) {
            exchange.startDiscovery(myName, sharedSessionId, listener)
            state.status.value = "Looking for the host…"
        } else {
            permissionNote = true
            state.status.value = "Wireless sharing needs these permissions."
        }
    }

    val permissionsGranted = rememberArePermissionsGranted(permissions)

    // Wait for both a display name and resolved participant id before discovering the host.
    LaunchedEffect(myName.isNotBlank(), resolvedMyId.isNotBlank(), sharedSessionId) {
        if (myName.isBlank() || resolvedMyId.isBlank() || sharedSessionId.isBlank()) {
            return@LaunchedEffect
        }
        val granted = permissions.isEmpty() || permissionsGranted
        if (granted) {
            exchange.startDiscovery(myName, sharedSessionId, listener)
            state.status.value = "Looking for the host…"
        } else {
            permissionLauncher(permissions.toTypedArray())
        }
    }

    DisposableEffect(Unit) { onDispose { exchange.stop() } }

    PlatformKeepScreenOn()

    if (session == null) {
        LaunchedEffect(Unit) { vm.handleBack() }
        return
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Send my ratings") },
                navigationIcon = {
                    IconButton(onClick = { vm.handleBack() }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
            )
        },
        bottomBar = {
            BottomActionBar {
                FilledTonalButton(
                    onClick = { vm.handleBack() },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp),
                ) {
                    Text(
                        if (sent) "Back to summary" else "Cancel",
                        fontWeight = FontWeight.SemiBold,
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
                            color = if (sent) {
                                MaterialTheme.colorScheme.tertiaryContainer
                            } else {
                                MaterialTheme.colorScheme.secondaryContainer
                            },
                            contentColor = if (sent) {
                                MaterialTheme.colorScheme.onTertiaryContainer
                            } else {
                                MaterialTheme.colorScheme.onSecondaryContainer
                            },
                        ) {
                            Text(
                                if (sent) "Sent" else "Nearby",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        "Send once, at the end of the cupping. Your ratings stay private until you " +
                            "tap send, and you'll get the group comparison back from the host.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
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
                        "Some wireless permissions weren't granted. Share your ratings QR below " +
                            "instead, and ask the host for the merged-results QR.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    )
                }
            }

            received?.let { results ->
                Spacer(modifier = Modifier.height(16.dp))
                val raterCount = results.ratings.map { it.raterId }.distinct().size
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLowest,
                    border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(
                            "Results from the host",
                            style = MaterialTheme.typography.titleMedium,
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
                        Spacer(modifier = Modifier.height(12.dp))
                        Button(
                            onClick = {
                                vm.confirmNearbyGroupResults(
                                    selectedSessionId = sessionId,
                                    results = results,
                                    onDone = { vm.handleBack() },
                                    onRejected = {
                                        state.status.value =
                                            ShareCodec.ShareError.DIFFERENT_EVENT.message
                                    },
                                )
                            },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp),
                        ) { Text("Add results to my session", fontWeight = FontWeight.SemiBold) }
                        Spacer(modifier = Modifier.height(4.dp))
                        TextButton(
                            onClick = { state.received.update { null } },
                            modifier = Modifier.fillMaxWidth(),
                        ) { Text("Not now") }
                    }
                }
            }

            if (sent && received == null) {
                Spacer(modifier = Modifier.height(12.dp))
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        "Waiting for the host to broadcast the merged results. Keep this screen open.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    )
                }
            }

            Spacer(modifier = Modifier.height(18.dp))
            SectionEyebrow("QR fallback")
            Spacer(modifier = Modifier.height(10.dp))

            // QR fallback: this device's ratings as a code the host can scan.
            // The QR itself lives on its own screen, opened on demand.
            val myRatingsEncode = remember(session, resolvedMyId, myName) {
                val hasMyRatings = resolvedMyId.isNotBlank() &&
                    session.ratings.any { it.raterId == resolvedMyId && it.isRated }
                if (!hasMyRatings || myName.isBlank()) null
                else ShareCodec.encodeRatings(session, resolvedMyId, myName)
            }
            if (myRatingsEncode != null) {
                OutlinedButton(
                    onClick = {
                        vm.openQrShare(
                            encode = myRatingsEncode,
                            title = "My ratings",
                            subtitle = "The host scans this to collect your ratings " +
                                "without wireless.",
                            returnTo = Screen.SendRatings(sessionId, returnTo),
                        )
                    },
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp),
                ) { Text("Show my ratings QR", fontWeight = FontWeight.SemiBold) }
                Spacer(modifier = Modifier.height(10.dp))
            }

            // QR fallback for the broadcast: scan the host's merged-results
            // code and confirm it through the shared preview.
            OutlinedButton(
                onClick = { vm.openScanner(Screen.SendRatings(sessionId, returnTo)) },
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
                Text("Scan the host's merged-results QR", fontWeight = FontWeight.SemiBold)
            }
            Spacer(modifier = Modifier.height(20.dp))
        }
    }

    // Sharing carries the rater's name; ask for it once if it isn't set yet.
    if (myName.isBlank()) {
        NamePromptDialog(
            initialName = myName,
            title = "Your name",
            text = "Others need your name to tell whose ratings are whose. It travels " +
                "with the ratings you share.",
            confirmLabel = "Continue",
            onConfirm = { vm.setMyName(it) },
            onDismiss = { vm.handleBack() },
        )
    }
}

internal class GuestExchangeState {
    val status = MutableStateFlow("Starting…")
    val sent = MutableStateFlow(false)
    val received = MutableStateFlow<ShareCodec.SharedGroupResults?>(null)

    fun reset() {
        status.value = "Starting…"
        sent.value = false
        received.value = null
    }
}

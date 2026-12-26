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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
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
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.cupnlog.data.ShareCodec
import app.cupnlog.ui.components.BottomActionBar

/**
 * Phase 3 share: the saved setup as a QR encoding the https App Link (the
 * whole payload rides in the link; no backend). Falls back to share-as-text /
 * copy-link / bare code when the link exceeds the ~2 KB QR guard. The screen
 * never shows cup identity for blind setups.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ShareSetupScreen(vm: CuppingViewModel, sessionId: String) {
    val history by vm.history.collectAsState()
    val myName by vm.myName.collectAsState()
    val session = history.firstOrNull { it.id == sessionId }

    // Keep the screen on while the QR shows (the shell only runs for a live
    // session; a shared setup is shown from Home, so the screen holds it here).
    PlatformKeepScreenOn()

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Share set-up") },
                navigationIcon = {
                    IconButton(onClick = { vm.handleBack() }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
            )
        },
        bottomBar = {
            if (session != null) {
                BottomActionBar {
                    FilledTonalButton(
                        onClick = { vm.handleBack() },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp),
                    ) {
                        Text("Done", fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        },
    ) { innerPadding ->
        if (session == null) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .padding(horizontal = 20.dp, vertical = 12.dp),
            ) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        "This set-up no longer exists.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(16.dp),
                    )
                }
            }
            return@Scaffold
        }

        val encode = remember(sessionId, session.plan, session.blind, myName) {
            ShareCodec.encodeSetup(session, myName)
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 20.dp)
                .verticalScroll(rememberScrollState()),
        ) {
            Spacer(modifier = Modifier.height(6.dp))
            // Summary card above the QR: names and colors stay hidden here for blind setups.
            val cupCount = session.plan.cupCount
            val cupWord = if (cupCount == 1) "cup" else "cups"
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            if (session.plan.sessionName.isNotBlank() && !session.blind) {
                                session.plan.sessionName
                            } else if (session.blind) {
                                "Blind setup \u00b7 $cupCount $cupWord"
                            } else {
                                "Full setup \u00b7 $cupCount $cupWord"
                            },
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.weight(1f),
                        )
                        if (session.blind) {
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
                    val hasName = session.plan.sessionName.isNotBlank() && !session.blind
                    val subtitleLine = when {
                        session.blind -> "Names stay hidden until after the cupping."
                        hasName -> "Full setup \u00b7 $cupCount $cupWord"
                        else -> null
                    }
                    if (subtitleLine != null) {
                        Spacer(modifier = Modifier.height(3.dp))
                        Text(
                            subtitleLine,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(14.dp))

            // Same block as the phase-4 ratings / merged-results screens.
            ShareQrBlock(
                encode = encode,
                title = "Set-up code",
                subtitle = "The whole set-up rides in the link: no server involved.",
            )

            Spacer(modifier = Modifier.height(20.dp))
        }
    }
}


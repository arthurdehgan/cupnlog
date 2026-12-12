package app.cupnlog.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

/**
 * Phase 3 join: the in-app QR scanner (user decision 7), with the paste-code
 * fallback always visible below: permission denial or a missing camera never
 * gates importing. Decoded payloads go through [CuppingViewModel.handleIncoming]
 * (same codec as deep links) and always land in the confirm preview; the
 * scanner itself never saves anything. Non-CofCup codes are ignored with a
 * plain hint and scanning continues. The camera surface itself is a platform
 * service ([PlatformCameraPreview]): JourneyApps ZXing on Android.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScannerScreen(vm: CuppingViewModel) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Scan a setup code") },
                navigationIcon = {
                    IconButton(onClick = { vm.handleBack() }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
            )
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 24.dp),
        ) {
            Spacer(modifier = Modifier.height(8.dp))
            PlatformCameraPreview(vm)

            Spacer(modifier = Modifier.height(24.dp))
            Text(
                "Or paste a code",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(modifier = Modifier.height(4.dp))
            var pasted by remember { mutableStateOf("") }
            OutlinedTextField(
                value = pasted,
                onValueChange = { pasted = it },
                placeholder = { Text("Paste the code here") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(modifier = Modifier.height(8.dp))
            Button(
                onClick = { vm.handleIncoming(pasted) },
                enabled = pasted.isNotBlank(),
                modifier = Modifier.fillMaxWidth(),
            ) { Text("Import") }

            val hint by vm.scanHint.collectAsState()
            if (hint != null) {
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    hint.orEmpty(),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(modifier = Modifier.height(32.dp))
        }
    }
}

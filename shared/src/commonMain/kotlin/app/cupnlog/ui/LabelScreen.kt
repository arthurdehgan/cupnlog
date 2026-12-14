package app.cupnlog.ui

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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.unit.dp
import app.cupnlog.data.CoffeeEntry
import app.cupnlog.data.CupColors
import app.cupnlog.data.invalidLabelIndices
import app.cupnlog.ui.components.SwatchCircle

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LabelScreen(vm: CuppingViewModel) {
    val draft by vm.draft.collectAsState()
    val visibleCoffees = draft.coffees.take(draft.cupCount)
    // Duplicate or blank labels would make the identification step
    // ambiguous, so both exits stay gated on valid labels.
    val invalidLabels = visibleCoffees.invalidLabelIndices()

    Scaffold(
        modifier = Modifier.imePadding(),
        topBar = {
            TopAppBar(
                title = { Text("Name the coffees") },
                navigationIcon = {
                    IconButton(onClick = { vm.handleBack() }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
            )
        },
        bottomBar = {
            Surface(tonalElevation = 3.dp) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = 20.dp, vertical = 12.dp),
                ) {
                    if (invalidLabels.isNotEmpty()) {
                        Text(
                            "Every cup needs a unique short label.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.padding(bottom = 8.dp),
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        FilledTonalButton(
                            onClick = { vm.saveSetup() },
                            enabled = invalidLabels.isEmpty(),
                            modifier = Modifier
                                .weight(1f)
                                .height(52.dp),
                        ) {
                            Text("Save for later", fontWeight = FontWeight.SemiBold)
                        }
                        Button(
                            onClick = { vm.startLiveSession(returnTo = Screen.LabelCoffees) },
                            enabled = invalidLabels.isEmpty(),
                            modifier = Modifier
                                .weight(1.15f)
                                .height(52.dp),
                        ) {
                            Text("Continue", fontWeight = FontWeight.SemiBold)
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
            Text(
                if (draft.blind) {
                    "Write each cup's label underneath so you can identify it after cupping."
                } else {
                    "Name each coffee and match its cup label."
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 4.dp, bottom = 12.dp),
            )

            visibleCoffees.forEachIndexed { position, coffee ->
                OutlinedCard(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            SwatchCircle(
                                colorArgb = coffee.colorArgb,
                                insideText = coffee.displayLabel,
                                size = 38.dp,
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            OutlinedTextField(
                                value = coffee.name,
                                onValueChange = { vm.setCoffeeName(position, it) },
                                label = { Text("Name") },
                                placeholder = {
                                    Text("Coffee ${coffee.displayLabel.ifBlank { "${position + 1}" }}")
                                },
                                singleLine = true,
                                modifier = Modifier.weight(1f),
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            OutlinedTextField(
                                value = coffee.label,
                                onValueChange = { raw ->
                                    vm.setCoffeeLabel(position, raw.take(CoffeeEntry.MAX_LABEL_LENGTH))
                                },
                                label = { Text("Label") },
                                placeholder = { Text("${position + 1}") },
                                isError = position in invalidLabels,
                                singleLine = true,
                                modifier = Modifier.width(76.dp),
                            )
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            CupColors.palette.forEach { color ->
                                SwatchCircle(
                                    colorArgb = color,
                                    selected = coffee.colorArgb == color,
                                    size = 30.dp,
                                    onClick = { vm.setCoffeeColor(position, color) },
                                )
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
            }
            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

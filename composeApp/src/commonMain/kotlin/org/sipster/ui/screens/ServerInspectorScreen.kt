package org.sipster.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import org.sipster.domain.CallQualitySnapshot
import org.sipster.domain.InspectStatus
import org.sipster.domain.ServerInspectionReport
import org.sipster.domain.SipCallPhase
import org.sipster.domain.SipCallSnapshot
import org.sipster.domain.SipRegistrationSnapshot
import org.sipster.domain.inspectSipServer
import org.sipster.storage.SavedAccount
import org.sipster.theme.SipShapeTokens
import org.sipster.ui.icons.SipIcons
import org.sipster.util.SipLogger

/**
 * Diagnostic screen inspecting DNS resolution, SIP registration, call audio quality,
 * and AmarIP/Webvoice CDR portal reachability.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ServerInspectorScreen(
    accounts: List<SavedAccount>,
    activeAccount: SavedAccount?,
    registration: SipRegistrationSnapshot,
    call: SipCallSnapshot,
    quality: CallQualitySnapshot?,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()
    var hostInput by remember { mutableStateOf("") }
    var isRunning by remember { mutableStateOf(false) }
    var report by remember { mutableStateOf(ServerInspectionReport()) }

    LaunchedEffect(activeAccount, accounts) {
        if (hostInput.isBlank()) {
            hostInput = activeAccount?.server?.ifBlank { "" }
                ?: accounts.firstOrNull()?.server.orEmpty()
        }
    }

    fun runInspection() {
        val target = hostInput.trim()
        if (target.isEmpty() || isRunning) return
        isRunning = true
        scope.launch {
            SipLogger.log("Inspector", "Running server inspection for $target")
            val result = inspectSipServer(
                rawHost = target,
                registration = registration,
                call = call,
                quality = quality,
            )
            report = result
            SipLogger.log(
                "Inspector",
                "Done for ${result.host}: DNS=${result.dns.status}, REG=${result.register.status}, CDR=${result.cdr.status}",
            )
            isRunning = false
        }
    }

    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = { Text("Server Inspector") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(SipIcons.ArrowBack, contentDescription = "Back")
                    }
                },
            )
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = "Inspect DNS resolution, SIP registration, live call quality, and CDR portal reachability.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            OutlinedTextField(
                value = hostInput,
                onValueChange = { hostInput = it },
                label = { Text("SIP Server / Host") },
                placeholder = { Text("e.g. sip.amarip.net") },
                singleLine = true,
                trailingIcon = {
                    if (hostInput.isNotBlank()) {
                        IconButton(onClick = { hostInput = "" }) {
                            Icon(SipIcons.Close, contentDescription = "Clear")
                        }
                    }
                },
                modifier = Modifier.fillMaxWidth(),
            )

            val distinctServers = remember(accounts) {
                accounts.map { it.server.trim() }.filter { it.isNotEmpty() }.distinct().take(3)
            }
            if (distinctServers.isNotEmpty()) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    distinctServers.forEach { server ->
                        // MD3 replaces AssistChip with extra-small outlined button (32dp, 12dp square shape)
                        OutlinedButton(
                            onClick = { hostInput = server },
                            shape = SipShapeTokens.Medium,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                            modifier = Modifier.height(32.dp),
                        ) {
                            Text(server, style = MaterialTheme.typography.labelLarge, maxLines = 1)
                        }
                    }
                }
            }

            if (call.phase == SipCallPhase.ACTIVE) {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(SipIcons.GraphicEq, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Column {
                            Text("Active call detected", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                            Text(
                                "Codec: ${quality?.codecName?.ifBlank { call.codecName } ?: call.codecName.ifBlank { "—" }}",
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                    }
                }
            }

            Button(
                onClick = ::runInspection,
                enabled = hostInput.isNotBlank() && !isRunning,
                modifier = Modifier.fillMaxWidth(),
            ) {
                if (isRunning) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onPrimary,
                    )
                    Spacer(Modifier.width(8.dp))
                    Text("Inspecting…")
                } else {
                    Icon(SipIcons.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Run Inspection")
                }
            }

            if (report.host.isNotBlank()) {
                Text(
                    text = "Results for ${report.host}",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )

                InspectorResultCard(
                    title = "DNS Resolution",
                    status = report.dns.status,
                    rows = if (report.dns.status == InspectStatus.PASS) {
                        listOf(
                            "Resolved IP" to (report.dns.resolvedIp ?: "—"),
                            "Latency" to "${report.dns.latencyMs} ms",
                        )
                    } else {
                        listOf("Error" to (report.dns.error ?: "DNS failed"))
                    },
                )

                InspectorResultCard(
                    title = "SIP Registration",
                    status = report.register.status,
                    rows = buildList {
                        add("Status" to report.register.statusText)
                        if (report.register.transport.isNotBlank()) {
                            add("Transport" to report.register.transport)
                        }
                    },
                )

                InspectorResultCard(
                    title = "Call Quality",
                    status = report.callQuality.status,
                    rows = listOf(
                        "Codec" to report.callQuality.codec,
                        "Detail" to report.callQuality.detail,
                    ),
                )

                InspectorResultCard(
                    title = "CDR Portal Reachability",
                    status = report.cdr.status,
                    rows = listOf(
                        "Endpoint" to report.cdr.endpoint,
                        "Status" to report.cdr.detail,
                    ),
                )
            }
        }
    }
}

@Composable
private fun InspectorResultCard(
    title: String,
    status: InspectStatus,
    rows: List<Pair<String, String>>,
) {
    val (badgeContainer, badgeContent) = when (status) {
        InspectStatus.PASS -> MaterialTheme.colorScheme.primaryContainer to MaterialTheme.colorScheme.onPrimaryContainer
        InspectStatus.WARN -> MaterialTheme.colorScheme.tertiaryContainer to MaterialTheme.colorScheme.onTertiaryContainer
        InspectStatus.FAIL -> MaterialTheme.colorScheme.errorContainer to MaterialTheme.colorScheme.onErrorContainer
        else -> MaterialTheme.colorScheme.surfaceContainerHighest to MaterialTheme.colorScheme.onSurfaceVariant
    }
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                Surface(
                    color = badgeContainer,
                    shape = SipShapeTokens.Small,
                ) {
                    Text(
                        text = status.name,
                        color = badgeContent,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                    )
                }
            }
            rows.forEach { (label, value) ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(value, style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace)
                }
            }
        }
    }
}

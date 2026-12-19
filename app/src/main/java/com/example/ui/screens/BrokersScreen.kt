package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.LinkOff
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.BrokerDirectory
import com.example.data.model.BrokerProfile
import com.example.data.model.RuleConfig
import com.example.data.model.TradingMode
import com.example.data.remote.Mt5WsState
import com.example.ui.theme.ObsidianBg
import com.example.ui.components.ConsoleCard
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusPill
import com.example.ui.theme.DeskBorder
import com.example.ui.theme.DeskCyan
import com.example.ui.theme.KillCrimson
import com.example.ui.theme.MonoFont
import com.example.ui.theme.SignalEmerald
import com.example.ui.theme.SlateSurface
import com.example.ui.theme.SlateSurfaceElevated
import com.example.ui.theme.TapeAmber
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@Composable
fun BrokersScreen(
    rules: RuleConfig,
    wsState: Mt5WsState,
    onConnectMt5Ws: (String, String) -> Unit,
    onDisconnectMt5Ws: () -> Unit,
    onSelectBrokerServer: (BrokerProfile, String, Boolean) -> Unit
) {
    var searchQuery by remember { mutableStateOf("") }
    var platformFilter by remember { mutableStateOf("ALL") }
    var showDemoServers by remember { mutableStateOf(rules.tradingMode == TradingMode.PAPER.name) }
    var wsUrlInput by remember(rules.mt5WsUrl) { mutableStateOf(rules.mt5WsUrl) }
    var wsTokenInput by remember(rules.mt5WsToken) { mutableStateOf(rules.mt5WsToken) }

    val filteredBrokers = remember(searchQuery, platformFilter) {
        BrokerDirectory.brokers.filter { broker ->
            val matchQuery = searchQuery.isBlank() ||
                broker.name.contains(searchQuery, ignoreCase = true) ||
                broker.region.contains(searchQuery, ignoreCase = true) ||
                broker.servers.any { it.contains(searchQuery, ignoreCase = true) } ||
                broker.demoServers.any { it.contains(searchQuery, ignoreCase = true) }
            val matchPlatform = platformFilter == "ALL" ||
                broker.platforms.any { it.contains(platformFilter, ignoreCase = true) }
            matchQuery && matchPlatform
        }
    }

    val activeBroker = BrokerDirectory.findById(rules.selectedBrokerId)

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            SectionHeader(
                title = "Brokers & Server Routing",
                subtitle = "${BrokerDirectory.brokers.size} brokers · ${BrokerDirectory.totalServerCount} live/demo servers configured",
                trailing = {
                    StatusPill(text = "${activeBroker.estimatedLatencyMs}ms", accentColor = SignalEmerald)
                }
            )
        }

        // Active routing summary card
        item {
            ConsoleCard(
                backgroundColor = SlateSurfaceElevated,
                borderColor = SignalEmerald.copy(alpha = 0.5f)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("ACTIVE SERVER PROFILE", style = MaterialTheme.typography.labelSmall, color = TextMuted)
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = "${activeBroker.name} · ${rules.selectedServer}",
                            style = MaterialTheme.typography.titleMedium.copy(fontFamily = MonoFont),
                            color = SignalEmerald,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${activeBroker.region} · XAU/USD typ. ${activeBroker.typicalSpreadXau} · EUR/USD ${activeBroker.typicalSpreadEurUsd}p",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                    }
                    Icon(
                        imageVector = Icons.Rounded.Dns,
                        contentDescription = null,
                        tint = SignalEmerald,
                        modifier = Modifier.size(24.dp)
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "Real-feed profile stages MT5/cTrader/FIX order tickets only. Live real-money execution stays locked for Play Creator Program compliance.",
                    style = MaterialTheme.typography.bodySmall,
                    color = TapeAmber
                )
            }
        }

        // Genuine MT5 WebSocket Bridge Card
        item {
            val statusLabel: String
            val statusColor: androidx.compose.ui.graphics.Color
            when (wsState) {
                is Mt5WsState.Disconnected -> {
                    statusLabel = "DISCONNECTED"
                    statusColor = TextMuted
                }
                is Mt5WsState.Connecting -> {
                    statusLabel = "CONNECTING..."
                    statusColor = DeskCyan
                }
                is Mt5WsState.Connected -> {
                    statusLabel = "LIVE WS · ${wsState.latencyMs}ms · ${wsState.ticksReceived} ticks"
                    statusColor = SignalEmerald
                }
                is Mt5WsState.Error -> {
                    statusLabel = "ERROR"
                    statusColor = KillCrimson
                }
            }
            val isConnectedOrConnecting = wsState is Mt5WsState.Connected || wsState is Mt5WsState.Connecting

            ConsoleCard(
                backgroundColor = SlateSurfaceElevated,
                borderColor = statusColor.copy(alpha = 0.55f)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            "MT5 LIVE WEBSOCKET BRIDGE (READ-ONLY)",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextMuted
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = when (wsState) {
                                is Mt5WsState.Connected -> "Streaming real ticks · last ${wsState.lastSymbol}"
                                is Mt5WsState.Connecting -> "Opening socket to ${wsState.url}"
                                is Mt5WsState.Error -> wsState.message
                                is Mt5WsState.Disconnected -> "Point to bridge/mt5_bridge_server.py or MetaApi WSS"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = if (wsState is Mt5WsState.Error) KillCrimson else TextSecondary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    StatusPill(text = statusLabel, accentColor = statusColor)
                }

                Spacer(modifier = Modifier.height(10.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = wsUrlInput,
                        onValueChange = { wsUrlInput = it },
                        placeholder = { Text("ws://192.168.1.50:8765 or wss://...") },
                        label = { Text("Bridge WS URL") },
                        singleLine = true,
                        modifier = Modifier
                            .weight(1.4f)
                            .testTag("mt5_ws_url_input"),
                        shape = RoundedCornerShape(10.dp)
                    )
                    OutlinedTextField(
                        value = wsTokenInput,
                        onValueChange = { wsTokenInput = it },
                        placeholder = { Text("Optional bearer token") },
                        label = { Text("Auth Token") },
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("mt5_ws_token_input"),
                        shape = RoundedCornerShape(10.dp)
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Button(
                        onClick = { onConnectMt5Ws(wsUrlInput, wsTokenInput) },
                        enabled = wsUrlInput.isNotBlank() && !isConnectedOrConnecting,
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = SignalEmerald,
                            contentColor = ObsidianBg
                        ),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("mt5_ws_connect_button")
                    ) {
                        Icon(Icons.Rounded.Link, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Connect Live WS", style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold))
                    }
                    OutlinedButton(
                        onClick = onDisconnectMt5Ws,
                        enabled = isConnectedOrConnecting,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("mt5_ws_disconnect_button")
                    ) {
                        Icon(Icons.Rounded.LinkOff, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Disconnect", style = MaterialTheme.typography.labelMedium)
                    }
                    Spacer(modifier = Modifier.weight(1f))
                    Text(
                        text = "Run bridge/mt5_bridge_server.py beside your MT5 terminal",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        // Search & Filter Controls
        item {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("Search 24 brokers, regions (LD4/NY4), servers...") },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("broker_search_input"),
                shape = RoundedCornerShape(12.dp)
            )
        }

        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = showDemoServers,
                    onClick = { showDemoServers = true },
                    label = { Text("Paper / Demo", style = MaterialTheme.typography.labelMedium) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = DeskCyan.copy(alpha = 0.2f),
                        selectedLabelColor = DeskCyan
                    )
                )
                FilterChip(
                    selected = !showDemoServers,
                    onClick = { showDemoServers = false },
                    label = { Text("Real Feed Servers", style = MaterialTheme.typography.labelMedium) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = TapeAmber.copy(alpha = 0.2f),
                        selectedLabelColor = TapeAmber
                    )
                )
                listOf("ALL", "MT5", "MT4", "cTrader", "FIX", "REST").forEach { plat ->
                    val sel = platformFilter == plat
                    FilterChip(
                        selected = sel,
                        onClick = { platformFilter = plat },
                        label = { Text(plat, style = MaterialTheme.typography.labelMedium) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = SignalEmerald.copy(alpha = 0.2f),
                            selectedLabelColor = SignalEmerald
                        )
                    )
                }
            }
        }

        items(filteredBrokers, key = { it.id }) { broker ->
            BrokerCard(
                broker = broker,
                activeBrokerId = rules.selectedBrokerId,
                activeServer = rules.selectedServer,
                showDemoServers = showDemoServers,
                onSelectServer = { server -> onSelectBrokerServer(broker, server, showDemoServers) }
            )
        }

        item { Spacer(modifier = Modifier.height(14.dp)) }
    }
}

@Composable
private fun BrokerCard(
    broker: BrokerProfile,
    activeBrokerId: String,
    activeServer: String,
    showDemoServers: Boolean,
    onSelectServer: (String) -> Unit
) {
    val isActiveBroker = broker.id == activeBrokerId
    val servers = if (showDemoServers) broker.demoServers else broker.servers
    val pingColor = when {
        broker.estimatedLatencyMs <= 16 -> SignalEmerald
        broker.estimatedLatencyMs <= 22 -> DeskCyan
        else -> TapeAmber
    }

    ConsoleCard(
        backgroundColor = if (isActiveBroker) SlateSurfaceElevated else SlateSurface,
        borderColor = if (isActiveBroker) SignalEmerald.copy(alpha = 0.6f) else DeskBorder,
        contentPadding = 12.dp
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = broker.name,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = TextPrimary
                    )
                    if (isActiveBroker) {
                        Icon(
                            imageVector = Icons.Rounded.CheckCircle,
                            contentDescription = "Active broker",
                            tint = SignalEmerald,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
                Text(
                    text = "${broker.headquarters} · ${broker.region} · Lev ${broker.maxLeverageLabel}",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Icon(Icons.Rounded.Speed, contentDescription = null, tint = pingColor, modifier = Modifier.size(14.dp))
                Text(
                    text = "${broker.estimatedLatencyMs}ms",
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFont),
                    color = pingColor
                )
            }
        }

        Spacer(modifier = Modifier.height(6.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            broker.platforms.forEach { p ->
                StatusPill(text = p, accentColor = DeskCyan)
            }
            StatusPill(text = "XAU ${broker.typicalSpreadXau}", accentColor = TapeAmber)
            StatusPill(text = "EU ${broker.typicalSpreadEurUsd}p", accentColor = SignalEmerald)
        }

        Spacer(modifier = Modifier.height(8.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            servers.forEach { server ->
                val isSelected = isActiveBroker && activeServer == server
                Surface(
                    onClick = { onSelectServer(server) },
                    shape = RoundedCornerShape(8.dp),
                    color = if (isSelected) SignalEmerald.copy(alpha = 0.2f) else SlateSurfaceElevated,
                    border = BorderStroke(
                        1.dp,
                        if (isSelected) SignalEmerald else if (!showDemoServers) TapeAmber.copy(alpha = 0.35f) else DeskBorder
                    ),
                    modifier = Modifier.height(48.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = server,
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFont),
                            color = if (isSelected) SignalEmerald else TextPrimary
                        )
                    }
                }
            }
        }
    }
}

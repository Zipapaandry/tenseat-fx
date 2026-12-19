package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Book
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.Dns
import androidx.compose.material.icons.outlined.ShowChart
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Book
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.ShowChart
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ai.AuditUiState
import com.example.data.model.AiIqMode
import com.example.data.model.BrokerDirectory
import com.example.data.model.BrokerProfile
import com.example.data.model.DeskTab
import com.example.data.model.ForexFormatters
import com.example.data.model.JournalFilter
import com.example.data.model.JournalRecord
import com.example.data.model.MarketSessionInfo
import com.example.data.model.PairQuote
import com.example.data.model.PaperPosition
import com.example.data.model.RuleConfig
import com.example.data.model.SeatId
import com.example.data.model.SeatVoteStatus
import com.example.data.model.TradeDirection
import com.example.data.model.TradingMode
import com.example.data.remote.Mt5WsState
import com.example.ui.viewmodel.ContinuousTradingState
import com.example.ui.components.ConsoleCard
import com.example.ui.components.LivePulseDot
import com.example.ui.components.SparklineChart
import com.example.ui.components.StatusPill
import com.example.ui.theme.DeskBorder
import com.example.ui.theme.DeskCyan
import com.example.ui.theme.DisplayFont
import com.example.ui.theme.KillCrimson
import com.example.ui.theme.MonoFont
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.SignalEmerald
import com.example.ui.theme.SlateSurface
import com.example.ui.theme.SlateSurfaceElevated
import com.example.ui.theme.TapeAmber
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@Composable
fun DesktopTerminalLayout(
    selectedTab: DeskTab,
    quotes: List<PairQuote>,
    selectedSymbol: String,
    selectedDirection: TradeDirection,
    autoDirection: Boolean,
    sessionInfo: MarketSessionInfo,
    liveTickRunning: Boolean,
    isRefreshing: Boolean,
    rules: RuleConfig,
    openPositions: List<PaperPosition>,
    allJournal: List<JournalRecord>,
    filteredJournal: List<JournalRecord>,
    journalFilter: JournalFilter,
    auditState: AuditUiState,
    wsState: Mt5WsState,
    continuousState: ContinuousTradingState,
    onSelectTab: (DeskTab) -> Unit,
    onSelectPair: (String) -> Unit,
    onSelectDirection: (TradeDirection) -> Unit,
    onEnableAutoDirection: () -> Unit,
    onToggleMode: () -> Unit,
    onToggleAiIqMode: () -> Unit,
    onStartContinuous: () -> Unit,
    onStopContinuous: () -> Unit,
    onToggleTicks: () -> Unit,
    onRefreshRates: () -> Unit,
    onRunAudit: (String?) -> Unit,
    onFillPaperTrade: () -> Unit,
    onInspectSeat: (SeatId) -> Unit,
    onClosePosition: (PaperPosition) -> Unit,
    onCloseAllPositions: () -> Unit,
    onStressTest: (PaperPosition, Boolean) -> Unit,
    onSelectBrokerServer: (BrokerProfile, String, Boolean) -> Unit,
    onConnectMt5Ws: (String, String) -> Unit,
    onDisconnectMt5Ws: () -> Unit,
    onUpdateRules: ((RuleConfig) -> RuleConfig) -> Unit,
    onResetAccount: () -> Unit,
    onSelectJournalFilter: (JournalFilter) -> Unit,
    onSaveNote: (Long, String) -> Unit,
    onDeleteRecord: (Long) -> Unit,
    onCopyTicket: (String) -> Unit
) {
    val activeBroker = BrokerDirectory.findById(rules.selectedBrokerId)
    val isPaperMode = rules.tradingMode == TradingMode.PAPER.name
    val isHighIq = rules.aiIqMode != AiIqMode.FAST.name
    val selectedQuote = quotes.firstOrNull { it.symbol == selectedSymbol } ?: quotes.firstOrNull()

    Column(modifier = Modifier.fillMaxSize().background(ObsidianBg)) {
        // Desktop Top Bar
        DesktopHeaderBar(
            sessionInfo = sessionInfo,
            activeBroker = activeBroker,
            selectedServer = rules.selectedServer,
            isPaperMode = isPaperMode,
            riskVetoOn = rules.riskVetoEnabled,
            isLiveTick = liveTickRunning,
            wsState = wsState,
            continuousState = continuousState,
            onStartContinuous = onStartContinuous,
            onStopContinuous = onStopContinuous,
            onToggleMode = onToggleMode,
            onOpenBrokers = { onSelectTab(DeskTab.BROKERS) }
        )

        // Thin divider
        Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(DeskBorder))

        // 3-Pane Institutional Desktop Terminal
        Row(modifier = Modifier.weight(1f).fillMaxWidth()) {
            // LEFT PANE: Navigation Rail + Persistent Watchlist
            Column(
                modifier = Modifier
                    .width(178.dp)
                    .fillMaxHeight()
                    .background(SlateSurface)
                    .padding(horizontal = 8.dp, vertical = 8.dp)
            ) {
                DeskTab.entries.forEach { tab ->
                    val active = selectedTab == tab
                    val label = if (tab == DeskTab.BROKERS) "Brokers (24)" else tab.label
                    Surface(
                        onClick = { onSelectTab(tab) },
                        shape = RoundedCornerShape(8.dp),
                        color = if (active) SignalEmerald.copy(alpha = 0.16f) else Color.Transparent,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(34.dp)
                            .padding(vertical = 1.dp)
                            .testTag("desktop_nav_${tab.name.lowercase()}")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = desktopTabIcon(tab, active),
                                contentDescription = tab.label,
                                tint = if (active) SignalEmerald else TextMuted,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontFamily = DisplayFont,
                                    fontWeight = if (active) FontWeight.Bold else FontWeight.Medium
                                ),
                                color = if (active) SignalEmerald else TextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))
                Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(DeskBorder))
                Spacer(modifier = Modifier.height(6.dp))

                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("FX·XAU·BTC", style = MaterialTheme.typography.labelSmall, color = TextMuted)
                    IconButton(
                        onClick = onRefreshRates,
                        modifier = Modifier.size(24.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = "Refresh quotes",
                            tint = DeskCyan,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(4.dp))

                LazyColumn(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    items(quotes, key = { it.symbol }) { q ->
                        val isSel = q.symbol == selectedSymbol
                        val isUp = q.changePercent >= 0.0
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(7.dp))
                                .background(
                                    if (isSel) SignalEmerald.copy(alpha = 0.14f)
                                    else ObsidianBg.copy(alpha = 0.4f)
                                )
                                .clickable { onSelectPair(q.symbol) }
                                .padding(horizontal = 8.dp, vertical = 5.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(
                                    text = q.symbol,
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontFamily = MonoFont,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = if (isSel) SignalEmerald else TextPrimary
                                )
                                Text(
                                    text = if (q.isWsLive) "WS ${q.wsLatencyMs}ms · ${"%.1f".format(q.spreadPips)}p" else "${"%.1f".format(q.spreadPips)}p",
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                                    color = if (q.isWsLive) SignalEmerald else TextMuted
                                )
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    text = ForexFormatters.price(q.mid, q.decimals),
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontFamily = MonoFont,
                                        fontFeatureSettings = "tnum"
                                    ),
                                    color = TextPrimary
                                )
                                Text(
                                    text = ForexFormatters.pct(q.changePercent),
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                                    color = if (isUp) SignalEmerald else KillCrimson
                                )
                            }
                        }
                    }
                }
            }

            // Vertical divider
            Box(modifier = Modifier.fillMaxHeight().width(1.dp).background(DeskBorder))

            // CENTER PANE: Dense Workspace Content
            Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                when (selectedTab) {
                    DeskTab.FLOOR -> DesktopFloorCenter(
                        rules = rules,
                        sessionInfo = sessionInfo,
                        openPositions = openPositions,
                        allJournal = allJournal,
                        auditState = auditState,
                        isPaperMode = isPaperMode,
                        activeBroker = activeBroker,
                        onInspectSeat = onInspectSeat,
                        onFillPaperTrade = onFillPaperTrade,
                        onCopyTicket = onCopyTicket,
                        onNavigateToRules = { onSelectTab(DeskTab.RULES) }
                    )

                    DeskTab.POSITIONS -> PositionsScreen(
                        quotes = quotes,
                        openPositions = openPositions,
                        rules = rules,
                        liveTickRunning = liveTickRunning,
                        isRefreshing = isRefreshing,
                        onToggleTicks = onToggleTicks,
                        onRefreshRates = onRefreshRates,
                        onClosePosition = onClosePosition,
                        onCloseAllPositions = onCloseAllPositions,
                        onStressTest = onStressTest,
                        onAuditPair = { symbol ->
                            onSelectTab(DeskTab.FLOOR)
                            onRunAudit(symbol)
                        }
                    )

                    DeskTab.BROKERS -> BrokersScreen(
                        rules = rules,
                        wsState = wsState,
                        onConnectMt5Ws = onConnectMt5Ws,
                        onDisconnectMt5Ws = onDisconnectMt5Ws,
                        onSelectBrokerServer = onSelectBrokerServer
                    )

                    DeskTab.RULES -> RulesScreen(
                        rules = rules,
                        onUpdateRules = onUpdateRules,
                        onResetAccount = onResetAccount
                    )

                    DeskTab.JOURNAL -> JournalScreen(
                        allRecords = allJournal,
                        filteredRecords = filteredJournal,
                        activeFilter = journalFilter,
                        onSelectFilter = onSelectJournalFilter,
                        onSaveNote = onSaveNote,
                        onDeleteRecord = onDeleteRecord
                    )
                }
            }

            // Vertical divider
            Box(modifier = Modifier.fillMaxHeight().width(1.dp).background(DeskBorder))

            // RIGHT PANE: Persistent Order Ticket & Routed Broker
            Column(
                modifier = Modifier
                    .width(214.dp)
                    .fillMaxHeight()
                    .background(SlateSurface)
                    .verticalScroll(rememberScrollState())
                    .padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("ORDER TICKET", style = MaterialTheme.typography.labelSmall, color = TextMuted)
                    StatusPill(
                        text = if (isPaperMode) "PAPER" else "REAL FEED",
                        accentColor = if (isPaperMode) DeskCyan else TapeAmber
                    )
                }

                if (selectedQuote != null) {
                    ConsoleCard(
                        backgroundColor = SlateSurfaceElevated,
                        contentPadding = 10.dp
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = selectedQuote.symbol,
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontFamily = MonoFont,
                                    fontWeight = FontWeight.Bold
                                ),
                                color = TextPrimary
                            )
                            Text(
                                text = ForexFormatters.pct(selectedQuote.changePercent),
                                style = MaterialTheme.typography.labelSmall,
                                color = if (selectedQuote.changePercent >= 0) SignalEmerald else KillCrimson
                            )
                        }
                        Text(
                            text = ForexFormatters.price(selectedQuote.mid, selectedQuote.decimals),
                            style = MaterialTheme.typography.headlineMedium.copy(
                                fontFamily = MonoFont,
                                fontFeatureSettings = "tnum",
                                fontWeight = FontWeight.Bold
                            ),
                            color = TextPrimary
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        SparklineChart(
                            points = selectedQuote.tickHistory,
                            lineColor = if (selectedQuote.changePercent >= 0) SignalEmerald else KillCrimson,
                            modifier = Modifier.fillMaxWidth().height(34.dp)
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Spd ${selectedQuote.spreadPips}p · ATR ${selectedQuote.atrPips.toInt()}p",
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                            color = TextSecondary
                        )
                    }
                }

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    Surface(
                        onClick = onEnableAutoDirection,
                        shape = RoundedCornerShape(8.dp),
                        color = if (autoDirection) DeskCyan.copy(alpha = 0.22f) else SlateSurfaceElevated,
                        border = BorderStroke(1.dp, if (autoDirection) DeskCyan else DeskBorder),
                        modifier = Modifier.weight(1f).height(48.dp).testTag("dir_auto_button")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                "AUTO",
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFont, fontWeight = FontWeight.Bold),
                                color = if (autoDirection) DeskCyan else TextSecondary
                            )
                        }
                    }
                    Surface(
                        onClick = { onSelectDirection(TradeDirection.LONG) },
                        shape = RoundedCornerShape(8.dp),
                        color = if (!autoDirection && selectedDirection == TradeDirection.LONG) SignalEmerald.copy(alpha = 0.22f) else SlateSurfaceElevated,
                        border = BorderStroke(1.dp, if (!autoDirection && selectedDirection == TradeDirection.LONG) SignalEmerald else DeskBorder),
                        modifier = Modifier.weight(1f).height(48.dp).testTag("dir_buy_button")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                "BUY",
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFont, fontWeight = FontWeight.Bold),
                                color = if (!autoDirection && selectedDirection == TradeDirection.LONG) SignalEmerald else TextSecondary
                            )
                        }
                    }
                    Surface(
                        onClick = { onSelectDirection(TradeDirection.SHORT) },
                        shape = RoundedCornerShape(8.dp),
                        color = if (!autoDirection && selectedDirection == TradeDirection.SHORT) KillCrimson.copy(alpha = 0.22f) else SlateSurfaceElevated,
                        border = BorderStroke(1.dp, if (!autoDirection && selectedDirection == TradeDirection.SHORT) KillCrimson else DeskBorder),
                        modifier = Modifier.weight(1f).height(48.dp).testTag("dir_sell_button")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                "SELL",
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFont, fontWeight = FontWeight.Bold),
                                color = if (!autoDirection && selectedDirection == TradeDirection.SHORT) KillCrimson else TextSecondary
                            )
                        }
                    }
                }

                // FAST / HIGH-IQ AI Engine Toggle
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Surface(
                        onClick = { if (isHighIq) onToggleAiIqMode() },
                        shape = RoundedCornerShape(8.dp),
                        color = if (!isHighIq) DeskCyan.copy(alpha = 0.22f) else SlateSurfaceElevated,
                        border = BorderStroke(1.dp, if (!isHighIq) DeskCyan else DeskBorder),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("ai_mode_fast")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                "FAST",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFamily = MonoFont,
                                    fontWeight = FontWeight.Bold
                                ),
                                color = if (!isHighIq) DeskCyan else TextMuted
                            )
                        }
                    }
                    Surface(
                        onClick = { if (!isHighIq) onToggleAiIqMode() },
                        shape = RoundedCornerShape(8.dp),
                        color = if (isHighIq) SignalEmerald.copy(alpha = 0.2f) else SlateSurfaceElevated,
                        border = BorderStroke(1.dp, if (isHighIq) SignalEmerald else DeskBorder),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("ai_mode_high_iq")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                "HIGH-IQ",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFamily = MonoFont,
                                    fontWeight = FontWeight.Bold
                                ),
                                color = if (isHighIq) SignalEmerald else TextMuted
                            )
                        }
                    }
                }

                val isRunning = auditState is AuditUiState.Running
                Button(
                    onClick = { onRunAudit(selectedSymbol) },
                    enabled = !isRunning && !continuousState.isRunning && selectedQuote != null,
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = SignalEmerald,
                        contentColor = ObsidianBg
                    ),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("desktop_run_audit")
                ) {
                    if (isRunning) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), color = ObsidianBg, strokeWidth = 2.dp)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("AUDITING...", style = MaterialTheme.typography.labelSmall)
                    } else {
                        Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            if (isHighIq) "AUDIT (HIGH-IQ)" else "AUDIT (FAST)",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold)
                        )
                    }
                }

                // Continuous Auto-Trading Control Card (Start / Stop)
                ConsoleCard(
                    backgroundColor = SlateSurfaceElevated,
                    borderColor = if (continuousState.isRunning) SignalEmerald.copy(alpha = 0.65f) else DeskBorder,
                    contentPadding = 10.dp
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("CONTINUOUS DESK", style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp), color = TextMuted)
                        StatusPill(
                            text = if (continuousState.isRunning) "LOOP #${continuousState.cycleCount}" else "STOPPED",
                            accentColor = if (continuousState.isRunning) SignalEmerald else TextMuted
                        )
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = continuousState.statusText,
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                        color = if (continuousState.isRunning) DeskCyan else TextSecondary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "PASS ${continuousState.approvals}",
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFont, fontSize = 10.sp),
                            color = SignalEmerald
                        )
                        Text(
                            text = "VETO ${continuousState.vetoes}",
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFont, fontSize = 10.sp),
                            color = KillCrimson
                        )
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Button(
                            onClick = onStartContinuous,
                            enabled = !continuousState.isRunning,
                            shape = RoundedCornerShape(8.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = SignalEmerald,
                                contentColor = ObsidianBg
                            ),
                            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("continuous_start_button")
                        ) {
                            Icon(Icons.Rounded.PlayArrow, contentDescription = "Start continuous trading", modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(3.dp))
                            Text("START", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold))
                        }
                        Button(
                            onClick = onStopContinuous,
                            enabled = continuousState.isRunning,
                            shape = RoundedCornerShape(8.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = KillCrimson,
                                contentColor = TextPrimary
                            ),
                            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("continuous_stop_button")
                        ) {
                            Icon(Icons.Rounded.Stop, contentDescription = "Stop continuous trading", modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(3.dp))
                            Text("STOP", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold))
                        }
                    }
                }

                ConsoleCard(
                    backgroundColor = SlateSurfaceElevated,
                    borderColor = DeskCyan.copy(alpha = 0.35f),
                    contentPadding = 10.dp,
                    onClick = { onSelectTab(DeskTab.BROKERS) }
                ) {
                    Text("ROUTED SERVER", style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp), color = TextMuted)
                    Text(
                        text = activeBroker.name,
                        style = MaterialTheme.typography.titleSmall.copy(fontFamily = DisplayFont, fontWeight = FontWeight.Bold),
                        color = TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = rules.selectedServer,
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, fontFamily = MonoFont),
                        color = SignalEmerald,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${activeBroker.region} · ${activeBroker.estimatedLatencyMs}ms",
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                        color = TextSecondary
                    )
                }

                Text(
                    text = if (isPaperMode) "Paper execution locks hard SL & trailing stop."
                    else "Real Feed stages MT5/FIX tickets only (live orders locked).",
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                    color = if (isPaperMode) TextMuted else TapeAmber
                )
            }
        }
    }
}

@Composable
private fun DesktopHeaderBar(
    sessionInfo: MarketSessionInfo,
    activeBroker: BrokerProfile,
    selectedServer: String,
    isPaperMode: Boolean,
    riskVetoOn: Boolean,
    isLiveTick: Boolean,
    wsState: Mt5WsState,
    continuousState: ContinuousTradingState,
    onStartContinuous: () -> Unit,
    onStopContinuous: () -> Unit,
    onToggleMode: () -> Unit,
    onOpenBrokers: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(ObsidianBg)
            .padding(horizontal = 12.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clip(RoundedCornerShape(7.dp))
                    .background(Brush.linearGradient(listOf(SignalEmerald.copy(0.28f), DeskCyan.copy(0.22f)))),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Rounded.Shield, contentDescription = null, tint = SignalEmerald, modifier = Modifier.size(16.dp))
            }
            Text(
                text = "TENSEAT FX",
                style = MaterialTheme.typography.titleSmall.copy(fontFamily = DisplayFont, fontWeight = FontWeight.Bold, letterSpacing = 0.8.sp),
                color = TextPrimary
            )
            StatusPill(text = "DESKTOP", accentColor = DeskCyan)
            LivePulseDot(
                color = if (continuousState.isRunning || wsState is Mt5WsState.Connected) SignalEmerald else if (isLiveTick) DeskCyan else TapeAmber,
                size = 6.dp,
                isPulsing = continuousState.isRunning || isLiveTick
            )
            Text(
                text = "${sessionInfo.name} · ${sessionInfo.liquidityLabel}",
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                color = TextMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            // Header Quick Start / Stop Toggle
            if (continuousState.isRunning) {
                Surface(
                    onClick = onStopContinuous,
                    shape = RoundedCornerShape(6.dp),
                    color = KillCrimson.copy(alpha = 0.22f),
                    border = BorderStroke(1.dp, KillCrimson),
                    modifier = Modifier.height(48.dp).testTag("header_stop_continuous")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(Icons.Rounded.Stop, contentDescription = "Stop continuous trading", tint = KillCrimson, modifier = Modifier.size(14.dp))
                        Text(
                            text = "STOP #${continuousState.cycleCount}",
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFont, fontSize = 10.sp, fontWeight = FontWeight.Bold),
                            color = KillCrimson
                        )
                    }
                }
            } else {
                Surface(
                    onClick = onStartContinuous,
                    shape = RoundedCornerShape(6.dp),
                    color = SignalEmerald.copy(alpha = 0.2f),
                    border = BorderStroke(1.dp, SignalEmerald),
                    modifier = Modifier.height(48.dp).testTag("header_start_continuous")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(Icons.Rounded.PlayArrow, contentDescription = "Start continuous trading", tint = SignalEmerald, modifier = Modifier.size(14.dp))
                        Text(
                            text = "START AUTO",
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFont, fontSize = 10.sp, fontWeight = FontWeight.Bold),
                            color = SignalEmerald
                        )
                    }
                }
            }
            val wsText = when (wsState) {
                is Mt5WsState.Connected -> "MT5 WS · ${wsState.latencyMs}ms"
                is Mt5WsState.Connecting -> "MT5 WS..."
                is Mt5WsState.Error -> "WS ERR"
                is Mt5WsState.Disconnected -> "SPOT ANCHOR"
            }
            val wsAccent = when (wsState) {
                is Mt5WsState.Connected -> SignalEmerald
                is Mt5WsState.Connecting -> DeskCyan
                is Mt5WsState.Error -> KillCrimson
                is Mt5WsState.Disconnected -> TextMuted
            }
            Surface(
                onClick = onOpenBrokers,
                shape = RoundedCornerShape(6.dp),
                color = wsAccent.copy(alpha = 0.14f),
                border = BorderStroke(1.dp, wsAccent.copy(alpha = 0.45f)),
                modifier = Modifier.testTag("header_ws_badge")
            ) {
                Text(
                    text = wsText,
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFont, fontSize = 10.sp, fontWeight = FontWeight.Bold),
                    color = wsAccent,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }
            Surface(
                onClick = onOpenBrokers,
                shape = RoundedCornerShape(6.dp),
                color = SlateSurfaceElevated,
                border = BorderStroke(1.dp, DeskBorder)
            ) {
                Text(
                    text = "${activeBroker.name} · ${activeBroker.estimatedLatencyMs}ms",
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFont, fontSize = 10.sp),
                    color = SignalEmerald,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }
            Surface(
                onClick = onToggleMode,
                shape = RoundedCornerShape(6.dp),
                color = if (isPaperMode) DeskCyan.copy(0.18f) else TapeAmber.copy(0.22f),
                border = BorderStroke(1.dp, if (isPaperMode) DeskCyan.copy(0.5f) else TapeAmber.copy(0.6f))
            ) {
                Text(
                    text = if (isPaperMode) "PAPER" else "REAL FEED",
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFont, fontWeight = FontWeight.Bold, fontSize = 10.sp),
                    color = if (isPaperMode) DeskCyan else TapeAmber,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }
            StatusPill(
                text = if (riskVetoOn) "VETO ON" else "VETO OFF",
                accentColor = if (riskVetoOn) KillCrimson else TapeAmber
            )
        }
    }
}

@Composable
private fun DesktopFloorCenter(
    rules: RuleConfig,
    sessionInfo: MarketSessionInfo,
    openPositions: List<PaperPosition>,
    allJournal: List<JournalRecord>,
    auditState: AuditUiState,
    isPaperMode: Boolean,
    activeBroker: BrokerProfile,
    onInspectSeat: (SeatId) -> Unit,
    onFillPaperTrade: () -> Unit,
    onCopyTicket: (String) -> Unit,
    onNavigateToRules: () -> Unit
) {
    val unreal = openPositions.sumOf { it.unrealizedPnlUsd() }
    val totalEquity = rules.accountBalanceUsd + unreal
    val vetoCount = allJournal.count { it.outcomeType == "VETOED" }
    val filledCount = allJournal.count { it.outcomeType == "FILLED" }
    val latestVotesMap = (auditState as? AuditUiState.Completed)
        ?.result?.seatVotes?.associateBy { it.seat } ?: emptyMap()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Compact Desktop Hero Banner
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(SlateSurface)
        ) {
            Image(
                painter = painterResource(id = R.drawable.img_desk_banner_1797675621478),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.matchParentSize()
            )
            Box(
                modifier = Modifier.matchParentSize().background(
                    Brush.horizontalGradient(listOf(ObsidianBg.copy(0.92f), ObsidianBg.copy(0.65f)))
                )
            )
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = if (isPaperMode) "PAPER DESK EQUITY" else "REAL-FEED MONITOR",
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                        color = TextMuted
                    )
                    Text(
                        text = ForexFormatters.usdPlain(totalEquity),
                        style = MaterialTheme.typography.headlineMedium.copy(fontFamily = DisplayFont, fontFeatureSettings = "tnum"),
                        color = TextPrimary
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    MiniStat("PNL", ForexFormatters.usd(unreal), if (unreal >= 0) SignalEmerald else KillCrimson)
                    MiniStat("VETOED", "$vetoCount", KillCrimson)
                    MiniStat("OPEN", "${openPositions.size}", DeskCyan)
                    MiniStat("FILLED", "$filledCount", SignalEmerald)
                    MiniStat("BROKERS", "${BrokerDirectory.brokers.size}", TapeAmber)
                }
            }
        }

        // Running / Verdict / Error Strip
        when (auditState) {
            is AuditUiState.Running -> {
                ConsoleCard(backgroundColor = SlateSurfaceElevated, contentPadding = 10.dp) {
                    Text(auditState.stageText, style = MaterialTheme.typography.labelSmall, color = DeskCyan)
                    Spacer(modifier = Modifier.height(6.dp))
                    LinearProgressIndicator(
                        modifier = Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(4.dp)),
                        color = DeskCyan,
                        trackColor = SlateSurface
                    )
                }
            }
            is AuditUiState.Completed -> {
                val res = auditState.result
                val accent = if (res.approved) SignalEmerald else KillCrimson
                ConsoleCard(
                    backgroundColor = accent.copy(0.1f),
                    borderColor = accent.copy(0.55f),
                    contentPadding = 10.dp
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            Icon(
                                if (res.approved) Icons.Rounded.CheckCircle else Icons.Rounded.Block,
                                contentDescription = null,
                                tint = accent,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "${if (res.approved) "APPROVED ${res.direction.label}" else "VETO ${res.direction.label}: ${res.killedBySeat}"} · ${res.headline}",
                                style = MaterialTheme.typography.labelMedium,
                                color = TextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (res.approved) {
                            Button(
                                onClick = {
                                    if (isPaperMode) {
                                        onFillPaperTrade()
                                    } else {
                                        val ticket = "${activeBroker.name} | ${rules.selectedServer} | ${res.pairSymbol} ${res.direction.label} ${res.recommendedLots}L @ ${res.entryPrice} | SL ${res.stopPips}p | TP1 +${res.targetPips}p"
                                        onCopyTicket(ticket)
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = if (res.direction == TradeDirection.LONG) SignalEmerald else KillCrimson,
                                    contentColor = if (res.direction == TradeDirection.LONG) ObsidianBg else TextPrimary
                                ),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                                modifier = Modifier.height(34.dp)
                            ) {
                                Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(14.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    if (isPaperMode) "${res.direction.label} ${res.recommendedLots}L" else "COPY ${res.direction.label}",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold)
                                )
                            }
                        }
                    }
                }
            }
            is AuditUiState.Error -> {
                ConsoleCard(backgroundColor = KillCrimson.copy(0.12f), borderColor = KillCrimson.copy(0.5f), contentPadding = 10.dp) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(Icons.Rounded.ErrorOutline, contentDescription = null, tint = KillCrimson, modifier = Modifier.size(16.dp))
                        Text(auditState.message, style = MaterialTheme.typography.bodySmall, color = TextPrimary, maxLines = 2)
                    }
                }
            }
            AuditUiState.Idle -> Unit
        }

        // All 10 Seats visible at once in a crisp 5 × 2 Desktop Matrix!
        Text(
            text = "10-SEAT TRADING FLOOR MATRIX (CLICK ANY SEAT)",
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
            color = TextMuted
        )
        SeatId.entries.chunked(5).forEach { rowSeats ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                rowSeats.forEach { seat ->
                    val vote = latestVotesMap[seat]
                    val accent = when {
                        vote?.status == SeatVoteStatus.VETO -> KillCrimson
                        vote?.status == SeatVoteStatus.PASS || vote?.status == SeatVoteStatus.ACTIVE -> SignalEmerald
                        vote?.status == SeatVoteStatus.WARN -> TapeAmber
                        seat.isVetoAuthority && rules.riskVetoEnabled -> KillCrimson
                        else -> DeskCyan
                    }
                    ConsoleCard(
                        modifier = Modifier.weight(1f).testTag("desktop_seat_${seat.callsign.lowercase()}"),
                        borderColor = if (vote?.status == SeatVoteStatus.VETO || (seat.isVetoAuthority && rules.riskVetoEnabled)) accent.copy(0.6f) else DeskBorder,
                        backgroundColor = if (vote?.status == SeatVoteStatus.VETO) KillCrimson.copy(0.1f) else SlateSurface,
                        contentPadding = 8.dp,
                        onClick = { onInspectSeat(seat) }
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("%02d".format(seat.seatNumber), style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp, fontFamily = MonoFont), color = TextMuted)
                            Text(
                                text = vote?.let { "${it.score}" } ?: if (seat.isVetoAuthority && rules.riskVetoEnabled) "VETO" else "ON",
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp, fontWeight = FontWeight.Bold),
                                color = accent
                            )
                        }
                        Spacer(modifier = Modifier.height(3.dp))
                        Text(
                            text = seat.callsign,
                            style = MaterialTheme.typography.titleSmall.copy(fontFamily = DisplayFont, fontWeight = FontWeight.Bold),
                            color = TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = seat.botBuildRole,
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                            color = TextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        // Compact Rule Bar
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            RuleChipCompact("R1 KILL: Spd/ATR ≤ ${rules.maxSpreadToAtrPercent.toInt()}% · Exp ≤ ${rules.maxCurrencyExposurePercent.toInt()}%", KillCrimson, onNavigateToRules, Modifier.weight(1f))
            RuleChipCompact("R2 AUTO-LOT: ${rules.hardStopEquityRiskPercent}% (0.01 min)", TapeAmber, onNavigateToRules, Modifier.weight(1f))
            RuleChipCompact("R3 FOK LOCK: ${if (rules.fokCloseFullAtTop) "100% @ Top" else "50%"} · ${rules.trailBelowPeakPercent.toInt()}% tol", SignalEmerald, onNavigateToRules, Modifier.weight(1f))
        }
    }
}

@Composable
private fun MiniStat(label: String, value: String, color: Color) {
    Column(horizontalAlignment = Alignment.End) {
        Text(label, style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp), color = TextMuted)
        Text(
            value,
            style = MaterialTheme.typography.labelMedium.copy(fontFamily = MonoFont, fontFeatureSettings = "tnum", fontWeight = FontWeight.Bold),
            color = color
        )
    }
}

@Composable
private fun RuleChipCompact(text: String, color: Color, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(8.dp),
        color = color.copy(0.1f),
        border = BorderStroke(1.dp, color.copy(0.35f)),
        modifier = modifier
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp, fontFamily = MonoFont),
            color = TextPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
        )
    }
}

private fun desktopTabIcon(tab: DeskTab, selected: Boolean): ImageVector = when (tab) {
    DeskTab.FLOOR -> if (selected) Icons.Rounded.Dashboard else Icons.Outlined.Dashboard
    DeskTab.POSITIONS -> if (selected) Icons.Rounded.ShowChart else Icons.Outlined.ShowChart
    DeskTab.BROKERS -> if (selected) Icons.Rounded.Dns else Icons.Outlined.Dns
    DeskTab.RULES -> if (selected) Icons.Rounded.Tune else Icons.Outlined.Tune
    DeskTab.JOURNAL -> if (selected) Icons.Rounded.Book else Icons.Outlined.Book
}

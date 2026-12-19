package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.TrendingDown
import androidx.compose.material.icons.rounded.TrendingUp
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.ForexFormatters
import com.example.data.model.PairQuote
import com.example.data.model.PaperPosition
import com.example.data.model.RuleConfig
import com.example.ui.components.ConsoleCard
import com.example.ui.components.SectionHeader
import com.example.ui.components.SparklineChart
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
fun PositionsScreen(
    quotes: List<PairQuote>,
    openPositions: List<PaperPosition>,
    rules: RuleConfig,
    liveTickRunning: Boolean,
    isRefreshing: Boolean,
    onToggleTicks: () -> Unit,
    onRefreshRates: () -> Unit,
    onClosePosition: (PaperPosition) -> Unit,
    onCloseAllPositions: () -> Unit,
    onStressTest: (PaperPosition, Boolean) -> Unit,
    onAuditPair: (String) -> Unit
) {
    val isLiveAnchored = quotes.any { it.isLiveAnchored }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            SectionHeader(
                title = "Open Paper Book",
                subtitle = "GUARD (Seat 8) & EXIT (Seat 9) enforce SL and trailing exits live",
                trailing = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = onToggleTicks,
                            modifier = Modifier.testTag("toggle_ticks_button")
                        ) {
                            Icon(
                                imageVector = if (liveTickRunning) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                contentDescription = if (liveTickRunning) "Pause ticks" else "Resume ticks",
                                tint = if (liveTickRunning) SignalEmerald else TapeAmber
                            )
                        }
                        IconButton(
                            onClick = onRefreshRates,
                            modifier = Modifier.testTag("refresh_rates_button")
                        ) {
                            if (isRefreshing) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp,
                                    color = DeskCyan
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Rounded.Refresh,
                                    contentDescription = "Refresh FX anchor rates",
                                    tint = DeskCyan
                                )
                            }
                        }
                    }
                }
            )
        }

        if (openPositions.isEmpty()) {
            item {
                ConsoleCard(backgroundColor = SlateSurface) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Shield,
                            contentDescription = null,
                            tint = DeskCyan,
                            modifier = Modifier.size(30.dp)
                        )
                        Column {
                            Text(
                                text = "Flat — zero open risk",
                                style = MaterialTheme.typography.titleMedium,
                                color = TextPrimary
                            )
                            Text(
                                text = "Run a 10-seat audit on any FX pair below. Only approved setups can stage a paper fill.",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                        }
                    }
                }
            }
        } else {
            item {
                OutlinedButton(
                    onClick = onCloseAllPositions,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("close_all_fok_button"),
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, KillCrimson.copy(alpha = 0.65f))
                ) {
                    Icon(Icons.Rounded.Close, contentDescription = null, tint = KillCrimson, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        "CLOSE ALL (${openPositions.size}) · FOK → BALANCE",
                        color = KillCrimson,
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold)
                    )
                }
            }
            items(openPositions, key = { it.id }) { pos ->
                OpenPositionCard(
                    position = pos,
                    rules = rules,
                    onClose = { onClosePosition(pos) },
                    onStressTest = { fav -> onStressTest(pos, fav) }
                )
            }
        }

        item {
            Spacer(modifier = Modifier.height(6.dp))
            SectionHeader(
                title = "G8 FX + XAU/USD + BTC/USD Watchlist",
                subtitle = if (isLiveAnchored) "Live ECB + Gold + BTC Spot Anchor · Sim Micro-Ticks" else "Offline Fallback Anchor · Sim Micro-Ticks",
                trailing = {
                    StatusPill(
                        text = if (isLiveAnchored) "LIVE ANCHOR" else "SIM ANCHOR",
                        accentColor = if (isLiveAnchored) SignalEmerald else TapeAmber
                    )
                }
            )
        }

        items(quotes, key = { it.symbol }) { quote ->
            PairQuoteRow(
                quote = quote,
                rules = rules,
                onAudit = { onAuditPair(quote.symbol) }
            )
        }

        item { Spacer(modifier = Modifier.height(14.dp)) }
    }
}

@Composable
private fun OpenPositionCard(
    position: PaperPosition,
    rules: RuleConfig,
    onClose: () -> Unit,
    onStressTest: (Boolean) -> Unit
) {
    val totalPnl = position.totalPnlUsd()
    val rMult = position.currentR()
    val accent = if (totalPnl >= 0.0) SignalEmerald else KillCrimson

    ConsoleCard(
        backgroundColor = SlateSurfaceElevated,
        borderColor = if (position.guardAlert != null) TapeAmber.copy(alpha = 0.7f) else accent.copy(alpha = 0.45f)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = position.pairSymbol,
                    style = MaterialTheme.typography.titleLarge.copy(
                        fontFamily = MonoFont,
                        fontWeight = FontWeight.Bold
                    ),
                    color = TextPrimary
                )
                StatusPill(
                    text = if (position.isLong) "BUY" else "SELL",
                    accentColor = if (position.isLong) SignalEmerald else KillCrimson
                )
                StatusPill(text = position.fillPolicy, accentColor = DeskCyan)
                if (position.profitLocked) {
                    StatusPill(text = "LOCKED", accentColor = SignalEmerald)
                } else if (position.scaledOutHalf) {
                    StatusPill(text = "HALF OFF · TRAIL", accentColor = TapeAmber)
                }
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = ForexFormatters.usd(totalPnl),
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontFamily = MonoFont,
                        fontFeatureSettings = "tnum",
                        fontWeight = FontWeight.Bold
                    ),
                    color = accent
                )
                Text(
                    text = "${ForexFormatters.rMultiple(rMult)} · Peak ${ForexFormatters.usd(position.peakPnlUsd)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = accent
                )
            }
        }

        if (position.guardAlert != null) {
            Spacer(modifier = Modifier.height(6.dp))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(
                    imageVector = Icons.Rounded.Warning,
                    contentDescription = null,
                    tint = TapeAmber,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = "GUARD ALERT: ${position.guardAlert}",
                    style = MaterialTheme.typography.labelSmall,
                    color = TapeAmber
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            PositionMetric("ENTRY (${"%.2f".format(position.remainingLots)}L)", ForexFormatters.price(position.entryPrice, position.decimals))
            PositionMetric("MARK", ForexFormatters.price(position.currentPrice, position.decimals))
            PositionMetric(
                when {
                    position.profitLocked -> "LOCK SL"
                    position.trailingActive -> "TRAIL SL"
                    else -> "HARD SL"
                },
                ForexFormatters.price(position.stopLossPrice, position.decimals),
                color = if (position.profitLocked) SignalEmerald else if (position.trailingActive) TapeAmber else KillCrimson
            )
            PositionMetric(
                "FOK TP (${rules.scaleOutTargetR}R)",
                ForexFormatters.price(position.takeProfit1Price, position.decimals),
                color = SignalEmerald
            )
        }

        Spacer(modifier = Modifier.height(12.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedButton(
                onClick = { onStressTest(true) },
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .testTag("sim_surge_button"),
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, SignalEmerald.copy(alpha = 0.5f))
            ) {
                Icon(Icons.Rounded.TrendingUp, contentDescription = null, tint = SignalEmerald, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("Sim TP1", color = SignalEmerald, style = MaterialTheme.typography.labelSmall)
            }
            OutlinedButton(
                onClick = { onStressTest(false) },
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .testTag("sim_flash_button"),
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, KillCrimson.copy(alpha = 0.5f))
            ) {
                Icon(Icons.Rounded.TrendingDown, contentDescription = null, tint = KillCrimson, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("Flash SL", color = KillCrimson, style = MaterialTheme.typography.labelSmall)
            }
            OutlinedButton(
                onClick = onClose,
                modifier = Modifier
                    .height(48.dp)
                    .testTag("close_position_button"),
                shape = RoundedCornerShape(10.dp),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = TextPrimary),
                border = BorderStroke(1.dp, TapeAmber.copy(alpha = 0.6f))
            ) {
                Icon(Icons.Rounded.Close, contentDescription = "Close FOK position", tint = TapeAmber, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("CLOSE", color = TapeAmber, style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold))
            }
        }
    }
}

@Composable
private fun PositionMetric(
    label: String,
    value: String,
    color: androidx.compose.ui.graphics.Color = TextPrimary
) {
    Column {
        Text(text = label, style = MaterialTheme.typography.labelSmall, color = TextMuted)
        Text(
            text = value,
            style = MaterialTheme.typography.labelMedium.copy(
                fontFamily = MonoFont,
                fontFeatureSettings = "tnum"
            ),
            color = color
        )
    }
}

@Composable
private fun PairQuoteRow(
    quote: PairQuote,
    rules: RuleConfig,
    onAudit: () -> Unit
) {
    val isUp = quote.changePercent >= 0.0
    val lineColor = if (isUp) SignalEmerald else KillCrimson
    val spreadBreach = quote.spreadToAtrPercent > rules.maxSpreadToAtrPercent || quote.spreadPips > rules.maxSpreadPips

    ConsoleCard(
        backgroundColor = SlateSurface,
        borderColor = if (spreadBreach) KillCrimson.copy(alpha = 0.4f) else DeskBorder,
        contentPadding = 12.dp,
        onClick = onAudit
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Column(modifier = Modifier.width(86.dp)) {
                Text(
                    text = quote.symbol,
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontFamily = MonoFont,
                        fontWeight = FontWeight.Bold
                    ),
                    color = TextPrimary
                )
                Text(
                    text = "Spd ${quote.spreadPips}p · ${"%.0f".format(quote.adrUsedPercent)}% ADR",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (spreadBreach) KillCrimson else TextMuted
                )
            }

            SparklineChart(
                points = quote.tickHistory,
                lineColor = lineColor,
                modifier = Modifier
                    .weight(1f)
                    .height(34.dp)
            )

            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = ForexFormatters.price(quote.mid, quote.decimals),
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontFamily = MonoFont,
                        fontFeatureSettings = "tnum",
                        fontWeight = FontWeight.Bold
                    ),
                    color = TextPrimary
                )
                Text(
                    text = ForexFormatters.pct(quote.changePercent),
                    style = MaterialTheme.typography.labelSmall,
                    color = lineColor
                )
            }

            IconButton(
                onClick = onAudit,
                modifier = Modifier.testTag("audit_row_${quote.symbol.replace("/", "_")}")
            ) {
                Icon(
                    imageVector = Icons.Rounded.AutoAwesome,
                    contentDescription = "Audit ${quote.symbol}",
                    tint = DeskCyan,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.TrendingDown
import androidx.compose.material.icons.rounded.TrendingUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ai.AuditUiState
import com.example.data.model.DeskAuditResult
import com.example.data.model.ForexFormatters
import com.example.data.model.JournalRecord
import com.example.data.model.MarketSessionInfo
import com.example.data.model.PairQuote
import com.example.data.model.PaperPosition
import com.example.data.model.RuleConfig
import com.example.data.model.SeatId
import com.example.data.model.SeatVote
import com.example.data.model.SeatVoteStatus
import com.example.data.model.TradeDirection
import com.example.ui.components.ConsoleCard
import com.example.ui.components.SectionHeader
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
fun FloorScreen(
    quotes: List<PairQuote>,
    selectedSymbol: String,
    selectedDirection: TradeDirection,
    rules: RuleConfig,
    sessionInfo: MarketSessionInfo,
    openPositions: List<PaperPosition>,
    journalRecords: List<JournalRecord>,
    auditState: AuditUiState,
    onSelectPair: (String) -> Unit,
    onSelectDirection: (TradeDirection) -> Unit,
    onRunAudit: () -> Unit,
    onFillPaperTrade: () -> Unit,
    onInspectSeat: (SeatId) -> Unit,
    onNavigateToRules: () -> Unit,
    isExpanded: Boolean
) {
    val selectedQuote = quotes.firstOrNull { it.symbol == selectedSymbol }
    val unrealizedPnl = openPositions.sumOf { it.unrealizedPnlUsd() }
    val totalEquity = rules.accountBalanceUsd + unrealizedPnl
    val vetoCount = journalRecords.count { it.outcomeType == "VETOED" }
    val filledCount = journalRecords.count { it.outcomeType == "FILLED" }
    val latestVotesMap = (auditState as? AuditUiState.Completed)
        ?.result?.seatVotes?.associateBy { it.seat } ?: emptyMap()

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // 1. Hero Institutional Equity Banner with generated art
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .background(SlateSurface)
            ) {
                Image(
                    painter = painterResource(id = R.drawable.img_desk_banner_1797675621478),
                    contentDescription = "Forex liquidity desk backdrop",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .matchParentSize()
                )
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .background(
                            Brush.horizontalGradient(
                                colors = listOf(
                                    ObsidianBg.copy(alpha = 0.92f),
                                    ObsidianBg.copy(alpha = 0.72f),
                                    ObsidianBg.copy(alpha = 0.45f)
                                )
                            )
                        )
                )
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = "PAPER DESK EQUITY",
                                style = MaterialTheme.typography.labelSmall,
                                color = TextMuted
                            )
                            Text(
                                text = ForexFormatters.usdPlain(totalEquity),
                                style = MaterialTheme.typography.displayLarge.copy(
                                    fontFamily = DisplayFont,
                                    fontFeatureSettings = "tnum"
                                ),
                                color = TextPrimary
                            )
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            StatusPill(
                                text = sessionInfo.liquidityLabel.uppercase(),
                                accentColor = if (sessionInfo.isOpen) SignalEmerald else TapeAmber
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = ForexFormatters.usd(unrealizedPnl),
                                style = MaterialTheme.typography.labelLarge.copy(
                                    fontFamily = MonoFont,
                                    fontFeatureSettings = "tnum"
                                ),
                                color = if (unrealizedPnl >= 0.0) SignalEmerald else KillCrimson
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        HeroMetricTile(
                            label = "VETOED",
                            value = vetoCount.toString(),
                            accent = KillCrimson,
                            modifier = Modifier.weight(1f)
                        )
                        HeroMetricTile(
                            label = "OPEN BOOK",
                            value = openPositions.size.toString(),
                            accent = DeskCyan,
                            modifier = Modifier.weight(1f)
                        )
                        HeroMetricTile(
                            label = "FILLED",
                            value = filledCount.toString(),
                            accent = SignalEmerald,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }

        // 2. Three Non-Negotiable Rules Lock Strip
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                RulePill(
                    num = "R1",
                    label = "Spread/ATR ≤ ${rules.maxSpreadToAtrPercent.toInt()}% · Exp ≤ ${rules.maxCurrencyExposurePercent.toInt()}%",
                    color = KillCrimson,
                    onClick = onNavigateToRules
                )
                RulePill(
                    num = "R2",
                    label = "Hard SL ${rules.hardStopEquityRiskPercent}% (${rules.maxHardStopPips.toInt()}p)",
                    color = TapeAmber,
                    onClick = onNavigateToRules
                )
                RulePill(
                    num = "R3",
                    label = "Half @ ${rules.scaleOutTargetR}R · Trail ${rules.trailBelowPeakPercent.toInt()}%",
                    color = SignalEmerald,
                    onClick = onNavigateToRules
                )
            }
        }

        // 3. Lead Dispatch / Run 10-Seat AI Audit Panel
        item {
            ConsoleCard(
                backgroundColor = SlateSurfaceElevated,
                borderColor = DeskBorder
            ) {
                SectionHeader(
                    title = "Dispatch Lead to 10-Seat Floor",
                    subtitle = "10 AI agents audit liquidity, flow, macro & timing before fill"
                )
                Spacer(modifier = Modifier.height(10.dp))

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    quotes.forEach { q ->
                        val isSelected = q.symbol == selectedSymbol
                        FilterChip(
                            selected = isSelected,
                            onClick = { onSelectPair(q.symbol) },
                            label = {
                                Text(
                                    text = q.symbol,
                                    style = MaterialTheme.typography.labelMedium.copy(fontFamily = MonoFont)
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = SignalEmerald.copy(alpha = 0.2f),
                                selectedLabelColor = SignalEmerald,
                                containerColor = SlateSurface,
                                labelColor = TextSecondary
                            ),
                            border = FilterChipDefaults.filterChipBorder(
                                enabled = true,
                                selected = isSelected,
                                borderColor = DeskBorder,
                                selectedBorderColor = SignalEmerald.copy(alpha = 0.6f)
                            ),
                            modifier = Modifier.testTag("pair_chip_${q.symbol.replace("/", "_")}")
                        )
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                if (selectedQuote != null) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = ForexFormatters.price(selectedQuote.mid, selectedQuote.decimals),
                                style = MaterialTheme.typography.headlineMedium.copy(
                                    fontFamily = MonoFont,
                                    fontFeatureSettings = "tnum",
                                    fontWeight = FontWeight.Bold
                                ),
                                color = TextPrimary
                            )
                            Text(
                                text = "Spread ${selectedQuote.spreadPips}p · ATR ${selectedQuote.atrPips.toInt()}p (${"%.1f".format(selectedQuote.spreadToAtrPercent)}%)",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (selectedQuote.spreadToAtrPercent > rules.maxSpreadToAtrPercent) KillCrimson else TextSecondary
                            )
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            DirectionButton(
                                label = "BUY",
                                icon = Icons.Rounded.TrendingUp,
                                selected = selectedDirection == TradeDirection.LONG,
                                accent = SignalEmerald,
                                onClick = { onSelectDirection(TradeDirection.LONG) }
                            )
                            DirectionButton(
                                label = "SELL",
                                icon = Icons.Rounded.TrendingDown,
                                selected = selectedDirection == TradeDirection.SHORT,
                                accent = KillCrimson,
                                onClick = { onSelectDirection(TradeDirection.SHORT) }
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                val isRunning = auditState is AuditUiState.Running
                Button(
                    onClick = onRunAudit,
                    enabled = !isRunning && selectedQuote != null,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("run_audit_button"),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = SignalEmerald,
                        contentColor = ObsidianBg,
                        disabledContainerColor = SignalEmerald.copy(alpha = 0.25f)
                    )
                ) {
                    if (isRunning) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            color = ObsidianBg,
                            strokeWidth = 2.5.dp
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = "Auditing ${selectedSymbol}...",
                            style = MaterialTheme.typography.labelLarge
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.AutoAwesome,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "RUN 10-SEAT AUDIT · ${selectedSymbol}",
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                }

                AnimatedVisibility(
                    visible = auditState is AuditUiState.Running,
                    enter = fadeIn(),
                    exit = fadeOut()
                ) {
                    if (auditState is AuditUiState.Running) {
                        Column(modifier = Modifier.padding(top = 12.dp)) {
                            LinearProgressIndicator(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(4.dp)
                                    .clip(RoundedCornerShape(4.dp)),
                                color = DeskCyan,
                                trackColor = SlateSurface
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = auditState.stageText,
                                style = MaterialTheme.typography.labelSmall,
                                color = DeskCyan
                            )
                        }
                    }
                }
            }
        }

        // 4. Audit Verdict Card (Completed or Error)
        if (auditState is AuditUiState.Completed) {
            item {
                AuditVerdictCard(
                    result = auditState.result,
                    onFillPaperTrade = onFillPaperTrade,
                    onInspectSeat = onInspectSeat
                )
            }
        } else if (auditState is AuditUiState.Error) {
            item {
                ConsoleCard(
                    backgroundColor = KillCrimson.copy(alpha = 0.1f),
                    borderColor = KillCrimson.copy(alpha = 0.5f)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.ErrorOutline,
                            contentDescription = null,
                            tint = KillCrimson,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "DESK AI ERROR",
                            style = MaterialTheme.typography.labelSmall,
                            color = KillCrimson
                        )
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = auditState.message,
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextPrimary
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    OutlinedButton(
                        onClick = onRunAudit,
                        border = BorderStroke(1.dp, KillCrimson.copy(alpha = 0.6f))
                    ) {
                        Text("Retry Audit", color = TextPrimary)
                    }
                }
            }
        }

        // 5. The 10-Seat Trading Floor Grid
        item {
            SectionHeader(
                title = "The 10-Seat Trading Floor",
                subtitle = "Tap any seat to inspect its Forex conversion & gate check"
            )
        }

        val seats = SeatId.entries
        val columns = if (isExpanded) 5 else 2
        val chunkedSeats = seats.chunked(columns)
        chunkedSeats.forEach { rowSeats ->
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    rowSeats.forEach { seat ->
                        SeatFloorCard(
                            seat = seat,
                            vote = latestVotesMap[seat],
                            riskVetoEnabled = rules.riskVetoEnabled,
                            onClick = { onInspectSeat(seat) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                    repeat(columns - rowSeats.size) {
                        Spacer(modifier = Modifier.weight(1f))
                    }
                }
            }
        }

        item { Spacer(modifier = Modifier.height(12.dp)) }
    }
}

@Composable
private fun HeroMetricTile(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(ObsidianBg.copy(alpha = 0.65f))
            .padding(horizontal = 10.dp, vertical = 8.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = TextMuted
        )
        Text(
            text = value,
            style = MaterialTheme.typography.titleLarge.copy(
                fontFamily = MonoFont,
                fontFeatureSettings = "tnum",
                fontWeight = FontWeight.Bold
            ),
            color = accent
        )
    }
}

@Composable
private fun RulePill(
    num: String,
    label: String,
    color: Color,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(10.dp),
        color = color.copy(alpha = 0.1f),
        border = BorderStroke(1.dp, color.copy(alpha = 0.35f)),
        modifier = Modifier.height(48.dp)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.Lock,
                contentDescription = null,
                tint = color,
                modifier = Modifier.size(14.dp)
            )
            Text(
                text = num,
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                color = color
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFont),
                color = TextPrimary,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun DirectionButton(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    selected: Boolean,
    accent: Color,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(10.dp),
        color = if (selected) accent.copy(alpha = 0.2f) else SlateSurface,
        border = BorderStroke(1.dp, if (selected) accent else DeskBorder),
        modifier = Modifier
            .height(48.dp)
            .testTag("dir_${label.lowercase()}")
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (selected) accent else TextSecondary,
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium.copy(fontFamily = MonoFont),
                color = if (selected) accent else TextSecondary
            )
        }
    }
}

@Composable
private fun SeatFloorCard(
    seat: SeatId,
    vote: SeatVote?,
    riskVetoEnabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val accentColor = when {
        vote?.status == SeatVoteStatus.VETO -> KillCrimson
        vote?.status == SeatVoteStatus.PASS || vote?.status == SeatVoteStatus.ACTIVE -> SignalEmerald
        vote?.status == SeatVoteStatus.WARN -> TapeAmber
        seat.isVetoAuthority && riskVetoEnabled -> KillCrimson
        else -> DeskCyan
    }

    val statusText = when {
        vote != null -> "${vote.status.name} ${vote.score}"
        seat.isVetoAuthority && riskVetoEnabled -> "ARMED"
        seat == SeatId.GUARD -> "WATCHING"
        seat == SeatId.JOURNAL -> "LOGGING"
        else -> "ONLINE"
    }

    ConsoleCard(
        modifier = modifier.testTag("seat_card_${seat.callsign.lowercase()}"),
        borderColor = if (vote?.status == SeatVoteStatus.VETO || (seat.isVetoAuthority && riskVetoEnabled)) {
            accentColor.copy(alpha = 0.55f)
        } else DeskBorder,
        backgroundColor = if (vote?.status == SeatVoteStatus.VETO) KillCrimson.copy(alpha = 0.08f) else SlateSurface,
        contentPadding = 12.dp,
        onClick = onClick
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "%02d".format(seat.seatNumber),
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFamily = MonoFont,
                    fontWeight = FontWeight.Bold
                ),
                color = TextMuted
            )
            StatusPill(
                text = statusText,
                accentColor = accentColor
            )
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = seat.callsign,
            style = MaterialTheme.typography.titleMedium.copy(
                fontFamily = DisplayFont,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.5.sp
            ),
            color = TextPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = seat.forexRole,
            style = MaterialTheme.typography.bodySmall,
            color = TextSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        if (vote != null) {
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = vote.reason,
                style = MaterialTheme.typography.bodySmall,
                color = TextMuted,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun AuditVerdictCard(
    result: DeskAuditResult,
    onFillPaperTrade: () -> Unit,
    onInspectSeat: (SeatId) -> Unit
) {
    val accent = if (result.approved) SignalEmerald else KillCrimson
    ConsoleCard(
        backgroundColor = accent.copy(alpha = 0.08f),
        borderColor = accent.copy(alpha = 0.6f)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = if (result.approved) Icons.Rounded.CheckCircle else Icons.Rounded.Block,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(22.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (result.approved) "UNANIMOUS APPROVAL" else "VETOED BY ${result.killedBySeat ?: "RISK"}",
                    style = MaterialTheme.typography.labelLarge.copy(fontFamily = MonoFont),
                    color = accent
                )
            }
            StatusPill(text = "${result.confidenceScore}%", accentColor = accent)
        }

        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = result.headline,
            style = MaterialTheme.typography.titleMedium,
            color = TextPrimary
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = "${result.pairSymbol} ${result.direction.label} · ${result.engineLabel}",
            style = MaterialTheme.typography.labelSmall,
            color = TextMuted
        )

        Spacer(modifier = Modifier.height(10.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            HeroMetricTile(
                label = "STOP (R2)",
                value = "${"%.1f".format(result.stopPips)}p",
                accent = KillCrimson,
                modifier = Modifier.weight(1f)
            )
            HeroMetricTile(
                label = "TP1 (R3)",
                value = "${"%.1f".format(result.targetPips)}p",
                accent = SignalEmerald,
                modifier = Modifier.weight(1f)
            )
            HeroMetricTile(
                label = "SIZE",
                value = "${result.recommendedLots}L",
                accent = DeskCyan,
                modifier = Modifier.weight(1f)
            )
        }

        Spacer(modifier = Modifier.height(10.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            result.seatVotes.forEach { vote ->
                val chipColor = when (vote.status) {
                    SeatVoteStatus.PASS, SeatVoteStatus.ACTIVE -> SignalEmerald
                    SeatVoteStatus.VETO -> KillCrimson
                    SeatVoteStatus.WARN -> TapeAmber
                    SeatVoteStatus.STANDBY -> TextMuted
                }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(chipColor.copy(alpha = 0.16f))
                        .clickable { onInspectSeat(vote.seat) }
                        .padding(horizontal = 8.dp, vertical = 6.dp)
                ) {
                    Text(
                        text = "${vote.seat.callsign} ${vote.score}",
                        style = MaterialTheme.typography.labelSmall,
                        color = chipColor
                    )
                }
            }
        }

        if (result.approved) {
            Spacer(modifier = Modifier.height(12.dp))
            Button(
                onClick = onFillPaperTrade,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("fill_paper_button"),
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = SignalEmerald,
                    contentColor = ObsidianBg
                )
            ) {
                Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "STAGE PAPER FILL · ${result.recommendedLots} LOTS",
                    style = MaterialTheme.typography.labelLarge
                )
            }
        }
    }
}

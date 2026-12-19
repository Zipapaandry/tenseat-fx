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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.GppGood
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.RuleConfig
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
import kotlin.math.roundToInt

@Composable
fun RulesScreen(
    rules: RuleConfig,
    onUpdateRules: ((RuleConfig) -> RuleConfig) -> Unit,
    onResetAccount: () -> Unit
) {
    var showVetoDisableDialog by remember { mutableStateOf(false) }
    var showResetDialog by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            SectionHeader(
                title = "3 Non-Negotiable Forex Rules",
                subtitle = "Micro-account ($10+) auto-lots, Peak-Lock FOK exit & 10-agent roles"
            )
        }

        // Paper Capital Presets (including $10 micro-account compounding test)
        item {
            ConsoleCard(backgroundColor = SlateSurfaceElevated, borderColor = DeskCyan.copy(alpha = 0.4f)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("PAPER CAPITAL PRESET", style = MaterialTheme.typography.labelSmall, color = TextMuted)
                    StatusPill(text = "BAL $${"%,.2f".format(rules.accountBalanceUsd)}", accentColor = DeskCyan)
                }
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "Test 10-agent auto-compounding from $10 micro-capital using 0.01 MT5 lot steps (1:${rules.accountLeverage} leverage).",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )
                Spacer(modifier = Modifier.height(8.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(10.0 to "$10", 50.0 to "$50", 500.0 to "$500", 100_000.0 to "$100K").forEach { (amt, label) ->
                        OutlinedButton(
                            onClick = { onUpdateRules { it.copy(accountBalanceUsd = amt, startingBalanceUsd = amt) } },
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(
                                1.dp,
                                if (kotlin.math.abs(rules.startingBalanceUsd - amt) < 0.5) SignalEmerald else DeskBorder
                            ),
                            contentPadding = PaddingValues(horizontal = 4.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("capital_preset_${label.replace("$", "").lowercase()}")
                        ) {
                            Text(
                                label,
                                style = MaterialTheme.typography.labelMedium.copy(fontFamily = MonoFont, fontWeight = FontWeight.Bold),
                                color = if (kotlin.math.abs(rules.startingBalanceUsd - amt) < 0.5) SignalEmerald else TextPrimary
                            )
                        }
                    }
                }
            }
        }

        // Master RISK Veto Switch
        item {
            ConsoleCard(
                backgroundColor = if (rules.riskVetoEnabled) KillCrimson.copy(alpha = 0.08f) else SlateSurface,
                borderColor = if (rules.riskVetoEnabled) KillCrimson.copy(alpha = 0.55f) else TapeAmber.copy(alpha = 0.5f)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = if (rules.riskVetoEnabled) Icons.Rounded.GppGood else Icons.Rounded.Warning,
                            contentDescription = null,
                            tint = if (rules.riskVetoEnabled) KillCrimson else TapeAmber,
                            modifier = Modifier.size(26.dp)
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Text(
                                text = "Seat 3 · RISK Veto Authority",
                                style = MaterialTheme.typography.titleMedium,
                                color = TextPrimary
                            )
                            Text(
                                text = if (rules.riskVetoEnabled) "Hard instant-kill gate is armed" else "Warning: deterministic veto bypassed",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                        }
                    }
                    Switch(
                        checked = rules.riskVetoEnabled,
                        onCheckedChange = { enable ->
                            if (!enable) showVetoDisableDialog = true
                            else onUpdateRules { it.copy(riskVetoEnabled = true) }
                        },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = TextPrimary,
                            checkedTrackColor = KillCrimson,
                            uncheckedThumbColor = TapeAmber
                        ),
                        modifier = Modifier.testTag("risk_veto_switch")
                    )
                }
            }
        }

        // Rule 01
        item {
            ConsoleCard(backgroundColor = SlateSurfaceElevated, borderColor = KillCrimson.copy(alpha = 0.35f)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    StatusPill(text = "RULE 01 · INSTANT KILL", accentColor = KillCrimson)
                    Text("Liquidity & Exposure", style = MaterialTheme.typography.labelSmall, color = TextMuted)
                }
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "Replaces: \"Liquidity < 10x or top 10 wallets > 22%\"",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )
                Spacer(modifier = Modifier.height(10.dp))

                RuleSlider(
                    label = "Max Spread / ATR Ratio",
                    valueText = "${rules.maxSpreadToAtrPercent.roundToInt()}%",
                    value = rules.maxSpreadToAtrPercent.toFloat(),
                    range = 4f..25f,
                    accent = KillCrimson,
                    onValueChange = { v -> onUpdateRules { it.copy(maxSpreadToAtrPercent = v.roundToInt().toDouble()) } }
                )
                RuleSlider(
                    label = "Max Single-Currency Net Exposure",
                    valueText = "${rules.maxCurrencyExposurePercent.roundToInt()}%",
                    value = rules.maxCurrencyExposurePercent.toFloat(),
                    range = 10f..40f,
                    accent = KillCrimson,
                    onValueChange = { v -> onUpdateRules { it.copy(maxCurrencyExposurePercent = v.roundToInt().toDouble()) } }
                )
                RuleSlider(
                    label = "Max Rollover Spread",
                    valueText = "${"%.1f".format(rules.maxSpreadPips)} pips",
                    value = rules.maxSpreadPips.toFloat(),
                    range = 1.0f..5.0f,
                    accent = KillCrimson,
                    onValueChange = { v ->
                        val rounded = (v * 2f).roundToInt() / 2.0
                        onUpdateRules { it.copy(maxSpreadPips = rounded) }
                    }
                )
            }
        }

        // Rule 02
        item {
            ConsoleCard(backgroundColor = SlateSurfaceElevated, borderColor = TapeAmber.copy(alpha = 0.35f)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    StatusPill(text = "RULE 02 · ON FILL", accentColor = TapeAmber)
                    Text("Hard Stop Lock", style = MaterialTheme.typography.labelSmall, color = TextMuted)
                }
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "Replaces: \"Hard -15% stop attached the millisecond a fill lands\"",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )
                Spacer(modifier = Modifier.height(10.dp))

                RuleSlider(
                    label = "Equity Risk per Trade",
                    valueText = "${"%.2f".format(rules.hardStopEquityRiskPercent)}%",
                    value = rules.hardStopEquityRiskPercent.toFloat(),
                    range = 0.5f..5.0f,
                    accent = TapeAmber,
                    onValueChange = { v ->
                        val rounded = (v * 4f).roundToInt() / 4.0
                        onUpdateRules { it.copy(hardStopEquityRiskPercent = rounded) }
                    }
                )
                RuleSlider(
                    label = "Max Hard Stop Distance",
                    valueText = "${rules.maxHardStopPips.roundToInt()} pips",
                    value = rules.maxHardStopPips.toFloat(),
                    range = 10f..60f,
                    accent = TapeAmber,
                    onValueChange = { v -> onUpdateRules { it.copy(maxHardStopPips = v.roundToInt().toDouble()) } }
                )
            }
        }

        // Rule 03
        item {
            ConsoleCard(backgroundColor = SlateSurfaceElevated, borderColor = SignalEmerald.copy(alpha = 0.35f)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    StatusPill(text = "RULE 03 · EXIT", accentColor = SignalEmerald)
                    Text("Scale & Peak Trail", style = MaterialTheme.typography.labelSmall, color = TextMuted)
                }
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "Replaces: \"Take half off at +80%, trail remainder 15% below peak\"",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )
                Spacer(modifier = Modifier.height(10.dp))

                RuleSlider(
                    label = "Scale-Out Half Target (TP1)",
                    valueText = "+${"%.1f".format(rules.scaleOutTargetR)}R",
                    value = rules.scaleOutTargetR.toFloat(),
                    range = 1.0f..4.0f,
                    accent = SignalEmerald,
                    onValueChange = { v ->
                        val rounded = (v * 2f).roundToInt() / 2.0
                        onUpdateRules { it.copy(scaleOutTargetR = rounded) }
                    }
                )
                RuleSlider(
                    label = "Max Peak Reversal Tolerance",
                    valueText = "${rules.trailBelowPeakPercent.roundToInt()}% off top",
                    value = rules.trailBelowPeakPercent.toFloat(),
                    range = 3f..30f,
                    accent = SignalEmerald,
                    onValueChange = { v -> onUpdateRules { it.copy(trailBelowPeakPercent = v.roundToInt().toDouble()) } }
                )
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Zero-Reversal Peak-Lock Shield", style = MaterialTheme.typography.bodyMedium, color = TextPrimary)
                        Text("Locks above BE at +0.55R so winners never flip red", style = MaterialTheme.typography.bodySmall, color = TextMuted)
                    }
                    Switch(
                        checked = rules.peakLockEnabled,
                        onCheckedChange = { on -> onUpdateRules { it.copy(peakLockEnabled = on) } },
                        colors = SwitchDefaults.colors(checkedTrackColor = SignalEmerald),
                        modifier = Modifier.testTag("peak_lock_switch")
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Full FOK Close at Max Top TP", style = MaterialTheme.typography.bodyMedium, color = TextPrimary)
                        Text("Closes 100% via ORDER_FILLING_FOK and credits balance", style = MaterialTheme.typography.bodySmall, color = TextMuted)
                    }
                    Switch(
                        checked = rules.fokCloseFullAtTop,
                        onCheckedChange = { on -> onUpdateRules { it.copy(fokCloseFullAtTop = on) } },
                        colors = SwitchDefaults.colors(checkedTrackColor = DeskCyan),
                        modifier = Modifier.testTag("fok_full_close_switch")
                    )
                }
            }
        }

        // Cumulative 10-Agent Bot-Building Roles
        item {
            ConsoleCard(backgroundColor = SlateSurface) {
                SectionHeader(title = "10-Agent Bot Build & Adaptability Roles")
                Spacer(modifier = Modifier.height(8.dp))
                com.example.data.model.SeatId.entries.forEach { seat ->
                    ConversionRow("${"%02d".format(seat.seatNumber)} · ${seat.callsign}", seat.botBuildRole)
                }
            }
        }

        // Reset Paper Account
        item {
            OutlinedButton(
                onClick = { showResetDialog = true },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("reset_account_button"),
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, DeskCyan.copy(alpha = 0.4f))
            ) {
                Icon(Icons.Rounded.RestartAlt, contentDescription = null, tint = DeskCyan, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("Reset Paper Account ($100,000)", color = DeskCyan, style = MaterialTheme.typography.labelLarge)
            }
        }

        item { Spacer(modifier = Modifier.height(14.dp)) }
    }

    if (showVetoDisableDialog) {
        AlertDialog(
            onDismissRequest = { showVetoDisableDialog = false },
            containerColor = SlateSurfaceElevated,
            title = { Text("Bypass RISK Veto?", color = TextPrimary) },
            text = {
                Text(
                    "Disabling Seat 3 removes the deterministic instant-kill check for Spread/ATR, rollover spikes, and 22% currency exposure.",
                    color = TextSecondary
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onUpdateRules { it.copy(riskVetoEnabled = false) }
                        showVetoDisableDialog = false
                    }
                ) { Text("Disable Anyway", color = TapeAmber) }
            },
            dismissButton = {
                TextButton(onClick = { showVetoDisableDialog = false }) {
                    Text("Keep Armed", color = SignalEmerald)
                }
            }
        )
    }

    if (showResetDialog) {
        AlertDialog(
            onDismissRequest = { showResetDialog = false },
            containerColor = SlateSurfaceElevated,
            title = { Text("Reset Paper Desk?", color = TextPrimary) },
            text = {
                Text(
                    "This clears open simulated positions and journal entries, restoring balance to $100,000.00 and default rules.",
                    color = TextSecondary
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onResetAccount()
                        showResetDialog = false
                    }
                ) { Text("Reset", color = KillCrimson) }
            },
            dismissButton = {
                TextButton(onClick = { showResetDialog = false }) {
                    Text("Cancel", color = TextSecondary)
                }
            }
        )
    }
}

@Composable
private fun RuleSlider(
    label: String,
    valueText: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    accent: Color,
    onValueChange: (Float) -> Unit
) {
    Column(modifier = Modifier.padding(top = 4.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(text = label, style = MaterialTheme.typography.bodyMedium, color = TextPrimary)
            Text(
                text = valueText,
                style = MaterialTheme.typography.labelLarge.copy(
                    fontFamily = MonoFont,
                    fontWeight = FontWeight.Bold
                ),
                color = accent
            )
        }
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = onValueChange,
            valueRange = range,
            colors = SliderDefaults.colors(
                thumbColor = accent,
                activeTrackColor = accent,
                inactiveTrackColor = SlateSurface
            )
        )
    }
}

@Composable
private fun ConversionRow(from: String, to: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = from,
            style = MaterialTheme.typography.bodySmall,
            color = TextMuted,
            modifier = Modifier.weight(1f)
        )
        Icon(
            imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
            contentDescription = null,
            tint = DeskCyan,
            modifier = Modifier.size(14.dp)
        )
        Text(
            text = to,
            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
            color = SignalEmerald,
            modifier = Modifier.weight(1f)
        )
    }
}

package com.example.ui.screens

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
import androidx.compose.material.icons.rounded.Book
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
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
import com.example.data.model.ForexFormatters
import com.example.data.model.JournalFilter
import com.example.data.model.JournalRecord
import com.example.data.model.SeatVoteStatus
import com.example.data.repository.ForexDeskRepository
import com.example.ui.components.ConsoleCard
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusPill
import com.example.ui.theme.DeskBorder
import com.example.ui.theme.DeskCyan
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
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun JournalScreen(
    allRecords: List<JournalRecord>,
    filteredRecords: List<JournalRecord>,
    activeFilter: JournalFilter,
    onSelectFilter: (JournalFilter) -> Unit,
    onSaveNote: (Long, String) -> Unit,
    onDeleteRecord: (Long) -> Unit
) {
    var selectedRecord by remember { mutableStateOf<JournalRecord?>(null) }

    val vetoed = allRecords.count { it.outcomeType == "VETOED" }
    val filled = allRecords.count { it.outcomeType == "FILLED" }
    val totalDecisions = (vetoed + filled).coerceAtLeast(1)
    val killRatio = ((vetoed.toDouble() / totalDecisions.toDouble()) * 100.0).toInt()
    val netRealized = allRecords.filter { it.outcomeType == "SCALED" || it.outcomeType == "STOPPED" }
        .sumOf { it.pnlUsd ?: 0.0 }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            SectionHeader(
                title = "Seat 10 · Audit Journal",
                subtitle = "Every fill, hard stop, scaled winner, and dodged trap"
            )
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                JournalKpi("KILL RATIO", "$killRatio%", KillCrimson, Modifier.weight(1f))
                JournalKpi("VETOED", "$vetoed", TapeAmber, Modifier.weight(1f))
                JournalKpi(
                    "REALIZED",
                    ForexFormatters.usd(netRealized),
                    if (netRealized >= 0) SignalEmerald else KillCrimson,
                    Modifier.weight(1.3f)
                )
            }
        }

        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                JournalFilter.entries.forEach { filter ->
                    val selected = filter == activeFilter
                    FilterChip(
                        selected = selected,
                        onClick = { onSelectFilter(filter) },
                        label = {
                            Text(
                                text = filter.label,
                                style = MaterialTheme.typography.labelMedium
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = DeskCyan.copy(alpha = 0.2f),
                            selectedLabelColor = DeskCyan,
                            containerColor = SlateSurface,
                            labelColor = TextSecondary
                        ),
                        border = FilterChipDefaults.filterChipBorder(
                            enabled = true,
                            selected = selected,
                            borderColor = DeskBorder,
                            selectedBorderColor = DeskCyan.copy(alpha = 0.6f)
                        ),
                        modifier = Modifier.testTag("journal_filter_${filter.name.lowercase()}")
                    )
                }
            }
        }

        if (filteredRecords.isEmpty()) {
            item {
                ConsoleCard(backgroundColor = SlateSurface) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Book,
                            contentDescription = null,
                            tint = TextMuted,
                            modifier = Modifier.size(28.dp)
                        )
                        Column {
                            Text(
                                text = "Ledger is quiet",
                                style = MaterialTheme.typography.titleMedium,
                                color = TextPrimary
                            )
                            Text(
                                text = "Run a 10-seat audit on the Floor tab to record vetoes, fills, and stops.",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                        }
                    }
                }
            }
        } else {
            items(filteredRecords, key = { it.id }) { record ->
                JournalCard(
                    record = record,
                    onClick = { selectedRecord = record }
                )
            }
        }

        item { Spacer(modifier = Modifier.height(14.dp)) }
    }

    selectedRecord?.let { record ->
        JournalReplaySheet(
            record = record,
            onDismiss = { selectedRecord = null },
            onSaveNote = { note ->
                onSaveNote(record.id, note)
                selectedRecord = record.copy(userNote = note)
            },
            onDelete = {
                onDeleteRecord(record.id)
                selectedRecord = null
            }
        )
    }
}

@Composable
private fun JournalKpi(
    label: String,
    value: String,
    accent: androidx.compose.ui.graphics.Color,
    modifier: Modifier = Modifier
) {
    ConsoleCard(
        modifier = modifier,
        backgroundColor = SlateSurface,
        contentPadding = 10.dp
    ) {
        Text(text = label, style = MaterialTheme.typography.labelSmall, color = TextMuted)
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.titleSmall.copy(
                fontFamily = MonoFont,
                fontFeatureSettings = "tnum",
                fontWeight = FontWeight.Bold
            ),
            color = accent,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun JournalCard(
    record: JournalRecord,
    onClick: () -> Unit
) {
    val accent = when (record.outcomeType) {
        "VETOED" -> KillCrimson
        "FILLED" -> DeskCyan
        "SCALED" -> SignalEmerald
        "STOPPED" -> TapeAmber
        else -> TextSecondary
    }
    val formatter = remember { SimpleDateFormat("HH:mm · MMM d", Locale.US) }

    ConsoleCard(
        backgroundColor = SlateSurfaceElevated,
        borderColor = accent.copy(alpha = 0.35f),
        contentPadding = 12.dp,
        onClick = onClick
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "${record.pairSymbol} ${record.direction}",
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontFamily = MonoFont,
                        fontWeight = FontWeight.Bold
                    ),
                    color = TextPrimary
                )
                StatusPill(text = record.outcomeType, accentColor = accent)
            }
            Text(
                text = formatter.format(Date(record.timestampMs)),
                style = MaterialTheme.typography.labelSmall,
                color = TextMuted
            )
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = record.headline,
            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
            color = TextPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = "${record.seatActor}: ${record.rationale}",
            style = MaterialTheme.typography.bodySmall,
            color = TextSecondary,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
        if (record.pnlUsd != null && record.outcomeType != "FILLED") {
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "Paper PnL: ${ForexFormatters.usd(record.pnlUsd)} (${ForexFormatters.rMultiple(record.rMultiple ?: 0.0)})",
                style = MaterialTheme.typography.labelSmall,
                color = if (record.pnlUsd >= 0) SignalEmerald else KillCrimson
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun JournalReplaySheet(
    record: JournalRecord,
    onDismiss: () -> Unit,
    onSaveNote: (String) -> Unit,
    onDelete: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var noteDraft by remember(record.id) { mutableStateOf(record.userNote) }
    val votes = remember(record.seatVotesJson) { ForexDeskRepository.decodeSeatVotes(record.seatVotesJson) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = SlateSurface,
        contentColor = TextPrimary
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "${record.pairSymbol} ${record.direction} · ${record.outcomeType}",
                        style = MaterialTheme.typography.titleLarge,
                        color = TextPrimary
                    )
                    Text(
                        text = "Lead Actor: ${record.seatActor} · Confidence ${record.confidenceScore}%",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                }
                Row {
                    IconButton(onClick = onDelete) {
                        Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete log", tint = KillCrimson)
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Rounded.Close, contentDescription = "Close replay", tint = TextSecondary)
                    }
                }
            }

            Text(text = record.headline, style = MaterialTheme.typography.titleMedium, color = TextPrimary)
            Text(text = record.rationale, style = MaterialTheme.typography.bodyMedium, color = TextSecondary)

            if (votes.isNotEmpty()) {
                Text(text = "10-SEAT AUDIT REPLAY", style = MaterialTheme.typography.labelSmall, color = TextMuted)
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    votes.forEach { v ->
                        val c = when (v.status) {
                            SeatVoteStatus.PASS, SeatVoteStatus.ACTIVE -> SignalEmerald
                            SeatVoteStatus.VETO -> KillCrimson
                            SeatVoteStatus.WARN -> TapeAmber
                            SeatVoteStatus.STANDBY -> TextMuted
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            StatusPill(text = v.seat.callsign, accentColor = c, modifier = Modifier.width(74.dp))
                            Text(
                                text = v.reason,
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary,
                                modifier = Modifier.weight(1f),
                                maxLines = 2
                            )
                        }
                    }
                }
            }

            OutlinedTextField(
                value = noteDraft,
                onValueChange = { noteDraft = it },
                label = { Text("Desk Note") },
                modifier = Modifier.fillMaxWidth(),
                maxLines = 3
            )

            Button(
                onClick = { onSaveNote(noteDraft) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp),
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = SignalEmerald,
                    contentColor = ObsidianBg
                )
            ) {
                Text("Save Note", style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

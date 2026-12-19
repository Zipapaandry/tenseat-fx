package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.GppGood
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.SeatId
import com.example.data.model.SeatVote
import com.example.data.model.SeatVoteStatus
import com.example.ui.components.ConsoleCard
import com.example.ui.components.StatusPill
import com.example.ui.theme.DeskCyan
import com.example.ui.theme.DisplayFont
import com.example.ui.theme.KillCrimson
import com.example.ui.theme.MonoFont
import com.example.ui.theme.SignalEmerald
import com.example.ui.theme.SlateSurface
import com.example.ui.theme.SlateSurfaceElevated
import com.example.ui.theme.TapeAmber
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SeatDetailSheet(
    seat: SeatId,
    latestVote: SeatVote?,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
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
                .padding(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(
                                if (seat.isVetoAuthority) KillCrimson.copy(alpha = 0.2f)
                                else DeskCyan.copy(alpha = 0.16f)
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "%02d".format(seat.seatNumber),
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontFamily = MonoFont,
                                fontWeight = FontWeight.Bold
                            ),
                            color = if (seat.isVetoAuthority) KillCrimson else DeskCyan
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = seat.callsign,
                                style = MaterialTheme.typography.headlineMedium.copy(
                                    fontFamily = DisplayFont,
                                    fontWeight = FontWeight.Bold
                                ),
                                color = TextPrimary
                            )
                            if (seat.isVetoAuthority) {
                                Spacer(modifier = Modifier.width(8.dp))
                                StatusPill(text = "FINAL VETO", accentColor = KillCrimson)
                            }
                        }
                        Text(
                            text = seat.forexRole,
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextSecondary
                        )
                    }
                }
                IconButton(onClick = onDismiss) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Close seat details",
                        tint = TextSecondary
                    )
                }
            }

            if (seat.legacyMemeName != seat.callsign) {
                ConsoleCard(
                    backgroundColor = SlateSurfaceElevated,
                    contentPadding = 12.dp
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        StatusPill(text = "OLD: ${seat.legacyMemeName}", accentColor = TapeAmber)
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                            contentDescription = "Converted to",
                            tint = TextMuted,
                            modifier = Modifier.size(16.dp)
                        )
                        StatusPill(text = "FX: ${seat.callsign}", accentColor = SignalEmerald)
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "MISSION",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextMuted
                )
                Text(
                    text = seat.mission,
                    style = MaterialTheme.typography.bodyLarge,
                    color = TextPrimary
                )
            }

            ConsoleCard(
                backgroundColor = SlateSurfaceElevated,
                borderColor = if (seat.isVetoAuthority) KillCrimson.copy(alpha = 0.45f) else DeskCyan.copy(alpha = 0.35f)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = if (seat.isVetoAuthority) Icons.Rounded.GppGood else Icons.Rounded.VerifiedUser,
                        contentDescription = null,
                        tint = if (seat.isVetoAuthority) KillCrimson else DeskCyan,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "MANDATORY GATE CHECK",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (seat.isVetoAuthority) KillCrimson else DeskCyan
                    )
                }
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = seat.gateCheck,
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary
                )
            }

            ConsoleCard(
                backgroundColor = SignalEmerald.copy(alpha = 0.07f),
                borderColor = SignalEmerald.copy(alpha = 0.35f)
            ) {
                StatusPill(text = "BOT BUILD ROLE · ${seat.botBuildRole.uppercase()}", accentColor = SignalEmerald)
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = seat.adaptabilityNote,
                    style = MaterialTheme.typography.bodySmall,
                    color = TextPrimary
                )
            }

            if (latestVote != null) {
                val accent = when (latestVote.status) {
                    SeatVoteStatus.PASS, SeatVoteStatus.ACTIVE -> SignalEmerald
                    SeatVoteStatus.VETO -> KillCrimson
                    SeatVoteStatus.WARN -> TapeAmber
                    SeatVoteStatus.STANDBY -> TextMuted
                }
                ConsoleCard(
                    backgroundColor = accent.copy(alpha = 0.08f),
                    borderColor = accent.copy(alpha = 0.45f)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "LATEST AUDIT VOTE",
                            style = MaterialTheme.typography.labelSmall,
                            color = accent
                        )
                        StatusPill(
                            text = "${latestVote.status.name} · ${latestVote.score}/100",
                            accentColor = accent
                        )
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = latestVote.reason,
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextPrimary
                    )
                }
            }
        }
    }
}

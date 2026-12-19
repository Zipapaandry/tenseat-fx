package com.example.data.model

import androidx.room.Entity
import androidx.room.PrimaryKey
import java.util.Locale
import kotlin.math.abs

enum class DeskTab(val label: String) {
    FLOOR("Floor"),
    POSITIONS("Desk"),
    BROKERS("Brokers"),
    RULES("Rules"),
    JOURNAL("Journal")
}

enum class TradingMode(val label: String, val badge: String) {
    PAPER("Paper Sim", "PAPER SIM"),
    REAL_MONITOR("Real Feed", "REAL FEED")
}

enum class AiIqMode(val label: String, val detail: String) {
    FAST("FAST", "Sub-second flash-lite"),
    HIGH_IQ("HIGH-IQ", "Deep quant reasoning")
}

enum class SeatId(
    val seatNumber: Int,
    val callsign: String,
    val legacyMemeName: String,
    val forexRole: String,
    val botBuildRole: String,
    val mission: String,
    val gateCheck: String,
    val adaptabilityNote: String,
    val isVetoAuthority: Boolean = false
) {
    CHIEF(
        seatNumber = 1,
        callsign = "CHIEF",
        legacyMemeName = "CHIEF",
        forexRole = "Desk Orchestrator",
        botBuildRole = "Loop & Capital Coordinator",
        mission = "Routes every London/NY/Tokyo pair lead and keeps all 10 seats synchronized around balance growth.",
        gateCheck = "Confirms active FX session window, clean feed latency, and complete quorum from Seats 2–6.",
        adaptabilityNote = "Switches pacing between micro ($10) survival cadence and multi-pair compounding as equity grows."
    ),
    SCOUT(
        seatNumber = 2,
        callsign = "SCOUT",
        legacyMemeName = "SCOUT",
        forexRole = "Session Scanner",
        botBuildRole = "High-Velocity Entry Finder",
        mission = "Catches fresh liquidity sweeps, Asian-range breaks, and opening drive momentum across G8 majors & Gold.",
        gateCheck = "Verifies breakout displacement vs 20-day ATR and rejects dead rollover chop.",
        adaptabilityNote = "Prioritizes tight-spread FX majors when balance < $50 so micro-lots stay margin-safe."
    ),
    RISK(
        seatNumber = 3,
        callsign = "RISK",
        legacyMemeName = "RISK",
        forexRole = "Final Veto Authority",
        botBuildRole = "Margin & Max-Risk Engine",
        mission = "Audits spread-to-ATR efficiency, margin safety, single-currency correlation exposure, and equity risk. Holds absolute veto.",
        gateCheck = "Instant kill if Spread/ATR > cap, net exposure > max %, or 0.01 lot exceeds free margin buffer.",
        adaptabilityNote = "Auto-computes MT5 0.01 micro-lots down to $10 capital and blocks over-margined instruments.",
        isVetoAuthority = true
    ),
    FLOW(
        seatNumber = 4,
        callsign = "FLOW",
        legacyMemeName = "WHALE",
        forexRole = "Institutional Flow",
        botBuildRole = "Top-Absorption Detector",
        mission = "Separates genuine bank block rebalancing and COT institutional positioning from retail stop hunts.",
        gateCheck = "Checks order-flow alignment against macro rate differential and round-number liquidity pools.",
        adaptabilityNote = "Flags exhaustion absorption near round numbers so EXIT can lock peak profit before reversal."
    ),
    MACRO(
        seatNumber = 5,
        callsign = "MACRO",
        legacyMemeName = "SHILL",
        forexRole = "Catalyst Filter",
        botBuildRole = "Volatility Regime Adapter",
        mission = "Filters real central-bank policy shifts (Fed, ECB, BoJ, BoE) and tier-1 data from headline noise.",
        gateCheck = "Flags conflicting rate expectations, unpriced risk events, or fading headline spikes.",
        adaptabilityNote = "Tightens risk % and reversal tolerance ahead of high-impact CPI/NFP/FOMC volatility."
    ),
    SIGNAL(
        seatNumber = 6,
        callsign = "SIGNAL",
        legacyMemeName = "SIGNAL",
        forexRole = "Momentum Scorer",
        botBuildRole = "Peak-Reversal Scorer",
        mission = "Scores tick velocity, ADR consumption, multi-timeframe trend structure, and pullback timing.",
        gateCheck = "Blocks late chasing when >80% of daily ADR is already spent without consolidation.",
        adaptabilityNote = "Monitors tick-velocity deceleration to trigger top-profit protection before snapbacks."
    ),
    SNIPER(
        seatNumber = 7,
        callsign = "SNIPER",
        legacyMemeName = "SNIPER",
        forexRole = "FOK Auto-Executor",
        botBuildRole = "MT5 FOK Lot Executor",
        mission = "Fires Fill-Or-Kill (FOK) auto-lot entries ONLY when Start Auto is active and Seats 1–6 pass cleanly.",
        gateCheck = "Attaches millisecond hard stop-loss and exact MT5 0.01-step micro-lot sizing.",
        adaptabilityNote = "Scales from 0.01 micro-lots ($10) up to multi-lot compounding automatically with balance."
    ),
    GUARD(
        seatNumber = 8,
        callsign = "GUARD",
        legacyMemeName = "RUG",
        forexRole = "Flash-Crash Watch",
        botBuildRole = "Zero-Reversal BE Shield",
        mission = "Monitors every tick for spread blowouts and locks winning trades above breakeven so profits never flip negative.",
        gateCheck = "Moves SL past entry + spread buffer at +0.55R and flattens on hard SL breach.",
        adaptabilityNote = "Tightens spread protection dynamically on thin liquidity or live MT5 WebSocket ticks."
    ),
    EXIT(
        seatNumber = 9,
        callsign = "EXIT",
        legacyMemeName = "EXIT",
        forexRole = "Peak-Lock FOK Closer",
        botBuildRole = "Max-Profit FOK Closer",
        mission = "Tracks peak profit every tick, ratchets a tight floor behind the top, and fires FOK close to credit balance.",
        gateCheck = "Closes via MT5 FOK immediately on TP max-profit hit or tight pullback off peakPnL.",
        adaptabilityNote = "Adapts lock percentage so micro-account wins bank straight into compounding equity."
    ),
    JOURNAL(
        seatNumber = 10,
        callsign = "JOURNAL",
        legacyMemeName = "JOURNAL",
        forexRole = "Compounding Ledger",
        botBuildRole = "Equity & FOK Payload Auditor",
        mission = "Logs every FOK max-profit close, balance credit, auto-lot size, hard stop, and vetoed trap.",
        gateCheck = "Audits real kill ratio and compounding efficiency across every cycle.",
        adaptabilityNote = "Exports exact MT5 FOK JSON payloads so the bot transitions cleanly from paper to live later."
    )
}

enum class SeatVoteStatus {
    PASS,
    WARN,
    VETO,
    STANDBY,
    ACTIVE
}

data class SeatVote(
    val seat: SeatId,
    val status: SeatVoteStatus,
    val score: Int,
    val reason: String
)

enum class TradeDirection(val label: String) {
    LONG("BUY"),
    SHORT("SELL")
}

data class PairQuote(
    val symbol: String,
    val base: String,
    val quote: String,
    val mid: Double,
    val bid: Double,
    val ask: Double,
    val openPrice: Double,
    val spreadPips: Double,
    val atrPips: Double,
    val adrUsedPercent: Double,
    val tickHistory: List<Double>,
    val isLiveAnchored: Boolean,
    val isWsLive: Boolean = false,
    val wsLatencyMs: Long = 0L,
    val tickVelocity: Double = 0.0 // pips/sec signed momentum
) {
    val pipSize: Double
        get() = when {
            base == "BTC" -> 10.0
            base == "XAU" -> 0.10
            quote == "JPY" -> 0.01
            else -> 0.0001
        }
    val decimals: Int
        get() = when {
            base == "BTC" || base == "XAU" -> 2
            quote == "JPY" -> 3
            else -> 5
        }
    val changePercent: Double
        get() = if (openPrice == 0.0) 0.0 else ((mid - openPrice) / openPrice) * 100.0
    val spreadToAtrPercent: Double
        get() = if (atrPips <= 0.0) 100.0 else (spreadPips / atrPips) * 100.0
}

data class MarketSessionInfo(
    val name: String,
    val isOpen: Boolean,
    val liquidityLabel: String,
    val activeOverlap: String
)

data class DeskAuditResult(
    val pairSymbol: String,
    val direction: TradeDirection,
    val approved: Boolean,
    val killedBySeat: String?,
    val headline: String,
    val entryPrice: Double,
    val stopLossPrice: Double,
    val takeProfit1Price: Double,
    val stopPips: Double,
    val targetPips: Double,
    val recommendedLots: Double,
    val riskAmountUsd: Double,
    val estimatedCurrencyExposurePct: Double,
    val spreadToAtrPct: Double,
    val confidenceScore: Int,
    val seatVotes: List<SeatVote>,
    val hardRuleBreaches: List<String>,
    val engineLabel: String,
    val timestampMs: Long = System.currentTimeMillis()
)

@Entity(tableName = "rule_config")
data class RuleConfig(
    @PrimaryKey val id: Int = 1,
    val accountBalanceUsd: Double = 100_000.0,
    val startingBalanceUsd: Double = 100_000.0,
    val accountLeverage: Int = 500,
    val riskVetoEnabled: Boolean = true,
    // Rule 01: Spread/ATR & single-currency exposure
    val maxSpreadToAtrPercent: Double = 12.0,
    val maxCurrencyExposurePercent: Double = 22.0,
    val maxSpreadPips: Double = 2.5,
    // Rule 02: Hard stop on fill (millisecond lock)
    val hardStopEquityRiskPercent: Double = 1.5,
    val maxHardStopPips: Double = 28.0,
    // Rule 03: Peak-Lock Max-Profit FOK Close (no reverse of max profit)
    val scaleOutTargetR: Double = 2.0,
    val scaleOutFractionPercent: Double = 50.0,
    val trailBelowPeakPercent: Double = 8.0,
    val peakLockEnabled: Boolean = true,
    val fokCloseFullAtTop: Boolean = true,
    // Broker / Mode / Desktop / MT5 WS / AI IQ config
    val selectedBrokerId: String = "icmarkets",
    val selectedServer: String = "ICMarketsSC-Demo",
    val tradingMode: String = TradingMode.PAPER.name,
    val desktopViewEnabled: Boolean = true,
    val aiIqMode: String = AiIqMode.HIGH_IQ.name,
    val mt5WsUrl: String = "",
    val mt5WsToken: String = ""
)

@Entity(tableName = "paper_positions")
data class PaperPosition(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val pairSymbol: String,
    val baseCurrency: String,
    val quoteCurrency: String,
    val direction: String, // LONG or SHORT
    val entryPrice: Double,
    val currentPrice: Double,
    val initialLots: Double,
    val remainingLots: Double,
    val stopLossPrice: Double,
    val takeProfit1Price: Double,
    val peakPrice: Double,
    val peakPnlUsd: Double,
    val realizedPnlUsd: Double,
    val riskUsd: Double,
    val scaledOutHalf: Boolean,
    val trailingActive: Boolean,
    val profitLocked: Boolean = false,
    val fillPolicy: String = "FOK",
    val guardAlert: String?,
    val openedAtMs: Long,
    val isOpen: Boolean = true
) {
    val isLong: Boolean get() = direction == TradeDirection.LONG.name
    val pipSize: Double
        get() = when {
            baseCurrency == "BTC" -> 10.0
            baseCurrency == "XAU" -> 0.10
            quoteCurrency == "JPY" -> 0.01
            else -> 0.0001
        }
    val decimals: Int
        get() = when {
            baseCurrency == "BTC" || baseCurrency == "XAU" -> 2
            quoteCurrency == "JPY" -> 3
            else -> 5
        }

    fun unrealizedPips(): Double {
        val diff = if (isLong) currentPrice - entryPrice else entryPrice - currentPrice
        return diff / pipSize
    }

    fun unrealizedPnlUsd(): Double {
        if (initialLots <= 0.0) return 0.0
        val pipValuePerLot = when {
            baseCurrency == "BTC" -> 10.0 // 1 BTC * $10 pip = $10/pip per standard lot
            baseCurrency == "XAU" -> 10.0 // 100 oz * $0.10 pip = $10/pip per standard lot
            quoteCurrency == "JPY" -> 6.75
            else -> 10.0
        }
        return unrealizedPips() * pipValuePerLot * remainingLots
    }

    fun totalPnlUsd(): Double = realizedPnlUsd + unrealizedPnlUsd()

    fun currentR(): Double = if (riskUsd <= 0.0) 0.0 else totalPnlUsd() / riskUsd
}

@Entity(tableName = "journal_records")
data class JournalRecord(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val pairSymbol: String,
    val direction: String,
    val outcomeType: String, // VETOED, FILLED, SCALED, STOPPED, CLOSED, GUARD_EXIT
    val seatActor: String,
    val headline: String,
    val rationale: String,
    val entryPrice: Double,
    val exitPrice: Double?,
    val stopLossPrice: Double,
    val pnlUsd: Double?,
    val rMultiple: Double?,
    val spreadToAtrPct: Double,
    val exposurePct: Double,
    val confidenceScore: Int,
    val seatVotesJson: String,
    val userNote: String = "",
    val timestampMs: Long = System.currentTimeMillis()
)

enum class JournalFilter(val label: String) {
    ALL("All"),
    VETOED("Vetoed"),
    FILLED("Filled"),
    SCALED("Scaled"),
    STOPPED("Stopped")
}

object ForexFormatters {
    fun price(value: Double, decimals: Int): String =
        String.format(Locale.US, "%.${decimals}f", value)

    fun pips(value: Double): String =
        String.format(Locale.US, "%+.1fp", value)

    fun absPips(value: Double): String =
        String.format(Locale.US, "%.1f pips", value)

    fun usd(value: Double): String {
        val sign = if (value >= 0.0) "+" else "-"
        return String.format(Locale.US, "%s$%,.2f", sign, abs(value))
    }

    fun usdPlain(value: Double): String =
        String.format(Locale.US, "$%,.2f", value)

    fun pct(value: Double, showSign: Boolean = true): String =
        if (showSign) String.format(Locale.US, "%+.2f%%", value)
        else String.format(Locale.US, "%.1f%%", value)

    fun rMultiple(value: Double): String =
        String.format(Locale.US, "%+.2fR", value)
}

data class Mt5LotCalculation(
    val lots: Double,
    val requiredMarginUsd: Double,
    val riskAmountUsd: Double,
    val effectiveRiskPct: Double,
    val marginSufficient: Boolean,
    val note: String
)

/**
 * Exact MT5 0.01-step auto-lot & margin calculator capable of managing micro accounts
 * down to $10.00 capital and compounding non-stop as balance grows.
 */
object Mt5LotCalculator {
    fun calculate(
        base: String,
        quote: String,
        entryPrice: Double,
        stopPips: Double,
        balanceUsd: Double,
        riskPercent: Double,
        leverage: Int
    ): Mt5LotCalculation {
        val safeBalance = balanceUsd.coerceAtLeast(1.0)
        val safeLev = leverage.coerceIn(10, 2000)
        val pipValuePerLot = when {
            base == "BTC" -> 10.0 // 1 BTC * $10 pip = $10/pip per 1.00 lot
            base == "XAU" -> 10.0 // 100 oz * $0.10 = $10/pip per 1.00 lot
            quote == "JPY" -> 6.75
            else -> 10.0
        }
        val contractNotionalUsd = when {
            base == "BTC" -> entryPrice * 1.0
            base == "XAU" -> entryPrice * 100.0
            base == "USD" -> 100_000.0
            else -> entryPrice * 100_000.0
        }.coerceAtLeast(1_000.0)

        val marginPerMicroLot = (contractNotionalUsd * 0.01) / safeLev
        val maxUsableMargin = safeBalance * 0.65 // Keep >=35% free margin cushion
        val maxMarginLots = (maxUsableMargin * safeLev) / contractNotionalUsd

        val targetRiskUsd = safeBalance * (riskPercent / 100.0)
        val rawRiskLots = if (stopPips > 0.0) targetRiskUsd / (stopPips * pipValuePerLot) else 0.01
        val cappedLots = minOf(rawRiskLots, maxMarginLots, 50.0)
        val floored = kotlin.math.floor(cappedLots * 100.0) / 100.0

        val canOpenMinLot = marginPerMicroLot <= maxUsableMargin
        val finalLots = when {
            !canOpenMinLot -> 0.0
            floored >= 0.01 -> floored
            else -> 0.01 // Micro-account floor ($10 mode) when margin safely supports 0.01
        }
        val actualRiskUsd = finalLots * stopPips * pipValuePerLot
        val actualRiskPct = if (safeBalance > 0) (actualRiskUsd / safeBalance) * 100.0 else 0.0
        val requiredMargin = finalLots * (contractNotionalUsd / safeLev)

        val note = when {
            !canOpenMinLot -> "Blocked: 0.01 lot needs $${"%.2f".format(marginPerMicroLot)} margin (>65% of $${"%.2f".format(safeBalance)})"
            safeBalance < 50.0 -> "Micro-account ($${"%.2f".format(safeBalance)}): 0.01 step · margin $${"%.2f".format(requiredMargin)} (1:$safeLev)"
            else -> "Auto-compound lot: ${"%.2f".format(finalLots)}L · margin $${"%.2f".format(requiredMargin)}"
        }

        return Mt5LotCalculation(
            lots = finalLots,
            requiredMarginUsd = requiredMargin,
            riskAmountUsd = actualRiskUsd,
            effectiveRiskPct = actualRiskPct,
            marginSufficient = canOpenMinLot,
            note = note
        )
    }
}

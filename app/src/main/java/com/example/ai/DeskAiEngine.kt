package com.example.ai

import android.util.Log
import com.example.data.model.DeskAuditResult
import com.example.data.model.MarketSessionInfo
import com.example.data.model.PairQuote
import com.example.data.model.RuleConfig
import com.example.data.model.SeatId
import com.example.data.model.SeatVote
import com.example.data.model.SeatVoteStatus
import com.example.data.model.TradeDirection
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import org.json.JSONObject
import kotlin.math.max
import kotlin.math.round

private const val TAG = "DeskAiEngine"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded",
)

sealed interface AuditUiState {
    data object Idle : AuditUiState
    data class Running(val pairSymbol: String, val stageText: String) : AuditUiState
    data class Completed(val result: DeskAuditResult) : AuditUiState
    data class Error(val message: String) : AuditUiState
}

class DeskAiEngine {

    private val auditSchema: Schema = Schema.obj(
        properties = mapOf(
            "verdict" to Schema.enumeration(
                values = listOf("APPROVE", "VETO"),
                description = "Final desk verdict after applying all 10 agents and strict RISK veto."
            ),
            "direction" to Schema.enumeration(
                values = listOf("BUY", "SELL"),
                description = "The exact execution direction decided by the 10 agents based on trend, velocity, liquidity sweep, and ADR exhaustion."
            ),
            "killedBySeat" to Schema.string(
                description = "Callsign of the seat that vetoed (e.g. RISK, MACRO, SIGNAL, FLOW) or NONE if approved."
            ),
            "headline" to Schema.string(
                description = "Sharp 6-12 word institutional desk headline summarizing why approved or killed."
            ),
            "confidenceScore" to Schema.integer(
                description = "Overall conviction score 0-100."
            ),
            "stopPips" to Schema.double(
                description = "Proposed stop loss distance in pips (must be positive)."
            ),
            "seats" to Schema.array(
                description = "Evaluation for all 10 seats in order: CHIEF, SCOUT, RISK, FLOW, MACRO, SIGNAL, SNIPER, GUARD, EXIT, JOURNAL.",
                items = Schema.obj(
                    properties = mapOf(
                        "callsign" to Schema.string(description = "Exact seat callsign"),
                        "status" to Schema.enumeration(listOf("PASS", "WARN", "VETO", "ACTIVE", "STANDBY")),
                        "score" to Schema.integer(description = "0-100 cold discipline score"),
                        "reason" to Schema.string(description = "Crisp 1-sentence Forex rationale citing numbers or catalysts.")
                    )
                )
            )
        )
    )

    private val systemPrompt = content {
        text(
            """
            You are the institutional 10-seat Quantitative Forex & Gold Paper-Trading Desk ("TenSeat FX").
            Core mandate: "Find reasons to say NO before a cent leaves the desk."
            You NEVER execute live money trades — you audit market microstructure and stage risk-disciplined setups.

            Apply institutional FX/Bullion/Crypto-CFD reasoning across all 10 seats:
            - Killzone liquidity sweeps (London/NY overlap, Asian range highs/lows, 24/7 BTC liquidity zones)
            - XAU/USD real-yield & DXY inverse correlation, round-number magnets ($10/$50 levels)
            - BTC/USD momentum breakouts, funding/exhaustion fades, and $1,000 round-number liquidity traps
            - Tick velocity, spread-to-ATR efficiency, ADR exhaustion (>80% = late chase / reversal fade)
            - If asked to decide direction autonomously, coldly choose BUY or SELL from structure & flow — never default passively to BUY.
            - Single-currency net exposure / USD correlation stacking & free-margin safety down to $10 micro-accounts
            - Strict EV, MT5 0.01 micro-lot compounding, zero-reversal breakeven lock, and FOK max-profit close

            Strictly enforce these 3 non-negotiable rules:
            1. Liquidity/Exposure/Margin Kill: Spread/ATR > cap OR currency exposure > cap OR spread > max pips OR 0.01 lot exceeds safe margin => RISK MUST VETO.
            2. Hard Stop on Fill: Protect equity down to $10 micro-balance with strict hard SL and auto MT5 micro-lots.
            3. Peak-Lock FOK Exit: Lock profit strictly above breakeven so winners never reverse into loss; close via ORDER_FILLING_FOK at top target / tight peak reversal and credit balance.

            Evaluate all 10 seats coldly with zero hype: CHIEF, SCOUT, RISK, FLOW, MACRO, SIGNAL, SNIPER, GUARD, EXIT, JOURNAL.
            Keep each seat reason crisp (<= 16 words) citing concrete numbers from the feed.
            """.trimIndent()
        )
    }

    private fun buildConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = auditSchema
        maxOutputTokens = 4096
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private val highIqPrimaryModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = buildConfig(ThinkingLevel.MEDIUM),
            systemInstruction = systemPrompt
        )
    }

    private val fastModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = buildConfig(ThinkingLevel.MINIMAL),
            systemInstruction = systemPrompt
        )
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) return true
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { it in message }
        }
        return false
    }

    private suspend fun <T> runWithMode(
        useHighIq: Boolean,
        block: suspend (GenerativeModel) -> T
    ): Pair<T, String> {
        if (!useHighIq) {
            return withTimeout(FALLBACK_TIMEOUT_MS) { block(fastModel) } to "Flash-Lite FAST"
        }
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(highIqPrimaryModel) } to "Hydrogen HIGH-IQ"
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "High-IQ primary timed out; failing over to fastModel", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) throw e
            Log.w(TAG, "High-IQ primary transient error; failing over to fastModel", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fastModel) } to "Flash-Lite Fallback"
    }

    private fun computeAutonomousDirection(quote: PairQuote): TradeDirection {
        val recent = quote.tickHistory
        val slope = if (recent.size >= 6) recent.last() - recent[recent.size - 6] else 0.0
        val overallSlope = if (recent.size >= 2) recent.last() - recent.first() else 0.0
        var score = 0.0
        score += (quote.tickVelocity * 2.0).coerceIn(-3.0, 3.0)
        score += if (slope > 0) 1.5 else if (slope < 0) -1.5 else 0.0
        score += if (overallSlope > 0) 1.0 else if (overallSlope < 0) -1.0 else 0.0
        score += (quote.changePercent * 1.2).coerceIn(-2.0, 2.0)
        // Late-ADR exhaustion favors fading the stretched move
        if (quote.adrUsedPercent > 75.0) {
            score = -score * 0.85
        }
        return if (score >= 0.0) TradeDirection.LONG else TradeDirection.SHORT
    }

    suspend fun runTenSeatAudit(
        quote: PairQuote,
        direction: TradeDirection,
        letAgentsDecideDirection: Boolean = true,
        rules: RuleConfig,
        session: MarketSessionInfo,
        currentExposurePct: Double,
        onStageUpdate: (String) -> Unit
    ): DeskAuditResult {
        val initialDirection = if (letAgentsDecideDirection) computeAutonomousDirection(quote) else direction
        val isWideVol = quote.base == "XAU" || quote.base == "BTC"
        val hardBreaches = mutableListOf<String>()
        if (rules.riskVetoEnabled) {
            if (quote.spreadToAtrPercent > rules.maxSpreadToAtrPercent) {
                hardBreaches.add(
                    "Spread/ATR ${"%.1f".format(quote.spreadToAtrPercent)}% exceeds ${"%.1f".format(rules.maxSpreadToAtrPercent)}% cap"
                )
            }
            if (currentExposurePct > rules.maxCurrencyExposurePercent) {
                hardBreaches.add(
                    "${quote.base}/${quote.quote} exposure ${"%.1f".format(currentExposurePct)}% exceeds ${"%.1f".format(rules.maxCurrencyExposurePercent)}% cap"
                )
            }
            if (quote.spreadPips > rules.maxSpreadPips) {
                hardBreaches.add(
                    "Spread ${"%.1f".format(quote.spreadPips)}p exceeds ${"%.1f".format(rules.maxSpreadPips)}p max"
                )
            }
            val estEntry = if (initialDirection == TradeDirection.LONG) quote.ask else quote.bid
            val estStop = if (isWideVol) 65.0 else 18.0
            val marginCheck = com.example.data.model.Mt5LotCalculator.calculate(
                base = quote.base,
                quote = quote.quote,
                entryPrice = estEntry,
                stopPips = estStop,
                balanceUsd = rules.accountBalanceUsd,
                riskPercent = rules.hardStopEquityRiskPercent,
                leverage = rules.accountLeverage
            )
            if (!marginCheck.marginSufficient) {
                hardBreaches.add(marginCheck.note)
            }
        }

        // Sub-millisecond deterministic kill fast-path for pure speed when Rule 01 is breached.
        if (rules.riskVetoEnabled && hardBreaches.isNotEmpty()) {
            onStageUpdate("RISK instant-killed ${quote.symbol} (<1ms)")
            val stopPipsFast = if (isWideVol) 65.0 else 18.0
            val entryFast = if (initialDirection == TradeDirection.LONG) quote.ask else quote.bid
            val stopDistFast = stopPipsFast * quote.pipSize
            val targetPipsFast = stopPipsFast * rules.scaleOutTargetR
            val votes = SeatId.entries.map { seat ->
                when (seat) {
                    SeatId.RISK -> SeatVote(seat, SeatVoteStatus.VETO, 0, "INSTANT KILL: ${hardBreaches.first()}")
                    SeatId.CHIEF -> SeatVote(seat, SeatVoteStatus.WARN, 40, "Aborted AI cycle (<1ms Rule 01 breach).")
                    SeatId.SNIPER -> SeatVote(seat, SeatVoteStatus.STANDBY, 0, "Execution blocked by RISK veto.")
                    SeatId.JOURNAL -> SeatVote(seat, SeatVoteStatus.ACTIVE, 100, "Instant kill archived to ledger.")
                    else -> SeatVote(seat, SeatVoteStatus.STANDBY, 0, "Skipped — killed pre-quorum by RISK.")
                }
            }
            return DeskAuditResult(
                pairSymbol = quote.symbol,
                direction = initialDirection,
                approved = false,
                killedBySeat = "RISK",
                headline = "INSTANT KILL — ${hardBreaches.first()}",
                entryPrice = entryFast,
                stopLossPrice = if (initialDirection == TradeDirection.LONG) entryFast - stopDistFast else entryFast + stopDistFast,
                takeProfit1Price = if (initialDirection == TradeDirection.LONG) entryFast + targetPipsFast * quote.pipSize else entryFast - targetPipsFast * quote.pipSize,
                stopPips = stopPipsFast,
                targetPips = targetPipsFast,
                recommendedLots = 0.0,
                riskAmountUsd = rules.accountBalanceUsd * (rules.hardStopEquityRiskPercent / 100.0),
                estimatedCurrencyExposurePct = currentExposurePct,
                spreadToAtrPct = quote.spreadToAtrPercent,
                confidenceScore = 0,
                seatVotes = votes,
                hardRuleBreaches = hardBreaches,
                engineLabel = "Instant Rule Gate (<1ms)"
            )
        }

        val recentTicks = quote.tickHistory.takeLast(10).joinToString(", ") {
            "%.${quote.decimals}f".format(it)
        }
        val feedSource = if (quote.isWsLive) "LIVE MT5 WEBSOCKET (${quote.wsLatencyMs}ms)" else "Public Spot Anchor + Sim Micro-Ticks"
        val useHighIq = rules.aiIqMode != com.example.data.model.AiIqMode.FAST.name

        val dirInstruction = if (letAgentsDecideDirection) {
            "Direction Mode: AUTONOMOUS — the 10 agents MUST independently choose BUY or SELL in the `direction` JSON field (hint bias: ${initialDirection.label}). If you decide SELL, execute SELL. If BUY, execute BUY."
        } else {
            "Direction Mode: MANUAL — audit ${direction.label} and echo `${direction.label}` in `direction`."
        }
        val prompt = """
            Audit this ${quote.symbol} setup across all 10 seats:
            - $dirInstruction
            - Telemetry Feed: $feedSource
            - Broker Server Profile: ${rules.selectedServer}
            - Spot Mid: ${"%.${quote.decimals}f".format(quote.mid)} | Bid: ${"%.${quote.decimals}f".format(quote.bid)} | Ask: ${"%.${quote.decimals}f".format(quote.ask)}
            - Intraday Change: ${"%+.2f".format(quote.changePercent)}% | Tick Velocity: ${"%+.2f".format(quote.tickVelocity)} p/s
            - Spread: ${"%.1f".format(quote.spreadPips)} pips | 20d ATR: ${"%.1f".format(quote.atrPips)} pips | Spread/ATR: ${"%.1f".format(quote.spreadToAtrPercent)}% (Cap: ${"%.1f".format(rules.maxSpreadToAtrPercent)}%)
            - ADR Consumed Today: ${"%.0f".format(quote.adrUsedPercent)}%
            - Recent 10 ticks: [$recentTicks]
            - Active Market Session: ${session.name} (${session.liquidityLabel}, Overlap: ${session.activeOverlap})
            - Account Balance: $${"%,.2f".format(rules.accountBalanceUsd)}
            - Single-Currency Exposure: ${"%.1f".format(currentExposurePct)}% (Cap: ${"%.1f".format(rules.maxCurrencyExposurePercent)}%)
            - Rule 02 Hard Stop Cap: ${"%.2f".format(rules.hardStopEquityRiskPercent)}% equity risk / max ${if (isWideVol) (rules.maxHardStopPips * 3.5).toInt() else rules.maxHardStopPips.toInt()} pips
            - Rule 03 Exit Plan: FOK close at +${"%.1f".format(rules.scaleOutTargetR)}R, zero-reversal trail ${"%.0f".format(rules.trailBelowPeakPercent)}% below peak
        """.trimIndent()

        onStageUpdate(
            if (useHighIq) "HIGH-IQ engine analyzing ${quote.symbol}..."
            else "FAST engine auditing ${quote.symbol}..."
        )

        val (rawJson, modelLabel) = runWithMode(useHighIq) { model ->
            val buffer = StringBuilder()
            var stageTick = 0
            model.generateContentStream(prompt).collect { chunk ->
                val text = chunk.text
                if (!text.isNullOrEmpty()) {
                    buffer.append(text)
                    stageTick++
                    when (stageTick) {
                        2 -> onStageUpdate("SCOUT & FLOW grading order-flow velocity...")
                        5 -> onStageUpdate("RISK auditing exposure & spread efficiency...")
                        9 -> onStageUpdate("MACRO, SIGNAL & SNIPER locking verdict...")
                    }
                }
            }
            buffer.toString()
        }

        if (rawJson.isBlank()) {
            throw IllegalStateException("AI desk returned an empty response.")
        }

        val json = JSONObject(rawJson)
        val aiVerdict = json.optString("verdict", "VETO")
        val aiDirStr = json.optString("direction", initialDirection.label).uppercase()
        val resolvedDirection = if (letAgentsDecideDirection) {
            if (aiDirStr == "SELL" || aiDirStr == "SHORT") TradeDirection.SHORT
            else if (aiDirStr == "BUY" || aiDirStr == "LONG") TradeDirection.LONG
            else initialDirection
        } else {
            direction
        }
        val aiKilledBy = json.optString("killedBySeat", "NONE")
            .takeIf { it.isNotBlank() && !it.equals("NONE", ignoreCase = true) }
        val aiHeadline = json.optString("headline", "Desk audit complete.")
        val aiConfidence = json.optInt("confidenceScore", 50).coerceIn(0, 100)
        val rawStopPips = json.optDouble("stopPips", if (isWideVol) 65.0 else 18.0)
            .coerceIn(
                if (isWideVol) 20.0 else 6.0,
                if (isWideVol) max(45.0, rules.maxHardStopPips * 3.5) else max(8.0, rules.maxHardStopPips)
            )

        val parsedSeats = mutableMapOf<SeatId, SeatVote>()
        val seatsArray = json.optJSONArray("seats")
        if (seatsArray != null) {
            for (i in 0 until seatsArray.length()) {
                val obj = seatsArray.optJSONObject(i) ?: continue
                val callsign = obj.optString("callsign").uppercase()
                val seatId = SeatId.entries.firstOrNull { it.callsign == callsign } ?: continue
                val statusStr = obj.optString("status", "PASS").uppercase()
                val status = SeatVoteStatus.entries.firstOrNull { it.name == statusStr }
                    ?: SeatVoteStatus.PASS
                parsedSeats[seatId] = SeatVote(
                    seat = seatId,
                    status = status,
                    score = obj.optInt("score", 60).coerceIn(0, 100),
                    reason = obj.optString("reason", "Checked against desk rules.")
                )
            }
        }

        // Enforce deterministic Rule 01 veto on top of AI verdict whenever RISK veto is active.
        val deterministicKill = rules.riskVetoEnabled && hardBreaches.isNotEmpty()
        val finalApproved = !deterministicKill && aiVerdict.equals("APPROVE", ignoreCase = true) &&
            parsedSeats.values.none { it.status == SeatVoteStatus.VETO }

        val finalVotes = SeatId.entries.map { seat ->
            val existing = parsedSeats[seat]
            when {
                deterministicKill && seat == SeatId.RISK -> SeatVote(
                    seat = SeatId.RISK,
                    status = SeatVoteStatus.VETO,
                    score = 0,
                    reason = "HARD VETO: ${hardBreaches.first()}"
                )
                !finalApproved && seat == SeatId.SNIPER -> SeatVote(
                    seat = SeatId.SNIPER,
                    status = SeatVoteStatus.STANDBY,
                    score = 0,
                    reason = "Entry locked — waiting for clean unanimous clearance."
                )
                existing != null -> existing
                else -> SeatVote(
                    seat = seat,
                    status = if (finalApproved) SeatVoteStatus.PASS else SeatVoteStatus.STANDBY,
                    score = if (finalApproved) 72 else 45,
                    reason = if (finalApproved) "Verified within FX desk limits." else "Standing by."
                )
            }
        }

        val finalKilledBy = when {
            deterministicKill -> "RISK"
            !finalApproved -> aiKilledBy ?: finalVotes.firstOrNull { it.status == SeatVoteStatus.VETO }?.seat?.callsign ?: "RISK"
            else -> null
        }

        val finalHeadline = when {
            deterministicKill -> "KILLED BY RISK — ${hardBreaches.first()}"
            !finalApproved -> aiHeadline
            else -> aiHeadline
        }

        val entry = if (resolvedDirection == TradeDirection.LONG) quote.ask else quote.bid
        val stopDist = rawStopPips * quote.pipSize
        val targetPips = rawStopPips * rules.scaleOutTargetR
        val targetDist = targetPips * quote.pipSize

        val stopPrice = if (resolvedDirection == TradeDirection.LONG) entry - stopDist else entry + stopDist
        val tp1Price = if (resolvedDirection == TradeDirection.LONG) entry + targetDist else entry - targetDist

        val lotCalc = com.example.data.model.Mt5LotCalculator.calculate(
            base = quote.base,
            quote = quote.quote,
            entryPrice = entry,
            stopPips = rawStopPips,
            balanceUsd = rules.accountBalanceUsd,
            riskPercent = rules.hardStopEquityRiskPercent,
            leverage = rules.accountLeverage
        )
        val marginBreach = rules.riskVetoEnabled && !lotCalc.marginSufficient
        val approvedWithMargin = finalApproved && !marginBreach
        val killedByFinal = if (marginBreach) "RISK" else finalKilledBy
        val headlineFinal = if (marginBreach) "KILLED BY RISK — ${lotCalc.note}" else finalHeadline
        val riskUsd = lotCalc.riskAmountUsd
        val lots = lotCalc.lots

        return DeskAuditResult(
            pairSymbol = quote.symbol,
            direction = resolvedDirection,
            approved = approvedWithMargin,
            killedBySeat = killedByFinal,
            headline = headlineFinal,
            entryPrice = entry,
            stopLossPrice = stopPrice,
            takeProfit1Price = tp1Price,
            stopPips = rawStopPips,
            targetPips = targetPips,
            recommendedLots = lots,
            riskAmountUsd = riskUsd,
            estimatedCurrencyExposurePct = currentExposurePct,
            spreadToAtrPct = quote.spreadToAtrPercent,
            confidenceScore = if (deterministicKill || marginBreach) minOf(aiConfidence, 28) else aiConfidence,
            seatVotes = finalVotes,
            hardRuleBreaches = if (marginBreach) hardBreaches + lotCalc.note else hardBreaches,
            engineLabel = modelLabel
        )
    }
}

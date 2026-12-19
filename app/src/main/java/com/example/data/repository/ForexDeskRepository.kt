package com.example.data.repository

import android.util.Log
import com.example.ai.DeskAiEngine
import com.example.data.local.DeskDatabase
import com.example.data.model.DeskAuditResult
import com.example.data.model.JournalRecord
import com.example.data.model.MarketSessionInfo
import com.example.data.model.PairQuote
import com.example.data.model.PaperPosition
import com.example.data.model.RuleConfig
import com.example.data.model.SeatId
import com.example.data.model.SeatVote
import com.example.data.model.SeatVoteStatus
import com.example.data.model.TradeDirection
import com.example.data.remote.CoinbaseSpotApi
import com.example.data.remote.FrankfurterApi
import com.example.data.remote.GoldPriceApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONArray
import org.json.JSONObject
import java.util.Calendar
import java.util.TimeZone
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.round
import kotlin.random.Random

private const val TAG = "ForexDeskRepo"

class ForexDeskRepository(
    private val database: DeskDatabase,
    private val frankfurterApi: FrankfurterApi = FrankfurterApi.create(),
    private val goldPriceApi: GoldPriceApi = GoldPriceApi.create(),
    private val coinbaseSpotApi: CoinbaseSpotApi = CoinbaseSpotApi.create(),
    private val aiEngine: DeskAiEngine = DeskAiEngine()
) {
    private val ruleDao = database.ruleDao()
    private val positionDao = database.positionDao()
    private val journalDao = database.journalDao()
    private val evalMutex = Mutex()
    private val symbolDrift = mutableMapOf<String, Pair<Double, Int>>()

    val rulesFlow: Flow<RuleConfig> = ruleDao.observeRules().map { it ?: RuleConfig() }
    val openPositionsFlow: Flow<List<PaperPosition>> = positionDao.observeOpenPositions()
    val journalFlow: Flow<List<JournalRecord>> = journalDao.observeAllRecords()

    suspend fun ensureDefaultsInitialized() {
        if (ruleDao.getRulesOnce() == null) {
            ruleDao.upsertRules(RuleConfig())
        }
    }

    suspend fun updateRules(config: RuleConfig) {
        ruleDao.upsertRules(config)
    }

    suspend fun updateJournalNote(id: Long, note: String) {
        journalDao.updateNote(id, note)
    }

    suspend fun deleteJournalRecord(id: Long) {
        journalDao.deleteById(id)
    }

    suspend fun resetPaperAccount() {
        positionDao.clearAll()
        journalDao.clearAll()
        ruleDao.upsertRules(RuleConfig())
    }

    fun getCurrentSessionInfo(): MarketSessionInfo {
        val cal = Calendar.getInstance(TimeZone.getTimeZone("UTC"))
        val hour = cal.get(Calendar.HOUR_OF_DAY)
        val day = cal.get(Calendar.DAY_OF_WEEK)
        val isWeekend = day == Calendar.SATURDAY || (day == Calendar.SUNDAY && hour < 21)

        if (isWeekend) {
            return MarketSessionInfo(
                name = "WEEKEND SIM",
                isOpen = false,
                liquidityLabel = "Synthetic Feed",
                activeOverlap = "Desk Replay Mode"
            )
        }

        val londonOpen = hour in 7..16
        val nyOpen = hour in 12..21
        val tokyoOpen = hour in 0..8 || hour >= 23
        val sydneyOpen = hour >= 21 || hour <= 5

        return when {
            londonOpen && nyOpen -> MarketSessionInfo("LONDON / NY", true, "Peak Liquidity", "LDN+NY Overlap")
            londonOpen -> MarketSessionInfo("LONDON", true, "High Liquidity", "LDN Open")
            nyOpen -> MarketSessionInfo("NEW YORK", true, "High Liquidity", "NY Afternoon")
            tokyoOpen -> MarketSessionInfo("TOKYO", true, "Medium Liquidity", if (sydneyOpen) "SYD+TYO Overlap" else "Asian Range")
            else -> MarketSessionInfo("ROLLOVER", true, "Thin Liquidity", "Spread Risk High")
        }
    }

    suspend fun fetchInitialQuotes(): List<PairQuote> {
        val fallbackRates = mapOf(
            "EUR" to 0.9225,
            "GBP" to 0.7885,
            "JPY" to 153.40,
            "CHF" to 0.8842,
            "AUD" to 1.5310,
            "CAD" to 1.3945
        )
        var liveAnchored = false
        val rates = try {
            val response = frankfurterApi.getLatestRates()
            if (response.rates.isNotEmpty()) {
                liveAnchored = true
                response.rates
            } else {
                fallbackRates
            }
        } catch (e: Exception) {
            Log.w(TAG, "Frankfurter live fetch unavailable, using fallback anchor: ${e.message}")
            fallbackRates
        }

        var goldLive = false
        val goldSpot = try {
            val goldRes = goldPriceApi.getGoldSpot()
            if (goldRes.price > 500.0) {
                goldLive = true
                goldRes.price
            } else 2648.50
        } catch (e: Exception) {
            Log.w(TAG, "Gold spot fetch unavailable, using fallback anchor: ${e.message}")
            2648.50
        }

        var btcLive = false
        val btcSpot = try {
            val btcRes = goldPriceApi.getBtcSpot()
            if (btcRes.price > 1_000.0) {
                btcLive = true
                btcRes.price
            } else {
                throw IllegalStateException("Invalid gold-api BTC price")
            }
        } catch (e: Exception) {
            Log.w(TAG, "gold-api BTC unavailable, trying Coinbase: ${e.message}")
            try {
                val cbRes = coinbaseSpotApi.getBtcUsdSpot()
                val parsed = cbRes.data.amount.toDoubleOrNull() ?: 0.0
                if (parsed > 1_000.0) {
                    btcLive = true
                    parsed
                } else 94_250.0
            } catch (e2: Exception) {
                Log.w(TAG, "Coinbase BTC unavailable, using fallback anchor: ${e2.message}")
                94_250.0
            }
        }

        val eur = rates["EUR"] ?: fallbackRates.getValue("EUR")
        val gbp = rates["GBP"] ?: fallbackRates.getValue("GBP")
        val jpy = rates["JPY"] ?: fallbackRates.getValue("JPY")
        val chf = rates["CHF"] ?: fallbackRates.getValue("CHF")
        val aud = rates["AUD"] ?: fallbackRates.getValue("AUD")
        val cad = rates["CAD"] ?: fallbackRates.getValue("CAD")

        return listOf(
            createQuote("BTC/USD", "BTC", "USD", btcSpot, 1.8, 280.0, 52.0, btcLive),
            createQuote("XAU/USD", "XAU", "USD", goldSpot, 1.8, 285.0, 58.0, goldLive),
            createQuote("EUR/USD", "EUR", "USD", 1.0 / eur, 0.8, 72.0, 44.0, liveAnchored),
            createQuote("GBP/USD", "GBP", "USD", 1.0 / gbp, 1.1, 95.0, 56.0, liveAnchored),
            createQuote("USD/JPY", "USD", "JPY", jpy, 1.2, 118.0, 62.0, liveAnchored),
            createQuote("USD/CHF", "USD", "CHF", chf, 1.3, 64.0, 38.0, liveAnchored),
            createQuote("AUD/USD", "AUD", "USD", 1.0 / aud, 1.4, 58.0, 51.0, liveAnchored),
            createQuote("USD/CAD", "USD", "CAD", cad, 1.6, 69.0, 48.0, liveAnchored),
            createQuote("GBP/JPY", "GBP", "JPY", jpy / gbp, 2.4, 152.0, 74.0, liveAnchored),
            createQuote("EUR/GBP", "EUR", "GBP", gbp / eur, 1.9, 36.0, 66.0, liveAnchored)
        )
    }

    private fun createQuote(
        symbol: String,
        base: String,
        quote: String,
        mid: Double,
        spreadPips: Double,
        atrPips: Double,
        adrUsed: Double,
        liveAnchored: Boolean
    ): PairQuote {
        val pipSize = when {
            base == "BTC" -> 10.0
            base == "XAU" -> 0.10
            quote == "JPY" -> 0.01
            else -> 0.0001
        }
        val history = MutableList(20) { idx ->
            val driftScale = when (base) {
                "BTC" -> 1.1
                "XAU" -> 0.9
                else -> 0.45
            }
            val drift = (idx - 10) * driftScale * pipSize
            val noise = Random.nextDouble(-2.8, 2.8) * pipSize
            mid + drift + noise
        }
        history[history.lastIndex] = mid
        val open = history.first()
        val halfSpread = (spreadPips * pipSize) / 2.0
        return PairQuote(
            symbol = symbol,
            base = base,
            quote = quote,
            mid = mid,
            bid = mid - halfSpread,
            ask = mid + halfSpread,
            openPrice = open,
            spreadPips = spreadPips,
            atrPips = atrPips,
            adrUsedPercent = adrUsed,
            tickHistory = history,
            isLiveAnchored = liveAnchored
        )
    }

    fun stepQuoteTicks(currentQuotes: List<PairQuote>, session: MarketSessionInfo): List<PairQuote> {
        val volatilityMult = when {
            session.name.contains("LONDON") -> 1.45
            session.name.contains("YORK") -> 1.4
            session.name.contains("TOKYO") -> 1.05
            else -> 0.95
        }
        return currentQuotes.map { q ->
            val prevRegime = symbolDrift[q.symbol]
            val (drift, ticksLeft) = if (prevRegime == null || prevRegime.second <= 0) {
                val sign = if (Random.nextBoolean()) 1.0 else -1.0
                sign * Random.nextDouble(0.4, 1.3) to Random.nextInt(14, 32)
            } else {
                prevRegime.first to (prevRegime.second - 1)
            }
            symbolDrift[q.symbol] = drift to ticksLeft
            val instScale = when (q.base) {
                "BTC" -> 2.6
                "XAU" -> 2.4
                else -> 1.0
            }
            // Realistic intraday order-flow regime drift + micro-noise (live WS ticks are never altered)
            val noise = Random.nextDouble(-1.7, 1.7) * volatilityMult * instScale
            val deltaPips = drift * instScale + noise
            val nextMid = max(0.001, q.mid + deltaPips * q.pipSize)
            val spreadJitter = Random.nextDouble(-0.12, 0.14)
            val maxSpd = when {
                q.base == "BTC" -> 3.2
                q.base == "XAU" -> 3.0
                q.symbol == "GBP/JPY" -> 3.8
                else -> 2.6
            }
            val nextSpread = (q.spreadPips + spreadJitter).coerceIn(0.4, maxSpd)
            val halfSpread = (nextSpread * q.pipSize) / 2.0
            val nextHistory = (q.tickHistory.drop(1) + nextMid)
            val nextAdr = (q.adrUsedPercent + abs(deltaPips) / q.atrPips * 2.2).coerceIn(8.0, 120.0)
            q.copy(
                mid = nextMid,
                bid = nextMid - halfSpread,
                ask = nextMid + halfSpread,
                spreadPips = round(nextSpread * 10.0) / 10.0,
                adrUsedPercent = nextAdr,
                tickHistory = nextHistory
            )
        }
    }

    fun estimateExposurePct(
        openPositions: List<PaperPosition>,
        candidatePair: PairQuote,
        rules: RuleConfig
    ): Double {
        val baseRiskPct = rules.hardStopEquityRiskPercent
        val correlatedPositions = openPositions.count { pos ->
            pos.baseCurrency == candidatePair.base ||
                pos.quoteCurrency == candidatePair.base ||
                pos.baseCurrency == candidatePair.quote ||
                pos.quoteCurrency == candidatePair.quote
        }
        // Represent notional concentration per active currency leg (scales toward the 22% Rule 01 cap).
        val existingLegPct = correlatedPositions * 6.5
        val newTradeLegPct = 5.0 + (baseRiskPct * 2.2)
        return (existingLegPct + newTradeLegPct).coerceIn(3.0, 48.0)
    }

    suspend fun runAuditAndLog(
        quote: PairQuote,
        direction: TradeDirection,
        letAgentsDecideDirection: Boolean = true,
        rules: RuleConfig,
        openPositions: List<PaperPosition>,
        onStageUpdate: (String) -> Unit
    ): DeskAuditResult {
        val session = getCurrentSessionInfo()
        val exposurePct = estimateExposurePct(openPositions, quote, rules)
        val result = aiEngine.runTenSeatAudit(
            quote = quote,
            direction = direction,
            letAgentsDecideDirection = letAgentsDecideDirection,
            rules = rules,
            session = session,
            currentExposurePct = exposurePct,
            onStageUpdate = onStageUpdate
        )

        // Log VETO immediately to JOURNAL (Seat 10) so dodged traps are always recorded.
        if (!result.approved) {
            journalDao.insertRecord(
                JournalRecord(
                    pairSymbol = result.pairSymbol,
                    direction = result.direction.label,
                    outcomeType = "VETOED",
                    seatActor = result.killedBySeat ?: "RISK",
                    headline = result.headline,
                    rationale = result.seatVotes.firstOrNull {
                        it.seat.callsign == result.killedBySeat
                    }?.reason ?: result.headline,
                    entryPrice = result.entryPrice,
                    exitPrice = null,
                    stopLossPrice = result.stopLossPrice,
                    pnlUsd = null,
                    rMultiple = null,
                    spreadToAtrPct = result.spreadToAtrPct,
                    exposurePct = result.estimatedCurrencyExposurePct,
                    confidenceScore = result.confidenceScore,
                    seatVotesJson = encodeSeatVotes(result.seatVotes)
                )
            )
        }

        return result
    }

    suspend fun executeApprovedPaperFill(result: DeskAuditResult): PaperPosition {
        val parts = result.pairSymbol.split("/")
        val base = parts.getOrElse(0) { "EUR" }
        val quote = parts.getOrElse(1) { "USD" }

        val position = PaperPosition(
            pairSymbol = result.pairSymbol,
            baseCurrency = base,
            quoteCurrency = quote,
            direction = result.direction.name,
            entryPrice = result.entryPrice,
            currentPrice = result.entryPrice,
            initialLots = result.recommendedLots,
            remainingLots = result.recommendedLots,
            stopLossPrice = result.stopLossPrice,
            takeProfit1Price = result.takeProfit1Price,
            peakPrice = result.entryPrice,
            peakPnlUsd = 0.0,
            realizedPnlUsd = 0.0,
            riskUsd = result.riskAmountUsd,
            scaledOutHalf = false,
            trailingActive = false,
            profitLocked = false,
            fillPolicy = "FOK",
            guardAlert = null,
            openedAtMs = System.currentTimeMillis(),
            isOpen = true
        )
        val id = positionDao.insertPosition(position)

        journalDao.insertRecord(
            JournalRecord(
                pairSymbol = result.pairSymbol,
                direction = result.direction.label,
                outcomeType = "FILLED",
                seatActor = "SNIPER",
                headline = "FOK paper fill locked · Hard SL attached",
                rationale = "ORDER_FILLING_FOK ${"%.2f".format(result.recommendedLots)}L @ ${"%.5f".format(result.entryPrice)} | SL ${"%.1f".format(result.stopPips)}p | TP1 +${"%.1f".format(result.targetPips)}p",
                entryPrice = result.entryPrice,
                exitPrice = null,
                stopLossPrice = result.stopLossPrice,
                pnlUsd = 0.0,
                rMultiple = 0.0,
                spreadToAtrPct = result.spreadToAtrPct,
                exposurePct = result.estimatedCurrencyExposurePct,
                confidenceScore = result.confidenceScore,
                seatVotesJson = encodeSeatVotes(result.seatVotes)
            )
        )
        return position.copy(id = id)
    }

    suspend fun recordStagedTicket(result: DeskAuditResult, brokerName: String, serverName: String) {
        journalDao.insertRecord(
            JournalRecord(
                pairSymbol = result.pairSymbol,
                direction = result.direction.label,
                outcomeType = "TICKET",
                seatActor = "SNIPER",
                headline = "Auto-staged ticket · $brokerName",
                rationale = "$serverName | ${result.recommendedLots} lots @ ${"%.5f".format(result.entryPrice)} | SL ${"%.1f".format(result.stopPips)}p | TP1 +${"%.1f".format(result.targetPips)}p (live orders locked)",
                entryPrice = result.entryPrice,
                exitPrice = null,
                stopLossPrice = result.stopLossPrice,
                pnlUsd = null,
                rMultiple = null,
                spreadToAtrPct = result.spreadToAtrPct,
                exposurePct = result.estimatedCurrencyExposurePct,
                confidenceScore = result.confidenceScore,
                seatVotesJson = encodeSeatVotes(result.seatVotes)
            )
        )
    }

    /**
     * GUARD (Seat 8) & EXIT (Seat 9) tick evaluation loop:
     * Enforces Rule 02 (hard stop) and Rule 03 (scale 50% at TP1 + trail 15% below peak).
     */
    suspend fun evaluateOpenPositions(
        quotes: List<PairQuote>,
        rules: RuleConfig
    ): List<String> = evalMutex.withLock {
        val events = mutableListOf<String>()
        val openPositions = positionDao.getOpenPositionsOnce()
        if (openPositions.isEmpty()) return@withLock events
        // Always read fresh rules from DB so concurrent closes accumulate profit accurately!
        var liveRules = ruleDao.getRulesOnce() ?: rules
        val quoteMap = quotes.associateBy { it.symbol }

        for (pos in openPositions) {
            val quote = quoteMap[pos.pairSymbol] ?: continue
            val markPrice = if (pos.isLong) quote.bid else quote.ask
            var updated = pos.copy(currentPrice = markPrice)

            // Guard spread blowout alert (Seat 8)
            val spreadBlowout = quote.spreadPips >= liveRules.maxSpreadPips * 1.35
            updated = updated.copy(
                guardAlert = if (spreadBlowout) "Spread spike ${quote.spreadPips}p" else null
            )

            // Update peak favorable excursion every tick
            val isNewPeak = if (updated.isLong) markPrice > updated.peakPrice else markPrice < updated.peakPrice
            val currentUnreal = updated.unrealizedPnlUsd()
            if (isNewPeak || currentUnreal > updated.peakPnlUsd) {
                updated = updated.copy(
                    peakPrice = if (isNewPeak) markPrice else updated.peakPrice,
                    peakPnlUsd = max(updated.peakPnlUsd, currentUnreal)
                )
            }

            // STAGE 1: GUARD (Seat 8) Cost-Cleared BE Shield at +0.80R (never chokes winners negative after spread)
            val currentR = if (updated.riskUsd > 0.0) currentUnreal / updated.riskUsd else 0.0
            val favorablePips = ((updated.peakPrice - updated.entryPrice) * (if (updated.isLong) 1.0 else -1.0)) / updated.pipSize
            val shouldLockProfit = liveRules.peakLockEnabled && !updated.profitLocked &&
                (currentR >= 0.80 || favorablePips >= max(6.0, quote.spreadPips * 3.0))
            if (shouldLockProfit) {
                val costClearedBuffer = max(1.5, quote.spreadPips * 1.2) * updated.pipSize
                val beLockPrice = if (updated.isLong) {
                    max(updated.stopLossPrice, updated.entryPrice + costClearedBuffer)
                } else {
                    minOf(updated.stopLossPrice, updated.entryPrice - costClearedBuffer)
                }
                updated = updated.copy(
                    stopLossPrice = beLockPrice,
                    profitLocked = true
                )
                events.add("GUARD locked ${updated.pairSymbol} strictly green (BE+cost cleared)")
            }

            // STAGE 2: Partial Profit Harvest (bank 40% via FOK at +1.25R to guarantee green trade)
            if (!updated.scaledOutHalf && currentR >= 1.25 && updated.remainingLots >= 0.02) {
                val bankLots = (kotlin.math.floor(updated.remainingLots * 0.4 * 100.0) / 100.0).coerceAtLeast(0.01)
                val pipValue = when {
                    updated.baseCurrency == "BTC" || updated.baseCurrency == "XAU" -> 10.0
                    updated.quoteCurrency == "JPY" -> 6.75
                    else -> 10.0
                }
                val bankedUsd = (updated.unrealizedPips() * pipValue * bankLots).coerceAtLeast(0.0)
                if (bankedUsd > 0.0) {
                    val leftLots = (updated.remainingLots - bankLots).coerceAtLeast(0.01)
                    val updatedBalance = (liveRules.accountBalanceUsd + bankedUsd).coerceAtLeast(1.0)
                    liveRules = liveRules.copy(accountBalanceUsd = updatedBalance)
                    ruleDao.upsertRules(liveRules)
                    val peakM = (updated.peakPrice - updated.entryPrice) * (if (updated.isLong) 1.0 else -1.0)
                    val floorPrice = if (updated.isLong) max(updated.stopLossPrice, updated.entryPrice + peakM * 0.45)
                    else minOf(updated.stopLossPrice, updated.entryPrice - peakM * 0.45)
                    updated = updated.copy(
                        remainingLots = leftLots,
                        realizedPnlUsd = updated.realizedPnlUsd + bankedUsd,
                        scaledOutHalf = true,
                        trailingActive = true,
                        stopLossPrice = floorPrice
                    )
                    journalDao.insertRecord(
                        JournalRecord(
                            pairSymbol = updated.pairSymbol,
                            direction = if (updated.isLong) "BUY" else "SELL",
                            outcomeType = "SCALED",
                            seatActor = "EXIT",
                            headline = "Harvested 40% (+$${"%.2f".format(bankedUsd)}) @ +1.25R",
                            rationale = "ORDER_FILLING_FOK ${"%.2f".format(bankLots)}L | ${"%.2f".format(leftLots)}L runner trailing",
                            entryPrice = updated.entryPrice,
                            exitPrice = markPrice,
                            stopLossPrice = floorPrice,
                            pnlUsd = bankedUsd,
                            rMultiple = currentR,
                            spreadToAtrPct = quote.spreadToAtrPercent,
                            exposurePct = 0.0,
                            confidenceScore = 94,
                            seatVotesJson = "[]"
                        )
                    )
                    events.add("HARVESTED 40% ${updated.pairSymbol} (+$${"%.2f".format(bankedUsd)}) → bal $${"%.2f".format(updatedBalance)}")
                }
            } else if (updated.profitLocked && !updated.trailingActive && currentR >= 1.05) {
                updated = updated.copy(trailingActive = true)
            }

            // STAGE 3: EXIT (Seat 9) Adaptive Peak-Profit Ratchet (breathing room so winners hit TP)
            val peakMove = (updated.peakPrice - updated.entryPrice) * (if (updated.isLong) 1.0 else -1.0)
            if (updated.trailingActive && peakMove > quote.spreadPips * 2.5 * updated.pipSize) {
                val tolFrac = (liveRules.trailBelowPeakPercent / 100.0).coerceIn(0.10, 0.35)
                val trailDist = max(quote.spreadPips * 1.6 * updated.pipSize, peakMove * tolFrac)
                val newTrailSl = if (updated.isLong) {
                    max(updated.stopLossPrice, updated.peakPrice - trailDist)
                } else {
                    minOf(updated.stopLossPrice, updated.peakPrice + trailDist)
                }
                updated = updated.copy(stopLossPrice = newTrailSl)
            }

            // STAGE 3A: Instant 100% Top-Profit FOK Close at TP1 (adds full profit to balance)
            val tp1Hit = if (updated.isLong) markPrice >= updated.takeProfit1Price else markPrice <= updated.takeProfit1Price
            if (tp1Hit && liveRules.fokCloseFullAtTop) {
                val totalPnl = updated.totalPnlUsd().coerceAtLeast(updated.peakPnlUsd * 0.92)
                val rMult = if (updated.riskUsd > 0) totalPnl / updated.riskUsd else liveRules.scaleOutTargetR
                val deltaToCredit = totalPnl - updated.realizedPnlUsd
                val updatedBalance = (liveRules.accountBalanceUsd + deltaToCredit).coerceAtLeast(1.0)
                val fokPayload = """{"action":"TRADE_ACTION_DEAL","type_filling":"ORDER_FILLING_FOK","symbol":"${updated.pairSymbol.replace("/", "")}","volume":${"%.2f".format(updated.remainingLots)},"price":${"%.${updated.decimals}f".format(markPrice)},"pnl_usd":${"%.2f".format(totalPnl)},"new_balance":${"%.2f".format(updatedBalance)}}"""

                positionDao.updatePosition(updated.copy(isOpen = false, realizedPnlUsd = totalPnl, profitLocked = true, fillPolicy = "FOK"))
                liveRules = liveRules.copy(accountBalanceUsd = updatedBalance)
                ruleDao.upsertRules(liveRules)

                journalDao.insertRecord(
                    JournalRecord(
                        pairSymbol = updated.pairSymbol,
                        direction = if (updated.isLong) "BUY" else "SELL",
                        outcomeType = "SCALED",
                        seatActor = "EXIT",
                        headline = "FOK Max-Profit Close (+$${"%.2f".format(totalPnl)}) → Balance",
                        rationale = "MT5 FOK payload: $fokPayload",
                        entryPrice = updated.entryPrice,
                        exitPrice = markPrice,
                        stopLossPrice = updated.stopLossPrice,
                        pnlUsd = totalPnl,
                        rMultiple = rMult,
                        spreadToAtrPct = quote.spreadToAtrPercent,
                        exposurePct = 0.0,
                        confidenceScore = 96,
                        seatVotesJson = "[]"
                    )
                )
                events.add("EXIT FOK CLOSED TOP ${updated.pairSymbol} (+$${"%.2f".format(totalPnl)}) → bal $${"%.2f".format(updatedBalance)}")
                continue
            }

            // STAGE 3B: Peak-Lock Floor / Hard Stop Hit (Zero-Reverse FOK Close)
            val stopHit = if (updated.isLong) markPrice <= updated.stopLossPrice else markPrice >= updated.stopLossPrice
            if (stopHit) {
                val unreal = updated.unrealizedPnlUsd()
                val totalPnl = updated.realizedPnlUsd + unreal
                val rMult = if (updated.riskUsd > 0) totalPnl / updated.riskUsd else -1.0
                val isProfitLockExit = updated.profitLocked || totalPnl > 0.0
                val outcome = if (isProfitLockExit) "SCALED" else "STOPPED"
                val actor = if (isProfitLockExit) "EXIT" else "GUARD"
                val updatedBalance = (liveRules.accountBalanceUsd + unreal).coerceAtLeast(1.0)
                val fokPayload = """{"action":"TRADE_ACTION_DEAL","type_filling":"ORDER_FILLING_FOK","symbol":"${updated.pairSymbol.replace("/", "")}","volume":${"%.2f".format(updated.remainingLots)},"price":${"%.${updated.decimals}f".format(markPrice)},"pnl_usd":${"%.2f".format(totalPnl)},"new_balance":${"%.2f".format(updatedBalance)}}"""

                positionDao.updatePosition(updated.copy(isOpen = false, realizedPnlUsd = totalPnl, fillPolicy = "FOK"))
                liveRules = liveRules.copy(accountBalanceUsd = updatedBalance)
                ruleDao.upsertRules(liveRules)

                journalDao.insertRecord(
                    JournalRecord(
                        pairSymbol = updated.pairSymbol,
                        direction = if (updated.isLong) "BUY" else "SELL",
                        outcomeType = outcome,
                        seatActor = actor,
                        headline = if (isProfitLockExit) "FOK Peak-Lock Close (no reversal) → Balance" else "FOK Hard SL triggered by $actor",
                        rationale = "MT5 FOK payload: $fokPayload",
                        entryPrice = updated.entryPrice,
                        exitPrice = markPrice,
                        stopLossPrice = updated.stopLossPrice,
                        pnlUsd = totalPnl,
                        rMultiple = rMult,
                        spreadToAtrPct = quote.spreadToAtrPercent,
                        exposurePct = 0.0,
                        confidenceScore = if (isProfitLockExit) 92 else 80,
                        seatVotesJson = "[]"
                    )
                )
                events.add("$actor FOK ${updated.pairSymbol} (${if (totalPnl >= 0) "+" else ""}${"%.2f".format(totalPnl)}) → bal $${"%.2f".format(updatedBalance)}")
                continue
            }

            // Optional 50% scale-out when user turns off 100% FOK top close
            if (tp1Hit && !updated.scaledOutHalf && !liveRules.fokCloseFullAtTop) {
                val fraction = (liveRules.scaleOutFractionPercent / 100.0).coerceIn(0.25, 0.75)
                val closedLots = round(updated.initialLots * fraction * 100.0) / 100.0
                val leftLots = (updated.initialLots - closedLots).coerceAtLeast(0.01)
                val pipValue = when {
                    updated.baseCurrency == "BTC" -> 10.0
                    updated.baseCurrency == "XAU" -> 10.0
                    updated.quoteCurrency == "JPY" -> 6.75
                    else -> 10.0
                }
                val pipsGain = abs(markPrice - updated.entryPrice) / updated.pipSize
                val bankedUsd = pipsGain * pipValue * closedLots

                val updatedBalance = liveRules.accountBalanceUsd + bankedUsd
                liveRules = liveRules.copy(accountBalanceUsd = updatedBalance)
                ruleDao.upsertRules(liveRules)

                updated = updated.copy(
                    remainingLots = leftLots,
                    realizedPnlUsd = updated.realizedPnlUsd + bankedUsd,
                    scaledOutHalf = true,
                    trailingActive = true,
                    profitLocked = true,
                    stopLossPrice = updated.entryPrice
                )
                journalDao.insertRecord(
                    JournalRecord(
                        pairSymbol = updated.pairSymbol,
                        direction = if (updated.isLong) "BUY" else "SELL",
                        outcomeType = "SCALED",
                        seatActor = "EXIT",
                        headline = "FOK Scaled ${liveRules.scaleOutFractionPercent.toInt()}% off at +${liveRules.scaleOutTargetR}R",
                        rationale = "Banked +$${"%,.2f".format(bankedUsd)} & locked SL at BE; trailing ${liveRules.trailBelowPeakPercent.toInt()}% off peak.",
                        entryPrice = updated.entryPrice,
                        exitPrice = markPrice,
                        stopLossPrice = updated.entryPrice,
                        pnlUsd = bankedUsd,
                        rMultiple = liveRules.scaleOutTargetR,
                        spreadToAtrPct = quote.spreadToAtrPercent,
                        exposurePct = 0.0,
                        confidenceScore = 88,
                        seatVotesJson = "[]"
                    )
                )
                events.add("EXIT FOK scaled half off ${updated.pairSymbol} (+$${"%.2f".format(bankedUsd)})")
            }

            positionDao.updatePosition(updated)
        }
        events
    }

    suspend fun closePositionManually(position: PaperPosition, currentQuote: PairQuote?, rules: RuleConfig, reason: String) = evalMutex.withLock {
        val liveRules = ruleDao.getRulesOnce() ?: rules
        val exitPrice = currentQuote?.let { if (position.isLong) it.bid else it.ask } ?: position.currentPrice
        val updatedPos = position.copy(currentPrice = exitPrice)
        val unreal = updatedPos.unrealizedPnlUsd()
        val total = updatedPos.realizedPnlUsd + unreal
        val rMult = if (position.riskUsd > 0) total / position.riskUsd else 0.0
        val updatedBalance = (liveRules.accountBalanceUsd + unreal).coerceAtLeast(1.0)
        val fokPayload = """{"action":"TRADE_ACTION_DEAL","type_filling":"ORDER_FILLING_FOK","symbol":"${position.pairSymbol.replace("/", "")}","volume":${"%.2f".format(position.remainingLots)},"price":${"%.${position.decimals}f".format(exitPrice)},"pnl_usd":${"%.2f".format(total)},"new_balance":${"%.2f".format(updatedBalance)}}"""

        positionDao.updatePosition(updatedPos.copy(isOpen = false, realizedPnlUsd = total, fillPolicy = "FOK"))
        ruleDao.upsertRules(liveRules.copy(accountBalanceUsd = updatedBalance))

        journalDao.insertRecord(
            JournalRecord(
                pairSymbol = position.pairSymbol,
                direction = if (position.isLong) "BUY" else "SELL",
                outcomeType = if (total >= 0) "SCALED" else "STOPPED",
                seatActor = "EXIT",
                headline = "$reason (FOK → $${"%.2f".format(updatedBalance)})",
                rationale = "MT5 FOK payload: $fokPayload",
                entryPrice = position.entryPrice,
                exitPrice = exitPrice,
                stopLossPrice = position.stopLossPrice,
                pnlUsd = total,
                rMultiple = rMult,
                spreadToAtrPct = currentQuote?.spreadToAtrPercent ?: 0.0,
                exposurePct = 0.0,
                confidenceScore = 75,
                seatVotesJson = "[]"
            )
        )
    }

    suspend fun closeAllPositionsFok(quotes: List<PairQuote>, rules: RuleConfig): String = evalMutex.withLock {
        val openPositions = positionDao.getOpenPositionsOnce()
        if (openPositions.isEmpty()) return@withLock "No open positions to close."
        var liveRules = ruleDao.getRulesOnce() ?: rules
        val quoteMap = quotes.associateBy { it.symbol }
        var totalNet = 0.0

        for (position in openPositions) {
            val quote = quoteMap[position.pairSymbol]
            val exitPrice = quote?.let { if (position.isLong) it.bid else it.ask } ?: position.currentPrice
            val updatedPos = position.copy(currentPrice = exitPrice)
            val unreal = updatedPos.unrealizedPnlUsd()
            val total = updatedPos.realizedPnlUsd + unreal
            totalNet += unreal
            val updatedBalance = (liveRules.accountBalanceUsd + unreal).coerceAtLeast(1.0)
            liveRules = liveRules.copy(accountBalanceUsd = updatedBalance)

            positionDao.updatePosition(updatedPos.copy(isOpen = false, realizedPnlUsd = total, fillPolicy = "FOK"))
            journalDao.insertRecord(
                JournalRecord(
                    pairSymbol = position.pairSymbol,
                    direction = if (position.isLong) "BUY" else "SELL",
                    outcomeType = if (total >= 0) "SCALED" else "STOPPED",
                    seatActor = "EXIT",
                    headline = "FOK Close All (${if (total >= 0) "+" else ""}${"%.2f".format(total)}) → Balance",
                    rationale = "Closed ${"%.2f".format(position.remainingLots)}L @ ${"%.${position.decimals}f".format(exitPrice)} | new bal $${"%.2f".format(updatedBalance)}",
                    entryPrice = position.entryPrice,
                    exitPrice = exitPrice,
                    stopLossPrice = position.stopLossPrice,
                    pnlUsd = total,
                    rMultiple = if (position.riskUsd > 0) total / position.riskUsd else 0.0,
                    spreadToAtrPct = quote?.spreadToAtrPercent ?: 0.0,
                    exposurePct = 0.0,
                    confidenceScore = 90,
                    seatVotesJson = "[]"
                )
            )
        }
        ruleDao.upsertRules(liveRules)
        return@withLock "FOK closed ${openPositions.size} trades (${if (totalNet >= 0) "+" else ""}${"%.2f".format(totalNet)}) → bal $${"%.2f".format(liveRules.accountBalanceUsd)}"
    }

    /**
     * Simulates a rapid flash-move (either favorable breakout or sudden liquidity flush)
     * so users can test GUARD (Seat 8) hard stops and EXIT (Seat 9) trailing exits immediately.
     */
    suspend fun simulateStressMove(position: PaperPosition, favorable: Boolean, rules: RuleConfig): String {
        val stopDist = abs(position.entryPrice - position.stopLossPrice)
            .takeIf { it > position.pipSize * 4 } ?: (20.0 * position.pipSize)
        val targetMove = if (favorable) {
            stopDist * (rules.scaleOutTargetR + 0.35)
        } else {
            -stopDist * 1.15
        }
        val shockedPrice = if (position.isLong) {
            position.entryPrice + targetMove
        } else {
            position.entryPrice - targetMove
        }
        val fakeQuote = PairQuote(
            symbol = position.pairSymbol,
            base = position.baseCurrency,
            quote = position.quoteCurrency,
            mid = shockedPrice,
            bid = shockedPrice - position.pipSize * 0.6,
            ask = shockedPrice + position.pipSize * 0.6,
            openPrice = position.entryPrice,
            spreadPips = if (favorable) 1.1 else 3.8,
            atrPips = 75.0,
            adrUsedPercent = 82.0,
            tickHistory = listOf(position.currentPrice, shockedPrice),
            isLiveAnchored = false
        )
        val events = evaluateOpenPositions(listOf(fakeQuote), rules)
        return events.firstOrNull()
            ?: if (favorable) "Favorable surge pushed ${position.pairSymbol} toward TP1."
            else "Flash flush tested ${position.pairSymbol} stop."
    }

    fun encodeSeatVotes(votes: List<SeatVote>): String {
        val arr = JSONArray()
        for (v in votes) {
            val obj = JSONObject()
            obj.put("callsign", v.seat.callsign)
            obj.put("status", v.status.name)
            obj.put("score", v.score)
            obj.put("reason", v.reason)
            arr.put(obj)
        }
        return arr.toString()
    }

    companion object {
        fun decodeSeatVotes(json: String): List<SeatVote> {
            if (json.isBlank() || json == "[]") return emptyList()
            return try {
                val arr = JSONArray(json)
                buildList {
                    for (i in 0 until arr.length()) {
                        val obj = arr.optJSONObject(i) ?: continue
                        val seat = SeatId.entries.firstOrNull {
                            it.callsign == obj.optString("callsign").uppercase()
                        } ?: continue
                        val status = SeatVoteStatus.entries.firstOrNull {
                            it.name == obj.optString("status").uppercase()
                        } ?: SeatVoteStatus.STANDBY
                        add(
                            SeatVote(
                                seat = seat,
                                status = status,
                                score = obj.optInt("score", 50),
                                reason = obj.optString("reason", "")
                            )
                        )
                    }
                }
            } catch (_: Exception) {
                emptyList()
            }
        }
    }
}

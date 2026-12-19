package com.example.ui.viewmodel

import android.app.Application
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.ai.AuditUiState
import com.example.data.local.DeskDatabase
import com.example.data.model.AiIqMode
import com.example.data.model.DeskTab
import com.example.data.model.JournalFilter
import com.example.data.model.JournalRecord
import com.example.data.model.MarketSessionInfo
import com.example.data.model.PairQuote
import com.example.data.model.PaperPosition
import com.example.data.model.RuleConfig
import com.example.data.model.SeatId
import com.example.data.model.TradeDirection
import com.example.data.remote.Mt5WebSocketClient
import com.example.data.remote.Mt5WsState
import com.example.data.repository.ForexDeskRepository
import com.example.data.model.BrokerDirectory
import com.example.data.model.TradingMode
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.max
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

private const val TAG = "DeskViewModel"
private const val MAX_AUTO_OPEN_POSITIONS = 4

data class ContinuousTradingState(
    val isRunning: Boolean = false,
    val cycleCount: Int = 0,
    val approvals: Int = 0,
    val vetoes: Int = 0,
    val currentSymbol: String = "",
    val statusText: String = "Stopped — tap Start for continuous 10-seat desk",
    val lastVerdict: String = ""
)

class DeskViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = ForexDeskRepository(DeskDatabase.getInstance(application))
    private val mt5WsClient = Mt5WebSocketClient()
    private val lastTickTimeMs = ConcurrentHashMap<String, Long>()
    private val lastEvalTimeMs = ConcurrentHashMap<String, Long>()
    private var continuousJob: Job? = null
    private var pairCursor: Int = 0

    val wsState: StateFlow<Mt5WsState> = mt5WsClient.state

    private val _continuousState = MutableStateFlow(ContinuousTradingState())
    val continuousState: StateFlow<ContinuousTradingState> = _continuousState.asStateFlow()

    private val _selectedTab = MutableStateFlow(DeskTab.FLOOR)
    val selectedTab: StateFlow<DeskTab> = _selectedTab.asStateFlow()

    private val _quotes = MutableStateFlow<List<PairQuote>>(emptyList())
    val quotes: StateFlow<List<PairQuote>> = _quotes.asStateFlow()

    private val _selectedSymbol = MutableStateFlow("BTC/USD")
    val selectedSymbol: StateFlow<String> = _selectedSymbol.asStateFlow()

    private val _selectedDirection = MutableStateFlow(TradeDirection.LONG)
    val selectedDirection: StateFlow<TradeDirection> = _selectedDirection.asStateFlow()

    private val _autoDirection = MutableStateFlow(true)
    val autoDirection: StateFlow<Boolean> = _autoDirection.asStateFlow()

    private val _sessionInfo = MutableStateFlow(repository.getCurrentSessionInfo())
    val sessionInfo: StateFlow<MarketSessionInfo> = _sessionInfo.asStateFlow()

    private val _liveTickRunning = MutableStateFlow(true)
    val liveTickRunning: StateFlow<Boolean> = _liveTickRunning.asStateFlow()

    private val _isRefreshingRates = MutableStateFlow(false)
    val isRefreshingRates: StateFlow<Boolean> = _isRefreshingRates.asStateFlow()

    private val _auditState = MutableStateFlow<AuditUiState>(AuditUiState.Idle)
    val auditState: StateFlow<AuditUiState> = _auditState.asStateFlow()

    private val _inspectedSeat = MutableStateFlow<SeatId?>(null)
    val inspectedSeat: StateFlow<SeatId?> = _inspectedSeat.asStateFlow()

    private val _journalFilter = MutableStateFlow(JournalFilter.ALL)
    val journalFilter: StateFlow<JournalFilter> = _journalFilter.asStateFlow()

    private val _toastBanner = MutableStateFlow<String?>(null)
    val toastBanner: StateFlow<String?> = _toastBanner.asStateFlow()

    val rules: StateFlow<RuleConfig> = repository.rulesFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), RuleConfig())

    val openPositions: StateFlow<List<PaperPosition>> = repository.openPositionsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val allJournal: StateFlow<List<JournalRecord>> = repository.journalFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val filteredJournal: StateFlow<List<JournalRecord>> = combine(allJournal, _journalFilter) { records, filter ->
        when (filter) {
            JournalFilter.ALL -> records
            JournalFilter.VETOED -> records.filter { it.outcomeType == "VETOED" }
            JournalFilter.FILLED -> records.filter { it.outcomeType == "FILLED" }
            JournalFilter.SCALED -> records.filter { it.outcomeType == "SCALED" }
            JournalFilter.STOPPED -> records.filter { it.outcomeType == "STOPPED" }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

        init {
        viewModelScope.launch {
            repository.ensureDefaultsInitialized()
            refreshLiveRates()
        }
        startTickLoop()
        startMt5WsTickCollector()
    }

    private fun startMt5WsTickCollector() {
        viewModelScope.launch {
            mt5WsClient.ticks.collect { tick ->
                val current = _quotes.value
                if (current.isEmpty()) return@collect
                var matchedQuote: PairQuote? = null
                val updated = current.map { q ->
                    if (q.symbol != tick.symbol) {
                        q
                    } else {
                        val now = System.currentTimeMillis()
                        val prevTs = lastTickTimeMs.put(tick.symbol, now) ?: (now - 1000L)
                        val dtSec = max(0.05, (now - prevTs) / 1000.0)
                        val newMid = (tick.bid + tick.ask) / 2.0
                        val deltaPips = (newMid - q.mid) / q.pipSize
                        val velocity = (deltaPips / dtSec).coerceIn(-50.0, 50.0)
                        val nextHistory = (q.tickHistory + newMid).takeLast(36)
                        q.copy(
                            mid = newMid,
                            bid = tick.bid,
                            ask = tick.ask,
                            spreadPips = tick.spreadPips,
                            tickHistory = nextHistory,
                            isLiveAnchored = true,
                            isWsLive = true,
                            wsLatencyMs = tick.sourceLatencyMs,
                            tickVelocity = velocity
                        ).also { matchedQuote = it }
                    }
                }
                if (matchedQuote != null) {
                    _quotes.value = updated
                    val now = System.currentTimeMillis()
                    val lastEval = lastEvalTimeMs[tick.symbol] ?: 0L
                    if (now - lastEval >= 250L) {
                        lastEvalTimeMs[tick.symbol] = now
                        val events = repository.evaluateOpenPositions(updated, rules.value)
                        if (events.isNotEmpty()) {
                            _toastBanner.value = events.first()
                        }
                    }
                }
            }
        }
    }

    private fun startTickLoop() {
        viewModelScope.launch {
            while (true) {
                val intervalMs = if (openPositions.value.isNotEmpty()) 1100L else 1800L
                delay(intervalMs)
                if (!_liveTickRunning.value) continue
                val current = _quotes.value
                if (current.isEmpty()) continue
                val session = repository.getCurrentSessionInfo()
                _sessionInfo.value = session
                val wsConnected = wsState.value is Mt5WsState.Connected
                val simulatedStep = repository.stepQuoteTicks(current, session)
                val mergedQuotes = current.zip(simulatedStep) { orig, sim ->
                    if (wsConnected && orig.isWsLive) orig else sim.copy(isWsLive = false, wsLatencyMs = 0L)
                }
                _quotes.value = mergedQuotes

                val events = repository.evaluateOpenPositions(mergedQuotes, rules.value)
                if (events.isNotEmpty()) {
                    _toastBanner.value = events.first()
                }
            }
        }
    }

    fun refreshLiveRates() {
        viewModelScope.launch {
            _isRefreshingRates.value = true
            try {
                _quotes.value = repository.fetchInitialQuotes()
                _sessionInfo.value = repository.getCurrentSessionInfo()
            } finally {
                _isRefreshingRates.value = false
            }
        }
    }

    fun selectTab(tab: DeskTab) {
        _selectedTab.value = tab
    }

    fun selectPair(symbol: String) {
        _selectedSymbol.value = symbol
    }

    fun setDirection(direction: TradeDirection) {
        _autoDirection.value = false
        _selectedDirection.value = direction
    }

    fun enableAutoDirection() {
        _autoDirection.value = true
        _toastBanner.value = "Agents decide BUY or SELL automatically."
    }

    fun toggleLiveTicks() {
        _liveTickRunning.value = !_liveTickRunning.value
    }

    fun inspectSeat(seat: SeatId?) {
        _inspectedSeat.value = seat
    }

    fun setJournalFilter(filter: JournalFilter) {
        _journalFilter.value = filter
    }

    fun dismissBanner() {
        _toastBanner.value = null
    }

    fun clearAudit() {
        _auditState.value = AuditUiState.Idle
    }

    fun runTenSeatAudit(symbolOverride: String? = null) {
        val targetSymbol = symbolOverride ?: _selectedSymbol.value
        _selectedSymbol.value = targetSymbol
        val quote = _quotes.value.firstOrNull { it.symbol == targetSymbol } ?: return
        val direction = _selectedDirection.value
        val letAgentsDecide = _autoDirection.value
        val currentRules = rules.value
        val positions = openPositions.value

        viewModelScope.launch {
            _auditState.value = AuditUiState.Running(
                targetSymbol,
                if (letAgentsDecide) "Agents evaluating BUY vs SELL on $targetSymbol..."
                else "CHIEF initializing 10-seat quorum..."
            )
            try {
                val result = repository.runAuditAndLog(
                    quote = quote,
                    direction = direction,
                    letAgentsDecideDirection = letAgentsDecide,
                    rules = currentRules,
                    openPositions = positions,
                    onStageUpdate = { stage ->
                        _auditState.value = AuditUiState.Running(targetSymbol, stage)
                    }
                )
                _selectedDirection.value = result.direction
                _auditState.value = AuditUiState.Completed(result)
                _toastBanner.value = if (result.approved) {
                    "Agents called ${result.direction.label} ${result.pairSymbol} — ready to fill."
                } else {
                    "VETOED ${result.direction.label} by ${result.killedBySeat ?: "RISK"} — saved to Journal."
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Audit timed out", e)
                _auditState.value = AuditUiState.Error("Desk AI audit timed out. Please retry.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Audit failed", e)
                _auditState.value = AuditUiState.Error(
                    e.localizedMessage ?: "10-seat AI audit failed. Check network connection."
                )
            }
        }
    }

    fun fillApprovedPaperTrade() {
        val state = _auditState.value
        if (state !is AuditUiState.Completed || !state.result.approved) return
        viewModelScope.launch {
            repository.executeApprovedPaperFill(state.result)
            _toastBanner.value = "SNIPER filled ${state.result.pairSymbol} (paper) with hard SL locked."
            _auditState.value = AuditUiState.Idle
            _selectedTab.value = DeskTab.POSITIONS
        }
    }

    fun closePosition(position: PaperPosition) {
        viewModelScope.launch {
            val quote = _quotes.value.firstOrNull { it.symbol == position.pairSymbol }
            repository.closePositionManually(
                position = position,
                currentQuote = quote,
                rules = rules.value,
                reason = "Manual flatten on ${position.pairSymbol}"
            )
            _toastBanner.value = "FOK closed ${position.pairSymbol} → balance updated."
        }
    }

    fun closeAllPositions() {
        viewModelScope.launch {
            val msg = repository.closeAllPositionsFok(_quotes.value, rules.value)
            _toastBanner.value = msg
        }
    }

    fun stressTestPosition(position: PaperPosition, favorable: Boolean) {
        viewModelScope.launch {
            val msg = repository.simulateStressMove(position, favorable, rules.value)
            _toastBanner.value = msg
        }
    }

    fun selectBrokerServer(broker: com.example.data.model.BrokerProfile, server: String, isDemo: Boolean) {
        updateRules {
            it.copy(
                selectedBrokerId = broker.id,
                selectedServer = server,
                tradingMode = if (isDemo) com.example.data.model.TradingMode.PAPER.name else com.example.data.model.TradingMode.REAL_MONITOR.name
            )
        }
        _toastBanner.value = "Routed to ${broker.name} · $server (${if (isDemo) "Paper Sim" else "Real Feed"})"
    }

    fun toggleTradingMode() {
        val current = rules.value.tradingMode
        val next = if (current == com.example.data.model.TradingMode.PAPER.name) {
            com.example.data.model.TradingMode.REAL_MONITOR.name
        } else {
            com.example.data.model.TradingMode.PAPER.name
        }
        updateRules { it.copy(tradingMode = next) }
        _toastBanner.value = if (next == com.example.data.model.TradingMode.PAPER.name) {
            "Switched to Paper Sim execution mode."
        } else {
            "Switched to Real Feed monitor mode (order tickets staged; live execution locked)."
        }
    }

    fun toggleDesktopView() {
        val next = !rules.value.desktopViewEnabled
        updateRules { it.copy(desktopViewEnabled = next) }
    }

    fun updateRules(transform: (RuleConfig) -> RuleConfig) {
        viewModelScope.launch {
            val next = transform(rules.value)
            repository.updateRules(next)
        }
    }

    fun saveJournalNote(recordId: Long, note: String) {
        viewModelScope.launch {
            repository.updateJournalNote(recordId, note)
            _toastBanner.value = "Journal note saved."
        }
    }

    fun deleteJournalRecord(recordId: Long) {
        viewModelScope.launch {
            repository.deleteJournalRecord(recordId)
        }
    }

    fun resetAccount() {
        viewModelScope.launch {
            repository.resetPaperAccount()
            _auditState.value = AuditUiState.Idle
            _toastBanner.value = "Paper account reset to $100,000.00."
        }
    }

    fun setCapitalPreset(amountUsd: Double) {
        viewModelScope.launch {
            val clean = amountUsd.coerceAtLeast(10.0)
            updateRules {
                it.copy(
                    accountBalanceUsd = clean,
                    startingBalanceUsd = clean
                )
            }
            _auditState.value = AuditUiState.Idle
            _toastBanner.value = if (clean <= 50.0) {
                "Micro-account set to $${"%.2f".format(clean)} — 0.01 MT5 auto-lots active on Start Auto."
            } else {
                "Paper balance set to $${"%,.0f".format(clean)}."
            }
        }
    }

    fun connectMt5Ws(url: String, token: String) {
        val cleanUrl = url.trim()
        val cleanToken = token.trim()
        updateRules { it.copy(mt5WsUrl = cleanUrl, mt5WsToken = cleanToken) }
        mt5WsClient.connect(cleanUrl, cleanToken)
        _toastBanner.value = "Connecting to MT5 WebSocket bridge..."
    }

    fun disconnectMt5Ws() {
        mt5WsClient.disconnect()
        _quotes.value = _quotes.value.map { it.copy(isWsLive = false, wsLatencyMs = 0L) }
        _toastBanner.value = "MT5 WebSocket disconnected — back on Spot Anchor."
    }

    fun toggleAiIqMode() {
        val current = rules.value.aiIqMode
        val next = if (current == AiIqMode.FAST.name) AiIqMode.HIGH_IQ else AiIqMode.FAST
        updateRules { it.copy(aiIqMode = next.name) }
        _toastBanner.value = if (next == AiIqMode.HIGH_IQ) {
            "Switched to HIGH-IQ quant reasoning (Hydrogen + fallback)."
        } else {
            "Switched to FAST sub-second desk mode (Flash-Lite)."
        }
    }

    fun startContinuousTrading() {
        if (continuousJob?.isActive == true) return
        _continuousState.value = _continuousState.value.copy(
            isRunning = true,
            statusText = "Starting continuous 10-seat loop..."
        )
        _toastBanner.value = "Continuous trading STARTED."

        continuousJob = viewModelScope.launch {
            try {
                while (isActive) {
                    val currentQuotes = _quotes.value
                    if (currentQuotes.isEmpty()) {
                        _continuousState.value = _continuousState.value.copy(
                            statusText = "Waiting for FX + Gold quotes..."
                        )
                        delay(1000L)
                        continue
                    }

                    val quote = currentQuotes[pairCursor % currentQuotes.size]
                    pairCursor = (pairCursor + 1) % currentQuotes.size

                    _selectedSymbol.value = quote.symbol
                    val nextCycle = _continuousState.value.cycleCount + 1
                    _continuousState.value = _continuousState.value.copy(
                        cycleCount = nextCycle,
                        currentSymbol = quote.symbol,
                        statusText = "Cycle #$nextCycle · Agents deciding BUY/SELL on ${quote.symbol}..."
                    )
                    _auditState.value = AuditUiState.Running(
                        quote.symbol,
                        "Auto cycle #$nextCycle · 10 agents deciding BUY or SELL..."
                    )

                    val currentRules = rules.value
                    val currentOpen = openPositions.value
                    var cooldownMs = if (currentRules.aiIqMode == AiIqMode.FAST.name) 3500L else 5500L

                    try {
                        val result = repository.runAuditAndLog(
                            quote = quote,
                            direction = _selectedDirection.value,
                            letAgentsDecideDirection = true,
                            rules = currentRules,
                            openPositions = currentOpen,
                            onStageUpdate = { stage ->
                                if (_continuousState.value.isRunning) {
                                    _auditState.value = AuditUiState.Running(quote.symbol, stage)
                                    _continuousState.value = _continuousState.value.copy(statusText = stage)
                                }
                            }
                        )
                        if (!isActive) break
                        _selectedDirection.value = result.direction
                        _auditState.value = AuditUiState.Completed(result)

                        val prev = _continuousState.value
                        if (result.approved) {
                            val isPaper = currentRules.tradingMode == TradingMode.PAPER.name
                            val verdictNote = if (isPaper) {
                                val alreadyOpen = currentOpen.any { it.pairSymbol == result.pairSymbol }
                                if (!alreadyOpen && currentOpen.size < MAX_AUTO_OPEN_POSITIONS) {
                                    repository.executeApprovedPaperFill(result)
                                    "${result.direction.label} ${result.pairSymbol} ${result.recommendedLots}L (paper)"
                                } else {
                                    "${result.direction.label} OK ${result.pairSymbol} (open/cap)"
                                }
                            } else {
                                val broker = BrokerDirectory.findById(currentRules.selectedBrokerId)
                                repository.recordStagedTicket(result, broker.name, currentRules.selectedServer)
                                "STAGED ${result.direction.label} ${result.pairSymbol} (live locked)"
                            }
                            _continuousState.value = prev.copy(
                                approvals = prev.approvals + 1,
                                lastVerdict = verdictNote,
                                statusText = verdictNote
                            )
                        } else {
                            if (result.engineLabel.contains("<1ms")) cooldownMs = 2400L
                            val note = "VETO ${result.pairSymbol} (${result.killedBySeat ?: "RISK"})"
                            _continuousState.value = prev.copy(
                                vetoes = prev.vetoes + 1,
                                lastVerdict = note,
                                statusText = note
                            )
                        }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        Log.w(TAG, "Continuous cycle error on ${quote.symbol}: ${e.message}")
                        _continuousState.value = _continuousState.value.copy(
                            statusText = "Retry after error on ${quote.symbol}: ${e.localizedMessage ?: "timeout"}"
                        )
                        cooldownMs = 6000L
                    }

                    delay(cooldownMs)
                }
            } finally {
                val cur = _continuousState.value
                if (cur.isRunning) {
                    _continuousState.value = cur.copy(
                        isRunning = false,
                        statusText = "Stopped after ${cur.cycleCount} cycles"
                    )
                }
            }
        }
    }

    fun stopContinuousTrading() {
        val job = continuousJob
        continuousJob = null
        job?.cancel()
        val cur = _continuousState.value
        _continuousState.value = cur.copy(
            isRunning = false,
            statusText = "Stopped — ${cur.approvals} approved / ${cur.vetoes} vetoed"
        )
        _toastBanner.value = "Continuous trading STOPPED."
    }

    fun currentExposureFor(symbol: String): Double {
        val quote = _quotes.value.firstOrNull { it.symbol == symbol } ?: return 0.0
        return repository.estimateExposurePct(openPositions.value, quote, rules.value)
    }

    override fun onCleared() {
        continuousJob?.cancel()
        mt5WsClient.disconnect()
        super.onCleared()
    }
}

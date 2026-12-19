package com.example.data.remote

import android.util.Log
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit
import kotlin.math.max

private const val TAG = "Mt5WsClient"

data class Mt5LiveTick(
    val symbol: String, // Normalized e.g. "XAU/USD"
    val bid: Double,
    val ask: Double,
    val spreadPips: Double,
    val timestampMs: Long,
    val sourceLatencyMs: Long
)

sealed interface Mt5WsState {
    data object Disconnected : Mt5WsState
    data class Connecting(val url: String) : Mt5WsState
    data class Connected(
        val url: String,
        val latencyMs: Long,
        val ticksReceived: Long,
        val lastSymbol: String
    ) : Mt5WsState
    data class Error(val message: String, val url: String) : Mt5WsState
}

/**
 * Genuine OkHttp WebSocket client for user-hosted MT5 WebSocket Bridges
 * (e.g., bridge/mt5_bridge_server.py using official MetaTrader5 Python SDK, or MetaApi WSS).
 * Never fabricates ticks or fakes connection status.
 */
class Mt5WebSocketClient {

    private val client = OkHttpClient.Builder()
        .pingInterval(15, TimeUnit.SECONDS)
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(0, TimeUnit.MILLISECONDS) // WebSocket stays open
        .build()

    private var webSocket: WebSocket? = null
    private var ticksCounter: Long = 0L

    private val _state = MutableStateFlow<Mt5WsState>(Mt5WsState.Disconnected)
    val state: StateFlow<Mt5WsState> = _state.asStateFlow()

    private val _ticks = MutableSharedFlow<Mt5LiveTick>(extraBufferCapacity = 64)
    val ticks: SharedFlow<Mt5LiveTick> = _ticks.asSharedFlow()

    fun connect(rawUrl: String, bearerToken: String = "") {
        disconnect()
        val url = rawUrl.trim()
        if (!url.startsWith("ws://") && !url.startsWith("wss://")) {
            _state.value = Mt5WsState.Error("URL must start with ws:// or wss://", url)
            return
        }

        ticksCounter = 0L
        _state.value = Mt5WsState.Connecting(url)

        val requestBuilder = Request.Builder().url(url)
        if (bearerToken.isNotBlank()) {
            requestBuilder.addHeader("Authorization", "Bearer ${bearerToken.trim()}")
        }

        webSocket = client.newWebSocket(
            requestBuilder.build(),
            object : WebSocketListener() {
                private var openStartMs: Long = System.currentTimeMillis()

                override fun onOpen(ws: WebSocket, response: Response) {
                    val handshakeMs = max(1L, System.currentTimeMillis() - openStartMs)
                    Log.d(TAG, "MT5 WebSocket opened (${handshakeMs}ms): $url")
                    _state.value = Mt5WsState.Connected(
                        url = url,
                        latencyMs = handshakeMs,
                        ticksReceived = ticksCounter,
                        lastSymbol = "SUBSCRIBED"
                    )
                    // Send standard subscription frame understood by our bridge script
                    val subscribe = JSONObject().apply {
                        put("action", "subscribe")
                        put(
                            "symbols",
                            JSONArray(
                                listOf(
                                    "BTCUSD", "XAUUSD", "EURUSD", "GBPUSD", "USDJPY",
                                    "USDCHF", "AUDUSD", "USDCAD", "GBPJPY", "EURGBP"
                                )
                            )
                        )
                    }
                    ws.send(subscribe.toString())
                }

                override fun onMessage(ws: WebSocket, text: String) {
                    val now = System.currentTimeMillis()
                    val parsed = parseTicks(text, now)
                    if (parsed.isEmpty()) return

                    for (tick in parsed) {
                        ticksCounter++
                        _ticks.tryEmit(tick)
                    }
                    val last = parsed.last()
                    _state.value = Mt5WsState.Connected(
                        url = url,
                        latencyMs = last.sourceLatencyMs,
                        ticksReceived = ticksCounter,
                        lastSymbol = last.symbol
                    )
                }

                override fun onClosing(ws: WebSocket, code: Int, reason: String) {
                    ws.close(1000, null)
                    _state.value = Mt5WsState.Disconnected
                }

                override fun onFailure(ws: WebSocket, t: Throwable, response: Response?) {
                    val msg = t.localizedMessage ?: response?.message ?: "Connection failed"
                    Log.e(TAG, "MT5 WebSocket error: $msg", t)
                    _state.value = Mt5WsState.Error(msg, url)
                }
            }
        )
    }

    fun disconnect() {
        webSocket?.cancel()
        webSocket = null
        _state.value = Mt5WsState.Disconnected
    }

    private fun parseTicks(payload: String, nowMs: Long): List<Mt5LiveTick> {
        return try {
            val root = JSONObject(payload)
            if (root.has("ticks")) {
                val arr = root.getJSONArray("ticks")
                buildList {
                    for (i in 0 until arr.length()) {
                        parseSingleObject(arr.optJSONObject(i) ?: continue, nowMs)?.let(::add)
                    }
                }
            } else {
                listOfNotNull(parseSingleObject(root, nowMs))
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun parseSingleObject(obj: JSONObject, nowMs: Long): Mt5LiveTick? {
        val rawSym = obj.optString("symbol").uppercase().replace("/", "")
        if (rawSym.length < 6) return null
        val bid = obj.optDouble("bid", Double.NaN)
        val ask = obj.optDouble("ask", Double.NaN)
        if (bid.isNaN() || ask.isNaN() || bid <= 0.0 || ask <= 0.0) return null

        val normSym = "${rawSym.substring(0, 3)}/${rawSym.substring(3, 6)}"
        val pipSize = when {
            normSym.startsWith("BTC") -> 10.0
            normSym.startsWith("XAU") -> 0.10
            normSym.endsWith("JPY") -> 0.01
            else -> 0.0001
        }
        val computedSpread = ((ask - bid) / pipSize).coerceAtLeast(0.0)
        val ts = obj.optLong("time_msc", obj.optLong("timestamp", nowMs))
        val latency = if (ts in (nowMs - 60_000)..(nowMs + 5_000)) {
            max(1L, nowMs - ts)
        } else {
            1L
        }
        return Mt5LiveTick(
            symbol = normSym,
            bid = bid,
            ask = ask,
            spreadPips = obj.optDouble("spread_pips", computedSpread),
            timestampMs = ts,
            sourceLatencyMs = latency
        )
    }
}

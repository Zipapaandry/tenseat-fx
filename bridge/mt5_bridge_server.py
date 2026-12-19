"""
TenSeat FX — Real MetaTrader 5 WebSocket Bridge Server (READ-ONLY QUOTE STREAM)
Streams live bid/ask/spread ticks from a running MT5 terminal to TenSeat FX over WebSocket.

Requirements (Windows / VPS running MetaTrader 5):
    pip install MetaTrader5 websockets

Usage:
    python mt5_bridge_server.py
    Then enter ws://<YOUR_PC_IP>:8765 (or wss:// via Cloudflare Tunnel / Caddy) inside TenSeat FX -> Brokers.
"""

import asyncio
import json
import os
import time
import MetaTrader5 as mt5
import websockets

HOST = os.getenv("MT5_BRIDGE_HOST", "0.0.0.0")
PORT = int(os.getenv("MT5_BRIDGE_PORT", "8765"))
AUTH_TOKEN = os.getenv("MT5_BRIDGE_TOKEN", "")
POLL_INTERVAL_SEC = float(os.getenv("MT5_POLL_SEC", "0.15"))

DEFAULT_SYMBOLS = [
    "BTCUSD", "XAUUSD", "EURUSD", "GBPUSD", "USDJPY",
    "USDCHF", "AUDUSD", "USDCAD", "GBPJPY", "EURGBP"
]


def ensure_symbols(symbols):
    enabled = []
    for s in symbols:
        if mt5.symbol_select(s, True):
            enabled.append(s)
    return enabled


async def handle_client(ws):
    # Optional Bearer token check
    if AUTH_TOKEN:
        auth = ws.request.headers.get("Authorization", "")
        if auth != f"Bearer {AUTH_TOKEN}":
            await ws.close(code=1008, reason="Unauthorized")
            return

    symbols = ensure_symbols(DEFAULT_SYMBOLS)
    last_msc = {}

    async def listener():
        nonlocal symbols
        async for raw in ws:
            try:
                msg = json.loads(raw)
                if msg.get("action") == "subscribe" and isinstance(msg.get("symbols"), list):
                    symbols = ensure_symbols([str(x).upper().replace("/", "") for x in msg["symbols"]])
            except Exception:
                pass

    recv_task = asyncio.create_task(listener())
    try:
        while True:
            batch = []
            for sym in symbols:
                tick = mt5.symbol_info_tick(sym)
                if tick is None:
                    continue
                if last_msc.get(sym) == tick.time_msc:
                    continue
                last_msc[sym] = tick.time_msc
                batch.append({
                    "symbol": sym,
                    "bid": float(tick.bid),
                    "ask": float(tick.ask),
                    "time_msc": int(time.time() * 1000)
                })
            if batch:
                await ws.send(json.dumps({"ticks": batch}))
            await asyncio.sleep(POLL_INTERVAL_SEC)
    except websockets.ConnectionClosed:
        pass
    finally:
        recv_task.cancel()


async def main():
    if not mt5.initialize():
        raise RuntimeError(f"MT5 initialize failed: {mt5.last_error()}")
    print(f"[TenSeat FX Bridge] Connected to MT5 terminal: {mt5.terminal_info().name}")
    print(f"[TenSeat FX Bridge] Streaming read-only ticks on ws://{HOST}:{PORT}")
    async with websockets.serve(handle_client, HOST, PORT, ping_interval=15):
        await asyncio.Future()


if __name__ == "__main__":
    try:
        asyncio.run(main())
    finally:
        mt5.shutdown()

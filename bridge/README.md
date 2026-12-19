# TenSeat FX — MT5 WebSocket Bridge Setup

MetaTrader 5 brokers use a proprietary encrypted TCP protocol rather than public browser/mobile WebSockets. To stream **real MT5 broker ticks** into **TenSeat FX** (Android or Web), run this lightweight read-only bridge next to your logged-in MT5 desktop terminal:

1. Install dependencies (Windows PC or VPS with MT5 open):
   ```bash
   pip install MetaTrader5 websockets
   ```
2. Optional security token:
   ```bash
   set MT5_BRIDGE_TOKEN=your_secret_token
   ```
3. Launch the bridge:
   ```bash
   python mt5_bridge_server.py
   ```
4. Expose securely over `wss://` (recommended for Android / Web) using Cloudflare Tunnel or ngrok, then paste the URL (and optional Bearer token) into **TenSeat FX → Brokers → MT5 Live WebSocket Bridge** and tap **Connect**.

*Note: This bridge is strictly read-only market telemetry. Live order execution remains locked for Google Play Creator Program compliance.*

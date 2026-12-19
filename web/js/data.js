// TenSeat FX — Website Configuration, 10-Seat Desk & 24-Broker Directory
window.TENSEAT_DATA = {
  SEATS: [
    { num: 1, id: 'CHIEF', legacy: 'CHIEF', role: 'Loop & Capital Coordinator', mission: 'Routes every FX, XAU/USD & BTC/USD lead and synchronizes all 10 seats around compounding balance growth.', gate: 'Confirms active session window, clean feed latency, and quorum from Seats 2–6.' },
    { num: 2, id: 'SCOUT', legacy: 'SCOUT', role: 'High-Velocity Entry Finder', mission: 'Catches fresh liquidity sweeps, Asian-range breaks, and BTC/USD breakouts with tight-spread entries.', gate: 'Verifies breakout displacement vs 20-day ATR and rejects dead rollover chop.' },
    { num: 3, id: 'RISK', legacy: 'RISK', role: 'Margin & Max-Risk Engine', mission: 'Audits spread/ATR efficiency, correlation exposure, and free margin down to $10 capital.', gate: 'Instant kill if Spread/ATR > cap, exposure > cap, or 0.01 lot exceeds 65% margin.', veto: true },
    { num: 4, id: 'FLOW', legacy: 'WHALE', role: 'Top-Absorption Detector', mission: 'Separates real bank block flow from stop hunts and flags exhaustion near round-number tops.', gate: 'Checks flow alignment vs rate differential and round-number pools.' },
    { num: 5, id: 'MACRO', legacy: 'SHILL', role: 'Volatility Regime Adapter', mission: 'Filters central-bank shifts (Fed, ECB, BoJ, BoE) & real yields (gold) to adapt risk.', gate: 'Flags conflicting CPI/NFP/FOMC headline risk inside the session.' },
    { num: 6, id: 'SIGNAL', legacy: 'SIGNAL', role: 'Peak-Reversal Scorer', mission: 'Scores tick velocity, ADR exhaustion, and deceleration to protect top profit.', gate: 'Blocks late chasing when >85% of daily ADR is already consumed.' },
    { num: 7, id: 'SNIPER', legacy: 'SNIPER', role: 'MT5 FOK Lot Executor', mission: 'Executes 0.01-step auto-lot FOK entries ONLY when Start Auto is running and approved.', gate: 'Attaches hard SL and margin-safe micro-lot size immediately.' },
    { num: 8, id: 'GUARD', legacy: 'RUG', role: 'Zero-Reversal BE Shield', mission: 'Locks winning trades above breakeven (+spread buffer) at +0.80R or cost-cleared profit so winners stay green.', gate: 'Triggers protective FOK flatten on hard SL breach or spread spike.' },
    { num: 9, id: 'EXIT', legacy: 'EXIT', role: 'Max-Profit FOK Closer', mission: 'Tracks peak profit every tick, harvests 40% at +1.25R, trails smoothly, and closes via FOK into balance.', gate: 'Fires ORDER_FILLING_FOK at top target or trailing lock floor.' },
    { num: 10, id: 'JOURNAL', legacy: 'JOURNAL', role: 'Equity & FOK Payload Auditor', mission: 'Logs every FOK close, JSON payload, balance credit, stop, and veto.', gate: 'Tracks win rate, profit factor, drawdown, and compounding curve.' }
  ],

  BROKERS: [
    { id: 'icmarkets', name: 'IC Markets', hq: 'Sydney', plat: ['MT5', 'MT4', 'cTrader'], eu: 0.1, xau: 0.12, lev: '1:500', reg: 'LD4/NY4', ping: 14, live: ['ICMarketsSC-Live01', 'ICMarketsSC-Live02', 'ICMarketsSC-Live05', 'ICMarketsEU-Live01'], demo: ['ICMarketsSC-Demo', 'ICMarketsEU-Demo'] },
    { id: 'pepperstone', name: 'Pepperstone', hq: 'Melbourne', plat: ['MT5', 'cTrader', 'TradingView'], eu: 0.1, xau: 0.15, lev: '1:500', reg: 'LD4/NY4', ping: 16, live: ['Pepperstone-Live01', 'Pepperstone-Live02', 'Pepperstone-Edge01', 'PepperstoneUK-Live'], demo: ['Pepperstone-Demo', 'PepperstoneUK-Demo'] },
    { id: 'oanda', name: 'OANDA', hq: 'New York', plat: ['REST', 'MT4', 'TradingView'], eu: 0.6, xau: 0.35, lev: '1:50', reg: 'NY4/TY3', ping: 22, live: ['api-fxtrade.oanda.com', 'OANDA-OGM Live-1', 'OANDA-OGM Live-2'], demo: ['api-fxpractice.oanda.com', 'OANDA-OGM Practice-1'] },
    { id: 'exness', name: 'Exness', hq: 'Limassol', plat: ['MT5', 'MT4'], eu: 0.2, xau: 0.16, lev: '1:2000', reg: 'FR2/SG1', ping: 19, live: ['Exness-MT5Real', 'Exness-MT5Real2', 'Exness-MT5Real7', 'Exness-Real11'], demo: ['Exness-MT5Trial', 'Exness-MT5Trial2'] },
    { id: 'xm', name: 'XM Global', hq: 'Limassol', plat: ['MT5', 'MT4'], eu: 0.6, xau: 0.28, lev: '1:1000', reg: 'LD4', ping: 24, live: ['XMGlobal-MT5', 'XMGlobal-MT5 2', 'XMGlobal-MT5 4', 'XMGlobal-Real 32'], demo: ['XMGlobal-Demo', 'XMGlobal-Demo 2'] },
    { id: 'ig', name: 'IG Markets', hq: 'London', plat: ['FIX', 'REST', 'MT4'], eu: 0.6, xau: 0.30, lev: '1:200', reg: 'LD4', ping: 15, live: ['IG-LIVE', 'IG-FIX-PROD', 'IG-UK-MT4-Live'], demo: ['IG-DEMO', 'IG-FIX-UAT'] },
    { id: 'fxcm', name: 'FXCM', hq: 'London', plat: ['FIX', 'REST', 'MT4'], eu: 0.4, xau: 0.29, lev: '1:400', reg: 'LD4/NY4', ping: 21, live: ['FXCM-UKReal01', 'FXCM-EURReal01', 'FXCM-USReal01'], demo: ['FXCM-Demo01', 'FXCM-UKDemo01'] },
    { id: 'saxo', name: 'Saxo Bank', hq: 'Copenhagen', plat: ['REST', 'FIX'], eu: 0.4, xau: 0.22, lev: '1:100', reg: 'LD4/FR2', ping: 17, live: ['gateway.saxobank.com/openapi', 'Saxo-FIX-LD4'], demo: ['gateway.saxobank.com/sim/openapi'] },
    { id: 'ibkr', name: 'Interactive Brokers', hq: 'Greenwich', plat: ['FIX', 'REST'], eu: 0.1, xau: 0.15, lev: '1:50', reg: 'NY4/CH', ping: 18, live: ['ndcdyn.interactivebrokers.com', 'IBKR-FIX-NY', 'IBKR-TWS-Live'], demo: ['IBKR-TWS-Paper', 'IBKR-CPAPI-Sim'] },
    { id: 'dukascopy', name: 'Dukascopy', hq: 'Geneva', plat: ['FIX', 'JForex'], eu: 0.2, xau: 0.20, lev: '1:200', reg: 'CH/LD4', ping: 13, live: ['Dukascopy-JForex-Live', 'Dukascopy-FIX-LD4', 'Dukascopy-SWFX'], demo: ['Dukascopy-JForex-Demo', 'Dukascopy-FIX-Demo'] },
    { id: 'swissquote', name: 'Swissquote', hq: 'Gland', plat: ['MT5', 'MT4', 'FIX'], eu: 0.6, xau: 0.26, lev: '1:100', reg: 'CH/LD4', ping: 15, live: ['Swissquote-Live', 'Swissquote-MT5-Live', 'Swissquote-FIX-LD4'], demo: ['Swissquote-Demo', 'Swissquote-MT5-Demo'] },
    { id: 'cmc', name: 'CMC Markets', hq: 'London', plat: ['NextGen', 'MT4'], eu: 0.3, xau: 0.25, lev: '1:500', reg: 'LD4', ping: 20, live: ['CMC-Live-UK', 'CMC-Live-AU', 'CMC-MT4-Live'], demo: ['CMC-Demo-UK', 'CMC-MT4-Demo'] },
    { id: 'forexcom', name: 'FOREX.com', hq: 'Bedminster', plat: ['MT5', 'MT4', 'REST'], eu: 0.5, xau: 0.32, lev: '1:50', reg: 'NY4/LD4', ping: 25, live: ['FOREX.com-Live', 'FOREX.com-Live 2', 'FOREX.comCA-Live'], demo: ['FOREX.com-Demo', 'FOREX.com-Demo 2'] },
    { id: 'fpmarkets', name: 'FP Markets', hq: 'Sydney', plat: ['MT5', 'MT4', 'cTrader'], eu: 0.1, xau: 0.14, lev: '1:500', reg: 'NY4/LD4', ping: 16, live: ['FPMarketsLLC-Live', 'FPMarketsLLC-Live2', 'FPMarketsEU-Live'], demo: ['FPMarketsLLC-Demo', 'FPMarketsEU-Demo'] },
    { id: 'tickmill', name: 'Tickmill', hq: 'London', plat: ['MT5', 'MT4'], eu: 0.1, xau: 0.13, lev: '1:500', reg: 'LD4', ping: 14, live: ['Tickmill-Live01', 'Tickmill-Live02', 'TickmillUK-Live03'], demo: ['Tickmill-Demo', 'TickmillUK-Demo'] },
    { id: 'eightcap', name: 'Eightcap', hq: 'Melbourne', plat: ['MT5', 'MT4', 'TradingView'], eu: 0.2, xau: 0.18, lev: '1:500', reg: 'LD4/NY4', ping: 21, live: ['Eightcap-Real', 'Eightcap-Real2', 'EightcapEU-Live'], demo: ['Eightcap-Demo', 'EightcapEU-Demo'] },
    { id: 'admirals', name: 'Admirals', hq: 'Tallinn', plat: ['MT5', 'MT4'], eu: 0.2, xau: 0.21, lev: '1:500', reg: 'LD4/FR2', ping: 23, live: ['AdmiralsGroup-Live', 'Admirals-Live-MT5', 'AdmiralsCY-Live'], demo: ['AdmiralsGroup-Demo', 'Admirals-Demo-MT5'] },
    { id: 'vantage', name: 'Vantage Markets', hq: 'Sydney', plat: ['MT5', 'MT4'], eu: 0.1, xau: 0.15, lev: '1:500', reg: 'NY4/TY3', ping: 19, live: ['VantageInternational-Live 1', 'VantageInternational-Live 2', 'Vantage-Live 5'], demo: ['VantageInternational-Demo'] },
    { id: 'axi', name: 'Axi', hq: 'Sydney', plat: ['MT4', 'MT5'], eu: 0.1, xau: 0.16, lev: '1:500', reg: 'NY4/LD4', ping: 20, live: ['Axi-US03-Live', 'Axi-US06-Live', 'Axi-UK-Live'], demo: ['Axi-US03-Demo', 'Axi-UK-Demo'] },
    { id: 'roboforex', name: 'RoboForex', hq: 'Belize', plat: ['MT5', 'MT4'], eu: 0.2, xau: 0.22, lev: '1:2000', reg: 'LD4/FR2', ping: 26, live: ['RoboForex-Pro', 'RoboForex-ECN', 'RoboForex-Prime'], demo: ['RoboForex-Demo', 'RoboForex-DemoPro'] },
    { id: 'avatrade', name: 'AvaTrade', hq: 'Dublin', plat: ['MT5', 'MT4'], eu: 0.9, xau: 0.34, lev: '1:400', reg: 'LD4', ping: 27, live: ['Ava-Real 1-MT5', 'Ava-Real 2', 'Ava-Real 3'], demo: ['Ava-Demo 1-MT5'] },
    { id: 'darwinex', name: 'Darwinex', hq: 'London', plat: ['MT5', 'MT4', 'FIX'], eu: 0.2, xau: 0.19, lev: '1:200', reg: 'LD4', ping: 13, live: ['Darwinex-Live', 'Darwinex-Live-2', 'Darwinex-FIX'], demo: ['Darwinex-Demo'] },
    { id: 'ftmo', name: 'FTMO', hq: 'Prague', plat: ['MT5', 'cTrader'], eu: 0.2, xau: 0.18, lev: '1:100', reg: 'LD4/FR2', ping: 15, live: ['FTMO-Server', 'FTMO-Server2', 'FTMO-Server3'], demo: ['FTMO-Demo', 'FTMO-Demo2'] },
    { id: 'tradenation', name: 'Trade Nation', hq: 'London', plat: ['MT4'], eu: 0.6, xau: 0.28, lev: '1:200', reg: 'LD4', ping: 22, live: ['TradeNation-Live', 'TradeNation-MT4-Live'], demo: ['TradeNation-Demo'] }
  ],

  STORAGE_KEY: 'tenseat_fx_website_v3',
  MAX_JOURNAL: 250,
  MAX_EQUITY_POINTS: 90,
  SITE_URL: 'https://ais-pre-wnnac3twtfrrvnptkgu7gg-1001999921416.europe-west2.run.app',

  DEFAULT_RULES: {
    balance: 100000, startBalance: 100000, leverage: 500,
    riskVeto: true, maxSpreadAtr: 12, maxExposure: 22, maxSpreadPips: 2.5,
    riskPct: 1.5, maxStopPips: 28, targetR: 2.0, trailPct: 14,
    peakLock: true, fokFullAtTop: true,
    brokerId: 'icmarkets', server: 'ICMarketsSC-Demo', mode: 'PAPER',
    aiIqMode: 'HIGH_IQ', mt5WsUrl: ''
  },

  DEFAULT_STATS: { wins: 0, losses: 0, grossWin: 0, grossLoss: 0, vetoed: 0, filled: 0, realized: 0 },

  ROUTES: {
    floor: { path: '#/floor', title: 'Overview — TenSeat FX Website' },
    desk: { path: '#/positions', title: 'Positions & Markets — TenSeat FX' },
    brokers: { path: '#/brokers', title: 'Brokers & MT5 Bridge — TenSeat FX' },
    rules: { path: '#/rules', title: 'Risk Engine Rules — TenSeat FX' },
    journal: { path: '#/journal', title: 'Audit Journal — TenSeat FX' }
  }
};

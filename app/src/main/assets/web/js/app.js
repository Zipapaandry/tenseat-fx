// TenSeat FX — Website Controller, Hash Router, Execution Engine & MT5 WebSocket Feed
(function () {
  const { SEATS, BROKERS, STORAGE_KEY, MAX_JOURNAL, MAX_EQUITY_POINTS, SITE_URL, DEFAULT_RULES, DEFAULT_STATS, ROUTES } = window.TENSEAT_DATA;
  const E = window.TENSEAT_ENGINE;

  const symbolLossStreak = {};
  const symbolCooldownUntil = {};
  const symbolRegime = {};
  const wsLastTs = {};

  let state = loadState();
  let quotes = [];
  let selectedSymbol = 'BTC/USD';
  let selectedDir = 'LONG';
  let autoDir = true;
  let journalFilter = 'ALL';
  let brokerPlatFilter = 'ALL';
  let showDemoServers = state.rules.mode === 'PAPER';
  let brokerQuery = '';
  let liveTicks = true;
  let latestAudit = null;
  let mt5Socket = null;
  let wsState = { status: 'DISCONNECTED', latencyMs: 0, ticks: 0, lastSymbol: '', msg: 'Run bridge/mt5_bridge_server.py beside MT5 terminal' };
  let autoTimer = null;
  let autoCursor = 0;
  let autoState = { running: false, cycle: 0, pass: 0, veto: 0, text: 'Stopped — press Start Auto to run the 10-seat engine' };
  let activeTab = resolveRouteFromHash();
  let brokersDirty = true;
  let journalDirty = true;
  let renderQueued = false;
  let perfTicksInWindow = 0;
  let perfTps = 0;
  let perfTpsWindowStart = performance.now();
  let perfLastRenderMs = 0;
  let lastEqRecordTs = 0;

  function freshStats() { return { ...DEFAULT_STATS }; }

  function resolveRouteFromHash() {
    const h = (location.hash || '').toLowerCase();
    if (h.startsWith('#/positions') || h.startsWith('#/desk')) return 'desk';
    if (h.startsWith('#/brokers')) return 'brokers';
    if (h.startsWith('#/rules')) return 'rules';
    if (h.startsWith('#/journal')) return 'journal';
    return 'floor';
  }

  function recordJournal(entry) {
    state.journal.unshift(entry);
    if (state.journal.length > MAX_JOURNAL) state.journal.length = MAX_JOURNAL;
    journalDirty = true;
  }

  function recordEquityPoint(force = false) {
    const now = Date.now();
    if (!force && now - lastEqRecordTs < 4000) return;
    lastEqRecordTs = now;
    const unreal = state.positions.reduce((s, p) => s + E.posPnl(p).unreal, 0);
    const eq = Math.max(0, state.rules.balance + unreal);
    if (!Array.isArray(state.equityHistory) || !state.equityHistory.length) {
      state.equityHistory = [state.rules.startBalance || state.rules.balance];
    }
    state.equityHistory.push(Number(eq.toFixed(2)));
    if (state.equityHistory.length > MAX_EQUITY_POINTS) {
      state.equityHistory.splice(0, state.equityHistory.length - MAX_EQUITY_POINTS);
    }
    if (eq > (state.peakEquity || eq)) state.peakEquity = eq;
    const peak = Math.max(state.peakEquity || eq, state.rules.startBalance || eq, 1);
    const dd = ((peak - eq) / peak) * 100;
    if (dd > (state.maxDdPct || 0)) state.maxDdPct = Number(dd.toFixed(2));
  }

  function recordClosedTrade(pnl) {
    const s = state.stats;
    if (pnl > 0) { s.wins++; s.grossWin += pnl; }
    else { s.losses++; s.grossLoss += Math.abs(pnl); }
    s.realized += pnl;
  }

  function loadState() {
    try {
      const raw = localStorage.getItem(STORAGE_KEY) || localStorage.getItem('tenseat_fx_desktop_v2');
      if (raw) {
        const p = JSON.parse(raw);
        const rules = { ...DEFAULT_RULES, ...(p.rules || {}) };
        const journal = Array.isArray(p.journal) ? p.journal.slice(0, MAX_JOURNAL) : [];
        let stats = p.stats ? { ...DEFAULT_STATS, ...p.stats } : null;
        if (!stats) {
          stats = freshStats();
          for (const j of journal) {
            if (j.type === 'VETOED') stats.vetoed++;
            if (j.type === 'FILLED' || j.type === 'TICKET') stats.filled++;
            if ((j.type === 'SCALED' || j.type === 'STOPPED') && typeof j.pnl === 'number') {
              if (j.pnl > 0) { stats.wins++; stats.grossWin += j.pnl; }
              else { stats.losses++; stats.grossLoss += Math.abs(j.pnl); }
              stats.realized += j.pnl;
            }
          }
        }
        const equityHistory = Array.isArray(p.equityHistory) && p.equityHistory.length
          ? p.equityHistory.slice(-MAX_EQUITY_POINTS)
          : [rules.startBalance || rules.balance];
        const peakEquity = Math.max(p.peakEquity || rules.balance, rules.startBalance || rules.balance, ...equityHistory);
        return { rules, positions: p.positions || [], journal, stats, equityHistory, peakEquity, maxDdPct: p.maxDdPct || 0 };
      }
    } catch (_) {}
    return { rules: { ...DEFAULT_RULES }, positions: [], journal: [], stats: freshStats(), equityHistory: [DEFAULT_RULES.balance], peakEquity: DEFAULT_RULES.balance, maxDdPct: 0 };
  }

  function saveState() {
    try {
      if (state.journal.length > MAX_JOURNAL) state.journal.length = MAX_JOURNAL;
      localStorage.setItem(STORAGE_KEY, JSON.stringify(state));
    } catch (_) {
      try {
        state.journal.length = Math.min(state.journal.length, 60);
        localStorage.setItem(STORAGE_KEY, JSON.stringify(state));
      } catch (_) {}
    }
  }

  function scheduleRender() {
    if (renderQueued) return;
    renderQueued = true;
    requestAnimationFrame(() => { renderQueued = false; renderAll(); });
  }

  function getBroker() { return BROKERS.find(b => b.id === state.rules.brokerId) || BROKERS[0]; }
  function totalServers() { return BROKERS.reduce((s, b) => s + b.live.length + b.demo.length, 0); }

  function showToast(msg) {
    const el = document.getElementById('toast');
    if (!el) return;
    el.textContent = msg; el.classList.remove('hidden');
    clearTimeout(showToast._t);
    showToast._t = setTimeout(() => el.classList.add('hidden'), 3200);
  }

  function copySiteUrl() {
    const url = location.protocol.startsWith('http') ? location.href.split('#')[0] : SITE_URL;
    if (navigator.clipboard?.writeText) {
      navigator.clipboard.writeText(url).then(() => showToast('Website URL copied.')).catch(() => showToast(url));
    } else showToast(url);
  }

  async function fetchQuotes() {
    const fallback = { EUR: 0.9225, GBP: 0.7885, JPY: 153.4, CHF: 0.8842, AUD: 1.531, CAD: 1.3945 };
    let rates = fallback, fxLive = false, goldSpot = 2648.50, goldLive = false, btcSpot = 94250.00, btcLive = false;
    await Promise.all([
      fetch('https://api.frankfurter.dev/v1/latest?base=USD&symbols=EUR,GBP,JPY,CHF,AUD,CAD')
        .then(r => r.json()).then(d => { if (d?.rates) { rates = d.rates; fxLive = true; } }).catch(() => {}),
      fetch('https://api.gold-api.com/price/XAU')
        .then(r => r.json()).then(d => { if (d?.price > 500) { goldSpot = d.price; goldLive = true; } }).catch(() => {}),
      fetch('https://api.gold-api.com/price/BTC')
        .then(r => r.json())
        .then(d => { if (d?.price > 1000) { btcSpot = Number(d.price); btcLive = true; } else throw new Error('bad btc'); })
        .catch(() => fetch('https://api.coinbase.com/v2/prices/BTC-USD/spot')
          .then(r => r.json())
          .then(d => { const v = Number(d?.data?.amount); if (v > 1000) { btcSpot = v; btcLive = true; } }).catch(() => {}))
    ]);

    const make = (symbol, base, quote, mid, spread, atr, adr, anchored) => {
      const pip = base === 'BTC' ? 10.0 : (base === 'XAU' ? 0.10 : (quote === 'JPY' ? 0.01 : 0.0001));
      const dec = (base === 'BTC' || base === 'XAU') ? 2 : (quote === 'JPY' ? 3 : 5);
      const driftScale = base === 'BTC' ? 1.1 : (base === 'XAU' ? 0.85 : 0.4);
      const history = Array.from({ length: 24 }, (_, i) => mid + (i - 12) * driftScale * pip + (Math.random() - 0.5) * 3.6 * pip);
      history[23] = mid;
      return { symbol, base, quote, mid, open: history[0], bid: mid - spread * pip / 2, ask: mid + spread * pip / 2, spread, atr, adr, pip, dec, history, anchored };
    };

    quotes = [
      make('BTC/USD', 'BTC', 'USD', btcSpot, 1.8, 280, 52, btcLive),
      make('XAU/USD', 'XAU', 'USD', goldSpot, 1.8, 285, 58, goldLive),
      make('EUR/USD', 'EUR', 'USD', 1 / rates.EUR, 0.8, 72, 44, fxLive),
      make('GBP/USD', 'GBP', 'USD', 1 / rates.GBP, 1.1, 95, 56, fxLive),
      make('USD/JPY', 'USD', 'JPY', rates.JPY, 1.2, 118, 62, fxLive),
      make('USD/CHF', 'USD', 'CHF', rates.CHF, 1.3, 64, 38, fxLive),
      make('AUD/USD', 'AUD', 'USD', 1 / rates.AUD, 1.4, 58, 51, fxLive),
      make('USD/CAD', 'USD', 'CAD', rates.CAD, 1.6, 69, 48, fxLive),
      make('GBP/JPY', 'GBP', 'JPY', rates.JPY / rates.GBP, 2.4, 152, 74, fxLive),
      make('EUR/GBP', 'EUR', 'GBP', rates.GBP / rates.EUR, 1.9, 36, 66, fxLive)
    ];

    const feedBadge = document.getElementById('feedBadge');
    const feedLabel = document.getElementById('feedSourceLabel');
    if (feedBadge) {
      feedBadge.textContent = (fxLive || goldLive || btcLive) ? 'LIVE ANCHOR' : 'SIM ANCHOR';
      feedBadge.className = `pill ${(fxLive || goldLive || btcLive) ? 'emerald' : 'amber'}`;
    }
    if (feedLabel) {
      feedLabel.textContent = `FX: ${fxLive ? 'ECB' : 'Fallback'} · XAU: ${goldLive ? 'Live' : 'Fallback'} · BTC: ${btcLive ? 'Live' : 'Fallback'} · Micro-Ticks`;
    }
    renderAll();
  }

  function estimateExposurePct(pair) {
    const corr = state.positions.filter(p => p.base === pair.base || p.quote === pair.base || p.base === pair.quote || p.quote === pair.quote).length;
    return Math.min(48, Math.max(3, corr * 6.5 + 5 + state.rules.riskPct * 2.2));
  }

  function runAudit(symbolOverride, forceAutoDir = false) {
    if (symbolOverride) selectedSymbol = symbolOverride;
    const q = quotes.find(x => x.symbol === selectedSymbol);
    if (!q) return;

    const r = state.rules, expPct = estimateExposurePct(q), satr = E.spreadAtrPct(q);
    const isGold = q.base === 'XAU', isBtc = q.base === 'BTC', isWide = isGold || isBtc;
    const tech = E.evaluateTechnicalConfluence(q);
    const decidedDir = (autoDir || forceAutoDir) ? tech.dir : selectedDir;
    selectedDir = decidedDir;
    const counterTrend = (decidedDir === 'LONG' && tech.dir === 'SHORT') || (decidedDir === 'SHORT' && tech.dir === 'LONG');

    const stopPips = isWide ? Math.max(38, Math.min(Math.round(r.maxStopPips * 3.2), Math.round(q.atr * 0.25)))
      : Math.min(r.maxStopPips, Math.max(14, Math.round(q.atr * 0.24)));
    const spreadToStopPct = stopPips > 0 ? (q.spread / stopPips) * 100 : 100;
    const now = Date.now();
    const inCooldown = (symbolCooldownUntil[q.symbol] || 0) > now;

    const breaches = [];
    if (r.riskVeto) {
      if (inCooldown) breaches.push(`${q.symbol} loss-streak cooldown (${Math.ceil((symbolCooldownUntil[q.symbol] - now) / 1000)}s left)`);
      if (satr > r.maxSpreadAtr) breaches.push(`Spread/ATR ${satr.toFixed(1)}% > ${r.maxSpreadAtr}%`);
      if (spreadToStopPct > 14.0) breaches.push(`Spread ${q.spread.toFixed(1)}p eats ${spreadToStopPct.toFixed(0)}% of SL`);
      if (expPct > r.maxExposure) breaches.push(`${q.base}/${q.quote} exp ${expPct.toFixed(1)}% > ${r.maxExposure}%`);
      if (q.spread > r.maxSpreadPips) breaches.push(`Spread ${q.spread.toFixed(1)}p > ${r.maxSpreadPips.toFixed(1)}p`);
    }

    const adrKill = q.adr > 84;
    const rsiKill = (decidedDir === 'LONG' && tech.overExtendedBuy) || (decidedDir === 'SHORT' && tech.overExtendedSell);
    const chopKill = tech.choppy && !isBtc;
    const flowKill = tech.flowScore < 56 || counterTrend;
    let killedBy = breaches.length ? 'RISK'
      : (adrKill || rsiKill || chopKill) ? 'SIGNAL'
      : flowKill ? 'FLOW' : null;

    const targetPips = Number((stopPips * Math.max(1.8, r.targetR)).toFixed(1));
    const entry = decidedDir === 'LONG' ? q.ask : q.bid;
    const sl = decidedDir === 'LONG' ? entry - stopPips * q.pip : entry + stopPips * q.pip;
    const tp1 = decidedDir === 'LONG' ? entry + targetPips * q.pip : entry - targetPips * q.pip;
    const pipVal = q.quote === 'JPY' ? 6.75 : 10;
    const notional = isBtc ? entry * 1 : (isGold ? entry * 100 : (q.base === 'USD' ? 100000 : entry * 100000));
    const lev = r.leverage || 500;
    const maxUsableMargin = r.balance * 0.65;
    const marginPerMicro = (notional * 0.01) / lev;
    const marginOk = marginPerMicro <= maxUsableMargin;
    const rawRiskLots = (r.balance * (r.riskPct / 100)) / Math.max(0.01, stopPips * pipVal);
    const maxMarginLots = (maxUsableMargin * lev) / Math.max(1, notional);
    const floored = Math.floor(Math.min(rawRiskLots, maxMarginLots, 50) * 100) / 100;
    const lots = marginOk ? (floored >= 0.01 ? floored : 0.01) : 0;
    const riskUsd = lots * stopPips * pipVal;
    if (r.riskVeto && !marginOk) {
      breaches.push(`0.01 lot needs $${marginPerMicro.toFixed(2)} margin (>65% of $${r.balance.toFixed(2)})`);
      killedBy = 'RISK';
    }
    const approvedFinal = !killedBy && marginOk;
    const dirLabel = decidedDir === 'LONG' ? 'BUY' : 'SELL';

    const sigReason = adrKill ? `Blocked late chase (${q.adr.toFixed(0)}% ADR used).`
      : rsiKill ? `RSI ${tech.rsiVal.toFixed(0)} overextended for ${dirLabel}.`
      : chopKill ? `Choppy tape (ER ${tech.er.toFixed(2)} < 0.22) — skipped.`
      : `EMA5/13 aligned ${dirLabel} · RSI ${tech.rsiVal.toFixed(0)} · ER ${tech.er.toFixed(2)}.`;

    const flowReason = counterTrend ? `Blocked counter-trend ${dirLabel} vs EMA trend.`
      : tech.flowScore < 56 ? `Weak flow conviction (${tech.flowScore}) — standing aside.`
      : isBtc ? `Crypto trend flow aligned (ER ${tech.er.toFixed(2)}).`
      : isGold ? `Bullion trend flow aligned (RSI ${tech.rsiVal.toFixed(0)}).`
      : `Institutional EMA flow aligned.`;

    const votes = SEATS.map(s => {
      if (s.id === 'RISK') return breaches.length ? { seat: s.id, status: 'VETO', score: 0, reason: `HARD VETO: ${breaches[0]}` }
        : { seat: s.id, status: 'PASS', score: 93, reason: `Spd/SL ${spreadToStopPct.toFixed(0)}% · exp ${expPct.toFixed(1)}% cleared.` };
      if (s.id === 'SIGNAL') return (adrKill || rsiKill || chopKill) ? { seat: s.id, status: 'VETO', score: Math.min(45, tech.signalScore), reason: sigReason }
        : { seat: s.id, status: 'PASS', score: tech.signalScore, reason: sigReason };
      if (s.id === 'FLOW') return flowKill ? { seat: s.id, status: 'VETO', score: Math.min(50, tech.flowScore), reason: flowReason }
        : { seat: s.id, status: 'PASS', score: tech.flowScore, reason: flowReason };
      if (s.id === 'MACRO') return { seat: s.id, status: tech.macroScore < 62 ? 'WARN' : 'PASS', score: tech.macroScore, reason: `ADR ${q.adr.toFixed(0)}% room checked for ${q.symbol}.` };
      if (s.id === 'SNIPER') return approvedFinal ? { seat: s.id, status: 'ACTIVE', score: 94, reason: `FOK ${dirLabel} ${lots.toFixed(2)}L · R:R 1:${Math.max(1.8, r.targetR).toFixed(1)}` }
        : { seat: s.id, status: 'STANDBY', score: 0, reason: 'Locked until confluence passes.' };
      if (s.id === 'GUARD') return { seat: s.id, status: 'ACTIVE', score: 90, reason: `BE+spread shield armed @ +0.8R.` };
      if (s.id === 'EXIT') return { seat: s.id, status: 'ACTIVE', score: 92, reason: `40% bank @ +1.25R · FOK TP +${Math.max(1.8, r.targetR).toFixed(1)}R.` };
      if (s.id === 'JOURNAL') return { seat: s.id, status: 'ACTIVE', score: 95, reason: approvedFinal ? 'Tracking WinRate & PF.' : 'Veto archived.' };
      return { seat: s.id, status: 'PASS', score: Math.min(95, Math.round((tech.signalScore + tech.flowScore) / 2)), reason: `${q.symbol} ${dirLabel} confluence verified.` };
    });

    const avgConf = Math.round((tech.flowScore + tech.macroScore + tech.signalScore) / 3);
    latestAudit = { pair: q.symbol, base: q.base, quote: q.quote, dir: decidedDir, dec: q.dec, pip: q.pip, approved: approvedFinal, killedBy, entry, sl, tp1, stopPips, targetPips, lots, riskUsd, confidence: approvedFinal ? avgConf : Math.min(28, avgConf), headline: approvedFinal ? `High-confluence ${dirLabel} ${q.symbol} (${lots.toFixed(2)}L · RSI ${tech.rsiVal.toFixed(0)})` : `KILLED ${dirLabel} BY ${killedBy} — ${breaches[0] || votes.find(v => v.seat === killedBy)?.reason}`, votes };

    if (!approvedFinal) {
      state.stats.vetoed++;
      recordJournal({ id: Date.now(), pair: q.symbol, dir: dirLabel, type: 'VETOED', actor: killedBy, headline: latestAudit.headline, rationale: breaches[0] || votes.find(v => v.seat === killedBy)?.reason || '', pnl: null, ts: Date.now() });
      saveState(); showToast(`VETOED ${dirLabel} by ${killedBy}`);
    } else if (!forceAutoDir) {
      showToast(`Confluence ${dirLabel} ${q.symbol} (${lots.toFixed(2)}L · 1:${Math.max(1.8, r.targetR).toFixed(1)} R:R)`);
    }
    if (!forceAutoDir) renderAll();
  }

  function executeAction(fromAuto = false) {
    if (!latestAudit?.approved) return null;
    const a = latestAudit, b = getBroker();
    const dirLabel = a.dir === 'LONG' ? 'BUY' : 'SELL';
    if (state.rules.mode === 'REAL') {
      const ticket = `${b.name} | ${state.rules.server} | ${a.pair} ${dirLabel} ${a.lots}L @ ${a.entry.toFixed(a.dec)} | SL ${a.sl.toFixed(a.dec)} (${a.stopPips}p) | TP1 ${a.tp1.toFixed(a.dec)} (+${a.targetPips}p)`;
      navigator.clipboard?.writeText(ticket).catch(() => {});
      state.stats.filled++;
      recordJournal({ id: Date.now(), pair: a.pair, dir: dirLabel, type: 'TICKET', actor: 'SNIPER', headline: `Staged ticket for ${b.name} (${state.rules.server})`, rationale: ticket, pnl: null, ts: Date.now() });
      saveState();
      if (!fromAuto) { renderAll(); showToast('Real-feed ticket copied! Live execution remains locked.'); }
      return a;
    }
    state.positions.unshift({ id: Date.now() + Math.floor(Math.random() * 1000), pair: a.pair, base: a.base, quote: a.quote, dir: a.dir, dec: a.dec, pip: a.pip, entry: a.entry, current: a.entry, lots: a.lots, remaining: a.lots, sl: a.sl, tp1: a.tp1, peak: a.entry, peakPnl: 0, profitLocked: false, realized: 0, riskUsd: a.riskUsd, scaled: false, trailing: false, alert: null });
    state.stats.filled++;
    recordJournal({ id: Date.now() + 1, pair: a.pair, dir: dirLabel, type: 'FILLED', actor: 'SNIPER', headline: `Paper fill locked @ ${b.name}`, rationale: `${a.lots}L @ ${a.entry.toFixed(a.dec)} | SL ${a.stopPips}p | TP1 +${a.targetPips}p`, pnl: 0, ts: Date.now() });
    recordEquityPoint(true);
    latestAudit = null; saveState();
    if (!fromAuto) {
      navigateTo('desk');
      showToast(`SNIPER filled ${a.pair} (paper) with hard SL locked.`);
    }
    return a;
  }

  function evaluatePositions() {
    if (!state.positions.length) return;
    const r = state.rules, keep = [];
    let dirty = false;
    for (const p of state.positions) {
      const q = quotes.find(x => x.symbol === p.pair);
      if (!q) { keep.push(p); continue; }
      p.current = p.dir === 'LONG' ? q.bid : q.ask;
      p.alert = q.spread >= r.maxSpreadPips * 1.35 ? `Spread spike ${q.spread.toFixed(1)}p` : null;
      const mNow = E.posPnl(p);
      p.peakPnl = Math.max(p.peakPnl || 0, mNow.unreal);
      if ((p.dir === 'LONG' && p.current > p.peak) || (p.dir === 'SHORT' && p.current < p.peak)) p.peak = p.current;

      const currentR = p.riskUsd > 0 ? mNow.unreal / p.riskUsd : 0;
      const peakMove = (p.peak - p.entry) * (p.dir === 'LONG' ? 1 : -1);

      if (r.peakLock && !p.profitLocked && (currentR >= 0.80 || mNow.pips >= Math.max(6.0, q.spread * 3.0))) {
        const costClearedBuf = Math.max(1.5, q.spread * 1.2) * p.pip;
        p.sl = p.dir === 'LONG' ? Math.max(p.sl, p.entry + costClearedBuf) : Math.min(p.sl, p.entry - costClearedBuf);
        p.profitLocked = true; dirty = true;
        showToast(`GUARD locked ${p.pair} green (BE+cost cleared)`);
      }

      if (!p.scaled && currentR >= 1.25 && p.remaining >= 0.02) {
        const bankLots = Math.max(0.01, Math.floor(p.remaining * 0.4 * 100) / 100);
        const pipVal = p.quote === 'JPY' ? 6.75 : 10;
        const bankedUsd = mNow.pips * pipVal * bankLots;
        if (bankedUsd > 0) {
          p.remaining = Number((p.remaining - bankLots).toFixed(2));
          p.realized = (p.realized || 0) + bankedUsd;
          p.scaled = true; p.trailing = true;
          state.rules.balance = Math.max(1, state.rules.balance + bankedUsd);
          const lockFloor = peakMove * 0.45;
          p.sl = p.dir === 'LONG' ? Math.max(p.sl, p.entry + lockFloor) : Math.min(p.sl, p.entry - lockFloor);
          recordClosedTrade(bankedUsd);
          recordJournal({ id: Date.now() + Math.random(), pair: p.pair, dir: p.dir === 'LONG' ? 'BUY' : 'SELL', type: 'SCALED', actor: 'EXIT', headline: `Harvested 40% (+$${bankedUsd.toFixed(2)}) @ +1.25R`, rationale: `ORDER_FILLING_FOK ${bankLots.toFixed(2)}L | ${p.remaining.toFixed(2)}L runner trailing`, pnl: bankedUsd, ts: Date.now() });
          dirty = true;
          showToast(`HARVESTED ${p.pair} 40% (+$${bankedUsd.toFixed(2)})`);
        }
      } else if (p.profitLocked && !p.trailing && currentR >= 1.05) {
        p.trailing = true; dirty = true;
      }

      if (p.trailing && peakMove > q.spread * 2.5 * p.pip) {
        const trailPct = Math.max(0.10, (r.trailPct || 14) / 100);
        const dist = Math.max(q.spread * 1.6 * p.pip, peakMove * trailPct);
        const nextSl = p.dir === 'LONG' ? Math.max(p.sl, p.peak - dist) : Math.min(p.sl, p.peak + dist);
        if (Math.abs(nextSl - p.sl) > p.pip * 0.25) { p.sl = nextSl; dirty = true; }
      }

      const tpHit = (p.dir === 'LONG' && p.current >= p.tp1) || (p.dir === 'SHORT' && p.current <= p.tp1);
      if (tpHit && r.fokFullAtTop !== false) {
        const m = E.posPnl(p);
        const incremental = p.scaled ? m.unreal : m.total;
        state.rules.balance = Math.max(1, state.rules.balance + m.unreal);
        symbolLossStreak[p.pair] = 0;
        recordClosedTrade(incremental);
        recordJournal({ id: Date.now() + Math.random(), pair: p.pair, dir: p.dir === 'LONG' ? 'BUY' : 'SELL', type: 'SCALED', actor: 'EXIT', headline: `FOK Top-Profit Close (+$${m.total.toFixed(2)})`, rationale: `ORDER_FILLING_FOK ${p.remaining.toFixed(2)}L @ ${p.current.toFixed(p.dec)} | bal $${state.rules.balance.toFixed(2)}`, pnl: incremental, ts: Date.now() });
        dirty = true;
        showToast(`FOK MAX TOP ${p.pair} (+$${m.total.toFixed(2)})`);
        continue;
      }

      if ((p.dir === 'LONG' && p.current <= p.sl) || (p.dir === 'SHORT' && p.current >= p.sl)) {
        const m = E.posPnl(p);
        const incremental = p.scaled ? m.unreal : m.total;
        const isWin = incremental > 0;
        if (isWin || m.total > 0) symbolLossStreak[p.pair] = 0;
        else {
          const streak = (symbolLossStreak[p.pair] || 0) + 1;
          symbolLossStreak[p.pair] = streak;
          if (streak >= 2) symbolCooldownUntil[p.pair] = Date.now() + 90_000;
        }
        state.rules.balance = Math.max(1, state.rules.balance + m.unreal);
        recordClosedTrade(incremental);
        recordJournal({ id: Date.now() + Math.random(), pair: p.pair, dir: p.dir === 'LONG' ? 'BUY' : 'SELL', type: isWin ? 'SCALED' : 'STOPPED', actor: isWin ? 'EXIT' : 'GUARD', headline: isWin ? `FOK Profit-Lock (+$${incremental.toFixed(2)})` : `FOK Hard SL (-$${Math.abs(incremental).toFixed(2)})`, rationale: `ORDER_FILLING_FOK @ ${p.current.toFixed(p.dec)} | bal $${state.rules.balance.toFixed(2)}`, pnl: incremental, ts: Date.now() });
        dirty = true;
        showToast(`FOK ${p.pair} (${incremental >= 0 ? '+' : '-'}$${Math.abs(incremental).toFixed(2)})`);
        continue;
      }
      keep.push(p);
    }
    state.positions = keep;
    recordEquityPoint(dirty);
    if (dirty) saveState();
  }

  function stressTest(id, fav) {
    const p = state.positions.find(x => x.id === id), q = p && quotes.find(x => x.symbol === p.pair);
    if (!p || !q) return;
    const dist = Math.max(p.pip * 12, Math.abs(p.entry - p.sl));
    const target = p.dir === 'LONG' ? p.entry + (fav ? dist * (state.rules.targetR + 0.35) : -dist * 1.15) : p.entry - (fav ? dist * (state.rules.targetR + 0.35) : -dist * 1.15);
    q.mid = target; q.bid = target - p.pip * 0.5; q.ask = target + p.pip * 0.5; q.spread = fav ? 1.1 : 3.8;
    evaluatePositions(); renderAll();
  }

  function closeManual(id) {
    const i = state.positions.findIndex(x => x.id === id);
    if (i < 0) return;
    const p = state.positions.splice(i, 1)[0], m = E.posPnl(p);
    const incremental = p.scaled ? m.unreal : m.total;
    state.rules.balance = Math.max(1, state.rules.balance + m.unreal);
    recordClosedTrade(incremental);
    recordJournal({ id: Date.now(), pair: p.pair, dir: p.dir === 'LONG' ? 'BUY' : 'SELL', type: incremental >= 0 ? 'SCALED' : 'STOPPED', actor: 'EXIT', headline: `FOK close ${p.pair} (${incremental >= 0 ? '+' : '-'}$${Math.abs(incremental).toFixed(2)})`, rationale: `ORDER_FILLING_FOK ${p.remaining.toFixed(2)}L @ ${p.current.toFixed(p.dec)} | bal $${state.rules.balance.toFixed(2)}`, pnl: incremental, ts: Date.now() });
    recordEquityPoint(true);
    saveState(); renderAll();
    showToast(`FOK closed ${p.pair} (${incremental >= 0 ? '+' : '-'}$${Math.abs(incremental).toFixed(2)})`);
  }

  function closeAllPositions() {
    if (!state.positions.length) { showToast('No open positions to close.'); return; }
    const closing = state.positions.splice(0, state.positions.length);
    let net = 0;
    for (const p of closing) {
      const m = E.posPnl(p), incremental = p.scaled ? m.unreal : m.total;
      net += m.unreal;
      state.rules.balance = Math.max(1, state.rules.balance + m.unreal);
      recordClosedTrade(incremental);
      recordJournal({ id: Date.now() + Math.random(), pair: p.pair, dir: p.dir === 'LONG' ? 'BUY' : 'SELL', type: incremental >= 0 ? 'SCALED' : 'STOPPED', actor: 'EXIT', headline: `FOK Close All ${p.pair} (${incremental >= 0 ? '+' : '-'}$${Math.abs(incremental).toFixed(2)})`, rationale: `ORDER_FILLING_FOK ${p.remaining.toFixed(2)}L @ ${p.current.toFixed(p.dec)} | bal $${state.rules.balance.toFixed(2)}`, pnl: incremental, ts: Date.now() });
    }
    recordEquityPoint(true);
    saveState(); renderAll();
    showToast(`FOK closed ${closing.length} trade(s) (${net >= 0 ? '+' : '-'}$${Math.abs(net).toFixed(2)})`);
  }

  function selectBrokerServer(brokerId, server, isDemo) {
    state.rules.brokerId = brokerId; state.rules.server = server;
    state.rules.mode = isDemo ? 'PAPER' : 'REAL';
    showDemoServers = isDemo;
    brokersDirty = true;
    saveState(); renderAll();
    showToast(`Routed to ${getBroker().name} · ${server}`);
  }

  function renderBrokersSection() {
    const r = state.rules;
    document.getElementById('srvDemoBtn').className = `chip ${showDemoServers ? 'active' : ''}`;
    document.getElementById('srvLiveBtn').className = `chip ${!showDemoServers ? 'active' : ''}`;
    document.getElementById('brokerCountMeta').textContent = `${BROKERS.length} brokers · ${totalServers()} live/demo servers configured`;
    document.getElementById('platformChips').innerHTML = ['ALL', 'MT5', 'MT4', 'cTrader', 'FIX', 'REST'].map(p =>
      `<button type="button" class="chip ${brokerPlatFilter === p ? 'active' : ''}" onclick="setBrokerPlatform('${p}')">${p}</button>`
    ).join('');
    const filteredBrokers = BROKERS.filter(br => {
      const q = brokerQuery.toLowerCase();
      const mQ = !q || br.name.toLowerCase().includes(q) || br.reg.toLowerCase().includes(q) || [...br.live, ...br.demo].some(s => s.toLowerCase().includes(q));
      const mP = brokerPlatFilter === 'ALL' || br.plat.includes(brokerPlatFilter);
      return mQ && mP;
    });
    document.getElementById('brokerGrid').innerHTML = filteredBrokers.map(br => {
      const srvs = showDemoServers ? br.demo : br.live;
      return `<div class="broker-card ${br.id === r.brokerId ? 'active' : ''}">
        <div class="rule-head"><strong>${br.name}</strong><span class="pill ${br.ping <= 16 ? 'emerald' : br.ping <= 22 ? 'cyan' : 'amber'}">${br.ping}ms</span></div>
        <div class="muted small">${br.hq} · ${br.reg} · Lev ${br.lev} · XAU ${br.xau} · EU ${br.eu}p</div>
        <div class="pair-chips">${br.plat.map(p => `<span class="pill cyan">${p}</span>`).join('')}</div>
        <div class="server-list">${srvs.map(s => `<button type="button" class="srv-btn ${!showDemoServers ? 'live' : ''} ${br.id === r.brokerId && r.server === s ? 'selected' : ''}" onclick="selectBrokerServer('${br.id}','${s}',${showDemoServers})">${s}</button>`).join('')}</div>
      </div>`;
    }).join('');
    brokersDirty = false;
  }

  function renderJournalSection(st, winRateTxt, pfTxt, avgWin, avgLoss) {
    const kwr = document.getElementById('kpiWinRate'); if (kwr) kwr.textContent = winRateTxt;
    const kpf = document.getElementById('kpiProfitFactor'); if (kpf) kpf.textContent = pfTxt;
    const kawl = document.getElementById('kpiAvgWL'); if (kawl) kawl.textContent = (st.wins + st.losses) ? `$${avgWin.toFixed(0)}/$${avgLoss.toFixed(0)}` : '—';
    const kr = document.getElementById('kpiRealized');
    if (kr) {
      kr.textContent = `${st.realized >= 0 ? '+' : '-'}$${Math.abs(st.realized).toFixed(2)}`;
      kr.className = `mono ${st.realized >= 0 ? 'emerald-text' : 'crimson-text'}`;
    }
    document.getElementById('journalFilters').innerHTML = ['ALL', 'VETOED', 'FILLED', 'TICKET', 'SCALED', 'STOPPED'].map(f =>
      `<button type="button" class="chip ${journalFilter === f ? 'active' : ''}" onclick="setJournalFilter('${f}')">${f}</button>`
    ).join('');
    const filtered = journalFilter === 'ALL' ? state.journal : state.journal.filter(j => j.type === journalFilter);
    document.getElementById('journalList').innerHTML = filtered.length ? filtered.map(j => {
      const cls = j.type === 'VETOED' ? 'crimson' : j.type === 'SCALED' ? 'emerald' : j.type === 'STOPPED' || j.type === 'TICKET' ? 'amber' : 'cyan';
      return `<article class="card elevated"><div class="rule-head"><div style="display:flex;gap:8px;align-items:center"><strong class="mono">${j.pair} ${j.dir}</strong><span class="pill ${cls}">${j.type}</span></div><span class="mono small muted">${new Date(j.ts).toLocaleTimeString([], { hour: '2-digit', minute: '2-digit', second: '2-digit' })}</span></div>
        <strong>${j.headline}</strong><p class="muted small">${j.actor}: ${j.rationale}</p></article>`;
    }).join('') : `<div class="card"><strong>Ledger is quiet</strong><p class="muted small">Run a 10-seat audit or press Start Auto to log executions and vetoes.</p></div>`;
    journalDirty = false;
  }

  function renderAll() {
    const t0 = performance.now();
    const session = E.getSessionInfo(), r = state.rules, b = getBroker(), isPaper = r.mode === 'PAPER';

    // Update top header & ticker strip
    const sessEl = document.getElementById('sessionLabel');
    if (sessEl) sessEl.textContent = `${session.name} · ${b.name} (${r.server})`;
    const liqEl = document.getElementById('liquidityBadge');
    if (liqEl) liqEl.textContent = session.liq;
    const rsb = document.getElementById('riskStatusBadge');
    if (rsb) { rsb.textContent = r.riskVeto ? 'VETO ON' : 'VETO OFF'; rsb.className = `pill ${r.riskVeto ? 'crimson' : 'amber'}`; }
    const bpb = document.getElementById('brokerPillBtn');
    if (bpb) bpb.textContent = `${b.name} · ${b.ping}ms`;

    const wsPill = document.getElementById('wsStatusPill');
    const wsBadge = document.getElementById('mt5WsBadge');
    const wsMsg = document.getElementById('mt5WsStatusMsg');
    if (wsPill) wsPill.textContent = wsState.status === 'CONNECTED' ? `MT5 WS · ${wsState.latencyMs}ms` : wsState.status === 'CONNECTING' ? 'MT5 WS...' : wsState.status === 'ERROR' ? 'WS ERR' : 'SPOT FEED';
    if (wsBadge) { wsBadge.textContent = wsState.status === 'CONNECTED' ? `LIVE · ${wsState.latencyMs}ms · ${wsState.ticks}t` : wsState.status; wsBadge.className = `pill ${wsState.status === 'CONNECTED' ? 'emerald' : wsState.status === 'ERROR' ? 'crimson' : 'cyan'}`; }
    if (wsMsg) wsMsg.textContent = wsState.msg;

    // Live website ticker strip
    const tickerEl = document.getElementById('tickerStrip');
    if (tickerEl && quotes.length) {
      tickerEl.innerHTML = quotes.map(q => {
        const chg = ((q.mid - q.open) / q.open) * 100;
        return `<button type="button" class="ticker-item ${q.symbol === selectedSymbol ? 'active' : ''}" onclick="selectPair('${q.symbol}')">
          <span class="mono ticker-sym">${q.symbol}</span>
          <span class="mono ticker-px">${q.mid.toFixed(q.dec)}</span>
          <span class="mono ticker-chg ${chg >= 0 ? 'emerald-text' : 'crimson-text'}">${chg >= 0 ? '+' : ''}${chg.toFixed(2)}%</span>
        </button>`;
      }).join('');
    }

    const iqFast = document.getElementById('iqFastBtn');
    const iqHigh = document.getElementById('iqHighBtn');
    if (iqFast && iqHigh) {
      iqFast.className = `chip ${r.aiIqMode === 'FAST' ? 'active' : ''}`;
      iqHigh.className = `chip ${r.aiIqMode !== 'FAST' ? 'active' : ''}`;
    }

    const autoToggle = document.getElementById('autoToggleBtn');
    const autoPill = document.getElementById('autoStatusPill');
    const autoText = document.getElementById('autoStatusText');
    const autoStart = document.getElementById('autoStartBtn');
    const autoStop = document.getElementById('autoStopBtn');
    const floorPill = document.getElementById('floorEnginePill');
    if (autoToggle) {
      autoToggle.textContent = autoState.running ? `Stop Loop #${autoState.cycle}` : 'Start Auto';
      autoToggle.className = `header-cta ${autoState.running ? 'running' : ''}`;
    }
    if (autoPill) { autoPill.textContent = autoState.running ? `LOOP #${autoState.cycle}` : 'STOPPED'; autoPill.className = `pill ${autoState.running ? 'emerald' : 'cyan'}`; }
    if (floorPill) { floorPill.textContent = autoState.running ? `RUNNING #${autoState.cycle}` : 'READY'; floorPill.className = `pill ${autoState.running ? 'emerald' : 'cyan'}`; }
    if (autoText) autoText.textContent = autoState.text;
    if (autoStart) autoStart.disabled = autoState.running;
    if (autoStop) autoStop.disabled = !autoState.running;
    const ap = document.getElementById('autoPassCount'), av = document.getElementById('autoVetoCount');
    if (ap) ap.textContent = `PASS ${autoState.pass}`;
    if (av) av.textContent = `VETO ${autoState.veto}`;

    document.getElementById('rightBrokerName').textContent = b.name;
    document.getElementById('rightServerName').textContent = r.server;
    document.getElementById('rightBrokerMeta').textContent = `${b.reg} · ${b.ping}ms · ${b.plat.join(', ')}`;
    document.getElementById('modePaperBtn').className = `mode-btn ${isPaper ? 'active' : ''}`;
    document.getElementById('modeRealBtn').className = `mode-btn ${!isPaper ? 'active real' : ''}`;
    document.getElementById('ticketModePill').textContent = isPaper ? 'PAPER SIM' : 'REAL FEED';
    document.getElementById('ticketModePill').className = `pill ${isPaper ? 'cyan' : 'amber'}`;
    document.getElementById('equityLabel').textContent = isPaper ? 'PAPER DESK EQUITY' : 'REAL-FEED MONITOR (TICKETS ONLY)';
    document.getElementById('modeNotice').textContent = isPaper
      ? 'Paper mode executes simulated fills with Rule 02 hard SL and Rule 03 trailing exits.'
      : 'Real Feed uses live FX + Gold + BTC quotes and copies order tickets; live trading stays locked.';

    const unreal = state.positions.reduce((s, p) => s + E.posPnl(p).unreal, 0);
    const equity = r.balance + unreal;
    const startBal = Math.max(1, r.startBalance || r.balance);
    const retPct = ((equity - startBal) / startBal) * 100;
    const st = state.stats || freshStats();
    const totalClosed = st.wins + st.losses;
    const winRateTxt = totalClosed ? `${Math.round((st.wins / totalClosed) * 100)}%` : '—';
    const pfVal = st.grossLoss > 0 ? (st.grossWin / st.grossLoss) : (st.grossWin > 0 ? 9.9 : 0);
    const pfTxt = totalClosed ? (st.grossLoss === 0 && st.grossWin > 0 ? '∞' : pfVal.toFixed(2)) : '—';
    const avgWin = st.wins ? st.grossWin / st.wins : 0;
    const avgLoss = st.losses ? st.grossLoss / st.losses : 0;

    document.getElementById('heroEquity').textContent = `$${equity.toLocaleString('en-US', { minimumFractionDigits: 2, maximumFractionDigits: 2 })}`;
    const rb = document.getElementById('rulesBalPill');
    if (rb) rb.textContent = `BAL $${r.balance.toLocaleString('en-US', { minimumFractionDigits: 2, maximumFractionDigits: 2 })}`;
    const hp = document.getElementById('heroUnrealized');
    hp.textContent = `${unreal >= 0 ? '+' : '-'}$${Math.abs(unreal).toLocaleString('en-US', { minimumFractionDigits: 2, maximumFractionDigits: 2 })}`;
    hp.className = `mono hero-pnl ${unreal >= 0 ? 'emerald-text' : 'crimson-text'}`;
    const mr = document.getElementById('metricReturn');
    if (mr) { mr.textContent = `${retPct >= 0 ? '+' : ''}${retPct.toFixed(2)}%`; mr.className = `mono ${retPct >= 0 ? 'emerald-text' : 'crimson-text'}`; }
    const mdd = document.getElementById('metricMaxDd'); if (mdd) mdd.textContent = `${(state.maxDdPct || 0).toFixed(2)}%`;
    document.getElementById('metricVetoed').textContent = st.vetoed;
    document.getElementById('metricOpen').textContent = state.positions.length;
    const mwr = document.getElementById('metricWinRate'); if (mwr) mwr.textContent = winRateTxt;
    const mpf = document.getElementById('metricProfitFactor'); if (mpf) mpf.textContent = pfTxt;
    const pfFill = document.getElementById('perfFilled'); if (pfFill) pfFill.textContent = `FILLS ${st.filled}`;
    const pfSrv = document.getElementById('perfServers'); if (pfSrv) pfSrv.textContent = `${totalServers()} SRVS`;
    const pfMode = document.getElementById('perfModeTag'); if (pfMode) pfMode.textContent = r.aiIqMode === 'FAST' ? 'FAST' : 'HIGH-IQ';
    const pfTps = document.getElementById('perfFeedRate'); if (pfTps) pfTps.textContent = `TPS ${perfTps.toFixed(1)}`;

    // Persistent Execution Ticket
    document.getElementById('pairChips').innerHTML = quotes.map(q =>
      `<button type="button" class="chip ${q.symbol === selectedSymbol ? 'active' : ''}" onclick="selectPair('${q.symbol}')">${q.symbol}</button>`
    ).join('');
    const sq = quotes.find(q => q.symbol === selectedSymbol);
    if (sq) {
      document.getElementById('selectedPrice').textContent = sq.mid.toFixed(sq.dec);
      document.getElementById('selectedMeta').textContent = `Spd ${sq.spread.toFixed(1)}p · ATR ${sq.atr}p (${E.spreadAtrPct(sq).toFixed(1)}%)${sq.wsLive ? ' · LIVE WS' : ''}`;
      document.getElementById('runAuditBtn').textContent = `RUN 10-SEAT AUDIT · ${sq.symbol}`;
    }

    // Route-scoped rendering
    if (activeTab === 'floor') {
      document.getElementById('ruleStrip').innerHTML = `
        <button type="button" class="rule-pill" onclick="navigateTo('rules')"><span class="crimson-text">R1</span> Spd/ATR ≤ ${r.maxSpreadAtr}% · Spd/SL ≤ 14%</button>
        <button type="button" class="rule-pill" onclick="navigateTo('rules')"><span class="amber-text">R2</span> Hard SL ${r.riskPct}% · Cooldown 2L</button>
        <button type="button" class="rule-pill" onclick="navigateTo('rules')"><span class="emerald-text">R3</span> 40% @ +1.25R · FOK +${r.targetR}R</button>
      `;

      const eqWrap = document.getElementById('equityChartWrap');
      if (eqWrap) {
        eqWrap.innerHTML = E.equityCurveSvg(state.equityHistory, startBal);
        const eqDelta = document.getElementById('equityCurveDelta');
        if (eqDelta) { eqDelta.textContent = `${retPct >= 0 ? '+' : ''}${retPct.toFixed(2)}%`; eqDelta.className = `pill ${retPct >= 0 ? 'emerald' : 'crimson'}`; }
        const eqMeta = document.getElementById('equityCurveMeta');
        if (eqMeta) eqMeta.textContent = `Start $${startBal.toLocaleString('en-US', { maximumFractionDigits: 2 })} · Peak $${(state.peakEquity || equity).toLocaleString('en-US', { maximumFractionDigits: 2 })}`;
      }

      const symWrap = document.getElementById('symbolChartWrap');
      if (symWrap && sq) {
        const tech = E.evaluateTechnicalConfluence(sq);
        const openPos = state.positions.find(p => p.pair === sq.symbol);
        symWrap.innerHTML = E.symbolEmaChartSvg(sq, openPos);
        const stTitle = document.getElementById('symChartTitle'); if (stTitle) stTitle.textContent = `${sq.symbol} · EMA(5/13) & RSI`;
        const stMeta = document.getElementById('symChartMeta'); if (stMeta) stMeta.textContent = `RSI ${tech.rsiVal.toFixed(0)} · ER ${tech.er.toFixed(2)} · ADR ${sq.adr.toFixed(0)}%${openPos ? ' · OPEN POS' : ''}`;
        const stSig = document.getElementById('symChartSignal');
        if (stSig) { stSig.textContent = tech.choppy ? 'CHOP' : (tech.dir === 'LONG' ? 'BUY BIAS' : 'SELL BIAS'); stSig.className = `pill ${tech.choppy ? 'amber' : (tech.dir === 'LONG' ? 'emerald' : 'crimson')}`; }
      }

      const vc = document.getElementById('verdictContainer');
      if (latestAudit) {
        const a = latestAudit, dLabel = a.dir === 'LONG' ? 'BUY' : 'SELL', dColor = a.dir === 'LONG' ? 'emerald' : 'crimson';
        vc.innerHTML = `<div class="card" style="border-color:${a.approved ? (a.dir === 'LONG' ? 'var(--emerald)' : 'var(--crimson)') : 'var(--crimson)'};background:${a.approved ? (a.dir === 'LONG' ? 'rgba(16,185,129,.08)' : 'rgba(244,63,94,.08)') : 'rgba(244,63,94,.08)'}">
          <div class="rule-head"><strong class="${a.approved ? `${dColor}-text` : 'crimson-text'}">${a.approved ? `AGENTS CALL: ${dLabel}` : `VETOED ${dLabel} BY ${a.killedBy}`}</strong><span class="pill ${a.approved ? dColor : 'crimson'}">${a.confidence}%</span></div>
          <div>${a.headline}</div>
          <div class="hero-metrics">
            <div class="metric-tile"><span class="eyebrow">ENTRY</span><strong class="mono">${a.entry.toFixed(a.dec)}</strong></div>
            <div class="metric-tile"><span class="eyebrow">STOP (R2)</span><strong class="mono crimson-text">${a.stopPips}p</strong></div>
            <div class="metric-tile"><span class="eyebrow">TP1 (R3)</span><strong class="mono emerald-text">${a.targetPips}p</strong></div>
            <div class="metric-tile"><span class="eyebrow">SIZE</span><strong class="mono cyan-text">${a.lots}L</strong></div>
          </div>
          ${a.approved ? `<button type="button" class="primary-btn" style="${a.dir === 'SHORT' ? 'background:var(--crimson);color:#fff;' : ''}" onclick="executeAction(false)">${isPaper ? `EXECUTE ${dLabel} · ${a.lots} LOTS` : `COPY ${dLabel} TICKET (${b.name})`}</button>` : ''}
        </div>`;
      } else vc.innerHTML = '';

      document.getElementById('seatGrid').innerHTML = SEATS.map(s => {
        const v = latestAudit?.votes.find(x => x.seat === s.id);
        const pillCls = v?.status === 'VETO' ? 'crimson' : v?.status === 'WARN' ? 'amber' : (v || s.id === 'EXIT') ? 'emerald' : (s.veto && r.riskVeto ? 'crimson' : 'cyan');
        const pillTxt = v ? `${v.status} ${v.score}` : (s.veto && r.riskVeto ? 'ARMED' : 'ONLINE');
        return `<div class="seat-card ${v?.status === 'VETO' ? 'veto' : s.veto && r.riskVeto ? 'armed' : ''}" onclick="openSeat('${s.id}')">
          <div class="seat-top"><span class="mono muted small">${String(s.num).padStart(2, '0')}</span><span class="pill ${pillCls}">${pillTxt}</span></div>
          <div class="seat-name">${s.id}</div><div class="seat-role">${s.role}</div>
          ${v ? `<div class="seat-reason">${v.reason}</div>` : ''}
        </div>`;
      }).join('');

      const tapeEl = document.getElementById('liveTapeList');
      if (tapeEl) {
        const recent = state.journal.slice(0, 8);
        tapeEl.innerHTML = recent.length ? recent.map(j => {
          const cls = j.type === 'VETOED' ? 'crimson' : j.type === 'SCALED' ? 'emerald' : j.type === 'STOPPED' || j.type === 'TICKET' ? 'amber' : 'cyan';
          const pnlTxt = typeof j.pnl === 'number' && j.pnl !== 0 ? `${j.pnl >= 0 ? '+' : '-'}$${Math.abs(j.pnl).toFixed(2)}` : j.actor;
          const pnlCls = typeof j.pnl === 'number' && j.pnl !== 0 ? (j.pnl >= 0 ? 'emerald-text' : 'crimson-text') : 'muted';
          return `<div class="tape-row"><span class="pill ${cls}">${j.type}</span><span class="tape-headline"><strong class="mono">${j.pair} ${j.dir}</strong> · ${j.headline}</span><span class="mono ${pnlCls}">${pnlTxt}</span><span class="mono muted">${new Date(j.ts).toLocaleTimeString([], { hour: '2-digit', minute: '2-digit', second: '2-digit' })}</span></div>`;
        }).join('') : `<div class="muted small">No executions yet — press <strong>Start Auto</strong> or run an audit to watch the live tape.</div>`;
      }
    } else if (activeTab === 'desk') {
      const opEl = document.getElementById('openPositionsList');
      opEl.innerHTML = state.positions.length ? state.positions.map(p => {
        const m = E.posPnl(p), cls = m.total >= 0 ? 'emerald' : 'crimson';
        return `<article class="card elevated" style="border-color:rgba(${m.total >= 0 ? '16,185,129' : '244,63,94'},0.45)">
          <div class="rule-head"><div style="display:flex;gap:6px;align-items:center;flex-wrap:wrap"><strong class="mono">${p.pair}</strong><span class="pill ${p.dir === 'LONG' ? 'emerald' : 'crimson'}">${p.dir === 'LONG' ? 'BUY' : 'SELL'}</span><span class="pill cyan">FOK</span>${p.profitLocked ? '<span class="pill emerald">LOCKED</span>' : (p.scaled ? '<span class="pill amber">HALF OFF · TRAIL</span>' : '')}</div>
          <div style="text-align:right"><strong class="mono ${cls}-text">${m.total >= 0 ? '+' : '-'}$${Math.abs(m.total).toFixed(2)}</strong><div class="mono small ${cls}-text">${m.pips >= 0 ? '+' : ''}${m.pips.toFixed(1)}p${p.peakPnl > 0 ? ` · Peak $${p.peakPnl.toFixed(2)}` : ''}</div></div></div>
          ${p.alert ? `<div class="mono small amber-text">GUARD ALERT: ${p.alert}</div>` : ''}
          <div class="pos-metrics mono small">
            <div><div class="muted">ENTRY</div>${p.entry.toFixed(p.dec)}</div>
            <div><div class="muted">MARK</div>${p.current.toFixed(p.dec)}</div>
            <div><div class="muted">${p.profitLocked ? 'LOCK SL' : (p.trailing ? 'TRAIL SL' : 'HARD SL')}</div><span class="${p.profitLocked ? 'emerald-text' : (p.trailing ? 'amber-text' : 'crimson-text')}">${p.sl.toFixed(p.dec)}</span></div>
            <div><div class="muted">FOK TP</div><span class="emerald-text">${p.tp1.toFixed(p.dec)}</span></div>
          </div>
          <div class="pos-actions">
            <button type="button" class="btn-emerald" onclick="stressTest(${p.id}, true)">Sim TP1</button>
            <button type="button" class="btn-crimson" onclick="stressTest(${p.id}, false)">Flash SL</button>
            <button type="button" class="btn-neutral" style="border-color:rgba(245,158,11,0.6);color:#F59E0B;" onclick="closeManual(${p.id})">CLOSE</button>
          </div>
        </article>`;
      }).join('') : `<div class="card"><strong>Flat — zero open risk</strong><p class="muted small">Open the Overview page and run a 10-seat audit on BTC/USD, XAU/USD, or FX.</p></div>`;

      document.getElementById('watchlist').innerHTML = quotes.map(q => {
        const chg = ((q.mid - q.open) / q.open) * 100, up = chg >= 0, breach = E.spreadAtrPct(q) > r.maxSpreadAtr || q.spread > r.maxSpreadPips;
        return `<div class="quote-row ${breach ? 'breach' : ''}" onclick="auditSymbolOnOverview('${q.symbol}')">
          <div><strong class="mono">${q.symbol}</strong><div class="mono small ${breach ? 'crimson-text' : 'muted'}">${q.spread.toFixed(1)}p · ${q.adr.toFixed(0)}%</div></div>
          ${E.sparkSvg(q.history, up ? '#10B981' : '#F43F5E')}
          <div style="text-align:right"><div class="mono"><strong>${q.mid.toFixed(q.dec)}</strong></div><div class="mono small ${up ? 'emerald-text' : 'crimson-text'}">${chg >= 0 ? '+' : ''}${chg.toFixed(2)}%</div></div>
          <span class="pill cyan">AUDIT</span>
        </div>`;
      }).join('');
    } else if (activeTab === 'brokers' && brokersDirty) {
      renderBrokersSection();
    } else if (activeTab === 'journal' && journalDirty) {
      renderJournalSection(st, winRateTxt, pfTxt, avgWin, avgLoss);
    }

    perfLastRenderMs = performance.now() - t0;
    const pfDom = document.getElementById('perfRenderMs');
    if (pfDom) pfDom.textContent = `DOM ${perfLastRenderMs.toFixed(1)}ms`;
  }

  function applyRoute(tab, updateHash = false) {
    if (!ROUTES[tab]) tab = 'floor';
    activeTab = tab;
    document.title = ROUTES[tab].title;
    document.querySelectorAll('.page-section').forEach(p => p.classList.toggle('active', p.id === `page-${tab}`));
    document.querySelectorAll('.top-nav-link').forEach(a => a.classList.toggle('active', a.dataset.route === tab));
    if (updateHash && location.hash !== ROUTES[tab].path) {
      location.hash = ROUTES[tab].path;
    }
    if (tab === 'brokers') brokersDirty = true;
    if (tab === 'journal') journalDirty = true;
    renderAll();
  }

  function navigateTo(tab) {
    applyRoute(tab, true);
    window.scrollTo({ top: 0, behavior: 'smooth' });
  }

  function openSeat(id) {
    const s = SEATS.find(x => x.id === id), v = latestAudit?.votes.find(x => x.seat === id);
    document.getElementById('seatModalBody').innerHTML = `
      <div class="rule-head"><h2 style="font-family:'Space Grotesk',sans-serif">${String(s.num).padStart(2,'0')} · ${s.id}</h2><button type="button" class="icon-btn" onclick="closeSeat()">Close</button></div>
      <p class="cyan-text small">${s.role}${s.legacy !== s.id ? ` · converted from ${s.legacy}` : ''}</p>
      <p>${s.mission}</p>
      <div class="card" style="background:var(--surface)"><span class="eyebrow">GATE CHECK</span><p class="small">${s.gate}</p></div>
      ${v ? `<div class="card" style="border-color:${v.status === 'VETO' ? 'var(--crimson)' : 'var(--emerald)'}"><span class="eyebrow">LATEST VOTE · ${v.status} ${v.score}/100</span><p class="small">${v.reason}</p></div>` : ''}`;
    document.getElementById('seatModal').classList.remove('hidden');
  }
  function closeSeat() { document.getElementById('seatModal').classList.add('hidden'); }

  function disconnectMt5Ws() {
    if (mt5Socket) { try { mt5Socket.close(); } catch (_) {} mt5Socket = null; }
    wsState = { status: 'DISCONNECTED', latencyMs: 0, ticks: 0, lastSymbol: '', msg: 'Disconnected — back on Spot Anchor.' };
    quotes.forEach(q => { q.wsLive = false; q.wsLatencyMs = 0; });
    renderAll();
  }

  function connectMt5Ws(rawUrl) {
    disconnectMt5Ws();
    if (!rawUrl.startsWith('ws://') && !rawUrl.startsWith('wss://')) {
      wsState = { status: 'ERROR', latencyMs: 0, ticks: 0, lastSymbol: '', msg: 'URL must start with ws:// or wss://' };
      renderAll(); return;
    }
    state.rules.mt5WsUrl = rawUrl; saveState();
    wsState = { status: 'CONNECTING', latencyMs: 0, ticks: 0, lastSymbol: '', msg: `Opening socket to ${rawUrl}` };
    renderAll();
    const startedAt = Date.now();
    try {
      mt5Socket = new WebSocket(rawUrl);
      mt5Socket.onopen = () => {
        wsState = { status: 'CONNECTED', latencyMs: Math.max(1, Date.now() - startedAt), ticks: 0, lastSymbol: 'SUBSCRIBED', msg: `Connected to ${rawUrl}` };
        mt5Socket.send(JSON.stringify({ action: 'subscribe', symbols: ['BTCUSD','XAUUSD','EURUSD','GBPUSD','USDJPY','USDCHF','AUDUSD','USDCAD','GBPJPY','EURGBP'] }));
        renderAll();
      };
      mt5Socket.onmessage = ev => {
        try {
          const root = JSON.parse(ev.data);
          const list = Array.isArray(root.ticks) ? root.ticks : [root];
          const now = Date.now();
          for (const t of list) {
            const rawSym = String(t.symbol || '').toUpperCase().replace('/', '');
            if (rawSym.length < 6 || !(t.bid > 0) || !(t.ask > 0)) continue;
            const norm = `${rawSym.slice(0, 3)}/${rawSym.slice(3, 6)}`;
            const q = quotes.find(x => x.symbol === norm);
            if (!q) continue;
            wsLastTs[norm] = now;
            const mid = (Number(t.bid) + Number(t.ask)) / 2;
            q.bid = Number(t.bid); q.ask = Number(t.ask); q.mid = mid;
            q.spread = Number((t.spread_pips != null ? t.spread_pips : Math.max(0, (q.ask - q.bid) / q.pip)).toFixed(1));
            q.wsLive = true;
            const ts = Number(t.time_msc || t.timestamp || now);
            q.wsLatencyMs = (ts > now - 60000 && ts < now + 5000) ? Math.max(1, now - ts) : 1;
            q.history.shift(); q.history.push(mid);
            wsState.ticks++; wsState.lastSymbol = norm; wsState.latencyMs = q.wsLatencyMs;
            wsState.msg = `Streaming live ticks · last ${norm}`;
            perfTicksInWindow++;
          }
          const elapsed = performance.now() - perfTpsWindowStart;
          if (elapsed >= 1000) { perfTps = (perfTicksInWindow / elapsed) * 1000; perfTicksInWindow = 0; perfTpsWindowStart = performance.now(); }
          evaluatePositions(); scheduleRender();
        } catch (_) {}
      };
      mt5Socket.onerror = () => {
        wsState = { status: 'ERROR', latencyMs: 0, ticks: wsState.ticks, lastSymbol: '', msg: 'WebSocket connection failed. Verify bridge is running.' };
        renderAll();
      };
      mt5Socket.onclose = () => {
        if (wsState.status === 'CONNECTED' || wsState.status === 'CONNECTING') {
          wsState = { status: 'DISCONNECTED', latencyMs: 0, ticks: wsState.ticks, lastSymbol: '', msg: 'Bridge closed connection.' };
          quotes.forEach(q => { q.wsLive = false; });
          renderAll();
        }
      };
    } catch (err) {
      wsState = { status: 'ERROR', latencyMs: 0, ticks: 0, lastSymbol: '', msg: String(err.message || err) };
      renderAll();
    }
  }

  function runContinuousCycle() {
    if (!autoState.running || !quotes.length) return;
    const q = quotes[autoCursor % quotes.length];
    autoCursor = (autoCursor + 1) % quotes.length;
    selectedSymbol = q.symbol;
    autoState.cycle++;
    runAudit(q.symbol, true);
    const auditSnap = latestAudit;
    const dLabel = auditSnap?.dir === 'LONG' ? 'BUY' : 'SELL';
    if (auditSnap?.approved) {
      autoState.pass++;
      const alreadyOpen = state.positions.some(p => p.pair === q.symbol);
      if (state.rules.mode === 'PAPER' && !alreadyOpen && state.positions.length < 4) {
        const filled = executeAction(true);
        autoState.text = `${dLabel} ${q.symbol} ${filled ? filled.lots.toFixed(2) : auditSnap.lots.toFixed(2)}L (paper)`;
        showToast(`AUTO ${dLabel} ${q.symbol} ${auditSnap.lots.toFixed(2)}L locked`);
      } else if (state.rules.mode === 'REAL') {
        executeAction(true);
        autoState.text = `STAGED ${dLabel} ${q.symbol} (live locked)`;
      } else {
        autoState.text = `${dLabel} OK ${q.symbol} (open/cap)`;
      }
    } else {
      autoState.veto++;
      autoState.text = `VETO ${dLabel} ${q.symbol} (${auditSnap?.killedBy || 'RISK'})`;
    }
    scheduleRender();
  }

  function startContinuousLoop() {
    if (autoState.running) return;
    autoState.running = true;
    autoState.text = 'Starting continuous 10-seat loop...';
    showToast('Continuous trading STARTED.');
    runContinuousCycle();
    autoTimer = setInterval(runContinuousCycle, state.rules.aiIqMode === 'FAST' ? 2800 : 4200);
    renderAll();
  }

  function stopContinuousLoop() {
    if (autoTimer) { clearInterval(autoTimer); autoTimer = null; }
    autoState.running = false;
    autoState.text = `Stopped — ${autoState.pass} approved / ${autoState.veto} vetoed`;
    showToast('Continuous trading STOPPED.');
    renderAll();
  }

  function setCapitalPreset(amount) {
    const bal = Math.max(10, Number(amount));
    state.rules.balance = bal;
    state.rules.startBalance = bal;
    state.stats = freshStats();
    state.equityHistory = [bal];
    state.peakEquity = bal;
    state.maxDdPct = 0;
    latestAudit = null;
    journalDirty = true;
    saveState(); renderAll();
    showToast(amount <= 50 ? `Micro-account set to $${amount.toFixed(2)} — 0.01 MT5 auto-lots active.` : `Paper balance set to $${amount.toLocaleString('en-US')}.`);
  }

  function syncRuleInputs() {
    const r = state.rules;
    document.getElementById('riskVetoToggle').checked = r.riskVeto;
    document.getElementById('vetoToggleHint').textContent = r.riskVeto ? 'Hard instant-kill gate is armed' : 'Warning: deterministic veto bypassed';
    document.getElementById('maxSpreadAtr').value = r.maxSpreadAtr; document.getElementById('maxSpreadAtrVal').textContent = `${r.maxSpreadAtr}%`;
    document.getElementById('maxExposure').value = r.maxExposure; document.getElementById('maxExposureVal').textContent = `${r.maxExposure}%`;
    document.getElementById('maxSpreadPips').value = r.maxSpreadPips; document.getElementById('maxSpreadPipsVal').textContent = `${Number(r.maxSpreadPips).toFixed(1)}p`;
    document.getElementById('riskPct').value = r.riskPct; document.getElementById('riskPctVal').textContent = `${Number(r.riskPct).toFixed(2)}%`;
    document.getElementById('maxStopPips').value = r.maxStopPips; document.getElementById('maxStopPipsVal').textContent = `${r.maxStopPips}p`;
    document.getElementById('targetR').value = r.targetR; document.getElementById('targetRVal').textContent = `+${Number(r.targetR).toFixed(1)}R`;
    document.getElementById('trailPct').value = r.trailPct; document.getElementById('trailPctVal').textContent = `${r.trailPct}%`;
  }

  // Expose minimal handlers for inline HTML attributes
  Object.assign(window, {
    navigateTo, switchTab: navigateTo, openSeat, closeSeat, executeAction,
    stressTest, closeManual, selectBrokerServer, setCapitalPreset, copySiteUrl,
    selectPair: (sym) => { selectedSymbol = sym; renderAll(); },
    auditSymbolOnOverview: (sym) => { selectedSymbol = sym; navigateTo('floor'); runAudit(sym); },
    setBrokerPlatform: (p) => { brokerPlatFilter = p; brokersDirty = true; renderBrokersSection(); },
    setJournalFilter: (f) => { journalFilter = f; journalDirty = true; renderAll(); }
  });

  // Event wiring
  window.addEventListener('hashchange', () => applyRoute(resolveRouteFromHash(), false));
  document.querySelectorAll('.dir-btn').forEach(b => b.addEventListener('click', () => {
    if (b.dataset.dir === 'AUTO') { autoDir = true; showToast('Agents decide BUY or SELL automatically.'); }
    else { autoDir = false; selectedDir = b.dataset.dir; }
    document.querySelectorAll('.dir-btn').forEach(x => x.classList.toggle('active', x === b));
  }));
  document.getElementById('runAuditBtn').addEventListener('click', () => runAudit());
  document.getElementById('brokerPillBtn').addEventListener('click', () => navigateTo('brokers'));
  document.getElementById('wsStatusPill').addEventListener('click', () => navigateTo('brokers'));
  document.getElementById('copySiteUrlBtn')?.addEventListener('click', copySiteUrl);
  document.getElementById('iqFastBtn').addEventListener('click', () => {
    state.rules.aiIqMode = 'FAST'; saveState();
    if (autoState.running && autoTimer) { clearInterval(autoTimer); autoTimer = setInterval(runContinuousCycle, 2800); }
    renderAll(); showToast('Switched to FAST desk mode (2.8s scan).');
  });
  document.getElementById('iqHighBtn').addEventListener('click', () => {
    state.rules.aiIqMode = 'HIGH_IQ'; saveState();
    if (autoState.running && autoTimer) { clearInterval(autoTimer); autoTimer = setInterval(runContinuousCycle, 4200); }
    renderAll(); showToast('Switched to HIGH-IQ quant mode (4.2s scan).');
  });
  document.getElementById('mt5WsConnectBtn').addEventListener('click', () => connectMt5Ws((document.getElementById('mt5WsUrlInput').value || '').trim()));
  document.getElementById('mt5WsDisconnectBtn').addEventListener('click', disconnectMt5Ws);
  document.getElementById('autoStartBtn').addEventListener('click', startContinuousLoop);
  document.getElementById('autoStopBtn').addEventListener('click', stopContinuousLoop);
  document.getElementById('autoToggleBtn').addEventListener('click', () => autoState.running ? stopContinuousLoop() : startContinuousLoop());
  document.getElementById('modePaperBtn').addEventListener('click', () => { state.rules.mode = 'PAPER'; showDemoServers = true; brokersDirty = true; saveState(); renderAll(); });
  document.getElementById('modeRealBtn').addEventListener('click', () => { state.rules.mode = 'REAL'; showDemoServers = false; brokersDirty = true; saveState(); renderAll(); showToast('Real Feed monitor active (live execution locked).'); });
  document.getElementById('srvDemoBtn').addEventListener('click', () => { showDemoServers = true; brokersDirty = true; renderBrokersSection(); });
  document.getElementById('srvLiveBtn').addEventListener('click', () => { showDemoServers = false; brokersDirty = true; renderBrokersSection(); });
  document.getElementById('brokerSearch').addEventListener('input', e => { brokerQuery = e.target.value; brokersDirty = true; renderBrokersSection(); });
  document.getElementById('seatModalClose').addEventListener('click', closeSeat);
  document.getElementById('closeAllBtn')?.addEventListener('click', closeAllPositions);
  document.getElementById('toggleTicksBtn').addEventListener('click', e => { liveTicks = !liveTicks; e.target.textContent = liveTicks ? 'Pause Ticks' : 'Resume Ticks'; });
  document.getElementById('refreshRatesBtn')?.addEventListener('click', fetchQuotes);
  document.getElementById('resetAccountBtn').addEventListener('click', () => {
    state = { rules: { ...DEFAULT_RULES }, positions: [], journal: [], stats: freshStats(), equityHistory: [DEFAULT_RULES.balance], peakEquity: DEFAULT_RULES.balance, maxDdPct: 0 };
    latestAudit = null; brokersDirty = true; journalDirty = true; saveState(); syncRuleInputs(); renderAll();
  });
  document.getElementById('riskVetoToggle').addEventListener('change', e => { state.rules.riskVeto = e.target.checked; saveState(); syncRuleInputs(); renderAll(); });
  ['maxSpreadAtr', 'maxExposure', 'maxSpreadPips', 'riskPct', 'maxStopPips', 'targetR', 'trailPct'].forEach(k => {
    document.getElementById(k).addEventListener('input', e => { state.rules[k] = Number(e.target.value); saveState(); syncRuleInputs(); renderAll(); });
  });

  // Simulated tick engine (only for non-WS symbols)
  setInterval(() => {
    if (!liveTicks || !quotes.length) return;
    let simCount = 0;
    quotes.forEach(q => {
      if (wsState.status === 'CONNECTED' && q.wsLive) return;
      simCount++;
      let reg = symbolRegime[q.symbol];
      if (!reg || reg.ticksLeft <= 0) {
        reg = { drift: (Math.random() < 0.5 ? -1 : 1) * (0.45 + Math.random() * 1.15), ticksLeft: 14 + Math.floor(Math.random() * 18) };
        symbolRegime[q.symbol] = reg;
      }
      reg.ticksLeft--;
      const scale = q.base === 'BTC' ? 2.6 : (q.base === 'XAU' ? 2.4 : 1);
      const dp = reg.drift * scale + (Math.random() - 0.5) * 3.2 * scale;
      q.mid = Math.max(0.001, q.mid + dp * q.pip);
      q.spread = Math.max(0.4, Math.min(q.base === 'BTC' ? 3.2 : (q.base === 'XAU' ? 3.0 : (q.symbol === 'GBP/JPY' ? 3.6 : 2.5)), Number((q.spread + (Math.random() - 0.5) * 0.2).toFixed(1))));
      q.bid = q.mid - (q.spread * q.pip) / 2; q.ask = q.mid + (q.spread * q.pip) / 2;
      const targetAdr = 46 + Math.sin(Date.now() / 60000 + q.symbol.charCodeAt(0)) * 22;
      q.adr = Math.min(92, Math.max(22, q.adr + (targetAdr - q.adr) * 0.08 + (Math.random() - 0.5) * 2.4));
      q.history.shift(); q.history.push(q.mid);
    });
    perfTicksInWindow += simCount;
    const elapsed = performance.now() - perfTpsWindowStart;
    if (elapsed >= 1000) { perfTps = (perfTicksInWindow / elapsed) * 1000; perfTicksInWindow = 0; perfTpsWindowStart = performance.now(); }
    evaluatePositions(); scheduleRender();
  }, 1200);

  let deferredInstallPrompt = null;
  window.addEventListener('beforeinstallprompt', e => {
    e.preventDefault();
    deferredInstallPrompt = e;
    document.getElementById('installBtn')?.classList.remove('hidden');
  });
  document.getElementById('installBtn')?.addEventListener('click', async () => {
    if (!deferredInstallPrompt) return;
    deferredInstallPrompt.prompt();
    await deferredInstallPrompt.userChoice;
    deferredInstallPrompt = null;
    document.getElementById('installBtn')?.classList.add('hidden');
  });

  if ('serviceWorker' in navigator && location.protocol.startsWith('http')) {
    navigator.serviceWorker.register('./sw.js').catch(() => {});
  }
  if (state.rules.mt5WsUrl) document.getElementById('mt5WsUrlInput').value = state.rules.mt5WsUrl;
  syncRuleInputs();
  applyRoute(activeTab, false);
  fetchQuotes();
})();

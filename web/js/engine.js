// TenSeat FX — Pure Quant Indicators, Confluence Scoring & SVG Chart Renderers
window.TENSEAT_ENGINE = {
  getSessionInfo() {
    const now = new Date(), h = now.getUTCHours(), d = now.getUTCDay();
    if (d === 6 || (d === 0 && h < 21)) return { name: 'WEEKEND SIM', liq: 'SYNTHETIC FEED' };
    if (h >= 12 && h <= 16) return { name: 'LONDON / NY', liq: 'PEAK LIQUIDITY' };
    if (h >= 7 && h < 12) return { name: 'LONDON', liq: 'HIGH LIQUIDITY' };
    if (h > 16 && h <= 21) return { name: 'NEW YORK', liq: 'HIGH LIQUIDITY' };
    if (h <= 8 || h >= 23) return { name: 'TOKYO', liq: 'MEDIUM LIQUIDITY' };
    return { name: 'ROLLOVER', liq: 'SPREAD RISK HIGH' };
  },

  spreadAtrPct(q) {
    return q.atr > 0 ? (q.spread / q.atr) * 100 : 100;
  },

  calcEma(arr, period) {
    if (!arr || !arr.length) return 0;
    const k = 2 / (period + 1);
    let val = arr[0];
    for (let i = 1; i < arr.length; i++) val = arr[i] * k + val * (1 - k);
    return val;
  },

  calcRsi(arr, period = 14) {
    if (!arr || arr.length < 3) return 50;
    const start = Math.max(1, arr.length - period);
    let gains = 0, losses = 0;
    for (let i = start; i < arr.length; i++) {
      const diff = arr[i] - arr[i - 1];
      if (diff >= 0) gains += diff;
      else losses += -diff;
    }
    const n = arr.length - start;
    const avgGain = gains / n;
    const avgLoss = losses / n;
    if (avgLoss === 0) return avgGain === 0 ? 50 : 85;
    return 100 - (100 / (1 + (avgGain / avgLoss)));
  },

  calcEfficiencyRatio(arr) {
    if (!arr || arr.length < 5) return 0.4;
    const net = Math.abs(arr[arr.length - 1] - arr[0]);
    let path = 0;
    for (let i = 1; i < arr.length; i++) path += Math.abs(arr[i] - arr[i - 1]);
    return path > 0 ? net / path : 0;
  },

  evaluateTechnicalConfluence(q) {
    const h = q.history || [];
    const emaFast = this.calcEma(h, 5);
    const emaSlow = this.calcEma(h, 13);
    const rsiVal = this.calcRsi(h, 14);
    const er = this.calcEfficiencyRatio(h);
    const trendUp = emaFast > emaSlow;
    const trendDiffPct = emaSlow > 0 ? ((emaFast - emaSlow) / emaSlow) * 100 : 0;
    const dir = trendUp ? 'LONG' : 'SHORT';
    const choppy = er < 0.22;
    const overExtendedBuy = trendUp && rsiVal > 73;
    const overExtendedSell = !trendUp && rsiVal < 27;
    const cleanMomentum = trendUp ? (rsiVal >= 44 && rsiVal <= 71) : (rsiVal >= 29 && rsiVal <= 56);
    const signalScore = Math.max(15, Math.min(97, Math.round(
      45 + (er * 48) + (cleanMomentum ? 18 : -14) - (choppy ? 18 : 0)
    )));
    const flowScore = Math.max(20, Math.min(96, Math.round(
      52 + Math.min(28, Math.abs(trendDiffPct) * 180) + (er * 24) - (choppy ? 20 : 0)
    )));
    const macroScore = Math.max(40, Math.min(94, Math.round(64 + (q.adr < 68 ? 16 : -14))));
    return { dir, emaFast, emaSlow, rsiVal, er, choppy, overExtendedBuy, overExtendedSell, cleanMomentum, signalScore, flowScore, macroScore };
  },

  posPnl(p) {
    const pips = ((p.dir === 'LONG' ? p.current - p.entry : p.entry - p.current) / p.pip);
    const pipVal = p.quote === 'JPY' ? 6.75 : 10;
    return { pips, unreal: pips * pipVal * p.remaining, total: (p.realized || 0) + pips * pipVal * p.remaining };
  },

  sparkSvg(points, color) {
    const min = Math.min(...points), max = Math.max(...points), rng = max - min || 1;
    const d = points.map((v, i) => `${(i / Math.max(1, points.length - 1)) * 120},${30 - ((v - min) / rng) * 26}`).join(' ');
    return `<svg class="spark-svg" viewBox="0 0 120 34" preserveAspectRatio="none"><polyline fill="none" stroke="${color}" stroke-width="2" stroke-linecap="round" points="${d}" /></svg>`;
  },

  equityCurveSvg(points, startBal) {
    const arr = (points && points.length > 1) ? points : [startBal, startBal];
    const min = Math.min(...arr, startBal);
    const max = Math.max(...arr, startBal);
    const pad = Math.max((max - min) * 0.14, startBal * 0.0005, 0.5);
    const lo = min - pad, hi = max + pad, rng = hi - lo || 1;
    const W = 360, H = 128;
    const xAt = i => (i / Math.max(1, arr.length - 1)) * W;
    const yAt = v => H - 10 - ((v - lo) / rng) * (H - 20);
    const pts = arr.map((v, i) => `${xAt(i).toFixed(1)},${yAt(v).toFixed(1)}`).join(' ');
    const baseY = yAt(startBal).toFixed(1);
    const up = arr[arr.length - 1] >= startBal;
    const stroke = up ? '#10B981' : '#F43F5E';
    return `<svg class="chart-svg" viewBox="0 0 ${W} ${H}" preserveAspectRatio="none">
      <defs><linearGradient id="eqGrad" x1="0" y1="0" x2="0" y2="1"><stop offset="0%" stop-color="${stroke}" stop-opacity="0.34"/><stop offset="100%" stop-color="${stroke}" stop-opacity="0"/></linearGradient></defs>
      <line x1="0" y1="${baseY}" x2="${W}" y2="${baseY}" stroke="#334155" stroke-dasharray="4 4" stroke-width="1"/>
      <polygon points="0,${H} ${pts} ${W},${H}" fill="url(#eqGrad)"/>
      <polyline fill="none" stroke="${stroke}" stroke-width="2.2" stroke-linecap="round" stroke-linejoin="round" points="${pts}"/>
    </svg>`;
  },

  symbolEmaChartSvg(q, openPos) {
    const h = q.history || [];
    if (h.length < 3) return '';
    const ema5 = [], ema13 = [];
    const k5 = 2 / 6, k13 = 2 / 14;
    let e5 = h[0], e13 = h[0];
    for (let i = 0; i < h.length; i++) {
      e5 = h[i] * k5 + e5 * (1 - k5);
      e13 = h[i] * k13 + e13 * (1 - k13);
      ema5.push(e5); ema13.push(e13);
    }
    const all = [...h, ...ema5, ...ema13];
    if (openPos) all.push(openPos.entry, openPos.sl, openPos.tp1);
    const min = Math.min(...all), max = Math.max(...all), rng = max - min || 1;
    const W = 360, H = 128;
    const xAt = i => (i / Math.max(1, h.length - 1)) * W;
    const yAt = v => H - 10 - ((v - min) / rng) * (H - 20);
    const line = arr => arr.map((v, i) => `${xAt(i).toFixed(1)},${yAt(v).toFixed(1)}`).join(' ');
    const up = ema5[ema5.length - 1] >= ema13[ema13.length - 1];
    const overlay = openPos
      ? `<line x1="0" y1="${yAt(openPos.tp1).toFixed(1)}" x2="${W}" y2="${yAt(openPos.tp1).toFixed(1)}" stroke="#10B981" stroke-dasharray="3 3" stroke-width="1"/>
         <line x1="0" y1="${yAt(openPos.sl).toFixed(1)}" x2="${W}" y2="${yAt(openPos.sl).toFixed(1)}" stroke="#F43F5E" stroke-dasharray="3 3" stroke-width="1"/>
         <line x1="0" y1="${yAt(openPos.entry).toFixed(1)}" x2="${W}" y2="${yAt(openPos.entry).toFixed(1)}" stroke="#38BDF8" stroke-dasharray="2 3" stroke-width="1"/>`
      : '';
    return `<svg class="chart-svg" viewBox="0 0 ${W} ${H}" preserveAspectRatio="none">
      ${overlay}
      <polyline fill="none" stroke="#64748B" stroke-width="1.3" points="${line(h)}"/>
      <polyline fill="none" stroke="#F59E0B" stroke-width="1.8" points="${line(ema13)}"/>
      <polyline fill="none" stroke="${up ? '#10B981' : '#F43F5E'}" stroke-width="2.2" points="${line(ema5)}"/>
    </svg>`;
  }
};

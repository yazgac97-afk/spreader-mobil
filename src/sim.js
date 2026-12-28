// DEMO piyasa ve emir simülatörü.
// Gerçek sunucuya hiçbir şey göndermez. Yazılımcı bu dosyanın yerine src/api.js içindeki
// arayüzü gerçek SPREAD bağlantısına bağlar.

export const ACCOUNTS = ['BRC', 'CCH', 'MTF', 'RPL'];

// Vade tarihleri örnek: VİOP vadeleri ayın son iş günü (yazılımcı gerçek takvimden alır)
const EXP = { '12': '2026-12-31', '02': '2027-02-26', '03': '2027-03-31' };

const C = (sym, name, tick, dec, mid, mult = 1) => ({ sym, name, tick, dec, mid, mult });
export const CONTRACTS = [
  C('F_USDTRY1226', 'USDTRY 12', 0.001, 4, 51.7275, 1000),
  C('F_XU0301226', 'XU030 12', 0.25, 2, 12840, 10),
  C('F_EREGL1226', 'EREGL 12', 0.01, 2, 27.45, 100),
  C('F_THYAO1226', 'THYAO 12', 0.05, 2, 318.6, 100),
  C('F_GARAN1226', 'GARAN 12', 0.05, 2, 132.4, 100),
  C('F_ASELS1226', 'ASELS 12', 0.05, 2, 168.9, 100),
  C('F_AKSEN1226', 'AKSEN 12', 0.01, 2, 38.72, 100),
  C('F_AKSEN0227', 'AKSEN 02', 0.01, 2, 40.18, 100),
  C('F_BIMAS1226', 'BIMAS 12', 0.05, 2, 562.3, 100),
];
export const contract = (sym) => CONTRACTS.find((c) => c.sym === sym);

// Spot hisseler (pair'lerin spot bacağı)
const SPOT = { EREGL: 27.02, THYAO: 313.4, GARAN: 130.2, ASELS: 166.1, AKSEN: 38.1, BIMAS: 553.5 };

const rnd = (a, b) => a + Math.random() * (b - a);
const ri = (a, b) => Math.floor(rnd(a, b + 1));
const pick = (arr) => arr[Math.floor(Math.random() * arr.length)];
export const now = () => new Date().toTimeString().slice(0, 8);
const tok = () => Math.random().toString(16).slice(2, 8).toUpperCase();

function rq() {
  const r = Math.random();
  if (r < 0.55) return { q: ri(1, 60), n: ri(1, 3) };
  if (r < 0.85) return { q: ri(60, 450), n: ri(1, 6) };
  return { q: ri(800, 5000), n: ri(1, 4) };
}

class Book {
  constructor(c) {
    this.c = c;
    this.bidIdx = Math.round(c.mid / c.tick) - 1;
    this.askIdx = this.bidIdx + ri(2, 5);
    this.bids = new Map();
    this.asks = new Map();
    for (let i = 0; i < 26; i++) {
      if (i === 0 || Math.random() < 0.72) this.bids.set(this.bidIdx - i, rq());
      if (i === 0 || Math.random() < 0.72) this.asks.set(this.askIdx + i, rq());
    }
    this.last = this.askIdx;
    this.vNum = 0; this.vDen = 0;
    this.trade(this.askIdx, 10);
  }
  px(idx) { return +(idx * this.c.tick).toFixed(6); }
  trade(idx, v) { this.last = idx; this.vNum += this.px(idx) * v; this.vDen += v; }
  get vwap() { return this.vDen ? this.vNum / this.vDen : 0; }
  step() {
    const r = Math.random();
    if (r < 0.1) { // alış tarafı en iyi satışı yedi
      this.trade(this.askIdx, this.asks.get(this.askIdx)?.q || 1);
      this.asks.delete(this.askIdx); this.askIdx++;
      if (!this.asks.has(this.askIdx)) this.asks.set(this.askIdx, rq());
      if (this.askIdx - this.bidIdx > 5 || Math.random() < 0.5) { this.bidIdx++; this.bids.set(this.bidIdx, rq()); }
    } else if (r < 0.2) { // satış tarafı en iyi alışı vurdu
      this.trade(this.bidIdx, this.bids.get(this.bidIdx)?.q || 1);
      this.bids.delete(this.bidIdx); this.bidIdx--;
      if (!this.bids.has(this.bidIdx)) this.bids.set(this.bidIdx, rq());
      if (this.askIdx - this.bidIdx > 5 || Math.random() < 0.5) { this.askIdx--; this.asks.set(this.askIdx, rq()); }
    } else if (r < 0.26 && this.askIdx - this.bidIdx > 1) { // spread daralır
      if (Math.random() < 0.5) { this.bidIdx++; this.bids.set(this.bidIdx, rq()); }
      else { this.askIdx--; this.asks.set(this.askIdx, rq()); }
    }
    // miktar oynamaları
    for (let k = 0; k < 5; k++) {
      const side = Math.random() < 0.5 ? this.bids : this.asks;
      const base = side === this.bids ? this.bidIdx - ri(0, 14) : this.askIdx + ri(0, 14);
      if (Math.random() < 0.15 && base !== this.bidIdx && base !== this.askIdx) side.delete(base);
      else {
        const o = side.get(base) || { q: 0, n: 0 };
        side.set(base, { q: Math.max(1, o.q + ri(-30, 40)), n: Math.max(1, o.n + ri(-1, 1)) });
      }
    }
    // çapraz/eski kademeleri temizle, derinliği koru
    for (const k of this.bids.keys()) if (k > this.bidIdx || k < this.bidIdx - 30) this.bids.delete(k);
    for (const k of this.asks.keys()) if (k < this.askIdx || k > this.askIdx + 30) this.asks.delete(k);
    for (let i = 1; i < 26; i++) {
      if (!this.bids.has(this.bidIdx - i) && Math.random() < 0.03) this.bids.set(this.bidIdx - i, rq());
      if (!this.asks.has(this.askIdx + i) && Math.random() < 0.03) this.asks.set(this.askIdx + i, rq());
    }
  }
}

// ---------- olay yayıcı ----------
const subs = {};
export function on(ev, fn) { (subs[ev] ||= new Set()).add(fn); return () => subs[ev].delete(fn); }
function emit(ev, d) { subs[ev]?.forEach((f) => { try { f(d); } catch (e) { console.error(e); } }); }

// ---------- durum ----------
export const books = Object.fromEntries(CONTRACTS.map((c) => [c.sym, new Book(c)]));
export const spot = Object.fromEntries(Object.entries(SPOT).map(([k, v]) => [k, { bid: v - 0.02, ask: v + 0.02, tick: v > 100 ? 0.1 : 0.01 }]));

let oid = 1000, tid = 500;
export const orders = [];   // BİST emirleri (borsaya giden tek tek emirler)
export const tickets = [];  // Trader'dan girilen spread ticket'ları
export const stopOrders = [];
export const fills = [];    // gerçekleşmeler
export const symPos = Object.fromEntries(ACCOUNTS.map((a) => [a, {}]));
export const sprPos = Object.fromEntries(ACCOUNTS.map((a) => [a, []]));

// ---------- pair'ler ----------
const D = (iso) => Math.max(0, Math.round((new Date(iso + 'T18:00:00') - new Date()) / 864e5));
export const PAIRS = [
  ['EREGL', 'F_EREGL1226', '12'], ['THYAO', 'F_THYAO1226', '12'], ['GARAN', 'F_GARAN1226', '12'],
  ['ASELS', 'F_ASELS1226', '12'], ['AKSEN', 'F_AKSEN1226', '12'], ['AKSEN', 'F_AKSEN0227', '02'],
  ['BIMAS', 'F_BIMAS1226', '12'],
].map(([s, f, m], i) => ({ id: i + 1, spot: s, fut: f, name: `${s} ${m}`, month: m, type: 'Spot–Vadeli', exp: EXP[m] }));
PAIRS.push({ id: 8, spot: 'F_AKSEN1226', fut: 'F_AKSEN0227', name: 'AKSEN 12/02', month: 'CAL', type: 'Vadeli–Vadeli', exp: EXP['02'], cal: true });

export function pairQuote(p) {
  const fb = books[p.fut];
  const ftBid = fb.px(fb.bidIdx), ftAsk = fb.px(fb.askIdx);
  let spBid, spAsk;
  if (p.cal) { const nb = books[p.spot]; spBid = nb.px(nb.bidIdx); spAsk = nb.px(nb.askIdx); }
  else { spBid = spot[p.spot].bid; spAsk = spot[p.spot].ask; }
  const gun = D(p.exp);
  // Örnek hesap: çiftin alışı = vadeli alış − spot satış, satışı = vadeli satış − spot alış.
  // Gerçek LM/MM formülleri uygulamanınkiyle değiştirilecek.
  const bid = ftBid - spAsk, ask = ftAsk - spBid;
  const yl = (s, base) => (gun > 0 && base ? (s / base) * (365 / gun) * 100 : 0);
  const mmBid = ftBid - spBid, mmAsk = ftAsk - spAsk;
  return { bid, ask, bYld: yl(bid, spAsk), aYld: yl(ask, spBid), spBid, spAsk, ftBid, ftAsk, exp: p.exp, gun, mmBid, mmAsk };
}

// ---------- emir yardımcıları ----------
function posAdd(acct, sym, side, q, px) {
  const p = (symPos[acct][sym] ||= { qty: 0, cost: 0, realized: 0 });
  const d = side === 'B' ? q : -q;
  if (p.qty === 0 || Math.sign(p.qty) === Math.sign(d)) { p.cost += px * Math.abs(d); p.qty += d; }
  else {
    const avg = p.cost / Math.abs(p.qty);
    const close = Math.min(Math.abs(d), Math.abs(p.qty));
    p.realized += (px - avg) * close * Math.sign(p.qty);
    p.qty += d;
    p.cost = Math.abs(p.qty) * (Math.abs(d) > close ? px : avg);
  }
}
let dirty = false;
function fillOrder(o, q, idx) {
  dirty = true;
  const b = books[o.sym];
  const px = b ? b.px(idx) : o.px;
  o.avg = (o.avg * o.filled + px * q) / (o.filled + q);
  o.filled += q;
  o.status = o.filled >= o.qty ? 'Gerçekleşti' : 'Kısmi';
  if (o.status === 'Gerçekleşti') o.reason = '';
  fills.unshift({ time: now(), acct: o.acct, sym: o.sym, side: o.side, q, px, oid: o.id });
  posAdd(o.acct, o.sym, o.side, q, px);
}

export function newOrder({ acct, sym, side, qty, idx, type = 'LMT', tid = '', desc = '' }) {
  const b = books[sym];
  const o = {
    id: ++oid, time: now(), acct, sym, side, qty: Math.max(1, Math.round(qty)), filled: 0, avg: 0,
    idx: idx ?? null, px: b && idx != null ? b.px(idx) : 0, status: 'Yeni', reason: '', desc,
    token: tok(), tid, type,
  };
  orders.unshift(o);
  if (type === 'MKT' && b) {
    const i = side === 'B' ? b.askIdx : b.bidIdx;
    o.idx = i; o.px = b.px(i);
    fillOrder(o, o.qty, i); b.trade(i, o.qty);
  } else matchOne(o);
  emit('orders'); emit('pos');
  return o;
}
export function cancelOrder(id, reason = 'Kullanıcı iptali') {
  const o = orders.find((x) => x.id === id);
  if (!o || !isActive(o)) return false;
  o.status = 'İptal'; o.reason = reason;
  emit('orders');
  return true;
}
export function modifyOrder(id, { idx, qty }) {
  const o = orders.find((x) => x.id === id);
  if (!o || !isActive(o)) return false;
  if (idx != null) { o.idx = idx; o.px = books[o.sym].px(idx); }
  if (qty != null) o.qty = Math.max(o.filled + 1, Math.round(qty));
  o.desc = 'Düzeltildi ' + now();
  matchOne(o);
  emit('orders'); emit('pos');
  return true;
}
export const isActive = (o) => o.status === 'Yeni' || o.status === 'Kısmi';

function matchOne(o) {
  const b = books[o.sym];
  if (!b || !isActive(o) || o.idx == null) return;
  const rem = o.qty - o.filled;
  if (o.side === 'B' && o.idx >= b.askIdx) { fillOrder(o, rem, b.askIdx); b.trade(b.askIdx, rem); }
  else if (o.side === 'S' && o.idx <= b.bidIdx) { fillOrder(o, rem, b.bidIdx); b.trade(b.bidIdx, rem); }
  else if ((o.side === 'B' && o.idx === b.bidIdx) || (o.side === 'S' && o.idx === b.askIdx)) {
    if (Math.random() < 0.06) { const q = ri(1, rem); fillOrder(o, q, o.idx); b.trade(o.idx, q); }
  }
}

// ---------- ticket'lar ----------
export function newTicket({ acct, pair, side, mode, qty, px, opts }) {
  const p = PAIRS.find((x) => x.id === pair);
  const t = {
    id: ++tid, time: now(), acct, pair: p.id, ticker: p.name, side, type: mode, lot: qty, filled: 0, px, avg: 0,
    status: 'Yeni', desc: opts?.length ? opts.join(' ') : '', user: 'ERAY',
  };
  tickets.unshift(t);
  // iki bacak BİST emri
  const fb = books[p.fut];
  const legF = newOrder({ acct, sym: p.fut, side, qty, idx: side === 'B' ? fb.bidIdx : fb.askIdx, tid: t.id, desc: 'Ticket bacağı' });
  legF.leg = true;
  if (!p.cal) {
    const so = { id: ++oid, time: now(), acct, sym: p.spot, side: side === 'B' ? 'S' : 'B', qty, filled: 0, avg: 0, idx: null,
      px: side === 'B' ? spot[p.spot].ask : spot[p.spot].bid, status: 'Yeni', reason: '', desc: 'Ticket bacağı', token: tok(), tid: t.id, type: 'LMT', leg: true };
    orders.unshift(so);
  }
  emit('orders');
  return t;
}
export function cancelTicket(id) {
  const t = tickets.find((x) => x.id === id);
  if (!t || !(t.status === 'Yeni' || t.status === 'Kısmi')) return false;
  t.status = 'İptal';
  orders.filter((o) => o.tid === id && isActive(o)).forEach((o) => { o.status = 'İptal'; o.reason = 'Ticket iptali'; });
  emit('orders');
  return true;
}
function stepTickets() {
  let ch = false;
  for (const t of tickets) {
    if (!(t.status === 'Yeni' || t.status === 'Kısmi')) continue;
    if (Math.random() < 0.18) {
      const q = ri(1, t.lot - t.filled);
      const p = PAIRS.find((x) => x.id === t.pair);
      const spd = t.px;
      t.avg = (t.avg * t.filled + spd * q) / (t.filled + q);
      t.filled += q;
      t.status = t.filled >= t.lot ? 'Gerçekleşti' : 'Kısmi';
      for (const o of orders.filter((o) => o.tid === t.id && isActive(o))) {
        const oq = Math.min(q, o.qty - o.filled);
        const px = o.px;
        o.avg = (o.avg * o.filled + px * oq) / (o.filled + oq); o.filled += oq;
        o.status = o.filled >= o.qty ? 'Gerçekleşti' : 'Kısmi';
        fills.unshift({ time: now(), acct: o.acct, sym: o.sym, side: o.side, q: oq, px, oid: o.id });
        posAdd(o.acct, o.sym, o.side, oq, px);
      }
      const sp = sprPos[t.acct];
      let row = sp.find((r) => r.pair === p.id);
      if (!row) { row = { pair: p.id, name: p.name, fut: 0, spot: 0, avg: 0, adj: 0 }; sp.push(row); }
      const d = t.side === 'B' ? q : -q;
      row.avg = row.fut + d === 0 ? 0 : (row.avg * row.fut + spd * d) / (row.fut + d);
      row.adj = row.avg;
      row.fut += d; row.spot -= d * 1;
      ch = true;
    }
  }
  if (ch) { emit('orders'); emit('pos'); }
}

// ---------- başlangıç örnek verisi ----------
function seed() {
  const usd = books['F_USDTRY1226'];
  for (const a of ACCOUNTS) {
    const ser = (o) => newOrder({ acct: a, ...o });
    ser({ sym: 'F_USDTRY1226', side: 'B', qty: 1, idx: usd.bidIdx - 2 });
    ser({ sym: 'F_EREGL1226', side: 'S', qty: 25, idx: books['F_EREGL1226'].askIdx + 1 });
    const o = ser({ sym: 'F_THYAO1226', side: 'B', qty: 10, idx: books['F_THYAO1226'].bidIdx });
    if (o.status === 'Yeni') fillOrder(o, 4, o.idx);
    const f = ser({ sym: 'F_GARAN1226', side: 'B', qty: 5, type: 'MKT' }); void f;
    const c = ser({ sym: 'F_ASELS1226', side: 'S', qty: 8, idx: books['F_ASELS1226'].askIdx + 3 });
    cancelOrder(c.id);
    sprPos[a].push({ pair: 1, name: 'EREGL 12', fut: 50, spot: -5000, avg: 0.41, adj: 0.40 });
    sprPos[a].push({ pair: 2, name: 'THYAO 12', fut: -20, spot: 2000, avg: 5.15, adj: 5.10 });
  }
  newTicket({ acct: 'BRC', pair: 1, side: 'B', mode: 'LM', qty: 10, px: 0.42 });
  stopOrders.push({ id: 1, time: now(), acct: 'BRC', sym: 'F_XU0301226', side: 'S', qty: 2, stop: 12700, status: 'Bekliyor' });
}
seed();

// ---------- index arb ----------
export const XU030 = { value: 12795.4, divisor: 0 };
export const INDEX_STOCKS = [ // örnek sepet; gerçek bileşenler ve bölen sunucudan gelir
  ['AKBNK', 61.5, 520e6], ['ASELS', 166.1, 380e6], ['BIMAS', 553.5, 60e6], ['EREGL', 27.02, 2.8e9], ['GARAN', 130.2, 420e6],
  ['ISCTR', 14.9, 4.1e9], ['KCHOL', 182.3, 330e6], ['SAHOL', 96.8, 520e6], ['THYAO', 313.4, 380e6], ['TUPRS', 172.6, 190e6],
  ['YKBNK', 33.4, 2.6e9], ['AKSEN', 38.1, 400e6], ['FROTO', 1045, 25e6], ['SISE', 41.2, 1.5e9], ['TCELL', 98.4, 600e6],
].map(([s, px, w]) => ({ sym: s, px, shares: w }));
XU030.divisor = INDEX_STOCKS.reduce((s, x) => s + x.px * x.shares, 0) / XU030.value;
export const bots = [
  { id: 1, name: 'XU030-ARB-1', fut: 'F_XU0301226', status: 'Çalışıyor', open: 35, close: 10, maxK: 20, part: 2, pos: 6, pnl: 18450, real: 42300, exp: EXP['12'], note: '' ,
    fills: [{ time: '10:12:03', side: 'S', q: 2, px: 12842.25 }, { time: '10:40:18', side: 'S', q: 4, px: 12846.5 }] },
  { id: 2, name: 'XU030-ARB-2', fut: 'F_XU0301226', status: 'Durdu', open: 40, close: 12, maxK: 10, part: 1, pos: 0, pnl: 0, real: 9800, exp: EXP['12'], note: 'Dry-run', dry: true, fills: [] },
];
export function botAction(id, act) {
  const b = bots.find((x) => x.id === id);
  if (!b) return;
  if (act === 'start') b.status = 'Çalışıyor';
  if (act === 'stop') b.status = 'Durdu';
  if (act === 'remove') bots.splice(bots.indexOf(b), 1);
  emit('bots');
}
export function addBot(cfg) {
  const b = { id: Date.now(), status: cfg.startNow ? 'Çalışıyor' : 'Durdu', pos: 0, pnl: 0, real: 0, exp: EXP['12'], fills: [], ...cfg };
  b.note = [cfg.dry ? 'Dry-run' : '', cfg.closeOnly ? 'Yalnızca kapanış' : ''].filter(Boolean).join(', ');
  bots.push(b); emit('bots');
}

// ---------- takas tarihleri ----------
function addBiz(iso, n) {
  const d = new Date(iso + 'T12:00:00');
  while (n > 0) { d.setDate(d.getDate() + 1); if (d.getDay() !== 0 && d.getDay() !== 6) n--; }
  return d.toISOString().slice(0, 10);
}
export const settle = [
  { vade: '2026-11-30', past: true }, { vade: '2026-12-31' }, { vade: '2027-02-26' }, { vade: '2027-03-31' },
].map((s) => ({ ...s, takas: s.past ? addBiz(s.vade, 2) : '', suggest: addBiz(s.vade, 2),
  kontrat: CONTRACTS.filter((c) => EXP[c.sym.slice(-4, -2)] === s.vade).length,
  pair: PAIRS.filter((p) => p.exp === s.vade).length }));

// ---------- hesap özeti ----------
export const accountSummary = Object.fromEntries(ACCOUNTS.map((a, i) => [a, {
  T: 12500000 - i * 1e6, T1: -1850000 + i * 2e5, T2: 640000 - i * 1e5, gun: 215400 - i * 32000, viop: 3200000 + i * 4e5,
}]));

// ---------- saat ----------
setInterval(() => {
  for (const b of Object.values(books)) b.step();
  for (const s of Object.values(spot)) {
    if (Math.random() < 0.15) { const d = (Math.random() < 0.5 ? -1 : 1) * s.tick; s.bid = +(s.bid + d).toFixed(2); s.ask = +(s.ask + d).toFixed(2); }
  }
  XU030.value = +(XU030.value + rnd(-1.5, 1.5)).toFixed(2);
  for (const o of orders) matchOne(o);
  stepTickets();
  for (const b of bots) if (b.status === 'Çalışıyor') b.pnl += ri(-300, 320);
  emit('tick');
  if (dirty) { dirty = false; emit('orders'); emit('pos'); }
}, 700);

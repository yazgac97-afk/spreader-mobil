// DEMO piyasa ve emir simülatörü.
// Gerçek sunucuya hiçbir şey göndermez. Yazılımcı bu dosyanın yerine src/api.js içindeki
// arayüzü gerçek SPREAD bağlantısına bağlar.

export const ACCOUNTS = ['MRS']; // uygulama yalnızca MRS hesabı için

// Vade tarihleri örnek: VİOP vadeleri ayın son iş günü (yazılımcı gerçek takvimden alır)
const EXP = { '12': '2026-12-31', '01': '2027-01-29', '02': '2027-02-26', '03': '2027-03-31', '04': '2027-04-30', '06': '2027-06-30' };

const C = (sym, name, tick, dec, mid, mult = 1) => ({ sym, name, tick, dec, mid, mult });
export const CONTRACTS = [
  C('F_USDTRY1226', 'USDTRY 12', 0.001, 4, 51.7275, 1000),
  C('F_USDTRY0127', 'USDTRY 01', 0.001, 4, 52.6150, 1000),
  C('F_USDTRY0227', 'USDTRY 02', 0.001, 4, 53.4820, 1000),
  C('F_USDTRY0327', 'USDTRY 03', 0.001, 4, 54.3360, 1000),
  C('F_USDTRY0427', 'USDTRY 04', 0.001, 4, 55.1810, 1000),
  C('F_USDTRY0627', 'USDTRY 06', 0.001, 4, 56.9230, 1000),
  C('F_EURTRY1226', 'EURTRY 12', 0.001, 4, 60.6540, 1000),
  C('F_EURTRY0127', 'EURTRY 01', 0.001, 4, 61.7120, 1000),
  C('F_EURTRY0227', 'EURTRY 02', 0.001, 4, 62.7790, 1000),
  C('F_EURTRY0327', 'EURTRY 03', 0.001, 4, 63.8640, 1000),
];
export const contract = (sym) => CONTRACTS.find((c) => c.sym === sym);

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
    this.trades = [];   // gerçekleşen işlemler (yeniden eskiye)
    this.vap = new Map(); // fiyattaki toplam hacim (volume at price)
    this.ltqDir = 0;      // son işlem fiyatı önceki işleme göre: 1 yukarı, -1 aşağı, 0 aynı
    this.vol = 0; this.cnt = 0;
    // örnek gün istatistikleri (gerçekte sunucudan gelir)
    this.prevClose = +(c.mid * (1 - rnd(-0.004, 0.006))).toFixed(c.dec);
    this.open = this.high = this.low = this.px(this.askIdx);
    this.trade(this.askIdx, 10, 'B');
  }
  px(idx) { return +(idx * this.c.tick).toFixed(6); }
  trade(idx, v, side) {
    const px = this.px(idx);
    if (side == null) side = idx >= this.askIdx ? 'B' : 'S';
    this.ltqDir = this.trades.length ? Math.sign(idx - this.last) : 0;
    this.last = idx; this.ltq = v; this.vNum += px * v; this.vDen += v; this.vol += v; this.cnt += 1;
    this.vap.set(idx, (this.vap.get(idx) || 0) + v);
    this.high = Math.max(this.high, px); this.low = Math.min(this.low, px);
    this.trades.unshift({ time: now(), idx, px, q: v, side });
    if (this.trades.length > 200) this.trades.length = 200;
  }
  get vwap() { return this.vDen ? this.vNum / this.vDen : 0; }
  step() {
    const r = Math.random();
    if (r < 0.1) { // alış tarafı en iyi satışı yedi
      this.trade(this.askIdx, this.asks.get(this.askIdx)?.q || 1, 'B');
      this.asks.delete(this.askIdx); this.askIdx++;
      if (!this.asks.has(this.askIdx)) this.asks.set(this.askIdx, rq());
      if (this.askIdx - this.bidIdx > 5 || Math.random() < 0.5) { this.bidIdx++; this.bids.set(this.bidIdx, rq()); }
    } else if (r < 0.2) { // satış tarafı en iyi alışı vurdu
      this.trade(this.bidIdx, this.bids.get(this.bidIdx)?.q || 1, 'S');
      this.bids.delete(this.bidIdx); this.bidIdx--;
      if (!this.bids.has(this.bidIdx)) this.bids.set(this.bidIdx, rq());
      if (this.askIdx - this.bidIdx > 5 || Math.random() < 0.5) { this.askIdx--; this.asks.set(this.askIdx, rq()); }
    } else if (r < 0.26 && this.askIdx - this.bidIdx > 1) { // spread daralır
      if (Math.random() < 0.5) { this.bidIdx++; this.bids.set(this.bidIdx, rq()); }
      else { this.askIdx--; this.asks.set(this.askIdx, rq()); }
    }
    // seviye değiştirmeyen küçük işlemler
    if (Math.random() < 0.35) {
      const buy = Math.random() < 0.5, idx = buy ? this.askIdx : this.bidIdx, side = buy ? this.asks : this.bids;
      const lv = side.get(idx);
      if (lv && lv.q > 1) { const q = ri(1, Math.min(25, lv.q - 1)); lv.q -= q; this.trade(idx, q, buy ? 'B' : 'S'); }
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

let oid = 1000, tid = 500;
export const orders = [];   // BİST emirleri (borsaya giden tek tek emirler)
export const tickets = [];  // Trader'dan girilen spread ticket'ları
export const fills = [];    // gerçekleşmeler
export const symPos = Object.fromEntries(ACCOUNTS.map((a) => [a, {}]));

// ---------- pair'ler (Tickets için takvim spread'leri) ----------
export const PAIRS = [
  { id: 1, near: 'F_USDTRY1226', far: 'F_USDTRY0127', name: 'USDTRY 12/01' },
  { id: 2, near: 'F_USDTRY0127', far: 'F_USDTRY0227', name: 'USDTRY 01/02' },
  { id: 3, near: 'F_USDTRY1226', far: 'F_USDTRY0227', name: 'USDTRY 12/02' },
];
// Takvim spread kotasyonu: alış = uzak alış − yakın satış, satış = uzak satış − yakın alış
export function pairQuote(p) {
  const n = books[p.near], f = books[p.far];
  return { bid: f.px(f.bidIdx) - n.px(n.askIdx), ask: f.px(f.askIdx) - n.px(n.bidIdx) };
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

export function newOrder({ acct, sym, side, qty, idx, type = 'LMT', tid = '', desc = '', leg = false }) {
  const b = books[sym];
  const o = {
    id: ++oid, time: now(), acct, sym, side, qty: Math.max(1, Math.round(qty)), filled: 0, avg: 0,
    idx: idx ?? null, px: b && idx != null ? b.px(idx) : 0, status: 'Yeni', reason: '', desc,
    token: tok(), tid, type, leg,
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
    if (Math.random() < 0.025) { const q = ri(1, rem); fillOrder(o, q, o.idx); b.trade(o.idx, q); }
  }
}

// ---------- ticket'lar ----------
export function newTicket({ acct, pair, side, qty, px, type = 'LM' }) {
  const p = PAIRS.find((x) => x.id === pair);
  const t = { id: ++tid, time: now(), acct, pair: p.id, ticker: p.name, side, type, lot: qty, filled: 0, px, avg: 0, status: 'Yeni', desc: '', user: 'ERAY' };
  tickets.unshift(t);
  // iki bacak: spread alışı = uzak vade alış + yakın vade satış
  const f = books[p.far], n = books[p.near];
  newOrder({ acct, sym: p.far, side, qty, idx: side === 'B' ? f.bidIdx : f.askIdx, tid: t.id, desc: 'Ticket bacağı', leg: true });
  newOrder({ acct, sym: p.near, side: side === 'B' ? 'S' : 'B', qty, idx: side === 'B' ? n.askIdx : n.bidIdx, tid: t.id, desc: 'Ticket bacağı', leg: true });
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
    if (Math.random() < 0.04) {
      const q = ri(1, t.lot - t.filled);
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
      ch = true;
    }
  }
  if (ch) { emit('orders'); emit('pos'); }
}

// ---------- başlangıç örnek verisi ----------
function seed() {
  for (const [i, a] of ACCOUNTS.entries()) {
    const b1 = books['F_USDTRY1226'], b2 = books['F_USDTRY0127'], b3 = books['F_USDTRY0227'], be = books['F_EURTRY1226'];
    const o = (x) => newOrder({ acct: a, ...x });
    // mevcut pozisyonlar (örnek)
    const p1 = o({ sym: 'F_USDTRY1226', side: 'B', qty: 40 + i * 10, type: 'MKT' }); p1.time = '09:31:12';
    const p2 = o({ sym: 'F_USDTRY0127', side: 'S', qty: 25, type: 'MKT' }); p2.time = '09:42:05';
    const p3 = o({ sym: 'F_EURTRY1226', side: 'B', qty: 10, type: 'MKT' }); p3.time = '10:05:47';
    // bekleyen emirler
    o({ sym: 'F_USDTRY1226', side: 'B', qty: 5, idx: b1.bidIdx - 2 });
    o({ sym: 'F_USDTRY1226', side: 'S', qty: 5, idx: b1.askIdx + 2 });
    const k = o({ sym: 'F_USDTRY0127', side: 'B', qty: 10, idx: b2.bidIdx });
    if (k.status === 'Yeni') fillOrder(k, 3, k.idx);
    o({ sym: 'F_USDTRY0227', side: 'S', qty: 8, idx: b3.askIdx + 3 });
    const c = o({ sym: 'F_EURTRY1226', side: 'S', qty: 6, idx: be.askIdx + 4 });
    cancelOrder(c.id);
    newTicket({ acct: a, pair: 1, side: 'B', qty: 20, px: +pairQuote(PAIRS[0]).bid.toFixed(3) });
  }
  newTicket({ acct: 'MRS', pair: 2, side: 'S', qty: 10, px: +pairQuote(PAIRS[1]).ask.toFixed(3) });
}
seed();

// ---------- saat ----------
setInterval(() => {
  for (const b of Object.values(books)) b.step();
  for (const o of orders) matchOne(o);
  stepTickets();
  emit('tick');
  if (dirty) { dirty = false; emit('orders'); emit('pos'); }
}, 700);

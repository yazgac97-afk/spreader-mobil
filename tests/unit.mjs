// Simülatör ve emir akışı için hızlı testler (node tests/unit.mjs)
import assert from 'node:assert/strict';
import { api } from '../src/api.js';

const b = api.book('F_USDTRY1226');
assert.ok(b.askIdx > b.bidIdx, 'alış < satış');
const buy = api.sendOrder({ acct: 'MRS', sym: 'F_USDTRY1226', side: 'B', qty: 3, idx: b.askIdx + 2 });
assert.equal(buy.status, 'Gerçekleşti', 'satışın üstündeki alış hemen gerçekleşir');
const rest = api.sendOrder({ acct: 'MRS', sym: 'F_USDTRY1226', side: 'B', qty: 2, idx: b.bidIdx - 5 });
assert.equal(rest.status, 'Yeni');
assert.ok(api.modifyOrder(rest.id, { idx: rest.idx - 1 }), 'emir taşınır');
assert.equal(rest.idx, b.bidIdx - 6);
assert.ok(api.cancelOrder(rest.id));
assert.equal(rest.status, 'İptal');
assert.equal(api.cancelOrder(rest.id), false, 'iptal edilmiş emir tekrar iptal edilmez');
const pos = api.symPos('MRS')['F_USDTRY1226'];
assert.ok(pos.qty >= 3, 'pozisyon güncellenir');
const mk = api.sendOrder({ acct: 'MRS', sym: 'F_EURTRY1226', side: 'S', qty: 4, type: 'MKT' });
assert.equal(mk.status, 'Gerçekleşti');
const n = api.cancelWhere((o) => o.acct === 'MRS');
assert.ok(n >= 0, 'toplu iptal');
assert.deepEqual(api.accounts, ['MRS'], 'yalnızca MRS hesabı');
for (const p of api.pairs) { const q = api.pairQuote(p); assert.ok(Number.isFinite(q.bid) && Number.isFinite(q.ask)); }
const t = api.sendTicket({ acct: 'MRS', pair: 1, side: 'B', qty: 5, px: 0.9 });
const legs = api.orders().filter((o) => o.tid === t.id);
assert.equal(legs.length, 2, 'ticket iki bacak açar');
assert.deepEqual(legs.map((o) => o.side).sort(), ['B', 'S'], 'bacaklar ters yönde');
assert.ok(api.cancelTicket(t.id) || t.status === 'Gerçekleşti');
assert.ok(api.contracts.every((c) => /^F_(USD|EUR)TRY/.test(c.sym)), 'yalnızca FX vadeli');
console.log('unit: OK');
process.exit(0);

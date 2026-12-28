// SPREAD Mobil — sunucu arayüzü.
//
// Ekranlar SADECE bu dosyadaki `api` nesnesini kullanır. Şu an her şey sim.js içindeki
// DEMO simülatöre gider; hiçbir emir borsaya ya da SPREAD sunucusuna gitmez.
//
// Yazılımcı için: gerçek bağlantıda aynı fonksiyon adlarını ve dönüş biçimlerini koruyarak
// bu nesneyi SPREAD sunucusunun (masaüstü uygulamanın kullandığı) API'sine bağlayın.
// `live` true olduğunda üst bardaki DEMO etiketi kalkar.

import * as sim from './sim.js';

export const api = {
  live: false,

  // --- veri ---
  accounts: sim.ACCOUNTS,
  contracts: sim.CONTRACTS,
  contract: sim.contract,
  book: (sym) => sim.books[sym],          // {bidIdx, askIdx, bids:Map(idx→{q,n}), asks, px(idx), vwap, last}
  pairs: sim.PAIRS,                       // ticket'ların takvim spread'leri
  pairQuote: sim.pairQuote,
  orders: () => sim.orders,                // BİST emirleri
  tickets: () => sim.tickets,
  fills: () => sim.fills,
  symPos: (acct) => sim.symPos[acct],
  isActive: sim.isActive,

  // --- olaylar: 'tick' | 'orders' | 'pos' ---
  on: sim.on,

  // --- emir işlemleri ---
  // side: 'B' alış, 'S' satış; idx: fiyat kademesi (fiyat = idx × tick); type: 'LMT' | 'MKT'
  sendOrder: (o) => sim.newOrder(o),
  cancelOrder: (id) => sim.cancelOrder(id),
  modifyOrder: (id, ch) => sim.modifyOrder(id, ch),       // ch: {idx?, qty?}
  cancelWhere: (pred) => sim.orders.filter((o) => sim.isActive(o) && pred(o)).map((o) => sim.cancelOrder(o.id)).length,
  sendTicket: (t) => sim.newTicket(t),                    // (masaüstü Trader'dan gelen spread emri; mobilde ekranı yok)
  cancelTicket: (id) => sim.cancelTicket(id),
};

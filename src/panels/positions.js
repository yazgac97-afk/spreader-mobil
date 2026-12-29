// Pozisyonlar: FX vadeli pozisyonları (USDTRY, EURTRY). Net, ortalama, son fiyat, açık ve gerçekleşmiş K/Z.
// Satıra dokununca o kontratın Ladder'ı açılır.
import { api } from '../api.js';
import { fmt, fmtI, esc, toast, z } from '../ui.js';

const kz = (v) => (Math.abs(v) < 0.005 ? '<span class="z">0.00</span>' : `<span class="${v > 0 ? 'pos' : 'neg'}">${v > 0 ? '+' : ''}${fmt(v, 2)}</span>`);

export default {
  id: 'positions', title: 'Pozisyonlar', group: 'POZİSYON',
  mount(root, ctx) {
    root.innerHTML = `<div class="pos-p">
      <div class="otb"><span class="mut">Vadeli FX · Hesap <b data-r="acct"></b></span><button class="sbtn" data-r="ref" style="margin-left:auto">Yenile</button></div>
      <div class="psum"></div><div class="plist"></div>
      <div class="otabs fills-h"><button class="on" disabled>Bugünkü gerçekleşmeler</button><span class="sp"></span><span class="mut sm" data-r="fc"></span></div>
      <div class="flist"></div></div>`;
    const $ = (s) => root.querySelector(s);
    $('[data-r=ref]').onclick = () => { render(); toast('Pozisyonlar yenilendi'); };

    function rows() {
      return api.contracts.map((c) => {
        const p = api.symPos(ctx.acct())[c.sym] || { qty: 0, cost: 0, realized: 0 };
        const b = api.book(c.sym);
        const last = b.px(b.last);
        const avg = p.qty ? p.cost / Math.abs(p.qty) : 0;
        const act = api.orders().filter((o) => o.acct === ctx.acct() && o.sym === c.sym && api.isActive(o));
        const pb = act.filter((o) => o.side === 'B').reduce((x, o) => x + o.qty - o.filled, 0);
        const ps = act.filter((o) => o.side === 'S').reduce((x, o) => x + o.qty - o.filled, 0);
        return { c, qty: p.qty, avg, last, pb, ps, open: p.qty ? (last - avg) * p.qty * c.mult : 0, real: p.realized * c.mult };
      }).filter((r) => r.qty || Math.round(r.real) || r.pb || r.ps);
    }
    function render() {
      $('[data-r=acct]').textContent = ctx.acct();
      const rs = rows();
      const tOpen = rs.reduce((s, r) => s + r.open, 0), tReal = rs.reduce((s, r) => s + r.real, 0);
      const usd = rs.filter((r) => r.c.sym.startsWith('F_USDTRY')).reduce((s, r) => s + r.qty, 0);
      $('.psum').innerHTML = `<div class="card"><span class="mut">USDTRY net</span><b class="${usd > 0 ? 'yb' : usd < 0 ? 'ys' : 'z'}">${usd > 0 ? '+' : ''}${fmtI(usd)}</b></div>
        <div class="card"><span class="mut">Açık K/Z</span><b>${kz(tOpen)}</b></div><div class="card"><span class="mut">Gerç. K/Z</span><b>${kz(tReal)}</b></div>`;
      $('.plist').innerHTML = rs.length ? rs.map((r) => `<div class="prow" data-sym="${r.c.sym}">
          <div class="l1"><b>${esc(r.c.name)}</b><span class="mut">${esc(r.c.sym)}</span><span class="net ${r.qty > 0 ? 'yb' : r.qty < 0 ? 'ys' : 'z'}">${r.qty > 0 ? '+' : ''}${fmtI(r.qty)}</span></div>
          <div class="l2"><span>Ort <b class="${z(r.avg)}">${fmt(r.avg, r.c.dec)}</b></span><span>Son <b>${fmt(r.last, r.c.dec)}</b></span>
            <span>Açık ${kz(r.open)}</span><span>Gerç. ${kz(r.real)}</span>
            <span>Bekleyen <b class="${r.pb ? 'yb' : 'z'}">+${fmtI(r.pb)}</b> / <b class="${r.ps ? 'ys' : 'z'}">−${fmtI(r.ps)}</b></span></div></div>`).join('')
        : '<div class="ph-empty">Açık pozisyon yok.</div>';
      const fl = api.fills().filter((f) => f.acct === ctx.acct());
      $('[data-r=fc]').textContent = `${fl.length} işlem`;
      $('.flist').innerHTML = fl.length ? `<table class="grid"><tr><th>Saat</th><th>Kontrat</th><th>Yön</th><th class="n">Lot</th><th class="n">Fiyat</th></tr>
        ${fl.slice(0, 100).map((f) => `<tr><td>${f.time}</td><td>${esc(api.contract(f.sym)?.name || f.sym)}</td><td><span class="sbox ${f.side === 'B' ? 'sb-b' : 'sb-s'}">${f.side}</span></td><td class="n">${fmtI(f.q)}</td><td class="n">${fmt(f.px, api.contract(f.sym)?.dec ?? 3)}</td></tr>`).join('')}</table>`
        : '<div class="mut pad">Bugün gerçekleşme yok.</div>';
    }
    $('.plist').addEventListener('click', (e) => { const r = e.target.closest('[data-sym]'); if (r) ctx.open('ladder', { sym: r.dataset.sym }); });
    render();
    ctx.on('pos', render); ctx.on('acct', render); ctx.on('orders', render);
    let n = 0; ctx.on('tick', () => { if (++n % 2 === 0) render(); });
  },
};

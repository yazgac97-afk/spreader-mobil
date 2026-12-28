// One Click (market making): 23.12 kararlarına göre kompakt tasarım.
// Buy/Sell Limit (en iyi alış / en iyi satıştan), Buy/Sell Market, hazır miktarlar 1/5/10/15
// (basılı tutup değiştirilir, kontrat başına saklanır), Tümünü iptal, Pozisyonu kapat, İki taraflı kotasyon, Spread göstergesi.
import { api } from '../api.js';
import { fmt, fmtI, esc, store, h, sheet, confirmDlg, toast, longPress } from '../ui.js';

export default {
  id: 'oneclick', title: 'One Click', group: 'İŞLEM',
  mount(root, ctx) {
    const st = { sym: store.get('oc.sym', 'F_USDTRY1226') };
    const presets = () => store.get('oc.pre.' + st.sym, [1, 5, 10, 15]);
    const qtyKey = () => 'oc.q.' + st.sym;
    const qty = () => store.get(qtyKey(), presets()[0]);
    root.innerHTML = `<div class="oc-p">
      <div class="ltb"><select class="cbx" data-r="sym">${api.contracts.map((x) => `<option>${x.sym}</option>`).join('')}</select></div>
      <div class="oc-q"><div class="oc-b"><span class="mut">Alış</span><b data-r="bid"></b><small data-r="bq"></small></div>
        <div class="oc-s"><span class="mut">Spread</span><b data-r="spr"></b><small data-r="sprt"></small></div>
        <div class="oc-a"><span class="mut">Satış</span><b data-r="ask"></b><small data-r="aq"></small></div></div>
      <div class="oc-pre"></div>
      <div class="oc-main">
        <button class="ocb buy" data-a="BL">Buy Limit<small data-r="blp"></small></button>
        <button class="ocb sell" data-a="SL">Sell Limit<small data-r="slp"></small></button>
        <button class="ocb buy2" data-a="BM">Buy Market</button>
        <button class="ocb sell2" data-a="SM">Sell Market</button>
      </div>
      <div class="oc-bot">
        <button class="sbtn" data-a="CX">Tümünü iptal</button>
        <button class="sbtn warn" data-a="CL">⚠ Pozisyonu kapat <b data-r="pos"></b></button>
        <button class="sbtn" data-a="TW">İki taraflı kotasyon</button>
      </div>
      <div class="mut sm oc-n">Hazır miktarı değiştirmek için düğmeyi basılı tutun. Değerler bu kontrat için saklanır.</div></div>`;
    const $ = (s) => root.querySelector(s);
    $('[data-r=sym]').value = st.sym;
    $('[data-r=sym]').onchange = (e) => { st.sym = e.target.value; store.set('oc.sym', st.sym); renderPre(); render(); };

    function renderPre() {
      const q = qty();
      $('.oc-pre').innerHTML = presets().map((v, i) => `<button class="qb ${v === q ? 'on' : ''}" data-i="${i}">${fmtI(v)}</button>`).join('') + `<span class="mut">Miktar <b>${fmtI(q)}</b></span>`;
    }
    $('.oc-pre').addEventListener('click', (e) => {
      const b = e.target.closest('[data-i]');
      if (!b) return;
      store.set(qtyKey(), presets()[+b.dataset.i]); renderPre();
    });
    longPress($('.oc-pre'), '[data-i]', (b) => {
      const i = +b.dataset.i;
      const el = h(`<div class="frm"><label>Hazır miktar ${i + 1}<input inputmode="numeric" value="${presets()[i]}"></label><button class="btn blue wide">Kaydet</button></div>`);
      const sh = sheet(`Hazır miktar · ${st.sym}`, el);
      el.querySelector('button').onclick = () => {
        const v = Math.max(1, Math.round(+el.querySelector('input').value || 1));
        const p = presets().slice(); p[i] = v; store.set('oc.pre.' + st.sym, p); store.set(qtyKey(), v);
        sh.close(); renderPre();
      };
    });

    const pos = () => api.symPos(ctx.acct())[st.sym]?.qty || 0;
    function render() {
      const b = api.book(st.sym), c = api.contract(st.sym);
      $('[data-r=bid]').textContent = fmt(b.px(b.bidIdx), c.dec);
      $('[data-r=ask]').textContent = fmt(b.px(b.askIdx), c.dec);
      $('[data-r=bq]').textContent = fmtI(b.bids.get(b.bidIdx)?.q || 0);
      $('[data-r=aq]').textContent = fmtI(b.asks.get(b.askIdx)?.q || 0);
      const ticks = b.askIdx - b.bidIdx;
      $('[data-r=spr]').textContent = fmt(b.px(b.askIdx) - b.px(b.bidIdx), c.dec);
      $('[data-r=sprt]').textContent = `${ticks} tick`;
      $('.oc-s').classList.toggle('wide', ticks > 2);
      $('[data-r=blp]').textContent = '@ ' + fmt(b.px(b.bidIdx), c.dec);
      $('[data-r=slp]').textContent = '@ ' + fmt(b.px(b.askIdx), c.dec);
      const p = pos();
      $('[data-r=pos]').textContent = `(${p > 0 ? '+' : ''}${fmtI(p)})`;
      $('[data-a=CL]').disabled = p === 0;
    }

    root.addEventListener('click', async (e) => {
      const btn = e.target.closest('[data-a]');
      if (!btn || btn.disabled) return;
      const a = btn.dataset.a, b = api.book(st.sym), c = api.contract(st.sym), acct = ctx.acct(), q = qty();
      const go = (side, type, idx, qq = q) => api.sendOrder({ acct, sym: st.sym, side, qty: qq, type, idx });
      if (a === 'BL') { go('B', 'LMT', b.bidIdx); toast(`Buy Limit ${q} @ ${fmt(b.px(b.bidIdx), c.dec)}`, 'blue'); }
      if (a === 'SL') { go('S', 'LMT', b.askIdx); toast(`Sell Limit ${q} @ ${fmt(b.px(b.askIdx), c.dec)}`, 'red'); }
      if (a === 'BM') { go('B', 'MKT'); toast(`Buy Market ${q}`, 'blue'); }
      if (a === 'SM') { go('S', 'MKT'); toast(`Sell Market ${q}`, 'red'); }
      if (a === 'TW') { go('B', 'LMT', b.bidIdx); go('S', 'LMT', b.askIdx); toast(`İki taraflı: ${q} @ ${fmt(b.px(b.bidIdx), c.dec)} / ${fmt(b.px(b.askIdx), c.dec)}`); }
      if (a === 'CX') { const n = api.cancelWhere((o) => o.acct === acct && o.sym === st.sym); toast(n ? `${n} emir iptal edildi` : 'Bekleyen emir yok'); }
      if (a === 'CL') {
        const p = pos();
        if (!p) return;
        const ok = await confirmDlg(`<b>Pozisyonu kapat</b><br>${esc(st.sym)} pozisyonunuz <b>${p > 0 ? '+' : ''}${p}</b>.<br>1) Bu kontrattaki bekleyen emirler iptal edilir.<br>2) ${Math.abs(p)} lot piyasa fiyatından ${p > 0 ? 'satılır' : 'alınır'}.`, { ok: 'Kapat', cls: 'warn' });
        if (!ok) return;
        api.cancelWhere((o) => o.acct === acct && o.sym === st.sym);
        go(p > 0 ? 'S' : 'B', 'MKT', undefined, Math.abs(p));
        toast('Pozisyon kapatıldı');
      }
      render();
    });
    renderPre(); render();
    ctx.on('tick', render);
    ctx.on('pos', render);
    ctx.on('acct', render);
  },
};

// Derinlik: Matriks tarzı tahta, sade düzen.
// Üstte kontrat seçici (yazdıkça süzülen liste) ve "Emir gir"; son fiyat + LTQ, değişim, yüksek/düşük, hacim.
// Ortada 10 kademe (Emir | Miktar | Alış ‖ Satış | Miktar | Emir) ve toplamlar; alış/satış baskısı başlıkta.
// Kademeye dokununca emir bileti açılır (alış tarafı = o fiyattan alış, satış tarafı = o fiyattan satış).
// Altta gerçekleşen işlemler; Detay Bilgileri isteğe bağlı açılır.
import { api } from '../api.js';
import { fmt, fmtI, store, buzz } from '../ui.js';
import { pickContract, orderTicket } from './common.js';

const LEVELS = 10;
const big = (v) => (Math.abs(v) >= 1e9 ? fmt(v / 1e9, 2) + ' Mr' : Math.abs(v) >= 1e6 ? fmt(v / 1e6, 1) + ' Mn' : Math.abs(v) >= 1e4 ? fmt(v / 1e3, 1) + ' Bin' : fmtI(v));

export default {
  id: 'depth', title: 'Derinlik', group: 'PİYASA',
  mount(root, ctx) {
    const st = {
      sym: ctx.opts?.sym || (api.contract(store.get('depth.sym', '')) ? store.get('depth.sym') : 'F_USDTRY1226'),
      open: { det: false, dep: true, tr: true, ...store.get('depth.open2', {}) },
      lastTrade: null,
    };
    root.innerHTML = `<div class="dp-p">
      <div class="wbar">
        <button class="prod" data-r="pick" aria-label="Kontrat seç"><b data-r="nm"></b><small data-r="sy"></small><span class="car">▾</span></button>
        <button class="sbtn blue tkbtn" data-r="tk">Emir gir</button>
      </div>
      <div class="hstat">
        <div class="hs-l"><small>Son</small><b data-r="last"></b><span class="ltq" data-r="ltq"></span></div>
        <div><small>Değ.</small><b data-r="chg"></b></div>
        <div><small>Yük / Düş</small><b data-r="hl"></b></div>
        <div><small>Hacim</small><b data-r="vol"></b></div>
      </div>
      <section class="dsec" data-s="dep"><button class="dsh"><span class="t">Derinlik</span><span class="press" data-r="press"></span><span class="ar">▴</span></button><div class="dsb" data-r="dep"></div></section>
      <section class="dsec" data-s="tr"><button class="dsh"><span class="t">Gerçekleşen İşlemler</span><span class="mut sm" data-r="trn"></span><span class="ar">▴</span></button><div class="dsb" data-r="tr"></div></section>
      <section class="dsec" data-s="det"><button class="dsh"><span class="t">Detay Bilgileri</span><span class="ar">▴</span></button><div class="dsb dgrid" data-r="det"></div></section>
    </div>`;
    const $ = (s) => root.querySelector(s);
    const c = () => api.contract(st.sym), b = () => api.book(st.sym);

    const sync = () => {
      $('[data-r=nm]').textContent = c().name; $('[data-r=sy]').textContent = c().sym;
      root.querySelectorAll('.dsec').forEach((sec) => sec.classList.toggle('closed', !st.open[sec.dataset.s]));
      ctx.setTitle(`Derinlik · ${st.sym}`);
    };
    $('[data-r=pick]').onclick = () => pickContract(st.sym, (s) => { st.sym = s; store.set('depth.sym', s); st.lastTrade = null; sync(); render(); buzz(); });
    $('[data-r=tk]').onclick = () => orderTicket(ctx, { sym: st.sym, side: 'B' });
    root.querySelectorAll('.dsh').forEach((x) => (x.onclick = () => { const k = x.parentElement.dataset.s; st.open[k] = !st.open[k]; store.set('depth.open2', st.open); sync(); render(); }));
    $('[data-r=dep]').addEventListener('click', (e) => {
      const td = e.target.closest('td[data-i]');
      if (!td) return;
      orderTicket(ctx, { sym: st.sym, side: td.dataset.sd, idx: +td.dataset.i });
    });

    function levels(map, start, dir) {
      const out = [];
      for (let i = start, n = 0; out.length < LEVELS && n < 60; i += dir, n++) { const v = map.get(i); if (v) out.push({ i, ...v }); }
      return out;
    }
    function render() {
      const bk = b(), cc = c(), d = cc.dec;
      const last = bk.px(bk.last), fark = last - bk.prevClose, pct = bk.prevClose ? (fark / bk.prevClose) * 100 : 0;
      const dir = fark > 0 ? 'pos' : fark < 0 ? 'neg' : '';
      $('[data-r=last]').textContent = fmt(last, d);
      const L = $('[data-r=ltq]'); L.textContent = fmtI(bk.ltq || 0); L.className = 'ltq ' + (bk.ltqDir > 0 ? 'up' : bk.ltqDir < 0 ? 'dn' : 'eq');
      const C = $('[data-r=chg]'); C.textContent = `${fark > 0 ? '+' : ''}${fmt(pct, 2)}%`; C.className = dir;
      $('[data-r=hl]').textContent = `${fmt(bk.high, d).slice(-4)} / ${fmt(bk.low, d).slice(-4)}`;
      $('[data-r=vol]').textContent = big(bk.vol);

      // kademeler
      const B = levels(bk.bids, bk.bidIdx, -1), A = levels(bk.asks, bk.askIdx, 1);
      const sb = B.reduce((s, x) => s + x.q, 0), sa = A.reduce((s, x) => s + x.q, 0);
      const pb = sb + sa ? Math.round((sb / (sb + sa)) * 100) : 50;
      $('[data-r=press]').innerHTML = `<i class="yb">%${pb}</i><span class="pr-bar"><i style="width:${pb}%"></i></span><i class="ys">%${100 - pb}</i>`;
      const rows = [];
      for (let k = 0; k < LEVELS; k++) {
        const x = B[k], y = A[k];
        const bt = x ? `data-i="${x.i}" data-sd="B"` : '', at = y ? `data-i="${y.i}" data-sd="S"` : '';
        rows.push(`<tr class="${k === 0 ? 'best' : ''}">
          <td class="n cnt" ${bt}>${x ? x.n : ''}</td><td class="n bq" ${bt}>${x ? fmtI(x.q) : ''}</td>
          <td class="n bp ${x && x.i === bk.last ? 'lt' : ''}" ${bt}>${x ? fmt(bk.px(x.i), d) : ''}</td>
          <td class="ap ${y && y.i === bk.last ? 'lt' : ''}" ${at}>${y ? fmt(bk.px(y.i), d) : ''}</td>
          <td class="aq" ${at}>${y ? fmtI(y.q) : ''}</td><td class="n cnt" ${at}>${y ? y.n : ''}</td></tr>`);
      }
      const wavg = (Lv) => { const q = Lv.reduce((s, x) => s + x.q, 0); return q ? Lv.reduce((s, x) => s + bk.px(x.i) * x.q, 0) / q : 0; };
      $('[data-r=dep]').innerHTML = `<table class="dtab"><colgroup><col style="width:10%"><col style="width:18%"><col style="width:22%"><col style="width:22%"><col style="width:18%"><col style="width:10%"></colgroup>
        <thead><tr><th class="n">Emir</th><th class="n">Miktar</th><th class="n">Alış</th><th>Satış</th><th>Miktar</th><th class="n">Emir</th></tr></thead>
        <tbody>${rows.join('')}</tbody>
        <tfoot><tr><td class="n">${fmtI(B.reduce((s, x) => s + x.n, 0))}</td><td class="n">${fmtI(sb)}</td><td class="n">${fmt(wavg(B), d)}</td><td>${fmt(wavg(A), d)}</td><td>${fmtI(sa)}</td><td class="n">${fmtI(A.reduce((s, x) => s + x.n, 0))}</td></tr></tfoot></table>`;

      // gerçekleşen işlemler
      const T = bk.trades.slice(0, 30);
      const fresh = st.lastTrade == null ? 0 : T.indexOf(st.lastTrade);
      st.lastTrade = T[0];
      $('[data-r=trn]').textContent = `${fmtI(bk.cnt)} işlem`;
      $('[data-r=tr]').innerHTML = `<table class="ttab"><colgroup><col style="width:26%"><col style="width:26%"><col style="width:18%"><col style="width:30%"></colgroup>
        <thead><tr><th>Saat</th><th class="n">Fiyat</th><th class="n">Lot</th><th class="n">Hacim (TL)</th></tr></thead><tbody>
        ${T.map((t, k) => `<tr class="${t.side === 'B' ? 'tb' : 'ts'} ${fresh > 0 && k < fresh ? 'flash' : ''}"><td>${t.time}</td><td class="n">${fmt(t.px, d)}</td><td class="n">${fmtI(t.q)}</td><td class="n">${big(t.px * t.q * cc.mult)}</td></tr>`).join('')}</tbody></table>`;

      // detay
      if (st.open.det) {
        const tavan = bk.prevClose * 1.1, taban = bk.prevClose * 0.9; // örnek limit (gerçek değer sunucudan)
        const kv = [['Gerçekleşen adet', fmtI(bk.vol)], ['Ağırlıklı ort.', fmt(bk.vwap, d)], ['Açılış', fmt(bk.open, d)], ['Önceki kapanış', fmt(bk.prevClose, d)],
          ['Yüksek', fmt(bk.high, d)], ['Düşük', fmt(bk.low, d)], ['Tavan', fmt(tavan, d)], ['Taban', fmt(taban, d)],
          ['Fark', `<span class="${dir}">${fmt(fark, d)}</span>`], ['İşlem sayısı', fmtI(bk.cnt)]];
        $('[data-r=det]').innerHTML = kv.map(([k, v]) => `<div class="kvc"><span>${k}</span><b>${v}</b></div>`).join('');
      }
    }
    sync(); render();
    ctx.on('tick', render);
  },
};

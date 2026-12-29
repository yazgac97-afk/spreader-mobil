// Derinlik: Matriks tarzı tahta. Üstte detay bilgileri ve alış/satış baskısı, ortada canlı 10 kademe
// (Emir | Miktar | Alış || Satış | Miktar | Emir) ve toplamlar, altta gerçekleşen işlemler.
// Kademeye dokununca o kontratın Ladder'ı açılır (emir Ladder'dan verilir).
import { api } from '../api.js';
import { fmt, fmtI, esc, store, buzz } from '../ui.js';

const big = (v) => (Math.abs(v) >= 1e9 ? fmt(v / 1e9, 2) + ' Mr' : Math.abs(v) >= 1e6 ? fmt(v / 1e6, 2) + ' Mn' : fmt(v, 0));

const LEVELS = 10;

export default {
  id: 'depth', title: 'Derinlik', group: 'PİYASA',
  mount(root, ctx) {
    const st = {
      sym: ctx.opts?.sym || (api.contract(store.get('depth.sym', '')) ? store.get('depth.sym') : 'F_USDTRY1226'),
      open: store.get('depth.open', { det: true, dep: true, tr: true }),
      lastTrade: null,
    };
    root.innerHTML = `<div class="dp-p">
      <div class="lhead"><div class="chips">${api.contracts.map((x) => `<button class="chip" data-sym="${x.sym}">${esc(x.name)}</button>`).join('')}</div></div>
      <div class="dp-hd">
        <div><span class="dp-n" data-r="nm"></span><span class="mut sm" data-r="sym"></span></div>
        <div class="dp-q"><span class="mut">Son</span><b data-r="last"></b><span class="dp-chg" data-r="chg"></span></div>
      </div>
      <section class="dsec" data-s="det"><button class="dsh">Detay Bilgileri<span>▴</span></button><div class="dsb dgrid" data-r="det"></div></section>
      <div class="press" data-r="press"></div>
      <section class="dsec" data-s="dep"><button class="dsh">Derinlik<span>▴</span></button><div class="dsb" data-r="dep"></div></section>
      <section class="dsec" data-s="tr"><button class="dsh">Gerçekleşen İşlemler<span class="mut sm" data-r="trn"></span><span>▴</span></button><div class="dsb" data-r="tr"></div></section>
    </div>`;
    const $ = (s) => root.querySelector(s);
    const c = () => api.contract(st.sym), b = () => api.book(st.sym);

    const sync = () => {
      root.querySelectorAll('[data-sym]').forEach((x) => x.classList.toggle('on', x.dataset.sym === st.sym));
      root.querySelectorAll('.dsec').forEach((sec) => sec.classList.toggle('closed', !st.open[sec.dataset.s]));
      ctx.setTitle(`Derinlik · ${st.sym}`);
    };
    root.querySelectorAll('[data-sym]').forEach((x) => (x.onclick = () => { st.sym = x.dataset.sym; store.set('depth.sym', st.sym); st.lastTrade = null; sync(); render(); buzz(); }));
    root.querySelectorAll('.dsh').forEach((x) => (x.onclick = () => { const k = x.parentElement.dataset.s; st.open[k] = !st.open[k]; store.set('depth.open', st.open); sync(); }));
    $('[data-r=dep]').addEventListener('click', (e) => { if (e.target.closest('tr[data-l]')) ctx.open('ladder', { sym: st.sym }); });

    function levels(map, start, dir) {
      const out = [];
      for (let i = start, n = 0; out.length < LEVELS && n < 60; i += dir, n++) { const v = map.get(i); if (v) out.push({ i, ...v }); }
      return out;
    }
    function render() {
      const bk = b(), cc = c(), d = cc.dec;
      const last = bk.px(bk.last), fark = last - bk.prevClose, pct = bk.prevClose ? (fark / bk.prevClose) * 100 : 0;
      const dir = fark > 0 ? 'pos' : fark < 0 ? 'neg' : 'z';
      $('[data-r=nm]').textContent = cc.name; $('[data-r=sym]').textContent = cc.sym;
      $('[data-r=last]').textContent = fmt(last, d); $('[data-r=last]').className = dir;
      $('[data-r=chg]').innerHTML = `<span class="${dir}">${fark > 0 ? '+' : ''}${fmt(fark, d)}</span><span class="pill2 ${dir}">${pct > 0 ? '+' : ''}${fmt(pct, 2)}%</span>`;

      // detay
      const tavan = bk.prevClose * 1.1, taban = bk.prevClose * 0.9; // örnek limit (gerçek değer sunucudan)
      const kv = [['Gerçekleşen adet', fmtI(bk.vol)], ['Ağırlıklı ort.', fmt(bk.vwap, d)], ['Yüksek', fmt(bk.high, d)], ['Düşük', fmt(bk.low, d)],
        ['Açılış', fmt(bk.open, d)], ['Önceki kapanış', fmt(bk.prevClose, d)], ['Tavan', fmt(tavan, d)], ['Taban', fmt(taban, d)],
        ['Fark', `<span class="${dir}">${fmt(fark, d)}</span>`], ['% Fark', `<span class="${dir}">${fmt(pct, 2)}</span>`],
        ['İşlem sayısı', fmtI(bk.cnt)], ['Hacim (TL)', big(bk.vNum * cc.mult)]];
      $('[data-r=det]').innerHTML = kv.map(([k, v]) => `<div class="kvc"><span>${k}</span><b>${v}</b></div>`).join('');

      // kademeler
      const B = levels(bk.bids, bk.bidIdx, -1), A = levels(bk.asks, bk.askIdx, 1);
      const sb = B.reduce((s, x) => s + x.q, 0), sa = A.reduce((s, x) => s + x.q, 0);
      const pb = sb + sa ? Math.round((sb / (sb + sa)) * 100) : 50;
      $('[data-r=press]').innerHTML = `<div class="pr-l"><b>%${pb}</b> Alış</div><div class="pr-bar"><i style="width:${pb}%"></i></div><div class="pr-r">Satış <b>%${100 - pb}</b></div>`;
      const mx = Math.max(1, ...B.map((x) => x.q), ...A.map((x) => x.q));
      const w = (q) => Math.max(5, Math.round(Math.sqrt(q / mx) * 100));
      const rows = [];
      for (let k = 0; k < LEVELS; k++) {
        const x = B[k], y = A[k];
        rows.push(`<tr data-l="${k}" class="${k === 0 ? 'best' : ''}">
          <td class="n mut">${x ? x.n : ''}</td><td class="n dq b" style="--w:${x ? w(x.q) : 0}%">${x ? fmtI(x.q) : ''}</td>
          <td class="n px bpx ${x && x.i === bk.last ? 'lt' : ''}">${x ? fmt(bk.px(x.i), d) : ''}</td>
          <td class="n px apx ${y && y.i === bk.last ? 'lt' : ''}">${y ? fmt(bk.px(y.i), d) : ''}</td>
          <td class="n dq a" style="--w:${y ? w(y.q) : 0}%">${y ? fmtI(y.q) : ''}</td><td class="n mut">${y ? y.n : ''}</td></tr>`);
      }
      const wavg = (L) => { const q = L.reduce((s, x) => s + x.q, 0); return q ? L.reduce((s, x) => s + bk.px(x.i) * x.q, 0) / q : 0; };
      $('[data-r=dep]').innerHTML = `<table class="dtab"><colgroup><col style="width:11%"><col style="width:19%"><col style="width:20%"><col style="width:20%"><col style="width:19%"><col style="width:11%"></colgroup>
        <thead><tr><th class="n">Emir</th><th class="n">Miktar</th><th class="n">Alış</th><th class="n">Satış</th><th class="n">Miktar</th><th class="n">Emir</th></tr></thead>
        <tbody>${rows.join('')}</tbody>
        <tfoot><tr><td class="n">${fmtI(B.reduce((s, x) => s + x.n, 0))}</td><td class="n">${fmtI(sb)}</td><td class="n">${fmt(wavg(B), d)}</td><td class="n">${fmt(wavg(A), d)}</td><td class="n">${fmtI(sa)}</td><td class="n">${fmtI(A.reduce((s, x) => s + x.n, 0))}</td></tr></tfoot></table>`;

      // gerçekleşen işlemler
      const T = bk.trades.slice(0, 60);
      const fresh = st.lastTrade == null ? 0 : T.findIndex((t) => t === st.lastTrade);
      st.lastTrade = T[0];
      $('[data-r=trn]').textContent = `${fmtI(bk.cnt)} işlem`;
      $('[data-r=tr]').innerHTML = `<table class="ttab"><thead><tr><th>Saat</th><th class="n">Fiyat</th><th class="n">Lot</th><th class="n">Hacim (TL)</th><th>Yön</th></tr></thead><tbody>
        ${T.map((t, k) => `<tr class="${t.side === 'B' ? 'tb' : 'ts'} ${fresh > 0 && k < fresh ? 'flash' : ''}"><td>${t.time}</td><td class="n">${fmt(t.px, d)}</td><td class="n">${fmtI(t.q)}</td><td class="n">${big(t.px * t.q * cc.mult)}</td><td>${t.side === 'B' ? 'Alıcı' : 'Satıcı'}</td></tr>`).join('')}</tbody></table>`;
    }
    sync(); render();
    ctx.on('tick', render);
  },
};

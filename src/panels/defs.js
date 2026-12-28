// Tanımlar: Pairs, Settle Dates (Takas Tarihleri), Index Stocks.
import { api } from '../api.js';
import { fmt, fmtI, esc, store, confirmDlg, toast, thead, sortRows, bindSort } from '../ui.js';

const dmy = (iso) => (iso ? iso.split('-').reverse().join('.') : '');

export const pairs = {
  id: 'pairs', title: 'Pairs', group: 'TANIMLAR',
  mount(root) {
    const COLS = [
      { k: 'id', t: 'No', cls: 'n' }, { k: 'name', t: 'Pair', cls: 'stick' }, { k: 'type', t: 'Tip' },
      { k: 'spot', t: '1. bacak' }, { k: 'fut', t: '2. bacak' }, { k: 'exp', t: 'Vade', f: (r) => dmy(r.exp) },
    ];
    const st = { q: '', type: 'Tümü', sort: { k: null, dir: 1 } };
    root.innerHTML = `<div><div class="otb"><input class="srch" type="search" placeholder="Ara" aria-label="Ara">
      <select class="sel"><option>Tümü</option><option>Spot–Vadeli</option><option>Vadeli–Vadeli</option></select></div>
      <div class="tscroll"><table class="grid"><thead></thead><tbody></tbody></table></div>
      <div class="mut sm pad">Pair ekleme (eski client'taki gibi) masaüstünde geliştirme listesinde.</div></div>`;
    const $ = (s) => root.querySelector(s);
    $('.srch').oninput = (e) => { st.q = e.target.value.trim().toUpperCase(); render(); };
    $('.sel').onchange = (e) => { st.type = e.target.value; render(); };
    bindSort($('thead'), st.sort, () => render());
    function render() {
      let rows = api.pairs.filter((p) => (!st.q || p.name.includes(st.q) || p.fut.includes(st.q)) && (st.type === 'Tümü' || p.type === st.type));
      rows = sortRows(rows, st.sort, COLS);
      $('thead').innerHTML = thead(COLS, st.sort);
      $('tbody').innerHTML = rows.map((r) => `<tr>${COLS.map((c) => `<td class="${c.cls || ''}">${c.f ? c.f(r) : esc(r[c.k])}</td>`).join('')}</tr>`).join('');
    }
    render();
  },
};

export const settleDates = {
  id: 'settle', title: 'Settle Dates', group: 'TANIMLAR',
  mount(root) {
    const st = { past: false, edits: store.get('settle.edits', {}) };
    root.innerHTML = `<div><div class="otb"><label class="ck"><input type="checkbox" data-r="past"> Geçmiş</label><button class="sbtn blue" data-r="save">Tümünü kaydet</button></div>
      <div class="tscroll"><table class="grid"><thead><tr><th>Vade</th><th>Takas</th><th class="n">Fark</th><th class="n">Kontrat</th><th class="n">Pair</th></tr></thead><tbody></tbody></table></div>
      <div class="mut sm pad">Uygulama "vade + 2 iş günü" önerir; resmi tatilleri ayrıca kontrol edin.</div></div>`;
    const $ = (s) => root.querySelector(s);
    $('[data-r=past]').onchange = (e) => { st.past = e.target.checked; render(); };
    $('[data-r=save]').onclick = async () => {
      const n = Object.keys(st.edits).length;
      if (!n) { toast('Değişiklik yok'); return; }
      if (!(await confirmDlg(`${n} takas tarihi kaydedilsin mi?`, { ok: 'Kaydet', cls: 'blue' }))) return;
      store.set('settle.edits', st.edits);
      toast(api.live ? 'Kaydedildi' : 'Kaydedildi (DEMO, sadece bu telefonda)');
    };
    function render() {
      const rows = api.settle.filter((s) => st.past || !s.past);
      $('tbody').innerHTML = rows.map((s) => {
        const tk = st.edits[s.vade] ?? s.takas;
        const fark = tk ? Math.round((new Date(tk) - new Date(s.vade)) / 864e5) : '';
        return `<tr class="${s.past ? 'done' : ''}"><td>${dmy(s.vade)}</td>
          <td><input type="date" data-v="${s.vade}" value="${tk}" ${s.past ? 'disabled' : ''}>${!tk ? `<button class="mini" data-sug="${s.vade}">Öneri: ${dmy(s.suggest)}</button>` : ''}</td>
          <td class="n">${fark}</td><td class="n">${s.kontrat}</td><td class="n">${s.pair}</td></tr>`;
      }).join('');
    }
    $('tbody').addEventListener('change', (e) => { const i = e.target.closest('[data-v]'); if (i) { st.edits[i.dataset.v] = i.value; render(); } });
    $('tbody').addEventListener('click', (e) => { const b = e.target.closest('[data-sug]'); if (b) { const s = api.settle.find((x) => x.vade === b.dataset.sug); st.edits[s.vade] = s.suggest; render(); } });
    render();
  },
};

export const indexStocks = {
  id: 'indexstocks', title: 'Index Stocks', group: 'TANIMLAR',
  mount(root, ctx) {
    function render() {
      const tot = api.indexStocks.reduce((s, x) => s + x.px * x.shares, 0);
      root.innerHTML = `<div><div class="otb"><span>XU030 <b>${fmt(api.xu030.value, 2)}</b></span><span class="mut">Bölen (divisor) <b>${fmt(api.xu030.divisor, 2)}</b></span></div>
        <div class="tscroll"><table class="grid"><thead><tr><th class="stick">Hisse</th><th class="n">Fiyat</th><th class="n">Pay adedi</th><th class="n">Ağırlık</th></tr></thead><tbody>
        ${api.indexStocks.map((s) => `<tr><td class="stick">${s.sym}</td><td class="n">${fmt(s.px, 2)}</td><td class="n">${fmtI(s.shares)}</td><td class="n">${fmt((s.px * s.shares / tot) * 100, 2)}%</td></tr>`).join('')}
        </tbody></table></div>${api.live ? '' : '<div class="mut sm pad">DEMO: bileşenler ve bölen örnektir; gerçek değerler sunucudan gelir.</div>'}</div>`;
    }
    render();
    let n = 0; ctx.on('tick', () => { if (++n % 5 === 0) render(); });
  },
};

// Market View: bütün spot–vadeli çiftleri tek tabloda. Ara, Tip filtresi, LM / MM, kolon sıralama, satır seçme.
// Satıra dokununca: Ladder'da aç.
import { api } from '../api.js';
import { fmt, esc, store, h, sheet, thead, sortRows, bindSort, z } from '../ui.js';

const d3 = (v) => `<span class="${z(+v.toFixed(3))}">${fmt(v, 3)}</span>`;
const d2 = (v) => `<span class="${z(+v.toFixed(2))}">${fmt(v, 2)}</span>`;
const COLS = [
  { k: 'name', t: 'Kontrat', cls: 'stick' },
  { k: 'bYld', t: 'B.Yld', cls: 'n', f: (r) => d2(r.q.bYld), sortVal: (r) => r.q.bYld },
  { k: 'bid', t: 'Bid', cls: 'n qbid', f: (r) => d3(r.q.bid), sortVal: (r) => r.q.bid },
  { k: 'ask', t: 'Ask', cls: 'n qask', f: (r) => d3(r.q.ask), sortVal: (r) => r.q.ask },
  { k: 'aYld', t: 'A.Yld', cls: 'n', f: (r) => d2(r.q.aYld), sortVal: (r) => r.q.aYld },
  { k: 'spBid', t: 'Sp Bid', cls: 'n', f: (r) => d2(r.q.spBid), sortVal: (r) => r.q.spBid },
  { k: 'spAsk', t: 'Sp Ask', cls: 'n', f: (r) => d2(r.q.spAsk), sortVal: (r) => r.q.spAsk },
  { k: 'ftBid', t: 'Ft Bid', cls: 'n', f: (r) => d2(r.q.ftBid), sortVal: (r) => r.q.ftBid },
  { k: 'ftAsk', t: 'Ft Ask', cls: 'n', f: (r) => d2(r.q.ftAsk), sortVal: (r) => r.q.ftAsk },
  { k: 'exp', t: 'Exp.Date', f: (r) => r.q.exp.split('-').reverse().join('.'), sortVal: (r) => r.q.exp },
  { k: 'gun', t: 'Gün', cls: 'n', f: (r) => r.q.gun, sortVal: (r) => r.q.gun },
];

export default {
  id: 'market', title: 'Market View', group: 'PİYASA',
  mount(root, ctx) {
    const st = { q: '', type: store.get('mv.type', 'Tümü'), mode: store.get('mv.mode', 'LM'), sort: { k: null, dir: 1 }, sel: null };
    root.innerHTML = `<div class="mv-p">
      <div class="otb">
        <input class="srch" type="search" placeholder="Ara" aria-label="Ara">
        <select class="sel" data-r="type"><option>Tümü</option><option>Spot–Vadeli</option><option>Vadeli–Vadeli</option></select>
        <div class="seg"><button data-m="LM">LM</button><button data-m="MM">MM</button></div>
      </div>
      <div class="tscroll mvs"><table class="grid mv"><thead></thead><tbody></tbody></table></div></div>`;
    const $ = (s) => root.querySelector(s);
    $('.srch').oninput = (e) => { st.q = e.target.value.trim().toUpperCase(); render(); };
    $('[data-r=type]').value = st.type;
    $('[data-r=type]').onchange = (e) => { st.type = e.target.value; store.set('mv.type', st.type); render(); };
    root.querySelectorAll('[data-m]').forEach((b) => (b.onclick = () => { st.mode = b.dataset.m; store.set('mv.mode', st.mode); render(); }));
    bindSort($('thead'), st.sort, () => render());

    function render() {
      root.querySelectorAll('[data-m]').forEach((b) => b.classList.toggle('on', b.dataset.m === st.mode));
      let rows = api.pairs.map((p) => {
        const q = api.pairQuote(p);
        if (st.mode === 'MM') { q.bid = q.mmBid; q.ask = q.mmAsk; }
        return { ...p, q };
      });
      if (st.q) rows = rows.filter((r) => r.name.toUpperCase().includes(st.q) || r.fut.includes(st.q));
      if (st.type !== 'Tümü') rows = rows.filter((r) => r.type === st.type);
      rows = sortRows(rows, st.sort, COLS);
      $('thead').innerHTML = thead(COLS, st.sort);
      $('tbody').innerHTML = rows.map((r) => `<tr data-id="${r.id}" class="${st.sel === r.id ? 'sel' : ''}">${COLS.map((c) => `<td class="${c.cls || ''}">${c.f ? c.f(r) : esc(r[c.k])}</td>`).join('')}</tr>`).join('');
    }
    $('tbody').addEventListener('click', (e) => {
      const tr = e.target.closest('tr[data-id]');
      if (!tr) return;
      const id = +tr.dataset.id;
      st.sel = id; render();
      const p = api.pairs.find((x) => x.id === id);
      const el = h(`<div class="menu-list">
        <button data-go="ladder">Ladder'da aç <span class="mut">${esc(p.fut)}</span></button></div>`);
      const sh = sheet(p.name, el);
      el.querySelector('[data-go=ladder]').onclick = () => { sh.close(); ctx.open('ladder', { sym: p.fut }); };
    });
    render();
    ctx.on('tick', render);
  },
};

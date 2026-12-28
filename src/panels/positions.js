// Positions (Spread Pozisyonları / Sembol Pozisyonları) ve Account Summary.
import { api } from '../api.js';
import { fmt, fmtI, esc, store, confirmDlg, toast, thead, sortRows, bindSort, columnPicker, z } from '../ui.js';

const n2 = (v) => `<span class="${z(+(+v).toFixed(2))}">${fmt(v, 2)}</span>`;
const nI = (v) => `<span class="${z(v)} ${v > 0 ? 'yb' : v < 0 ? 'ys' : ''}">${v > 0 ? '+' : ''}${fmtI(v)}</span>`;
const SPR = [
  { k: 'name', t: 'Pozisyon', cls: 'stick' }, { k: 'fut', t: 'Vadeli', cls: 'n', f: (r) => nI(r.fut) },
  { k: 'spot', t: 'Spot', cls: 'n', f: (r) => nI(r.spot) }, { k: 'avg', t: 'Ort.Spd', cls: 'n', f: (r) => n2(r.avg) },
  { k: 'adj', t: 'Düz.Ort.', cls: 'n', f: (r) => n2(r.adj) }, { k: 'cur', t: 'Cur.Spd', cls: 'n', f: (r) => n2(r.cur) },
];
const SYM = [
  { k: 'sym', t: 'Sembol', cls: 'stick' }, { k: 'qty', t: 'Net', cls: 'n', f: (r) => nI(r.qty) },
  { k: 'avg', t: 'Ort. Fiyat', cls: 'n', f: (r) => n2(r.avg) }, { k: 'last', t: 'Son', cls: 'n', f: (r) => n2(r.last) },
  { k: 'open', t: 'Açık K/Z', cls: 'n', f: (r) => kz(r.open) }, { k: 'real', t: 'Gerç. K/Z', cls: 'n', f: (r) => kz(r.real) },
];
const kz = (v) => `<span class="${z(Math.round(v))} ${v > 0 ? 'pos' : v < 0 ? 'neg' : ''}">${fmt(v, 2)}</span>`;

export const positions = {
  id: 'positions', title: 'Positions', group: 'POZİSYON',
  mount(root, ctx) {
    const st = { tab: store.get('pos.tab', 'spr'), sort: { k: null, dir: 1 }, hid: store.get('pos.hid', []) };
    root.innerHTML = `<div class="pos-p"><div class="otabs"><button data-t="spr">Spread Pozisyonları</button><button data-t="sym">Sembol Pozisyonları</button></div>
      <div class="otb"><button class="sbtn" data-r="cols">Kolonlar</button><button class="sbtn" data-r="ref">Yenile</button>
        <button class="sbtn" data-r="rebuild">Yeniden kur</button><button class="sbtn" data-r="inst">Kurumdan güncelle</button></div>
      <div class="tscroll"><table class="grid"><thead></thead><tbody></tbody></table></div></div>`;
    const $ = (s) => root.querySelector(s);
    root.querySelectorAll('[data-t]').forEach((b) => (b.onclick = () => { st.tab = b.dataset.t; store.set('pos.tab', st.tab); st.sort = { k: null, dir: 1 }; render(); }));
    bindSort($('thead'), st.sort, () => render());
    $('[data-r=cols]').onclick = () => columnPicker('Kolonlar', st.tab === 'spr' ? SPR : SYM, st.hid, (hd) => { st.hid = hd; store.set('pos.hid', hd); render(); });
    $('[data-r=ref]').onclick = () => { render(); toast('Pozisyonlar yenilendi'); };
    for (const [k, t] of [['rebuild', 'Yeniden kur'], ['inst', 'Kurumdan güncelle']]) {
      $(`[data-r=${k}]`).onclick = async () => {
        if (await confirmDlg(`<b>${t}</b><br>Bu işlem pozisyon kayıtlarını değiştirebilir. Yalnızca bir uyuşmazlık gördüğünüzde kullanın.`, { ok: t, cls: 'warn' })) {
          toast(api.live ? `${t} gönderildi` : `${t}: DEMO modunda bir şey değişmez`);
        }
      };
    }
    function render() {
      root.querySelectorAll('[data-t]').forEach((b) => b.classList.toggle('on', b.dataset.t === st.tab));
      const acct = ctx.acct();
      let rows, cols;
      if (st.tab === 'spr') {
        cols = SPR;
        rows = api.sprPos(acct).map((r) => {
          const p = api.pairs.find((x) => x.id === r.pair); const q = api.pairQuote(p);
          return { ...r, cur: r.fut >= 0 ? q.bid : q.ask };
        });
      } else {
        cols = SYM;
        rows = Object.entries(api.symPos(acct)).filter(([, p]) => p.qty || p.realized).map(([sym, p]) => {
          const b = api.book(sym);
          const last = b ? b.px(b.last) : (api.spot[sym]?.bid || 0);
          const avg = p.qty ? p.cost / Math.abs(p.qty) : 0;
          return { sym, qty: p.qty, avg, last, open: (last - avg) * p.qty * (api.contract(sym)?.mult || 1), real: p.realized * (api.contract(sym)?.mult || 1) };
        });
      }
      const vis = cols.filter((c) => !st.hid.includes(c.k) || c.cls === 'stick');
      rows = sortRows(rows, st.sort, cols);
      $('thead').innerHTML = thead(vis, st.sort);
      $('tbody').innerHTML = rows.length ? rows.map((r) => `<tr>${vis.map((c) => `<td class="${c.cls || ''}">${c.f ? c.f(r) : esc(r[c.k])}</td>`).join('')}</tr>`).join('')
        : `<tr><td colspan="${vis.length}" class="mut">Pozisyon yok</td></tr>`;
    }
    render();
    ctx.on('pos', render); ctx.on('acct', render);
    let n = 0; ctx.on('tick', () => { if (++n % 3 === 0) render(); });
  },
};

export const accountSummary = {
  id: 'account', title: 'Account Summary', group: 'POZİSYON',
  mount(root, ctx) {
    function render() {
      const s = api.accountSummary(ctx.acct());
      const card = (t, v) => `<div class="card"><span class="mut">${t}</span><b class="${v < 0 ? 'neg' : ''}">${fmt(v, 2)}</b></div>`;
      root.innerHTML = `<div class="acc-p"><div class="mut sm">Hesap <b>${ctx.acct()}</b></div><div class="cards">
        ${card('T', s.T)}${card('T+1', s.T1)}${card('T+2', s.T2)}${card('Gün içi net', s.gun)}${card('VİOP', s.viop)}</div></div>`;
    }
    render();
    ctx.on('acct', render);
  },
};

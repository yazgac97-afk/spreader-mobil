// OMS / Tickets: Tickets ve BİST Emirleri sekmeleri.
// BİST Emirleri görünümü 28.12 tasarımı: durum etiketleri, Gerç. kolonunda dolum çubuğu, Kalan kalın,
// B/S renkli kutu, aktif satırlar parlak, bitenler soluk, fiyat 3 ondalık.
// Dar ekranda liste görünümü (sola kaydır = Düzelt / İptal), istenirse Tablo görünümü.
import { api } from '../api.js';
import { fmt, fmtI, esc, store, h, sheet, confirmDlg, toast, thead, sortRows, bindSort, columnPicker, z, buzz, settings, pickList } from '../ui.js';
import { contractItems } from './common.js';

const PILL = { 'Yeni': 'p-y', 'Kısmi': 'p-k', 'Gerçekleşti': 'p-o', 'İptal': 'p-i', 'Bekliyor': 'p-y' };
const pill = (s) => `<span class="pill ${PILL[s] || 'p-i'}">${esc(s)}</span>`;
const sbox = (s) => `<span class="sbox ${s === 'B' ? 'sb-b' : 'sb-s'}">${s}</span>`;
const bar = (f, q, st) => {
  const w = q ? Math.round((f / q) * 100) : 0;
  const col = st === 'İptal' ? '#7A7A7A' : w >= 100 ? '#8CCB5E' : w > 0 ? '#EFE765' : '#2A93D6';
  return `<span class="bar"><i style="width:${Math.max(w, 2)}%;background:${col}"></i></span>`;
};
const SC = { 'Yeni': 's-y', 'Kısmi': 's-k', 'Gerçekleşti': 's-o', 'İptal': 's-i' };
const done = (s) => !(s === 'Yeni' || s === 'Kısmi' || s === 'Bekliyor');

const BIST_COLS = [
  { k: 'time', t: 'Zaman' }, { k: 'sym', t: 'Sembol' }, { k: 'side', t: 'Yön', f: (o) => sbox(o.side) },
  { k: 'qty', t: 'Lot', cls: 'n', f: (o) => fmtI(o.qty) },
  { k: 'filled', t: 'Gerç.', cls: 'n', f: (o) => `${bar(o.filled, o.qty, o.status)}<span class="${z(o.filled)}">${fmtI(o.filled)}</span>` },
  { k: 'rem', t: 'Kalan', cls: 'n', sortVal: (o) => o.qty - o.filled, f: (o) => `<b class="${z(done(o.status) ? 0 : o.qty - o.filled)}">${fmtI(done(o.status) ? 0 : o.qty - o.filled)}</b>` },
  { k: 'px', t: 'Fiyat', cls: 'n', f: (o) => fmt(o.px, 3) },
  { k: 'avg', t: 'Ort. Fiyat', cls: 'n', f: (o) => `<span class="${z(o.avg)}">${fmt(o.avg, 3)}</span>` },
  { k: 'status', t: 'Durum', f: (o) => pill(o.status) },
  { k: 'reason', t: 'Neden', cls: 'wide', f: (o) => esc(o.reason) },
  { k: 'desc', t: 'Açıklama', f: (o) => esc(o.desc) },
  { k: 'token', t: 'Token' }, { k: 'tid', t: 'T.ID' },
];
const TICKET_COLS = [
  { k: 'id', t: 'T.ID' }, { k: 'time', t: 'Zaman' }, { k: 'ticker', t: 'Ticker' }, { k: 'side', t: 'Yön', f: (o) => sbox(o.side) },
  { k: 'type', t: 'Tip' }, { k: 'lot', t: 'Lot', cls: 'n', f: (o) => fmtI(o.lot) },
  { k: 'filled', t: 'Gerç.', cls: 'n', f: (o) => `${bar(o.filled, o.lot, o.status)}<span class="${z(o.filled)}">${fmtI(o.filled)}</span>` },
  { k: 'rem', t: 'Kalan', cls: 'n', sortVal: (o) => o.lot - o.filled, f: (o) => `<b class="${z(done(o.status) ? 0 : o.lot - o.filled)}">${fmtI(done(o.status) ? 0 : o.lot - o.filled)}</b>` },
  { k: 'px', t: 'Px', cls: 'n', f: (o) => fmt(o.px, 3) }, { k: 'avg', t: 'Ort. Px', cls: 'n', f: (o) => `<span class="${z(o.avg)}">${fmt(o.avg, 3)}</span>` },
  { k: 'cur', t: 'Cur.Spd', cls: 'n', f: (o) => fmt(curSpd(o), 3) },
  { k: 'status', t: 'Durum', f: (o) => pill(o.status) }, { k: 'desc', t: 'Açıklama', f: (o) => esc(o.desc) }, { k: 'user', t: 'Kullanıcı' },
];
function curSpd(t) {
  const p = api.pairs.find((x) => x.id === t.pair);
  const q = api.pairQuote(p);
  return t.side === 'B' ? q.ask : q.bid;
}

export default {
  id: 'oms', title: 'OMS / Tickets', group: 'İŞLEM',
  mount(root, ctx) {
    const st = {
      tab: ['tickets', 'bist'].includes(ctx.opts?.tab || store.get('oms.tab', 'bist')) ? (ctx.opts?.tab || store.get('oms.tab', 'bist')) : 'bist',
      hide: store.get('oms.hide', false),
      tableView: store.get('oms.table', false),
      hidB: store.get('oms.hidB', []), hidT: store.get('oms.hidT', []),
      sort: { k: null, dir: 1 }, swiped: null,
      f: '', status: '', // kontrat / spread filtresi, durum filtresi
    };
    root.innerHTML = `<div class="oms-p">
      <div class="otabs" role="tablist"></div>
      <div class="otb">
        <label class="ck"><input type="checkbox" data-r="hide"> Bitenleri gizle</label>
        <button class="sbtn" data-r="cols">Kolonlar</button>
        <button class="sbtn" data-r="view"></button>
        <button class="sbtn red" data-r="all">Tümünü iptal</button>
      </div>
      <div class="ofil"><button class="prod sm" data-r="fil"><b></b><span class="car">▾</span></button></div>
      <div class="osum" data-r="sum"></div>
      <div class="obody"></div></div>`;
    const $ = (s) => root.querySelector(s);
    const body = $('.obody');
    $('[data-r=hide]').checked = st.hide;
    $('[data-r=hide]').onchange = (e) => { st.hide = e.target.checked; store.set('oms.hide', st.hide); render(); };
    $('[data-r=view]').onclick = () => { st.tableView = !st.tableView; store.set('oms.table', st.tableView); render(); };
    $('[data-r=cols]').onclick = () => {
      const isB = st.tab === 'bist';
      columnPicker('Kolonlar', isB ? BIST_COLS : TICKET_COLS, isB ? st.hidB : st.hidT, (hid) => {
        if (isB) { st.hidB = hid; store.set('oms.hidB', hid); } else { st.hidT = hid; store.set('oms.hidT', hid); }
        render();
      });
    };
    $('[data-r=all]').onclick = async () => {
      const acct = ctx.acct();
      const nB = api.orders().filter((o) => o.acct === acct && api.isActive(o)).length;
      const nT = api.tickets().filter((t) => t.acct === acct && !done(t.status)).length;
      if (!nB && !nT) { toast('Bekleyen emir yok'); return; }
      if (settings.get('confirmCancel') && !(await confirmDlg(`<b>Tümünü iptal</b><br>${acct} hesabındaki bütün bekleyen emirler (${nB} BİST emri, ${nT} ticket) iptal edilsin mi?`, { ok: 'Hepsini iptal et', cls: 'red' }))) return;
      api.tickets().filter((t) => t.acct === acct && !done(t.status)).forEach((t) => api.cancelTicket(t.id));
      api.cancelWhere((o) => o.acct === acct);
      toast('Bütün bekleyen emirler iptal edildi');
    };

    function tabs() {
      const acct = ctx.acct();
      const nT = api.tickets().filter((t) => t.acct === acct && !done(t.status)).length;
      const nB = api.orders().filter((o) => o.acct === acct && api.isActive(o)).length;
      const T = [['tickets', 'Tickets', nT], ['bist', 'BİST Emirleri', nB]];
      $('.otabs').innerHTML = T.map(([k, t, n]) => `<button role="tab" class="${st.tab === k ? 'on' : ''}" data-t="${k}">${t}${n ? `<span class="bd">${n}</span>` : ''}</button>`).join('');
      $('.otabs').querySelectorAll('[data-t]').forEach((x) => (x.onclick = () => { st.tab = x.dataset.t; store.set('oms.tab', st.tab); st.sort = { k: null, dir: 1 }; st.f = ''; st.status = ''; render(); }));
    }
    // kontrat (BİST) ya da spread (Tickets) filtresi
    function filters() {
      const isB = st.tab === 'bist';
      const name = !st.f ? 'Tümü' : isB ? api.contract(st.f)?.name : api.pairs.find((p) => String(p.id) === st.f)?.name;
      $('[data-r=fil] b').textContent = `${isB ? 'Kontrat' : 'Spread'}: ${name || 'Tümü'}`;
    }
    root.querySelector('[data-r=fil]').addEventListener('click', () => {
      const isB = st.tab === 'bist';
      const items = [{ key: '', name: 'Tümü', sub: isB ? 'Bütün kontratlar' : 'Bütün spread\'ler' },
        ...(isB ? contractItems() : api.pairs.map((p) => ({ key: String(p.id), name: p.name, sub: `${p.near} / ${p.far}` })))];
      pickList(isB ? 'Kontrat filtresi' : 'Spread filtresi', items, st.f, (k) => { st.f = k; render(); }, isB ? 'Kontrat ara…' : 'Spread ara…');
    });
    // durum özeti: dokununca o duruma süzer
    function summary(all) {
      const cnt = (s) => all.filter((r) => r.status === s).length;
      const S = [['Yeni', 'p-y'], ['Kısmi', 'p-k'], ['Gerçekleşti', 'p-o'], ['İptal', 'p-i']];
      $('[data-r=sum]').innerHTML = S.map(([s, c]) => `<button class="sumb ${c} ${st.status === s ? 'on' : ''}" data-s="${s}">${s} <b>${cnt(s)}</b></button>`).join('');
    }
    root.querySelector('[data-r=sum]').addEventListener('click', (e) => { const b = e.target.closest('[data-s]'); if (b) { st.status = st.status === b.dataset.s ? '' : b.dataset.s; render(); } });

    function render() {
      tabs();
      const narrow = root.clientWidth < 560;
      const table = st.tableView || !narrow;
      $('[data-r=view]').textContent = st.tableView ? 'Liste' : 'Tablo';
      $('[data-r=view]').style.display = narrow ? '' : 'none';
      const sc = body.scrollTop, sl = body.querySelector('.tscroll')?.scrollLeft || 0;
      const acct = ctx.acct();
      const isB = st.tab === 'bist';
      let rows = isB ? api.orders().filter((o) => o.acct === acct) : api.tickets().filter((t) => t.acct === acct);
      if (st.f) rows = rows.filter((r) => (isB ? r.sym === st.f : String(r.pair) === st.f));
      filters(); summary(rows);
      if (st.status) rows = rows.filter((r) => r.status === st.status);
      if (st.hide) rows = rows.filter((r) => !done(r.status));
      const cols = (isB ? BIST_COLS : TICKET_COLS);
      rows = sortRows(rows, st.sort, cols);
      if (!rows.length) { body.innerHTML = `<div class="ph-empty">${st.hide || st.status || st.f ? 'Bu filtrede emir yok.' : 'Emir yok.'}</div>`; return; }
      if (table) {
        const vis = cols.filter((c) => !(isB ? st.hidB : st.hidT).includes(c.k));
        body.innerHTML = `<div class="tscroll"><table class="grid oms">
          <thead>${thead(vis, st.sort).replace('</tr>', '<th class="act">İşlem</th></tr>')}</thead>
          <tbody>${rows.map((r) => `<tr class="${done(r.status) ? 'done' : 'live'}" data-id="${r.id}">${vis.map((c) => `<td class="${c.cls || ''}">${c.f ? c.f(r) : esc(r[c.k])}</td>`).join('')}
            <td class="act">${done(r.status) ? '' : `${isB && !r.leg ? '<button class="mini" data-a="edit">Düzelt</button>' : ''}<button class="mini red" data-a="cancel">İptal</button>`}</td></tr>`).join('')}</tbody></table></div>`;
        bindSort(body.querySelector('thead'), st.sort, render);
        body.querySelector('.tscroll').scrollLeft = sl;
      } else {
        body.innerHTML = `<div class="olist">${rows.map((r) => isB ? bistItem(r) : ticketItem(r)).join('')}</div>`;
      }
      body.scrollTop = sc;
    }
    const bistItem = (o) => {
      const rem = done(o.status) ? 0 : o.qty - o.filled;
      return `<div class="oit ${done(o.status) ? 'done' : 'live'} ${SC[o.status] || ''}" data-id="${o.id}">
        <div class="oit-in">
          <div class="l1">${sbox(o.side)}<b>${esc(o.sym)}</b><span>${fmtI(o.qty)} @ ${fmt(o.px, 3)}</span>${pill(o.status)}</div>
          <div class="l2">${bar(o.filled, o.qty, o.status)}<span>Gerç. <span class="${z(o.filled)}">${fmtI(o.filled)}</span></span><span>Kalan <b class="${z(rem)}">${fmtI(rem)}</b></span>
            <span class="${z(o.avg)}">Ort ${fmt(o.avg, 3)}</span><span class="t">${o.time}</span></div>
          ${o.reason || o.tid ? `<div class="l3">${[o.reason && esc(o.reason), o.tid && `T.ID ${o.tid}`, o.leg && 'Ticket bacağı'].filter(Boolean).join(' · ')}</div>` : ''}
        </div>
        ${done(o.status) ? '' : `<div class="swa">${o.leg ? '' : '<button data-a="edit">Düzelt</button>'}<button class="red" data-a="cancel">İptal</button></div>`}</div>`;
    };
    const ticketItem = (t) => {
      const rem = done(t.status) ? 0 : t.lot - t.filled;
      return `<div class="oit ${done(t.status) ? 'done' : 'live'} ${SC[t.status] || ''}" data-id="${t.id}">
        <div class="oit-in">
          <div class="l1">${sbox(t.side)}<b>${esc(t.ticker)}</b><span>${t.type} · ${fmtI(t.lot)} @ ${fmt(t.px, 3)}</span>${pill(t.status)}</div>
          <div class="l2">${bar(t.filled, t.lot, t.status)}<span>Gerç. <span class="${z(t.filled)}">${fmtI(t.filled)}</span></span><span>Kalan <b class="${z(rem)}">${fmtI(rem)}</b></span>
            <span>Cur.Spd ${fmt(curSpd(t), 3)}</span><span class="t">${t.time}</span></div>
          <div class="l3">T.ID ${t.id}${t.desc ? ' · ' + esc(t.desc) : ''} · ${esc(t.user)}</div>
        </div>
        ${done(t.status) ? '' : '<div class="swa"><button class="red" data-a="cancel">İptal</button></div>'}</div>`;
    };

    // ---- eylemler ----
    async function act(a, id) {
      const isB = st.tab === 'bist';
      if (a === 'cancel') {
        const ok = isB ? api.cancelOrder(id) : api.cancelTicket(id);
        toast(ok ? 'İptal edildi' : 'İptal edilemedi');
        if (ok) buzz('warn');
      } else if (a === 'edit') editOrder(id);
      else if (a === 'detail') detail(id);
    }
    function editOrder(id) {
      const o = api.orders().find((x) => x.id === id);
      if (!o) return;
      const c = api.contract(o.sym);
      const b = api.book(o.sym);
      let idx = o.idx, qty = o.qty;
      const el = h(`<div class="frm">
        <div class="mut">${esc(o.sym)} · ${o.side === 'B' ? 'Alış' : 'Satış'} · Gerç. ${o.filled}</div>
        <label>Fiyat<div class="stp2"><button data-p="-1">−</button><b data-v="px"></b><button data-p="1">+</button></div></label>
        <label>Lot<div class="stp2"><button data-q="-1">−</button><b data-v="q"></b><button data-q="1">+</button></div></label>
        <button class="btn blue wide" data-ok>Düzelt</button></div>`);
      const upd = () => { el.querySelector('[data-v=px]').textContent = fmt(b.px(idx), c.dec); el.querySelector('[data-v=q]').textContent = qty; };
      el.querySelectorAll('[data-p]').forEach((x) => (x.onclick = () => { idx += +x.dataset.p; upd(); }));
      el.querySelectorAll('[data-q]').forEach((x) => (x.onclick = () => { qty = Math.max(o.filled + 1, qty + +x.dataset.q); upd(); }));
      upd();
      const sh = sheet('Emri düzelt', el);
      el.querySelector('[data-ok]').onclick = () => { api.modifyOrder(id, { idx, qty }); sh.close(); toast('Emir düzeltildi'); };
    }
    function detail(id) {
      const isB = st.tab === 'bist';
      const r = (isB ? api.orders() : api.tickets()).find((x) => x.id === id);
      if (!r) return;
      const cols = isB ? BIST_COLS : TICKET_COLS;
      const legs = isB ? [] : api.orders().filter((o) => o.tid === r.id);
      const legT = legs.length ? `<div class="pgt">BACAKLAR (BİST EMİRLERİ)</div><div class="tscroll"><table class="grid"><tr><th>Sembol</th><th>Yön</th><th class="n">Lot</th><th class="n">Gerç.</th><th class="n">Fiyat</th><th>Durum</th></tr>
        ${legs.map((o) => `<tr><td>${esc(o.sym)}</td><td>${sbox(o.side)}</td><td class="n">${fmtI(o.qty)}</td><td class="n">${bar(o.filled, o.qty, o.status)}${fmtI(o.filled)}</td><td class="n">${fmt(o.px, 3)}</td><td>${pill(o.status)}</td></tr>`).join('')}</table></div>` : '';
      const el = h(`<div><table class="kv">${cols.map((c) => `<tr><th>${esc(c.t)}</th><td>${c.f ? c.f(r) : esc(r[c.k])}</td></tr>`).join('')}</table>${legT}
        ${done(r.status) ? '' : `<div class="row2">${isB && !r.leg ? '<button class="btn" data-a="edit">Düzelt</button>' : ''}<button class="btn red" data-a="cancel">İptal</button></div>`}</div>`);
      const sh = sheet(isB ? `Emir ${r.id}` : `Ticket ${r.id}`, el);
      el.querySelectorAll('[data-a]').forEach((x) => (x.onclick = () => { sh.close(); act(x.dataset.a, id); }));
    }
    body.addEventListener('click', (e) => {
      const btn = e.target.closest('[data-a]');
      const row = e.target.closest('[data-id]');
      if (!row || Date.now() - (st.swT || 0) < 450) return;
      const id = +row.dataset.id;
      if (btn) { act(btn.dataset.a, id); return; }
      if (row.classList.contains('sw')) { row.classList.remove('sw'); return; }
      if (!e.target.closest('th')) detail(id);
    });

    // ---- sola kaydırma (liste görünümü) ----
    let sw = null;
    body.addEventListener('pointerdown', (e) => {
      const it = e.target.closest('.oit');
      if (!it || e.target.closest('button')) return;
      sw = { it, x: e.clientX, y: e.clientY };
    });
    body.addEventListener('pointermove', (e) => {
      if (!sw) return;
      const dx = e.clientX - sw.x, dy = e.clientY - sw.y;
      if (Math.abs(dy) > 20) { sw = null; return; }
      if (dx < -40 && sw.it.querySelector('.swa')) {
        body.querySelectorAll('.oit.sw').forEach((x) => x !== sw.it && x.classList.remove('sw'));
        sw.it.classList.add('sw'); st.swiped = +sw.it.dataset.id; st.swT = Date.now(); sw = null;
      } else if (dx > 40) { sw.it.classList.remove('sw'); st.swiped = null; st.swT = Date.now(); sw = null; }
    });
    body.addEventListener('pointerup', () => (sw = null));

    const rerender = () => {
      render();
      if (st.swiped) body.querySelector(`.oit[data-id="${st.swiped}"]`)?.classList.add('sw');
    };
    render();
    ctx.on('orders', rerender);
    ctx.on('acct', rerender);
    ctx.on('resize', rerender);
    let n = 0;
    ctx.on('tick', () => { if (st.tab === 'tickets' && ++n % 3 === 0) rerender(); });
  },
};

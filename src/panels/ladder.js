// Ladder (MD Trader tarzı): SPREAD masaüstü Ladder'ının mobil karşılığı.
// Kolonlar: Alışım / Alış / Fiyat / Satış / Satışım (masaüstündeki gibi).
// Dokunma: emir yalnızca boş emir kolonlarından girer: Alışım = o fiyattan alış, Satışım = o fiyattan satış
// (Onaysız kapalıysa onay sorulur; o hücre sarı yanar). Alış/Satış derinlik hücrelerine dokunmak emir göndermez.
// Kendi emirleri Alışım/Satışım hücresini dolduran düz blok: kalan lot, birden çok emir varsa adedi, kısmi dolumda alt çizgi.
// Fiyat = hızlı emir menüsü, çift dokunma = ortala, kendi emrini basılı tut + sürükle = taşı (onaysız).
// Üstte: kontrat kutusu (yazdıkça süzülen liste), Onaysız, miktar ve 1/5/10/50, Boş kademeleri göster; ince bilgi satırı:
// son fiyat, Lot (son işlemin miktarı; fiyat yükseldiyse yeşil, düştüyse kırmızı), değişim, net pozisyon (long mavi / short kırmızı), VWAP.
// Altta: emir sayılı Alışları / Tümünü / Satışları iptal, VWAP, Ortala.
import { api } from '../api.js';
import { fmt, fmtI, esc, store, h, sheet, confirmDlg, toast, buzz, settings } from '../ui.js';
import { pickContract } from './common.js';

const RANGE = 30;
const big = (v) => (v >= 1e6 ? fmt(v / 1e6, 1) + 'M' : v >= 1e4 ? fmt(v / 1e3, 1) + 'K' : fmtI(v));

export default {
  id: 'ladder', title: 'Ladder', group: 'PİYASA',
  mount(root, ctx) {
    const st = {
      sym: ctx.opts?.sym || (api.contract(store.get('ladder.sym', '')) ? store.get('ladder.sym') : 'F_USDTRY1226'),
      qty: store.get('ladder.qty', 1),
      ony: store.get('ladder.ony', false),
      empty: store.get('ladder.empty', true),
      center: null, sel: null, drag: null, pop: null, pend: null, lastTap: 0,
    };
    const c = () => api.contract(st.sym);
    const b = () => api.book(st.sym);

    root.innerHTML = `<div class="lad-p">
      <div class="ltb">
        <button class="cbx" data-r="pick" aria-label="Kontrat seç"><span data-r="sy"></span><i>▾</i></button>
        <label class="ony"><input type="checkbox" data-r="ony"> Onaysız</label>
      </div>
      <div class="ltb">
        <input class="qi" data-r="qty" type="number" inputmode="numeric" min="1" aria-label="Miktar">
        ${[1, 5, 10, 50].map((q) => `<button class="qb" data-q="${q}">${q}</button>`).join('')}
        <button class="bks" data-r="empty">Boş kademeleri göster</button>
      </div>
      <div class="hdr">
        <span>Son <b data-r="last"></b></span>
        <span>Lot <i class="ltq" data-r="ltq"></i></span>
        <span>Değ. <b data-r="chg"></b></span>
        <span class="npos" data-r="npos">Net Poz <b></b></span>
        <span>VWAP <b data-r="vwap"></b></span>
      </div>
      <div class="lad-wrap">
        <table class="ol"><colgroup><col style="width:19%"><col style="width:21%"><col style="width:20%"><col style="width:21%"><col style="width:19%"></colgroup>
          <thead><tr><th>Alışım</th><th>Alış</th><th>Fiyat</th><th>Satış</th><th>Satışım</th></tr></thead><tbody></tbody></table>
      </div>
      <div class="lbb">
        <button class="d" data-x="B">Alışları iptal<i data-n="B"></i></button><button class="w" data-x="A">Tümünü iptal<i data-n="A"></i></button><button class="r" data-x="S">Satışları iptal<i data-n="S"></i></button>
        <button class="w ort" data-r="center">Ortala</button>
      </div></div>`;
    const $ = (s) => root.querySelector(s);
    const wrap = $('.lad-wrap'), tbody = $('tbody');
    const qIn = $('[data-r=qty]'), onyIn = $('[data-r=ony]'), emptyB = $('[data-r=empty]');

    const syncTop = () => {
      $('[data-r=sy]').textContent = c().sym;
      qIn.value = st.qty; onyIn.checked = st.ony; emptyB.classList.toggle('on', st.empty);
      root.querySelectorAll('[data-q]').forEach((x) => x.classList.toggle('on', +x.dataset.q === st.qty));
      ctx.setTitle(`Ladder · ${st.sym}`);
      root.querySelector('.lad-p').classList.toggle('dense', settings.get('dense'));
    };
    const setSym = (s) => { if (s === st.sym) return; st.sym = s; store.set('ladder.sym', s); st.center = null; st.sel = null; closePop(); syncTop(); render(true); buzz(); };
    $('[data-r=pick]').onclick = () => pickContract(st.sym, setSym);
    $('[data-r=npos]').onclick = () => ctx.open('positions');
    const setQty = (v) => { st.qty = Math.max(1, Math.round(+v || 1)); store.set('ladder.qty', st.qty); qIn.value = st.qty; root.querySelectorAll('[data-q]').forEach((x) => x.classList.toggle('on', +x.dataset.q === st.qty)); };
    qIn.oninput = () => setQty(qIn.value);
    root.querySelectorAll('[data-q]').forEach((x) => (x.onclick = () => { setQty(+x.dataset.q); buzz(); }));
    onyIn.onchange = () => { st.ony = onyIn.checked; store.set('ladder.ony', st.ony); if (st.ony) toast('Onaysız açık: emirler onay sorulmadan gider'); };
    emptyB.onclick = () => { st.empty = !st.empty; store.set('ladder.empty', st.empty); emptyB.classList.toggle('on', st.empty); render(true); };
    $('[data-r=center]').onclick = () => { st.center = null; render(true); buzz(); };

    const mine = () => api.orders().filter((o) => o.acct === ctx.acct() && o.sym === st.sym && api.isActive(o) && o.idx != null);

    function rows() {
      const bk = b();
      const mid = Math.round((bk.bidIdx + bk.askIdx) / 2);
      if (st.center == null || bk.askIdx > st.center + RANGE - 6 || bk.bidIdx < st.center - RANGE + 6) st.center = mid;
      const my = mine();
      const out = [];
      for (let i = st.center + RANGE; i >= st.center - RANGE; i--) {
        const bq = bk.bids.get(i), aq = bk.asks.get(i);
        const mb = my.filter((o) => o.side === 'B' && o.idx === i), ms = my.filter((o) => o.side === 'S' && o.idx === i);
        if (!st.empty && !bq && !aq && !mb.length && !ms.length) continue;
        out.push({ i, bq, aq, mb, ms });
      }
      return { out, bk };
    }
    const chip = (list, side, i) => {
      if (!list.length) return '';
      const q = list.reduce((s, o) => s + o.qty - o.filled, 0);
      const tot = list.reduce((s, o) => s + o.qty, 0), fil = list.reduce((s, o) => s + o.filled, 0);
      const pct = tot ? Math.round((fil / tot) * 100) : 0;
      return `<span class="own ${side === 'B' ? 'ob' : 'os'}" data-own="${side}" data-i="${i}" title="${list.length} emir, kalan ${q}">`
        + `<b>${fmtI(q)}</b>${list.length > 1 ? `<em>×${list.length}</em>` : ''}${pct ? `<i class="fb" style="width:${pct}%"></i>` : ''}</span>`;
    };
    function pos() {
      const p = api.symPos(ctx.acct())[st.sym];
      if (!p || !p.qty) return { qty: 0, avg: 0, open: 0 };
      const avg = p.cost / Math.abs(p.qty);
      return { qty: p.qty, avg, open: (b().px(b().last) - avg) * p.qty * c().mult };
    }
    function header(bk, d) {
      const p = pos();
      const np = $('[data-r=npos]');
      np.className = 'npos ' + (p.qty > 0 ? 'long' : p.qty < 0 ? 'short' : '');
      $('[data-r=vwap]').textContent = fmt(bk.vwap, d);
      np.querySelector('b').textContent = (p.qty > 0 ? '+' : '') + fmtI(p.qty);
      const last = bk.px(bk.last), ch = last - bk.prevClose, pct = bk.prevClose ? (ch / bk.prevClose) * 100 : 0;
      $('[data-r=last]').textContent = fmt(last, d);
      const L = $('[data-r=ltq]'); L.textContent = fmtI(bk.ltq || 0); L.className = 'ltq ' + (bk.ltqDir > 0 ? 'up' : bk.ltqDir < 0 ? 'dn' : 'eq');
      const C = $('[data-r=chg]'); C.textContent = `${ch > 0 ? '+' : ''}${fmt(pct, 2)}%`; C.className = ch > 0 ? 'pos' : ch < 0 ? 'neg' : '';
      const my = mine();
      const n = { B: my.filter((o) => o.side === 'B').length, S: my.filter((o) => o.side === 'S').length };
      n.A = n.B + n.S;
      root.querySelectorAll('[data-n]').forEach((x) => { const v = n[x.dataset.n]; x.textContent = v ? ` (${v})` : ''; });
      return p;
    }
    function render(scroll) {
      if (st.drag) return;
      const { out, bk } = rows();
      const d = c().dec;
      const p = header(bk, d);
      const avgIdx = p.qty ? Math.round(p.avg / c().tick) : null;
      tbody.innerHTML = out.map((r) => {
        const pend = st.pend && st.pend.i === r.i ? st.pend.side : '';
        const cls = [r.i === bk.askIdx ? 'sep bestask' : '', r.i === bk.bidIdx ? 'bbr' : '', r.i < bk.askIdx && r.i > bk.bidIdx ? 'insp' : '',
          r.i === st.sel ? 'sel' : '', r.i === bk.last ? 'lt' : '', r.i === avgIdx ? 'avg' : ''].join(' ');
        const bc = r.bq ? `<td class="${r.i === bk.bidIdx ? 'bb' : 'b'}"><small>${r.bq.n}</small>${fmtI(r.bq.q)}</td>` : `<td class="e"></td>`;
        const ac = r.aq ? `<td class="${r.i === bk.askIdx ? 'ab' : 'a'}">${fmtI(r.aq.q)}<small>${r.aq.n}</small></td>` : `<td class="e"></td>`;
        const mc = (list, sd) => `<td class="m${list.length ? ' has' : ''}${pend === sd ? ' pend' : ''}" data-c="${sd}">${chip(list, sd, r.i)}</td>`;
        return `<tr data-i="${r.i}" class="${cls}">${mc(r.mb, 'B')}${bc}<td class="p">${fmt(bk.px(r.i), d)}</td>${ac}${mc(r.ms, 'S')}</tr>`;
      }).join('');
      if (scroll) {
        const mid = Math.round((bk.bidIdx + bk.askIdx) / 2);
        const tr = tbody.querySelector(`tr[data-i="${bk.askIdx}"]`) || tbody.querySelector(`tr[data-i="${mid}"]`);
        if (tr) wrap.scrollTop = tr.offsetTop - wrap.clientHeight / 2 + tr.offsetHeight;
      }
      if (st.pop) placePop();
    }

    // ---- emir gönderme ----
    async function send(side, i, qty = st.qty, viaPop = false) {
      const bk = b();
      const px = fmt(bk.px(i), c().dec);
      if (!st.ony && !viaPop) {
        st.pend = { i, side }; render();
        const ok = await confirmDlg(`<span class="${side === 'B' ? 'yb' : 'ys'}">${side === 'B' ? 'ALIŞ' : 'SATIŞ'}</span> ${fmtI(qty)} × ${esc(st.sym)} @ <b>${px}</b><div class="mut">Hesap ${ctx.acct()}${api.live ? '' : ' · DEMO, gerçek emir gitmez'}</div>`, { ok: 'Gönder', cls: side === 'B' ? 'blue' : 'red' });
        st.pend = null;
        if (!ok) { render(); return; }
      }
      const o = api.sendOrder({ acct: ctx.acct(), sym: st.sym, side, qty, idx: i });
      buzz(o.status === 'Gerçekleşti' ? 'heavy' : 'light');
      toast(`${side === 'B' ? 'Alış' : 'Satış'} ${fmtI(qty)} @ ${px} · ${o.status}`, side === 'B' ? 'blue' : 'red');
      render();
    }

    // ---- hızlı emir menüsü (fiyata dokununca) ----
    function closePop() { st.pop?.el.remove(); st.pop = null; }
    function placePop() {
      const tr = tbody.querySelector(`tr[data-i="${st.pop.i}"]`);
      if (!tr) { closePop(); return; }
      st.pop.el.style.top = tr.offsetTop + tr.offsetHeight + 2 + 'px';
    }
    function openPop(i) {
      closePop();
      let q = st.qty;
      const bk = b(), bq = bk.bids.get(i), aq = bk.asks.get(i);
      const mq = (sd) => mine().filter((o) => o.side === sd && o.idx === i).reduce((s2, o) => s2 + o.qty - o.filled, 0);
      const el = h(`<div class="pop"><div class="h"><b>${fmt(b().px(i), c().dec)}</b><span>${esc(c().name)}</span><button class="x" aria-label="Kapat">✕</button></div>
        <div class="lv"><span>Alış <b>${bq ? fmtI(bq.q) : '–'}</b>${bq ? ` <small>(${bq.n} emir)</small>` : ''}</span><span>Satış <b>${aq ? fmtI(aq.q) : '–'}</b>${aq ? ` <small>(${aq.n} emir)</small>` : ''}</span>
          ${mq('B') || mq('S') ? `<span class="mine">Sizin: ${mq('B') ? `<b class="yb">+${mq('B')}</b>` : ''} ${mq('S') ? `<b class="ys">−${mq('S')}</b>` : ''}</span>` : ''}</div>
        <div class="r"><button class="buy">AL</button><button class="sell">SAT</button></div>
        <div class="stp">Miktar <button data-d="-1">−</button><b>${q}</b><button data-d="1">+</button>${[5, 10].map((v) => `<button class="qx" data-s="${v}">${v}</button>`).join('')}<span class="mut">Dokununca gider</span></div></div>`);
      const qb = el.querySelector('.stp b');
      el.querySelectorAll('[data-d]').forEach((x) => (x.onclick = () => { q = Math.max(1, q + +x.dataset.d); qb.textContent = q; }));
      el.querySelectorAll('[data-s]').forEach((x) => (x.onclick = () => { q = +x.dataset.s; qb.textContent = q; }));
      el.querySelector('.x').onclick = closePop;
      el.querySelector('.buy').onclick = () => { closePop(); send('B', i, q, true); };
      el.querySelector('.sell').onclick = () => { closePop(); send('S', i, q, true); };
      wrap.append(el);
      st.pop = { el, i };
      placePop();
    }

    // ---- kendi emri: dokun = menü, basılı tut + sürükle = taşı ----
    function ownMenu(side, i) {
      const list = mine().filter((o) => o.side === side && o.idx === i);
      if (!list.length) return;
      const d = c().dec;
      const body = h(`<div class="ownm">
        <div class="mut">${side === 'B' ? 'Alış' : 'Satış'} emirleriniz @ ${fmt(b().px(i), d)} (${list.length})</div>
        <div class="row2"><button class="btn" data-m="1">▲ 1 kademe yukarı</button><button class="btn" data-m="-1">▼ 1 kademe aşağı</button></div>
        <button class="btn ${side === 'B' ? 'blue' : 'red'} wide" data-m="add">Bu fiyata ${fmtI(st.qty)} lot daha ${side === 'B' ? 'al' : 'sat'}</button>
        <button class="btn red wide" data-m="x">İptal et</button>
        <div class="mut sm">İpucu: emri basılı tutup yukarı/aşağı sürükleyerek de taşıyabilirsiniz.</div></div>`);
      const sh = sheet('Emri taşı / iptal', body);
      body.querySelectorAll('[data-m]').forEach((x) => (x.onclick = () => {
        if (x.dataset.m === 'add') { sh.close(); send(side, i); return; }
        if (x.dataset.m === 'x') list.forEach((o) => api.cancelOrder(o.id));
        else list.forEach((o) => api.modifyOrder(o.id, { idx: o.idx + +x.dataset.m }));
        sh.close(); render();
      }));
    }
    tbody.addEventListener('pointerdown', (e) => {
      const ch = e.target.closest('.own');
      if (!ch) return;
      e.preventDefault();
      st.drag = { side: ch.dataset.own, from: +ch.dataset.i, y: e.clientY, moved: false, to: null, ptr: e.pointerId };
      try { ch.setPointerCapture(e.pointerId); } catch { /* yok */ }
      closePop();
    });
    tbody.addEventListener('pointermove', (e) => {
      const d = st.drag;
      if (!d) return;
      if (!d.moved && Math.abs(e.clientY - d.y) < 8) return;
      d.moved = true;
      // kenara yakınsa kaydır
      const r = wrap.getBoundingClientRect();
      if (e.clientY < r.top + 30) wrap.scrollTop -= 12; else if (e.clientY > r.bottom - 30) wrap.scrollTop += 12;
      const el = document.elementFromPoint(r.left + r.width / 2, e.clientY);
      const tr = el?.closest?.('tr[data-i]');
      tbody.querySelectorAll('tr.drop').forEach((x) => x.classList.remove('drop', 'dropb', 'drops'));
      if (tr && tbody.contains(tr)) { tr.classList.add('drop', d.side === 'B' ? 'dropb' : 'drops'); d.to = +tr.dataset.i; }
    });
    const endDrag = (cancel) => {
      const d = st.drag;
      if (!d) return;
      st.drag = null;
      st.noClick = Date.now();
      tbody.querySelectorAll('tr.drop').forEach((x) => x.classList.remove('drop', 'dropb', 'drops'));
      if (cancel) { render(); return; }
      if (!d.moved) { render(); ownMenu(d.side, d.from); return; }
      if (d.to != null && d.to !== d.from) {
        const list = mine().filter((o) => o.side === d.side && o.idx === d.from);
        list.forEach((o) => api.modifyOrder(o.id, { idx: d.to }));
        toast(`Emir taşındı: ${fmt(b().px(d.to), c().dec)}`); buzz();
      }
      render();
    };
    tbody.addEventListener('pointerup', () => endDrag(false));
    tbody.addEventListener('pointercancel', () => endDrag(true));

    tbody.addEventListener('click', (e) => {
      if (e.target.closest('.own') || Date.now() - (st.noClick || 0) < 450) return;
      const tr = e.target.closest('tr[data-i]');
      const td = e.target.closest('td');
      if (!tr || !td) return;
      const i = +tr.dataset.i;
      // Emir yalnızca boş emir kolonlarından: Alışım = alış, Satışım = satış. Derinlik hücreleri (Alış/Satış) emir göndermez.
      const col = td.cellIndex;
      if (col === 0) { st.sel = i; send('B', i); return; }
      if (col === 4) { st.sel = i; send('S', i); return; }
      if (col === 1 || col === 3) return;
      // Fiyat: hızlı emir menüsü; iki kez hızlı dokunma = ortala
      const nowT = Date.now(), dbl = nowT - st.lastTap < 320;
      st.lastTap = nowT;
      if (dbl) { closePop(); st.center = null; render(true); buzz(); return; }
      st.sel = i; render(); openPop(i);
    });

    // ---- alt bar ----
    root.querySelectorAll('[data-x]').forEach((x) => (x.onclick = async () => {
      const k = x.dataset.x;
      const n = mine().filter((o) => k === 'A' || o.side === k).length;
      if (!n) { toast('Bekleyen emir yok'); return; }
      const label = k === 'A' ? 'bütün' : k === 'B' ? 'alış' : 'satış';
      if (settings.get('confirmCancel') && !(await confirmDlg(`${esc(st.sym)} kontratındaki ${n} ${label} emriniz iptal edilsin mi?`, { ok: 'İptal et', cls: 'red' }))) return;
      buzz('warn');
      api.cancelWhere((o) => o.acct === ctx.acct() && o.sym === st.sym && o.idx != null && (k === 'A' || o.side === k));
      render();
    }));

    syncTop();
    render(true);
    ctx.on('tick', () => render());
    ctx.on('orders', () => render());
    ctx.on('acct', () => render());
    ctx.on('pos', () => render());
    ctx.on('settings', () => { syncTop(); render(); });
    return () => closePop();
  },
};

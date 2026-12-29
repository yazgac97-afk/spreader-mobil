// Ladder: masaüstündeki Ladder'ın birebir mobil karşılığı.
// Alışım / Alış / Fiyat / Satış / Satışım kolonları, Onaysız, hızlı miktarlar, Boş kademeleri göster,
// alt bar: Alışları iptal, Tümünü iptal, Satışları iptal, VWAP, Ortala.
// Dokunma: Alışım hücresi = alış emri, Satışım hücresi = satış emri, Fiyat = hızlı emir menüsü,
// kendi emrinizi basılı tutup sürükleyerek başka kademeye taşırsınız (onay sorulmaz).
import { api } from '../api.js';
import { fmt, fmtI, esc, store, h, sheet, confirmDlg, toast, buzz, settings } from '../ui.js';

const RANGE = 30;

export default {
  id: 'ladder', title: 'Ladder', group: 'PİYASA',
  mount(root, ctx) {
    const st = {
      sym: ctx.opts?.sym || (api.contract(store.get('ladder.sym', '')) ? store.get('ladder.sym') : 'F_USDTRY1226'),
      qty: store.get('ladder.qty', 1),
      ony: store.get('ladder.ony', false),
      empty: store.get('ladder.empty', true),
      center: null, sel: null, drag: null, pop: null,
    };
    const c = () => api.contract(st.sym);
    const b = () => api.book(st.sym);

    root.innerHTML = `<div class="lad-p">
      <div class="lhead">
        <div class="chips" data-r="sym" role="tablist" aria-label="Kontrat">${api.contracts.map((x) => `<button class="chip" data-sym="${x.sym}" role="tab">${esc(x.name)}</button>`).join('')}</div>
        <div class="qcard" data-r="info" title="Pozisyonlara git">
          <div class="qc-top">
            <div class="qc-l"><span class="qc-n" data-r="nm"></span><span class="qc-last" data-r="last"></span></div>
            <div class="qc-r">
              <div class="qc-ba"><span class="qc-bid"><i>Alış</i><b data-r="bid"></b><small data-r="bq"></small></span><span class="qc-ask"><i>Satış</i><b data-r="ask"></b><small data-r="aq"></small></span></div>
              <div class="qc-meta"><span>Spread <b data-r="spr"></b></span><span>VWAP <b data-r="vwap"></b></span></div>
            </div>
          </div>
          <div class="qc-pos" data-r="pos"></div>
        </div>
        <div class="ltools">
          <div class="qstep"><button data-dq="-1" aria-label="Azalt">−</button><input class="qi" data-r="qty" type="number" inputmode="numeric" min="1" aria-label="Miktar"><button data-dq="1" aria-label="Artır">+</button></div>
          <div class="seg qseg">${[1, 5, 10, 50].map((q) => `<button data-q="${q}">${q}</button>`).join('')}</div>
        </div>
        <div class="ltools2">
          <label class="tgl"><input type="checkbox" class="sw" data-r="ony"><span>Onaysız</span></label>
          <label class="tgl"><input type="checkbox" class="sw" data-r="empty"><span>Boş kademeleri göster</span></label>
        </div>
      </div>
      <div class="lad-box">
        <div class="lad-wrap">
          <table class="ol"><colgroup><col style="width:18%"><col style="width:22%"><col style="width:20%"><col style="width:22%"><col style="width:18%"></colgroup>
            <thead><tr><th>Alışım</th><th>Alış</th><th>Fiyat</th><th>Satış</th><th>Satışım</th></tr></thead><tbody></tbody></table>
        </div>
        <button class="fab" data-r="center" aria-label="Ortala">⊙ Ortala</button>
      </div>
      <div class="lbb">
        <button class="d" data-x="B">Alışları iptal</button><button class="w" data-x="A">Tümünü iptal</button><button class="r" data-x="S">Satışları iptal</button>
      </div></div>`;
    const $ = (s) => root.querySelector(s);
    const wrap = $('.lad-wrap'), tbody = $('tbody');
    const qIn = $('[data-r=qty]'), onyIn = $('[data-r=ony]'), emptyIn = $('[data-r=empty]');

    const syncTop = () => {
      root.querySelectorAll('[data-sym]').forEach((x) => x.classList.toggle('on', x.dataset.sym === st.sym));
      qIn.value = st.qty; onyIn.checked = st.ony; emptyIn.checked = st.empty;
      root.querySelectorAll('[data-q]').forEach((x) => x.classList.toggle('on', +x.dataset.q === st.qty));
      ctx.setTitle(`Ladder · ${st.sym}`);
      root.querySelector('.lad-p').classList.toggle('dense', settings.get('dense'));
    };
    root.querySelectorAll('[data-sym]').forEach((x) => (x.onclick = () => {
      if (x.dataset.sym === st.sym) return;
      st.sym = x.dataset.sym; store.set('ladder.sym', st.sym); st.center = null; st.sel = null; st.prev = null; closePop(); syncTop(); render(true); buzz();
    }));
    $('[data-r=info]').onclick = () => ctx.open('positions');
    const setQty = (v) => { st.qty = Math.max(1, Math.round(+v || 1)); store.set('ladder.qty', st.qty); qIn.value = st.qty; root.querySelectorAll('[data-q]').forEach((x) => x.classList.toggle('on', +x.dataset.q === st.qty)); };
    qIn.oninput = () => setQty(qIn.value);
    root.querySelectorAll('[data-dq]').forEach((x) => (x.onclick = () => { setQty(st.qty + +x.dataset.dq); buzz(); }));
    root.querySelectorAll('[data-q]').forEach((x) => (x.onclick = () => { setQty(+x.dataset.q); buzz(); }));
    onyIn.onchange = () => { st.ony = onyIn.checked; store.set('ladder.ony', st.ony); if (st.ony) toast('Onaysız açık: emirler onay sorulmadan gider'); };
    emptyIn.onchange = () => { st.empty = emptyIn.checked; store.set('ladder.empty', st.empty); render(true); };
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
      return `<span class="own ${side === 'B' ? 'ob' : 'os'}" data-own="${side}" data-i="${i}">${side === 'B' ? '+' : '−'}${fmtI(q)}<span class="ar">⋮⋮</span></span>`;
    };
    function pos() {
      const p = api.symPos(ctx.acct())[st.sym];
      if (!p || !p.qty) return { qty: 0, avg: 0, open: 0 };
      const avg = p.cost / Math.abs(p.qty);
      return { qty: p.qty, avg, open: (b().px(b().last) - avg) * p.qty * c().mult };
    }
    function info(bk, d) {
      const p = pos();
      const my = mine();
      const nb = my.filter((o) => o.side === 'B').length, ns = my.filter((o) => o.side === 'S').length;
      const last = bk.last;
      const dir = st.prev == null || st.prev === last ? (st.dir || '') : last > st.prev ? 'up' : 'dn';
      st.dir = dir; st.prev = last;
      $('[data-r=nm]').textContent = c().name;
      const L = $('[data-r=last]'); L.textContent = fmt(bk.px(last), d); L.className = 'qc-last ' + dir;
      $('[data-r=bid]').textContent = fmt(bk.px(bk.bidIdx), d); $('[data-r=bq]').textContent = fmtI(bk.bids.get(bk.bidIdx)?.q || 0);
      $('[data-r=ask]').textContent = fmt(bk.px(bk.askIdx), d); $('[data-r=aq]').textContent = fmtI(bk.asks.get(bk.askIdx)?.q || 0);
      $('[data-r=spr]').textContent = `${bk.askIdx - bk.bidIdx} tick`;
      $('[data-r=vwap]').textContent = fmt(bk.vwap, d);
      const kz = Math.abs(p.open) < 0.005 ? '<span class="z">0.00</span>' : `<span class="${p.open > 0 ? 'pos' : 'neg'}">${p.open > 0 ? '+' : ''}${fmt(p.open, 2)}</span>`;
      $('[data-r=pos]').innerHTML = `<span class="pchip ${p.qty > 0 ? 'l' : p.qty < 0 ? 's' : ''}">Poz <b>${p.qty > 0 ? '+' : ''}${fmtI(p.qty)}</b>${p.qty ? ` @ ${fmt(p.avg, d)}` : ''}</span>
        <span>K/Z ${kz}</span><span>Bekleyen <b class="yb">${nb}</b> / <b class="ys">${ns}</b></span><span class="go">›</span>`;
      return p;
    }
    function render(scroll) {
      if (st.drag) return;
      const { out, bk } = rows();
      const d = c().dec;
      const p = info(bk, d);
      const avgIdx = p.qty ? Math.round(p.avg / c().tick) : null;
      const mx = Math.max(1, ...out.map((r) => Math.max(r.bq?.q || 0, r.aq?.q || 0)));
      const w = (q) => Math.max(6, Math.round(Math.sqrt(q / mx) * 100));
      tbody.innerHTML = out.map((r) => {
        const cls = [r.i === bk.askIdx ? 'sep bestask' : '', r.i === bk.bidIdx ? 'bbr' : '', r.i < bk.askIdx && r.i > bk.bidIdx ? 'insp' : '',
          r.i === st.sel ? 'sel' : '', r.i === bk.last ? 'lt' : '', r.i === avgIdx ? (p.qty > 0 ? 'avg avgl' : 'avg avgs') : ''].join(' ');
        const bc = r.bq ? `<td class="${r.i === bk.bidIdx ? 'bb' : 'b'}" style="--w:${w(r.bq.q)}%"><small>${r.bq.n}</small>${fmtI(r.bq.q)}</td>` : '<td class="e"></td>';
        const ac = r.aq ? `<td class="${r.i === bk.askIdx ? 'ab' : 'a'}" style="--w:${w(r.aq.q)}%">${fmtI(r.aq.q)}<small>${r.aq.n}</small></td>` : '<td class="e"></td>';
        return `<tr data-i="${r.i}" class="${cls}"><td class="m" data-c="B">${chip(r.mb, 'B', r.i)}</td>${bc}<td class="p"><span>${fmt(bk.px(r.i), d)}</span></td>${ac}<td class="m" data-c="S">${chip(r.ms, 'S', r.i)}</td></tr>`;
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
        const ok = await confirmDlg(`<span class="${side === 'B' ? 'yb' : 'ys'}">${side === 'B' ? 'ALIŞ' : 'SATIŞ'}</span> ${fmtI(qty)} × ${esc(st.sym)} @ <b>${px}</b><div class="mut">Hesap ${ctx.acct()} · ${api.live ? '' : 'DEMO, gerçek emir gitmez'}</div>`, { ok: 'Gönder', cls: side === 'B' ? 'blue' : 'red' });
        if (!ok) return;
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
        <button class="btn red wide" data-m="x">İptal et</button>
        <div class="mut sm">İpucu: emri basılı tutup yukarı/aşağı sürükleyerek de taşıyabilirsiniz.</div></div>`);
      const sh = sheet('Emri taşı / iptal', body);
      body.querySelectorAll('[data-m]').forEach((x) => (x.onclick = () => {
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
      if (!tr) return;
      const i = +tr.dataset.i;
      const td = e.target.closest('td');
      st.sel = i;
      if (td.classList.contains('p')) { render(); openPop(i); return; }
      if (td.dataset.c === 'B') send('B', i);
      else if (td.dataset.c === 'S') send('S', i);
      else render();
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

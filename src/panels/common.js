// Ekranların ortak parçaları: kontrat seçici düğmesi ve emir bileti.
import { api } from '../api.js';
import { fmt, fmtI, esc, h, sheet, confirmDlg, toast, buzz, pickList, store } from '../ui.js';

// Kontrat listesi (son fiyat ve günlük değişimle)
export function contractItems() {
  return api.contracts.map((c) => {
    const b = api.book(c.sym), last = b.px(b.last), ch = b.prevClose ? ((last - b.prevClose) / b.prevClose) * 100 : 0;
    return { key: c.sym, name: c.name, sub: c.sym, right: `${fmt(last, c.dec)} <i>${ch > 0 ? '+' : ''}${fmt(ch, 2)}%</i>`, rightCls: ch > 0 ? 'pos' : ch < 0 ? 'neg' : '' };
  });
}
export function pickContract(current, onPick) { pickList('Kontrat seç', contractItems(), current, onPick); }

// Emir bileti: Alış/Satış, Limit/Piyasa, fiyat ve miktar. Onaysız kapalıysa gönderimden önce onay sorulur.
export function orderTicket(ctx, { sym, side = 'B', idx = null, qty = null }) {
  const c = api.contract(sym), b = api.book(sym);
  let sd = side, type = 'LMT', i = idx ?? (side === 'B' ? b.bidIdx : b.askIdx), q = qty ?? store.get('ladder.qty', 1);
  const ony = () => store.get('ladder.ony', false);
  const el = h(`<div class="tkt">
    <div class="tk-hd"><b>${esc(c.name)}</b><span class="mut">${esc(c.sym)}</span><span class="tk-mk"></span></div>
    <div class="seg wide tk-side"><button data-sd="B">ALIŞ</button><button data-sd="S">SATIŞ</button></div>
    <div class="seg wide tk-type"><button data-ty="LMT">Limit</button><button data-ty="MKT">Piyasa</button></div>
    <label class="tk-l">Fiyat</label><div class="stp2 tk-px"><button data-p="-1">−</button><b data-v="px"></b><button data-p="1">+</button></div>
    <div class="tk-q2"><button class="lnk" data-set="bid">En iyi alış</button><button class="lnk" data-set="ask">En iyi satış</button></div>
    <label class="tk-l">Miktar</label><div class="stp2"><button data-q="-1">−</button><b data-v="q"></b><button data-q="1">+</button></div>
    <div class="tk-pre">${[1, 5, 10, 50].map((v) => `<button class="qb" data-qs="${v}">${v}</button>`).join('')}</div>
    <button class="btn wide tk-go" data-go></button>
    <div class="mut sm tk-n">${api.live ? '' : 'DEMO: gerçek emir gitmez.'} ${ony() ? 'Onaysız açık: onay sorulmadan gider.' : ''}</div></div>`);
  const upd = () => {
    el.querySelectorAll('[data-sd]').forEach((x) => x.classList.toggle('on', x.dataset.sd === sd));
    el.querySelectorAll('[data-ty]').forEach((x) => x.classList.toggle('on', x.dataset.ty === type));
    el.querySelector('.tk-side').dataset.side = sd;
    el.querySelector('[data-v=px]').textContent = type === 'MKT' ? 'Piyasa' : fmt(b.px(i), c.dec);
    el.querySelector('.tk-px').classList.toggle('off', type === 'MKT');
    el.querySelector('[data-v=q]').textContent = fmtI(q);
    el.querySelectorAll('[data-qs]').forEach((x) => x.classList.toggle('on', +x.dataset.qs === q));
    el.querySelector('.tk-mk').innerHTML = `<span class="yb">${fmt(b.px(b.bidIdx), c.dec)}</span> / <span class="ys">${fmt(b.px(b.askIdx), c.dec)}</span>`;
    const go = el.querySelector('[data-go]');
    go.className = 'btn wide tk-go ' + (sd === 'B' ? 'blue' : 'red');
    go.textContent = `${sd === 'B' ? 'AL' : 'SAT'} ${fmtI(q)} @ ${type === 'MKT' ? 'Piyasa' : fmt(b.px(i), c.dec)}`;
  };
  el.querySelectorAll('[data-sd]').forEach((x) => (x.onclick = () => { sd = x.dataset.sd; upd(); buzz(); }));
  el.querySelectorAll('[data-ty]').forEach((x) => (x.onclick = () => { type = x.dataset.ty; upd(); }));
  el.querySelectorAll('[data-p]').forEach((x) => (x.onclick = () => { i += +x.dataset.p; upd(); }));
  el.querySelectorAll('[data-q]').forEach((x) => (x.onclick = () => { q = Math.max(1, q + +x.dataset.q); upd(); }));
  el.querySelectorAll('[data-qs]').forEach((x) => (x.onclick = () => { q = +x.dataset.qs; upd(); }));
  el.querySelector('[data-set=bid]').onclick = () => { i = b.bidIdx; upd(); };
  el.querySelector('[data-set=ask]').onclick = () => { i = b.askIdx; upd(); };
  const sh = sheet('Emir gir', el);
  const t = setInterval(() => { if (!document.body.contains(el)) clearInterval(t); else el.querySelector('.tk-mk').innerHTML = `<span class="yb">${fmt(b.px(b.bidIdx), c.dec)}</span> / <span class="ys">${fmt(b.px(b.askIdx), c.dec)}</span>`; }, 700);
  el.querySelector('[data-go]').onclick = async () => {
    const pxT = type === 'MKT' ? 'Piyasa' : fmt(b.px(i), c.dec);
    if (!ony()) {
      const ok = await confirmDlg(`<span class="${sd === 'B' ? 'yb' : 'ys'}">${sd === 'B' ? 'ALIŞ' : 'SATIŞ'}</span> ${fmtI(q)} × ${esc(c.sym)} @ <b>${pxT}</b><div class="mut">Hesap ${ctx.acct()}${api.live ? '' : ' · DEMO, gerçek emir gitmez'}</div>`, { ok: 'Gönder', cls: sd === 'B' ? 'blue' : 'red' });
      if (!ok) return;
    }
    const o = api.sendOrder({ acct: ctx.acct(), sym, side: sd, qty: q, idx: type === 'MKT' ? undefined : i, type });
    buzz(o.status === 'Gerçekleşti' ? 'heavy' : 'light');
    toast(`${sd === 'B' ? 'Alış' : 'Satış'} ${fmtI(q)} @ ${pxT} · ${o.status}`, sd === 'B' ? 'blue' : 'red');
    sh.close();
  };
  upd();
}

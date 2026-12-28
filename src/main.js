// SPREAD Mobil — uygulama iskeleti.
// Kapalı ekran (dar): tek panel + alt menü (Market, Ladder, OMS, Pozisyon, Menü).
// Açık ekran (≥ 600 dp): iki panel yan yana, varsayılan solda Ladder, sağda OMS.
// Menü, masaüstündeki "Panel ekle" menüsüyle aynı gruplar: PİYASA, İŞLEM, POZİSYON, BOT, TANIMLAR.
import '@fontsource/roboto/400.css';
import '@fontsource/roboto/500.css';
import '@fontsource/roboto/700.css';
import './style.css';
import { App as CapApp } from '@capacitor/app';
import { api } from './api.js';
import { esc, store, h, sheet, confirmDlg, toast } from './ui.js';
import ladder from './panels/ladder.js';
import oms from './panels/oms.js';
import market from './panels/market.js';
import oneclick from './panels/oneclick.js';
import { positions, accountSummary } from './panels/positions.js';
import indexarb, { placeholders } from './panels/bots.js';
import { pairs, settleDates, indexStocks } from './panels/defs.js';

const VERSION = '1.0.0';
const PANELS = [market, ladder, oneclick, oms, positions, accountSummary, indexarb, pairs, settleDates, indexStocks, ...placeholders];
const GROUPS = ['PİYASA', 'İŞLEM', 'POZİSYON', 'BOT', 'TANIMLAR'];
const ORDER = { // menüde masaüstündeki sıra
  'PİYASA': ['market', 'spreadchart', 'ladder'],
  'İŞLEM': ['oneclick', 'oms', 'stoporders', 'execreport'],
  'POZİSYON': ['positions', 'account'],
  'BOT': ['indexarb', 'botsjobs', 'frabots', 'rvt'],
  'TANIMLAR': ['pairgroups', 'pairs', 'settle', 'indexstocks'],
};
const P = (id) => PANELS.find((p) => p.id === id);
const THEMES = [['ttklasik', 'TT Klasik'], ['ttdark', 'TT Dark'], ['siyah', 'Siyah'], ['beyaz', 'Beyaz'], ['gece', 'Gece'], ['kontrast', 'Yüksek kontrast']];
const NAV = [['market', 'Market'], ['ladder', 'Ladder'], ['oms', 'OMS'], ['positions', 'Pozisyon']];

const app = {
  acct: store.get('acct', 'BRC'),
  wide: false,
  layout: store.get('layout', { one: 'ladder', left: 'ladder', right: 'oms' }),
  max: null, // açık ekranda büyütülmüş panel (0 | 1 | null)
  focus: 0,
  panes: [],
  listeners: new Set(),
};
const bus = { emit(ev, d) { for (const l of app.listeners) if (l.ev === ev) l.fn(d); } };
['tick', 'orders', 'pos', 'bots'].forEach((ev) => api.on(ev, (d) => bus.emit(ev, d)));

function setTheme(t) { document.documentElement.dataset.theme = t; store.set('theme', t); }
setTheme(store.get('theme', 'ttdark'));

// ---------------- giriş ----------------
function login() {
  document.body.innerHTML = '';
  const el = h(`<div class="login"><div class="lg-box">
    <div class="lg"><i></i>SPREAD</div><div class="mut">Mobil · ${VERSION}</div>
    <div class="lg-note"><b>DEMO sürüm.</b> Fiyatlar ve emirler örnektir, hiçbir emir borsaya ya da SPREAD sunucusuna gitmez.
    Gerçek bağlantıyı yazılımcı kurduğunda burada kullanıcı adı ve şifreyle girilecek.</div>
    <button class="btn blue wide" data-r="go">Demo ile başla</button></div></div>`);
  el.querySelector('[data-r=go]').onclick = () => { store.set('in', true); shell(); };
  document.body.append(el);
}

// ---------------- iskelet ----------------
function shell() {
  document.body.innerHTML = `<div id="app">
    <header class="top">
      <button class="ib" data-r="menu" aria-label="Menü">☰</button>
      <span class="lg"><i></i>SPREAD</span>
      <select class="acc" data-r="acct" aria-label="Hesap">${api.accounts.map((a) => `<option>${a}</option>`).join('')}</select>
      ${api.live ? '' : '<span class="demo">DEMO</span>'}
      <span class="ok"><span data-r="clock"></span> <i>●</i> <span class="okt">Bağlı</span></span>
      <button class="ib" data-r="user" aria-label="Kullanıcı">👤</button>
    </header>
    <main id="panes"></main>
    <nav class="bnav"></nav></div>`;
  const acc = document.querySelector('[data-r=acct]');
  acc.value = app.acct;
  acc.onchange = () => { app.acct = acc.value; store.set('acct', app.acct); bus.emit('acct'); toast(`Hesap: ${app.acct}`); };
  document.querySelector('[data-r=menu]').onclick = () => panelMenu(app.wide ? app.focus : 0);
  document.querySelector('[data-r=user]').onclick = userMenu;
  const tickClock = () => { const c = document.querySelector('[data-r=clock]'); if (c) c.textContent = new Date().toTimeString().slice(0, 8); };
  tickClock(); setInterval(tickClock, 1000);
  layout(true);
}

function layout(force) {
  const wide = window.innerWidth >= 600;
  if (!force && wide === app.wide) { bus.emit('resize'); return; }
  app.wide = wide;
  document.body.classList.toggle('wide', wide);
  const main = document.getElementById('panes');
  app.panes.forEach((p) => p.destroy());
  app.panes = [];
  main.innerHTML = '';
  if (wide) {
    mountPane(0, app.layout.left);
    main.append(h('<div class="hinge" aria-hidden="true"></div>'));
    mountPane(1, app.layout.right);
    applyMax();
  } else mountPane(0, app.layout.one);
  nav();
}

function mountPane(i, id, opts) {
  const main = document.getElementById('panes');
  const panel = P(id) || ladder;
  const sec = h(`<section class="pane" data-pane="${i}">
    <div class="ph"><button class="pt" aria-label="Paneli değiştir"><span class="ptt"></span> ▾</button>
      ${app.wide ? '<button class="ib sm" data-r="swap" aria-label="Panelleri yer değiştir">⇄</button><button class="ib sm" data-r="max" aria-label="Büyüt">⛶</button>' : ''}</div>
    <div class="pb"></div></section>`);
  const old = app.panes[i];
  if (old) { old.destroy(); old.sec.replaceWith(sec); } else main.append(sec);
  const mine = new Set();
  const ctx = {
    opts, acct: () => app.acct, wide: app.wide,
    setTitle: (t) => (sec.querySelector('.ptt').textContent = t),
    on(ev, fn) {
      const l = { ev, fn: ev === 'tick' ? (d) => { if (!sec.dataset.press) fn(d); } : fn };
      app.listeners.add(l); mine.add(l);
    },
    open: (pid, o) => openPanel(pid, o, i),
  };
  ctx.setTitle(panel.title);
  // Parmak ekrandayken canlı yenilemeyi beklet: dokunuşlar kaybolmasın
  const body = sec.querySelector('.pb');
  body.addEventListener('pointerdown', () => { sec.dataset.press = 1; app.focus = i; markFocus(); });
  const up = () => setTimeout(() => delete sec.dataset.press, 60);
  body.addEventListener('pointerup', up); body.addEventListener('pointercancel', up);
  let cleanup;
  try { cleanup = panel.mount(body, ctx); } catch (e) { console.error(e); body.innerHTML = `<div class="ph-empty">Panel açılamadı: ${esc(e.message)}</div>`; }
  sec.querySelector('.pt').onclick = () => panelMenu(i);
  sec.querySelector('[data-r=swap]')?.addEventListener('click', () => {
    [app.layout.left, app.layout.right] = [app.layout.right, app.layout.left];
    store.set('layout', app.layout); layout(true);
  });
  sec.querySelector('[data-r=max]')?.addEventListener('click', () => { app.max = app.max === i ? null : i; applyMax(); bus.emit('resize'); });
  app.panes[i] = { sec, id: panel.id, destroy() { mine.forEach((l) => app.listeners.delete(l)); try { cleanup?.(); } catch { /* */ } } };
  markFocus();
}
function markFocus() { app.panes.forEach((p, k) => p?.sec.classList.toggle('focus', app.wide && k === app.focus)); }
function applyMax() {
  app.panes.forEach((p, k) => p.sec.classList.toggle('hidden', app.max != null && k !== app.max));
  document.querySelector('.hinge')?.classList.toggle('hidden', app.max != null);
  app.panes.forEach((p, k) => { const b = p.sec.querySelector('[data-r=max]'); if (b) b.textContent = app.max === k ? '⧉' : '⛶'; });
}

function openPanel(id, opts, fromPane = 0) {
  if (app.wide) {
    // açık ekranda: menüden seçilen panel o tarafa; bir panelin içinden açılan (ör. Market View → Ladder) öbür tarafa
    const t = opts?.from === 'menu' ? fromPane : (fromPane === 0 ? 1 : 0);
    app.layout[t === 0 ? 'left' : 'right'] = id;
    store.set('layout', app.layout);
    mountPane(t, id, opts);
    app.focus = t; markFocus();
    if (app.max != null && app.max !== t) { app.max = null; applyMax(); }
  } else {
    app.layout.one = id; store.set('layout', app.layout);
    mountPane(0, id, opts);
    nav();
  }
}

function nav() {
  const n = document.querySelector('.bnav');
  if (!n) return;
  const cur = app.layout.one;
  n.innerHTML = NAV.map(([id, t]) => `<button data-go="${id}" class="${cur === id ? 'on' : ''}">${t}</button>`).join('') +
    `<button data-go="menu" class="${NAV.some(([id]) => id === cur) ? '' : 'on'}">Menü</button>`;
  n.querySelectorAll('[data-go]').forEach((b) => (b.onclick = () => (b.dataset.go === 'menu' ? panelMenu(0) : openPanel(b.dataset.go, { from: 'menu' }, 0))));
}

// ---------------- menüler ----------------
function panelMenu(paneIdx) {
  const cur = app.panes[paneIdx]?.id;
  const el = h(`<div class="pmenu">
    ${app.wide ? `<div class="seg wide"><button data-pi="0" class="${paneIdx === 0 ? 'on' : ''}">Sol panel</button><button data-pi="1" class="${paneIdx === 1 ? 'on' : ''}">Sağ panel</button></div>` : ''}
    ${GROUPS.map((g) => `<div class="pg"><div class="pgt">${g}</div>${ORDER[g].map((id) => { const p = P(id); return `<button data-id="${id}" class="${id === cur ? 'on' : ''}">${esc(p.title)}${p.faz ? `<span class="faz">${p.faz}</span>` : ''}</button>`; }).join('')}</div>`).join('')}
    <div class="pg"><div class="pgt">EKRAN DÜZENİ</div><button data-r="layouts">Düzen profilleri <span class="mut">${esc(store.get('layoutName', 'Varsayılan'))}</span></button></div></div>`);
  let target = paneIdx;
  const sh = sheet('Panel seç', el);
  el.querySelectorAll('[data-pi]').forEach((b) => (b.onclick = () => { target = +b.dataset.pi; el.querySelectorAll('[data-pi]').forEach((x) => x.classList.toggle('on', x === b)); }));
  el.querySelectorAll('[data-id]').forEach((b) => (b.onclick = () => { sh.close(); openPanel(b.dataset.id, { from: 'menu' }, target); }));
  el.querySelector('[data-r=layouts]').onclick = () => { sh.close(); layoutsMenu(); };
}

function layoutsMenu() {
  const profiles = store.get('layouts', { 'Varsayılan': { one: 'ladder', left: 'ladder', right: 'oms' } });
  const curName = store.get('layoutName', 'Varsayılan');
  const dirty = JSON.stringify(profiles[curName]) !== JSON.stringify(app.layout);
  const el = h(`<div class="pmenu">
    <div class="pg"><div class="pgt">KAYITLI DÜZENLER</div>${Object.keys(profiles).map((n) => `<button data-n="${esc(n)}" class="${n === curName ? 'on' : ''}">${esc(n)}${n === curName && dirty ? ' <span class="dot">●</span>' : ''}</button>`).join('')}</div>
    <div class="row2"><button class="btn" data-r="save">Kaydet</button><button class="btn" data-r="saveas">Farklı kaydet</button></div>
    <div class="mut sm">Düzen: kapalı ekranda açık panel, açık ekranda sol ve sağ panel.</div></div>`);
  const sh = sheet('Ekran düzeni profili', el);
  el.querySelectorAll('[data-n]').forEach((b) => (b.onclick = () => {
    const n = b.dataset.n; app.layout = { ...profiles[n] }; store.set('layout', app.layout); store.set('layoutName', n); sh.close(); layout(true);
  }));
  el.querySelector('[data-r=save]').onclick = () => { profiles[curName] = { ...app.layout }; store.set('layouts', profiles); sh.close(); toast(`"${curName}" kaydedildi`); };
  el.querySelector('[data-r=saveas]').onclick = () => {
    sh.close();
    const f = h('<div class="frm"><label>Yeni düzen adı<input maxlength="30"></label><button class="btn blue wide">Kaydet</button></div>');
    const s2 = sheet('Farklı kaydet', f);
    f.querySelector('input').focus();
    f.querySelector('button').onclick = () => {
      const n = f.querySelector('input').value.trim();
      if (!n) return;
      profiles[n] = { ...app.layout }; store.set('layouts', profiles); store.set('layoutName', n); s2.close(); toast(`"${n}" kaydedildi`);
    };
  };
}

function userMenu() {
  const t = store.get('theme', 'ttdark');
  const el = h(`<div class="pmenu">
    <div class="who"><b>ERAY</b><span class="mut">ADMIN</span></div>
    <div class="pg"><div class="pgt">TEMA</div>${THEMES.map(([k, n]) => `<button data-t="${k}" class="${k === t ? 'on' : ''}">${n}</button>`).join('')}</div>
    <div class="pg"><button data-r="about">Hakkında</button><button data-r="out" class="redt">Çıkış</button></div></div>`);
  const sh = sheet('Kullanıcı', el);
  el.querySelectorAll('[data-t]').forEach((b) => (b.onclick = () => { setTheme(b.dataset.t); el.querySelectorAll('[data-t]').forEach((x) => x.classList.toggle('on', x === b)); }));
  el.querySelector('[data-r=about]').onclick = () => { sh.close(); confirmDlg(`<b>SPREAD Mobil ${VERSION}</b><br>${api.live ? 'Canlı bağlantı' : 'DEMO: veriler örnektir, emir gitmez.'}`, { ok: 'Tamam', cancel: 'Kapat' }); };
  el.querySelector('[data-r=out]').onclick = async () => { sh.close(); if (await confirmDlg('Çıkış yapılsın mı?', { ok: 'Çıkış', cls: 'red' })) { store.set('in', false); location.reload(); } };
}

// ---------------- Android geri tuşu ----------------
try {
  CapApp.addListener('backButton', () => {
    const top = [...document.querySelectorAll('.sheet-bg')].pop();
    if (top) { top.remove(); return; }
    if (app.max != null) { app.max = null; applyMax(); return; }
    if (!app.wide && app.layout.one !== 'ladder') { openPanel('ladder', { from: 'menu' }, 0); return; }
    CapApp.minimizeApp();
  });
} catch { /* tarayıcıda */ }

let rT;
window.addEventListener('resize', () => { clearTimeout(rT); rT = setTimeout(() => { if (document.getElementById('panes')) layout(false); }, 120); });
window.addEventListener('error', (e) => console.error(e.message));

if (store.get('in', false)) shell(); else login();

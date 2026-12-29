// SPREAD Mobil — uygulama iskeleti.
// Dört ekran: Ladder (emir ve kademeler), Derinlik (Matriks tarzı tahta + gerçekleşen işlemler), OMS (BİST Emirleri ve Tickets), Pozisyonlar (FX vadeli).
// Kapalı ekran (dar): tek panel + alt menü (Ladder, Derinlik, OMS, Pozisyon).
// Açık ekran (≥ 600 dp): solda Ladder, sağda OMS; Ayarlar'dan sağ taraf bölünürse altında Pozisyonlar.
import '@fontsource/roboto/400.css';
import '@fontsource/roboto/500.css';
import '@fontsource/roboto/700.css';
import './style.css';
import { App as CapApp } from '@capacitor/app';
import { api } from './api.js';
import { esc, fmt, fmtI, store, h, sheet, confirmDlg, toast, settings, buzz, keepAwake } from './ui.js';
import ladder from './panels/ladder.js';
import oms from './panels/oms.js';
import positions from './panels/positions.js';
import depth from './panels/depth.js';

const VERSION = '1.2.0';

const PANELS = [ladder, depth, oms, positions];
const P = (id) => PANELS.find((p) => p.id === id);
const THEMES = [['ttdark', 'TT Dark'], ['gece', 'Gece'], ['siyah', 'Siyah (OLED)'], ['grafit', 'Grafit'], ['beyaz', 'Beyaz'], ['ttklasik', 'TT Klasik'], ['kontrast', 'Yüksek kontrast']];
const NAV = [['ladder', 'Ladder'], ['depth', 'Derinlik'], ['oms', 'OMS'], ['positions', 'Pozisyon']];
const ICON = {
  ladder: '<svg viewBox="0 0 24 24"><path d="M4 5h7M4 9h5M4 13h7M13 11h7M15 15h5M13 19h7" /></svg>',
  depth: '<svg viewBox="0 0 24 24"><path d="M12 4v16"/><path d="M4 7h5M5 11h4M3 15h6M6 19h3M15 7h5M15 11h3M15 15h6M15 19h4"/></svg>',
  oms: '<svg viewBox="0 0 24 24"><rect x="4" y="4" width="16" height="16" rx="3"/><path d="M8 9h8M8 12.5h8M8 16h5"/></svg>',
  positions: '<svg viewBox="0 0 24 24"><path d="M4 19V5M4 19h16"/><path d="M7 15l4-4 3 3 5-6"/></svg>',
  user: '<svg viewBox="0 0 24 24"><circle cx="12" cy="8.5" r="3.5"/><path d="M5 19c1.2-3.4 4-5 7-5s5.8 1.6 7 5"/></svg>',
};

const app = {
  acct: 'MRS',
  wide: false,
  layout: { one: 'ladder', left: 'ladder', right: 'oms', right2: 'positions', ...store.get('layout', {}) },
  max: null, // açık ekranda büyütülmüş panel (0 | 1 | null)
  focus: 0,
  panes: [],
  listeners: new Set(),
};
const bus = { emit(ev, d) { for (const l of app.listeners) if (l.ev === ev) l.fn(d); } };
['tick', 'orders', 'pos'].forEach((ev) => api.on(ev, (d) => bus.emit(ev, d)));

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
      <span class="lg"><i></i>SPREAD</span>
      <span class="acc" aria-label="Hesap">MRS</span>
      ${api.live ? '' : '<span class="demo">DEMO</span>'}
      <span class="ok"><span data-r="clock"></span><span class="conn"><i></i><span class="okt">Bağlı</span></span></span>
      <button class="ib av" data-r="user" aria-label="Kullanıcı">${ICON.user}</button>
    </header>
    <main id="panes"></main>
    <nav class="bnav"></nav></div>`;
  document.querySelector('[data-r=user]').onclick = userMenu;
  const tickClock = () => { const c = document.querySelector('[data-r=clock]'); if (c) c.textContent = new Date().toTimeString().slice(0, 8); };
  tickClock(); setInterval(tickClock, 1000);
  keepAwake(settings.get('keepOn'));
  watchFills();
  layout(true);
}

// Gerçekleşme bildirimi: kendi emirlerinizden biri dolunca kısa bildirim + titreşim
function watchFills() {
  let seen = api.fills().length;
  api.on('orders', () => {
    const all = api.fills();
    const n = all.length - seen;
    seen = all.length;
    if (n <= 0 || !settings.get('fillAlert')) return;
    const mine = all.slice(0, n).filter((f) => f.acct === app.acct);
    if (!mine.length) return;
    const f = mine[0], c = api.contract(f.sym);
    const more = mine.length > 1 ? ` (+${mine.length - 1} işlem daha)` : '';
    toast(`Gerçekleşti: ${f.side === 'B' ? 'Alış' : 'Satış'} ${fmtI(f.q)} ${c?.name || f.sym} @ ${fmt(f.px, c?.dec ?? 3)}${more}`, f.side === 'B' ? 'blue' : 'red');
    buzz('fill');
  });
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
    const rcol = h('<div class="rcol"></div>');
    main.append(rcol);
    mountPane(1, app.layout.right, null, rcol);
    if (settings.get('split')) mountPane(2, app.layout.right2, null, rcol);
    applyMax();
  } else mountPane(0, app.layout.one);
  nav();
}

function mountPane(i, id, opts, parent) {
  const main = parent || document.getElementById('panes');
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
  app.panes.forEach((p, k) => p?.sec.classList.toggle('hidden', app.max != null && k !== app.max));
  document.querySelector('.hinge')?.classList.toggle('hidden', app.max != null);
  document.querySelector('.rcol')?.classList.toggle('hidden', app.max === 0);
  app.panes.forEach((p, k) => { const b = p?.sec.querySelector('[data-r=max]'); if (b) b.textContent = app.max === k ? '⧉' : '⛶'; });
}

function openPanel(id, opts, fromPane = 0) {
  if (app.wide) {
    // açık ekranda: menüden seçilen panel o tarafa; bir panelin içinden açılan (ör. Pozisyonlar → Ladder):
    // o panel zaten açıksa orada yenilenir, değilse öbür tarafta açılır
    const open = app.panes.findIndex((p) => p?.id === id);
    const t = opts?.from === 'menu' ? fromPane : open >= 0 ? open : (fromPane === 0 ? 1 : 0);
    if (opts?.from !== 'menu' && open >= 0 && !opts?.sym) { app.focus = t; markFocus(); buzz(); return; }
    app.layout[['left', 'right', 'right2'][t]] = id;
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
  n.innerHTML = NAV.map(([id, t]) => `<button data-go="${id}" class="${cur === id ? 'on' : ''}">${ICON[id]}<span>${t}</span></button>`).join('');
  n.querySelectorAll('[data-go]').forEach((b) => (b.onclick = () => openPanel(b.dataset.go, { from: 'menu' }, 0)));
}

// ---------------- menüler ----------------
function panelMenu(paneIdx) {
  const cur = app.panes[paneIdx]?.id;
  const el = h(`<div class="pmenu">
    ${app.wide ? `<div class="seg wide">${(app.panes[2] ? ['Sol', 'Sağ üst', 'Sağ alt'] : ['Sol panel', 'Sağ panel']).map((t, k) => `<button data-pi="${k}" class="${paneIdx === k ? 'on' : ''}">${t}</button>`).join('')}</div>` : ''}
    <div class="pg">${PANELS.map((p) => `<button data-id="${p.id}" class="${p.id === cur ? 'on' : ''}">${esc(p.title)}</button>`).join('')}</div></div>`);
  let target = paneIdx;
  const sh = sheet('Panel seç', el);
  el.querySelectorAll('[data-pi]').forEach((b) => (b.onclick = () => { target = +b.dataset.pi; el.querySelectorAll('[data-pi]').forEach((x) => x.classList.toggle('on', x === b)); }));
  el.querySelectorAll('[data-id]').forEach((b) => (b.onclick = () => { sh.close(); openPanel(b.dataset.id, { from: 'menu' }, target); }));
}

function userMenu() {
  const t = store.get('theme', 'ttdark');
  const el = h(`<div class="pmenu">
    <div class="who"><b>ERAY</b><span class="mut">ADMIN</span></div>
    <div class="pg"><div class="pgt">TEMA</div><div class="thm">${THEMES.map(([k, n]) => `<button data-t="${k}" class="th ${k === t ? 'on' : ''}"><span class="sw3" data-theme="${k}"><i></i><i></i><i></i></span>${n}</button>`).join('')}</div></div>
    <div class="pg"><button data-r="set">Ayarlar</button><button data-r="about">Hakkında</button><button data-r="out" class="redt">Çıkış</button></div></div>`);
  const sh = sheet('Kullanıcı', el);
  el.querySelectorAll('[data-t]').forEach((b) => (b.onclick = () => { setTheme(b.dataset.t); el.querySelectorAll('[data-t]').forEach((x) => x.classList.toggle('on', x === b)); }));
  el.querySelector('[data-r=set]').onclick = () => { sh.close(); settingsMenu(); };
  el.querySelector('[data-r=about]').onclick = () => { sh.close(); confirmDlg(`<b>SPREAD Mobil ${VERSION}</b><br>${api.live ? 'Canlı bağlantı' : 'DEMO: veriler örnektir, emir gitmez.'}`, { ok: 'Tamam', cancel: 'Kapat' }); };
  el.querySelector('[data-r=out]').onclick = async () => { sh.close(); if (await confirmDlg('Çıkış yapılsın mı?', { ok: 'Çıkış', cls: 'red' })) { store.set('in', false); location.reload(); } };
}

function settingsMenu() {
  const S = [
    ['haptic', 'Titreşim', 'Emir gönderme, taşıma ve iptalde kısa titreşim'],
    ['fillAlert', 'Gerçekleşme bildirimi', 'Emriniz dolunca ekranın altında bildirim ve titreşim'],
    ['keepOn', 'Ekran açık kalsın', 'Uygulama açıkken ekran kararmaz'],
    ['confirmCancel', 'Toplu iptalde onay sor', 'Alışları / Satışları / Tümünü iptal öncesi onay'],
    ['dense', 'Sıkı Ladder satırları', 'Daha çok kademe sığar'],
    ['split', 'Açık ekranda sağı böl', 'Sağda üstte OMS, altta Pozisyonlar'],
  ];
  const el = h(`<div class="setl">${S.map(([k, t, d]) => `<label class="setr"><span><b>${t}</b><small>${d}</small></span><input type="checkbox" class="sw" data-k="${k}" ${settings.get(k) ? 'checked' : ''}></label>`).join('')}</div>`);
  sheet('Ayarlar', el);
  el.addEventListener('change', (e) => {
    const k = e.target.dataset.k; if (!k) return;
    settings.set(k, e.target.checked);
    if (k === 'keepOn') keepAwake(e.target.checked);
    if (k === 'split' && app.wide) { app.max = null; layout(true); }
    if (k === 'haptic' && e.target.checked) buzz();
    bus.emit('settings');
  });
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

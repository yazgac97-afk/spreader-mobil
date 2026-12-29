// Ortak yardımcılar: sayı biçimi, alt sayfa (sheet), onay penceresi, kısa bildirim, kayıtlı ayarlar.

export const fmt = (n, d = 2) =>
  n == null || Number.isNaN(n) ? '' : Number(n).toLocaleString('en-US', { minimumFractionDigits: d, maximumFractionDigits: d });
export const fmtI = (n) => fmt(n, 0);
export const esc = (s) => String(s ?? '').replace(/[&<>"']/g, (c) => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c]));
export const sideTxt = (s) => (s === 'B' ? 'Alış' : 'Satış');
export const z = (n) => (n === 0 ? ' z' : ''); // değeri 0 olan hücre soluk

// --- kalıcı ayarlar ---
const KEY = 'spread-mobile.v1';
let saved = {};
try { saved = JSON.parse(localStorage.getItem(KEY) || '{}'); } catch { saved = {}; }
export const store = {
  get: (k, d) => (k in saved ? saved[k] : d),
  set: (k, v) => { saved[k] = v; try { localStorage.setItem(KEY, JSON.stringify(saved)); } catch { /* yer yok */ } },
};

export function h(html) {
  const t = document.createElement('template');
  t.innerHTML = html.trim();
  return t.content.firstElementChild;
}

// --- alt sayfa ---
export function sheet(title, body, { full = false, onClose } = {}) {
  const bg = h(`<div class="sheet-bg"><div class="sheet${full ? ' full' : ''}" role="dialog" aria-label="${esc(title)}">
    <div class="sh-h"><span class="handle"></span><b>${esc(title)}</b><button class="x" aria-label="Kapat">✕</button></div>
    <div class="sh-b"></div></div></div>`);
  const b = bg.querySelector('.sh-b');
  if (typeof body === 'string') b.innerHTML = body; else b.append(body);
  const close = () => { bg.remove(); onClose?.(); };
  bg.addEventListener('click', (e) => { if (e.target === bg) close(); });
  bg.querySelector('.x').onclick = close;
  document.body.append(bg);
  return { el: b, close };
}

// --- onay ---
export function confirmDlg(text, { ok = 'Tamam', cls = '', cancel = 'Vazgeç' } = {}) {
  return new Promise((res) => {
    const bg = h(`<div class="sheet-bg center"><div class="dlg" role="alertdialog">
      <div class="dlg-t">${text}</div>
      <div class="dlg-b"><button class="btn c">${esc(cancel)}</button><button class="btn ok ${cls}">${esc(ok)}</button></div></div></div>`);
    const done = (v) => { bg.remove(); res(v); };
    bg.querySelector('.c').onclick = () => done(false);
    bg.querySelector('.ok').onclick = () => done(true);
    bg.addEventListener('click', (e) => { if (e.target === bg) done(false); });
    document.body.append(bg);
    bg.querySelector('.ok').focus();
  });
}

let toastT;
export function toast(msg, kind = '') {
  let t = document.querySelector('.toast');
  if (!t) { t = h('<div class="toast"></div>'); document.body.append(t); }
  t.className = 'toast show ' + kind;
  t.textContent = msg;
  clearTimeout(toastT);
  toastT = setTimeout(() => t.classList.remove('show'), 2200);
}

// Tablo: başlığa dokununca sıralama. cols: [{k, t, f?(row)->html, cls?, sortVal?(row)}]
export function sortRows(rows, st, cols) {
  if (!st?.k) return rows;
  const c = cols.find((x) => x.k === st.k);
  const v = c?.sortVal || ((r) => r[st.k]);
  return [...rows].sort((a, b) => {
    const x = v(a), y = v(b);
    const r = typeof x === 'number' && typeof y === 'number' ? x - y : String(x).localeCompare(String(y), 'tr');
    return st.dir * r;
  });
}
export function thead(cols, st) {
  return '<tr>' + cols.map((c) => `<th data-sort="${c.k}" class="${c.cls || ''}">${esc(c.t)}${st?.k === c.k ? (st.dir > 0 ? ' ▲' : ' ▼') : ''}</th>`).join('') + '</tr>';
}
export function bindSort(tableEl, st, rerender) {
  tableEl.addEventListener('click', (e) => {
    const th = e.target.closest('th[data-sort]');
    if (!th) return;
    const k = th.dataset.sort;
    if (st.k === k) st.dir = -st.dir; else { st.k = k; st.dir = 1; }
    rerender();
  });
}

// Kolon seçici
export function columnPicker(title, cols, hidden, onChange) {
  const body = h(`<div class="colpick">${cols.map((c) => `<label class="ck-row"><input type="checkbox" data-k="${c.k}" ${hidden.includes(c.k) ? '' : 'checked'}> ${esc(c.t)}</label>`).join('')}</div>`);
  body.addEventListener('change', () => {
    const hid = [...body.querySelectorAll('input')].filter((i) => !i.checked).map((i) => i.dataset.k);
    onChange(hid);
  });
  sheet(title, body);
}

// Uzun basma
export function longPress(el, sel, fn, ms = 550) {
  let t, start;
  el.addEventListener('pointerdown', (e) => {
    const target = e.target.closest(sel);
    if (!target) return;
    start = [e.clientX, e.clientY];
    t = setTimeout(() => { t = null; fn(target, e); }, ms);
  });
  const clear = () => { if (t) clearTimeout(t); t = null; };
  el.addEventListener('pointerup', clear);
  el.addEventListener('pointercancel', clear);
  el.addEventListener('pointermove', (e) => { if (t && start && Math.hypot(e.clientX - start[0], e.clientY - start[1]) > 10) clear(); });
  el.addEventListener('contextmenu', (e) => { if (e.target.closest(sel)) e.preventDefault(); });
}

// --- ayarlar ---
const DEFAULTS = { haptic: true, fillAlert: true, keepOn: true, dense: false, split: true, confirmCancel: true };
export const settings = {
  get: (k) => store.get('set.' + k, DEFAULTS[k]),
  set: (k, v) => store.set('set.' + k, v),
};

// --- titreşim ---
import { Haptics, ImpactStyle, NotificationType } from '@capacitor/haptics';
export function buzz(kind = 'light') {
  if (!settings.get('haptic')) return;
  try {
    if (kind === 'fill') Haptics.notification({ type: NotificationType.Success });
    else if (kind === 'warn') Haptics.notification({ type: NotificationType.Warning });
    else Haptics.impact({ style: kind === 'heavy' ? ImpactStyle.Heavy : ImpactStyle.Light });
  } catch { /* tarayıcı */ }
}

// --- ekran açık kalsın (Android yerel eklenti; tarayıcıda Wake Lock denenir) ---
import { registerPlugin, Capacitor } from '@capacitor/core';
const Screen = registerPlugin('Screen');
let wake = null;
export async function keepAwake(on) {
  try {
    if (Capacitor.isNativePlatform()) { await Screen.keepOn({ on }); return; }
    if (on && navigator.wakeLock) wake = await navigator.wakeLock.request('screen');
    else if (!on && wake) { await wake.release(); wake = null; }
  } catch { /* desteklenmiyor */ }
}

// --- ürün seçici: yazdıkça süzülen liste (TT'deki başlık çubuğu araması gibi) ---
// items: [{ key, name, sub, right, rightCls }]; onPick(key)
export function pickList(title, items, current, onPick, placeholder = 'Kontrat ara…') {
  const el = h(`<div class="pick"><div class="pk-s"><span class="pk-i">⌕</span><input type="search" placeholder="${esc(placeholder)}" autocomplete="off" spellcheck="false"></div><div class="pk-l"></div></div>`);
  const inp = el.querySelector('input'), list = el.querySelector('.pk-l');
  const norm = (x) => String(x).toLocaleUpperCase('tr').replace(/[\s_/]/g, '');
  const draw = () => {
    const q = norm(inp.value);
    const f = items.filter((it) => !q || norm(it.name).includes(q) || norm(it.key).includes(q) || norm(it.sub || '').includes(q));
    list.innerHTML = f.length ? f.map((it) => `<button class="pk-r ${it.key === current ? 'on' : ''}" data-k="${esc(it.key)}"><span class="pk-n"><b>${esc(it.name)}</b><small>${esc(it.sub || '')}</small></span>${it.right != null ? `<span class="pk-v ${it.rightCls || ''}">${it.right}</span>` : ''}</button>`).join('')
      : '<div class="mut pad">Sonuç yok</div>';
  };
  inp.addEventListener('input', draw);
  const sh = sheet(title, el, { full: true });
  list.addEventListener('click', (e) => { const b = e.target.closest('[data-k]'); if (b) { sh.close(); onPick(b.dataset.k); } });
  inp.addEventListener('keydown', (e) => { if (e.key === 'Enter') { const b = list.querySelector('[data-k]'); if (b) { sh.close(); onPick(b.dataset.k); } } });
  draw();
  setTimeout(() => inp.focus(), 60);
}

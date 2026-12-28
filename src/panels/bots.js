// Index Arb: XU030 sepeti ile endeks vadelisi arasındaki arbitraj botları.
// Bot listesi, seçili botun Pozisyonlar / Gerçekleşmeler sekmeleri, Başlat / Durdur, Düzenle, Kaldır, Yeni bot formu ve hesaplayıcı.
import { api } from '../api.js';
import { fmt, fmtI, esc, h, sheet, confirmDlg, toast, z } from '../ui.js';

export default {
  id: 'indexarb', title: 'Index Arb', group: 'BOT',
  mount(root, ctx) {
    const st = { sel: api.bots()[0]?.id ?? null, sub: 'pos' };
    root.innerHTML = `<div class="ia-p">
      <div class="ia-h"><b>Endeks Arbitraj</b><span>XU030 <b data-r="xu"></b></span><span>F_XU0301226 <b data-r="fx"></b></span></div>
      <div class="otb"><button class="sbtn blue" data-r="new">Yeni bot</button><button class="sbtn" data-r="ref">Yenile</button></div>
      <div class="tscroll ia-l"><table class="grid"><thead><tr><th class="stick">Bot</th><th>Vadeli</th><th>Durum</th><th>Kontrat</th><th class="n">Açılış bazı</th><th class="n">Kapanış bazı</th><th class="n">Açık K/Z</th><th class="n">Gerç. K/Z</th><th>Vade</th><th>Not</th></tr></thead><tbody></tbody></table></div>
      <div class="ia-d"></div></div>`;
    const $ = (s) => root.querySelector(s);
    $('[data-r=ref]').onclick = () => { render(); toast('Liste yenilendi'); };
    $('[data-r=new]').onclick = () => form();
    $('tbody').addEventListener('click', (e) => { const tr = e.target.closest('tr[data-id]'); if (tr) { st.sel = +tr.dataset.id; render(); } });

    function render() {
      const f = api.book('F_XU0301226');
      $('[data-r=xu]').textContent = fmt(api.xu030.value, 2);
      $('[data-r=fx]').textContent = fmt(f.px(f.last), 2);
      const bots = api.bots();
      $('tbody').innerHTML = bots.map((b) => `<tr data-id="${b.id}" class="${b.id === st.sel ? 'sel' : ''}"><td class="stick">${esc(b.name)}</td><td>${esc(b.fut)}</td>
        <td><span class="pill ${b.status === 'Çalışıyor' ? 'p-o' : 'p-i'}">${b.status}</span></td><td class="n">${fmtI(b.pos)}</td><td class="n">${fmt(b.open, 2)}</td><td class="n">${fmt(b.close, 2)}</td>
        <td class="n ${b.pnl > 0 ? 'pos' : b.pnl < 0 ? 'neg' : 'z'}">${fmt(b.pnl, 2)}</td><td class="n ${b.real > 0 ? 'pos' : 'z'}">${fmt(b.real, 2)}</td><td>${b.exp.split('-').reverse().join('.')}</td><td>${esc(b.note)}</td></tr>`).join('')
        || '<tr><td colspan="10" class="mut">Bot yok</td></tr>';
      const b = bots.find((x) => x.id === st.sel);
      const d = $('.ia-d');
      if (!b) { d.innerHTML = ''; return; }
      const run = b.status === 'Çalışıyor';
      d.innerHTML = `<div class="otabs"><button data-s="pos" class="${st.sub === 'pos' ? 'on' : ''}">Pozisyonlar</button><button data-s="fill" class="${st.sub === 'fill' ? 'on' : ''}">Gerçekleşmeler</button>
        <span class="sp"></span><button class="sbtn ${run ? '' : 'blue'}" data-b="${run ? 'stop' : 'start'}">${run ? 'Durdur' : 'Başlat'}</button><button class="sbtn" data-b="edit">Düzenle</button><button class="sbtn red" data-b="remove">Kaldır</button></div>
        <div class="ia-sub">${st.sub === 'pos'
          ? `<table class="grid"><tr><th>Bacak</th><th class="n">Miktar</th></tr><tr><td>${esc(b.fut)}</td><td class="n">${b.pos ? '−' + fmtI(b.pos) : '<span class="z">0</span>'}</td></tr><tr><td>XU030 sepeti</td><td class="n">${b.pos ? '+' + fmtI(b.pos) + ' kontrat karşılığı' : '<span class="z">0</span>'}</td></tr></table>`
          : (b.fills.length ? `<table class="grid"><tr><th>Zaman</th><th>Yön</th><th class="n">Miktar</th><th class="n">Fiyat</th></tr>${b.fills.map((f) => `<tr><td>${f.time}</td><td><span class="sbox ${f.side === 'B' ? 'sb-b' : 'sb-s'}">${f.side}</span></td><td class="n">${f.q}</td><td class="n">${fmt(f.px, 2)}</td></tr>`).join('')}</table>` : '<div class="mut pad">Gerçekleşme yok</div>')}</div>`;
      d.querySelectorAll('[data-s]').forEach((x) => (x.onclick = () => { st.sub = x.dataset.s; render(); }));
      d.querySelectorAll('[data-b]').forEach((x) => (x.onclick = async () => {
        const a = x.dataset.b;
        if (a === 'edit') { form(b); return; }
        const t = { start: 'Başlat', stop: 'Durdur', remove: 'Kaldır' }[a];
        if (!(await confirmDlg(`<b>${esc(b.name)}</b> botu: ${t}?${a === 'start' && !b.dry ? '<div class="mut">Dry-run kapalı: bot emir gönderir.</div>' : ''}`, { ok: t, cls: a === 'remove' ? 'red' : 'blue' }))) return;
        api.botAction(b.id, a);
        if (a === 'remove') st.sel = api.bots()[0]?.id ?? null;
        toast(`${b.name}: ${t}${api.live ? '' : ' (DEMO)'}`);
      }));
    }

    function form(edit) {
      const v = edit || { name: '', fut: 'F_XU0301226', open: 35, close: 10, maxK: 10, part: 1, mult: 10, step: 1, closeDays: 2, retry: 3, gap: 250, gapP: 500, closeOnly: false, dry: true, startNow: false };
      const F = (k, t, type = 'number') => `<label>${t}<input data-k="${k}" type="${type}" ${type === 'number' ? 'inputmode="decimal"' : ''} value="${esc(v[k] ?? '')}"></label>`;
      const C = (k, t) => `<label class="ck-row"><input type="checkbox" data-k="${k}" ${v[k] ? 'checked' : ''}> ${t}</label>`;
      const el = h(`<div class="frm bot">
        <h4>Kimlik</h4>${F('name', 'Bot adı', 'text')}<label>Endeks<input value="XU030" disabled></label>${F('fut', 'Vadeli', 'text')}
        <h4>Baz eşikleri</h4>${F('open', 'Açılış bazı (puan)')}${F('close', 'Kapanış bazı (puan)')}
        <h4>Büyüklük</h4>${F('maxK', 'Maks. kontrat')}${F('part', 'Parti (kontrat)')}${F('mult', 'Kontrat çarpanı')}
        <h4>Emir ayarları</h4>${F('step', 'Fiyat kademesi (±)')}${F('closeDays', 'Close-only (iş günü)')}${F('retry', 'Yeniden deneme turu')}${F('gap', 'Tur arası (ms)')}${F('gapP', 'Partiler arası (ms)')}
        <h4>Seçenekler</h4>${C('closeOnly', 'Yalnızca kapanış')}${C('dry', 'Dry-run (emir göndermez)')}${edit ? '' : C('startNow', 'Oluşturunca başlat')}
        <h4>Hesaplayıcı</h4>
        <div class="seg calc"><button data-cm="amt" class="on">Tutar</button><button data-cm="k">Kontrat</button></div>
        <label><span data-r="cl">Tutar (TL)</span><input data-r="cv" inputmode="decimal" value="1000000"></label>
        <div class="mut" data-r="cres"></div>
        <div class="tscroll"><table class="grid" data-r="basket"></table></div>
        <button class="btn blue wide" data-r="save">${edit ? 'Kaydet' : 'Botu oluştur'}</button></div>`);
      const sh = sheet(edit ? `Botu düzenle · ${edit.name}` : 'Yeni endeks arbitraj botu', el, { full: true });
      let cm = 'amt';
      const calc = () => {
        const fb = api.book(v.fut) || api.book('F_XU0301226');
        const fpx = fb.px(fb.last);
        const mult = +el.querySelector('[data-k=mult]').value || 10;
        const raw = +el.querySelector('[data-r=cv]').value || 0;
        const k = cm === 'amt' ? Math.floor(raw / (fpx * mult)) : Math.round(raw);
        const notional = k * fpx * mult;
        el.querySelector('[data-r=cres]').textContent = `${fmtI(k)} kontrat · ${fmt(notional, 0)} TL (vadeli ${fmt(fpx, 2)} × çarpan ${mult})`;
        const tot = api.indexStocks.reduce((s, x) => s + x.px * x.shares, 0);
        el.querySelector('[data-r=basket]').innerHTML = '<tr><th>Hisse</th><th class="n">Pay</th><th class="n">Adet</th><th class="n">Tam değer</th></tr>' +
          api.indexStocks.map((s) => { const w = (s.px * s.shares) / tot; const adet = Math.round((notional * w) / s.px); return `<tr><td>${s.sym}</td><td class="n">${fmt(w * 100, 2)}%</td><td class="n ${z(adet)}">${fmtI(adet)}</td><td class="n">${fmt(adet * s.px, 0)}</td></tr>`; }).join('');
      };
      el.querySelectorAll('[data-cm]').forEach((b) => (b.onclick = () => {
        cm = b.dataset.cm; el.querySelectorAll('[data-cm]').forEach((x) => x.classList.toggle('on', x === b));
        el.querySelector('[data-r=cl]').textContent = cm === 'amt' ? 'Tutar (TL)' : 'Kontrat';
        el.querySelector('[data-r=cv]').value = cm === 'amt' ? 1000000 : 1; calc();
      }));
      el.addEventListener('input', calc);
      calc();
      el.querySelector('[data-r=save]').onclick = async () => {
        const cfg = {};
        el.querySelectorAll('[data-k]').forEach((i) => { cfg[i.dataset.k] = i.type === 'checkbox' ? i.checked : i.type === 'number' ? +i.value : i.value.trim(); });
        if (!cfg.name) { toast('Bot adı girin'); return; }
        if (!cfg.dry && !(await confirmDlg('<b>Dry-run kapalı.</b><br>Bot gerçek emir gönderecek. Devam edilsin mi?', { ok: 'Devam', cls: 'warn' }))) return;
        if (edit) { Object.assign(edit, cfg); edit.note = [cfg.dry ? 'Dry-run' : '', cfg.closeOnly ? 'Yalnızca kapanış' : ''].filter(Boolean).join(', '); }
        else api.addBot(cfg);
        sh.close(); render(); toast(edit ? 'Bot kaydedildi' : 'Bot oluşturuldu');
      };
    }
    render();
    ctx.on('tick', render);
    ctx.on('bots', render);
  },
};

const ph = (id, title, group, faz) => ({
  id, title, group, faz,
  mount(root) { root.innerHTML = `<div class="ph-empty"><b>${title}</b><br>Bu panel masaüstünde de henüz yok (${faz}). Hazır olduğunda mobile de eklenecek.</div>`; },
});
export const placeholders = [
  ph('spreadchart', 'Spread Chart', 'PİYASA', 'Faz 4'),
  ph('stoporders', 'Stop Orders', 'İŞLEM', 'Faz 4'),
  ph('execreport', 'Execution Report', 'İŞLEM', 'Faz 5'),
  ph('botsjobs', 'Bots / Jobs', 'BOT', 'Faz 5'),
  ph('frabots', 'FRA Bots', 'BOT', 'Faz 5'),
  ph('rvt', 'RVT Ratios', 'BOT', 'Faz 5'),
  ph('pairgroups', 'Pair Groups', 'TANIMLAR', 'Faz 5'),
];

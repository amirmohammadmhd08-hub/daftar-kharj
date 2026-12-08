const $ = s => document.querySelector(s);
const el = (tag, props = {}, ...kids) => {
  const n = document.createElement(tag);
  for (const [k, v] of Object.entries(props)) {
    if (k === 'class') n.className = v; else if (k.startsWith('on')) n.addEventListener(k.slice(2), v);
    else if (k === 'text') n.textContent = v; else n[k] = v;
  }
  for (const c of kids.flat()) if (c != null) n.append(c);
  return n;
};
function load() {
  try { return Object.assign({ entries: [], budget: 0, catsOut: [], catsIn: [], hideOut: [], hideIn: [] }, JSON.parse(localStorage.getItem('daftar') || '{}')); }
  catch (e) { return { entries: [], budget: 0, catsOut: [], catsIn: [], hideOut: [], hideIn: [] }; }
}
let db = load();
const save = () => { try { localStorage.setItem('daftar', JSON.stringify(db)); } catch (e) { toast('ذخیره نشد؛ حافظه‌ی مرورگر پر یا بسته است'); } };
function toast(t) { const n = $('#toast'); n.textContent = t; n.classList.add('show'); setTimeout(() => n.classList.remove('show'), 2200); }
const cats = income => {
  const base = income ? INCOME_CATS : EXPENSE_CATS, custom = income ? db.catsIn : db.catsOut, hidden = income ? db.hideIn : db.hideOut;
  return [...base.filter(c => c !== 'سایر' && !hidden.includes(c)), ...custom.filter(c => !hidden.includes(c)), 'سایر'].filter((c, i, a) => a.indexOf(c) === i);
};

let tab = 'entry', month = monthKey(todayIso()), form = { income: false, cat: null, catTouched: false };

function render() {
  document.querySelectorAll('#nav button').forEach(b => b.classList.toggle('on', b.dataset.tab === tab));
  const main = $('#main'); main.replaceChildren();
  ({ entry: viewEntry, list: viewList, report: viewReport, settings: viewSettings })[tab](main);
}
document.querySelectorAll('#nav button').forEach(b => b.addEventListener('click', () => { tab = b.dataset.tab; render(); scrollTo(0, 0); }));

function monthNav(main) {
  main.append(el('div', { class: 'nav2' },
    el('button', { class: 'ghost', text: 'ماه قبل ›', onclick: () => { month = shiftMonth(month, -1); render(); } }),
    el('b', { text: monthTitle(month) }),
    el('button', { class: 'ghost', text: '‹ ماه بعد', onclick: () => { month = shiftMonth(month, 1); render(); } })));
}

function summaryCard(list) {
  const out = total(list, false), inc = total(list, true);
  const card = el('div', { class: 'card' },
    el('div', { class: 'row' }, el('span', { class: 'mut', text: 'خرج' }), el('b', { class: 'out', text: '\u200F−' + money(out) })),
    el('div', { class: 'row' }, el('span', { class: 'mut', text: 'درآمد' }), el('b', { class: 'inc', text: '\u200F＋' + money(inc) })),
    el('div', { class: 'row' }, el('span', { class: 'mut', text: 'مانده' }), el('b', { text: (inc - out < 0 ? '−' : '') + money(Math.abs(inc - out)) })));
  if (db.budget > 0) {
    const pct = Math.min(100, Math.round(out * 100 / db.budget));
    const left = db.budget - out;
    card.append(el('div', { class: 'mut', style: 'margin-top:10px', text: `بودجه ماه: ${money(out)} از ${money(db.budget)}` }),
      el('div', { class: 'bar ' + (left < 0 ? 'over' : pct >= 85 ? 'near' : '') }, el('div', { style: `width:${pct}%` })),
      el('div', { class: left < 0 ? 'out b' : 'b', text: left < 0 ? `${money(-left)} تومان بیشتر از بودجه` : `${money(left)} تومان مانده` }));
  }
  return card;
}

function viewEntry(main) {
  $('#title').textContent = 'دفتر خرج';
  main.append(summaryCard(monthEntries(db.entries, monthKey(todayIso()))));
  const names = cats(form.income);
  if (!form.cat || !names.includes(form.cat)) form.cat = names[0];
  const amount = el('input', { class: 'big', placeholder: 'مبلغ (هزار تومان)', inputMode: 'decimal', autocomplete: 'off' });
  const title = el('input', { placeholder: 'عنوان، مثلاً نان و پنیر', autocomplete: 'off' });
  const j = jalaliOf(todayIso());
  const date = el('input', { value: faDigits(`${j.y}/${pad(j.m)}/${pad(j.d)}`), inputMode: 'numeric' });
  const time = el('input', { type: 'time', value: nowTime() });
  const chips = el('div', { class: 'chips' });
  const drawChips = () => {
    chips.replaceChildren(...cats(form.income).map(c => el('button', { class: c === form.cat ? 'on' : '', text: c,
      onclick: () => { form.cat = c; form.catTouched = true; drawChips(); } })));
  };
  drawChips();
  title.addEventListener('input', () => {
    if (form.catTouched) return;
    const g = guessCategory(title.value, form.income);
    if (cats(form.income).includes(g)) { form.cat = g; drawChips(); }
  });
  const seg = el('div', { class: 'seg' },
    el('button', { class: form.income ? '' : 'on', text: '− خرج', onclick: () => { form.income = false; form.catTouched = false; form.cat = null; render(); } }),
    el('button', { class: form.income ? 'on' : '', text: '＋ دریافتی', onclick: () => { form.income = true; form.catTouched = false; form.cat = null; render(); } }));
  const add = () => {
    const value = thousandsToToman(amount.value);
    if (value <= 0) { toast('مبلغ را بنویس'); amount.focus(); return; }
    const p = latinDigits(date.value).split(/[\/\-.]/).map(Number);
    const iso = p.length === 3 ? jalaliToIso(p[0] < 100 ? 1400 + p[0] : p[0], p[1], p[2]) : null;
    if (!iso) { toast('تاریخ درست نیست؛ مثل ۱۴۰۵/۰۹/۱۷'); return; }
    if (value >= 10000000 && !confirm(`${money(value)} تومان ثبت شود؟`)) return;
    db.entries.push({ id: Date.now().toString(36) + Math.random().toString(36).slice(2, 6), amount: value,
      title: title.value.trim() || form.cat, cat: form.cat, income: form.income, date: iso, time: time.value || nowTime(), account: '' });
    save(); form.catTouched = false; toast('ثبت شد'); render();
  };
  amount.addEventListener('keydown', e => { if (e.key === 'Enter') add(); });
  main.append(seg, el('div', { class: 'card' }, amount, title, chips,
    el('div', { class: 'row' }, el('div', { style: 'flex:1' }, el('div', { class: 'mut', text: 'تاریخ (شمسی)' }), date),
      el('div', { style: 'flex:1' }, el('div', { class: 'mut', text: 'ساعت' }), time)),
    el('button', { style: 'width:100%;margin-top:8px', text: 'ثبت', onclick: add })));
  const recent = [...db.entries].sort((a, b) => (b.date + b.time).localeCompare(a.date + a.time)).slice(0, 5);
  if (recent.length) main.append(el('div', { class: 'card' }, el('div', { class: 'mut', text: 'آخرین ثبت‌ها' }), ...recent.map(entryRow)));
}

function entryRow(e) {
  return el('div', { class: 'item' },
    el('div', {}, el('div', { class: 'b', text: e.title }), el('div', { class: 'mut', text: `${e.cat} · ${faDigits(e.time)} · ${jalaliText(e.date)}` })),
    el('div', { class: (e.income ? 'inc' : 'out') + ' b', text: '\u200F' + (e.income ? '＋' : '−') + money(e.amount) }));
}

function viewList(main) {
  $('#title').textContent = 'فهرست';
  monthNav(main);
  const list = monthEntries(db.entries, month).sort((a, b) => (b.date + b.time).localeCompare(a.date + a.time));
  main.append(summaryCard(list));
  const q = el('input', { placeholder: 'جستجو در این ماه', type: 'search' });
  const box = el('div');
  const draw = () => {
    box.replaceChildren();
    const f = latinDigits(q.value).trim();
    const shown = list.filter(e => !f || (e.title + e.cat + e.amount).includes(f));
    if (!shown.length) { box.append(el('div', { class: 'card mut', text: 'موردی نیست' })); return; }
    let last = '';
    for (const e of shown) {
      if (e.date !== last) { last = e.date; box.append(el('div', { class: 'day', text: jalaliText(e.date) })); }
      box.append(el('div', { class: 'card', style: 'padding:6px 16px' }, entryRow(e),
        el('div', { style: 'text-align:left;padding-bottom:8px' }, el('button', { class: 'ghost', text: 'حذف', onclick: () => {
          if (!confirm('این ثبت حذف شود؟')) return;
          db.entries = db.entries.filter(x => x.id !== e.id); save(); render();
        } }))));
    }
  };
  q.addEventListener('input', draw); draw();
  main.append(q, box);
}

function viewReport(main) {
  $('#title').textContent = 'گزارش';
  monthNav(main);
  const list = monthEntries(db.entries, month);
  main.append(summaryCard(list));
  const rows = sumByCat(list.filter(e => !e.income)), sum = total(list, false);
  const card = el('div', { class: 'card' }, el('div', { class: 'b', text: 'خرج هر دسته' }));
  if (!rows.length) card.append(el('div', { class: 'mut', text: 'خرجی ثبت نشده' }));
  for (const [c, v] of rows) card.append(el('div', { style: 'margin-top:10px' },
    el('div', { class: 'row' }, el('span', { text: c }), el('span', { class: 'mut', text: `${money(v)} · ${faDigits(Math.round(v * 100 / sum))}٪` })),
    el('div', { class: 'bar' }, el('div', { style: `width:${Math.round(v * 100 / sum)}%` }))));
  main.append(card);
  // روند ۶ ماه
  const t = el('div', { class: 'card' }, el('div', { class: 'b', text: 'خرج ۶ ماه اخیر' }));
  const keys = [5, 4, 3, 2, 1, 0].map(d => shiftMonth(month, -d));
  const vals = keys.map(k => total(monthEntries(db.entries, k), false)), max = Math.max(1, ...vals);
  keys.forEach((k, i) => t.append(el('div', { style: 'margin-top:8px' },
    el('div', { class: 'row' }, el('span', { class: 'mut', text: monthTitle(k) }), el('span', { text: money(vals[i]) })),
    el('div', { class: 'bar' }, el('div', { style: `width:${Math.round(vals[i] * 100 / max)}%` })))));
  main.append(t);
}

function viewSettings(main) {
  $('#title').textContent = 'تنظیمات';
  const budget = el('input', { placeholder: 'بودجه ماه (هزار تومان)، خالی = بدون بودجه', inputMode: 'decimal',
    value: db.budget ? faDigits(db.budget / 1000) : '' });
  main.append(el('div', { class: 'card' }, el('div', { class: 'b', text: 'بودجه ماهانه' }), budget,
    el('button', { text: 'ذخیره بودجه', onclick: () => { db.budget = thousandsToToman(budget.value); save(); toast('ذخیره شد'); } })));
  const file = el('input', { type: 'file', accept: '.json,application/json,text/plain', hidden: true });
  file.addEventListener('change', async () => {
    try { const n = importBackup(db, await file.files[0].text()); save(); toast(`${faDigits(n)} ثبت جدید وارد شد`); render(); }
    catch (e) { toast('فایل پشتیبان درست نیست'); }
  });
  main.append(el('div', { class: 'card' }, el('div', { class: 'b', text: 'پشتیبان' }),
    el('div', { class: 'mut', style: 'margin:6px 0 10px', text: 'اطلاعات فقط داخل همین مرورگر ذخیره می‌شود. پاک کردن اطلاعات مرورگر آن را از بین می‌برد؛ پشتیبان بگیر. فایل با نسخه‌ی اندروید سازگار است.' }),
    el('div', { class: 'row' },
      el('button', { text: 'گرفتن پشتیبان', onclick: () => {
        const url = URL.createObjectURL(new Blob([exportBackup(db)], { type: 'application/json' }));
        const a = el('a', { href: url, download: `daftar-kharj-${todayIso()}.json` }); document.body.append(a); a.click(); a.remove();
        setTimeout(() => URL.revokeObjectURL(url), 5000);
      } }),
      el('button', { class: 'ghost', text: 'بازیابی از فایل', onclick: () => file.click() })), file));
  main.append(el('div', { class: 'card' }, el('div', { class: 'b', text: 'درباره' }),
    el('div', { class: 'mut', style: 'margin-top:6px', text: 'دفتر خرج، نسخه‌ی وب. بدون حساب کاربری، بدون اینترنت. سازنده: amirmohammadmhd08@gmail.com' })));
}

if ('serviceWorker' in navigator) addEventListener('load', () => navigator.serviceWorker.register('sw.js').catch(() => {}));
render();

// منطق خالص دفتر خرج (هم‌خوان با نسخه اندروید)
const EXPENSE_CATS = ['خوراک', 'رفت‌وآمد', 'خرید', 'قبض و اجاره', 'درمان', 'تفریح', 'اسنپ‌پی', 'دیجی‌پی', 'کارت به کارت', 'سایر'];
const INCOME_CATS = ['حقوق', 'فروش', 'طلب برگشتی', 'کارت به کارت', 'سایر'];
const MONTHS = ['فروردین', 'اردیبهشت', 'خرداد', 'تیر', 'مرداد', 'شهریور', 'مهر', 'آبان', 'آذر', 'دی', 'بهمن', 'اسفند'];

const faDigits = s => String(s).replace(/[0-9]/g, d => '۰۱۲۳۴۵۶۷۸۹'[d]);
const latinDigits = s => String(s).replace(/[۰-۹]/g, d => '۰۱۲۳۴۵۶۷۸۹'.indexOf(d)).replace(/[٠-٩]/g, d => '٠١٢٣٤٥٦٧٨٩'.indexOf(d));
const money = n => (n < 0 ? 'منفی ' : '') + faDigits(String(Math.abs(n)).replace(/\B(?=(\d{3})+$)/g, '٬'));

// عدد کادر مبلغ بر حسب هزار تومان است
function thousandsToToman(input) {
  let t = latinDigits(input).trim().replace(/٫/g, '.').replace(/\//g, '.');
  if (/^\d+[,،]\d{1,2}$/.test(t)) t = t.replace(/[,،]/, '.');
  const clean = t.replace(/[^\d.]/g, '');
  const v = parseFloat(clean);
  if (!isFinite(v) || v > 1e10) return 0;
  return Math.round(v * 1000);
}

function toJalali(gy, gm, gd) {
  const gdm = [0, 31, 59, 90, 120, 151, 181, 212, 243, 273, 304, 334];
  const gy2 = gm > 2 ? gy + 1 : gy;
  let days = 355666 + 365 * gy + Math.floor((gy2 + 3) / 4) - Math.floor((gy2 + 99) / 100) + Math.floor((gy2 + 399) / 400) + gd + gdm[gm - 1];
  let jy = -1595 + 33 * Math.floor(days / 12053);
  days %= 12053;
  jy += 4 * Math.floor(days / 1461);
  days %= 1461;
  if (days > 365) { jy += Math.floor((days - 1) / 365); days = (days - 1) % 365; }
  return days < 186
    ? { y: jy, m: 1 + Math.floor(days / 31), d: 1 + days % 31 }
    : { y: jy, m: 7 + Math.floor((days - 186) / 30), d: 1 + (days - 186) % 30 };
}
const jalaliOf = iso => { const [y, m, d] = iso.split('-').map(Number); return toJalali(y, m, d); };
const jalaliText = iso => { const j = jalaliOf(iso); return faDigits(`${j.d} ${MONTHS[j.m - 1]} ${j.y}`); };
const pad = n => String(n).padStart(2, '0');
const isoOf = dt => `${dt.getFullYear()}-${pad(dt.getMonth() + 1)}-${pad(dt.getDate())}`;
const todayIso = () => isoOf(new Date());
const nowTime = () => { const d = new Date(); return `${pad(d.getHours())}:${pad(d.getMinutes())}`; };

// تاریخ میلادی ISO از سال/ماه/روز شمسی؛ ناموجود: null
function jalaliToIso(jy, jm, jd) {
  let dt = new Date(jy + 621, 2, 1);
  for (let i = 0; i < 430; i++) {
    const j = toJalali(dt.getFullYear(), dt.getMonth() + 1, dt.getDate());
    if (j.y === jy && j.m === jm && j.d === jd) return isoOf(dt);
    dt = new Date(dt.getFullYear(), dt.getMonth(), dt.getDate() + 1);
  }
  return null;
}
const monthKey = iso => { const j = jalaliOf(iso); return j.y * 100 + j.m; };
const shiftMonth = (key, delta) => {
  let y = Math.floor(key / 100), m = (key % 100) + delta;
  while (m > 12) { m -= 12; y++; }
  while (m < 1) { m += 12; y--; }
  return y * 100 + m;
};
const monthTitle = key => faDigits(`${MONTHS[(key % 100) - 1]} ${Math.floor(key / 100)}`);

function guessCategory(title, income) {
  const has = p => new RegExp(p).test(title);
  if (income) {
    if (has('کارت[\\s‌]*به[\\s‌]*کارت')) return 'کارت به کارت';
    if (has('حقوق')) return 'حقوق';
    if (has('فروش|فروخت')) return 'فروش';
    if (has('طلب')) return 'طلب برگشتی';
    return 'سایر';
  }
  if (has('اسنپ[\\s‌]*پی')) return 'اسنپ‌پی';
  if (has('دیجی[\\s‌]*پی')) return 'دیجی‌پی';
  if (has('کارت[\\s‌]*به[\\s‌]*کارت')) return 'کارت به کارت';
  if (has('تاکسی|اسنپ|مترو|اتوبوس|بنزین')) return 'رفت‌وآمد';
  if (has('نان|ناهار|شام|صبحانه|میوه|غذا|رستوران|قهوه')) return 'خوراک';
  if (has('قبض|اجاره|شارژ')) return 'قبض و اجاره';
  if (has('دارو|دکتر')) return 'درمان';
  if (has('سینما|تفریح')) return 'تفریح';
  if (has('خرید|لباس')) return 'خرید';
  return 'سایر';
}

const monthEntries = (list, key) => list.filter(e => monthKey(e.date) === key);
function sumByCat(list) {
  const m = {};
  for (const e of list) m[e.cat] = (m[e.cat] || 0) + e.amount;
  return Object.entries(m).sort((a, b) => b[1] - a[1]);
}
const total = (list, income) => list.filter(e => e.income === income).reduce((s, e) => s + e.amount, 0);

// پشتیبان با قالب اندروید: ثبت‌ها با kind ورودی/خروجی
function exportBackup(db) {
  return JSON.stringify({
    entries: db.entries.map(e => ({ id: e.id, amount: e.amount, title: e.title, cat: e.cat,
      kind: e.income ? 'in' : 'out', date: e.date, time: e.time, account: e.account || '' })),
    installments: db.installments || [], dues: db.dues || [], templates: db.templates || [],
    catBudgets: db.catBudgets || {}, accounts: db.accounts || [], defaultAccount: db.defaultAccount || '',
    budget: db.budget || 0, catsOut: db.catsOut || [], catsIn: db.catsIn || [],
    hideOut: db.hideOut || [], hideIn: db.hideIn || []
  });
}
function importBackup(db, text) {
  const t = text.trim().replace(/^﻿/, '');
  const data = JSON.parse(t);
  const arr = Array.isArray(data) ? data : data.entries;
  if (!Array.isArray(arr)) throw new Error('bad');
  const have = new Set(db.entries.map(e => e.id));
  let added = 0;
  for (const o of arr) {
    if (!o.id || have.has(o.id)) continue;
    db.entries.push({ id: String(o.id), amount: +o.amount || 0, title: o.title || '', cat: o.cat || 'سایر',
      income: o.kind === 'in', date: o.date, time: o.time || '00:00', account: o.account || '' });
    added++;
  }
  if (!Array.isArray(data)) {
    for (const k of ['installments', 'dues', 'templates', 'accounts']) if (Array.isArray(data[k])) db[k] = data[k];
    for (const k of ['catsOut', 'catsIn', 'hideOut', 'hideIn']) if (Array.isArray(data[k])) db[k] = data[k];
    if (data.budget > 0) db.budget = data.budget;
    if (data.catBudgets && typeof data.catBudgets === 'object') db.catBudgets = data.catBudgets;
    if (typeof data.defaultAccount === 'string') db.defaultAccount = data.defaultAccount;
  }
  return added;
}
if (typeof module !== 'undefined') module.exports = { thousandsToToman, toJalali, jalaliToIso, guessCategory, money, monthKey, shiftMonth, exportBackup, importBackup, jalaliText };

'use strict';
// GAME CHARGE PRO admin panel. All data comes from /api/admin/* (server enforces super_admin).
// DOM is built with textContent only (no innerHTML with data) to avoid XSS.

const API = '/api/admin';
const STATUS_AR = {
  pending_payment: 'بانتظار الدفع', payment_review: 'مراجعة الدفع', paid: 'مدفوع',
  processing: 'قيد التنفيذ', completed: 'مكتمل', rejected: 'مرفوض', cancelled: 'ملغى',
};
const NEXT = {
  pending_payment: ['cancelled', 'rejected'],
  payment_review: ['paid', 'pending_payment', 'rejected'],
  paid: ['processing', 'completed', 'rejected'],
  processing: ['completed', 'rejected'], completed: [], rejected: [], cancelled: [],
};
const NEXT_LABEL = {
  paid: 'تأكيد الدفع', pending_payment: 'طلب إثبات جديد', rejected: 'رفض', cancelled: 'إلغاء',
  processing: 'بدء التنفيذ', completed: 'تم الشحن',
};

let token = sessionStorage.getItem('gcp_admin') || '';

function h(tag, props, ...kids) {
  const e = document.createElement(tag);
  for (const [k, v] of Object.entries(props || {})) {
    if (k === 'class') e.className = v;
    else if (k.startsWith('on')) e.addEventListener(k.slice(2), v);
    else if (k === 'value') e.value = v ?? '';
    else if (k === 'checked') e.checked = !!v;
    else if (v !== false && v != null) e.setAttribute(k, v);
  }
  kids.flat(Infinity).forEach((c) => { if (c != null && c !== false) e.append(c instanceof Node ? c : document.createTextNode(String(c))); });
  return e;
}
const $ = (s) => document.querySelector(s);
const money = (n) => Number(n || 0).toLocaleString('fr-DZ', { maximumFractionDigits: 2 }) + ' DZD';
const date = (d) => new Date(d).toLocaleString('fr-DZ');

function toast(msg) {
  const t = h('div', { class: 'toast' }, msg);
  document.body.append(t); setTimeout(() => t.remove(), 3000);
}

async function api(path, opts = {}) {
  const res = await fetch(API + path, {
    method: opts.method || 'GET',
    headers: { 'Content-Type': 'application/json', Authorization: 'Bearer ' + token },
    body: opts.body ? JSON.stringify(opts.body) : undefined,
  });
  if (res.status === 401 || res.status === 403) { logout(); throw new Error('unauthorized'); }
  const data = await res.json().catch(() => ({}));
  if (!res.ok) throw new Error(data.error || 'error ' + res.status);
  return data;
}
const act = async (fn, okMsg) => { try { await fn(); if (okMsg) toast(okMsg); } catch (e) { toast('خطأ: ' + e.message); } };

function table(headers, rows) {
  return h('div', { class: 'tablewrap' }, h('table', {},
    h('thead', {}, h('tr', {}, headers.map((x) => h('th', {}, x)))),
    h('tbody', {}, rows.length ? rows : h('tr', {}, h('td', { colspan: headers.length, class: 'muted' }, 'لا توجد بيانات')))));
}
const badge = (s) => h('span', { class: 'badge b-' + s }, STATUS_AR[s] || s);

// ---------- Modal ----------
function openModal(...content) { const b = $('#modalBody'); b.replaceChildren(...content); $('#modal').classList.remove('hidden'); }
function closeModal() { $('#modal').classList.add('hidden'); }
$('#modal').addEventListener('click', (e) => { if (e.target.id === 'modal') closeModal(); });

// ---------- Views ----------
const VIEWS = {
  dashboard: ['الإحصائيات والأرباح', viewDashboard],
  orders: ['الطلبات', viewOrders],
  games: ['الألعاب', viewGames],
  packages: ['الباقات والأسعار', viewPackages],
  payments: ['وسائل الدفع', viewPayments],
  users: ['المستخدمون', viewUsers],
  notifications: ['الإشعارات', viewNotifications],
  support: ['الدعم الفني', viewSupport],
  settings: ['الإعدادات', viewSettings],
  audit: ['سجل العمليات', viewAudit],
};
let current = 'dashboard';
let viewArg = null;

function go(name, arg) {
  current = name; viewArg = arg || null;
  document.querySelectorAll('#nav button').forEach((b) => b.classList.toggle('active', b.dataset.v === name));
  const main = $('#main'); main.replaceChildren(h('p', { class: 'muted' }, '...'));
  VIEWS[name][1](main).catch((e) => main.replaceChildren(h('p', { class: 'err' }, e.message)));
}
const refresh = () => go(current, viewArg);

async function viewDashboard(main) {
  const period = (viewArg && viewArg.period) || 'day';
  const s = await api('/stats?period=' + period);
  const t = s.totals;
  const stat = (label, val, cls) => h('div', { class: 'card stat ' + (cls || '') }, h('span', { class: 'muted' }, label), h('b', {}, val));
  main.replaceChildren(
    h('h2', {}, 'الإحصائيات والأرباح'),
    h('p', { class: 'muted' }, 'تُحتسب المبيعات والأرباح من الطلبات المكتملة فقط.'),
    h('div', { class: 'grid' },
      stat('إجمالي المبيعات', money(t.sales_dzd)),
      stat('تكاليف الشحن', money(t.costs_dzd)),
      stat('الأرباح الصافية', money(t.profit_dzd), 'profit'),
      stat('الطلبات المكتملة', t.orders_completed),
      stat('بانتظار مراجعة الدفع', s.by_status.payment_review || 0),
      stat('مدفوعة بانتظار الشحن', (s.by_status.paid || 0) + (s.by_status.processing || 0))),
    h('div', { class: 'row' },
      h('select', { onchange: (e) => go('dashboard', { period: e.target.value }) },
        [['day', 'تقرير يومي'], ['week', 'تقرير أسبوعي'], ['month', 'تقرير شهري']].map(([v, l]) =>
          h('option', { value: v, selected: v === s.period ? '' : null }, l)))),
    table(['الفترة', 'الطلبات', 'المبيعات', 'التكلفة', 'الربح'],
      s.series.map((r) => h('tr', {}, h('td', {}, String(r.period).slice(0, 10)), h('td', {}, r.orders),
        h('td', {}, money(r.sales_dzd)), h('td', {}, money(r.costs_dzd)), h('td', {}, money(r.profit_dzd))))));
}

async function viewOrders(main) {
  const f = viewArg || {};
  const orders = await api('/orders?' + new URLSearchParams({ status: f.status || '', q: f.q || '', user_id: f.user_id || '' }));
  const statusSel = h('select', {}, h('option', { value: '' }, 'كل الحالات'),
    Object.entries(STATUS_AR).map(([v, l]) => h('option', { value: v, selected: v === f.status ? '' : null }, l)));
  const q = h('input', { placeholder: 'بحث: رقم الطلب / Player ID', value: f.q || '' });
  main.replaceChildren(
    h('h2', {}, 'الطلبات' + (f.user_id ? ` (المستخدم #${f.user_id})` : '')),
    h('div', { class: 'row' }, statusSel, q,
      h('button', { class: 'btn primary', onclick: () => go('orders', { status: statusSel.value, q: q.value, user_id: f.user_id }) }, 'بحث')),
    table(['رقم الطلب', 'العميل', 'اللعبة / الباقة', 'Player ID', 'السعر', 'الربح', 'الحالة', 'التاريخ', ''],
      orders.map((o) => h('tr', {},
        h('td', {}, o.order_no), h('td', {}, o.user_name), h('td', {}, `${o.game_name} — ${o.package_title}`),
        h('td', {}, o.player_id), h('td', {}, money(o.price_dzd)), h('td', {}, money(o.profit_dzd)),
        h('td', {}, badge(o.status)), h('td', {}, date(o.created_at)),
        h('td', {}, h('button', { class: 'btn sm', onclick: () => orderModal(o) }, 'تفاصيل'))))));
}

async function orderModal(o) {
  const proofs = await api(`/orders/${o.id}/proofs`);
  const box = h('div', { class: 'proofs' }, proofs.length ? '' : h('span', { class: 'muted' }, 'لم يُرفع إثبات دفع'));
  for (const p of proofs) {
    try {
      const r = await fetch(`${API}/proofs/${encodeURIComponent(p.file_name)}`, { headers: { Authorization: 'Bearer ' + token } });
      if (!r.ok) throw new Error();
      box.append(h('img', { src: URL.createObjectURL(await r.blob()), alt: 'proof' }));
    } catch { box.append(h('span', { class: 'err' }, 'تعذر تحميل الصورة')); }
  }
  const note = h('textarea', { placeholder: 'ملاحظة (تظهر للعميل عند الرفض / طلب إثبات جديد)', value: o.admin_note || '' });
  const buttons = NEXT[o.status].map((s) => h('button', {
    class: 'btn ' + (s === 'paid' || s === 'completed' ? 'ok' : s === 'rejected' || s === 'cancelled' ? 'danger' : ''),
    onclick: () => act(async () => {
      if (s === 'paid' && !confirm('هل تحققت فعلياً من وصول المبلغ إلى حسابك؟')) return;
      await api(`/orders/${o.id}/status`, { method: 'PATCH', body: { status: s, note: note.value } });
      closeModal(); refresh();
    }, 'تم التحديث'),
  }, NEXT_LABEL[s]));
  openModal(
    h('h3', {}, 'طلب ' + o.order_no), badge(o.status),
    h('p', {}, `${o.game_name} — ${o.package_title}`),
    h('p', {}, 'Player ID: ', h('b', {}, o.player_id)),
    h('p', {}, `السعر: ${money(o.price_dzd)} | التكلفة: ${money(o.cost_dzd)} | الربح: ${money(o.profit_dzd)}`),
    h('p', {}, `الدفع: ${o.payment_method_name || '-'} | العميل: ${o.user_name} (${o.user_email})`),
    h('h4', {}, 'إثباتات الدفع'), box, note,
    h('div', { class: 'row' }, buttons,
      h('button', { class: 'btn', onclick: () => act(async () => { await api(`/orders/${o.id}/note`, { method: 'PATCH', body: { note: note.value } }); }, 'تم حفظ الملاحظة') }, 'حفظ الملاحظة فقط'),
      h('button', { class: 'btn ghost', onclick: closeModal }, 'إغلاق')),
    h('p', { class: 'muted' }, 'الشحن يتم يدوياً: نفّذه عند المورد ثم اضغط "تم الشحن". لا يُغيَّر أي طلب تلقائياً.'));
}

async function viewGames(main) {
  const games = await api('/games');
  const n = h('input', { placeholder: 'اسم اللعبة' }), c = h('input', { placeholder: 'العملة (Diamonds, UC...)' });
  const img = h('input', { placeholder: 'رابط الصورة (اختياري)' }), lbl = h('input', { placeholder: 'عنوان حقل المعرّف (Player ID)' });
  main.replaceChildren(
    h('h2', {}, 'الألعاب'),
    h('div', { class: 'card form' }, n, c, img, lbl,
      h('button', { class: 'btn primary', onclick: () => act(async () => {
        await api('/games', { method: 'POST', body: { name: n.value, currency_name: c.value, image_url: img.value, id_label: lbl.value } });
        refresh();
      }, 'تمت الإضافة') }, 'إضافة لعبة')),
    table(['#', 'الاسم', 'العملة', 'الصورة', 'نشطة', ''], games.map((g) => {
      const name = h('input', { value: g.name }), cur = h('input', { value: g.currency_name }), im = h('input', { value: g.image_url || '' });
      const active = h('input', { type: 'checkbox', checked: g.is_active });
      return h('tr', {}, h('td', {}, g.id), h('td', {}, name), h('td', {}, cur), h('td', {}, im),
        h('td', {}, active),
        h('td', {},
          h('button', { class: 'btn sm primary', onclick: () => act(async () => {
            await api('/games/' + g.id, { method: 'PATCH', body: { name: name.value, currency_name: cur.value, image_url: im.value, is_active: active.checked } });
          }, 'تم الحفظ') }, 'حفظ'), ' ',
          h('button', { class: 'btn sm', onclick: () => go('packages', { game_id: g.id }) }, 'الباقات'), ' ',
          h('button', { class: 'btn sm danger', onclick: () => confirm('حذف اللعبة؟') && act(async () => { await api('/games/' + g.id, { method: 'DELETE' }); refresh(); }, 'تم الحذف') }, 'حذف')));
    })));
}

async function viewPackages(main) {
  const games = await api('/games');
  if (!games.length) return main.replaceChildren(h('p', {}, 'أضف لعبة أولاً.'));
  const gid = (viewArg && viewArg.game_id) || games[0].id;
  const pk = await api('/packages?game_id=' + gid);
  const sel = h('select', { onchange: (e) => go('packages', { game_id: e.target.value }) },
    games.map((g) => h('option', { value: g.id, selected: g.id == gid ? '' : null }, g.name)));
  const t = h('input', { placeholder: 'اسم الباقة (مثال: 100 Diamonds)' }), a = h('input', { type: 'number', placeholder: 'الكمية' });
  const p = h('input', { type: 'number', placeholder: 'سعر البيع DZD' }), co = h('input', { type: 'number', placeholder: 'تكلفة المورد DZD' });
  const old = h('input', { type: 'number', placeholder: 'السعر القديم (اختياري)' }), off = h('input', { type: 'checkbox' });
  const margin = h('span', { class: 'muted' }, 'الهامش: -');
  const calc = () => { margin.textContent = 'الهامش: ' + (p.value && co.value ? money(p.value - co.value) : '-'); };
  p.addEventListener('input', calc); co.addEventListener('input', calc);
  main.replaceChildren(
    h('h2', {}, 'الباقات والأسعار'), h('div', { class: 'row' }, sel),
    h('div', { class: 'card form' }, t, a, p, co, old,
      h('label', {}, 'عرض/تخفيض', off), margin,
      h('button', { class: 'btn primary', onclick: () => act(async () => {
        await api('/packages', { method: 'POST', body: { game_id: gid, title: t.value, amount: a.value, price_dzd: p.value, cost_dzd: co.value, old_price_dzd: old.value, is_offer: off.checked } });
        refresh();
      }, 'تمت الإضافة') }, 'إضافة باقة')),
    table(['الباقة', 'الكمية', 'سعر البيع', 'التكلفة', 'السعر القديم', 'الهامش', 'عرض', 'نشطة', ''], pk.map((x) => {
      const ti = h('input', { value: x.title }), am = h('input', { type: 'number', value: x.amount });
      const pr = h('input', { type: 'number', value: x.price_dzd }), cs = h('input', { type: 'number', value: x.cost_dzd });
      const od = h('input', { type: 'number', value: x.old_price_dzd ?? '' });
      const of = h('input', { type: 'checkbox', checked: x.is_offer }), ac = h('input', { type: 'checkbox', checked: x.is_active });
      const mg = h('td', {}, money(x.margin_dzd));
      const upd = () => { mg.textContent = money(pr.value - cs.value); };
      pr.addEventListener('input', upd); cs.addEventListener('input', upd);
      return h('tr', {}, h('td', {}, ti), h('td', {}, am), h('td', {}, pr), h('td', {}, cs), h('td', {}, od), mg,
        h('td', {}, of), h('td', {}, ac),
        h('td', {},
          h('button', { class: 'btn sm primary', onclick: () => act(async () => {
            await api('/packages/' + x.id, { method: 'PATCH', body: { title: ti.value, amount: am.value, price_dzd: pr.value, cost_dzd: cs.value, old_price_dzd: od.value, is_offer: of.checked, is_active: ac.checked } });
          }, 'تم الحفظ') }, 'حفظ'), ' ',
          h('button', { class: 'btn sm danger', onclick: () => confirm('حذف الباقة؟') && act(async () => { await api('/packages/' + x.id, { method: 'DELETE' }); refresh(); }, 'تم الحذف') }, 'حذف')));
    })));
}

async function viewPayments(main) {
  const list = await api('/payment-methods');
  const ty = h('select', {}, ['baridimob', 'ccp', 'card', 'other'].map((v) => h('option', { value: v }, v)));
  const n = h('input', { placeholder: 'الاسم (مثال: BaridiMob)' }), d = h('input', { placeholder: 'البيانات: رقم الحساب / RIP / تعليمات' });
  main.replaceChildren(
    h('h2', {}, 'وسائل الدفع'),
    h('p', { class: 'muted' }, 'لا يوجد ربط آلي مع أي بنك: العميل يحوّل ويرفع إثباتاً وأنت تتحقق يدوياً.'),
    h('div', { class: 'card form' }, ty, n, d,
      h('button', { class: 'btn primary', onclick: () => act(async () => {
        await api('/payment-methods', { method: 'POST', body: { type: ty.value, name: n.value, details: d.value } }); refresh();
      }, 'تمت الإضافة') }, 'إضافة')),
    table(['النوع', 'الاسم', 'البيانات', 'نشطة', ''], list.map((m) => {
      const na = h('input', { value: m.name }), de = h('input', { value: m.details }), ac = h('input', { type: 'checkbox', checked: m.is_active });
      return h('tr', {}, h('td', {}, m.type), h('td', {}, na), h('td', {}, de), h('td', {}, ac),
        h('td', {}, h('button', { class: 'btn sm primary', onclick: () => act(async () => {
          await api('/payment-methods/' + m.id, { method: 'PATCH', body: { name: na.value, details: de.value, is_active: ac.checked } });
        }, 'تم الحفظ') }, 'حفظ')));
    })));
}

async function viewUsers(main) {
  const q = h('input', { placeholder: 'بحث بالاسم / البريد / الهاتف', value: (viewArg && viewArg.q) || '' });
  const users = await api('/users?q=' + encodeURIComponent((viewArg && viewArg.q) || ''));
  main.replaceChildren(
    h('h2', {}, 'المستخدمون'),
    h('div', { class: 'row' }, q, h('button', { class: 'btn primary', onclick: () => go('users', { q: q.value }) }, 'بحث')),
    table(['#', 'الاسم', 'البريد', 'الهاتف', 'الطلبات', 'التسجيل', 'الحالة', ''], users.map((u) => h('tr', {},
      h('td', {}, u.id), h('td', {}, u.name), h('td', {}, u.email), h('td', {}, u.phone || '-'),
      h('td', {}, u.orders_count), h('td', {}, date(u.created_at)),
      h('td', {}, u.role === 'super_admin' ? 'مدير' : u.is_banned ? 'محظور' : 'نشط'),
      h('td', {}, h('button', { class: 'btn sm', onclick: () => go('orders', { user_id: u.id }) }, 'طلباته'), ' ',
        u.role === 'user' && h('button', { class: 'btn sm ' + (u.is_banned ? 'ok' : 'danger'), onclick: () => act(async () => {
          await api(`/users/${u.id}/ban`, { method: 'PATCH', body: { banned: !u.is_banned } }); refresh();
        }, 'تم') }, u.is_banned ? 'إلغاء الحظر' : 'حظر'))))));
}

async function viewNotifications(main) {
  const uid = h('input', { type: 'number', placeholder: 'معرّف المستخدم (اتركه فارغاً للجميع)' });
  const ti = h('input', { placeholder: 'العنوان' }), bo = h('textarea', { placeholder: 'نص الإشعار / العرض' });
  main.replaceChildren(h('h2', {}, 'إرسال إشعار'),
    h('div', { class: 'card', style: 'display:grid;gap:8px;max-width:560px' }, uid, ti, bo,
      h('button', { class: 'btn primary', onclick: () => act(async () => {
        if (!uid.value && !confirm('سيُرسل الإشعار لجميع المستخدمين. متابعة؟')) return;
        await api('/notifications', { method: 'POST', body: { user_id: uid.value || null, title: ti.value, body: bo.value } });
        ti.value = ''; bo.value = ''; uid.value = '';
      }, 'تم الإرسال') }, 'إرسال'),
      h('p', { class: 'muted' }, 'تظهر الإشعارات في مركز الإشعارات داخل التطبيق. الإشعارات الفورية (Push) تتطلب ربط FCM لاحقاً.')));
}

async function viewSupport(main) {
  const list = await api('/support');
  main.replaceChildren(h('h2', {}, 'رسائل الدعم الفني'),
    table(['العميل', 'الرسالة', 'التاريخ', 'الرد'], list.map((m) => {
      const r = h('input', { placeholder: 'اكتب الرد', value: m.reply || '' });
      return h('tr', {}, h('td', {}, `${m.user_name} (${m.user_email})`), h('td', {}, m.message), h('td', {}, date(m.created_at)),
        h('td', {}, r, ' ', h('button', { class: 'btn sm primary', onclick: () => act(async () => {
          await api(`/support/${m.id}/reply`, { method: 'POST', body: { reply: r.value } }); refresh();
        }, 'تم الرد') }, 'إرسال')));
    })));
}

async function viewSettings(main) {
  const s = await api('/settings');
  const fields = [['app_name', 'اسم التطبيق'], ['logo_url', 'رابط الشعار'], ['primary_color', 'اللون الأساسي'],
    ['secondary_color', 'اللون الثانوي'], ['accent_color', 'اللون الإضافي'], ['support_phone', 'هاتف الدعم'],
    ['support_email', 'بريد الدعم'], ['support_whatsapp', 'واتساب الدعم'], ['languages', 'اللغات (ar,fr)'],
    ['maintenance_mode', 'وضع الصيانة (on/off)']];
  const inputs = Object.fromEntries(fields.map(([k]) => [k, h('input', { value: s[k] || '' })]));
  main.replaceChildren(h('h2', {}, 'إعدادات التطبيق'),
    h('div', { class: 'card', style: 'display:grid;gap:10px;max-width:560px' },
      fields.map(([k, l]) => h('label', { class: 'muted' }, l, inputs[k])),
      h('button', { class: 'btn primary', onclick: () => act(async () => {
        await api('/settings', { method: 'PUT', body: Object.fromEntries(fields.map(([k]) => [k, inputs[k].value])) });
      }, 'تم الحفظ') }, 'حفظ')));
}

async function viewAudit(main) {
  const list = await api('/audit');
  main.replaceChildren(h('h2', {}, 'سجل عمليات المدير'),
    table(['الوقت', 'المدير', 'العملية', 'الكيان', 'التفاصيل'], list.map((a) => h('tr', {},
      h('td', {}, date(a.created_at)), h('td', {}, a.admin_email), h('td', {}, a.action),
      h('td', {}, `${a.entity || ''} ${a.entity_id || ''}`), h('td', {}, JSON.stringify(a.details || {}).slice(0, 120))))));
}

// ---------- Auth ----------
function showApp() {
  $('#login').classList.add('hidden'); $('#app').classList.remove('hidden');
  $('#nav').replaceChildren(...Object.entries(VIEWS).map(([k, [label]]) =>
    h('button', { 'data-v': k, onclick: () => go(k) }, label)));
  go('dashboard');
}
function logout() {
  token = ''; sessionStorage.removeItem('gcp_admin');
  $('#app').classList.add('hidden'); $('#login').classList.remove('hidden');
}
$('#logout').addEventListener('click', logout);
$('#loginForm').addEventListener('submit', async (e) => {
  e.preventDefault(); $('#loginErr').textContent = '';
  try {
    const res = await fetch(API + '/login', { method: 'POST', headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ email: $('#email').value, password: $('#password').value }) });
    const data = await res.json();
    if (!res.ok) throw new Error(res.status === 429 ? 'محاولات كثيرة، انتظر قليلاً' : 'بيانات الدخول غير صحيحة');
    token = data.token; sessionStorage.setItem('gcp_admin', token); $('#password').value = ''; showApp();
  } catch (err) { $('#loginErr').textContent = err.message; }
});

if (token) showApp(); else $('#login').classList.remove('hidden');

const express = require('express');
const bcrypt = require('bcryptjs');
const path = require('path');
const pool = require('../db');
const rateLimit = require('express-rate-limit');
const { sign, requireAdmin, audit } = require('../middleware/auth');

const router = express.Router();
const wrap = (fn) => (req, res, next) => fn(req, res, next).catch(next);
const str = (v, max = 200) => (typeof v === 'string' ? v.trim().slice(0, max) : '');
const num = (v) => (v === '' || v == null ? NaN : Number(v));
const bad = (res, msg = 'invalid_input') => res.status(400).json({ error: msg });

// Admin login: only super_admin accounts succeed, with its own strict rate limit
router.post('/login',
  rateLimit({ windowMs: 15 * 60 * 1000, max: 10, standardHeaders: true, legacyHeaders: false }),
  wrap(async (req, res) => {
    const email = str(req.body.email, 120).toLowerCase();
    const password = typeof req.body.password === 'string' ? req.body.password : '';
    const u = (await pool.query(`SELECT * FROM users WHERE email=$1 AND role='super_admin'`, [email])).rows[0];
    if (!u || u.is_banned || !(await bcrypt.compare(password, u.password_hash)))
      return res.status(401).json({ error: 'invalid_credentials' });
    await audit(u.id, 'admin_login', 'user', u.id, { ip: req.ip });
    res.json({ token: sign(u, '8h'), user: { id: u.id, name: u.name, email: u.email } });
  }));

// Everything below requires a verified super_admin
router.use(requireAdmin);

// ---------- Games ----------
router.get('/games', wrap(async (req, res) => {
  res.json((await pool.query('SELECT * FROM games ORDER BY id')).rows);
}));

router.post('/games', wrap(async (req, res) => {
  const name = str(req.body.name, 80), currency = str(req.body.currency_name, 40);
  const slug = str(req.body.slug, 60).toLowerCase().replace(/[^a-z0-9-]+/g, '-') ||
    name.toLowerCase().replace(/[^a-z0-9]+/g, '-');
  if (!name || !currency || !slug) return bad(res);
  try {
    const { rows } = await pool.query(
      `INSERT INTO games (name,slug,currency_name,image_url,id_label) VALUES ($1,$2,$3,$4,$5) RETURNING *`,
      [name, slug, currency, str(req.body.image_url, 500) || null, str(req.body.id_label, 60) || 'Player ID']);
    await audit(req.user.id, 'game_create', 'game', rows[0].id, rows[0]);
    res.status(201).json(rows[0]);
  } catch (e) { if (e.code === '23505') return bad(res, 'slug_exists'); throw e; }
}));

router.patch('/games/:id', wrap(async (req, res) => {
  const id = parseInt(req.params.id, 10);
  const b = req.body, sets = [], vals = [];
  const add = (col, v) => { vals.push(v); sets.push(`${col}=$${vals.length}`); };
  if (b.name !== undefined) { if (!str(b.name)) return bad(res); add('name', str(b.name, 80)); }
  if (b.currency_name !== undefined) add('currency_name', str(b.currency_name, 40));
  if (b.image_url !== undefined) add('image_url', str(b.image_url, 500) || null);
  if (b.id_label !== undefined) add('id_label', str(b.id_label, 60) || 'Player ID');
  if (b.is_active !== undefined) add('is_active', !!b.is_active);
  if (!sets.length) return bad(res);
  vals.push(id);
  const { rows } = await pool.query(`UPDATE games SET ${sets.join(',')} WHERE id=$${vals.length} RETURNING *`, vals);
  if (!rows[0]) return res.status(404).json({ error: 'not_found' });
  await audit(req.user.id, 'game_update', 'game', id, b);
  res.json(rows[0]);
}));

// Games with orders can't be hard-deleted (history must stay intact): deactivate instead.
router.delete('/games/:id', wrap(async (req, res) => {
  const id = parseInt(req.params.id, 10);
  const used = (await pool.query('SELECT 1 FROM orders WHERE game_id=$1 LIMIT 1', [id])).rowCount;
  if (used) return res.status(409).json({ error: 'game_has_orders_deactivate_instead' });
  const { rowCount } = await pool.query('DELETE FROM games WHERE id=$1', [id]);
  if (!rowCount) return res.status(404).json({ error: 'not_found' });
  await audit(req.user.id, 'game_delete', 'game', id);
  res.json({ ok: true });
}));

// ---------- Packages ----------
router.get('/packages', wrap(async (req, res) => {
  const gameId = parseInt(req.query.game_id, 10) || null;
  const { rows } = await pool.query(
    `SELECT p.*, (p.price_dzd - p.cost_dzd) AS margin_dzd, g.name AS game_name
     FROM packages p JOIN games g ON g.id=p.game_id
     WHERE ($1::int IS NULL OR p.game_id=$1) ORDER BY p.game_id, p.price_dzd`, [gameId]);
  res.json(rows);
}));

function readPackage(b) {
  const out = {
    title: str(b.title, 100), amount: parseInt(b.amount, 10),
    price: num(b.price_dzd), cost: num(b.cost_dzd),
    old: b.old_price_dzd === '' || b.old_price_dzd == null ? null : num(b.old_price_dzd),
  };
  const ok = out.title && out.amount > 0 && out.price >= 0 && out.cost >= 0 && (out.old === null || out.old >= 0);
  return ok ? out : null;
}

router.post('/packages', wrap(async (req, res) => {
  const gameId = parseInt(req.body.game_id, 10), p = readPackage(req.body);
  if (!gameId || !p) return bad(res);
  try {
    const { rows } = await pool.query(
      `INSERT INTO packages (game_id,title,amount,price_dzd,cost_dzd,old_price_dzd,is_offer)
       VALUES ($1,$2,$3,$4,$5,$6,$7) RETURNING *`,
      [gameId, p.title, p.amount, p.price, p.cost, p.old, !!req.body.is_offer]);
    await audit(req.user.id, 'package_create', 'package', rows[0].id, rows[0]);
    res.status(201).json(rows[0]);
  } catch (e) { if (e.code === '23503') return bad(res, 'game_not_found'); throw e; }
}));

router.patch('/packages/:id', wrap(async (req, res) => {
  const id = parseInt(req.params.id, 10), b = req.body, sets = [], vals = [];
  const add = (col, v) => { vals.push(v); sets.push(`${col}=$${vals.length}`); };
  if (b.title !== undefined) add('title', str(b.title, 100));
  if (b.amount !== undefined) { const a = parseInt(b.amount, 10); if (!(a > 0)) return bad(res); add('amount', a); }
  if (b.price_dzd !== undefined) { const v = num(b.price_dzd); if (!(v >= 0)) return bad(res); add('price_dzd', v); }
  if (b.cost_dzd !== undefined) { const v = num(b.cost_dzd); if (!(v >= 0)) return bad(res); add('cost_dzd', v); }
  if (b.old_price_dzd !== undefined) {
    const v = b.old_price_dzd === '' || b.old_price_dzd === null ? null : num(b.old_price_dzd);
    if (v !== null && !(v >= 0)) return bad(res); add('old_price_dzd', v);
  }
  if (b.is_offer !== undefined) add('is_offer', !!b.is_offer);
  if (b.is_active !== undefined) add('is_active', !!b.is_active);
  if (!sets.length) return bad(res);
  vals.push(id);
  const { rows } = await pool.query(`UPDATE packages SET ${sets.join(',')} WHERE id=$${vals.length} RETURNING *`, vals);
  if (!rows[0]) return res.status(404).json({ error: 'not_found' });
  await audit(req.user.id, 'package_update', 'package', id, b);
  res.json(rows[0]);
}));

router.delete('/packages/:id', wrap(async (req, res) => {
  const id = parseInt(req.params.id, 10);
  const used = (await pool.query('SELECT 1 FROM orders WHERE package_id=$1 LIMIT 1', [id])).rowCount;
  if (used) return res.status(409).json({ error: 'package_has_orders_deactivate_instead' });
  const { rowCount } = await pool.query('DELETE FROM packages WHERE id=$1', [id]);
  if (!rowCount) return res.status(404).json({ error: 'not_found' });
  await audit(req.user.id, 'package_delete', 'package', id);
  res.json({ ok: true });
}));

// ---------- Payment methods ----------
router.get('/payment-methods', wrap(async (req, res) => {
  res.json((await pool.query('SELECT * FROM payment_methods ORDER BY id')).rows);
}));

router.post('/payment-methods', wrap(async (req, res) => {
  const type = str(req.body.type, 30), name = str(req.body.name, 80), details = str(req.body.details, 500);
  if (!type || !name || !details) return bad(res);
  const { rows } = await pool.query(
    'INSERT INTO payment_methods (type,name,details) VALUES ($1,$2,$3) RETURNING *', [type, name, details]);
  await audit(req.user.id, 'payment_method_create', 'payment_method', rows[0].id, { type, name });
  res.status(201).json(rows[0]);
}));

router.patch('/payment-methods/:id', wrap(async (req, res) => {
  const id = parseInt(req.params.id, 10), b = req.body, sets = [], vals = [];
  const add = (col, v) => { vals.push(v); sets.push(`${col}=$${vals.length}`); };
  if (b.type !== undefined) add('type', str(b.type, 30));
  if (b.name !== undefined) add('name', str(b.name, 80));
  if (b.details !== undefined) add('details', str(b.details, 500));
  if (b.is_active !== undefined) add('is_active', !!b.is_active);
  if (!sets.length) return bad(res);
  vals.push(id);
  const { rows } = await pool.query(`UPDATE payment_methods SET ${sets.join(',')} WHERE id=$${vals.length} RETURNING *`, vals);
  if (!rows[0]) return res.status(404).json({ error: 'not_found' });
  await audit(req.user.id, 'payment_method_update', 'payment_method', id, { fields: Object.keys(b) });
  res.json(rows[0]);
}));

// ---------- Orders ----------
// Allowed manual transitions. "paid" is only reachable via explicit admin confirmation.
const TRANSITIONS = {
  pending_payment: ['cancelled', 'rejected'],
  payment_review: ['paid', 'pending_payment', 'rejected'],
  paid: ['processing', 'completed', 'rejected'],
  processing: ['completed', 'rejected'],
  completed: [], rejected: [], cancelled: [],
};

router.get('/orders', wrap(async (req, res) => {
  const status = str(req.query.status, 30), q = str(req.query.q, 60);
  const userId = parseInt(req.query.user_id, 10) || null;
  const { rows } = await pool.query(
    `SELECT o.*, (o.price_dzd - o.cost_dzd) AS profit_dzd, u.name AS user_name, u.email AS user_email,
            pm.name AS payment_method_name,
            (SELECT count(*) FROM payment_proofs WHERE order_id=o.id)::int AS proofs
     FROM orders o JOIN users u ON u.id=o.user_id LEFT JOIN payment_methods pm ON pm.id=o.payment_method_id
     WHERE ($1='' OR o.status=$1) AND ($2='' OR o.order_no ILIKE '%'||$2||'%' OR o.player_id ILIKE '%'||$2||'%')
       AND ($3::int IS NULL OR o.user_id=$3)
     ORDER BY o.created_at DESC LIMIT 300`, [status, q, userId]);
  res.json(rows);
}));

router.get('/orders/:id/proofs', wrap(async (req, res) => {
  res.json((await pool.query(
    'SELECT id,file_name,uploaded_at FROM payment_proofs WHERE order_id=$1 ORDER BY id', [parseInt(req.params.id, 10) || 0])).rows);
}));

// Proof images are served only to the verified admin, never as public static files
router.get('/proofs/:file', wrap(async (req, res) => {
  const file = path.basename(req.params.file);
  const ok = (await pool.query('SELECT 1 FROM payment_proofs WHERE file_name=$1', [file])).rowCount;
  if (!ok) return res.status(404).json({ error: 'not_found' });
  res.sendFile(path.join(__dirname, '..', '..', 'uploads', file));
}));

router.patch('/orders/:id/status', wrap(async (req, res) => {
  const id = parseInt(req.params.id, 10), next = str(req.body.status, 30), note = str(req.body.note, 500);
  const client = await pool.connect();
  try {
    await client.query('BEGIN');
    const o = (await client.query('SELECT * FROM orders WHERE id=$1 FOR UPDATE', [id])).rows[0];
    if (!o) { await client.query('ROLLBACK'); return res.status(404).json({ error: 'not_found' }); }
    if (!(TRANSITIONS[o.status] || []).includes(next)) {
      await client.query('ROLLBACK');
      return res.status(409).json({ error: `transition_not_allowed: ${o.status} -> ${next}` });
    }
    if (next === 'paid' && (await client.query('SELECT 1 FROM payment_proofs WHERE order_id=$1 LIMIT 1', [id])).rowCount === 0) {
      await client.query('ROLLBACK');
      return res.status(409).json({ error: 'no_payment_proof_to_verify' });
    }
    await client.query(
      `UPDATE orders SET status=$1, admin_note=COALESCE(NULLIF($2,''), admin_note), updated_at=now() WHERE id=$3`,
      [next, note, id]);
    const msg = {
      paid: 'تم التحقق من الدفع وسيبدأ تنفيذ الشحن.',
      processing: 'طلبك قيد التنفيذ.',
      completed: 'تم تنفيذ الشحن بنجاح.',
      rejected: 'تم رفض الطلب.' + (note ? ' السبب: ' + note : ''),
      pending_payment: 'يرجى إعادة رفع إثبات دفع صحيح.' + (note ? ' ' + note : ''),
      cancelled: 'تم إلغاء الطلب.',
    }[next];
    await client.query('INSERT INTO notifications (user_id,title,body) VALUES ($1,$2,$3)',
      [o.user_id, `طلب ${o.order_no}`, msg]);
    await client.query('COMMIT');
    await audit(req.user.id, 'order_status', 'order', id, { from: o.status, to: next, note });
    res.json({ ok: true, status: next });
  } catch (e) { await client.query('ROLLBACK').catch(() => {}); throw e; }
  finally { client.release(); }
}));

router.patch('/orders/:id/note', wrap(async (req, res) => {
  const id = parseInt(req.params.id, 10), note = str(req.body.note, 500);
  const { rowCount } = await pool.query('UPDATE orders SET admin_note=$1, updated_at=now() WHERE id=$2', [note || null, id]);
  if (!rowCount) return res.status(404).json({ error: 'not_found' });
  await audit(req.user.id, 'order_note', 'order', id, { note });
  res.json({ ok: true });
}));

// ---------- Users ----------
router.get('/users', wrap(async (req, res) => {
  const q = str(req.query.q, 60);
  const { rows } = await pool.query(
    `SELECT u.id,u.name,u.email,u.phone,u.role,u.is_banned,u.created_at,
            (SELECT count(*) FROM orders WHERE user_id=u.id)::int AS orders_count
     FROM users u WHERE ($1='' OR u.name ILIKE '%'||$1||'%' OR u.email ILIKE '%'||$1||'%' OR u.phone ILIKE '%'||$1||'%')
     ORDER BY u.created_at DESC LIMIT 200`, [q]);
  res.json(rows);
}));

router.patch('/users/:id/ban', wrap(async (req, res) => {
  const id = parseInt(req.params.id, 10), banned = !!req.body.banned;
  if (id === req.user.id) return res.status(400).json({ error: 'cannot_ban_yourself' });
  const { rows } = await pool.query(
    `UPDATE users SET is_banned=$1 WHERE id=$2 AND role='user' RETURNING id,is_banned`, [banned, id]);
  if (!rows[0]) return res.status(404).json({ error: 'not_found' });
  await audit(req.user.id, banned ? 'user_ban' : 'user_unban', 'user', id);
  res.json(rows[0]);
}));

// ---------- Profit & reports (only COMPLETED orders count as sales) ----------
router.get('/stats', wrap(async (req, res) => {
  const period = ['day', 'week', 'month'].includes(req.query.period) ? req.query.period : 'day';
  const totals = (await pool.query(
    `SELECT count(*)::int AS orders_completed,
            COALESCE(sum(price_dzd),0) AS sales_dzd,
            COALESCE(sum(cost_dzd),0)  AS costs_dzd,
            COALESCE(sum(price_dzd-cost_dzd),0) AS profit_dzd
     FROM orders WHERE status='completed'`)).rows[0];
  const counts = (await pool.query('SELECT status, count(*)::int AS n FROM orders GROUP BY status')).rows;
  const series = (await pool.query(
    `SELECT date_trunc($1, updated_at)::date AS period, count(*)::int AS orders,
            sum(price_dzd) AS sales_dzd, sum(cost_dzd) AS costs_dzd, sum(price_dzd-cost_dzd) AS profit_dzd
     FROM orders WHERE status='completed' GROUP BY 1 ORDER BY 1 DESC LIMIT 31`, [period])).rows;
  res.json({ totals, by_status: Object.fromEntries(counts.map((c) => [c.status, c.n])), period, series });
}));

// ---------- Notifications ----------
router.post('/notifications', wrap(async (req, res) => {
  const title = str(req.body.title, 120), body = str(req.body.body, 1000);
  const userId = req.body.user_id ? parseInt(req.body.user_id, 10) : null;
  if (!title || !body) return bad(res);
  if (userId && !(await pool.query('SELECT 1 FROM users WHERE id=$1', [userId])).rowCount)
    return res.status(404).json({ error: 'user_not_found' });
  const { rows } = await pool.query(
    'INSERT INTO notifications (user_id,title,body) VALUES ($1,$2,$3) RETURNING id', [userId, title, body]);
  await audit(req.user.id, userId ? 'notify_user' : 'notify_all', 'notification', rows[0].id, { title, userId });
  res.status(201).json(rows[0]);
}));

// ---------- Support ----------
router.get('/support', wrap(async (req, res) => {
  res.json((await pool.query(
    `SELECT s.*, u.name AS user_name, u.email AS user_email FROM support_messages s
     JOIN users u ON u.id=s.user_id ORDER BY (s.reply IS NULL) DESC, s.created_at DESC LIMIT 200`)).rows);
}));

router.post('/support/:id/reply', wrap(async (req, res) => {
  const id = parseInt(req.params.id, 10), reply = str(req.body.reply, 2000);
  if (!reply) return bad(res);
  const { rows } = await pool.query(
    'UPDATE support_messages SET reply=$1, replied_at=now() WHERE id=$2 RETURNING user_id', [reply, id]);
  if (!rows[0]) return res.status(404).json({ error: 'not_found' });
  await pool.query('INSERT INTO notifications (user_id,title,body) VALUES ($1,$2,$3)',
    [rows[0].user_id, 'رد من الدعم الفني', reply]);
  await audit(req.user.id, 'support_reply', 'support', id);
  res.json({ ok: true });
}));

// ---------- Settings ----------
const SETTING_KEYS = ['app_name', 'logo_url', 'primary_color', 'secondary_color', 'accent_color',
  'support_phone', 'support_email', 'support_whatsapp', 'languages', 'maintenance_mode'];

router.get('/settings', wrap(async (req, res) => {
  const { rows } = await pool.query('SELECT key,value FROM settings');
  res.json(Object.fromEntries(rows.map((r) => [r.key, r.value])));
}));

router.put('/settings', wrap(async (req, res) => {
  const changed = {};
  for (const k of SETTING_KEYS) {
    if (req.body[k] !== undefined) {
      const v = str(String(req.body[k]), 500);
      await pool.query(
        'INSERT INTO settings (key,value) VALUES ($1,$2) ON CONFLICT (key) DO UPDATE SET value=EXCLUDED.value', [k, v]);
      changed[k] = v;
    }
  }
  await audit(req.user.id, 'settings_update', 'settings', null, changed);
  res.json({ ok: true, changed });
}));

// ---------- Audit log ----------
router.get('/audit', wrap(async (req, res) => {
  res.json((await pool.query(
    `SELECT a.*, u.email AS admin_email FROM audit_log a JOIN users u ON u.id=a.admin_id
     ORDER BY a.created_at DESC LIMIT 300`)).rows);
}));

module.exports = router;

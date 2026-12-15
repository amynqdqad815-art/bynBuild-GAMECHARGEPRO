const express = require('express');
const bcrypt = require('bcryptjs');
const crypto = require('crypto');
const path = require('path');
const fs = require('fs');
const multer = require('multer');
const pool = require('../db');
const { sign, requireAuth } = require('../middleware/auth');

const router = express.Router();
const wrap = (fn) => (req, res, next) => fn(req, res, next).catch(next);

const UPLOAD_DIR = path.join(__dirname, '..', '..', 'uploads');
fs.mkdirSync(UPLOAD_DIR, { recursive: true });

const ALLOWED = { 'image/jpeg': '.jpg', 'image/png': '.png', 'image/webp': '.webp' };
const upload = multer({
  storage: multer.diskStorage({
    destination: UPLOAD_DIR,
    filename: (req, file, cb) => cb(null, crypto.randomBytes(16).toString('hex') + ALLOWED[file.mimetype]),
  }),
  limits: { fileSize: 5 * 1024 * 1024 },
  fileFilter: (req, file, cb) => cb(null, !!ALLOWED[file.mimetype]),
});

const str = (v, max = 200) => (typeof v === 'string' ? v.trim().slice(0, max) : '');
const EMAIL_RE = /^[^\s@]+@[^\s@]+\.[^\s@]+$/;

// ---------- Auth ----------
router.post('/auth/register', wrap(async (req, res) => {
  const name = str(req.body.name, 80), email = str(req.body.email, 120).toLowerCase();
  const phone = str(req.body.phone, 30), password = typeof req.body.password === 'string' ? req.body.password : '';
  if (!name || !EMAIL_RE.test(email) || password.length < 8 || password.length > 100)
    return res.status(400).json({ error: 'invalid_input' });
  const hash = await bcrypt.hash(password, 12);
  try {
    const { rows } = await pool.query(
      `INSERT INTO users (name,email,phone,password_hash) VALUES ($1,$2,$3,$4)
       RETURNING id,name,email,phone,role`, [name, email, phone || null, hash]);
    res.status(201).json({ token: sign(rows[0], '7d'), user: rows[0] });
  } catch (e) {
    if (e.code === '23505') return res.status(409).json({ error: 'email_taken' });
    throw e;
  }
}));

router.post('/auth/login', wrap(async (req, res) => {
  const email = str(req.body.email, 120).toLowerCase();
  const password = typeof req.body.password === 'string' ? req.body.password : '';
  const { rows } = await pool.query('SELECT * FROM users WHERE email=$1', [email]);
  const u = rows[0];
  // same response for unknown email and wrong password
  if (!u || !(await bcrypt.compare(password, u.password_hash)))
    return res.status(401).json({ error: 'invalid_credentials' });
  if (u.is_banned) return res.status(403).json({ error: 'account_banned' });
  const user = { id: u.id, name: u.name, email: u.email, phone: u.phone, role: u.role };
  res.json({ token: sign(user, '7d'), user });
}));

router.get('/me', requireAuth, (req, res) => res.json(req.user));

router.patch('/me', requireAuth, wrap(async (req, res) => {
  const name = str(req.body.name, 80) || req.user.name;
  const phone = str(req.body.phone, 30) || null;
  const { rows } = await pool.query(
    'UPDATE users SET name=$1, phone=$2 WHERE id=$3 RETURNING id,name,email,phone,role',
    [name, phone, req.user.id]);
  res.json(rows[0]);
}));

// ---------- Public catalog ----------
router.get('/games', wrap(async (req, res) => {
  const q = str(req.query.q, 50);
  const { rows } = await pool.query(
    `SELECT id,name,slug,currency_name,image_url,id_label FROM games
     WHERE is_active AND ($1 = '' OR name ILIKE '%' || $1 || '%') ORDER BY id`, [q]);
  res.json(rows);
}));

router.get('/games/:id/packages', wrap(async (req, res) => {
  const { rows } = await pool.query(
    `SELECT p.id,p.title,p.amount,p.price_dzd,p.old_price_dzd,p.is_offer
     FROM packages p JOIN games g ON g.id=p.game_id
     WHERE p.game_id=$1 AND p.is_active AND g.is_active ORDER BY p.price_dzd`, [parseInt(req.params.id, 10) || 0]);
  res.json(rows);
}));

router.get('/offers', wrap(async (req, res) => {
  const { rows } = await pool.query(
    `SELECT p.id,p.title,p.amount,p.price_dzd,p.old_price_dzd,g.id AS game_id,g.name AS game_name
     FROM packages p JOIN games g ON g.id=p.game_id
     WHERE p.is_offer AND p.is_active AND g.is_active ORDER BY p.created_at DESC LIMIT 20`);
  res.json(rows);
}));

router.get('/latest-packages', wrap(async (req, res) => {
  const { rows } = await pool.query(
    `SELECT p.id,p.title,p.amount,p.price_dzd,g.id AS game_id,g.name AS game_name
     FROM packages p JOIN games g ON g.id=p.game_id
     WHERE p.is_active AND g.is_active ORDER BY p.created_at DESC LIMIT 10`);
  res.json(rows);
}));

// Only completed orders, no user identity, no player ID
router.get('/recent-orders', wrap(async (req, res) => {
  const { rows } = await pool.query(
    `SELECT game_name, package_title, updated_at FROM orders
     WHERE status='completed' ORDER BY updated_at DESC LIMIT 10`);
  res.json(rows);
}));

router.get('/payment-methods', wrap(async (req, res) => {
  const { rows } = await pool.query(
    'SELECT id,type,name,details FROM payment_methods WHERE is_active ORDER BY id');
  res.json(rows);
}));

router.get('/settings', wrap(async (req, res) => {
  const { rows } = await pool.query('SELECT key,value FROM settings');
  res.json(Object.fromEntries(rows.map((r) => [r.key, r.value])));
}));

// ---------- Orders ----------
function orderNo() {
  const d = new Date().toISOString().slice(2, 10).replace(/-/g, '');
  return `GCP-${d}-${crypto.randomBytes(3).toString('hex').toUpperCase()}`;
}

// Price and cost come from the database, never from the client.
router.post('/orders', requireAuth, wrap(async (req, res) => {
  const packageId = parseInt(req.body.package_id, 10);
  const methodId = parseInt(req.body.payment_method_id, 10);
  const playerId = str(req.body.player_id, 60);
  if (!packageId || !methodId || playerId.length < 3) return res.status(400).json({ error: 'invalid_input' });

  const pk = (await pool.query(
    `SELECT p.id,p.title,p.price_dzd,p.cost_dzd,g.id AS game_id,g.name AS game_name
     FROM packages p JOIN games g ON g.id=p.game_id
     WHERE p.id=$1 AND p.is_active AND g.is_active`, [packageId])).rows[0];
  if (!pk) return res.status(404).json({ error: 'package_not_available' });
  const pm = (await pool.query('SELECT id FROM payment_methods WHERE id=$1 AND is_active', [methodId])).rows[0];
  if (!pm) return res.status(400).json({ error: 'payment_method_not_available' });

  const { rows } = await pool.query(
    `INSERT INTO orders (order_no,user_id,game_id,package_id,player_id,game_name,package_title,
       price_dzd,cost_dzd,payment_method_id)
     VALUES ($1,$2,$3,$4,$5,$6,$7,$8,$9,$10) RETURNING *`,
    [orderNo(), req.user.id, pk.game_id, pk.id, playerId, pk.game_name, pk.title, pk.price_dzd, pk.cost_dzd, pm.id]);
  const o = rows[0];
  delete o.cost_dzd; // internal
  res.status(201).json(o);
}));

const ORDER_COLS = `o.id,o.order_no,o.game_name,o.package_title,o.player_id,o.price_dzd,o.status,
  o.payment_method_id,o.admin_note,o.created_at,o.updated_at`;

router.get('/orders', requireAuth, wrap(async (req, res) => {
  const { rows } = await pool.query(
    `SELECT ${ORDER_COLS} FROM orders o WHERE o.user_id=$1 ORDER BY o.created_at DESC LIMIT 200`, [req.user.id]);
  res.json(rows);
}));

router.get('/orders/:id', requireAuth, wrap(async (req, res) => {
  const { rows } = await pool.query(
    `SELECT ${ORDER_COLS},
       (SELECT count(*) FROM payment_proofs WHERE order_id=o.id)::int AS proofs
     FROM orders o WHERE o.id=$1 AND o.user_id=$2`, [parseInt(req.params.id, 10) || 0, req.user.id]);
  if (!rows[0]) return res.status(404).json({ error: 'not_found' });
  res.json(rows[0]);
}));

// Uploading a proof only moves the order to "payment_review". It is NOT payment confirmation.
router.post('/orders/:id/proof', requireAuth, upload.single('proof'), wrap(async (req, res) => {
  if (!req.file) return res.status(400).json({ error: 'image_required (jpg/png/webp, max 5MB)' });
  const id = parseInt(req.params.id, 10) || 0;
  const o = (await pool.query('SELECT id,status FROM orders WHERE id=$1 AND user_id=$2', [id, req.user.id])).rows[0];
  if (!o || !['pending_payment', 'payment_review'].includes(o.status)) {
    fs.unlink(req.file.path, () => {});
    return res.status(o ? 409 : 404).json({ error: o ? 'order_not_accepting_proof' : 'not_found' });
  }
  await pool.query('INSERT INTO payment_proofs (order_id,file_name) VALUES ($1,$2)', [id, req.file.filename]);
  await pool.query(`UPDATE orders SET status='payment_review', updated_at=now() WHERE id=$1`, [id]);
  res.status(201).json({ status: 'payment_review' });
}));

router.post('/orders/:id/cancel', requireAuth, wrap(async (req, res) => {
  const { rowCount } = await pool.query(
    `UPDATE orders SET status='cancelled', updated_at=now()
     WHERE id=$1 AND user_id=$2 AND status='pending_payment'`, [parseInt(req.params.id, 10) || 0, req.user.id]);
  if (!rowCount) return res.status(409).json({ error: 'cannot_cancel' });
  res.json({ status: 'cancelled' });
}));

// ---------- Notifications & support ----------
router.get('/notifications', requireAuth, wrap(async (req, res) => {
  const { rows } = await pool.query(
    `SELECT id,title,body,created_at FROM notifications
     WHERE user_id=$1 OR (user_id IS NULL AND created_at >= $2)
     ORDER BY created_at DESC LIMIT 100`, [req.user.id, (await pool.query('SELECT created_at FROM users WHERE id=$1', [req.user.id])).rows[0].created_at]);
  res.json(rows);
}));

router.post('/support', requireAuth, wrap(async (req, res) => {
  const message = str(req.body.message, 2000);
  if (message.length < 3) return res.status(400).json({ error: 'invalid_input' });
  const { rows } = await pool.query(
    'INSERT INTO support_messages (user_id,message) VALUES ($1,$2) RETURNING id,created_at', [req.user.id, message]);
  res.status(201).json(rows[0]);
}));

router.get('/support', requireAuth, wrap(async (req, res) => {
  const { rows } = await pool.query(
    'SELECT id,message,reply,created_at,replied_at FROM support_messages WHERE user_id=$1 ORDER BY created_at DESC LIMIT 100',
    [req.user.id]);
  res.json(rows);
}));

module.exports = router;

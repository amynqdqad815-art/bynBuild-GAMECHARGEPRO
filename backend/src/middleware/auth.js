const jwt = require('jsonwebtoken');
const pool = require('../db');

function sign(user, expiresIn) {
  return jwt.sign({ sub: user.id, role: user.role }, process.env.JWT_SECRET, { expiresIn });
}

// Loads the user from the DB on every request, so bans and role changes apply immediately.
async function requireAuth(req, res, next) {
  try {
    const h = req.headers.authorization || '';
    const token = h.startsWith('Bearer ') ? h.slice(7) : null;
    if (!token) return res.status(401).json({ error: 'unauthorized' });
    const payload = jwt.verify(token, process.env.JWT_SECRET);
    const { rows } = await pool.query(
      'SELECT id, name, email, phone, role, is_banned FROM users WHERE id=$1', [payload.sub]);
    const u = rows[0];
    if (!u) return res.status(401).json({ error: 'unauthorized' });
    if (u.is_banned) return res.status(403).json({ error: 'account_banned' });
    req.user = u;
    next();
  } catch (e) {
    res.status(401).json({ error: 'unauthorized' });
  }
}

// Role is checked against the database, never trusted from the token alone.
function requireAdmin(req, res, next) {
  requireAuth(req, res, () => {
    if (req.user.role !== 'super_admin') return res.status(403).json({ error: 'forbidden' });
    next();
  });
}

async function audit(adminId, action, entity, entityId, details) {
  await pool.query(
    'INSERT INTO audit_log (admin_id, action, entity, entity_id, details) VALUES ($1,$2,$3,$4,$5)',
    [adminId, action, entity, entityId == null ? null : String(entityId), details ? JSON.stringify(details) : null]
  );
}

module.exports = { sign, requireAuth, requireAdmin, audit };

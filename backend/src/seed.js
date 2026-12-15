require('dotenv').config();
const bcrypt = require('bcryptjs');
const pool = require('./db');

// Creates the SUPER ADMIN from ADMIN_EMAIL / ADMIN_PASSWORD and the six games
// from the spec (names only: no packages, no prices, no fake orders).
// The owner then adds packages and prices from the admin panel.
const GAMES = [
  ['Free Fire', 'free-fire', 'Diamonds', 'Player ID'],
  ['PUBG Mobile', 'pubg-mobile', 'UC', 'Player ID'],
  ['Mobile Legends', 'mobile-legends', 'Diamonds', 'User ID + Zone ID'],
  ['Roblox', 'roblox', 'Robux', 'Username'],
  ['Call of Duty Mobile', 'cod-mobile', 'CP', 'UID'],
  ['FC Mobile', 'fc-mobile', 'Points', 'Account ID'],
];

(async () => {
  const email = (process.env.ADMIN_EMAIL || '').trim().toLowerCase();
  const password = process.env.ADMIN_PASSWORD || '';
  if (!email || password.length < 12) {
    throw new Error('Set ADMIN_EMAIL and an ADMIN_PASSWORD of at least 12 characters in .env');
  }
  const hash = await bcrypt.hash(password, 12);
  await pool.query(
    `INSERT INTO users (name, email, password_hash, role)
     VALUES ($1,$2,$3,'super_admin')
     ON CONFLICT (email) DO NOTHING`,
    [process.env.ADMIN_NAME || 'Owner', email, hash]
  );
  for (const [name, slug, cur, idLabel] of GAMES) {
    await pool.query(
      `INSERT INTO games (name, slug, currency_name, id_label) VALUES ($1,$2,$3,$4)
       ON CONFLICT (slug) DO NOTHING`,
      [name, slug, cur, idLabel]
    );
  }
  console.log('Seed done. Remove ADMIN_PASSWORD from .env now.');
  await pool.end();
})().catch((e) => { console.error(e.message); process.exit(1); });

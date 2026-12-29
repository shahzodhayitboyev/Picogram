'use strict';
// Mini App: foydalanuvchi faqat Telegram imzolagan initData orqali taniladi
const crypto = require('node:crypto');
const { db } = require('../lib');

function verify(initData, token, now = Date.now()) {
  const data = new URLSearchParams(String(initData || ''));
  const hash = data.get('hash') || '';
  data.delete('hash');
  const check = [...data].map(([k, v]) => `${k}=${v}`).sort().join('\n');
  const secret = crypto.createHmac('sha256', 'WebAppData').update(token).digest();
  const good = crypto.createHmac('sha256', secret).update(check).digest('hex');
  if (hash.length !== good.length || !crypto.timingSafeEqual(Buffer.from(hash), Buffer.from(good))) return null;
  if (now / 1000 - Number(data.get('auth_date')) > 86400) return null;
  try { return String(JSON.parse(data.get('user')).id); } catch { return null; }
}

module.exports = async (req, res) => {
  if (req.method !== 'POST') return res.status(405).end();
  const { initData, badge, visible } = req.body || {};
  const id = verify(initData, process.env.BOT_TOKEN || '');
  if (!id) return res.status(401).json({ error: 'auth' });
  const store = db();
  const read = async (name) => (await store.collection(name).doc(id).get()).data() || {};
  const [owned, premium, colors, web] = await Promise.all(['owned', 'premium_public', 'colors', 'web_prefs'].map(read));
  const active = (premium.until?.toMillis() || 0) > Date.now();
  // ilova va saytdan qaysi biri keyin yozgan bo'lsa, o'sha
  const fresh = web.at > (colors.t?.toMillis() || 0);
  const now = {
    badge: fresh ? web.badge : colors.badge || 0,
    visible: fresh ? web.visible : !colors.nobadge,
  };
  if (badge !== undefined || visible !== undefined) {
    if (badge !== undefined) {
      const allowed = Number.isInteger(badge) && badge >= 0 && badge <= 8 && (active || badge === 0 || owned.badge?.includes(badge));
      if (!allowed) return res.status(403).json({ error: 'not owned' });
      now.badge = badge;
    }
    if (typeof visible === 'boolean') now.visible = visible;
    await store.collection('web_prefs').doc(id).set({ ...now, at: Date.now() });
  }
  res.setHeader('Cache-Control', 'no-store');
  res.status(200).json({ id, owned, premium: active, ...now });
};
module.exports.verify = verify;

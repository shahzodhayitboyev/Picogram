'use strict';
const crypto = require('node:crypto');
const mac = (exp) => crypto.createHmac('sha256', process.env.WEBHOOK_SECRET).update(`admin:${exp}:${process.env.ADMIN_TELEGRAM_ID}`).digest('hex');
const sign = (now = Date.now()) => `${now + 3600000}.${mac(now + 3600000)}`;
function valid(token, now = Date.now()) {
  const [exp, sig] = String(token).split('.');
  if (!process.env.WEBHOOK_SECRET || !(Number(exp) > now) || sig?.length !== 64) return false;
  return crypto.timingSafeEqual(Buffer.from(sig), Buffer.from(mac(exp)));
}
module.exports = { sign, valid };

'use strict';
const { tg } = require('../lib');

// Bir marta brauzerda oching: /api/setup?key=WEBHOOK_SECRET
module.exports = async (req, res) => {
  const secret = process.env.WEBHOOK_SECRET;
  if (!secret || req.query.key !== secret) return res.status(401).send('Kalit xato');
  await tg('setWebhook', {
    url: `https://${req.headers.host}/api/webhook`, secret_token: secret,
    allowed_updates: ['message', 'pre_checkout_query', 'callback_query', 'channel_post', 'edited_channel_post'],
  });
  // botdagi "Do'kon" menyu tugmasi Mini App'ni ochadi
  await tg('setChatMenuButton', { menu_button: { type: 'web_app', text: "Premium", web_app: { url: `https://${req.headers.host}/` } } });
  const admin = (process.env.ADMIN_TELEGRAM_ID || '').trim();
  if (admin) {
    // admin botga hali /start bosmagan bo'lsa xato beradi: webhook baribir ulanadi
    await tg('setMyCommands', { commands: [{ command: 'admin', description: 'Admin paneli' }], scope: { type: 'chat', chat_id: admin } }).catch(() => {});
  }
  res.status(200).send('Tayyor: webhook ulandi');
};

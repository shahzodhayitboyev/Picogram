'use strict';
const { handleUpdate } = require('../lib');

module.exports = async (req, res) => {
  const secret = process.env.WEBHOOK_SECRET;
  if (!secret || req.headers['x-telegram-bot-api-secret-token'] !== secret) return res.status(401).end();
  // xato bo'lsa 500 qaytadi va Telegram qayta yuboradi (to'lov yo'qolmaydi)
  await handleUpdate(req.body);
  res.status(200).end();
};

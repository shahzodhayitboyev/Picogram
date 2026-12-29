'use strict';
// Bir marta brauzerda oching: /api/stickers?key=WEBHOOK_SECRET
const { tg, db } = require('../lib');

// public/stickers/01.png … 50.png bilan bir xil tartibda
const EMOJI = ['👍', '❤️', '👑', '💻', '😴', '🤔', '🤩', '😢', '😊', '📣', '👋', '😎', '🥰', '🤗', '🍀', '🎁', '🤙', '📱', '😒', '🆗', '🤨', '🥳', '🌟', '🚀', '🙏', '💯', '😍', '😤', '☕', '🤏', '👉', '🌐', '🤴', '💗', '😔', '🖐', '🚶', '🥱', '😮', '😲', '📷', '🔥', '⚠️', '✅', '❌', '☀️', '🕊', '💎', '🇺🇿', '🤝'];

module.exports = async (req, res) => {
  const secret = process.env.WEBHOOK_SECRET;
  if (!secret || req.query.key !== secret) return res.status(401).send('Kalit xato');
  const owner = (process.env.ADMIN_TELEGRAM_ID || '').trim();
  if (!owner) return res.status(400).send("ADMIN_TELEGRAM_ID qo'shing");
  try {
    const { username } = await tg('getMe', {});
    const name = `picogram50v3_by_${username}`;
    const exists = await tg('getStickerSet', { name }).then(() => true, () => false);
    if (!exists) {
      await tg('createNewStickerSet', {
        user_id: Number(owner), name, title: 'Picogram o‘zbekcha',
        stickers: EMOJI.map((emoji, i) => ({
          sticker: `https://${req.headers.host}/stickers/${String(i + 1).padStart(2, '0')}.png`,
          format: 'static', emoji_list: [emoji],
        })),
      });
    }
    await db().collection('store_items').doc('PGSTICK1').set({
      title: 'Picogram o‘zbekcha stikerlar', desc: '50 ta stiker: Salom, Rahmat, Hayr, Juda zo‘r va boshqalar',
      stars: 0, kind: 'sticker', set: name, at: Date.now(),
    });
    res.status(200).send(`Tayyor: https://t.me/addstickers/${name}`);
  } catch (e) {
    res.status(500).send(`Xato: ${e.message}. Admin botga /start bosganini tekshiring.`);
  }
};

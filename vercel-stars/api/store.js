'use strict';
const { tg, db } = require('../lib');
const { listItems } = require('../store');

// Faqat ochiq ma'lumot: mahsulot ichidagi narsa saytga chiqmaydi
module.exports = async (req, res) => {
  const [{ username }, items] = await Promise.all([tg('getMe', {}), listItems(db())]);
  res.setHeader('Cache-Control', 's-maxage=15');
  res.status(200).json({ username, items: items.map(({ id, title, desc, stars, kind, n, at, set }) => ({ id, title, desc, stars, kind, n, at, set: stars ? undefined : set })) });
};

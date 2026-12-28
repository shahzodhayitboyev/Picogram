'use strict';
const { tg, db } = require('../lib');
const { getPrices } = require('../plans');

// Sayt uchun bot nomi va joriy narxlar
module.exports = async (req, res) => {
  const [{ username }, prices] = await Promise.all([tg('getMe', {}), getPrices(db())]);
  res.setHeader('Cache-Control', 's-maxage=60');
  res.status(200).json({ username, prices });
};

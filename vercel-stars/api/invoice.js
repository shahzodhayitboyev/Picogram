'use strict';
const { PLANS, tg, db, parsePayload } = require('../lib');
const { getPrices } = require('../plans');

module.exports = async (req, res) => {
  if (req.method !== 'POST') return res.status(405).end();
  const { plan, userId } = req.body || {};
  if (!parsePayload(`${plan}:${userId}`)) return res.status(400).json({ error: 'bad request' });
  const prices = await getPrices(db());
  const url = await tg('createInvoiceLink', {
    title: `Picogram Premium, ${PLANS[plan].title}`,
    description: PLANS[plan].gift ? `Picogram Premium va Telegram Premium (${PLANS[plan].gift.months} oy)` : 'Picogram Premium imkoniyatlari',
    payload: `${plan}:${userId}`,
    currency: 'XTR',
    prices: [{ label: PLANS[plan].title, amount: prices[plan] }],
  });
  res.status(200).json({ url });
};

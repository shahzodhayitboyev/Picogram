'use strict';
const PLANS = {
  d7: { days: 7, stars: 50, title: '7 kun' },
  d30: { days: 30, stars: 150, title: '30 kun' },
  d365: { days: 365, stars: 1200, title: '365 kun' },
};
const DAY = 86400000;
const FOREVER_DAYS = 36500;
const MAX_STARS = 100000;

const adminId = () => (process.env.ADMIN_TELEGRAM_ID || '').trim();
/** Yordamchi amallar: bajarilmasa ham asosiy ish bekor bo'lmaydi. */
const quiet = (promise) => Promise.resolve(promise).catch((e) => console.error(e.message));

/** Joriy Stars narxlari: botdan o'zgartirilgani bo'lsa o'sha, aks holda standart. */
async function getPrices(store) {
  const saved = (await store.collection('settings').doc('stars').get()).data() || {};
  return Object.fromEntries(Object.entries(PLANS).map(([plan, { stars }]) =>
    [plan, Number.isInteger(saved[plan]) && saved[plan] > 0 ? saved[plan] : stars]));
}

/** days > 0: muddat qo'shiladi; 0: Premium olib qo'yiladi. */
async function givePremium(store, userId, days, now = Date.now()) {
  const ref = store.collection('premium_public').doc(userId);
  return store.runTransaction(async (tx) => {
    const current = (await tx.get(ref)).data()?.until?.toMillis() || 0;
    const until = new Date(days > 0 ? Math.max(now, current) + days * DAY : 0);
    tx.set(ref, { until });
    return until;
  });
}

module.exports = { PLANS, DAY, FOREVER_DAYS, MAX_STARS, adminId, quiet, getPrices, givePremium };

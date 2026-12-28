'use strict';
const crypto = require('node:crypto');
const { db } = require('../lib');
const { listItems } = require('../store');
const { valid } = require('../token');
const { PLANS, MAX_STARS, getPrices } = require('../plans');
const KINDS = require('../kinds');

const MAX_FILE = 3 * 1024 * 1024; // Vercel so'rov chegarasiga sig'ishi uchun
const price = (v, min = 0) => Number.isInteger(v) && v >= min && v <= MAX_STARS;
const fail = (message) => Object.assign(new Error(message), { user: true });

/** Matn yoki faylni kanalga yuklaydi va mahsulotga yoziladigan maydonlarni qaytaradi. */
async function upload({ text, file }) {
  const chat = (process.env.CHANNEL_ID || '').trim();
  if (!chat) throw fail('Avval Vercel\'da CHANNEL_ID ni qo\'shing.');
  const form = new FormData();
  form.set('chat_id', chat);
  let method = 'sendMessage';
  let gif = false;
  if (file) {
    const bytes = Buffer.from(String(file.data), 'base64');
    if (!bytes.length || bytes.length > MAX_FILE) throw fail('Fayl 3 MB gacha bo\'lsin. Kattasini kanalga qo\'ying.');
    gif = /\.gif$/i.test(file.name);
    method = gif ? 'sendAnimation' : 'sendDocument';
    form.set(gif ? 'animation' : 'document', new Blob([bytes]), String(file.name).slice(0, 100));
  } else form.set('text', String(text).slice(0, 4096));
  const data = await (await fetch(`https://api.telegram.org/bot${process.env.BOT_TOKEN}/${method}`, { method: 'POST', body: form })).json();
  if (!data.ok) throw fail(`Kanalga yuklanmadi: ${data.description}`);
  return { from: Number(chat), message: data.result.message_id, ...(gif ? { kind: 'gif' } : {}) };
}

async function save(store, body) {
  const items = store.collection('store_items');
  if (body.action === 'plans') {
    const prices = Object.fromEntries(Object.keys(PLANS).map((p) => [p, body.prices?.[p]]));
    if (!Object.values(prices).every((v) => price(v, 1))) throw fail('Premium narxi 1 dan katta butun son bo\'lsin.');
    return store.collection('settings').doc('stars').set(prices);
  }
  const { action, id, kind, stars } = body;
  if (id && !/^[A-Z0-9]{8}$/.test(id)) throw fail('Mahsulot topilmadi.');
  if (action === 'delete' && id) return items.doc(id).delete();
  if (action !== 'save') throw fail('Noma\'lum amal.');
  const old = id ? (await items.doc(id).get()).data() : {};
  if (!old) throw fail('Mahsulot o\'chirilgan.');
  const title = String(body.title || '').trim();
  const desc = String(body.desc || '').trim();
  if (!title || title.length > 32 || !desc || desc.length > 255) throw fail('Nom 1–32, tavsif 1–255 belgi bo\'lsin.');
  if (!price(stars)) throw fail(`Narx 0 dan ${MAX_STARS} gacha bo'lsin.`);
  let next = { ...old, title, desc, stars, at: old.at || Date.now() };
  if (KINDS[kind]) {
    const n = Number(body.n);
    if (!KINDS[kind].items[n]) throw fail('Bezakni tanlang.');
    next = { title, desc, stars, at: next.at, kind, n };
  } else if (body.file || body.text) {
    const { kind: _k, set: _s, n: _n, ...base } = next;
    next = { ...base, ...(await upload(body)) };
  } else if (!next.message) throw fail('Matn yozing yoki fayl tanlang.');
  return items.doc(id || crypto.randomBytes(4).toString('hex').toUpperCase()).set(next);
}

module.exports = async (req, res) => {
  if (!valid(req.headers['x-admin-token'])) return res.status(401).json({ error: 'Havola eskirgan. Botdan yangisini oling.' });
  res.setHeader('Cache-Control', 'no-store');
  try {
    if (req.method === 'POST') await save(db(), req.body || {});
    const [items, prices] = await Promise.all([listItems(db()), getPrices(db())]);
    res.status(200).json({ kinds: KINDS, prices, items: items.map(({ id, title, desc, stars, kind, n }) => ({ id, title, desc, stars, kind, n })) });
  } catch (e) {
    console.error(e.message);
    res.status(e.user ? 400 : 500).json({ error: e.user ? e.message : 'Server xatosi. Qayta urinib ko\'ring.' });
  }
};

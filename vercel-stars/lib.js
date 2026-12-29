'use strict';
const { PLANS, DAY, adminId, quiet, getPrices } = require('./plans');
const { adminButton, adminMessage } = require('./admin');
const { getItem, storeMessage, channelPost } = require('./store');

async function tg(method, params) {
  const res = await fetch(`https://api.telegram.org/bot${process.env.BOT_TOKEN}/${method}`, {
    method: 'POST', headers: { 'Content-Type': 'application/json' }, body: JSON.stringify(params),
  });
  const data = await res.json();
  if (!data.ok) throw new Error(`${method}: ${data.description}`);
  return data.result;
}

let database;
function db() {
  if (!database) {
    const { initializeApp, cert } = require('firebase-admin/app');
    const { getFirestore } = require('firebase-admin/firestore');
    initializeApp({ credential: cert(JSON.parse(process.env.FIREBASE_SERVICE_ACCOUNT)) });
    database = getFirestore();
  }
  return database;
}

/** "d30:123456789" -> { plan, userId } yoki null. */
function parsePayload(payload) {
  const [plan, userId] = String(payload).split(':');
  return Object.hasOwn(PLANS, plan) && /^\d{5,20}$/.test(userId || '') ? { plan, userId } : null;
}

const HOUR = 3600000;

function keyboard(userId, plan, nonce) {
  const approve = (p, text) => ({ text, callback_data: `ok:${userId}:${p}:${nonce}` });
  return { inline_keyboard: [
    [approve(plan, `✅ Ruxsat berish (${PLANS[plan].title})`)],
    Object.keys(PLANS).filter((p) => p !== plan && !PLANS[p].gift).map((p) => approve(p, PLANS[p].title)),
    [{ text: '❌ Rad etish', callback_data: `no:${userId}:${plan}:${nonce}` }],
  ] };
}

/** Foydalanuvchining so'rovi adminga yuboriladi. ID'ni Telegram tasdiqlaydi. */
async function requestPremium(message, plan, { call, store, now = Date.now() }) {
  const chat_id = message.chat.id;
  const say = (text) => quiet(call('sendMessage', { chat_id, text }));
  if (!adminId()) return say('Admin hali sozlanmagan.');
  const userId = String(message.from.id);
  const ref = store.collection('bot_requests').doc(userId);
  const reserved = await store.runTransaction(async (tx) => {
    const old = (await tx.get(ref)).data();
    if (old?.status === 'pending' && now - old.at < HOUR) return false;
    tx.set(ref, { plan, status: 'pending', at: now });
    return true;
  });
  if (!reserved) return say("⏳ So'rovingiz allaqachon adminda. Javobini kuting.");
  const from = message.from;
  const name = [from.first_name, from.last_name].filter(Boolean).join(' ');
  try {
    await call('sendMessage', {
      chat_id: adminId(),
      text: `⭐ Premium so'rovi\n\nIsm: ${name}\nUsername: ${from.username ? '@' + from.username : 'yo\'q'}\nID: ${userId}\nMuddat: ${PLANS[plan].title}`,
      reply_markup: keyboard(userId, plan, now),
    });
  } catch (e) {
    console.error(e.message);
    await ref.delete();
    return say("So'rov adminga yetib bormadi. Keyinroq qayta urinib ko'ring.");
  }
  return say("✅ So'rovingiz adminga yuborildi. Javob shu yerga keladi.");
}

/** Admin tugmani bosdi. Bir so'rov faqat bir marta hal qilinadi. */
async function decide(query, { call, store, now = Date.now() }) {
  const answer = (text) => quiet(call('answerCallbackQuery', { callback_query_id: query.id, text }));
  if (!adminId() || String(query.from?.id) !== adminId()) return answer('Ruxsat yo\'q');
  const match = /^(ok|no):(\d{5,20}):(d7|d30|d90):(\d+)$/.exec(query.data || '');
  if (!match) return answer('Noto\'g\'ri tugma');
  const [, action, userId, plan, nonce] = match;
  const approved = action === 'ok';
  const request = store().collection('bot_requests').doc(userId);
  const premium = store().collection('premium_public').doc(userId);
  const done = await store().runTransaction(async (tx) => {
    const data = (await tx.get(request)).data();
    if (data?.status !== 'pending' || String(data.at) !== nonce) return false;
    if (approved) {
      const current = (await tx.get(premium)).data()?.until?.toMillis() || 0;
      tx.set(premium, { until: new Date(Math.max(now, current) + PLANS[plan].days * DAY) });
    }
    tx.set(request, { plan, status: approved ? 'approved' : 'rejected', at: data.at });
    return true;
  });
  if (!done) return answer("Bu so'rov allaqachon hal qilingan");
  const result = approved ? `✅ Premium berildi: ${PLANS[plan].title}` : "❌ So'rov rad etildi";
  await answer(result);
  if (query.message) {
    await quiet(call('editMessageText', {
      chat_id: query.message.chat.id, message_id: query.message.message_id,
      text: `${query.message.text}\n\n${result}`,
    }));
  }
  await quiet(call('sendMessage', { chat_id: userId, text: approved ? `⭐ Picogram Premium yoqildi! Muddat: ${PLANS[plan].title}` : "❌ Admin Premium so'rovingizni rad etdi." }));
}

/** 7 kunlik sovg'a: har bir Telegram ID'ga bir marta (ID'ni Telegram tasdiqlaydi). */
async function trial(message, { call, store, now = Date.now() }) {
  const userId = String(message.from.id);
  const used = store.collection('trials').doc(userId);
  const premium = store.collection('premium_public').doc(userId);
  const given = await store.runTransaction(async (tx) => {
    if ((await tx.get(used)).exists) return false;
    const current = (await tx.get(premium)).data()?.until?.toMillis() || 0;
    tx.set(premium, { until: new Date(Math.max(now, current) + 7 * DAY) });
    tx.set(used, { at: now });
    return true;
  });
  const text = given ? '🎁 7 kunlik Picogram Premium yoqildi!' : "Bepul 7 kunlik Premium'dan allaqachon foydalangansiz.";
  await quiet(call('sendMessage', { chat_id: message.chat.id, text }));
}

/** To'lovni bir marta hisobga oladi (Telegram webhookni qayta yuborishi mumkin). */
async function grant(store, payment, now = Date.now()) {
  const order = parsePayload(payment.invoice_payload);
  if (!order) return false;
  const receipt = store.collection('payments').doc(payment.telegram_payment_charge_id);
  const premium = store.collection('premium_public').doc(order.userId);
  return store.runTransaction(async (tx) => {
    if ((await tx.get(receipt)).exists) return false;
    const current = (await tx.get(premium)).data()?.until?.toMillis() || 0;
    tx.set(premium, { until: new Date(Math.max(now, current) + PLANS[order.plan].days * 86400000) });
    tx.set(receipt, { userId: order.userId, plan: order.plan, stars: payment.total_amount, at: new Date(now) });
    return true;
  });
}

/** Sovg'ali tarif: Telegram Premium yuboriladi; Telegram rad etsa pul qaytariladi. */
async function giftTelegram(payment, from, { call, store }) {
  const order = parsePayload(payment.invoice_payload);
  const gift = order && PLANS[order.plan].gift;
  if (!gift || !from) return;
  const userId = order.userId;
  const receipt = store.collection('payments').doc(payment.telegram_payment_charge_id);
  const note = (status) => quiet(receipt.set({ gift: status }, { merge: true }));
  const say = (chat_id, text) => quiet(call('sendMessage', { chat_id, text }));
  try {
    await call('giftPremiumSubscription', { user_id: Number(userId), month_count: gift.months, star_count: gift.stars });
    await note('sent');
  } catch (e) {
    console.error(e.message);
    // API javobi bo'lmasa (tarmoq uzilishi) sovg'a ketgan bo'lishi mumkin: admin tekshiradi
    if (e.message.startsWith('giftPremiumSubscription:')) {
      try {
        await call('refundStarPayment', { user_id: from.id, telegram_payment_charge_id: payment.telegram_payment_charge_id });
        await givePremiumBack(store, userId, PLANS[order.plan].days);
        await note('refunded');
        await say(from.id, "❌ Telegram Premium yuborilmadi, Stars qaytarildi.");
      } catch (refundError) {
        console.error(refundError.message);
        await note('failed');
      }
    } else {
      await note('unknown');
    }
    if (adminId()) await say(adminId(), `⚠️ Telegram Premium sovg'asida xato\nID: ${userId}\nTo'lov: ${payment.telegram_payment_charge_id}\n${e.message}`);
  }
}

/** Qaytarilgan to'lov bilan qo'shilgan kunlar olib tashlanadi. */
function givePremiumBack(store, userId, days) {
  const ref = store.collection('premium_public').doc(userId);
  return store.runTransaction(async (tx) => {
    const current = (await tx.get(ref)).data()?.until?.toMillis() || 0;
    tx.set(ref, { until: new Date(Math.max(0, current - days * DAY)) });
  });
}

async function handleUpdate(update, { call = tg, store = db } = {}) {
  const post = update.channel_post || update.edited_channel_post;
  if (post) return channelPost(post, { call, store, edited: !!update.edited_channel_post });
  const query = update.pre_checkout_query;
  if (query?.invoice_payload.startsWith('item:')) {
    const [, id] = query.invoice_payload.split(':');
    const item = await getItem(store(), id);
    const ok = !!item && query.currency === 'XTR' && query.total_amount === item.stars;
    await call('answerPreCheckoutQuery', { pre_checkout_query_id: query.id, ok, ...(ok ? {} : { error_message: 'Mahsulot o\'zgargan yoki sotuvdan olingan' }) });
    return;
  }
  if (query) {
    const order = parsePayload(query.invoice_payload);
    const ok = !!order && query.currency === 'XTR' && query.total_amount === (await getPrices(store()))[order.plan];
    await call('answerPreCheckoutQuery', { pre_checkout_query_id: query.id, ok, ...(ok ? {} : { error_message: 'Hisob eskirgan, qayta urinib ko\'ring' }) });
    return;
  }
  if (update.callback_query) {
    const press = update.callback_query;
    if (!press.data?.startsWith('a:')) await decide(press, { call, store });
    else if (adminId() && String(press.from?.id) === adminId()) await adminButton(press, { call, store: store(), keyboard });
    return;
  }
  const message = update.message;
  // @username bo'yicha topish uchun botga yozganlar eslab qolinadi
  if (message?.from?.username && message.chat?.type === 'private') {
    await quiet(Promise.resolve().then(() => store().collection('bot_users').doc(String(message.from.id)).set({ username: message.from.username.toLowerCase() })));
  }
  if (message?.text === '/start trial' && message.from && message.chat?.type === 'private') {
    await trial(message, { call, store: store() });
    return;
  }
  if (message?.chat?.type === 'private' && await storeMessage(message, { call, store })) return;
  const wanted = /^\/start prem_(d7|d30|d90)$/.exec(message?.text || '');
  // Telegram yuboruvchini tasdiqlaydi: faqat admin ID'si qurilmani admin qila oladi
  const claim = /^\/start adm_([A-Za-z0-9]{20,40})$/.exec(message?.text || '');
  if (claim && process.env.ADMIN_TELEGRAM_ID && String(message.from?.id) === process.env.ADMIN_TELEGRAM_ID.trim()) {
    await store().collection('admins').doc(claim[1]).set({ role: 'admin' });
    await call('sendMessage', { chat_id: message.chat.id, text: '✅ Bu qurilma admin qilindi' });
  } else if (wanted && message.from) {
    await requestPremium(message, wanted[1], { call, store: store() });
  } else if (message?.successful_payment) {
    const payment = message.successful_payment;
    if (await grant(store(), payment)) await giftTelegram(payment, message.from, { call, store: store() });
  } else if (adminId() && message && String(message.from?.id) === adminId() && message.chat?.type === 'private') {
    await adminMessage(message, { call, store: store() });
  } else if (message?.text && /^\/(start|terms|paysupport)/.test(message.text)) {
    await call('sendMessage', {
      chat_id: message.chat.id,
      text: 'Picogram Premium ilova ichidan Stars bilan sotib olinadi yoki admindan so\'raladi. Shartlar: obuna Picogram imkoniyatlarini ochadi; Telegram Premium faqat "+ Telegram Premium" tariflarida beriladi. To\'lov bo\'yicha yordam yoki qaytarish: shu botga yozing.',
    });
  }
}

module.exports = { PLANS, tg, db, parsePayload, grant, handleUpdate };

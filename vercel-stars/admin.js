'use strict';
const { PLANS, DAY, FOREVER_DAYS, MAX_STARS, quiet, getPrices, givePremium, adminId } = require('./plans');
const { adminStoreButton, adminStoreMessage } = require('./store');
const { sign } = require('./token');

const TZ = 5 * 3600000; // Toshkent vaqti
const date = (ms) => new Date(ms + TZ).toISOString().slice(0, 10);
const startOfDay = (now) => Math.floor((now + TZ) / DAY) * DAY - TZ;
const PICK = '👤 Kontaktdan tanlash';

const button = (text, callback_data) => ({ text, callback_data });
const menu = { inline_keyboard: [
  [button('🛍 Do\'kon mahsulotlari', 'a:store')],
  [button('⭐ Premium va kodlar', 'a:prem')],
  [button('📊 Statistika', 'a:stats')],
  [button('🌐 Qulay veb panel', 'a:web')],
] };
const premiumMenu = { inline_keyboard: [
  [button('🎁 Premium berish', 'a:give'), button('🚫 Olib qo\'yish', 'a:take')],
  [button('⏳ So\'rovlar', 'a:pending'), button('📋 Premium egalari', 'a:list')],
  [button('🎟 Promo kod yaratish', 'a:promo'), button('🧾 Kodlar', 'a:codes')],
  [button('💰 Narxlar', 'a:prices'), button('🔎 Tekshirish', 'a:check')],
  [button('✔️ Tasdiqlangan belgi', 'a:verify')],
  [button('⬅️ Bosh menyu', 'a:menu')],
] };
const back = { inline_keyboard: [[button('⬅️ Menyu', 'a:menu')]] };
const picker = {
  keyboard: [[{ text: PICK, request_users: { request_id: 1, user_is_bot: false, max_quantity: 1 } }], [{ text: '❌ Bekor qilish' }]],
  resize_keyboard: true, one_time_keyboard: true,
};

const stateRef = (store) => store.collection('admin_state').doc(adminId());
const setState = (store, state) => stateRef(store).set(state);

const count = async (query) => (await query.count().get()).data().count;

async function stats(store, now = Date.now()) {
  const today = new Date(startOfDay(now));
  const since = (days) => new Date(startOfDay(now) - (days - 1) * DAY);
  const installs = store.collection('installs');
  const active = store.collection('active');
  const [total, newToday, newWeek, day, week, month, premium, payments] = await Promise.all([
    count(installs),
    count(installs.where('t', '>=', today)),
    count(installs.where('t', '>=', since(7))),
    count(active.where('t', '>=', today)),
    count(active.where('t', '>=', since(7))),
    count(active.where('t', '>=', since(30))),
    count(store.collection('premium_public').where('until', '>', new Date(now))),
    store.collection('payments').select('stars').get(),
  ]);
  const stars = payments.docs.reduce((sum, d) => sum + (d.data().stars || 0), 0);
  return `📊 Picogram statistikasi (${date(now)})

👥 Jami foydalanuvchi: ${total}
🆕 Bugun yangi: ${newToday}
🆕 7 kunda yangi: ${newWeek}

🟢 Bugun faol: ${day}
📅 7 kunda faol: ${week}
🗓 30 kunda faol: ${month}

⭐ Faol Premium: ${premium}
💰 Stars to'lovlari: ${payments.docs.length} ta, ${stars} ⭐`;
}

async function premiumList(store, now = Date.now()) {
  const found = await store.collection('premium_public').where('until', '>', new Date(now)).orderBy('until').limit(40).get();
  if (!found.docs.length) return 'Faol Premium yo\'q.';
  return '📋 Faol Premium (tugashi yaqinlari birinchi):\n\n' + found.docs.map((d) => {
    const until = d.data().until.toMillis();
    return `${d.id} — ${until - now > 3650 * DAY ? 'cheksiz' : date(until) + ' gacha'}`;
  }).join('\n');
}

async function status(store, userId, now = Date.now()) {
  const [premium, seen] = await Promise.all([
    store.collection('premium_public').doc(userId).get(),
    store.collection('active').doc(userId).get(),
  ]);
  const until = premium.data()?.until?.toMillis() || 0;
  const t = seen.data()?.t?.toMillis();
  return `ID: ${userId}
Premium: ${until <= now ? 'yo\'q' : until - now > 3650 * DAY ? 'cheksiz' : date(until) + ' gacha'}
Picogram'da oxirgi marta: ${t ? date(t) : 'ko\'rinmagan'}`;
}

function priceMenu(prices) {
  return { inline_keyboard: [
    ...Object.keys(PLANS).map((p) => [button(`${PLANS[p].title}: ${prices[p]} ⭐ ✏️`, `a:price:${p}`)]),
    [button('⬅️ Menyu', 'a:menu')],
  ] };
}

function durations(userId) {
  return { inline_keyboard: [
    Object.keys(PLANS).filter((p) => !PLANS[p].gift).map((p) => button(PLANS[p].title, `a:g:${userId}:${PLANS[p].days}`)),
    [button('♾ Cheksiz', `a:g:${userId}:${FOREVER_DAYS}`), button('✏️ Boshqa muddat', `a:days:${userId}`)],
    [button('⬅️ Menyu', 'a:menu')],
  ] };
}

async function apply(store, call, userId, days) {
  const until = await givePremium(store, userId, days);
  const term = days === 0 ? '' : days >= FOREVER_DAYS ? 'cheksiz' : `${date(until.getTime())} gacha`;
  await quiet(call('sendMessage', { chat_id: userId, text: days ? `⭐ Sizga Picogram Premium berildi: ${term}` : 'Picogram Premium obunangiz bekor qilindi.' }));
  return days ? `✅ ${userId} ga Premium berildi: ${term}` : `🚫 ${userId} dan Premium olib qo'yildi`;
}

/** Belgi yo'q bo'lsa beradi, bor bo'lsa olib qo'yadi. */
async function toggleVerified(store, call, userId) {
  const ref = store.collection('badges').doc(userId);
  const verified = !(await ref.get()).data()?.verified;
  await ref.set({ verified });
  await quiet(call('sendMessage', { chat_id: userId, text: verified ? '✔️ Picogram hisobingizni tasdiqladi.' : 'Picogram tasdiqlangan belgisi olib qo\'yildi.' }));
  return verified ? `✔️ ${userId} tasdiqlandi` : `${userId} dan tasdiqlangan belgi olib qo'yildi`;
}

/** "123456789" yoki botga yozgan odamning "@username"i -> Telegram ID. */
async function findUser(store, text) {
  if (/^\d{5,20}$/.test(text)) return text;
  const name = /^@([A-Za-z0-9_]{4,32})$/.exec(text)?.[1];
  if (!name) return null;
  const found = await store.collection('bot_users').where('username', '==', name.toLowerCase()).limit(1).get();
  return found.docs[0]?.id || null;
}

/** Admin tugmalari ("a:..."). */
async function adminButton(query, { call, store, keyboard }) {
  await quiet(call('answerCallbackQuery', { callback_query_id: query.id }));
  const chat_id = query.message?.chat.id || query.from.id;
  const send = (text, reply_markup = back) => call('sendMessage', { chat_id, text, reply_markup });
  const [, action, arg, extra] = query.data.split(':');
  await setState(store, {});
  if (['store', 'skind', 'spick', 'sadd', 'sitems', 'sview', 'sask', 'sdel', 'sprice', 'sname', 'smore', 'sundo', 'promo', 'codes'].includes(action)) return adminStoreButton(action, arg, { call, store, send });
  if (action === 'web') {
    const host = process.env.VERCEL_PROJECT_PRODUCTION_URL;
    return send(host ? `Admin panel (1 soat amal qiladi, hech kimga bermang):\nhttps://${host}/admin.html#${sign()}` : 'Vercel manzili topilmadi.');
  }
  if (action === 'menu') return send('🛠 Picogram admin paneli', menu);
  if (action === 'prem') return send('⭐ Premium va promo kodlar', premiumMenu);
  if (action === 'stats') return send(await stats(store), { inline_keyboard: [[button('🔄 Yangilash', 'a:stats')], ...back.inline_keyboard] });
  if (action === 'list') return send(await premiumList(store));
  if (action === 'prices') return send('💰 Stars narxlari. O\'zgartirish uchun tarifni bosing:', priceMenu(await getPrices(store)));
  if (action === 'price' && Object.hasOwn(PLANS, arg)) {
    await setState(store, { step: 'price', plan: arg });
    return send(`${PLANS[arg].title} uchun yangi narxni yuboring (1–${MAX_STARS} ⭐):`);
  }
  if (['give', 'take', 'check', 'verify'].includes(action)) {
    await setState(store, { step: action });
    return send('Telegram ID yoki @username yuboring, yoxud pastdagi tugma bilan kontaktdan tanlang.\n(@username faqat botga yozgan odamlar uchun ishlaydi.)', picker);
  }
  if (action === 'days' && /^\d{5,20}$/.test(arg)) {
    await setState(store, { step: 'days', userId: arg });
    return send('Necha kun? (1–36500)');
  }
  if (action === 'g' && /^\d{5,20}$/.test(arg) && /^\d{1,5}$/.test(extra)) {
    // eski tugma qayta bosilsa muddat ikki marta qo'shilmasin
    if (query.message) await quiet(call('editMessageReplyMarkup', { chat_id, message_id: query.message.message_id }));
    return send(await apply(store, call, arg, Math.min(Number(extra), FOREVER_DAYS)));
  }
  if (action === 'pending') {
    const found = await store.collection('bot_requests').where('status', '==', 'pending').limit(10).get();
    if (!found.docs.length) return send('Kutayotgan so\'rov yo\'q.');
    for (const d of found.docs) {
      const { plan, at } = d.data();
      await send(`⭐ So'rov\nID: ${d.id}\nMuddat: ${PLANS[plan].title}\nSana: ${date(at)}`, keyboard(d.id, plan, at));
    }
  }
}

/** Admin yozgan xabar. */
async function adminMessage(message, { call, store }) {
  const chat_id = message.chat.id;
  const send = (text, reply_markup = back) => call('sendMessage', { chat_id, text, reply_markup });
  const text = (message.text || '').trim();
  const state = (await stateRef(store).get()).data() || {};
  if (/^\/(start|admin|menu)\b/.test(text) || text === '❌ Bekor qilish') {
    await setState(store, {});
    await send('Picogram', { remove_keyboard: true });
    return send('🛠 Picogram admin paneli', menu);
  }
  if (/^(s_|p_)/.test(state.step || '')) return adminStoreMessage(message, state, { call, store, send });
  if (state.step === 'price' && Object.hasOwn(PLANS, state.plan)) {
    const price = /^\d{1,6}$/.test(text) ? Number(text) : 0;
    if (price < 1 || price > MAX_STARS) return send(`1 dan ${MAX_STARS} gacha butun son yuboring.`);
    const prices = { ...(await getPrices(store)), [state.plan]: price };
    await store.collection('settings').doc('stars').set(prices);
    await setState(store, {});
    return send(`✅ ${PLANS[state.plan].title}: ${price} ⭐`, priceMenu(prices));
  }
  if (state.step === 'days') {
    const days = /^\d{1,5}$/.test(text) ? Number(text) : 0;
    if (days < 1 || days > FOREVER_DAYS) return send('1 dan 36500 gacha son yuboring.');
    await setState(store, {});
    return send(await apply(store, call, state.userId, days));
  }
  if (['give', 'take', 'check', 'verify'].includes(state.step)) {
    const shared = message.users_shared?.users?.[0]?.user_id;
    const userId = shared ? String(shared) : await findUser(store, text);
    if (!userId) return send('Topilmadi. Telegram ID yuboring yoki kontaktdan tanlang.', picker);
    await setState(store, {});
    await send(`Tanlandi: ${userId}`, { remove_keyboard: true });
    if (state.step === 'give') return send('Qancha muddatga?', durations(userId));
    if (state.step === 'take') return send(await apply(store, call, userId, 0));
    if (state.step === 'verify') return send(await toggleVerified(store, call, userId));
    return send(await status(store, userId), durations(userId));
  }
  return send('🛠 Picogram admin paneli', menu);
}

module.exports = { adminButton, adminMessage, stats };

'use strict';
const crypto = require('node:crypto');
const { DAY, adminId, quiet, givePremium, FOREVER_DAYS, MAX_STARS } = require('./plans');
const KINDS = require('./kinds');

const button = (text, callback_data) => ({ text, callback_data });
const back = { inline_keyboard: [[button('❌ Bekor qilish', 'a:store')], [button('🏠 Menyu', 'a:menu')]] };
const storeMenu = { inline_keyboard: [
  [button('🛍 Mahsulotlarim', 'a:sitems')],
  [button('➕ Yangi mahsulot', 'a:sadd')],
  [button('⬅️ Bosh menyu', 'a:menu')],
] };
const newId = (n = 8) => Array.from({ length: n }, () => 'ABCDEFGHJKLMNPQRSTUVWXYZ23456789'[crypto.randomInt(32)]).join('');
const items = (store) => store.collection('store_items');
const stateRef = (store) => store.collection('admin_state').doc(adminId());
const getItem = async (store, id) => (await items(store).doc(id).get()).data();

async function listItems(store) {
  const found = await items(store).orderBy('at', 'desc').limit(50).get();
  return found.docs.map((d) => ({ id: d.id, ...d.data() }));
}

/** Bezakni xaridorga yozadi: ilova va Firestore qoidalari shu yozuvga qaraydi. */
async function own(store, userId, { kind, n }) {
  const ref = store.collection('owned').doc(userId);
  await store.runTransaction(async (tx) => {
    const data = (await tx.get(ref)).data() || {};
    tx.set(ref, { ...data, [kind]: [...new Set([...(data[kind] || []), n])] });
  });
}
const owns = async (store, userId, { kind, n }) => !!(await store.collection('owned').doc(userId).get()).data()?.[kind]?.includes(n);

async function give(call, store, chat_id, userId, item) {
  if (KINDS[item.kind]) {
    await own(store, userId, item);
    return call('sendMessage', { chat_id, text: `✅ ${item.title} sizniki. Picogram → Premium → bezaklar bo'limida tanlang.` });
  }
  if (item.message) await deliver(call, chat_id, item);
  if (item.set) await call('sendMessage', { chat_id, text: `Stikerlarni qo'shish: https://t.me/addstickers/${item.set}` });
  for (const part of item.extra || []) {
    await deliver(call, chat_id, part);
    if (part.set) await call('sendMessage', { chat_id, text: `Stikerlarni qo'shish: https://t.me/addstickers/${part.set}` });
  }
}

const channelId = () => (process.env.CHANNEL_ID || '').trim();
const typeOf = (m) => (m.animation ? 'gif' : m.sticker?.set_name ? 'sticker' : ['document', 'photo', 'video', 'audio', 'sticker'].some((k) => m[k]) ? 'file' : null);
const extra = (type, m) => (type === 'sticker' ? { kind: 'sticker', set: m.sticker.set_name } : type === 'gif' ? { kind: 'gif' } : {});

/**
 * Kanalga qo'yilgan fayl. Izoh "Nom | narx" bo'lsa darhol sotuvga chiqadi,
 * aks holda bot admindan narx so'raydi.
 */
async function channelPost(post, { call, store, edited = false }) {
  if (!adminId()) return;
  const say = (text) => quiet(call('sendMessage', { chat_id: adminId(), text }));
  if (!channelId()) return say(`Kanal ID: ${post.chat.id}\nUni Vercel'da CHANNEL_ID qilib qo'shing.`);
  if (String(post.chat.id) !== channelId()) return;
  const type = typeOf(post);
  if (!type) return;
  const db = store();
  const id = `CH${String(post.message_id).padStart(6, '0')}`;
  const base = { from: post.chat.id, message: post.message_id, ...extra(type, post) };
  const match = /^(.{1,32}?)\s*\|\s*(\d{1,6})(?:\s*\|\s*([\s\S]{1,255}))?$/.exec((post.caption || '').trim());
  if (match && Number(match[2]) <= MAX_STARS) {
    const [, title, stars, desc] = match;
    await items(db).doc(id).set({ ...base, title, stars: Number(stars), desc: desc || title, at: Date.now() });
    return say(`✅ "${title}" Store'da: ${stars} ⭐`);
  }
  if (edited) return;
  const title = (post.caption || '').trim().slice(0, 32) || `${{ gif: 'GIF', sticker: 'Stiker', file: 'Fayl' }[type]} #${post.message_id}`;
  await stateRef(db).set({ step: 's_price', id, title, desc: title, ...base });
  return say(`Kanalda yangi narsa: ${title}\nNarxi necha Stars? Bepul bo'lsa 0.`);
}

/** Mahsulot ichidagi xabarni (matn, fayl, rasm) xaridorga nusxalaydi. */
const deliver = (call, chat_id, item) => call('copyMessage', { chat_id, from_chat_id: item.from, message_id: item.message });

async function redeem(store, code, userId, now = Date.now()) {
  const promo = store.collection('promos').doc(code);
  const used = store.collection('promo_used').doc(`${code}_${userId}`);
  const premium = store.collection('premium_public').doc(userId);
  return store.runTransaction(async (tx) => {
    const p = (await tx.get(promo)).data();
    if (!p) return '❌ Bunday promo kod yo\'q.';
    if ((await tx.get(used)).exists) return 'Siz bu kodni ishlatgansiz.';
    if (p.used >= p.max) return '❌ Bu kod tugagan.';
    const current = (await tx.get(premium)).data()?.until?.toMillis() || 0;
    tx.set(premium, { until: new Date(Math.max(now, current) + p.days * DAY) });
    tx.set(promo, { days: p.days, max: p.max, used: p.used + 1 });
    tx.set(used, { at: new Date(now) });
    return `⭐ Promo kod qabul qilindi: ${p.days} kun Picogram Premium!`;
  });
}

/** Foydalanuvchi xabari Store'ga tegishli bo'lsa bajaradi va true qaytaradi. */
async function storeMessage(message, { call, store }) {
  const text = message.text || '';
  const chat_id = message.chat.id;
  const userId = String(message.from?.id);
  const say = (t) => call('sendMessage', { chat_id, text: t });
  const paid = message.successful_payment;
  if (paid?.invoice_payload.startsWith('item:')) {
    const [, id] = paid.invoice_payload.split(':');
    const db = store();
    const receipt = db.collection('payments').doc(paid.telegram_payment_charge_id);
    if ((await receipt.get()).exists) return true;
    const item = await getItem(db, id);
    if (item) await give(call, db, chat_id, userId, item);
    else await say('Mahsulot topilmadi. To\'lovni qaytarish uchun /paysupport');
    await receipt.set({ userId, item: id, stars: paid.total_amount, at: new Date() });
    return true;
  }
  const code = /^\/(?:start promo_|promo )\s*([A-Za-z0-9]{6,20})$/.exec(text)?.[1];
  if (code) {
    await say(await redeem(store(), code.toUpperCase(), userId));
    return true;
  }
  const wanted = /^\/start item_([A-Z0-9]{8})$/.exec(text)?.[1];
  if (!wanted) return false;
  const item = await getItem(store(), wanted);
  if (!item) await say('Bu mahsulot sotuvdan olingan.');
  else if (KINDS[item.kind] && await owns(store(), userId, item)) await say('Bu bezak sizda allaqachon bor.');
  else if (!item.stars) await give(call, store(), chat_id, userId, item);
  else {
    await call('sendInvoice', {
      chat_id, title: item.title, description: item.desc, currency: 'XTR',
      payload: `item:${wanted}:${userId}`, prices: [{ label: item.title, amount: item.stars }],
    });
  }
  return true;
}

async function adminStoreButton(action, arg, { call, store, send }) {
  const ask = async (state, text) => { await stateRef(store).set(state); return send(text, back); };
  if (action === 'store') return send('🛍 Picogram Store', storeMenu);
  if (action === 'sadd') {
    return send('Nima sotamiz?', { inline_keyboard: [
      [button('📦 Fayl / matn', 'a:skind:file'), button('🧩 Stiker', 'a:skind:sticker'), button('🎞 GIF', 'a:skind:gif')],
      Object.entries(KINDS).map(([k, v]) => button(v.title, `a:skind:${k}`)),
      ...back.inline_keyboard,
    ] });
  }
  if (action === 'skind' && KINDS[arg]) {
    return send(`${KINDS[arg].title}: tanlang`, { inline_keyboard: [
      ...Object.entries(KINDS[arg].items).map(([n, name]) => [button(name, `a:spick:${arg}-${n}`)]),
      ...back.inline_keyboard,
    ] });
  }
  if (action === 'skind') return ask({ step: 's_title', kind: arg }, '1-qadam / 4. Mahsulot nomini yozing (32 belgigacha):');
  if (action === 'spick') {
    const [kind, n] = String(arg).split('-');
    const name = KINDS[kind]?.items[n];
    if (!name) return send('Noto\'g\'ri tanlov', storeMenu);
    return ask({ step: 's_price', kind, n: Number(n), title: `${KINDS[kind].title}: ${name}`.slice(0, 32), desc: 'Picogram bezagi, doimiy' }, `${name}: narxi necha Stars? Bepul bo'lsa 0.`);
  }
  if (action === 'promo') return ask({ step: 'p_days' }, 'Kod necha kunlik Premium bersin? (1–36500)');
  if (['sview', 'sask', 'sdel', 'sprice', 'sname', 'smore', 'sundo'].includes(action) && arg) {
    const item = await getItem(store, arg);
    if (!item) return send('Bu mahsulot allaqachon o\'chirilgan.', storeMenu);
    const toItem = [button('⬅️ Orqaga', `a:sview:${arg}`)];
    const view = (it) => {
      const deco = !!KINDS[it.kind];
      const inside = deco ? 'Ilova bezagi' : `${(it.message ? 1 : 0) + (it.set && !it.message ? 1 : 0) + (it.extra?.length || 0)} ta narsa`;
      return send(`📦 ${it.title}\n\n💰 Narxi: ${it.stars ? it.stars + ' ⭐' : 'bepul'}\n📥 Xaridor oladi: ${inside}\n📝 ${it.desc || '-'}`, { inline_keyboard: [
        ...(deco ? [] : [[button('➕ Ichiga yana narsa qo\'shish', `a:smore:${arg}`)]]),
        ...(it.extra?.length ? [[button('➖ Oxirgi qo\'shilganini olib tashlash', `a:sundo:${arg}`)]] : []),
        [button('💰 Narx', `a:sprice:${arg}`), button('✏️ Nom', `a:sname:${arg}`)],
        [button('🗑 Mahsulotni o\'chirish', `a:sask:${arg}`)],
        [button('⬅️ Mahsulotlar ro\'yxati', 'a:sitems')],
      ] });
    };
    if (action === 'sview') return view(item);
    if (action === 'sundo') {
      const next = { ...item, extra: (item.extra || []).slice(0, -1) };
      await items(store).doc(arg).set(next);
      return view(next);
    }
    if (action === 'smore') {
      if (KINDS[item.kind]) return view(item);
      await stateRef(store).set({ step: 's_more', id: arg });
      return send(`"${item.title}" ichiga qo'shiladigan fayl, rasm, GIF, stiker yoki matnni yuboring.\nBir nechtasini ketma-ket yuborishingiz mumkin.`, { inline_keyboard: [[button('✅ Tayyor', `a:sview:${arg}`)]] });
    }
    if (action === 'sask') {
      return send(`"${item.title}" o'chirilsinmi? Qaytarib bo'lmaydi.`, { inline_keyboard: [
        [button('❌ Yo\'q, qolsin', `a:sview:${arg}`)], [button('🗑 Ha, o\'chirilsin', `a:sdel:${arg}`)],
      ] });
    }
    if (action === 'sdel') {
      await items(store).doc(arg).delete();
      return send(`🗑 "${item.title}" o'chirildi`, storeMenu);
    }
    await stateRef(store).set({ step: action === 'sprice' ? 's_newprice' : 's_newname', id: arg });
    return send(action === 'sprice' ? 'Yangi narxni raqam bilan yozing (bepul bo\'lsa 0):' : 'Yangi nomni yozing (32 belgigacha):', { inline_keyboard: [toItem] });
  }
  if (action === 'sitems') {
    const list = await listItems(store);
    return send(list.length ? 'Mahsulotni tanlang. Bosilganda o\'chmaydi, avval ma\'lumoti ochiladi.' : 'Hali mahsulot yo\'q.', { inline_keyboard: [
      ...list.map((i) => [button(`${i.title} · ${i.stars ? i.stars + ' ⭐' : 'bepul'}`, `a:sview:${i.id}`)]),
      [button('➕ Yangi mahsulot', 'a:sadd')], [button('⬅️ Bosh menyu', 'a:menu')],
    ] });
  }
  if (action === 'codes') {
    const found = await store.collection('promos').limit(40).get();
    return send(found.docs.map((d) => `${d.id} — ${d.data().days} kun, ${d.data().used}/${d.data().max}`).join('\n') || 'Kod yo\'q.', back);
  }
}

async function adminStoreMessage(message, state, { call, store, send }) {
  const text = (message.text || '').trim();
  const next = async (data, prompt) => { await stateRef(store).set(data); return send(prompt, back); };
  const number = (max) => (/^\d{1,6}$/.test(text) && Number(text) <= max ? Number(text) : -1);
  if (state.step === 's_more') {
    let from = message.chat.id;
    let messageId = message.message_id;
    if (channelId()) {
      const copy = await call('copyMessage', { chat_id: channelId(), from_chat_id: from, message_id: messageId });
      from = Number(channelId());
      messageId = copy.message_id;
    }
    const set = message.sticker?.set_name;
    const part = { from, message: messageId, ...(set ? { set } : {}) };
    const ref = items(store).doc(state.id);
    // albomdagi fayllar bir vaqtda keladi: bir-birini o'chirib yubormasin
    const count = await store.runTransaction(async (tx) => {
      const item = (await tx.get(ref)).data();
      if (!item) return 0;
      const extra = [...(item.extra || []), part];
      tx.set(ref, { ...item, extra });
      return extra.length;
    });
    if (!count) return send('Mahsulot topilmadi.', storeMenu);
    return send(`✅ Qo'shildi (qo'shimcha: ${count} ta). Yana yuboring yoki Tayyor bosing.`, { inline_keyboard: [[button('✅ Tayyor', `a:sview:${state.id}`)]] });
  }
  if (state.step === 's_newprice' || state.step === 's_newname') {
    const item = await getItem(store, state.id);
    if (!item) return send('Mahsulot topilmadi.', storeMenu);
    const price = state.step === 's_newprice';
    if (price ? number(MAX_STARS) < 0 : !text || text.length > 32) return send(price ? `0 dan ${MAX_STARS} gacha son yozing.` : '1–32 belgili nom yozing.', back);
    await items(store).doc(state.id).set({ ...item, ...(price ? { stars: Number(text) } : { title: text }) });
    await stateRef(store).set({});
    return send('✅ Saqlandi', { inline_keyboard: [[button('Mahsulotni ko\'rish', `a:sview:${state.id}`)], ...back.inline_keyboard] });
  }
  if (state.step === 's_title') {
    if (!text || text.length > 32) return send('1–32 belgili nom yuboring.', back);
    return next({ ...state, step: 's_desc', title: text }, '2-qadam / 4. Qisqa tavsif yozing:');
  }
  if (state.step === 's_desc') {
    if (!text || text.length > 255) return send('1–255 belgili tavsif yuboring.', back);
    return next({ ...state, step: 's_price', desc: text }, '3-qadam / 4. Narxi necha Stars? Bepul bo\'lsa 0.');
  }
  if (state.step === 's_price') {
    const stars = number(MAX_STARS);
    if (stars < 0) return send(`0 dan ${MAX_STARS} gacha son yuboring.`, back);
    if (KINDS[state.kind]) {
      const { kind, n, title, desc } = state;
      await items(store).doc(newId()).set({ kind, n, title, desc, stars, at: Date.now() });
      await stateRef(store).set({});
      return send(`✅ "${title}" Store'ga chiqdi`, storeMenu);
    }
    if (state.message) {
      const { step, id, ...item } = state;
      await items(store).doc(id).set({ ...item, stars, at: Date.now() });
      await stateRef(store).set({});
      return send(`✅ "${item.title}" Store'ga chiqdi`, storeMenu);
    }
    return next({ ...state, step: 's_content', stars }, '4-qadam / 4. Xaridorga beriladigan narsani yuboring: matn, havola, rasm yoki fayl.\n(Bu xabarni keyin chatdan o\'chirmang.)');
  }
  if (state.step === 's_content') {
    const { title, desc, stars } = state;
    const set = message.sticker?.set_name;
    if (state.kind === 'sticker' && !set) return send('To\'plamga kiradigan stiker yuboring.', back);
    if (state.kind === 'gif' && !message.animation) return send('GIF yuboring.', back);
    let from = message.chat.id;
    let messageId = message.message_id;
    // nusxa kanalda saqlanadi: admin chatini tozalasa ham mahsulot yo'qolmaydi
    if (channelId()) {
      const copy = await call('copyMessage', { chat_id: channelId(), from_chat_id: from, message_id: messageId });
      from = Number(channelId());
      messageId = copy.message_id;
    }
    const type = typeOf(message);
    const id = newId();
    await items(store).doc(id).set({ title, desc, stars, ...(type ? extra(type, message) : {}), from, message: messageId, at: Date.now() });
    await stateRef(store).set({});
    return send(`✅ \"${title}\" do'konga chiqdi`, { inline_keyboard: [
      [button('➕ Ichiga yana narsa qo\'shish', `a:smore:${id}`)], [button('📦 Mahsulotni ko\'rish', `a:sview:${id}`)], ...back.inline_keyboard,
    ] });
  }
  if (state.step === 'p_days') {
    const days = number(FOREVER_DAYS);
    if (days < 1) return send('1–36500 gacha son yuboring.', back);
    return next({ step: 'p_max', days }, 'Koddan necha kishi foydalana oladi?');
  }
  const max = number(100000);
  if (max < 1) return send('1–100000 gacha son yuboring.', back);
  const code = newId();
  await store.collection('promos').doc(code).set({ days: state.days, max, used: 0 });
  await stateRef(store).set({});
  return send(`🎟 Promo kod: ${code}\n${state.days} kun · ${max} kishi\n\nIshlatish: botga /promo ${code}`, storeMenu);
}

module.exports = { channelPost, listItems, getItem, storeMessage, adminStoreButton, adminStoreMessage };

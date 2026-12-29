'use strict';
const test = require('node:test');
const assert = require('node:assert');
const { handleUpdate, grant } = require('../lib');

function fakeStore() {
  const docs = new Map();
  return {
    docs,
    collection: (c) => ({ doc: (id) => `${c}/${id}` }),
    runTransaction: (fn) => fn({
      get: async (ref) => ({ exists: docs.has(ref), data: () => docs.get(ref) }),
      set: (ref, v) => docs.set(ref, v.until ? { until: { toMillis: () => v.until.getTime() } } : v),
    }),
  };
}

test('to\'lov bir marta hisoblanadi va muddat uzayadi', async () => {
  const store = fakeStore();
  const pay = (id) => ({ invoice_payload: 'd7:123456', telegram_payment_charge_id: id, total_amount: 50 });
  assert.strictEqual(await grant(store, pay('a'), 0), true);
  assert.strictEqual(await grant(store, pay('a'), 0), false);
  await grant(store, pay('b'), 0);
  assert.strictEqual(store.docs.get('premium_public/123456').until.toMillis(), 14 * 86400000);
});

test('noto\'g\'ri summa rad etiladi', async () => {
  const sent = [];
  const call = async (m, p) => sent.push(p);
  const store = () => ({ collection: () => ({ doc: () => ({ get: async () => ({ data: () => undefined }) }) }) });
  for (const total_amount of [1, 50]) {
    await handleUpdate({ pre_checkout_query: { id: 'q', currency: 'XTR', total_amount, invoice_payload: 'd7:123456' } }, { call, store });
  }
  assert.deepStrictEqual(sent.map((p) => p.ok), [false, true]);
});

test('faqat admin ID qurilmani admin qila oladi', async () => {
  process.env.ADMIN_TELEGRAM_ID = '111111';
  const saved = [];
  const store = () => ({ collection: () => ({ doc: (id) => ({ set: async () => saved.push(id) }) }) });
  const send = (from) => handleUpdate({ message: { text: '/start adm_' + 'a'.repeat(28), from: { id: from }, chat: { id: from } } }, { store, call: async () => {} });
  await send(222222);
  assert.strictEqual(saved.length, 0);
  await send(111111);
  assert.strictEqual(saved.length, 1);
});

test('7 kunlik sovg\'a faqat bir marta beriladi', async () => {
  const db = fakeStore();
  const store = () => ({ ...db, collection: (c) => ({ doc: (id) => Object.assign(new String(`${c}/${id}`), { set: async () => {} }) }),
    runTransaction: (fn) => db.runTransaction((tx) => fn({ get: (r) => tx.get(String(r)), set: (r, v) => tx.set(String(r), v) })) });
  const send = () => handleUpdate({ message: { text: '/start trial', from: { id: 123456 }, chat: { id: 123456, type: 'private' } } }, { store, call: async () => {} });
  await send();
  const first = db.docs.get('premium_public/123456').until.toMillis();
  await send();
  assert.strictEqual(db.docs.get('premium_public/123456').until.toMillis(), first);
  assert.ok(first > Date.now() + 6 * 86400000);
});

test('Telegram Premium sovg\'asi: rad etilsa Stars qaytariladi va kunlar olinadi', async () => {
  const db = fakeStore();
  const store = () => ({ ...db, collection: (c) => ({ doc: (id) => Object.assign(new String(`${c}/${id}`), { set: async () => {} }) }),
    runTransaction: (fn) => db.runTransaction((tx) => fn({ get: (r) => tx.get(String(r)), set: (r, v) => tx.set(String(r), v) })) });
  const calls = [];
  const call = async (method) => {
    calls.push(method);
    if (method === 'giftPremiumSubscription') throw new Error('giftPremiumSubscription: BALANCE_TOO_LOW');
  };
  const pay = () => handleUpdate({ message: { from: { id: 123456 }, chat: { id: 123456, type: 'private' },
    successful_payment: { invoice_payload: 'd90tg:123456', telegram_payment_charge_id: 'c1', total_amount: 1400 } } }, { store, call });
  await pay();
  assert.ok(calls.includes('refundStarPayment'));
  assert.ok(db.docs.get('premium_public/123456').until.toMillis() < Date.now() + 86400000);
  const before = calls.filter((m) => m === 'giftPremiumSubscription').length;
  await pay(); // webhook takrori
  assert.strictEqual(calls.filter((m) => m === 'giftPremiumSubscription').length, before);
});

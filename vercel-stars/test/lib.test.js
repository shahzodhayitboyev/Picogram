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

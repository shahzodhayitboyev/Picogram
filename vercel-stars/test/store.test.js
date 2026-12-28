'use strict';
const test = require('node:test');
const assert = require('node:assert');
const { handleUpdate } = require('../lib');

function setup() {
  process.env.ADMIN_TELEGRAM_ID = '111111';
  const docs = new Map();
  const doc = (path) => ({
    get: async () => ({ data: () => docs.get(path), exists: docs.has(path) }),
    set: async (v) => docs.set(path, Object.fromEntries(Object.entries(v).map(([k, x]) => [k, x instanceof Date ? { toMillis: () => x.getTime() } : x]))),
    delete: async () => docs.delete(path),
  });
  const db = { collection: (n) => ({ doc: (id) => doc(`${n}/${id}`) }), runTransaction: (fn) => fn({ get: (r) => r.get(), set: (r, v) => r.set(v) }) };
  const sent = [];
  const deps = { store: () => db, call: async (method, params) => sent.push({ method, ...params }) };
  const say = (text, from = 111111) => handleUpdate({ message: { message_id: 7, text, from: { id: from }, chat: { id: from, type: 'private' } } }, deps);
  const press = (data) => handleUpdate({ callback_query: { id: 'q', data, from: { id: 111111 }, message: { message_id: 1, chat: { id: 111111 } } } }, deps);
  return { docs, sent, say, press };
}

test('mahsulot qo\'shiladi va sotiladi, promo bir marta ishlaydi', async () => {
  const { docs, sent, say, press } = setup();
  await press('a:skind:file');
  for (const text of ['Fon', 'Chiroyli fon', '5', 'https://example.com']) await say(text);
  const id = [...docs.keys()].find((k) => k.startsWith('store_items/')).split('/')[1];
  await say(`/start item_${id}`, 222222);
  assert.equal(sent.at(-1).method, 'sendInvoice');
  await press('a:promo');
  await say('30');
  await say('1');
  const code = [...docs.keys()].find((k) => k.startsWith('promos/')).split('/')[1];
  await say(`/promo ${code}`, 222222);
  assert.ok(docs.get('premium_public/222222'));
  await say(`/promo ${code}`, 333333);
  assert.ok(!docs.has('premium_public/333333'));
});

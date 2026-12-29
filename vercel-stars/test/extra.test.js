'use strict';
const test = require('node:test');
const assert = require('node:assert');
const { adminStoreButton, adminStoreMessage, storeMessage } = require('../store');

test('mahsulot ichiga qo\'shimcha qo\'shiladi va xaridorga hammasi boradi', async () => {
  process.env.ADMIN_TELEGRAM_ID = '111111';
  delete process.env.CHANNEL_ID;
  const docs = new Map([['store_items/ABCD2345', { title: 'To\'plam', stars: 0, from: 1, message: 10 }]]);
  const doc = (path) => ({ path, get: async () => ({ data: () => docs.get(path) }), set: async (v) => docs.set(path, v) });
  const store = {
    collection: (c) => ({ doc: (id) => doc(`${c}/${id}`) }),
    runTransaction: (fn) => fn({ get: (r) => r.get(), set: (r, v) => r.set(v) }),
  };
  const sent = [];
  const call = async (method, params) => sent.push({ method, ...params });
  const send = async (text) => sent.push({ text });
  await adminStoreButton('smore', 'ABCD2345', { call, store, send });
  await adminStoreMessage({ message_id: 11, chat: { id: 1 } }, docs.get('admin_state/111111'), { call, store, send });
  sent.length = 0;
  await storeMessage({ text: '/start item_ABCD2345', chat: { id: 2 }, from: { id: 2 } }, { call, store: () => store });
  assert.deepStrictEqual(sent.filter((m) => m.method === 'copyMessage').map((m) => m.message_id), [10, 11]);
});

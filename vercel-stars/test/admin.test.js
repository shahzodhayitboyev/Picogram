'use strict';
const test = require('node:test');
const assert = require('node:assert');
const { handleUpdate } = require('../lib');

function setup() {
  process.env.ADMIN_TELEGRAM_ID = '111111';
  const docs = new Map();
  const sent = [];
  const get = async (ref) => ({ exists: docs.has(ref.path), data: () => docs.get(ref.path) });
  const set = (ref, v) => docs.set(ref.path, v.until ? { until: { toMillis: () => v.until.getTime() } } : v);
  const db = {
    collection: (c) => ({ doc: (id) => ({ path: `${c}/${id}`, delete: async () => docs.delete(`${c}/${id}`) }) }),
    runTransaction: (fn) => fn({ get, set }),
  };
  const deps = { store: () => db, call: async (method, params) => sent.push({ method, ...params }) };
  const ask = () => handleUpdate({ message: { text: '/start prem_d30', from: { id: 222222, first_name: 'Ali' }, chat: { id: 222222 } } }, deps);
  const press = (data, from = 111111) => handleUpdate({ callback_query: { id: 'q', data, from: { id: from }, message: { text: 'x', message_id: 1, chat: { id: from } } } }, deps);
  const button = () => sent.find((m) => m.reply_markup).reply_markup.inline_keyboard[0][0].callback_data;
  return { docs, sent, deps, ask, press, button };
}

test('so\'rov adminga boradi, takrori yuborilmaydi', async () => {
  const t = setup();
  await t.ask();
  await t.ask();
  assert.strictEqual(t.sent.filter((m) => m.chat_id === '111111').length, 1);
});

test('faqat admin tasdiqlaydi va faqat bir marta', async () => {
  const t = setup();
  await t.ask();
  await t.press(t.button(), 222222);
  assert.strictEqual(t.docs.has('premium_public/222222'), false);
  await t.press(t.button());
  const until = t.docs.get('premium_public/222222').until.toMillis();
  await t.press(t.button());
  assert.strictEqual(t.docs.get('premium_public/222222').until.toMillis(), until);
  assert.strictEqual(t.docs.get('bot_requests/222222').status, 'approved');
});

test('rad etilsa premium berilmaydi', async () => {
  const t = setup();
  await t.ask();
  await t.press(t.button().replace('ok:', 'no:'));
  assert.strictEqual(t.docs.has('premium_public/222222'), false);
  assert.strictEqual(t.docs.get('bot_requests/222222').status, 'rejected');
});

test('adminga yetib bormasa so\'rov band bo\'lib qolmaydi', async () => {
  const t = setup();
  t.deps.call = async (method, params) => {
    if (params.chat_id === '111111') throw new Error('chat not found');
  };
  await t.ask();
  assert.strictEqual(t.docs.has('bot_requests/222222'), false);
});

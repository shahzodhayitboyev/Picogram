'use strict';
const test = require('node:test');
const assert = require('node:assert');
const { handleUpdate } = require('../lib');
const { stats } = require('../admin');

// Firestore'ning testga yetarli kichik nusxasi
function fakeDb() {
  const docs = new Map();
  const value = (x) => (x?.toMillis ? x.toMillis() : x instanceof Date ? x.getTime() : x);
  const stored = (v) => Object.fromEntries(Object.entries(v).map(([k, x]) => [k, x instanceof Date ? { toMillis: () => x.getTime() } : x]));
  const doc = (path) => ({
    path, id: path.split('/')[1],
    get: async () => ({ data: () => docs.get(path), exists: docs.has(path) }),
    set: async (v) => docs.set(path, stored(v)),
    delete: async () => docs.delete(path),
  });
  const query = (name, filters = []) => ({
    doc: (id) => doc(`${name}/${id}`),
    where: (f, op, x) => query(name, [...filters, [f, op, x]]),
    orderBy() { return this; }, limit() { return this; }, select() { return this; },
    count() { return { get: async () => ({ data: () => ({ count: this.rows().length }) }) }; },
    get: async function () { return { docs: this.rows() }; },
    rows: () => [...docs].filter(([p, v]) => p.startsWith(name + '/') && filters.every(([f, op, x]) =>
      op === '==' ? v[f] === x : op === '>' ? value(v[f]) > value(x) : value(v[f]) >= value(x)))
      .map(([p, v]) => ({ id: p.split('/')[1], data: () => v })),
  });
  return { docs, collection: (n) => query(n), runTransaction: (fn) => fn({ get: (r) => r.get(), set: (r, v) => r.set(v) }) };
}

function setup() {
  process.env.ADMIN_TELEGRAM_ID = '111111';
  const db = fakeDb();
  const sent = [];
  const deps = { store: () => db, call: async (method, params) => sent.push({ method, ...params }) };
  const say = (text, from = 111111, extra = {}) => handleUpdate({ message: { text, from: { id: from }, chat: { id: from, type: 'private' }, ...extra } }, deps);
  const press = (data, from = 111111) => handleUpdate({ callback_query: { id: 'q', data, from: { id: from }, message: { message_id: 1, chat: { id: from } } } }, deps);
  return { db, sent, deps, say, press };
}

test('admin narxni o\'zgartiradi va to\'lov yangi narxda tekshiriladi', async () => {
  const t = setup();
  await t.press('a:price:d7');
  await t.say('75');
  assert.strictEqual(t.db.docs.get('settings/stars').d7, 75);
  for (const total_amount of [50, 75]) {
    await handleUpdate({ pre_checkout_query: { id: 'q', currency: 'XTR', total_amount, invoice_payload: 'd7:222222' } }, t.deps);
  }
  assert.deepStrictEqual(t.sent.filter((m) => m.method === 'answerPreCheckoutQuery').map((m) => m.ok), [false, true]);
});

test('boshqa odam admin tugmalaridan foydalana olmaydi', async () => {
  const t = setup();
  await t.press('a:g:222222:30', 222222);
  await t.press('a:price:d7', 222222);
  await t.say('1', 222222);
  assert.strictEqual(t.db.docs.size, 0);
});

test('admin kontaktdan tanlab premium beradi va olib qo\'yadi', async () => {
  const t = setup();
  await t.press('a:give');
  await t.say(undefined, 111111, { users_shared: { users: [{ user_id: 333333 }] } });
  await t.press('a:g:333333:30');
  assert.ok(t.db.docs.get('premium_public/333333').until.toMillis() > Date.now() + 29 * 86400000);
  await t.press('a:take');
  await t.say('333333');
  assert.strictEqual(t.db.docs.get('premium_public/333333').until.toMillis(), 0);
});

test('statistika kunlar bo\'yicha sanaydi', async () => {
  const t = setup();
  const now = Date.now();
  const add = (c, id, ago) => t.db.collection(c).doc(id).set({ t: new Date(now - ago * 86400000) });
  await add('installs', '1', 0);
  await add('installs', '2', 40);
  await add('active', '1', 0);
  await add('active', '2', 10);
  const text = await stats(t.db, now);
  assert.match(text, /Jami foydalanuvchi: 2/);
  assert.match(text, /Bugun faol: 1/);
  assert.match(text, /30 kunda faol: 2/);
});

test('tasdiqlangan belgi beriladi va qayta tanlansa olinadi', async () => {
  const t = setup();
  for (const expected of [true, false]) {
    await t.press('a:verify');
    await t.say('444444');
    assert.strictEqual(t.db.docs.get('badges/444444').verified, expected);
  }
});

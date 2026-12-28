'use strict';
const test = require('node:test');
const assert = require('node:assert');

test('veb panel: kalitsiz rad etadi, narx va nomni o\'zgartiradi', async () => {
  process.env.WEBHOOK_SECRET = 'maxfiy';
  process.env.ADMIN_TELEGRAM_ID = '111111';
  const data = { AAAAAAAA: { title: 'Eski', desc: 'd', stars: 5, from: 1, message: 2, at: 1 } };
  const doc = (id) => ({ get: async () => ({ data: () => data[id] }), set: async (v) => { data[id] = v; } });
  const list = async () => ({ docs: Object.entries(data).map(([id, v]) => ({ id, data: () => v })) });
  const lib = require.resolve('../lib');
  require.cache[lib] = { id: lib, filename: lib, loaded: true, exports: { db: () => ({ collection: (c) => (c === 'settings' ? { doc: () => ({ get: async () => ({ data: () => ({}) }) }) } : { doc, orderBy: () => ({ limit: () => ({ get: list }) }) }) }), getItem: null } };
  const handler = require('../api/admin');
  const call = async (token, body) => {
    const res = { setHeader() {}, status(c) { this.code = c; return this; }, json(b) { this.body = b; return this; } };
    await handler({ method: 'POST', headers: { 'x-admin-token': token }, body }, res);
    return res;
  };
  assert.strictEqual((await call('x', {})).code, 401);
  const token = require('../token').sign();
  const ok = await call(token, { action: 'save', id: 'AAAAAAAA', title: 'Yangi', desc: 'd', stars: 9, kind: '' });
  assert.strictEqual(ok.code, 200);
  assert.deepStrictEqual([data.AAAAAAAA.title, data.AAAAAAAA.stars, data.AAAAAAAA.message], ['Yangi', 9, 2]);
  assert.strictEqual((await call(token, { action: 'save', id: 'AAAAAAAA', title: 'a', desc: 'b', stars: -1 })).code, 400);
});

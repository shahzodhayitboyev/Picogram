'use strict';
const test = require('node:test');
const assert = require('node:assert');
const { channelPost } = require('../store');

test('kanaldagi GIF izoh bilan sotuvga chiqadi, begona kanal e\'tiborsiz', async () => {
  process.env.ADMIN_TELEGRAM_ID = '111111';
  process.env.CHANNEL_ID = '-1001';
  const saved = {};
  const store = () => ({ collection: () => ({ doc: (id) => ({ set: async (v) => { saved[id] = v; } }) }) });
  const deps = { store, call: async () => ({}) };
  const post = { chat: { id: -1001 }, message_id: 7, animation: {}, caption: 'Mushuk | 25' };
  await channelPost({ ...post, chat: { id: -1002 } }, deps);
  assert.deepStrictEqual(saved, {});
  await channelPost(post, deps);
  assert.strictEqual(saved.CH000007.stars, 25);
  assert.strictEqual(saved.CH000007.kind, 'gif');
});

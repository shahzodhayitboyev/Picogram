'use strict';
const test = require('node:test');
const assert = require('node:assert');
const crypto = require('node:crypto');
const { verify } = require('../api/me');

test('initData: to\'g\'ri imzo o\'tadi, buzilgani va eskirgani o\'tmaydi', () => {
  const at = Math.floor(Date.now() / 1000);
  const fields = { auth_date: String(at), user: '{"id":12345}' };
  const check = Object.keys(fields).sort().map((k) => `${k}=${fields[k]}`).join('\n');
  const secret = crypto.createHmac('sha256', 'WebAppData').update('T').digest();
  const good = new URLSearchParams({ ...fields, hash: crypto.createHmac('sha256', secret).update(check).digest('hex') }).toString();
  assert.strictEqual(verify(good, 'T'), '12345');
  assert.strictEqual(verify(good.replace('12345', '99999'), 'T'), null);
  assert.strictEqual(verify(good, 'boshqa'), null);
  assert.strictEqual(verify(good, 'T', (at + 90000) * 1000), null);
});

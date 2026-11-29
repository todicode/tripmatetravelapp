const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const vm = require('node:vm');
const ts = require('typescript');
const { test } = require('node:test');
const file = path.resolve(__dirname, '../src/notifications/pushModel.ts');
const compiled = ts.transpileModule(fs.readFileSync(file, 'utf8'), {
  compilerOptions: { module: ts.ModuleKind.CommonJS, target: ts.ScriptTarget.ES2022 },
});
const context = { exports: {} };
vm.runInNewContext(compiled.outputText, context);
const { parsePushTarget, pushData } = context.exports;
const id = '0b0f0d42-9d4e-4c5e-8f3a-2b8f6a1c7e10';

test('chat push target requires the chat type and a UUID conversation', () => {
  assert.equal(parsePushTarget({ type: 'chat.message', conversationId: id }).conversationId, id);
  assert.equal(parsePushTarget({ type: 'friend.request' }).kind, 'friends');
  assert.equal(parsePushTarget({ type: 'friend.accepted' }).kind, 'friends');
  assert.equal(parsePushTarget({ type: 'chat.message', conversationId: 'nope' }), null);
  assert.equal(parsePushTarget({ type: 'other', conversationId: id }), null);
  assert.equal(parsePushTarget(null), null);
  assert.equal(parsePushTarget('chat.message'), null);
});

test('push data falls back to the remote message of a background push', () => {
  const data = { type: 'chat.message', conversationId: id };
  assert.equal(pushData({ data }, null), data);
  assert.equal(pushData({ data: {} }, { remoteMessage: { data } }), data);
  assert.equal(pushData(undefined, undefined), undefined);
});

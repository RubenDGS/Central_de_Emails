const { test } = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const vm = require('node:vm');
const source = fs.readFileSync(__dirname + '/../app/src/main/assets/sapo-monitor/native-bridge.js', 'utf8');
function harness(legacy = false) {
  const ports = [];
  let respond = true;
  const runtime = legacy ? { sendNativeMessage: () => new Promise(() => {}) } : {
    connectNative: name => {
      assert.equal(name, 'sapoMonitor');
      const port = { requests: [], disconnected: 0,
        onMessage: { addListener: listener => { port.receive = listener; } },
        onDisconnect: { addListener: listener => { port.closed = listener; } },
        postMessage: value => {
          port.requests.push(value);
          if (respond) queueMicrotask(() => port.receive({ replyTo: value.requestId,
            payload: value.payload.type === 'sapo_context' ? { background: true, checkToken: 'scan' } : null }));
        },
        disconnect: () => { port.disconnected++;port.closed(); }
      };
      ports.push(port);return port;
    }
  };
  const context = { browser: { runtime }, setTimeout, clearTimeout, console };
  vm.runInNewContext(source, context);
  return { api: context.centralSapoNative, ports, silence: () => { respond = false; }, reply: () => { respond = true; } };
}
test('one persistent native port carries context and acknowledged Inbox updates', async () => {
  const h = harness();
  const context = await h.api.request({ type: 'sapo_context' });
  assert.equal(context.background, true);assert.equal(context.checkToken, 'scan');
  assert.equal(await h.api.send({ type: 'sapo_count', folder: 'INBOX', unread: 0 }), null);
  assert.equal(h.ports.length, 1);
  assert.equal(h.ports[0].requests.length, 2);
});
test('a native request that never resolves times out and reconnects instead of freezing', async () => {
  const h = harness();h.silence();
  await assert.rejects(h.api.request({ type: 'sapo_context' }, 30), /timed out/);
  assert.equal(h.ports[0].disconnected, 1);
  h.reply();assert.equal((await h.api.request({ type: 'sapo_context' })).background, true);
  assert.equal(h.ports.length, 2);
});
test('disconnect rejects pending requests and a fresh port can recover', async () => {
  const h = harness();h.silence();
  const first = h.api.send({ type: 'sapo_count' });
  const second = h.api.send({ type: 'sapo_state' });
  const results = Promise.allSettled([first, second]);
  h.ports[0].disconnect();
  assert.ok((await results).every(result => result.status === 'rejected'));
  h.reply();await h.api.request({ type: 'sapo_context' });assert.equal(h.ports.length, 2);
});
test('late replies from an old port cannot satisfy requests on the replacement', async () => {
  const h = harness();h.silence();
  await assert.rejects(h.api.request({ type: 'sapo_context' }, 20));
  let settled = false;
  const request = h.api.request({ type: 'sapo_context' }).then(value => { settled = true;return value; });
  const id = h.ports[1].requests[0].requestId;
  h.ports[0].receive({ replyTo: id, payload: 'wrong port' });
  await new Promise(resolve => setImmediate(resolve));assert.equal(settled, false);
  h.ports[1].receive({ replyTo: id, payload: 'correct port' });
  assert.equal(await request, 'correct port');
});
test('malformed native replies are ignored until the matching acknowledgement arrives', async () => {
  const h = harness();h.silence();
  const request = h.api.send({ type: 'sapo_count' });
  h.ports[0].receive({ payload: 'missing request ID' });
  const id = h.ports[0].requests[0].requestId;
  h.ports[0].receive({ replyTo: id, payload: null });assert.equal(await request, null);
});
test('compatibility one-off native messaging is bounded even when its promise hangs', async () => {
  const h = harness(true);
  await assert.rejects(h.api.request({ type: 'sapo_context' }, 30), /timed out/);
});

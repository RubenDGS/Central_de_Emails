const { test } = require('node:test');
const assert = require('node:assert/strict');
const vm = require('node:vm');
const fs = require('node:fs');
const { webcrypto } = require('node:crypto');
const source = fs.readFileSync(__dirname + '/../app/src/main/assets/sapo-monitor/page-bridge.js', 'utf8');
function runContent(context) {
  context.centralSapoNative = {
    request: payload => context.browser.runtime.sendNativeMessage('sapoMonitor', payload),
    send: payload => context.browser.runtime.sendNativeMessage('sapoMonitor', payload)
  };
  return vm.runInNewContext(fs.readFileSync(__dirname + '/../app/src/main/assets/sapo-monitor/content.js', 'utf8'), context);
}

async function harness(options = {}) {
  const posts = [], cycles = [], timers = [], memory = new Map();
  const rows = {
    SU5CT1g: [{ id: 1, size: 100, date: { raw: '2026-11-25' }, flags: { read: false } }],
    U3BhbQ: [{ id: 2, size: 100, date: { raw: '2026-11-25' }, flags: { read: false } }]
  };
  let sourceCalls = 0, fetchCalls = 0, countCalls = 0, fail = false;
  const viewState = { route: '/messages/SU5CT1g/123', selected: new Set(['1']), draft: 'texto por enviar' };
  const controller = {
    mailboxes: { viewport: { exists: folder => Boolean(rows[folder]), get: folder => ({ items: options.indexOnly ? [] : rows[folder] || [], index: options.indexOnly ? Object.fromEntries((rows[folder] || []).map(row => [row.id, row])) : undefined, count: (rows[folder] || []).length, get: id => rows[folder].find(r => r.id === id) }) } },
    fetchMessagesBackground: async () => {
      fetchCalls++;
      if (options.simulateDestructiveRefresh) {
        viewState.route = '/messages/SU5CT1g'; viewState.selected.clear(); viewState.draft = '';
      }
      return !fail;
    },
    fetchMessageSource: async (folder, id) => {
      sourceCalls++;
      if (options.error || options.sourceErrorIds?.has(id)) throw new Error('network error');
      if (options.deferredSources?.has(id)) return options.deferredSources.get(id);
      if (options.source) return options.source;
      return `From: sender@example.com\r\nMessage-ID: <${id === 3 ? 1 : id}@example.com>\r\n\r\nbody`;
    },
    moveMessages: async (from, to, ids) => {
      const row = rows[from].find(r => r.id === ids[0]);
      rows[from] = rows[from].filter(r => r !== row);
      rows[to.id].push({ ...row, id: 3 });
      return true;
    }
  };
  const serverCounts = options.serverCounts;
  controller.mailboxes.handleResponse = response => {
    if (options.handlerError) throw Error('SAPO response rejected');
    return 'original-result';
  };
  const countRequests = [];
  const countService = { oldPost: async (url, body, requestKey) => {
    countCalls++;
    countRequests.push({ url, body, requestKey });
    if (fail || options.countError) throw Error('count request failed');
    const folder = JSON.parse(body.poll);
    if (options.countResponder) return options.countResponder(folder);
    return { success: true, results: serverCounts ? { 'imp:poll': { [folder]: serverCounts[folder] } } : {} };
  } };
  class Recipients { constructor(items) { this.items = items; } getRecipients() { return this.items.map(i => i.recipient); } }
  const events = {};
  let bootstrapFailures = options.bootstrapFailures || 0;
  const requireMock = id => {
    if (id === 3045 && bootstrapFailures-- > 0) throw Error('module still loading');
    if (id === 8157 && options.composeUnavailable) throw Error('optional compose module unavailable');
    return ({ A: ({ 3045: controller, 1029: countService, 6535: { on: pairs => pairs.forEach(([n, f]) => { events[n] = f; }) }, 8157: Recipients, 3023: { client: { endpoints: { imp_services: 'imp/services', imp_view: options.streaming ? 'imp/view.php' : undefined } } } })[id] });
  };
  const window = { postMessage: value => (value.type === 'sapo_cycle' ? cycles : posts).push(JSON.parse(JSON.stringify(value))),
    webpackChunksapo_mail_v7: { push: chunk => chunk[2](requireMock) } };
  const hashing = options.hashDelay ? { subtle: { digest: async (...args) => {
    await new Promise(resolve => setTimeout(resolve, options.hashDelay));
    return webcrypto.subtle.digest(...args);
  } } } : webcrypto;
  const context = { window,
    document: { currentScript: { dataset: { centralBackground: options.background ? '1' : '0', centralCheckToken: options.checkToken || '' } } }, location: { origin: 'https://mail.sapo.pt', href: 'https://mail.sapo.pt/v7/' }, crypto: hashing, TextEncoder,
    TextDecoder, URL, URLSearchParams, AbortController, fetch: options.fetch, clearTimeout: () => {},
    sessionStorage: { getItem: k => memory.get(k), setItem: (k, v) => memory.set(k, v) },
    localStorage: { getItem: () => { throw Error('Must not read shared site storage'); },
      setItem: () => { throw Error('Must not write shared site storage'); } },
    setInterval: cb => timers.push(cb), setTimeout: cb => { if (options.bootstrapFailures && cb.name === 'start') setImmediate(cb); else timers.push(cb); }, console };
  vm.runInNewContext(source, context);
  const flush = () => new Promise(resolve => setImmediate(resolve));
  // Source hashing uses WebCrypto's worker pool. A fixed number of event-loop
  // turns does not guarantee completion (especially on shared CI runners).
  if (options.error) {
    await flush();
  } else {
    const deadline = Date.now() + 5000;
    while (posts.filter(p => p.type === 'sapo_state').length < 2) {
      if (Date.now() >= deadline) throw new Error('SAPO bridge did not finish its initial snapshots');
      await new Promise(resolve => setTimeout(resolve, 2));
    }
  }
  return { posts, cycles, rows, serverCounts, countRequests, countCalls: () => countCalls, controller, events, timers, flush, Recipients, calls: () => sourceCalls, fetchCalls: () => fetchCalls, viewState, fail: () => { fail = true; } };
}
test('reads Inbox and Spam from authenticated model, with folder-independent RFC identities', async () => {
  const h = await harness();
  assert.deepEqual(h.posts.map(p => p.folder), ['INBOX', 'SPAM']);
  assert.deepEqual(h.posts[0].unreadIds, ['mid:1@example.com']);
  assert.deepEqual(h.posts[1].unreadIds, ['mid:2@example.com']);
});
test('periodic polling reuses identity cache', async () => {
  const h = await harness(); const calls = h.calls();
  await h.timers[0](); await h.flush();
  assert.equal(h.calls(), calls);
  assert.deepEqual(h.posts[2].unreadIds, h.posts[0].unreadIds);
});
test('moving mail journals identity before changing UID and retains same RFC ID', async () => {
  const h = await harness();
  await h.controller.moveMessages('SU5CT1g', { id: 'U3BhbQ' }, [1]);
  assert.equal(h.posts.at(-1).type, 'sapo_known');
  assert.deepEqual(h.posts.at(-1).knownIds, ['mid:1@example.com']);
  await h.timers.at(-1)(); await h.flush();
  const spam = h.posts.filter(p => p.folder === 'SPAM').at(-1);
  assert.ok(spam.unreadIds.includes('mid:1@example.com'));
  assert.ok(spam.knownIds.includes('mid:1@example.com'));
});
test('failed refresh does not publish an empty snapshot', async () => {
  const h = await harness({ background: true }); const count = h.posts.length;
  h.fail(); await h.timers[0](); await h.flush();
  assert.equal(h.posts.length, count);
});
test('recognized named recipient keeps email address in outgoing header', async () => {
  const h = await harness();
  const recipients = new h.Recipients([{ name: 'Ana', email: 'ana@example.com', recipient: '"Ana"' }]);
  assert.equal(recipients.getRecipients()[0], '"Ana" <ana@example.com>');
});

test('messages without Message-ID use stable RFC source hashes across folder UID changes', async () => {
  const h = await harness({ source: 'From: sender@example.com\r\nSubject: test\r\n\r\nmessage without ID' });
  const id = h.posts[0].unreadIds[0];
  assert.match(id, /^mid:sha256:[a-f0-9]{64}$/);
  assert.equal(h.posts[1].unreadIds[0], id);
});
test('source lookup failure publishes no partial snapshot', async () => {
  const h = await harness({ error: true });
  assert.equal(h.posts.length, 0);
});
test('streaming identity lookup cancels body download after RFC headers', async () => {
  let canceled = 0;
  const h = await harness({ streaming: true, fetch: async url => {
    const id = url.searchParams.get('buid');
    return new Response(new ReadableStream({
      start(stream) { stream.enqueue(new TextEncoder().encode(`From: a@example.com\r\nMessage-ID: <${id}@example.com>\r\n\r\n`)); },
      cancel() { canceled++; }
    }));
  }});
  assert.equal(h.posts.length, 2);
  assert.equal(h.calls(), 0);
  assert.equal(canceled, 2);
});

test('foreground timers and push events preserve the open email, selected rows and draft', async () => {
  const h = await harness({ simulateDestructiveRefresh: true });
  for (let i = 0; i < 10; i++) {
    await h.timers[0]();
    h.events.PUSH_NOTIFICATIONS_MESSAGE({ folder: 'SU5CT1g' });
    h.events.VIEWPORT_UPDATED({ folder_id: 'SU5CT1g' });
    await h.flush();
  }
  assert.equal(h.fetchCalls(), 0);
  assert.equal(h.viewState.route, '/messages/SU5CT1g/123');
  assert.deepEqual([...h.viewState.selected], ['1']);
  assert.equal(h.viewState.draft, 'texto por enviar');
});
test('only a dedicated background page may refresh the SAPO model', async () => {
  const h = await harness({ background: true });
  assert.equal(h.fetchCalls(), 2);
  assert.equal(h.events.VIEWPORT_UPDATED, undefined);
  await h.timers[0](); await h.flush();
  assert.equal(h.fetchCalls(), 4);
});
test('an unvisited Spam folder is not created by the foreground monitor', async () => {
  const h = await harness();
  delete h.rows.U3BhbQ;
  const before = h.posts.length;
  await h.timers[0](); await h.flush();
  assert.equal(h.posts.length, before + 1);
  assert.equal(h.posts.at(-1).folder, 'INBOX');
  assert.equal(h.fetchCalls(), 0);
});

test('initial snapshots wait for asynchronous hashing even on a slow runner', async () => {
  const h = await harness({ hashDelay: 40,
    source: 'From: sender@example.com\r\nSubject: delayed hashing\r\n\r\nbody' });
  assert.equal(h.posts.length, 2);
  assert.match(h.posts[0].unreadIds[0], /^mid:sha256:[a-f0-9]{64}$/);
  assert.equal(h.posts[0].unreadIds[0], h.posts[1].unreadIds[0]);
});

// Regression: the native badge must receive a confirmed zero even when the
// notification identity scanner cannot read a message source.
test('server zero clears the badge even if every message-source lookup fails', async () => {
  const h = await harness({ error: true, serverCounts: { SU5CT1g: 0, U3BhbQ: 0 } });
  await h.timers[0]();
  const counts = h.posts.filter(p => p.type === 'sapo_count');
  assert.ok(counts.some(p => p.folder === 'INBOX' && p.unread === 0));
  assert.equal(h.posts.filter(p => p.type === 'sapo_state').length, 0);
});
test('cached unread rows cannot replace the authoritative zero', async () => {
  const h = await harness({ serverCounts: { SU5CT1g: 0, U3BhbQ: 0 } });
  assert.equal(h.posts.find(p => p.type === 'sapo_state' && p.folder === 'INBOX').unread, 1);
  assert.equal(h.posts.filter(p => p.type === 'sapo_count' && p.folder === 'INBOX').at(-1).unread, 0);
  await h.timers[0]();
  assert.equal(h.posts.filter(p => p.type === 'sapo_count' && p.folder === 'INBOX').at(-1).unread, 0);
});
test('folder totals include unread messages outside the loaded page', async () => {
  const h = await harness({ serverCounts: { SU5CT1g: 47, U3BhbQ: 3 } });
  assert.equal(h.posts.find(p => p.type === 'sapo_count' && p.folder === 'INBOX').unread, 47);
  assert.equal(h.posts.find(p => p.type === 'sapo_count' && p.folder === 'SPAM').unread, 3);
});
test('reading or deleting the last unread message sends zero without touching the open page', async () => {
  const h = await harness({ serverCounts: { SU5CT1g: 1, U3BhbQ: 0 }, simulateDestructiveRefresh: true });
  h.serverCounts.SU5CT1g = 0;
  await h.timers[0]();
  assert.equal(h.posts.filter(p => p.type === 'sapo_count' && p.folder === 'INBOX').at(-1).unread, 0);
  assert.equal(h.fetchCalls(), 0);
  assert.ok(h.countCalls() >= 4);
  assert.equal(h.viewState.route, '/messages/SU5CT1g/123');
  assert.deepEqual([...h.viewState.selected], ['1']);
  assert.equal(h.viewState.draft, 'texto por enviar');
});
test('failed count requests retain the last total rather than inventing zero', async () => {
  const h = await harness({ serverCounts: { SU5CT1g: 4, U3BhbQ: 0 } });
  const before = h.posts.filter(p => p.type === 'sapo_count').length;
  h.fail(); await h.timers[0]();
  assert.equal(h.posts.filter(p => p.type === 'sapo_count').length, before);
});
test('server responses update counts immediately and preserve the original handler return', async () => {
  const h = await harness();
  const result = h.controller.mailboxes.handleResponse({ success: true, results: { 'imp:poll': { SU5CT1g: 0 } } });
  assert.equal(result, 'original-result');
  assert.equal(h.posts.at(-1).type, 'sapo_count');
  assert.equal(h.posts.at(-1).unread, 0);
});
test('absent, invalid and failed server totals never become badge updates', async () => {
  const h = await harness();
  const before = h.posts.length;
  for (const raw of [null, undefined, '', false, -1, 1.5, 'abc', 'Infinity', 2147483648]) {
    h.controller.mailboxes.handleResponse({ success: true, results: { 'imp:poll': { SU5CT1g: raw } } });
  }
  h.controller.mailboxes.handleResponse({ success: false, results: { 'imp:poll': { SU5CT1g: 0 } } });
  h.controller.mailboxes.handleResponse({ success: true, results: {} });
  assert.equal(h.posts.length, before);
  h.controller.mailboxes.handleResponse({ success: true, results: { 'imp:poll': { SU5CT1g: '0' } } });
  assert.equal(h.posts.at(-1).unread, 0);
});

test('content bridge forwards confirmed zero and rejects invalid totals or foreign messages', () => {
  const messages = [], listeners = {};
  const window = { addEventListener: (name, callback) => { listeners[name] = callback; } };
  const document = { querySelectorAll: () => [], querySelector: () => null,
    addEventListener: () => {}, documentElement: { appendChild: () => {} },
    createElement: () => ({ dataset: {} }) };
  const browser = { runtime: { getURL: value => value, sendNativeMessage: (_, message) => {
    messages.push(message); return Promise.resolve({ background: false });
  } } };
  runContent({
    window, document, browser, location: { origin: 'https://mail.sapo.pt' },
    MutationObserver: class { observe() {} }, setInterval: () => {}, setTimeout: () => {}, clearTimeout: () => {}
  });
  const send = (data, origin = 'https://mail.sapo.pt', eventSource = window) =>
    listeners.message({ source: eventSource, origin, data: { channel: 'central-emails-0911', type: 'sapo_count', folder: 'INBOX', observedAt: Date.now(), ...data } });
  send({ unread: 0 });
  assert.equal(messages.at(-1).type, 'sapo_count');
  assert.equal(messages.at(-1).unread, 0);
  const before = messages.length;
  for (const unread of [null, undefined, -1, 0.5, '0', false, 2147483648]) send({ unread });
  send({ unread: 0, folder: 'TRASH' });
  send({ unread: 0, observedAt: undefined });
  send({ unread: 0, observedAt: -1 });
  send({ unread: 0 }, 'https://other.invalid');
  send({ unread: 0 }, 'https://mail.sapo.pt', {});
  assert.equal(messages.length, before);
});

test('count requests use their own keys and never process a response into the visible model', async () => {
  const h = await harness({ handlerError: true, serverCounts: { SU5CT1g: 0, U3BhbQ: 0 } });
  await h.timers[0]();
  assert.ok(h.posts.some(p => p.type === 'sapo_count' && p.folder === 'INBOX' && p.unread === 0));
  for (const request of h.countRequests) {
    const folder = JSON.parse(request.body.poll);
    assert.equal(request.url, 'imp/services/poll');
    assert.equal(request.requestKey, `central_emails_count_${folder}`);
  }
  assert.equal(h.fetchCalls(), 0);
  assert.equal(h.viewState.route, '/messages/SU5CT1g/123');
});

test('a delayed count response cannot restore one after a newer read response confirmed zero', async () => {
  let first = true, release;
  const delayed = new Promise(resolve => { release = resolve; });
  const h = await harness({ countResponder: async folder => {
    if (folder === 'SU5CT1g' && first) { first = false; return delayed; }
    return { success: true, results: { 'imp:poll': { [folder]: 0 } } };
  } });
  h.controller.mailboxes.handleResponse({ success: true, results: { 'imp:poll': { SU5CT1g: 0 } } });
  release({ success: true, results: { 'imp:poll': { SU5CT1g: 1 } } });
  await h.flush();
  const counts = h.posts.filter(p => p.type === 'sapo_count' && p.folder === 'INBOX');
  assert.ok(counts.length > 0);
  assert.ok(counts.every(p => p.unread === 0));
});

function sidebarHarness(options = {}) {
  const messages = [], listeners = {}, intervals = [];
  let now = 100000;
  const ids = ['SU5CT1g', 'RW52aWFkb3M', 'TGl4bw', 'UmFzY3VuaG9z', 'U3BhbQ'];
  const badges = { SU5CT1g: options.inbox, TGl4bw: options.trash ?? '161', U3BhbQ: options.spam };
  const links = ids.filter(id => id !== options.missing).map(id => ({
    getAttribute: name => name === 'href' ? (options.hash ? `/v7/#/messages/${id}` : `/v7/messages/${id}`) : null,
    querySelector: selector => selector === '.menu-title' ? { textContent: id } :
      selector === ':scope > .counter' && badges[id] !== undefined ? { textContent: badges[id] } : null
  }));
  const window = { addEventListener: (name, callback) => { listeners[name] = callback; } };
  const document = { querySelectorAll: selector => selector === '#sidebarMenu nav .folder > a[href]' ? links : [],
    querySelector: () => null, addEventListener: () => {}, documentElement: { appendChild: () => {} },
    createElement: () => ({ dataset: {} }) };
  const browser = { runtime: { getURL: value => value, sendNativeMessage: (_, message) => {
    messages.push(message);
    if (message.type === 'sapo_context') return { then: callback => {
      callback({ background: options.background === true }); return Promise.resolve();
    } };
    return Promise.resolve();
  } } };
  class Clock extends Date { static now() { return now; } }
  runContent({
    window, document, browser, URL, Date: Clock,
    location: { origin: 'https://mail.sapo.pt', href: 'https://mail.sapo.pt/v7/messages/TGl4bw' },
    MutationObserver: class { observe() {} }, setInterval: callback => intervals.push(callback), setTimeout: () => {}, clearTimeout: () => {}
  });
  return { messages, badges, tick: () => { now += 11000; intervals.forEach(callback => callback()); },
    send: data => listeners.message({ source: window, origin: 'https://mail.sapo.pt', data: {
      channel: 'central-emails-0911', observedAt: now, ...data } }),
    counts: () => messages.filter(message => message.type === 'sapo_count') };
}
test('empty Inbox clears a saved badge even while Trash is open with 161 unread messages', () => {
  const h = sidebarHarness();
  assert.equal(h.counts().length, 1);
  assert.equal(h.counts()[0].folder, 'INBOX');
  assert.equal(h.counts()[0].unread, 0);
  assert.equal(h.counts()[0].source, 'sidebar');
  assert.equal(h.messages.filter(message => message.type === 'sapo_state').length, 0);
});
test('only the Inbox badge is counted, never Trash, Spam or the sum of folders', () => {
  const h = sidebarHarness({ inbox: '2', trash: '161', spam: '5' });
  assert.equal(h.counts()[0].unread, 2);
});
test('opening and changing Trash cannot change the Inbox count', () => {
  const h = sidebarHarness({ inbox: '0' });
  h.badges.TGl4bw = '999'; h.tick();
  assert.ok(h.counts().every(message => message.folder === 'INBOX' && message.unread === 0));
});
test('reading the last Inbox message updates to zero without the page bridge', () => {
  const h = sidebarHarness({ inbox: '1' });
  delete h.badges.SU5CT1g; h.tick();
  assert.equal(h.counts().at(-1).unread, 0);
});
test('missing/loading folder markup never invents an empty Inbox', () => {
  assert.equal(sidebarHarness({ missing: 'SU5CT1g' }).counts().length, 0);
  assert.equal(sidebarHarness({ missing: 'RW52aWFkb3M' }).counts().length, 0);
});
test('invalid Inbox badge text is ignored rather than converted to zero', () => {
  for (const inbox of ['', '…', 'a carregar', '-1', '1.5', '2147483648'])
    assert.equal(sidebarHarness({ inbox }).counts().length, 0);
});
test('hash-based SAPO routes select exactly the Inbox link too', () => {
  assert.equal(sidebarHarness({ hash: true, inbox: '3' }).counts()[0].unread, 3);
});
test('Trash state messages cannot enter the native notification pipeline', () => {
  const h = sidebarHarness();
  const before = h.messages.length;
  for (const folder of ['TRASH', 'TGl4bw', 'Lixo', 'SENT', 'DRAFTS']) {
    h.send({ type: 'sapo_state', folder, unread: 1, unreadIds: ['mid:trashed'] });
    h.send({ type: 'sapo_count', folder, unread: 1 });
  }
  assert.equal(h.messages.length, before);
  h.send({ type: 'sapo_state', folder: 'SPAM', unread: 1, unreadIds: ['mid:newspam'] });
  assert.equal(h.messages.at(-1).folder, 'SPAM');
});

test('Rita zero and Leonor one stay independent when switching accounts', () => {
  const rita = sidebarHarness({ inbox: '0', trash: '161' });
  const leonor = sidebarHarness({ inbox: '1', trash: '7' });
  assert.equal(rita.counts().at(-1).unread, 0);
  assert.equal(leonor.counts().at(-1).unread, 1);
  delete leonor.badges.SU5CT1g; leonor.tick();
  assert.equal(leonor.counts().at(-1).unread, 0);
  assert.equal(rita.counts().at(-1).unread, 0);
  rita.badges.SU5CT1g = '2'; rita.tick();
  assert.equal(rita.counts().at(-1).unread, 2);
  assert.equal(leonor.counts().at(-1).unread, 0);
});

test('background account checks can publish their own Inbox total without claiming to be the displayed page', () => {
  const h = sidebarHarness({ background: true, inbox: '1', trash: '161' });
  assert.equal(h.counts()[0].unread, 1);
  assert.equal(h.counts()[0].source, 'sidebar_background');
});

test('one failed old read message cannot block new Inbox or Spam arrivals', async () => {
  const failures = new Set([9]);
  const h = await harness({ sourceErrorIds: failures });
  h.rows.SU5CT1g.push({ id: 9, flags: { read: true } }, { id: 10, flags: { read: false } });
  h.rows.U3BhbQ.push({ id: 11, flags: { read: false } });
  await h.timers[0]();
  assert.ok(h.posts.filter(p => p.type === 'sapo_state' && p.folder === 'INBOX').at(-1).unreadIds.includes('mid:10@example.com'));
  assert.ok(h.posts.filter(p => p.type === 'sapo_state' && p.folder === 'SPAM').at(-1).unreadIds.includes('mid:11@example.com'));
});
test('partial identity failure preserves resolved arrivals and marks the snapshot incomplete', async () => {
  const h = await harness({ sourceErrorIds: new Set([9]) });
  h.rows.SU5CT1g.push({ id: 9, flags: { read: false } }, { id: 10, flags: { read: false } });
  await h.timers[0]();
  const state = h.posts.filter(p => p.type === 'sapo_state' && p.folder === 'INBOX').at(-1);
  assert.equal(state.complete, false);
  assert.ok(state.unreadIds.includes('mid:10@example.com'));
  assert.ok(h.posts.some(p => p.type === 'sapo_state' && p.folder === 'SPAM'));
});
test('an unread message recovered after being seen read is journalled as known', async () => {
  const failures = new Set([9]);
  const h = await harness({ sourceErrorIds: failures });
  const row = { id: 9, flags: { read: true } };h.rows.SU5CT1g.push(row);
  await h.timers[0]();
  failures.delete(9);row.flags.read = false;
  await h.timers[0]();
  const state = h.posts.filter(p => p.type === 'sapo_state' && p.folder === 'INBOX').at(-1);
  assert.ok(state.knownIds.includes('mid:9@example.com'));
});
test('indexed records are read even when no sorted visible slice exists', async () => {
  const h = await harness({ indexOnly: true });
  assert.deepEqual(h.posts.filter(p => p.type === 'sapo_state').map(p => p.unread), [1, 1]);
});
test('optional compose adaptation failure cannot disable the notification monitor', async () => {
  const h = await harness({ composeUnavailable: true });
  assert.equal(h.posts.filter(p => p.type === 'sapo_state').length, 2);
});
test('the monitor retries while SAPO modules are still bootstrapping', async () => {
  const h = await harness({ bootstrapFailures: 2 });
  assert.equal(h.posts.filter(p => p.type === 'sapo_state').length, 2);
});
test('cycle completion names both folders and carries the current worker token', async () => {
  const h = await harness({ background: true, checkToken: 'worker-42' });
  await h.flush();
  assert.deepEqual(h.cycles.at(-1).checkedFolders, ['INBOX', 'SPAM']);
  assert.equal(h.cycles.at(-1).checkToken, 'worker-42');
});

test('Spam arrivals are published before a slow old Inbox source finishes', async () => {
  const deferred = new Map();
  const h = await harness({ deferredSources: deferred });
  let release;
  deferred.set(9, new Promise(resolve => { release = resolve; }));
  h.rows.SU5CT1g.push({ id: 9, flags: { read: true } }, { id: 10, flags: { read: false } });
  h.rows.U3BhbQ.push({ id: 11, flags: { read: false } });
  const cycleCount = h.cycles.length;
  const polling = h.timers[0]();
  const deadline = Date.now() + 1000;
  while (!h.posts.some(p => p.type === 'sapo_state' && p.folder === 'SPAM' && p.unreadIds.includes('mid:11@example.com'))) {
    if (Date.now() > deadline) { release(''); await polling; assert.fail('Spam was blocked by the old Inbox source'); }
    await new Promise(resolve => setImmediate(resolve));
  }
  assert.equal(h.cycles.length, cycleCount);
  release('From: sender@example.test\r\nMessage-ID: <read-old@example.test>\r\n\r\nold');
  await polling;
  assert.equal(h.cycles.length, cycleCount + 1);
});
test('old read-source seeding has a fixed budget per cycle', async () => {
  const h = await harness();const before = h.calls();
  for(let id=20;id<40;id++) h.rows.SU5CT1g.push({id,flags:{read:true}});
  await h.timers[0]();
  assert.equal(h.calls()-before,4);
});

test('a delayed native context never installs the worker page in foreground mode', async () => {
  const timers = [], injected = [];let attempts = 0;
  const document = { querySelectorAll: () => [], querySelector: () => null, addEventListener: () => {},
    createElement: () => ({ dataset: {} }), documentElement: { appendChild: script => injected.push(script) } };
  const browser = { runtime: { getURL: value => value, sendNativeMessage: async () => {
    attempts++;
    return attempts === 1 ? undefined : { background: true, checkToken: 'late-worker' };
  } } };
  runContent({
    window: { addEventListener: () => {} }, document, browser, location: { origin: 'https://mail.sapo.pt' },
    MutationObserver: class { observe() {} }, setInterval: () => {}, setTimeout: cb => timers.push(cb), clearTimeout: () => {}
  });
  await new Promise(resolve => setImmediate(resolve));
  assert.equal(injected.length, 0);
  assert.equal(timers.length, 1);
  timers.shift()();
  await new Promise(resolve => setImmediate(resolve));
  assert.equal(injected.length, 1);
  assert.equal(injected[0].dataset.centralBackground, '1');
  assert.equal(injected[0].dataset.centralCheckToken, 'late-worker');
});

/* SAPO v7 adapter. Uses the webmail's own authenticated service and models;
 * never reads, exports or changes login tokens, passwords or signatures. */
(() => {
  if (window.__centralEmailsBridge0918) return;
  window.__centralEmailsBridge0918 = true;
  const background = typeof document !== 'undefined' &&
    document.currentScript?.dataset?.centralBackground === '1';
  const checkToken = typeof document !== 'undefined' ? String(document.currentScript?.dataset?.centralCheckToken || '') : '';
  const folders = { SU5CT1g: 'INBOX', U3BhbQ: 'SPAM' };
  const storeKey = 'centralEmails.messageIdentity.v0911';
  let cache;
  try { cache = JSON.parse(sessionStorage.getItem(storeKey) || '{}'); } catch (_) { cache = {}; }
  const save = () => { try { sessionStorage.setItem(storeKey, JSON.stringify(cache)); } catch (_) { /* Keep in-memory identities. */ } };
  const readRowsKey = 'centralEmails.readRows.v0918';
  let readRows;
  try { readRows = new Set(JSON.parse(sessionStorage.getItem(readRowsKey) || '[]')); } catch (_) { readRows = new Set(); }
  const rowKey = (folder, row) => `${folder}:${row.id}:${row.date?.raw || ''}:${row.size || ''}`;
  const saveReadRows = () => { try { sessionStorage.setItem(readRowsKey, JSON.stringify([...readRows])); } catch (_) { } };
  let running = false;
  let pending = false;
  let controller;
  let sourceEndpoint;
  let countService;
  let countEndpoint;
  let counting = false;
  const countRevisions = Object.create(null);
  function publishCounts(response, expectedRevision = null, observedAt = Date.now()) {
    // Counts come from the server's folder totals, never a partial viewport
    // or a message-source lookup. Missing/error responses are not zero mail.
    if (response?.success !== true) return;
    const counts = response.results?.['imp:poll'];
    if (!counts || typeof counts !== 'object') return;
    for (const [folder, label] of Object.entries(folders)) {
      if (!Object.prototype.hasOwnProperty.call(counts, folder)) continue;
      if (expectedRevision && expectedRevision[folder] !== (countRevisions[folder] || 0)) continue;
      const raw = counts[folder];
      if (typeof raw !== 'number' && !(typeof raw === 'string' && /^\d+$/.test(raw))) continue;
      const unread = Number(raw);
      if (!Number.isSafeInteger(unread) || unread < 0 || unread > 2147483647) continue;
      countRevisions[folder] = (countRevisions[folder] || 0) + 1;
      window.postMessage({ channel: 'central-emails-0911', type: 'sapo_count',
        folder: label, unread, observedAt }, location.origin);
    }
  }
  async function refreshCounts() {
    // Request folder totals without applying them to SAPO's visible model.
    // A dedicated request key avoids coalescing with pending user actions.
    if (counting || !countService?.oldPost || !countEndpoint) return;
    counting = true;
    try {
      for (const folder of Object.keys(folders)) {
        try {
          const observedAt = Date.now();
          const expected = Object.fromEntries(Object.keys(folders).map(id => [id, countRevisions[id] || 0]));
          const response = await countService.oldPost(`${countEndpoint}/poll`,
            { poll: JSON.stringify(folder) }, `central_emails_count_${folder}`);
          // A read/delete response received while this request was in flight
          // is newer than its snapshot; do not bring back the old badge.
          publishCounts(response, expected, observedAt);
        } catch (_) { /* Keep last confirmed count. */ }
      }
    } finally { counting = false; }
  }
  async function identitySource(folder, row) {
    if (!sourceEndpoint || typeof fetch !== 'function') return controller.fetchMessageSource(folder, row.id);
    const url = new URL(sourceEndpoint, location.href);
    url.search = new URLSearchParams({ actionID: 'view_source', id: '0', buid: row.id, mailbox: folder }).toString();
    const abort = new AbortController();
    const timeout = setTimeout(() => abort.abort(), 20000);
    try {
      const response = await fetch(url, { credentials: 'same-origin', cache: 'no-store', signal: abort.signal });
      if (!response.ok) throw new Error('Cannot read message identity');
      if (!response.body?.getReader) return await response.text();
      const reader = response.body.getReader();
      const decoder = new TextDecoder();
      let text = '';
      try {
        for (;;) {
          const { done, value } = await reader.read();
          if (done) return text + decoder.decode();
          text += decoder.decode(value, { stream: true });
          const end = text.search(/\r?\n\r?\n/);
          if (end >= 0 && /^Message-ID\s*:/im.test(text.slice(0, end))) {
            // Only the RFC headers are needed. Cancel before downloading any
            // large base64 attachments or the remainder of the message body.
            return text.slice(0, end) + '\r\n\r\n';
          }
        }
      } finally { await reader.cancel(); }
    } finally { clearTimeout(timeout); }
  }
  const moved = new Set();
  async function identity(folder, row) {
    const key = rowKey(folder, row);
    if (cache[key]) return cache[key];
    const source = await identitySource(folder, row);
    if (typeof source !== 'string') return null;
    const headers = source.split(/\r?\n\r?\n/, 1)[0].replace(/\r?\n[ \t]+/g, ' ');
    const id = headers.match(/^Message-ID\s*:\s*<?([^\r\n>]+)>?\s*$/im)?.[1]?.trim();
    // Hash the immutable RFC source for messages without Message-ID, never
    // a folder-local UID or visible row text. Status headers can change on read.
    if (!/^From\s*:/im.test(headers)) return null;
    const immutable = source.replace(/^(?:Status|X-Status|X-Keywords):[^\r\n]*(?:\r?\n[ \t]+[^\r\n]*)*\r?\n/gim, '');
    const digest = id ? null : await crypto.subtle.digest('SHA-256', new TextEncoder().encode(immutable));
    cache[key] = id ? `mid:${id}` : 'mid:sha256:' + Array.from(new Uint8Array(digest), b => b.toString(16).padStart(2, '0')).join('');
    save();
    return cache[key];
  }
  async function poll() {
    if (running) { pending = true; return; }
    if (!controller) return;
    running = true;
    const checkedFolders = [];
    const readSeeds = [];
    try {
      for (const [folder, label] of Object.entries(folders)) {
        try {
          if (background) {
            if (!await controller.fetchMessagesBackground(folder, 'central_emails_monitor')) continue;
          } else if (!controller.mailboxes.viewport.exists(folder)) continue;
          const viewport = controller.mailboxes.viewport.get(folder);
          if (viewport.error) continue;
          // Background cache updates can contain indexed records outside the
          // visible sorted slice. Never mistake an unrendered slice for empty mail.
          const unique = new Map();
          for (const row of [...Object.values(viewport.index || {}), ...Array.from(viewport.items || [])]) {
            if (row?.id != null && typeof row.flags?.read === 'boolean') unique.set(String(row.id), row);
          }
          const rows = [...unique.values()];
          if (viewport.count > 0 && rows.length === 0) continue;
          const unreadRows = rows.filter(row => !row.flags.read);
          const alreadyRead = rows.filter(row => row.flags.read);
          for (const row of alreadyRead) readRows.add(rowKey(folder, row));
          saveReadRows();
          const unread = [], knownRead = [];
          let unresolved = false;
          const publish = complete => window.postMessage({ channel: 'central-emails-0911', type: 'sapo_state',
            folder: label, unread: unreadRows.length, unreadIds: [...new Set(unread)],
            knownIds: [...new Set([...moved, ...knownRead])], suppress: false, complete }, location.origin);
          if (unreadRows.length === 0) publish(true);
          for (let i = 0; i < unreadRows.length; i += 4) {
            await Promise.all(unreadRows.slice(i, i + 4).map(async row => {
              try {
                const id = await identity(folder, row);
                if (!id) { unresolved = true; return; }
                unread.push(id);
                if (readRows.has(rowKey(folder, row))) knownRead.push(id);
              } catch (_) { unresolved = true; }
            }));
            // Valid new arrivals must not wait behind old/read message lookups.
            if (unread.length > 0) publish(!unresolved && i + 4 >= unreadRows.length);
          }
          if (!unresolved) checkedFolders.push(label);
          // Seed cached read identities and at most one new read batch per cycle.
          // A single unavailable read message cannot block either folder's alerts.
          const cachedRead = alreadyRead.filter(row => cache[rowKey(folder, row)]);
          const uncachedRead = alreadyRead.filter(row => !cache[rowKey(folder, row)]).slice(0, 4);
          readSeeds.push(async () => {
            await Promise.all([...cachedRead, ...uncachedRead].map(async row => {
              try { const id = await identity(folder, row); if (id) knownRead.push(id); } catch (_) { }
            }));
            if (knownRead.length) window.postMessage({ channel: 'central-emails-0911', type: 'sapo_known',
              knownIds: [...new Set(knownRead)] }, location.origin);
          });
        } catch (_) { /* A failed folder must not abort the other folder. */ }
      }
      // Both folders publish new arrivals before any slow old-read seeding.
      await Promise.all(readSeeds.map(seed => seed()));
    } finally {
      running = false;
      window.postMessage({ channel: 'central-emails-0911', type: 'sapo_cycle',
        checkToken, checkedFolders }, location.origin);
      if (pending) { pending = false; setTimeout(poll, 1000); }
    }
  }
  let installed = false;
  function install(require) {
    if (installed) return true;
    const candidate = require(3045)?.A;
    const events = require(6535)?.A;
    if (!candidate?.fetchMessageSource || !candidate?.fetchMessagesBackground || !candidate?.mailboxes?.viewport?.get || !events?.on) return false;
    // Optional compose adaptation must never disable the mail monitor.
    try {
    const RecipientCollection = require(8157)?.A;
    if (RecipientCollection?.prototype?.getRecipients) {
      const proto = RecipientCollection.prototype;
      const originalRecipients = proto.getRecipients;
      proto.getRecipients = function () {
        for (const item of this.items) {
          if (item.email && !String(item.recipient || '').includes('@')) {
            const name = String(item.name || '').replace(/(["\\])/g, '\\$1');
            item.recipient = name ? `"${name}" <${item.email}>` : item.email;
          }
        }
        return originalRecipients.call(this);
      };
    }
    } catch (_) { /* Unknown compose API: continue monitoring. */ }
    controller = candidate;
    countService = require(1029)?.A;
    countEndpoint = require(3023)?.A?.client?.endpoints?.imp_services;
    const mailboxes = controller.mailboxes;
    if (typeof mailboxes.handleResponse === 'function') {
      const originalResponse = mailboxes.handleResponse;
      mailboxes.handleResponse = function (...args) {
        const result = originalResponse.apply(this, args);
        // Observe successful server replies after SAPO processes them. This
        // wrapper never changes flags, viewports, selection, route or draft.
        try { publishCounts(args[0]); } catch (_) { /* Never interrupt SAPO. */ }
        return result;
      };
    }
    sourceEndpoint = require(3023)?.A?.client?.endpoints?.imp_view;
    for (const name of ['moveMessages', 'trashMessages', 'markSpam', 'markNotSpam']) {
      const original = controller[name];
      if (typeof original !== 'function') continue;
      controller[name] = async function (...args) {
        const ids = name === 'moveMessages' ? args[2] : args[1];
        // Resolve identities BEFORE SAPO removes the source-folder UID.
        const rows = controller.mailboxes.viewport.get(args[0]);
        await Promise.all((ids || []).map(async uid => {
          const row = rows.get(uid);
          if (!row?.id) return;
          try {
            const id = await identity(args[0], row);
            if (id) moved.add(id);
          } catch (_) { /* Monitoring errors must never cancel a user move. */ }
        }));
        // Tell the native journal before starting the move, including moves
        // into a folder whose first snapshot has not been read yet.
        window.postMessage({ channel: 'central-emails-0911', type: 'sapo_known',
          knownIds: [...moved] }, location.origin);
        const result = await original.apply(this, args);
        setTimeout(poll, 500);
        return result;
      };
    }
    events.on([['PUSH_NOTIFICATIONS_MESSAGE', event => {
      if (folders[event.folder]) poll();
    }]]);
    if (!background) {
      events.on([['VIEWPORT_UPDATED', event => { if (folders[event.folder_id]) poll(); }]]);
    }
    installed = true;
    refreshCounts();
    poll();
    setInterval(async () => { await Promise.all([refreshCounts(), poll()]); }, 30000);
    return true;
  }
  let loader;
  let attempts = 0;
  function start() {
    if (installed || attempts++ >= 45) return;
    try {
      if (loader) { if (install(loader)) return; }
      else {
        const chunks = window.webpackChunksapo_mail_v7;
        if (chunks?.push) chunks.push([[`central-emails-${Date.now()}`], {}, require => {
          loader = require;
          try { install(require); } catch (_) { /* Retry during application bootstrap. */ }
        }]);
      }
    } catch (_) { /* The SPA may still be loading its modules. */ }
    if (!installed) setTimeout(start, 1000);
  }
  start();
})();

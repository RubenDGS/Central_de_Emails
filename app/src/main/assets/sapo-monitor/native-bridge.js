/* Native messaging transport. No credentials or email bodies are handled here. */
(() => {
  let port = null;
  let sequence = 0;
  const pending = new Map();
  function failPort(target, reason) {
    if (port === target) port = null;
    for (const [id, request] of pending) {
      if (request.port !== target) continue;
      clearTimeout(request.timer);
      pending.delete(id);
      request.reject(new Error(reason));
    }
  }
  function connectedPort() {
    if (port) return port;
    const created = browser.runtime.connectNative('sapoMonitor');
    port = created;
    created.onMessage.addListener(reply => {
      if (typeof reply?.replyTo !== 'string') return;
      const request = pending.get(reply.replyTo);
      if (!request || request.port !== created) return;
      clearTimeout(request.timer);
      pending.delete(reply.replyTo);
      if (reply.error) request.reject(new Error('SAPO native request failed'));
      else request.resolve(reply.payload);
    });
    created.onDisconnect.addListener(() => failPort(created, 'SAPO native port disconnected'));
    return created;
  }
  function legacyRequest(payload, timeout) {
    // Compatibility only; a non-resolving one-off promise must be bounded too.
    return new Promise((resolve, reject) => {
      const timer = setTimeout(() => reject(new Error('SAPO native reply timed out')), timeout);
      try {
        Promise.resolve(browser.runtime.sendNativeMessage('sapoMonitor', payload)).then(
          value => { clearTimeout(timer); resolve(value); },
          error => { clearTimeout(timer); reject(error); });
      } catch (error) { clearTimeout(timer); reject(error); }
    });
  }
  function request(payload, timeout = 5000) {
    if (typeof browser.runtime.connectNative !== 'function') return legacyRequest(payload, timeout);
    if (pending.size >= 128) return Promise.reject(new Error('SAPO native queue is full'));
    return new Promise((resolve, reject) => {
      let target;
      try { target = connectedPort(); } catch (error) { reject(error); return; }
      const id = `${Date.now()}-${++sequence}`;
      const timer = setTimeout(() => {
        failPort(target, 'SAPO native reply timed out');
        try { target.disconnect(); } catch (_) { }
      }, timeout);
      pending.set(id, { resolve, reject, timer, port: target });
      try { target.postMessage({ requestId: id, payload }); }
      catch (error) { failPort(target, 'SAPO native port failed'); try { target.disconnect(); } catch (_) { } }
    });
  }
  globalThis.centralSapoNative = Object.freeze({ request, send: payload => request(payload) });
})();

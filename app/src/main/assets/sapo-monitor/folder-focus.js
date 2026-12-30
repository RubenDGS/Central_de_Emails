/* Only the SAPO folder picker: keep the keyboard closed until explicit search. */
(() => {
  const managed = new Map();
  let keyboardFocusUntil = 0;
  const norm = value => String(value || '').replace(/\s+/g, ' ').trim().toLowerCase();
  function folderDialog(input) {
    if (!input?.matches?.('input[type="search"], input[placeholder*="pesquisar" i]')) return null;
    for (let node = input.parentElement, depth = 0; node && node !== document.body && depth < 10;
        node = node.parentElement, depth++) {
      if (node.hidden || node.getAttribute?.('aria-hidden') === 'true' || node.style?.display === 'none') return null;
      const text = norm(node.innerText || node.textContent);
      if (/^(?:[×x]\s*)?sele(?:c|cc)ionar pasta/.test(text)) return node;
    }
    return null;
  }
  function sync() {
    for (const [input, state] of managed) {
      if (!input.isConnected || folderDialog(input) !== state.dialog || !state.dialog.getClientRects().length) {
        input.readOnly = state.readOnly;
        managed.delete(input);
      }
    }
    for (const input of document.querySelectorAll('input[type="search"], input[placeholder*="pesquisar" i]')) {
      const dialog = folderDialog(input);
      if (!dialog || !dialog.getClientRects().length) continue;
      let state = managed.get(input);
      if (!state) { state = { dialog, readOnly: input.readOnly, manual: false }; managed.set(input, state); }
      if (!state.manual) {
        input.readOnly = true;
        if (document.activeElement === input) input.blur();
      }
    }
  }
  function requestSearch(event) {
    const input = event.target;
    const dialog = folderDialog(input);
    if (!dialog) return;
    let state = managed.get(input);
    if (!state) { state = { dialog, readOnly: input.readOnly, manual: false }; managed.set(input, state); }
    state.manual = true;
    input.readOnly = state.readOnly;
  }
  document.addEventListener('pointerdown', requestSearch, true);
  document.addEventListener('click', event => {
    if (event.isTrusted && folderDialog(event.target)) {
      requestSearch(event);
      if (document.activeElement !== event.target) event.target.focus({ preventScroll: true });
    }
  }, true);
  document.addEventListener('keydown', event => {
    if (event.key === 'Tab') keyboardFocusUntil = Date.now() + 1000;
    if (event.key === 'Enter' || event.key === ' ') requestSearch(event);
  }, true);
  document.addEventListener('focusin', event => {
    if (!folderDialog(event.target)) return;
    if (Date.now() < keyboardFocusUntil) { keyboardFocusUntil = 0;requestSearch(event); }
    sync();
  }, true);
  new MutationObserver(sync).observe(document.documentElement,
    { childList: true, subtree: true, attributes: true, attributeFilter: ['class', 'style', 'hidden', 'aria-hidden'] });
  sync();
})();

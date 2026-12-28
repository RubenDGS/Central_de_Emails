(() => {
  const norm = v => String(v || '').replace(/\s+/g, ' ').trim().toLowerCase();
  let monitorBackground;
  let lastSidebarCount;
  let lastSidebarAt = 0;
  window.addEventListener('message', event => {
    const data = event.data;
    if (event.source !== window || event.origin !== location.origin ||
        data?.channel !== 'central-emails-0911') return;
    if (!['sapo_state', 'sapo_known', 'sapo_count', 'sapo_cycle'].includes(data.type)) return;
    if (!['sapo_known', 'sapo_cycle'].includes(data.type) && !['INBOX', 'SPAM'].includes(data.folder)) return;
    if (data.type === 'sapo_count' && (!Number.isInteger(data.unread) || data.unread < 0 || data.unread > 2147483647)) return;
    if (data.type === 'sapo_count' && (!Number.isSafeInteger(data.observedAt) || data.observedAt < 0)) return;
    const clean = {
      type: data.type, folder: data.folder,
      complete: data.complete !== false,
      checkToken: typeof data.checkToken === 'string' ? data.checkToken : '',
      checkedFolders: (Array.isArray(data.checkedFolders) ? data.checkedFolders : []).filter(folder => ['INBOX', 'SPAM'].includes(folder)),
      unread: Math.max(0, Number(data.unread) || 0),
      observedAt: data.observedAt,
      unreadIds: (Array.isArray(data.unreadIds) ? data.unreadIds : []).filter(id => typeof id === 'string' && id.startsWith('mid:')),
      knownIds: (Array.isArray(data.knownIds) ? data.knownIds : []).filter(id => typeof id === 'string' && id.startsWith('mid:')),
      suppress: Boolean(data.suppress)
    };
    browser.runtime.sendNativeMessage('sapoMonitor', clean).catch(() => {});
  });
  function syncInboxFromSidebar() {
    if (typeof monitorBackground !== 'boolean') return;
    // Independent of the page's module loader and message identities. Read only
    // the real Inbox link, never the active folder, Trash badge or account total.
    const mainIds = new Set(['SU5CT1g', 'RW52aWFkb3M', 'TGl4bw', 'UmFzY3VuaG9z', 'U3BhbQ']);
    const found = new Map();
    for (const link of document.querySelectorAll('#sidebarMenu nav .folder > a[href]')) {
      let url;
      try { url = new URL(link.getAttribute('href'), location.href); } catch (_) { continue; }
      if (url.origin !== location.origin || !link.querySelector('.menu-title')) continue;
      const route = url.hash.startsWith('#/') ? url.hash.slice(1).split('?')[0] : url.pathname;
      const id = route.match(/(?:^|\/)messages\/([^/]+)\/?$/)?.[1];
      if (mainIds.has(id)) found.set(id, link);
    }
    // Incomplete/login/loading markup is unknown, not an empty Inbox.
    if (found.size !== mainIds.size) return;
    const badge = found.get('SU5CT1g').querySelector(':scope > .counter');
    const text = badge?.textContent?.trim();
    if (badge && !/^\d+$/.test(text || '')) return;
    const unread = badge ? Number(text) : 0;
    if (!Number.isSafeInteger(unread) || unread < 0 || unread > 2147483647) return;
    if (unread === lastSidebarCount && Date.now() - lastSidebarAt < 10000) return;
    lastSidebarCount = unread;
    lastSidebarAt = Date.now();
    browser.runtime.sendNativeMessage('sapoMonitor', { type: 'sapo_count', folder: 'INBOX', source: monitorBackground ? 'sidebar_background' : 'sidebar',
      unread, observedAt: lastSidebarAt }).catch(() => { lastSidebarAt = 0; });
  }
  function injectBridge(background, checkToken) {
    const bridge = document.createElement('script');
    bridge.src = browser.runtime.getURL('page-bridge.js');
    bridge.dataset.centralBackground = background ? '1' : '0';
    bridge.dataset.centralCheckToken = typeof checkToken === 'string' ? checkToken : '';
    bridge.onload = () => bridge.remove();
    document.documentElement.appendChild(bridge);
  }
  function connectMonitor(attempt = 0) {
    browser.runtime.sendNativeMessage('sapoMonitor', { type: 'sapo_context' })
      .then(context => {
        if (typeof context?.background !== 'boolean') throw new Error('SAPO native context is not ready');
        monitorBackground = context?.background === true;
        syncInboxFromSidebar();
        injectBridge(monitorBackground, context?.checkToken);
      })
      .catch(() => {
        // Slow Gecko/extension startup must not permanently misclassify the
        // worker page as a browsing tab. Wait for an explicit native role.
        if (attempt < 60) setTimeout(() => connectMonitor(attempt + 1), attempt < 5 ? 500 : 1000);
      });
  }
  connectMonitor();

  function findContactsDialog() {
    const candidates =
      Array.from(
        document.querySelectorAll(
          '[role="dialog"], .modal, .dialog, [class*="popup" i], body > div'
        )
      );

    return candidates.find(el => {
      const text =
        norm(el.textContent);

      return (
        text.includes("contactos") &&
        text.includes("grupos") &&
        el.querySelector('input[placeholder*="pesquisar" i], input[type="search"]')
      );
    }) || null;
  }

  function contactRows(dialog) {
    if (!dialog) return [];

    const checkboxes =
      Array.from(
        dialog.querySelectorAll(
          'input[type="checkbox"]'
        )
      );

    const rows = [];

    for (const checkbox of checkboxes) {
      let node =
        checkbox.parentElement;

      for (
        let i = 0;
        i < 6 && node;
        i++, node = node.parentElement
      ) {
        const text =
          norm(node.textContent);

        if (
          text.length >= 2 &&
          text.length <= 500 &&
          (
            text.includes("@") ||
            node.querySelector?.('input[type="checkbox"]')
          )
        ) {
          rows.push(node);
          break;
        }
      }
    }

    return Array.from(
      new Set(rows)
    );
  }

  function installContactSearchFix() {
    const dialog =
      findContactsDialog();

    if (!dialog) return;

    const input =
      dialog.querySelector(
        'input[placeholder*="pesquisar" i], input[type="search"]'
      );

    if (
      !input ||
      input.dataset.centralEmailsSearchFixed === "1"
    ) {
      return;
    }

    input.dataset.centralEmailsSearchFixed =
      "1";

    const rows =
      contactRows(dialog);

    const filter = () => {
      const query =
        norm(input.value);

      for (const row of rows) {
        if (!query) {
          row.style.removeProperty(
            "display"
          );
          continue;
        }

        const haystack =
          norm(row.textContent);

        row.style.display =
          haystack.includes(query)
            ? ""
            : "none";
      }
    };

    input.addEventListener(
      "input",
      filter
    );

    input.addEventListener(
      "keydown",
      event => {
        if (
          event.key === "Enter"
        ) {
          event.preventDefault();
          event.stopPropagation();
          filter();
        }
      },
      true
    );

    const searchButton =
      input.parentElement
        ?.querySelector(
          'button, [role="button"], input[type="submit"]'
        ) ||
      input.parentElement
        ?.nextElementSibling;

    if (searchButton) {
      searchButton.addEventListener(
        "click",
        event => {
          event.preventDefault();
          event.stopPropagation();
          filter();
        },
        true
      );
    }
  }

  // Destinatários SAPO: confirmar endereços escritos manualmente.
  // Não substituímos o editor SAPO: usamos os eventos nativos para que
  // a aplicação Web crie os seus próprios chips/destinatários.
  const emailPattern = /^[^\s@,;<>]+@[^\s@,;<>]+\.[^\s@,;<>]+$/;
  function recipientInput(input) {
    if (!input || !input.matches?.('input, [contenteditable="true"]')) return false;
    const parent = input.closest?.('[class*="recipient" i], [class*="address" i], [class*="destinat" i], [class*="to-field" i], [class*="cc-field" i], [class*="bcc-field" i]');
    const hint = norm([
      input.getAttribute('placeholder'),
      input.getAttribute('aria-label'),
      input.getAttribute('name'),
      parent?.getAttribute('class'),
      parent?.getAttribute('aria-label')
    ].join(' '));
    if (input.matches('.contact-boxes input')) return true;
    return /destinat|recipient|endereço|email|e-mail|\bpara\b|\bto\b|\bcc\b|\bbcc\b|\bcco\b/.test(hint);
  }
  function commitRecipient(input) {
    if (!recipientInput(input)) return;
    const value = (input.value ?? input.textContent ?? '').trim();
    if (!emailPattern.test(value)) return;
    // O editor SAPO é responsável por validar e criar o destinatário.
    input.dispatchEvent(new KeyboardEvent('keydown', {
      key: 'Enter', code: 'Enter', keyCode: 13, which: 13, bubbles: true
    }));
    input.dispatchEvent(new KeyboardEvent('keyup', {
      key: 'Enter', code: 'Enter', keyCode: 13, which: 13, bubbles: true
    }));
  }
  document.addEventListener('focusout', event => {
    commitRecipient(event.target);
  }, true);
  document.addEventListener('keydown', event => {
    if (!recipientInput(event.target)) return;
    if (event.key === 'Tab') commitRecipient(event.target);
  }, true);

  // Em modo de composição, evitar que o teclado tape o fim do texto.
  // Aplicado apenas à área editável e sem alterar o layout das pastas.
  function improveComposerScroll() {
    const editors = document.querySelectorAll(
      '#compose-editor, .editor-container [contenteditable="true"], .editor-container textarea, .editor-container iframe'
    );
    for (const editor of editors) {
      if (editor.dataset.centralScrollReady) continue;
      editor.dataset.centralScrollReady = "1";
      editor.style.setProperty("overflow-y", "auto", "important");
      editor.style.setProperty("min-height", "160px");
      editor.style.setProperty("max-height", "60vh");
      editor.style.setProperty("-webkit-overflow-scrolling", "touch");
      if (editor.tagName === "IFRAME") {
        const fixFrame = () => {
          try {
            const doc = editor.contentDocument;
            if (!doc?.body) return;
            doc.documentElement.style.overflowY = "auto";
            doc.body.style.overflowY = "auto";
            doc.body.style.minHeight = "100%";
          } catch (_) { /* Cross-origin frames retain their own scrolling. */ }
        };
        editor.addEventListener("load", fixFrame);
        fixFrame();
      }
      editor.style.setProperty("overscroll-behavior", "contain");
      editor.addEventListener("focus", () => {
        setTimeout(() => editor.scrollIntoView({block:"nearest"}), 180);
      });
    }
  }

  function choose(title, options, action) {
    document.getElementById('central-email-choice')?.remove();
    const dialog = document.createElement('dialog');
    dialog.id = 'central-email-choice';
    dialog.style.cssText = 'max-width:90vw;border:0;border-radius:12px;padding:20px;z-index:2147483647';
    const heading = document.createElement('h3'); heading.textContent = title; dialog.appendChild(heading);
    for (const [label, value] of options) {
      const button = document.createElement('button'); button.type = 'button'; button.textContent = label;
      button.style.cssText = 'display:block;width:100%;padding:12px;margin:6px 0';
      button.onclick = () => { dialog.close(); dialog.remove(); action(value); };
      dialog.appendChild(button);
    }
    const cancel = document.createElement('button'); cancel.textContent = 'Cancelar'; cancel.type = 'button';
    cancel.onclick = () => { dialog.close(); dialog.remove(); }; dialog.appendChild(cancel);
    document.body.appendChild(dialog); dialog.showModal();
  }
  function improveComposerControls() {
    const priority = document.querySelector('select#priority');
    if (priority && !priority.dataset.centralPriority) {
      priority.dataset.centralPriority = '1';
      // Keep SAPO's bound select in the model; use an HTML picker because
      // native select popups are not reliably implemented by Gecko embedding.
      const picker = document.createElement('button'); picker.type = 'button';
      picker.id = 'central-priority';
      picker.style.cssText = 'padding:10px 14px;min-height:44px;border:1px solid #aaa;border-radius:6px;background:white;color:#222';
      const update = () => { picker.textContent = priority.selectedOptions[0]?.textContent || 'Normal'; };
      update(); priority.addEventListener('change', update);
      picker.onclick = event => {
        event.preventDefault(); event.stopPropagation();
        choose('Prioridade', Array.from(priority.options).map(o => [o.textContent, o.value]), value => {
          priority.value = value;
          priority.dispatchEvent(new Event('change', { bubbles: true }));
          update();
        });
      };
      priority.style.display = 'none'; priority.after(picker);
      const label = document.querySelector('label[for="priority"]');
      if (label) label.htmlFor = picker.id;
    }
    for (const chip of document.querySelectorAll('.contact-boxes .recipient')) {
      if (chip.querySelector('.central-transfer')) continue;
      const button = document.createElement('button'); button.type = 'button'; button.className = 'central-transfer';
      button.textContent = ' ↔ '; button.title = 'Mover destinatário'; button.setAttribute('aria-label', 'Mover destinatário');
      button.style.cssText = 'padding:4px 8px;border:0;background:transparent;color:inherit;touch-action:manipulation';
      button.onclick = event => {
        event.stopPropagation(); event.preventDefault();
        choose('Mover destinatário para', [['Para', 'to'], ['Cc', 'cc'], ['Bcc', 'bcc']], target => {
          const label = document.querySelector(`.compose-details label[for="${target}"]`);
          const destination = label?.closest('.control-group');
          const source = chip.closest('.control-group');
          if (!destination || destination === source) return;
          // Use SAPO's actual drag handlers: they update the recipient model,
          // rather than just moving a visible DOM node or copying chip text.
          const transfer = new DataTransfer();
          chip.dispatchEvent(new DragEvent('dragstart', { bubbles: true, dataTransfer: transfer }));
          destination.dispatchEvent(new DragEvent('drop', { bubbles: true, cancelable: true, dataTransfer: transfer }));
          chip.dispatchEvent(new DragEvent('dragend', { bubbles: true, dataTransfer: transfer }));
          // Both fields exist in SAPO; v-show may have hidden Cc/Bcc.
          destination.style.display = '';
        });
      };
      chip.appendChild(button);
    }
  }

  syncInboxFromSidebar();
  installContactSearchFix();
  improveComposerScroll();
  improveComposerControls();

  const observer =
    new MutationObserver(() => {
      clearTimeout(
        window.__centralEmailsContactsTimer
      );

      window.__centralEmailsContactsTimer =
        setTimeout(
          () => { syncInboxFromSidebar(); installContactSearchFix(); improveComposerScroll(); improveComposerControls(); },
          250
        );
    });

  observer.observe(
    document.documentElement,
    {
      childList: true,
      subtree: true,
      characterData: true,
      attributes: true,
      attributeFilter: [
        "class",
        "id",
        "aria-label",
        "title",
        "data-status",
        "data-state"
      ]
    }
  );

  setInterval(() => { syncInboxFromSidebar(); installContactSearchFix(); improveComposerScroll(); improveComposerControls(); }, 1500);
})();

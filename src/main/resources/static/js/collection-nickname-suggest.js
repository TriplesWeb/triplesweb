// Lucian UX/UI Prompt #429 · MIT License (c) 2026 Seokwoooo · https://lucianlabs.dev/uxui-prompt/#429
(() => {
  const form = document.querySelector('.collection-nickname-form');
  if (!form) return;

  const input = form.elements.nickname;
  const combo = form.querySelector('.cns');
  const dropdown = form.querySelector('.cns-dd');
  const menu = document.getElementById('collection-nickname-suggest');
  const pill = form.querySelector('.cns-pill');
  const message = form.querySelector('.cns-message');
  const live = form.querySelector('.cns-live');
  const clear = form.querySelector('.cns-clear');
  const results = document.getElementById('collection-results');
  const status = document.getElementById('collection-search-status');
  const MIN_QUERY = 3;
  const DEBOUNCE_MS = 275;

  let timer;
  let suggestions;
  let search;
  let active = -1;
  let dismissed = true;
  let composing = false;

  function setActive(index) {
    if (active >= 0) menu.children[active].setAttribute('aria-selected', 'false');
    active = index;
    pill.style.setProperty('--cns-active', Math.max(0, index));
    pill.hidden = index < 0;
    if (index < 0) {
      input.removeAttribute('aria-activedescendant');
      return;
    }
    const option = menu.children[index];
    option.setAttribute('aria-selected', 'true');
    input.setAttribute('aria-activedescendant', option.id);
    option.scrollIntoView({ block: 'nearest' });
  }

  function dismiss() {
    dismissed = true;
    suggestions?.abort();
    setActive(-1);
    dropdown.hidden = true;
    input.setAttribute('aria-expanded', 'false');
    live.textContent = '';
  }

  function showSuggestions(items, query, feedback) {
    setActive(-1);
    const needle = query.toLowerCase();
    menu.replaceChildren(...items.map((name, index) => {
      const option = document.createElement('div');
      option.className = 'collection-nickname-option';
      option.id = 'collection-nickname-option-' + index;
      option.setAttribute('role', 'option');
      option.setAttribute('aria-selected', 'false');
      option.style.setProperty('--cns-index', index);

      const icon = document.createElement('span');
      icon.className = 'cns-avatar';
      icon.setAttribute('aria-hidden', 'true');
      icon.textContent = Array.from(name)[0].toUpperCase();

      const label = document.createElement('span');
      label.className = 'cns-name';
      const match = name.toLowerCase().indexOf(needle);
      if (match < 0) {
        label.textContent = name;
      } else {
        const mark = document.createElement('mark');
        mark.textContent = name.slice(match, match + query.length);
        label.append(name.slice(0, match), mark, name.slice(match + query.length));
      }
      const enter = document.createElement('span');
      enter.className = 'cns-enter';
      enter.setAttribute('aria-hidden', 'true');
      enter.textContent = '↵';
      option.dataset.nickname = name;
      option.append(icon, label, enter);
      return option;
    }));
    message.textContent = feedback;
    dropdown.hidden = false;
    input.setAttribute('aria-expanded', 'true');
    live.textContent = feedback || ('연관 닉네임 ' + items.length + '개');
  }

  async function suggest(query, step = 0) {
    suggestions?.abort();
    const request = new AbortController();
    suggestions = request;
    showSuggestions([], query, '연관 닉네임을 찾는 중…');
    try {
      const response = await fetch(form.action + '/suggest?q=' + encodeURIComponent(query), {
        headers: { Accept: 'application/json' },
        signal: request.signal
      });
      if (!response.ok) throw new Error('Suggestion request failed');
      const { items } = await response.json();
      if (request.signal.aborted) return;
      const names = items.filter((name) => typeof name === 'string' && name.trim()).slice(0, 8);
      showSuggestions(names, query, names.length ? '' : '일치하는 연관 닉네임이 없습니다.');
      if (step && names.length) setActive(step > 0 ? 0 : names.length - 1);
    } catch {
      if (!request.signal.aborted) showSuggestions([], query, '연관 닉네임을 불러오지 못했습니다.');
    }
  }

  function stopSearch() {
    search?.abort();
    results.removeAttribute('aria-busy');
    status.removeAttribute('data-announcement');
    status.textContent = '';
  }

  async function searchCollection(query, explicit = false) {
    const url = new URL(form.action);
    if (query) url.searchParams.set('nickname', query);

    stopSearch();
    const request = new AbortController();
    search = request;
    results.setAttribute('aria-busy', 'true');
    status.textContent = '보유 오브젝트를 검색하는 중…';
    try {
      const response = await fetch(url, { signal: request.signal });
      if (!response.ok) throw new Error('Collection request failed');
      const page = new DOMParser().parseFromString(await response.text(), 'text/html');
      if (request.signal.aborted) return;
      const next = page.getElementById(results.id);
      if (!next) throw new Error('Collection results missing');
      const notice = next.querySelector('.gv-notice');
      const hideMissing = !explicit && notice?.hasAttribute('data-nickname-not-found');
      if (explicit || !notice) {
        history.replaceState(history.state, '', url);
        document.title = page.title;
      }
      notice?.removeAttribute('role');
      if (hideMissing) results.replaceChildren();
      else results.replaceChildren(...next.childNodes);
      document.dispatchEvent(new Event('collection:results'));
      status.setAttribute('data-announcement', '');
      status.textContent = hideMissing ? '' : (notice?.textContent || (query ? '검색 결과를 불러왔습니다.' : ''));
    } catch {
      if (!request.signal.aborted) status.textContent = '검색 결과를 불러오지 못했습니다. Enter를 눌러 다시 시도해 주세요.';
    } finally {
      if (!request.signal.aborted) results.removeAttribute('aria-busy');
    }
  }

  function syncClear() {
    clear.hidden = !input.value;
  }

  function schedule() {
    clearTimeout(timer);
    stopSearch();
    dismiss();
    syncClear();
    dismissed = false;
    const query = input.value.trim();
    if (query && query.length < MIN_QUERY) return;
    timer = setTimeout(() => {
      if (query && !dismissed && dropdown.hidden) suggest(query);
      searchCollection(query);
    }, DEBOUNCE_MS);
  }

  function submit() {
    clearTimeout(timer);
    dismiss();
    searchCollection(input.value.trim(), true);
  }

  function choose(option) {
    input.value = option.dataset.nickname;
    syncClear();
    input.focus();
    submit();
  }

  input.addEventListener('compositionstart', () => {
    composing = true;
    clearTimeout(timer);
    stopSearch();
    dismiss();
  });
  input.addEventListener('compositionend', () => {
    composing = false;
    schedule();
  });
  input.addEventListener('input', (event) => {
    if (!event.isComposing && !composing) schedule();
  });
  input.addEventListener('keydown', (event) => {
    if (event.isComposing || composing || event.keyCode === 229) return;
    if (event.key === 'Tab') dismiss();
    if (event.key === 'Escape' && !dismissed) {
      event.preventDefault();
      dismiss();
    } else if (event.key === 'ArrowDown' || event.key === 'ArrowUp') {
      const step = event.key === 'ArrowDown' ? 1 : -1;
      if (dropdown.hidden) {
        const query = input.value.trim();
        if (query.length < MIN_QUERY) return;
        event.preventDefault();
        dismissed = false;
        suggest(query, step);
        return;
      }
      const count = menu.children.length;
      if (!count) return;
      event.preventDefault();
      setActive(active < 0 && step < 0 ? count - 1 : (active + step + count) % count);
    } else if (event.key === 'Enter' && active >= 0) {
      event.preventDefault();
      choose(menu.children[active]);
    }
  });
  form.addEventListener('submit', (event) => {
    event.preventDefault();
    if (!composing) submit();
  });

  // Keep the combobox focused on mouse selection. Touch users can still scroll the list.
  menu.addEventListener('mousedown', (event) => event.preventDefault());
  menu.addEventListener('click', (event) => {
    const option = event.target.closest('.collection-nickname-option');
    if (option) choose(option);
  });
  clear.addEventListener('click', () => {
    input.value = '';
    input.focus();
    schedule();
  });
  document.addEventListener('pointerdown', (event) => {
    if (!combo.contains(event.target)) dismiss();
  });
  combo.addEventListener('focusout', (event) => {
    if (event.relatedTarget && !combo.contains(event.relatedTarget)) dismiss();
  });
  syncClear();
})();

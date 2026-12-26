(() => {
    const form = document.getElementById('gvFilters');
    const grid = document.getElementById('gvGrid');
    if (!form || !grid) return;
    const cards = [...grid.children];
    const active = document.getElementById('gvActive');
    const count = document.getElementById('gvVisible');
    const reset = document.getElementById('gvReset');
    const none = document.getElementById('gvNone');
    const emptyMessage = document.getElementById('gvEmptyMessage');
    const emptyReset = document.getElementById('gvEmptyReset');
    const more = document.getElementById('gvMore');
    const fields = [...form.querySelectorAll('select[name], input[name]')];
    const selects = fields.filter(field => field.tagName === 'SELECT');
    const defaults = {type: '', year: '', status: '', sort: 'newest', q: ''};
    const pageSize = 24;
    const urlSyncDelay = 200;
    let limit = pageSize;
    let restoring = false;
    let results = [];
    let pendingUrlTimer = null;
    let pendingUrl = null;

    const normalize = value => value.normalize('NFKC').toLowerCase()
        .replace(/[\p{White_Space}\uFEFF\u0000-\u001F\u007F]+/gu, ' ').trim();

    function buildUrl(filters) {
        const url = new URL(location.href);
        for (const key of Object.keys(defaults)) {
            if (filters[key] === defaults[key]) url.searchParams.delete(key);
            else url.searchParams.set(key, filters[key]);
        }
        return url;
    }

    function commitUrl(url) {
        if (url.href === location.href && history.state?.gravityLimit === limit) return;
        try {
            history.replaceState({...history.state, gravityLimit: limit}, '', url);
        } catch (_) {
            // Safari 등의 history.replaceState 빈도 제한 예외가 나도 목록 필터링은 계속 진행한다.
        }
    }

    function clearPendingUrl() {
        if (pendingUrlTimer !== null) {
            clearTimeout(pendingUrlTimer);
            pendingUrlTimer = null;
        }
        pendingUrl = null;
    }

    function flushUrl() {
        if (pendingUrlTimer !== null) {
            clearTimeout(pendingUrlTimer);
            pendingUrlTimer = null;
        }
        if (pendingUrl !== null) {
            const next = pendingUrl;
            pendingUrl = null;
            commitUrl(next);
        }
    }

    function scheduleUrl(url, defer) {
        if (pendingUrlTimer !== null) {
            clearTimeout(pendingUrlTimer);
            pendingUrlTimer = null;
        }
        if (!defer) {
            pendingUrl = null;
            commitUrl(url);
            return;
        }
        pendingUrl = url;
        pendingUrlTimer = setTimeout(() => {
            pendingUrlTimer = null;
            const next = pendingUrl;
            pendingUrl = null;
            if (next !== null) commitUrl(next);
        }, urlSyncDelay);
    }

    function apply(resetLimit = false, deferUrl = false) {
        if (resetLimit) limit = pageSize;
        const filters = Object.fromEntries(fields.map(field => [field.name, field.value]));
        const words = normalize(filters.q).split(' ').filter(Boolean);
        if (!words.length) filters.q = '';
        const filtered = Object.keys(defaults).some(key => filters[key] !== defaults[key]);

        const matches = card => ['type', 'year', 'status'].every(key => !filters[key] || filters[key] === card.dataset[key])
            && words.every(word => card.dataset.search.includes(word));
        const newest = (a, b) => b.dataset.start.localeCompare(a.dataset.start) || Number(b.dataset.id) - Number(a.dataset.id);
        const order = filters.sort === 'oldest' ? (a, b) => newest(b, a)
            : filters.sort === 'como' ? (a, b) => Number(b.dataset.como) - Number(a.dataset.como) || newest(a, b)
                : newest;
        results = cards.filter(matches).sort(order);
        const visible = results.slice(0, limit);
        const shown = new Set(visible);
        cards.forEach(card => { card.hidden = !shown.has(card); });
        let needsOrder = false;
        for (let i = 0; i < visible.length; i++) {
            if (grid.children[i] !== visible[i]) {
                needsOrder = true;
                break;
            }
        }
        if (needsOrder) grid.prepend(...visible);
        if (active) active.hidden = filtered;
        count.textContent = results.length.toLocaleString('ko-KR') + '건';
        reset.hidden = !filtered;
        none.hidden = results.length !== 0;
        emptyReset.hidden = !filtered;
        if (!none.hidden) {
            const statusOnly = !filters.q && !filters.type && !filters.year;
            if (statusOnly && filters.status === '진행 중') emptyMessage.textContent = '지금 진행 중인 그래비티가 없습니다.';
            else if (statusOnly && filters.status === '예정') emptyMessage.textContent = '예정된 그래비티가 없습니다.';
            else if (!cards.length) emptyMessage.textContent = '등록된 그래비티가 없습니다.';
            else emptyMessage.textContent = '선택한 필터와 검색어에 맞는 그래비티가 없습니다.';
        }
        more.hidden = results.length <= limit;
        more.textContent = '더 보기 (' + Math.min(limit, results.length) + '/' + results.length + ')';

        scheduleUrl(buildUrl(filters), deferUrl);
    }

    function setFields(params) {
        restoring = true;
        for (const field of fields) {
            const value = params.get(field.name) ?? defaults[field.name];
            field.value = field.tagName !== 'SELECT' || [...field.options].some(option => option.value === value)
                ? value : defaults[field.name];
        }
        selects.forEach(select => select.dispatchEvent(new Event('change')));
        restoring = false;
    }

    function restore() {
        clearPendingUrl();
        const saved = history.state?.gravityLimit;
        limit = Number.isSafeInteger(saved) && saved >= pageSize ? saved : pageSize;
        setFields(new URLSearchParams(location.search));
        apply(false, false);
    }

    selects.forEach(select => select.addEventListener('change', () => {
        if (!restoring) apply(true, false);
    }));
    form.elements.q.addEventListener('input', () => apply(true, true));
    document.addEventListener('click', event => {
        const clear = event.target.closest('[data-search-clear]');
        if (clear && form.contains(clear)) flushUrl();
    });
    form.addEventListener('submit', event => {
        event.preventDefault();
        apply(true, false);
    });
    [reset, emptyReset].forEach(button => button.addEventListener('click', () => {
        setFields(new URLSearchParams());
        apply(true, false);
        form.elements.q.focus();
    }));
    more.addEventListener('click', () => {
        const firstNew = results[limit];
        limit += pageSize;
        apply(false, false);
        firstNew?.focus();
    });
    [grid, active].filter(Boolean).forEach(container => {
        container.addEventListener('click', event => {
            if (event.target.closest('a.ga-card')) flushUrl();
        }, true);
    });

    restore();
    // 브라우저가 폼 값을 복원한 뒤 주소와 다시 맞춘다.
    window.addEventListener('pageshow', () => requestAnimationFrame(restore));
    window.addEventListener('popstate', () => requestAnimationFrame(restore));
    window.addEventListener('pagehide', flushUrl);
})();

(function (global) {
    const NO_SURNAME = new Set(['카에데', '코토네']);

    function fold(text) {
        return String(text || '').normalize('NFC').toLowerCase();
    }

    function pieces(text) {
        return fold(text).match(/\p{L}+|\p{N}+/gu) || [];
    }

    function consecutiveEquals(filePieces, name) {
        const target = pieces(name).join('');
        if (!target) return false;
        for (let start = 0; start < filePieces.length; start++) {
            let joined = '';
            for (let end = start; end < filePieces.length; end++) {
                joined += filePieces[end];
                if (joined === target) return true;
                if (joined.length >= target.length) break;
            }
        }
        return false;
    }

    function koreanNames(ko, allKorean) {
        const full = String(ko || '').normalize('NFC');
        const names = [full];
        const chars = Array.from(full);
        if (chars.length === 3 && !NO_SURNAME.has(full)) {
            const given = chars.slice(1).join('');
            if (!allKorean.some(other => other === given)) names.push(given);
        }
        return names;
    }

    function createMatcher(aliases) {
        const rows = Array.from(aliases, alias => ({
            ko: alias.ko || alias.korean || '',
            en: alias.en || alias.english || ''
        }));
        const allKorean = rows.map(row => row.ko.normalize('NFC'));

        function nameHits(fileName) {
            const filePieces = pieces(String(fileName).replace(/\.[^.]+$/, ''));
            return rows.filter(({ ko, en }) =>
                koreanNames(ko, allKorean).some(name => consecutiveEquals(filePieces, name))
                || (en && consecutiveEquals(filePieces, en)));
        }

        function matchesFor(file, available) {
            const fileName = String(file && file.name ? file.name : file || '');
            const filePieces = pieces(fileName.replace(/\.[^.]+$/, ''));
            const names = nameHits(fileName);
            if (names.length > 1) return [];
            return available.filter(card => {
                // Unit names can contain multiple members, so those cards always need a choice.
                if (!card.english) return false;
                const byName = names.some(({ ko }) => ko.normalize('NFC') === String(card.member || '').normalize('NFC'));
                const bySlug = card.slug && consecutiveEquals(filePieces, card.slug);
                const byMemberSlug = card.memberSlug && consecutiveEquals(filePieces, card.memberSlug);
                return (names.length === 0 || byName) && (byName || bySlug || byMemberSlug);
            });
        }

        return { nameHits, matchesFor };
    }

    if (typeof module !== 'undefined' && module.exports) {
        module.exports = { createMatcher, pieces, consecutiveEquals };
    }
    if (typeof document === 'undefined') return;

    const root = document.querySelector('[data-objekt-fill]');
    if (!root) return;
    const base = '/cosmo/objekts/incomplete';
    const status = root.querySelector('[data-fill-status]');
    const groups = root.querySelector('[data-fill-groups]');
    const allButton = root.querySelector('[data-apply-all]');
    const allHint = root.querySelector('[data-apply-all-hint]');
    const aliases = Array.from(root.querySelector('[data-member-aliases]').content.children, node => node.dataset);
    const { matchesFor } = createMatcher(aliases);
    const uploads = new Map();
    const drafts = new Map();
    let candidates = {};
    let busy = false;

    function cards(group) {
        return Array.from(group.querySelectorAll('[data-card]'), node => ({ node, ...node.dataset }));
    }

    function remainingCards() {
        return new Set(Array.from(groups.querySelectorAll('[data-card]'), node => node.dataset.card));
    }

    function showImage(img, src) {
        const link = img.closest('a');
        if (src) {
            img.src = src;
            img.hidden = false;
            if (link) {
                link.href = src;
                link.hidden = false;
            }
        } else {
            img.removeAttribute('src');
            img.hidden = true;
            if (link) {
                link.removeAttribute('href');
                link.hidden = true;
            }
        }
    }

    function visibleCandidateKeys() {
        return Array.from(groups.querySelectorAll('[data-card]'), node => node.dataset.card)
            .filter(key => candidates[key]);
    }

    function paintCandidates() {
        const count = Object.keys(candidates).length;
        const visible = visibleCandidateKeys().length;
        allButton.hidden = count === 0;
        allButton.textContent = `찾은 뒷면 모두 적용 (${count}장)`;
        if (allHint) {
            const extra = count > 0 && visible !== count;
            allHint.hidden = !extra;
            allHint.textContent = extra
                ? `지금 화면에 없는 카드까지 ${count}장에 적용됩니다.`
                : '';
        }
        for (const group of groups.querySelectorAll('[data-group]')) {
            const list = cards(group);
            for (const card of list) showImage(card.node.querySelector('[data-preview]'), candidates[card.card]);
            const button = group.querySelector('[data-apply-group]');
            if (button) button.hidden = !list.some(card => candidates[card.card]);
        }
    }

    function clearUploads(anchor) {
        for (const entry of uploads.get(anchor) || []) URL.revokeObjectURL(entry.url);
        uploads.delete(anchor);
    }

    function pruneUploads() {
        const remain = remainingCards();
        for (const [anchor, entries] of [...uploads]) {
            const kept = [];
            for (const entry of entries) {
                if (entry.key && !remain.has(String(entry.key))) URL.revokeObjectURL(entry.url);
                else kept.push(entry);
            }
            if (kept.length) uploads.set(anchor, kept);
            else uploads.delete(anchor);
        }
    }

    function pruneCandidates(before) {
        const remain = remainingCards();
        for (const key of before) {
            if (!remain.has(key)) delete candidates[key];
        }
    }

    function paintUploads(group) {
        const form = group.querySelector('[data-upload]');
        if (!form) return;
        const available = cards(group);
        const entries = uploads.get(group.dataset.group) || [];
        const selection = new DataTransfer();
        entries.forEach(entry => selection.items.add(entry.file));
        form.querySelector('input[type=file]').files = selection.files;
        const list = form.querySelector('[data-file-matches]');
        list.replaceChildren();
        for (const entry of entries) {
            const row = document.createElement('div');
            row.className = 'fill-file-row';
            const link = document.createElement('a');
            link.href = entry.url;
            link.target = '_blank';
            link.rel = 'noopener';
            const img = document.createElement('img');
            img.alt = `${entry.file.name} 미리보기`;
            img.src = entry.url;
            link.append(img);
            const label = document.createElement('label');
            label.textContent = entry.file.name;
            const select = document.createElement('select');
            select.append(new Option('카드 선택', ''));
            available.forEach(card => select.append(new Option(card.member || card.slug, card.card)));
            select.value = entry.key;
            select.required = true;
            entry.key = select.value;
            select.addEventListener('change', () => {
                entry.key = select.value;
                paintLocalPreviews(group);
            });
            label.append(select);
            const remove = document.createElement('button');
            remove.type = 'button';
            remove.className = 'site-btn site-btn-secondary';
            remove.dataset.removeFile = '';
            remove.textContent = '빼기';
            remove.setAttribute('aria-label', `${entry.file.name} 목록에서 빼기`);
            remove.addEventListener('click', () => {
                URL.revokeObjectURL(entry.url);
                const next = (uploads.get(group.dataset.group) || []).filter(item => item !== entry);
                if (next.length) uploads.set(group.dataset.group, next);
                else clearUploads(group.dataset.group);
                paintUploads(group);
                status.textContent = `${entry.file.name} 파일을 목록에서 뺐습니다.`;
            });
            row.append(link, label, remove);
            list.append(row);
        }
        form.querySelector('button[type=submit], button:not([data-remove-file])').hidden = entries.length === 0;
        paintLocalPreviews(group);
    }

    function paintLocalPreviews(group) {
        const entries = uploads.get(group.dataset.group) || [];
        for (const card of cards(group)) {
            const chosen = entries.filter(entry => entry.key === card.card);
            showImage(card.node.querySelector('[data-local-preview]'), chosen.length === 1 ? chosen[0].url : '');
        }
    }

    async function post(path, body) {
        const json = !(body instanceof FormData);
        const headers = window.SiteUi.csrfHeaders({ Accept: 'application/json' });
        if (json) headers['Content-Type'] = 'application/json';
        const response = await fetch(base + path, { method: 'POST', headers, body: json ? JSON.stringify(body) : body });
        if (!response.ok) throw new Error(response.status === 409 ? '공개 목록에서 다시 찾아 주세요.'
            : path === '/candidates' && response.status === 503 ? '지금은 공개 목록을 읽을 수 없습니다.'
                : response.status === 403 ? '관리자로 다시 로그인해 주세요.' : '요청을 처리하지 못했습니다.');
        return response.json();
    }

    async function refresh() {
        const response = await fetch(location.href, { headers: { Accept: 'text/html' }, cache: 'no-store' });
        if (!response.ok || response.redirected) throw new Error('목록을 갱신하지 못했습니다.');
        const page = new DOMParser().parseFromString(await response.text(), 'text/html');
        const before = remainingCards();
        for (const attr of ['data-fill-count', 'data-fill-groups', 'data-fill-pages']) {
            root.querySelector(`[${attr}]`).replaceChildren(...page.querySelector(`[${attr}]`).childNodes);
        }
        pruneUploads();
        pruneCandidates(before);
        for (const group of groups.querySelectorAll('[data-group]')) {
            const textarea = group.querySelector('textarea');
            if (textarea) textarea.value = drafts.get(group.dataset.group) || '';
            paintUploads(group);
        }
        paintCandidates();
    }

    async function run(button, message, action) {
        if (busy) return;
        busy = true;
        const enabled = Array.from(root.querySelectorAll(':is(button, input[type=file], textarea, select):not(:disabled)'));
        enabled.forEach(control => { control.disabled = true; });
        status.textContent = message;
        try {
            await action();
        } catch (error) {
            status.textContent = error.message;
        } finally {
            enabled.forEach(control => { control.disabled = false; });
            busy = false;
            if (button?.isConnected && !button.hidden) button.focus();
            else status.focus();
        }
    }

    async function saved(result) {
        const summary = `저장 ${result.saved}장 · 이미 채워져 건너뜀 ${result.skipped}장 · 실패 ${result.failed}장`;
        status.textContent = summary;
        try {
            await refresh();
        } catch (error) {
            throw new Error(`${summary} · 목록을 갱신하지 못했습니다.`);
        }
    }

    groups.addEventListener('input', event => {
        if (event.target.matches('textarea')) drafts.set(event.target.closest('[data-group]').dataset.group, event.target.value);
    });

    groups.addEventListener('change', event => {
        const input = event.target;
        if (!input.matches('input[type=file]')) return;
        const group = input.closest('[data-group]');
        const anchor = group.dataset.group;
        const files = Array.from(input.files);
        if (!files.length) return;
        input.value = '';
        if (files.length > 30 || files.some(file => file.size > 10 * 1024 * 1024 || !/\.(png|jpe?g|webp)$/i.test(file.name))) {
            status.textContent = 'PNG, JPEG, WebP 파일을 장당 10MB, 최대 30장까지 선택해 주세요.';
            return;
        }
        const available = cards(group);
        const entries = files.map(file => {
            const matches = matchesFor(file, available);
            return { file, url: URL.createObjectURL(file), key: matches.length === 1 ? matches[0].card : '' };
        });
        const counts = new Map();
        entries.forEach(({ key }) => counts.set(key, (counts.get(key) || 0) + 1));
        entries.forEach(entry => { if (counts.get(entry.key) > 1) entry.key = ''; });
        clearUploads(anchor);
        uploads.set(anchor, entries);
        paintUploads(group);
    });

    groups.addEventListener('submit', event => {
        event.preventDefault();
        const form = event.target;
        const anchor = form.closest('[data-group]').dataset.group;
        if (form.matches('[data-description]')) {
            const text = form.querySelector('textarea').value.trim();
            if (!text) {
                status.textContent = '설명을 입력해 주세요.';
                return;
            }
            const keys = Array.from(form.querySelectorAll('[name=keys]'), node => node.value);
            run(event.submitter, '설명 저장 중…', async () => {
                const result = await post(`/${anchor}/description`, { keys, text });
                if (!result.failed) drafts.delete(anchor);
                await saved(result);
            });
            return;
        }
        const entries = uploads.get(anchor) || [];
        const keys = entries.map(entry => entry.key);
        if (keys.includes('') || new Set(keys).size !== keys.length) {
            status.textContent = '파일마다 서로 다른 카드를 선택해 주세요.';
            return;
        }
        const body = new FormData();
        entries.forEach(entry => {
            body.append('keys', entry.key);
            body.append('files', entry.file);
        });
        run(event.submitter, '뒷면 저장 중…', async () => {
            const result = await post(`/${anchor}/upload`, body);
            await saved(result);
        });
    });

    root.addEventListener('click', event => {
        const button = event.target.closest('button');
        if (!button || busy) return;
        if (button.matches('[data-find]')) {
            run(button, '공개 목록 확인 중…', async () => {
                candidates = {};
                paintCandidates();
                candidates = await post('/candidates');
                paintCandidates();
                status.textContent = `공개 목록에서 뒷면 ${Object.keys(candidates).length}장을 찾았습니다.`;
            });
        } else if (button.matches('[data-apply-group], [data-apply-all]')) {
            const all = button === allButton;
            const keys = all ? Object.keys(candidates)
                : cards(button.closest('[data-group]')).map(card => card.card).filter(key => candidates[key]);
            if (!keys.length) return;
            if (all) {
                const visible = visibleCandidateKeys().length;
                const message = visible === keys.length
                    ? `찾은 뒷면 ${keys.length}장을 적용할까요?`
                    : `지금 화면에 없는 카드까지 ${keys.length}장에 적용할까요?`;
                if (!window.confirm(message)) return;
            }
            run(button, '뒷면 저장 중…', async () => {
                const result = await post('/apply', { keys });
                await saved(result);
            });
        }
    });
})(typeof globalThis !== 'undefined' ? globalThis : this);

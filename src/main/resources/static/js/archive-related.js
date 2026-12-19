(() => {
    const pending = new WeakMap();
    const cardLabel = (kind, index) => (kind === 'image' ? '사진 ' : '영상 ') + (index + 1) + ' 열기';

    window.fillArchiveRelated = async (modal, card, openCard) => {
        const row = modal.querySelector('[data-detail-related]');
        if (!row) return;
        pending.get(row)?.abort();
        const request = new AbortController();
        pending.set(row, request);
        const buttons = row.querySelector('[data-related-buttons]');
        const status = row.querySelector('[data-related-status]');
        buttons.replaceChildren();
        status.hidden = true;
        row.hidden = !card.hasAttribute('data-archive-related');
        if (row.hidden) return;
        status.textContent = '불러오는 중…';
        status.hidden = false;
        try {
            const response = await fetch('/media/archive/' + encodeURIComponent(card.dataset.id) + '/related',
                { signal: request.signal });
            if (!response.ok) throw new Error('Archive links: ' + response.status);
            const html = await response.text();
            if (request.signal.aborted) return;
            const fragment = new DOMParser().parseFromString(html, 'text/html');
            const related = [...fragment.querySelectorAll('.ar-card')];
            related.forEach((target, index) => {
                const kind = target.dataset.cardKind;
                const button = document.createElement('button');
                button.type = 'button';
                button.className = 'site-btn site-btn--sm';
                button.setAttribute('aria-haspopup', 'dialog');
                const description = target.dataset.description?.split('\n')[0].trim();
                button.textContent = description && !/^https?:\/\//i.test(description)
                    ? cardLabel(kind, index) + ' · ' + description : cardLabel(kind, index);
                button.addEventListener('click', () => openCard(target, kind));
                buttons.append(button);
            });
            row.hidden = related.length === 0;
            status.hidden = true;
        } catch {
            if (request.signal.aborted) return;
            status.textContent = '연결된 자료를 불러오지 못했습니다.';
        }
    };

    window.loadArchiveLinkOptions = async (form, authHeaders, refreshGrid) => {
        const options = form.querySelector('[data-link-options]');
        if (!options || !form.dataset.id) return;
        pending.get(options)?.abort();
        const request = new AbortController();
        pending.set(options, request);
        const url = '/api/media/archive/' + encodeURIComponent(form.dataset.id) + '/links';
        const list = options.querySelector('[data-link-candidates]');
        const parent = options.querySelector('[data-link-parent]');
        const status = options.querySelector('[data-link-status]');
        const isCurrent = () => !request.signal.aborted && form.isConnected;

        function postLink(id) {
            const link = document.createElement('a');
            link.href = 'https://x.com/i/web/status/' + encodeURIComponent(id);
            link.target = '_blank';
            link.rel = 'noopener';
            link.textContent = 'X 게시글 ' + id;
            return link;
        }

        list.replaceChildren();
        parent.hidden = true;
        status.textContent = '후보를 불러오는 중…';
        try {
            const response = await fetch(url, { headers: authHeaders(), signal: request.signal });
            if (!response.ok) throw new Error('Archive link options: ' + response.status);
            const { parentPostId, cards } = await response.json();
            if (!isCurrent()) return;
            parent.replaceChildren('이 카드의 부모 게시글 · ', parentPostId ? postLink(parentPostId) : '확인할 수 없음');
            parent.hidden = false;
            status.textContent = cards.length ? '' : '같은 날짜와 멤버로 저장된 상대 카드가 없습니다.';
            for (const candidate of cards) {
                const item = document.createElement('li');
                const label = document.createElement('span');
                label.textContent = '#' + candidate.id + ' ' + (candidate.description || '');
                const evidence = document.createElement('p');
                evidence.className = 'ar-field-hint';
                evidence.append(candidate.postId ? postLink(candidate.postId) : '부모 X 게시글 확인 불가');
                const confirmation = document.createElement('label');
                confirmation.className = 'ar-link-confirmation';
                const checkbox = document.createElement('input');
                checkbox.type = 'checkbox';
                confirmation.append(checkbox, '같은 게시글임을 확인했습니다.');
                if (candidate.requiresConfirmation) evidence.append(' · 날짜·멤버만 일치, 부모 링크 없음');
                else if (!candidate.canLink && !candidate.linked) evidence.append(' · 연결 조건 불충족');
                const button = document.createElement('button');
                button.type = 'button';
                button.className = 'site-btn site-btn--sm';

                function updateAction() {
                    confirmation.hidden = candidate.linked || !candidate.requiresConfirmation;
                    button.textContent = candidate.linked ? '연결 해제' : '연결';
                    button.disabled = !candidate.linked &&
                        (!candidate.canLink || (candidate.requiresConfirmation && !checkbox.checked));
                }

                checkbox.addEventListener('change', updateAction);
                updateAction();
                button.addEventListener('click', async () => {
                    button.disabled = true;
                    checkbox.disabled = true;
                    let message = '연결을 변경하지 못했습니다. 수정 창을 다시 열어 확인해 주세요.';
                    try {
                        if (candidate.linked && !await window.SiteFeedback.confirm('이 카드의 연결을 해제하시겠습니까?')) return;
                        if (!isCurrent()) return;
                        const confirm = !candidate.linked && candidate.requiresConfirmation && checkbox.checked;
                        const result = await fetch(url + '/' + candidate.id + (confirm ? '?confirmSameDayMember=true' : ''), {
                            method: candidate.linked ? 'DELETE' : 'PUT', headers: authHeaders()
                        });
                        if (result.status === 400) message = (await result.json()).message || message;
                        if (!result.ok) throw new Error('Archive link change: ' + result.status);
                        candidate.linked = !candidate.linked;
                        checkbox.checked = false;
                        if (isCurrent()) {
                            status.textContent = candidate.linked ? '연결했습니다.' : '연결을 해제했습니다.';
                        }
                        await refreshGrid();
                    } catch {
                        if (isCurrent()) status.textContent = message;
                    } finally {
                        if (isCurrent()) {
                            checkbox.disabled = false;
                            updateAction();
                        }
                    }
                });
                item.append(label, evidence, confirmation, button);
                list.append(item);
            }
        } catch {
            if (isCurrent()) status.textContent = '후보를 불러오지 못했습니다. 수정 창을 다시 열어 주세요.';
        }
    };
})();

(function () {
    const grid = document.getElementById('archiveGrid');
    if (!grid) return;
    const archivePage = grid.closest('[data-archive-kind]');
    let cards = [...grid.querySelectorAll('.ar-card')];
    const sort = document.getElementById('archiveSort');
    let numberOffset = Math.max(0, Number(grid.dataset.numberOffset) || 0);

    const MEMBER_INDEX = (() => {
        const names = [
            ['윤서연', '서연', 'seoyeon', 's1'],
            ['정혜린', '혜린', 'hyerin', 's2'],
            ['이지우', '지우', 'jiwoo', 's3'],
            ['김채연', '채연', 'chaeyeon', 's4'],
            ['김유연', '유연', 'yooyeon', 's5'],
            ['김수민', '수민', 'soomin', 's6'],
            ['김나경', '나경', 'nakyoung', 's7'],
            ['공유빈', '유빈', 'yubin', 's8'],
            ['카에데', 'kaede', 's9'],
            ['서다현', '다현', 'dahyun', 's10'],
            ['코토네', 'kotone', 's11'],
            ['곽연지', '연지', 'yeonji', 's12'],
            ['니엔', 'nien', 's13'],
            ['박소현', '소현', 'sohyun', 's14'],
            ['신위', 'xinyu', 's15'],
            ['마유', 'mayu', 's16'],
            ['린', 'lynn', 's17'],
            ['주빈', 'joobin', 's18'],
            ['정하연', '하연', 'hayeon', 's19'],
            ['박시온', '시온', 'shion', 's20'],
            ['김채원', '채원', 'chaewon', 's21'],
            ['설린', 'sullin', 's22'],
            ['서아', 'seoah', 's23'],
            ['지연', 'jiyeon', 's24']
        ];
        const index = Object.create(null);
        names.forEach((aliases, order) => {
            aliases.forEach(alias => { index[alias] = order; });
        });
        return index;
    })();

    function earliestMemberOrder(raw) {
        let earliest = 24;
        String(raw || '').split(/[,/|]+/).forEach(part => {
            const key = part.trim().toLowerCase().replace(/\s+/g, '');
            if (key && key in MEMBER_INDEX) earliest = Math.min(earliest, MEMBER_INDEX[key]);
        });
        return earliest;
    }

    function memberOrder(card) {
        const raw = card.dataset.memberOrder;
        if (raw !== undefined && raw !== '') {
            const parsed = Number(raw);
            if (Number.isFinite(parsed)) return parsed;
        }
        return earliestMemberOrder(card.dataset.artists);
    }

    function memberRank(card, lastFirst) {
        const order = memberOrder(card);
        if (!lastFirst) return order;
        return order === 24 ? 24 : 23 - order;
    }

    function registeredTime(card) {
        const raw = card.dataset.registered || '';
        const parsed = Date.parse(raw);
        return Number.isFinite(parsed) ? parsed : 0;
    }

    function idDelta(a, b) {
        return Number(b.dataset.id || 0) - Number(a.dataset.id || 0);
    }

    function dateDelta(a, b, oldestFirst) {
        const left = registeredTime(a);
        const right = registeredTime(b);
        const delta = oldestFirst ? left - right : right - left;
        return delta !== 0 ? delta : idDelta(a, b);
    }

    /**
     * 보이는 카드는 즉시 재배치하고, name=sort 가 있으면 서버 전체 정렬도 다시 받는다.
     * (브라우저 픽스처는 name 없이 클라이언트 정렬만 검증한다.)
     */
    function apply() {
        const shown = [...cards].sort((a, b) => {
            if (!sort || sort.value === 'newest') return dateDelta(a, b, false);
            if (sort.value === 'oldest') return dateDelta(a, b, true);
            if (sort.value === 'first-member' || sort.value === 'last-member') {
                const lastFirst = sort.value === 'last-member';
                const delta = memberRank(a, lastFirst) - memberRank(b, lastFirst);
                return delta !== 0 ? delta : idDelta(a, b);
            }
            return (a.dataset.headline || a.dataset.description || '')
                .localeCompare(b.dataset.headline || b.dataset.description || '', 'ko') || idDelta(a, b);
        });
        cards.forEach(card => card.classList.add('ar-off'));
        shown.forEach((card, index) => {
            card.classList.remove('ar-off');
            const badge = card.querySelector('[data-archive-number]');
            if (badge) badge.textContent = String(numberOffset + index + 1);
            grid.appendChild(card);
        });
        cards = shown;
        grid.dispatchEvent(new CustomEvent('archive:updated'));
    }

    sort?.addEventListener('change', () => {
        rebuildSortMenu?.();
        apply();
        if (form && sort.getAttribute('name') === 'sort') form.requestSubmit();
    });
    let rebuildSortMenu = null;
    function enhanceSort(select) {
        const control = select && select.closest('.ar-sort-control');
        if (!control || control.classList.contains('is-enhanced')) return;
        control.classList.add('is-enhanced');
        select.setAttribute('aria-hidden', 'true');
        select.tabIndex = -1;
        const trigger = document.createElement('button');
        trigger.type = 'button';
        trigger.className = 'ar-sort-trigger';
        trigger.setAttribute('aria-haspopup', 'listbox');
        trigger.setAttribute('aria-expanded', 'false');
        trigger.setAttribute('aria-label', '정렬');
        const menu = document.createElement('div');
        menu.className = 'ar-sort-menu';
        menu.hidden = true;
        menu.setAttribute('role', 'listbox');
        function selectedLabel() {
            const selected = [...select.options].find(option => option.value === select.value && !option.disabled);
            return selected?.textContent.trim() || select.options[select.selectedIndex]?.textContent.trim() || '';
        }
        function sync() {
            trigger.textContent = selectedLabel();
            [...menu.querySelectorAll('.ar-sort-option')].forEach(option => {
                option.setAttribute('aria-selected', option.dataset.value === select.value ? 'true' : 'false');
            });
        }
        function setOpen(open) {
            menu.hidden = !open;
            trigger.setAttribute('aria-expanded', open ? 'true' : 'false');
        }
        function rebuildMenu() {
            menu.replaceChildren();
            [...select.options].forEach(option => {
                if (option.hidden || option.disabled) return;
                const item = document.createElement('button');
                item.type = 'button';
                item.className = 'ar-sort-option';
                item.setAttribute('role', 'option');
                item.dataset.value = option.value;
                item.textContent = option.textContent.trim();
                item.addEventListener('click', () => {
                    if (select.value !== option.value) {
                        select.value = option.value;
                        select.dispatchEvent(new Event('change', { bubbles: true }));
                    }
                    sync();
                    setOpen(false);
                    trigger.focus();
                });
                menu.appendChild(item);
            });
            sync();
        }
        rebuildSortMenu = rebuildMenu;
        trigger.addEventListener('click', () => {
            const willOpen = menu.hidden;
            window.closeArchiveOverlays?.(trigger);
            setOpen(willOpen);
        });
        document.addEventListener('click', event => {
            if (window.closeArchiveOverlays) return;
            if (!control.contains(event.target)) setOpen(false);
        });
        document.addEventListener('keydown', event => {
            if (event.key === 'Escape') setOpen(false);
        });
        select.after(trigger);
        control.appendChild(menu);
        rebuildMenu();
    }
    enhanceSort(sort);

    function selectedMemberCount() {
        if (!(window.MemberPortraitPicker && panel)) return 0;
        return MemberPortraitPicker.selectedValues(panel).length;
    }

    function syncMemberSortOptions() {
        if (!sort) return;
        const allow = selectedMemberCount() !== 1;
        let changed = false;
        [...sort.querySelectorAll('option[data-member-sort]')].forEach(option => {
            const hide = !allow;
            if (option.hidden !== hide || option.disabled !== hide) {
                option.hidden = hide;
                option.disabled = hide;
                changed = true;
            }
        });
        let reload = false;
        if (!allow && (sort.value === 'first-member' || sort.value === 'last-member')) {
            sort.value = 'newest';
            changed = true;
            reload = true;
        }
        if (changed || rebuildSortMenu) rebuildSortMenu?.();
        if (reload) form?.requestSubmit();
    }
    const chem = document.getElementById('archiveChem');
    const form = document.getElementById('archiveFilterForm');
    const panel = document.getElementById('archiveMemberPanel');
    const memberToggle = document.getElementById('archiveMemberToggle');
    const memberCount = document.getElementById('archiveMemberCount');
    const memberLabel = memberToggle?.querySelector('[data-member-toggle-label]');
    const defaultMemberLabel = memberLabel?.textContent.trim() || '멤버 선택';
    const chemMatches = panel?.querySelector('[data-chem-matches]');

    function folderTitleEl() {
        return document.querySelector('.ar-folder-title');
    }

    function baseFolderTitleText() {
        const title = folderTitleEl();
        return title?.dataset.baseTitle || title?.textContent.trim() || '';
    }

    function syncFolderTitleFrom(doc) {
        const current = folderTitleEl();
        const next = doc.querySelector('.ar-folder-title');
        if (!current || !next) return;
        current.className = next.className;
        if (next.dataset.baseTitle != null) current.dataset.baseTitle = next.dataset.baseTitle;
        else delete current.dataset.baseTitle;
        current.innerHTML = next.innerHTML;
    }

    function memberKey(name) {
        return String(name || '').trim().toLowerCase().replace(/\s+/g, '');
    }

    function sameMemberSet(left, right) {
        if (!left.length || left.length !== right.length) return false;
        const leftKeys = left.map(memberKey);
        const rightKeys = new Set(right.map(memberKey));
        if (new Set(leftKeys).size !== rightKeys.size) return false;
        return leftKeys.every((key) => rightKeys.has(key));
    }

    function selectEntries() {
        return [...(chem?.options || [])]
            .filter((option) => option.value)
            .map((option) => ({
                value: option.value,
                name: option.dataset.chemName || option.textContent.split('·')[0].trim(),
                members: String(option.dataset.members || '').split(',').map((name) => name.trim()).filter(Boolean)
            }));
    }

    function catalogEntries() {
        const node = document.getElementById('archiveChemistryNames');
        if (!node) return [];
        let data = [];
        try {
            data = JSON.parse(node.textContent || '[]');
        } catch (error) {
            data = [];
        }
        if (!Array.isArray(data)) return [];
        return data.map((entry) => ({
            value: '',
            name: String(entry?.label || '').trim(),
            href: /^\/about\/chemistry\?(pair|group)=[1-9]\d*$/.test(entry?.href) ? entry.href : '',
            members: (Array.isArray(entry?.members) ? entry.members : String(entry?.members || '').split(','))
                .map((name) => String(name).trim()).filter(Boolean)
        })).filter((entry) => entry.name && entry.members.length >= 2);
    }

    const chemistryCatalog = catalogEntries();

    function chemEntries() {
        const selected = selectEntries();
        return selected.length ? selected : chemistryCatalog;
    }

    function matchingChems(selected) {
        if (!selected.length) return [];
        const keys = selected.map(memberKey);
        return chemEntries().filter((entry) => {
            const entryKeys = entry.members.map(memberKey);
            return keys.every((key) => entryKeys.includes(key));
        });
    }

    function exactChem(selected) {
        return matchingChems(selected).find((entry) => sameMemberSet(entry.members, selected) && entry.name) || null;
    }

    function unitEntries() {
        return [...document.querySelectorAll('.unit-checks input[data-members], .unit-chip input[data-members]')]
            .map((input) => ({
                name: (input.closest('label')?.querySelector('span')?.textContent || '').trim(),
                members: String(input.dataset.members || '').split(',').map((name) => name.trim()).filter(Boolean)
            }))
            .filter((entry) => entry.name && entry.members.length >= 2);
    }

    function exactUnit(selected) {
        if (!selected.length) return null;
        return unitEntries().find((entry) => sameMemberSet(entry.members, selected)) || null;
    }

    function memberNamesFrom(root) {
        return [...root.querySelectorAll('.unit-member-chip')].map((chip) => {
            return (chip.querySelector('span')?.textContent || chip.getAttribute('title') || '').trim();
        }).filter(Boolean);
    }

    window.archiveChemistryLabel = function (names) {
        const selected = (Array.isArray(names) ? names : []).map((name) => String(name).trim()).filter(Boolean);
        const exact = exactChem(selected);
        return exact ? exact.name : '';
    };

    window.paintArchiveChemistry = function (membersEl) {
        if (!membersEl) return;
        const names = memberNamesFrom(membersEl);
        const entry = exactChem(names);
        const parent = membersEl.parentElement;
        if (!parent) return;
        parent.querySelector(':scope > .ar-detail-chem')?.remove();
        if (!entry) return;
        const href = entry.href || chemistryCatalog.find(item => sameMemberSet(item.members, names))?.href;
        const label = document.createElement(href ? 'a' : 'span');
        label.className = 'ar-detail-chem';
        label.textContent = entry.name;
        if (href) {
            label.href = href;
            // 케미 상세는 모달로만 연다. href는 새 탭/공유용으로 유지한다.
            label.addEventListener('click', (event) => {
                if (event.defaultPrevented || event.button !== 0) return;
                if (event.metaKey || event.ctrlKey || event.shiftKey || event.altKey) return;
                const match = href.match(/\/about\/chemistry\?(pair|group)=([1-9]\d*)/);
                if (!match) return;
                const open = match[1] === 'group'
                    ? window.openChemistryGroupById
                    : window.openChemistryPairById;
                if (typeof open !== 'function') return;
                event.preventDefault();
                event.stopPropagation();
                // 멤버 필터 반영이 대기 중이면 이 클릭이 페이지 주소를 바꾸지 않게 한다.
                window.clearTimeout(filterTimer);
                filterSeq += 1;
                submitWhenDateCloses = false;
                // 영상 플레이어는 native dialog top layer라 케미 모달이 가려진다. 먼저 닫는다.
                if (typeof window.closeArchiveVideoPlayer === 'function') window.closeArchiveVideoPlayer();
                else {
                    const videoDialog = document.getElementById('archiveVideoPlayer');
                    if (videoDialog?.open) videoDialog.close();
                }
                open(match[2]);
            });
        }
        membersEl.before(label);
    };

    function renderChemMatches(selected) {
        if (!chemMatches) return;
        chemMatches.querySelectorAll('.ar-chem-match').forEach((node) => node.remove());
        const hint = chemMatches.querySelector('[data-chem-hint]');
        const matches = matchingChems(selected);
        const exact = exactChem(selected);
        if (hint) {
            hint.hidden = matches.length > 0;
            hint.textContent = selected.length
                ? '이름 붙은 케미가 없습니다'
                : '멤버를 고르면 케미가 나타납니다';
        }
        matches.forEach((entry) => {
            const button = document.createElement('button');
            button.type = 'button';
            button.className = 'ar-chem-match' + (exact && exact.value === entry.value ? ' is-exact' : '');
            button.dataset.chem = entry.value;
            button.textContent = entry.name;
            button.title = entry.members.join(' × ');
            button.addEventListener('click', () => applyChemistry(entry));
            chemMatches.appendChild(button);
        });
    }

    function applyChemistry(entry) {
        if (!entry) return;
        if (window.MemberPortraitPicker && panel) {
            MemberPortraitPicker.setValues(panel, entry.members);
        }
        if (chem && chem.value !== entry.value) {
            chem.value = entry.value;
        }
        updateMemberToggle(entry.members);
        form?.requestSubmit();
    }

    function updateMemberToggle(values) {
        const selected = values || (window.MemberPortraitPicker && panel
            ? MemberPortraitPicker.selectedValues(panel)
            : []);
        const count = selected.length;
        const exact = exactChem(selected);
        if (chem) {
            if (exact) chem.value = exact.value;
            else if (Array.isArray(values)) chem.value = '';
        }
        if (memberCount) {
            memberCount.hidden = count === 0;
            memberCount.textContent = String(count);
        }
        if (memberLabel) {
            const unit = count > 1 ? exactUnit(selected) : null;
            memberLabel.title = selected.join(', ') || defaultMemberLabel;
            memberLabel.textContent = count === 1
                ? selected[0]
                : (unit ? unit.name : (count ? count + '명' : defaultMemberLabel));
        }
        const folderTitle = folderTitleEl();
        if (folderTitle && !folderTitle.classList.contains('is-solo') && Array.isArray(values)) {
            const unit = exactUnit(selected);
            // 토글·제목에는 케미명 대신 유닛명만 노출. 케미는 매치 칩/상세에서 다룬다.
            folderTitle.textContent = unit ? unit.name : baseFolderTitleText();
        }
        memberToggle?.classList.toggle('has-selection', count > 0);
        memberToggle?.classList.toggle('is-open', Boolean(panel && !panel.hidden));
        memberToggle?.closest('.ar-member-filter')?.classList.toggle('is-filtered', count > 0);
        memberToggle?.closest('.ar-member-filter')?.classList.toggle('is-open', Boolean(panel && !panel.hidden));
        renderChemMatches(selected);
        syncMemberSortOptions();
    }

    function updateResetButton() {
        const reset = form?.querySelector('.ar-reset');
        if (!reset) return;
        // 멤버 선택 패널이 없는 폴더의 숨은 members 값은 폴더 자체를 유지한다.
        const hasSelectedMembers = panel && window.MemberPortraitPicker
            && MemberPortraitPicker.selectedValues(panel).length > 0;
        const query = form.querySelector('[name=q]')?.value.trim();
        const dates = [...form.querySelectorAll('[data-date-filter] input[type="date"]')].some(input => input.value);
        const source = form.querySelector('input[name="source"]')?.value.trim();
        reset.hidden = !(query || hasSelectedMembers || dates || source);
    }

    memberToggle?.addEventListener('click', () => {
        if (!panel) return;
        const willOpen = panel.hidden;
        window.closeArchiveOverlays?.(memberToggle);
        panel.hidden = !willOpen;
        memberToggle.setAttribute('aria-expanded', willOpen ? 'true' : 'false');
        updateMemberToggle();
    });
    form?.querySelector('[data-date-filter]')?.addEventListener('input', updateResetButton);
    form?.querySelector('[data-date-filter]')?.addEventListener('change', updateResetButton);
    let filterTimer = 0;
    let submitWhenDateCloses = false;
    function dateOverlayOpen() {
        return Boolean(document.querySelector('.ar-cal-board:not([hidden]), [data-date-popover]:not([hidden])'));
    }
    function scheduleFilterSubmit() {
        window.clearTimeout(filterTimer);
        filterSeq++;
        if (dateOverlayOpen()) {
            submitWhenDateCloses = true;
            return;
        }
        filterTimer = window.setTimeout(() => {
            if (dateOverlayOpen()) {
                submitWhenDateCloses = true;
                return;
            }
            form?.requestSubmit();
        }, 280);
    }
    form?.querySelector('[name=q]')?.addEventListener('input', () => {
        updateResetButton();
        scheduleFilterSubmit();
    });
    const dateSnapshot = () => ['on', 'from', 'to'].map((name) => {
        const input = form?.querySelector('[data-date-filter] input[name="' + name + '"]');
        return name + '=' + (input ? input.value : '');
    }).join('&');
    let appliedDates = dateSnapshot();
    form?.addEventListener('archive-date-close', () => {
        const next = dateSnapshot();
        const datesChanged = next !== appliedDates;
        if (datesChanged) appliedDates = next;
        if (!datesChanged && !submitWhenDateCloses) return;
        submitWhenDateCloses = false;
        scheduleFilterSubmit();
    });
    let memberFilterReady = false;
    if (window.MemberPortraitPicker && panel) {
        MemberPortraitPicker.bindMultiSelect(panel, {
            onChange: (values) => {
                updateMemberToggle(values);
                if (!memberFilterReady) return;
                updateResetButton();
                scheduleFilterSubmit();
            }
        });
    }
    memberFilterReady = true;
    updateMemberToggle();
    updateResetButton();
    function archiveFilterUrl() {
        // 피커가 있을 때만 members를 다시 심는다. 고정 멤버 폴더는 숨은 input을 유지한다.
        if (window.MemberPortraitPicker && panel) {
            form.querySelectorAll('input[name="members"]').forEach(node => node.remove());
            MemberPortraitPicker.selectedValues(panel).forEach(value => {
                const input = document.createElement('input');
                input.type = 'hidden';
                input.name = 'members';
                input.value = value;
                form.appendChild(input);
            });
        }
        const params = new URLSearchParams();
        new FormData(form).forEach((value, key) => {
            if (String(value).trim() === '') return;
            if (key === 'size' && String(value) === '10') return;
            if (key === 'sort' && String(value) === 'newest') return;
            params.append(key, value);
        });
        const action = form.getAttribute('action') || location.pathname;
        const query = params.toString();
        return query ? action + (action.includes('?') ? '&' : '?') + query : action;
    }
    const sizeSelect = document.getElementById('archivePageSize');
    const filterSize = form?.querySelector('[data-archive-filter-size]');
    function syncArchiveSize(value) {
        if (filterSize) filterSize.value = value;
        if (sizeSelect && sizeSelect.value !== value) sizeSelect.value = value;
    }
    sizeSelect?.addEventListener('change', () => {
        const value = sizeSelect.value || '10';
        syncArchiveSize(value);
        const url = new URL(location.href);
        if (value === '10') url.searchParams.delete('size');
        else url.searchParams.set('size', value);
        url.searchParams.delete('page');
        url.searchParams.delete('go');
        loadArchiveFilter(url.pathname + url.search);
    });
    let filterSeq = 0;
    let pendingFilter;
    let pendingFilterKind = null;
    let usedLiveTabs = false;

    function cancelPendingTabSwitch(kind) {
        if (!pendingFilter || pendingFilterKind !== kind) return;
        filterSeq += 1;
        pendingFilter.abort();
        pendingFilter = undefined;
        pendingFilterKind = null;
    }

    function syncArchiveType(fragment) {
        if (!archivePage || !fragment) return;
        const { kind, dateLabel, homePath, source } = fragment.dataset;
        if (!kind) return;
        const previousKind = archivePage.dataset.archiveKind;
        const video = kind === 'video';
        archivePage.dataset.archiveKind = kind;
        archivePage.dataset.dateLabel = dateLabel;
        form.querySelector('[name=type]').value = kind;
        const search = form.querySelector('[name=q]');
        const searchLabel = video ? '영상 설명 검색' : '사진 설명 검색';
        search.placeholder = searchLabel;
        search.setAttribute('aria-label', searchLabel);
        form.querySelector('[data-date-popover]')?.setAttribute('aria-label', dateLabel);
        const titleSort = sort?.querySelector('option[value=title]');
        if (titleSort) titleSort.hidden = titleSort.disabled = !video;
        const kicker = archivePage.querySelector('.ar-kicker .material-symbols-outlined');
        if (kicker) kicker.textContent = video ? 'play_circle' : 'photo_library';
        const browseLabel = archivePage.querySelector('[data-archive-browse-label]');
        if (browseLabel) browseLabel.textContent = video ? '영상 전체' : '사진 전체';
        for (const addButton of archivePage.querySelectorAll('[data-archive-add]')) {
            addButton.textContent = video ? '영상 추가' : '사진 추가';
        }
        form.querySelector('.ar-reset')?.setAttribute('href', homePath);
        const sourceInput = form.querySelector('[name=source]');
        if (source) {
            const input = sourceInput || document.createElement('input');
            input.type = 'hidden';
            input.name = 'source';
            input.value = source;
            if (!sourceInput) form.append(input);
        } else {
            sourceInput?.remove();
        }
        if (previousKind !== kind) {
            window.closeArchiveVideoPlayer?.();
            const photo = document.querySelector('#archiveDetail:not([hidden]) .ar-detail-close');
            photo?.click();
            document.dispatchEvent(new CustomEvent('archive:type-change', { detail: { kind } }));
        }
    }

    async function loadArchiveFilter(url, push, navigateOnFailure = true, kind = null) {
        const seq = ++filterSeq;
        pendingFilter?.abort();
        const controller = new AbortController();
        pendingFilter = controller;
        pendingFilterKind = kind;
        try {
            const response = await fetch(url, { credentials: 'same-origin', signal: controller.signal, headers: { 'X-Archive-Filter': '1' } });
            if (seq !== filterSeq) return;
            if (!response.ok) throw new Error(String(response.status));
            const doc = new DOMParser().parseFromString(await response.text(), 'text/html');
            if (seq !== filterSeq) return;
            const nextGrid = doc.getElementById('archiveGrid');
            if (!nextGrid) throw new Error('grid');
            const y = window.scrollY;
            const x = window.scrollX;
            const previousKind = archivePage?.dataset.archiveKind;
            syncArchiveType(doc.getElementById('archiveFilterResponse'));
            const kindChanged = previousKind !== archivePage?.dataset.archiveKind;
            grid.setAttribute('aria-label', nextGrid.getAttribute('aria-label') || '아카이브 목록');
            const nextOffset = nextGrid.dataset.numberOffset || '0';
            const gridChanged = grid.innerHTML !== nextGrid.innerHTML || grid.dataset.numberOffset !== nextOffset;
            if (gridChanged) {
                grid.innerHTML = nextGrid.innerHTML;
                grid.dataset.numberOffset = nextOffset;
                numberOffset = Math.max(0, Number(nextOffset) || 0);
                cards = [...grid.querySelectorAll('.ar-card')];
            }
            const nextEmpty = nextGrid.parentElement.querySelector(':scope > .ar-empty');
            const empty = grid.parentElement.querySelector(':scope > .ar-empty');
            if (nextEmpty) {
                if (!empty || empty.textContent !== nextEmpty.textContent) {
                    const imported = document.importNode(nextEmpty, true);
                    if (empty) empty.replaceWith(imported);
                    else grid.after(imported);
                }
            } else {
                empty?.remove();
            }
            const nextPager = doc.querySelector('.ar-pager');
            const pager = document.querySelector('.ar-pager');
            if (nextPager && pager && (kindChanged || pager.innerHTML !== nextPager.innerHTML)) {
                pager.replaceWith(document.importNode(nextPager, true));
            }
            const nextSize = doc.getElementById('archivePageSize');
            if (nextSize) syncArchiveSize(nextSize.value || '10');
            const nextSort = doc.getElementById('archiveSort');
            const sortChanged = nextSort && sort && (kindChanged || sort.value !== nextSort.value);
            if (sortChanged) {
                sort.value = nextSort.value;
                rebuildSortMenu?.();
            }
            if (gridChanged || sortChanged) apply();
            syncFolderTitleFrom(doc);
            const nextHeadline = doc.querySelector('.ar-headline');
            const headline = document.querySelector('.ar-headline');
            if (nextHeadline && headline) {
                const nextColor = nextHeadline.style.getPropertyValue('--folder-color');
                if (nextColor) headline.style.setProperty('--folder-color', nextColor);
                else headline.style.removeProperty('--folder-color');
            }
            for (const selector of ['.ar-type-tabs', '.ar-source-tabs']) {
                const current = document.querySelector(selector);
                const next = doc.querySelector(selector);
                if (current && next) {
                    const hadFocus = current.contains(document.activeElement);
                    const replacement = document.importNode(next, true);
                    current.replaceWith(replacement);
                    if (hadFocus) replacement.querySelector('[aria-current="page"]')?.focus({ preventScroll: true });
                }
            }
            const currentStats = document.getElementById('archiveStats');
            const nextStats = doc.getElementById('archiveStats');
            if (currentStats && nextStats) {
                currentStats.replaceChildren(...[...nextStats.children].map((node) => document.importNode(node, true)));
            }
            updateResetButton();
            const nextUrl = new URL(url, location.href);
            const same = nextUrl.pathname === location.pathname && nextUrl.search === location.search;
            if (push !== false && !same) history.pushState({ archiveLive: true }, '', nextUrl.pathname + nextUrl.search);
            window.scrollTo(x, y);
        } catch (error) {
            if (error.name !== "AbortError" && seq === filterSeq) {
                if (navigateOnFailure) window.location.assign(url);
                else throw error;
            }
        } finally {
            if (pendingFilter === controller) {
                pendingFilter = undefined;
                pendingFilterKind = null;
            }
        }
    }
    form?.addEventListener('submit', (event) => {
        event.preventDefault();
        appliedDates = dateSnapshot();
        submitWhenDateCloses = false;
        // 멤버 다중선택은 패널을 연 채로 필터를 갱신해야 하므로, 열려 있으면 유지한다.
        window.closeArchiveOverlays?.(panel && !panel.hidden ? panel : undefined);
        window.clearTimeout(filterTimer);
        const url = archiveFilterUrl();
        loadArchiveFilter(url);
    });
    document.addEventListener('click', event => {
        const typeTab = event.target.closest('.ar-type-tabs a[data-archive-type]');
        const sourceTab = typeTab ? null : event.target.closest('.ar-source-tabs a[href]');
        const tab = typeTab || sourceTab;
        if (!archivePage || !form || !tab || event.defaultPrevented || event.button !== 0
                || event.metaKey || event.ctrlKey || event.shiftKey || event.altKey) return;
        const tabUrl = sourceTab ? new URL(sourceTab.href, location.href) : null;
        if (tabUrl && tabUrl.origin !== location.origin) return;
        event.preventDefault();
        if (typeTab) {
            if (typeTab.dataset.archiveType === archivePage.dataset.archiveKind) {
                cancelPendingTabSwitch('type');
                return;
            }
            window.clearTimeout(filterTimer);
            appliedDates = dateSnapshot();
            submitWhenDateCloses = false;
            const url = new URL(archiveFilterUrl(), location.href);
            url.searchParams.set('type', typeTab.dataset.archiveType);
            if (typeTab.dataset.archiveType === 'image' && url.searchParams.get('sort') === 'title') url.searchParams.delete('sort');
            usedLiveTabs = true;
            loadArchiveFilter(url.pathname + url.search, undefined, true, 'type');
            return;
        }
        const nextSource = (tabUrl.searchParams.get('source') || '').trim();
        const currentSource = (form.querySelector('[name=source]')?.value || '').trim();
        if (nextSource === currentSource && sourceTab.getAttribute('aria-current') === 'page') {
            cancelPendingTabSwitch('source');
            return;
        }
        window.clearTimeout(filterTimer);
        appliedDates = dateSnapshot();
        submitWhenDateCloses = false;
        const url = new URL(archiveFilterUrl(), location.href);
        if (nextSource) url.searchParams.set('source', nextSource);
        else url.searchParams.delete('source');
        usedLiveTabs = true;
        loadArchiveFilter(url.pathname + url.search, undefined, true, 'source');
    });
    window.addEventListener('popstate', () => {
        if (!form) return;
        if (!usedLiveTabs) {
            window.location.reload();
            return;
        }
        window.clearTimeout(filterTimer);
        const params = new URLSearchParams(location.search);
        for (const name of ['q', 'from', 'to', 'on']) {
            const field = form.querySelector('[name="' + name + '"]');
            if (!field) continue;
            field.value = params.get(name) || '';
            if (name !== 'q') field.dispatchEvent(new Event('input'));
        }
        if (panel) window.MemberPortraitPicker?.setValues(panel, params.getAll('members'));
        updateMemberToggle();
        appliedDates = dateSnapshot();
        submitWhenDateCloses = false;
        loadArchiveFilter(location.pathname + location.search, false);
    });
    /** 추가·수정·삭제 후 전체 reload 대신 그리드만 갱신한다. */
    window.refreshArchiveGrid = function (url) {
        const target = url || (location.pathname + location.search);
        return loadArchiveFilter(target, false);
    };
    window.refreshArchiveSourceTabs = function (sources) {
        const url = new URL(location.href);
        const activeLink = document.querySelector('.ar-source-tabs [aria-current="page"]');
        const code = activeLink && new URL(activeLink.href).searchParams.get('source')?.toLowerCase();
        if (code && !sources.some((source) => source.slug === code)) {
            for (const key of ['source', 'page', 'go']) url.searchParams.delete(key);
            history.replaceState(history.state, '', url.pathname + url.search);
        }
        return loadArchiveFilter(url.pathname + url.search, false, false);
    };
    document.addEventListener('site-admin:change', (event) => {
        const tabs = document.querySelector('[data-source-tabs-admin]');
        if (tabs && (tabs.dataset.sourceTabsAdmin === 'true') !== Boolean(event.detail?.admin)) {
            loadArchiveFilter(location.pathname + location.search, false, false).catch(() => {});
        }
    });
    apply();
})();

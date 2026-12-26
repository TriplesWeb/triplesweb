(function () {
    const form = document.getElementById('mediaFilterForm');
    const sort = document.getElementById('mediaSort');
    const panel = document.getElementById('mediaMemberPanel');
    const toggle = document.getElementById('mediaMemberToggle');
    const label = toggle?.querySelector('[data-member-toggle-label]');
    const memberBox = document.getElementById('mediaMemberInputs');
    const memberCount = document.getElementById('mediaMemberCount');
    const search = form?.querySelector('[name=q]');
    const searchDisclosure = search?.closest('details');
    const searchSummary = searchDisclosure?.querySelector('summary');
    let refreshSavedMedia;
    let refreshAfterNav = async () => {};
    let placeScroll = null;
    let holdPlace = false;

    function rememberPlace() {
        if (document.body.classList.contains('site-modal-open')) return;
        if (document.querySelector('.ar-dialog:not([hidden])')) return;
        placeScroll = window.scrollY;
    }

    const compactMediaQuery = window.matchMedia('(max-width: 760px)');

    const adminToolIds = ['mediaNavOpen', 'mediaTabMove', 'mediaCastOpen', 'mediaAddOpen', 'mediaSocialOpen'];

    function syncAdminMirrors() {
        document.querySelectorAll('[data-media-admin-mirror]').forEach((copy) => {
            const source = document.getElementById(copy.dataset.mediaAdminMirror);
            if (!source) return;
            const pressed = source.getAttribute('aria-pressed');
            if (pressed == null) copy.removeAttribute('aria-pressed');
            else copy.setAttribute('aria-pressed', pressed);
        });
    }

    function mirrorArchiveAdmin(archive) {
        document.querySelectorAll('[data-media-admin-mirror]').forEach((node) => node.remove());
        if (!archive) return;
        const density = archive.querySelector(':scope > .media-cols');
        adminToolIds.forEach((id) => {
            const button = document.getElementById(id);
            if (!button) return;
            const copy = button.cloneNode(true);
            copy.removeAttribute('id');
            copy.dataset.mediaAdminMirror = id;
            copy.addEventListener('click', () => button.click());
            if (density) density.before(copy);
            else archive.append(copy);
        });
    }

    function placeSearchAdmin() {
        const desktop = !compactMediaQuery.matches;
        if (searchDisclosure && desktop && !searchDisclosure.open) searchDisclosure.open = true;
        const shorts = document.querySelector('[data-media-shorts-tools]');
        const archive = document.querySelector('[data-media-archive-tools]');
        const slot = shorts || archive;
        const home = document.querySelector('.media-intro__actions');
        const target = desktop && slot ? slot : home;
        if (!target) return;
        const density = target.querySelector(':scope > .media-cols');
        adminToolIds.forEach((id) => {
            const button = document.getElementById(id);
            if (!button || button.parentElement === target) return;
            if (density) density.before(button);
            else target.append(button);
        });
        mirrorArchiveAdmin(desktop && shorts && archive ? archive : null);
    }

    function parkArchiveTools() {
        const home = document.querySelector('.media-intro__actions');
        if (!home) return;
        adminToolIds.forEach((id) => {
            const button = document.getElementById(id);
            if (button && button.parentElement !== home) home.append(button);
        });
        document.querySelectorAll('[data-media-admin-mirror]').forEach((node) => node.remove());
    }

    searchDisclosure?.addEventListener('toggle', () => {
        if (!compactMediaQuery.matches) {
            if (!searchDisclosure.open) searchDisclosure.open = true;
            return;
        }
        if (searchDisclosure.open && document.activeElement === searchSummary) {
            search.focus({ preventScroll: true });
        }
    });
    searchDisclosure?.addEventListener('keydown', (event) => {
        if (event.key !== 'Escape' || !searchDisclosure.open || !compactMediaQuery.matches) return;
        event.stopPropagation();
        searchDisclosure.open = false;
        searchSummary.focus();
    });

    function revealMediaTab(scroller) {
        const current = scroller.querySelector(':scope > [aria-current="page"]');
        if (!current) return;
        const row = scroller.getBoundingClientRect();
        const item = current.getBoundingClientRect();
        if (item.left >= row.left - 1 && item.right <= row.right + 1) return;
        scroller.scrollLeft += item.left - row.left - (row.width - item.width) / 2;
    }

    function positionSubtabMenu() {
        const menu = document.getElementById('mediaSubtabMenu');
        const trigger = document.querySelector('.media-tabs [aria-controls="mediaSubtabMenu"]');
        if (!menu || menu.hidden || !trigger) return;
        const bar = menu.parentElement.getBoundingClientRect();
        const tab = trigger.getBoundingClientRect();
        const left = Math.min(Math.max(0, tab.left - bar.left), Math.max(0, bar.width - menu.offsetWidth));
        menu.style.marginInlineStart = left + 'px';
    }

    function setSubtabMenu(open, returnFocus = false) {
        const menu = document.getElementById('mediaSubtabMenu');
        const trigger = document.querySelector('.media-tabs [aria-controls="mediaSubtabMenu"]');
        if (!menu) return;
        if (!trigger) {
            if (!open) {
                menu.classList.remove('is-open');
                menu.hidden = true;
            }
            return;
        }
        const reduce = window.matchMedia('(prefers-reduced-motion: reduce)').matches;
        trigger.setAttribute('aria-expanded', String(open));
        if (open) {
            menu.hidden = false;
            positionSubtabMenu();
            revealMediaTab(menu);
            if (reduce) menu.classList.add('is-open');
            else {
                menu.classList.remove('is-open');
                void menu.offsetHeight;
                menu.classList.add('is-open');
            }
        } else if (reduce || menu.hidden) {
            menu.classList.remove('is-open');
            menu.hidden = true;
        } else {
            menu.classList.remove('is-open');
            const finish = (event) => {
                if (event && (event.target !== menu || event.propertyName !== 'max-height')) return;
                if (menu.classList.contains('is-open')) return;
                menu.hidden = true;
                menu.removeEventListener('transitionend', finish);
            };
            menu.addEventListener('transitionend', finish);
            window.setTimeout(finish, 240);
        }
        if (returnFocus) trigger.focus({ preventScroll: true });
    }

    function subsectionChoicesFor(tab) {
        const node = document.getElementById('mediaNavChoices');
        if (!node) return [];
        try {
            const choices = JSON.parse(node.textContent || '{}');
            return choices[tab] || [];
        } catch (_) {
            return [];
        }
    }

    function mediaInitial() {
        return !!document.querySelector('main.media-shell')?.hasAttribute('data-media-initial');
    }

    function showHoverSubtabs(link) {
        if (!mediaInitial() || !link?.hasAttribute('data-media-subtab-trigger')) return;
        const tab = new URL(link.getAttribute('href'), location.href).searchParams.get('tab');
        const choices = subsectionChoicesFor(tab);
        if (!tab || !choices.length) return;
        const bar = link.closest('.media-tab-bar');
        if (!bar) return;
        let menu = document.getElementById('mediaSubtabMenu');
        if (!menu) {
            menu = document.createElement('div');
            menu.id = 'mediaSubtabMenu';
            menu.className = 'header-dropdown media-subtabs';
            menu.hidden = true;
            menu.setAttribute('role', 'group');
            bar.append(menu);
        }
        if (link.getAttribute('aria-expanded') === 'true' && link.hasAttribute('aria-controls') &&
            menu.querySelector('a')) {
            paintSubtabSelection();
            return;
        }
        document.querySelectorAll('.media-tabs [aria-controls="mediaSubtabMenu"]').forEach((node) => {
            if (node !== link) node.removeAttribute('aria-controls');
        });
        document.querySelectorAll('.media-tabs [aria-expanded="true"]').forEach((node) => {
            if (node !== link) node.setAttribute('aria-expanded', 'false');
        });
        link.setAttribute('aria-controls', 'mediaSubtabMenu');
        const param = link.dataset.mediaSubParam || 'sub';
        menu.setAttribute('aria-label', link.textContent.trim());
        menu.replaceChildren();
        const whole = document.createElement('a');
        whole.className = 'site-section-tab';
        whole.href = '/media/official?tab=' + encodeURIComponent(tab);
        whole.textContent = '전체';
        menu.append(whole);
        choices.forEach((sub) => {
            const item = document.createElement('a');
            item.className = 'site-section-tab';
            item.href = '/media/official?tab=' + encodeURIComponent(tab) + '&' + param + '=' + encodeURIComponent(sub.key);
            if (sub.color) {
                item.dataset.mediaColor = sub.color;
                item.style.setProperty('--media-nav-color', sub.color);
            }
            item.textContent = sub.label;
            menu.append(item);
        });
        setSubtabMenu(true);
        paintSubtabSelection();
    }

    function paintSubtabSelection(href) {
        const menu = document.getElementById('mediaSubtabMenu');
        if (!menu) return;
        const current = new URL(href || location.href, location.href);
        const tab = current.searchParams.get('tab') || 'all';
        const names = ['sub', 'era', 'shortsCategory'];
        const selected = new Map(names.map((name) => [name, new Set(current.searchParams.getAll(name))]));
        const any = [...selected.values()].some((set) => set.size > 0);
        menu.querySelectorAll('a').forEach((link) => {
            const url = new URL(link.getAttribute('href'), location.href);
            if ((url.searchParams.get('tab') || 'all') !== tab) {
                link.classList.remove('is-active');
                link.removeAttribute('aria-current');
                link.removeAttribute('aria-pressed');
                return;
            }
            const param = names.find((name) => url.searchParams.has(name));
            const key = param ? url.searchParams.get(param) : '';
            const on = param ? selected.get(param).has(key) : !any;
            link.classList.toggle('is-active', on);
            if (on && (!param || selected.get(param).size === 1)) link.setAttribute('aria-current', 'page');
            else link.removeAttribute('aria-current');
            if (on && param && selected.get(param).size > 1) link.setAttribute('aria-pressed', 'true');
            else link.removeAttribute('aria-pressed');
        });
    }

    function openSubtabTab() {
        const menu = document.getElementById('mediaSubtabMenu');
        if (!menu || menu.hidden || !menu.classList.contains('is-open')) return '';
        const trigger = document.querySelector('.media-tabs [aria-controls="mediaSubtabMenu"]');
        if (!trigger) return '';
        return new URL(trigger.getAttribute('href'), location.href).searchParams.get('tab') || '';
    }

    function restoreSubtabs(tab) {
        if (!tab) return;
        if (mediaInitial()) {
            const link = [...document.querySelectorAll('nav.media-tabs a[data-media-subtab-trigger]')].find((item) =>
                new URL(item.getAttribute('href'), location.href).searchParams.get('tab') === tab);
            if (link) {
                link.removeAttribute('aria-controls');
                link.setAttribute('aria-expanded', 'false');
                showHoverSubtabs(link);
            }
            return;
        }
        const trigger = document.querySelector('nav.media-tabs [aria-controls="mediaSubtabMenu"]');
        const current = new URL(trigger?.getAttribute('href') || location.href, location.href).searchParams.get('tab');
        if (current === tab) setSubtabMenu(true);
    }

    document.addEventListener('mouseover', (event) => {
        const link = event.target.closest?.('nav.media-tabs > a.site-section-tab');
        if (!link) return;
        if (!link.hasAttribute('data-media-subtab-trigger')) {
            setSubtabMenu(false);
            return;
        }
        if (!mediaInitial()) return;
        if (subtabMenuIsOpen()) {
            const openTab = openSubtabTab();
            const nextTab = new URL(link.getAttribute('href'), location.href).searchParams.get('tab');
            if (openTab && nextTab && openTab !== nextTab) return;
        }
        showHoverSubtabs(link);
    });

    function subtabMenuIsOpen() {
        const menu = document.getElementById('mediaSubtabMenu');
        return !!(menu && !menu.hidden && menu.classList.contains('is-open'));
    }

    function keepOpenSubtabMenu(tabBar, nextTabBar) {
        const liveMenu = tabBar.querySelector('#mediaSubtabMenu');
        const nextMenu = nextTabBar.querySelector('#mediaSubtabMenu');
        const liveNav = tabBar.querySelector('nav.media-tabs');
        const nextNav = nextTabBar.querySelector('nav.media-tabs');
        if (!liveMenu || liveMenu.hidden || !liveNav || !nextNav) return false;
        const pinned = openSubtabTab();
        if (!nextMenu && !pinned) return false;
        liveNav.replaceWith(document.importNode(nextNav, true));
        if (nextMenu) {
            liveMenu.className = nextMenu.className;
            liveMenu.setAttribute('aria-label', nextMenu.getAttribute('aria-label') || '');
            liveMenu.replaceChildren(...[...nextMenu.childNodes].map((node) => document.importNode(node, true)));
        } else {
            const link = [...tabBar.querySelectorAll('nav.media-tabs a[data-media-subtab-trigger]')].find((item) =>
                new URL(item.getAttribute('href'), location.href).searchParams.get('tab') === pinned);
            if (!link) return false;
            link.setAttribute('aria-controls', 'mediaSubtabMenu');
        }
        liveMenu.classList.add('is-open');
        liveMenu.hidden = false;
        tabBar.querySelector('nav.media-tabs [aria-controls="mediaSubtabMenu"]')?.setAttribute('aria-expanded', 'true');
        return true;
    }

    function placeMediaLayout() {
        const nav = document.querySelector('nav.media-tabs');
        if (nav) revealMediaTab(nav);
        positionSubtabMenu();
        const preview = document.querySelector('.media-shorts.is-preview');
        const more = preview?.querySelector('.media-shorts__more');
        if (!more) return;
        if (compactMediaQuery.matches) {
            const head = preview.querySelector('.media-shorts__head');
            if (head && more.parentElement !== head) head.appendChild(more);
        } else {
            const grid = preview.querySelector('.media-shorts__grid');
            if (grid && grid.nextElementSibling !== more) grid.after(more);
        }
    }

    placeMediaLayout();
    placeSearchAdmin();
    compactMediaQuery.addEventListener('change', () => {
        placeSearchAdmin();
        placeMediaLayout();
    });
    window.addEventListener('resize', positionSubtabMenu);
    document.addEventListener('scroll', (event) => {
        if (event.target.matches?.('nav.media-tabs')) positionSubtabMenu();
    }, true);
    document.addEventListener('keydown', (event) => {
        const menu = document.querySelector('#mediaSubtabMenu:not([hidden])');
        if (!menu) return;
        if (event.key === 'Escape' && event.target.closest?.('.media-tab-bar')) {
            event.preventDefault();
            setSubtabMenu(false, true);
        } else if (event.key === 'ArrowDown' && event.target.matches?.('[aria-controls="mediaSubtabMenu"]')) {
            event.preventDefault();
            (menu.querySelector('[aria-current="page"]') || menu.querySelector('a'))?.focus();
        }
    });

    function selectedMembers() {
        if (!window.MemberPortraitPicker || !panel) return [];
        return MemberPortraitPicker.selectedValues(panel);
    }

    function memberKey() {
        return selectedMembers().join('\n');
    }

    function paintMembers() {
        const values = selectedMembers();
        toggle?.closest('.ar-member-filter')?.classList.toggle('is-filtered', values.length > 0);
        if (memberBox) {
            memberBox.replaceChildren();
            values.forEach((name) => {
                const input = document.createElement('input');
                input.type = 'hidden';
                input.name = 'members';
                input.value = name;
                memberBox.appendChild(input);
            });
        }
        if (window.MemberSelectionSummary) {
            MemberSelectionSummary.paintToggle(toggle, memberCount, values, '멤버 선택');
        } else {
            const count = values.length;
            if (label) label.textContent = count === 0 ? '멤버 선택' : count === 1 ? values[0] : count + '명';
            if (memberCount) {
                memberCount.hidden = count === 0;
                memberCount.textContent = String(count);
            }
            toggle?.classList.toggle('has-selection', count > 0);
        }
    }

    function enhanceSort(select, ariaLabel) {
        const control = select?.closest('.ar-sort-control');
        if (!select || !control || control.classList.contains('is-enhanced')) return;
        control.classList.add('is-enhanced');
        select.setAttribute('aria-hidden', 'true');
        select.tabIndex = -1;
        const trigger = document.createElement('button');
        trigger.type = 'button';
        trigger.className = 'ar-sort-trigger';
        trigger.setAttribute('aria-haspopup', 'listbox');
        trigger.setAttribute('aria-controls', select.id + 'Menu');
        trigger.setAttribute('aria-expanded', 'false');
        trigger.setAttribute('aria-label', ariaLabel || select.getAttribute('aria-label') || '정렬');
        const menu = document.createElement('div');
        menu.className = 'ar-sort-menu';
        menu.hidden = true;
        menu.setAttribute('role', 'listbox');
        function sync() {
            const selected = [...select.options].find((option) => option.value === select.value);
            trigger.textContent = selected ? selected.textContent.trim() : '';
            [...menu.querySelectorAll('.ar-sort-option')].forEach((option) => {
                option.setAttribute('aria-selected', option.dataset.value === select.value ? 'true' : 'false');
            });
        }
        function setOpen(open) {
            menu.hidden = !open;
            trigger.setAttribute('aria-expanded', open ? 'true' : 'false');
        }
        function fill() {
            menu.replaceChildren();
            [...select.options].forEach((option) => {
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
                });
                menu.appendChild(item);
            });
            sync();
        }
        fill();
        select.addEventListener('media-options', fill);
        trigger.addEventListener('click', () => {
            const willOpen = menu.hidden;
            window.closeArchiveOverlays?.(trigger);
            setOpen(willOpen);
        });
        select.after(trigger);
        control.appendChild(menu);
    }

    function enhanceArchiveCols(select) {
        const root = select?.closest('[data-media-cols-filter]');
        if (!select || !root) return;
        if (root.classList.contains('is-enhanced')) {
            select.dispatchEvent(new Event('media-cols-sync'));
            return;
        }
        root.classList.add('is-enhanced');
        select.setAttribute('aria-hidden', 'true');
        select.tabIndex = -1;
        const trigger = document.createElement('button');
        trigger.type = 'button';
        trigger.className = 'media-cols-trigger';
        trigger.setAttribute('data-media-cols-toggle', '');
        trigger.setAttribute('aria-haspopup', 'listbox');
        trigger.setAttribute('aria-controls', select.id + 'Menu');
        trigger.setAttribute('aria-expanded', 'false');
        const menu = document.createElement('div');
        menu.className = 'media-cols-menu';
        menu.hidden = true;
        menu.setAttribute('data-media-cols-menu', '');
        menu.setAttribute('role', 'listbox');
        menu.setAttribute('aria-label', '한 줄에 볼 영상 수');
        function sync() {
            const selected = [...select.options].find((option) => option.value === select.value) || select.options[0];
            trigger.textContent = selected ? selected.textContent.trim() : '';
            trigger.setAttribute('aria-label', select.getAttribute('aria-label') || '한 줄에 볼 영상 수');
            [...menu.querySelectorAll('.media-cols-option')].forEach((option) => {
                const on = option.dataset.value === select.value;
                option.classList.toggle('is-active', on);
                option.setAttribute('aria-selected', on ? 'true' : 'false');
            });
        }
        function setOpen(open) {
            menu.hidden = !open;
            root.classList.toggle('is-open', open);
            trigger.setAttribute('aria-expanded', open ? 'true' : 'false');
        }
        function fill() {
            menu.replaceChildren();
            [...select.options].forEach((option) => {
                const item = document.createElement('button');
                item.type = 'button';
                item.className = 'media-cols-option';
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
                });
                menu.appendChild(item);
            });
            sync();
        }
        fill();
        select.addEventListener('media-cols-sync', sync);
        trigger.addEventListener('click', () => {
            const willOpen = menu.hidden;
            window.closeArchiveOverlays?.(trigger);
            setOpen(willOpen);
        });
        select.after(trigger);
        root.appendChild(menu);
    }

    const COLS_KEY = 'triples-media-archive-cols';
    const archiveGrid = document.querySelector('.media-grid');
    const serverHasFiveColumns = archiveGrid?.dataset.cols === '5';
    const requestedCols = new URLSearchParams(location.search).get('cols');
    const storedCols = readLocal(COLS_KEY);
    let selectedCols = ['3', '4', '5'].includes(requestedCols) ? requestedCols
        : (storedCols === '4' || storedCols === '5' ? storedCols : '3');
    function paintMediaCols() {
        const cols = selectedCols;
        document.querySelectorAll('.media-grid').forEach((grid) => {
            grid.dataset.cols = cols;
        });
        document.querySelectorAll('[data-media-cols-select]').forEach((select) => {
            if (select.value !== cols) select.value = cols;
            select.setAttribute('aria-label', '한 줄에 볼 영상 수, 현재 ' + cols + '줄');
            enhanceArchiveCols(select);
        });
    }
    document.addEventListener('change', (event) => {
        const select = event.target.closest?.('[data-media-cols-select]');
        if (!select) return;
        const cols = select.value;
        if (cols !== '3' && cols !== '4' && cols !== '5') return;
        const pageSizeChanged = (cols === '5') !== (selectedCols === '5');
        selectedCols = cols;
        writeLocal(COLS_KEY, cols);
        paintMediaCols();
        if (pageSizeChanged) form?.dispatchEvent(new Event('media-page-size-change'));
    });
    paintMediaCols();

    if (form && sort) {
        function dateSnapshot() {
            return ['from', 'to'].map((name) => {
                const input = form.querySelector('[data-date-filter] input[name="' + name + '"]');
                return name + '=' + (input ? input.value : '');
            }).join('&');
        }

        let appliedDates = dateSnapshot();
        let appliedMembers = memberKey();
        let composing = false;
        let filterTimer = 0;
        let resultsRequest = null;
        let revisionRequest = false;
        let revision = form.closest('.media-shell')?.dataset.catalogRevision || '';
        history.scrollRestoration = 'manual';
        enhanceSort(sort, '정렬');
        sort.addEventListener('change', scheduleResults);

        function filterUrl() {
            paintMembers();
            const params = new URLSearchParams();
            new FormData(form).forEach((value, key) => {
                if (String(value).trim() === '') return;
                params.append(key, value);
            });
            const action = form.getAttribute('action') || '/media/official';
            const query = params.toString();
            return query ? action + (action.includes('?') ? '&' : '?') + query : action;
        }

        function withLiveFilters(href) {
            const url = new URL(href, location.href);
            const live = new URL(filterUrl(), location.href);
            ['q', 'sort', 'from', 'to', 'members'].forEach((name) => {
                url.searchParams.delete(name);
                live.searchParams.getAll(name).forEach((value) => {
                    if (String(value).trim() !== '') url.searchParams.append(name, value);
                });
            });
            return url.pathname + url.search;
        }

        function swapSection(currentShell, nextShell, className) {
            const current = currentShell.querySelector('section.' + className);
            const next = nextShell.querySelector('section.' + className);
            if (current && next) {
                current.replaceWith(document.importNode(next, true));
                return;
            }
            if (current) {
                current.remove();
                return;
            }
            if (!next) return;
            const imported = document.importNode(next, true);
            const filters = currentShell.querySelector('section.media-filters');
            const feature = currentShell.querySelector('section.media-feature');
            const shorts = currentShell.querySelector('section.media-shorts');
            if (className === 'media-feature' && filters) filters.after(imported);
            else if (className === 'media-shorts') (feature || filters)?.after(imported);
            else if (className === 'media-archive') (shorts || feature || filters)?.after(imported);
        }

        const listingParams = ['tab', 'sub', 'era', 'shortsCategory', 'kind', 'cols'];
        const listingInputs = listingParams.map(name => 'input[name=' + name + ']').join(',');

        function syncFilters(nextForm, syncValues) {
            if (!nextForm) return;
            // 같은 이름의 하위 탭이 여러 개일 수 있으므로 응답의 선택 목록으로 통째로 교체한다.
            form.querySelectorAll(listingInputs).forEach(input => input.remove());
            form.prepend(...Array.from(nextForm.querySelectorAll(listingInputs), input => document.importNode(input, true)));
            const reset = form.querySelector('.ar-reset');
            const nextReset = nextForm.querySelector('.ar-reset');
            if (reset && nextReset) {
                reset.setAttribute('href', nextReset.getAttribute('href'));
                reset.hidden = nextReset.hidden;
            }
            const dateLabel = form.querySelector('[data-date-toggle] .truncate');
            const nextDateLabel = nextForm.querySelector('[data-date-toggle] .truncate');
            if (dateLabel && nextDateLabel) {
                dateLabel.textContent = nextDateLabel.textContent;
                dateLabel.closest('[data-date-filter]').classList.toggle('is-filtered',
                    nextDateLabel.closest('[data-date-filter]').classList.contains('is-filtered'));
            }
            if (!syncValues) return;
            if (search) {
                const query = nextForm.elements.namedItem('q')?.value || '';
                if (search.value !== query && searchDisclosure) searchDisclosure.open = !!query;
                search.value = query;
            }
            sort.value = nextForm.elements.namedItem('sort')?.value || 'latest';
            sort.dispatchEvent(new Event('media-options'));
            const dates = ['from', 'to'].map((name) => form.elements.namedItem(name)).filter(Boolean);
            dates.forEach((input) => { input.value = nextForm.elements.namedItem(input.name)?.value || ''; });
            appliedDates = dateSnapshot();
            dates.forEach((input) => input.dispatchEvent(new Event('input', { bubbles: true })));
            const names = [...nextForm.querySelectorAll('[name=members]')].map((input) => input.value);
            if (panel) window.MemberPortraitPicker?.setValues(panel, names);
            appliedMembers = memberKey();
            paintMembers();
        }

        function formValues(target, name) {
            if (!target) return [];
            return new FormData(target).getAll(name).map((value) => String(value)).filter((value) => value.trim() !== '');
        }

        async function applyResults(nextHref, { pager = false, replace = false, preserve = false,
                fromHistory = false, scrollY = null, background = false, focusTabs = false, listingOnly = false,
                openSubtabs = false, keepSubtabs = false, keepFilters = false } = {}) {
            window.clearTimeout(filterTimer);
            filterTimer = 0;
            const pinnedTab = keepSubtabs ? openSubtabTab() : '';
            resultsRequest?.abort();
            const request = new AbortController();
            resultsRequest = request;
            const nextUrl = new URL(nextHref || filterUrl(), location.href);
            if (!nextHref) {
                const live = new URL(location.href);
                ['tab', 'sub', 'era', 'shortsCategory'].forEach((name) => {
                    if (nextUrl.searchParams.has(name) || !live.searchParams.has(name)) return;
                    live.searchParams.getAll(name).forEach((value) => nextUrl.searchParams.append(name, value));
                });
            }
            if (!preserve && !fromHistory) {
                if (nextUrl.searchParams.get('tab') !== 'shorts' && selectedCols === '5') nextUrl.searchParams.set('cols', '5');
                else nextUrl.searchParams.delete('cols');
            }
            const shell = form.closest('.media-shell');
            const y = scrollY ?? (preserve && !background && placeScroll != null ? placeScroll : window.scrollY);
            if (!background) shell?.setAttribute('aria-busy', 'true');
            try {
                const fetchUrl = new URL(nextUrl);
                fetchUrl.searchParams.set('partial', '1');
                const response = await fetch(fetchUrl.pathname + fetchUrl.search, {
                    credentials: 'same-origin', cache: 'no-store', signal: request.signal,
                    siteFeedbackSilent: background,
                    headers: listingOnly || background ? { 'X-Media-Keep-Page': '1' } : undefined
                });
                if (!response.ok) throw new Error(String(response.status));
                const html = await response.text();
                if (request.signal.aborted || (background && !canRefreshInBackground())) return;
                const doc = new DOMParser().parseFromString(html, 'text/html');
                const nextShell = doc.querySelector('main.media-shell');
                if (!shell || !nextShell) throw new Error('shell');
                const nextForm = nextShell.querySelector('#mediaFilterForm');
                const sameListing = listingOnly && nextForm && listingParams.every((name) =>
                    formValues(form, name).join('\0') === formValues(nextForm, name).join('\0'));
                if (nextForm) {
                    const hadTab = nextUrl.searchParams.has('tab');
                    for (const name of listingParams) {
                        const values = formValues(nextForm, name);
                        if (values.length > 1) {
                            nextUrl.searchParams.delete(name);
                            values.forEach((value) => nextUrl.searchParams.append(name, value));
                            continue;
                        }
                        const nextValue = values[0];
                        if (nextValue && (name !== 'tab' || hadTab)) nextUrl.searchParams.set(name, nextValue);
                        else nextUrl.searchParams.delete(name);
                    }
                }
                if (nextShell.dataset.currentPage) {
                    shell.dataset.currentPage = nextShell.dataset.currentPage;
                    if (nextShell.dataset.currentPage === '1') nextUrl.searchParams.delete('page');
                    else nextUrl.searchParams.set('page', nextShell.dataset.currentPage);
                }
                const hasFeature = !!shell.querySelector('.media-feature');
                const needsFeature = !!nextShell.querySelector('.media-feature');
                if (hasFeature !== needsFeature) {
                    swapSection(shell, nextShell, 'media-feature');
                    capturePlaylist();
                }
                parkArchiveTools();
                swapSection(shell, nextShell, 'media-shorts');
                swapSection(shell, nextShell, 'media-archive');
                placeSearchAdmin();
                let keptSubtabs = false;
                if (!sameListing) {
                    const tabBar = shell.querySelector('.media-tab-bar');
                    const nextTabBar = nextShell.querySelector('.media-tab-bar');
                    if (tabBar && nextTabBar) {
                        keptSubtabs = openSubtabs && keepOpenSubtabMenu(tabBar, nextTabBar);
                        if (!keptSubtabs) tabBar.replaceWith(document.importNode(nextTabBar, true));
                    }
                    const choices = document.getElementById('mediaNavChoices');
                    const nextChoices = doc.getElementById('mediaNavChoices');
                    if (choices && nextChoices) choices.textContent = nextChoices.textContent;
                    syncFormTabs();
                    syncFilters(nextForm, !!nextHref && !preserve && !keepFilters && (focusTabs || fromHistory));
                }
                placeMediaLayout();
                const tabNow = nextUrl.searchParams.get('tab') || 'all';
                const keepInitialHover = shell.hasAttribute('data-media-initial') &&
                    (tabNow === 'all' || openSubtabs || keepSubtabs);
                if (keepInitialHover) shell.setAttribute('data-media-initial', '');
                else shell.removeAttribute('data-media-initial');
                if (openSubtabs && !keptSubtabs) setSubtabMenu(true);
                else if (keptSubtabs) positionSubtabMenu();
                else if (pinnedTab) restoreSubtabs(pinnedTab);
                const catalog = document.getElementById('mediaCatalog');
                const nextCatalog = doc.getElementById('mediaCatalog');
                if (catalog && nextCatalog) {
                    catalog.textContent = nextCatalog.textContent;
                    reloadCatalog();
                }
                if (hasFeature !== needsFeature || readPlaylist().some((item) => isSocialKey(item.youtubeId))) renderPlaylist();
                const nextRevision = nextShell.dataset.catalogRevision;
                if (nextRevision && nextRevision !== revision) {
                    revision = nextRevision;
                    shell.dataset.catalogRevision = revision;
                    pickRows = null;
                    pickRowsPending = null;
                }
                upgradeStills();
                const url = nextUrl.pathname + nextUrl.search;
                if (url !== location.pathname + location.search) {
                    if (replace || preserve || fromHistory) history.replaceState(history.state, '', url);
                    else {
                        history.replaceState({ ...history.state, mediaScroll: window.scrollY }, '');
                        history.pushState({}, '', url);
                    }
                }
                if (fromHistory && nextUrl.searchParams.get('tab') !== 'shorts') {
                    selectedCols = nextUrl.searchParams.get('cols') === '5' ? '5' : (storedCols === '4' ? '4' : '3');
                }
                paintMediaCols();
                paintTabMove();
                paintSubtabSelection(nextUrl.href);
                if (focusTabs) {
                    const active = shell.querySelector('nav.media-tabs > [aria-current="page"]');
                    active?.focus({ preventScroll: true });
                }
                if (pager) {
                    const section = shell.querySelector('.media-archive') || shell.querySelector('.media-shorts');
                    section?.scrollIntoView({ block: 'start' });
                }
                else window.scrollTo(0, y);
                if (preserve && !background) placeScroll = null;
            } catch (error) {
                if (request.signal.aborted || background) return;
                if (preserve) throw error;
                if (fromHistory) window.location.reload();
                else window.location.assign(nextUrl.pathname + nextUrl.search);
            } finally {
                if (resultsRequest === request) {
                    resultsRequest = null;
                    shell?.removeAttribute('aria-busy');
                }
            }
        }

        refreshSavedMedia = () => applyResults(location.href, { preserve: true, listingOnly: true, keepSubtabs: true });
        refreshAfterNav = (tabs) => applyResults(navQuery(tabs), { preserve: true });

        function navQuery(tabs) {
            const url = new URL(location.href);
            const tab = url.searchParams.get('tab') || 'all';
            const known = !tabs || tab === 'all' || tabs.some((item) => item.key === tab);
            if (!known) {
                url.searchParams.set('tab', 'all');
                ['sub', 'era', 'shortsCategory'].forEach((name) => url.searchParams.delete(name));
            } else {
                const def = (tabs || []).find((item) => item.key === tab);
                const keys = new Set((def?.subsections || []).map((sub) => sub.key));
                ['sub', 'era', 'shortsCategory'].forEach((name) => {
                    const values = url.searchParams.getAll(name);
                    url.searchParams.delete(name);
                    values.forEach((value) => {
                        if (value && !(def && !keys.has(value))) url.searchParams.append(name, value);
                    });
                });
            }
            return url.pathname + url.search;
        }

        const tabMoveBtn = document.getElementById('mediaTabMove');
        const tabMoveBar = document.getElementById('mediaTabMoveBar');
        const tabMoveAll = document.getElementById('mediaTabMoveAll');
        const tabMoveClear = document.getElementById('mediaTabMoveClear');
        const tabMoveCount = document.getElementById('mediaTabMoveCount');
        const tabMoveSelect = document.getElementById('mediaTabMoveSelect');
        const tabMoveApply = document.getElementById('mediaTabMoveApply');
        const tabMoveCancel = document.getElementById('mediaTabMoveCancel');
        const tabMoveSelected = new Set();
        let tabMoveActive = false;
        let tabMoveApplying = false;

        function visibleMoveCards() {
            return [...document.querySelectorAll('main.media-shell article.media-card, main.media-shell article.media-short')]
                .filter((card) => card.getClientRects().length > 0);
        }

        function paintTabMove() {
            if (!tabMoveBar) return;
            document.querySelector('main.media-shell')?.classList.toggle('is-tab-move', tabMoveActive);
            document.querySelectorAll('article.media-card, article.media-short').forEach((card) => {
                const id = card.querySelector('[data-ytid]')?.getAttribute('data-ytid') || '';
                card.classList.toggle('is-tab-selected', !!(id && tabMoveSelected.has(id)));
            });
            if (tabMoveCount) tabMoveCount.textContent = tabMoveSelected.size + '개 선택';
            if (tabMoveApply) tabMoveApply.disabled = tabMoveApplying || tabMoveSelected.size === 0 || !tabMoveSelect?.value;
        }

        function fillTabMoveOptions() {
            if (!tabMoveSelect) return;
            const current = tabMoveSelect.value;
            tabMoveSelect.replaceChildren();
            const blank = document.createElement('option');
            blank.value = '';
            blank.textContent = '탭 선택';
            tabMoveSelect.append(blank);
            document.querySelectorAll('nav.media-tabs > a.site-section-tab').forEach((link) => {
                const key = new URL(link.getAttribute('href'), location.href).searchParams.get('tab') || '';
                if (!key || key === 'all') return;
                const option = document.createElement('option');
                option.value = key;
                option.textContent = link.textContent.trim();
                tabMoveSelect.append(option);
            });
            const values = [...tabMoveSelect.options].map((option) => option.value);
            tabMoveSelect.value = values.includes(current) ? current : '';
            paintMoveSubs();
        }

        function paintMoveSubs() {
            const field = document.getElementById('mediaTabMoveSubField');
            const sub = document.getElementById('mediaTabMoveSub');
            if (!field || !sub) return;
            const choices = subsectionChoicesFor(tabMoveSelect?.value || '');
            const current = sub.value;
            sub.replaceChildren();
            const all = document.createElement('option');
            all.value = '';
            all.textContent = '전체';
            sub.append(all);
            choices.forEach((choice) => {
                const option = document.createElement('option');
                option.value = choice.key;
                option.textContent = choice.label;
                sub.append(option);
            });
            const show = choices.length > 0;
            field.hidden = !show;
            sub.hidden = !show;
            sub.disabled = !show;
            sub.value = choices.some((choice) => choice.key === current) ? current : '';
        }

        function enterTabMove() {
            tabMoveActive = true;
            tabMoveSelected.clear();
            tabMoveBtn?.setAttribute('aria-pressed', 'true');
            syncAdminMirrors();
            if (tabMoveBar) tabMoveBar.hidden = false;
            fillTabMoveOptions();
            paintTabMove();
        }

        function exitTabMove() {
            tabMoveActive = false;
            tabMoveApplying = false;
            tabMoveSelected.clear();
            tabMoveBtn?.setAttribute('aria-pressed', 'false');
            syncAdminMirrors();
            if (tabMoveBar) tabMoveBar.hidden = true;
            if (tabMoveSelect) tabMoveSelect.value = '';
            paintMoveSubs();
            paintTabMove();
        }

        tabMoveBtn?.addEventListener('click', () => (tabMoveActive ? exitTabMove() : enterTabMove()));
        tabMoveCancel?.addEventListener('click', exitTabMove);
        tabMoveAll?.addEventListener('click', () => {
            visibleMoveCards().forEach((card) => {
                const id = card.querySelector('[data-ytid]')?.getAttribute('data-ytid');
                if (id) tabMoveSelected.add(id);
            });
            paintTabMove();
        });
        tabMoveClear?.addEventListener('click', () => {
            visibleMoveCards().forEach((card) => {
                const id = card.querySelector('[data-ytid]')?.getAttribute('data-ytid');
                if (id) tabMoveSelected.delete(id);
            });
            paintTabMove();
        });
        tabMoveSelect?.addEventListener('change', () => {
            paintMoveSubs();
            paintTabMove();
        });
        document.addEventListener('click', (event) => {
            if (!tabMoveActive || tabMoveApplying) return;
            const card = event.target.closest?.('article.media-card, article.media-short');
            if (!card || !card.closest('main.media-shell')) return;
            const id = card.querySelector('[data-ytid]')?.getAttribute('data-ytid');
            if (!id) return;
            event.preventDefault();
            event.stopPropagation();
            if (tabMoveSelected.has(id)) tabMoveSelected.delete(id);
            else tabMoveSelected.add(id);
            paintTabMove();
        }, true);
        tabMoveApply?.addEventListener('click', async () => {
            if (tabMoveApplying || !tabMoveSelect?.value || tabMoveSelected.size === 0) return;
            tabMoveApplying = true;
            paintTabMove();
            const body = new FormData();
            body.set('tab', tabMoveSelect.value);
            const moveSub = document.getElementById('mediaTabMoveSub');
            if (moveSub && !moveSub.disabled) body.set('subsection', moveSub.value);
            tabMoveSelected.forEach((id) => body.append('youtubeId', id));
            try {
                const response = await fetch('/api/media/official/bulk-tab', {
                    method: 'POST',
                    body,
                    credentials: 'same-origin',
                    headers: authHeaders({ 'X-Requested-With': 'XMLHttpRequest' })
                });
                if (!response.ok) {
                    window.SiteFeedback?.alert('탭을 바꾸지 못했습니다.');
                    return;
                }
                exitTabMove();
                await refreshSavedMedia?.();
            } catch (_) {
                window.SiteFeedback?.alert('요청에 실패했습니다. 네트워크 연결을 확인해 주세요.');
            } finally {
                tabMoveApplying = false;
                paintTabMove();
            }
        });

        function syncFormTabs() {
            const tabs = [...document.querySelectorAll('nav.media-tabs > a.site-section-tab')].flatMap((link) => {
                const key = new URL(link.getAttribute('href'), location.href).searchParams.get('tab') || '';
                return key && key !== 'all' ? [{ key, label: link.textContent.trim(), color: link.dataset.mediaColor }] : [];
            });
            ['mediaAddTab', 'mediaEditTab', 'mediaPickTab'].forEach((id) => {
                const select = document.getElementById(id);
                if (!select) return;
                const current = select.value;
                select.replaceChildren();
                if (id === 'mediaPickTab') {
                    const all = document.createElement('option');
                    all.value = '';
                    all.textContent = '전체';
                    select.append(all);
                }
                tabs.forEach((tab) => {
                    const option = document.createElement('option');
                    option.value = tab.key;
                    option.textContent = tab.label;
                    if (tab.color) option.dataset.mediaColor = tab.color;
                    select.append(option);
                });
                const values = [...select.options].map((option) => option.value);
                select.value = values.includes(current) ? current : (values[0] || '');
                select.dispatchEvent(new Event('media-options'));
            });
            ['mediaAddForm', 'mediaEditForm', 'mediaSocialForm'].forEach((id) => {
                const target = document.getElementById(id);
                syncSubsectionField(target, target?.querySelector('[name=subsection]')?.value || '');
            });
        }
        form.addEventListener('media-page-size-change', () => {
            window.clearTimeout(filterTimer);
            applyResults();
        });
        if (archiveGrid && (selectedCols === '5') !== serverHasFiveColumns) {
            applyResults(location.href, { replace: true });
        }

        function toggleSameTabSubs(event, link) {
            if (event.button !== 0 || event.metaKey || event.ctrlKey || event.shiftKey || event.altKey || link.target) return false;
            const url = new URL(link.getAttribute('href'), location.href);
            const current = new URL(location.href);
            const tab = url.searchParams.get('tab');
            if (!tab || tab === 'all' || (current.searchParams.get('tab') || 'all') !== tab) return false;
            event.preventDefault();
            const param = ['sub', 'era', 'shortsCategory'].find((name) => url.searchParams.has(name));
            const selected = new Set(param ? current.searchParams.getAll(param) : []);
            if (param) {
                const key = url.searchParams.get(param);
                if (selected.has(key)) selected.delete(key);
                else selected.add(key);
            }
            current.searchParams.delete('page');
            ['sub', 'era', 'shortsCategory'].forEach((name) => current.searchParams.delete(name));
            if (param) {
                const allKeys = [...document.querySelectorAll('#mediaSubtabMenu a')].flatMap((item) => {
                    const itemUrl = new URL(item.getAttribute('href'), location.href);
                    return itemUrl.searchParams.has(param) ? [itemUrl.searchParams.get(param)] : [];
                });
                const coversAll = allKeys.length > 1 && selected.size >= allKeys.length;
                if (selected.size > 0 && !coversAll) {
                    selected.forEach((value) => current.searchParams.append(param, value));
                }
            }
            const nextListing = withLiveFilters(current.pathname + current.search);
            paintSubtabSelection(nextListing);
            applyResults(nextListing, { focusTabs: true, openSubtabs: true, keepFilters: true });
            return true;
        }

        document.addEventListener('click', (event) => {
            const subLink = event.target.closest('#mediaSubtabMenu a');
            if (subLink && toggleSameTabSubs(event, subLink)) return;
            const link = event.target.closest('nav.media-tabs a, #mediaSubtabMenu a, ' +
                'main.media-shell .ar-pager a[href]:not(.is-disabled), .media-filters .ar-reset, .media-shorts__more a');
            if (!link || event.defaultPrevented || event.button !== 0 || event.metaKey || event.ctrlKey ||
                event.shiftKey || event.altKey || link.target || link.origin !== location.origin) return;
            const pager = !!link.closest('.ar-pager');
            const focusTabs = !!link.closest('nav.media-tabs, #mediaSubtabMenu');
            const hasSubtabs = link.hasAttribute('data-media-subtab-trigger');
            const fromSubtab = !!link.closest('#mediaSubtabMenu');
            event.preventDefault();
            if (hasSubtabs && link.getAttribute('aria-current') === 'page') {
                setSubtabMenu(link.getAttribute('aria-expanded') !== 'true');
                return;
            }
            if (link.closest('nav.media-tabs > a.site-section-tab') && !hasSubtabs) setSubtabMenu(false);
            else if (hasSubtabs && mediaInitial()) showHoverSubtabs(link);
            const reset = link.matches('.ar-reset');
            const keepFilters = focusTabs && !reset;
            applyResults(keepFilters ? withLiveFilters(link.href) : link.href, {
                pager,
                focusTabs: focusTabs || reset,
                openSubtabs: hasSubtabs || fromSubtab || (reset && subtabMenuIsOpen()),
                keepFilters
            });
        });
        document.addEventListener('submit', (event) => {
            const jump = event.target.closest('form.ar-page-jump');
            if (!jump || !jump.closest('main.media-shell')) return;
            event.preventDefault();
            const formData = new FormData(jump);
            const params = new URLSearchParams();
            formData.forEach((value, key) => {
                if (key === 'go' || key === 'page') return;
                if (value != null && String(value) !== '') params.append(key, value);
            });
            const requested = Number(formData.get('go'));
            const page = Number.isFinite(requested) ? Math.max(1, Math.trunc(requested)) : 1;
            if (page > 1) params.set('page', String(page));
            applyResults('/media/official?' + params.toString(), { pager: true });
        });

        function scheduleResults() {
            window.clearTimeout(filterTimer);
            resultsRequest?.abort();
            filterTimer = window.setTimeout(() => {
                filterTimer = 0;
                if (composing) return;
                applyResults(undefined, { openSubtabs: subtabMenuIsOpen() });
            }, 180);
        }

        function commitMembers() {
            paintMembers();
            const next = memberKey();
            if (next === appliedMembers) return;
            appliedMembers = next;
            scheduleResults();
        }

        toggle?.addEventListener('click', () => {
            if (!panel) return;
            const willOpen = panel.hidden;
            window.closeArchiveOverlays?.(toggle);
            panel.hidden = !willOpen;
            toggle.setAttribute('aria-expanded', willOpen ? 'true' : 'false');
            toggle.classList.toggle('is-open', willOpen);
            toggle.closest('.ar-member-filter')?.classList.toggle('is-open', willOpen);
            if (!willOpen) commitMembers();
        });
        if (panel && window.MutationObserver) {
            new MutationObserver(() => {
                if (panel.hidden) commitMembers();
            }).observe(panel, { attributes: true, attributeFilter: ['hidden'] });
        }
        if (window.MemberPortraitPicker && panel) {
            MemberPortraitPicker.bindMultiSelect(panel, {
                multi: true,
                onChange: commitMembers
            });
        }
        form.addEventListener('archive-date-close', () => {
            const next = dateSnapshot();
            if (next === appliedDates) return;
            appliedDates = next;
            scheduleResults();
        });
        form.querySelectorAll('[data-date-filter] input').forEach((input) => {
            input.addEventListener('change', () => {
                const next = dateSnapshot();
                if (next === appliedDates) return;
                appliedDates = next;
                scheduleResults();
            });
        });
        search?.addEventListener('compositionstart', () => {
            composing = true;
            window.clearTimeout(filterTimer);
            filterTimer = 0;
            resultsRequest?.abort();
        });
        search?.addEventListener('compositionend', () => {
            composing = false;
            scheduleResults();
        });
        search?.addEventListener('input', () => {
            if (composing) return;
            scheduleResults();
        });
        form.addEventListener('submit', (event) => {
            event.preventDefault();
            scheduleResults();
        });
        window.addEventListener('popstate', (event) => {
            applyResults(location.href, { fromHistory: true, scrollY: event.state?.mediaScroll ?? 0 });
        });

        function canRefreshInBackground() {
            return !document.hidden && !composing && !filterTimer && !holdPlace &&
                !document.body.classList.contains('site-modal-open') &&
                !document.querySelector('.ar-dialog:not([hidden]), .site-modal.is-open, #mediaNavModal[open], .media-filters [aria-expanded="true"]');
        }

        async function checkRevision() {
            if (!revision || revisionRequest || resultsRequest || !canRefreshInBackground()) return;
            revisionRequest = true;
            try {
                const response = await fetch('/api/media/official/catalog-revision', {
                    credentials: 'same-origin', cache: 'no-store'
                });
                if (!response.ok) return;
                const state = await response.json();
                if (state.revision && state.revision !== revision && !resultsRequest && canRefreshInBackground()) {
                    await applyResults(location.href, { preserve: true, background: true });
                }
            } catch (_) {
                // Keep the rendered list and retry on the next poll.
            } finally {
                revisionRequest = false;
            }
        }

        window.setInterval(checkRevision, 15000);
        document.addEventListener('visibilitychange', checkRevision);
    }

    const PLAYLIST_KEY = 'triples-media-playlist';
    const PLAYLIST_COLLAPSED_KEY = 'triples-media-playlist-collapsed';
    const HISTORY_KEY = 'triples-media-history';
    const HISTORY_LIMIT = 60;
    const HISTORY_MAX_AGE = 90 * 24 * 60 * 60 * 1000;
    const HISTORY_MIN_WATCH = 10_000;
    const HISTORY_REPEAT_WINDOW = 30 * 60 * 1000;
    const RECOMMENDATION_SIGNAL_LIMIT = 30;
    const VIDEO_ID = /^[A-Za-z0-9_-]{11}$/;
    let watchTimer;
    let playlistList = null;
    let playlistTitle = null;
    let playlistCount = null;
    let originalTitle = '추천 재생목록';
    let originalCount = '00';
    let featuredVideo = null;
    let recommendations = new Map();
    let recommendationKey = null;
    let recommendationRequest = null;

    function capturePlaylist() {
        playlistList = document.getElementById('mediaPlaylistList');
        playlistTitle = document.getElementById('mediaPlaylistTitle');
        playlistCount = document.getElementById('mediaPlaylistCount');
        originalTitle = playlistTitle ? playlistTitle.textContent : '추천 재생목록';
        originalCount = playlistCount ? playlistCount.textContent : '00';
        paintPlaylistCollapse(readLocal(PLAYLIST_COLLAPSED_KEY) === '1');
    }

    function paintPlaylistCollapse(collapsed) {
        const playlist = document.getElementById('mediaPlaylist');
        const toggle = playlist?.querySelector('[data-media-playlist-toggle]');
        if (!toggle || !playlistList) return;
        playlist.classList.toggle('is-collapsed', collapsed);
        playlistList.hidden = collapsed;
        toggle.setAttribute('aria-expanded', String(!collapsed));
        toggle.setAttribute('aria-label', collapsed ? '재생목록 펼치기' : '재생목록 접기');
        toggle.textContent = collapsed ? '+' : '−';
    }

    document.addEventListener('click', (event) => {
        const featureToggle = event.target.closest('.media-feature__toggle');
        if (featureToggle) {
            const feature = featureToggle.closest('.media-feature');
            const collapsed = featureToggle.getAttribute('aria-expanded') === 'true';
            feature?.classList.toggle('is-collapsed', collapsed);
            featureToggle.setAttribute('aria-expanded', String(!collapsed));
            featureToggle.setAttribute('aria-label', collapsed ? '재생목록 펼치기' : '재생목록 접기');
            featureToggle.textContent = collapsed ? '+' : '−';
            return;
        }
        const toggle = event.target.closest('[data-media-playlist-toggle]');
        if (!toggle) return;
        const collapsed = toggle.getAttribute('aria-expanded') === 'true';
        writeLocal(PLAYLIST_COLLAPSED_KEY, collapsed ? '1' : '0');
        paintPlaylistCollapse(collapsed);
    });

    function readLocal(key) {
        try {
            return localStorage.getItem(key);
        } catch (_) {
            return null;
        }
    }

    function writeLocal(key, value) {
        try {
            localStorage.setItem(key, value);
            return true;
        } catch (_) {
            return false;
        }
    }

    function isSocialKey(id) {
        return /^(?:tt|ig):[A-Za-z0-9_-]{1,28}$/.test(id || '');
    }

    function sourcePreview(item) {
        const image = document.createElement('img');
        if (item.social || isSocialKey(item.youtubeId)) {
            if (!item.coverUrl) return document.createElement('span');
            image.src = item.coverUrl;
        } else {
            image.src = 'https://img.youtube.com/vi/' + encodeURIComponent(item.youtubeId) + '/hqdefault.jpg';
        }
        image.alt = '';
        return image;
    }

    function readPlaylist() {
        try {
            const parsed = JSON.parse(readLocal(PLAYLIST_KEY) || '[]');
            return Array.isArray(parsed) ? parsed.filter((item) => item && item.youtubeId) : [];
        } catch (error) {
            return [];
        }
    }

    function writePlaylist(items) {
        writeLocal(PLAYLIST_KEY, JSON.stringify(items.slice(0, 50)));
    }

    function readWatchHistory() {
        let raw;
        try {
            raw = localStorage.getItem(HISTORY_KEY);
        } catch (_) {
            return null;
        }
        if (!raw) return [];
        try {
            const parsed = JSON.parse(raw);
            if (!Array.isArray(parsed)) return [];
            const cutoff = Date.now() - HISTORY_MAX_AGE;
            const seen = new Set();
            return parsed.filter((row) => row && VIDEO_ID.test(row.id) &&
                Number.isFinite(row.at) && row.at > cutoff).sort((a, b) => b.at - a.at)
                .filter((row) => {
                    if (seen.has(row.id)) return false;
                    seen.add(row.id);
                    return true;
                }).slice(0, HISTORY_LIMIT);
        } catch (_) {
            return [];
        }
    }

    function cancelWatchTimer() {
        window.clearTimeout(watchTimer);
    }

    function trackWatch(id) {
        cancelWatchTimer();
        if (!VIDEO_ID.test(id)) return;
        watchTimer = window.setTimeout(() => {
            if (!ytModal.classList.contains('is-open') || requestedVideoId !== id) return;
            const history = readWatchHistory();
            if (!history) return;
            const at = Date.now();
            if (history[0]?.id === id && at - history[0].at < HISTORY_REPEAT_WINDOW) return;
            writeLocal(HISTORY_KEY, JSON.stringify([{ id, at }, ...history.filter((row) => row.id !== id)]
                .slice(0, HISTORY_LIMIT)));
        }, HISTORY_MIN_WATCH);
    }
    window.addEventListener('pagehide', cancelWatchTimer);

    function paintAddButtons(items) {
        const ids = new Set(items.map((item) => item.youtubeId));
        document.querySelectorAll('[data-playlist-add]').forEach((button) => {
            const added = ids.has(button.dataset.ytid || '');
            button.classList.toggle('is-added', added);
            button.setAttribute('aria-pressed', added ? 'true' : 'false');
            if (!button.classList.contains('media-playlist-add--head')) {
                button.setAttribute('aria-label', added ? '재생목록에서 빼기' : '재생목록 추가');
            }
        });
    }

    function playlistRow(item) {
        const row = document.createElement('div');
        row.className = 'media-playlist__row';
        const link = document.createElement('a');
        link.className = 'media-playlist__item';
        link.href = '/media/official/' + encodeURIComponent(item.youtubeId);
        link.dataset.ytid = item.youtubeId;
        link.dataset.tab = item.tab || 'mv';
        link.dataset.kind = item.tabLabel || '';
        link.dataset.title = item.title || '';
        link.dataset.duration = item.duration || '';
        link.dataset.views = item.viewCountFmt || '';
        link.dataset.published = item.publishedLabel || '';
        const thumb = document.createElement('span');
        thumb.className = 'media-playlist__thumb';
        thumb.append(sourcePreview(item));
        if (item.duration) {
            const time = document.createElement('em');
            time.textContent = item.duration;
            thumb.appendChild(time);
        }
        const copy = document.createElement('span');
        copy.className = 'media-playlist__copy';
        const kind = document.createElement('small');
        kind.textContent = item.tabLabel || '';
        const title = document.createElement('strong');
        title.textContent = item.title || '';
        const meta = document.createElement('em');
        const views = document.createElement('span');
        if (isSocialKey(item.youtubeId)) {
            views.textContent = item.providerLabel || '';
        } else {
            views.dataset.viewFor = item.youtubeId;
            views.textContent = '조회수 ' + (item.viewCountFmt || '0');
        }
        meta.append(views);
        if (item.publishedLabel) meta.append(' · ' + item.publishedLabel);
        copy.append(kind, title, meta);
        link.append(thumb, copy);
        const remove = document.createElement('button');
        remove.type = 'button';
        remove.className = 'site-btn site-btn--icon site-btn--ghost media-playlist-remove';
        remove.dataset.playlistRemove = item.youtubeId;
        remove.setAttribute('aria-label', '재생목록에서 빼기');
        remove.textContent = '×';
        row.append(link, remove);
        return row;
    }

    function setCollapsed(node, collapsed) {
        if (!node) return;
        node.classList.toggle('is-collapsed', collapsed);
        node.hidden = collapsed;
    }

    function renderPlaylist() {
        const saved = readPlaylist();
        paintAddButtons(saved);
        const tab = form?.elements.namedItem('tab')?.value || 'all';
        const era = form?.elements.namedItem('era')?.value;
        const items = saved.map((item) => byId.get(item.youtubeId) || item).filter((item) =>
            (tab === 'all' || item.tab === tab) && (!era || item.signalEra === era));
        const playlist = document.getElementById('mediaPlaylist');
        playlist?.classList.toggle('is-managing', items.length > 0);
        if (!playlistList) {
            paintSuggestions(null);
            return;
        }
        if (!items.length) {
            playlistList.replaceChildren();
            if (playlistTitle) playlistTitle.textContent = originalTitle;
            if (playlistCount) playlistCount.textContent = originalCount;
            clearHero();
            paintSuggestions(null);
            return;
        }
        if (playlistTitle) playlistTitle.textContent = '재생목록';
        if (playlistCount) playlistCount.textContent = String(items.length).padStart(2, '0');
        playlistList.replaceChildren(...items.map(playlistRow));
        focusPlaylist();
        paintSuggestions(items[0], saved);
    }

    function clearHero() {
        featuredVideo = null;
        const hero = document.querySelector('.media-feature__hero');
        if (!hero) return;
        hero.classList.add('is-empty');
        hero.removeAttribute('data-ytid');
        hero.removeAttribute('data-site-toggle');
        hero.removeAttribute('data-site-target');
        hero.href = '/media/official';
        const still = hero.querySelector('.media-feature__still');
        if (still) {
            still.dataset.ytStill = '';
            still.dataset.noPlaceholder = '1';
            still.removeAttribute('src');
            still.removeAttribute('srcset');
        }
        const title = document.getElementById('mediaFeatureTitle');
        if (title) title.textContent = '';
        const meta = document.getElementById('mediaFeatureMeta');
        if (meta) meta.textContent = '';
        const duration = document.getElementById('mediaFeatureDuration');
        if (duration) duration.textContent = '';
    }

    function suggestCard(item) {
        const card = document.createElement('a');
        card.className = 'media-suggest__card';
        card.href = '/media/official/' + encodeURIComponent(item.youtubeId);
        card.dataset.siteTarget = '#ytModal';
        card.dataset.ytid = item.youtubeId;
        card.dataset.tab = item.tab || '';
        card.dataset.kind = item.tabLabel || '';
        card.dataset.title = item.title || '';
        card.dataset.duration = item.duration || '';
        card.dataset.views = item.viewCountFmt || '';
        card.dataset.published = item.publishedLabel || '';
        const thumb = document.createElement('span');
        thumb.className = 'media-suggest__thumb';
        thumb.append(sourcePreview(item));
        if (item.duration) {
            const time = document.createElement('em');
            time.textContent = item.duration;
            thumb.append(time);
        }
        const copy = document.createElement('span');
        copy.className = 'media-suggest__copy';
        const kind = document.createElement('small');
        kind.textContent = item.tabLabel || '';
        const title = document.createElement('strong');
        title.textContent = item.title || '';
        copy.append(kind, title);
        card.append(thumb, copy);
        return card;
    }

    function profileSignature(historyIds, playlistIds, tab) {
        let hash = 2166136261;
        for (const char of historyIds.join(',') + '|' + playlistIds.join(',') + '|' + tab) {
            hash = Math.imul(hash ^ char.charCodeAt(0), 16777619);
        }
        return (hash >>> 0).toString(36);
    }

    function refreshSuggestions() {
        const link = playlistList?.querySelector('.media-playlist__item');
        paintSuggestions(link ? { youtubeId: link.dataset.ytid, tab: link.dataset.tab } : null);
    }

    async function paintSuggestions(anchor, saved = readPlaylist()) {
        const box = document.getElementById('mediaSuggest');
        const list = document.getElementById('mediaSuggestList');
        const clear = document.getElementById('mediaClearWatchHistory');
        const watchHistory = box ? readWatchHistory() : [];
        const historyIds = (watchHistory || []).slice(0, RECOMMENDATION_SIGNAL_LIMIT).map((row) => row.id);
        const playlistIds = [...new Set(saved.map((row) => row.youtubeId).filter((id) => VIDEO_ID.test(id) || isSocialKey(id)))];
        const youtubeId = list ? anchor?.youtubeId || null : null;
        const key = box ? youtubeId + ':' + profileSignature(historyIds, playlistIds, anchor?.tab || '') : null;
        if (clear) clear.hidden = !watchHistory?.length;
        if (key === recommendationKey) return;
        recommendationKey = key;
        recommendationRequest?.abort();
        recommendationRequest = null;
        recommendations = new Map();
        if (!box || !list) return;
        list.replaceChildren();
        setCollapsed(box, !clear || clear.hidden);
        if (!youtubeId) return;

        const request = new AbortController();
        recommendationRequest = request;
        try {
            const params = new URLSearchParams({ youtubeId, tab: anchor.tab || '' });
            if (historyIds.length) params.set('history', historyIds.join(','));
            if (watchHistory && playlistIds.length) {
                params.set('playlist', playlistIds.slice(0, RECOMMENDATION_SIGNAL_LIMIT).join(','));
            }
            const response = await fetch('/api/media/official/recommendations?' + params, {
                credentials: 'same-origin',
                signal: request.signal
            });
            if (!response.ok) throw new Error(String(response.status));
            const rows = await response.json();
            if (request !== recommendationRequest || !list.isConnected) return;
            const savedIds = new Set(playlistIds);
            const items = rows.filter((item) => !savedIds.has(item.youtubeId));
            recommendations = new Map(items.map((item) => [item.youtubeId, item]));
            list.replaceChildren(...items.map(suggestCard));
            setCollapsed(box, items.length === 0 && (!clear || clear.hidden));
        } catch (error) {
            if (request === recommendationRequest) recommendationKey = null;
        } finally {
            if (request === recommendationRequest) recommendationRequest = null;
        }
    }

    document.addEventListener('click', async (event) => {
        if (!event.target.closest('#mediaClearWatchHistory')) return;
        const message = '시청 기록을 지울까요? 이 브라우저에 저장된 기록만 지워집니다.';
        const confirmed = window.SiteFeedback?.confirm
            ? await window.SiteFeedback.confirm(message)
            : window.confirm(message);
        if (!confirmed) return;
        try {
            localStorage.removeItem(HISTORY_KEY);
        } catch (_) {
            return;
        }
        refreshSuggestions();
    });

    function removePlaylist(id) {
        writePlaylist(readPlaylist().filter((item) => item.youtubeId !== id));
        renderPlaylist();
    }

    let byId = new Map();
    let currentVideo = null;
    function latestVideo(video) {
        if (!video?.youtubeId) return video;
        const fresh = byId.get(video.youtubeId);
        if (!fresh || fresh === video) return video;
        return { ...video, ...fresh, description: fresh.description ?? video.description ?? '' };
    }
    function rememberCast(form) {
        const id = form?.elements?.namedItem('youtubeId')?.value;
        if (!id) return;
        const picker = form.querySelector('.member-portrait-picker');
        if (!picker || !window.MemberPortraitPicker) return;
        const names = MemberPortraitPicker.selectedValues(picker);
        const rows = [byId.get(id), recommendations.get(id), currentVideo, featuredVideo];
        for (const row of new Set(rows)) {
            if (row?.youtubeId !== id) continue;
            const badges = new Map((row.memberBadges || []).map(badge => [badge.name, badge]));
            row.artistNames = names.join(',');
            row.memberBadges = names.map(name => badges.get(name) || { name });
        }
    }
    function reloadCatalog() {
        const catalogNode = document.getElementById('mediaCatalog');
        let catalog = [];
        try {
            catalog = JSON.parse(catalogNode?.textContent || '[]');
        } catch (error) {
            catalog = [];
        }
        byId = new Map(catalog.map((row) => [row.youtubeId, row]));
        if (currentVideo?.youtubeId) currentVideo = latestVideo(currentVideo);
        if (featuredVideo?.youtubeId) featuredVideo = latestVideo(featuredVideo);
    }
    reloadCatalog();
    const ytModal = document.getElementById('ytModal');
    let ytPlayer = document.getElementById('ytPlayer');
    const socialPlayer = document.getElementById('socialPlayer');
    const editModal = document.getElementById('mediaEditModal');
    const editPicker = document.getElementById('media-edit-picker');
    let youtubePlayer = null;
    let youtubeApiUnavailable = false;
    let youtubePlayerReady = null;
    let requestedVideoId = null;
    let playerOpener = null;

    function playMediaVideo(id) {
        const opening = requestedVideoId === null;
        requestedVideoId = id;
        if (youtubePlayer) {
            if (opening) window.SiteVideoVolume.applyDefaultVolume(youtubePlayer);
            youtubePlayer.loadVideoById(id);
            return;
        }
        if (youtubePlayerReady) return;
        // Start only after the YouTube API has initialized the safe volume.
        ytPlayer.src = 'https://www.youtube.com/embed/' + encodeURIComponent(id) + '?rel=0&enablejsapi=1&playsinline=1';
        if (youtubeApiUnavailable || !window.SiteVideoVolume) return;
        const pendingPlayer = window.SiteVideoVolume.attachYouTube(ytPlayer);
        youtubePlayerReady = pendingPlayer;
        pendingPlayer.then((player) => {
            if (youtubePlayerReady !== pendingPlayer) return;
            youtubePlayer = player;
            if (requestedVideoId === id) player.playVideo();
            else player.loadVideoById(requestedVideoId);
        }, () => {
            if (youtubePlayerReady !== pendingPlayer) return;
            youtubePlayerReady = null;
            youtubeApiUnavailable = true;
            // API를 차단한 브라우저에서도 마지막으로 선택한 영상을 직접 재생할 수 있다.
            if (requestedVideoId && requestedVideoId !== id) {
                ytPlayer.src = 'https://www.youtube.com/embed/' + encodeURIComponent(requestedVideoId) + '?rel=0&enablejsapi=1&playsinline=1';
            }
        });
    }

    function paintKindLabels(node, row, badges = false) {
        if (!node) return;
        node.replaceChildren();
        if (!row?.tabLabel) return;
        function addLabel(label, color, secondary = false) {
            const span = document.createElement('span');
            span.textContent = label;
            if (badges) span.className = secondary ? 'ar-unit-badge' : 'ar-source-badge';
            if (/^#[0-9a-f]{6}$/i.test(color || '')) {
                if (badges) span.style.setProperty(secondary ? '--unit-color' : '--source-color', color);
                else {
                    span.dataset.mediaColor = '';
                    span.style.setProperty('--media-nav-color', color);
                }
            }
            node.append(span);
        }
        addLabel(row.tabLabel, row.tabColor);
        if (row.subsectionLabel) {
            if (!badges) node.append(' · ');
            addLabel(row.subsectionLabel, row.subsectionColor, true);
        }
    }

    function text(id, value) {
        const node = document.getElementById(id);
        if (node) node.textContent = value || '';
    }

    function paintRich(id, htmlValue, plain) {
        const node = document.getElementById(id);
        if (!node) return;
        if (htmlValue) node.innerHTML = htmlValue;
        else node.textContent = plain || '';
    }

    function paintPlayerMeta(row) {
        const shortsSummary = ytModal.classList.contains('is-shorts-tab-player');
        const date = document.getElementById('ytModalDate');
        const bits = [];
        if (row.viewCountFmt) bits.push('조회수 ' + row.viewCountFmt);
        if (!shortsSummary && row.publishedLabel) bits.push(row.publishedLabel);
        if (row.duration) bits.push(row.duration);
        text('ytModalMeta', bits.join(' · '));
        if (date) {
            date.textContent = shortsSummary
                ? (row.publishedOn || row.publishedLabel || '').replace(/[.-]/g, '/') : '';
            if (row.publishedOn && shortsSummary) date.dateTime = row.publishedOn;
            else date.removeAttribute('datetime');
            date.hidden = !date.textContent;
        }
    }

    function openVideo(trigger) {
        const id = trigger.getAttribute('data-ytid');
        if (!ytModal || !ytPlayer || !id) return;
        const social = isSocialKey(id);
        if (social) cancelWatchTimer();
        else if (requestedVideoId !== id) trackWatch(id);
        if (!ytModal.classList.contains('is-open')) {
            rememberPlace();
            playerOpener = trigger.isConnected ? trigger : null;
        }
        const row = videoFrom(trigger);
        currentVideo = row;
        const shortClip = row.tab === 'shorts';
        const shortsSummary = shortClip && form?.elements.namedItem('tab')?.value === 'shorts';
        ytModal.classList.toggle('is-short-player', shortClip);
        ytModal.classList.toggle('is-shorts-tab-player', shortsSummary);
        const actions = ytModal.querySelector('.media-player-actions');
        const actionAnchor = ytModal.querySelector(shortClip ? '.media-player-summary' : '.media-player-body');
        if (actions && actionAnchor && actions.previousElementSibling !== actionAnchor) actionAnchor.after(actions);
        if (social) {
            stopYouTube();
            window.MediaSocialPlayer?.mount(socialPlayer, row);
        } else {
            window.MediaSocialPlayer?.clear(socialPlayer);
            ytPlayer.title = row.title || 'YouTube 영상 재생';
            playMediaVideo(id);
        }
        ytPlayer.hidden = social;
        if (socialPlayer) socialPlayer.hidden = !social;
        text('ytModalTitle', shortClip ? 'Shorts & 릴스' : (row.title || '영상 재생'));
        const kindRow = shortClip ? { ...row, tabLabel: row.tabLabel || 'Shorts & 릴스' } : row;
        const kind = document.getElementById('ytModalKind');
        paintKindLabels(kind, kindRow, shortsSummary);
        if (social) {
            const label = document.createElement('span');
            label.className = 'ar-source-badge';
            label.textContent = row.providerLabel || '';
            kind?.append(label);
        }
        paintRich('ytModalHeading', row.linkedHeading, row.title || '');
        paintPlayerMeta(row);
        paintModalMembers(row);
        const description = String(row.description || '').trim();
        const descriptionNode = document.getElementById('ytModalDesc');
        if (descriptionNode) descriptionNode.hidden = shortClip && !description;
        if (description && row.linkedDescription) paintRich('ytModalDesc', row.linkedDescription, description);
        else text('ytModalDesc', description || (shortClip ? '' : '등록된 상세 설명이 없습니다.'));
        const deleteTab = document.getElementById('ytDeleteTab');
        const deleteId = document.getElementById('ytDeleteId');
        if (deleteTab) deleteTab.value = row.tab || '';
        if (deleteId) {
            deleteId.value = id;
            deleteId.form.action = '/media/official/' + encodeURIComponent(id) + '/delete';
            const returnTo = deleteId.form.elements.namedItem('returnTo');
            if (returnTo) returnTo.value = location.pathname + location.search;
        }
        showModal(ytModal);
    }

    function paintModalMembers(video) {
        const cast = document.getElementById('ytModalCast');
        const members = document.getElementById('ytModalMembers');
        const unit = document.getElementById('ytModalUnit');
        if (!cast || !members) return;
        members.replaceChildren();
        const badges = Array.isArray(video.memberBadges) ? video.memberBadges : [];
        members.style.setProperty('--media-cast-count', badges.length);
        if (unit) {
            unit.hidden = true;
            unit.replaceChildren();
        }
        if (!badges.length) {
            cast.hidden = !document.body.classList.contains('site-admin-enabled');
            return;
        }
        badges.forEach((badge) => {
            const chip = document.createElement(badge.artistId ? 'a' : 'span');
            chip.className = 'unit-member-chip';
            chip.style.setProperty('--member-color', badge.color || '#b9cac4');
            chip.title = badge.name || '';
            if (badge.artistId) chip.href = '/about/members/' + encodeURIComponent(badge.artistId);
            const symbol = ytModal.classList.contains('is-shorts-tab-player') && badge.hasSymbol && badge.image;
            const photo = String(symbol || badge.portrait || badge.image || '');
            if (photo && !photo.includes('image-upload-pending')) {
                const img = document.createElement('img');
                img.src = photo;
                img.alt = symbol ? '' : (badge.name || '');
                img.referrerPolicy = 'no-referrer';
                img.dataset.noPlaceholder = '1';
                chip.append(img);
            }
            if (symbol) {
                chip.classList.add('is-symbol');
                chip.setAttribute('aria-label', badge.name || '출연 멤버');
            } else {
                const label = document.createElement('span');
                label.textContent = badge.name || '';
                chip.append(label);
            }
            members.append(chip);
        });
        if (unit) {
            const names = badges.map((badge) => badge.name);
            const units = window.MemberSelectionSummary?.matchingUnits(names) || [];
            for (const name of units) {
                const badge = document.createElement('span');
                badge.className = 'ar-unit-badge';
                badge.textContent = name;
                unit.append(badge);
            }
            unit.hidden = !units.length;
        }
        cast.hidden = false;
    }

    function showModal(modal) {
        if (!modal) return;
        if (modal.parentElement !== document.body) document.body.appendChild(modal);
        modal.style.zIndex = '5000';
        window.SiteUi?.modal(modal).show();
    }

    const dialogTriggers = new WeakMap();
    const dialogSelector = ['mediaCastModal', 'mediaAddModal', 'mediaSocialModal', 'mediaEditModal']
        .map(id => '#' + id + ':not([hidden]):not([inert])').join(', ');

    function formStatus(form, message, error = false) {
        const status = form?.querySelector('[data-media-status]');
        if (!status) return;
        status.classList.toggle('is-error', error);
        status.textContent = message;
        status.hidden = !message;
    }

    function openArDialog(dialog) {
        if (!dialog || !dialog.hidden) return;
        dialogTriggers.set(dialog, document.activeElement);
        if (dialog.parentElement !== document.body) document.body.appendChild(dialog);
        dialog.hidden = false;
        document.body.style.overflow = 'hidden';
        window.bindArchiveDateFields?.(dialog);
        formStatus(dialog, '');
        const panel = dialog.querySelector('.ar-dialog-panel');
        if (panel) panel.scrollTop = 0;
        const first = dialog.querySelector('.ar-cal-part, select[name=tab], textarea, input:not([type=hidden]):not(.ar-cal-native)');
        (first || dialog.querySelector('button'))?.focus({ preventScroll: true });
    }

    document.addEventListener('keydown', (event) => {
        if (event.defaultPrevented || event.isComposing || !['Escape', 'Tab'].includes(event.key)) return;
        const dialog = document.querySelector(dialogSelector);
        if (!dialog || document.querySelector('dialog[open], .site-modal.is-open')) return;
        if (event.key === 'Escape') {
            event.preventDefault();
            const expanded = dialog.querySelector('.media-sub-multi__trigger[aria-expanded=true]');
            if (expanded) {
                expanded.click();
                expanded.focus();
            } else if (dialog.querySelector('.ar-cal-board:not([hidden])')) {
                dialog.querySelector('.ar-cal-open')?.focus();
            } else if (dialog.querySelector('.ar-sort-trigger[aria-expanded=true], [data-date-toggle][aria-expanded=true]')) {
                const toggle = dialog.querySelector('.ar-sort-trigger[aria-expanded=true], [data-date-toggle][aria-expanded=true]');
                window.closeArchiveOverlays?.();
                toggle.focus();
            } else {
                closeArDialog(dialog);
            }
            return;
        }
        const items = [...dialog.querySelectorAll('button, input, select, textarea, a[href], [tabindex]')]
            .filter(item => item.tabIndex >= 0 && !item.disabled && !item.closest('[inert]') && item.getClientRects().length);
        const first = items[0];
        const last = items.at(-1);
        if (!first) return;
        if (!dialog.contains(event.target) || event.target === (event.shiftKey ? first : last)) {
            event.preventDefault();
            (event.shiftKey ? last : first).focus();
        }
    }, true);

    let editPreview = null;
    let editKindSaved = false;

    function paintKind(youtubeId, selected) {
        document.querySelectorAll('a.media-card__link[data-ytid], a.media-short__open[data-ytid]').forEach((link) => {
            if (link.getAttribute('data-ytid') !== youtubeId) return;
            paintKindLabels(link.querySelector('.media-card__kind, .media-short__kind'), selected);
        });
        const modal = document.getElementById('ytModal');
        if (currentVideo?.youtubeId === youtubeId && modal && !modal.hidden) {
            const shortsTab = selected.tab === 'shorts';
            const kind = shortsTab ? { ...selected, tabLabel: selected.tabLabel || 'Shorts & 릴스' } : selected;
            paintKindLabels(document.getElementById('ytModalKind'), kind,
                shortsTab && modal.classList.contains('is-shorts-tab-player'));
        }
    }

    function editedKind() {
        const form = document.getElementById('mediaEditForm');
        const tabSelect = form?.querySelector('[name=tab]');
        const hidden = form?.querySelector('[data-subsection-control] input[name=subsection]');
        const keys = subsectionKeys(hidden?.value);
        const labels = keys.map((key) => {
            const option = form?.querySelector('[data-subsection-menu] [data-value="' + CSS.escape(key) + '"] .media-sub-multi__label');
            return option?.textContent.trim() || '';
        }).filter(Boolean);
        const first = keys.length
            ? form?.querySelector('[data-subsection-menu] [data-value="' + CSS.escape(keys[0]) + '"]')
            : null;
        const tabLabel = tabSelect?.selectedOptions?.[0]?.textContent.trim() || '';
        return {
            tab: tabSelect?.value || '',
            tabLabel,
            tabColor: tabSelect?.selectedOptions?.[0]?.dataset.mediaColor,
            subsection: keys.join(','),
            subsectionColor: first?.dataset.mediaColor || null,
            subsectionLabel: labels.join(' · ')
        };
    }

    function paintEditedKind() {
        if (!editPreview) return;
        const next = editedKind();
        const row = byId.get(editPreview.youtubeId);
        if (row) {
            row.tab = next.tab || row.tab;
            row.tabLabel = next.tabLabel;
            row.tabColor = next.tabColor;
            row.subsection = next.subsection;
            row.subsectionLabel = next.subsectionLabel;
            row.subsectionColor = next.subsectionColor;
        }
        paintKind(editPreview.youtubeId, next);
    }

    function restoreEditedKind() {
        if (!editPreview) return;
        const row = byId.get(editPreview.youtubeId);
        if (row) Object.assign(row, editPreview);
        paintKind(editPreview.youtubeId, editPreview);
        editPreview = null;
    }

    function closeArDialog(dialog) {
        if (!dialog || dialog.dataset.uploading) return;
        if (dialog.id === 'mediaEditModal' && !editKindSaved) restoreEditedKind();
        editKindSaved = false;
        if (dialog.id === 'mediaAddModal') {
            addInfoRequest?.abort();
            formSuggestions.get(dialog.querySelector('form'))?.reset();
        }
        if (dialog.id === 'mediaEditModal') {
            editInfoRequest?.abort();
            formSuggestions.get(mediaEditForm)?.reset();
        }
        dialog.querySelector('.media-sub-multi__trigger[aria-expanded=true]')?.click();
        const calendar = dialog.querySelector('.ar-cal-board');
        if (calendar) calendar.hidden = true;
        dialog.hidden = true;
        if (dialog.classList.contains('is-stacked')) {
            dialog.classList.remove('is-stacked');
            document.getElementById('mediaCastModal').inert = false;
        }
        dialog.dispatchEvent(new Event('media-dialog-close'));
        const trigger = dialogTriggers.get(dialog);
        const replacement = trigger?.dataset.mediaAdminMirror;
        const target = replacement && !trigger.isConnected
            ? document.querySelector('[data-media-admin-mirror="' + replacement + '"]') || document.getElementById(replacement)
            : trigger;
        target?.focus({ preventScroll: true });
        dialogTriggers.delete(dialog);
        if (!document.querySelector('.ar-dialog:not([hidden])')) document.body.style.overflow = '';
        if ((dialog === editModal || dialog.id === 'mediaAddModal') && placeScroll != null) {
            window.scrollTo({ top: placeScroll, behavior: 'instant' });
        }
        if (!holdPlace) placeScroll = null;
    }

    function closeArDialogButton(event) {
        const close = event.target.closest('[data-ar-close]');
        if (!close) return;
        const dialog = close.closest('.ar-dialog');
        if (dialog) {
            event.preventDefault();
            closeArDialog(dialog);
        }
    }
    document.addEventListener('click', closeArDialogButton);

    function bindCastSuggestions() {
        const trigger = document.getElementById('mediaCastOpen');
        const dialog = document.getElementById('mediaCastModal');
        if (!trigger || !dialog) return;
        const endpoint = '/api/media/official/cast-suggestions';
        const field = (name) => document.getElementById('mediaCast' + name);
        const filters = field('Filters');
        const status = field('Status');
        const list = field('List');
        const pager = field('Pager');
        const search = field('Search');
        const dateFilter = filters.querySelector('[data-date-filter]');
        const drafts = new Map();
        const extra = new Map();
        const stateLabels = { saved: '멤버 있음', review: '다시 확인', suggested: '제안 있음', unmatched: '추정 불가' };
        const confidenceLabels = { high: '높음', medium: '중간', low: '낮음' };
        const defaults = { Tab: '', Sub: '', Sort: 'latest', Confidence: 'all', State: 'all' };
        let rows = [];
        let matchedIds = null;
        let matchedKey = null;
        let page = 1;
        let totalPages = 1;
        let pending;
        let action = false;
        let allowLookup = false;
        let searchTimer;
        let composing = false;
        let query = '';

        function sameNames(left, right) {
            const keys = (names) => [...new Set(names.map(foldPickTitle))].sort().join('\u0000');
            return keys(left) === keys(right);
        }

        function make(tag, value, className) {
            const node = document.createElement(tag);
            if (value) node.textContent = value;
            if (className) node.className = className;
            return node;
        }

        function filteredParams() {
            const params = new URLSearchParams();
            for (const [name, fallback] of Object.entries(defaults)) {
                if (field(name).value !== fallback) params.set(name.toLowerCase(), field(name).value);
            }
            if (query) params.set('q', query);
            for (const side of ['from', 'to']) {
                const value = dateFilter.querySelector('[data-date-' + side + ']').value;
                if (value) params.set(side, value);
            }
            return params;
        }

        function paintFilters() {
            const choices = subsectionChoicesFor(field('Tab').value);
            const sub = field('Sub');
            const current = sub.value;
            sub.replaceChildren(new Option('전체', ''), ...choices.map(choice => new Option(choice.label, choice.key)));
            sub.value = choices.some(choice => choice.key === current) ? current : '';
            field('SubField').hidden = !choices.length;
            sub.disabled = !choices.length;
            sub.dispatchEvent(new Event('media-options'));
            const params = filteredParams();
            const from = params.get('from') || '';
            const to = params.get('to') || '';
            dateFilter.querySelector('[data-date-toggle] .truncate').textContent = from || to ? from + ' ~ ' + to : '전체';
            dateFilter.classList.toggle('is-filtered', Boolean(from || to));
            const badge = field('FilterCount');
            if (badge) {
                const count = Array.from(params.keys()).filter(key => key !== 'q').length;
                badge.textContent = String(count);
                badge.hidden = !count;
            }
            field('Reset').disabled = !params.size;
        }

        function candidateNames(row) {
            return row.state === 'unmatched' ? extra.get(row.youtubeId)?.names || [] : row.names;
        }

        function draftFor(row) {
            if (!drafts.has(row.youtubeId)) {
                const proposed = candidateNames(row);
                drafts.set(row.youtubeId, { selected: false, before: row.before,
                    names: proposed.length ? proposed : row.before, edited: false });
            }
            return drafts.get(row.youtubeId);
        }

        function canApply(draft) {
            return !sameNames(draft.before, draft.names);
        }

        function paintCount() {
            const selected = [...drafts.entries()].filter(([, draft]) => draft.selected);
            const count = selected.filter(([, draft]) => canApply(draft)).length;
            const hidden = matchedIds
                ? selected.filter(([id, draft]) => canApply(draft) && !matchedIds.has(id)).length
                : 0;
            field('Count').textContent = count.toLocaleString() + '개 선택'
                + (selected.length ? ' (필터를 바꿔도 유지됩니다)' : '')
                + (hidden ? ' · 필터 밖 선택 포함' : '');
            field('Apply').disabled = action || !!pending || !count;
            field('All').disabled = action || !!pending || !rows.length;
            field('Clear').disabled = action || !drafts.size;
            field('Lookup').hidden = !allowLookup || !rows.some(row => row.state === 'unmatched' && !extra.has(row.youtubeId));
            field('Lookup').disabled = action || !!pending;
        }

        async function request(suffix, body, signal) {
            const response = await fetch(endpoint + suffix, {
                method: body === undefined ? 'GET' : 'POST',
                cache: 'no-store',
                credentials: 'same-origin',
                signal,
                headers: authHeaders(body === undefined ? { Accept: 'application/json' }
                    : { 'Content-Type': 'application/json' }),
                body: body === undefined ? undefined : JSON.stringify(body)
            });
            if (!response.ok) throw new Error();
            return response.json();
        }

        async function editRow(row, title) {
            if (action || pending) return;
            action = true;
            paintCount();
            try {
                const video = await request('/video?' + new URLSearchParams({ youtubeId: row.youtubeId }));
                if (typeof video.description !== 'string' || video.youtubeId !== row.youtubeId) throw new Error();
                if (!dialog.hidden && editModal?.hidden) {
                    title.focus({ preventScroll: true });
                    editModal.classList.add('is-stacked');
                    openEdit(video, true);
                    dialog.inert = true;
                }
            } catch {
                status.textContent = '영상 정보를 불러오지 못했습니다. 연결을 확인하고 다시 시도해 주세요.';
            } finally {
                action = false;
                paintCount();
            }
        }

        function renderRow(row) {
            const item = make('article');
            const draft = drafts.get(row.youtubeId);
            const check = make('input');
            check.type = 'checkbox';
            check.checked = draft?.selected || false;
            check.setAttribute('aria-label', row.title + ' 선택');
            check.onchange = () => {
                const current = draftFor(row);
                current.selected = check.checked;
                paintCount();
            };
            const image = make('img');
            image.alt = '';
            image.loading = 'lazy';
            image.src = 'https://img.youtube.com/vi/' + encodeURIComponent(row.youtubeId) + '/hqdefault.jpg';
            const text = make('div');
            const title = make('button', row.title || row.youtubeId, 'media-cast-title');
            title.type = 'button';
            title.dataset.castVideo = row.youtubeId;
            title.onclick = () => editRow(row, title);
            const heading = make('h3');
            heading.append(title);
            const badges = make('div', '', 'media-cast-badges');
            const lookup = row.state === 'unmatched' ? extra.get(row.youtubeId) : null;
            const confidence = lookup ? 'medium' : row.confidence;
            badges.append(make('span', [row.tabLabel, row.subsectionLabel].filter(Boolean).join(' · ')),
                make('strong', stateLabels[row.state]));
            if (confidence) badges.append(make('strong', '확신도 ' + confidenceLabels[confidence], 'is-' + confidence));
            text.append(badges, heading);
            const reasons = lookup?.reasons || row.reasons;
            if (reasons.length) text.append(make('p', reasons.join(' · ')));
            if (row.state === 'review') {
                text.append(make('p', (row.before.join(', ') || '없음') + ' → ' + (row.names.join(', ') || '없음')));
            }
            if (row.state === 'unmatched' && !lookup) {
                text.append(make('p', '추정할 수 없어요. 제목을 눌러 멤버를 추가하세요.'));
            }
            item.append(check, image, text);
            const chips = make('div', '', 'media-cast-chips');
            for (const name of candidateNames(row)) {
                const chip = make('button', name);
                chip.type = 'button';
                chip.setAttribute('aria-pressed', String(!draft || draft.names.includes(name)));
                chip.onclick = () => {
                    const current = draftFor(row);
                    const included = !current.names.includes(name);
                    current.names = included ? [...current.names, name] : current.names.filter(value => value !== name);
                    current.edited = !sameNames(current.names, candidateNames(row));
                    chip.setAttribute('aria-pressed', String(included));
                    paintCount();
                };
                chips.append(chip);
            }
            if (row.before.length) {
                const clear = make('button', '멤버 비우기');
                clear.type = 'button';
                clear.onclick = () => {
                    const current = draftFor(row);
                    current.names = [];
                    current.edited = true;
                    paintRows();
                };
                chips.append(clear);
            }
            if (chips.childElementCount) item.append(chips);
            return item;
        }

        function paintRows() {
            const focused = document.activeElement?.dataset.castVideo;
            list.replaceChildren(...rows.map(renderRow));
            if (focused) list.querySelector('[data-cast-video="' + CSS.escape(focused) + '"]')?.focus({ preventScroll: true });
            paintCount();
        }

        function paintPager() {
            const nav = make('nav', '', 'ar-pager');
            nav.setAttribute('aria-label', '멤버 다중 수정 페이지');
            const group = make('div', '', 'ar-pager-nav');
            const pages = make('div', '', 'ar-pages');
            const button = (label, css, target, disabled = false) => {
                const control = make('button', label, css);
                control.type = 'button';
                control.disabled = disabled;
                control.onclick = () => load(target, '', true);
                return control;
            };
            group.append(button('이전', 'ar-pager-step', page - 1, page <= 1), pages,
                button('다음', 'ar-pager-step', page + 1, page >= totalPages));
            const first = Math.max(1, Math.min(page - 2, totalPages - 4));
            for (let i = first; i <= Math.min(totalPages, first + 4); i++) {
                const control = button(String(i), 'ar-pager-num', i);
                if (i === page) {
                    control.classList.add('is-current');
                    control.setAttribute('aria-current', 'page');
                }
                pages.append(control);
            }
            const jump = make('form', '', 'ar-page-jump');
            jump.noValidate = true;
            jump.setAttribute('aria-label', '페이지 이동');
            const input = make('input');
            input.type = 'number';
            input.min = '1';
            input.max = String(totalPages);
            input.value = String(page);
            input.setAttribute('aria-label', '이동할 페이지');
            const label = make('label', '', 'ar-page-jump-field');
            label.append(input);
            jump.append(make('span', page + ' / ' + totalPages, 'ar-page-jump-meta'), label, make('button', '이동'));
            jump.onsubmit = (event) => {
                event.preventDefault();
                const target = Math.max(1, Math.min(totalPages, Math.trunc(Number(input.value)) || 1));
                load(target, '', true);
            };
            nav.append(group, jump);
            const hadFocus = pager.contains(document.activeElement);
            pager.replaceChildren(nav);
            if (hadFocus) pages.querySelector('[aria-current=page]')?.focus({ preventScroll: true });
        }

        function invalidateMatchedIds() {
            matchedIds = null;
            matchedKey = null;
        }

        async function load(target = 1, message = '', scroll = false) {
            pending?.abort();
            const controller = new AbortController();
            pending = controller;
            const params = filteredParams();
            const key = params.toString();
            if (matchedKey !== key) invalidateMatchedIds();
            params.set('page', target);
            list.setAttribute('aria-busy', 'true');
            status.textContent = message + ' 목록을 불러오는 중…';
            paintCount();
            try {
                const idsRequest = matchedIds ? undefined : request('/ids?' + key, undefined, controller.signal)
                    .then(matched => new Set(matched.map(row => row.youtubeId)));
                const [listing, matched] = await Promise.allSettled([
                    request('/list?' + params, undefined, controller.signal),
                    idsRequest
                ]);
                if (pending !== controller || dialog.hidden) return;
                if (matched.status === 'rejected') invalidateMatchedIds();
                else if (idsRequest) {
                    matchedIds = matched.value;
                    matchedKey = key;
                }
                if (listing.status === 'rejected') throw listing.reason;
                const data = listing.value;
                rows = data.items;
                page = data.page;
                totalPages = data.totalPages;
                allowLookup = data.lookupAvailable;
                for (const row of rows) {
                    const draft = drafts.get(row.youtubeId);
                    if (draft && !sameNames(row.before, draft.before)) {
                        drafts.delete(row.youtubeId);
                        extra.delete(row.youtubeId);
                    }
                }
                status.textContent = [message, '총 ' + data.total.toLocaleString() + '개 · ' + totalPages + '쪽'].filter(Boolean).join(' ');
                paintRows();
                paintPager();
                if (scroll && !pager.contains(document.activeElement)) list.scrollIntoView({ block: 'nearest' });
            } catch {
                if (!controller.signal.aborted) {
                    status.textContent = message + ' 목록을 불러오지 못했습니다. 관리자 로그인과 연결을 확인해 주세요.';
                }
            } finally {
                if (pending === controller) {
                    pending = null;
                    list.setAttribute('aria-busy', 'false');
                    paintCount();
                }
            }
        }

        function resetFilters() {
            invalidateMatchedIds();
            clearTimeout(searchTimer);
            search.value = query = '';
            for (const [name, value] of Object.entries(defaults)) {
                const control = field(name);
                control.value = value;
                control.dispatchEvent(new Event('media-options'));
            }
            dateFilter.querySelectorAll('input[type=date]').forEach(input => {
                input.value = '';
                input.dispatchEvent(new Event('input'));
            });
            paintFilters();
        }

        function applyFilters() {
            clearTimeout(searchTimer);
            if (!composing) query = search.value.trim();
            paintFilters();
            load();
        }

        filters.addEventListener('change', (event) => {
            if (event.target.matches('select')) applyFilters();
        });
        filters.addEventListener('submit', (event) => {
            event.preventDefault();
            if (!dateFilter.querySelector('[data-date-popover]').hidden && window.closeArchiveOverlays) {
                window.closeArchiveOverlays();
            } else applyFilters();
        });
        dateFilter.addEventListener('archive-date-close', applyFilters);
        search.addEventListener('compositionstart', () => {
            composing = true;
            clearTimeout(searchTimer);
        });
        search.addEventListener('compositionend', () => {
            composing = false;
            clearTimeout(searchTimer);
            searchTimer = setTimeout(applyFilters, 250);
        });
        search.addEventListener('input', (event) => {
            if (composing || event.isComposing) return;
            clearTimeout(searchTimer);
            searchTimer = setTimeout(applyFilters, 250);
        });
        field('Reset').onclick = () => { resetFilters(); load(); };
        const filterToggle = field('FilterToggle');
        const setFilterExpanded = (expanded) => {
            filterToggle?.setAttribute('aria-expanded', String(expanded));
            filters.classList.toggle('is-expanded', expanded);
        };
        filterToggle?.addEventListener('click', () => setFilterExpanded(filterToggle.getAttribute('aria-expanded') !== 'true'));
        for (const [name, label] of Object.entries({ Tab: '분류', Sub: '속탭', Sort: '정렬', Confidence: '확신도', State: '상태' })) {
            enhanceSort(field(name), label);
        }

        trigger.onclick = () => {
            if (action || !dialog.hidden) return;
            drafts.clear();
            extra.clear();
            rows = [];
            page = 1;
            allowLookup = false;
            list.replaceChildren();
            pager.replaceChildren();
            resetFilters();
            setFilterExpanded(false);
            openArDialog(dialog);
            load();
        };
        dialog.addEventListener('media-dialog-close', () => {
            pending?.abort();
            clearTimeout(searchTimer);
            composing = false;
        });
        document.addEventListener('triples:media-saved', ({ detail }) => {
            if (dialog.hidden) return;
            const draft = drafts.get(detail.youtubeId);
            if (draft && !sameNames(draft.before, detail.names)) drafts.delete(detail.youtubeId);
            extra.delete(detail.youtubeId);
            invalidateMatchedIds();
            load(page);
        });

        field('All').onclick = async () => {
            const params = filteredParams().toString();
            action = true;
            paintCount();
            try {
                const selected = await request('/ids?' + params);
                if (dialog.hidden || params !== filteredParams().toString()) return;
                matchedIds = new Set(selected.map(row => row.youtubeId));
                matchedKey = params;
                let included = 0;
                for (const row of selected) {
                    let draft = drafts.get(row.youtubeId);
                    if (draft && !sameNames(draft.before, row.before)) {
                        drafts.delete(row.youtubeId);
                        draft = null;
                    }
                    if (!canApply(draft || { before: row.before, names: candidateNames(row) })) continue;
                    draftFor(row).selected = true;
                    included++;
                }
                status.textContent = included.toLocaleString() + '개 선택, 변경 대상이 아닌 '
                    + (selected.length - included).toLocaleString() + '개 제외';
                paintRows();
            } catch {
                if (dialog.hidden || params !== filteredParams().toString()) return;
                invalidateMatchedIds();
                status.textContent = '전체 선택 목록을 불러오지 못했습니다. 다시 시도해 주세요.';
            } finally {
                action = false;
                paintCount();
            }
        };
        field('Clear').onclick = async () => {
            if ([...drafts.values()].some(draft => draft.edited)) {
                const message = '선택과 변경한 멤버를 모두 지울까요?';
                const confirmed = window.SiteFeedback?.confirm
                    ? await window.SiteFeedback.confirm(message) : window.confirm(message);
                if (!confirmed) return;
            }
            drafts.clear();
            paintRows();
        };
        field('Lookup').onclick = async () => {
            const ids = rows.filter(row => row.state === 'unmatched' && !extra.has(row.youtubeId)).map(row => row.youtubeId);
            const batch = ids.slice(0, 20);
            action = true;
            paintCount();
            status.textContent = 'YouTube에서 추가 조회 중…';
            try {
                const found = await request('/youtube', batch);
                for (const [id, result] of Object.entries(found)) {
                    extra.set(id, result);
                    drafts.delete(id);
                }
                const limited = ids.length > batch.length ? ' · 한 번에 20개까지 조회했습니다.' : '';
                status.textContent = 'YouTube 추가 조회 · ' + Object.keys(found).length + '개 제안' + limited;
                paintRows();
            } catch {
                status.textContent = 'YouTube 추가 조회에 실패했습니다. 다시 시도해 주세요.';
            } finally {
                action = false;
                paintCount();
            }
        };
        field('Apply').onclick = async () => {
            if (action || pending) return;
            const selected = [];
            const skipped = new Map();
            const skip = (reason) => skipped.set(reason, (skipped.get(reason) || 0) + 1);
            for (const [youtubeId, draft] of drafts) {
                if (!draft.selected) continue;
                if (sameNames(draft.names, draft.before)) skip('변경 없음');
                else selected.push({ youtubeId, names: draft.names, before: draft.before });
            }
            action = true;
            paintCount();
            try {
                const hidden = matchedIds
                    ? selected.filter(item => !matchedIds.has(item.youtubeId)).length
                    : 0;
                if (selected.length >= 20 || hidden) {
                    const message = selected.length.toLocaleString() + '개 영상의 출연 멤버를 바꿉니다.'
                        + (hidden ? ' 이 중 ' + hidden.toLocaleString() + '개는 현재 필터 밖에 있습니다.' : '')
                        + ' 계속할까요?';
                    const confirmed = window.SiteFeedback?.confirm
                        ? await window.SiteFeedback.confirm(message) : window.confirm(message);
                    if (!confirmed || dialog.hidden) return;
                }
            } finally {
                action = false;
                paintCount();
            }
            action = true;
            list.inert = true;
            paintCount();
            let applied = 0;
            let interrupted = false;
            try {
                for (let i = 0; i < selected.length; i += 200) {
                    status.textContent = selected.length + '개 중 ' + i + '개 처리 중…';
                    const results = await request('', selected.slice(i, i + 200));
                    for (const result of results) {
                        if (result.applied) {
                            applied++;
                            drafts.delete(result.youtubeId);
                            extra.delete(result.youtubeId);
                        } else {
                            skip(result.reason);
                            if (result.reason === '다른 곳에서 먼저 수정됨') {
                                drafts.delete(result.youtubeId);
                                extra.delete(result.youtubeId);
                            }
                        }
                    }
                }
            } catch {
                interrupted = true;
            } finally {
                const messages = [applied + '개 적용.'];
                if (interrupted) messages.push('요청이 중단됐습니다. 최신 목록을 확인해 주세요.');
                for (const [reason, count] of skipped) messages.push(count + '개 건너뜀 (' + reason + ').');
                if (skipped.has('다른 곳에서 먼저 수정됨')) messages.push('해당 영상의 편집을 해제하고 최신 값을 다시 불러옵니다.');
                invalidateMatchedIds();
                const [, refresh] = await Promise.allSettled([
                    dialog.hidden ? undefined : load(page, messages.join(' ')),
                    applied || interrupted ? refreshSavedMedia?.() : undefined
                ]);
                if (refresh.status === 'rejected') status.textContent += ' 영상 목록을 새로고침해 주세요.';
                list.inert = false;
                action = false;
                paintCount();
            }
        };
    }
    bindCastSuggestions();

    function bindMemberForm(root) {
        if (!root || !window.MemberPortraitPicker) return;
        const picker = root.querySelector('.member-portrait-picker');
        if (!picker) return;
        const unitChecks = root.querySelector('[data-unit-checks]');
        if (formSuggestions.has(root)) {
            const summary = root.querySelector('[data-artist-tags]');
            if (summary) picker.before(summary);
            root.querySelector('[data-artist-chips]')?.setAttribute('data-show-all-names', '');
        }
        const paint = () => {
            window.MemberSelectionSummary?.paintArtistMeta(root);
            window.UnitCheckboxGroup?.syncFromMembers(unitChecks, MemberPortraitPicker.selectedValues(picker));
            formSuggestions.get(root)?.paint();
        };
        const changed = () => {
            const suggestions = formSuggestions.get(root);
            if (suggestions) suggestions.touched = true;
            paint();
        };
        MemberPortraitPicker.bindMultiSelect(picker, {
            multi: true, onChange: changed,
            selectOnly(name) {
                const checked = [...(unitChecks?.querySelectorAll('input:checked') || [])];
                const group = window.UnitCheckboxGroup;
                if (!group || !checked.some(unit => group.parseMembers(unit).includes(name))) return false;
                group.setChecks(unitChecks, []);
                return true;
            }
        });
        window.UnitCheckboxGroup?.bindMemberHelper(unitChecks, {
            getMembers: () => MemberPortraitPicker.selectedValues(picker),
            applyMembers: (names) => {
                MemberPortraitPicker.setValues(picker, names);
                changed();
            },
            replaceOutsiders: true
        });
        paint();
    }

    function syncEditMembers() {
        const root = document.getElementById('mediaEditForm');
        window.MemberSelectionSummary?.paintArtistMeta(root);
    }

    const mediaEditForm = document.getElementById('mediaEditForm');
    const editTitle = document.getElementById('mediaEditTitle');
    let editInfoRequest;
    const formSuggestions = new Map();

    function bindFormSuggestions(form, editing) {
        const panel = form?.querySelector('[data-edit-member-suggestions]');
        const picker = form?.querySelector('.member-portrait-picker');
        if (!panel || !picker || !window.MemberPortraitPicker) return;
        const list = panel.querySelector('[data-edit-member-list]');
        const reason = panel.querySelector('[data-member-reason]');
        const available = new Set([...picker.querySelectorAll('.mpp-item')]
            .map(item => item.dataset.value || item.dataset.name));
        let names = [];
        let request;
        let timer;
        let metadata;
        const values = () => MemberPortraitPicker.selectedValues(picker);

        function sameSelection(left, right) {
            return left.length === right.length && left.every(name => right.includes(name));
        }

        function setMembers(selection) {
            MemberPortraitPicker.setValues(picker, selection);
            window.MemberSelectionSummary?.paintArtistMeta(form);
            window.UnitCheckboxGroup?.syncFromMembers(form.querySelector('[data-unit-checks]'), selection);
            paint();
        }

        function paint() {
            panel.hidden = !names.length;
            const selected = values();
            const same = names.length > 0 && sameSelection(names, selected);
            if ('open' in panel) panel.open = names.length > 0 && !same;
            const focused = document.activeElement?.dataset.selectInferred;
            list.replaceChildren();
            for (const name of names) {
                const pressed = selected.includes(name);
                const button = document.createElement('button');
                button.type = 'button';
                button.className = 'media-suggestion-chip';
                button.dataset.selectInferred = name;
                button.setAttribute('aria-pressed', String(pressed));
                const mark = document.createElement('span');
                mark.className = 'media-suggestion-chip__mark';
                mark.setAttribute('aria-hidden', 'true');
                mark.textContent = pressed ? '✓' : '+';
                const label = document.createElement('span');
                label.textContent = name;
                button.append(mark, label);
                button.addEventListener('click', () => {
                    state.touched = true;
                    const current = values();
                    setMembers(current.includes(name) ? current.filter(value => value !== name) : [...current, name]);
                });
                list.append(button);
                if (focused === name) button.focus({ preventScroll: true });
            }
        }

        async function analyze() {
            if (form.closest('.ar-dialog').hidden) return;
            const title = form.elements.namedItem('title')?.value.trim();
            if (!title) {
                names = [];
                reason.textContent = '';
                if (!editing && !state.touched) setMembers([]);
                else paint();
                return;
            }
            const controller = new AbortController();
            request = controller;
            const youtubeId = form.elements.namedItem('youtubeId')?.value;
            const info = metadata?.youtubeId === youtubeId ? metadata : null;
            try {
                const response = await fetch('/api/media/official/cast-suggestions/preview', {
                    method: 'POST', credentials: 'same-origin', signal: controller.signal,
                    headers: authHeaders({ 'Content-Type': 'application/json' }),
                    body: JSON.stringify({
                        youtubeId, title, editing, channelId: info?.channelId,
                        description: form.elements.namedItem('description')?.value || info?.description || '',
                        publishedOn: form.elements.namedItem('publishedOn')?.value,
                        tab: form.elements.namedItem('tab')?.value
                    })
                });
                if (!response.ok) return;
                const evidence = await response.json();
                if (controller.signal.aborted || form.closest('.ar-dialog').hidden ||
                    form.elements.namedItem('youtubeId')?.value !== youtubeId) return;
                names = (evidence.names || []).filter(name => available.has(name));
                reason.textContent = (evidence.reasons || []).join(' · ');
                if (!editing && !state.touched) setMembers(evidence.confidence === 'high' ? names : []);
                else paint();
            } catch (_) {
                // The picker remains usable when suggestions are unavailable.
            }
        }

        const state = {
            touched: false,
            paint,
            schedule(info) {
                if (info) metadata = info;
                request?.abort();
                clearTimeout(timer);
                if (!editing && !state.touched && names.length) {
                    names = [];
                    setMembers([]);
                }
                timer = setTimeout(analyze, 250);
            },
            reset() {
                request?.abort();
                clearTimeout(timer);
                metadata = null;
                state.touched = false;
                names = [];
                reason.textContent = '';
                paint();
            }
        };
        formSuggestions.set(form, state);
        form.addEventListener('input', event => {
            if (['title', 'description', 'publishedOn', 'youtubeId', 'tab'].includes(event.target.name)) state.schedule();
        });
    }

    bindFormSuggestions(mediaEditForm, true);
    bindFormSuggestions(document.getElementById('mediaAddForm'), false);
    editTitle?.addEventListener('input', () => {
        editInfoRequest?.abort();
        formStatus(mediaEditForm, '');
    });
    document.getElementById('mediaEditFetch')?.addEventListener('click', async () => {
        editInfoRequest?.abort();
        const request = new AbortController();
        editInfoRequest = request;
        const id = document.getElementById('mediaEditId').value;
        formStatus(mediaEditForm, '영상 제목을 불러오는 중…');
        try {
            const data = await resolveYoutube(id, request.signal);
            if (request.signal.aborted) return;
            if (missingTitle(data.title)) throw new Error('missing title');
            editTitle.value = data.title;
            formSuggestions.get(mediaEditForm)?.schedule(data);
            formStatus(mediaEditForm, '제목을 불러왔습니다. 저장하면 반영됩니다.');
        } catch (_) {
            if (!request.signal.aborted) formStatus(mediaEditForm, titleError, true);
        }
    });
    bindMemberForm(mediaEditForm);
    mediaEditForm?.addEventListener('submit', (event) => {
        event.preventDefault();
        if (mediaEditForm.reportValidity()) saveMediaForm(mediaEditForm);
    });
    bindMemberForm(document.getElementById('mediaAddForm'));
    bindMemberForm(document.getElementById('mediaSocialForm'));

    function videoFrom(trigger) {
        const id = trigger?.getAttribute('data-ytid') || '';
        return byId.get(id) || recommendations.get(id) || (featuredVideo?.youtubeId === id ? featuredVideo : null) || {
            youtubeId: id,
            tab: trigger?.dataset.tab || '',
            tabLabel: trigger?.dataset.kind || '',
            subsection: trigger?.dataset.subsection || '',
            title: trigger?.dataset.title || trigger?.querySelector('strong')?.textContent || '',
            description: '',
            publishedOn: '',
            publishedLabel: trigger?.dataset.published || '',
            duration: trigger?.dataset.duration || '',
            viewCountFmt: trigger?.dataset.views || '',
            artistNames: ''
        };
    }

    function openEdit(video, fresh = false, focusMembers = false) {
        if (!fresh) video = latestVideo(video);
        if (!editModal || !video || !video.youtubeId) return;
        formSuggestions.get(mediaEditForm)?.reset();
        rememberPlace();
        if (!fresh) currentVideo = video;
        const tab = document.getElementById('mediaEditTab');
        const id = document.getElementById('mediaEditId');
        const date = document.getElementById('mediaEditDate');
        const desc = document.getElementById('mediaEditDesc');
        const social = isSocialKey(video.youtubeId);
        if (tab) tab.value = video.tab || 'contents';
        setPlatformFields(mediaEditForm, '[data-social-edit]', social);
        const platform = document.getElementById('mediaEditProvider');
        const source = document.getElementById('mediaEditSocialUrl');
        const duration = document.getElementById('mediaEditDuration');
        const lookup = document.getElementById('mediaEditFetch');
        if (platform) platform.value = video.providerLabel || '';
        if (source) source.value = video.sourceUrl || '';
        if (duration) duration.value = video.duration || '';
        if (lookup) lookup.hidden = lookup.disabled = social;
        if (editTitle) {
            editTitle.maxLength = social ? 200 : 255;
            editTitle.required = social;
        }
        editPreview = {
            youtubeId: video.youtubeId,
            tab: video.tab || '',
            tabLabel: video.tabLabel || '',
            tabColor: video.tabColor,
            subsection: video.subsection || '',
            subsectionColor: video.subsectionColor,
            subsectionLabel: video.subsectionLabel || ''
        };
        editKindSaved = false;
        syncSubsectionField(document.getElementById('mediaEditForm'), video.subsection || '');
        if (id) {
            id.value = video.youtubeId;
            id.form.action = '/media/official/' + encodeURIComponent(video.youtubeId) + '/edit';
        }
        if (date) {
            date.value = String(video.publishedOn || '').slice(0, 10);
            date.dispatchEvent(new Event('input'));
        }
        if (desc) {
            desc.value = video.description || '';
            desc.defaultValue = desc.value;
        }
        editInfoRequest?.abort();
        if (editTitle) editTitle.value = editTitle.defaultValue = video.title || '';
        const names = String(video.artistNames || '').split(',').map((name) => name.trim()).filter(Boolean);
        window.UnitCheckboxGroup?.setChecks(editModal.querySelector('[data-unit-checks]'), []);
        if (window.MemberPortraitPicker && editPicker) {
            MemberPortraitPicker.setValues(editPicker, names);
            syncEditMembers();
        }
        window.UnitCheckboxGroup?.syncFromMembers(editModal.querySelector('[data-unit-checks]'), names);
        openArDialog(editModal);
        formSuggestions.get(mediaEditForm)?.schedule();
        if (focusMembers && editPicker) {
            editPicker.scrollIntoView({ block: 'center' });
            (editPicker.querySelector('.mpp-item.is-active') || editPicker.querySelector('.mpp-item'))
                ?.focus({ preventScroll: true });
        }
    }

    function applyHero(item) {
        const hero = document.querySelector('.media-feature__hero');
        if (!hero || !item || !item.youtubeId) return;
        featuredVideo = item;
        hero.classList.remove('is-empty');
        const tab = item.tab || 'mv';
        hero.href = '/media/official/' + encodeURIComponent(item.youtubeId);
        hero.dataset.ytid = item.youtubeId;
        hero.dataset.siteTarget = '#ytModal';
        const still = hero.querySelector('.media-feature__still');
        const social = isSocialKey(item.youtubeId);
        if (still) {
            still.hidden = social && !item.coverUrl;
            still.dataset.noPlaceholder = '1';
            if (social) {
                delete still.dataset.ytStill;
                still.removeAttribute('src');
                still.removeAttribute('srcset');
                if (item.coverUrl) still.src = item.coverUrl;
            } else {
                still.dataset.ytStill = item.youtubeId;
                still.src = 'https://i.ytimg.com/vi/' + encodeURIComponent(item.youtubeId) + '/maxresdefault.jpg';
            }
        }
        const title = document.getElementById('mediaFeatureTitle');
        if (title) title.textContent = item.title || '';
        const meta = document.getElementById('mediaFeatureMeta');
        if (meta) {
            const bits = [];
            if (social) bits.push(item.providerLabel || '');
            else if (item.viewCountFmt) bits.push('조회수 ' + item.viewCountFmt);
            if (item.publishedLabel) bits.push(item.publishedLabel);
            meta.textContent = bits.join(' · ');
        }
        const duration = document.getElementById('mediaFeatureDuration');
        if (duration) duration.textContent = item.duration || '';
    }

    function focusPlaylist() {
        const current = playlistList?.querySelector('.media-playlist__item');
        if (current) focusPlaylistItem(current);
    }

    function durationSeconds(raw) {
        const parts = String(raw || '').trim().split(':');
        if (parts.length < 2 || parts.length > 3) return null;
        const nums = parts.map((part) => Number(part));
        if (nums.some((num) => Number.isNaN(num))) return null;
        return nums.length === 2 ? nums[0] * 60 + nums[1] : nums[0] * 3600 + nums[1] * 60 + nums[2];
    }

    let pickRows = null;
    let pickRowsPending = null;
    const pickFilters = document.getElementById('mediaPickMini');
    const pickDateFilter = pickFilters?.querySelector('[data-date-filter]');

    function pickDateRange() {
        const from = pickDateFilter?.querySelector('[data-date-from]')?.value || '';
        const to = pickDateFilter?.querySelector('[data-date-to]')?.value || '';
        return from && to && from > to ? [to, from] : [from, to];
    }

    function foldPickTitle(value) {
        return String(value || '').normalize('NFC').toLowerCase()
            .replace(/[\u0000-\u001f\u007f-\u009f\u200b\ufeff]/g, '').replace(/\s+/g, ' ').trim();
    }

    function pickCatalog() {
        if (Array.isArray(pickRows)) return pickRows;
        const node = document.getElementById('mediaPickCatalog');
        let rows = [];
        try {
            rows = JSON.parse(node?.textContent || '[]');
        } catch (error) {
            rows = [];
        }
        if (!Array.isArray(rows) || !rows.length) return [...byId.values()];
        return rows.filter((row) => row?.youtubeId);
    }

    function loadPickCatalog() {
        if (Array.isArray(pickRows)) return Promise.resolve(pickRows);
        if (pickRowsPending) return pickRowsPending;
        const pending = fetch('/api/media/official/pick-catalog?includeShorts=true', {
            credentials: 'same-origin',
            cache: 'no-store',
            headers: { Accept: 'application/json' }
        }).then((response) => {
            if (!response.ok) throw new Error('pick catalog');
            return response.json();
        }).then((rows) => {
            if (pickRowsPending !== pending) return pickCatalog();
            pickRows = Array.isArray(rows) ? rows.filter((row) => row?.youtubeId) : [];
            return pickRows;
        }).catch(() => {
            if (pickRowsPending === pending) pickRowsPending = null;
            return pickCatalog();
        });
        pickRowsPending = pending;
        return pending;
    }

    function pickSelectedMembers() {
        const picker = document.getElementById('media-pick-picker');
        if (!window.MemberPortraitPicker || !picker) return [];
        return MemberPortraitPicker.selectedValues(picker);
    }

    function pickFiltersActive() {
        const tab = document.getElementById('mediaPickTab')?.value || '';
        const sub = document.getElementById('mediaPickSub')?.value || '';
        const query = document.getElementById('mediaPickSearch')?.value || '';
        const sort = document.getElementById('mediaPickSort')?.value || 'latest';
        const [from, to] = pickDateRange();
        return Boolean(tab || sub || query.trim() || from || to || pickSelectedMembers().length || (sort && sort !== 'latest'));
    }

    function resetPickFilters() {
        const tab = document.getElementById('mediaPickTab');
        const search = document.getElementById('mediaPickSearch');
        const sort = document.getElementById('mediaPickSort');
        if (tab) {
            tab.value = '';
            tab.dispatchEvent(new Event('media-options'));
        }
        paintPickSubs();
        if (search) search.value = '';
        if (sort) {
            sort.value = 'latest';
            sort.dispatchEvent(new Event('media-options'));
        }
        pickDateFilter?.querySelectorAll('input[type="date"]').forEach((input) => {
            input.value = '';
            input.dispatchEvent(new Event('input'));
        });
        const picker = document.getElementById('media-pick-picker');
        if (window.MemberPortraitPicker && picker) MemberPortraitPicker.setValues(picker, []);
        const toggle = document.getElementById('mediaPickMemberToggle');
        const count = document.getElementById('mediaPickMemberCount');
        window.MemberSelectionSummary?.paintToggle(toggle, count, [], '멤버 선택');
        toggle?.closest('.ar-member-filter')?.classList.remove('is-filtered');
        if (pickDateFilter) applyPickDates();
        else resetPickPage();
    }

    function paintPickReset() {
        const row = document.querySelector('#mediaPickMini .media-pick-search-row');
        const existing = document.getElementById('mediaPickReset');
        if (!row || !pickFiltersActive()) {
            existing?.remove();
            return;
        }
        if (existing) return;
        const button = document.createElement('button');
        button.type = 'button';
        button.className = 'site-btn site-btn--reset';
        button.id = 'mediaPickReset';
        button.textContent = '초기화';
        button.addEventListener('click', resetPickFilters);
        row.append(button);
    }

    function paintPickSubs() {
        const field = document.getElementById('mediaPickSubField');
        const sub = document.getElementById('mediaPickSub');
        if (!field || !sub) return;
        const choices = subsectionChoicesFor(document.getElementById('mediaPickTab')?.value || '');
        const current = sub.value;
        sub.replaceChildren();
        const all = document.createElement('option');
        all.value = '';
        all.textContent = '전체';
        sub.append(all);
        choices.forEach((choice) => {
            const option = document.createElement('option');
            option.value = choice.key;
            option.textContent = choice.label;
            sub.append(option);
        });
        const show = choices.length > 0;
        field.hidden = !show;
        sub.hidden = !show;
        sub.disabled = !show;
        sub.value = choices.some((choice) => choice.key === current) ? current : '';
        sub.dispatchEvent(new Event('media-options'));
    }

    function pickFiltered() {
        const tab = document.getElementById('mediaPickTab')?.value || '';
        const sub = document.getElementById('mediaPickSub')?.value || '';
        const query = foldPickTitle(document.getElementById('mediaPickSearch')?.value);
        const sort = document.getElementById('mediaPickSort')?.value || 'latest';
        const [from, to] = pickDateRange();
        const members = pickSelectedMembers().map((name) => String(name).trim().toLowerCase().replace(/\s+/g, ''));
        const rows = pickCatalog().filter((row) => {
            if (tab && row.tab !== tab) return false;
            if (sub && row.subsection !== sub) return false;
            if (query && !foldPickTitle(row.title).includes(query)) return false;
            if (from || to) {
                const day = String(row.publishedOn || '').slice(0, 10);
                if (!day || (from && day < from) || (to && day > to)) return false;
            }
            if (members.length) {
                const names = String(row.artistNames || '').split(',').map((name) => name.trim().toLowerCase().replace(/\s+/g, '')).filter(Boolean);
                if (!members.some((member) => names.includes(member))) return false;
            }
            return true;
        });
        const published = (row) => Date.parse(String(row.publishedOn || '').slice(0, 10));
        const views = (row) => Number(row.views) || 0;
        const compare = (left, right, descending = false) => {
            const leftKnown = Number.isFinite(left);
            const rightKnown = Number.isFinite(right);
            if (!leftKnown || !rightKnown) return Number(rightKnown) - Number(leftKnown);
            return descending ? right - left : left - right;
        };
        const id = (row) => Number(row.id) || 0;
        rows.sort((left, right) => {
            if (sort === 'registered') return id(right) - id(left);
            if (sort === 'oldest') return compare(published(left), published(right)) || id(left) - id(right);
            if (sort === 'views') return views(right) - views(left) || id(right) - id(left);
            if (sort === 'viewsAsc') return views(left) - views(right) || id(left) - id(right);
            if (sort === 'short') return compare(durationSeconds(left.duration), durationSeconds(right.duration)) || id(left) - id(right);
            if (sort === 'long') {
                return compare(durationSeconds(left.duration), durationSeconds(right.duration), true) || id(right) - id(left);
            }
            return compare(published(left), published(right), true) || id(right) - id(left);
        });
        return rows;
    }

    const PICK_PAGE_SIZE = 12;
    let pickPage = 1;
    const pickChecked = new Set();

    function paintPickCount() {
        const count = document.getElementById('mediaPickCount');
        if (!count) return;
        const label = pickChecked.size + '개 선택';
        if (count.textContent !== label) count.textContent = label;
        count.classList.toggle('is-active', pickChecked.size > 0);
    }

    function paintPickPage() {
        paintPickCount();
        const grid = document.getElementById('mediaPickGrid');
        const pager = document.getElementById('mediaPickPager');
        if (!grid) return;
        grid.replaceChildren();
        const videos = pickFiltered();
        if (!videos.length) {
            const empty = document.createElement('p');
            empty.className = 'media-pick-empty';
            empty.textContent = '담을 수 있는 영상이 없습니다.';
            grid.appendChild(empty);
            pager?.replaceChildren();
            return;
        }
        const totalPages = Math.max(1, Math.ceil(videos.length / PICK_PAGE_SIZE));
        pickPage = Math.min(totalPages, Math.max(1, pickPage));
        const start = (pickPage - 1) * PICK_PAGE_SIZE;
        videos.slice(start, start + PICK_PAGE_SIZE).forEach((item) => {
            const card = document.createElement('label');
            card.className = 'media-pick-card';
            const check = document.createElement('input');
            check.type = 'checkbox';
            check.className = 'media-pick-check';
            check.value = item.youtubeId;
            check.checked = pickChecked.has(item.youtubeId);
            check.setAttribute('aria-label', (item.title || '영상') + ' 선택');
            check.addEventListener('change', () => {
                if (check.checked) pickChecked.add(item.youtubeId);
                else pickChecked.delete(item.youtubeId);
                paintPickCount();
            });
            const thumb = document.createElement('span');
            thumb.className = 'media-pick-thumb';
            thumb.append(sourcePreview(item));
            const copy = document.createElement('span');
            copy.className = 'media-pick-copy';
            const kind = document.createElement('small');
            const tabText = item.tabLabel || '';
            const subText = item.subsectionLabel || '';
            kind.textContent = subText ? tabText + ' · ' + subText : tabText;
            const title = document.createElement('strong');
            title.textContent = item.title || '';
            copy.append(kind, title);
            card.append(check, thumb, copy);
            grid.appendChild(card);
        });
        if (!pager) return;
        pager.replaceChildren();
        if (totalPages < 2) return;
        const nav = document.createElement('nav');
        nav.className = 'ar-panel ar-pager';
        nav.setAttribute('aria-label', '재생목록 영상 페이지');
        const group = document.createElement('div');
        group.className = 'ar-pager-nav';
        const prev = document.createElement('button');
        prev.type = 'button';
        prev.className = 'ar-pager-step' + (pickPage <= 1 ? ' is-disabled' : '');
        prev.textContent = '이전';
        prev.addEventListener('click', () => { pickPage -= 1; paintPickPage(); });
        const pages = document.createElement('div');
        pages.className = 'ar-pages';
        const from = Math.max(1, Math.min(pickPage - 2, Math.max(1, totalPages - 4)));
        const to = Math.min(totalPages, from + 4);
        for (let i = from; i <= to; i += 1) {
            const num = document.createElement('button');
            num.type = 'button';
            num.className = 'ar-pager-num' + (i === pickPage ? ' is-current' : '');
            num.textContent = String(i);
            num.addEventListener('click', () => { pickPage = i; paintPickPage(); });
            pages.append(num);
        }
        const next = document.createElement('button');
        next.type = 'button';
        next.className = 'ar-pager-step' + (pickPage >= totalPages ? ' is-disabled' : '');
        next.textContent = '다음';
        next.addEventListener('click', () => { pickPage += 1; paintPickPage(); });
        group.append(prev, pages, next);
        const jump = document.createElement('form');
        jump.className = 'ar-page-jump';
        jump.setAttribute('aria-label', '페이지 이동');
        const meta = document.createElement('span');
        meta.className = 'ar-page-jump-meta';
        meta.append(String(pickPage), Object.assign(document.createElement('span'), { textContent: '/' }), String(totalPages));
        meta.querySelector('span').setAttribute('aria-hidden', 'true');
        const field = document.createElement('label');
        field.className = 'ar-page-jump-field';
        const input = document.createElement('input');
        input.type = 'number';
        input.min = '1';
        input.max = String(totalPages);
        input.value = String(pickPage);
        input.setAttribute('aria-label', '이동할 페이지');
        field.append(input);
        const go = document.createElement('button');
        go.type = 'submit';
        go.textContent = '이동';
        jump.append(meta, field, go);
        jump.addEventListener('submit', (event) => {
            event.preventDefault();
            pickPage = Number(input.value) || 1;
            paintPickPage();
        });
        nav.append(group, jump);
        pager.append(nav);
    }

    function openPickModal() {
        const modal = document.getElementById('mediaPickModal');
        if (!modal) return;
        pickPage = 1;
        pickChecked.clear();
        paintPickCount();
        paintPickSubs();
        paintPickReset();
        showModal(modal);
        loadPickCatalog().then(() => paintPickPage());
    }

    function resetPickPage() {
        pickPage = 1;
        paintPickReset();
        paintPickPage();
    }
    document.getElementById('mediaPickSearch')?.addEventListener('input', resetPickPage);
    document.getElementById('mediaPickTab')?.addEventListener('change', () => {
        paintPickSubs();
        resetPickPage();
    });
    document.getElementById('mediaPickSub')?.addEventListener('change', resetPickPage);
    document.getElementById('mediaPickSort')?.addEventListener('change', resetPickPage);
    document.getElementById('mediaPickAll')?.addEventListener('click', () => {
        pickFiltered().forEach((row) => {
            if (row.youtubeId) pickChecked.add(row.youtubeId);
        });
        paintPickPage();
    });
    document.getElementById('mediaPickClear')?.addEventListener('click', () => {
        pickFiltered().forEach((row) => pickChecked.delete(row.youtubeId));
        paintPickPage();
    });
    function applyPickDates() {
        if (!pickDateFilter) return;
        const [from, to] = pickDateRange();
        const label = pickDateFilter.querySelector('[data-date-toggle] .truncate');
        if (label) label.textContent = from || to ? from + ' ~ ' + to : '전체';
        pickDateFilter.classList.toggle('is-filtered', Boolean(from || to));
        resetPickPage();
    }
    pickFilters?.addEventListener('submit', (event) => {
        event.preventDefault();
        const popover = pickDateFilter?.querySelector('[data-date-popover]');
        if (popover && !popover.hidden && window.closeArchiveOverlays) window.closeArchiveOverlays();
        else applyPickDates();
    });
    pickDateFilter?.addEventListener('archive-date-close', applyPickDates);
    enhanceSort(document.getElementById('mediaPickTab'), '분류');
    enhanceSort(document.getElementById('mediaPickSub'), '속탭');
    enhanceSort(document.getElementById('mediaPickSort'), '정렬');
    paintPickSubs();
    (function bindPickMembers() {
        const toggle = document.getElementById('mediaPickMemberToggle');
        const count = document.getElementById('mediaPickMemberCount');
        const modal = document.getElementById('mediaPickMemberModal');
        const picker = document.getElementById('media-pick-picker');
        if (!toggle || !modal) return;
        const paintToggle = () => {
            const names = pickSelectedMembers();
            toggle.closest('.ar-member-filter')?.classList.toggle('is-filtered', names.length > 0);
            toggle.classList.toggle('is-open', modal.classList.contains('is-open'));
            toggle.setAttribute('aria-expanded', modal.classList.contains('is-open') ? 'true' : 'false');
            window.MemberSelectionSummary?.paintToggle(toggle, count, names, '멤버 선택');
        };
        toggle.addEventListener('click', () => {
            showModal(modal);
            modal.style.zIndex = '5100';
            paintToggle();
        });
        modal.addEventListener('site-modal:hidden', () => {
            paintToggle();
            resetPickPage();
        });
        if (window.MemberPortraitPicker && picker) {
            MemberPortraitPicker.bindMultiSelect(picker, {
                multi: true,
                onChange: paintToggle
            });
        }
    })();

    function confirmPicks() {
        const existing = readPlaylist();
        const seen = new Set(existing.map((item) => item.youtubeId));
        const incoming = [];
        const catalog = new Map(pickCatalog().concat(pickFiltered()).map((row) => [row.youtubeId, row]));
        pickChecked.forEach((id) => {
            const item = catalog.get(id) || byId.get(id);
            if (!item || seen.has(item.youtubeId)) return;
            seen.add(item.youtubeId);
            incoming.push(item);
        });
        writePlaylist([...incoming, ...existing]);
        const modal = document.getElementById('mediaPickModal');
        if (modal && window.SiteUi) window.SiteUi.modal(modal).hide();
        renderPlaylist();
    }

    let pickAsking = false;
    function pickNestedOpen() {
        const member = document.getElementById('mediaPickMemberModal');
        if (member?.classList.contains('is-open')) return true;
        const popover = pickDateFilter?.querySelector('[data-date-popover]');
        return Boolean(popover && !popover.hidden);
    }
    async function askSavePicks() {
        const modal = document.getElementById('mediaPickModal');
        if (pickAsking || !modal?.classList.contains('is-open')) return;
        if (pickChecked.size === 0) {
            if (window.SiteUi) window.SiteUi.modal(modal).hide();
            return;
        }
        pickAsking = true;
        try {
            const save = window.SiteFeedback
                ? await window.SiteFeedback.confirm('영상을 재생목록에 담겠습니까?', { accept: '네', cancel: '아니오' })
                : false;
            if (!modal.classList.contains('is-open')) return;
            if (save) confirmPicks();
            else if (window.SiteUi) window.SiteUi.modal(modal).hide();
        } finally {
            pickAsking = false;
        }
    }
    const pickModal = document.getElementById('mediaPickModal');
    pickModal?.addEventListener('site-modal:hidden', (event) => {
        if (event.target !== pickModal) return;
        pickChecked.clear();
        paintPickCount();
    });
    pickModal?.addEventListener('click', (event) => {
        const dismiss = event.target.closest?.('[data-site-dismiss="modal"]');
        if (!dismiss || !pickModal.contains(dismiss)) return;
        event.preventDefault();
        event.stopImmediatePropagation();
        askSavePicks();
    }, true);
    pickModal?.addEventListener('keydown', (event) => {
        if (event.key !== 'Escape' || !pickModal.classList.contains('is-open') || pickNestedOpen()) return;
        if (document.querySelector('.site-feedback-dialog[open]')) return;
        event.preventDefault();
        event.stopImmediatePropagation();
        askSavePicks();
    }, true);

    document.getElementById('ytModalEdit')?.addEventListener('click', () => {
        if (!currentVideo || !editModal) return;
        const video = latestVideo(currentVideo);
        window.SiteUi?.modal(ytModal).hide();
        openEdit(video, false, false);
    });

    document.getElementById('ytModalCastEdit')?.addEventListener('click', () => {
        if (!currentVideo || !editModal) return;
        const video = latestVideo(currentVideo);
        window.SiteUi?.modal(ytModal).hide();
        openEdit(video, false, true);
    });

    document.addEventListener('click', (event) => {
        if (event.target.closest('#mediaPickConfirm')) {
            event.preventDefault();
            confirmPicks();
            return;
        }
        const remove = event.target.closest('[data-playlist-remove]');
        if (remove) {
            event.preventDefault();
            event.stopPropagation();
            removePlaylist(remove.dataset.playlistRemove || '');
            return;
        }
        const edit = event.target.closest('[data-media-edit]');
        if (edit) {
            event.preventDefault();
            event.stopPropagation();
            openEdit(videoFrom(edit));
            return;
        }
        const add = event.target.closest('[data-playlist-add]');
        if (add) {
            event.preventDefault();
            event.stopPropagation();
            openPickModal();
            return;
        }
        const playlistItem = event.target.closest('#mediaPlaylistList .media-playlist__item');
        if (playlistItem) {
            event.preventDefault();
            focusPlaylistItem(playlistItem);
            return;
        }
        const card = event.target.closest('[data-site-target="#ytModal"][data-ytid]');
        if (!card || event.defaultPrevented || event.button !== 0
                || event.metaKey || event.ctrlKey || event.shiftKey || event.altKey) return;
        event.preventDefault();
        openVideo(card);
    });

    function focusPlaylistItem(link) {
        document.querySelectorAll('#mediaPlaylistList .media-playlist__item').forEach((item) => {
            item.classList.toggle('is-current', item === link);
            if (item === link) item.setAttribute('aria-current', 'true');
            else item.removeAttribute('aria-current');
        });
        const saved = readPlaylist().find((item) => item.youtubeId === link.dataset.ytid);
        applyHero(byId.get(link.dataset.ytid) || saved || videoFrom(link));
    }

    function stopYouTube() {
        requestedVideoId = null;
        if (youtubePlayer) {
            youtubePlayer.stopVideo();
        } else if (ytPlayer?.hasAttribute('src')) {
            youtubePlayerReady = null;
            // Detach the old iframe so late API callbacks cannot affect the next video.
            const replacement = ytPlayer.cloneNode(false);
            replacement.removeAttribute('src');
            ytPlayer.replaceWith(replacement);
            ytPlayer = replacement;
        }
    }

    ytModal?.addEventListener('site-modal:hidden', () => {
        cancelWatchTimer();
        refreshSuggestions();
        stopYouTube();
        window.MediaSocialPlayer?.clear(socialPlayer);
        ytModal.classList.remove('is-short-player');
        if (playerOpener?.isConnected) playerOpener.focus({ preventScroll: true });
        playerOpener = null;
        if (placeScroll != null) window.scrollTo({ top: placeScroll, behavior: 'instant' });
        if (!holdPlace) placeScroll = null;
    });

    function upgradeStills() {
    document.querySelectorAll('img[data-yt-still]').forEach((img) => {
        if (img.dataset.stillBound === '1') return;
        img.dataset.stillBound = '1';
        const use = (name) => {
            const id = img.dataset.ytStill;
            if (!id) return;
            img.dataset.fallback = name;
            img.src = 'https://i.ytimg.com/vi/' + id + '/' + name + '.jpg';
        };
        const soften = () => {
            if (img.dataset.fallback === 'hqdefault') return;
            if (img.naturalWidth > 0 && img.naturalWidth <= 120) {
                use(img.dataset.fallback === 'sddefault' ? 'hqdefault' : 'sddefault');
            }
        };
        img.addEventListener('error', () => {
            if (img.dataset.fallback === 'sddefault') use('hqdefault');
            else if (img.dataset.fallback !== 'hqdefault') use('sddefault');
        });
        img.addEventListener('load', soften);
        if (!img.dataset.ytStill) return;
        if (img.complete && img.naturalWidth === 0) use('sddefault');
        else if (img.complete) soften();
    });
    }

    capturePlaylist();
    upgradeStills();
    renderPlaylist();

    function authHeaders(extra) {
        if (window.AboutAdminAuth?.applyAuthHeaders) return window.AboutAdminAuth.applyAuthHeaders(extra);
        return extra || {};
    }

    function setField(id, value) {
        const el = document.getElementById(id);
        if (el && value != null) el.value = value;
    }

    let addInfoRequest;
    function urlError(message) {
        const input = document.getElementById('mediaAddUrl');
        const status = document.getElementById('mediaAddStatus');
        input?.setAttribute('aria-invalid', 'true');
        input?.focus();
        if (status) {
            status.classList.add('is-error');
            status.textContent = message;
        }
    }

    function clearUrlError() {
        document.getElementById('mediaAddUrl')?.removeAttribute('aria-invalid');
        const status = document.getElementById('mediaAddStatus');
        if (status) {
            status.classList.remove('is-error');
            status.textContent = '';
        }
    }

    document.getElementById('mediaAddUrl')?.addEventListener('input', () => {
        addInfoRequest?.abort();
        clearUrlError();
    });
    document.getElementById('mediaAddTitle')?.addEventListener('input', () => {
        addInfoRequest?.abort();
        clearUrlError();
        formStatus(document.getElementById('mediaAddForm'), '');
    });

    const titleError = '제목을 가져오지 못했습니다. 제목을 직접 입력하세요.';
    function missingTitle(title) {
        return !title?.trim() || /^(?:(?:https?:)?\/\/|(?:(?:www|m|music)\.)?(?:youtu\.be|youtube(?:-nocookie)?\.com)\/)\S+$/i.test(title.trim());
    }

    async function resolveYoutube(url, signal) {
        const res = await fetch('/api/media/official/resolve?urlOrId=' + encodeURIComponent(url), {
            credentials: 'same-origin', signal
        });
        if (!res.ok) throw new Error('resolve failed');
        return res.json();
    }

    function promptTitle() {
        formStatus(document.getElementById('mediaAddForm'), titleError, true);
        const status = document.getElementById('mediaAddStatus');
        if (status) status.textContent = '';
        document.getElementById('mediaAddTitle')?.focus();
    }

    async function fetchYoutubeInfo() {
        const input = document.getElementById('mediaAddUrl');
        const url = input?.value.trim();
        const statusEl = document.getElementById('mediaAddStatus');
        if (!url) {
            urlError('URL 또는 ID를 입력해주세요.');
            return false;
        }
        addInfoRequest?.abort();
        clearUrlError();
        const request = new AbortController();
        addInfoRequest = request;
        if (statusEl) statusEl.textContent = '영상 정보를 불러오는 중...';
        try {
            const data = await resolveYoutube(url, request.signal);
            if (request.signal.aborted || input.value.trim() !== url) return false;
            if (data.ok === false && !data.youtubeId) {
                const message = data.error || '영상 정보를 가져오지 못했습니다. URL을 확인하세요.';
                urlError(message);
                return false;
            }
            if (data.youtubeId) setField('mediaAddUrl', data.youtubeId);
            if (!missingTitle(data.title)) setField('mediaAddTitle', data.title);
            setField('mediaAddDuration', data.duration || '');
            setField('mediaAddViews', data.views != null ? data.views : '');
            setField('mediaAddViewsHidden', data.views != null ? data.views : '');
            formSuggestions.get(input.form)?.schedule(data);
            if (data.publishedOn) {
                setField('mediaAddDate', data.publishedOn);
                document.getElementById('mediaAddDate')?.dispatchEvent(new Event('input'));
            }
            const thumb = document.getElementById('mediaAddThumb');
            if (thumb) {
                thumb.replaceChildren();
                if (data.thumbnail) {
                    const wrap = document.createElement('div');
                    wrap.className = 'media-add-thumb';
                    const hint = document.createElement('p');
                    hint.className = 'ar-field-hint';
                    hint.textContent = '썸네일 미리보기';
                    const img = document.createElement('img');
                    img.src = data.thumbnail;
                    img.alt = '썸네일';
                    wrap.append(hint, img);
                    thumb.append(wrap);
                }
            }
            if (missingTitle(data.title)) {
                promptTitle();
                return false;
            }
            formStatus(document.getElementById('mediaAddForm'), '');
            if (statusEl) statusEl.textContent = '영상 정보를 불러왔습니다.';
            return true;
        } catch (error) {
            if (request.signal.aborted) return false;
            promptTitle();
            return false;
        } finally {
            if (addInfoRequest === request) addInfoRequest = null;
        }
    }

    function setPlatformFields(form, selector, enabled) {
        form?.querySelectorAll(selector).forEach((field) => {
            field.hidden = !enabled;
            field.querySelectorAll('input, button, textarea').forEach((input) => { input.disabled = !enabled; });
        });
    }

    function resetAddForm(preserveSection = false) {
        const form = document.getElementById('mediaAddForm');
        if (!form) return;
        addInfoRequest?.abort();
        const tab = form.elements.namedItem('tab');
        const subsection = form.elements.namedItem('subsection');
        const previousTab = tab?.value;
        const previousSubsection = subsection?.value;
        form.reset();
        formSuggestions.get(form)?.reset();
        if (tab && !preserveSection) tab.disabled = false;
        clearUrlError();
        if (preserveSection && tab && [...tab.options].some((option) => option.value === previousTab)) {
            tab.value = previousTab;
        }
        document.getElementById('mediaAddThumb')?.replaceChildren();
        const status = document.getElementById('mediaAddStatus');
        if (status) status.textContent = '';
        const picker = document.getElementById('media-add-picker');
        if (picker && window.MemberPortraitPicker) {
            MemberPortraitPicker.clear(picker);
            window.MemberSelectionSummary?.paintArtistMeta(form);
        }
        window.UnitCheckboxGroup?.setChecks(form.querySelector('[data-unit-checks]'), []);
        document.getElementById('mediaAddDate')?.dispatchEvent(new Event('input'));
        syncSubsectionField(form, preserveSection ? previousSubsection : '');
    }

    function subsectionKeys(value) {
        return String(value || '').split(',').map((key) => key.trim()).filter((key) => key && key.toLowerCase() !== 'all');
    }

    function bindSubsectionControl(select) {
        const field = select.closest('[data-subsection-field]');
        if (!field) return null;
        const ready = field.querySelector('[data-subsection-control]');
        if (ready) return ready;
        const root = document.createElement('div');
        root.className = 'media-sub-multi';
        root.dataset.subsectionControl = '';
        const trigger = document.createElement('button');
        trigger.type = 'button';
        trigger.className = 'media-sub-multi__trigger';
        trigger.setAttribute('aria-haspopup', 'listbox');
        trigger.setAttribute('aria-controls', select.id + 'Menu');
        trigger.setAttribute('aria-expanded', 'false');
        trigger.textContent = '전체';
        const menu = document.createElement('div');
        menu.className = 'media-sub-multi__menu';
        menu.hidden = true;
        menu.dataset.subsectionMenu = '';
        menu.id = select.id + 'Menu';
        menu.setAttribute('aria-label', '하위 탭');
        menu.setAttribute('role', 'listbox');
        menu.setAttribute('aria-multiselectable', 'true');
        const hidden = document.createElement('input');
        hidden.type = 'hidden';
        hidden.name = 'subsection';
        select.removeAttribute('name');
        select.setAttribute('aria-hidden', 'true');
        select.tabIndex = -1;
        select.before(root);
        root.append(trigger, select, menu, hidden);
        const setOpen = (open) => {
            menu.hidden = !open;
            trigger.setAttribute('aria-expanded', open ? 'true' : 'false');
            if (!open) return;
            const box = trigger.getBoundingClientRect();
            const spaceBelow = window.innerHeight - box.bottom - 8;
            const spaceAbove = box.top - 8;
            const openUp = spaceBelow < 180 && spaceAbove > spaceBelow;
            menu.style.position = 'fixed';
            menu.style.maxHeight = Math.max(96, Math.min(256, openUp ? spaceAbove : spaceBelow)) + 'px';
            menu.style.left = box.left + 'px';
            menu.style.width = box.width + 'px';
            if (openUp) {
                menu.style.top = 'auto';
                menu.style.bottom = (window.innerHeight - box.top + 6) + 'px';
            } else {
                menu.style.bottom = 'auto';
                menu.style.top = (box.bottom + 6) + 'px';
            }
        };
        trigger.addEventListener('click', () => setOpen(menu.hidden));
        document.addEventListener('click', (event) => {
            if (!root.contains(event.target)) setOpen(false);
        });
        root.closest('.ar-dialog-panel')?.addEventListener('scroll', () => setOpen(false), { passive: true });
        root.closest('#mediaSocialForm .ar-dialog-body')?.addEventListener('scroll', () => setOpen(false), { passive: true });
        return root;
    }

    function syncSubsectionField(form, selected) {
        if (!form) return;
        const field = form.querySelector('[data-subsection-field]');
        const select = form.querySelector('#mediaAddSub, #mediaEditSub, #mediaSocialSub');
        const tab = form.querySelector('[name=tab]');
        if (!field || !select || !tab || !field.contains(select)) return;
        const root = bindSubsectionControl(select);
        const hidden = root?.querySelector('input[name=subsection]');
        const trigger = root?.querySelector('.media-sub-multi__trigger');
        const menu = root?.querySelector('[data-subsection-menu]');
        const choices = subsectionChoicesFor(tab.value);
        const show = choices.length > 0;
        field.hidden = !show;
        select.disabled = !show;
        if (hidden) hidden.disabled = !show;
        select.replaceChildren();
        if (menu) menu.replaceChildren();
        if (!show) {
            if (hidden) hidden.value = '';
            return;
        }
        const wanted = new Set(subsectionKeys(selected));
        const picked = choices.filter((choice) => wanted.has(choice.key));
        const addItem = (value, label, color, on) => {
            const option = document.createElement('option');
            option.value = value;
            option.textContent = label;
            if (color) option.dataset.mediaColor = color;
            option.selected = on;
            select.append(option);
            const item = document.createElement('button');
            item.type = 'button';
            item.className = 'media-sub-multi__option';
            item.setAttribute('role', 'option');
            item.dataset.value = value;
            if (color) item.dataset.mediaColor = color;
            item.setAttribute('aria-selected', on ? 'true' : 'false');
            const mark = document.createElement('span');
            mark.className = 'media-sub-multi__mark';
            mark.setAttribute('aria-hidden', 'true');
            const text = document.createElement('span');
            text.className = 'media-sub-multi__label';
            text.textContent = label;
            item.append(mark, text);
            item.addEventListener('click', (event) => {
                event.stopPropagation();
                const current = new Set(subsectionKeys(hidden?.value));
                if (!value) current.clear();
                else if (current.has(value)) current.delete(value);
                else current.add(value);
                const next = choices.filter((choice) => current.has(choice.key)).map((choice) => choice.key);
                const index = option.index;
                syncSubsectionField(form, next.join(','));
                if (form.id === 'mediaEditForm') paintEditedKind();
                if (!event.detail) menu?.querySelectorAll('button')[index]?.focus();
            });
            menu?.append(item);
        };
        addItem('', '전체', '', picked.length === 0);
        choices.forEach((choice) => {
            addItem(choice.key, choice.label, choice.color || '', picked.some((item) => item.key === choice.key));
        });
        if (hidden && !hidden.disabled) hidden.value = picked.map((choice) => choice.key).join(',');
        if (trigger) {
            trigger.textContent = picked.length ? picked.map((choice) => choice.label).join(', ') : '전체';
            trigger.setAttribute('aria-label', '하위 탭 ' + trigger.textContent);
        }
    }

    document.getElementById('mediaAddTab')?.addEventListener('change', (event) => {
        syncSubsectionField(event.target.form, '');
    });
    document.getElementById('mediaEditTab')?.addEventListener('change', (event) => {
        syncSubsectionField(event.target.form, '');
        paintEditedKind();
    });
    document.getElementById('mediaEditSub')?.addEventListener('change', paintEditedKind);

    function openAddModal() {
        const dialog = document.getElementById('mediaAddModal');
        if (!dialog) return;
        rememberPlace();
        resetAddForm();
        openArDialog(dialog);
    }

    window.MediaSocialUpload?.bind({
        authorize: authHeaders,
        resetClassification(form) {
            syncSubsectionField(form, '');
        },
        open(dialog, form) {
            openArDialog(dialog);
            form.elements.provider.focus({ preventScroll: true });
        },
        close: closeArDialog,
        status: formStatus,
        async saved() {
            const current = form?.elements.namedItem('tab')?.value
                || new URLSearchParams(location.search).get('tab') || 'all';
            if (current === 'shorts' || current === 'all') await refreshSavedMedia?.();
            else location.assign('/media/official?tab=shorts');
        }
    });

    document.getElementById('mediaAddOpen')?.addEventListener('click', (event) => {
        event.preventDefault();
        openAddModal();
    });
    document.getElementById('mediaAddFetch')?.addEventListener('click', () => { fetchYoutubeInfo(); });

    document.getElementById('mediaAddForm')?.addEventListener('submit', async (event) => {
        event.preventDefault();
        const form = event.target;
        window.MemberSelectionSummary?.paintArtistMeta(form);
        const url = document.getElementById('mediaAddUrl');
        if (url && !url.value.trim()) {
            urlError('URL 또는 ID를 입력해주세요.');
            return;
        }
        if (!form.reportValidity()) return;
        const title = document.getElementById('mediaAddTitle');
        if (missingTitle(title?.value)) {
            const ok = await fetchYoutubeInfo();
            if (!ok || missingTitle(title?.value)) return;
        }
        if (window.SiteFeedback?.confirm && !await window.SiteFeedback.confirm('이 영상을 등록하시겠습니까?')) return;
        const viewsHidden = document.getElementById('mediaAddViewsHidden');
        if (viewsHidden) viewsHidden.disabled = !viewsHidden.value;
        await saveMediaForm(form);
    });

    async function saveMediaForm(form) {
        window.MemberSelectionSummary?.paintArtistMeta(form);
        const returnTo = form.elements.namedItem('returnTo');
        if (returnTo) returnTo.value = location.pathname + location.search;
        const submit = form.querySelector('button[type="submit"]');
        if (submit?.disabled) return;
        if (submit) submit.disabled = true;
        formStatus(form, '저장 중…');
        const doneBusy = window.SiteFeedback?.beginBusy?.();
        try {
            const body = new FormData(form);
            if (form === mediaEditForm && editTitle && editTitle.value === editTitle.defaultValue) {
                body.delete('title');
            }
            const desc = form.elements.namedItem('description');
            if (form.closest('.is-stacked') && desc && desc.value === desc.defaultValue) body.delete('description');
            const response = await fetch(form.action, {
                method: 'POST',
                body,
                credentials: 'same-origin',
                headers: authHeaders({ 'X-Requested-With': 'XMLHttpRequest' })
            });
            if (response.ok) {
                rememberCast(form);
                const adding = form.id === 'mediaAddForm';
                const dialog = form.closest('.ar-dialog');
                const additionScroll = adding ? placeScroll : null;
                holdPlace = true;
                if (adding && dialog && !dialog.hidden) {
                    resetAddForm(true);
                    formStatus(form, '영상을 등록했습니다.');
                    document.getElementById('mediaAddUrl')
                        ?.focus({ preventScroll: true });
                } else if (!adding) {
                    editKindSaved = true;
                    closeArDialog(dialog);
                    document.dispatchEvent(new CustomEvent('triples:media-saved', {
                        detail: { youtubeId: body.get('youtubeId'), names: body.getAll('artistNames') }
                    }));
                }
                try {
                    await refreshSavedMedia?.();
                    if (!adding && currentVideo && ytModal.classList.contains('is-open')) paintModalMembers(currentVideo);
                } catch (_) {
                    window.SiteFeedback?.alert('저장했습니다. 목록을 새로 고치지 못했습니다.');
                } finally {
                    if (adding && dialog && !dialog.hidden) placeScroll = additionScroll;
                }
                return;
            }
            const detail = (await response.text()).replace(/<[^>]+>/g, ' ').replace(/\s+/g, ' ').trim();
            const message = detail || '영상을 저장하지 못했습니다.';
            formStatus(form, message, true);
            window.SiteFeedback?.alert(message);
        } catch (error) {
            const message = '요청에 실패했습니다. 네트워크 연결을 확인해 주세요.';
            formStatus(form, message, true);
            window.SiteFeedback?.alert(message);
        } finally {
            holdPlace = false;
            if (typeof doneBusy === 'function') doneBusy();
            if (submit) submit.disabled = false;
        }
    }

    window.SiteTabManager?.create({
        id: 'mediaNavModal',
        trigger: '#mediaNavOpen',
        apiBase: '/api/media/official/nav/tabs',
        idKey: 'key',
        nameKey: 'label',
        title: '탭 관리',
        nameLabel: '탭 이름',
        nameMaxLength: 40,
        emptyText: '등록된 탭이 없습니다.',
        wholeLabel: '전체',
        fields: { color: true },
        deleteCopy: (name) => '「' + name + '」 탭을 삭제할까요? 영상은 가장 비슷한 탭이나 기타로 옮겨집니다. 옮길 곳이 없으면 보류함에 남습니다.',
        childView: (row) => ({
            apiBase: '/api/media/official/nav/tabs/' + encodeURIComponent(row.key) + '/subsections',
            title: row.label + ' 속탭 관리',
            nameLabel: '속탭 이름',
            emptyText: '등록된 속탭이 없습니다.',
            deleteCopy: (name) => '「' + name + '」 속탭을 삭제할까요? 영상은 다른 속탭이나 탭으로 옮겨집니다. 옮길 곳이 없으면 상위 탭의 전체에 남습니다.'
        }),
        onOpen: rememberPlace,
        onChange: async () => {
            const response = await fetch('/api/media/official/nav', {
                credentials: 'same-origin', cache: 'no-store', headers: authHeaders({ Accept: 'application/json' })
            });
            if (!response.ok) throw new Error('탭을 가져오지 못했습니다.');
            await refreshAfterNav(await response.json());
        }
    });

    document.addEventListener('media-views', (event) => {
        const rows = Array.isArray(event.detail) ? event.detail : [];
        rows.forEach((row) => {
            if (!row || !row.youtubeId) return;
            const item = byId.get(row.youtubeId);
            if (item) {
                item.views = row.views;
                item.viewCountFmt = row.viewCountFmt || '';
            }
            document.querySelectorAll('[data-ytid]').forEach((node) => {
                if (node.getAttribute('data-ytid') === row.youtubeId) node.dataset.views = row.viewCountFmt || '';
            });
        });
        if (currentVideo?.youtubeId) {
            const row = rows.find((item) => item.youtubeId === currentVideo.youtubeId);
            if (row) {
                currentVideo.viewCountFmt = row.viewCountFmt || '';
                currentVideo.views = row.views;
                paintPlayerMeta(currentVideo);
            }
        }
        const hero = document.querySelector('.media-feature__hero');
        const featured = rows.find((item) => item.youtubeId === hero?.dataset.ytid);
        if (featured) {
            const source = byId.get(featured.youtubeId) || featuredVideo;
            const bits = [];
            if (featured.viewCountFmt) bits.push('조회수 ' + featured.viewCountFmt);
            if (source?.publishedLabel) bits.push(source.publishedLabel);
            const meta = document.getElementById('mediaFeatureMeta');
            if (meta) meta.textContent = bits.join(' · ');
        }
    });

    let deletionPending = false;
    // Handle media deletion before the site's general confirmation handler.
    document.addEventListener('submit', async (event) => {
        const form = event.target;
        if (event.defaultPrevented || !form.matches?.('form[data-media-delete]')) return;
        event.preventDefault();
        if (deletionPending) return;
        deletionPending = true;
        const fromPlayer = form.id === 'ytModalDelete';
        const card = form.closest('article.media-card, article.media-short');
        const section = card?.matches('.media-card') ? '.media-archive' : '.media-shorts';
        const cardIndex = card ? Array.from(card.parentElement.children).indexOf(card) : -1;
        const view = location.pathname + location.search;
        const scroll = window.scrollY;
        const submit = form.querySelector('button[type="submit"]');
        let doneBusy;
        try {
            if (!fromPlayer) placeScroll = scroll;
            holdPlace = true;
            if (fromPlayer) window.SiteUi?.modal(ytModal).hide();
            const message = form.getAttribute('data-confirm');
            if (message) {
                const confirmed = window.SiteFeedback?.confirm ? await window.SiteFeedback.confirm(message, {
                    accept: form.getAttribute('data-confirm-accept') || undefined,
                    title: form.getAttribute('data-confirm-title') || undefined,
                    compact: form.hasAttribute('data-confirm-compact')
                }) : window.confirm(message);
                if (!confirmed) return;
            }
            if (submit) submit.disabled = true;
            const returnTo = form.elements.namedItem('returnTo');
            if (returnTo) returnTo.value = view;
            doneBusy = window.SiteFeedback?.beginBusy?.();
            const response = await fetch(form.action, {
                method: 'POST',
                body: new FormData(form),
                credentials: 'same-origin',
                headers: authHeaders({ 'X-Requested-With': 'XMLHttpRequest' })
            });
            if (!response.ok) {
                window.SiteFeedback?.alert('영상을 삭제하지 못했습니다.');
                return;
            }
            try {
                if (view !== location.pathname + location.search) placeScroll = window.scrollY;
                const key = form.elements.namedItem('youtubeId')?.value;
                if (isSocialKey(key)) removePlaylist(key);
                await refreshSavedMedia?.();
            } catch {
                card?.remove();
                window.SiteFeedback?.alert('삭제했습니다. 목록을 새로 고치지 못했습니다.');
            }
            if (card && !card.isConnected && view === location.pathname + location.search
                    && document.activeElement === document.body) {
                const refreshed = document.querySelector(section);
                const cards = refreshed?.querySelectorAll('article.media-card, article.media-short') ?? [];
                const heading = refreshed?.querySelector('h2');
                const next = cards[Math.min(cardIndex, cards.length - 1)]?.querySelector('a[href]') ?? heading;
                if (next && next === heading) next.tabIndex = -1;
                next?.focus({ preventScroll: true });
            }
        } catch (_) {
            window.SiteFeedback?.alert('요청에 실패했습니다. 네트워크 연결을 확인해 주세요.');
        } finally {
            holdPlace = false;
            deletionPending = false;
            placeScroll = null;
            if (typeof doneBusy === 'function') doneBusy();
            if (submit) submit.disabled = false;
        }
    }, true);

    function followMemberLink(link) {
        const href = link.getAttribute('href') || link.dataset.memberHref;
        if (!href) return;
        location.assign(href);
    }

    document.addEventListener('click', (event) => {
        const link = event.target.closest?.('.media-member-link');
        if (!link) return;
        event.preventDefault();
        event.stopPropagation();
        followMemberLink(link);
    }, true);

    document.addEventListener('keydown', (event) => {
        if (event.key !== 'Enter' && event.key !== ' ') return;
        const link = event.target.closest?.('.media-member-link');
        if (!link || link.tagName === 'A') return;
        event.preventDefault();
        event.stopPropagation();
        followMemberLink(link);
    }, true);

    if (window.__openMediaVideo) {
        const opener = document.createElement('a');
        opener.setAttribute('data-ytid', window.__openMediaVideo);
        openVideo(opener);
        const url = new URL(location.href);
        if (url.searchParams.has('video')) {
            url.searchParams.delete('video');
            history.replaceState(history.state, '', url.pathname + url.search);
        }
    }

    if (window.__openMediaAdd) openAddModal();
    const initialEdit = document.getElementById('mediaEditVideo');
    if (initialEdit) {
        const [video] = JSON.parse(initialEdit.textContent);
        if (video) openEdit(video);
    }
})();

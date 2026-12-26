(() => {
    const back = document.getElementById('gaBack');
    if (back && document.referrer) {
        try {
            const previous = new URL(document.referrer);
            if (previous.origin === location.origin && previous.pathname === '/cosmo/gravity'
                && previous.searchParams.get('view') !== 'stats') {
                back.href = previous.pathname + previous.search;
                back.addEventListener('click', event => {
                    if (event.button || event.ctrlKey || event.metaKey || event.shiftKey || event.altKey) return;
                    if (!history.length || !window.navigation?.canGoBack) return;
                    const prior = window.navigation.entries().find(entry => entry.index === window.navigation.currentEntry.index - 1);
                    if (prior?.url !== previous.href) return;
                    event.preventDefault();
                    history.back();
                });
            }
        } catch (_) {
            // 잘못된 referrer 문자열은 무시하고 기본 목록 링크를 유지한다.
        }
    }

    for (const img of document.querySelectorAll('.ga-image img')) {
        const hide = () => { img.hidden = true; };
        img.addEventListener('error', hide);
        if (img.complete && img.naturalWidth === 0) hide();
    }

    const tip = document.createElement('div');
    tip.className = 'ga-tooltip';
    tip.hidden = true;
    let hover = null;
    let focus = null;

    function showTip() {
        const target = focus || hover;
        tip.hidden = !target;
        if (!target) return;
        tip.textContent = target.dataset.tip;
        const bounds = target.getBoundingClientRect();
        tip.style.left = Math.max(8, Math.min(bounds.left, innerWidth - tip.offsetWidth - 8)) + 'px';
        const above = bounds.top - tip.offsetHeight - 6;
        tip.style.top = (above >= 8 ? above : Math.max(8, Math.min(bounds.bottom + 6, innerHeight - tip.offsetHeight - 8))) + 'px';
    }

    const bars = document.querySelectorAll('[data-tip]');
    if (bars.length) {
        document.body.append(tip);
        bars.forEach(bar => {
            bar.addEventListener('mouseenter', () => { hover = bar; showTip(); });
            bar.addEventListener('mouseleave', () => { hover = null; showTip(); });
            bar.addEventListener('focus', () => { focus = bar; showTip(); });
            bar.addEventListener('blur', () => { focus = null; showTip(); });
        });
        window.addEventListener('scroll', showTip);
        window.addEventListener('resize', showTip);
        window.addEventListener('keydown', event => {
            if (event.key !== 'Escape') return;
            hover = null;
            focus = null;
            showTip();
        });
    }

    const members = document.getElementById('gaMembers');
    const sort = document.querySelector('.ga-sort');
    if (!members || !sort) return;
    const rows = [...members.children];
    const buttons = [...sort.querySelectorAll('button')];
    const suffix = {como: ' COMO', wins: '회 1위', appearances: '회 후보'};
    sort.hidden = false;
    buttons.forEach(button => button.addEventListener('click', () => {
        const metric = button.dataset.metric;
        const value = row => Number(row.dataset[metric]);
        const ranked = [...rows].sort((a, b) => value(b) - value(a) || Number(b.dataset.como) - Number(a.dataset.como));
        const max = ranked.length ? value(ranked[0]) : 0;
        for (const row of ranked) {
            const amount = value(row).toLocaleString('ko-KR') + suffix[metric];
            const bar = row.querySelector('.ga-bar');
            const name = row.querySelector('.ga-rank-name').textContent;
            row.querySelector('.ga-rank-value').textContent = amount;
            bar.dataset.tip = name + ' · ' + amount;
            bar.firstElementChild.style.width = (max ? (value(row) * 100 / max).toFixed(2) : '0.00') + '%';
        }
        members.append(...ranked);
        buttons.forEach(item => item.setAttribute('aria-pressed', String(item === button)));
    }));
})();

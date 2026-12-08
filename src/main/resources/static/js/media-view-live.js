(function () {
    const WAIT_MS = 10000;

    function idsOnPage() {
        const ids = [];
        const seen = new Set();
        document.querySelectorAll('[data-view-for],[data-ytid]').forEach((node) => {
            const id = node.getAttribute('data-view-for') || node.getAttribute('data-ytid') || '';
            if (!/^[A-Za-z0-9_-]{11}$/.test(id) || seen.has(id)) return;
            seen.add(id);
            if (ids.length < 50) ids.push(id);
        });
        return ids;
    }

    function paint(rows) {
        rows.forEach((row) => {
            if (!row || !row.youtubeId) return;
            const label = '조회수 ' + (row.viewCountFmt || '0');
            document.querySelectorAll('[data-view-for]').forEach((node) => {
                if (node.getAttribute('data-view-for') === row.youtubeId) node.textContent = label;
            });
        });
        document.dispatchEvent(new CustomEvent('media-views', { detail: rows }));
    }

    async function refresh() {
        if (document.hidden) return;
        const ids = idsOnPage();
        if (!ids.length) return;
        const params = new URLSearchParams();
        ids.forEach((id) => params.append('id', id));
        try {
            const response = await fetch('/api/media/official/view-counts?' + params.toString(), {
                headers: { Accept: 'application/json' },
                credentials: 'same-origin'
            });
            if (!response.ok) return;
            const rows = await response.json();
            if (Array.isArray(rows) && rows.length) paint(rows);
        } catch (error) {
            /* 다음 주기에 다시 읽는다. */
        }
    }

    window.setInterval(refresh, WAIT_MS);
    document.addEventListener('visibilitychange', () => {
        if (!document.hidden) refresh();
    });
})();

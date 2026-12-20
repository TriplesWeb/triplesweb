(function () {
    const requests = new WeakMap();

    function clear(container) {
        if (!container) return;
        requests.get(container)?.abort();
        requests.delete(container);
        container.replaceChildren();
    }

    async function mount(container, video) {
        if (!container) return;
        clear(container);
        const tiktok = video.provider === 'TIKTOK';
        const post = video.providerPostId || '';
        const instagram = video.provider === 'INSTAGRAM' && /^[A-Za-z0-9_-]{1,28}$/.test(post);
        const tiktokUrl = /^https:\/\/www\.tiktok\.com\/@[A-Za-z0-9._]+\/video\/([0-9]{1,28})$/.exec(video.sourceUrl || '');
        if ((!tiktok || tiktokUrl?.[1] !== post) && !instagram) return;

        const label = tiktok ? 'TikTok' : 'Instagram 릴스';
        const original = document.createElement('a');
        original.className = 'site-btn site-btn--secondary media-social-original';
        original.href = tiktok ? tiktokUrl[0] : 'https://www.instagram.com/reel/' + post + '/';
        original.target = '_blank';
        original.rel = 'noopener noreferrer';
        original.textContent = label + '에서 원본 보기';
        container.append(original);

        const frame = document.createElement('iframe');
        frame.title = label + ' 플레이어';
        frame.allowFullscreen = true;
        if (tiktok) {
            frame.src = 'https://www.tiktok.com/player/v1/' + post;
            container.prepend(frame);
            return;
        }

        const request = new AbortController();
        requests.set(container, request);
        try {
            const response = await fetch('/api/media/official/social/' + encodeURIComponent(video.youtubeId) + '/embed', {
                signal: request.signal
            });
            if (!response.ok || !(await response.json()).available || requests.get(container) !== request) return;
            frame.setAttribute('sandbox', 'allow-scripts allow-popups allow-popups-to-escape-sandbox');
            frame.srcdoc = '<!doctype html><html lang="ko"><head><meta charset="utf-8">' +
                '<meta name="viewport" content="width=device-width,initial-scale=1">' +
                '<meta http-equiv="Content-Security-Policy" content="default-src \'none\'; ' +
                'script-src https://www.instagram.com/embed.js; frame-src https://www.instagram.com; style-src \'unsafe-inline\'">' +
                '<style>body{margin:0}iframe{width:100%;max-width:100%}</style></head><body>' +
                '<blockquote class="instagram-media" data-instgrm-permalink="' + original.href +
                '" data-instgrm-version="14"></blockquote><script async src="https://www.instagram.com/embed.js"></script></body></html>';
            container.prepend(frame);
        } catch (_) {
            // Keep the original link available when the embed fails.
        }
    }

    window.MediaSocialPlayer = { clear, mount };
    document.querySelectorAll('[data-social-detail]').forEach(node => mount(node, node.dataset));
})();

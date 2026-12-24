(function () {
    const INITIAL_VOLUME = 0.2;

    function initializeVolume(player) {
        if (player) player.volume = INITIAL_VOLUME;
    }

    function clear(container) {
        if (!container) return;
        const player = container.querySelector('video');
        if (player) {
            player.pause();
            player.removeAttribute('src');
            player.load();
        }
        container.replaceChildren();
    }

    function mount(container, video) {
        if (!container) return;
        clear(container);
        if (video.videoUrl) {
            const player = document.createElement('video');
            player.controls = true;
            player.playsInline = true;
            player.preload = 'metadata';
            if (video.coverUrl) player.poster = video.coverUrl;
            initializeVolume(player);
            player.src = video.videoUrl;
            container.append(player);
        }
        if (video.sourceUrl) {
            const original = document.createElement('a');
            original.className = 'site-btn site-btn--secondary media-social-original';
            original.href = video.sourceUrl;
            original.target = '_blank';
            original.rel = 'noopener noreferrer';
            original.textContent = (video.provider === 'TIKTOK' ? 'TikTok' : 'Instagram 릴스') + '에서 원본 보기';
            container.append(original);
        }
    }

    initializeVolume(document.querySelector('[data-social-detail] video'));
    window.MediaSocialPlayer = { clear, mount };
})();

(() => {
    'use strict';

    const image = document.getElementById('objektDetailImage');
    const video = document.getElementById('objektDetailVideo');
    const flip = document.getElementById('objektDetailFlip');
    const face = document.getElementById('objektDetailFace');
    const download = document.getElementById('objektMediaDownload');
    const status = document.getElementById('objektMediaStatus');
    if (!image || !video || !flip || !face) return;

    const reducedMotion = window.matchMedia('(prefers-reduced-motion: reduce)');
    let front = '', back = '', motion = '', key = '';
    let showingBack = false;
    let playbackFailed = false;
    let playback = 0;
    let pendingDownload;

    function render() {
        const attempt = ++playback;
        const source = showingBack ? back : front;
        const animated = !showingBack && motion && !reducedMotion.matches && !playbackFailed;
        const animatedImage = animated && /\.(gif|webp|apng|png|jpe?g)(\?|#|$)/i.test(motion);
        const playing = Boolean(animated && !animatedImage);
        image.hidden = playing || !(animatedImage || source);
        const imageSource = animatedImage ? motion : source;
        if (imageSource) image.src = imageSource;
        else image.removeAttribute('src');
        video.hidden = !playing;
        if (playing) {
            if (video.getAttribute('src') !== motion) video.src = motion;
            video.play().catch(() => {
                if (attempt !== playback) return;
                playbackFailed = true;
                render();
            });
        } else {
            video.pause();
        }

        flip.disabled = !back;
        flip.classList.toggle('is-flippable', Boolean(back));
        flip.setAttribute('aria-pressed', String(showingBack));
        face.hidden = !back;
        const label = showingBack ? '뒷면' : '앞면';
        face.textContent = label;
        if (download) {
            download.textContent = label + ' 다운로드';
            download.hidden = !key || !(showingBack ? back : (motion || front));
        }
    }

    function show(data = {}, fallbackKey = '') {
        pendingDownload?.abort();
        pendingDownload = undefined;
        if (download) download.disabled = false;
        if (status) status.textContent = '';
        video.pause();
        if (video.hasAttribute('src')) {
            video.removeAttribute('src');
            video.load();
        }
        front = data.frontImage || data.thumbnailImage || '';
        back = data.backImage && data.backImage !== front ? data.backImage : '';
        motion = String(data.class || '').toLowerCase() === 'motion' ? (data.frontMedia || '') : '';
        key = data.objektKey || fallbackKey;
        image.alt = data.collectionId || '';
        showingBack = false;
        playbackFailed = false;
        render();
    }

    flip.addEventListener('click', () => {
        showingBack = !showingBack;
        if (status && !pendingDownload) status.textContent = '';
        render();
    });

    video.addEventListener('error', () => {
        if (video.hidden) return;
        playbackFailed = true;
        render();
    });

    reducedMotion.addEventListener('change', render);

    download?.addEventListener('click', async () => {
        if (pendingDownload || download.hidden) return;
        const controller = new AbortController();
        pendingDownload = controller;
        download.disabled = true;
        status.textContent = '파일을 불러오는 중…';
        try {
            const side = showingBack ? 'back' : 'front';
            const url = '/cosmo/objekt/detail/' + encodeURIComponent(key) + '/download/' + side;
            const response = await fetch(url, {signal: controller.signal});
            if (response.status === 429 || response.status === 503) {
                status.textContent = "다운로드 요청이 많습니다. 잠시 후 다시 시도해 주세요.";
                return;
            }
            const filename = response.headers.get('Content-Disposition')?.match(/filename="([a-z0-9_.-]+)"/i)?.[1];
            if (!response.ok || !filename) throw new Error('Download unavailable');
            const blob = await response.blob();
            if (controller.signal.aborted) return;
            const objectUrl = URL.createObjectURL(blob);
            const link = document.createElement('a');
            link.href = objectUrl;
            link.download = filename;
            document.body.append(link);
            link.click();
            link.remove();
            window.setTimeout(() => URL.revokeObjectURL(objectUrl), 60_000);
            status.textContent = '';
        } catch (_) {
            if (!controller.signal.aborted) status.textContent = '파일을 받지 못했습니다. 다시 시도해 주세요.';
        } finally {
            if (pendingDownload === controller) {
                pendingDownload = undefined;
                download.disabled = false;
            }
        }
    });

    window.ObjektMedia = {show};
})();

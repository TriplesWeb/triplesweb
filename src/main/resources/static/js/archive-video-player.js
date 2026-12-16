(function () {
    const dialog = document.getElementById('archiveVideoPlayer');
    const video = document.getElementById('archiveVideoElement');
    if (!dialog || !video || typeof dialog.showModal !== 'function') return;
    video.volume = 0.3; // HTMLMediaElement volume uses a 0–1 scale.
    const metadata = window.createArchiveDetailMetadata(dialog);
    const status = document.getElementById('archiveVideoStatus');
    const edit = document.getElementById('archiveVideoEdit');
    const remove = document.getElementById('archiveVideoDelete');
    let trigger = null;
    let previousOverflow = '';

    function message(text) {
        if (!status) return;
        status.textContent = text;
        status.hidden = !text;
    }

    function closePlayer() {
        if (dialog.open) dialog.close();
    }

    window.closeArchiveVideoPlayer = closePlayer;

    document.addEventListener('error', event => {
        if (event.target.matches?.('[data-archive-video] img')) event.target.hidden = true;
    }, true);
    for (const image of document.querySelectorAll('[data-archive-video] img')) {
        if (image.complete && !image.naturalWidth) image.hidden = true;
    }

    document.addEventListener('click', event => {
        const button = event.target.closest('[data-archive-video]');
        const card = button?.closest('.ar-card');
        if (!card?.dataset.url) return;
        trigger = button;
        const { id, url, thumbnailUrl } = card.dataset;
        video.src = url;
        if (thumbnailUrl) video.poster = thumbnailUrl;
        else video.removeAttribute('poster');
        metadata.setOriginal(url);
        if (edit) Object.assign(edit.dataset, card.dataset);
        if (remove) Object.assign(remove.dataset, { id, description: metadata.descriptionText(card) });
        message('');
        if (!dialog.open) {
            previousOverflow = document.body.style.overflow;
            document.body.style.overflow = 'hidden';
            dialog.showModal();
        }
        metadata.fill(card);
        requestAnimationFrame(() => {
            metadata.fitMembers();
            requestAnimationFrame(metadata.fitMembers);
        });
        document.getElementById('archiveVideoClose')?.focus();
        const playing = video.play();
        playing?.catch(() => {
            if (dialog.open && trigger === button && !video.error) {
                message('재생 버튼을 눌러 영상을 시작해 주세요.');
            }
        });
    });

    window.addEventListener('resize', () => {
        if (dialog.open) metadata.fitMembers();
    });

    document.getElementById('archiveVideoClose')?.addEventListener('click', closePlayer);
    edit?.addEventListener('click', closePlayer);
    document.addEventListener('archive:deleted', event => {
        if (dialog.open && event.detail === remove?.dataset.id) closePlayer();
    });
    dialog.addEventListener('close', () => {
        video.pause();
        video.removeAttribute('src');
        video.removeAttribute('poster');
        video.load();
        message('');
        if (!document.querySelector('.ar-dialog:not([hidden])')) {
            document.body.style.overflow = previousOverflow;
            const focus = trigger?.isConnected
                ? trigger
                : document.querySelector('#archiveGrid [data-archive-video], .ar-sort-trigger');
            focus?.focus();
        }
    });
    video.addEventListener('error', () => {
        if (dialog.open) message('브라우저에서 재생하지 못했습니다.');
    });
    video.addEventListener('playing', () => message(''));
})();

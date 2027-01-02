(() => {
    const photoPath = /^\/uploads\/images\/article-public\/[0-9]{4}-[0-9]{2}-[0-9]{2}\/[0-9a-f]{32}\.jpg$/;
    const isPhotoPath = (url) => photoPath.test(window.ArticleContent.toRelativeUploadUrl(url));
    window.ArticlePhotoUpload = { isPhotoPath };

    const panel = document.querySelector('[data-article-photo-upload]');
    if (!panel) return;
    const form = panel.closest('form');
    const editor = form.querySelector('#content');
    const chooser = panel.querySelector('#fileInput');
    const preview = panel.querySelector('#previewArea');
    const status = panel.querySelector('[data-photo-status]');
    const submit = form.querySelector('button[type="submit"]');
    let busy = false;
    let syncing = false;

    function removeButton(remove) {
        const button = document.createElement('button');
        button.type = 'button';
        button.className = 'remove-btn';
        button.dataset.photoRemove = '';
        button.setAttribute('aria-label', '사진 삭제');
        button.textContent = '×';
        button.addEventListener('click', remove);
        return button;
    }

    function syncPreview() {
        if (syncing) return;
        syncing = true;
        try {
            editor.querySelectorAll('.content-media').forEach((box) => {
                if (box.querySelector('[data-photo-remove]') && !box.querySelector('img[src]')) {
                    box.remove();
                }
            });
            const photos = [...editor.querySelectorAll('img[src]')].filter((img) => isPhotoPath(img.getAttribute('src')));
            preview.replaceChildren();
            for (const image of photos) {
                let wrapper = image.closest('.content-media');
                if (!wrapper) {
                    wrapper = document.createElement('div');
                    wrapper.className = 'content-media';
                    wrapper.contentEditable = 'false';
                    image.before(wrapper);
                    wrapper.append(image);
                }
                const remove = () => {
                    wrapper.remove();
                    chooser.focus({ preventScroll: true });
                };
                if (!wrapper.querySelector('[data-photo-remove]')) wrapper.append(removeButton(remove));
                const tile = document.createElement('div');
                tile.className = 'preview-item';
                const thumb = document.createElement('img');
                thumb.src = image.getAttribute('src');
                thumb.alt = '첨부 사진 미리보기';
                tile.append(thumb, removeButton(remove));
                preview.append(tile);
            }
            preview.hidden = photos.length === 0;
        } finally {
            syncing = false;
        }
    }

    async function toJpeg(file) {
        let bitmap;
        try {
            bitmap = await createImageBitmap(file);
        } catch {
            throw new Error('브라우저에서 이 사진을 열 수 없습니다.');
        }
        try {
            const canvas = document.createElement('canvas');
            const ratio = Math.min(1, 2048 / Math.max(bitmap.width, bitmap.height));
            canvas.width = Math.max(1, Math.round(bitmap.width * ratio));
            canvas.height = Math.max(1, Math.round(bitmap.height * ratio));
            const context = canvas.getContext('2d', { alpha: false });
            if (!context) throw new Error('사진을 JPG로 변환하지 못했습니다.');
            context.fillStyle = 'white';
            context.fillRect(0, 0, canvas.width, canvas.height);
            context.drawImage(bitmap, 0, 0, canvas.width, canvas.height);
            const jpeg = await new Promise((resolve) => canvas.toBlob(resolve, 'image/jpeg', 0.88));
            if (!jpeg) throw new Error('사진을 JPG로 변환하지 못했습니다.');
            return jpeg;
        } finally {
            bitmap.close();
        }
    }

    async function upload(file) {
        const body = new FormData();
        body.append('file', await toJpeg(file), 'photo.jpg');
        let response;
        try {
            response = await fetch(panel.dataset.endpoint, {
                method: 'POST', body, headers: window.SiteUi.csrfHeaders(), credentials: 'same-origin'
            });
        } catch {
            throw new Error('사진을 올리지 못했습니다.');
        }
        if (!response.ok) {
            const reason = response.headers.get('content-type')?.startsWith('text/plain')
                ? (await response.text()).trim() : '';
            throw new Error(reason || '사진을 올리지 못했습니다.');
        }
        const { url } = await response.json();
        if (!photoPath.test(url)) throw new Error('사진 주소를 확인하지 못했습니다.');
        const image = document.createElement('img');
        image.src = url;
        image.alt = '첨부 사진';
        editor.append(image);
    }

    form.addEventListener('submit', (event) => {
        if (!busy) return;
        event.preventDefault();
        event.stopImmediatePropagation();
    }, true);

    chooser.addEventListener('change', async () => {
        const files = [...chooser.files];
        if (!files.length || busy) return;
        const wasDisabled = submit.disabled;
        busy = true;
        submit.disabled = true;
        chooser.disabled = true;
        const errors = [];
        status.hidden = false;
        status.textContent = '사진을 올리는 중입니다.';
        try {
            for (const file of files) {
                try {
                    await upload(file);
                } catch (error) {
                    const reason = error.message || '사진을 올리지 못했습니다.';
                    errors.push(files.length > 1 && file.name ? `${file.name}: ${reason}` : reason);
                }
            }
        } finally {
            chooser.value = '';
            chooser.disabled = false;
            submit.disabled = wasDisabled;
            busy = false;
            status.textContent = errors.join('\n');
            status.hidden = errors.length === 0;
        }
    });

    syncPreview();
    new MutationObserver(syncPreview).observe(editor, {
        childList: true, subtree: true, attributes: true, attributeFilter: ['src']
    });
})();

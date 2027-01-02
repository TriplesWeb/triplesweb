(() => {
    const photoPath = /^\/uploads\/images\/article-public\/[0-9]{4}-[0-9]{2}-[0-9]{2}\/[0-9a-f]{32}\.jpg$/;
    const videoPath = /^\/uploads\/videos\/article-admin\/[0-9]{4}-[0-9]{2}-[0-9]{2}\/[0-9a-f]{32}\.(mp4|m4v|mov|webm)$/;
    const relative = (url) => window.ArticleContent.toRelativeUploadUrl(url);
    const isPhotoPath = (url) => photoPath.test(relative(url));
    const isVideoPath = (url) => videoPath.test(relative(url));
    window.ArticlePhotoUpload = { isPhotoPath, isManagedMedia: (url) => isPhotoPath(url) || isVideoPath(url) };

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

    function uploadVideo(panel, file, progress) {
        return new Promise((resolve, reject) => {
            const xhr = new XMLHttpRequest();
            const body = new FormData();
            body.append('file', file);
            xhr.open('POST', panel.dataset.endpoint);
            for (const [header, value] of Object.entries(window.SiteUi.csrfHeaders())) {
                xhr.setRequestHeader(header, value);
            }
            xhr.upload.onprogress = (event) => {
                if (event.lengthComputable) progress.value = event.loaded / event.total * 100;
            };
            xhr.onload = () => {
                if (xhr.status >= 200 && xhr.status < 300) {
                    try {
                        const { url } = JSON.parse(xhr.responseText);
                        if (!videoPath.test(url)) throw new Error();
                        resolve(url);
                    } catch {
                        reject(new Error('영상 주소를 확인하지 못했습니다.'));
                    }
                } else {
                    const reason = xhr.getResponseHeader('content-type')?.startsWith('text/plain')
                        ? xhr.responseText.trim() : '';
                    reject(new Error(reason || (xhr.status === 403 ? '관리자로 로그인해 주세요.'
                        : xhr.status === 413 ? '영상이 너무 큽니다.' : '영상을 올리지 못했습니다.')));
                }
            };
            xhr.onerror = () => reject(new Error('영상을 올리지 못했습니다.'));
            xhr.send(body);
        });
    }

    async function uploadPhoto(panel, file) {
        const body = new FormData();
        body.append('file', await toJpeg(file), 'photo.jpg');
        const response = await fetch(panel.dataset.endpoint, {
            method: 'POST', body, headers: window.SiteUi.csrfHeaders(), credentials: 'same-origin'
        });
        if (!response.ok) {
            const reason = response.headers.get('content-type')?.startsWith('text/plain')
                ? (await response.text()).trim() : '';
            throw new Error(reason || '사진을 올리지 못했습니다.');
        }
        const { url } = await response.json();
        if (!photoPath.test(url)) throw new Error('사진 주소를 확인하지 못했습니다.');
        return url;
    }

    const photoPanel = document.querySelector('[data-article-photo-upload]');
    const videoPanel = document.querySelector('[data-article-video-upload]');
    const form = (photoPanel || videoPanel)?.closest('form');
    if (!form) return;
    const editor = form.querySelector('#content');
    const submit = form.querySelector('button[type="submit"]');
    let pending = 0;
    let restoreSubmit = false;
    let admin = form.dataset.editorAdmin === 'true' || document.body.classList.contains('site-admin-enabled');
    document.addEventListener('site-admin:change', (event) => { admin = event.detail.admin === true; });

    form.addEventListener('submit', (event) => {
        if (!pending) return;
        event.preventDefault();
        event.stopImmediatePropagation();
    }, true);

    function bindPanel(panel, video) {
        if (!panel) return null;
        const chooser = panel.querySelector('input[type="file"]');
        const preview = panel.querySelector(video ? '[data-video-preview]' : '#previewArea');
        const status = panel.querySelector('[data-photo-status]');
        const progress = panel.querySelector('progress');
        const tag = video ? 'video' : 'img';
        const label = video ? '영상' : '사진';
        const removeSelector = video ? '[data-video-remove]' : '[data-photo-remove]';
        const pathMatches = video ? isVideoPath : isPhotoPath;
        let busy = false;

        function showStatus(message) {
            status.textContent = message;
            status.hidden = !message;
        }

        function removeButton(remove) {
            const button = document.createElement('button');
            button.type = 'button';
            button.className = 'remove-btn';
            button.dataset[video ? 'videoRemove' : 'photoRemove'] = '';
            button.setAttribute('aria-label', label + ' 삭제');
            button.textContent = '×';
            button.addEventListener('click', remove);
            return button;
        }

        function makeMedia(url, alt) {
            const media = document.createElement(tag);
            media.src = url;
            if (video) {
                media.controls = true;
                media.preload = 'metadata';
                media.volume = 0.2;
            } else {
                media.alt = alt;
            }
            return media;
        }

        function syncPreview() {
            editor.querySelectorAll('.content-media').forEach((box) => {
                if (box.querySelector(removeSelector) && !box.querySelector(tag + '[src]')) box.remove();
            });
            const media = [...editor.querySelectorAll(tag + '[src]')].filter((item) => pathMatches(item.getAttribute('src')));
            preview.replaceChildren();
            for (const item of media) {
                let wrapper = item.closest('.content-media');
                if (!wrapper) {
                    wrapper = document.createElement('div');
                    wrapper.className = 'content-media';
                    wrapper.contentEditable = 'false';
                    item.before(wrapper);
                    wrapper.append(item);
                }
                const remove = () => {
                    item.pause?.();
                    wrapper.remove();
                    (panel.hidden ? editor : chooser).focus({ preventScroll: true });
                };
                if (!wrapper.querySelector(removeSelector)) wrapper.append(removeButton(remove));
                const tile = document.createElement('div');
                tile.className = 'preview-item';
                tile.append(makeMedia(item.getAttribute('src'), '첨부 사진 미리보기'), removeButton(remove));
                preview.append(tile);
            }
            preview.hidden = media.length === 0;
        }

        async function send(files) {
            if (!files.length || busy) return;
            if ((video || panel.hasAttribute('data-admin-only')) && !admin) {
                showStatus('관리자로 로그인해 주세요.');
                return;
            }
            if (pending++ === 0) restoreSubmit = submit.disabled;
            busy = true;
            submit.disabled = true;
            chooser.disabled = true;
            if (progress) {
                progress.value = 0;
                progress.hidden = false;
            }
            showStatus(video ? '영상을 올리는 중입니다.' : '사진을 올리는 중입니다.');
            const errors = [];
            try {
                for (const file of files) {
                    try {
                        const url = video ? await uploadVideo(panel, file, progress) : await uploadPhoto(panel, file);
                        editor.append(makeMedia(url, '첨부 사진'));
                    } catch (error) {
                        const reason = error.message || label + '을 올리지 못했습니다.';
                        errors.push(files.length > 1 && file.name ? `${file.name}: ${reason}` : reason);
                    }
                }
            } finally {
                chooser.value = '';
                chooser.disabled = false;
                if (--pending === 0) submit.disabled = restoreSubmit;
                if (progress) progress.hidden = true;
                busy = false;
                showStatus(errors.join('\n'));
            }
        }

        chooser.addEventListener('change', () => send([...chooser.files]));
        syncPreview();
        const observer = new MutationObserver((records) => {
            if (records.some((record) => record.type === 'attributes' ||
                [...record.addedNodes, ...record.removedNodes].some((node) => node.nodeType === Node.ELEMENT_NODE))) {
                syncPreview();
                observer.takeRecords();
            }
        });
        observer.observe(editor, { childList: true, subtree: true, attributes: true, attributeFilter: ['src'] });
        return { send };
    }

    const photo = bindPanel(photoPanel, false);
    bindPanel(videoPanel, true);

    function showPasteWarning(message) {
        const error = document.getElementById('formInlineError');
        if (!error) return;
        error.textContent = message;
        error.hidden = false;
    }

    const pasteMarkup = new Set('P DIV BR SPAN B STRONG I EM U S BLOCKQUOTE UL OL LI PRE CODE HR H1 H2 H3 H4 H5 H6 TABLE THEAD TBODY TFOOT TR TH TD CAPTION A IMG'.split(' '));

    function insertPublicHtml(html) {
        const template = document.createElement('template');
        template.innerHTML = html;
        template.content.querySelectorAll('script,style,template,svg,math,object,iframe').forEach((node) => node.remove());
        let blocked = false;
        for (const media of template.content.querySelectorAll('img,video,source')) {
            if (media.tagName === 'IMG' && photoPath.test(media.getAttribute('src'))) continue;
            if (media.tagName === 'VIDEO') media.replaceWith(...media.childNodes);
            else media.remove();
            blocked = true;
        }
        for (const element of template.content.querySelectorAll('*')) {
            if (!pasteMarkup.has(element.tagName)) {
                element.replaceWith(...element.childNodes);
                continue;
            }
            const href = element.getAttribute('href');
            const src = element.getAttribute('src');
            for (const name of element.getAttributeNames()) element.removeAttribute(name);
            if (element.tagName === 'A' && /^https?:\/\//i.test(href || '')) element.setAttribute('href', href);
            if (element.tagName === 'IMG') element.setAttribute('src', src);
        }
        document.execCommand('insertHTML', false, template.innerHTML);
        if (blocked) showPasteWarning('다른 사이트의 사진은 넣을 수 없습니다. 사진을 첨부해 주세요.');
    }

    function placeCaretAtPoint(x, y) {
        let range = null;
        if (document.caretPositionFromPoint) {
            const pos = document.caretPositionFromPoint(x, y);
            if (pos && editor.contains(pos.offsetNode)) {
                range = document.createRange();
                range.setStart(pos.offsetNode, pos.offset);
                range.collapse(true);
            }
        } else if (document.caretRangeFromPoint) {
            const candidate = document.caretRangeFromPoint(x, y);
            if (candidate && editor.contains(candidate.startContainer)) range = candidate;
        }
        if (!range) return;
        editor.focus({ preventScroll: true });
        const selection = window.getSelection();
        if (selection) {
            selection.removeAllRanges();
            selection.addRange(range);
        }
    }

    function acceptTransfer(event, transfer, atDropPoint) {
        if (!transfer) return;
        const hasPasteText = !atDropPoint && Boolean((transfer.getData('text/plain') || '').trim());
        const files = [...transfer.files].filter((file) => file.type.startsWith('image/'));
        if (!hasPasteText && files.length && photo) {
            event.preventDefault();
            if (photoPanel.hasAttribute('data-admin-only') && !admin) showPasteWarning('사진 첨부가 꺼져 있습니다.');
            else photo.send(files);
            return;
        }
        const html = transfer.getData('text/html');
        if (!admin && html) {
            event.preventDefault();
            if (atDropPoint) placeCaretAtPoint(event.clientX, event.clientY);
            insertPublicHtml(html);
        }
    }

    let internalDrag = false;
    editor.addEventListener('dragstart', () => { internalDrag = true; });
    document.addEventListener('dragend', () => { internalDrag = false; });
    editor.addEventListener('paste', (event) => acceptTransfer(event, event.clipboardData, false));
    editor.addEventListener('dragover', (event) => {
        if ([...event.dataTransfer.types].includes('Files')) event.preventDefault();
    });
    editor.addEventListener('drop', (event) => {
        const fromEditor = internalDrag;
        internalDrag = false;
        if (fromEditor) return;
        acceptTransfer(event, event.dataTransfer, true);
    });
})();

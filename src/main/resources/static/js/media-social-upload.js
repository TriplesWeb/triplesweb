(function () {
    function bind(dialogs) {
        const dialog = document.getElementById('mediaSocialModal');
        const form = document.getElementById('mediaSocialForm');
        const trigger = document.getElementById('mediaSocialOpen');
        if (!dialog || !form || !trigger) return;

        const videoInput = form.elements.video;
        const coverInput = form.elements.cover;
        const slider = document.getElementById('mediaSocialFrame');
        const preview = form.querySelector('.ar-cover-stage video');
        const image = form.querySelector('.ar-cover-stage img');
        const empty = form.querySelector('.ar-cover-empty');
        const hint = form.querySelector('[data-social-cover-status]');
        const submit = form.querySelector('[type=submit]');
        const noVideo = form.querySelector('[data-social-video-empty]');
        let videoUrl;
        let imageUrl;
        let initialCover;
        let frameCover;
        let captureTimer;
        let frameVersion = 0;
        let pending = false;

        const videoLimit = Number(form.dataset.videoMax) || 500 * 1024 * 1024;
        const coverLimit = Number(form.dataset.coverMax) || 10 * 1024 * 1024;
        const videoTypes = /^(video\/(mp4|quicktime|webm|x-m4v)|application\/octet-stream)$/;
        const imageTypes = /^image\/(jpeg|png|webp)$/;
        const selected = (input) => input.files[0];
        const valid = (file, ext, type, limit) => file && ext.test(file.name)
            && (!file.type || type.test(file.type)) && file.size > 0 && file.size <= limit;
        const validVideo = (file) => valid(file, /\.(mp4|m4v|mov|webm)$/i, videoTypes, videoLimit);
        const validCover = (file) => valid(file, /\.(jpe?g|png|webp)$/i, imageTypes, coverLimit);

        function updateImage() {
            if (imageUrl) URL.revokeObjectURL(imageUrl);
            const manual = selected(coverInput);
            imageUrl = validCover(manual) ? URL.createObjectURL(manual) : null;
            if (imageUrl) image.src = imageUrl;
            else image.removeAttribute('src');
            image.hidden = !imageUrl;
            preview.hidden = Boolean(imageUrl) || preview.readyState < 2 || !!preview.error;
            empty.hidden = !image.hidden || !preview.hidden;
            if (manual) hint.textContent = imageUrl ? '선택한 커버 이미지' : '커버는 10MB 이하의 JPEG, PNG, WebP 이미지를 선택해 주세요.';
            else if (frameCover) hint.textContent = '영상에서 선택한 커버';
            else if (preview.error) hint.textContent = '이 영상의 장면을 읽을 수 없습니다. 커버 이미지를 직접 선택해 주세요.';
            else hint.textContent = '';
        }

        function releaseVideo() {
            frameVersion++;
            clearTimeout(captureTimer);
            preview.pause();
            preview.removeAttribute('src');
            preview.load();
            if (videoUrl) URL.revokeObjectURL(videoUrl);
            videoUrl = initialCover = frameCover = null;
            slider.value = '0';
            slider.disabled = true;
            form.elements.duration.value = '';
        }

        function capture(initial) {
            if (!videoUrl || !preview.videoWidth || preview.seeking) return;
            const version = ++frameVersion;
            const canvas = document.createElement('canvas');
            const scale = Math.min(1, 1280 / Math.max(preview.videoWidth, preview.videoHeight));
            canvas.width = Math.max(1, Math.round(preview.videoWidth * scale));
            canvas.height = Math.max(1, Math.round(preview.videoHeight * scale));
            const context = canvas.getContext('2d');
            try {
                context.drawImage(preview, 0, 0, canvas.width, canvas.height);
                canvas.toBlob((blob) => {
                    if (version !== frameVersion) return;
                    if (blob) {
                        frameCover = new File([blob], 'cover.jpg', { type: 'image/jpeg' });
                        if (initial) initialCover = frameCover;
                    }
                    updateImage();
                    if (!blob && !selected(coverInput)) hint.textContent = '커버 이미지를 직접 선택해 주세요.';
                }, 'image/jpeg', 0.9);
            } catch (_) {
                hint.textContent = '커버 이미지를 직접 선택해 주세요.';
            }
        }

        function updateDuration() {
            if (!Number.isFinite(preview.duration) || preview.duration <= 0) return;
            const seconds = Math.floor(preview.duration);
            form.elements.duration.value = Math.floor(seconds / 60) + ':' + String(seconds % 60).padStart(2, '0');
            slider.disabled = false;
        }

        preview.addEventListener('durationchange', updateDuration);
        preview.addEventListener('loadeddata', () => {
            if (!videoUrl) return;
            updateDuration();
            updateImage();
            if (!Number.isFinite(preview.duration)) {
                // MediaRecorder로 만든 WebM은 끝까지 탐색한 뒤에 길이를 알리는 경우가 있다.
                preview.currentTime = 1e8;
            } else if (preview.duration > 0.1) {
                preview.currentTime = 0.1;
            } else capture(true);
        });
        preview.addEventListener('seeked', () => {
            if (!videoUrl) return;
            if (!initialCover && preview.currentTime > 0.11 && slider.value === '0') {
                preview.currentTime = 0.1;
                return;
            }
            capture(!initialCover && slider.value === '0');
        });
        preview.addEventListener('error', updateImage);
        slider.addEventListener('input', () => {
            clearTimeout(captureTimer);
            captureTimer = setTimeout(() => {
                if (slider.disabled) return;
                const time = Math.min(preview.duration * Number(slider.value) / 1000, Math.max(0, preview.duration - 0.01));
                if (Math.abs(preview.currentTime - time) > 0.001) preview.currentTime = time;
                else capture(false);
            }, 80);
        });
        function onFileChange(input, callback) {
            input.addEventListener('file-picker:change', callback);
            input.addEventListener('change', () => {
                if (!input.closest('[data-file-drop]').dataset.fileDropReady) callback();
            });
        }

        onFileChange(videoInput, () => {
            const file = selected(videoInput);
            if (noVideo) noVideo.hidden = Boolean(file);
            releaseVideo();
            updateImage();
            if (!validVideo(file)) {
                if (file) dialogs.status(form, '영상은 ' + Math.floor(videoLimit / 1024 / 1024) + 'MB 이하의 MP4, M4V, MOV, WebM 파일을 선택해 주세요.', true);
                return;
            }
            dialogs.status(form, '');
            videoUrl = URL.createObjectURL(file);
            preview.src = videoUrl;
        });
        onFileChange(coverInput, updateImage);
        form.querySelector('[data-social-cover-reset]').addEventListener('click', () => {
            if (window.FilePicker) window.FilePicker.setFiles(coverInput, []);
            else coverInput.value = '';
            frameCover = initialCover;
            slider.value = '0';
            if (initialCover && preview.duration > 0.1) preview.currentTime = 0.1;
            updateImage();
        });

        trigger.addEventListener('click', () => {
            const browse = videoInput.closest('[data-file-drop]').querySelector('.u432-br');
            if (browse) browse.textContent = '파일 선택';
            dialogs.resetClassification(form);
            dialogs.open(dialog, form);
        });
        dialog.addEventListener('media-dialog-close', () => {
            releaseVideo();
            form.reset();
            dialogs.resetClassification(form);
            for (const input of [videoInput, coverInput]) window.FilePicker?.setFiles(input, []);
            if (noVideo) noVideo.hidden = false;
            const picker = document.getElementById('media-social-picker');
            if (picker) window.MemberPortraitPicker?.clear(picker);
            window.UnitCheckboxGroup?.setChecks(form.querySelector('[data-unit-checks]'), []);
            window.MemberSelectionSummary?.paintArtistMeta(form);
            updateImage();
        });

        form.addEventListener('submit', (event) => {
            event.preventDefault();
            if (pending) return;
            const title = form.elements.title;
            const fail = (message, field) => {
                dialogs.status(form, message, true);
                (field?.closest('[data-file-drop]')?.querySelector('[role=button]') || field)?.focus();
            };
            if (!title.value.trim()) return fail('영상 제목을 입력해 주세요.', title);
            if (!validVideo(selected(videoInput))) return fail('영상 파일의 형식과 크기를 확인해 주세요.', videoInput);
            const cover = selected(coverInput) || frameCover;
            if (!validCover(cover)) return fail('커버를 만들 장면을 고르거나 커버 이미지를 선택해 주세요.', coverInput);

            window.MemberSelectionSummary?.paintArtistMeta(form);
            const body = new FormData(form);
            const tab = body.get('tab') || 'shorts';
            body.set('title', title.value.trim());
            body.set('cover', cover);
            const xhr = new XMLHttpRequest();
            xhr.open('POST', form.action);
            const headers = new Headers(dialogs.authorize({ 'X-Requested-With': 'XMLHttpRequest' }));
            headers.forEach((value, key) => xhr.setRequestHeader(key, value));
            pending = true;
            submit.disabled = true;
            dialog.dataset.uploading = 'true';
            dialog.querySelectorAll('[data-ar-close]').forEach(button => { button.disabled = true; });
            dialogs.status(form, '업로드 중 0%');
            xhr.upload.onprogress = (progress) => {
                if (progress.lengthComputable) dialogs.status(form, '업로드 중 ' + Math.floor(progress.loaded / progress.total * 100) + '%');
            };
            const finish = () => {
                pending = false;
                submit.disabled = false;
                delete dialog.dataset.uploading;
                dialog.querySelectorAll('[data-ar-close]').forEach(button => { button.disabled = false; });
            };
            xhr.onerror = () => {
                finish();
                fail('연결을 확인하고 다시 시도해 주세요.');
            };
            xhr.onload = async () => {
                finish();
                if (xhr.status !== 204) {
                    const plain = xhr.getResponseHeader('Content-Type')?.startsWith('text/plain');
                    fail(plain && xhr.responseText ? xhr.responseText : '업로드를 완료하지 못했습니다. 다시 시도해 주세요.');
                    return;
                }
                dialogs.close(dialog);
                try {
                    await dialogs.saved(tab);
                } catch (_) {
                    window.SiteFeedback?.alert('영상을 등록했습니다. 목록을 새로 고치지 못했습니다.');
                }
            };
            xhr.send(body);
        });
    }

    window.MediaSocialUpload = { bind };
})();

(() => {
    const mount = document.getElementById('archiveAdminMount');
    const page = document.querySelector('[data-archive-kind]');
    if (!mount || !page) return;

    const scripts = [...mount.querySelectorAll('[data-admin-script]')].map(node => node.dataset.adminScript);
    const loadedScripts = new Set();
    let loading;
    let formsKind;

    async function loadAdmin(kind, pageKind) {
        if (formsKind !== kind) {
            const params = new URLSearchParams({
                type: kind,
                folderHome: String(page.classList.contains('is-folder-home'))
            });
            const response = await fetch('/media/archive/admin-forms?' + params, {
                headers: window.AboutAdminAuth?.applyAuthHeaders({})
            });
            if (!response.ok) throw new Error('Admin forms: ' + response.status);
            const parsed = new DOMParser().parseFromString(await response.text(), 'text/html');
            const forms = parsed.getElementById('archiveAdminForms');
            if (!forms) throw new Error('Admin forms missing');
            if (pageKind !== page.dataset.archiveKind) return;

            const current = mount.querySelector('#archiveAdminForms');
            if (current) {
                for (const id of ['uploadModal', 'editModal']) {
                    current.querySelector('#' + id)?.replaceWith(forms.querySelector('#' + id));
                }
                window.bindArchiveManageForms?.();
            } else {
                const bulk = forms.querySelector('#archiveSourceBulkBar');
                if (bulk) document.getElementById('archiveBulkMount')?.replaceWith(bulk);
                mount.replaceChildren(forms);
            }
            formsKind = kind;
            window.FilePicker?.init(mount);
        }

        for (const src of scripts) {
            if (loadedScripts.has(src)) continue;
            await new Promise((resolve, reject) => {
                const script = document.createElement('script');
                script.src = src;
                script.onload = resolve;
                script.onerror = () => {
                    script.remove();
                    reject(new Error('Admin script failed to load'));
                };
                document.head.append(script);
            });
            loadedScripts.add(src);
        }
    }

    const actions = '[data-archive-add], [data-archive-edit], [data-archive-delete], #archiveSourceManageBtn, #archiveSourceBulkBtn';
    let ready = false;
    document.addEventListener('archive:type-change', () => {
        if (formsKind) {
            window.unbindArchiveManageForms?.();
            formsKind = undefined;
        }
        const bulk = document.getElementById('archiveSourceBulkBar');
        if (bulk && !bulk.hidden) document.getElementById('archiveSourceBulkCancel')?.click();
    });
    document.addEventListener('click', async event => {
        const button = event.target.closest(actions);
        if (!button || !document.body.classList.contains('site-admin-enabled')) return;
        const pageKind = page.dataset.archiveKind;
        const kind = button.dataset.archiveKind || pageKind;

        if (ready && formsKind === kind) {
            if (button.matches('[data-archive-add]')) window.showAddModal();
            return;
        }

        event.preventDefault();
        event.stopImmediatePropagation();
        if (loading) return;
        try {
            loading = loadAdmin(kind, pageKind);
            await loading;
            ready = true;
            if (button.isConnected && formsKind === kind && pageKind === page.dataset.archiveKind) button.click();
        } catch {
            window.SiteFeedback.alert('관리 도구를 불러오지 못했습니다. 다시 시도해 주세요.');
        } finally {
            loading = undefined;
        }
    }, true);
})();

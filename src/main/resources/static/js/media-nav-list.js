/**
 * 공식 미디어 탭 관리 목록. 탭은 카드로 묶고, 속탭은 그 카드 안에 둔다.
 */
(function () {
    function button(label, className) {
        const control = document.createElement('button');
        control.type = 'button';
        control.className = className;
        control.textContent = label;
        return control;
    }

    function nameInput(label, value) {
        const input = document.createElement('input');
        input.type = 'text';
        input.maxLength = 40;
        input.required = true;
        input.value = value;
        input.autocomplete = 'off';
        input.setAttribute('aria-label', label);
        return input;
    }

    function editableItem(name, options) {
        const row = document.createElement(options.heading ? 'div' : 'li');
        row.className = 'media-nav-item' + (options.heading ? ' media-nav-item--tab' : '');
        if (options.heading) {
            const badge = document.createElement('span');
            badge.className = 'media-nav-badge';
            badge.textContent = '탭';
            row.append(badge);
        }
        const title = document.createElement(options.heading ? 'h3' : 'p');
        title.className = 'media-nav-item__name';
        title.textContent = name;
        title.title = name;
        const actions = document.createElement('div');
        actions.className = 'media-nav-item__actions';
        const edit = button('수정', 'site-btn site-btn--sm');
        edit.setAttribute('aria-label', name + ' 이름 수정');
        const remove = button('삭제', 'site-btn site-btn--danger site-btn--sm');
        remove.setAttribute('aria-label', name + ' 삭제');
        actions.append(edit, remove);

        const editor = document.createElement('form');
        editor.className = 'media-nav-editor';
        editor.hidden = true;
        const input = nameInput(name + ' 이름', name);
        const save = button('저장', 'site-btn site-btn--primary site-btn--sm');
        save.type = 'submit';
        const cancel = button('취소', 'site-btn site-btn--sm');
        editor.append(input, save, cancel);

        function showName() {
            editor.hidden = true;
            title.hidden = false;
            actions.hidden = false;
            input.value = name;
        }
        edit.addEventListener('click', () => {
            editor.hidden = false;
            title.hidden = true;
            actions.hidden = true;
            input.focus();
            input.select();
        });
        cancel.addEventListener('click', showName);
        editor.addEventListener('submit', (event) => {
            event.preventDefault();
            options.onSave(input.value);
        });
        remove.addEventListener('click', async () => {
            if (!await options.confirm(options.deleteMessage)) return;
            options.onDelete();
        });
        row.append(title, actions, editor);
        return row;
    }

    function render(list, tabs, hooks) {
        list.replaceChildren();
        const rows = Array.isArray(tabs) ? tabs : [];
        if (!rows.length) {
            const empty = document.createElement('p');
            empty.className = 'media-nav-empty';
            empty.textContent = '등록된 탭이 없습니다.';
            list.append(empty);
            return;
        }
        rows.forEach((tab) => {
            const card = document.createElement('article');
            card.className = 'media-nav-card';
            card.append(editableItem(tab.label, {
                heading: true,
                deleteMessage: '이 탭의 영상은 전체 목록에만 남습니다. 탭을 지울까요?',
                confirm: hooks.confirm,
                onSave: (label) => hooks.renameTab(tab, label),
                onDelete: () => hooks.deleteTab(tab)
            }));

            const subs = document.createElement('section');
            subs.className = 'media-nav-subs';
            subs.setAttribute('aria-label', tab.label + ' 속탭');
            const head = document.createElement('div');
            head.className = 'media-nav-subs__head';
            const heading = document.createElement('h4');
            heading.textContent = '속탭';
            const count = document.createElement('span');
            count.className = 'media-nav-count';
            const subsections = tab.subsections || [];
            count.textContent = String(subsections.length);
            head.append(heading, count);

            const items = document.createElement('ul');
            const fixed = document.createElement('li');
            fixed.className = 'media-nav-fixed';
            const fixedName = document.createElement('span');
            fixedName.textContent = '전체';
            const fixedNote = document.createElement('em');
            fixedNote.textContent = '이 탭';
            fixed.append(fixedName, fixedNote);
            items.append(fixed);
            subsections.forEach((sub) => {
                items.append(editableItem(sub.label, {
                    deleteMessage: '이 속탭의 영상은 이 탭의 전체로 이동합니다. 속탭을 지울까요?',
                    confirm: hooks.confirm,
                    onSave: (label) => hooks.renameSub(tab, sub, label),
                    onDelete: () => hooks.deleteSub(tab, sub)
                }));
            });

            const add = document.createElement('form');
            add.className = 'media-nav-sub-add';
            const addName = nameInput(tab.label + ' 새 속탭', '');
            addName.placeholder = '새 속탭';
            addName.required = true;
            const addButton = button('속탭 추가', 'site-btn site-btn--primary site-btn--sm');
            addButton.type = 'submit';
            add.append(addName, addButton);
            add.addEventListener('submit', (event) => {
                event.preventDefault();
                hooks.addSub(tab, addName.value);
            });
            subs.append(head, items, add);
            card.append(subs);
            list.append(card);
        });
    }

    window.MediaNavList = { render };
})();

window.createArchiveDetailMetadata = function (detail) {
    const originalLink = detail.querySelector('[data-detail-original]');
    const description = detail.querySelector('[data-detail-description]');
    const meta = detail.querySelector('[data-detail-meta]');
    const date = detail.querySelector('[data-detail-date]');
    const dateLabel = date?.querySelector('[data-detail-date-label]');
    const dateValue = date?.querySelector('[data-detail-date-value]');
    const source = detail.querySelector('[data-detail-source]');
    const unit = detail.querySelector('[data-detail-units]');
    const cast = detail.querySelector('.ar-detail-cast');
    const members = detail.querySelector('[data-detail-members]');

    function descriptionText(card) {
        if (!card) return '';
        return String(card.dataset.description || card.dataset.headline || '').trim();
    }

    function fill(card) {
        if (!card) return;
        const desc = descriptionText(card);
        if (description) {
            description.hidden = !desc;
            description.textContent = desc;
        }
        const registered = (card.dataset.registered || '').trim();
        if (date) {
            date.hidden = !registered;
            const kind = card.dataset.cardKind;
            const label = kind === 'video' ? '영상 날짜' : kind === 'image' ? '사진 날짜'
                : document.querySelector('.archive-page')?.dataset.dateLabel || '날짜';
            if (dateLabel) dateLabel.textContent = label;
            if (dateValue) {
                if (registered) dateValue.dateTime = registered;
                else dateValue.removeAttribute('datetime');
                dateValue.textContent = registered;
            }
        }
        if (source) {
            const label = (card.dataset.sourceLabel || '').trim();
            const color = (card.dataset.sourceColor || '').trim() || '#00f5d4';
            source.hidden = !label;
            source.dataset.source = (card.dataset.source || '').toLowerCase();
            source.style.setProperty('--source-color', color);
            source.textContent = label;
        }
        if (unit) {
            const badges = [...card.querySelectorAll('.ar-card-badges > .ar-unit-badge')];
            unit.replaceChildren(...badges.map(badge => badge.cloneNode(true)));
            unit.hidden = !badges.length;
        }
        if (meta) {
            const unitHidden = !unit || unit.hidden;
            meta.hidden = Boolean(date?.hidden) && Boolean(source?.hidden) && unitHidden;
        }
        if (members) showCast(card);
    }

    const FULL_LINEUP = [
        '윤서연', '정혜린', '이지우', '김채연', '김유연', '김수민',
        '김나경', '공유빈', '카에데', '서다현', '코토네', '곽연지',
        '니엔', '박소현', '신위', '마유', '린', '주빈',
        '정하연', '박시온', '김채원', '설린', '서아', '지연'
    ];
    let groupPhotoUrl = '';
    let groupPhotoTask = null;

    function castNames() {
        return [...members.querySelectorAll('.unit-member-chip')].map((chip) => (
            chip.getAttribute('title') || chip.querySelector('span')?.textContent || ''
        ).trim()).filter(Boolean);
    }

    function isFullLineup(names) {
        const present = new Set(names);
        return FULL_LINEUP.every((name) => present.has(name));
    }

    function ensureGroupPhoto(img) {
        if (groupPhotoUrl) {
            img.src = groupPhotoUrl;
            return;
        }
        if (!groupPhotoTask) {
            groupPhotoTask = fetch('/api/about/members/group', { credentials: 'same-origin' })
                .then((response) => response.ok ? response.json() : {})
                .then((data) => data.tabImageUrl || data.imageUrl || '')
                .catch(() => '');
        }
        groupPhotoTask.then((url) => {
            groupPhotoUrl = url || '';
            if (url && img.isConnected) img.src = url;
        });
    }

    function showFullLineup() {
        const link = document.createElement('a');
        link.className = 'ar-detail-lineup';
        link.href = '/about/members';
        link.setAttribute('aria-label', 'tripleS 24명');
        const photo = document.createElement('span');
        photo.className = 'ar-detail-lineup-photo';
        const img = document.createElement('img');
        img.alt = '';
        img.referrerPolicy = 'no-referrer';
        photo.append(img);
        const label = document.createElement('span');
        label.className = 'ar-detail-lineup-label';
        label.textContent = 'tripleS';
        link.append(photo, label);
        members.replaceChildren(link);
        members.classList.remove('is-many');
        members.style.removeProperty('--detail-chip');
        members.dataset.memberCount = '24';
        if (cast) cast.hidden = false;
        ensureGroupPhoto(img);
    }

    function showCast(card) {
        if (!members || !card) return;
        const source = card.querySelector('.ar-card-members');
        members.innerHTML = source?.innerHTML || '';
        if (isFullLineup(castNames())) {
            showFullLineup();
            window.paintArchiveChemistry?.(members);
            return;
        }
        const countMembers = members.querySelectorAll('.unit-member-chip').length;
        members.dataset.memberCount = String(countMembers);
        members.classList.toggle('is-many', countMembers >= 10);
        fitMembers();
        if (cast) cast.hidden = countMembers === 0;
        window.paintArchiveChemistry?.(members);
    }

    function fitMembers() {
        if (!members) return;
        const count = members.querySelectorAll('.unit-member-chip').length;
        if (!count) {
            members.style.removeProperty('--detail-chip');
            return;
        }
        const width = members.clientWidth || members.parentElement?.clientWidth || 280;
        const gap = 8;
        const columns = count <= 4 ? count : count <= 9 ? 4 : count <= 16 ? 5 : 6;
        let chip = Math.floor((width - gap * (columns - 1)) / columns);
        chip = Math.round(chip * (count >= 6 ? 0.88 : 1));
        const max = count >= 10 ? 52 : count >= 6 ? 58 : 70;
        const min = count <= 2 ? 64 : 40;
        chip = Math.max(min, Math.min(max, chip));
        members.style.setProperty('--detail-chip', chip + 'px');
    }


    function setOriginal(url) {
        if (!originalLink) return;
        let original;
        try {
            if (url) original = new URL(url, document.baseURI);
        } catch (_) {
            // 잘못된 주소가 있으면 원본 링크를 숨긴다.
        }
        const navigable = original?.protocol === 'http:' || original?.protocol === 'https:';
        originalLink.parentElement.hidden = !navigable;
        if (navigable) originalLink.setAttribute('href', url);
        else originalLink.removeAttribute('href');
    }

    return { fill, fitMembers, setOriginal, descriptionText };
};

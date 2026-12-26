const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const { chromium } = require('playwright');

const root = path.resolve(__dirname, '../..');
const fixtures = path.join(root, 'build/home-search-pages');
const origin = 'https://search.test';
const screenshots = process.env.SEARCH308_SCREENSHOTS;
const screenshotKeywords = process.env.SEARCH308_KEYWORDS
    ? new Set(process.env.SEARCH308_KEYWORDS.split(',').map(s => s.trim()).filter(Boolean))
    : null;

async function serve(page) {
    let scheduleRequests = 0;
    await page.route('**/*', async route => {
        const url = new URL(route.request().url());
        if (url.origin !== origin) return route.abort();
        if (url.pathname === '/search') {
            const tab = url.searchParams.get('tab');
            if (url.searchParams.has('partial') && ['media', 'schedule', 'cosmo'].includes(tab)) {
                if (tab === 'schedule' && ++scheduleRequests === 1) return route.fulfill({ status: 503 });
                return route.fulfill({ path: path.join(fixtures, 'search-fragment-' + tab + '.html') });
            }
            const keyword = url.searchParams.get('keyword');
            const file = ['Aura', 'AAA', 'VV', 'msnz', 'ASSEMBLE24', '시카고'].includes(keyword) ? keyword : 'results';
            return route.fulfill({ path: path.join(fixtures, 'search-' + file + '.html') });
        }
        if (url.pathname === '/broken-image-probe.png') return route.fulfill({ status: 404, body: '' });
        const asset = path.join(root, 'src/main/resources/static', url.pathname);
        if (url.pathname.startsWith('/api/')) return route.fulfill({ json: { today: '2026-12-26', nextRefreshMs: 600000, items: [] } });
        if (fs.existsSync(asset) && fs.statSync(asset).isFile()) return route.fulfill({ path: asset });
        return route.fulfill({ status: 404 });
    });
}

async function assertCardArt(page) {
    const chips = await page.locator('.search-tile__date, .search-video__duration').allTextContents();
    assert.ok(chips.every(text => text.trim()), 'Date and duration chips have text');
    assert.equal(await page.locator('.search-tile:not(.search-video) .search-video__play').count(), 0);
    assert.equal(await page.locator('.search-tile--objekt .search-tile__art:has(img) > :not(img)').count(), 0);
    assert.equal(await page.locator('#search-schedule img, #search-schedule .search-schedule-face').count(), 0);
}

async function assertCompactCards(page, keyword, width) {
    const metrics = await page.locator('.search-member-card, .search-unit').evaluateAll(cards =>
        cards.map(card => {
            const bounds = card.getBoundingClientRect();
            const parentWidth = card.parentElement.getBoundingClientRect().width;
            const style = getComputedStyle(card);
            const aside = card.querySelector('.search-unit__aside');
            const meta = card.querySelector('.search-unit__meta');
            const links = card.querySelector('.search-unit-links');
            const membersList = card.querySelector('.search-unit-members');
            const photos = [...card.querySelectorAll('.search-member__avatar, .search-unit__photo, .search-unit-member__avatar')];
            const faces = [...card.querySelectorAll('.search-unit-members a')];
            const buttons = [...card.querySelectorAll('.search-representative-links a')];
            const asideRect = aside?.getBoundingClientRect() || null;
            const metaRect = meta?.getBoundingClientRect() || null;
            const linksRect = links?.getBoundingClientRect() || null;
            const membersRect = membersList?.getBoundingClientRect() || null;
            const asideContentRight = aside
                ? [...aside.querySelectorAll('.search-unit__name, .search-unit__abbr, .search-unit__date, .search-unit-links a')]
                    .reduce((max, el) => Math.max(max, el.getBoundingClientRect().right), 0)
                : 0;
            const rectOf = rect => rect ? { left: rect.left, right: rect.right, top: rect.top, bottom: rect.bottom, width: rect.width, height: rect.height } : null;
            return {
                height: bounds.height,
                width: bounds.width,
                left: bounds.left,
                right: bounds.right,
                parentWidth,
                padding: style.padding,
                borderRadius: style.borderRadius,
                asideRect: rectOf(asideRect),
                asideContentRight,
                metaRect: rectOf(metaRect),
                linksRect: rectOf(linksRect),
                membersRect: rectOf(membersRect),
                buttonHeights: buttons.map(button => button.getBoundingClientRect().height),
                buttonTops: buttons.map(button => Math.round(button.getBoundingClientRect().top)),
                faceWidths: faces.map(face => face.getBoundingClientRect().width),
                faceHeights: faces.map(face => face.getBoundingClientRect().height),
                faceTops: faces.map(face => Math.round(face.getBoundingClientRect().top)),
                faceRightMax: faces.reduce((max, face) => Math.max(max, face.getBoundingClientRect().right), 0),
                photoWidths: photos.map(photo => Math.round(photo.getBoundingClientRect().width)),
                imageDims: photos.map(photo => {
                    const img = photo.querySelector('img');
                    return img ? [Number(img.getAttribute('width')), Number(img.getAttribute('height'))] : null;
                })
            };
        }));
    if (!metrics.length) return;
    const mobile = width < 640;
    if (width === 390 || width === 1440) {
        console.log(width, keyword, 'card heights', metrics.map(card => Math.round(card.height)).join(', '),
            'widths', metrics.map(card => Math.round(card.width)).join(', '));
    }
    for (const card of metrics) {
        const member = card.faceHeights.length === 0;
        assert.ok(card.width <= card.parentWidth + 1, `카드 가로 넘침 (${keyword} ${width}px: ${card.width} > ${card.parentWidth})`);
        if (card.faceRightMax > 0) {
            assert.ok(card.faceRightMax <= card.right + 1, `얼굴이 카드 오른쪽을 넘김 (${keyword} ${width}px)`);
        }
        if (card.metaRect && card.linksRect) {
            assert.ok(card.linksRect.top >= card.metaRect.bottom - 1, `유닛 제목과 단추가 겹침 (${keyword} ${width}px)`);
        }
        if (card.asideRect && card.membersRect) {
            const sideBySide = card.membersRect.left >= card.asideRect.right - 1;
            const stacked = card.membersRect.top >= card.asideRect.bottom - 1;
            assert.ok(sideBySide || stacked, `유닛 정보와 멤버 얼굴이 겹침 (${keyword} ${width}px)`);
        }
        for (let i = 0; i < card.photoWidths.length; i++) {
            if (card.imageDims[i]) {
                assert.deepEqual(card.imageDims[i], [card.photoWidths[i], card.photoWidths[i]]);
            }
        }
        assert.ok(card.buttonHeights.every(height => mobile ? height >= 40 : height >= 32 && height <= 36),
            `단추 높이 범위 위반 (${keyword} ${width}px: ${card.buttonHeights})`);
        if (width >= 390) assert.equal(new Set(card.buttonTops).size, 1, `단추 줄바꿈 (${keyword} ${width}px)`);
        assert.ok(card.faceWidths.every(w => w >= 44) && card.faceHeights.every(h => h >= 44),
            `얼굴 누름 영역 44px 미만 (${keyword} ${width}px)`);

        if (width === 390 || width === 1440) {
            const limit = member ? (width === 390 ? 112 : 72)
                : keyword === 'ASSEMBLE24' ? (width === 390 ? 350 : 230)
                : width === 390 ? (keyword === 'VV' ? 270 : 210)
                : keyword === 'msnz' ? 112 : 150;
            assert.ok(card.height <= limit, [keyword, width, card.height, limit].join(' / '));
        }
        if (member && width === 1440) assert.ok(card.width < width / 2, '멤버 막대는 내용만큼만 차지한다');
        if (!member && width === 1440 && ['Aura', 'AAA', 'VV'].includes(keyword)) {
            assert.ok(card.width < card.parentWidth - 40, `단일 유닛 카드가 내용만큼만 차지한다 (${keyword}: ${card.width}/${card.parentWidth})`);
            const gap = card.membersRect.left - card.asideContentRight;
            assert.ok(gap >= 14 && gap <= 26, `정보와 얼굴 간격 16~24px (${keyword}: ${gap.toFixed(1)}px)`);
            assert.equal(new Set(card.faceTops).size, 1, `${keyword} 1440px 얼굴 한 줄`);
        }
        if (keyword === 'msnz' && width === 1440) {
            const gap = card.membersRect.left - card.asideContentRight;
            assert.ok(gap >= 12 && gap <= 28, `msnz 1440px 얼굴이 정보 오른쪽에 배치된다 (${gap.toFixed(1)}px)`);
            assert.equal(new Set(card.faceTops).size, 1, 'msnz 1440px 6명 한 줄');
        }
        if (keyword === 'ASSEMBLE24') {
            if (width === 390) {
                const rows = [...new Set(card.faceTops)].map(top => card.faceTops.filter(value => value === top).length);
                assert.deepEqual(rows, [6, 6, 6, 6]);
            } else if (width === 1440) {
                assert.ok(new Set(card.faceTops).size <= 2, '24명은 1440px에서 2줄 이내');
            }
        }
    }
    return metrics;
}

async function assertMemberNameContrast(page) {
    const ratios = await page.evaluate(() => {
        const canvas = document.createElement('canvas');
        canvas.width = 1;
        canvas.height = 1;
        const ctx = canvas.getContext('2d', { willReadFrequently: true });
        function toRgba(cssColor) {
            ctx.clearRect(0, 0, 1, 1);
            ctx.fillStyle = cssColor;
            ctx.fillRect(0, 0, 1, 1);
            const [r, g, b, a] = ctx.getImageData(0, 0, 1, 1).data;
            return [r, g, b, a / 255];
        }
        function composite(fg, bg) {
            const a = fg[3];
            return [fg[0] * a + bg[0] * (1 - a), fg[1] * a + bg[1] * (1 - a), fg[2] * a + bg[2] * (1 - a)];
        }
        function lum(rgb) {
            const s = rgb.map(v => {
                v /= 255;
                return v <= 0.03928 ? v / 12.92 : Math.pow((v + 0.055) / 1.055, 2.4);
            });
            return 0.2126 * s[0] + 0.7152 * s[1] + 0.0722 * s[2];
        }
        function effectiveBg(el) {
            const stack = [];
            for (let cur = el; cur; cur = cur.parentElement) {
                const rgba = toRgba(getComputedStyle(cur).backgroundColor);
                if (rgba[3] > 0) stack.push(rgba);
            }
            let acc = [18, 20, 26];
            for (let i = stack.length - 1; i >= 0; i--) acc = composite(stack[i], acc);
            return acc;
        }
        return [...document.querySelectorAll('.search-unit-member__name')].map(el => {
            const fg = toRgba(getComputedStyle(el).color);
            const bg = effectiveBg(el);
            const l1 = lum(fg), l2 = lum(bg);
            const ratio = (Math.max(l1, l2) + 0.05) / (Math.min(l1, l2) + 0.05);
            return { name: el.textContent.trim(), ratio: Number(ratio.toFixed(2)) };
        });
    });
    assert.equal(ratios.length, 24);
    const min = ratios.reduce((a, b) => (a.ratio <= b.ratio ? a : b));
    console.log('1440 ASSEMBLE24 min contrast', min.name, min.ratio + ':1');
    const low = ratios.filter(item => item.ratio < 4.5);
    assert.deepEqual(low, [], '멤버 이름 배경 대비 4.5:1 미만: ' + JSON.stringify(low));
}

async function navigate(page, keyword) {
    await page.goto(origin + '/search?keyword=' + encodeURIComponent(keyword));
}

(async () => {
    const browser = await chromium.launch({ executablePath: process.env.CHROMIUM_PATH });
    try {
        const page = await browser.newPage({ viewport: { width: 390, height: 900 } });
        const errors = [];
        page.on('pageerror', error => errors.push(error.message));
        await serve(page);

        // 1) 지연 로딩 성공·0건·실패, 재시도, 탭 전환, 뒤로 가기 스크롤 복원, 모바일 탭 가로 스크롤
        await navigate(page, '시카고');
        const chip = id => page.locator('[data-search-chip="' + id + '"]');
        assert.equal(await page.locator('.search-tabs [aria-current="page"]').count(), 1, '탭은 항상 하나만 선택된다');
        await page.locator('#search-media .search-tile').first().waitFor();
        await page.waitForFunction(() => {
            const image = document.querySelector('#search-media img');
            return image?.complete && image.naturalWidth > 0;
        });
        await page.waitForFunction(() => document.querySelector('[data-search-chip="cosmo"]').getAttribute('aria-disabled') === 'true');
        assert.match(await page.locator('[data-empty-categories]').textContent(), /코스모/);
        assert.equal(await chip('schedule').locator('[data-tab-count]').textContent(), '오류');
        await page.getByRole('button', { name: '다시 시도' }).click();
        await page.locator('#search-schedule .search-tile').first().waitFor();
        await assertCardArt(page);

        // 스크롤 내렸을 때 고정 탭이 헤더와 틈 없이 붙고, 탭 전환 시 결과가 탭 아래에서 시작하며, 뒤로 가기 시 스크롤 복원
        await page.waitForFunction(() => !document.querySelector('[data-search-load], [data-search-error]'));
        await chip('schedule').evaluate(element => {
            // 문서의 세로 스크롤과 별개로 탭을 가로로 드러낸다.
            const tabs = element.closest('.search-tabs');
            tabs.scrollLeft = element.offsetLeft - (tabs.clientWidth - element.offsetWidth) / 2;
            window.scrollTo({ top: 500, behavior: 'instant' });
            element.addEventListener('click', () => {
                window.scrollBeforeScheduleTab = window.scrollY;
            }, { capture: true, once: true });
        });
        const layout = await page.evaluateHandle(() => ({ stableFrames: 0 }));
        const clickPoint = await page.waitForFunction(previous => {
            const element = document.querySelector('[data-search-chip="schedule"]');
            const rect = element.getBoundingClientRect();
            const x = rect.left + rect.width / 2;
            const y = rect.top + rect.height / 2;
            const scrollY = window.scrollY;
            const height = document.documentElement.scrollHeight;
            const sameLayout = previous.scrollY === scrollY && previous.height === height
                && previous.x === x && previous.y === y;
            Object.assign(previous, { x, y, scrollY, height, stableFrames: sameLayout ? previous.stableFrames + 1 : 0 });
            return previous.stableFrames >= 3 && element.contains(document.elementFromPoint(x, y)) && { x, y, scrollY };
        }, layout, { timeout: 3000 });
        const { x, y, scrollY } = await clickPoint.jsonValue();
        await clickPoint.dispose();
        await layout.dispose();
        assert.ok(scrollY >= 200, `스크롤이 내려간 상태 (${scrollY}px)`);
        // locator.click()의 자동 스크롤을 피하면서 실제 마우스 클릭을 보낸다.
        await page.mouse.click(x, y);
        const scrollBeforeTab = await page.evaluate(() => window.scrollBeforeScheduleTab);
        assert.ok(scrollBeforeTab >= 200, `탭을 누를 때 스크롤이 내려간 상태 (${scrollBeforeTab}px)`);
        assert.match(page.url(), /tab=schedule/);
        assert.equal(await chip('schedule').getAttribute('aria-current'), 'page');
        assert.equal(await page.locator('.search-tabs [aria-current="page"]').count(), 1);
        assert.equal(await page.locator('#search-media').isVisible(), false);
        await page.waitForTimeout(80);
        const alignment = await page.evaluate(() => {
            const tabsRect = document.querySelector('.search-tabs').getBoundingClientRect();
            const secRect = document.getElementById('search-schedule').getBoundingClientRect();
            const activeRect = document.querySelector('[data-search-chip="schedule"]').getBoundingClientRect();
            return {
                tabsTop: tabsRect.top,
                tabsBottom: tabsRect.bottom,
                secTop: secRect.top,
                chipLeft: activeRect.left,
                chipRight: activeRect.right,
                tabsLeft: tabsRect.left,
                tabsRight: tabsRect.right
            };
        });
        assert.ok(alignment.secTop >= alignment.tabsBottom - 4, '전환한 분류 결과가 탭 아래에서 시작한다');
        assert.ok(alignment.chipLeft >= alignment.tabsLeft - 2 && alignment.chipRight <= alignment.tabsRight + 2,
            '모바일에서 고른 탭이 가로 스크롤 안에 보인다');

        await page.goBack();
        assert.equal(await chip('all').getAttribute('aria-current'), 'page');
        await page.locator('#search-media').waitFor();
        await page.waitForFunction(target => Math.abs(window.scrollY - target) <= 40, scrollBeforeTab, { timeout: 3000 });
        const scrollAfterBack = await page.evaluate(() => window.scrollY);
        assert.ok(Math.abs(scrollAfterBack - scrollBeforeTab) <= 40, '뒤로 가기 뒤 스크롤 위치 복원');

        // 2) 깨진 이미지는 빈 상자 대신 아이콘으로 대체된다
        const replaced = await page.evaluate(() => new Promise(resolve => {
            const tileArt = document.querySelector('#search-info .search-tile__art');
            const img = document.createElement('img');
            img.dataset.noPlaceholder = '1';
            img.dataset.fallbackIcon = 'campaign';
            img.src = '/broken-image-probe.png';
            tileArt.replaceChildren(img);
            setTimeout(() => resolve(tileArt.querySelector('.search-fallback-icon')?.textContent?.trim()), 300);
        }));
        assert.equal(replaced, 'campaign', '깨진 이미지가 아이콘으로 바뀐다');

        // 3) 멤버·유닛 대표 카드만 있고 About 타일이 없을 때 About 탭을 누르면 대표 카드가 보인다
        await navigate(page, 'Aura');
        await page.waitForFunction(() => !document.querySelector('[data-search-load]'));
        assert.equal(await chip('about').locator('[data-tab-count]').textContent(), '1');
        await chip('about').click();
        assert.equal(await page.locator('.search-unit').isVisible(), true, 'About 탭에서 대표 유닛 카드가 보인다');
        assert.equal(await page.locator('[data-active-empty]').isVisible(), false, '빈 안내가 나오지 않는다');

        // 4) 6개 너비 × 7개 검색어 점검 + 1440·390 캡처
        if (screenshots) fs.mkdirSync(screenshots, { recursive: true });
        let memberCardStyle = null;
        let unitCardStyle = null;
        for (const width of [320, 390, 640, 768, 1024, 1440]) {
            await page.setViewportSize({ width, height: 900 });
            for (const keyword of ['Aura', 'AAA', 'VV', 'msnz', 'ASSEMBLE24', '카에데', '시카고']) {
                await navigate(page, keyword);
                await page.waitForFunction(() => !document.querySelector('[data-search-load]'));
                await page.evaluate(() => Promise.all(
                    [...document.querySelectorAll('img')].map(img => img.complete ? Promise.resolve()
                        : new Promise(r => { img.addEventListener('load', r, { once: true }); img.addEventListener('error', r, { once: true }); }))
                ));
                assert.equal(await page.locator('.search-tabs [aria-current="page"]').count(), 1,
                    keyword + ' ' + width + 'px 탭 중복 선택 금지');
                assert.equal(await page.evaluate(() => document.documentElement.scrollWidth <= innerWidth + 1), true,
                    keyword + ' ' + width + 'px가 가로로 넘침');
                if (keyword === '시카고') {
                    const expected = width < 700 ? 2 : width < 1160 ? 3 : 5;
                    const grid = page.locator('.search-videos');
                    assert.equal(await grid.evaluate(el => getComputedStyle(el).gridTemplateColumns.split(' ').length), expected);
                    assert.equal(await grid.locator('.search-video').count(), 5);
                    assert.equal(await page.locator('#search-schedule .search-cal__day').count(), 3);
                    assert.equal(await page.locator('#search-schedule .search-tile--past').count(), 1);
                    if (width === 1440) {
                        const schedCols = await page.locator('#search-schedule .search-hits')
                            .evaluate(el => getComputedStyle(el).gridTemplateColumns.split(' ').length);
                        assert.equal(schedCols, 3, '1440px 일정 격자는 3열');
                    }
                }
                await assertCardArt(page);
                const cardMetrics = await assertCompactCards(page, keyword, width);
                if (width === 1440 && keyword === '카에데' && cardMetrics?.length) {
                    memberCardStyle = { padding: cardMetrics[0].padding, borderRadius: cardMetrics[0].borderRadius };
                }
                if (width === 1440 && keyword === 'Aura' && cardMetrics?.length) {
                    unitCardStyle = { padding: cardMetrics[0].padding, borderRadius: cardMetrics[0].borderRadius };
                }
                if (keyword === 'Aura' || keyword === 'AAA') {
                    assert.equal(await page.locator('.search-unit-members a').count(), 4);
                    assert.equal(await page.locator('.search-unit-links a').count(), 3);
                }
                if (keyword === 'VV') {
                    assert.equal(await page.locator('.search-unit-members a').count(), 12);
                    assert.equal(await page.locator('.search-unit-links a').count(), 3);
                }
                if (keyword === 'msnz') {
                    assert.equal(await page.locator('.search-unit').count(), 4);
                    assert.equal(await page.locator('.search-unit-members a').count(), 24);
                    const unitCols = await page.locator('.search-units__list')
                        .evaluate(el => getComputedStyle(el).gridTemplateColumns.split(' ').length);
                    assert.equal(unitCols, width >= 1024 ? 2 : 1);
                }
                if (keyword === 'ASSEMBLE24') {
                    assert.equal(await page.locator('.search-unit-members a').count(), 24);
                    if (width === 1440) await assertMemberNameContrast(page);
                }
                if (keyword === '카에데') {
                    assert.equal(await page.locator('.search-member-card .search-representative-links a').count(), 4);
                    assert.equal(await page.getByRole('link', { name: '카에데 Kaede 프로필 보기' }).count(), 1);
                    assert.equal(await chip('cosmo').locator('.material-symbols-outlined').textContent(), 'smartphone');
                    assert.equal(await page.locator('#search-cosmo .search-section__head .material-symbols-outlined').textContent(), 'smartphone');
                    assert.equal(await page.locator('.search-tile--objekt .search-tile__art > img').count(), 5);
                    // 항목 6: About 탭 숫자는 대표 카드 포함(2), 구역 제목 옆 숫자는 타일 수(1)
                    assert.equal(await page.locator('[data-search-chip="about"] [data-tab-count]').textContent(), '2');
                    assert.equal(await page.locator('#search-about [data-search-count]').textContent(), '1');
                    // 항목 2: 사진 아카이브 카드 이미지가 표시된다
                    await page.evaluate(async () => {
                        for (let y = 0; y <= document.documentElement.scrollHeight; y += 600) {
                            window.scrollTo(0, y);
                            await new Promise(r => requestAnimationFrame(() => requestAnimationFrame(r)));
                        }
                        window.scrollTo(0, 0);
                        await Promise.all([...document.querySelectorAll('img')].map(img =>
                            img.complete && img.naturalWidth > 0 ? Promise.resolve()
                                : new Promise(r => {
                                    img.addEventListener('load', r, { once: true });
                                    img.addEventListener('error', r, { once: true });
                                    setTimeout(r, 800);
                                })
                        ));
                    });
                    const photoLoaded = await page.locator('#search-media .search-media-extra img').first()
                        .evaluate(img => img.complete && img.naturalWidth > 0);
                    assert.equal(photoLoaded, true, '사진 아카이브 카드 미리보기 이미지 로드');
                    // 항목 3: 더보기 버튼이 유튜브/오브젝트 바로 아래 오른쪽, 아카이브/그래비티 위에 위치한다
                    const moreOrder = await page.evaluate(() => {
                        const mediaVideos = document.querySelector('#search-media .search-videos').getBoundingClientRect();
                        const mediaMore = document.querySelector('#search-media .search-more').getBoundingClientRect();
                        const mediaExtra = document.querySelector('#search-media .search-media-extra').getBoundingClientRect();
                        const cosmoObjekts = document.querySelector('#search-cosmo .search-hits').getBoundingClientRect();
                        const cosmoMore = document.querySelector('#search-cosmo .search-more').getBoundingClientRect();
                        const cosmoExtra = document.querySelector('#search-cosmo .search-cosmo-extra').getBoundingClientRect();
                        return {
                            mediaOk: mediaMore.top >= mediaVideos.bottom - 2 && mediaExtra.top >= mediaMore.bottom - 2,
                            cosmoOk: cosmoMore.top >= cosmoObjekts.bottom - 2 && cosmoExtra.top >= cosmoMore.bottom - 2
                        };
                    });
                    assert.equal(moreOrder.mediaOk, true, '미디어 더보기가 유튜브 아래, 아카이브 위에 위치');
                    assert.equal(moreOrder.cosmoOk, true, '코스모 더보기가 오브젝트 아래, 그래비티·교환·거래 위에 위치');
                    // 항목 4: 2줄 말줄임 + title 속성 + 24명 전원 / 6명 외 5명 표기
                    const fullLineupSnippet = page.locator('#search-media .search-media-extra .search-hit__snippet', { hasText: '전원' });
                    assert.equal(await fullLineupSnippet.count(), 1, '24명 출연 글은 전원 표기');
                    assert.match(await fullLineupSnippet.getAttribute('title'), /윤서연 · 정혜린/);
                    const fivePlusSnippet = page.locator('#search-media .search-media-extra .search-hit__snippet', { hasText: '윤서연 외 5명' });
                    assert.equal(await fivePlusSnippet.count(), 1, '5명 이상 출연 글은 외 N명 표기');
                    assert.equal(await page.locator('#search-media .search-hit__label').first()
                        .evaluate(el => getComputedStyle(el).webkitLineClamp), '2');
                    assert.equal(await page.locator('#search-media .search-hit__snippet').first()
                        .evaluate(el => getComputedStyle(el).webkitLineClamp), '2');
                    // 항목 5: 그래비티 배너 이미지 + 이미지 없는 교환 글 낮은 카드
                    const cosmoCards = await page.evaluate(() => {
                        const gravityImg = document.querySelector('#search-cosmo .search-cosmo-extra img');
                        const gravityTile = gravityImg?.closest('.search-tile');
                        const compactTile = document.querySelector('#search-cosmo .search-tile--compact');
                        return {
                            gravityLoaded: Boolean(gravityImg && gravityImg.complete && gravityImg.naturalWidth > 0),
                            compactHasArt: Boolean(compactTile?.querySelector('.search-tile__art')),
                            gravityHeight: gravityTile ? gravityTile.getBoundingClientRect().height : 0,
                            compactHeight: compactTile ? compactTile.getBoundingClientRect().height : 0
                        };
                    });
                    assert.equal(cosmoCards.gravityLoaded, true, '그래비티 배너 이미지 표시');
                    assert.equal(cosmoCards.compactHasArt, false, '이미지 없는 교환 글은 그림 칸이 없다');
                    assert.ok(cosmoCards.compactHeight > 0 && cosmoCards.compactHeight < cosmoCards.gravityHeight - 30,
                        '이미지 없는 교환 글은 그림 카드보다 낮다: ' + JSON.stringify(cosmoCards));
                }
                if (screenshots && (width === 390 || width === 1440)
                    && (!screenshotKeywords || screenshotKeywords.has(keyword))) {
                    await page.evaluate(async () => {
                        for (let y = 0; y <= document.documentElement.scrollHeight; y += 600) {
                            window.scrollTo(0, y);
                            await new Promise(r => requestAnimationFrame(() => requestAnimationFrame(r)));
                        }
                        window.scrollTo(0, 0);
                        await Promise.all([...document.querySelectorAll('img')].map(img =>
                            img.complete && img.naturalWidth > 0 ? Promise.resolve()
                                : new Promise(r => {
                                    img.addEventListener('load', r, { once: true });
                                    img.addEventListener('error', r, { once: true });
                                    setTimeout(r, 800);
                                })
                        ));
                    });
                    await page.screenshot({ path: path.join(screenshots, keyword + '-' + width + '.png'), fullPage: true });
                    if (keyword === '카에데') {
                        for (const section of ['schedule', 'cosmo']) {
                            await page.locator('#search-' + section).screenshot({
                                path: path.join(screenshots, section + '-' + width + '.png')
                            });
                        }
                    }
                }
            }
        }
        assert.deepEqual(memberCardStyle, unitCardStyle, '멤버 막대와 유닛 카드의 여백·모서리가 일치한다');

        // 5) 사진 없음 대체 아이콘 원 안 수용 + 긴 유닛 이름·단추 비겹침 + 키보드 초점 표시
        await page.setViewportSize({ width: 1440, height: 900 });
        await navigate(page, '카에데');
        await page.waitForFunction(() => !document.querySelector('[data-search-load]'));
        await page.locator('.search-member').focus();
        await page.keyboard.press('Tab');
        const focusStyle = await page.evaluate(() => {
            const active = document.activeElement;
            const cs = getComputedStyle(active);
            return { tag: active.tagName, outlineStyle: cs.outlineStyle, outlineWidth: parseFloat(cs.outlineWidth) };
        });
        assert.equal(focusStyle.tag, 'A');
        assert.notEqual(focusStyle.outlineStyle, 'none');
        assert.ok(focusStyle.outlineWidth >= 2, '키보드 초점 외곽선 표시');

        const memberFallbackFit = await page.evaluate(() => {
            const avatar = document.querySelector('.search-member__avatar');
            avatar.innerHTML = '<span class="material-symbols-outlined search-fallback-icon" aria-hidden="true">person</span>';
            const a = avatar.getBoundingClientRect();
            const i = avatar.firstElementChild.getBoundingClientRect();
            return i.left >= a.left && i.right <= a.right && i.top >= a.top && i.bottom <= a.bottom;
        });
        assert.equal(memberFallbackFit, true, '멤버 대체 아이콘이 원 안에 맞게 들어간다');

        await navigate(page, 'Aura');
        await page.waitForFunction(() => !document.querySelector('[data-search-load]'));
        const unitEdgeCases = await page.evaluate(() => {
            const photo = document.querySelector('.search-unit__photo');
            photo.innerHTML = '<span class="material-symbols-outlined search-fallback-icon" aria-hidden="true">groups</span>';
            const faceAvatar = document.querySelector('.search-unit-member__avatar');
            faceAvatar.innerHTML = '<span class="material-symbols-outlined search-fallback-icon" aria-hidden="true">person</span>';
            document.querySelector('.search-unit__name').textContent = 'tripleS Acid Angel from Asia & +(KR)ystal Eyes Visionary Special Dimension';
            const p = photo.getBoundingClientRect(), pi = photo.firstElementChild.getBoundingClientRect();
            const f = faceAvatar.getBoundingClientRect(), fi = faceAvatar.firstElementChild.getBoundingClientRect();
            const meta = document.querySelector('.search-unit__meta').getBoundingClientRect();
            const links = document.querySelector('.search-unit-links').getBoundingClientRect();
            const aside = document.querySelector('.search-unit__aside').getBoundingClientRect();
            const members = document.querySelector('.search-unit-members').getBoundingClientRect();
            return {
                photoFits: pi.left >= p.left && pi.right <= p.right && pi.top >= p.top && pi.bottom <= p.bottom,
                faceFits: fi.left >= f.left + 1 && fi.right <= f.right - 1 && fi.top >= f.top + 1 && fi.bottom <= f.bottom - 1,
                noTitleButtonOverlap: links.top >= meta.bottom - 1,
                noAsideMembersOverlap: members.left >= aside.right - 1 || members.top >= aside.bottom - 1,
                noOverflow: document.documentElement.scrollWidth <= innerWidth + 1
            };
        });
        assert.deepEqual(unitEdgeCases, {
            photoFits: true,
            faceFits: true,
            noTitleButtonOverlap: true,
            noAsideMembersOverlap: true,
            noOverflow: true
        });

        assert.deepEqual(errors, []);
        console.log('PASS: 분류 전환·뒤로 가기·스크롤·모바일 탭·깨진 이미지 대체·About 대표 카드·6개 너비와 7개 검색어·대비·초점·대체 아이콘');
    } finally {
        await browser.close();
    }
})().catch(error => { console.error(error); process.exitCode = 1; });

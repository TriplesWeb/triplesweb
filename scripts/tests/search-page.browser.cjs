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
            const file = ['Aura', 'AAA', 'msnz', 'ASSEMBLE24', '시카고'].includes(keyword) ? keyword : 'results';
            return route.fulfill({ path: path.join(fixtures, 'search-' + file + '.html') });
        }
        if (url.pathname === '/broken-image-probe.png') return route.fulfill({ status: 404, body: '' });
        const asset = path.join(root, 'src/main/resources/static', url.pathname);
        if (url.pathname.startsWith('/api/')) return route.fulfill({ json: { today: '2026-12-26', nextRefreshMs: 600000, items: [] } });
        if (fs.existsSync(asset) && fs.statSync(asset).isFile()) return route.fulfill({ path: asset });
        return route.fulfill({ status: 404 });
    });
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

        // 4) 5개 너비 × 6개 검색어 점검 + 1440·390 캡처
        if (screenshots) fs.mkdirSync(screenshots, { recursive: true });
        for (const width of [320, 390, 768, 1024, 1440]) {
            await page.setViewportSize({ width, height: 900 });
            for (const keyword of ['Aura', 'AAA', 'msnz', 'ASSEMBLE24', '카에데', '시카고']) {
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
                    assert.equal(await page.locator('#search-schedule .search-schedule-face img').count(), 1);
                    assert.equal(await page.locator('#search-schedule .search-tile--past').count(), 1);
                    if (width === 1440) {
                        const schedCols = await page.locator('#search-schedule .search-hits')
                            .evaluate(el => getComputedStyle(el).gridTemplateColumns.split(' ').length);
                        assert.equal(schedCols, 3, '1440px 일정 격자는 3열');
                    }
                }
                if (keyword === 'Aura') {
                    assert.equal(await page.locator('.search-unit-members a').count(), 4);
                    assert.equal(await page.locator('.search-unit-links a').count(), 3);
                    if (width === 1440) {
                        const tileWidth = await page.locator('.search-unit-members li').first()
                            .evaluate(el => el.getBoundingClientRect().width);
                        assert.ok(tileWidth >= 115 && tileWidth <= 134,
                            '단일 4인 유닛 카드 타일이 최대 132px까지 커진다: ' + tileWidth);
                    }
                }
                if (keyword === 'AAA') assert.equal(await page.locator('.search-unit-members a').count(), 4);
                if (keyword === 'msnz') {
                    assert.equal(await page.locator('.search-unit').count(), 4);
                    assert.equal(await page.locator('.search-unit-members a').count(), 24);
                    const unitCols = await page.locator('.search-units__list')
                        .evaluate(el => getComputedStyle(el).gridTemplateColumns.split(' ').length);
                    assert.equal(unitCols, width >= 1024 ? 2 : 1,
                        'msnz 유닛 카드 열 수 (' + width + 'px): ' + unitCols);
                    if (width >= 1024) {
                        const metrics = await page.evaluate(() => {
                            const unit = document.querySelector('.search-unit');
                            const photo = unit.querySelector('.search-unit__photo').getBoundingClientRect();
                            const tops = [...unit.querySelectorAll('.search-unit-members li')]
                                .map(li => Math.round(li.getBoundingClientRect().top));
                            return { photoWidth: photo.width, tops };
                        });
                        assert.ok(Math.abs(metrics.photoWidth - 112) <= 4,
                            '다중 유닛 카드 사진 폭은 약 112px: ' + metrics.photoWidth);
                        assert.equal(Math.max(...metrics.tops) - Math.min(...metrics.tops) <= 2, true,
                            '6명이 한 줄에 들어간다 (' + width + 'px): ' + JSON.stringify(metrics.tops));
                    }
                }
                if (keyword === 'ASSEMBLE24') {
                    assert.equal(await page.locator('.search-unit-members a').count(), 24);
                    if (width === 1440) {
                        const tileWidth = await page.locator('.search-unit-members li').first()
                            .evaluate(el => el.getBoundingClientRect().width);
                        assert.ok(tileWidth <= 86, '24인 유닛 카드 타일 크기는 그대로 유지: ' + tileWidth);
                    }
                }
                if (keyword === '카에데') {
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
                }
            }
        }
        assert.deepEqual(errors, []);
        console.log('PASS: 분류 전환·뒤로 가기·스크롤·모바일 탭·깨진 이미지 대체·About 대표 카드·5개 너비와 6개 검색어');
    } finally {
        await browser.close();
    }
})().catch(error => { console.error(error); process.exitCode = 1; });

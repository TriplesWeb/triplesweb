const assert = require('node:assert/strict');
const { mkdirSync, readFileSync, existsSync } = require('node:fs');
const path = require('node:path');
const { chromium } = require('playwright');

const root = path.resolve(__dirname, '../..');
const fixtures = path.join(root, 'build/home-search-pages');
const shots = process.env.HOME_SEARCH_SCREENSHOTS;
const origin = 'https://home-search.test';
const memberFixtures = path.join(root, 'build/perf-pages');
const thumbnailFixture = path.join(root, 'src/main/resources/static/images/archive/folder-triples.png');

async function styles(locator, properties) {
    return locator.evaluate((el, keys) => keys.map(key => getComputedStyle(el)[key]), properties);
}

async function gridStyles(locator) {
    return locator.evaluate(el => {
        const original = el.style.width;
        el.style.width = innerWidth < 640 ? '200px' : '600px';
        const style = getComputedStyle(el);
        const result = [style.display, style.gap, style.gridTemplateColumns];
        el.style.width = original;
        return result;
    });
}

async function compareScreenshots(page, before, after) {
    if (before.equals(after)) return;
    const matches = await page.evaluate(async urls => {
        const images = await Promise.all(urls.map(async url => {
            const img = new Image();
            img.src = url;
            await img.decode();
            return img;
        }));
        const [first, second] = images;
        if (first.width !== second.width || first.height !== second.height) return false;
        const canvas = document.createElement('canvas');
        canvas.width = first.width;
        canvas.height = first.height;
        const ctx = canvas.getContext('2d', { willReadFrequently: true });
        const [a, b] = images.map(img => {
            ctx.clearRect(0, 0, canvas.width, canvas.height);
            ctx.drawImage(img, 0, 0);
            return ctx.getImageData(0, 0, canvas.width, canvas.height).data;
        });
        // Chrome can round an individual color channel differently when painting a scaled image.
        return a.every((channel, index) => Math.abs(channel - b[index]) <= 1);
    }, [before, after].map(png => 'data:image/png;base64,' + png.toString('base64')));
    assert.ok(matches, '멤버 상세 전체 화면이 픽셀 단위로 같다');
}


function pageHtml(name) {
    const file = path.join(fixtures, name);
    assert.equal(existsSync(file), true, name + ' fixture is missing');
    return readFileSync(file, 'utf8');
}

async function serve(page, hasHighResolution) {
    await page.route(/^https:\/\/(?:i\.ytimg\.com|img\.youtube\.com)\//, route => {
        if (!hasHighResolution && route.request().url().endsWith('maxresdefault.jpg')) {
            return route.fulfill({ contentType: 'image/svg+xml', body: '<svg xmlns="http://www.w3.org/2000/svg" width="120" height="90"/>' });
        }
        return route.fulfill({ path: thumbnailFixture });
    });
    await page.route('https://image.test/**', route => route.fulfill({ path: thumbnailFixture }));
    await page.route(origin + '/**', async route => {
        const url = new URL(route.request().url());
        if (url.pathname.startsWith('/css/') || url.pathname.startsWith('/js/') || url.pathname.startsWith('/fonts/')
            || url.pathname.startsWith('/images/')) {
            const file = path.join(root, 'src/main/resources/static', url.pathname);
            return route.fulfill({ path: file }).catch(() => route.fulfill({ status: 404, body: '' }));
        }
        if (url.pathname === '/about/members' || url.pathname === '/about/members/1/feeds') {
            const file = url.pathname.endsWith('/feeds') ? 'member-feed.html' : 'members.html';
            return route.fulfill({ contentType: 'text/html; charset=utf-8', path: path.join(memberFixtures, file) });
        }
        if (url.pathname.endsWith('/admin/status')) return route.fulfill({ json: { configured: false } });
        if (url.pathname === '/api/schedule/feed') {
            return route.fulfill({ json: JSON.parse(pageHtml('main.html').match(/id="homeScheduleData"[^>]*>([\s\S]*?)<\/script>/)[1]) });
        }
        if (url.pathname === '/api/search/suggest') {
            return route.fulfill({ json: [{ label: '카에데', type: '멤버', href: '/about/members?tab=member-16' }] });
        }
        const name = url.pathname === '/search-extra-only' ? 'search-extra-only.html'
            : url.pathname === '/search-empty' ? 'search-empty.html'
            : url.pathname === '/search' ? 'search-results.html'
            : url.pathname === '/empty' ? 'main-empty.html'
            : url.pathname === '/header' ? 'header.html' : 'main.html';
        return route.fulfill({ contentType: 'text/html; charset=utf-8', body: pageHtml(name) });
    });
}

async function shot(page, key, width) {
    if (!shots || ![390, 1440].includes(width)) return;
    mkdirSync(shots, { recursive: true });
    return page.screenshot({ path: path.join(shots, key + '-' + width + '.png'), fullPage: true, animations: 'disabled' });
}

async function main() {
    const browser = await chromium.launch({ executablePath: process.env.CHROMIUM_PATH });
    try {
        for (const width of [320, 390, 768, 1440]) {
            const page = await browser.newPage({ viewport: { width, height: 900 }, timezoneId: 'America/Los_Angeles', reducedMotion: 'reduce' });
            const errors = [];
            page.on('pageerror', error => errors.push(error.message));
            await page.clock.install({ time: new Date('2026-12-23T03:00:00Z') });
            const hasHighResolution = width === 1440;
            await serve(page, hasHighResolution);

            await page.goto(origin + '/');
            await page.getByText('2026년 12월').waitFor();
            await page.getByText('오늘 기준').waitFor();
            await page.getByText('12.23 (수)').first().waitFor();
            await page.getByText('외 1개 · 전체 달력').waitFor();
            const heights = await page.evaluate(() => {
                const calendar = document.getElementById('miniCalendar');
                const list = document.querySelector('.main-upcoming-list');
                return {
                    calendar: Math.round(calendar.getBoundingClientRect().height),
                    list: Math.round(list.getBoundingClientRect().height),
                    items: list.querySelectorAll('li').length
                };
            });
            console.log(width, JSON.stringify(heights));
            assert.equal(heights.items, 6);
            assert.equal(await page.getByText('사이트 전체에서 검색 결과가 없습니다').count(), 0);
            const official = page.locator('#home-official-media');
            assert.equal(await official.locator('.main-archive-card').count(), 8);
            assert.equal(await official.getByRole('link', { name: '뮤직비디오', exact: true }).getAttribute('href'), '/media/official?tab=mv');
            assert.equal(await official.locator('.grid').evaluate(el => getComputedStyle(el).gridTemplateColumns.split(' ').length), width >= 1024 ? 4 : 2);
            assert.equal(await page.locator('.home-video-caption a').getAttribute('href'), '/media/official/eznv4iznl_w');
            assert.equal(await page.locator('.home-video-caption time').textContent(), '2026-12-11');
            await page.locator('#home-yt-facade img').scrollIntoViewIfNeeded();
            await page.waitForFunction(() => document.querySelector('#home-yt-facade img').naturalWidth > 120);
            const expectedPoster = hasHighResolution ? 'maxresdefault.jpg' : 'hqdefault.jpg';
            await page.waitForFunction(expected => document.querySelector('#home-yt-facade img').src.endsWith(expected), expectedPoster);
            assert.equal(await page.evaluate(() => document.documentElement.scrollWidth <= innerWidth), true);
            await shot(page, 'main', width);
            await page.locator('[data-day="2026-12-23"]').click();
            await page.getByText('12월 23일 (수) 일정').waitFor();
            await shot(page, 'calendar-selected', width);

            await page.goto(origin + '/empty');
            await page.getByText('2026년 12월').waitFor();
            assert.equal(await page.locator('#home-yt-facade').getAttribute('data-youtube-id'), 'uqJ6GDJSyfY');
            await page.getByText('등록된 영상이 없습니다.').waitFor();
            await shot(page, 'calendar-empty', width);

            await page.goto(origin + '/search?keyword=카에데');
            await page.getByText('멤버 검색 결과').waitFor();
            await page.getByText('바로가기').waitFor();
            assert.equal(await page.locator('[data-search-empty]').count(), 0);
            assert.ok(await page.locator('.search-member').isVisible());
            assert.equal(await page.locator('#search-schedule img, .search-tile--objekt .search-tile__art > :not(img)').count(), 0);
            assert.ok((await page.locator('.search-tile__date, .search-video__duration').allTextContents())
                .every(text => text.trim()));
            assert.equal(await page.locator('.search-tile:not(.search-video) .search-video__play').count(), 0);
            const searchSection = page.locator('#search-media > .artist-content-section').first();
            const shared = [searchSection, searchSection.locator('.artist-content-title'), searchSection.locator('.artist-content-card').first()];
            const properties = ['borderTopWidth', 'borderTopStyle', 'borderTopColor', 'borderRadius', 'backgroundColor', 'fontSize'];
            const searchStyles = await Promise.all(shared.map(el => styles(el, properties)));
            const gridStyle = await gridStyles(page.locator('#search-info .artist-content-grid'));
            const grids = await page.locator('.search-hits').evaluateAll(lists => lists.map(list => ({
                schedule: Boolean(list.closest('#search-schedule')),
                tracks: getComputedStyle(list).gridTemplateColumns.split(' ').map(parseFloat)
            })));
            if (width < 640) {
                assert.ok(grids.every(grid => grid.tracks.length === (grid.schedule ? 1 : 2)));
            } else {
                assert.ok(grids.find(grid => grid.schedule).tracks.every(track => track >= 256));
            }
            assert.equal(await page.locator('#search-cosmo .artist-content-grid--objekt').count(), 1);
            assert.equal(await page.locator('#search-media > section + section').evaluate(el => getComputedStyle(el).marginTop), '24px');
            assert.equal(await page.evaluate(() => document.documentElement.scrollWidth <= innerWidth + 1), true);
            await shot(page, 'search-results', width);

            async function openMember() {
                await page.mouse.move(0, 0);
                await page.goto(origin + '/about/members?tab=member-1');
                const section = page.locator('#member-1 .artist-content-section').filter({ hasText: '멤버가 출연한 영상이에요.' });
                await section.waitFor();
                await page.evaluate(() => document.fonts.ready);
                await section.scrollIntoViewIfNeeded();
                await page.locator('#member-1').evaluate(async member => {
                    const images = [...member.querySelectorAll('img[src]')];
                    for (const img of images) img.loading = 'eager';
                    await Promise.allSettled(images.map(img => img.decode()));
                });
                return section;
            }
            const member = await openMember();
            const memberShared = [member, member.locator('.artist-content-title'), member.locator('.artist-content-card')];
            for (let i = 0; i < memberShared.length; i++) {
                const expected = await styles(memberShared[i], properties);
                assert.deepEqual(searchStyles[i].slice(0, 5), expected.slice(0, 5));
                if (i === 1) assert.equal(searchStyles[i][5], expected[5]);
            }
            const memberGrid = await gridStyles(member.locator('.artist-content-grid'));
            if (width >= 640) assert.deepEqual(gridStyle, memberGrid);
            else assert.equal(memberGrid[2], '200px');
            assert.equal(await page.evaluate(() => document.documentElement.scrollWidth <= innerWidth + 1), true);
            const after = await member.screenshot({ animations: 'disabled' });
            await page.evaluate(() => window.scrollTo(0, 0));
            const fullAfter = await shot(page, 'member-after', width);
            if (process.env.ARTIST_BASELINE_CSS) {
                const pattern = '**/css/artist.css*';
                const sharedPattern = '**/css/artist-content.css*';
                await page.route(pattern, route => route.fulfill({ path: process.env.ARTIST_BASELINE_CSS, contentType: 'text/css' }));
                await page.route(sharedPattern, route => route.fulfill({ contentType: 'text/css', body: '' }));
                const before = await openMember();
                await compareScreenshots(page, await before.screenshot({ animations: 'disabled' }), after);
                await page.evaluate(() => window.scrollTo(0, 0));
                const fullBefore = await shot(page, 'member-before', width);
                if (fullBefore) await compareScreenshots(page, fullBefore, fullAfter);
                await page.unroute(pattern);
                await page.unroute(sharedPattern);
            }

            await page.goto(origin + '/search-extra-only');
            for (const [id, count] of [['media', '4'], ['cosmo', '8']]) {
                const section = page.locator('#search-' + id);
                assert.equal(await section.locator(':scope > section').count(), 1);
                assert.equal(await section.locator('.artist-content-title [data-search-count]').textContent(), count);
                assert.equal(await section.getByRole('link', { name: /더 보기/ }).count(), 1);
                assert.equal(await page.locator('[data-search-chip="' + id + '"] [data-tab-count]').textContent(), count);
            }
            await page.goto(origin + '/search-empty');
            await page.getByText('사이트 전체에서 검색 결과가 없습니다').waitFor();
            await shot(page, 'search-empty', width);

            await page.goto(origin + '/header');
            const input = page.locator(width < 1024 ? '.mobile-menu-search input' : '.site-header-search input').first();
            if (width < 1024) await page.locator('#mobile-menu-btn, [data-nav-toggle], .header-nav-toggle').first().click().catch(() => {});
            await input.fill('카에');
            await page.getByRole('option', { name: '카에데 · 멤버' }).waitFor();
            await shot(page, 'search-suggestions', width);
            assert.equal(await page.evaluate(() => document.documentElement.scrollWidth <= innerWidth + 1), true);
            assert.deepEqual(errors, []);
            await page.close();
        }
    } finally {
        await browser.close();
    }
}
main().catch(error => { console.error(error); process.exitCode = 1; });

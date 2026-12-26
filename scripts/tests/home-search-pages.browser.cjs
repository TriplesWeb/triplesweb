const assert = require('node:assert/strict');
const { mkdirSync, readFileSync, existsSync } = require('node:fs');
const path = require('node:path');
const { chromium } = require('playwright');

const root = path.resolve(__dirname, '../..');
const fixtures = path.join(root, 'build/home-search-pages');
const shots = process.env.HOME_SEARCH_SCREENSHOTS
    || 'C:/Users/sungd/AppData/Roaming/orca/chat-scratch/46d22bd97acd57eb054057c0a795a866/shots-home-search';
const origin = 'https://home-search.test';

function pageHtml(name) {
    const file = path.join(fixtures, name);
    assert.equal(existsSync(file), true, name + ' fixture is missing');
    return readFileSync(file, 'utf8');
}

async function serve(page) {
    await page.route(origin + '/**', async route => {
        const url = new URL(route.request().url());
        if (url.pathname.startsWith('/css/') || url.pathname.startsWith('/js/') || url.pathname.startsWith('/fonts/')
            || url.pathname.startsWith('/images/')) {
            const file = path.join(root, 'src/main/resources/static', url.pathname);
            return route.fulfill({ path: file }).catch(() => route.fulfill({ status: 404, body: '' }));
        }
        if (url.pathname === '/api/schedule/feed') {
            return route.fulfill({ json: JSON.parse(pageHtml('main.html').match(/id="homeScheduleData"[^>]*>([\s\S]*?)<\/script>/)[1]) });
        }
        if (url.pathname === '/api/search/suggest') {
            return route.fulfill({ json: [{ label: '카에데', type: '멤버', href: '/about/members?tab=member-16' }] });
        }
        const name = url.pathname === '/search-empty' ? 'search-empty.html'
            : url.pathname === '/search' ? 'search-results.html'
            : url.pathname === '/empty' ? 'main-empty.html'
            : url.pathname === '/header' ? 'header.html' : 'main.html';
        return route.fulfill({ contentType: 'text/html; charset=utf-8', body: pageHtml(name) });
    });
}

async function shot(page, key, width) {
    mkdirSync(shots, { recursive: true });
    await page.screenshot({ path: path.join(shots, key + '-' + width + '.png'), fullPage: true });
}

async function main() {
    const browser = await chromium.launch({ executablePath: process.env.CHROMIUM_PATH });
    try {
        for (const width of [390, 768, 1024, 1280]) {
            const page = await browser.newPage({ viewport: { width, height: 900 }, timezoneId: 'America/Los_Angeles' });
            const errors = [];
            page.on('pageerror', error => errors.push(error.message));
            await page.clock.install({ time: new Date('2026-12-23T03:00:00Z') });
            await serve(page);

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
            await shot(page, 'calendar-full', width);
            await page.locator('[data-day="2026-12-23"]').click();
            await page.getByText('12월 23일 (수) 일정').waitFor();
            await shot(page, 'calendar-selected', width);

            await page.goto(origin + '/empty');
            await page.getByText('2026년 12월').waitFor();
            await shot(page, 'calendar-empty', width);

            await page.goto(origin + '/search?keyword=카에데');
            await page.getByText('멤버 검색 결과').waitFor();
            await page.getByText('바로가기').waitFor();
            assert.equal(await page.locator('[data-search-empty]').count(), 0);
            assert.ok(await page.locator('.search-member-card').isVisible());
            assert.equal(await page.locator('#search-schedule img, .search-tile--objekt .search-tile__art > :not(img)').count(), 0);
            assert.ok((await page.locator('.search-tile__date, .search-video__duration').allTextContents())
                .every(text => text.trim()));
            assert.equal(await page.locator('.search-tile:not(.search-video) .search-video__play').count(), 0);
            await shot(page, 'search-results', width);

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

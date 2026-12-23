const assert = require('node:assert/strict');
const path = require('node:path');
const { chromium } = require('playwright');

const files = path.resolve(__dirname, '../../src/main/resources/static');
const origin = 'https://calendar.test';
const calendarItem = (title, kind, start, end = start, color = '#00f5d4') => ({
    title, shortTitle: title.split(' ')[0], kind, start, end, href: kind === 'SCHEDULE' ? '/schedule/9' : '/schedule?date=' + start,
    color, categoryLabel: kind === 'BIRTHDAY' ? '생일' : kind === 'UNIT' ? '유닛' : '일정'
});
const items = [
    calendarItem('김채연 생일', 'BIRTHDAY', '2026-12-04', '2026-12-04', '#ff8389'),
    calendarItem('투어 시카고', 'SCHEDULE', '2026-12-19', '2026-12-23', '#7dd3fc'),
    calendarItem('카에데 생일', 'BIRTHDAY', '2026-12-20', '2026-12-20', '#c084fc'),
    calendarItem('NXT 기념일', 'UNIT', '2026-12-23'),
    calendarItem('공연 안내', 'SCHEDULE', '2026-12-23'),
    calendarItem('서다현 생일', 'BIRTHDAY', '2027-01-08')
];

async function verifyLayout(page, width) {
    assert.equal(await page.evaluate(() => document.documentElement.scrollWidth <= innerWidth), true);
    const coarse = width <= 767;
    for (const target of await page.locator('.main-calendar-day, .main-calendar-nav button, [role=option]').all()) {
        const box = await target.boundingBox();
        if (!box) continue;
        if (coarse || (await target.getAttribute('role')) === 'option') assert.ok(box.height >= 44);
    }
}

async function openCalendar(page, rows = items) {
    await page.goto(origin);
    for (const css of ['site.css', 'site-ui.css', 'main-page', 'main-upcoming', 'site-header', 'search-page']) {
        const file = css.endsWith('.css') ? css : css + '.css';
        await page.addStyleTag({ path: path.join(files, 'css', file) });
    }
    await page.locator('main').evaluate((main, data) => {
        main.innerHTML = '<section class="calendar-card"><h1>스케줄</h1><div class="fixture"><div id="miniCalendar" class="main-mini-calendar w-full" data-initial-today="2026-12-23" data-initial-month="2026-12"></div><div id="homeSchedulePanel" aria-live="polite"></div></div></section>';
        const script = document.createElement('script');
        script.type = 'application/json';
        script.id = 'homeScheduleData';
        script.textContent = JSON.stringify(data);
        main.append(script);
    }, rows);
    await page.addStyleTag({ content: 'body{background:#14171d;color:#eee;font:16px system-ui;margin:16px} main{max-width:1248px;margin:auto} .calendar-card{border:1px solid #2d313e;border-radius:16px;padding:20px;background:#181b23} .fixture{display:grid;gap:20px;align-items:start}@media(min-width:1024px){.fixture{grid-template-columns:5fr 7fr}}' });
    await page.addScriptTag({ path: path.join(files, 'js/home-calendar.js') });
    await page.getByText('2026년 12월').waitFor();
}

async function main() {
    const browser = await chromium.launch({ executablePath: process.env.CHROMIUM_PATH });
    try {
        for (const width of [320, 390, 768, 1024, 1280, 1440]) {
            const page = await browser.newPage({ viewport: { width, height: 880 }, timezoneId: 'America/Los_Angeles' });
            const errors = [];
            const requests = [];
            let releaseMarch;
            let releaseApril;
            let failFebruary = false;
            page.on('pageerror', error => errors.push(error.message));
            await page.clock.install({ time: new Date('2026-12-23T03:00:00Z') });
            await page.route(origin + '/**', async route => {
                const url = new URL(route.request().url());
                if (url.pathname === '/api/schedule/feed') {
                    requests.push(url.pathname + url.search);
                    const start = url.searchParams.get('start');
                    if (start === '2027-02-01' && failFebruary) {
                        failFebruary = false;
                        return route.fulfill({ status: 503 });
                    }
                    if (width === 390 && start === '2027-03-01') {
                        await new Promise(resolve => { releaseMarch = resolve; });
                        return route.fulfill({ json: [calendarItem('늦은 3월 일정', 'SCHEDULE', '2027-03-02')] });
                    }
                    if (width === 390 && start === '2027-04-01') {
                        await new Promise(resolve => { releaseApril = resolve; });
                        return route.fulfill({ json: [calendarItem('4월 일정', 'SCHEDULE', '2027-04-02')] });
                    }
                    if (start === '2026-12-01') return route.fulfill({ json: items });
                    return route.fulfill({ json: [] });
                }
                return route.fulfill({ contentType: 'text/html', body: '<!doctype html><html lang="ko"><meta charset="utf-8"><main></main></html>' });
            });
            await openCalendar(page);
            assert.equal(requests.length, 0);
            assert.equal(await page.locator('.main-calendar-grid td').count(), 35);
            assert.equal(await page.locator('[data-day="2026-12-23"][aria-current="date"]').count(), 1);
            assert.equal(await page.locator('[data-day="2026-12-19"]').getAttribute('href'), '/schedule?date=2026-12-19');
            assert.equal(await page.locator('[data-day="2026-12-23"]').getAttribute('href'), '/schedule?date=2026-12-23');
            await verifyLayout(page, width);
            const metrics = await page.locator('.main-calendar-grid').evaluate(table => ({
                height: Math.round(table.getBoundingClientRect().height),
                cell: Math.round(table.querySelector('td').getBoundingClientRect().width),
                labels: getComputedStyle(table.querySelector('.main-calendar-labels') || table).display !== 'none'
            }));
            console.log(width, JSON.stringify(metrics));
            if (metrics.labels) {
                assert.equal(await page.locator('[data-day="2026-12-23"] .main-calendar-more').textContent(), '+1');
            }
            await page.locator('[data-day="2026-12-23"]').focus();
            await page.keyboard.press('Space');
            await page.getByText('12월 23일 (수) 일정').waitFor();
            await page.getByRole('button', { name: '전체로' }).click();
            await page.getByText('다가오는 일정').waitFor();
            await page.getByText('오늘 기준').waitFor();
            const popup = page.waitForEvent('popup', { timeout: 3000 }).catch(() => null);
            await page.locator('[data-day="2026-12-04"]').click({ modifiers: ['Control'] });
            assert.equal(await page.locator('[data-day="2026-12-04"]').getAttribute('aria-pressed'), 'false');
            const opened = await popup;
            if (opened) await opened.close();
            assert.equal(page.url(), origin + '/');
            await page.locator('[data-day="2026-12-04"]').click({ button: 'middle' });
            assert.equal(await page.getByText('다가오는 일정').isVisible(), true);
            assert.equal(page.url(), origin + '/');

            const titleBox = await page.locator('.main-calendar-title').boundingBox();
            const rootBox = await page.locator('#miniCalendar').boundingBox();
            await page.getByRole('button', { name: '다음 달' }).click();
            assert.equal(await page.evaluate(() => document.activeElement?.dataset.control), 'next');
            await page.getByText('등록된 일정이 없습니다').waitFor();
            const shifted = await page.locator('.main-calendar-title').boundingBox();
            const rootAfter = await page.locator('#miniCalendar').boundingBox();
            assert.ok(Math.abs((shifted.x - rootAfter.x) - (titleBox.x - rootBox.x)) < 2);
            assert.deepEqual(requests, ['/api/schedule/feed?start=2027-01-01&end=2027-02-01']);
            await page.getByRole('button', { name: '이전 달' }).click();
            assert.equal(await page.evaluate(() => document.activeElement?.dataset.control), 'previous');
            await page.getByText('2026년 12월').waitFor();

            await page.getByRole('button', { name: '다음 달' }).click();
            await page.clock.setSystemTime(new Date('2026-12-31T15:00:00Z'));
            await page.evaluate(() => window.dispatchEvent(new Event('pageshow')));
            await page.getByText('2027년 1월').waitFor();
            await page.locator('[data-day="2027-01-01"][aria-current="date"]').waitFor();
            await page.getByRole('button', { name: '이전 달' }).click();
            await page.getByText('2026년 12월').waitFor();
            await page.clock.setSystemTime(new Date('2027-01-31T15:00:00Z'));
            await page.evaluate(() => window.dispatchEvent(new Event('pageshow')));
            await page.getByText('2026년 12월').waitFor();
            failFebruary = width === 390;
            await page.getByRole('button', { name: '오늘' }).click();
            assert.equal(await page.evaluate(() => document.activeElement?.dataset.control), 'next');
            await page.getByText('2027년 2월').waitFor();
            if (width === 390) {
                await page.getByRole('button', { name: '다시 시도' }).click();
                await page.getByText('등록된 일정이 없습니다').waitFor();
                await page.getByRole('button', { name: '다음 달' }).click();
                await page.getByRole('button', { name: '다음 달' }).click();
                for (let tries = 0; tries < 100 && (!releaseApril || !releaseMarch); tries++) {
                    await new Promise(resolve => setTimeout(resolve, 10));
                }
                assert.ok(releaseApril && releaseMarch, 'both month requests arrived');
                releaseApril();
                await page.locator('#homeSchedulePanel').getByText('4월 일정', { exact: true }).last().waitFor();
                const march = page.waitForResponse(url => url.url().includes('start=2027-03-01'));
                releaseMarch();
                await march;
                assert.equal(await page.getByText('2027년 4월').isVisible(), true);
                assert.equal(await page.getByText('늦은 3월 일정').count(), 0);
            }
            assert.deepEqual(errors, []);
            await page.close();
        }
    } finally {
        await browser.close();
    }
}
main().catch(error => { console.error(error); process.exitCode = 1; });

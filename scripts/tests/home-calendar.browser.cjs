const assert = require('node:assert/strict');
const path = require('node:path');
const fs = require('node:fs');
const { chromium } = require('playwright');

const artifactDir = process.env.DESIGN308_ARTIFACTS;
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
    calendarItem('서다현 생일', 'BIRTHDAY', '2027-01-08'),
    calendarItem('Aria 기념일', 'UNIT', '2027-01-15'),
    calendarItem('주빈 생일', 'BIRTHDAY', '2027-01-16')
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
        main.innerHTML = '<section class="calendar-card"><h1>스케줄</h1><div class="fixture"><div id="miniCalendar" class="main-mini-calendar w-full" data-initial-today="2026-12-23" data-initial-month="2026-12"></div><div id="homeSchedulePanel" class="main-upcoming-panel" aria-live="polite"></div></div></section>';
        const script = document.createElement('script');
        script.type = 'application/json';
        script.id = 'homeScheduleData';
        script.textContent = JSON.stringify(data);
        main.append(script);
    }, rows);
    await page.addStyleTag({ content: 'body{background:#14171d;color:#eee;font:16px var(--font-sans);margin:16px} main{width:100%;max-width:1248px;margin:auto} .calendar-card{border:1px solid #2d313e;border-radius:16px;padding:20px;background:#181b23} .fixture{display:grid;gap:20px;align-items:stretch}@media(min-width:1024px){.fixture{grid-template-columns:5fr 7fr}}' });
    const fontTemplate = fs.readFileSync(path.join(files, '../templates/layout/site-fonts.mustache'), 'utf8');
    await page.addStyleTag({ content: fontTemplate.match(/<style>(.*)<\/style>/)[1]
        + '@font-face{font-family:"Material Symbols Outlined";src:url(/fonts/site-icons.ttf)}'
        + '.material-symbols-outlined{font-family:"Material Symbols Outlined";font-feature-settings:"liga"}' });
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
                if (url.pathname.startsWith('/fonts/')) {
                    return route.fulfill({ path: path.join(files, url.pathname) });
                }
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
            const today = page.locator('[data-day="2026-12-23"]');
            const number = today.locator('.main-calendar-number');
            assert.equal(await number.textContent(), '23');
            assert.equal(await number.evaluate(node => getComputedStyle(node).backgroundColor), 'rgb(0, 245, 212)');
            assert.match(await number.evaluate(node => getComputedStyle(node).fontFamily), /Pretendard/);
            const adjacent = page.locator('.main-calendar-outside');
            assert.deepEqual(await adjacent.allTextContents(), ['29', '30', '1', '2']);
            assert.equal(await page.locator('.main-calendar-outside[aria-hidden="true"]').count(), 4);
            assert.equal(await page.locator('.main-calendar-grid td:has(.main-calendar-outside) :is(a, button, [tabindex], [data-day])').count(), 0);
            const calendarWidth = (await page.locator('#miniCalendar').boundingBox()).width;
            assert.equal(await page.locator('.main-calendar-toolbar').evaluate(el => el.scrollWidth <= el.clientWidth), true);
            const rowHeights = await page.locator('.main-calendar-grid tbody tr').evaluateAll(rows =>
                rows.map(row => row.getBoundingClientRect().height));
            assert.ok(Math.max(...rowHeights) - Math.min(...rowHeights) < 2);
            const rowNumberOffsets = await page.locator('.main-calendar-grid tbody tr').evaluateAll(rows =>
                rows.map(row => {
                    const ys = [...row.querySelectorAll('.main-calendar-number')].map(el => el.getBoundingClientRect().y);
                    return ys.length ? Math.max(...ys) - Math.min(...ys) : 0;
                }));
            assert.ok(Math.max(...rowNumberOffsets) < 1, 'number vertical alignment across cells: ' + JSON.stringify(rowNumberOffsets));
            const navBox = await page.getByRole('button', { name: '다음 달' }).boundingBox();
            if (width <= 767) assert.ok(navBox.width >= 44 && navBox.height >= 44, 'touch nav button >= 44px');
            else assert.ok(navBox.width >= 34 && navBox.width <= 38 && navBox.height >= 34 && navBox.height <= 38, 'desktop nav button ~36px');

            assert.equal(await today.locator('.main-calendar-labels').isVisible(), calendarWidth >= 345);
            assert.equal(await today.locator('.main-calendar-dots').isVisible(), calendarWidth < 345);
            assert.equal(await today.locator('.main-calendar-dot').count(), 3);
            const numberBox = await number.boundingBox();
            assert.ok(numberBox.width >= 23 && numberBox.width <= 25 && numberBox.height >= 23 && numberBox.height <= 25, 'number circle ~24px');
            if (calendarWidth >= 345) {
                const chipMetrics = await today.locator('.main-calendar-label').first().evaluate(el => ({
                    height: el.getBoundingClientRect().height,
                    fontSize: parseFloat(getComputedStyle(el).fontSize)
                }));
                assert.ok(chipMetrics.height >= 13 && chipMetrics.height <= 15, 'chip height ~14px: ' + JSON.stringify(chipMetrics));
                assert.ok(chipMetrics.fontSize >= 10.5 && chipMetrics.fontSize <= 11.6, 'chip font ~.69rem: ' + JSON.stringify(chipMetrics));
                const cellOverflow = await today.evaluate(el => ({
                    sh: el.scrollHeight, ch: el.clientHeight, sw: el.scrollWidth, cw: el.clientWidth
                }));
                assert.ok(cellOverflow.sh <= cellOverflow.ch + 1 && cellOverflow.sw <= cellOverflow.cw + 1, 'today cell overflow: ' + JSON.stringify(cellOverflow));
            }
            const rangeItem = page.locator('.main-upcoming-item').filter({ hasText: '12.19–12.23' }).first();
            const rangeDateBox = await rangeItem.locator('.main-upcoming-date').boundingBox();
            const rangeBodyBox = await rangeItem.locator('.main-upcoming-body').boundingBox();
            assert.ok(rangeDateBox.x + rangeDateBox.width + 6 <= rangeBodyBox.x, 'long range date gap');
            if (width >= 1024) {
                const calendar = await page.locator('#miniCalendar').boundingBox();
                const agenda = await page.locator('#homeSchedulePanel').boundingBox();
                assert.ok(Math.abs(calendar.height - agenda.height) < 2);
                assert.ok((await page.locator('.calendar-card').boundingBox()).height <= 445);
                const itemHeights = await page.locator('.main-upcoming-item').evaluateAll(els =>
                    els.map(el => el.getBoundingClientRect().height));
                assert.equal(itemHeights.length, 6);
                assert.ok(itemHeights.every(h => h >= 68 && h <= 85), '6-item heights fill space up to 5.25rem: ' + JSON.stringify(itemHeights));
            }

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
            assert.equal(await today.getAttribute('aria-pressed'), 'true');
            assert.notEqual(await today.evaluate(node => getComputedStyle(node).boxShadow), 'none');
            assert.equal(await number.evaluate(node => getComputedStyle(node).backgroundColor), 'rgb(0, 245, 212)');
            if (artifactDir && [390, 1440].includes(width)) {
                await page.evaluate(() => document.fonts.ready);
                await page.locator('.calendar-card').screenshot({ path: path.join(artifactDir, 'home-' + width + '.png') });
            }

            await page.getByText('12월 23일 (수) 일정').waitFor();
            if (width >= 1024) {
                const selectedHeights = await page.locator('.main-upcoming-item').evaluateAll(els =>
                    els.map(el => el.getBoundingClientRect().height));
                assert.ok(selectedHeights.every(h => h <= 85), 'selected day items stay <= 5.25rem');
            }
            await page.locator('[data-day="2026-12-04"]').click();
            await page.getByText('12월 4일 (금) 일정').waitFor();
            if (width >= 1024) {
                const singleHeight = (await page.locator('.main-upcoming-item').first().boundingBox()).height;
                assert.ok(singleHeight <= 85, 'single item capped at 5.25rem: ' + singleHeight);
            }
            await page.getByRole('button', { name: '전체로' }).click();
            await page.getByText('다가오는 일정').waitFor();
            await page.getByText('오늘 기준').waitFor();
            if (artifactDir && [390, 1440].includes(width)) {
                await page.locator('.calendar-card').screenshot({ path: path.join(artifactDir, 'home-agenda-' + width + '.png') });
            }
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
            assert.equal(await page.locator('.main-calendar-grid tbody tr').count(), 6);
            assert.equal(await page.evaluate(() => document.documentElement.scrollWidth <= innerWidth), true);
            assert.equal(await page.locator('.main-calendar-toolbar').evaluate(el => el.scrollWidth <= el.clientWidth), true);
            const janRows = await page.locator('.main-calendar-grid tbody tr').evaluateAll(rows =>
                rows.map(row => row.getBoundingClientRect().height));
            assert.ok(Math.max(...janRows) - Math.min(...janRows) < 2, '6-week row height evenness');
            if (width >= 1024) {
                const january = await page.locator('#miniCalendar').boundingBox();
                const janAgenda = await page.locator('#homeSchedulePanel').boundingBox();
                assert.ok(Math.abs(january.height - janAgenda.height) < 2, '6-week calendar and agenda align');
            }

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

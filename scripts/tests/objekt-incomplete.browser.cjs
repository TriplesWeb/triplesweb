const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const { chromium } = require('playwright');

const resources = path.resolve(__dirname, '../../src/main/resources');
const read = file => fs.readFileSync(path.join(resources, file), 'utf8');
const endpoint = '/cosmo/objekts/incomplete';
const template = read('templates/cosmo/objekt_incomplete.mustache');
const groupTemplate = read('templates/cosmo/partials/objekt-incomplete-group.mustache');
const thumbnail = '/fixture/front.svg';
const candidate = '/fixture/back.svg';

const card = (id, member, english) => ({
    id, member, english, front: thumbnail, memberSlug: english.toLowerCase(),
    slug: `sample02-${english.toLowerCase()}-101z`
});
const cards = [card(11, '김유연', 'YooYeon'), card(12, '곽연지', 'YeonJi'), card(13, '윤서연', 'SeoYeon'),
    card(14, '김나경', 'NaKyoung'), { ...card(15, '윤서연 × 김나경', ''), slug: 'sample02-seoyeon-nakyoung-101z' }];
const extra = card(21, '윤서연', 'SeoYeon');
const png = Buffer.from('iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mP8/x8AAwMCAO+X2V0AAAAASUVORK5CYII=', 'base64');

function render(source, model) {
    const field = key => key.split('.').reduce((value, part) => value?.[part], model);
    source = source.replace(/{{([#^])([\w.]+)}}([\s\S]*?){{\/\2}}/g, (_, flag, key, body) => {
        const value = field(key);
        if (flag === '^') return value ? '' : render(body, model);
        if (Array.isArray(value)) return value.map(row => render(body, { ...model, ...row })).join('');
        return value ? render(body, model) : '';
    });
    return source.replace(/{{([\w.]+)}}/g, (_, key) => field(key) ?? '');
}

function markup(state) {
    const group = (anchor, number, people) => {
        const backCards = people.filter(person => !state.backs.has(person.id));
        const descriptionCards = people.filter(person => !state.descriptions.has(person.id));
        return {
            anchor, season: 'Sample02', number, cardClass: 'First', issuedLabel: '2026-12-23',
            backCards, descriptionCards, backCount: backCards.length, descriptionCount: descriptionCards.length,
            needsBack: backCards.length > 0, needsDescription: descriptionCards.length > 0,
            count: people.filter(person => !state.backs.has(person.id) || !state.descriptions.has(person.id)).length
        };
    };
    const groups = [group(11, '101Z', cards), group(21, '102Z', [extra])].filter(item => item.count);
    const source = template
        .replace('{{>layout/head-open}}', '<!doctype html><html lang="ko"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width, initial-scale=1"><link rel="stylesheet" href="/css/site.css"><link rel="stylesheet" href="/css/site-ui.css">')
        .replace('{{>layout/header}}', '<header class="site-container"><strong>tripleS 웹</strong></header>')
        .replace('{{>layout/page-end}}', '</body></html>')
        .replace('{{>cosmo/partials/objekt-incomplete-group}}', groupTemplate)
        .replace(/{{#asset}}(.*?){{\/asset}}/g, '$1');
    return render(source, {
        listing: { groups, groupCount: groups.length, cardCount: groups.reduce((sum, item) => sum + item.count, 0), pageCount: 1 },
        pageNumber: 1, empty: !groups.length,
        memberAliases: cards.slice(0, 4).map(person => ({ korean: person.member, english: person.english }))
    });
}

function fakeArt(back) {
    const accent = back ? '#b7a0f7' : '#91d9ce';
    return `<svg xmlns="http://www.w3.org/2000/svg" width="120" height="180" viewBox="0 0 120 180">
      <rect width="120" height="180" rx="10" fill="#242331"/><circle cx="60" cy="70" r="38" fill="${accent}"/>
      <path d="M20 133 L49 100 L65 126 L78 109 L100 133Z" fill="${accent}"/>
      <text x="60" y="161" fill="white" font-family="sans-serif" font-size="12" text-anchor="middle">SAMPLE</text></svg>`;
}

async function exercise(browser, width) {
    const page = await browser.newPage({ viewport: { width, height: width === 390 ? 844 : 1000 } });
    const state = { backs: new Set(), descriptions: new Set() };
    let found = false;
    let partialUpload = false;
    const errors = [];
    page.on('pageerror', error => errors.push(error.message));
    await page.context().addCookies([{ name: 'XSRF-TOKEN', value: 'fixture', url: 'http://127.0.0.1' }]);
    await page.route('**/*', async route => {
        const request = route.request();
        const url = new URL(request.url());
        if (url.origin !== 'http://127.0.0.1') return route.abort();
        if (url.pathname === endpoint) return route.fulfill({ contentType: 'text/html', body: markup(state) });
        if (url.pathname.startsWith(endpoint + '/')) {
            assert.equal(request.headers()['x-xsrf-token'], 'fixture');
            const action = url.pathname.split('/').at(-1);
            if (action === 'candidates') {
                if (!found) {
                    found = true;
                    return route.fulfill({ status: 503, json: {} });
                }
                const keys = [11, 12, 21, 99].filter(key => !state.backs.has(key));
                return route.fulfill({ json: Object.fromEntries(keys.map(key => [key, candidate])) });
            }
            if (action === 'upload') {
                const form = await new Response(request.postDataBuffer(), {
                    headers: { 'Content-Type': request.headers()['content-type'] }
                }).formData();
                const keys = form.getAll('keys');
                assert.equal(form.getAll('files').length, keys.length);
                if (partialUpload) {
                    partialUpload = false;
                    state.backs.add(Number(keys[0]));
                    return route.fulfill({ json: { saved: 1, skipped: 0, failed: keys.length - 1 } });
                }
                keys.forEach(key => state.backs.add(Number(key)));
                return route.fulfill({ json: { saved: keys.length, skipped: 0, failed: 0 } });
            }
            const { keys } = request.postDataJSON();
            const target = action === 'apply' ? state.backs : state.descriptions;
            keys.forEach(key => target.add(Number(key)));
            return route.fulfill({ json: { saved: keys.length, skipped: 0, failed: 0 } });
        }
        if (url.pathname.startsWith('/fixture/')) {
            return route.fulfill({ contentType: 'image/svg+xml', body: fakeArt(url.pathname === candidate) });
        }
        const relative = url.pathname.slice(1);
        if (/^(css|js)\/[a-z0-9.-]+\.(css|js)$/.test(relative)) {
            return route.fulfill({ path: path.join(resources, 'static', relative) });
        }
        return route.abort();
    });

    await page.goto('http://127.0.0.1' + endpoint);
    const group = id => page.locator(`[data-group="${id}"]`);
    const status = page.getByRole('status');
    const find = page.getByRole('button', { name: '공개 목록에서 뒷면 찾기' });
    await find.click();
    await status.filter({ hasText: '지금은 공개 목록을 읽을 수 없습니다.' }).waitFor();
    await find.click();
    await status.filter({ hasText: '뒷면 4장을 찾았습니다.' }).waitFor();
    assert.equal(await page.locator('[data-preview]:visible').count(), 3);
    const preview = page.locator('[data-preview]:visible').first();
    const previewBox = await preview.boundingBox();
    assert.ok(previewBox.width >= (width === 390 ? 60 : 80));
    const previewLink = page.locator('[data-preview-link]:visible').first();
    assert.equal(await previewLink.getAttribute('rel'), 'noopener');
    assert.equal(await previewLink.getAttribute('target'), '_blank');
    assert.match(await page.locator('[data-apply-all-hint]').innerText(), /지금 화면에 없는 카드까지 4장/);
    const overview = await page.locator('.fill-overview').boundingBox();
    const buttons = await page.locator('.fill-overview-actions .fill-actions').boundingBox();
    const hint = await page.locator('[data-apply-all-hint]').boundingBox();
    assert.ok(hint.y >= buttons.y + buttons.height - 1);
    assert.ok(Math.abs((buttons.x + buttons.width) - (overview.x + overview.width)) < 12);
    page.once('dialog', async dialog => {
        assert.match(dialog.message(), /지금 화면에 없는 카드까지 4장/);
        await dialog.dismiss();
    });
    await page.getByRole('button', { name: /찾은 뒷면 모두 적용/ }).click();
    const pending = group(11).locator('textarea');
    await pending.fill('저장 전 설명 초안');
    await group(21).locator('textarea').fill('다른 묶음에 적용');
    await group(21).getByRole('button', { name: '설명 저장' }).click();
    await status.filter({ hasText: '저장 1장' }).waitFor();
    await group(21).locator('textarea').waitFor({ state: 'detached' });
    assert.equal(await pending.inputValue(), '저장 전 설명 초안');

    const fileInput = group(11).locator('input[type=file]');
    const choices = group(11).locator('[data-file-matches] select');
    const choose = names => fileInput.setInputFiles(names.map(name => ({ name, mimeType: 'image/png', buffer: png })));
    await choose(['back-YooYeon.png', 'sample02-yeonji-101z.png', '윤서연.png', 'NaKyoung.png',
        'sample02-seoyeon-nakyoung-101z.png', '기타.png']);
    assert.deepEqual(await choices.evaluateAll(nodes => nodes.map(node => node.value)), ['11', '12', '13', '14', '', '']);
    await choose(['Seo_Yeon.png']);
    assert.deepEqual(await choices.evaluateAll(nodes => nodes.map(node => node.value)), ['13']);
    await choose(['seo yeon.png']);
    assert.deepEqual(await choices.evaluateAll(nodes => nodes.map(node => node.value)), ['13']);
    await choose(['SEOYEON.png']);
    assert.deepEqual(await choices.evaluateAll(nodes => nodes.map(node => node.value)), ['13']);
    await choose([`${'김나경'.normalize('NFD')}.png`]);
    assert.deepEqual(await choices.evaluateAll(nodes => nodes.map(node => node.value)), ['14']);
    await choose(['YooYeon-a.png', 'YooYeon-b.png']);
    assert.deepEqual(await choices.evaluateAll(nodes => nodes.map(node => node.value)), ['', '']);
    await choose(['유연.png']);
    assert.deepEqual(await choices.evaluateAll(nodes => nodes.map(node => node.value)), ['11']);
    await choose(['KakaoTalk_20261223_convenient.png', 'DaHyunSeo.png', 'back.png', 'IMG_1234.png']);
    assert.deepEqual(await choices.evaluateAll(nodes => nodes.map(node => node.value)), ['', '', '', '']);
    await choose(['SeoYeon.png', 'NaKyoung.png']);
    partialUpload = true;
    await group(11).getByRole('button', { name: '선택한 뒷면 저장' }).click();
    await status.filter({ hasText: '실패 1장' }).waitFor();
    await group(11).locator('[data-card="13"]').waitFor({ state: 'detached' });
    assert.equal(await choices.count(), 1);
    await group(11).getByRole('button', { name: /목록에서 빼기/ }).click();
    assert.equal(await choices.count(), 0);
    await choose(['기타.png']);
    await choices.first().selectOption('15');

    assert.equal(await page.evaluate(() => document.documentElement.scrollWidth <= innerWidth), true);
    if (process.env.OBJEKT_FILL_CAPTURE_DIR) {
        fs.mkdirSync(process.env.OBJEKT_FILL_CAPTURE_DIR, { recursive: true });
        await page.evaluate(() => window.scrollTo(0, 0));
        await page.screenshot({ path: path.join(process.env.OBJEKT_FILL_CAPTURE_DIR,
            width === 390 ? 'fill-mobile.png' : 'fill-desktop.png'), fullPage: true });
    }
    await group(11).getByRole('button', { name: '선택한 뒷면 저장' }).click();
    await group(11).locator('[data-card="15"]').waitFor({ state: 'detached' });
    assert.equal(await pending.inputValue(), '저장 전 설명 초안');
    await group(11).getByRole('button', { name: '이 묶음에 적용' }).click();
    await group(11).locator('[data-card="11"]').waitFor({ state: 'detached' });

    page.once('dialog', async dialog => {
        assert.match(dialog.message(), /지금 화면에 없는 카드까지 2장/);
        await dialog.accept();
    });
    await page.getByRole('button', { name: /찾은 뒷면 모두 적용/ }).click();
    await group(21).waitFor({ state: 'detached' });
    await group(11).getByRole('button', { name: '설명 저장' }).click();
    await group(11).locator('textarea').waitFor({ state: 'detached' });
    await choose(['NaKyoung.png']);
    await group(11).getByRole('button', { name: '선택한 뒷면 저장' }).click();
    await page.getByText('보완할 카드가 없습니다.', { exact: true }).waitFor();
    assert.deepEqual(errors, []);
    await page.close();
}

async function checkObjektHead(browser) {
    const page = await browser.newPage({ viewport: { width: 390, height: 844 } });
    await page.route('**/*', async route => {
        const url = new URL(route.request().url());
        if (url.origin !== 'http://127.0.0.1') return route.abort();
        if (url.pathname === '/cosmo/objekts') {
            return route.fulfill({ contentType: 'text/html', body: `<!doctype html><html lang="ko"><head>
              <meta charset="utf-8"><meta name="viewport" content="width=device-width, initial-scale=1">
              <link rel="stylesheet" href="/css/objekt-page.css"></head>
              <body class="site-page"><main class="main-content" style="padding:1rem">
              <div class="objekt-head"><div class="objekt-head-copy">
              <p class="objekt-head-kicker">Collection</p><h2 class="objekt-head-title">오브젝트</h2>
              <p class="objekt-head-sub">Objekt Archive</p></div>
              <a href="/cosmo/objekts/incomplete" class="objekt-fav-link" data-admin-only hidden>새 카드 보완</a>
              <a href="/cosmo/objekts/favorites" class="objekt-fav-link">찜 목록</a>
              </div></main></body></html>` });
        }
        if (url.pathname === '/css/objekt-page.css') {
            return route.fulfill({ path: path.join(resources, 'static/css/objekt-page.css'), contentType: 'text/css' });
        }
        return route.abort();
    });
    await page.goto('http://127.0.0.1/cosmo/objekts');
    assert.equal(await page.locator('a[href="/cosmo/objekts/incomplete"]').isVisible(), false);
    assert.equal(await page.locator('a[href="/cosmo/objekts/favorites"]').isVisible(), true);
    const visitor = await page.locator('.objekt-head').boundingBox();
    await page.evaluate(() => {
        document.body.classList.add('site-admin-enabled');
        const style = document.createElement('style');
        style.textContent = 'body.site-admin-enabled a[data-admin-only]{display:inline-flex !important;}';
        document.head.appendChild(style);
    });
    assert.equal(await page.locator('a[href="/cosmo/objekts/incomplete"]').isVisible(), true);
    assert.equal(await page.evaluate(() => document.documentElement.scrollWidth <= innerWidth), true);
    const admin = await page.locator('.objekt-head').boundingBox();
    assert.ok(admin.height < 160);
    assert.ok(visitor.width <= 390);
    await page.close();
}

(async () => {
    const browser = await chromium.launch({ executablePath: process.env.CHROMIUM_PATH || undefined });
    try {
        await exercise(browser, 390);
        await exercise(browser, 1366);
        await checkObjektHead(browser);
        console.log('Objekt incomplete admin flow passed at 390px and 1366px.');
    } finally {
        await browser.close();
    }
})().catch(error => { console.error(error); process.exitCode = 1; });

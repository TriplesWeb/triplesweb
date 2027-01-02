const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const { chromium } = require('playwright');

const root = path.resolve(__dirname, '../..');
const fixtures = {
    '/cosmo/trade': fs.readFileSync(path.join(root, 'build/article-market-board.html'), 'utf8'),
    '/cosmo/sell': fs.readFileSync(path.join(root, 'build/article-market-board.html'), 'utf8')
        .replaceAll('/cosmo/trade', '/cosmo/sell'),
    '/cosmo/trade/new': fs.readFileSync(path.join(root, 'build/article-market-compose.html'), 'utf8')
};
const base = 'https://article-fixture.test';
const photoUrl = '/uploads/images/article-public/2027-01-02/' + 'b'.repeat(32) + '.jpg';
const videoUrl = '/uploads/videos/article-admin/2027-01-02/' + 'a'.repeat(32) + '.mp4';


async function waitVisible(locator) { await locator.waitFor({ state: 'visible' }); }
async function waitHidden(locator) { await locator.waitFor({ state: 'hidden' }); }

async function assertTextFits(page, selector) {
    const overflow = await page.locator(selector).evaluateAll((elements) => elements
        .filter((element) => element.getClientRects().length > 0)
        .filter((element) => {
            const rect = element.getBoundingClientRect();
            const range = document.createRange();
            range.selectNodeContents(element);
            const text = range.getBoundingClientRect();
            return rect.width < 1 || text.left < rect.left - 1 || text.right > rect.right + 1
                || [...range.getClientRects()].some((line) => line.bottom > text.top + line.height + 1);
        }).map((element) => ({ text: element.textContent.trim(), width: element.offsetWidth, parent: element.parentElement.offsetWidth, screen: innerWidth })));
    assert.deepEqual(overflow, [], selector);
    const hasOverflow = await page.evaluate(() => document.documentElement.scrollWidth > window.innerWidth);
    assert.equal(hasOverflow, false);
}

async function assertFilterChrome(page, selector, stacked) {
    const issues = await page.locator(selector).evaluateAll((boxes, isStacked) => boxes
        .filter((box) => box.getClientRects().length > 0)
        .flatMap((box) => {
            const label = box.querySelector('.objekt-filter-label');
            const control = box.querySelector('.objekt-filter-control:not([hidden])');
            if (!label || !control) return [];
            const br = box.getBoundingClientRect();
            const range = document.createRange();
            range.selectNodeContents(label);
            const tr = range.getBoundingClientRect();
            const cs = getComputedStyle(box);
            const ccs = getComputedStyle(control);
            const bw = parseFloat(cs.borderLeftWidth) || 0;
            const bt = parseFloat(cs.borderTopWidth) || 0;
            const radius = parseFloat(cs.borderTopLeftRadius) || 0;
            const controlRadius = parseFloat(ccs.borderTopLeftRadius) || 0;
            const r = Math.min(radius, br.width / 2, br.height / 2);
            const innerR = Math.max(0, r - Math.max(bw, bt));
            const dx = Math.max(0, (br.left + r) - tr.left);
            const dy = Math.max(0, (br.top + r) - tr.top);
            const cornerClearance = innerR - Math.hypot(dx, dy);
            const out = [];
            if (tr.left < br.left + bw + 1 || tr.top < br.top + bt + 1 || tr.right > br.right - bw - 1 || tr.bottom > br.bottom - bt - 1 || cornerClearance < 1) {
                out.push({ id: box.id, kind: 'label-border', cornerClearance, screen: innerWidth });
            }
            if (isStacked && (radius > 20 || radius < 12 || controlRadius > 14)) {
                out.push({ id: box.id, kind: 'stacked-radius', radius, controlRadius, screen: innerWidth });
            }
            if (!isStacked && radius < 20) {
                out.push({ id: box.id, kind: 'pill-radius', radius, screen: innerWidth });
            }
            return out;
        }), stacked);
    assert.deepEqual(issues, [], selector);
}

(async () => {
    assert.ok(process.env.CHROMIUM_PATH, 'CHROMIUM_PATH must name a Chromium executable');
    const browser = await chromium.launch({ executablePath: process.env.CHROMIUM_PATH });
    try {
        const page = await browser.newPage({ viewport: { width: 390, height: 844 } });
        const mediaPngs = {};
        for (const [name, width, height] of [
            ['/images/media-800x600.png', 800, 600],
            ['/images/media-50x50.png', 50, 50],
            ['/images/media-300x1200.png', 300, 1200]
        ]) {
            const dataUrl = await page.evaluate(([w, h]) => {
                const canvas = document.createElement('canvas');
                canvas.width = w;
                canvas.height = h;
                const ctx = canvas.getContext('2d');
                ctx.fillStyle = '#6b8fd4';
                ctx.fillRect(0, 0, w, h);
                return canvas.toDataURL('image/png');
            }, [width, height]);
            mediaPngs[name] = Buffer.from(dataUrl.split(',')[1], 'base64');
        }
        await page.context().addCookies([{ name: 'XSRF-TOKEN', value: 'fixture-token', url: base }]);
        const errors = [];
        page.on('pageerror', (error) => errors.push(error.message));
        let admin = false;
        let deletedPost = false;
        let deletedMedia = false;
        let videoUploads = 0;
        await page.route('**/*', async (route) => {
            const request = route.request();
            const url = new URL(request.url());
            if (url.origin !== base) return route.abort();
            const pathname = url.pathname;
            if (pathname.startsWith('/api/about/members/admin/')) {
                if (pathname.endsWith('/login')) admin = true;
                if (pathname.endsWith('/logout')) admin = false;
                return route.fulfill({ json: { configured: true, admin } });
            }
            if (request.method() === 'POST' && /^\/cosmo\/(trade|sell)\/5\/delete$/.test(pathname)) {
                assert.equal(new URLSearchParams(request.postData()).get('_csrf'), 'fixture-token');
                deletedPost = true;
                return route.fulfill({ status: 303, headers: { location: '/cosmo/trade' } });
            }
            if (request.method() === 'POST' && /^\/cosmo\/(trade|sell)\/5\/media\/delete$/.test(pathname)) {
                assert.equal(admin, true);
                assert.equal(request.headers()['x-xsrf-token'], 'fixture-token');
                assert.equal(new URLSearchParams(request.postData()).get('src'), '/images/sample.jpg');
                deletedMedia = true;
                return route.fulfill({ status: 204 });
            }
            if (request.method() === 'POST' && pathname === '/api/cosmo/trade/files') {
                assert.equal(request.headers()['x-xsrf-token'], 'fixture-token');
                await new Promise((resolve) => setTimeout(resolve, 200));
                return route.fulfill({ json: { url: photoUrl } });
            }
            if (request.method() === 'POST' && pathname === '/api/cosmo/trade/videos') {
                assert.equal(admin, true);
                assert.equal(request.headers()['x-xsrf-token'], 'fixture-token');
                assert.match(request.postData(), /name="file"; filename="clip.mp4"/);
                const attempt = ++videoUploads;
                await new Promise((resolve) => setTimeout(resolve, 350));
                return attempt === 1
                    ? route.fulfill({ status: 415, contentType: 'text/plain; charset=utf-8', body: '영상 파일의 형식을 확인해 주세요.' })
                    : route.fulfill({ json: { url: videoUrl } });
            }
            if (pathname === photoUrl) {
                return route.fulfill({ path: path.join(root, 'src/main/resources/static/images/sss-mascot.png') });
            }
            if (pathname === '/cosmo/trade/objekt-options') return route.fulfill({ json: { total: 0, items: [] } });
            if (fixtures[pathname]) {
                let html = fixtures[pathname];
                if (pathname === '/cosmo/trade' && url.searchParams.get('mediaCheck') === '1') {
                    html = html.replace(
                        '<p>다른 글</p>',
                        '<p>다른 글</p><img src="/images/media-800x600.png" alt="큰 사진">'
                        + '<img src="/images/media-50x50.png" alt="작은 사진">'
                        + '<img src="/images/media-300x1200.png" alt="세로 사진">'
                    );
                }
                return route.fulfill({ contentType: 'text/html; charset=utf-8', body: html });
            }
            if (mediaPngs[pathname]) {
                return route.fulfill({ contentType: 'image/png', body: mediaPngs[pathname] });
            }
            if (pathname === '/images/sample.jpg') {
                return route.fulfill({ path: path.join(root, 'src/main/resources/static/images/sss-mascot.png') });
            }
            if (/^\/(css|js|fonts|images)\//.test(pathname)) {
                const file = path.join(root, 'src/main/resources/static', pathname);
                if (fs.existsSync(file)) return route.fulfill({ path: file });
            }
            return route.fulfill({ status: 404, body: '' });
        });

        for (const width of [320, 360, 390, 560, 561, 768, 1280]) {
            const stacked = width <= 560;
            await page.setViewportSize({ width, height: 844 });
            await page.goto(base + '/cosmo/trade');
            if (stacked) {
                await page.locator('#market-season-label').evaluate((el) => { el.textContent = 'Divine02'; });
            }
            await assertTextFits(page, '#market-season-label, #market-class-label, .market-side-link');
            await assertFilterChrome(page, '#market-season-dropdown, #market-class-dropdown', stacked);
            const sideRadius = await page.locator('.market-side-filter').evaluate((el) => parseFloat(getComputedStyle(el).borderTopLeftRadius));
            assert.ok(sideRadius >= 20, `구분 칸은 알약 모양을 유지해야 합니다 (${width}px: ${sideRadius})`);
            await page.goto(base + '/cosmo/trade/new');
            if (stacked) {
                await page.locator('#season-label').evaluate((el) => { el.textContent = 'Divine02'; });
            }
            await assertTextFits(page, '#season-label, #class-label, #sort-label');
            await assertFilterChrome(page, '#objektPickerPanel .objekt-filter', stacked);
        }

        // Media remove button must stay inside large, small (50px), tall, and video boxes without changing visitor photo sizes.
        for (const width of [1280, 390]) {
            await page.setViewportSize({ width, height: 900 });
            await page.goto(base + '/cosmo/trade?mediaCheck=1');
            const targetCard = page.locator('.market-feed-card').filter({ hasText: '다른 글' });
            await targetCard.locator('img').evaluateAll((imgs) => Promise.all(imgs.map((img) => img.decode())));
            const visitorSizes = await targetCard.locator('.market-description-media > img').evaluateAll((imgs) =>
                imgs.map((img) => {
                    const rect = img.getBoundingClientRect();
                    return { alt: img.alt, width: Math.round(rect.width), height: Math.round(rect.height) };
                }));
            await page.evaluate(() => window.SiteAdmin.login('fixture'));
            await waitVisible(targetCard.getByRole('button', { name: '영상 삭제' }));
            const adminCheck = await targetCard.locator('.market-description-media').evaluateAll((boxes) => boxes.map((box) => {
                const media = box.querySelector(':scope > img, :scope > video');
                const btn = box.querySelector(':scope > .market-description-remove');
                const mr = media.getBoundingClientRect();
                const br = btn.getBoundingClientRect();
                return {
                    tag: media.tagName,
                    alt: media.getAttribute('alt') || '',
                    width: Math.round(mr.width),
                    height: Math.round(mr.height),
                    btnW: br.width,
                    btnH: br.height,
                    inside: br.left >= mr.left - 0.5 && br.right <= mr.right + 0.5
                        && br.top >= mr.top - 0.5 && br.bottom <= mr.bottom + 0.5
                };
            }));
            assert.equal(adminCheck.length, 4);
            for (const item of adminCheck) {
                assert.equal(item.inside, true, `${width}px ${item.tag} ${item.alt}: remove button must stay inside media`);
                assert.ok(item.btnW >= 44 && item.btnH >= 44);
            }
            const adminImgSizes = adminCheck.filter((item) => item.tag === 'IMG')
                .map(({ alt, width: w, height: h }) => ({ alt, width: w, height: h }));
            assert.deepEqual(adminImgSizes, visitorSizes);
            if (width === 1280) {
                assert.deepEqual(visitorSizes, [
                    { alt: '큰 사진', width: 448, height: 336 },
                    { alt: '작은 사진', width: 50, height: 50 },
                    { alt: '세로 사진', width: 88, height: 352 }
                ]);
            }
            await page.evaluate(() => window.SiteAdmin.logout());
            await waitHidden(targetCard.getByRole('button', { name: '영상 삭제', includeHidden: true }));
        }

        await page.setViewportSize({ width: 390, height: 844 });
        await page.goto(base + '/cosmo/trade');
        const cards = page.locator('.market-feed-card');
        const own = cards.filter({ hasText: '내 설명' });
        const older = cards.filter({ hasText: '다른 글' });
        await waitVisible(own.getByRole('link', { name: '수정', exact: true }));
        await waitHidden(older.getByRole('link', { name: '수정', exact: true, includeHidden: true }));
        await waitHidden(own.getByRole('button', { name: '사진 삭제', includeHidden: true }));
        assert.equal(await older.locator('video').evaluate((element) => element.controls && !element.autoplay && element.volume === 0.2), true);

        await own.getByRole('button', { name: '삭제', exact: true }).click();
        const confirm = page.locator('.site-feedback-dialog');
        await waitVisible(confirm);
        await confirm.locator('button[value="cancel"]').click();
        await waitHidden(confirm);
        assert.equal(deletedPost, false);

        await page.evaluate(() => window.SiteAdmin.login('fixture'));
        await waitVisible(older.getByRole('link', { name: '수정', exact: true }));
        await waitVisible(older.getByRole('button', { name: '영상 삭제' }));
        const mediaTouchSize = await own.getByRole('button', { name: '사진 삭제' }).boundingBox();
        assert.ok(mediaTouchSize.width >= 44 && mediaTouchSize.height >= 44);
        if (process.env.ARTICLE_PREVIEW_DIR) {
            await page.screenshot({ path: path.join(process.env.ARTICLE_PREVIEW_DIR, 'mobile-admin-board.png'), fullPage: true });
        }
        await own.getByRole('button', { name: '사진 삭제' }).click();
        await waitVisible(confirm);
        await confirm.locator('button[value="accept"]').click();
        await waitHidden(own.locator('img[src="/images/sample.jpg"]'));
        assert.equal(deletedMedia, true);
        assert.equal(await older.locator('video').count(), 1);

        // Soft tab switch to /cosmo/sell keeps admin media-delete and delete confirm working without reload.
        await page.evaluate(() => { window.__softNavMarker = true; });
        await page.locator('.market-tabs a[href^="/cosmo/sell"]').click();
        await page.waitForURL((url) => url.pathname === '/cosmo/sell');
        assert.equal(await page.evaluate(() => window.__softNavMarker), true);
        const softOwn = page.locator('.market-feed-card').filter({ hasText: '내 설명' });
        await waitVisible(softOwn.getByRole('button', { name: '사진 삭제' }));
        deletedMedia = false;
        await softOwn.getByRole('button', { name: '사진 삭제' }).click();
        await waitVisible(confirm);
        await confirm.locator('button[value="accept"]').click();
        await waitHidden(softOwn.locator('img[src="/images/sample.jpg"]'));
        assert.equal(deletedMedia, true);

        await page.evaluate(() => window.SiteAdmin.logout());
        await waitHidden(page.locator('.market-feed-card').filter({ hasText: '다른 글' }).getByRole('link', { name: '수정', exact: true, includeHidden: true }));
        await softOwn.getByRole('button', { name: '삭제', exact: true }).click();
        await waitVisible(confirm);
        await Promise.all([
            page.waitForResponse((response) => response.url() === base + '/cosmo/sell/5/delete' && response.status() === 303),
            confirm.locator('button[value="accept"]').click()
        ]);
        assert.equal(deletedPost, true);

        await page.goto(base + '/cosmo/trade/new');
        const panel = page.locator('[data-article-video-upload]');
        const photoPanel = page.locator('[data-article-photo-upload]');
        const editor = page.locator('#content');
        await waitHidden(panel);
        await editor.focus();
        await editor.evaluate((element) => {
            const data = new DataTransfer();
            data.setData('text/html', '<p>붙인 글<a href="https://example.com/">링크</a></p><img src="https://example.com/photo.jpg"><video src="https://example.com/clip.mp4"></video>');
            element.dispatchEvent(new ClipboardEvent('paste', { bubbles: true, cancelable: true, clipboardData: data }));
        });
        assert.match(await editor.innerText(), /붙인 글링크/);
        assert.equal(await editor.locator('img,video').count(), 0);
        assert.match(await page.locator('#formInlineError').innerText(), /다른 사이트의 사진/);

        // Internal drag stays unhandled so native move does not duplicate text; external HTML drop inserts at drop point.
        const dragCheck = await editor.evaluate((element) => {
            element.innerHTML = '앞글자 뒷글자';
            const internalData = new DataTransfer();
            internalData.setData('text/html', '<span>앞글자</span>');
            element.dispatchEvent(new DragEvent('dragstart', { bubbles: true, cancelable: true, dataTransfer: internalData }));
            const internalDrop = new DragEvent('drop', { bubbles: true, cancelable: true, dataTransfer: internalData });
            element.dispatchEvent(internalDrop);
            const rect = element.getBoundingClientRect();
            const externalData = new DataTransfer();
            externalData.setData('text/html', '<b>외부</b><img src="https://example.com/blocked.jpg">');
            const externalDrop = new DragEvent('drop', {
                bubbles: true, cancelable: true, dataTransfer: externalData,
                clientX: rect.left + 8, clientY: rect.top + 8
            });
            element.dispatchEvent(externalDrop);
            return {
                internalPrevented: internalDrop.defaultPrevented,
                externalPrevented: externalDrop.defaultPrevented,
                text: element.innerText,
                mediaCount: element.querySelectorAll('img,video').length
            };
        });
        assert.equal(dragCheck.internalPrevented, false);
        assert.equal(dragCheck.externalPrevented, true);
        assert.match(dragCheck.text, /외부/);
        assert.equal(dragCheck.mediaCount, 0);

        await page.evaluate(() => window.SiteAdmin.login('fixture'));
        await waitVisible(panel);
        const upload = { name: 'clip.mp4', mimeType: 'video/mp4', buffer: Buffer.alloc(256 * 1024) };
        const photoUpload = {
            name: 'sample.png',
            mimeType: 'image/png',
            buffer: fs.readFileSync(path.join(root, 'src/main/resources/static/images/sss-mascot.png'))
        };
        const submit = page.locator('#articleForm button[type=submit]');
        await panel.locator('input').setInputFiles(upload);
        await waitVisible(panel.locator('progress'));
        assert.equal(await submit.isDisabled(), true);
        await waitHidden(panel.locator('progress'));
        assert.match(await panel.getByRole('status').innerText(), /형식을 확인/);

        // Concurrent photo + video upload keeps submit disabled until both complete.
        await Promise.all([
            photoPanel.locator('input').setInputFiles(photoUpload),
            panel.locator('input').setInputFiles(upload)
        ]);
        assert.equal(await submit.isDisabled(), true);
        await waitVisible(panel.locator('[data-video-preview] video'));
        await waitVisible(photoPanel.locator('#previewArea img'));
        assert.equal(await editor.locator('video').count(), 1);
        assert.equal(await editor.locator('img').count(), 1);
        assert.equal(await submit.isDisabled(), false);
        if (process.env.ARTICLE_PREVIEW_DIR) {
            await page.screenshot({ path: path.join(process.env.ARTICLE_PREVIEW_DIR, 'mobile-admin-compose.png'), fullPage: true });
        }
        await panel.getByRole('button', { name: '영상 삭제' }).click();
        await waitHidden(editor.locator('video'));
        await page.evaluate(() => window.SiteAdmin.logout());
        await waitHidden(panel);
        assert.deepEqual(errors, []);
        console.log('Server-rendered article admin browser checks passed');
    } finally {
        await browser.close();
    }
})().catch((error) => { console.error(error); process.exitCode = 1; });

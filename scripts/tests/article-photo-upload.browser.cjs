const assert = require('node:assert/strict');
const fs = require('node:fs');
const http = require('node:http');
const path = require('node:path');
const { chromium } = require('playwright');

const resources = path.resolve(__dirname, '../../src/main/resources');
const read = (file) => fs.readFileSync(path.join(resources, file), 'utf8');
const photoUrl = (number) => '/uploads/images/article-public/2026-12-28/' + String(number).padStart(32, '0') + '.jpg';
const existing = photoUrl(81);
const legacyImage = '/uploads/images/trade/legacy-existing.jpg';
let posted = [];
let image;
let displayImage;
let panoramaImage;

function fixture(edit, enabled) {
    const template = read('templates/article/article_' + (edit ? 'edit' : 'new') + '.mustache');
    const partial = enabled ? read('templates/article/photo_upload.mustache').replace(/{{#photoAdminOnly}}.*?{{\/photoAdminOnly}}/, '') : '';
    assert.ok(template.indexOf('설명') < template.indexOf('{{>article/photo_upload}}'));
    assert.ok(template.indexOf('{{>article/photo_upload}}') < template.indexOf('article-compose-actions'));
    assert.ok(template.includes('{{#asset}}/js/article-photo-upload.js{{/asset}}'));
    const script = template.match(/<script>\s+function showFormError[\s\S]+?<\/script>/)[0];
    const main = template.slice(template.indexOf('<main'), template.indexOf('</main>') + 7)
        .replace(/{{\^isMarketBoard}}[\s\S]*?{{\/isMarketBoard}}/g, '')
        .replace('{{>article/photo_upload}}', partial)
        .replace('{{{article.content}}}', '<p>기존 설명</p><img src="' + existing + '"><img src="' + legacyImage + '">')
        .replace(/{{#errorMessage}}[\s\S]*?{{\/errorMessage}}/g, '')
        .replaceAll('{{categoryName}}', edit ? '거래' : '교환')
        .replaceAll('{{category}}', edit ? 'sell' : 'trade')
        .replaceAll('{{boardBase}}', edit ? '/cosmo/sell' : '/cosmo/trade')
        .replace(/{{#is(Sell|Trade)}}([\s\S]*?){{\/is\1}}/g, (_, board, content) =>
            board === (edit ? 'Sell' : 'Trade') ? content : '')
        .replace(/{{[^{}]+}}/g, '');
    return '<!doctype html><html lang="ko"><head><meta charset="utf-8">'
        + '<meta name="viewport" content="width=device-width,initial-scale=1">'
        + '<link rel="stylesheet" href="/css/site.css"><link rel="stylesheet" href="/css/article-page.css">'
        + '</head><body class="article-page">' + main
        + '<script src="/js/site-ui.js"></script><script src="/js/article-content.js"></script>'
        + (enabled ? '<script defer src="/js/article-photo-upload.js"></script>' : '')
        + script.replace(/{{#files}}[\s\S]*?{{\/files}}/, '') + '</body></html>';
}

function listFixture() {
    return '<!doctype html><html lang="ko"><head><meta charset="utf-8">'
        + '<meta name="viewport" content="width=device-width,initial-scale=1">'
        + '<link rel="stylesheet" href="/css/site.css"><link rel="stylesheet" href="/css/article-page.css">'
        + '</head><body class="site-page article-page bg-surface text-on-surface min-h-screen flex flex-col">'
        + '<main class="flex-1 flex items-start justify-center px-4 sm:px-6 py-6 z-10 relative">'
        + '<div class="w-full max-w-4xl relative">'
        + '<div class="article-board-shell relative bg-surface-container/95 border border-outline-variant/50 rounded-3xl p-6 sm:p-10">'
        + '<div class="market-feed" aria-label="교환 피드">'
        + '<article class="market-feed-card" aria-label="교환">'
        + '<div class="market-feed-card-head"><div class="market-feed-card-meta">'
        + '<span class="market-feed-badge is-wtt">WTT</span><span class="market-feed-author">익명</span>'
        + '</div></div>'
        + '<div class="market-feed-desc detail-content"><p>사진 포함 글</p><img src="' + existing + '" alt="첨부 사진"></div>'
        + '</article></div></div></div></main></body></html>';
}

function waitForServer(server) {
    return new Promise((resolve, reject) => {
        server.once('error', reject);
        server.listen(0, '127.0.0.1', resolve);
    });
}

async function serve(req, res) {
    const pathname = new URL(req.url, 'http://localhost').pathname;
    if (req.method === 'POST' && /^\/api\/cosmo\/(trade|sell)\/files$/.test(pathname)) {
        const chunks = [];
        for await (const chunk of req) chunks.push(chunk);
        const data = await new Response(Buffer.concat(chunks), { headers: req.headers }).formData();
        const part = data.get('file');
        assert.equal(req.headers['x-xsrf-token'], 'browser-test-token');
        assert.equal(part.name, 'photo.jpg');
        assert.equal(part.type, 'image/jpeg');
        const jpeg = Buffer.from(await part.arrayBuffer());
        assert.deepEqual([...jpeg.subarray(0, 2)], [255, 216]);
        assert.equal([...data.keys()].length, 1);
        posted.push({ pathname, jpeg });
        const current = posted.length;
        await new Promise((resolve) => setTimeout(resolve, 250));
        if (current === 2 || current === 4) {
            res.writeHead(415, { 'Content-Type': 'text/plain; charset=utf-8' }).end('읽을 수 있는 사진을 선택해 주세요.');
        } else {
            res.writeHead(200, { 'Content-Type': 'application/json' }).end(JSON.stringify({ url: photoUrl(current) }));
        }
    } else if (/^\/(js|css)\/[a-z.-]+$/.test(pathname)) {
        res.writeHead(200, { 'Content-Type': pathname.endsWith('.js') ? 'text/javascript' : 'text/css' })
            .end(read('static' + pathname));
    } else if (pathname.startsWith('/uploads/')) {
        res.writeHead(200, { 'Content-Type': 'image/png' }).end(pathname === photoUrl(3) ? panoramaImage : displayImage);
    } else if (['/new', '/edit', '/disabled'].includes(pathname)) {
        res.writeHead(200, {
            'Content-Type': 'text/html; charset=utf-8',
            'Set-Cookie': 'XSRF-TOKEN=browser-test-token; Path=/'
        }).end(fixture(pathname !== '/new', pathname !== '/disabled'));
    } else if (pathname === '/list') {
        res.writeHead(200, { 'Content-Type': 'text/html; charset=utf-8' }).end(listFixture());
    } else {
        res.writeHead(404).end();
    }
}

async function checkNoOverflow(page) {
    assert.ok(await page.evaluate(() => document.documentElement.scrollWidth <= window.innerWidth));
}

async function screenshot(page, filename) {
    if (process.env.ARTICLE_PHOTO_SCREENSHOTS) {
        fs.mkdirSync(process.env.ARTICLE_PHOTO_SCREENSHOTS, { recursive: true });
        await page.screenshot({ path: path.join(process.env.ARTICLE_PHOTO_SCREENSHOTS, filename), fullPage: true });
    }
}

async function verify(page, origin, width, edit) {
    posted = [];
    await page.setViewportSize({ width, height: 900 });
    await page.goto(origin + (edit ? '/edit' : '/new'));
    const chooser = page.locator('#fileInput');
    const submit = page.locator('button[type="submit"]');
    await chooser.focus();
    assert.equal(await page.locator('#articlePhotoChoose').evaluate((el) => getComputedStyle(el).outlineStyle), 'solid');
    if (edit) {
        assert.equal(await page.locator('#previewArea img').count(), 1);
        assert.equal(await page.locator('#previewArea img').getAttribute('src'), existing);
        assert.equal(await page.locator('#content img[src="' + legacyImage + '"]').count(), 1);
        assert.equal(await page.evaluate(() => window.beforeSubmit(document.querySelector('form'))), false);
        assert.equal(await page.locator('#formInlineError').textContent(), '게시글을 수정해주세요.');
    }
    const first = { name: 'first.png', mimeType: 'image/png', buffer: image };
    const xssInvalid = { name: '<img src=x onerror=window.__xss=1>.html', mimeType: 'text/html', buffer: Buffer.from('<html></html>') };
    const second = { name: 'second.png', mimeType: 'image/png', buffer: image };
    const third = { name: 'third.png', mimeType: 'image/png', buffer: panoramaImage };
    const uploaded = page.waitForResponse((response) => response.url().endsWith('/files'));
    await chooser.setInputFiles([first, xssInvalid, second, third]);
    assert.equal(await submit.isDisabled(), true);
    await uploaded;
    await page.waitForFunction(() => !document.querySelector('button[type="submit"]').disabled);
    assert.equal(posted.length, 3);
    assert.deepEqual(posted.map((request) => request.pathname),
        Array(3).fill('/api/cosmo/' + (edit ? 'sell' : 'trade') + '/files'));
    const dimensions = await page.evaluate(async (bytes) => {
        const bitmap = await createImageBitmap(new Blob([new Uint8Array(bytes)], { type: 'image/jpeg' }));
        const canvas = document.createElement('canvas');
        const context = canvas.getContext('2d');
        context.drawImage(bitmap, 0, 0);
        return [bitmap.width, ...context.getImageData(0, 0, 1, 1).data];
    }, [...posted[0].jpeg]);
    assert.deepEqual(dimensions, [2048, 255, 255, 255, 255]);
    assert.equal(await page.locator('[data-photo-status]').textContent(),
        '<img src=x onerror=window.__xss=1>.html: 브라우저에서 이 사진을 열 수 없습니다.\nsecond.png: 읽을 수 있는 사진을 선택해 주세요.');
    assert.equal(await page.locator('[data-photo-status]').evaluate((el) => el.children.length), 0);
    assert.equal(await page.evaluate(() => window.__xss), undefined);
    assert.equal(await page.locator('#previewArea img').count(), edit ? 3 : 2);
    await page.locator('#content img, #previewArea img').evaluateAll((images) => Promise.all(images.map((img) => img.decode())));
    if (width === 1280) {
        const panorama = page.locator('#content img[src="' + photoUrl(3) + '"]');
        assert.ok(await panorama.evaluate((img) => {
            const remove = img.closest('.content-media').querySelector('[data-photo-remove]');
            return remove.getBoundingClientRect().right <= img.getBoundingClientRect().right;
        }), 'The panorama remove button must stay within the right edge of the photo');
    }
    await checkNoOverflow(page);
    await screenshot(page, (edit ? 'edit-' : 'new-') + width + '.png');

    // Single-file failure should show server message cleanly without HTTP prefix or filename prefix.
    await chooser.setInputFiles([{ name: 'single.png', mimeType: 'image/png', buffer: image }]);
    await page.waitForFunction(() => !document.querySelector('button[type="submit"]').disabled);
    assert.equal(await page.locator('[data-photo-status]').textContent(), '읽을 수 있는 사진을 선택해 주세요.');

    await page.locator('#previewArea .preview-item').filter({ has: page.locator('img[src="' + photoUrl(1) + '"]') })
        .getByRole('button', { name: '사진 삭제' }).press('Enter');
    assert.equal(await page.locator('img[src="' + photoUrl(1) + '"]').count(), 0);
    assert.equal(await page.evaluate(() => window.beforeSubmit(document.querySelector('form'))), true);
    const submitted = await page.locator('#hiddenContent').inputValue();
    assert.ok(submitted.includes(photoUrl(3)));
    assert.ok(!submitted.includes(photoUrl(1)));
    if (edit) {
        assert.ok(submitted.includes(existing));
        assert.ok(submitted.includes(legacyImage));
    }
}

async function verifyPasteAndDrop(page, origin) {
    await page.setViewportSize({ width: 1280, height: 900 });
    await page.goto(origin + '/new');
    const editor = page.locator('#content');
    const pngBytes = [...image];

    // Paste with both text/plain and image file (e.g. Excel/Word/HWP) must prefer text and not upload the image.
    posted = [];
    await editor.focus();
    const richPastePrevented = await editor.evaluate((element, bytes) => {
        const data = new DataTransfer();
        data.setData('text/plain', '셀1\t셀2');
        data.setData('text/html', '<table><tr><td>셀1</td><td>셀2</td></tr></table>');
        data.items.add(new File([new Uint8Array(bytes)], 'excel.png', { type: 'image/png' }));
        const event = new ClipboardEvent('paste', { bubbles: true, cancelable: true, clipboardData: data });
        element.dispatchEvent(event);
        return event.defaultPrevented;
    }, pngBytes);
    assert.equal(richPastePrevented, true);
    await page.waitForTimeout(100);
    assert.equal(posted.length, 0);
    assert.match(await editor.innerText(), /셀1\s*셀2/);
    assert.equal(await editor.locator('img').count(), 0);

    // Paste with text/plain only + image file (no text/html) must leave native text paste unblocked and not upload.
    const plainPastePrevented = await editor.evaluate((element, bytes) => {
        const data = new DataTransfer();
        data.setData('text/plain', '워드 본문');
        data.items.add(new File([new Uint8Array(bytes)], 'word.png', { type: 'image/png' }));
        const event = new ClipboardEvent('paste', { bubbles: true, cancelable: true, clipboardData: data });
        element.dispatchEvent(event);
        return event.defaultPrevented;
    }, pngBytes);
    assert.equal(plainPastePrevented, false);
    await page.waitForTimeout(100);
    assert.equal(posted.length, 0);
    assert.equal(await editor.locator('img').count(), 0);

    // Paste with image file and no text/plain content must upload the photo.
    posted = [];
    const pasteUpload = page.waitForResponse((response) => response.url().endsWith('/files'));
    const imagePastePrevented = await editor.evaluate((element, bytes) => {
        const data = new DataTransfer();
        data.setData('text/plain', '   ');
        data.items.add(new File([new Uint8Array(bytes)], 'clip.png', { type: 'image/png' }));
        const event = new ClipboardEvent('paste', { bubbles: true, cancelable: true, clipboardData: data });
        element.dispatchEvent(event);
        return event.defaultPrevented;
    }, pngBytes);
    assert.equal(imagePastePrevented, true);
    await pasteUpload;
    await page.waitForFunction(() => !document.querySelector('button[type="submit"]').disabled);
    assert.equal(posted.length, 1);
    assert.equal(await editor.locator('img').count(), 1);

    // Dropping an image file must still upload even when text/plain is also present.
    posted = [];
    const dropUpload = page.waitForResponse((response) => response.url().endsWith('/files'));
    const dropPrevented = await editor.evaluate((element, bytes) => {
        const data = new DataTransfer();
        data.setData('text/plain', 'dropped.png');
        data.items.add(new File([new Uint8Array(bytes)], 'dropped.png', { type: 'image/png' }));
        const event = new DragEvent('drop', { bubbles: true, cancelable: true, dataTransfer: data });
        element.dispatchEvent(event);
        return event.defaultPrevented;
    }, pngBytes);
    assert.equal(dropPrevented, true);
    await dropUpload;
    await page.waitForFunction(() => !document.querySelector('button[type="submit"]').disabled);
    assert.equal(posted.length, 1);
    assert.equal(await editor.locator('img').count(), 2);
}

async function verifyList(page, origin, width) {
    await page.setViewportSize({ width, height: 900 });
    await page.goto(origin + '/list');
    const img = page.locator('.market-feed-desc.detail-content img');
    await img.evaluate((el) => el.decode());
    const layout = await page.evaluate(() => {
        const card = document.querySelector('.market-feed-card').getBoundingClientRect();
        const photo = document.querySelector('.market-feed-desc.detail-content img');
        const rect = photo.getBoundingClientRect();
        return {
            naturalWidth: photo.naturalWidth,
            width: rect.width,
            height: rect.height,
            fitsCard: rect.right <= card.right + 1,
            noViewportOverflow: document.documentElement.scrollWidth <= window.innerWidth
        };
    });
    assert.equal(layout.naturalWidth, 2048);
    assert.ok(layout.width > 0 && layout.height > 0);
    assert.equal(layout.fitsCard, true);
    assert.equal(layout.noViewportOverflow, true);
    await screenshot(page, 'list-' + width + '.png');
}

(async () => {
    const server = http.createServer((req, res) => serve(req, res).catch((error) => {
        console.error(error);
        if (!res.headersSent) res.writeHead(500);
        res.end();
    }));
    await waitForServer(server);
    let browser;
    try {
        browser = await chromium.launch({ executablePath: process.env.CHROMIUM_PATH });
        const page = await browser.newPage();
        const dataUrl = await page.evaluate(() => {
            const canvas = document.createElement('canvas');
            canvas.width = 2400;
            canvas.height = 16;
            return canvas.toDataURL();
        });
        image = Buffer.from(dataUrl.split(',')[1], 'base64');
        const panoramaUrl = await page.evaluate(() => {
            const canvas = document.createElement('canvas');
            canvas.width = 1500;
            canvas.height = 100;
            return canvas.toDataURL();
        });
        panoramaImage = Buffer.from(panoramaUrl.split(',')[1], 'base64');
        const displayUrl = await page.evaluate(() => {
            const canvas = document.createElement('canvas');
            canvas.width = 2048;
            canvas.height = 1200;
            const context = canvas.getContext('2d');
            context.fillStyle = '#d8e4ef';
            context.fillRect(0, 0, 2048, 1200);
            context.fillStyle = '#49756d';
            context.beginPath();
            context.moveTo(0, 1040);
            context.lineTo(760, 400);
            context.lineTo(1300, 780);
            context.lineTo(1640, 560);
            context.lineTo(2048, 860);
            context.lineTo(2048, 1200);
            context.lineTo(0, 1200);
            context.fill();
            context.fillStyle = '#ffdf88';
            context.beginPath();
            context.arc(1420, 260, 120, 0, Math.PI * 2);
            context.fill();
            return canvas.toDataURL();
        });
        displayImage = Buffer.from(displayUrl.split(',')[1], 'base64');
        const origin = 'http://127.0.0.1:' + server.address().port;
        for (const width of [390, 1280]) {
            await verify(page, origin, width, false);
            await verify(page, origin, width, true);
            await verifyList(page, origin, width);
        }
        await verifyPasteAndDrop(page, origin);
        await page.setViewportSize({ width: 390, height: 900 });
        await page.goto(origin + '/disabled');
        assert.equal(await page.locator('#fileInput').count(), 0);
        assert.equal(await page.locator('#content img[src="' + existing + '"]').count(), 1);
        assert.equal(await page.locator('#content img[src="' + legacyImage + '"]').count(), 1);
        await page.locator('#content img').evaluateAll((images) => Promise.all(images.map((img) => img.decode())));
        await checkNoOverflow(page);
        console.log('Article photo upload browser checks passed');
    } finally {
        if (browser) await browser.close();
        server.close();
    }
})().catch((error) => {
    console.error(error);
    process.exitCode = 1;
});

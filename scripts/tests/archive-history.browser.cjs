const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const { chromium } = require('playwright');

const script = fs.readFileSync(path.join(__dirname, '../../src/main/resources/static/js/archive-browse.js'), 'utf8');

(async () => {
  const browser = await chromium.launch({ headless: true, executablePath: process.env.CHROMIUM_PATH || '/usr/bin/chromium', args: ['--no-sandbox'] });
  try {
    const page = await browser.newPage();
    await page.route('**/media/archive**', route => {
      const url = new URL(route.request().url());
      const query = url.searchParams.get('q') || '';
      const offset = url.searchParams.has('page') ? 20 : 0;
      return route.fulfill({ contentType: 'text/html; charset=utf-8', body: `<!doctype html><html><body>
        <main class="archive-page"><form id="archiveFilterForm" action="/media/archive"><input class="ar-search" name="q" value="${query}"></form>
        <section id="archiveGrid" data-number-offset="${offset}"><article class="ar-card" data-id="1"><span data-archive-number></span><span>${query || '전체'}</span></article></section>
        <nav class="ar-pager"></nav></main><script>${script}</script></body></html>` });
    });
    await page.goto('https://archive-history.test/media/archive?page=3');
    assert.equal(await page.locator('[data-archive-number]').textContent(), '21');
    await page.locator('.ar-search').fill('첫검색');
    await page.waitForURL('**/media/archive?q=*');
    assert.equal(await page.locator('[data-archive-number]').textContent(), '1');
    await page.locator('.ar-search').fill('두번째');
    await page.waitForURL('**/media/archive?q=%EB%91%90%EB%B2%88%EC%A7%B8');
    await page.goBack();
    await page.waitForLoadState('load');
    await page.waitForFunction(() => document.querySelector('.ar-search').value === '첫검색');
    assert.equal(await page.locator('#archiveGrid').innerText(), '1첫검색');

    let failFragment = false;
    await page.route('https://archive-history.test/media/archive**', route => {
      const url = new URL(route.request().url());
      const { searchParams: params, pathname } = url;
      const kind = params.get('type') || 'image';
      const query = params.get('q') || '';
      const folder = params.get('folder') || '';
      const source = params.get('source') || '';
      const href = type => {
        const next = new URLSearchParams(params);
        next.set('type', type);
        return pathname + '?' + next.toString().replaceAll('&', '&amp;');
      };
      const tabs = `<nav class="ar-type-tabs">
        <a data-archive-type="image" href="${href('image')}" ${kind === 'image' ? 'aria-current="page"' : ''}>사진</a>
        <a data-archive-type="video" href="${href('video')}" ${kind === 'video' ? 'aria-current="page"' : ''}>영상</a>
      </nav>`;
      const grid = `<section id="archiveGrid" aria-label="${kind}"><article class="ar-card" data-id="1">${kind} ${query}</article></section>`;
      if (route.request().headers()['x-archive-filter']) {
        if (failFragment) return route.fulfill({ status: 500, body: '' });
        return route.fulfill({ contentType: 'text/html; charset=utf-8', body: `
          <div id="archiveFilterResponse" data-kind="${kind}" data-date-label="날짜" data-home-path="${pathname}" data-source="${source}">
            ${tabs}${grid}
          </div>` });
      }
      return route.fulfill({ contentType: 'text/html; charset=utf-8', body: `
        <!doctype html><html><body><main class="archive-page" data-archive-kind="${kind}">
          <form id="archiveFilterForm" action="${pathname}">
            <input name="type" value="${kind}"><input name="folder" value="${folder}">
            <input name="source" value="${source}"><input name="q" value="${query}">
            <input name="from" type="date" value="${params.get('from') || ''}">
          </form>
          <div id="archiveMemberPanel">멤버 필터</div>
          <button data-archive-add>${kind === 'image' ? '사진 추가' : '영상 추가'}</button>
          ${tabs}${grid}<div style="height:1500px"></div>
        </main><script>${script}</script></body></html>` });
    });

    for (const [pathname, folder] of [['/media/archive/all', ''], ['/media/archive', 's']]) {
      const params = new URLSearchParams({ type: 'image', q: '연습', from: '2026-12-01', source: 'cosmo_room' });
      if (folder) params.set('folder', folder);
      await page.goto('https://archive-history.test' + pathname + '?' + params);
      const entryCount = await page.evaluate(() => {
        window.archiveDocumentMarker = 'same';
        window.scrollTo(0, 250);
        return history.length;
      });
      await page.locator('[data-archive-type=video]').evaluate(tab => tab.click());
      await page.waitForFunction(() => document.querySelector('main').dataset.archiveKind === 'video');
      const videoUrl = new URL(page.url());
      assert.equal(videoUrl.pathname, pathname);
      assert.equal(videoUrl.searchParams.get('type'), 'video');
      for (const [key, value] of params) {
        if (key !== 'type') assert.equal(videoUrl.searchParams.get(key), value);
      }
      assert.equal(await page.locator('#archiveGrid').innerText(), 'video 연습');
      assert.equal(await page.locator('#archiveMemberPanel').isVisible(), true);
      assert.equal(await page.locator('[data-archive-add]').innerText(), '영상 추가');
      assert.deepEqual(await page.evaluate(() => [window.archiveDocumentMarker, window.scrollY, history.length]),
        ['same', 250, entryCount + 1]);
      await page.goBack();
      await page.waitForFunction(() => document.querySelector('main').dataset.archiveKind === 'image');
      await page.goForward();
      await page.waitForFunction(() => document.querySelector('main').dataset.archiveKind === 'video');
      assert.equal(await page.evaluate(() => window.archiveDocumentMarker), 'same');
      await page.reload();
      assert.equal(await page.locator('main').getAttribute('data-archive-kind'), 'video');
      assert.equal(await page.locator('[name=q]').inputValue(), '연습');
      assert.equal(await page.locator('[name=folder]').inputValue(), folder);
    }

    failFragment = true;
    await page.evaluate(() => { window.archiveDocumentMarker = 'before-fallback'; });
    await page.locator('[data-archive-type=image]').click();
    await page.waitForFunction(() => document.querySelector('main').dataset.archiveKind === 'image');
    assert.equal(await page.evaluate(() => window.archiveDocumentMarker), undefined);
    console.log('archive history and numbering passed');
  } finally {
    await browser.close();
  }
})().catch(error => { console.error(error); process.exitCode = 1; });

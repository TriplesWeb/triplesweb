const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const { chromium } = require('playwright');

const script = fs.readFileSync(path.join(__dirname, '../../src/main/resources/static/js/archive-browse.js'), 'utf8');
const bulkScript = fs.readFileSync(path.join(__dirname, '../../src/main/resources/static/js/archive-bulk-source.js'), 'utf8');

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
    let holdFragment = null;
    await page.route('https://archive-history.test/media/archive**', async route => {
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
      const sourceHref = nextSource => {
        const next = new URLSearchParams(params);
        if (nextSource) next.set('source', nextSource);
        else next.delete('source');
        next.delete('page');
        return pathname + '?' + next.toString().replaceAll('&', '&amp;');
      };
      const tabs = `<nav class="ar-type-tabs">
        <a data-archive-type="image" href="${href('image')}" ${kind === 'image' ? 'aria-current="page"' : ''}>사진</a>
        <a data-archive-type="video" href="${href('video')}" ${kind === 'video' ? 'aria-current="page"' : ''}>영상</a>
      </nav>`;
      const sourceTabs = `<nav class="ar-source-tabs" data-source-tabs-admin="false">
        <a href="${sourceHref('')}" ${source === '' ? 'aria-current="page"' : ''}>전체</a>
        <a href="${sourceHref('cosmo_room')}" ${source === 'cosmo_room' ? 'aria-current="page"' : ''}>코스모</a>
        <a href="${sourceHref('official_sns')}" ${source === 'official_sns' ? 'aria-current="page"' : ''}>공식 SNS</a>
      </nav>`;
      const cardId = source === 'official_sns' ? '2' : '1';
      const grid = `<section id="archiveGrid" aria-label="${kind}"><article class="ar-card" data-id="${cardId}">${kind} ${source || 'all'} ${query}</article></section>`;
      const sort = params.get('sort') || 'newest';
      const members = params.getAll('members');
      if (route.request().headers()['x-archive-filter']) {
        if (holdFragment && holdFragment.match(params)) {
          holdFragment.started();
          await holdFragment.release;
          try {
            return await route.fulfill({ contentType: 'text/html; charset=utf-8', body: `
              <div id="archiveFilterResponse" data-kind="${kind}" data-date-label="날짜" data-home-path="${pathname}" data-source="${source}">
                ${tabs}${sourceTabs}<select id="archiveSort"><option value="${sort}" selected></option></select>${grid}
              </div>` });
          } catch {
            return;
          }
        }
        if (failFragment) return route.fulfill({ status: 500, body: '' });
        return route.fulfill({ contentType: 'text/html; charset=utf-8', body: `
          <div id="archiveFilterResponse" data-kind="${kind}" data-date-label="날짜" data-home-path="${pathname}" data-source="${source}">
            ${tabs}${sourceTabs}<select id="archiveSort"><option value="${sort}" selected></option></select>${grid}
          </div>` });
      }
      const memberInputs = members.map(m => `<input type="hidden" name="members" value="${m}">`).join('');
      return route.fulfill({ contentType: 'text/html; charset=utf-8', body: `
        <!doctype html><html><body class="${params.get('admin') === '1' ? 'site-admin-enabled' : ''}">
        <main class="archive-page" data-archive-kind="${kind}">
          <form id="archiveFilterForm" action="${pathname}">
            <input name="type" value="${kind}"><input name="folder" value="${folder}">
            <input name="source" value="${source}"><input name="q" value="${query}">
            <input name="from" type="date" value="${params.get('from') || ''}">
            ${memberInputs}
            <select id="archiveSort" name="sort">
              <option value="newest" ${sort === 'newest' ? 'selected' : ''}>최신순</option>
              <option value="oldest" ${sort === 'oldest' ? 'selected' : ''}>오래된 순</option>
            </select>
          </form>
          <div id="archiveMemberPanel">멤버 필터</div>
          <button data-archive-add>${kind === 'image' ? '사진 추가' : '영상 추가'}</button>
          <button id="archiveSourceBulkBtn" type="button" aria-pressed="false">출처 바꾸기</button>
          <div id="archiveSourceBulkBar" hidden>
            <span id="archiveSourceBulkCount">0개 선택</span>
            <select id="archiveSourceBulkSelect"><option value="">선택</option><option value="official_sns">공식 SNS</option></select>
            <button id="archiveSourceBulkApply" type="button" disabled>적용</button>
            <button id="archiveSourceBulkCancel" type="button">취소</button>
          </div>
          ${tabs}${sourceTabs}${grid}<div style="height:1500px"></div>
        </main><script>${script}</script>${params.get('admin') === '1' ? `<script>${bulkScript}</script>` : ''}</body></html>` });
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
      assert.equal(await page.locator('#archiveGrid').innerText(), 'video cosmo_room 연습');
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

    // Source tab live switching: preserves folder, member, query, date, sort, type; resets page; supports back/forward/reload
    for (const [label, viewport, isAdmin] of [
      ['desktop-guest', { width: 1280, height: 900 }, false],
      ['desktop-admin', { width: 1280, height: 900 }, true],
      ['mobile-guest', { width: 390, height: 844 }, false]
    ]) {
      await page.setViewportSize(viewport);
      const params = new URLSearchParams({
        type: 'video', folder: 's', members: '윤서연', q: '연습', from: '2026-12-01', sort: 'oldest', page: '2'
      });
      if (isAdmin) params.set('admin', '1');
      await page.goto('https://archive-history.test/media/archive?' + params);
      if (isAdmin) {
        await page.locator('#archiveSourceBulkBtn').click();
        await page.locator('#archiveGrid .ar-card[data-id="1"]').click();
        assert.equal(await page.locator('#archiveSourceBulkCount').textContent(), '1개 선택');
      }
      const startEntries = await page.evaluate(() => {
        window.archiveDocumentMarker = 'source-same-' + Math.random();
        window.scrollTo(0, 180);
        return { marker: window.archiveDocumentMarker, historyLen: history.length };
      });
      await page.locator('.ar-source-tabs a', { hasText: '공식 SNS' }).evaluate(tab => tab.click());
      await page.waitForFunction(() => new URL(location.href).searchParams.get('source') === 'official_sns');
      const snsUrl = new URL(page.url());
      assert.equal(snsUrl.pathname, '/media/archive', label);
      assert.equal(snsUrl.searchParams.get('type'), 'video', label);
      assert.equal(snsUrl.searchParams.get('folder'), 's', label);
      assert.equal(snsUrl.searchParams.get('members'), '윤서연', label);
      assert.equal(snsUrl.searchParams.get('q'), '연습', label);
      assert.equal(snsUrl.searchParams.get('from'), '2026-12-01', label);
      assert.equal(snsUrl.searchParams.get('sort'), 'oldest', label);
      assert.equal(snsUrl.searchParams.get('page'), null, label);
      assert.equal(await page.locator('#archiveGrid').innerText(), 'video official_sns 연습', label);
      assert.deepEqual(await page.evaluate(() => [window.archiveDocumentMarker, window.scrollY, history.length]),
        [startEntries.marker, 180, startEntries.historyLen + 1], label);
      if (isAdmin) {
        assert.equal(await page.locator('#archiveSourceBulkBar').isVisible(), true, label);
        assert.equal(await page.locator('#archiveSourceBulkCount').textContent(), '0개 선택', label);
        assert.equal(await page.evaluate(() => document.getElementById('archiveGrid').classList.contains('is-source-edit')), true, label);
      }

      // Switch back to "전체" (removes source param)
      await page.locator('.ar-source-tabs a', { hasText: '전체' }).click();
      await page.waitForFunction(() => !new URL(location.href).searchParams.has('source'));
      assert.equal(await page.evaluate(() => window.archiveDocumentMarker), startEntries.marker, label);
      assert.equal(await page.locator('#archiveGrid').innerText(), 'video all 연습', label);

      // Back -> official_sns, Forward -> 전체 without document reload
      await page.goBack();
      await page.waitForFunction(() => new URL(location.href).searchParams.get('source') === 'official_sns');
      assert.equal(await page.evaluate(() => window.archiveDocumentMarker), startEntries.marker, label);
      await page.goForward();
      await page.waitForFunction(() => !new URL(location.href).searchParams.has('source'));
      assert.equal(await page.evaluate(() => window.archiveDocumentMarker), startEntries.marker, label);

      // Reload restores state directly
      await page.goBack();
      await page.waitForFunction(() => new URL(location.href).searchParams.get('source') === 'official_sns');
      await page.reload();
      assert.equal(await page.locator('[name=source]').inputValue(), 'official_sns', label);
      assert.equal(await page.locator('#archiveGrid').innerText(), 'video official_sns 연습', label);
    }

    // Clicking the currently active source tab cancels an in-flight switch to another source
    await page.setViewportSize({ width: 1280, height: 900 });
    await page.goto('https://archive-history.test/media/archive?type=video&q=%EC%97%B0%EC%8A%B5');
    const raceStart = await page.evaluate(() => {
      window.archiveDocumentMarker = 'source-race-keep';
      return history.length;
    });
    let markStarted;
    let releaseHold;
    const startedPromise = new Promise(resolve => { markStarted = resolve; });
    const releasePromise = new Promise(resolve => { releaseHold = resolve; });
    holdFragment = { match: params => params.get('source') === 'official_sns', started: markStarted, release: releasePromise };
    const abortedPromise = new Promise(resolve => {
      const onFailed = req => {
        if (new URL(req.url()).searchParams.get('source') === 'official_sns') {
          page.off('requestfailed', onFailed);
          resolve(req.failure()?.errorText || '');
        }
      };
      page.on('requestfailed', onFailed);
    });
    await page.locator('.ar-source-tabs a', { hasText: '공식 SNS' }).click();
    await startedPromise;
    await page.locator('.ar-source-tabs a', { hasText: '전체' }).click();
    const abortReason = await abortedPromise;
    assert.match(abortReason, /ABORTED/i);
    holdFragment = null;
    releaseHold();
    await page.evaluate(() => new Promise(resolve => setTimeout(resolve, 60)));
    assert.equal(new URL(page.url()).searchParams.get('source'), null);
    assert.equal(await page.locator('#archiveGrid').innerText(), 'video all 연습');
    assert.equal(await page.locator('[name=source]').inputValue(), '');
    assert.equal(await page.locator('.ar-source-tabs a[aria-current="page"]').innerText(), '전체');
    assert.deepEqual(await page.evaluate(() => [window.archiveDocumentMarker, history.length]),
      ['source-race-keep', raceStart]);

    // Clicking the active source tab does NOT cancel an in-flight non-tab search request
    let markSearchStarted;
    let releaseSearch;
    const searchStartedPromise = new Promise(resolve => { markSearchStarted = resolve; });
    const searchReleasePromise = new Promise(resolve => { releaseSearch = resolve; });
    holdFragment = { match: params => params.get('q') === '새검색', started: markSearchStarted, release: searchReleasePromise };
    await page.locator('[name=q]').fill('새검색');
    await searchStartedPromise;
    await page.locator('.ar-source-tabs a', { hasText: '전체' }).click();
    holdFragment = null;
    releaseSearch();
    await page.waitForFunction(() => new URL(location.href).searchParams.get('q') === '새검색');
    assert.equal(await page.locator('#archiveGrid').innerText(), 'video all 새검색');

    // Subsequent source switch still works cleanly after cancelling a pending switch
    await page.locator('.ar-source-tabs a', { hasText: '공식 SNS' }).click();
    await page.waitForFunction(() => new URL(location.href).searchParams.get('source') === 'official_sns');
    assert.equal(await page.locator('#archiveGrid').innerText(), 'video official_sns 새검색');

    // Source tab fallback to full navigation when fragment fetch fails
    failFragment = true;
    await page.evaluate(() => { window.archiveDocumentMarker = 'before-source-fallback'; });
    await page.locator('.ar-source-tabs a', { hasText: '코스모' }).click();
    await page.waitForFunction(() => new URL(location.href).searchParams.get('source') === 'cosmo_room');
    assert.equal(await page.evaluate(() => window.archiveDocumentMarker), undefined);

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

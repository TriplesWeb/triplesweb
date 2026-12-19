const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const { chromium } = require('playwright');

const resources = path.resolve(__dirname, '../../src/main/resources');
const read = name => fs.readFileSync(path.join(resources, name), 'utf8');
const detail = read('templates/partials/archive-detail-metadata.mustache');
const photoDialog = read('templates/partials/archive-photo-detail.mustache')
  .replace('{{>partials/archive-detail-metadata}}', detail);
const videoDialog = read('templates/archive/archive.mustache')
  .match(/<dialog class="ar-video-player[\s\S]+?<\/dialog>/)[0]
  .replace('{{>partials/archive-detail-metadata}}', detail);
const badge = read('templates/partials/archive-related-badge.mustache');
const adminFields = read('templates/archive/admin.mustache')
  .match(/<fieldset [^>]*data-link-options[\s\S]+?<\/fieldset>/)[0];
const scripts = ['archive-detail-metadata', 'archive-related', 'archive-detail', 'archive-video-player']
  .map(name => '<script src="/js/' + name + '.js"></script>').join('');

function card(kind, linked = true) {
  const photo = kind === 'image';
  const attrs = photo ? 'data-id="1" data-url="/photo.svg" data-images=\'["/photo.svg","/other.svg"]\''
    : 'data-id="2" data-url="/video.mp4"';
  return `<article class="ar-panel ar-card" data-card-kind="${kind}" ${attrs} ${linked ? 'data-archive-related' : ''}
    data-description="${photo ? '사진 앨범' : '같은 날 공개된 영상'}">
    <button type="button" class="ar-photo-link" ${photo ? 'data-archive-open' : 'data-archive-video'}>
      ${photo ? '<img src="/photo.svg" alt="사진 앨범">' : '영상 재생'}
    </button>
    <div class="ar-body"><div class="ar-card-badges">${linked ? badge.replace(
      /{{#relatedBadge}}([\s\S]*?){{\/relatedBadge}}/,
      (_, span) => span.replace('{{relatedBadge}}', photo ? '영상 1' : '사진 2')
    ) : ''}</div></div>
    </article>`;
}

function pageHtml(theme, kind) {
  return `<!doctype html><html lang="ko" data-theme="${theme}"><head><meta charset="utf-8">
    <meta name="viewport" content="width=device-width, initial-scale=1">
    <link rel="stylesheet" href="/css/site.css"><link rel="stylesheet" href="/css/archive-page.css">
    <link rel="stylesheet" href="/css/site-ui.css"><style>[data-admin-only]{display:none}</style></head>
    <body class="site-page"><main class="archive-page" data-archive-kind="${kind}">
    <section class="ar-grid" id="archiveGrid">${card(kind)}${card(kind, false).replace(/data-id="[12]"/, 'data-id="3"')}</section>
    </main>${photoDialog}${videoDialog}${scripts}</body></html>`;
}

async function assertAdminConfirmation(page, theme) {
  const calls = [];
  await page.route('**/api/media/archive/1/links**', route => {
    const request = route.request();
    if (request.method() === 'GET') {
      return route.fulfill({ json: { parentPostId: '123', cards: [
        { id: 2, description: '보관 사진', postId: '', linked: false, canLink: true, requiresConfirmation: true },
        { id: 3, description: '다른 게시글', postId: '321', linked: false, canLink: false, requiresConfirmation: false },
        { id: 4, description: '부모가 같은 카드', postId: '123', linked: false, canLink: true, requiresConfirmation: false }
      ] } });
    }
    calls.push({ path: new URL(request.url()).pathname, query: new URL(request.url()).search, method: request.method() });
    return route.fulfill({ status: 204 });
  });
  await page.evaluate(async fields => {
    const form = document.createElement('form');
    form.dataset.id = '1';
    form.className = 'ar-panel';
    form.innerHTML = fields;
    document.querySelector('main').replaceChildren(form);
    window.SiteFeedback = { confirm: async () => true };
    await window.loadArchiveLinkOptions(form, () => ({}), async () => {});
  }, adminFields);

  const options = page.getByRole('group', { name: '같은 게시글 연결' });
  const fallback = options.getByRole('listitem').filter({ hasText: '보관 사진' });
  const blocked = options.getByRole('listitem').filter({ hasText: '다른 게시글' });
  const direct = options.getByRole('listitem').filter({ hasText: '부모가 같은 카드' });
  const checkbox = fallback.getByRole('checkbox', { name: '같은 게시글임을 확인했습니다.' });
  const fallbackLink = fallback.getByRole('button', { name: '연결', exact: true });
  assert.equal(await fallback.getByText(/날짜·멤버만 일치, 부모 링크 없음/).isVisible(), true);
  assert.equal(await fallbackLink.isDisabled(), true);
  assert.equal(await blocked.getByRole('button').isDisabled(), true);
  assert.equal(await blocked.getByRole('checkbox').isVisible(), false);
  assert.equal(await direct.getByRole('button').isEnabled(), true);
  assert.equal(await direct.getByRole('checkbox').isVisible(), false);
  await checkbox.focus();
  await checkbox.press('Space');
  if (process.env.ARCHIVE_LINK_SCREENSHOTS) {
    await options.screenshot({ path: path.join(process.env.ARCHIVE_LINK_SCREENSHOTS, `archive-link-admin-${theme}-390.png`) });
  }
  await fallbackLink.click();
  await fallback.getByRole('button', { name: '연결 해제' }).click();
  await fallbackLink.waitFor({ state: 'visible' });
  assert.equal(await fallbackLink.isDisabled(), true);
  assert.equal(await checkbox.isChecked(), false);
  await direct.getByRole('button', { name: '연결', exact: true }).click();
  await direct.getByRole('button', { name: '연결 해제' }).waitFor();
  assert.deepEqual(calls, [
    { path: '/api/media/archive/1/links/2', query: '?confirmSameDayMember=true', method: 'PUT' },
    { path: '/api/media/archive/1/links/2', query: '', method: 'DELETE' },
    { path: '/api/media/archive/1/links/4', query: '', method: 'PUT' }
  ]);
  assert.equal(await page.evaluate(() => document.documentElement.scrollWidth <= innerWidth), true);
}

(async () => {
  const browser = await chromium.launch({
    executablePath: process.env.CHROMIUM_PATH || undefined,
    args: ['--no-sandbox']
  });
  try {
    for (const [theme, width, kind] of [['light', 390, 'image'], ['dark', 390, 'image'], ['dark', 1280, 'video']]) {
      const page = await browser.newPage({ viewport: { width, height: 820 }, reducedMotion: 'reduce' });
      await page.route('https://archive.test/**', route => {
        const pathname = new URL(route.request().url()).pathname;
        if (pathname === '/') return route.fulfill({ contentType: 'text/html', body: pageHtml(theme, kind) });
        if (pathname.endsWith('/related')) {
          return route.fulfill({ contentType: 'text/html', body: card(pathname.includes('/1/') ? 'video' : 'image') });
        }
        if (pathname.endsWith('.svg')) {
          return route.fulfill({ contentType: 'image/svg+xml', body:
            '<svg xmlns="http://www.w3.org/2000/svg" width="480" height="480"><rect width="480" height="480" fill="#518a9a"/></svg>' });
        }
        if (pathname.startsWith('/css/') || pathname.startsWith('/js/')) {
          return route.fulfill({ path: path.join(resources, 'static', pathname) });
        }
        return route.fulfill({ status: 404, body: '' });
      });
      await page.goto('https://archive.test/');
      const opener = page.locator(kind === 'image' ? '[data-archive-open]' : '[data-archive-video]').first();
      const badgeLocator = page.locator('.ar-related-badge');
      assert.equal(await badgeLocator.count(), 1);
      assert.equal(await badgeLocator.textContent(), kind === 'image' ? '영상 1' : '사진 2');
      assert.equal(await badgeLocator.evaluate(node => getComputedStyle(node).color),
        theme === 'light' ? 'rgb(0, 100, 87)' : 'rgb(136, 237, 221)');
      if (process.env.ARCHIVE_LINK_SCREENSHOTS) {
        await page.screenshot({ path: path.join(process.env.ARCHIVE_LINK_SCREENSHOTS, `archive-badge-${theme}-${width}.png`) });
      }
      await opener.focus();
      await opener.press('Enter');
      const photo = page.locator('#archiveDetail');
      const video = page.locator('#archiveVideoPlayer');
      const first = kind === 'image' ? photo : video;
      const second = kind === 'image' ? video : photo;
      const linked = first.getByRole('button', { name: /1 열기/ });
      await linked.waitFor({ state: 'visible' });
      assert.equal(await first.getByText('같은 게시글', { exact: true }).isVisible(), true);
      if (process.env.ARCHIVE_LINK_SCREENSHOTS) {
        await page.screenshot({ path: path.join(process.env.ARCHIVE_LINK_SCREENSHOTS, `archive-links-${theme}-${width}.png`) });
      }
      await linked.focus();
      await linked.press('Enter');
      await second.getByRole('button', { name: /1 열기/ }).click();
      await linked.waitFor({ state: 'visible' });
      assert.equal(await second.isVisible(), false);
      assert.equal(await page.evaluate(() => document.documentElement.scrollWidth <= innerWidth), true);
      await first.getByRole('button', { name: '닫기' }).click();
      await first.waitFor({ state: 'hidden' });
      await page.waitForFunction(() => document.activeElement?.closest('#archiveGrid') && !document.body.style.overflow);
      if (width === 390) await assertAdminConfirmation(page, theme);
      await page.close();
    }
    console.log('Archive related cards: badge, round trip, focus and mobile admin confirmation');
  } finally {
    await browser.close();
  }
})().catch(error => {
  console.error(error);
  process.exitCode = 1;
});

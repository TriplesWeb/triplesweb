// Run MediaCastSuggestionServiceTest with MEDIA_CAST_FIXTURE_DIR set before this script.
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const { chromium } = require('playwright');

const dir = process.env.MEDIA_CAST_FIXTURE_DIR;
assert.ok(dir, 'Set MEDIA_CAST_FIXTURE_DIR when generating and testing the cast fixture');
const html = fs.readFileSync(path.join(dir, 'cast-admin.html'), 'utf8');
const root = path.resolve(__dirname, '../../src/main/resources/static');
const api = '/api/media/official/cast-suggestions';

async function verify(browser, width) {
  const page = await browser.newPage({ viewport: { width, height: width === 390 ? 844 : 960 } });
  page.setDefaultTimeout(8000);
  const errors = [];
  const listing = [];
  const saved = [];
  const details = [];
  const lookups = [];
  let refreshed = false;
  let edited = false;
  let rejectDetail = false;
  let rejectList = false;
  let selectionFilters;
  const base = { tab: 'external', tabLabel: '외부 콘텐츠', subsection: 'other', subsectionLabel: '기타',
    publishedOn: '2025-02-03', views: 583, duration: '3:15', reasons: [] };
  const rows = [
    { youtubeId: 'manual00001', title: '저장된 영상', state: 'saved', before: ['김나경', '공유빈'], names: ['김나경', '공유빈'], confidence: '' },
    { youtubeId: 'example0002', title: '추정된 영상', state: 'suggested', before: [], names: ['이지우'], confidence: 'high', reasons: ['제목: 이지우'] },
    { youtubeId: 'manual00004', title: '새 멤버를 추가할 영상', state: 'unmatched', before: [], names: [], confidence: '' },
    { youtubeId: 'example0004', title: '두 번째 쪽 영상', state: 'saved', before: ['서다현'], names: ['서다현'], confidence: '' }
  ].map(row => ({ ...base, ...row }));
  page.on('pageerror', error => errors.push(error.message));
  await page.context().addCookies([{ name: 'XSRF-TOKEN', value: 'test-csrf', url: 'https://media.test' }]);
  await page.route('**/*', async route => {
    const request = route.request();
    const url = new URL(request.url());
    const pathname = url.pathname;
    if (url.hostname !== 'media.test') return route.abort();
    if (pathname === '/media/official') {
      if (url.searchParams.has('partial')) refreshed = true;
      return route.fulfill({ contentType: 'text/html', body: html });
    }
    if (pathname === '/media/official/manual00004/edit') {
      assert.equal(request.headers()['x-xsrf-token'], 'test-csrf');
      assert.doesNotMatch(request.postData(), /name="description"/);
      assert.match(request.postData(), /김유연/);
      edited = true;
      return route.fulfill({ status: 200, body: '' });
    }
    if (pathname === '/api/about/members/admin/status') return route.fulfill({ json: { configured: true, admin: true } });
    if (pathname === api + '/list') {
      const params = Object.fromEntries(url.searchParams);
      listing.push(params);
      if (rejectList) return route.fulfill({ status: 503 });
      const items = params.page === '2' ? rows.slice(2) : rows.slice(0, 3);
      return route.fulfill({ json: {
        items: items.map(row => edited && row.youtubeId === 'manual00004'
          ? { ...row, before: ['김유연'], names: ['김유연'], state: 'saved' } : row),
        page: Number(params.page), pageSize: 20, totalPages: 2, total: 4, lookupAvailable: true
      } });
    }
    if (pathname === api + '/ids') {
      selectionFilters = Object.fromEntries(url.searchParams);
      return route.fulfill({ json: rows });
    }
    if (pathname === api + '/video') {
      const id = url.searchParams.get('youtubeId');
      details.push(id);
      if (rejectDetail) return route.fulfill({ status: 503 });
      return route.fulfill({ json: { ...rows[2], artistNames: '', description: '보존할 원래 설명' } });
    }
    if (pathname === api + '/youtube') {
      assert.equal(request.headers()['x-xsrf-token'], 'test-csrf');
      lookups.push(request.postDataJSON());
      return route.fulfill({ json: { manual00004: { names: ['김유연'], reasons: ['YouTube 추가 조회'], confidence: 'medium' } } });
    }
    if (pathname === api) {
      assert.equal(request.headers()['x-xsrf-token'], 'test-csrf');
      saved.push(request.postDataJSON());
      return route.fulfill({ json: [
        { youtubeId: 'manual00001', applied: false, reason: '다른 곳에서 먼저 수정됨' },
        { youtubeId: 'example0002', applied: true, reason: '' }
      ] });
    }
    const file = path.join(root, pathname);
    if (file.startsWith(root + path.sep) && fs.existsSync(file) && fs.statSync(file).isFile()) {
      return route.fulfill({ path: file });
    }
    return route.fulfill({ json: [] });
  });
  await page.goto('https://media.test/media/official');
  const unitNames = ['정혜린', '김유연', '김나경', '공유빈'];
  const editTrigger = page.locator('[data-media-edit][data-ytid="manual00001"]');
  for (const mode of ['Add', 'Edit']) {
    await (mode === 'Add' ? page.locator('#mediaAddOpen') : editTrigger).click();
    const dialog = page.locator('#media' + mode + 'Modal');
    const unit = dialog.locator('input[data-members*="김나경"][data-members*="정혜린"]').first();
    assert.equal(await unit.isChecked(), false);
    await unit.locator('..').click();
    const selected = () => dialog.locator('input[name=artistNames]').evaluateAll(items => items.map(item => item.value));
    assert.deepEqual(await selected(), unitNames);
    await dialog.locator('.mpp-item[data-value="정혜린"]').click();
    assert.equal(await unit.isChecked(), true);
    assert.deepEqual(await selected(), unitNames.slice(1));
    await unit.evaluate(el => el.closest('[data-unit-checks]').scrollIntoView({ block: 'start' }));
    await page.keyboard.press('Escape');
    if (mode === 'Edit') {
      await editTrigger.click();
      assert.equal(await unit.isChecked(), false);
      assert.deepEqual(await selected(), ['김나경']);
      await page.keyboard.press('Escape');
    }
  }
  const trigger = page.getByRole('button', { name: '멤버 다중 수정', exact: true });
  await trigger.click();
  const dialog = page.getByRole('dialog', { name: '멤버 다중 수정' });
  const cast = (name) => page.locator('#mediaCast' + name);
  const title = dialog.getByRole('button', { name: rows[2].title });
  const checks = cast('List').getByRole('checkbox');
  const ready = () => page.waitForFunction(() => document.querySelector('#mediaCastList').getAttribute('aria-busy') === 'false');
  const countIs = (value) => page.waitForFunction(value => document.querySelector('#mediaCastCount').textContent === value, value + '개 선택');
  const jump = dialog.getByRole('spinbutton', { name: '이동할 페이지' });
  const go = async (value) => {
    await jump.fill(String(value));
    await jump.press('Enter');
    await ready();
  };
  await ready();
  for (const text of ['멤버 있음', '제안 있음', '추정 불가', '확신도 높음']) {
    await cast('List').getByText(text, { exact: true }).waitFor();
  }
  await page.getByText('추정할 수 없어요. 제목을 눌러 멤버를 추가하세요.').waitFor();
  assert.equal(await checks.first().isChecked(), false);
  await countIs(0);
  await page.screenshot({ path: path.join(dir, 'cast-multi-list-' + width + '.png') });
  assert.equal(await dialog.evaluate(el => el.scrollWidth <= el.clientWidth), true);
  const body = page.locator('.media-cast-body');
  assert.equal(await body.evaluate(el => el.scrollWidth <= el.clientWidth), true);
  await body.evaluate(el => { el.scrollTop = el.scrollHeight; });
  const pagerBox = await cast('Pager').boundingBox();
  const footBox = await dialog.locator('.ar-dialog-foot').boundingBox();
  assert.ok(pagerBox && footBox && pagerBox.y + pagerBox.height <= footBox.y + 1);

  await cast('Lookup').click();
  await page.getByText(/YouTube 추가 조회 · 1개 제안/).waitFor();
  assert.deepEqual(lookups, [['manual00004']]);
  await cast('List').getByText('확신도 중간', { exact: true }).waitFor();
  await countIs(0);

  await cast('All').click();
  await countIs(4);
  assert.deepEqual(selectionFilters, {});
  await go(999);
  assert.equal(listing.at(-1).page, '2');
  assert.equal(await checks.last().isChecked(), true);
  await go(-2);
  assert.equal(listing.at(-1).page, '1');
  const pick = async (name, value, param = name.toLowerCase()) => {
    await cast(name).evaluate((el, value) => {
      el.value = value;
      el.dispatchEvent(new Event('change', { bubbles: true }));
    }, value);
    await ready();
    assert.equal(listing.at(-1)[param], value);
    assert.equal(listing.at(-1).page, '1');
  };
  await pick('Tab', 'external');
  const sub = await cast('Sub').evaluate(el => el.options[1].value);
  await pick('Sub', sub);
  await pick('Sort', 'viewsAsc');
  await pick('Confidence', 'high');
  await pick('State', 'suggested');
  await dialog.locator('[data-date-from]').evaluate(el => {
    el.value = '2025-02-01';
    el.dispatchEvent(new CustomEvent('archive-date-close', { bubbles: true }));
  });
  await ready();
  assert.equal(listing.at(-1).from, '2025-02-01');
  const beforeComposition = listing.length;
  await cast('Search').dispatchEvent('compositionstart');
  await cast('Search').fill('트리플');
  await page.waitForTimeout(300);
  assert.equal(listing.length, beforeComposition);
  const searchRequest = page.waitForRequest(req => req.url().includes('/list?')
    && new URL(req.url()).searchParams.get('q') === '트리플');
  await cast('Search').dispatchEvent('compositionend');
  await searchRequest;
  await ready();
  assert.equal(listing.at(-1).page, '1');
  await countIs(4);
  await go(2);

  const edit = page.locator('#mediaEditModal');
  rejectDetail = true;
  await title.click();
  await page.getByText(/영상 정보를 불러오지 못했습니다/).waitFor();
  assert.equal(await edit.isHidden(), true);
  rejectDetail = false;
  await title.focus();
  await title.press('Enter');
  await edit.waitFor({ state: 'visible' });
  assert.equal(details.at(-1), 'manual00004');
  assert.equal(await page.locator('#mediaEditDesc').inputValue(), '보존할 원래 설명');
  assert.equal(await cast('Modal').isVisible(), true);
  assert.equal(await cast('Modal').evaluate(el => el.inert), true);
  assert.equal(await edit.evaluate(el => {
    const heading = el.querySelector('h2');
    const rect = heading.getBoundingClientRect();
    return el.contains(document.elementFromPoint(rect.x + rect.width / 2, rect.y + rect.height / 2));
  }), true);
  await page.screenshot({ path: path.join(dir, 'cast-multi-edit-' + width + '.png') });
  await page.keyboard.press('Escape');
  assert.equal(await edit.isHidden(), true);
  assert.equal(await title.evaluate(el => el === document.activeElement), true);

  await title.click();
  await edit.locator('.mpp-item[data-value="김유연"]').click();
  await edit.locator('button[type=submit]').click();
  await edit.waitFor({ state: 'hidden' });
  await ready();
  assert.equal(edited, true);
  assert.equal(listing.at(-1).page, '2');
  assert.equal(listing.at(-1).tab, 'external');
  assert.equal(listing.at(-1).q, '트리플');
  await countIs(3);
  await cast('Clear').click();
  await countIs(0);
  await cast('Reset').click();
  await ready();
  assert.deepEqual(listing.at(-1), { page: '1' });

  rejectList = true;
  await go(2);
  await page.getByText(/목록을 불러오지 못했습니다/).waitFor();
  assert.equal(await checks.count(), 3);
  rejectList = false;
  const chip = cast('List').getByRole('button', { name: '공유빈' });
  await chip.focus();
  await chip.press('Space');
  assert.equal(await chip.getAttribute('aria-pressed'), 'false');
  await countIs(0);
  await checks.first().check();
  await checks.nth(1).check();
  await cast('Apply').click();
  await page.getByText(/다른 곳에서 먼저 수정됨/).waitFor();
  await countIs(0);
  assert.deepEqual(saved, [[{ youtubeId: 'manual00001', names: ['김나경'], before: ['김나경', '공유빈'] },
    { youtubeId: 'example0002', names: ['이지우'], before: [] }]]);
  await page.waitForFunction(() => !document.querySelector('.media-shell').hasAttribute('aria-busy'));
  assert.equal(refreshed, true);
  await page.keyboard.press('Escape');
  assert.equal(await cast('Modal').isHidden(), true);
  assert.deepEqual(errors, []);
  await page.close();
}

(async () => {
  const browser = await chromium.launch({ executablePath: process.env.CHROMIUM_PATH || undefined, args: ['--no-sandbox'] });
  try {
    for (const width of [320, 390, 768, 1280]) await verify(browser, width);
    console.log('Media cast multi-edit passed at 320px, 390px, 768px and 1280px');
  } finally {
    await browser.close();
  }
})().catch(error => { console.error(error); process.exitCode = 1; });

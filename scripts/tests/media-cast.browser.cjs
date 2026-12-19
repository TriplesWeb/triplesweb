// Run MediaCastSuggestionServiceTest with MEDIA_CAST_FIXTURE_DIR set before this script.
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const { chromium } = require('playwright');

const dir = process.env.MEDIA_CAST_FIXTURE_DIR;
assert.ok(dir, 'Set MEDIA_CAST_FIXTURE_DIR when running MediaCastSuggestionServiceTest and this browser test');
const html = fs.readFileSync(path.join(dir, 'cast-admin.html'), 'utf8');
const root = path.resolve(__dirname, '../../src/main/resources/static');
const api = '/api/media/official/cast-suggestions';
const names = ['정혜린', '김유연', '김나경', '공유빈'];
const sample = [
  { youtubeId: 'example0001', title: '김나경과 공유빈의 하루 | SIGNAL', names: ['김나경', '공유빈'],
    reasons: ['제목: 김나경, 공유빈'], highConfidence: true, tabLabel: 'SIGNAL', subsectionLabel: 'ing~' },
  { youtubeId: 'example0002', title: 'tripleS AAA Generation | Behind', names,
    reasons: ['케미: 테스트케미'], highConfidence: false, tabLabel: '비하인드', subsectionLabel: '음방' },
  { youtubeId: 'example0003', title: 'tripleS 트리플에스 | SIGNAL 220912',
    names: ['윤서연', '정혜린', '이지우', '김채연', '김유연', '김수민', '김나경', '공유빈'],
    reasons: ['그룹 언급: tripleS 전원 (2022-09-12 기준)'], highConfidence: false, tabLabel: 'SIGNAL', subsectionLabel: '가평 HAUS' }
].map(row => ({ ...row, thumbnail: '/images/media/play-card.svg' }));

async function verify(browser, width) {
  const page = await browser.newPage({ viewport: { width, height: width === 390 ? 844 : 960 } });
  page.setDefaultTimeout(6000);
  const errors = [];
  const saved = [];
  let refreshed = false;
  let lookups = 0;
  let many = false;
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
    if (pathname === '/api/about/members/admin/status') return route.fulfill({ json: { configured: true, admin: true } });
    if (pathname.startsWith(api)) {
      if (request.method() === 'POST') {
        assert.equal(request.headers()['x-xsrf-token'], 'test-csrf');
        if (pathname.endsWith('/youtube')) lookups++;
        else {
          saved.push(...request.postDataJSON());
          return route.fulfill({ json: saved.map(row => ({ youtubeId: row.youtubeId, applied: true })) });
        }
      }
      if (many) return route.fulfill({ json: {
        suggestions: Array.from({ length: 21 }, (_, i) => ({ ...sample[1], youtubeId: String(i) })), unmatched: 0
      } });
      return route.fulfill({ json: {
        suggestions: sample.filter(row => !saved.some(item => item.youtubeId === row.youtubeId)),
        unmatched: 1, lookupAvailable: !lookups, snippetsRead: lookups
      } });
    }
    const file = path.join(root, pathname);
    if (file.startsWith(root + path.sep) && fs.existsSync(file) && fs.statSync(file).isFile()) {
      return route.fulfill({ path: file });
    }
    return route.fulfill({ json: [] });
  });
  await page.goto('https://media.test/media/official');
  const capture = name => page.screenshot({ path: path.join(dir, 'cast-' + name + '-' + width + '.png') });
  const edit = page.locator('[data-media-edit][data-ytid="manual00001"]');
  for (const mode of ['Add', 'Edit']) {
    await (mode === 'Add' ? page.locator('#mediaAddOpen') : edit).click();
    const dialog = page.locator('#media' + mode + 'Modal');
    const unit = dialog.locator('input[data-members*="김나경"][data-members*="정혜린"]').first();
    assert.equal(await unit.isChecked(), false);
    await unit.locator('..').click();
    const selected = () => dialog.locator('input[name=artistNames]').evaluateAll(items => items.map(item => item.value));
    assert.deepEqual(await selected(), names);
    await dialog.locator('.mpp-item[data-value="정혜린"]').click();
    assert.equal(await unit.isChecked(), true);
    assert.deepEqual(await selected(), names.slice(1));
    await unit.evaluate(el => el.closest('[data-unit-checks]').scrollIntoView({ block: 'start' }));
    await capture(mode.toLowerCase());
    await page.keyboard.press('Escape');
    if (mode === 'Edit') {
      await edit.click();
      assert.equal(await unit.isChecked(), false);
      assert.deepEqual(await selected(), ['김나경']);
      await page.keyboard.press('Escape');
    }
  }
  await page.locator('#mediaCastOpen').click();
  const dialog = page.locator('#mediaCastModal');
  const checks = dialog.locator('input[type=checkbox]');
  await checks.first().waitFor();
  assert.equal(await checks.first().isChecked(), true);
  assert.equal(await checks.nth(1).isChecked(), false);
  assert.equal(await dialog.evaluate(el => el.querySelector('.ar-dialog-panel').scrollWidth <= el.querySelector('.ar-dialog-panel').clientWidth), true);
  await dialog.locator('.ar-close').focus();
  await page.keyboard.press('Shift+Tab');
  assert.equal(await page.evaluate(() => document.activeElement.id), 'mediaCastApply');
  await page.keyboard.press('Tab');
  assert.ok(await dialog.locator('.ar-close').evaluate(el => document.activeElement === el));
  await page.locator('#mediaCastAll').click();
  assert.equal(await page.locator('#mediaCastCount').innerText(), '3개 선택');
  await page.locator('#mediaCastClear').click();
  assert.equal(await page.locator('#mediaCastApply').isDisabled(), true);
  await checks.first().check();
  await dialog.locator('article').first().getByRole('button', { name: '공유빈' }).click();
  await capture('list');
  await page.locator('#mediaCastLookup').click();
  await page.getByText(/YouTube 1개 조회/).waitFor();
  await page.locator('#mediaCastApply').click();
  await page.getByText(/1개 적용/).waitFor();
  await page.waitForFunction(() => !document.querySelector('.media-shell').hasAttribute('aria-busy'));
  assert.deepEqual(saved, [{ youtubeId: 'example0001', names: ['김나경'] }]);
  assert.equal(await checks.count(), 2);
  assert.equal(refreshed, true);
  await capture('result');
  await page.keyboard.press('Escape');
  assert.equal(await dialog.isHidden(), true);
  assert.equal(await page.evaluate(() => document.activeElement.id), 'mediaCastOpen');
  many = true;
  await page.locator('#mediaCastOpen').click();
  await page.getByText('1 / 2', { exact: true }).waitFor();
  await page.locator('#mediaCastAll').click();
  await page.locator('#mediaCastNext').click();
  assert.equal(await checks.count(), 1);
  assert.equal(await checks.first().isChecked(), true);
  for (const chip of await dialog.locator('.media-cast-chips button').all()) await chip.click();
  assert.equal(await checks.first().isDisabled(), true);
  assert.equal(await page.locator('#mediaCastCount').innerText(), '20개 선택');
  await page.locator('#mediaCastPrev').click();
  assert.equal(await checks.count(), 20);
  assert.deepEqual(errors, []);
  await page.close();
}

(async () => {
  const browser = await chromium.launch({ executablePath: process.env.CHROMIUM_PATH || undefined, args: ['--no-sandbox'] });
  try {
    for (const width of [390, 1440]) await verify(browser, width);
    console.log('Media unit selection and cast review passed at 390px and 1440px');
  } finally {
    await browser.close();
  }
})().catch(error => { console.error(error); process.exitCode = 1; });

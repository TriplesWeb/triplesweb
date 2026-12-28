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
  const idsRequests = [];
  const saved = [];
  const details = [];
  const lookups = [];
  let refreshed = false;
  let edited = false;
  let rejectDetail = false;
  let rejectList = false;
  let rejectIds = false;
  let twenty = false;
  let staleExample = false;
  let releaseFirstList;
  const firstIds = new Promise(resolve => { releaseFirstList = resolve; });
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
      const body = url.searchParams.has('unitCast')
        ? html.replace(/("youtubeId":"manual00001"[^}]*"artistNames":)"김나경"/, '$1"정혜린,김유연,김나경,공유빈"')
        : html;
      return route.fulfill({ contentType: 'text/html', body });
    }
    if (pathname === '/media/official/manual00004/edit') {
      assert.equal(request.headers()['x-xsrf-token'], 'test-csrf');
      assert.doesNotMatch(request.postData(), /name="description"/);
      assert.match(request.postData(), /김유연/);
      assert.match(request.postData(), /name="unitIds"\r\n\r\n\r\n/);
      edited = true;
      return route.fulfill({ status: 200, body: '' });
    }
    if (pathname === '/api/about/members/admin/status') return route.fulfill({ json: { configured: true, admin: true } });
    if (pathname === api + '/list') {
      const params = Object.fromEntries(url.searchParams);
      listing.push(params);
      if (listing.length === 1) await firstIds;
      if (rejectList) return route.fulfill({ status: 503 });
      const items = (params.page === '2' ? rows.slice(2) : rows.slice(0, 3))
        .filter(row => (!params.q || row.youtubeId !== 'example0002') && (!params.state || row.state === params.state));
      return route.fulfill({ json: {
        items: items.map(row => {
          if (edited && row.youtubeId === 'manual00004') {
            return { ...row, before: ['김유연'], names: ['김유연'], state: 'saved' };
          }
          if (staleExample && row.youtubeId === 'example0002') {
            return { ...row, before: ['정혜린'], names: ['이지우'], state: 'review' };
          }
          return row;
        }),
        page: Number(params.page), pageSize: 20, totalPages: 2, total: 4, lookupAvailable: true,
        modeCounts: { all: 4, saved: 2, suggested: 1, unmatched: 1 },
        tabs: { external: 4 },
        subsections: params.tab ? { guest: 4 } : {}
      } });
    }
    if (pathname === api + '/ids') {
      const params = Object.fromEntries(url.searchParams);
      idsRequests.push(params);
      releaseFirstList();
      if (rejectIds) return route.fulfill({ status: 503 });
      return route.fulfill({ json: twenty
        ? Array.from({ length: 20 }, (_, index) => ({ ...rows[1], youtubeId: 'batch' + String(index).padStart(6, '0') }))
        : rows.filter(row => (!params.q || row.youtubeId !== 'example0002') && (!params.state || row.state === params.state)) });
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
  await page.goto('https://media.test/media/official?unitCast=1');
  await page.locator('[data-media-edit][data-ytid="manual00001"]').click();
  const automatic = page.locator('#mediaEditModal');
  await automatic.waitFor();
  const automaticUnit = automatic.locator('input[data-members*="김나경"][data-members*="정혜린"]').first();
  assert.equal(await automaticUnit.isChecked(), true);
  await automatic.locator('#mediaEditDate').fill('2022-09-24');
  assert.equal(await automaticUnit.isChecked(), false);
  await automatic.locator('#mediaEditDate').fill('2025-02-03');
  assert.equal(await automaticUnit.isChecked(), true);
  await automatic.locator('.mpp-item[data-value="김나경"]').press('Enter');
  assert.equal(await automaticUnit.isChecked(), true);
  if (width === 390) {
    await automatic.locator('.ar-picker-meta').scrollIntoViewIfNeeded();
    await page.screenshot({ path: path.join(dir, 'cast-single-selection-390.png') });
  }
  assert.deepEqual(await automatic.locator('input[name=artistNames]').evaluateAll(items => items.map(item => item.value)), ['정혜린', '김유연', '공유빈']);

  await page.goto('https://media.test/media/official');
  const unitNames = ['정혜린', '김유연', '김나경', '공유빈'];
  const editTrigger = page.locator('[data-media-edit][data-ytid="manual00001"]');
  for (const mode of ['Add', 'Edit']) {
    await (mode === 'Add' ? page.locator('#mediaAddOpen') : editTrigger).click();
    const dialog = page.locator('#media' + mode + 'Modal');
    const unit = dialog.locator('input[data-members*="김나경"][data-members*="정혜린"]').first();
    await dialog.getByRole('button', { name: '모두 해제' }).click();
    assert.equal(await unit.isChecked(), false);
    await unit.locator('..').click();
    const selected = () => dialog.locator('input[name=artistNames]').evaluateAll(items => items.map(item => item.value));
    assert.deepEqual(await selected(), unitNames);
    if (width === 320) {
      const [allBtn, clearBtn] = [
        dialog.getByRole('button', { name: '전원' }),
        dialog.getByRole('button', { name: '모두 해제' })
      ];
      const [allBox, clearBox, allLines, clearLines] = await Promise.all([
        allBtn.boundingBox(),
        clearBtn.boundingBox(),
        allBtn.evaluate(el => {
          const range = document.createRange();
          range.selectNodeContents(el);
          return range.getClientRects().length;
        }),
        clearBtn.evaluate(el => {
          const range = document.createRange();
          range.selectNodeContents(el);
          return range.getClientRects().length;
        })
      ]);
      assert.equal(allLines, 1, '320px에서 전원 버튼이 줄바꿈되면 안 됩니다');
      assert.equal(clearLines, 1, '320px에서 모두 해제 버튼이 줄바꿈되면 안 됩니다');
      assert.ok(allBox && clearBox && Math.abs(allBox.y - clearBox.y) < 4, '320px에서 전원·모두 해제 버튼은 같은 줄에 있어야 합니다');
    }
    await dialog.locator('.mpp-item[data-value="정혜린"]').click();
    assert.equal(await unit.isChecked(), true);
    assert.deepEqual(await selected(), unitNames.slice(1));
    assert.equal(await dialog.locator('[data-picker-count]').textContent(), '3');
    await dialog.locator('.mpp-item[data-value="이지우"]').click();
    assert.deepEqual((await selected()).sort(), [...unitNames.slice(1), '이지우'].sort());
    assert.equal(await unit.isChecked(), true);
    for (const captureWidth of width === 390 ? [320, 390, 1440] : []) {
      if (!process.env.MEDIA_UNIT_ARTIFACT_DIR) break;
      await page.setViewportSize({ width: captureWidth, height: 900 });
      await dialog.locator('[data-unit-checks]').evaluate(checks => {
        checks.closest('.ar-field').scrollIntoView({ block: 'start', behavior: 'instant' });
      });
      assert.equal(await dialog.locator('.ar-dialog-body').evaluate(body => body.scrollWidth <= body.clientWidth), true);
      if (captureWidth === 320) continue;
      await dialog.locator('.ar-dialog-panel').screenshot({
        path: path.join(process.env.MEDIA_UNIT_ARTIFACT_DIR, 'media-' + mode.toLowerCase() + '-' + captureWidth + '.png')
      });
    }
    await page.setViewportSize({ width, height: width === 390 ? 844 : 960 });
    await unit.locator('..').click();
    assert.equal(await unit.isChecked(), false);
    assert.equal((await selected()).length, 4);
    await page.keyboard.press('Escape');
    await (mode === 'Add' ? page.locator('#mediaAddOpen') : editTrigger).click();
    await dialog.waitFor();
    assert.equal(await unit.isChecked(), false);
    assert.deepEqual(await selected(), mode === 'Edit' ? ['김나경'] : []);
    await page.keyboard.press('Escape');
  }
  const trigger = page.getByRole('button', { name: '멤버 다중 수정', exact: true });
  await trigger.click();
  const dialog = page.getByRole('dialog', { name: '멤버 다중 수정' });
  const cast = (name) => page.locator('#mediaCast' + name);
  const title = dialog.getByRole('button', { name: rows[2].title, exact: true });
  const checks = cast('List').getByRole('checkbox');
  const ready = () => page.waitForFunction(() => document.querySelector('#mediaCastList').getAttribute('aria-busy') === 'false');
  const countIs = (value) => page.waitForFunction(value => document.querySelector('#mediaCastCount').textContent.startsWith(value), value + '개 선택');
  const jump = dialog.getByRole('spinbutton', { name: '이동할 페이지' });
  const go = async (value) => {
    const request = page.waitForRequest(req => new URL(req.url()).pathname === api + '/list');
    if (width <= 640) {
      await cast('Pager').getByRole('button', { name: String(value > 1 ? 2 : 1), exact: true }).click();
    } else {
      await jump.fill(String(value));
      await jump.press('Enter');
    }
    await request;
    await ready();
  };
  await ready();
  assert.deepEqual(idsRequests, [{}]);
  for (const text of ['멤버 있음', '제안 있음', '추정 불가', '확신도 높음']) {
    await cast('List').getByText(text, { exact: true }).waitFor();
  }
  await page.getByText('추정할 수 없어요. 멤버를 직접 선택해 주세요.').waitFor();
  assert.equal(await checks.first().isChecked(), false);
  await countIs(0);
  await page.screenshot({ path: path.join(dir, 'cast-multi-list-' + width + '.png') });
  assert.equal(await dialog.evaluate(el => el.scrollWidth <= el.clientWidth), true);
  const body = page.locator('.media-cast-body');
  assert.equal(await body.evaluate(el => el.scrollWidth <= el.clientWidth), true);
  const initialPager = await cast('Pager').boundingBox();
  await body.evaluate(el => { el.scrollTop = el.scrollHeight; });
  assert.equal((await cast('Pager').boundingBox()).y, initialPager.y);
  await body.evaluate(el => { el.scrollTop = 0; });

  if (width <= 640) {
    assert.equal(await cast('FilterToggle').getAttribute('aria-expanded'), 'false');
    assert.equal(await cast('FilterPanel').isHidden(), true);
    assert.equal(await cast('Reset').isVisible(), true);
    await cast('FilterToggle').click();
    assert.equal(await cast('FilterToggle').getAttribute('aria-expanded'), 'true');
    await page.screenshot({ path: path.join(dir, 'cast-multi-filters-' + width + '.png') });
  } else {
    assert.equal(await cast('FilterToggle').isHidden(), true);
    assert.equal(await cast('FilterPanel').isVisible(), true);
  }
  const pagerBox = await cast('Pager').boundingBox();
  const footBox = await dialog.locator('.ar-dialog-foot').boundingBox();
  assert.ok(pagerBox && footBox && pagerBox.y + pagerBox.height <= footBox.y + 1);

  await go(999);
  assert.equal(listing.at(-1).page, '2');
  assert.equal(idsRequests.length, 1);
  await go(-2);
  assert.equal(listing.at(-1).page, '1');
  assert.equal(idsRequests.length, 1);
  const pick = async (name, value, param = name.toLowerCase()) => {
    const before = idsRequests.length;
    await cast(name).evaluate((el, next) => {
      el.value = next;
      el.dispatchEvent(new Event('change', { bubbles: true }));
    }, value);
    await ready();
    if (value !== 'all' && value !== '') {
      assert.equal(listing.at(-1)[param], value);
      assert.equal(idsRequests.at(-1)[param], value);
    }
    assert.equal(listing.at(-1).page, '1');
    assert.equal(idsRequests.length, before + 1);
  };
  await pick('Tab', 'external');
  const sub = await cast('Sub').evaluate(el => el.options[1].value);
  await pick('Sub', sub);
  await pick('Sort', 'viewsAsc');
  await pick('State', 'suggested');
  assert.equal(listing.at(-1).tab, undefined);
  assert.equal(listing.at(-1).sub, undefined);
  assert.equal(listing.at(-1).sort, 'viewsAsc');
  await pick('Confidence', 'high');
  await dialog.locator('[data-date-from]').evaluate(el => {
    el.value = '2025-02-01';
    el.dispatchEvent(new CustomEvent('archive-date-close', { bubbles: true }));
  });
  await ready();
  assert.equal(listing.at(-1).from, '2025-02-01');
  assert.equal(idsRequests.at(-1).from, '2025-02-01');
  await cast('Reset').click();
  await ready();
  await pick('State', 'unmatched');
  await cast('Lookup').click();
  await page.getByText(/YouTube 추가 조회 · 1개 제안/).waitFor();
  assert.deepEqual(lookups, [['manual00004']]);
  await cast('List').getByText('확신도 중간', { exact: true }).waitFor();

  const edit = page.locator('#mediaEditModal');
  rejectDetail = true;
  await title.click();
  await page.getByText(/영상 정보를 불러오지 못했습니다/).waitFor();
  assert.equal(await edit.isHidden(), true);
  assert.equal(await cast('Modal').evaluate(el => el.inert), false);
  rejectDetail = false;
  await title.focus();
  await title.press('Enter');
  await edit.waitFor();
  assert.equal(details.at(-1), 'manual00004');
  assert.equal(await page.locator('#mediaEditDesc').inputValue(), '보존할 원래 설명');
  assert.equal(await cast('Modal').isVisible(), true);
  assert.equal(await cast('Modal').evaluate(el => el.inert), true);
  assert.equal(await edit.evaluate(el => {
    const rect = el.querySelector('h2').getBoundingClientRect();
    return el.contains(document.elementFromPoint(rect.x + rect.width / 2, rect.y + rect.height / 2));
  }), true);
  await edit.locator('.ar-dialog-backdrop').click({ force: true });
  assert.equal(await edit.isVisible(), true);
  await page.screenshot({ path: path.join(dir, 'cast-multi-edit-' + width + '.png') });
  await page.keyboard.press('Escape');
  assert.equal(await edit.isHidden(), true);
  assert.equal(await cast('Modal').evaluate(el => el.inert), false);
  assert.equal(await title.evaluate(el => el === document.activeElement), true);
  await cast('List').locator('[data-cast-members="manual00004"]').click();
  assert.equal(await cast('Modal').evaluate(el => el.inert), true);
  await cast('MemberModal').locator('.ar-dialog-backdrop').click({ force: true });
  assert.equal(await cast('MemberModal').isVisible(), true);
  await page.keyboard.press('Escape');
  assert.equal(await cast('MemberModal').isHidden(), true);
  assert.equal(await cast('Modal').evaluate(el => el.inert), false);
  await title.click();
  await edit.locator('.mpp-item[data-value="김유연"]').click();
  await edit.locator('button[type=submit]').click();
  await edit.waitFor({ state: 'hidden' });
  await ready();
  assert.equal(edited, true);
  assert.equal(listing.at(-1).state, 'unmatched');
  assert.equal(listing.at(-1).page, '1');

  await pick('State', 'all');
  rejectIds = true;
  await pick('Sort', 'viewsAsc');
  assert.equal(await checks.count(), 3);
  rejectIds = false;
  const beforeRetry = idsRequests.length;
  await go(2);
  assert.equal(idsRequests.length, beforeRetry + 1);
  await go(1);
  assert.equal(idsRequests.length, beforeRetry + 1);
  rejectList = true;
  await go(2);
  await page.getByText(/목록을 불러오지 못했습니다/).waitFor();
  assert.equal(await checks.count(), 3);
  rejectList = false;
  await checks.nth(1).check();
  await countIs(1);
  staleExample = true;
  await go(1);
  assert.equal(await checks.nth(1).isChecked(), false);
  await countIs(0);
  staleExample = false;
  await go(1);
  await cast('List').locator('[data-cast-members="manual00001"]').click();
  await cast('MemberNames').getByRole('button', { name: '공유빈 빼기' }).click();
  await cast('MemberModal').getByRole('button', { name: '확인' }).click();
  await countIs(1);
  await cast('Clear').click();
  await countIs(0);
  await checks.first().check();
  await checks.nth(1).check();
  const beforeComposition = listing.length;
  await cast('Search').dispatchEvent('compositionstart');
  await cast('Search').fill('트리플');
  await page.waitForTimeout(300);
  assert.equal(listing.length, beforeComposition);
  const queryRequest = page.waitForRequest(req => req.url().includes('/list?')
    && new URL(req.url()).searchParams.get('q') === '트리플');
  await cast('Search').dispatchEvent('compositionend');
  await queryRequest;
  await ready();
  assert.match(await cast('Count').textContent(), /필터 밖 선택 포함/);
  await page.evaluate(() => {
    window.originalCastConfirm = window.SiteFeedback.confirm;
    window.confirmations = [];
    window.SiteFeedback.confirm = async message => {
      window.confirmations.push(message);
      return false;
    };
  });
  await cast('Apply').click();
  assert.deepEqual(await page.evaluate(() => window.confirmations), [
    '2개 영상의 출연 멤버를 바꿉니다. 이 중 1개는 현재 필터 밖에 있습니다. 계속할까요?'
  ]);
  assert.equal(saved.length, 0);
  await page.evaluate(() => { window.SiteFeedback.confirm = window.originalCastConfirm; });
  await cast('Reset').click();
  await ready();
  await cast('Apply').click();
  await cast('Status').getByText(/다른 곳에서 먼저 수정됨/).waitFor();
  await ready();
  await countIs(0);
  assert.deepEqual(saved, [[{ youtubeId: 'manual00001', names: ['김나경'], before: ['김나경', '공유빈'] },
    { youtubeId: 'example0002', names: ['이지우'], before: [] }]]);
  await page.waitForFunction(() => !document.querySelector('.media-shell').hasAttribute('aria-busy'));
  assert.equal(refreshed, true);
  await page.evaluate(() => {
    window.confirmations = [];
    window.SiteFeedback.confirm = async message => {
      window.confirmations.push(message);
      return false;
    };
  });
  twenty = true;
  await cast('All').click();
  await countIs(20);
  await cast('Apply').click();
  assert.deepEqual(await page.evaluate(() => window.confirmations), ['20개 영상의 출연 멤버를 바꿉니다. 계속할까요?']);
  assert.equal(saved.length, 1);
  await page.keyboard.press('Escape');
  assert.equal(await cast('Modal').isHidden(), true);
  await trigger.click();
  await ready();
  assert.ok(idsRequests.every(params => !Object.hasOwn(params, 'page')));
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

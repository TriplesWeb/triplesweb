const fs = require('node:fs');
const path = require('node:path');
const assert = require('node:assert/strict');
const { chromium } = require('playwright');

const root = path.resolve(__dirname, '../..');
const staticRoot = path.join(root, 'src/main/resources/static');
const css = fs.readFileSync(path.join(staticRoot, 'css', 'archive-page.css'), 'utf8');
const site = fs.readFileSync(path.join(staticRoot, 'css', 'site.css'), 'utf8');
const siteUi = fs.readFileSync(path.join(staticRoot, 'css', 'site-ui.css'), 'utf8');
const chemCss = fs.readFileSync(path.join(staticRoot, 'css', 'chemistry.css'), 'utf8');
const pickerJs = fs.readFileSync(path.join(staticRoot, 'js', 'member-portrait-picker.js'), 'utf8');
const summaryJs = fs.readFileSync(path.join(staticRoot, 'js', 'member-selection-summary.js'), 'utf8');
const browseJs = fs.readFileSync(path.join(staticRoot, 'js', 'archive-browse.js'), 'utf8');
const dateJs = fs.readFileSync(path.join(staticRoot, 'js', 'date-range-filter.js'), 'utf8');
const metadataJs = fs.readFileSync(path.join(staticRoot, 'js', 'archive-detail-metadata.js'), 'utf8');
const detailMetadata = fs.readFileSync(path.join(root, 'src/main/resources/templates/partials/archive-detail-metadata.mustache'), 'utf8');
const detailJs = fs.readFileSync(path.join(staticRoot, 'js', 'archive-detail.js'), 'utf8');
const membersJs = fs.readFileSync(path.join(staticRoot, 'js', 'triples-members.js'), 'utf8');
const sanitizeJs = fs.readFileSync(path.join(staticRoot, 'js', 'chemistry-sanitize.js'), 'utf8');
const chemistryJs = fs.readFileSync(path.join(staticRoot, 'js', 'chemistry.js'), 'utf8');
const chemistryModals = fs.readFileSync(
  path.join(root, 'src/main/resources/templates/triples/partials/chemistry-modals.mustache'),
  'utf8'
);

const html = `<!doctype html><html lang="ko"><head><meta charset="utf-8">
<style>
*,*::before,*::after{box-sizing:border-box}
body{margin:0;background:#0d0e12;color:#e3e2e8;font-family:"Pretendard Variable",Pretendard,sans-serif}
${site}${css}${siteUi}${chemCss}
</style></head>
<body class="site-page">
<main class="archive-page is-folder-view" data-archive-kind="image" data-date-label="사진 날짜">
  <section class="ar-panel ar-toolbar">
    <form class="ar-filters" id="archiveFilterForm" onsubmit="event.preventDefault()">
      <div class="ar-filter-tools">
        <button type="button" class="ar-member-toggle" id="archiveMemberToggle" aria-expanded="false" aria-controls="archiveMemberPanel">
          <span class="material-symbols-outlined" aria-hidden="true">group</span>
          <span data-member-toggle-label>멤버 선택</span>
          <span class="ar-member-count" id="archiveMemberCount" hidden>0</span>
          <span class="material-symbols-outlined ar-member-chevron" aria-hidden="true">expand_more</span>
        </button>
      </div>
    </form>
    <div class="ar-member-panel" id="archiveMemberPanel" hidden>
      <div class="member-portrait-picker" id="archive-member-picker">
        <button type="button" class="mpp-item is-active" data-value="주빈">주빈</button>
        <button type="button" class="mpp-item is-active" data-value="마유">마유</button>
        <button type="button" class="mpp-item" data-value="지연" data-name="지연" data-keep-option="true"><span class="artist-tab-avatar"><img class="artist-tab-photo" src="/missing-profile.jpg"></span><span>지연</span></button>
        <button type="button" class="mpp-item" data-value="윤서연">윤서연</button>
        <button type="button" class="mpp-item" data-value="정혜린">정혜린</button>
      </div>
    </div>
  </section>
  <div class="unit-checks" hidden>
    <label class="unit-chip"><input type="checkbox" value="42" data-members="윤서연,정혜린"><span>Aura</span></label>
  </div>
  <section class="ar-hero">
    <div class="ar-panel ar-headline">
      <div class="ar-headline-toolbar"></div>
      <div class="ar-headline-body is-copy-only">
        <div class="ar-headline-copy">
          <div class="ar-kicker">Archive</div>
          <h1>아카이브</h1>
        </div>
      </div>
    </div>
  </section>
  <section class="ar-grid" id="archiveGrid">
    <article class="ar-panel ar-card" data-id="7" data-description="지연" data-headline="지연" data-artists="지연" data-registered="2026-11-16" data-url="/portrait.svg" data-images='["/portrait.svg"]' data-source="COSMO_ROOM" data-source-label="코스모룸">
      <button type="button" class="ar-photo-link" data-archive-open><img src="/portrait.svg" alt=""></button>
      <div class="ar-body">
        <h3>지연</h3>
        <div class="ar-meta" style="--member-count: 1" title="지연">
          <span class="archive-member-chip archive-symbol-chip" style="--member-color:#7bba8d"><img src="/portrait.svg" alt=""><span class="archive-chip-name">지연</span></span>
          <time class="ar-card-date" datetime="2026-11-16">2026/11/16</time>
        </div>
        <div class="ar-card-members" hidden>
          <a class="unit-member-chip" style="--member-color:#7bba8d"><img src="/portrait.svg" alt=""><span>지연</span></a>
        </div>
      </div>
    </article>
    <article class="ar-panel ar-card" id="pair-card" data-id="2" data-description="마유 주빈" data-headline="마유 주빈" data-artists="마유,주빈" data-registered="2026-11-05" data-url="/portrait.svg" data-images='["/portrait.svg"]' data-source="COSMO_ROOM" data-source-label="코스모룸">
      <button type="button" class="ar-photo-link" data-archive-open><img src="/portrait.svg" alt=""></button>
      <div class="ar-body"><h3>마유 주빈</h3>
        <div class="ar-card-members" hidden>
          <a class="unit-member-chip" style="--member-color:#f0a"><img src="/portrait.svg" alt=""><span>마유</span></a>
          <a class="unit-member-chip" style="--member-color:#7bba8d"><img src="/portrait.svg" alt=""><span>주빈</span></a>
        </div>
      </div>
    </article>
    <article class="ar-panel ar-card" id="album-card" data-id="9" data-description="묶음" data-headline="묶음" data-artists="지연" data-registered="2026-11-18" data-url="/one.svg" data-images='["/one.svg","/two.svg","/three.svg"]' data-source="COSMO_ROOM" data-source-label="코스모룸">
      <button type="button" class="ar-photo-link" data-archive-open>
        <img src="/one.svg" alt="">
        <span class="ar-card-count" aria-label="3장">3</span>
      </button>
      <div class="ar-body"><h3>묶음</h3>
        <div class="ar-card-members" hidden>
          <a class="unit-member-chip" style="--member-color:#7bba8d"><img src="/portrait.svg" alt=""><span>지연</span></a>
        </div>
      </div>
    </article>
  </section>
</main>
<script type="application/json" id="archiveChemistryNames">[{"members":["마유","주빈"],"label":"심장마빈즈","href":"/about/chemistry?pair=3"},{"members":["마유","주빈","지연"],"label":"셋","href":"/about/chemistry?group=9"},{"members":["윤서연","정혜린"],"label":""}]</script>
<script type="application/json" id="memberUnitRoster">[{"name":"EVOLution","members":["김유연","김나경","공유빈","카에데"]}]</script>
<div class="ar-dialog" id="archiveDetail" hidden>
  <button type="button" class="ar-dialog-backdrop" data-ar-close aria-label="닫기"></button>
  <div class="ar-dialog-panel ar-detail-panel" role="dialog">
    <div class="ar-detail-photo" id="archiveDetailPhoto">
      <button type="button" class="ar-detail-nav ar-detail-prev" id="archiveDetailPrev" aria-label="이전 사진" hidden><svg class="ar-detail-nav-icon" viewBox="0 0 24 24" aria-hidden="true"><path d="M14.5 5.5 8 12l6.5 6.5" fill="none" stroke="currentColor" stroke-width="2.25" stroke-linecap="round" stroke-linejoin="round"/></svg></button>
      <img id="archiveDetailImage" alt="" hidden>
      <p class="ar-detail-image-status" id="archiveDetailImageStatus" role="status" hidden></p>
      <button type="button" class="ar-detail-nav ar-detail-next" id="archiveDetailNext" aria-label="다음 사진" hidden><svg class="ar-detail-nav-icon" viewBox="0 0 24 24" aria-hidden="true"><path d="M9.5 5.5 16 12l-6.5 6.5" fill="none" stroke="currentColor" stroke-width="2.25" stroke-linecap="round" stroke-linejoin="round"/></svg></button>
      <div class="ar-detail-dots" id="archiveDetailDots" hidden></div>
      <p class="ar-detail-count" id="archiveDetailCount" hidden></p>
    </div>
    <div class="ar-detail-side">
      <button type="button" class="ar-close ar-detail-close" data-ar-close>&times;</button>
      ${detailMetadata}
    </div>
  </div>
</div>
<div class="ar-dialog" id="uploadModal" hidden>
  <div class="ar-dialog-panel">
    <form id="archiveUploadForm">
      <div class="ar-dialog-body">
        <label class="ar-field ar-date-field">사진 날짜
          <input type="date" name="registeredOn" required aria-label="사진 날짜" lang="ko" value="2026-11-05">
        </label>
      </div>
    </form>
  </div>
</div>
<div class="ar-dialog" id="editModal" hidden>
  <div class="ar-dialog-panel" style="width:min(100%,46rem)">
    <form id="archiveEditForm">
      <div class="ar-dialog-head"><h2>사진 수정</h2></div>
      <div class="ar-dialog-body">
        <label class="ar-field ar-date-field">사진 날짜
          <input type="date" name="registeredOn" required aria-label="사진 날짜" lang="ko" value="2026-11-16">
        </label>
        <label class="ar-field ar-source-field">출처
          <select name="source" aria-label="출처">
            <option value="">출처를 선택하세요</option>
            <option value="COSMO_ROOM" selected>코스모룸</option>
            <option value="COSMO_TALK">코스모톡/프롬</option>
          </select>
        </label>
      </div>
    </form>
  </div>
</div>
${chemistryModals}
<script>${pickerJs}</script>
<script>${summaryJs}</script>
<script>${browseJs}</script>
<script>${dateJs}</script>
<script>${membersJs}</script>
<script>${sanitizeJs}</script>
<script>${chemistryJs}</script>
<script>${metadataJs}</script>
<script>${detailJs}</script>
</body></html>`;

(async () => {
  const browser = await chromium.launch({
    headless: true,
    executablePath: process.env.CHROMIUM_PATH || (fs.existsSync('/usr/bin/chromium') ? '/usr/bin/chromium' : undefined),
    args: ['--no-sandbox']
  });
  try {
    const page = await browser.newPage({ viewport: { width: 1100, height: 900 } });
    await page.route('**/*', (route) => {
      const url = new URL(route.request().url());
      if (url.pathname === '/' || url.pathname.endsWith('.html')) {
        return route.fulfill({ contentType: 'text/html', body: html });
      }
      if (url.pathname === '/api/about/chemistry') {
        return route.fulfill({
          contentType: 'application/json',
          body: JSON.stringify([
            {
              id: 3,
              memberA: '마유',
              memberB: '주빈',
              label: '심장마빈즈',
              description: '아카이브 케미 설명',
              imageUrls: [],
              links: {}
            }
          ])
        });
      }
      if (url.pathname === '/api/about/chemistry/groups') {
        return route.fulfill({ contentType: 'application/json', body: '[]' });
      }
      if (url.pathname === '/api/about/members/group') {
        return route.fulfill({
          contentType: 'application/json',
          body: JSON.stringify({ imageUrl: '/group.svg', tabImageUrl: '/group.svg' })
        });
      }
      if (url.pathname.includes('/admin/status')) {
        return route.fulfill({ contentType: 'application/json', body: '{"configured":false,"admin":false}' });
      }
      if (url.pathname.endsWith('.svg')) {
        return route.fulfill({
          contentType: 'image/svg+xml',
          body: '<svg xmlns="http://www.w3.org/2000/svg" width="80" height="80"><circle cx="40" cy="40" r="40" fill="#7bba8d"/></svg>'
        });
      }
      const file = path.resolve(staticRoot, '.' + url.pathname);
      if (file.startsWith(staticRoot + path.sep) && fs.existsSync(file)) {
        return route.fulfill({ path: file });
      }
      return route.fulfill({ status: 404, body: '' });
    });
    await page.goto('https://archive-detail.test/', { waitUntil: 'load' });
    const artifactDir = fs.existsSync('/opt/cursor/artifacts') ? '/opt/cursor/artifacts' : '/tmp/objekt-ui';
    fs.mkdirSync(artifactDir, { recursive: true });

    await page.locator('#archiveMemberPanel .artist-tab-fallback').waitFor({ state: 'attached' });
    // 픽스처 5명(주빈·마유·지연·윤서연·정혜린). 지연만 깨진 프로필이어도 keep-option으로 남는다.
    assert.equal(await page.locator('#archiveMemberPanel .mpp-item').count(), 5, '프로필 오류로 멤버 선택이 사라졌다');
    const layout = await page.evaluate(() => {
      const meta = document.querySelector('.ar-meta');
      const date = document.querySelector('.ar-card-date');
      const chip = document.querySelector('.ar-meta .archive-member-chip');
      const metaBox = meta.getBoundingClientRect();
      const dateBox = date.getBoundingClientRect();
      const chipBox = chip.getBoundingClientRect();
      const native = document.querySelector('input[name="registeredOn"]');
      return {
        dateText: date.textContent.trim(),
        dateRight: metaBox.right - dateBox.right < 8,
        dateAfterChip: dateBox.left >= chipBox.right - 2,
        dateSize: parseFloat(getComputedStyle(date).fontSize),
        dateWeight: getComputedStyle(date).fontWeight,
        nativeType: native?.type || '',
        calReady: native?.dataset.calReady === 'true'
      };
    });
    assert.equal(layout.dateText, '2026/11/16');
    assert.equal(layout.dateAfterChip, true, '날짜가 멤버 오른쪽에 없다');
    assert.ok(layout.dateSize <= 13, '카드 날짜가 작지 않다: ' + layout.dateSize);
    assert.ok(Number(layout.dateWeight) >= 700, '카드 날짜가 흐리다: ' + layout.dateWeight);
    assert.equal(layout.nativeType, 'date');
    assert.equal(layout.calReady, true);

    const toggle = await page.evaluate(() => {
      const label = document.querySelector('[data-member-toggle-label]');
      const count = document.getElementById('archiveMemberCount');
      return {
        text: label?.textContent.trim() || '',
        count: count?.textContent.trim() || '',
        countHidden: count?.hidden === true,
        selected: window.MemberPortraitPicker.selectedValues(document.getElementById('archiveMemberPanel')).join(',')
      };
    });
    assert.equal(toggle.selected, '주빈,마유');
    assert.equal(toggle.text, '2명', '케미명이 토글에 보이면 안 된다: ' + toggle.text);
    assert.equal(toggle.count, '2');
    assert.equal(toggle.countHidden, false);
    const pick = (name) => page.evaluate((value) => {
      document.querySelector(`#archive-member-picker .mpp-item[data-value="${value}"]`).click();
    }, name);
    await pick('지연');
    assert.equal(await page.locator('[data-member-toggle-label]').innerText(), '3명', '케미명이 토글에 보이면 안 된다');
    await pick('주빈');
    assert.equal(await page.locator('[data-member-toggle-label]').innerText(), '2명', '케미명이 없는 조합이 인원 수를 유지하지 않는다');
    await pick('지연');
    assert.equal(await page.locator('[data-member-toggle-label]').innerText(), '마유', '멤버 한 명일 때 이름이 보이지 않는다');
    await pick('주빈');
    assert.equal(await page.locator('[data-member-toggle-label]').innerText(), '2명', '케미명이 토글에 다시 보이면 안 된다');
    await pick('마유');
    await pick('주빈');
    await pick('윤서연');
    await pick('정혜린');
    assert.equal(await page.locator('[data-member-toggle-label]').innerText(), 'Aura', '유닛 조합은 유닛명이 보여야 한다');
    const labels = await page.evaluate(() => ({
      unit: window.MemberSelectionSummary.describe(['김나경', '카에데', '공유빈', '김유연']).label,
      group: window.MemberSelectionSummary.describe(Array.from({ length: 24 }, (_, i) => 'm' + i)).label
    }));
    assert.equal(labels.unit, 'EVOLution');
    assert.equal(labels.group, '단체 콘텐츠');
    const toggleBox = await page.locator('#archiveMemberToggle').boundingBox();
    await page.screenshot({
      path: path.join(artifactDir, 'archive-member-toggle-chemistry.png'),
      clip: {
        x: Math.max(0, toggleBox.x - 12),
        y: Math.max(0, toggleBox.y - 12),
        width: toggleBox.width + 24,
        height: toggleBox.height + 24
      }
    });

    await page.click('.ar-card[data-id="7"] [data-archive-open]');
    const viewport = page.viewportSize();
    await page.setViewportSize({ width: 390, height: 700 });
    for (const theme of ['light', 'dark']) {
      await page.evaluate(theme => { document.documentElement.dataset.theme = theme; }, theme);
      const side = await page.locator('#archiveDetail .ar-detail-side').boundingBox();
      assert.ok(side && side.x >= 0 && side.x + side.width <= 390);
      assert.equal(await page.locator('#archiveDetail').getByRole('link', { name: '원본 보기' }).isVisible(), true);
    }
    await page.evaluate(() => { delete document.documentElement.dataset.theme; });
    await page.setViewportSize(viewport);
    const detail = await page.evaluate(() => {
      const badge = document.querySelector('#archiveDetail [data-detail-source]');
      const members = document.querySelector('#archiveDetail [data-detail-members]');
      const date = document.querySelector('#archiveDetail [data-detail-date]');
      const dateValue = date.querySelector('[data-detail-date-value]');
      const meta = document.querySelector('#archiveDetail [data-detail-meta]');
      const cast = document.querySelector('#archiveDetail .ar-detail-cast');
      const badgeBox = badge.getBoundingClientRect();
      const membersBox = members.getBoundingClientRect();
      const dateStyle = getComputedStyle(dateValue);
      return {
        hidden: badge.hidden,
        text: badge.textContent.trim(),
        source: badge.dataset.source,
        aboveMembers: badgeBox.bottom <= membersBox.top + 1,
        radius: getComputedStyle(badge).borderRadius,
        dateSize: parseFloat(dateStyle.fontSize),
        dateWeight: Number(dateStyle.fontWeight),
        dateLabel: date.querySelector('[data-detail-date-label]')?.textContent.trim() || '',
        dateText: dateValue?.textContent.trim() || '',
        metaHidden: meta.hidden,
        castHidden: cast.hidden,
        hasTitle: Boolean(document.getElementById('archiveDetailTitle')),
        description: document.querySelector('#archiveDetail [data-detail-description]').textContent.trim(),
        descriptionHidden: document.querySelector('#archiveDetail [data-detail-description]').hidden,
        count: document.getElementById('archiveDetailCount').textContent.trim(),
        countHidden: document.getElementById('archiveDetailCount').hidden,
        prevHidden: document.getElementById('archiveDetailPrev').hidden,
        nextHidden: document.getElementById('archiveDetailNext').hidden,
        dots: document.querySelectorAll('#archiveDetailDots .ar-detail-dot').length
      };
    });
    assert.equal(detail.hidden, false);
    assert.equal(detail.text, '코스모룸');
    assert.equal(detail.source, 'cosmo_room');
    assert.equal(detail.aboveMembers, true, '출처 배지가 멤버 위에 없다');
    assert.ok(detail.dateSize >= 15 && detail.dateSize <= 18, '사진 날짜 글자가 커지지 않았다: ' + detail.dateSize);
    assert.ok(detail.dateWeight >= 600, '사진 날짜가 굵지 않다: ' + detail.dateWeight);
    assert.equal(detail.dateLabel, '사진 날짜');
    assert.equal(detail.dateText, '2026-11-16');
    assert.equal(detail.metaHidden, false);
    assert.equal(detail.castHidden, false);
    // 출처는 유닛 필(999)과 겹치지 않는 각진 칩(0.45rem ≈ 7.2px).
    assert.ok(!detail.radius.includes('999') && parseFloat(detail.radius) > 4 && parseFloat(detail.radius) < 12, '출처가 유닛 필처럼 보인다: ' + detail.radius);
    assert.equal(await page.locator('#archiveDetail .ar-detail-chem').count(), 0, '케미명이 없는 멤버에도 케미 라벨이 있다');
    assert.equal(detail.hasTitle, false, '불필요한 사진 제목이 남아 있다');
    assert.equal(detail.description, '지연');
    assert.equal(detail.descriptionHidden, false);
    assert.equal(detail.count, '');
    assert.equal(detail.countHidden, true);
    assert.equal(detail.prevHidden, true);
    assert.equal(detail.nextHidden, true);
    assert.equal(detail.dots, 0);
    const detailBox = await page.locator('#archiveDetail .ar-detail-side').boundingBox();
    await page.screenshot({
      path: path.join(artifactDir, 'archive-detail-source-badge.png'),
      clip: { x: Math.max(0, detailBox.x - 8), y: Math.max(0, detailBox.y - 8), width: detailBox.width + 16, height: Math.min(360, detailBox.height + 16) }
    });

    await page.evaluate(() => { document.getElementById('archiveDetail').hidden = true; });
    await page.click('#album-card [data-archive-open]');
    const album = await page.evaluate(() => ({
      description: document.querySelector('#archiveDetail [data-detail-description]').textContent.trim(),
      count: document.getElementById('archiveDetailCount').textContent.trim(),
      countHidden: document.getElementById('archiveDetailCount').hidden,
      prevHidden: document.getElementById('archiveDetailPrev').hidden,
      nextHidden: document.getElementById('archiveDetailNext').hidden,
      dots: document.querySelectorAll('#archiveDetailDots .ar-detail-dot').length,
      src: document.getElementById('archiveDetailImage').getAttribute('src') || ''
    }));
    assert.equal(album.description, '묶음');
    assert.equal(album.count, '1 / 3');
    assert.equal(album.countHidden, false);
    assert.equal(album.prevHidden, false);
    assert.equal(album.nextHidden, false);
    assert.equal(album.dots, 3);
    assert.equal(album.src, '/one.svg');
    const albumCast = page.locator('#archiveDetail [data-detail-members] .unit-member-chip span');
    assert.deepEqual(await albumCast.allTextContents(), ['지연']);
    await page.click('#archiveDetailNext');
    assert.equal(await page.locator('#archiveDetail [data-detail-original]').getAttribute('href'), '/two.svg');
    const slid = await page.evaluate(() => ({
      description: document.querySelector('#archiveDetail [data-detail-description]').textContent.trim(),
      count: document.getElementById('archiveDetailCount').textContent.trim(),
      src: document.getElementById('archiveDetailImage').getAttribute('src') || ''
    }));
    assert.equal(slid.description, '묶음');
    assert.equal(slid.count, '2 / 3');
    assert.equal(slid.src, '/two.svg');
    assert.deepEqual(await albumCast.allTextContents(), ['지연']);
    await page.keyboard.press('ArrowLeft');
    assert.equal(await page.locator('#archiveDetailImage').getAttribute('src'), '/one.svg');
    await page.evaluate(() => { document.getElementById('archiveDetail').hidden = true; });
    await page.click('#pair-card [data-archive-open]');
    const pair = await page.evaluate(() => {
      const chem = document.querySelector('#archiveDetail .ar-detail-chem');
      const members = document.querySelector('#archiveDetail [data-detail-members]');
      const chips = [...members.querySelectorAll('.unit-member-chip span')].map((node) => node.textContent.trim());
      const chemBox = chem?.getBoundingClientRect();
      const membersBox = members.getBoundingClientRect();
      const style = chem ? getComputedStyle(chem) : null;
      return {
        text: chem?.textContent.trim() || '',
        chips,
        above: Boolean(chemBox && chemBox.bottom <= membersBox.top + 2),
        color: style?.color || '',
        fontSize: style ? parseFloat(style.fontSize) : 0
      };
    });
    assert.equal(pair.text, '심장마빈즈');
    assert.equal(await page.getByRole('link', { name: '심장마빈즈' }).getAttribute('href'), '/about/chemistry?pair=3');
    assert.deepEqual(pair.chips, ['마유', '주빈']);
    assert.equal(pair.above, true, '케미명이 초상화 위에 없다');
    assert.ok(pair.fontSize > 0 && pair.fontSize <= 14, '케미명 글자가 크다: ' + pair.fontSize);
    assert.ok(pair.color.includes('141') || pair.color.includes('8decd9'), '케미명 색이 민트가 아니다: ' + pair.color);
    await page.waitForURL((url) => url.searchParams.getAll('members').length > 0);
    const beforeUrl = page.url();
    await page.getByRole('link', { name: '심장마빈즈' }).click();
    await page.locator('#chemistryModal.flex').waitFor({ state: 'visible' });
    assert.equal(page.url(), beforeUrl, '케미 클릭이 페이지를 이동했다');
    assert.equal((await page.locator('#chemistryTitle').innerText()).trim(), '심장마빈즈');
    assert.match(await page.locator('#chemistryDescription').innerText(), /아카이브 케미 설명/);
    await page.keyboard.press('Escape');
    assert.equal(await page.locator('#chemistryModal').isVisible(), false);
    assert.equal(await page.locator('#archiveDetail').isVisible(), true, '케미 모달을 닫은 뒤 아카이브 상세가 사라졌다');
    const castBox = await page.locator('#archiveDetail .ar-detail-cast').boundingBox();
    await page.screenshot({
      path: path.join(artifactDir, 'archive-detail-chemistry-name.png'),
      clip: {
        x: Math.max(0, castBox.x - 16),
        y: Math.max(0, castBox.y - 16),
        width: Math.max(280, castBox.width + 32),
        height: castBox.height + 32
      }
    });

    await page.evaluate(() => {
      document.getElementById('archiveDetail').hidden = true;
      document.getElementById('editModal').hidden = false;
    });
    const form = await page.evaluate(() => {
      const measure = (root) => {
        const year = root.querySelector('.ar-cal-part[data-part="year"]');
        const month = root.querySelector('.ar-cal-part[data-part="month"]');
        const day = root.querySelector('.ar-cal-part[data-part="day"]');
        const cal = root.querySelector('.ar-cal');
        const open = root.querySelector('.ar-cal-open');
        const panel = root.querySelector('.ar-dialog-body');
        const yearBox = year.getBoundingClientRect();
        const monthBox = month.getBoundingClientRect();
        const dayBox = day.getBoundingClientRect();
        const calBox = cal.getBoundingClientRect();
        const openBox = open.getBoundingClientRect();
        const panelBox = panel.getBoundingClientRect();
        return {
          text: [year.value, month.value, day.value].join('/'),
          yearMonth: monthBox.left - yearBox.right,
          monthDay: dayBox.left - monthBox.right,
          calWidth: calBox.width,
          panelWidth: panelBox.width,
          openAfterDay: openBox.left >= dayBox.right - 1,
          openInside: openBox.right <= calBox.right + 2
        };
      };
      const select = document.querySelector('.ar-source-field select');
      const panel = document.querySelector('#editModal .ar-dialog-body');
      const selectBox = select.getBoundingClientRect();
      const panelBox = panel.getBoundingClientRect();
      return {
        edit: measure(document.getElementById('editModal')),
        selectGap: panelBox.right - selectBox.right,
        selectNarrower: selectBox.width < panelBox.width - 24,
        selectHeight: selectBox.height
      };
    });
    assert.equal(form.edit.text, '2026/11/16');
    assert.ok(form.edit.yearMonth < 36 && form.edit.monthDay < 36, '날짜 칸 간격이 넓다: ' + JSON.stringify(form.edit));
    assert.ok(form.edit.calWidth < 220, '날짜 칸이 한 줄을 차지한다: ' + form.edit.calWidth);
    assert.ok(form.edit.calWidth < form.edit.panelWidth * 0.55, '날짜 칸이 폼 너비에 붙어 있다: ' + JSON.stringify(form.edit));
    assert.equal(form.edit.openAfterDay, true, '달력 버튼이 날짜 뒤에 없다');
    assert.equal(form.edit.openInside, true, '달력 버튼이 날짜 칸 밖에 있다');
    assert.ok(form.selectGap >= 0 && form.selectGap < 24, '출처 셀렉트 오른쪽 정렬이 이상하다: ' + form.selectGap);
    assert.ok(form.selectHeight >= 34 && form.selectHeight <= 40, '출처 칸 높이가 맞지 않다: ' + form.selectHeight);
    await page.evaluate(() => { document.getElementById('uploadModal').hidden = false; document.getElementById('editModal').hidden = true; });
    const uploadDate = await page.evaluate(() => {
      const root = document.getElementById('uploadModal');
      const cal = root.querySelector('.ar-cal').getBoundingClientRect();
      const day = root.querySelector('.ar-cal-part[data-part="day"]').getBoundingClientRect();
      const open = root.querySelector('.ar-cal-open').getBoundingClientRect();
      return {
        text: [...root.querySelectorAll('.ar-cal-part')].map((el) => el.value).join('/'),
        calWidth: cal.width,
        openAfterDay: open.left >= day.right - 1
      };
    });
    assert.equal(uploadDate.text, '2026/11/05');
    assert.ok(Math.abs(uploadDate.calWidth - form.edit.calWidth) < 2, '추가 창 날짜 칸 너비가 수정 창과 다르다: ' + JSON.stringify(uploadDate));
    assert.equal(uploadDate.openAfterDay, true);
    await page.evaluate(() => { document.getElementById('uploadModal').hidden = true; document.getElementById('editModal').hidden = false; });
    const dateField = await page.locator('#archiveEditForm .ar-date-field').boundingBox();
    await page.screenshot({
      path: path.join(artifactDir, 'archive-edit-date-compact.png'),
      clip: {
        x: Math.max(0, dateField.x - 12),
        y: Math.max(0, dateField.y - 12),
        width: Math.min(520, dateField.width + 24),
        height: dateField.height + 24
      }
    });
    const editBox = await page.locator('#editModal .ar-dialog-panel').boundingBox();
    assert.ok(editBox && editBox.width > 0 && editBox.height > 0, '수정 창이 보이지 않는다');
    await page.screenshot({
      path: path.join(artifactDir, 'archive-edit-date-source.png'),
      clip: { x: Math.max(0, editBox.x - 12), y: Math.max(0, editBox.y - 12), width: Math.min(1100, editBox.width + 24), height: editBox.height + 24 }
    });
    await page.evaluate(() => { document.getElementById('editModal').hidden = true; });
    await page.evaluate(() => {
      const photo = document.querySelector('.ar-photo-link');
      if (photo) photo.style.display = 'none';
    });
    await page.locator('.ar-card[data-id="7"]').screenshot({ path: path.join(artifactDir, 'archive-card-date.png') });
    await page.evaluate(() => {
      const card = document.querySelector('.ar-card');
      if (card) card.style.display = 'none';
    });
    await page.evaluate(() => {
      const names = ['윤서연', '정혜린', '이지우', '김채연', '김유연', '김수민', '김나경', '공유빈', '카에데', '서다현', '코토네', '곽연지', '니엔', '박소현', '신위', '마유', '린', '주빈', '정하연', '박시온', '김채원', '설린', '서아', '지연'];
      const card = document.createElement('article');
      card.className = 'ar-panel ar-card';
      card.dataset.id = '24';
      card.dataset.description = '전원';
      card.dataset.url = '/portrait.svg';
      card.innerHTML = '<button type="button" class="ar-photo-link" data-archive-open></button><div class="ar-card-members" hidden>'
        + names.map((name) => '<span class="unit-member-chip" title="' + name + '"><span>' + name + '</span></span>').join('')
        + '</div>';
      document.getElementById('archiveGrid').append(card);
    });
    await page.click('.ar-card[data-id="24"] [data-archive-open]');
    await page.waitForFunction(() => document.querySelector('#archiveDetail [data-detail-members] .ar-detail-lineup img')?.getAttribute('src') === '/group.svg');
    const lineup = await page.evaluate(() => {
      const link = document.querySelector('#archiveDetail [data-detail-members] .ar-detail-lineup');
      return {
        label: link?.querySelector('.ar-detail-lineup-label')?.textContent.trim() || '',
        href: link?.getAttribute('href') || '',
        src: link?.querySelector('img')?.getAttribute('src') || '',
        chips: document.querySelectorAll('#archiveDetail [data-detail-members] .unit-member-chip').length
      };
    });
    assert.equal(lineup.label, 'tripleS');
    assert.equal(lineup.href, '/about/members');
    assert.equal(lineup.src, '/group.svg');
    assert.equal(lineup.chips, 0, '24명 전원인데 개별 칩이 남아 있다');
    console.log('PASS: 아카이브 출처 배지·달력 표시·카드 날짜');

    const mobile = await browser.newPage({ viewport: { width: 390, height: 844 }, isMobile: true, hasTouch: true });
    await mobile.route('**/*', route => route.abort());
    await mobile.route('https://viewer.test/', route => route.fulfill({
      contentType: 'text/html',
      body: html.replace('<head>', '<head><meta name="viewport" content="width=device-width, initial-scale=1">')
        .replace('["/one.svg","/two.svg","/three.svg"]', '["/one.svg","/delayed.svg","/third.svg"]')
    }));
    let releaseDelayed;
    const delayed = new Promise(resolve => { releaseDelayed = resolve; });
    let releaseOtherPost;
    const otherPost = new Promise(resolve => { releaseOtherPost = resolve; });
    await mobile.route('**/*.svg', async route => {
      const pathname = new URL(route.request().url()).pathname;
      if (pathname === '/delayed.svg') await delayed;
      if (pathname === '/other-post.svg') await otherPost;
      const color = pathname === '/one.svg' ? '#c53555' : pathname === '/delayed.svg' ? '#3477d4' : '#34866b';
      await route.fulfill({
        contentType: 'image/svg+xml',
        body: `<svg xmlns="http://www.w3.org/2000/svg" width="240" height="320"><rect width="240" height="320" fill="${color}"/></svg>`
      });
    });
    await mobile.goto('https://viewer.test/');
    const preload = mobile.waitForRequest('**/delayed.svg');
    await mobile.click('#album-card [data-archive-open]');
    const viewerImage = mobile.locator('#archiveDetailImage');
    await viewerImage.waitFor({ state: 'visible' });
    await preload;
    await mobile.locator('#archiveDetailPhoto').evaluate(photo => {
      const touch = clientX => new Touch({ identifier: 1, target: photo, clientX, clientY: 150 });
      photo.dispatchEvent(new TouchEvent('touchstart', { touches: [touch(290)] }));
      photo.dispatchEvent(new TouchEvent('touchend', { changedTouches: [touch(90)] }));
    });
    await mobile.screenshot({ path: path.join(artifactDir, 'archive-viewer-mobile-loading.png') });
    assert.equal(await viewerImage.getAttribute('src'), '/delayed.svg');
    assert.equal(await viewerImage.isVisible(), false, '응답 대기 중 이전 사진이 보인다');
    assert.match(await mobile.locator('#archiveDetailImageStatus').textContent(), /불러오는 중/);
    const intermediate = await viewerImage.elementHandle();
    const intermediateLoad = intermediate.evaluate(img => new Promise(resolve => {
      img.addEventListener('load', resolve, { once: true });
    }).then(() => undefined));
    await mobile.click('#archiveDetailNext');
    await viewerImage.waitFor({ state: 'visible' });
    assert.equal(await viewerImage.getAttribute('src'), '/third.svg');
    releaseDelayed();
    await intermediateLoad;
    assert.equal(await viewerImage.getAttribute('src'), '/third.svg', '늦게 도착한 사진이 현재 사진을 덮었다');
    assert.equal(await viewerImage.isVisible(), true);
    await mobile.click('#archiveDetail .ar-detail-close');
    await mobile.locator('#pair-card').evaluate(card => {
      card.dataset.images = '["/other-post.svg"]';
    });
    await mobile.click('#pair-card [data-archive-open]');
    assert.equal(await viewerImage.getAttribute('src'), '/other-post.svg');
    assert.equal(await viewerImage.isVisible(), false, '다른 게시글을 열 때 이전 사진이 보인다');
    releaseOtherPost();
    await viewerImage.waitFor({ state: 'visible' });
    console.log('PASS: 모바일 사진 선로딩·스와이프·지연 응답 순서');

    await mobile.click('#archiveDetail .ar-detail-close');
    let coldPreviewRetries = 0;
    let coldFullStarted = false;
    let releaseColdDetail;
    const coldDetail = new Promise(resolve => { releaseColdDetail = resolve; });
    let releaseCoverDetail;
    const coverDetail = new Promise(resolve => { releaseCoverDetail = resolve; });
    let releaseNextDetail;
    const nextDetail = new Promise(resolve => { releaseNextDetail = resolve; });
    await mobile.route('**/uploads/**', async route => {
      const { pathname, searchParams } = new URL(route.request().url());
      const cover = pathname.endsWith('/cover.jpg');
      const full = searchParams.get('w') === '1600';
      if (pathname.endsWith('/cold.jpg')) {
        if (full) {
          coldFullStarted = true;
          await coldDetail;
        } else {
          // Approximate the QA round trip and allow only the second retry to succeed.
          await new Promise(resolve => setTimeout(resolve, 150));
          if (!searchParams.has('previewRetry') || ++coldPreviewRetries < 2) {
            return route.fulfill({ status: 404, headers: { 'Cache-Control': 'no-store' } });
          }
          assert.equal(coldFullStarted, false, '미리보기 재시도 전에 큰 사진을 요청했다');
        }
      }
      if (full) {
        assert.equal(searchParams.get('cached'), '1');
        await (cover ? coverDetail : nextDetail);
      }
      await route.fulfill({
        contentType: 'image/svg+xml',
        body: `<svg xmlns="http://www.w3.org/2000/svg" width="240" height="320"><rect width="240" height="320" fill="${cover ? '#c53555' : '#3477d4'}"/></svg>`
      });
    });
    const opener = mobile.locator('#album-card [data-archive-open]');
    await opener.evaluate(button => {
      const card = button.closest('article');
      card.dataset.url = '/uploads/cover.jpg';
      card.dataset.images = '["/uploads/cover.jpg","/uploads/next.jpg"]';
      button.querySelector('img').src = '/uploads/cover.jpg?w=480';
    });
    await mobile.waitForFunction(() => {
      const img = document.querySelector('#album-card img');
      return img.complete && img.naturalWidth > 0;
    });
    const coverPreview = mobile.locator('#archiveDetailPhoto img[src="/uploads/cover.jpg?w=480"]');
    const nextPreview = mobile.locator('#archiveDetailPhoto img[src="/uploads/next.jpg?w=96"]');
    const startedOpen = performance.now();
    await opener.tap();
    await coverPreview.waitFor({ state: 'visible', timeout: 1000 });
    const coverPreviewMs = Math.round(performance.now() - startedOpen);
    assert.ok(coverPreviewMs < 1000);
    assert.equal(await viewerImage.isVisible(), false);
    await mobile.screenshot({ path: path.join(artifactDir, 'archive-viewer-mobile-thumbnail.png') });
    releaseCoverDetail();
    await viewerImage.waitFor({ state: 'visible' });
    const coverFullMs = Math.round(performance.now() - startedOpen);
    assert.equal(await coverPreview.isVisible(), false);

    const startedNext = performance.now();
    await mobile.locator('#archiveDetailNext').tap();
    await nextPreview.waitFor({ state: 'visible', timeout: 1000 });
    const nextPreviewMs = Math.round(performance.now() - startedNext);
    assert.ok(nextPreviewMs < 1000);
    assert.equal(await coverPreview.isVisible(), false);
    assert.equal(await viewerImage.isVisible(), false);
    releaseNextDetail();
    await viewerImage.waitFor({ state: 'visible' });
    const nextFullMs = Math.round(performance.now() - startedNext);
    assert.equal(await nextPreview.isVisible(), false);
    console.log(`PASS: 모바일 첫 열기 썸네일 ${coverPreviewMs}ms/큰 사진 ${coverFullMs}ms, 넘기기 썸네일 ${nextPreviewMs}ms/큰 사진 ${nextFullMs}ms (테스트 응답)`);

    await mobile.click('#archiveDetail .ar-detail-close');
    await opener.evaluate(button => {
      const card = button.closest('article');
      card.dataset.url = '/uploads/cold.jpg';
      card.dataset.images = '["/uploads/cold.jpg"]';
    });
    const startedCold = performance.now();
    await opener.tap();
    const coldPreview = mobile.locator('#archiveDetailPhoto img[src*="/uploads/cold.jpg?w=96"]');
    await coldPreview.waitFor({ state: 'visible', timeout: 1000 });
    const coldMs = Math.round(performance.now() - startedCold);
    assert.ok(coldMs < 1000);
    assert.equal(coldPreviewRetries, 2);
    releaseColdDetail();
    console.log(`PASS: 실패한 작은 사진을 재요청해 ${coldMs}ms에 표시 (테스트 응답)`);

    // 큰 사진 선요청은 현재 사진이 뜬 뒤에만 하고, 범위를 벗어난 요청은 중단한다.
    await mobile.click('#archiveDetail .ar-detail-close');
    let holdPreview = false;
    let releasePreview;
    const heldPreview = new Promise(resolve => { releasePreview = resolve; });
    const seen = [];
    const failed = [];
    let releaseCurrentLarge;
    const currentLarge = new Promise(resolve => { releaseCurrentLarge = resolve; });
    const heldLarge = new Promise(() => { /* 범위를 벗어날 때까지 응답하지 않는다. */ });
    await mobile.route('**/uploads/q*.jpg*', async route => {
      const { pathname, searchParams } = new URL(route.request().url());
      const large = searchParams.get('w') === '1600';
      seen.push(pathname + (large ? ':large' : ':thumb'));
      if (holdPreview && !large) await heldPreview;
      if (large && pathname.endsWith('/q0.jpg')) await currentLarge;
      if (large && !pathname.endsWith('/q0.jpg')) await heldLarge.catch(() => {});
      await route.fulfill({
        contentType: 'image/svg+xml',
        body: '<svg xmlns="http://www.w3.org/2000/svg" width="240" height="320"><rect width="240" height="320" fill="#555"/></svg>'
      }).catch(() => {});
    });
    mobile.on('requestfailed', request => failed.push(request.url()));
    await opener.evaluate(button => {
      const card = button.closest('article');
      card.dataset.url = '/uploads/q0.jpg';
      card.dataset.images = '["/uploads/q0.jpg","/uploads/q1.jpg","/uploads/q2.jpg","/uploads/q3.jpg","/uploads/q4.jpg"]';
    });
    const q0Large = mobile.waitForRequest(request => request.url().includes('/q0.jpg') && request.url().includes('w=1600'));
    await opener.tap();
    await q0Large;
    await mobile.waitForTimeout(300);
    assert.ok(!seen.some(item => item.endsWith(':large') && !item.startsWith('/uploads/q0')),
      '현재 큰 사진이 뜨기 전에 양옆 큰 사진을 요청했다: ' + seen.join(','));
    const q1Large = mobile.waitForRequest(request => request.url().includes('/q1.jpg') && request.url().includes('w=1600'));
    releaseCurrentLarge();
    await q1Large;
    assert.equal(seen[0], '/uploads/q0.jpg:thumb');
    assert.equal(seen[1], '/uploads/q0.jpg:large');
    assert.ok(seen.includes('/uploads/q4.jpg:thumb'), '마지막 사진 미리보기까지 요청해야 한다');
    for (let step = 0; step < 3; step += 1) await mobile.locator('#archiveDetailNext').tap();
    await mobile.waitForFunction(() => document.getElementById('archiveDetailCount').textContent.startsWith('4'));
    await mobile.waitForTimeout(400);
    assert.ok(failed.some(url => url.includes('/q1.jpg') && url.includes('w=1600')),
      '범위를 벗어난 큰 사진 요청이 중단되지 않았다: ' + failed.join(','));
    const currentFailed = mobile.waitForEvent('requestfailed', {
      predicate: request => request.url().includes('/q3.jpg?w=1600')
    });
    await mobile.click('#archiveDetail .ar-detail-close');
    await currentFailed;

    holdPreview = true;
    await opener.evaluate(button => {
      const card = button.closest('article');
      card.dataset.url = '/uploads/q5.jpg';
      card.dataset.images = '["/uploads/q5.jpg"]';
    });
    const previewRequest = mobile.waitForRequest('**/q5.jpg?w=96');
    await opener.tap();
    await previewRequest;
    const previewFailed = mobile.waitForEvent('requestfailed', {
      predicate: request => request.url().includes('/q5.jpg?w=96')
    });
    const fullRequestsBeforeClose = seen.filter(item => item === '/uploads/q5.jpg:large').length;
    await mobile.click('#archiveDetail .ar-detail-close');
    await previewFailed;
    releasePreview();
    assert.equal(fullRequestsBeforeClose, 0, '미리보기 응답 전에 큰 사진을 요청했다');
    console.log('PASS: 작은 사진 우선, 모든 미리보기 선요청, 탐색·닫기에서 요청 중단');
  } finally {
    await browser.close();
  }
})().catch((error) => {
  console.error(error);
  process.exit(1);
});

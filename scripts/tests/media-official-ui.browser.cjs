const assert = require('node:assert/strict');
const fs = require('node:fs');
const os = require('node:os');
const path = require('node:path');
const { chromium } = require('playwright');

const staticRoot = path.resolve(__dirname, '../../src/main/resources/static');
const read = (rel) => fs.readFileSync(path.join(staticRoot, rel), 'utf8');
const mediaTemplate = read('../templates/archive/media.mustache');
const playlistSection = mediaTemplate.match(/<section class="ar-panel media-playlist"[\s\S]+?<\/section>/)[0];
const playerPlaylist = mediaTemplate.match(/<button[^>]+id="ytModalPlaylist"[\s\S]+?<\/button>/)[0];
const videos = Array.from({ length: 13 }, (_, index) => ({
  id: 20 - index,
  youtubeId: 'vid' + String(index).padStart(3, '0'),
  tab: index % 2 ? 'mv' : 'signal',
  tabLabel: index % 2 ? 'MV' : 'SIGNAL',
  title: '영상 ' + index,
  duration: '3:1' + String(index % 10),
  views: index * 10,
  viewCountFmt: String(index * 10),
  publishedOn: '2024-01-' + String((index % 27) + 1).padStart(2, '0'),
  publishedLabel: '2024.01',
  artistNames: '',
  memberBadges: []
}));
videos[0].artistNames = '정혜린,김유연,김나경,공유빈';
videos[0].description = '오늘은 김유연';
videos[0].linkedHeading = '<a class="media-member-link" href="/about/members/5">김유연</a>';
videos[0].linkedDescription = '오늘은 <a class="media-member-link" href="/about/members/5">김유연</a>';
videos[0].albumId = 42;
videos[0].albumName = 'ASSEMBLE';
videos[1].subsection = 'teaser';
videos[1].subsectionLabel = '티저';
videos[0].memberBadges = [
  { name: '정혜린', artistId: 2 },
  { name: '김유연', artistId: 5, color: '#ffde00', image: '/portrait-a.png', portrait: '/portrait-a.png' },
  { name: '김나경', artistId: 7, color: '#7bba8d', image: '/portrait-b.png', portrait: '/portrait-b.png' },
  { name: '공유빈', artistId: 8 }
];

const roster = [
  '윤서연', '정혜린', '이지우', '김채연', '김유연', '김수민', '김나경', '공유빈',
  '카에데', '서다현', '코토네', '곽연지', '니엔', '박소현', '신위', '마유',
  '린', '주빈', '정하연', '박시온', '김채원', '설린', '서아', '지연'
];
videos[3].memberBadges = roster.map((name, index) => ({ name, artistId: index + 1 }));

const html = `<!doctype html><html lang="ko"><head><meta charset="utf-8">
<style>
${read('css/site-ui.css')}
${read('css/site-header.css')}
${read('css/archive-page.css')}
${read('css/date-calendar.css')}
${read('css/member-portrait-picker.css')}
${read('css/objekt-filter.css')}
${read('css/media-page.css')}
</style></head>
<body class="site-page media-page site-admin-enabled">
<main class="media-shell">
  <header class="media-intro">
    <div class="media-intro__actions">
      <a class="site-btn site-btn--secondary media-channel" href="https://www.youtube.com/@triplescosmos" aria-label="YouTube 채널"><svg viewBox="0 0 24 24" width="22" height="22"><rect x="1.6" y="5.2" width="20.8" height="13.6" rx="4.2" fill="#ff0033"></rect><path d="M10 9.15v5.7l5.4-2.85L10 9.15z" fill="#fff"></path></svg></a>
    </div>
  </header>
  <section class="media-filters">
    <form class="ar-filters" id="mediaFilterForm" method="get" action="/media/official">
      <input type="hidden" name="tab" value="all">
      <div class="ar-sort">
        <span class="ar-sort-control">
          <select id="mediaSort" name="sort" aria-label="정렬">
            <option value="latest">최신순</option>
            <option value="registered">등록순</option>
            <option value="oldest">오래된순</option>
            <option value="views">조회 많은 순</option>
            <option value="viewsAsc">조회 적은 순</option>
          </select>
        </span>
      </div>
      <div class="ar-date-filter" data-date-filter>
        <button type="button" class="ar-date-toggle" data-date-toggle aria-expanded="false"><span class="truncate">전체 기간</span></button>
        <div class="ar-date-popover" data-date-popover hidden>
          <div class="ar-date-fields">
            <label class="ar-date-row">
              <span class="ar-date-kicker">시작</span>
              <span class="ar-date-control"><input type="date" name="from" value="" data-date-from data-ar-cal lang="ko"></span>
            </label>
          </div>
        </div>
      </div>
    </form>
  </section>
  ${playlistSection}
  <section class="media-archive">
    <div class="media-archive__head">
      <h2>유튜브 아카이브</h2>
      <label class="ar-density media-cols" data-media-cols-filter>
        <select data-media-cols-select aria-label="한 줄에 볼 영상 수, 현재 3줄">
          <option value="3" selected>3줄</option>
          <option value="4">4줄</option>
          <option value="5">5줄</option>
        </select>
      </label>
    </div>
    <div class="media-grid" data-cols="3">
      <article class="media-card">
        <a class="media-card__link" href="/media/official/vid000">
          <span class="media-card__thumb">
            <img src="https://img.youtube.com/vi/vid000/hqdefault.jpg" alt="">
            <span class="media-card__time">3:11</span>
          </span>
          <span class="media-card__body">
            <small class="media-card__kind">MV</small>
            <span class="media-card__title"><span class="media-member-link" role="link" tabindex="0" data-member-href="/about/members/11">코토네</span> 영상</span>
          </span>
        </a>
        <div class="media-card__foot">
          <span class="media-card__meta"><span class="media-card__views">조회수 10</span></span>
        </div>
      </article>
    </div>
  </section>
  <section class="media-shorts is-preview">
    <article class="media-short">
      <a class="media-short__open" href="/media/official/qdQ6RN_aOO4" data-tab="shorts" data-kind="" data-title="'ANDLESS' in Chicago" data-duration="0:57">
        <span class="media-short__thumb">
          <span class="media-card__time" aria-label="재생시간 0:57">0:57</span>
        </span>
        <span class="media-short__caption">
          <small class="media-card__kind media-short__kind"><span>Shorts &amp; 릴스</span> · <span>챌린지</span></small>
          <strong>'ANDLESS' in Chicago</strong>
          <span class="media-short__meta">
            <span>조회수 123</span>
            <time datetime="2026-11-22" aria-label="유튜브 등록일 2026.11.22">2026.11.22</time>
          </span>
        </span>
      </a>
    </article>
  </section>
</main>
<div class="site-modal" id="mediaPickModal" tabindex="-1" aria-hidden="true">
  <div class="site-modal-dialog media-pick-dialog">
    <div class="site-modal-panel">
      <div class="site-modal-header">
        <h5 class="site-modal-title">재생목록에 담기</h5>
        <div class="media-pick-header-actions">
          <button type="button" class="ar-submit site-btn site-btn--primary site-btn--sm" id="mediaPickAll">전체 선택</button>
          <button type="button" class="ar-submit site-btn site-btn--primary site-btn--sm" id="mediaPickClear">전체 해제</button>
          <button type="button" class="site-modal-close" data-site-dismiss="modal" aria-label="닫기">×</button>
        </div>
      </div>
      <div class="site-modal-body">
        <div class="ar-toolbar media-toolbar media-pick-toolbar">
          <form class="ar-filter-tools media-pick-mini" id="mediaPickMini">
            <div class="media-pick-tabs">
              <div class="objekt-filter ar-sort">
                <span class="objekt-filter-label">분류</span>
                <span class="ar-sort-control">
                  <select id="mediaPickTab" aria-label="분류"><option value="">전체</option><option value="mv">MV</option></select>
                </span>
              </div>
              <div class="objekt-filter ar-sort" id="mediaPickSubField" hidden>
                <span class="objekt-filter-label">속탭</span>
                <span class="ar-sort-control">
                  <select id="mediaPickSub" aria-label="속탭"><option value="">전체</option></select>
                </span>
              </div>
            </div>
            <div class="media-pick-filters">
              <div class="objekt-filter ar-sort">
                <span class="objekt-filter-label">정렬</span>
                <span class="ar-sort-control">
                  <select id="mediaPickSort" aria-label="정렬">
                    <option value="latest">최신순</option>
                    <option value="registered">등록순</option>
                    <option value="views">조회 많은 순</option>
                    <option value="viewsAsc">조회 적은 순</option>
                  </select>
                </span>
              </div>
              <div class="objekt-filter ar-date-filter">
                <span class="objekt-filter-label">날짜</span>
                <button type="button" class="ar-date-toggle objekt-filter-control">
                  <span class="truncate">전체</span>
                </button>
              </div>
              <div class="objekt-filter ar-member-filter">
                <span class="objekt-filter-label">멤버</span>
                <button type="button" class="ar-member-toggle objekt-filter-control" id="mediaPickMemberToggle" aria-controls="mediaPickMemberModal">
                  <span class="truncate">멤버 선택</span>
                </button>
              </div>
            </div>
            <div class="media-pick-search-row">
              <label class="ar-search-wrap">
                <input class="ar-search" id="mediaPickSearch" type="search" aria-label="재생목록 영상 검색">
              </label>
            </div>
          </form>
        </div>
        <div class="media-pick-grid" id="mediaPickGrid"></div>
        <div id="mediaPickPager"></div>
      </div>
      <div class="site-modal-footer">
        <span class="media-pick-count" id="mediaPickCount" role="status" aria-live="polite">0개 선택</span>
        <button type="button" class="site-btn site-btn--primary" id="mediaPickConfirm">선택 완료</button>
      </div>
    </div>
  </div>
</div>
<div class="site-modal" id="mediaPickMemberModal" tabindex="-1" aria-hidden="true">
  <div class="site-modal-dialog media-pick-member-dialog">
    <div class="site-modal-panel">
      <div class="site-modal-header"><h5 class="site-modal-title">멤버 선택</h5>
        <button type="button" data-site-dismiss="modal">닫기</button></div>
      <div class="site-modal-body"><div class="member-portrait-picker" id="media-pick-picker">
        <button type="button" class="mpp-item" data-value="김유연" data-name="김유연">김유연</button>
        <button type="button" class="mpp-item" data-value="김나경" data-name="김나경">김나경</button>
      </div></div>
    </div>
  </div>
</div>
<div class="site-modal" id="ytModal" tabindex="-1" aria-hidden="true">
  <div class="site-modal-dialog media-player-dialog">
    <div class="site-modal-panel">
      <div class="site-modal-header">
        <h5 class="site-modal-title" id="ytModalTitle">영상 재생</h5>
        <button type="button" class="site-modal-close" data-site-dismiss="modal" aria-label="닫기">×</button>
      </div>
      <div class="site-modal-body media-player-body">
        <div class="media-player-stage"><div class="media-player-frame"><iframe id="ytPlayer" src="" title="player"></iframe></div></div>
        <aside class="media-player-detail">
          <div class="media-player-summary">
            <p class="media-player-kicker" id="ytModalKind"></p>
            <h6 id="ytModalHeading"></h6>
            <p class="media-player-meta" id="ytModalMeta"></p>
            ${playerPlaylist}
            <div class="media-player-summary__foot">
              <section class="ar-detail-cast" id="ytModalCast" hidden>
                <p class="ar-detail-kicker">출연 멤버</p>
                <div class="ar-detail-members" id="ytModalMembers"></div>
                <div class="media-player-units" id="ytModalUnit" hidden></div>
              </section>
              <time class="ar-card-date media-player-date" id="ytModalDate" hidden></time>
            </div>
          </div>
          <div id="ytModalDesc"></div>
        </aside>
      </div>
      <div class="site-modal-footer ar-detail-actions media-player-actions" data-admin-only>
        <button type="button" class="site-btn site-btn--primary site-btn--sm media-player-edit" id="ytModalEdit">수정</button>
        <form id="ytModalDelete" method="post" data-media-delete data-confirm="삭제 하시겠습니까?" data-confirm-accept="삭제" data-confirm-compact>
          <input type="hidden" name="tab" id="ytDeleteTab">
          <input type="hidden" name="youtubeId" id="ytDeleteId" value="">
          <input type="hidden" name="returnTo" value="">
          <button type="submit" class="site-btn site-btn--danger site-btn--sm">삭제</button>
        </form>
      </div>
    </div>
  </div>
</div>
<p id="ytModalTitle" hidden></p>
<button type="button" id="mediaAddOpen">추가</button>
<div class="ar-dialog" id="mediaAddModal" hidden><form id="mediaAddForm" method="post" action="/media/official/new">
  <input id="mediaAddTitle" name="title" value="외부 영상"><input type="hidden" name="returnTo">
  <button type="button" data-ar-close>닫기</button><button type="submit">저장</button>
</form></div>
<div class="ar-dialog" id="mediaEditModal" hidden><form id="mediaEditForm" method="post">
  <input type="hidden" id="mediaEditId" name="youtubeId" value="HwTZTz9j2e0"><input type="hidden" name="returnTo">
  <button type="button" data-ar-close>닫기</button><button type="submit">저장</button>
</form></div>
<script type="application/json" id="mediaCatalog">${JSON.stringify(videos)}</script>
<script type="application/json" id="mediaPickCatalog">${JSON.stringify(videos)}</script>
<script type="application/json" id="memberUnitRoster">${JSON.stringify([
  { name: 'Acid Angel from Asia', unitId: 7, members: ['공유빈', '김나경', '김유연', '정혜린'] }
])}</script>
<script>${read('js/about-admin-auth.js')}</script>
<script>${read('js/date-range-filter.js')}</script>
<script>${read('js/site-ui.js')}</script>
<script>${read('js/image-fallback.js')}</script>
<script>${read('js/site-feedback.js')}</script>
<script>${read('js/site-admin-controls.js')}</script>
<script>${read('js/member-selection-summary.js')}</script>
<script>${read('js/site-video-volume.js')}</script>
<script>${read('js/media-page.js')}</script>
</body></html>`;

async function verifySavedCastAndSuggestions(browser, artifactDir) {
  const page = await browser.newPage({ viewport: { width: 390, height: 844 } });
  page.setDefaultTimeout(5000);
  const template = fs.readFileSync(path.join(staticRoot, '../templates/archive/media.mustache'), 'utf8');
  const suggestionMarkup = template.match(/<details class="media-edit-member-suggestions"[\s\S]*?<\/details>/)[0];
  const [saved, first, second] = ['곽연지', '공유빈', '정하연'];
  const names = [saved, first, second];
  const id = 'urV3scLEcLA';
  const rows = [{
    youtubeId: id, tab: 'shorts', title: 'S12 YeonJi 연지 | SecretBase season2', artistNames: saved,
    unitIds: [7], memberBadges: [{ name: saved, hasSymbol: true, image: '/symbol.png', artistId: 12 }]
  }];
  const picker = mode => '<div class="ar-field">소속 유닛<div class="unit-checks" data-unit-checks>' +
    '<label class="unit-chip"><input type="checkbox" name="unitIds" value="7" data-members="' + first + ',' + second +
    '" data-formation-date="2025-01-01"><span>Acid Angel from Asia</span></label></div></div>' +
    '<div class="ar-picker-meta"><span data-picker-count></span><span class="ar-picker-meta-actions">' +
    '<button type="button" class="ar-text-btn" data-picker-all>전원</button>' +
    '<button type="button" class="ar-text-btn" data-picker-clear>모두 해제</button></span></div>' +
    '<div class="member-portrait-picker" id="media-' + mode + '-picker">' + names.map(name =>
    '<button type="button" class="mpp-item" data-value="' + name + '">' + name + '</button>').join('') +
    '</div><div data-artist-tags><div data-artist-chips></div></div>' +
    '<div data-artist-inputs></div>' + suggestionMarkup;
  const fixture = html
    .replaceAll(JSON.stringify(videos), JSON.stringify(rows))
    .replace('name="tab" value="all"', 'name="tab" value="shorts"')
    .replace('<div class="ar-detail-members" id="ytModalMembers"></div>',
      '<div class="media-player-cast-head"><p class="ar-detail-kicker">출연 멤버</p>' +
      '<button type="button" class="site-btn site-btn--secondary site-btn--sm media-player-cast-edit" id="ytModalCastEdit" data-admin-only>멤버 수정</button></div>' +
      '<div class="ar-detail-members" id="ytModalMembers"></div>')
    .replace('<form id="mediaEditForm" method="post">', '<form class="ar-dialog-panel" id="mediaEditForm" method="post">' +
      '<div class="ar-dialog-body"><input name="title" id="mediaEditTitle">' + picker('edit') + '</div>')
    .replace('<input id="mediaAddTitle" name="title" value="외부 영상">',
      '<input id="mediaAddTitle" name="title"><input id="mediaAddUrl" name="youtubeId">' +
      '<input id="mediaAddDate" type="date" name="publishedOn"><p data-media-status hidden></p>' + picker('add'))
    .replace('<script>' + read('js/media-page.js'), '<script>' + read('js/member-portrait-picker.js') +
      '</script><script>' + read('js/unit-checkbox-group.js') + '</script><script>' + read('js/media-page.js'));
  const saves = [];
  const lookups = [];
  let admin = false;
  let detail = { ...rows[0], unitIds: [7, 88], description: '' };
  let detailGate = null;
  let suggestedNames = [first, second];
  const edit = page.locator('#mediaEditModal');
  const add = page.locator('#mediaAddModal');
  const selected = dialog => dialog.locator('.mpp-item.is-active').allTextContents();
  try {
    await page.route('**/*', async route => {
      const request = route.request();
      const url = new URL(request.url());
      if (url.host !== 'saved-cast.test') return route.fulfill({ status: 204 });
      if (url.pathname.endsWith('/admin/status')) return route.fulfill({ json: { configured: true, admin } });
      if (url.pathname.endsWith('/cast-suggestions/preview')) {
        lookups.push(request.postDataJSON());
        return route.fulfill({ json: { names: suggestedNames, reasons: ['제목에 "유빈"'], confidence: 'high' } });
      }
      if (url.pathname === '/api/media/official/videos/' + id) {
        if (detailGate) await detailGate;
        return route.fulfill(detail ? { json: detail } : { status: 404 });
      }
      if (request.method() === 'POST') {
        const body = request.postDataBuffer().toString('utf8');
        const fields = name => Array.from(body.matchAll(new RegExp('name="' + name + '"\r\n\r\n([^\r\n]*)', 'g')),
          match => match[1]);
        const artists = fields('artistNames');
        const units = fields('unitIds');
        saves.push({ artists, units });
        if (url.pathname.endsWith('/edit')) {
          detail = { ...detail, artistNames: artists.join(','), unitIds: units.filter(Boolean).map(Number),
            memberBadges: artists.map(name => ({ name })) };
        }
        return route.fulfill({ status: 204 });
      }
      if (url.pathname === '/media/official') {
        const currentFixture = fixture.replaceAll(JSON.stringify(rows), JSON.stringify([detail]));
        return route.fulfill({
          contentType: 'text/html',
          body: admin ? currentFixture : currentFixture.replace(' media-page site-admin-enabled"', ' media-page"')
        });
      }
      return route.fulfill({ json: [] });
    });
    await page.goto('https://saved-cast.test/media/official?tab=shorts');
    const openPlayer = () => page.evaluate(youtubeId => {
      const trigger = document.createElement('a');
      trigger.dataset.ytid = youtubeId;
      trigger.dataset.siteTarget = '#ytModal';
      document.body.append(trigger);
      trigger.click();
    }, id);
    await page.evaluate(() => window.SiteAdmin.refresh());
    const chips = page.locator('#ytModalMembers .unit-member-chip');
    await openPlayer();
    await chips.first().waitFor();
    assert.equal(await chips.count(), 1);
    assert.equal(await chips.first().getAttribute('title'), saved);
    await page.locator('#ytModalUnit').getByText('Acid Angel from Asia').waitFor();
    assert.deepEqual(lookups, []);
    await page.evaluate(() => window.SiteUi.modal(document.getElementById('ytModal')).hide());
    await page.locator('#ytModal').waitFor({ state: 'hidden' });
    admin = true;
    await page.evaluate(() => window.SiteAdmin.refresh());
    await page.locator('body.site-admin-enabled').waitFor();
    await openPlayer();
    assert.equal(await chips.count(), 1);
    assert.deepEqual(lookups, []);
    assert.equal(await page.locator('#ytModalEdit').isVisible(), true);
    assert.equal(await page.locator('#ytModalCastEdit').isVisible(), true);
    await page.locator('#ytModalCastEdit').click();
    const suggestions = edit.locator('[data-edit-member-suggestions]');
    await suggestions.waitFor();
    assert.equal(await suggestions.evaluate(el => el.open), true);
    assert.deepEqual(await selected(edit), [saved]);
    assert.equal(await edit.getByRole('checkbox', { name: 'Acid Angel from Asia' }).isChecked(), true);
    assert.deepEqual(await edit.locator('form').evaluate(form => new FormData(form).getAll('unitIds')), ['7', '88']);
    assert.equal(lookups.length, 1);
    const firstBtn = suggestions.getByRole('button', { name: first });
    assert.ok((await firstBtn.boundingBox()).height >= 44);
    assert.equal(await firstBtn.getAttribute('aria-pressed'), 'false');
    const allBtnBox = await edit.getByRole('button', { name: '전원' }).boundingBox();
    const clearBtnBox = await edit.getByRole('button', { name: '모두 해제' }).boundingBox();
    assert.ok(Math.abs(allBtnBox.y - clearBtnBox.y) < 4, '전원·모두 해제 버튼은 같은 줄에 있어야 합니다');
    await edit.locator('.ar-dialog-panel').screenshot({ path: path.join(artifactDir, 'media-edit-saved-cast-390.png') });
    await firstBtn.click();
    assert.deepEqual(await selected(edit), [saved, first]);
    assert.equal(await firstBtn.getAttribute('aria-pressed'), 'true');
    await firstBtn.click();
    assert.deepEqual(await selected(edit), [saved]);
    assert.equal(await firstBtn.getAttribute('aria-pressed'), 'false');
    await edit.getByRole('button', { name: '전원' }).click();
    assert.deepEqual(await selected(edit), names);
    await edit.getByRole('button', { name: '모두 해제' }).click();
    assert.deepEqual(await selected(edit), []);
    await edit.getByRole('button', { name: '저장' }).click();
    await edit.waitFor({ state: 'hidden' });
    assert.deepEqual(saves[0], { artists: [], units: [''] });

    await page.locator('#mediaAddOpen').click();
    await add.locator('#mediaAddDate').fill('2024-12-31');
    await add.locator('#mediaAddTitle').fill('유빈 하연');
    const addSuggestions = add.locator('[data-edit-member-suggestions]');
    await addSuggestions.waitFor();
    assert.deepEqual(await selected(add), [first, second]);
    assert.equal(await addSuggestions.evaluate(el => el.open), false);
    const addUnit = add.getByRole('checkbox', { name: 'Acid Angel from Asia' });
    assert.equal(await addUnit.isChecked(), false);
    await add.locator('#mediaAddDate').fill('2025-01-01');
    await add.locator('[data-unit-checks] input:checked').waitFor();
    await add.getByRole('button', { name: '모두 해제' }).click();
    assert.equal(await addSuggestions.evaluate(el => el.open), true);
    const updated = page.waitForResponse(response => response.url().endsWith('/cast-suggestions/preview'));
    await add.locator('#mediaAddTitle').fill('다른 제목');
    await (await updated).finished();
    assert.deepEqual(await selected(add), []);
    await addUnit.check();
    assert.deepEqual(await selected(add), [first, second]);
    await add.locator('[data-artist-chips]').getByRole('button', { name: first + ' 선택 해제' }).click();
    assert.equal(await addUnit.isChecked(), true);
    await add.locator('#mediaAddUrl').fill(id);
    await page.evaluate(() => { window.SiteFeedback.confirm = async () => true; });
    await add.getByRole('button', { name: '저장' }).click();
    await add.getByText('영상을 등록했습니다.').waitFor();
    assert.deepEqual(saves[1], { artists: [second], units: ['7'] });
    await page.keyboard.press('Escape');
    await add.waitFor({ state: 'hidden' });

    // Unit-only video with empty cast still renders unit badge in player modal after save.
    await openPlayer();
    await page.locator('#ytModalEdit').click();
    await edit.waitFor();
    await edit.getByRole('button', { name: '모두 해제' }).click();
    await edit.getByRole('checkbox', { name: 'Acid Angel from Asia' }).check();
    await edit.locator('.mpp-item[data-value="' + first + '"]').click();
    await edit.locator('.mpp-item[data-value="' + second + '"]').click();
    assert.deepEqual(await selected(edit), []);
    assert.equal(await edit.getByRole('checkbox', { name: 'Acid Angel from Asia' }).isChecked(), true);
    await edit.getByRole('button', { name: '저장' }).click();
    await edit.waitFor({ state: 'hidden' });
    assert.deepEqual(saves[2], { artists: [], units: ['7'] });
    admin = false;
    await page.evaluate(() => window.SiteAdmin.refresh());
    await page.waitForFunction(() => !document.body.classList.contains('site-admin-enabled'));
    await openPlayer();
    await page.locator('#ytModalCast').waitFor({ state: 'visible' });
    assert.equal(await chips.count(), 0);
    await page.locator('#ytModalUnit').getByText('Acid Angel from Asia').waitFor();
    await page.evaluate(() => window.SiteUi.modal(document.getElementById('ytModal')).hide());
    await page.locator('#ytModal').waitFor({ state: 'hidden' });
    admin = true;
    await page.evaluate(() => window.SiteAdmin.refresh());
    await page.locator('body.site-admin-enabled').waitFor();

    // Unlisted artist name is preserved when saving without clearing cast.
    detail = { ...rows[0], artistNames: saved + ',목록밖멤버', unitIds: [7, 88], description: '' };
    await openPlayer();
    await page.locator('#ytModalEdit').click();
    await edit.waitFor();
    await edit.getByRole('button', { name: '저장' }).click();
    await edit.waitFor({ state: 'hidden' });
    assert.deepEqual(saves[3], { artists: [saved, '목록밖멤버'], units: ['7', '88'] });

    // Opening another modal while fetchVideoDetails is pending cancels the stale edit open.
    let releaseDetail;
    detailGate = new Promise(resolve => { releaseDetail = resolve; });
    await openPlayer();
    await page.locator('#ytModalEdit').click();
    await page.locator('#mediaAddOpen').click();
    await add.waitFor();
    releaseDetail();
    detailGate = null;
    await page.waitForTimeout(100);
    assert.equal(await edit.isHidden(), true);
    assert.equal(await add.isVisible(), true);
    await page.keyboard.press('Escape');
    await add.waitFor({ state: 'hidden' });

    // A video deleted in the meantime reports itself instead of opening an empty edit form.
    detail = null;
    await page.evaluate(() => { window.SiteFeedback.alert = message => { window.editAlert = message; }; });
    await openPlayer();
    await page.locator('#ytModalEdit').click();
    await page.waitForFunction(() => window.editAlert === '삭제되었거나 찾을 수 없는 영상입니다.');
    assert.equal(await edit.isHidden(), true);
  } finally {
    await page.close();
  }
}

async function verifyMediaPlayerAndTitle(browser, artifactDir) {
  const page = await browser.newPage({ viewport: { width: 390, height: 844 } });
  const template = fs.readFileSync(path.join(staticRoot, '../templates/archive/media.mustache'), 'utf8');
  const titleField = template.match(/<div class="ar-field">\s*<label for="mediaEditTitle">[\s\S]*?<\/div>/)[0];
  const fixture = html
    .replace('<form id="mediaEditForm" method="post">', '<form class="ar-dialog-panel" id="mediaEditForm" method="post">' +
      '<div class="ar-dialog-body">' + titleField + '<p data-media-status role="status"></p></div>')
    .replace('<input id="mediaAddTitle"', '<input id="mediaAddUrl" name="youtubeId"><p data-media-status></p><input id="mediaAddTitle"')
    .replace(JSON.stringify(videos), JSON.stringify([...videos, { youtubeId: 'short000001', tab: 'shorts', title: '쇼츠' }]));
  let loads = 0;
  let blocked = false;
  const saves = [];
  try {
    await page.route('**/*', route => {
      const req = route.request();
      const url = new URL(req.url());
      if (url.href === 'https://www.youtube.com/iframe_api') {
        loads++;
        if (blocked) return route.abort();
        return route.fulfill({ contentType: 'application/javascript', body: 'window.calls = [];' +
          'window.YT = {Player: class {constructor(frame, options) {window.player = this; options.events.onReady({target:this})}' +
          'setVolume(n) {calls.push(n)} playVideo() {calls.push("play")} loadVideoById(id) {calls.push(id)} stopVideo() {}}};' +
          'window.onYouTubeIframeAPIReady();' });
      }
      if (url.host !== 'player.test') return route.fulfill({ status: 204 });
      if (req.method() === 'POST') {
        saves.push(req.postData());
        return route.fulfill({ status: 204 });
      }
      if (url.pathname.endsWith('/resolve')) {
        return route.fulfill({ json: url.searchParams.get('urlOrId') === 'short000001'
          ? { ok: true, title: 'Fetched title' } : { ok: false, youtubeId: 'WK2zXhyFK3E', title: '' } });
      }
      if (url.pathname.endsWith('/admin/status')) return route.fulfill({ json: { configured: true, admin: true } });
      if (url.pathname === '/media/official') return route.fulfill({ contentType: 'text/html', body: fixture });
      return route.fulfill({ json: [] });
    });
    const open = id => page.evaluate(id => {
      const trigger = document.createElement('a');
      trigger.dataset.ytid = id;
      trigger.dataset.siteTarget = '#ytModal';
      document.body.append(trigger);
      trigger.click();
    }, id);
    await page.goto('https://player.test/media/official');
    assert.equal(loads, 0);
    await open('vid000');
    await page.waitForFunction(() => window.calls?.includes('play'));
    assert.match(await page.locator('#ytPlayer').getAttribute('src'), /enablejsapi=1/);
    assert.deepEqual(await page.evaluate(() => window.calls), [15, 'play']);
    await page.evaluate(() => window.player.setVolume(65));
    await open('vid001');
    assert.deepEqual(await page.evaluate(() => window.calls), [15, 'play', 65, 'vid001']);
    await page.evaluate(() => window.SiteUi.modal(document.getElementById('ytModal')).hide());
    await page.locator('#ytModal').waitFor({ state: 'hidden' });
    await open('short000001');
    assert.deepEqual(await page.evaluate(() => window.calls), [15, 'play', 65, 'vid001', 15, 'short000001']);
    assert.equal(loads, 1);
    await page.locator('#ytModalEdit').click();
    await page.locator('#mediaEditFetch').click();
    await page.waitForFunction(() => document.querySelector('#mediaEditTitle').value === 'Fetched title');
    assert.equal(saves.length, 0);
    await page.locator('#mediaEditForm').screenshot({ path: path.join(artifactDir, 'media-edit-title-mobile.png') });
    await page.locator('#mediaEditForm button[type=submit]').click();
    await page.locator('#mediaEditModal').waitFor({ state: 'hidden' });
    assert.match(saves[0], /Fetched title/);
    await page.locator('#mediaAddOpen').click();
    const link = 'https://www.youtube.com/watch?v=WK2zXhyFK3E&feature=youtu.be';
    await page.locator('#mediaAddUrl').fill(link);
    await page.locator('#mediaAddTitle').fill(link);
    await page.locator('#mediaAddForm button[type=submit]').click();
    await page.locator('#mediaAddForm').getByText(/제목을 직접 입력하세요/).waitFor();
    assert.equal(saves.length, 1);
    blocked = true;
    await page.reload();
    await open('vid000');
    await page.waitForFunction(() => !document.querySelector('script[src*="iframe_api"]'));
    assert.match(await page.locator('#ytPlayer').getAttribute('src'), /youtube\.com\/embed\/vid000/);
    await open('vid001');
    assert.match(await page.locator('#ytPlayer').getAttribute('src'), /youtube\.com\/embed\/vid001/);
    assert.equal(loads, 2, 'the blocked API is requested only once on the reloaded page');
  } finally {
    await page.close();
  }
}

async function verifyLiveListing(browser) {
  const admin = await browser.newPage({ viewport: { width: 390, height: 844 } });
  const visitor = await browser.newPage({ viewport: { width: 1280, height: 800 } });
  let revision = '1';
  let title = '기존 시그널';
  let releaseSlow;
  const slowResponse = new Promise((resolve) => { releaseSlow = resolve; });
  let documents = 0;
  try {
    for (const page of [admin, visitor]) {
      await page.route('**/*', async (route) => {
        const request = route.request();
        const url = new URL(request.url());
        if (url.host !== 'live-media.test') return route.fulfill({ status: 204 });
        if (url.pathname.endsWith('/catalog-revision')) return route.fulfill({ json: { revision } });
        if (url.pathname.startsWith('/api/')) return route.fulfill({ json: {} });
        if (url.pathname.endsWith('/new') && request.method() === 'POST') {
          revision = '2';
          title = '새 시그널';
          return route.fulfill({ status: 204 });
        }
        if (url.pathname !== '/media/official') return route.fulfill({ status: 204 });
        if (request.isNavigationRequest()) documents++;
        const tab = url.searchParams.get('tab') || 'all';
        const era = url.searchParams.get('era');
        const scope = tab === 'mv' ? 'MV 목록' : era ? '도쿄 HAUS 목록' : tab === 'signal' ? 'SIGNAL 전체' : '미디어 전체';
        const link = (key, label, sub = null) => {
          const trigger = key === 'signal' && sub === null;
          const current = key === tab && (sub === null || sub === (era || ''));
          return `<a class="site-section-tab" href="/media/official?tab=${key}${sub ? '&amp;era=' + sub : ''}" ${current ? 'aria-current="page"' : ''} ${trigger ? 'data-media-subtab-trigger aria-expanded="false"' : ''} ${trigger && current ? 'aria-controls="mediaSubtabMenu"' : ''}>${label}</a>`;
        };
        const tabs = `<div class="media-tab-bar"><nav class="site-section-tabs media-tabs">${link('all', '전체')}${link('mv', 'MV')}${link('signal', 'SIGNAL')}</nav>` +
          (tab === 'signal' ? `<div class="header-dropdown media-subtabs" id="mediaSubtabMenu" hidden>${link('signal', '전체', '')}${link('signal', '도쿄 HAUS', 'allHaus')}${link('signal', '가평 HAUS', 'gapyeong')}${link('signal', '기타', 'other')}</div>` : '') + '</div>';
        const eras = url.searchParams.getAll('era').map(key => `<input type="hidden" name="era" value="${key}">`).join('');
        const query = url.searchParams.get('q') || '';
        const from = url.searchParams.get('from') || '';
        const oldest = url.searchParams.get('sort') === 'oldest';
        const body = html.replace('<main class="media-shell">', `<main class="media-shell" data-catalog-revision="${revision}" data-current-page="1">`)
          .replace('<section class="media-filters">', '<section class="media-filters">' + tabs)
          .replace('<input type="hidden" name="tab" value="all">',
            `<input type="hidden" name="tab" value="${tab}">${eras}<input name="q" value="${query}">` +
            `<a class="ar-reset" href="/media/official?tab=${tab}" ${era || query || oldest ? '' : 'hidden'}>초기화</a>`)
          .replace('<option value="oldest">', oldest ? '<option value="oldest" selected>' : '<option value="oldest">')
          .replace('name="from" value=""', `name="from" value="${from}"`)
          .replace('class="ar-date-filter"', from ? 'class="ar-date-filter is-filtered"' : 'class="ar-date-filter"')
          .replace('>전체 기간</span>', `>${from || '전체 기간'}</span>`)
          .replace('<h2>유튜브 아카이브</h2>', `<h2>${scope}</h2><p class="live-listing-title">${title}</p>`);
        if (tab === 'mv' && url.searchParams.has('partial')) await slowResponse;
        return route.fulfill({ contentType: 'text/html', body }).catch(() => {});
      });
    }
    await visitor.clock.install();
    await visitor.goto('https://live-media.test/media/official?tab=signal&era=allHaus');
    await admin.goto('https://live-media.test/media/official');
    const pendingMv = admin.waitForRequest((request) => request.url().includes('tab=mv'));
    await admin.getByRole('link', { name: 'MV', exact: true }).click();
    await pendingMv;
    await admin.getByRole('link', { name: 'SIGNAL', exact: true }).click();
    await admin.getByRole('heading', { name: 'SIGNAL 전체' }).waitFor();
    releaseSlow();
    await admin.getByRole('link', { name: '도쿄 HAUS' }).click();
    await admin.getByRole('heading', { name: '도쿄 HAUS 목록' }).waitFor();
    assert.equal(await admin.locator('#mediaSubtabMenu:not([hidden])').count(), 1);
    await admin.goBack();
    await admin.getByRole('heading', { name: 'SIGNAL 전체' }).waitFor();
    await admin.goForward();
    await admin.getByRole('heading', { name: '도쿄 HAUS 목록' }).waitFor();
    assert.equal(documents, 2);

    await admin.locator('nav.media-tabs [aria-current]').click();
    await admin.getByRole('link', { name: '가평 HAUS' }).click();
    await admin.waitForURL(/era=gapyeong/);
    await admin.locator('#mediaFilterForm [name=q]').fill('SIGNAL');
    await admin.locator('#mediaFilterForm .ar-sort-trigger').click();
    await admin.locator('#mediaFilterForm .ar-sort-option[data-value=oldest]').click();
    await admin.waitForURL(/sort=oldest/);
    await admin.locator('#mediaFilterForm [name=from]').evaluate(input => {
      input.value = '2026-10-01';
      input.dispatchEvent(new Event('change', { bubbles: true }));
    });
    await admin.waitForURL(/from=2026-10-01/);
    const dateLabel = admin.locator('#mediaFilterForm [data-date-toggle] .truncate');
    assert.equal(await dateLabel.innerText(), '2026-10-01');
    const filtered = admin.url();
    assert.deepEqual(new URL(filtered).searchParams.getAll('era'), ['allHaus', 'gapyeong']);
    await admin.locator('.ar-reset').click();
    await admin.waitForURL('https://live-media.test/media/official?tab=signal');
    assert.equal(await admin.locator('#mediaSubtabMenu').isVisible(), true);
    assert.equal(await admin.locator('#mediaSubtabMenu [aria-current]').innerText(), '전체');
    assert.equal(await admin.locator('#mediaFilterForm [name=era]').count(), 0);
    assert.equal(await admin.locator('#mediaFilterForm [name=q]').inputValue(), '');
    assert.equal(await admin.locator('#mediaSort').inputValue(), 'latest');
    assert.equal(await admin.locator('#mediaFilterForm [name=from]').inputValue(), '');
    assert.equal(await dateLabel.innerText(), '전체 기간');
    assert.equal(await admin.locator('#mediaFilterForm .ar-date-filter.is-filtered').count(), 0);
    await admin.goBack();
    await admin.locator('#mediaSubtabMenu [aria-pressed=true]').first().waitFor({ state: 'attached' });
    assert.equal(admin.url(), filtered);
    assert.equal(await admin.locator('#mediaFilterForm [name=era]').count(), 2);
    assert.equal(await admin.locator('#mediaFilterForm [name=q]').inputValue(), 'SIGNAL');
    assert.equal(await admin.locator('#mediaSort').inputValue(), 'oldest');
    assert.equal(await admin.locator('#mediaFilterForm [name=from]').inputValue(), '2026-10-01');
    assert.equal(await dateLabel.innerText(), '2026-10-01');
    await admin.goForward();
    await admin.getByRole('heading', { name: 'SIGNAL 전체' }).waitFor();
    assert.equal(documents, 2);

    await admin.evaluate(() => {
      window.SiteFeedback.confirm = async () => true;
      const form = document.getElementById('mediaAddForm');
      form.closest('.ar-dialog').hidden = false;
      form.requestSubmit();
    });
    await admin.getByText('새 시그널', { exact: true }).waitFor();
    assert.equal(await visitor.locator('.live-listing-title').textContent(), '기존 시그널');
    await visitor.clock.runFor(15_000);
    await visitor.getByText('새 시그널', { exact: true }).waitFor();
    assert.equal(new URL(visitor.url()).searchParams.get('era'), 'allHaus');
    assert.equal(documents, 2);
  } finally {
    releaseSlow();
    await Promise.all([admin.close(), visitor.close()]);
  }
}

function cardDeleteForm(id, tab, title, listPath, message) {
  return read('../templates/partials/media-card-delete.mustache')
    .replace(/\{\{\$confirmation\}\}[\s\S]+?\{\{\/confirmation\}\}/, message)
    .replace(/\{\{#_csrf\}\}[\s\S]+?\{\{\/_csrf\}\}/, '')
    .replaceAll('{{youtubeId}}', id).replaceAll('{{tab}}', tab)
    .replaceAll('{{title}}', title).replaceAll('{{mediaEditReturnTo}}', listPath.replaceAll('&', '&amp;'));
}

async function verifyMediaSearchDisclosure(browser) {
  const page = await browser.newPage({ viewport: { width: 390, height: 844 } });
  const listing = html.replace('</style>', () => read('css/search-control.css') + '</style>')
    .replace('class="ar-filters" id="mediaFilterForm"', 'class="ar-filters ar-toolbar" id="mediaFilterForm"')
    .replace('<input type="hidden" name="tab" value="all">', '<input type="hidden" name="tab" value="all">' +
      '<div class="ar-search-row media-filter-search">' +
      '<details class="media-search-disclosure"><summary class="site-btn">영상 검색</summary>' +
      '<div class="search-control"><input class="search-control__input" type="search" name="q" aria-label="영상 제목 검색"></div></details>' +
      '<a class="site-btn ar-reset" href="/media/official" hidden>초기화</a></div>');
  try {
    await page.route('**/*', async (route) => {
      if (new URL(route.request().url()).pathname === '/media/official') {
        return route.fulfill({ contentType: 'text/html', body: listing });
      }
      return route.fulfill({ status: 204 });
    });
    await page.goto('https://media-search.test/media/official');
    const summary = page.locator('.media-search-disclosure summary');
    const search = page.getByRole('searchbox', { name: '영상 제목 검색', includeHidden: true });
    await search.waitFor({ state: 'hidden' });
    await summary.press('Enter');
    await search.waitFor();
    await search.fill('tripleS');
    await page.waitForURL(/q=tripleS/);
    await summary.click();
    await search.waitFor({ state: 'hidden' });
    await summary.click();
    assert.equal(await search.inputValue(), 'tripleS');
    await page.setViewportSize({ width: 1195, height: 678 });
    const searchRow = page.locator('.media-filter-search');
    const searchControl = searchRow.locator('.search-control');
    await search.waitFor();
    await page.waitForFunction(() => {
      const summary = document.querySelector('.media-search-disclosure summary');
      return summary && getComputedStyle(summary).display === 'none';
    });
    const rowBox = await searchRow.boundingBox();
    const field = await searchControl.boundingBox();
    const centerY = (box) => box.y + box.height / 2;
    assert.ok(Math.abs(field.x - rowBox.x) < 8 && Math.abs(centerY(field) - centerY(rowBox)) < 8,
      `desktop search input should fill the row without a toggle (${JSON.stringify({ rowBox, field })})`);
    const reset = searchRow.locator('.ar-reset');
    await reset.evaluate(node => { node.hidden = false; });
    const [controlBox, resetBox] = await Promise.all([searchControl, reset].map(node => node.boundingBox()));
    assert.ok(controlBox.x + controlBox.width <= resetBox.x && resetBox.x - controlBox.x - controlBox.width < 16);
    assert.ok(Math.abs(centerY(resetBox) - centerY(field)) < 8);
    await search.press('Escape');
    await search.waitFor();
    assert.equal(await search.evaluate((node) => getComputedStyle(node).display !== 'none'), true);
  } finally {
    await page.close();
  }
}

async function verifyLongFormDelete(browser, artifactDir) {
  const page = await browser.newPage({ viewport: { width: 390, height: 844 } });
  const id = '0RtEjnwfnPI';
  const listPath = '/media/official?tab=contents&sub=clip&q=test&sort=oldest&page=2&cols=5';
  const origin = 'https://long-delete.test';
  const form = cardDeleteForm(id, 'contents', '테스트 영상', listPath, '이 영상을 삭제하시겠습니까?');
  const pattern = /<article class="media-card">[\s\S]+?<\/article>/;
  const listing = html.replace(pattern, (card) => card
    .replace(/(<div class="media-card__foot">[\s\S]+?)(<\/div>)/,
      '$1<div class="ar-actions media-card__actions" data-admin-only>' +
      '<button class="site-btn site-btn--primary site-btn--sm media-card__edit" type="button">수정</button>' +
      form + '</div>$2'))
    .replace('<main class="media-shell">', '<main class="media-shell" data-current-page="2">')
    .replace('class="media-grid" data-cols="3"', 'class="media-grid" data-cols="5"')
    .replace('</style>', '.media-shell { padding-top: 620px; } body { min-height: 2200px; }</style>')
    .replace('<section class="media-filters">', '<section class="media-filters">' +
      '<nav class="site-section-tabs media-tabs"><a aria-current="page">기타 콘텐츠</a></nav>')
    .replace('<input type="hidden" name="tab" value="all">',
      '<input type="hidden" name="tab" value="contents"><input type="hidden" name="sub" value="clip">' +
      '<input type="hidden" name="cols" value="5"><input name="q" value="test">');
  let deleted = false;
  let documents = 0;
  const posts = [];
  const refreshes = [];
  try {
    await page.route('**/*', async (route) => {
      const request = route.request();
      const url = new URL(request.url());
      if (url.origin !== origin) return route.fulfill({ status: 204 });
      if (url.pathname.endsWith('/admin/status')) return route.fulfill({ json: { configured: true, admin: true } });
      if (url.pathname === '/media/official/' + id + '/delete') {
        assert.equal(request.method(), 'POST');
        assert.equal(request.headers()['x-requested-with'], 'XMLHttpRequest');
        posts.push(request.postData() || '');
        if (posts.length === 1) return route.fulfill({ status: 500 });
        deleted = true;
        return route.fulfill({ status: 204 });
      }
      if (url.pathname !== '/media/official') return route.fulfill({ status: 204 });
      if (request.isNavigationRequest()) documents++;
      else if (url.searchParams.has('partial')) refreshes.push([url, request.headers()]);
      const body = deleted ? listing.replace(pattern, '<article class="media-card"><a href="/media/official/nextvideo01">' +
        '다음 영상</a></article>') : listing;
      return route.fulfill({ contentType: 'text/html', body });
    });
    await page.goto(origin + listPath);
    const deleteButton = page.getByRole('button', { name: '테스트 영상 삭제' });
    await deleteButton.waitFor();
    await page.locator('.media-card').screenshot({ path: path.join(artifactDir, 'long-form-delete-mobile.png') });
    await page.setViewportSize({ width: 1440, height: 900 });
    const foot = page.locator('.media-card__foot');
    await foot.evaluate(node => {
      node.querySelector('.media-card__views').textContent = '조회수 1,234,567';
      node.querySelector('.media-card__meta').insertAdjacentHTML('beforeend', '<span class="media-card__date">2026.12.19</span>');
    });
    for (const cols of ['3', '4', '5']) {
      await page.locator('.media-grid').evaluate((grid, value) => { grid.dataset.cols = value; }, cols);
      await foot.scrollIntoViewIfNeeded();
      const sizes = await foot.evaluate(node => {
        const button = node.querySelector('button');
        return [node.scrollWidth <= node.clientWidth, getComputedStyle(button).fontSize,
          button.offsetHeight, node.querySelector('form button').offsetHeight];
      });
      assert.deepEqual(sizes, cols === '3' ? [true, '12px', 32, 32] : [true, '11px', 26, 26]);
    }
    await page.setViewportSize({ width: 961, height: 900 });
    assert.ok(await foot.evaluate(node => {
      const actions = node.querySelector('.media-card__actions').getBoundingClientRect();
      const views = node.querySelector('.media-card__views').getBoundingClientRect();
      return actions.left >= views.right || actions.top >= views.bottom;
    }));
    await page.setViewportSize({ width: 390, height: 844 });
    await page.evaluate(() => {
      document.querySelector('nav.media-tabs').dataset.retained = 'true';
    });
    await deleteButton.scrollIntoViewIfNeeded();
    const scroll = await page.evaluate(() => window.scrollY);
    assert.ok(scroll > 0);
    await deleteButton.click();
    await page.getByRole('button', { name: '취소', exact: true }).click();
    assert.equal(posts.length, 0);

    await deleteButton.click();
    await page.getByRole('button', { name: '삭제', exact: true }).click();
    await page.getByText('영상을 삭제하지 못했습니다.').waitFor();
    await page.getByRole('button', { name: '확인', exact: true }).click();
    assert.ok(await deleteButton.isVisible());
    assert.equal(refreshes.length, 0);

    await deleteButton.click();
    await page.getByRole('button', { name: '삭제', exact: true }).click();
    await page.getByRole('link', { name: '다음 영상' }).waitFor();
    assert.equal(await deleteButton.count(), 0);
    assert.equal(posts.length, 2);
    assert.ok(posts[1].includes('name="returnTo"\r\n\r\n' + listPath + '\r\n'));
    assert.ok(posts[1].includes('name="tab"\r\n\r\ncontents\r\n'));
    assert.equal(refreshes.length, 1);
    assert.equal(refreshes[0][0].pathname + refreshes[0][0].search, listPath + '&partial=1');
    assert.equal(refreshes[0][1]['x-media-keep-page'], '1');
    assert.equal(documents, 1);
    assert.equal(page.url(), origin + listPath);
    assert.equal(await page.locator('nav.media-tabs').getAttribute('data-retained'), 'true');
    assert.equal(await page.evaluate(() => window.scrollY), scroll);
    await page.waitForFunction(() => document.activeElement.textContent === '다음 영상');
  } finally {
    await page.close();
  }
}

async function verifyShortsDelete(browser, artifactDir) {
  const page = await browser.newPage({ viewport: { width: 390, height: 844 } });
  const id = 'qdQ6RN_aOO4';
  const listPath = '/media/official?tab=shorts&shortsCategory=challenge&sort=oldest';
  const form = cardDeleteForm(id, 'shorts', '테스트 쇼츠', listPath, '이 쇼츠를 삭제하시겠습니까?');
  const shortVideo = {
    ...videos[0], youtubeId: id, tab: 'shorts', tabLabel: 'Shorts & 릴스', subsectionLabel: '챌린지',
    title: 'tripleS 챌린지', linkedHeading: '', publishedOn: '2026-11-22', publishedLabel: '2026.11.22',
    memberBadges: [{ name: '김유연', artistId: 5, color: '#ffde00', hasSymbol: true, image: '/symbol.png', portrait: '/portrait-a.png' }]
  };
  const card = /(<section class="media-shorts is-preview">[\s\S]*?)(    <\/article>)/;
  const listing = html.replace(card, '$1<div class="media-short__actions" data-admin-only>' +
    '<button class="site-btn site-btn--primary site-btn--sm" type="button">수정</button>' + form + '</div>$2')
    .replace(JSON.stringify(videos), JSON.stringify([...videos, shortVideo]))
    .replace('class="media-short__open"', `class="media-short__open" data-site-target="#ytModal" data-ytid="${id}"`)
    .replace('</style>', '.media-shell { padding-top: 650px; } body { min-height: 2400px; }</style>')
    .replace('<input type="hidden" name="tab" value="all">',
      '<input type="hidden" name="tab" value="shorts"><input type="hidden" name="shortsCategory" value="challenge">');
  let deleted = false;
  let documents = 0;
  const posts = [];
  const edits = [];
  try {
    await page.route('**/*', async (route) => {
      const request = route.request();
      const url = new URL(request.url());
      if (url.host !== 'shorts-delete.test') return route.fulfill({ status: 204 });
      if (url.pathname.endsWith('/admin/status')) return route.fulfill({ json: { configured: true, admin: true } });
      if (url.pathname === '/media/official/' + id + '/delete') {
        assert.equal(request.method(), 'POST');
        assert.equal(request.headers()['x-requested-with'], 'XMLHttpRequest');
        posts.push(decodeURIComponent(request.postData() || ''));
        deleted = true;
        return route.fulfill({ status: 204 });
      }
      if (url.pathname === '/media/official/' + id + '/edit') {
        assert.equal(request.method(), 'POST');
        edits.push(decodeURIComponent(request.postData() || ''));
        return route.fulfill({ status: 204 });
      }
      if (url.pathname !== '/media/official') return route.fulfill({ status: 204 });
      if (request.isNavigationRequest()) documents++;
      return route.fulfill({ contentType: 'text/html', body: deleted
        ? listing.replace(/<article class="media-short">[\s\S]+?<\/article>/, '<p>등록된 영상이 없습니다.</p>')
        : listing });
    });
    await page.goto('https://shorts-delete.test' + listPath);
    const deleteButton = page.getByRole('button', { name: '테스트 쇼츠 삭제' });
    await deleteButton.waitFor();
    await page.locator('.media-shorts').screenshot({ path: path.join(artifactDir, 'shorts-delete-mobile.png') });
    const kind = page.locator('.media-short__kind');
    assert.deepEqual(await kind.locator('span').allTextContents(), ['Shorts & 릴스', '챌린지']);
    assert.equal(await kind.evaluate((node) => getComputedStyle(node).display), 'block');
    const titleBox = await page.locator('.media-short__caption strong').boundingBox();
    const kindBox = await kind.boundingBox();
    const cardKind = await page.locator('.media-card .media-card__kind').evaluate((node) => {
      const style = getComputedStyle(node);
      return { color: style.color, size: style.fontSize, weight: style.fontWeight, align: style.textAlign };
    });
    const shortKind = await kind.evaluate((node) => {
      const style = getComputedStyle(node);
      return { color: style.color, size: style.fontSize, weight: style.fontWeight, align: style.textAlign };
    });
    assert.deepEqual(shortKind, cardKind);
    assert.ok(kindBox.y + kindBox.height <= titleBox.y + 2, 'shorts tab label sits above the title');
    assert.ok(Math.abs(kindBox.x - titleBox.x) < 2, 'shorts tab label lines up with the title');
    await page.setViewportSize({ width: 1280, height: 900 });
    await page.locator('.media-short').screenshot({ path: path.join(artifactDir, 'shorts-kind-desktop.png') });
    await page.setViewportSize({ width: 390, height: 844 });
    await deleteButton.click();
    await page.getByRole('button', { name: '취소', exact: true }).click();
    assert.equal(posts.length, 0);

    const opener = page.locator('.media-short__open');
    const player = page.locator('#ytModal');
    const edit = page.locator('#mediaEditModal');
    await opener.scrollIntoViewIfNeeded();
    const openingScroll = await page.evaluate(() => window.scrollY);
    assert.ok(openingScroll > 0);
    await page.evaluate(() => { document.getElementById('mediaFilterForm').elements.tab.value = 'all'; });
    await opener.click();
    await player.waitFor();
    assert.equal(await player.evaluate(modal => modal.classList.contains('is-shorts-tab-player')), false);
    assert.deepEqual(await player.locator('#ytModalKind > span').allTextContents(), ['Shorts & 릴스', '챌린지']);
    await page.evaluate(() => window.SiteUi.modal(document.getElementById('ytModal')).hide());
    await player.waitFor({ state: 'hidden' });
    await page.evaluate(() => { document.getElementById('mediaFilterForm').elements.tab.value = 'shorts'; });
    await opener.click();
    await player.waitFor();
    assert.ok(await player.evaluate(modal => modal.classList.contains('is-shorts-tab-player')));
    assert.deepEqual(await player.locator('#ytModalKind > span').allTextContents(), ['Shorts & 릴스', '챌린지']);
    assert.equal(await player.locator('#ytModalDate').textContent(), '2026/11/22');
    assert.equal(await player.locator('#ytModalDate').getAttribute('datetime'), '2026-11-22');
    assert.equal(await player.locator('#ytModalMembers .is-symbol img').getAttribute('src'), '/symbol.png');
    await player.locator('#ytModalUnit').waitFor({ state: 'hidden' });
    assert.equal(await player.locator('#ytModalSource').count(), 0);
    assert.ok(await player.locator('.media-player-summary').evaluate(node => parseFloat(getComputedStyle(node).marginTop) > 0));
    await player.locator('.media-player-summary').screenshot({ path: path.join(artifactDir, 'shorts-summary-mobile.png') });
    const actions = player.locator('.media-player-actions');
    assert.equal(await player.locator('.media-player-detail .media-player-summary + .media-player-actions').count(), 1);
    await actions.getByRole('button', { name: '수정', exact: true }).waitFor();
    await actions.getByRole('button', { name: '삭제', exact: true }).waitFor();
    await player.locator('.media-player-detail').screenshot({ path: path.join(artifactDir, 'shorts-detail-actions-mobile.png') });
    const bounds = await actions.boundingBox();
    assert.ok(bounds.y >= 0 && bounds.y + bounds.height <= page.viewportSize().height);
    await player.screenshot({ path: path.join(artifactDir, 'shorts-detail-actions-mobile.png') });
    await page.evaluate(() => window.scrollTo(0, 5));
    await player.getByRole('button', { name: '수정', exact: true }).click();
    await player.waitFor({ state: 'hidden' });
    await edit.waitFor();
    assert.equal(await page.evaluate(() => window.scrollY), openingScroll);
    await edit.getByRole('button', { name: '저장' }).focus();
    await page.keyboard.press('Tab');
    assert.ok(await edit.getByRole('button', { name: '닫기' }).evaluate(el => document.activeElement === el));
    await page.keyboard.press('Escape');
    await edit.waitFor({ state: 'hidden' });
    assert.ok(await opener.evaluate(el => document.activeElement === el));
    assert.equal(await page.evaluate(() => window.scrollY), openingScroll);
    await opener.click();
    await player.getByRole('button', { name: '수정', exact: true }).click();
    await edit.getByRole('button', { name: '저장' }).click();
    await edit.waitFor({ state: 'hidden' });
    assert.equal(edits.length, 1);
    assert.ok(edits[0].includes(listPath));
    await page.waitForFunction(() => !document.querySelector('#mediaEditForm button[type=submit]').disabled);
    assert.equal(await page.evaluate(() => window.scrollY), openingScroll);

    await opener.click();
    await page.evaluate(() => window.scrollTo(0, 5));
    await player.getByRole('button', { name: '삭제', exact: true }).click();
    await player.waitFor({ state: 'hidden' });
    assert.equal(await page.evaluate(() => window.scrollY), openingScroll);
    await page.getByRole('button', { name: '취소', exact: true }).click();
    assert.equal(posts.length, 0);
    await opener.click();
    await player.getByRole('button', { name: '삭제', exact: true }).click();
    await page.getByRole('button', { name: '삭제', exact: true }).click();
    await deleteButton.waitFor({ state: 'detached' });
    assert.equal(posts.length, 1);
    assert.ok(posts[0].includes(listPath));
    assert.equal(documents, 1);
    assert.equal(page.url(), 'https://shorts-delete.test' + listPath);
  } finally {
    await page.close();
  }
}

async function verifyMediaManagement(browser, artifactDir) {
  const page = await browser.newPage({ viewport: { width: 390, height: 760 }, reducedMotion: 'reduce' });
  const tabs = [
    { key: 'shorts', label: 'Shorts', color: '#00F5D4', subsections: [
      { key: 'challenge', label: '챌린지', color: '#00F5D4' },
      { key: 'preview', label: '미리보기', color: '#FF5A5F' }
    ] },
    { key: 'music', label: '음방', color: '#00F5D4', subsections: [] }
  ];
  const navPath = '/api/media/official/nav';
  const partial = fs.readFileSync(path.resolve(staticRoot, '../templates/partials/ui/tab-manager.mustache'), 'utf8');
  const mediaScript = '<script>' + read('js/media-page.js') + '</script>';
  const posted = [];
  let rejectRegistration = false;
  function fixture() {
    const tabLinks = tabs.map((tab) => `<a class="site-section-tab" href="/media/official?tab=${tab.key}"
      data-media-color="${tab.color}">${tab.label}</a>`).join('');
    const choices = Object.fromEntries(tabs.map((tab) => [tab.key, tab.subsections]));
    return html.replace('</style>', () => read('css/site.css') + read('css/site-tab-manager.css') + '</style>')
      .replace('<section class="media-filters">', '<section class="media-filters"><div class="media-tab-bar"><nav class="media-tabs">' + tabLinks + '</nav></div>')
      .replace('<button type="button" id="mediaAddOpen">', '<button id="mediaNavOpen">탭 관리</button><button type="button" id="mediaAddOpen">')
      .replace('<input id="mediaAddTitle" name="title" value="외부 영상">', `
        <input id="mediaAddUrl" name="youtubeId"><input id="mediaAddTitle" name="title">
        <select id="mediaAddTab" name="tab"><option value="music">음방</option><option value="shorts">Shorts</option></select>
        <label data-subsection-field><select id="mediaAddSub" name="subsection"></select></label>
        <span id="mediaAddStatus" role="status"></span><p data-media-status role="status" hidden></p>`)
      .replace(mediaScript, () => partial + '<script type="application/json" id="mediaNavChoices">' +
        JSON.stringify(choices) + '</script><script>' + read('js/site-tab-manager.js') + '</script>' + mediaScript);
  }
  try {
    await page.route('**/*', async (route) => {
      const req = route.request();
      const url = new URL(req.url());
      if (url.host !== 'media-manager.test') return route.fulfill({ status: 204 });
      if (url.pathname.endsWith('/admin/status')) return route.fulfill({ json: { configured: true, admin: true } });
      if (url.pathname === navPath) return route.fulfill({ json: tabs });
      if (url.pathname.startsWith(navPath + '/tabs')) {
        const rest = url.pathname.slice((navPath + '/tabs').length).split('/').filter(Boolean);
        const siblingList = rest[1] === 'subsections' ? tabs.find((tab) => tab.key === rest[0]).subsections : tabs;
        const key = rest[1] === 'subsections' ? rest[2] : rest[0];
        const index = siblingList.findIndex((row) => row.key === key);
        if (req.method() === 'PUT') {
          Object.assign(siblingList[index], req.postDataJSON());
          return route.fulfill({ json: siblingList[index] });
        }
        if (req.method() === 'DELETE') {
          siblingList.splice(index, 1);
          return route.fulfill({ status: 204 });
        }
        if (url.pathname.endsWith('/move')) {
          const [moved] = siblingList.splice(index, 1);
          siblingList.splice(index + Number(url.searchParams.get('direction')), 0, moved);
        } else if (req.method() === 'POST') {
          const row = { ...req.postDataJSON(), key: 'added' };
          siblingList.push(row);
          return route.fulfill({ json: row });
        }
        return route.fulfill({ json: siblingList });
      }
      if (url.pathname === '/media/official/new') {
        posted.push(decodeURIComponent(req.postData() || ''));
        return route.fulfill({ status: rejectRegistration ? 400 : 204, body: rejectRegistration ? '등록할 수 없습니다.' : '' });
      }
      return route.fulfill({ body: fixture(), contentType: 'text/html' });
    });
    await page.goto('https://media-manager.test/media/official?tab=shorts');
    await page.locator('#mediaNavOpen').click();
    const manager = page.locator('#mediaNavModal[open]');
    const shorts = manager.locator('[data-row-id=shorts]');
    await shorts.locator('[data-manager-child]').waitFor();
    await manager.screenshot({ path: path.join(artifactDir, 'media-tab-manager-mobile.png') });
    const confirm = page.getByRole('alertdialog');
    await shorts.locator('[data-manager-delete]').click();
    await confirm.getByText('「Shorts」 탭을 삭제할까요? 영상은 가장 비슷한 탭이나 기타로 옮겨집니다. 옮길 곳이 없으면 보류함에 남습니다.').waitFor();
    await confirm.screenshot({ path: path.join(artifactDir, 'media-tab-delete-mobile.png') });
    await confirm.getByRole('button', { name: '취소', exact: true }).click();
    await manager.locator('[data-row-id=music] [data-move="-1"]').click();
    await manager.getByText('순서를 바꿨습니다.').waitFor();
    await page.waitForFunction(() => document.querySelector('nav.media-tabs a').textContent.trim() === '음방');
    await shorts.locator('[data-manager-child]').click();
    await manager.getByRole('heading', { name: 'Shorts 속탭 관리' }).waitFor();
    const sub = manager.locator('[data-row-id=challenge]');
    await sub.locator('.u033-view').click();
    await sub.locator('.u033-in').fill('쇼츠 챌린지');
    await sub.locator('.u033-in').press('Enter');
    await sub.getByRole('button', { name: '쇼츠 챌린지 이름 수정' }).waitFor();
    await sub.locator('summary').click();
    await sub.getByRole('button', { name: '#FFB020' }).click();
    await sub.locator('[data-save-color]').click();
    await manager.getByText('배지 색을 저장했습니다.').waitFor();
    assert.equal(tabs[1].subsections[0].color.toUpperCase(), '#FFB020');
    await manager.locator('[data-row-id=preview] [data-move="-1"]').click();
    await manager.getByText('순서를 바꿨습니다.').waitFor();
    await manager.getByRole('textbox', { name: '속탭 이름', exact: true }).fill('새 속탭');
    await manager.locator('.tab-manager-add button[type=submit]').click();
    const added = manager.locator('[data-row-id=added] [data-manager-delete]');
    await added.click();
    await confirm.getByText('「새 속탭」 속탭을 삭제할까요? 영상은 다른 속탭이나 탭으로 옮겨집니다. 옮길 곳이 없으면 상위 탭의 전체에 남습니다.').waitFor();
    await confirm.screenshot({ path: path.join(artifactDir, 'media-subsection-delete-mobile.png') });
    await confirm.getByRole('button', { name: '취소', exact: true }).click();
    await added.click();
    await confirm.getByRole('button', { name: '삭제', exact: true }).click();
    await added.waitFor({ state: 'detached' });
    await manager.getByRole('button', { name: '뒤로', exact: true }).click();
    await shorts.locator('[data-manager-child]').waitFor();
    assert.equal(await shorts.locator('[data-manager-child]').evaluate((node) => node === document.activeElement), true);
    await manager.getByRole('button', { name: '닫기', exact: true }).click();

    await page.locator('#mediaAddOpen').click();
    const form = page.locator('#mediaAddForm');
    await page.evaluate(() => { window.SiteFeedback.confirm = async () => true; });
    assert.equal(await page.evaluate(() => document.activeElement.id), 'mediaAddUrl');
    await form.locator('button[type=submit]').click();
    assert.equal(await form.locator('#mediaAddUrl').getAttribute('aria-invalid'), 'true');
    assert.match(await form.locator('#mediaAddStatus').textContent(), /URL/);
    assert.equal(posted.length, 0);
    await form.locator('button[type=submit]').focus();
    await page.keyboard.press('Tab');
    assert.equal(await page.evaluate(() => document.activeElement.id), 'mediaAddUrl');
    await page.keyboard.press('Shift+Tab');
    assert.ok(await form.locator('button[type=submit]').evaluate(el => el === document.activeElement));
    await page.keyboard.press('Escape');
    assert.ok(await form.isHidden());
    assert.equal(await page.evaluate(() => document.activeElement.id), 'mediaAddOpen');
    await page.locator('#mediaAddOpen').click();
    assert.equal(await form.locator('#mediaAddUrl').getAttribute('aria-invalid'), null);
    await form.locator('#mediaAddTab').selectOption('shorts');
    const subTrigger = form.locator('.media-sub-multi__trigger');
    const subMenu = form.locator('[data-subsection-menu]');
    await subTrigger.click();
    await page.keyboard.press('Escape');
    assert.ok(await subMenu.isHidden());
    assert.ok(await form.isVisible());
    await subTrigger.click();
    await subMenu.getByRole('option', { name: '챌린지' }).click();
    await subMenu.getByRole('option', { name: '미리보기' }).click();
    assert.deepEqual((await form.locator('input[name=subsection]').inputValue()).split(',').sort(), ['challenge', 'preview']);
    const subTriggerText = await subTrigger.textContent();
    assert.ok(subTriggerText.includes('챌린지') && subTriggerText.includes('미리보기'));
    await subMenu.screenshot({ path: path.join(artifactDir, 'media-subsection-multi-mobile.png') });
    await page.setViewportSize({ width: 1280, height: 800 });
    await subTrigger.click();
    await subTrigger.click();
    await subMenu.screenshot({ path: path.join(artifactDir, 'media-subsection-multi.png') });
    await subMenu.getByRole('option', { name: '전체', exact: true }).click();
    assert.equal(await form.locator('input[name=subsection]').inputValue(), '');
    await subMenu.getByRole('option', { name: '챌린지' }).click();
    await page.setViewportSize({ width: 390, height: 760 });
    for (const [id, title] of [['aaaaaaaaaaa', '첫 등록'], ['bbbbbbbbbbb', '두 번째 등록']]) {
      await form.locator('#mediaAddUrl').fill(id);
      await form.locator('#mediaAddTitle').fill(title);
      await form.locator('button[type=submit]').click();
      await form.getByText('영상을 등록했습니다.').waitFor();
      await page.waitForFunction(() => !document.querySelector('#mediaAddForm button[type=submit]').disabled);
      assert.ok(await form.isVisible());
      assert.equal(await form.locator('#mediaAddTab').inputValue(), 'shorts');
      assert.equal(await form.locator('input[name=subsection]').inputValue(), 'challenge');
      assert.equal(await form.locator('#mediaAddUrl').inputValue(), '');
      assert.equal(await form.locator('#mediaAddTitle').inputValue(), '');
    }
    rejectRegistration = true;
    await form.locator('#mediaAddUrl').fill('ccccccccccc');
    await form.locator('#mediaAddTitle').fill('실패 후 입력 유지');
    await form.locator('button[type=submit]').click();
    await form.locator('[data-media-status].is-error').filter({ hasText: '등록할 수 없습니다.' }).waitFor();
    assert.equal(await form.locator('#mediaAddTitle').inputValue(), '실패 후 입력 유지');
    assert.equal(posted.length, 3);
  } finally {
    await page.close();
  }
}

async function verifyAdminToolsAndSelectAll(browser, artifactDir) {
  const page = await browser.newPage({ viewport: { width: 1280, height: 800 } });
  const body = `<!doctype html><html lang="ko"><head><meta charset="utf-8"><style>
${read('css/site-ui.css')}
${read('css/archive-page.css')}
${read('css/site-tab-manager.css')}
${read('css/media-page.css')}
</style></head><body class="site-page media-page site-admin-enabled">
<main class="media-shell" data-media-initial>
  <header class="media-intro"><div class="media-intro__actions">
    <button type="button" class="ar-submit site-btn site-btn--ghost site-btn--sm ar-source-manage" id="mediaNavOpen">탭 관리</button>
    <button type="button" class="ar-submit site-btn site-btn--ghost site-btn--sm ar-source-bulk" id="mediaTabMove" aria-pressed="false">탭 바꾸기</button>
    <button type="button" class="ar-submit site-btn site-btn--ghost site-btn--sm" id="mediaCastOpen">멤버 다중 수정</button>
    <button type="button" class="ar-submit site-btn site-btn--primary site-btn--sm" id="mediaAddOpen">미디어 추가</button>
    <button type="button" class="ar-submit site-btn site-btn--ghost site-btn--sm" id="mediaSocialOpen">릴스·틱톡 업로드</button>
  </div></header>
  <section class="media-filters">
    <div class="media-tab-bar"><nav class="site-section-tabs media-tabs">
      <a class="site-section-tab" href="/media/official?tab=all">전체</a>
      <a class="site-section-tab" href="/media/official?tab=mv" data-media-subtab-trigger>MV</a>
      <a class="site-section-tab" href="/media/official?tab=signal">SIGNAL</a>
    </nav></div>
    <form id="mediaFilterForm"><select id="mediaSort" name="sort"><option value="latest">최신순</option></select></form>
    <div class="media-tab-move" id="mediaTabMoveBar" hidden>
      <p id="mediaTabMoveCount">0개 선택</p>
      <button type="button" class="ar-submit site-btn site-btn--primary site-btn--sm" id="mediaTabMoveAll">전체 선택</button>
      <button type="button" class="ar-submit site-btn site-btn--primary site-btn--sm" id="mediaTabMoveClear">전체 해제</button>
      <select id="mediaTabMoveSelect"></select>
      <button type="button" id="mediaTabMoveApply" disabled>적용</button>
      <button type="button" id="mediaTabMoveCancel">취소</button>
    </div>
  </section>
  <section class="media-archive"><div class="media-archive__head"><h2>유튜브 아카이브</h2>
    <div class="ar-source-tools tab-manager-toolbar" data-media-archive-tools>
      <label class="ar-density media-cols" data-media-cols-filter>
        <select id="mediaArchiveCols" data-media-cols-select aria-label="한 줄에 볼 영상 수, 현재 3줄">
          <option value="3" selected>3줄</option><option value="4">4줄</option><option value="5">5줄</option>
        </select>
      </label>
    </div></div>
    <article class="media-card"><a data-ytid="visible-a">보이는 영상</a></article>
  </section>
  <section class="media-shorts"><div class="media-shorts__head"><h2>Shorts &amp; 릴스</h2>
    <div class="ar-source-tools tab-manager-toolbar" data-media-shorts-tools></div></div>
    <article class="media-short"><a data-ytid="visible-b">보이는 쇼츠</a></article>
    <article class="media-short" style="display:none"><a data-ytid="hidden-c">숨은 쇼츠</a></article>
  </section>
</main>
<script type="application/json" id="mediaNavChoices">{"mv":[{"key":"teaser","label":"티저"}]}</script>
<script>${read('js/media-page.js')}</script>
</body></html>`;
  await page.route('https://media-admin.test/**', (route) => route.fulfill({
    contentType: 'text/html',
    body: new URL(route.request().url()).searchParams.get('tab') === 'shorts'
      ? body.replace(/<section class="media-archive">[\s\S]+?<\/section>/, '')
      : body.replace('<div class="ar-source-tools tab-manager-toolbar" data-media-shorts-tools></div>', '')
  }));
  await page.goto('https://media-admin.test/media/official', { waitUntil: 'load' });
  const archiveTools = page.locator('[data-media-archive-tools]');
  await archiveTools.locator('#mediaTabMove').waitFor();
  for (const id of ['mediaNavOpen', 'mediaTabMove', 'mediaCastOpen', 'mediaAddOpen', 'mediaSocialOpen']) {
    assert.equal(await archiveTools.locator('#' + id).count(), 1);
    assert.equal(await page.locator('.media-shorts #' + id).count(), 0);
  }
  const archiveBox = await archiveTools.boundingBox();
  const colsBox = await archiveTools.locator('[data-media-cols-filter]').boundingBox();
  const addBox = await archiveTools.locator('#mediaAddOpen').boundingBox();
  assert.ok(addBox.x + addBox.width <= colsBox.x + 1);
  assert.ok(colsBox.x + colsBox.width <= archiveBox.x + archiveBox.width + 1);
  await page.locator('.media-archive__head').screenshot({ path: path.join(artifactDir, 'archive-admin-tools-desktop.png') });
  await page.locator('#mediaTabMove').click();
  assert.equal(await page.locator('#mediaTabMove').getAttribute('aria-pressed'), 'true');
  await page.locator('#mediaTabMoveBar').waitFor();
  await page.locator('#mediaTabMove').click();
  await page.locator('#mediaTabMoveBar').waitFor({ state: 'hidden' });
  await page.locator('#mediaTabMove').click();
  await page.locator('#mediaTabMoveBar').screenshot({ path: path.join(artifactDir, 'media-tab-move-buttons.png') });
  const moveViewport = page.viewportSize();
  await page.setViewportSize({ width: 390, height: 844 });
  await page.locator('.media-intro__actions #mediaAddOpen').waitFor();
  assert.equal(await page.locator('.media-intro__actions #mediaAddOpen').count(), 1);
  await page.locator('.media-intro').screenshot({ path: path.join(artifactDir, 'archive-admin-tools-mobile.png') });
  await page.locator('#mediaTabMoveBar').screenshot({ path: path.join(artifactDir, 'media-tab-move-buttons-mobile.png') });
  if (moveViewport) await page.setViewportSize(moveViewport);
  await page.locator('#mediaTabMoveAll').click();
  assert.deepEqual(await page.locator('.is-tab-selected [data-ytid]').allTextContents(), ['보이는 영상', '보이는 쇼츠']);
  await page.locator('#mediaTabMoveClear').click();
  assert.equal(await page.locator('.is-tab-selected').count(), 0);
  const mvTab = page.locator('nav.media-tabs > a[href="/media/official?tab=mv"]');
  const signalTab = page.locator('nav.media-tabs > a[href="/media/official?tab=signal"]');
  await mvTab.hover();
  await page.locator('#mediaSubtabMenu').waitFor();
  await page.locator('header').click();
  assert.equal(await page.locator('#mediaSubtabMenu').isVisible(), true);
  await signalTab.hover();
  await page.locator('#mediaSubtabMenu').waitFor({ state: 'hidden' });
  await mvTab.hover();
  await page.locator('#mediaSubtabMenu').waitFor();
  await signalTab.click();
  await page.locator('#mediaSubtabMenu').waitFor({ state: 'hidden' });
  await page.goto('https://media-admin.test/media/official?tab=shorts');
  for (const id of ['mediaNavOpen', 'mediaTabMove', 'mediaCastOpen', 'mediaAddOpen', 'mediaSocialOpen']) {
    assert.equal(await page.locator('[data-media-shorts-tools] #' + id).count(), 1);
  }
  await page.close();
}

async function verifyPersonalizedRecommendations(browser) {
  const fixture = html.replace(/vid\d{3}/g, (id) => id + '00000');
  const catalog = videos.map((video) => ({ ...video, youtubeId: video.youtubeId + '00000' }));
  const [oldAnchor, added, , suggested, watched] = catalog;
  const historyKey = 'triples-media-history';
  const playlistKey = 'triples-media-playlist';
  const recommendationUrl = (url) => new URL(url).pathname === '/api/media/official/recommendations';

  for (const blockHistory of [false, true]) {
    const page = await browser.newPage();
    await page.clock.install();
    await page.addInitScript(({ historyKey, playlistKey, oldAnchor, watched, blockHistory }) => {
      if (window.top !== window) return;
      localStorage.setItem(playlistKey, JSON.stringify([oldAnchor]));
      localStorage.setItem(historyKey, JSON.stringify([{ id: watched.youtubeId, at: Date.now() }]));
      if (blockHistory) {
        const read = Storage.prototype.getItem;
        Storage.prototype.getItem = function (key) {
          if (key === historyKey) throw new DOMException('Storage unavailable', 'SecurityError');
          return read.call(this, key);
        };
      }
    }, { historyKey, playlistKey, oldAnchor, watched, blockHistory });
    await page.route('**/*', (route) => {
      const url = new URL(route.request().url());
      if (url.pathname === '/iframe_api') return route.fulfill({ contentType: 'application/javascript', body:
        'window.YT = {Player: class { constructor(el, opts) { ' +
        'window.inlineState = data => opts.events.onStateChange({data}); opts.events.onReady({target:this}); } ' +
        'setVolume() {} playVideo() {} stopVideo() {} pauseVideo() {} loadVideoById() {} }}; window.onYouTubeIframeAPIReady();' });
      if (recommendationUrl(url)) return route.fulfill({ json: [suggested] });
      if (url.pathname.endsWith('/pick-catalog')) return route.fulfill({ json: catalog });
      if (url.pathname.startsWith('/api/')) return route.fulfill({ json: [] });
      if (url.origin === 'https://media.test' && route.request().isNavigationRequest() && !route.request().frame().parentFrame()) {
        return route.fulfill({ contentType: 'text/html; charset=utf-8', body: fixture });
      }
      return route.fulfill({ status: 204 });
    });
    const waitRecommendation = () => page.waitForRequest((request) => recommendationUrl(request.url()))
      .then((request) => new URL(request.url()).searchParams);
    const opening = waitRecommendation();
    await page.goto('https://media.test/media/official');
    const initial = await opening;
    assert.equal(initial.get('history'), blockHistory ? null : watched.youtubeId);
    assert.equal(initial.get('playlist'), blockHistory ? null : oldAnchor.youtubeId);
    await page.locator('#mediaSuggestList a').waitFor();
    const clear = page.locator('#mediaClearWatchHistory');
    if (blockHistory) {
      assert.equal(await clear.isVisible(), false);
      await page.close();
      continue;
    }

    await page.locator('[data-playlist-add]').click();
    await page.locator(`#mediaPickGrid input[value="${added.youtubeId}"]`).check();
    const adding = waitRecommendation();
    await page.locator('#mediaPickConfirm').click();
    const afterAdd = await adding;
    assert.equal(afterAdd.get('history'), watched.youtubeId);
    assert.equal(afterAdd.get('playlist'), added.youtubeId + ',' + oldAnchor.youtubeId);
    const removing = waitRecommendation();
    await page.locator(`[data-playlist-remove="${oldAnchor.youtubeId}"]`).click();
    const afterRemove = await removing;
    assert.equal(afterRemove.get('youtubeId'), afterAdd.get('youtubeId'));
    assert.equal(afterRemove.get('playlist'), added.youtubeId);

    await page.locator('#mediaSuggestList a').click();
    await page.waitForFunction(() => typeof window.inlineState === 'function');
    assert.equal(await page.locator('#ytModal').isHidden(), true);
    await page.evaluate(() => window.inlineState(1));
    await page.clock.fastForward(9_000);
    await page.evaluate(() => window.inlineState(2));
    await page.clock.fastForward(2_000);
    assert.deepEqual(await page.evaluate((key) => JSON.parse(localStorage.getItem(key)).map(({ id }) => id), historyKey),
      [watched.youtubeId]);
    await page.evaluate(() => window.inlineState(1));
    await page.clock.fastForward(10_000);
    assert.deepEqual(await page.evaluate((key) => JSON.parse(localStorage.getItem(key)).map(({ id }) => id), historyKey),
      [suggested.youtubeId, watched.youtubeId]);

    await clear.click();
    const clearing = waitRecommendation();
    await page.locator('.site-feedback-dialog [value="accept"]').click();
    const afterClear = await clearing;
    assert.equal(afterClear.get('history'), null);
    assert.equal(afterClear.get('playlist'), added.youtubeId);
    assert.equal(await page.evaluate((key) => localStorage.getItem(key), historyKey), null);
    assert.deepEqual(await page.evaluate((key) => JSON.parse(localStorage.getItem(key)).map((item) => item.youtubeId), playlistKey),
      [added.youtubeId]);
    assert.equal(await clear.isVisible(), false);
    await page.close();
  }
}

async function verifyShortsPreviewLayout(browser, artifactDir) {
  const page = await browser.newPage({ viewport: { width: 390, height: 844 } });
  const preview = html.match(/  <section class="media-shorts is-preview">([\s\S]*?)  <\/section>/);
  const titles = ['댄스 챌린지', '무대 비하인드', '연습실 브이로그', '릴스 하이라이트', '틱톡 챌린지'];
  const cards = titles.map(title => preview[1].replaceAll("'ANDLESS' in Chicago", title)).join('');
  const all = html.replace(preview[0], '').replace('  <section class="media-archive"',
    '<section class="media-shorts is-preview">' +
    '<div class="ar-section-title media-shorts__head"><h2>Shorts &amp; 릴스</h2></div>' +
    '<div class="media-shorts__grid">' + cards + '</div>' +
    '<div class="media-shorts__more"><a class="site-btn" href="/media/official?tab=shorts">전체 보기</a></div>' +
    '</section><section class="media-archive"');
  const tabs = '<nav class="media-tabs"><a href="/media/official?tab=all">전체</a>' +
    '<a href="/media/official?tab=mv">MV</a></nav>';
  let partialRequests = 0;
  try {
    await page.route('**/*', route => {
      const url = new URL(route.request().url());
      if (url.host !== 'preview-media.test' || url.pathname !== '/media/official') return route.fulfill({ status: 204 });
      if (route.request().resourceType() === 'fetch') partialRequests++;
      const body = url.searchParams.get('tab') === 'mv'
        ? html.replace(preview[0], '').replace('name="tab" value="all"', 'name="tab" value="mv"')
        : all;
      return route.fulfill({ contentType: 'text/html', body: body.replace('<section class="media-filters">', tabs + '<section class="media-filters">') });
    });
    await page.goto('https://preview-media.test/media/official');
    const verify = width => page.evaluate(() => {
      const shorts = document.querySelector('.media-shorts');
      const grid = shorts.querySelector('.media-shorts__grid');
      const cards = [...grid.children].map(card => card.getBoundingClientRect());
      return {
        count: cards.filter(card => card.width > 0).length,
        oneRow: cards.every(card => card.top === cards[0].top),
        beforeArchive: !!(shorts.compareDocumentPosition(document.querySelector('.media-archive')) & Node.DOCUMENT_POSITION_FOLLOWING),
        fits: document.documentElement.scrollWidth <= document.documentElement.clientWidth,
        scrolls: grid.scrollWidth > grid.clientWidth,
        cardWidth: Math.min(...cards.map(card => card.width)),
        touchHeight: Math.min(...[...grid.querySelectorAll(".media-short__open")].map(link => link.offsetHeight)),
        moreHeight: shorts.querySelector(".media-shorts__more a").offsetHeight
      };
    }).then(({ cardWidth, touchHeight, moreHeight, ...state }) => {
      assert.deepEqual(state, {
        count: 5, oneRow: true, beforeArchive: true, fits: true, scrolls: width <= 960
      }, "Shorts preview layout at " + width + "px");
      assert.ok(cardWidth >= 140, width + "px viewport: " + cardWidth + "px card");
      assert.ok(touchHeight >= 44 && moreHeight >= 44, width + "px viewport: 44px touch targets");
      return cardWidth;
    });
    for (const width of [320, 360, 390, 414, 600, 700, 768, 820, 900, 960, 961, 1024, 1100, 1280, 1440]) {
      await page.setViewportSize({ width, height: 844 });
      const cardWidth = await verify(width);
      if ([390, 768, 1024, 1280].includes(width)) {
        console.log("Shorts preview at " + width + "px: " + cardWidth + "px per card");
        const shorts = page.locator('.media-shorts');
        await shorts.evaluate(section => {
          section.querySelector('.media-shorts__grid').scrollLeft = 0;
          section.scrollIntoView({ block: 'start' });
        });
        await page.screenshot({ path: path.join(artifactDir, 'media-shorts-preview-' + width + '.png') });
      }
      if (width <= 960) {
        const last = page.locator('.media-shorts .media-short').last();
        await last.scrollIntoViewIfNeeded();
        assert.equal(await last.evaluate(card => {
          const bounds = card.getBoundingClientRect();
          const grid = card.parentElement.getBoundingClientRect();
          return bounds.left >= grid.left - 1 && bounds.right <= grid.right + 1;
        }), true, "Shorts preview last card reachable at " + width + "px");
        if (width === 390) {
          await page.screenshot({ path: path.join(artifactDir, 'media-shorts-preview-390-last.png') });
        }
        await page.locator('.media-shorts__grid').evaluate(grid => { grid.scrollLeft = 0; });
      }
    }
    await page.getByRole('link', { name: 'MV', exact: true }).first().click();
    await page.locator('.media-shorts').waitFor({ state: 'detached' });
    await page.getByRole('link', { name: '전체', exact: true }).first().click();
    await page.locator('.media-shorts').waitFor();
    await verify(1280);
    assert.equal(partialRequests, 2);
  } finally {
    await page.close();
  }
}

async function verifyPlaylistLayout(browser, artifactDir) {
  const origin = 'https://playlist-media.test';
  const short = { ...videos[2], youtubeId: 'qdQ6RN_aOO4', tab: 'shorts', tabLabel: 'Shorts & 릴스',
    title: '테스트 쇼츠', duration: '0:57' };
  const long = { ...videos[1], youtubeId: '8gP3R5LYbYs', title: '테스트 가로 영상' };
  const saved = [long, short, ...videos.slice(3, 9)];
  const tabLinks = '<div class="media-tab-bar"><nav class="media-tabs">' +
    '<a href="/media/official?tab=all">전체</a><a href="/media/official?tab=shorts">쇼츠 탭</a></nav></div>';
  const screenshotDir = process.env.MEDIA_PLAYLIST_ARTIFACT_DIR || artifactDir;
  fs.mkdirSync(screenshotDir, { recursive: true });
  await Promise.all([1440, 768, 390].map(async (width) => {
    const page = await browser.newPage({ viewport: { width, height: 900 }, reducedMotion: 'reduce' });
    let posts = 0;
    let deleted = false;
    let enforceDeleteSuccess = false;
    const base = html.replace('<section class="media-filters">', '<section class="media-filters">' + tabLinks)
      .replace('<section class="media-shorts is-preview">', '<section class="media-shorts is-preview">' +
        '<div class="media-shorts__head"><h2>Shorts &amp; 릴스</h2></div><div class="media-shorts__grid">')
      .replace('class="media-short__open"', 'class="media-short__open" data-site-target="#ytModal" data-ytid="' + short.youtubeId + '"')
      .replace('</article>\n  </section>\n</main>', '<div class="media-short__actions" data-admin-only>' +
        '<button class="site-btn site-btn--primary site-btn--sm" type="button">수정</button>' +
        cardDeleteForm(short.youtubeId, 'shorts', short.title, '/media/official', '이 쇼츠를 삭제하시겠습니까?') +
        '</div></article></div>\n  </section>\n</main>')
      .replaceAll(JSON.stringify(videos), JSON.stringify([...videos, long, short]))
      .replace('</style>', 'body { min-height: 2400px; }</style>');
    try {
      await page.route('**/*', (route) => {
        const request = route.request();
        const url = new URL(request.url());
        if (url.pathname === '/iframe_api') return route.fulfill({ contentType: 'application/javascript', body:
          'window.watchPlayers = []; window.YT = {Player: class { constructor(el, opts) { ' +
          'this.id = new URL(el.src).pathname.split("/").at(-1); this.events = opts.events; this.pauses = 0; ' +
          'window.watchPlayers.push(this); opts.events.onReady({target:this}); } setVolume() {} playVideo() {} ' +
          'pauseVideo() { this.pauses++; } stopVideo() {} loadVideoById(id) { this.id = id; } }}; ' +
          'window.onYouTubeIframeAPIReady();' });
        if (url.pathname.startsWith('/api/media/official/videos/')) {
          const item = saved.find(row => row.youtubeId === url.pathname.split('/').at(-1));
          return route.fulfill(item ? { json: { ...item, description: '상세 설명',
            memberBadges: [
              { artistId: 1, name: '니엔', color: '#ff8a5b', portrait: '/images/media/play-card.svg' },
              { artistId: 2, name: '마유', color: '#8decd9', portrait: '/images/media/play-card.svg' }
            ] } } : { status: 404 });
        }
        if (url.pathname === '/images/media/play-card.svg') {
          return route.fulfill({ contentType: 'image/svg+xml', body: read('images/media/play-card.svg') });
        }
        if (url.hostname === 'img.youtube.com' || url.hostname === 'i.ytimg.com') {
          return route.fulfill({ contentType: 'image/svg+xml', body:
            '<svg xmlns="http://www.w3.org/2000/svg" width="640" height="360"><rect width="640" height="360" fill="#254651"/>' +
            '<circle cx="320" cy="180" r="115" fill="#417481"/></svg>' });
        }
        if (url.origin !== origin) return route.fulfill({ status: 204 });
        if (url.pathname.endsWith('/admin/status')) return route.fulfill({ json: { configured: true, admin: true } });
        if (url.pathname.endsWith('/recommendations')) return route.fulfill({ json: videos.slice(0, 3) });
        if (url.pathname.endsWith('/delete')) {
          posts++;
          if (!enforceDeleteSuccess) return route.fulfill({ status: 500 });
          deleted = true;
          return route.fulfill({ status: 204 });
        }
        if (url.pathname !== '/media/official') return route.fulfill({ status: 204 });
        const onShorts = url.searchParams.get('tab') === 'shorts';
        let body = onShorts ? base.replace(playlistSection, '').replace(
          '<input type="hidden" name="tab" value="all">', '<input type="hidden" name="tab" value="shorts">') : base;
        if (deleted) body = body.replace(/<article class="media-short">[\s\S]*?<\/article>/,
          '<article class="media-short"><a data-ytid="nextshort01" href="/media/official/nextshort01">다음 쇼츠</a></article>');
        return route.fulfill({ contentType: 'text/html', body });
      });
      const go = () => page.goto(origin + '/media/official');
      await go();
      const panel = page.locator('#mediaPlaylist');
      const items = panel.locator('.media-playlist__item');
      const capture = async (target, name) => {
        assert.equal(await page.evaluate(() => document.documentElement.scrollWidth <= window.innerWidth), true);
        await target.screenshot({ path: path.join(screenshotDir, 'playlist-' + width + '-' + name + '.png') });
      };
      await capture(panel, 'empty');
      const hint = panel.locator('#mediaPlaylistEmpty');
      assert.equal(await hint.isVisible(), true);
      if (width === 1440) {
        assert.equal((await hint.boundingBox()).x, (await panel.locator('#mediaPlaylistTitle').boundingBox()).x);
        await page.evaluate(id => localStorage.setItem('triples-media-history', JSON.stringify([{ id, at: Date.now() }])),
          long.youtubeId);
        await page.reload();
        await panel.getByText('영상을 담으면 시청 기록에 맞춰 영상을 추천해 드려요.').waitFor();
        assert.equal(await panel.getByRole('heading', { name: '추천 동영상' }).isHidden(), true);
        await panel.getByRole('button', { name: '시청 기록 지우기' }).click();
        await page.locator('.site-feedback-dialog[open]').getByRole('button', { name: '확인' }).click();
        await panel.locator('#mediaSuggest').waitFor({ state: 'hidden' });
      }
      for (const count of [1, 8]) {
        await page.evaluate(rows => localStorage.setItem('triples-media-playlist', JSON.stringify(rows)), saved.slice(0, count));
        await page.reload();
        await items.nth(count - 1).waitFor({ state: 'attached' });
        await panel.locator('.media-suggest__card').first().waitFor();
        assert.equal(await panel.locator('#mediaPlaylistCount').textContent(), '1 / ' + count);
        assert.deepEqual(await panel.locator('.media-playlist__order').allTextContents(),
          Array.from({ length: count }, (_, index) => String(index + 1)));
        const frameBox = await panel.locator('#mediaWatchFrame').boundingBox();
        const detailsBox = await panel.locator('.media-watch__details').boundingBox();
        const queueBox = await panel.locator('.media-watch__queue').boundingBox();
        assert.ok(detailsBox.y >= frameBox.y + frameBox.height);
        assert.equal(await panel.locator('#mediaWatch').evaluate(node =>
          [...node.children].map(child => child.className).join(' ')),
        'media-watch__frame media-watch__details media-watch__queue');
        if (width < 900) {
          assert.ok(queueBox.y >= detailsBox.y + detailsBox.height);
          const metaBox = await panel.locator('#mediaWatchMeta').boundingBox();
          const actionsBox = await panel.locator('.media-watch__actions').boundingBox();
          assert.ok(actionsBox.y >= metaBox.y + metaBox.height - 1);
        } else {
          assert.ok(queueBox.x > frameBox.x && Math.abs(queueBox.height - frameBox.height) < 2);
          assert.ok(Math.abs(queueBox.y - frameBox.y) < 2);
          const titleBox = await panel.locator('#mediaWatchTitle').boundingBox();
          const actionsBox = await panel.locator('.media-watch__actions').boundingBox();
          assert.ok(actionsBox.x >= titleBox.x + titleBox.width - 1);
          assert.ok(actionsBox.y <= titleBox.y + titleBox.height);
        }
        await panel.locator('#mediaWatchMembers .unit-member-chip').first().waitFor();
        assert.equal(await panel.locator('#mediaWatchMembers .unit-member-chip').first().evaluate(node =>
          getComputedStyle(node).flexDirection), 'row');
        assert.equal(await panel.locator('.media-playlist__item[aria-current="true"]').evaluate(node => {
          const after = getComputedStyle(node, '::after');
          return after.zIndex === '2' && after.boxShadow.includes('inset');
        }), true);
        await capture(panel, String(count));
      }
      if (width === 390) {
        assert.equal(await panel.locator('.media-playlist-remove').first().evaluate(button => {
          const style = getComputedStyle(button);
          const visible = getComputedStyle(button, '::before');
          return button.offsetWidth === 44 && button.offsetHeight === 44
            && style.top === '0px' && style.right === '0px' && visible.width === '30px';
        }), true);
      }
      if (width === 1440) {
        await panel.locator('[data-playlist-remove]').first().click();
        assert.equal(await page.evaluate(() => document.activeElement.dataset.playlistRemove), short.youtubeId);
        await page.evaluate(rows => localStorage.setItem('triples-media-playlist', JSON.stringify(rows)), saved);
        await page.reload();
      }
      const player = page.locator('#ytModal');
      const toggle = player.locator('#ytModalPlaylist');
      assert.equal(await panel.locator('#mediaWatch iframe').count(), 0);
      await panel.locator('#mediaWatchStart').click();
      await page.waitForFunction(id => window.watchPlayers?.[0]?.id === id, long.youtubeId);
      const frame = await panel.locator('#mediaWatch iframe').elementHandle();
      await capture(panel, 'long-player');
      const advance = () => page.evaluate(() => window.watchPlayers[0].events.onStateChange({ data: 0 }));
      await advance();
      assert.equal(await items.nth(1).getAttribute('aria-current'), 'true');
      assert.equal(await panel.locator('#mediaPlaylistCount').textContent(), '2 / 8');
      assert.equal(await panel.locator('#mediaWatch iframe').evaluate((node, previous) => node === previous, frame), true);
      await capture(panel, 'short-player');
      await page.locator('.media-short__open').click();
      await player.waitFor();
      assert.equal(await page.evaluate(() => window.watchPlayers[0].pauses > 0), true);
      await player.locator('.site-modal-close').click();
      await items.last().click();
      await panel.locator('[data-playlist-remove]').last().click();
      assert.equal(await panel.locator('#mediaPlaylistCount').textContent(), '7개');
      await items.last().click();
      await advance();
      assert.equal(await items.last().getAttribute('aria-current'), 'true');
      await panel.locator('[data-playlist-remove]').last().click();
      assert.equal(await panel.locator('#mediaPlaylistCount').textContent(), '6 / 6');
      assert.equal(await panel.locator('#mediaWatchStart').isVisible(), true);
      await panel.locator('[data-media-playlist-toggle]').click();
      await page.getByRole('link', { name: '쇼츠 탭' }).click();
      await panel.waitFor({ state: 'detached' });
      await page.locator('.media-short__open').click();
      assert.equal(await player.evaluate(node => node.classList.contains('is-shorts-tab-player')), true);
      const meta = await player.locator('#ytModalMeta').boundingBox();
      assert.ok((await toggle.boundingBox()).y >= meta.y + meta.height);
      await capture(player.locator('.site-modal-panel'), 'shorts-tab-player');
      await toggle.click();
      assert.equal(await toggle.getAttribute('aria-pressed'), 'false');
      await page.evaluate(() => {
        const original = Storage.prototype.setItem;
        Storage.prototype.setItem = function (key, value) {
          if (key === 'triples-media-playlist') throw new DOMException('blocked', 'QuotaExceededError');
          return original.call(this, key, value);
        };
      });
      await toggle.click();
      assert.equal(await toggle.getAttribute('aria-pressed'), 'false');
      await page.locator('.site-feedback-dialog[open]').getByRole('button').last().click();
      await player.locator('.site-modal-close').click();
      await page.getByRole('link', { name: '전체', exact: true }).click();
      await panel.waitFor();
      assert.equal(await panel.locator('#mediaPlaylistBody').isHidden(), true);
      await page.reload();
      await page.locator('.media-short__open').click();
      await toggle.click();
      await player.locator('.site-modal-close').click();
      assert.equal(await panel.locator('#mediaPlaylistBody').isVisible(), true);
      const card = page.locator('article.media-short');
      await capture(card, 'admin-short');
      const remove = card.getByRole('button', { name: '테스트 쇼츠 삭제' });
      for (const shortWidth of width === 390 ? [360, 390] : [width]) {
        await page.setViewportSize({ width: shortWidth, height: 900 });
        const cardBox = await card.boundingBox();
        const editBox = await card.getByRole('button', { name: '수정' }).boundingBox();
        const deleteBox = await remove.boundingBox();
        assert.equal(editBox.y, deleteBox.y, 'show both actions on one line at ' + shortWidth + 'px');
        assert.ok(editBox.x >= cardBox.x && deleteBox.x + deleteBox.width <= cardBox.x + cardBox.width,
          'keep both actions inside the card at ' + shortWidth + 'px');
      }
      await remove.click();
      await page.getByRole('button', { name: '취소', exact: true }).click();
      assert.equal(posts, 0);
      if (width !== 390) return;
      await remove.click();
      await page.locator('.site-feedback-dialog[open]').getByRole('button', { name: '삭제', exact: true }).click();
      await page.getByText('영상을 삭제하지 못했습니다.').waitFor();
      assert.equal(await panel.locator('[data-ytid="' + short.youtubeId + '"]').count(), 1);
      await page.locator('.site-feedback-dialog[open]').getByRole('button').last().click();
      enforceDeleteSuccess = true;
      await remove.scrollIntoViewIfNeeded();
      const scroll = await page.evaluate(() => window.scrollY);
      await remove.click();
      await page.locator('.site-feedback-dialog[open]').getByRole('button', { name: '삭제', exact: true }).click();
      await card.getByText('다음 쇼츠').waitFor();
      await page.waitForFunction(() => !document.querySelector('.media-shell').hasAttribute('aria-busy'));
      assert.equal(await panel.locator('[data-ytid="' + short.youtubeId + '"]').count(), 0);
      assert.equal(await page.evaluate(() => window.scrollY), scroll);
      assert.equal(posts, 2);
    } finally {
      await page.close();
    }
  }));
}

async function verifyPlaylistDetails(browser) {
  const page = await browser.newPage();
  const origin = 'https://playlist-details.test';
  const ids = ['playlist-01', 'playlist-02', 'playlist-03', 'playlist-04', 'playlist-05'];
  const [newId, oldId, failedId, missingId, lateId] = ids;
  const details = (id) => ({
    youtubeId: id, tab: 'mv', tabLabel: 'MV', subsection: 'teaser', subsectionLabel: '티저',
    title: '현재 제목 ' + id, description: '현재 등록된 상세 설명', publishedOn: '2026-12-20',
    publishedLabel: '2026.12.20', duration: '2:20', viewCountFmt: '1,234',
    artistNames: '김유연', memberBadges: [{ name: '김유연', artistId: 5 }]
  });
  const stored = ids.map(id => ({ youtubeId: id, tab: 'mv', tabLabel: 'MV', title: '저장 제목 ' + id }));
  Object.assign(stored[1], { artistNames: '김나경', subsection: 'music', publishedOn: '2021-05-14' });
  const gates = new Map(ids.map((id) => {
    const gate = {};
    gate.result = new Promise(resolve => { gate.release = resolve; });
    return [id, gate];
  }));
  const editFields = '<select id="mediaEditTab" name="tab"><option value="mv">MV</option></select>' +
    '<div data-subsection-field hidden><select id="mediaEditSub" name="subsection"></select></div>' +
    '<input id="mediaEditDate" type="date" name="publishedOn">' +
    '<textarea id="mediaEditDesc" name="description"></textarea>' +
    '<div class="member-portrait-picker" id="media-edit-picker">' +
    '<button type="button" class="mpp-item" data-value="김유연">김유연</button>' +
    '<button type="button" class="mpp-item" data-value="김나경">김나경</button></div>' +
    '<div data-artist-inputs></div>';
  const fixture = html.replace('<input type="hidden" id="mediaEditId"', editFields + '<input type="hidden" id="mediaEditId"')
    .replace('<div class="ar-detail-members" id="ytModalMembers"></div>',
      '<button type="button" id="ytModalCastEdit" data-admin-only>멤버 수정</button>' +
      '<div class="ar-detail-members" id="ytModalMembers"></div>')
    .replace('<script>' + read('js/media-page.js'), () =>
      '<script type="application/json" id="mediaNavChoices">{"mv":[{"key":"teaser","label":"티저"}]}</script>' +
      '<script>' + read('js/member-portrait-picker.js') + '</script><script>' + read('js/media-page.js'));
  const posts = [];
  try {
    await page.addInitScript(({ rows, late }) => {
      localStorage.setItem('triples-media-playlist', JSON.stringify(rows));
      const fetch = window.fetch;
      window.fetch = (url, options) => String(url).endsWith('/videos/' + late)
        ? fetch(url, { ...options, signal: undefined }) : fetch(url, options);
    }, { rows: stored, late: lateId });
    await page.route('**/*', async (route) => {
      const request = route.request();
      const url = new URL(request.url());
      if (url.href === 'https://www.youtube.com/iframe_api') {
        return route.fulfill({ contentType: 'application/javascript', body:
          'window.started = []; window.YT = {Player: class { constructor(el, opts) { ' +
          'this.id = new URL(el.src).pathname.split("/").at(-1); opts.events.onReady({target:this}); } ' +
          'setVolume() {} playVideo() { started.push(this.id); } stopVideo() {} loadVideoById(id) { started.push(id); } }};' +
          'window.onYouTubeIframeAPIReady();' });
      }
      if (url.origin !== origin) return route.fulfill({ status: 204 });
      if (url.pathname.endsWith('/admin/status')) return route.fulfill({ json: { configured: true, admin: true } });
      if (url.pathname.includes('/videos/')) {
        const id = url.pathname.split('/').at(-1);
        const result = await gates.get(id).result;
        return route.fulfill(result);
      }
      if (request.method() === 'POST') {
        posts.push({ path: url.pathname, body: request.postDataBuffer().toString('utf8') });
        return route.fulfill({ status: 204 });
      }
      if (url.pathname === '/media/official') return route.fulfill({ contentType: 'text/html', body: fixture });
      return route.fulfill({ json: [] });
    });
    await page.goto(origin + '/media/official');
    const player = page.locator('#mediaWatch');
    const edit = page.locator('#mediaEditModal');
    const editButton = player.locator('#mediaWatchEdit');
    const description = player.locator('#mediaWatchDesc');
    const heading = player.locator('#mediaWatchTitle');
    const openSaved = async (id) => {
      const requested = id === newId ? Promise.resolve() : page.waitForRequest(request => request.url() === origin + '/api/media/official/videos/' + id);
      await page.locator('#mediaPlaylistList a[data-ytid="' + id + '"]').click();
      await requested;
      assert.equal(await heading.textContent(), '저장 제목 ' + id);
    };
    const assertBlocked = async () => {
      assert.equal(await editButton.isDisabled(), true);
      assert.equal(await edit.isHidden(), true);
      assert.equal(posts.filter(row => row.path.endsWith('/delete')).length, 0);
    };
    for (const id of [newId, oldId]) {
      await openSaved(id);
      await assertBlocked();
      assert.equal(await player.locator('#mediaWatchDescription').isHidden(), true);
      await page.waitForFunction(id => window.started?.includes(id), id);
      const before = await page.evaluate(() => window.started.length);
      gates.get(id).release({ json: details(id) });
      await heading.getByText('현재 제목 ' + id, { exact: true }).waitFor();
      assert.equal(await page.evaluate(() => window.started.length), before);
      assert.match(await player.locator('#mediaWatchMeta').textContent(), /조회수 1,234 · 2026.12.20/);
      assert.equal(await description.textContent(), '현재 등록된 상세 설명');
      assert.equal(await player.locator('#mediaWatchMembers .unit-member-chip').textContent(), '김유연');
      await editButton.click();
      await edit.waitFor();
      assert.equal(await edit.locator('#mediaEditDate').inputValue(), '2026-12-20');
      assert.equal(await edit.locator('input[name=subsection]').inputValue(), 'teaser');
      assert.equal(await edit.locator('#mediaEditDesc').inputValue(), '현재 등록된 상세 설명');
      assert.deepEqual(await edit.locator('[name=artistNames]').evaluateAll(inputs => inputs.map(input => input.value)), ['김유연']);
      const saved = page.waitForResponse(response => response.url() === origin + '/media/official/' + id + '/edit');
      await edit.getByRole('button', { name: '저장' }).click();
      await saved;
      await edit.waitFor({ state: 'hidden' });
      await page.waitForFunction(() => !document.querySelector('#mediaEditForm button[type=submit]').disabled);
      for (const [field, value] of Object.entries({
        subsection: 'teaser', publishedOn: '2026-12-20', description: '현재 등록된 상세 설명', artistNames: '김유연'
      })) {
        assert.ok(posts.at(-1).body.includes('name="' + field + '"\r\n\r\n' + value + '\r\n'), field);
      }
    }
    for (const [id, code] of [[failedId, 500], [missingId, 404]]) {
      await openSaved(id);
      const response = page.waitForResponse(res => res.url() === origin + '/api/media/official/videos/' + id);
      gates.get(id).release({ status: code });
      await (await response).finished();
      if (code === 404) {
        await player.getByText('더 이상 볼 수 없는 영상이에요.').waitFor();
        assert.equal(await page.locator('#mediaPlaylistList [data-ytid="' + id + '"]').count(), 1);
      } else {
        assert.equal(await player.locator('#mediaWatchDescription').isHidden(), true);
      }
      await assertBlocked();
    }
    await openSaved(lateId);
    await page.evaluate(() => {
      const button = document.createElement('button');
      button.dataset.mediaEdit = '';
      button.dataset.ytid = 'playlist-05';
      document.body.append(button);
      button.click();
      button.remove();
    });
    assert.equal(await edit.isHidden(), true);
    await page.evaluate(() => {
      const opener = document.querySelector('.media-card__link');
      opener.dataset.siteTarget = '#ytModal';
      opener.dataset.ytid = 'vid000';
      opener.click();
    });
    const lateResponse = page.waitForResponse(res => res.url() === origin + '/api/media/official/videos/' + lateId);
    gates.get(lateId).release({ json: details(lateId) });
    await (await lateResponse).finished();
    await page.evaluate(() => new Promise(resolve => requestAnimationFrame(() => requestAnimationFrame(resolve))));
    assert.equal(await page.locator('#ytModalHeading').textContent(), '김유연');
    assert.equal(await heading.textContent(), '현재 제목 ' + lateId);
    assert.equal(posts.length, 2);
  } finally {
    for (const gate of gates.values()) gate.release({ status: 500 });
    await page.close();
  }
}

async function verifyPlaylistReviewRegressions(browser) {
  const origin = 'https://playlist-regressions.test';
  const recId = 'recVideo001';
  const fiftyOne = Array.from({ length: 50 }, (_, index) => ({
    youtubeId: 'cap' + String(index).padStart(8, '0'),
    tab: 'mv', tabLabel: 'MV', title: '기존 ' + (index + 1), duration: '3:00'
  }));
  const editFields = '<select id="mediaEditTab" name="tab"><option value="mv">MV</option></select>' +
    '<div data-subsection-field hidden><select id="mediaEditSub" name="subsection"></select></div>' +
    '<input id="mediaEditDate" type="date" name="publishedOn">' +
    '<textarea id="mediaEditDesc" name="description"></textarea>' +
    '<div class="member-portrait-picker" id="media-edit-picker">' +
    '<button type="button" class="mpp-item" data-value="김유연">김유연</button></div>' +
    '<div data-artist-inputs></div>';
  const shortCard = '<article class="ar-panel media-short">' +
    '<a class="media-short__open" data-site-target="#ytModal" data-ytid="shortDel001" href="/media/official/shortDel001">쇼츠</a>' +
    '<div class="media-short__actions" data-admin-only>' +
    '<button class="site-btn site-btn--primary site-btn--sm" type="button">수정</button>' +
    cardDeleteForm('shortDel001', 'shorts', '쇼츠', '/media/official', '이 쇼츠를 삭제하시겠습니까?') +
    '</div></article>';
  const fixture = html
    .replace('<main class="media-shell">', '<main class="media-shell" data-catalog-revision="1" data-current-page="1">')
    .replace('class="media-card__link" href="/media/official/vid000"',
      'class="media-card__link" href="/media/official/vid000" data-site-target="#ytModal" data-ytid="vid000"')
    .replace('<section class="media-shorts is-preview">', '<section class="media-shorts is-preview"><div class="media-shorts__grid">' + shortCard + '</div>')
    .replace('<input type="hidden" id="mediaEditId"', editFields + '<input type="hidden" id="mediaEditId"')
    .replace('<script>' + read('js/media-page.js'), () =>
      '<script type="application/json" id="mediaNavChoices">{"mv":[{"key":"teaser","label":"티저"},{"key":"music","label":"뮤비"}]}</script>' +
      '<script>' + read('js/member-portrait-picker.js') + '</script><script>' + read('js/media-page.js'));
  const page = await browser.newPage({ viewport: { width: 1440, height: 900 }, reducedMotion: 'reduce' });
  let recRow = {
    youtubeId: recId, tab: 'mv', tabLabel: 'MV', subsection: 'teaser', subsectionLabel: '티저',
    title: '추천 영상 원본', description: '', publishedOn: '2026-12-01', publishedLabel: '2026.12.01',
    duration: '3:10', viewCountFmt: '500', artistNames: '김유연', memberBadges: [{ name: '김유연', artistId: 5 }]
  };
  let recRequests = 0;
  let revision = '1';
  let deletePosts = 0;
  let deleteMode = 'login-redirect';
  let admin = true;
  const posts = [];
  try {
    await page.addInitScript((rows) => {
      if (window.top !== window) return;
      if (!localStorage.getItem('triples-media-playlist')) {
        localStorage.setItem('triples-media-playlist', JSON.stringify(rows));
      }
    }, fiftyOne);
    await page.route('**/*', async (route) => {
      const request = route.request();
      const url = new URL(request.url());
      if (url.origin !== origin) return route.fulfill({ status: 204 });
      if (url.pathname.endsWith('/admin/status')) return route.fulfill({ json: { configured: true, admin } });
      if (url.pathname.endsWith('/catalog-revision')) return route.fulfill({ json: { revision } });
      if (url.pathname.endsWith('/recommendations')) {
        recRequests++;
        return route.fulfill({ json: [recRow] });
      }
      if (url.pathname === '/api/media/official/videos/' + recId) {
        return route.fulfill({ json: recRow });
      }
      if (url.pathname === '/media/official/' + recId + '/edit' && request.method() === 'POST') {
        const body = request.postDataBuffer().toString('utf8');
        posts.push(body);
        const match = (name) => body.match(new RegExp('name="' + name + '"\\r\\n\\r\\n([\\s\\S]*?)\\r\\n--'))?.[1];
        if (match('publishedOn') != null) recRow = { ...recRow, publishedOn: match('publishedOn') };
        if (match('subsection') != null) recRow = { ...recRow, subsection: match('subsection') };
        if (match('description') != null) recRow = { ...recRow, description: match('description') };
        return route.fulfill({ status: 204 });
      }
      if (url.pathname.endsWith('/delete') && request.method() === 'POST') {
        deletePosts++;
        if (deleteMode === 'login-redirect') {
          return route.fulfill({ status: 200, contentType: 'text/html', body: '<html><body>login</body></html>' });
        }
        await new Promise((resolve) => setTimeout(resolve, 60));
        return route.fulfill({ status: 204 });
      }
      if (url.pathname === '/media/official') {
        const body = fixture.replace('data-catalog-revision="1"', 'data-catalog-revision="' + revision + '"');
        return route.fulfill({ contentType: 'text/html', body });
      }
      return route.fulfill({ status: 204 });
    });
    await page.goto(origin + '/media/official');
    await page.locator('#mediaSuggestList [data-ytid="' + recId + '"]').waitFor();
    assert.equal(await page.locator('#mediaPlaylistCount').textContent(), '1 / 50');

    // 1. Editing a recommendation card not in byId must invalidate stale cache and preserve empty/cleared descriptions.
    await page.locator('#mediaSuggestList [data-ytid="' + recId + '"]').click();
    await page.locator('#mediaWatchEdit').click();
    await page.locator('#mediaEditModal').waitFor();
    await page.locator('#mediaEditDate').fill('2026-12-25');
    await page.locator('#mediaEditModal').getByRole('button', { name: '저장' }).click();
    await page.locator('#mediaEditModal').waitFor({ state: 'hidden' });
    await page.waitForFunction(() => !document.querySelector('#mediaEditForm button[type=submit]').disabled);
    assert.equal(posts.at(-1).includes('name="description"'), false, 'untouched empty description must be omitted');
    assert.equal(posts.at(-1).includes('name="publishedOn"\r\n\r\n2026-12-25\r\n'), true);
    await page.locator('#mediaSuggestList [data-ytid="' + recId + '"]').click();
    await page.locator('#mediaWatchEdit').click();
    await page.locator('#mediaEditModal').waitFor();
    assert.equal(await page.locator('#mediaEditDate').inputValue(), '2026-12-25');
    await page.locator('#mediaEditDesc').fill('관리자 설명');
    await page.locator('#mediaEditModal').getByRole('button', { name: '저장' }).click();
    await page.locator('#mediaEditModal').waitFor({ state: 'hidden' });
    await page.waitForFunction(() => !document.querySelector('#mediaEditForm button[type=submit]').disabled);
    assert.equal(posts.at(-1).includes('name="description"\r\n\r\n관리자 설명\r\n'), true);
    await page.locator('#mediaSuggestList [data-ytid="' + recId + '"]').click();
    await page.locator('#mediaWatchEdit').click();
    await page.locator('#mediaEditModal').waitFor();
    assert.equal(await page.locator('#mediaEditDesc').inputValue(), '관리자 설명');
    await page.locator('#mediaEditDesc').fill('');
    await page.locator('#mediaEditModal').getByRole('button', { name: '저장' }).click();
    await page.locator('#mediaEditModal').waitFor({ state: 'hidden' });
    await page.waitForFunction(() => !document.querySelector('#mediaEditForm button[type=submit]').disabled);
    assert.equal(posts.at(-1).includes('name="description"\r\n\r\n\r\n'), true, 'explicitly cleared description must be sent');

    // 2. 51st playlist item keeps cap at 50 (newest first, oldest dropped) and avoids duplicates.
    await page.locator('.media-card__link[data-ytid="' + videos[0].youtubeId + '"]').first().click();
    await page.locator('#ytModal.is-open').waitFor();
    await page.locator('#ytModalPlaylist').click();
    assert.equal(await page.locator('#ytModalPlaylist').getAttribute('aria-pressed'), 'true');
    const storedAfter51 = await page.evaluate(() => JSON.parse(localStorage.getItem('triples-media-playlist') || '[]'));
    assert.equal(storedAfter51.length, 50);
    assert.equal(storedAfter51[0].youtubeId, videos[0].youtubeId);
    assert.equal(storedAfter51.some((row) => row.youtubeId === 'cap00000049'), false);
    await page.evaluate(() => document.getElementById('ytModalPlaylist').setAttribute('aria-pressed', 'false'));
    await page.locator('#ytModalPlaylist').click();
    const afterDuplicateAttempt = await page.evaluate(() => JSON.parse(localStorage.getItem('triples-media-playlist') || '[]'));
    assert.equal(afterDuplicateAttempt.filter((row) => row.youtubeId === videos[0].youtubeId).length, 1);
    await page.locator('#ytModal .site-modal-close').click();

    // 3. Background revision refresh preserves playlist scroll and does not refetch recommendations.
    await page.evaluate(() => {
      const list = document.getElementById('mediaPlaylistList');
      list.scrollTop = 400;
      list.dispatchEvent(new Event('scroll'));
    });
    const scrollBefore = await page.evaluate(() => document.getElementById('mediaPlaylistList').scrollTop);
    assert.ok(scrollBefore > 100);
    const recsBefore = recRequests;
    revision = '2';
    await page.evaluate(() => document.dispatchEvent(new Event('visibilitychange')));
    await page.waitForFunction(() => document.querySelector('main.media-shell')?.dataset.catalogRevision === '2');
    assert.equal(await page.evaluate(() => document.getElementById('mediaPlaylistList').scrollTop), scrollBefore);
    assert.equal(recRequests, recsBefore);

    // 4. Delete edge cases: expired login (200 HTML) keeps card & playlist, double submit posts once, non-admin hides button.
    await page.evaluate(() => {
      const rows = JSON.parse(localStorage.getItem('triples-media-playlist') || '[]');
      localStorage.setItem('triples-media-playlist', JSON.stringify([{ youtubeId: 'shortDel001', tab: 'shorts', tabLabel: 'Shorts & 릴스', title: '쇼츠' }, ...rows.slice(0, 49)]));
    });
    await page.reload();
    await page.locator('article.media-short form[data-media-delete] button[type=submit]').click();
    await page.locator('.site-feedback-dialog[open]').getByRole('button', { name: '삭제', exact: true }).click();
    await page.getByText('영상을 삭제하지 못했습니다.').waitFor();
    await page.locator('.site-feedback-dialog[open]').getByRole('button').last().click();
    assert.equal(await page.locator('#mediaPlaylistList [data-ytid="shortDel001"]').count(), 1);
    assert.equal(await page.locator('article.media-short [data-ytid="shortDel001"]').count(), 1);
    deleteMode = 'ok';
    const beforeDouble = deletePosts;
    await page.evaluate(() => {
      const form = document.querySelector('article.media-short form[data-media-delete]');
      form.requestSubmit();
      form.requestSubmit();
    });
    await page.locator('.site-feedback-dialog[open]').getByRole('button', { name: '삭제', exact: true }).click();
    await page.waitForFunction(() => document.querySelectorAll('#mediaPlaylistList [data-ytid="shortDel001"]').length === 0);
    assert.equal(deletePosts, beforeDouble + 1);

    admin = false;
    await page.reload();
    await page.locator('article.media-short form[data-media-delete]').waitFor({ state: 'hidden' });

    // 5. 360px narrow mobile viewport has no horizontal overflow.
    await page.setViewportSize({ width: 360, height: 844 });
    assert.equal(await page.evaluate(() => document.documentElement.scrollWidth <= window.innerWidth), true);
  } finally {
    await page.close();
  }
}

async function verifyPlaylistSurvivesFilter(browser) {
  const page = await browser.newPage({ viewport: { width: 1280, height: 800 } });
  const first = videos[0];
  const second = videos[1];
  const added = videos[2];
  const fourth = videos[3];
  let revision = '1';
  try {
    await page.clock.install();
    await page.addInitScript(({ first, second }) => {
      if (window.top !== window) return;
      localStorage.setItem('triples-media-playlist', JSON.stringify([first, second]));
    }, { first, second });
    await page.route('**/*', async (route) => {
      const request = route.request();
      const url = new URL(request.url());
      if (url.pathname === '/iframe_api') return route.fulfill({ contentType: 'application/javascript', body:
        'window.YT = {Player: class { constructor(el, opts) { ' +
        'window.queuePlayer = this; this.events = opts.events; this.loads = 0; this.plays = 0; this.pauses = 0; ' +
        'opts.events.onReady({target:this}); } setVolume() {} playVideo() { this.plays++; } ' +
        'pauseVideo() { this.pauses++; this.events.onStateChange({data:2}); } stopVideo() {} ' +
        'loadVideoById() { this.loads++; } }}; window.onYouTubeIframeAPIReady();' });
      if (url.pathname.endsWith('/maxresdefault.jpg') || url.pathname.endsWith('/sddefault.jpg')) {
        return route.fulfill({ status: 404 });
      }
      if (url.pathname.endsWith('/hqdefault.jpg')) return route.fulfill({
        contentType: 'image/svg+xml',
        body: '<svg xmlns="http://www.w3.org/2000/svg" width="480" height="360"><rect width="480" height="360" fill="#294451"/></svg>'
      });
      if (url.host !== 'live-media.test') return route.fulfill({ status: 204 });
      if (url.pathname.endsWith('/catalog-revision')) return route.fulfill({ json: { revision } });
      if (url.pathname.includes('recommendations')) return route.fulfill({ json: [] });
      if (url.pathname.endsWith('/pick-catalog')) return route.fulfill({ json: [first, second, added, fourth] });
      if (url.pathname.startsWith('/api/')) return route.fulfill({ json: [] });
      if (url.pathname !== '/media/official') return route.fulfill({ status: 204 });
      const query = url.searchParams.get('q') || '';
      const tab = url.searchParams.get('tab') || 'all';
      const era = url.searchParams.get('era');
      const season = '<div class="media-tab-bar"><nav class="media-tabs">' +
        '<a href="/media/official?tab=signal&amp;era=ims">새 시즌</a></nav></div>';
      const body = html.replace('<main class="media-shell">',  '<main class="media-shell" data-catalog-revision="' + revision + '" data-current-page="1">')
        .replace('<input type="hidden" name="tab" value="all">',
          '<input type="hidden" name="tab" value="' + tab + '"><input name="q" value="' + query + '">' +
          (era ? '<input type="hidden" name="era" value="' + era + '">' : ''))
        .replace('<section class="media-filters">', '<section class="media-filters">' + season);
      return route.fulfill({ contentType: 'text/html', body });
    });
    await page.goto('https://live-media.test/media/official');
    const items = page.locator('#mediaPlaylistList .media-playlist__item');
    assert.deepEqual(await items.evaluateAll(rows => rows.map(row => row.dataset.ytid)), [first.youtubeId, second.youtubeId]);
    await page.locator('[data-playlist-remove]').first().click();
    assert.equal(await page.locator('#mediaWatchTitle').textContent(), second.title);
    assert.equal(await page.locator('#mediaWatch iframe').count(), 0);
    await page.reload();
    await page.waitForFunction(() => document.querySelector('#mediaWatchStart img[data-yt-still]')
      ?.getAttribute('src').endsWith('/hqdefault.jpg'));
    assert.equal(await page.locator('#mediaWatchStart img[data-yt-still]').evaluate(img => getComputedStyle(img).objectFit), 'cover');
    await items.nth(1).click();
    await page.waitForFunction(() => window.queuePlayer?.plays === 1);
    const iframe = await page.locator('#mediaWatch iframe').elementHandle();
    assert.equal(await page.locator('#mediaWatchTitle').textContent(), second.title);
    assert.equal(await page.locator('#ytModal').isHidden(), true);
    await page.locator('#mediaFilterForm [name=q]').fill('영상');
    await page.waitForURL(/q=/);
    await page.waitForFunction(() => !document.querySelector('main.media-shell')?.hasAttribute('aria-busy'));
    assert.equal(await page.locator('#mediaWatch iframe').evaluate((node, before) => node === before, iframe), true);
    assert.equal(await items.nth(1).getAttribute('aria-current'), 'true');
    assert.equal(await items.count(), 2);
    await page.getByRole('link', { name: '새 시즌' }).click();
    await page.waitForURL(/era=ims/);
    assert.equal(await page.locator('#mediaWatch iframe').evaluate((node, before) => node === before, iframe), true);
    assert.deepEqual(await items.evaluateAll(rows => rows.map(row => row.dataset.ytid)), [first.youtubeId, second.youtubeId]);

    await items.nth(1).click();
    assert.deepEqual(await page.evaluate(() => [queuePlayer.loads, queuePlayer.plays, queuePlayer.pauses]), [0, 1, 0]);
    await page.locator('[data-playlist-add]').click();
    await page.locator('#mediaPickGrid input[value="' + added.youtubeId + '"]').check();
    await page.locator('#mediaPickConfirm').click();
    assert.equal(await page.locator('#mediaWatch iframe').evaluate((node, before) => node === before, iframe), true);
    assert.equal(await page.locator('#mediaWatchTitle').textContent(), second.title);
    assert.deepEqual(await items.evaluateAll(rows => rows.map(row => row.dataset.ytid)), [added.youtubeId, first.youtubeId, second.youtubeId]);
    assert.deepEqual(await page.evaluate(() => [queuePlayer.loads, queuePlayer.plays, queuePlayer.pauses]), [0, 1, 0]);
    await page.evaluate(() => queuePlayer.events.onStateChange({ data: 2 }));
    await items.last().click();
    assert.deepEqual(await page.evaluate(() => [queuePlayer.loads, queuePlayer.plays, queuePlayer.pauses]), [0, 2, 0]);
    await page.evaluate(() => queuePlayer.events.onStateChange({ data: 0 }));
    await page.locator('[data-playlist-add]').click();
    await page.locator('#mediaPickGrid input[value="' + fourth.youtubeId + '"]').check();
    await page.locator('#mediaPickConfirm').click();
    assert.equal(await page.locator('#mediaWatchTitle').textContent(), fourth.title);
    assert.equal(await page.locator('#mediaWatchStart').isVisible(), true);
    await items.nth(1).click();
    await page.evaluate(() => {
      window.dispatchEvent(new Event('pagehide'));
      const persisted = new Event('pageshow');
      Object.defineProperty(persisted, 'persisted', { value: true });
      window.dispatchEvent(persisted);
    });
    assert.equal(await page.locator('#mediaWatchStart').isVisible(), true);
    assert.equal(await page.locator('#mediaWatch iframe').count(), 0);
    await items.nth(1).click();
    const iframeAfterPersisted = await page.locator('#mediaWatch iframe').elementHandle();
    revision = '2';
    await page.clock.fastForward(15_000);
    await page.waitForFunction(() => document.querySelector('main.media-shell').dataset.catalogRevision === '2');
    assert.equal(await page.locator('#mediaWatch iframe').evaluate((node, before) => node === before, iframeAfterPersisted), true);
    await page.locator('[data-media-playlist-toggle]').click();
    await page.reload();
    assert.equal(await page.locator('#mediaPlaylistBody').isHidden(), true);
    assert.equal(await page.locator('#mediaPlaylistCount').textContent(), '1 / 2');
  } finally {
    await page.close();
  }
}

async function verifySocialMedia(browser, artifactDir) {
  const page = await browser.newPage({ viewport: { width: 390, height: 844 } });
  page.setDefaultTimeout(10000);
  const coverUrl = '/uploads/images/media-social/2026-12-21/cover.jpg';
  const videoUrl = '/uploads/videos/media-social/2026-12-21/clip.webm';
  const tiktok = {
    id: 91, youtubeId: 'tt:a123456', social: true, provider: 'TIKTOK', providerLabel: 'TikTok',
    providerPostId: 'a123456', coverUrl, videoUrl,
    sourceUrl: 'https://www.tiktok.com/@account/video/123456', title: '틱톡 챌린지',
    tab: 'shorts', tabLabel: 'Shorts & 릴스', duration: '0:15', publishedOn: '2026-12-11'
  };
  const instagram = { ...tiktok, id: 93, youtubeId: 'ig:b123456', provider: 'INSTAGRAM',
    providerLabel: 'Instagram', sourceUrl: 'https://www.instagram.com/reel/b123456/', title: '인스타그램 릴스' };
  let rows = [tiktok];
  let clip;
  const writes = [];
  const options = '<option value="mv">MV</option><option value="shorts" selected>Shorts &amp; 릴스</option>' +
    '<option value="plain">하위 탭 없는 탭</option>';
  const choices = { mv: [{ key: 'teaser', label: '티저' }], shorts: [{ key: 'challenge', label: '챌린지' }] };
  const memberPicker = id => '<div class="member-portrait-picker" id="' + id + '">' +
    ['김유연', '김나경', '공유빈', '정혜린'].map(name => '<button type="button" class="mpp-item" data-value="' + name + '" data-name="' +
      name + '">' + name + '</button>').join('') + '</div><div data-artist-inputs></div>';
  const youtubeRequests = [];
  const template = fs.readFileSync(path.join(__dirname, '../../src/main/resources/templates/archive/media.mustache'), 'utf8');
  const upload = template.slice(template.indexOf('<div class="ar-dialog" id="mediaSocialModal"'),
      template.indexOf('<div class="ar-dialog" id="mediaEditModal"'))
    .replace(/\{\{#_csrf\}\}[\s\S]*?\{\{\/_csrf\}\}/g, '')
    .replace(/\{\{<partials\/archive-admin-fields\}\}[\s\S]*?\{\{\/partials\/archive-admin-fields\}\}/g,
      '<div data-unit-checks><label><input type="checkbox" name="unitIds" value="7" data-members="김유연,김나경">유닛</label>' +
      '<label><input type="checkbox" name="unitIds" value="8" data-members="김나경,공유빈">두 번째 유닛</label></div>' +
      '<span><span data-picker-count>0</span>명 선택</span>' +
      '<button type="button" data-picker-all>전원</button><button type="button" data-picker-clear>모두 해제</button>' +
      memberPicker('media-social-picker'));
  let shortsChoices = choices.shorts;
  function fixture(tab) {
    const cards = (tab === 'all' || tab === 'shorts' ? rows : []).map(row => '<article class="media-short"><a class="media-short__open" ' +
      'data-site-target="#ytModal" data-ytid="' + row.youtubeId + '" href="/media/official/' + row.youtubeId +
      '"><img class="media-short__still" src="' + row.coverUrl + '" alt="">' + row.title + '</a></article>').join('');
    return html.replace('<iframe id="ytPlayer" src="" title="player"></iframe>',
      '<iframe id="ytPlayer" title="player"></iframe><div class="media-social-player" id="socialPlayer" hidden></div>')
      .replace('<section class="media-shorts is-preview">', '<section class="media-shorts is-preview">' + cards)
      .replaceAll(JSON.stringify(videos), JSON.stringify([...videos, ...rows]))
      .replace('<input type="hidden" name="tab" value="all">', '<input type="hidden" name="tab" value="' + tab + '">')
      .replace('<input id="mediaAddTitle"', '<input id="mediaAddUrl" name="youtubeId"><input id="mediaAddTitle"')
      .replace('<input type="hidden" id="mediaEditId"', '<select id="mediaEditTab" name="tab">' + options + '</select>' +
        '<label data-subsection-field hidden>하위 탭<select id="mediaEditSub" name="subsection"></select></label>' +
        memberPicker('media-edit-picker') +
        '<label data-social-edit hidden>원본 URL <input id="mediaEditSocialUrl" name="sourceUrl" type="url"></label>' +
        '<label>제목 <input id="mediaEditTitle" name="title"></label><input type="hidden" id="mediaEditId"')
      .replace('<script>' + read('js/media-page.js') + '</script>', () =>
        '<button type="button" id="mediaSocialOpen" data-admin-only aria-haspopup="dialog">릴스·틱톡 업로드</button>' + upload +
        '<style>' + read('css/file-picker.css') + read('css/archive-cover-picker.css') + '</style>' +
        '<script type="application/json" id="mediaNavChoices">' + JSON.stringify({ ...choices, shorts: shortsChoices }) + '</script>' +
        ['file-picker', 'member-portrait-picker', 'unit-checkbox-group', 'member-selection-summary', 'media-social-player', 'media-social-upload', 'media-page'].map(name =>
          '<script>' + read('js/' + name + '.js').replaceAll('</script>', '<\\/script>') + '</script>').join(''));
  }
  try {
    await page.route(/^https?:\/\//, route => {
      const request = route.request();
      const url = new URL(request.url());
      if (/youtube|ytimg/.test(url.host) && /(?:tt|ig)(?:%3A|:)/i.test(url.href)) youtubeRequests.push(url.href);
      if (url.host !== 'social-media.test') return route.fulfill({ status: 204 });
      if (url.pathname === videoUrl && clip) return route.fulfill({ contentType: 'video/webm', body: clip });
      if (url.pathname === coverUrl) return route.fulfill({ contentType: 'image/png',
        body: Buffer.from('iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mP8/x8AAwMCAO+a2foAAAAASUVORK5CYII=', 'base64') });
      if (url.pathname === '/js/media-social-player.js') {
        return route.fulfill({ contentType: 'application/javascript; charset=utf-8', body: read('js/media-social-player.js') });
      }
      if (url.pathname.startsWith('/media/official/tt:')) {
        const detail = fs.readFileSync(path.join(staticRoot, '../templates/archive/media_detail.mustache'), 'utf8');
        const socialMarkup = detail.match(/<div class="media-detail-short media-social-player" data-social-detail>[\s\S]*?<\/div>/)[0]
          .replace(/\{\{#videoUrl\}\}([\s\S]*?)\{\{\/videoUrl\}\}/, '$1')
          .replace(/\{\{#sourceUrl\}\}[\s\S]*?\{\{\/sourceUrl\}\}/, '')
          .replaceAll('{{coverUrl}}', coverUrl)
          .replaceAll('{{videoUrl}}', videoUrl);
        return route.fulfill({
          contentType: 'text/html; charset=utf-8',
          body: '<!doctype html><html lang="ko"><head><meta charset="utf-8"></head><body>' +
            socialMarkup + '<script src="/js/media-social-player.js" defer></script></body></html>'
        });
      }
      if (url.pathname.endsWith('/admin/status')) return route.fulfill({ json: { configured: true, admin: true } });
      if (url.pathname.endsWith('/pick-catalog')) return route.fulfill({ json: [...videos, ...rows, instagram] });
      if (url.pathname.startsWith('/api/media/official/videos/')) {
        const id = decodeURIComponent(url.pathname.split('/').at(-1));
        const video = [...rows, instagram].find(item => item.youtubeId === id);
        return route.fulfill(video ? { json: { ...video, description: '소셜 영상 설명' } } : { status: 404 });
      }
      if (request.method() === 'POST') {
        const body = request.postDataBuffer()?.toString('latin1') || '';
        const endpoint = decodeURIComponent(url.pathname);
        writes.push({ path: endpoint, body });
        if (endpoint.endsWith('/tt:a123456/edit')) {
          rows = rows.map(row => ({ ...row, title: '틱톡 수정', sourceUrl: '' }));
        }
        if (endpoint.endsWith('/tt:a123456/delete')) rows = [];
        if (endpoint.endsWith('/social/upload')) {
          if (writes.filter(write => write.path === endpoint).length === 1) {
            return route.fulfill({ status: 415, contentType: 'text/plain; charset=utf-8', body: '파일의 형식을 확인해 주세요.' });
          }
          rows = [{ ...tiktok, youtubeId: 'tt:uploaded', title: '등록한 릴스' }];
        }
        return route.fulfill({ status: 204 });
      }
      if (url.pathname.includes('/api/')) return route.fulfill({ json: [] });
      return route.fulfill({ contentType: 'text/html', body: fixture(url.searchParams.get('tab') || 'all') });
    });
    await page.goto('https://social-media.test/media/official?tab=shorts');
    await page.evaluate(() => { window.SiteFeedback.confirm = async () => true; });
    clip = Buffer.from(await page.evaluate(async () => {
      const canvas = document.createElement('canvas');
      canvas.width = 64;
      canvas.height = 96;
      document.body.append(canvas);
      const context = canvas.getContext('2d');
      context.fillRect(0, 0, canvas.width, canvas.height);
      const stream = canvas.captureStream(0);
      const track = stream.getVideoTracks()[0];
      const recorder = new MediaRecorder(stream, { mimeType: 'video/webm;codecs=vp8' });
      const chunks = [];
      const done = new Promise(resolve => { recorder.onstop = resolve; });
      recorder.ondataavailable = event => chunks.push(event.data);
      recorder.start();
      for (let frame = 0; frame < 18; frame++) {
        context.fillStyle = frame % 2 ? 'blue' : 'green';
        context.fillRect(0, 0, canvas.width, canvas.height);
        track.requestFrame();
        await new Promise(resolve => setTimeout(resolve, 44));
      }
      recorder.stop();
      await done;
      track.stop();
      canvas.remove();
      return Array.from(new Uint8Array(await new Blob(chunks).arrayBuffer()));
    }));
    assert.equal(clip.subarray(0, 4).toString('hex'), '1a45dfa3');
    const card = page.locator('.media-short__open[data-ytid="tt:a123456"]');
    assert.equal(await card.locator('img').getAttribute('src'), coverUrl);
    await page.locator('[data-playlist-add]').click();
    await page.locator('#mediaPickGrid input[value="tt:a123456"]').check();
    await page.locator('#mediaPickConfirm').click();
    assert.equal(await page.locator('#mediaPlaylistList [data-ytid="tt:a123456"] img:not(.media-playlist__play)').getAttribute('src'), coverUrl);
    await page.locator('#mediaWatchStart').click();
    const inlineVideo = page.locator('#mediaWatchSocial video');
    await inlineVideo.waitFor();
    assert.equal(await inlineVideo.getAttribute('src'), videoUrl);
    assert.equal(await page.locator('#ytModal').isHidden(), true);
    for (const width of [390, 768, 1440]) {
      await page.setViewportSize({ width, height: 900 });
      assert.equal(await page.evaluate(() => document.documentElement.scrollWidth <= window.innerWidth), true);
      await page.locator('#mediaWatch').screenshot({ path: path.join(artifactDir, 'playlist-' + width + '-social.png') });
    }
    await page.setViewportSize({ width: 390, height: 844 });
    await page.locator('[data-playlist-add]').click();
    await page.locator('#mediaPickGrid input[value="ig:b123456"]').check();
    await page.locator('#mediaPickConfirm').click();
    await page.locator('#mediaPlaylistList a[data-ytid="ig:b123456"]').click();
    await page.locator('#mediaWatchSocial a[href^="https://www.instagram.com/"]').waitFor();
    assert.equal(await inlineVideo.getAttribute('src'), videoUrl);
    assert.equal(await page.locator('#mediaWatch iframe').count(), 0);
    await page.locator('[data-playlist-remove="ig:b123456"]').click();
    await card.click();
    const player = page.locator('#ytModal');
    const localVideo = player.locator('#socialPlayer video');
    await localVideo.waitFor();
    assert.equal(await localVideo.getAttribute('src'), videoUrl);
    assert.equal(await localVideo.getAttribute('poster'), coverUrl);
    assert.equal(await localVideo.evaluate(video => video.paused), true);
    assert.deepEqual(
      await localVideo.evaluate(video => ({ volume: video.volume, muted: video.muted })),
      { volume: 0.2, muted: false }
    );
    await localVideo.evaluate(async video => {
      video.volume = 0.65;
      await video.play();
      video.pause();
    });
    assert.deepEqual(
      await localVideo.evaluate(video => ({ volume: video.volume, muted: video.muted })),
      { volume: 0.65, muted: false }
    );
    assert.equal(await player.locator('#ytPlayer').isVisible(), false);
    assert.equal(await player.getByRole('link', { name: 'TikTok에서 원본 보기' }).getAttribute('href'), tiktok.sourceUrl);
    await player.screenshot({ path: path.join(artifactDir, 'social-player-mobile.png') });
    for (const width of [320, 390, 768, 1280]) {
      await page.setViewportSize({ width, height: 844 });
      const bounds = await localVideo.boundingBox();
      assert.ok(bounds.x >= 0 && bounds.x + bounds.width <= width + 1, 'player at ' + width);
    }
    const previousVideo = await localVideo.elementHandle();
    await page.evaluate(() => window.SiteUi.modal(document.getElementById('ytModal')).hide());
    await localVideo.waitFor({ state: 'detached' });
    assert.equal(await previousVideo.evaluate(video => video.paused && !video.hasAttribute('src')), true);

    await page.setViewportSize({ width: 390, height: 844 });
    await page.locator('[data-playlist-add]').click();
    await page.locator('#mediaPickGrid input[value="ig:b123456"]').check();
    await page.locator('#mediaPickConfirm').click();
    await page.locator('#mediaPlaylistList a[data-ytid="ig:b123456"]').click();
    await page.locator('#mediaWatchSocial a[href^="https://www.instagram.com/"]').waitFor();
    assert.equal(await inlineVideo.getAttribute('src'), videoUrl);
    assert.equal(await page.locator('#mediaWatch iframe').count(), 0);
    await page.locator('[data-playlist-remove="ig:b123456"]').click();
    await card.click();
    await localVideo.waitFor();
    assert.deepEqual(
      await localVideo.evaluate(video => ({ volume: video.volume, muted: video.muted })),
      { volume: 0.2, muted: false }
    );
    await player.locator('#ytModalEdit').click();
    const edit = page.locator('#mediaEditForm');
    assert.equal(await edit.locator('#mediaEditTab').isEnabled(), true);
    assert.equal(await edit.locator('#mediaEditTab').inputValue(), 'shorts');
    await edit.locator('.media-sub-multi__trigger').click();
    await edit.getByRole('option', { name: '챌린지' }).click();
    await edit.locator('.media-sub-multi__trigger').press('Enter');
    await edit.getByRole('button', { name: '김유연' }).click();
    assert.equal(await edit.locator('#mediaEditSocialUrl').inputValue(), tiktok.sourceUrl);
    await edit.locator('#mediaEditSocialUrl').fill('');
    await edit.locator('[name=title]').fill('틱톡 수정');
    await edit.getByRole('button', { name: '저장' }).click();
    await card.filter({ hasText: '틱톡 수정' }).click();
    assert.equal(await player.getByRole('link', { name: 'TikTok에서 원본 보기' }).count(), 0);
    await player.locator('#ytModalDelete button').click();
    await page.locator('#mediaPlaylistList [data-ytid="tt:a123456"]').waitFor({ state: 'detached' });

    await page.locator('#mediaAddOpen').click();
    const add = page.locator('#mediaAddForm');
    assert.equal(await add.locator('[name=provider], [name=sourceUrl], [data-social-add]').count(), 0);
    await page.keyboard.press('Escape');
    await page.locator('#mediaSocialOpen').click();
    const social = page.locator('#mediaSocialForm');
    const tab = social.locator('input[type=hidden][name=tab]');
    const subField = social.locator('[data-subsection-field]');
    const artists = () => social.evaluate(form => new FormData(form).getAll('artistNames').sort());
    assert.equal(await tab.inputValue(), 'shorts');
    assert.deepEqual(await social.locator('#mediaSocialSub option').allTextContents(), ['전체', '챌린지']);
    assert.equal(await social.locator('textarea[name=description], select[name=tab]').count(), 0);
    assert.deepEqual(await social.locator('[name=provider], [name=title], [name=publishedOn], #mediaSocialSub, ' +
      '#media-social-picker, [name=video], [name=cover], [name=sourceUrl]').evaluateAll(fields =>
      fields.map(field => field.getAttribute('name') || field.id)),
          ['provider', 'title', 'publishedOn', 'mediaSocialSub', 'media-social-picker', 'video', 'cover', 'sourceUrl']);
    const member = social.getByRole('button', { name: '김유연' });
    const unit = social.getByRole('checkbox', { name: '유닛', exact: true });
    const secondUnit = social.getByRole('checkbox', { name: '두 번째 유닛' });
    await unit.check();
    assert.deepEqual(await artists(), ['김나경', '김유연']);
    await secondUnit.check();
    assert.deepEqual(await artists(), ['공유빈', '김나경', '김유연']);
    await member.press('Space');
    assert.deepEqual(await artists(), ['공유빈', '김나경']);
    assert.equal(await unit.isChecked(), true);
    assert.equal(await secondUnit.isChecked(), true);
    assert.equal(await social.locator('[data-picker-count]').textContent(), '2');
    await social.getByRole('button', { name: '정혜린' }).click();
    assert.deepEqual(await artists(), ['공유빈', '김나경', '정혜린']);
    await page.setViewportSize({ width: 320, height: 844 });
    await unit.uncheck();
    assert.deepEqual(await artists(), ['공유빈', '김나경', '정혜린']);
    await social.getByRole('button', { name: '전원' }).click();
    assert.equal((await artists()).length, 4);
    assert.equal(await secondUnit.isChecked(), true);
    await social.getByRole('button', { name: '모두 해제' }).click();
    assert.deepEqual(await artists(), []);
    assert.deepEqual(await social.evaluate(form => new FormData(form).getAll('unitIds')), ['']);
    await unit.check();
    assert.deepEqual(await artists(), ['김나경', '김유연']);
    await page.setViewportSize({ width: 390, height: 844 });
    await social.getByRole('button', { name: '취소' }).click();
    assert.equal(await tab.inputValue(), 'shorts');
    assert.deepEqual(await artists(), []);
    assert.equal(await social.locator('[data-unit-checks] input:checked').count(), 0);
    await page.locator('#mediaSocialOpen').click();
    await social.getByRole('checkbox', { name: '유닛', exact: true }).check();
    const dateLabel = social.locator('label.ar-date-field');
    assert.match((await dateLabel.textContent()).trim(), /^공개일 \(비우면 오늘\)/);
    await social.locator('[name=title]').fill('직접 등록한 틱톡');
    await social.locator('[name=video]').setInputFiles({ name: 'clip.webm', mimeType: 'video/webm', buffer: clip });
    try {
      await social.getByText('영상에서 선택한 커버').waitFor({ timeout: 8000 });
    } catch (error) {
      const previewState = await social.evaluate(form => {
        const video = form.querySelector('.ar-cover-stage video');
        return { files: form.elements.video.files.length, src: video.getAttribute('src'),
          time: video.currentTime, duration: String(video.duration), ready: video.readyState,
          seeking: video.seeking, error: video.error?.message, status: form.innerText };
      });
      throw new Error(JSON.stringify(previewState), { cause: error });
    }
    assert.match(await social.locator('[name=duration]').inputValue(), /^\d+:[0-5]\d$/);
    for (const width of [320, 390, 768, 1280]) {
      await page.setViewportSize({ width, height: 844 });
      assert.equal(await social.evaluate(form => form.scrollWidth <= form.clientWidth), true, 'upload at ' + width);
      const subTrigger = subField.locator('.media-sub-multi__trigger');
      await subTrigger.evaluate(button => button.scrollIntoView({ block: 'center' }));
      await subTrigger.click();
      const subOption = social.getByRole('option', { name: '챌린지' });
      if (await subOption.getAttribute('aria-selected') === 'false') await subOption.click();
      assert.equal(await subOption.getAttribute('aria-selected'), 'true');
      await subTrigger.press('Enter');
      if (width <= 390) {
        await social.screenshot({ path: path.join(artifactDir, 'social-upload-' + width + '.png') });
      }
    }
    await social.getByRole('button', { name: '업로드', exact: true }).click();
    await social.getByText('파일의 형식을 확인해 주세요.').waitFor();
    await social.getByRole('button', { name: '업로드', exact: true }).click();
    await social.waitFor({ state: 'hidden' });
    await page.locator('.media-shorts [data-ytid="tt:uploaded"]').waitFor();
    assert.deepEqual(writes.map(write => write.path), [
      '/media/official/tt:a123456/edit', '/media/official/tt:a123456/delete',
      '/media/official/social/upload', '/media/official/social/upload'
    ]);
    assert.match(writes[2].body, /name="unitIds"\r\n\r\n7\r\n/);
    assert.match(writes[2].body, /name="provider"\r\n\r\nTIKTOK/);
    assert.match(writes[0].body, /name="tab"\r\n\r\nshorts/);
    assert.match(writes[0].body, /name="subsection"\r\n\r\nchallenge/);
    assert.match(writes[0].body, /name="artistNames"\r\n\r\n/);
    assert.match(writes[2].body, /name="tab"\r\n\r\nshorts/);
    assert.match(writes[2].body, /name="subsection"\r\n\r\nchallenge/);
    assert.doesNotMatch(writes[2].body, /name="description"/);
    assert.equal((writes[2].body.match(/name="artistNames"/g) || []).length, 2);
    assert.match(writes[2].body, /name="title"\r\n\r\n[^\r\n]+/);
    assert.match(writes[2].body, /name="video"; filename="clip.webm"/);
    assert.match(writes[2].body, /name="cover"; filename="cover.jpg"[\s\S]*?Content-Type: image\/jpeg/);
    assert.match(writes[2].body, /name="duration"\r\n\r\n\d+:[0-5]\d/);
    assert.doesNotMatch(writes[2].body, /name="youtubeId"/);
    for (const current of ['mv', 'all']) {
      await page.goto('https://social-media.test/media/official?tab=' + current);
      await page.locator('#mediaSocialOpen').click();
      await social.locator('[name=title]').fill('쇼츠에 등록');
      await social.locator('[name=video]').setInputFiles({ name: 'clip.webm', mimeType: 'video/webm', buffer: clip });
      await social.locator('[name=cover]').setInputFiles({ name: 'cover.jpg', mimeType: 'image/jpeg',
        buffer: Buffer.from([0xff, 0xd8, 0xff, 0xd9]) });
      const listing = current === 'mv' ? page.waitForURL('**/media/official?tab=shorts')
        : page.waitForRequest(request => request.method() === 'GET' &&
          new URL(request.url()).searchParams.get('partial') === '1' && !request.isNavigationRequest());
      await social.getByRole('button', { name: '업로드', exact: true }).click();
      await listing;
      assert.equal(new URL(page.url()).searchParams.get('tab'), current === 'mv' ? 'shorts' : 'all');
      await page.locator('.media-shorts [data-ytid="tt:uploaded"]').waitFor();
      assert.equal(await page.locator('.media-archive [data-ytid="tt:uploaded"]').count(), 0);
    }
    shortsChoices = [];
    await page.reload();
    await page.locator('#mediaSocialOpen').click();
    assert.equal(await subField.isVisible(), false);
    assert.equal(await social.evaluate(form => new FormData(form).has('subsection')), false);
    for (const detailId of ['tt:a123456', 'tt:next']) {
      await page.goto('https://social-media.test/media/official/' + detailId);
      const detailVideo = page.locator('[data-social-detail] video');
      await detailVideo.waitFor();
      assert.deepEqual(
        await detailVideo.evaluate(video => ({ volume: video.volume, muted: video.muted })),
        { volume: 0.2, muted: false }
      );
      await detailVideo.evaluate(async video => {
        video.volume = 0.65;
        await video.play();
        video.pause();
      });
      assert.deepEqual(
        await detailVideo.evaluate(video => ({ volume: video.volume, muted: video.muted })),
        { volume: 0.65, muted: false }
      );
    }
    assert.deepEqual(youtubeRequests, []);
  } finally {
    await page.close();
  }
}

async function verifyCastModesAndMemberPicker(browser, artifactDir) {
  const api = '/api/media/official/cast-suggestions';
  const names = ['테스트 이전 멤버', ...roster.slice(0, 23)];
  const rows = [
    { youtubeId: 'castVideo01', title: '출연 24명 영상', state: 'saved', before: names, names, confidence: '' },
    { youtubeId: 'castVideo02', title: '제안 영상', state: 'suggested', before: [], names: ['이지우'], confidence: 'low' },
    { youtubeId: 'castVideo03', title: '다시 확인 영상', state: 'review', before: ['김유연'], names: ['정혜린'], confidence: 'high' },
    { youtubeId: 'castVideo04', title: '추정 불가 영상', state: 'unmatched', before: [], names: [], confidence: '' }
  ].map(row => ({ tab: 'mv', tabLabel: 'MV', subsection: 'teaser', subsectionLabel: '티저', reasons: [], ...row }));
  const castMarkup = mediaTemplate.slice(mediaTemplate.indexOf('<div class="ar-dialog" id="mediaCastModal"'),
    mediaTemplate.indexOf('<div class="ar-dialog" id="mediaAddModal"'))
    .replace(/\{\{#editMemberOptions\}\}[\s\S]*?\{\{\/editMemberOptions\}\}/,
      roster.map((name, index) => '<button type="button" class="mpp-item" data-value="' + name +
        '" data-frame="' + (index + 1) + '"><span class="artist-tab-avatar"><span class="artist-tab-fallback">' +
        name + '</span></span><span class="artist-tab-label">' + name + '</span></button>').join(''))
    .replace(/\{\{#sortOptions\}\}[\s\S]*?\{\{\/sortOptions\}\}/,
      '<option value="latest">최신순</option><option value="views">조회순</option>')
    .replace(/\{\{#formTabs\}\}[\s\S]*?\{\{\/formTabs\}\}/,
      '<option value="mv">MV</option><option value="signal">SIGNAL</option><option value="empty">빈 분류</option>')
    .replace(/\{\{<partials\/ui\/search-control\}\}[\s\S]*?\{\{\/partials\/ui\/search-control\}\}/,
      '<input type="search" id="mediaCastSearch" aria-label="영상 검색">')
    .replace('{{#castDateFilter}}{{>partials/date-range-filter}}{{/castDateFilter}}',
      '<div data-date-filter><button type="button" data-date-toggle><span class="truncate"></span></button>' +
      '<div data-date-popover hidden><input type="date" data-date-from><input type="date" data-date-to></div></div>');
  const fixture = html.replace('</style>', '#mediaCastFilters .ar-sort-control .material-symbols-outlined {font-size:0!important}' +
    '#mediaCastFilters .ar-sort-control .material-symbols-outlined::after {content:"▾";font-size:1rem}</style>')
    .replace('</main>', '<button id="mediaCastOpen">멤버 다중 수정</button></main>' + castMarkup)
    .replace('<script>' + read('js/media-page.js'), () =>
      '<script type="application/json" id="mediaNavChoices">' +
      '{"mv":[{"key":"teaser","label":"티저"},{"key":"music","label":"뮤비"},{"key":"empty","label":"빈 속탭"}]}</script>' +
      '<script>' + read('js/member-portrait-picker.js') + '</script>' +
      '<script>' + read('js/modal-navigation.js') + '</script><script>' + read('js/media-page.js'));
  await Promise.all([1440, 768, 390].map(async width => {
    const page = await browser.newPage({ viewport: { width, height: 900 }, reducedMotion: 'reduce' });
    page.setDefaultTimeout(8000);
    const writes = [];
    const queries = [];
    let releaseSlow;
    let bulk = false;
    const slow = new Promise(resolve => { releaseSlow = resolve; });
    try {
      await page.addInitScript(() => {
        const fetch = window.fetch;
        window.fetch = (url, options) => fetch(url, String(url).includes('state=review')
          ? { ...options, signal: undefined } : options);
      });
      await page.route('**/*', async route => {
        const url = new URL(route.request().url());
        if (url.hostname === 'img.youtube.com') return route.fulfill({
          contentType: 'image/svg+xml',
          body: '<svg xmlns="http://www.w3.org/2000/svg" width="480" height="270"><rect width="480" height="270" fill="#294451"/></svg>'
        });
        const state = url.searchParams.get('state');
        const mode = state ? rows.filter(row => row.state === state) : rows;
        const items = mode.filter(row => !url.searchParams.has('confidence') || row.confidence === url.searchParams.get('confidence'));
        if (url.pathname === api + '/ids') {
          const entries = bulk ? Array.from({ length: 5996 }, (_, index) => ({
            ...rows[0], youtubeId: 'bulk' + index, before: names, names: [...names].reverse()
          })) : [];
          return route.fulfill({ json: [...items, ...entries] });
        }
        if (url.pathname === api + '/list') {
          queries.push(Object.fromEntries(url.searchParams));
          if (state === 'review' && url.searchParams.get('q') === '늦은 응답') await slow;
          return route.fulfill({ json: {
            items, total: items.length, page: 1, totalPages: 1, lookupAvailable: true,
            modeCounts: { all: 4, saved: 1, suggested: 1, review: 1, unmatched: 1 },
            tabs: { signal: 1, mv: mode.length },
            subsections: url.searchParams.get('tab') === 'mv' ? { music: 1, teaser: mode.length } : {}
          } });
        }
        if (url.pathname === api) {
          writes.push(route.request().postDataJSON());
          return route.fulfill({ json: writes.at(-1).map(row => ({ youtubeId: row.youtubeId, applied: true })) });
        }
        if (url.pathname.endsWith('/admin/status')) return route.fulfill({ json: { admin: true } });
        if (url.hostname === 'cast-watch.test' && url.pathname === '/media/official') {
          return route.fulfill({ contentType: 'text/html', body: fixture });
        }
        return route.fulfill({ status: 204 });
      });
      await page.goto('https://cast-watch.test/media/official');
      const cast = name => page.locator('#mediaCast' + name);
      await cast('Open').click();
      const summary = cast('List').locator('.media-cast-member-summary').first();
      const trigger = cast('List').locator('[data-cast-members="castVideo01"]');
      const picker = cast('MemberModal');
      const capture = async (dialog, name) => {
        assert.equal(await dialog.evaluate(node => node.scrollWidth <= node.clientWidth), true);
        await page.screenshot({ path: path.join(artifactDir, 'cast-' + width + '-' + name + '.png') });
      };
      await summary.getByText(/출연 24명/).waitFor();
      assert.equal(await picker.isHidden(), true);
      assert.equal(await cast('List').getByText('멤버 비우기').count(), 0);
      assert.deepEqual(await cast('Tab').locator('option').evaluateAll(nodes => nodes.map(node => node.value)), ['', 'mv', 'signal']);
      assert.equal(await cast('SubField').isHidden(), true);
      await capture(cast('Modal'), 'all');
      await trigger.click();
      assert.equal(await cast('Modal').evaluate(node => node.inert), true);
      assert.equal(await picker.locator('.mpp-item').count(), 24);
      await capture(picker, 'picker-24');
      await picker.locator('.ar-close').click();
      assert.equal(await trigger.evaluate(node => document.activeElement === node), true);
      await trigger.click();
      await picker.getByRole('button', { name: '윤서연 빼기' }).click();
      assert.equal(await picker.getByRole('button', { name: '이지우 빼기' }).count(), 1);
      assert.equal(await picker.locator('[data-value="윤서연"]').getAttribute('aria-pressed'), 'false');
      await picker.locator('[data-value="윤서연"]').click();
      assert.equal(await picker.locator('#mediaCastMemberNames button').last().getAttribute('aria-label'), '윤서연 빼기');
      await picker.locator('[data-value="윤서연"]').click();
      assert.equal(await picker.getByRole('button', { name: '테스트 이전 멤버 빼기' }).count(), 1);
      await page.keyboard.press('Escape');
      assert.equal(await picker.isHidden(), true);
      assert.equal(await trigger.evaluate(node => document.activeElement === node), true);
      assert.match(await cast('Count').textContent(), /1개 선택 · 멤버 변경 1개/);
      await cast('All').click();
      await cast('Status').getByText('4개 영상을 선택했어요.').waitFor();
      assert.match(await cast('Count').textContent(), /^4개 선택/);
      await cast('Clear').click();
      assert.match(await summary.textContent(), /적용 후 23명/);
      assert.equal(await summary.locator('.is-removed').getAttribute('title'), '− 윤서연');
      assert.equal(await summary.locator('.media-cast-summary-line').first().evaluate(node => getComputedStyle(node).webkitLineClamp), '2');
      assert.equal(await cast('List').locator('article').nth(1).locator('.is-added, .is-removed').count(), 0);
      assert.equal(await cast('List').locator('article').nth(2).locator('.is-added').textContent(), '+ 정혜린');
      assert.equal(await cast('List').locator('article').nth(2).locator('.is-removed').textContent(), '− 김유연');
      assert.equal(await cast('Apply').isDisabled(), true);
      if (await cast('FilterToggle').isVisible()) {
        assert.equal(await cast('FilterPanel').isHidden(), true);
        assert.equal(await cast('State').locator('..').getByRole('button', { name: '모드' }).isVisible(), true);
        await cast('FilterToggle').click();
      }
      const set = (name, value) => cast(name).evaluate((node, next) => {
        node.value = next;
        node.dispatchEvent(new Event('change', { bubbles: true }));
      }, value);
      const ready = () => page.waitForFunction(() => document.getElementById('mediaCastList').getAttribute('aria-busy') === 'false');
      await cast('Search').fill('검색어');
      await page.waitForRequest(req => req.url().includes('/list?') && new URL(req.url()).searchParams.get('q') === '검색어');
      await ready();
      assert.equal(await cast('FilterCount').isHidden(), true);
      assert.equal(await cast('Reset').isEnabled(), true);
      await cast('Reset').click();
      await ready();
      await set('Sort', 'views');
      await ready();
      await cast('Filters').locator('[data-date-from]').evaluate(node => {
        node.value = '2025-02-01';
        node.dispatchEvent(new Event('archive-date-close', { bubbles: true }));
      });
      await ready();
      for (const [mode, hasConfidence] of [['saved', false], ['review', true], ['suggested', true], ['unmatched', false]]) {
        await set('State', mode);
        await ready();
        assert.equal(await cast('ConfidenceField').isVisible(), hasConfidence);
        assert.equal(await cast('Lookup').isVisible(), mode === 'unmatched');
        assert.equal(queries.at(-1).sort, 'views');
        assert.equal(queries.at(-1).from, '2025-02-01');
        assert.equal(queries.at(-1).confidence, undefined);
        assert.equal(queries.at(-1).tab, undefined);
        assert.equal(queries.at(-1).sub, undefined);
        await capture(cast('Modal'), mode);
        if (hasConfidence) {
          assert.equal(await cast('Confidence').locator('option[value=low]').count(), mode === 'suggested' ? 1 : 0);
          await set('Confidence', mode === 'suggested' ? 'low' : 'high');
          await ready();
          assert.equal(queries.at(-1).confidence, mode === 'suggested' ? 'low' : 'high');
          await set('Tab', 'mv');
          await ready();
          assert.deepEqual(await cast('Sub').locator('option').evaluateAll(nodes => nodes.map(node => node.value)), ['', 'teaser', 'music']);
          await set('Sub', 'teaser');
          await ready();
        }
      }
      await cast('Search').fill('늦은 응답');
      const delayed = page.waitForRequest(req => req.url().includes('state=review') && req.url().includes('/list?'));
      await set('State', 'review');
      await delayed;
      await set('State', 'saved');
      await ready();
      const oldResponse = page.waitForResponse(res => res.url().includes('state=review') && res.url().includes('/list?'));
      releaseSlow();
      await (await oldResponse).finished();
      await summary.getByText(/적용 후 23명/).waitFor();
      await trigger.click();
      for (let index = 0; index < 23; index++) await cast('MemberNames').locator('button').first().click();
      await picker.getByText('선택한 멤버가 없어요.').waitFor();
      await picker.getByRole('button', { name: '확인' }).click();
      assert.equal(await summary.locator('.is-added, .is-removed').count(), 0);
      assert.equal(writes.length, 0);
      const applied = page.waitForResponse(res => res.url().endsWith(api) && res.request().method() === 'POST');
      await cast('Apply').click();
      await applied;
      assert.deepEqual(writes, [[{ youtubeId: rows[0].youtubeId, before: names, names: [] }]]);
      if (width === 1440) {
        await ready();
        await set('State', 'all');
        await ready();
        bulk = true;
        await cast('All').click();
        await cast('Status').getByText('6,000개 영상을 선택했어요.').waitFor();
        const durations = await cast('List').locator('input[type=checkbox]').first().evaluate(async check => {
          const samples = [];
          for (let index = 0; index < 20; index++) {
            await new Promise(resolve => requestAnimationFrame(resolve));
            const start = performance.now();
            check.click();
            samples.push(performance.now() - start);
          }
          return samples.sort((left, right) => left - right);
        });
        const p50 = durations[10].toFixed(2);
        const max = durations.at(-1).toFixed(2);
        console.log('6,000 cast rows, 20 checkbox clicks: p50 ' + p50 + 'ms, max ' + max + 'ms');
        assert.ok(durations.at(-1) < 30, 'check 6,000-row selection in under 30ms');
      }
    } finally {
      releaseSlow();
      await page.close();
    }
  }));
}

(async () => {
  const args = ['--no-sandbox'];
  if (process.platform === 'win32') args.push('--disable-gpu', '--disable-accelerated-video-encode');
  const browser = await chromium.launch({ executablePath: process.env.CHROMIUM_PATH || undefined, args });
  try {
    const artifactDir = process.env.MEDIA_TEST_ARTIFACT_DIR ||
      (process.platform !== 'win32' && fs.existsSync('/opt/cursor/artifacts')
        ? '/opt/cursor/artifacts' : path.join(os.tmpdir(), 'objekt-ui'));
    fs.mkdirSync(artifactDir, { recursive: true });
    await verifyCastModesAndMemberPicker(browser, artifactDir);
    await verifyPlaylistDetails(browser);
    await verifyPlaylistReviewRegressions(browser);
    await verifyPlaylistLayout(browser, artifactDir);
    await verifyShortsPreviewLayout(browser, artifactDir);
    await verifySocialMedia(browser, artifactDir);
    await verifySavedCastAndSuggestions(browser, artifactDir);
    await verifyMediaPlayerAndTitle(browser, artifactDir);
    await verifyLiveListing(browser);
    await verifyMediaSearchDisclosure(browser);
    await verifyLongFormDelete(browser, artifactDir);
    await verifyShortsDelete(browser, artifactDir);
    await verifyAdminToolsAndSelectAll(browser, artifactDir);
    await verifyMediaManagement(browser, artifactDir);
    await verifyPersonalizedRecommendations(browser);
    await verifyPlaylistSurvivesFilter(browser);
    const page = await browser.newPage({ viewport: { width: 1280, height: 800 } });
    const memberLookups = [];
    const deletes = [];
    await page.route('https://www.youtube.com/**', route => route.fulfill({ status: 204 }));
    await page.route('https://media.test/**', async (route) => {
      const url = route.request().url();
      if (url.endsWith('/media/official/new') || new URL(url).pathname.endsWith('/edit')) {
        assert.match(route.request().postData(), /\/media\/official\?tab=signal&era=allHaus&sort=oldest/);
        return route.fulfill({ status: 204 });
      }
      if (new URL(url).pathname.endsWith('/delete')) {
        deletes.push({
          requested: route.request().headers()['x-requested-with'],
          body: route.request().postData() || ''
        });
        return route.fulfill({ status: 204, body: '' });
      }
      if (url.split('?')[0].endsWith('/api/media/official/pick-catalog')) {
        return route.fulfill({ contentType: 'application/json', body: JSON.stringify(videos) });
      }
      if (url.includes('/api/media/official/cast-suggestions/preview')) {
        memberLookups.push(route.request().method());
        return route.fulfill({ json: { names: [] } });
      }
      if (url.includes('/api/media/official/youtube/search-status')) {
        return route.fulfill({
          contentType: 'application/json',
          body: JSON.stringify({ ready: true, running: false })
        });
      }
      if (url.includes('/api/about/members/admin/status')) {
        return route.fulfill({
          contentType: 'application/json',
          body: JSON.stringify({ configured: true, admin: true })
        });
      }
      const params = new URL(url).searchParams;
      let body = params.get('tab') === 'signal' && params.get('era') === 'allHaus'
        ? html.replace('<input type="hidden" name="tab" value="all">',
            '<input type="hidden" name="tab" value="signal"><input type="hidden" name="era" value="allHaus">')
            .replace(JSON.stringify(videos), JSON.stringify([{ ...videos[0], signalEra: 'allHaus' }]))
        : html;
      if (params.get('cols') === '5') {
        const cards = '<article class="media-card"></article>'.repeat(29);
        body = body.replace('data-cols="3">', 'data-cols="5">' + cards)
          .replace('<form class="ar-filters" id="mediaFilterForm" method="get" action="/media/official">',
            '<form class="ar-filters" id="mediaFilterForm" method="get" action="/media/official"><input type="hidden" name="cols" value="5">');
      }
      return route.fulfill({ contentType: 'text/html', body });
    });
    await page.route(/i\.ytimg\.com|img\.youtube\.com|portrait-|\.svg$/, (route) => {
      route.fulfill({
        contentType: 'image/png',
        body: Buffer.from('iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mP8z8BQDwAEhQGAhKmMIQAAAABJRU5ErkJggg==', 'base64')
      });
    });
    await page.addInitScript((saved) => {
      if (window !== window.top) return;
      if (new URLSearchParams(location.search).get('era') === 'allHaus') {
        localStorage.setItem('triples-media-playlist', JSON.stringify(saved));
      } else {
        localStorage.removeItem('triples-media-playlist');
      }
      localStorage.removeItem('triples-media-archive-cols');
      localStorage.removeItem('triples-media-playlist-collapsed');
    }, [videos[1], { ...videos[2], signalEra: 'gapyeong' }, { ...videos[0], signalEra: 'allHaus' }]);
    await page.goto('https://media.test/media/official');

    assert.equal(await page.locator('text=채널 동기화').count(), 0);
    assert.equal(await page.locator('#mediaSort option[value=registered]').textContent(), '등록순');

    assert.equal(await page.locator('#mediaPlaylistTitle').textContent(), '내 재생목록');
    assert.match(await page.locator('#mediaPlaylistEmpty').textContent(), /이 브라우저에만 저장돼요/);
    assert.equal(await page.locator('#mediaPlaylistCount').isHidden(), true);
    assert.equal(await page.locator('[data-media-playlist-toggle]').isHidden(), true);
    assert.equal(await page.locator('.media-channel').getAttribute('aria-label'), 'YouTube 채널');
    assert.equal(await page.locator('.media-channel').evaluate(link => getComputedStyle(link).borderTopWidth), '0px');
    const cols = page.locator('[data-media-cols-select]');
    assert.deepEqual(await cols.locator('option').allTextContents(), ['3줄', '4줄', '5줄']);
    assert.equal(await cols.inputValue(), '3');
    assert.equal(await page.locator('.media-grid').getAttribute('data-cols'), '3');
    assert.equal(await page.locator('.media-card .media-card__members').count(), 0);
    await page.locator('.media-channel').screenshot({ path: path.join(artifactDir, 'media-youtube-icon-button.png') });
    await page.locator('[data-media-cols-filter]').screenshot({ path: path.join(artifactDir, 'media-archive-density-closed.png') });
    const chooseCols = async (label) => {
      await page.locator('[data-media-cols-toggle]').click();
      await page.locator('.media-cols-option', { hasText: label }).click();
    };
    await page.locator('[data-media-cols-toggle]').click();
    const colsMenu = page.locator('[data-media-cols-menu]');
    await colsMenu.waitFor();
    const colsMenuStyle = await colsMenu.evaluate((node) => {
      const panel = getComputedStyle(node);
      const item = getComputedStyle(node.querySelector('.media-cols-option'));
      const selected = getComputedStyle(node.querySelector('.media-cols-option[aria-selected="true"]'));
      return {
        panel: panel.backgroundColor,
        radius: panel.borderRadius,
        align: item.textAlign,
        weight: item.fontWeight,
        selected: selected.backgroundColor
      };
    });
    assert.equal(colsMenuStyle.panel, 'rgb(23, 26, 36)');
    assert.equal(colsMenuStyle.radius, '14.4px');
    assert.equal(colsMenuStyle.align, 'left');
    assert.equal(colsMenuStyle.weight, '600');
    assert.equal(colsMenuStyle.selected, 'rgba(0, 245, 212, 0.16)');
    await colsMenu.screenshot({ path: path.join(artifactDir, 'media-archive-density-menu.png') });
    await page.locator('.media-cols-option', { hasText: '4줄' }).click();
    assert.equal(await page.locator('.media-grid').getAttribute('data-cols'), '4');
    assert.equal(await cols.inputValue(), '4');
    await chooseCols('5줄');
    await page.waitForURL('**/media/official?**cols=5');
    assert.equal(await page.locator('.media-grid article.media-card').count(), 30);
    await chooseCols('4줄');
    await page.waitForURL((url) => !url.searchParams.has('cols'));
    assert.equal(await page.locator('.media-grid article.media-card').count(), 1);
    await page.locator('#mediaFilterForm .ar-date-toggle').click();
    await page.locator('[data-date-popover]:not([hidden]) .ar-cal').waitFor();
    const dateGaps = await page.evaluate(() => {
      const wrap = document.querySelector('.ar-cal.is-empty');
      const year = wrap.querySelector('[data-part="year"]').getBoundingClientRect();
      const month = wrap.querySelector('[data-part="month"]').getBoundingClientRect();
      const day = wrap.querySelector('[data-part="day"]').getBoundingClientRect();
      const seps = [...wrap.querySelectorAll('.ar-cal-sep')].map((node) => node.getBoundingClientRect());
      return {
        yearToDot: seps[0].left - year.right,
        dotToMonth: month.left - seps[0].right,
        yearWidth: year.width,
        monthWidth: month.width
      };
    });
    assert.ok(Math.abs(dateGaps.yearWidth - dateGaps.monthWidth) < 8, 'empty year should match month width');
    assert.ok(Math.abs(dateGaps.yearToDot - dateGaps.dotToMonth) < 4, '년 and 월 should sit evenly around the first dot');
    await page.locator('[data-date-popover]').screenshot({ path: path.join(artifactDir, 'media-date-placeholder-dots.png') });
    await page.keyboard.press('Escape');

    await page.getByRole('button', { name: '영상 담기' }).click();
    const mini = page.locator('#mediaPickMini');
    const pager = page.locator('#mediaPickPager .ar-pager');
    await pager.waitFor();
    assert.equal(await page.locator('#mediaPickReset').count(), 0);
    await page.locator('.media-pick-search-row').screenshot({ path: path.join(artifactDir, 'media-pick-reset-absent.png') });
    const boxes = await page.evaluate(() => {
      const filter = document.getElementById('mediaPickMini').getBoundingClientRect();
      const nav = document.querySelector('#mediaPickPager .ar-pager').getBoundingClientRect();
      return {
        miniBottom: filter.bottom,
        pagerTop: nav.top,
        miniCenter: filter.left + filter.width / 2,
        pagerCenter: nav.left + nav.width / 2
      };
    });
    assert.ok(boxes.miniBottom <= boxes.pagerTop + 1, 'pager should sit below the mini row');
    assert.ok(Math.abs(boxes.miniCenter - boxes.pagerCenter) < 48, 'mini row and pager should stay centered');
    assert.equal(await mini.locator('#mediaPickSearch').count(), 1);
    assert.equal(await mini.locator('.media-pick-tabs select').first().getAttribute('id'), 'mediaPickTab');
    assert.equal(await mini.locator('.media-pick-search-row #mediaPickSearch').count(), 1);
    assert.equal(await page.locator('#mediaPickSort option[value=registered]').count(), 1);
    assert.equal(await page.locator('#mediaPickMemberToggle').count(), 1);
    const sizes = await page.evaluate(() => {
      const tabs = document.querySelector('.media-pick-tabs').getBoundingClientRect();
      const filters = document.querySelector('.media-pick-filters').getBoundingClientRect();
      const search = document.querySelector('.media-pick-search-row').getBoundingClientRect();
      const miniBox = document.getElementById('mediaPickMini').getBoundingClientRect();
      const tab = document.querySelector('#mediaPickMini .ar-sort-control').getBoundingClientRect();
      const pager = document.querySelector('#mediaPickPager .ar-pager');
      const style = getComputedStyle(pager);
      return {
        tabsBottom: tabs.bottom,
        filtersTop: filters.top,
        filtersBottom: filters.bottom,
        searchTop: search.top,
        miniWidth: miniBox.width,
        tabWidth: tab.width,
        pagerTop: pager.getBoundingClientRect().top,
        pagerPadLeft: parseFloat(style.paddingLeft)
      };
    });
    assert.ok(sizes.tabsBottom <= sizes.filtersTop + 1, 'tab row should sit above sort and date');
    assert.ok(sizes.filtersBottom <= sizes.searchTop + 1, 'search row should sit below sort and date');
    assert.ok(sizes.tabWidth <= sizes.miniWidth + 1, 'pick tab dropdown should fit inside mini');
    assert.ok(sizes.pagerPadLeft <= 8, 'pick pager left padding should be tight');
    await page.locator('#mediaPickModal .site-modal-panel').screenshot({ path: path.join(artifactDir, 'media-pick-modal.png') });
    const pickViewport = page.viewportSize();
    await page.setViewportSize({ width: 390, height: 844 });
    const mobilePick = page.locator('#mediaPickGrid input.media-pick-check').first();
    await mobilePick.check();
    const countBox = await page.locator('#mediaPickCount').boundingBox();
    const confirmBox = await page.locator('#mediaPickConfirm').boundingBox();
    assert.ok(countBox.x + countBox.width <= confirmBox.x && countBox.y >= confirmBox.y
      && countBox.y + countBox.height <= confirmBox.y + confirmBox.height, 'mobile count and confirm share a row');
    await page.locator('#mediaPickModal .site-modal-panel').screenshot({ path: path.join(artifactDir, 'media-pick-modal-mobile.png') });
    await page.locator('#mediaPickModal .site-modal-footer').screenshot({ path: path.join(artifactDir, 'media-pick-footer-390.png') });
    await mobilePick.uncheck();
    if (pickViewport) await page.setViewportSize(pickViewport);
    await page.locator('#mediaPickMemberToggle').click();
    await page.locator('#mediaPickMemberModal.is-open').waitFor();
    const pagerTopOpen = await page.locator('#mediaPickPager .ar-pager').evaluate((node) => node.getBoundingClientRect().top);
    assert.ok(Math.abs(pagerTopOpen - sizes.pagerTop) < 2, 'pager should not move when member modal opens');
    await page.locator('#mediaPickMemberModal .site-modal-dialog').screenshot({ path: path.join(artifactDir, 'media-member-select-modal.png') });
    await page.locator('#mediaPickMemberModal [data-site-dismiss="modal"]').click().catch(() => {});
    const shortsThumb = page.locator('.media-short__thumb');
    const shortTime = shortsThumb.getByLabel('재생시간 0:57');
    assert.equal(await shortTime.textContent(), '0:57');
    const thumbBox = await shortsThumb.boundingBox();
    const timeBox = await shortTime.boundingBox();
    assert.ok(timeBox.x > thumbBox.x + thumbBox.width / 2, 'duration should be on the right of the thumbnail');
    assert.ok(timeBox.y > thumbBox.y + thumbBox.height / 2, 'duration should be at the bottom of the thumbnail');
    assert.match(await page.locator('.media-short__meta').textContent(), /조회수 123/);
    assert.equal(await page.locator('.media-short__caption .media-card__members').count(), 0);
    assert.equal(await page.locator('.media-short__meta time').getAttribute('datetime'), '2026-11-22');
    assert.equal(await page.locator('.media-short__caption strong').first().textContent(), "'ANDLESS' in Chicago");

    const pickKind = await page.evaluate(() => {
      const card = [...document.querySelectorAll('.media-pick-card')]
        .find((node) => node.querySelector('strong')?.textContent === '영상 1');
      return card?.querySelector('small')?.textContent || '';
    });
    assert.equal(pickKind, 'MV · 티저');
    await page.evaluate(() => {
      const node = document.createElement('script');
      node.type = 'application/json';
      node.id = 'mediaNavChoices';
      node.textContent = '{"mv":[{"key":"teaser","label":"티저"}]}';
      document.body.append(node);
    });
    await page.evaluate(() => {
      const tab = document.getElementById('mediaPickTab');
      if (![...tab.options].some((option) => option.value === 'mv')) {
        const option = document.createElement('option');
        option.value = 'mv';
        option.textContent = 'MV';
        tab.append(option);
        tab.dispatchEvent(new Event('media-options'));
      }
      tab.value = 'mv';
      tab.dispatchEvent(new Event('change', { bubbles: true }));
    });
    await page.locator('#mediaPickSubField').waitFor();
    assert.equal(await page.locator('#mediaPickSub option[value="teaser"]').textContent(), '티저');
    assert.match(await page.locator('#mediaPickAll').getAttribute('class'), /site-btn--primary/);
    assert.match(await page.locator('#mediaPickClear').getAttribute('class'), /site-btn--primary/);
    const pickLayout = await page.evaluate(() => {
      const box = (node) => node.getBoundingClientRect();
      const tabs = box(document.querySelector('.media-pick-tabs'));
      const filters = box(document.querySelector('.media-pick-filters'));
      const tabPills = [...document.querySelectorAll('.media-pick-tabs > .objekt-filter')].map(box);
      const filterPills = [...document.querySelectorAll('.media-pick-filters > .objekt-filter')].map(box);
      const edge = (pill, control) => {
        const pad = parseFloat(getComputedStyle(pill).paddingRight);
        return box(pill).right - box(control).right - pad;
      };
      return {
        tabsWidth: tabs.width,
        tabWidths: tabPills.map((item) => item.width),
        filtersWidth: filters.width,
        filterWidths: filterPills.map((item) => item.width),
        dateGap: edge(document.querySelector('.media-pick-filters .ar-date-filter'), document.querySelector('.media-pick-filters .ar-date-toggle')),
        memberGap: edge(document.querySelector('.media-pick-filters .ar-member-filter'), document.querySelector('.media-pick-filters .ar-member-toggle')),
        sortGap: edge(document.querySelector('.media-pick-filters .ar-sort'), document.querySelector('.media-pick-filters .ar-sort-control')),
        tabGap: edge(document.querySelector('.media-pick-tabs .ar-sort'), document.querySelector('.media-pick-tabs .ar-sort-control'))
      };
    });
    assert.ok(Math.abs(pickLayout.tabWidths[0] - pickLayout.tabWidths[1]) < 2, '분류 and 속탭 should split the row');
    assert.ok(pickLayout.tabWidths[0] + pickLayout.tabWidths[1] > pickLayout.tabsWidth - 20);
    assert.equal(pickLayout.filterWidths.length, 3);
    assert.ok(Math.max(...pickLayout.filterWidths) - Math.min(...pickLayout.filterWidths) < 4, 'sort, date, and member should share the row');
    assert.ok(pickLayout.filterWidths.reduce((sum, width) => sum + width, 0) > pickLayout.filtersWidth - 24);
    assert.ok(pickLayout.dateGap < 3 && pickLayout.memberGap < 3 && pickLayout.sortGap < 3 && pickLayout.tabGap < 3);
    await page.locator('#mediaPickModal .site-modal-panel').screenshot({ path: path.join(artifactDir, 'media-pick-toolbar.png') });
    assert.equal(await page.locator('#mediaPickReset').isVisible(), true);
    await page.locator('#mediaPickSearch').fill('없는영상');
    await page.locator('#mediaPickReset').click();
    assert.equal(await page.locator('#mediaPickSearch').inputValue(), '');
    assert.equal(await page.locator('#mediaPickTab').inputValue(), '');
    assert.equal(await page.locator('#mediaPickReset').count(), 0);
    assert.equal(await page.locator('#mediaPickSubField').isVisible(), false);
    await page.locator('#mediaPickAll').click();
    assert.equal(await page.locator('#mediaPickCount.is-active').textContent(), '13개 선택');
    await page.locator('#mediaPickSearch').fill('없는영상');
    assert.equal(await page.locator('#mediaPickCount').textContent(), '13개 선택');
    await page.locator('#mediaPickSearch').fill('');
    assert.equal(await page.locator('#mediaPickGrid input.media-pick-check:checked').count(), 12);
    await page.locator('#mediaPickPager').getByRole('button', { name: '다음' }).click();
    assert.equal(await page.locator('#mediaPickGrid input.media-pick-check:checked').count(), 1);
    await page.locator('#mediaPickClear').click();
    assert.equal(await page.locator('#mediaPickCount').textContent(), '0개 선택');
    assert.equal(await page.locator('#mediaPickGrid input.media-pick-check:checked').count(), 0);
    await page.locator('#mediaPickPager').getByRole('button', { name: '이전' }).click();
    await page.locator('#mediaPickGrid input.media-pick-check').first().check();
    assert.equal(await page.locator('#mediaPickCount.is-active').textContent(), '1개 선택');
    await page.locator('#mediaPickModal .site-modal-close').click();
    await page.getByRole('button', { name: '아니오' }).click();
    await page.locator('#mediaPickModal.is-open').waitFor({ state: 'hidden' });
    assert.equal(await page.locator('#mediaPlaylistList .media-playlist__item').count(), 0);
    await page.getByRole('button', { name: '영상 담기' }).click();
    await page.locator('#mediaPickGrid input.media-pick-check').first().waitFor();
    assert.equal(await page.locator('#mediaPickCount').textContent(), '0개 선택');
    await page.locator('#mediaPickModal .site-modal-close').click();
    await page.locator('#mediaPickModal.is-open').waitFor({ state: 'hidden' });
    assert.equal(await page.locator('.site-feedback-dialog[open]').count(), 0);
    await page.getByRole('button', { name: '영상 담기' }).click();
    await page.locator('#mediaPickGrid input.media-pick-check').first().waitFor();
    await page.locator('#mediaPickGrid input.media-pick-check').first().check();
    await page.locator('#mediaPickModal').press('Escape');
    await page.getByRole('button', { name: '네' }).click();
    await page.waitForFunction(() => document.querySelectorAll('#mediaPlaylistList .media-playlist__item').length === 1);
    await page.locator('[data-playlist-remove]').click();
    await page.waitForFunction(() => document.querySelectorAll('#mediaPlaylistList .media-playlist__item').length === 0);
    await page.getByRole('button', { name: '영상 담기' }).click();
    await page.locator('#mediaPickGrid input.media-pick-check').first().waitFor();

    await page.locator('#mediaPickGrid input.media-pick-check').first().check();
    await page.locator('#mediaPickConfirm').click();
    await page.waitForFunction(() => document.querySelectorAll('#mediaPlaylistList .media-playlist__item').length === 1);
    assert.equal(await page.locator('#mediaPlaylistCount').textContent(), '1 / 1');
    assert.equal(await page.locator('.media-playlist__order').textContent(), '1');
    const playlistToggle = page.locator('[data-media-playlist-toggle]');
    await playlistToggle.click();
    assert.equal(await playlistToggle.getAttribute('aria-expanded'), 'false');
    assert.equal(await page.locator('#mediaPlaylistList').isVisible(), false);
    assert.equal(await page.locator('#mediaPlaylistCount').isVisible(), true);
    await playlistToggle.click();
    assert.equal(await playlistToggle.getAttribute('aria-expanded'), 'true');
    assert.equal(await page.locator('#mediaPlaylistList').isVisible(), true);

    await page.locator('[data-playlist-remove]').click();
    await page.waitForFunction(() => document.querySelectorAll('#mediaPlaylistList .media-playlist__item').length === 0);
    assert.equal(await page.locator('#mediaPlaylistEmpty').isVisible(), true);

    await page.evaluate(() => {
      const trigger = document.createElement('a');
      trigger.setAttribute('data-ytid', 'vid000');
      trigger.setAttribute('data-site-target', '#ytModal');
      document.body.append(trigger);
      trigger.click();
    });
    await page.locator('#ytModalMembers .unit-member-chip img').first().waitFor();
    assert.equal(await page.locator('#ytModalMembers .unit-member-chip img').count(), 2);
    assert.equal(await page.locator('#ytModalMembers img').first().getAttribute('src'), '/portrait-a.png');
    assert.equal(await page.locator('#ytModalUnit').textContent(), 'Acid Angel from Asia');
    assert.equal(await page.locator('#ytModalUnit').evaluate((node) => node.hidden), false);
    assert.deepEqual(await page.evaluate(() => window.MemberSelectionSummary.matchingUnits(['정혜린', '김유연', '김나경'])), []);
    assert.equal(await page.locator('#ytModalHeading .media-member-link').count(), 1);
    assert.equal(await page.locator('#ytModal').evaluate(modal => modal.classList.contains('is-shorts-tab-player')), false);
    assert.equal(await page.locator('#ytModalHeading .media-member-link').getAttribute('href'), '/about/members/5');
    assert.equal(await page.locator('#ytModalDesc .media-member-link').count(), 1);
    assert.equal(await page.locator('#ytModal a[href^="/about/albums/"]').count(), 0);
    const smallCastWidth = (await page.locator('#ytModalMembers .unit-member-chip').first().boundingBox()).width;
    assert.ok((await page.locator('#ytModalUnit').boundingBox()).y >=
      (await page.locator('#ytModalMembers').boundingBox()).y + (await page.locator('#ytModalMembers').boundingBox()).height);

    assert.equal(await page.locator('#ytModalMembers .unit-member-chip').count(), 4);
    assert.equal(await page.locator('#ytModalUnit .ar-unit-badge').count(), 1);
    assert.deepEqual(memberLookups, []);

    await page.locator('#ytModalDelete button').click();
    const dialog = page.getByRole('alertdialog');
    await dialog.waitFor();
    assert.equal(await dialog.evaluate((node) => node.classList.contains('is-compact')), true);
    assert.equal(await dialog.locator('p').textContent(), '삭제 하시겠습니까?');
    assert.equal(await dialog.getByRole('button', { name: '삭제', exact: true }).count(), 1);
    await dialog.getByRole('button', { name: '취소', exact: true }).click();
    await dialog.waitFor({ state: 'hidden' });
    await page.locator('#ytModal').waitFor({ state: 'hidden' });

    await page.evaluate((id) => {
      const trigger = document.createElement('a');
      trigger.setAttribute('data-ytid', id);
      trigger.setAttribute('data-site-target', '#ytModal');
      document.body.append(trigger);
      trigger.click();
    }, videos[3].youtubeId);
    const lineup = page.locator('#ytModalMembers .unit-member-chip');
    await lineup.first().waitFor();
    assert.deepEqual(await lineup.allTextContents(), roster);
    await page.locator('#ytModalUnit').waitFor({ state: 'hidden' });
    assert.equal(await page.locator('#ytModalUnit .ar-unit-badge').count(), 0);
    assert.ok((await lineup.first().boundingBox()).width < smallCastWidth, 'larger casts should use smaller chips');
    assert.deepEqual(memberLookups, []);

    await page.goto('https://media.test/media/official?tab=signal&era=allHaus');
    const playlist = page.locator('#mediaPlaylistList .media-playlist__item');
    assert.deepEqual(await playlist.evaluateAll((rows) => rows.map((row) => row.dataset.ytid)), ['vid001', 'vid002', 'vid000']);
    await page.locator('#mediaFilterForm .ar-sort-trigger').click();
    await page.getByRole('option', { name: '오래된순' }).click();
    await page.waitForURL((url) => url.searchParams.get('sort') === 'oldest');
    const scope = new URL(page.url()).searchParams;
    assert.equal(scope.get('tab'), 'signal');
    assert.equal(scope.get('era'), 'allHaus');
    assert.deepEqual(await playlist.evaluateAll((rows) => rows.map((row) => row.dataset.ytid)), ['vid001', 'vid002', 'vid000']);
    assert.equal(await page.evaluate(() => JSON.parse(localStorage.getItem('triples-media-playlist')).length), 3);
    const previousUrl = page.url();
    const y = await page.evaluate(() => {
      window.SiteFeedback.confirm = async () => true;
      document.body.style.minHeight = '2200px';
      window.scrollTo(0, 500);
      return window.scrollY;
    });
    for (const id of ['mediaAddForm', 'mediaEditForm']) {
      const refreshed = page.waitForResponse((response) => {
        if (response.request().method() !== 'GET') return false;
        const url = new URL(response.url());
        url.searchParams.delete('partial');
        return url.href === previousUrl;
      });
      await page.evaluate((formId) => {
        const form = document.getElementById(formId);
        form.closest('.ar-dialog').hidden = false;
        form.requestSubmit();
      }, id);
      await refreshed;
      await page.waitForFunction((formId) => !document.querySelector('#' + formId + ' button[type=submit]').disabled, id);
      assert.equal(page.url(), previousUrl);
      assert.equal(await page.evaluate(() => window.scrollY), y, id);
      if (id === 'mediaAddForm') {
        assert.ok(await page.locator('#mediaAddModal').isVisible());
        await page.locator('#mediaAddModal [data-ar-close]').click();
      }
    }

    async function pickSort(value) {
        await page.evaluate((next) => {
            const select = document.getElementById('mediaPickSort');
            select.value = next;
            select.dispatchEvent(new Event('change', { bubbles: true }));
        }, value);
    }
    await pickSort('views');
    assert.equal(await page.locator('#mediaPickGrid input.media-pick-check').first().inputValue(), 'vid012');
    await pickSort('viewsAsc');
    assert.equal(await page.locator('#mediaPickGrid input.media-pick-check').first().inputValue(), 'vid000');

    const kept = page.url();
    await page.evaluate(() => {
      window.SiteFeedback.confirm = async () => true;
      const trigger = document.createElement('a');
      trigger.setAttribute('data-ytid', 'vid000');
      trigger.setAttribute('data-site-target', '#ytModal');
      document.body.append(trigger);
      trigger.click();
    });
    const deleted = page.waitForResponse((response) => {
      if (response.request().method() !== 'GET') return false;
      return new URL(response.url()).searchParams.get('partial') === '1';
    });
    await page.locator('#ytModalDelete button').click();
    await deleted;
    await page.waitForFunction(() => {
      const button = document.querySelector('#ytModalDelete button');
      return button && !button.disabled && !document.querySelector('.media-shell')?.hasAttribute('aria-busy');
    });
    assert.equal(page.url(), kept);
    assert.equal(deletes.at(-1).requested, 'XMLHttpRequest');
    assert.match(decodeURIComponent(deletes.at(-1).body), /tab=signal/);
    assert.match(decodeURIComponent(deletes.at(-1).body), /sort=oldest/);

    const openedAt = await page.evaluate(() => {
      document.querySelectorAll('.site-modal.is-open').forEach((modal) => modal.classList.remove('is-open', 'show'));
      document.body.classList.remove('site-modal-open');
      document.body.style.overflow = '';
      document.body.style.minHeight = '2400px';
      window.scrollTo(0, 800);
      return window.scrollY;
    });
    assert.equal(openedAt, 800);
    await page.evaluate(() => document.getElementById('mediaAddOpen').click());
    const moved = await page.evaluate(() => {
      document.body.style.overflow = '';
      window.scrollTo(0, 40);
      return window.scrollY;
    });
    assert.equal(moved, 40);
    const restored = page.waitForResponse((response) => {
      if (response.request().method() !== 'GET') return false;
      const url = new URL(response.url());
      url.searchParams.delete('partial');
      return url.href === previousUrl;
    });
    await page.evaluate(() => document.getElementById('mediaAddForm').requestSubmit());
    await restored;
    await page.waitForFunction(() => !document.querySelector('#mediaAddForm button[type=submit]').disabled);
    assert.equal(await page.evaluate(() => window.scrollY), 800);
    await page.locator('#mediaAddModal [data-ar-close]').click();

    await page.setViewportSize({ width: 390, height: 844 });
    await page.locator('#mediaFilterForm .ar-sort-trigger').click();
    await page.getByRole('option', { name: '조회 적은 순' }).waitFor();
    await page.locator('.ar-sort-menu:visible').screenshot({ path: path.join(artifactDir, 'media-sort-mobile.png') });
    await page.keyboard.press('Escape');
    await page.locator('.media-card').first().screenshot({ path: path.join(artifactDir, 'media-member-link-mobile.png') });
    assert.equal(await page.locator('.media-member-link').first().evaluate((node) => getComputedStyle(node).textDecorationLine), 'none');
    await Promise.all([
      page.waitForURL(/\/about\/members\/11/),
      page.locator('.media-card__title .media-member-link').click()
    ]);

    const scheduleSource = fs.readFileSync(path.resolve(__dirname, '../../src/main/resources/templates/schedule.mustache'), 'utf8');
    const albumSource = fs.readFileSync(path.resolve(__dirname, '../../src/main/resources/templates/triples/album_detail.mustache'), 'utf8');
    assert.match(scheduleSource, /-> 미디어 확인하기/);
    assert.match(scheduleSource, /\/media\/official\?from=' \+ day \+ '&to=' \+ day/);
    assert.match(albumSource, /\/media\/official\?tab=mv&amp;video=\{\{musicVideoYoutubeId\}\}/);
    assert.match(albumSource, /\/media\/official\?tab=mv&amp;video=\{\{youtubeVideoId\}\}/);

    const subtabPage = await browser.newPage({ viewport: { width: 390, height: 844 } });
    const subtabFixture = `<!doctype html><html lang="ko"><head><meta charset="utf-8">
<style>
${read('css/site-ui.css')}
${read('css/site-header.css')}
${read('css/archive-page.css')}
${read('css/objekt-filter.css')}
${read('css/search-control.css')}
${read('css/media-page.css')}
</style></head>
<body class="site-page media-page">
<header style="height:80px"></header>
<main class="media-shell">
  <section class="media-filters" aria-label="미디어 분류">
    <div class="media-tab-bar">
    <nav class="site-section-tabs media-tabs" aria-label="미디어 카테고리">
      <a class="site-section-tab" href="/media/official?tab=all">전체</a>
      <a class="site-section-tab" href="/media/official?tab=mv">MV</a>
      <a class="site-section-tab" href="/media/official?tab=signal">SIGNAL</a>
      <a class="site-section-tab" href="/media/official?tab=behind">비하인드</a>
      <a class="site-section-tab" href="/media/official?tab=secret">시크릿베이스</a>
      <a class="site-section-tab" href="/media/official?tab=shorts">Shorts &amp; 릴스</a>
      <a class="site-section-tab is-active" href="/media/official?tab=music" aria-current="page" aria-controls="mediaSubtabMenu" aria-expanded="false" data-media-subtab-trigger>음방</a>
      <a class="site-section-tab" href="/media/official?tab=fancam">직캠</a>
      <a class="site-section-tab" href="/media/official?tab=contents">기타 콘텐츠</a>
      <a class="site-section-tab" href="/media/official?tab=external">외부 콘텐츠</a>
    </nav>
      <div class="header-dropdown media-subtabs" id="mediaSubtabMenu" role="group" aria-label="음방 방송" hidden>
        <a class="site-section-tab" href="/media/official?tab=music">전체</a>
        <a class="site-section-tab" href="/media/official?tab=music&amp;sub=theshow">더쇼</a>
        <a class="site-section-tab" href="/media/official?tab=music&amp;sub=showchamp">쇼챔</a>
        <a class="site-section-tab" href="/media/official?tab=music&amp;sub=mcountdown">엠카</a>
        <a class="site-section-tab" href="/media/official?tab=music&amp;sub=musicbank">뮤뱅</a>
        <a class="site-section-tab" href="/media/official?tab=music&amp;sub=musiccore">음중</a>
        <a class="site-section-tab is-active" href="/media/official?tab=music&amp;sub=inkigayo" aria-current="page">인가</a>
        <a class="site-section-tab" href="/media/official?tab=music&amp;sub=other">기타</a>
        <a class="site-section-tab" href="/media/official?tab=music&amp;sub=special">스페셜</a>
        <a class="site-section-tab" href="/media/official?tab=music&amp;sub=year">연말</a>
      </div>
    </div>
    <section class="ar-panel ar-toolbar media-toolbar">
      <form class="ar-filters" id="mediaFilterForm" method="get" action="/media/official">
        <div class="ar-filter-tools objekt-filter-bar">
          <div class="objekt-filter ar-sort">
            <span class="objekt-filter-label">정렬</span>
            <span class="ar-sort-control objekt-filter-control objekt-filter-select-wrap">
              <select id="mediaSort" name="sort"><option value="latest">최신순</option></select>
            </span>
          </div>
          <div class="objekt-filter ar-date-filter">
            <span class="objekt-filter-label">날짜</span>
            <button type="button" class="ar-date-toggle objekt-filter-control">전체</button>
          </div>
          <div class="objekt-filter ar-member-filter">
            <span class="objekt-filter-label">멤버</span>
            <button type="button" class="ar-member-toggle objekt-filter-control">멤버 선택</button>
          </div>
          <div class="ar-search-row media-filter-search">
            <details class="media-search-disclosure">
              <summary class="site-btn">영상 검색</summary>
              <div class="search-control"><input class="search-control__input" type="search" name="q" aria-label="영상 제목 검색"></div>
            </details>
          </div>
        </div>
      </form>
    </section>
  </section>
  <section class="media-shorts is-preview">
    <div class="media-shorts__head"><h2>Shorts &amp; 릴스</h2></div>
    <div class="media-shorts__grid"></div>
    <div class="media-shorts__more"><a href="/media/official?tab=shorts">전체 보기</a></div>
  </section>
</main>
<script>${read('js/media-page.js')}</script>
</body></html>`;
    await subtabPage.route('https://media-subtabs.test/**', (route) => route.fulfill({ contentType: 'text/html', body: subtabFixture }));
    await subtabPage.goto('https://media-subtabs.test/media/official?tab=music&sub=inkigayo');
    const parentTab = subtabPage.getByRole('link', { name: '음방', exact: true });
    const subMenu = subtabPage.locator('#mediaSubtabMenu');
    assert.equal(await subMenu.isVisible(), false, 'the initial page should keep subtabs collapsed');
    await parentTab.hover();
    assert.equal(await subMenu.isVisible(), false, 'hover should keep the subtab menu closed');
    await parentTab.click();
    await subMenu.waitFor();
    assert.equal(await parentTab.getAttribute('aria-expanded'), 'true');
    const toolbar = subtabPage.locator('.media-filters .media-toolbar');
    const verifyToolbarLayout = async () => {
      // Read the layout in one frame while the expanding subtabs move the toolbar.
      const { menuBox, toolbarBox, gridBox, filterBoxes, searchBox } = await toolbar.evaluate(element => {
        const box = node => node.getBoundingClientRect().toJSON();
        const grid = element.querySelector('.objekt-filter-bar');
        const summary = grid.querySelector('summary');
        return {
          menuBox: box(document.getElementById('mediaSubtabMenu')),
          toolbarBox: box(element),
          gridBox: box(grid),
          filterBoxes: Array.from(grid.querySelectorAll(':scope > .objekt-filter'), box),
          searchBox: box(summary?.getClientRects().length ? summary : grid.querySelector('input[type="search"]'))
        };
      });
      const [sortBox, dateBox, memberBox] = filterBoxes;
      assert.ok(menuBox.bottom <= toolbarBox.top, 'subtabs must leave room for the toolbar');
      assert.ok(Math.abs(sortBox.x - gridBox.x) <= 1 && Math.abs(memberBox.x + memberBox.width - gridBox.x - gridBox.width) <= 1);
      assert.ok(Math.abs(sortBox.width - dateBox.width) <= 1 && Math.abs(dateBox.width - memberBox.width) <= 1);
      assert.equal(sortBox.y, dateBox.y);
      assert.equal(dateBox.y, memberBox.y);
      assert.ok(searchBox.y >= memberBox.bottom - 1);
    };
    await verifyToolbarLayout();

    const mobileLayout = await subtabPage.evaluate(() => {
      const nav = document.querySelector('nav.media-tabs');
      const subs = document.querySelector('.media-subtabs');
      const parents = [...nav.querySelectorAll(':scope > a.site-section-tab')];
      const children = [...subs.querySelectorAll('.site-section-tab')];
      const parentTop = parents[0].getBoundingClientRect().top;
      const subTop = children[0].getBoundingClientRect().top;
      const activeParent = nav.querySelector(':scope > [aria-current="page"]').getBoundingClientRect();
      const parentRow = nav.getBoundingClientRect();
      const subStyle = getComputedStyle(subs);
      const subLink = getComputedStyle(children[6]);
      const parentLink = getComputedStyle(parents[6]);
      return {
        subsAfterNav: subs.previousElementSibling === nav,
        parentsOneRow: parents.every((tab) => Math.abs(tab.getBoundingClientRect().top - parentTop) < 2),
        subsOneRow: children.every((tab) => Math.abs(tab.getBoundingClientRect().top - subTop) < 2),
        subsBelow: subTop >= nav.getBoundingClientRect().bottom - 2,
        parentScrolls: nav.scrollWidth > nav.clientWidth + 8,
        activeParentVisible: activeParent.left >= parentRow.left - 1 && activeParent.right <= parentRow.right + 1,
        subScrolls: subs.scrollWidth > subs.clientWidth + 8,
        groupBorder: subStyle.borderLeftWidth,
        subFont: subLink.fontSize,
        parentFont: parentLink.fontSize,
        subColor: subLink.color,
        subBorder: subLink.borderBottomColor,
        subPad: subLink.paddingInlineStart
      };
    });
    assert.equal(mobileLayout.subsAfterNav, true);
    assert.equal(mobileLayout.parentsOneRow, true);
    assert.equal(mobileLayout.subsOneRow, true);
    assert.equal(mobileLayout.subsBelow, true);
    assert.equal(mobileLayout.parentScrolls, true);
    assert.equal(mobileLayout.activeParentVisible, true);
    assert.equal(mobileLayout.subScrolls, true);
    assert.equal(mobileLayout.groupBorder, '1px');
    assert.ok(parseFloat(mobileLayout.subFont) < parseFloat(mobileLayout.parentFont));
    assert.equal(mobileLayout.subColor, 'rgb(0, 245, 212)');
    assert.equal(mobileLayout.subBorder, 'rgb(0, 245, 212)');
    assert.equal(mobileLayout.subPad, '8.8px');
    assert.equal(await subtabPage.locator('.media-shorts__head .media-shorts__more a').getAttribute('href'),
      '/media/official?tab=shorts');
    await subtabPage.locator('.media-filters').screenshot({ path: path.join(artifactDir, 'media-subtabs-mobile.png') });

    await parentTab.press('ArrowDown');
    assert.equal(await subMenu.locator(':focus').textContent(), '인가');
    await subtabPage.keyboard.press('Escape');
    await subMenu.waitFor({ state: 'hidden' });
    assert.equal(await parentTab.evaluate(node => document.activeElement === node), true);
    await subtabPage.setViewportSize({ width: 1280, height: 800 });
    await subtabPage.locator('.media-shorts__grid + .media-shorts__more').waitFor();
    await parentTab.click();
    await verifyToolbarLayout();
    const desktopLayout = await subtabPage.evaluate(() => {
      const nav = document.querySelector('nav.media-tabs');
      const subs = document.querySelector('.media-subtabs');
      const link = subs.querySelector('[aria-current="page"]');
      const navBox = nav.getBoundingClientRect();
      const subBox = subs.getBoundingClientRect();
      const style = getComputedStyle(link);
      return {
        belowTabs: subBox.top >= navBox.bottom,
        anchored: Math.abs(subBox.left - nav.querySelector('[aria-controls]').getBoundingClientRect().left) < 2,
        height: subBox.height,
        dividerWidth: getComputedStyle(subs.firstElementChild, '::after').width,
        lastDivider: getComputedStyle(subs.lastElementChild, '::after').content,
        font: style.fontSize,
        pad: style.paddingInlineStart,
        border: style.borderBottomColor,
        groupBorder: getComputedStyle(subs).borderLeftWidth
      };
    });
    assert.equal(desktopLayout.belowTabs, true);
    assert.equal(desktopLayout.anchored, true);
    assert.ok(desktopLayout.height < 44, 'the desktop subtab row should remain compact');
    assert.equal(desktopLayout.dividerWidth, '1px');
    assert.equal(desktopLayout.lastDivider, 'none');
    assert.equal(desktopLayout.font, mobileLayout.subFont);
    assert.equal(desktopLayout.pad, mobileLayout.subPad);
    assert.equal(desktopLayout.border, mobileLayout.subBorder);
    assert.equal(desktopLayout.groupBorder, mobileLayout.groupBorder);
    await subtabPage.locator('.media-filters').screenshot({ path: path.join(artifactDir, 'media-subtabs-desktop.png') });

    const multiRequest = subtabPage.waitForRequest((request) => {
      const params = new URL(request.url()).searchParams;
      return params.getAll('sub').includes('inkigayo') && params.getAll('sub').includes('showchamp');
    });
    await subtabPage.getByRole('link', { name: '쇼챔', exact: true }).click();
    await multiRequest;
    await subtabPage.waitForFunction(() => !document.querySelector('main.media-shell')?.hasAttribute('aria-busy'));
    await subtabPage.evaluate(() => {
      const current = new URL('/media/official?tab=music', location.href);
      ['theshow', 'showchamp', 'mcountdown', 'musicbank', 'musiccore', 'inkigayo', 'other', 'special'].forEach((key) => {
        current.searchParams.append('sub', key);
      });
      history.replaceState({}, '', current.pathname + current.search);
    });
    const everyRequest = subtabPage.waitForRequest((request) => {
      const params = new URL(request.url()).searchParams;
      return params.get('tab') === 'music' && params.getAll('sub').length === 0;
    });
    await subtabPage.getByRole('link', { name: '연말', exact: true }).click();
    await everyRequest;
    await subtabPage.waitForFunction(() => !document.querySelector('main.media-shell')?.hasAttribute('aria-busy'));

    await toolbar.getByRole('searchbox').click();
    await subtabPage.locator('.ar-sort-trigger').click();
    assert.equal(await subMenu.isVisible(), true, 'the filter toolbar should keep subtabs open');
    await subtabPage.locator('header').click();
    assert.equal(await subMenu.isVisible(), true, 'clicks outside a tab keep the subtab menu open');
    await subtabPage.getByRole('link', { name: 'SIGNAL', exact: true }).hover();
    await subMenu.waitFor({ state: 'hidden' });
    await subtabPage.evaluate(() => {
      document.querySelector('main.media-shell').setAttribute('data-media-initial', '');
      const node = document.createElement('script');
      node.id = 'mediaNavChoices';
      node.type = 'application/json';
      node.textContent = JSON.stringify({
        mv: [{ key: 'teaser', label: '티저', color: '#3C68FE' }],
        behind: [{ key: 'practice', label: '연습', color: '#FF4623' }]
      });
      document.body.append(node);
      const mv = document.querySelector('a[href="/media/official?tab=mv"]');
      mv.setAttribute('data-media-subtab-trigger', '');
      mv.dataset.mediaSubParam = 'sub';
      const behind = document.querySelector('a[href="/media/official?tab=behind"]');
      behind.setAttribute('data-media-subtab-trigger', '');
      behind.dataset.mediaSubParam = 'sub';
    });
    await subtabPage.getByRole('link', { name: 'MV', exact: true }).hover();
    await subtabPage.locator('#mediaSubtabMenu').waitFor();
    assert.equal(await subtabPage.locator('#mediaSubtabMenu a').nth(1).textContent(), '티저');
    await subtabPage.mouse.move(0, 0);
    await subtabPage.waitForTimeout(250);
    assert.equal(await subtabPage.locator('#mediaSubtabMenu').isVisible(), true);
    await subtabPage.getByRole('link', { name: '비하인드', exact: true }).hover();
    assert.equal(await subtabPage.locator('#mediaSubtabMenu a').nth(1).textContent(), '티저');
    assert.equal(await subtabPage.locator('#mediaSubtabMenu').getAttribute('aria-label'), 'MV');
    await subtabPage.evaluate(() => {
      window.__mediaFetch = window.fetch;
      window.fetch = () => new Promise(() => {});
    });
    await subtabPage.getByRole('link', { name: '비하인드', exact: true }).click({ noWaitAfter: true });
    await subtabPage.locator('#mediaSubtabMenu').getByRole('link', { name: '연습', exact: true }).waitFor();
    assert.equal(await subtabPage.locator('#mediaSubtabMenu').getAttribute('aria-label'), '비하인드');
    await subtabPage.evaluate(() => { window.fetch = window.__mediaFetch; });
    await subtabPage.getByRole('link', { name: 'SIGNAL', exact: true }).hover();
    await subtabPage.locator('#mediaSubtabMenu').waitFor({ state: 'hidden' });
    await subtabPage.getByRole('link', { name: 'MV', exact: true }).hover();
    await subtabPage.locator('#mediaSubtabMenu').getByRole('link', { name: '티저', exact: true }).waitFor();
    await subtabPage.getByRole('link', { name: 'MV', exact: true }).hover();
    await subtabPage.locator('#mediaSubtabMenu').evaluate((node) => { node.dataset.keep = '1'; });
    await subtabPage.unroute('https://media-subtabs.test/**');
    await subtabPage.route('https://media-subtabs.test/**', (route) => {
      const url = new URL(route.request().url());
      const params = url.searchParams;
      if (params.get('tab') !== 'mv') return route.fulfill({ contentType: 'text/html', body: subtabFixture });
      const sub = params.get('sub');
      const hidden = '<input type="hidden" name="tab" value="mv">' +
        (sub ? `<input type="hidden" name="sub" value="${sub}">` : '');
      let body = subtabFixture.replace(
        '<form class="ar-filters" id="mediaFilterForm" method="get" action="/media/official">',
        '<form class="ar-filters" id="mediaFilterForm" method="get" action="/media/official">' + hidden
      );
      body = body.replace(/id="mediaSubtabMenu"[^>]*>[\s\S]*?<\/div>/,
        `id="mediaSubtabMenu" role="group" aria-label="MV">
          <a class="site-section-tab" href="/media/official?tab=mv">전체</a>
          <a class="site-section-tab" href="/media/official?tab=mv&amp;sub=teaser" data-media-color="#3C68FE" style="--media-nav-color: #3C68FE">티저</a>
        </div>`);
      if (sub === 'teaser') body = body.replace('</main>', '<section class="media-archive"><p id="subtab-result">티저</p></section></main>');
      return route.fulfill({ contentType: 'text/html', body });
    });
    const subtabRequest = subtabPage.waitForRequest((request) => {
      const params = new URL(request.url()).searchParams;
      return params.get('partial') === '1' && params.get('tab') === 'mv' && params.get('sub') === 'teaser';
    });
    await subtabPage.locator('#mediaSubtabMenu').getByRole('link', { name: '티저', exact: true }).click();
    await subtabRequest;
    await subtabPage.waitForFunction(() => !document.querySelector('main.media-shell')?.hasAttribute('aria-busy'));
    assert.equal(await subtabPage.locator('#subtab-result').textContent(), '티저');
    assert.equal(await subtabPage.locator('#mediaSubtabMenu').isVisible(), true);
    assert.equal(await subtabPage.locator('#mediaSubtabMenu').getAttribute('data-keep'), '1');
    assert.equal(await subtabPage.locator('main.media-shell').getAttribute('data-media-initial'), '');
    assert.equal(await subtabPage.locator('#mediaSubtabMenu a[aria-current="page"]').textContent(), '티저');
    const filteredSub = subtabPage.waitForRequest((request) => {
      const params = new URL(request.url()).searchParams;
      return params.get('partial') === '1' && params.get('tab') === 'mv' && params.get('sub') === 'teaser' && params.get('q') === '유지';
    });
    await toolbar.getByRole('searchbox').fill('유지');
    await filteredSub;
    await subtabPage.waitForFunction(() => !document.querySelector('main.media-shell')?.hasAttribute('aria-busy'));
    assert.equal(await subtabPage.locator('#mediaSubtabMenu a[aria-current="page"]').textContent(), '티저');
    const cancelSub = subtabPage.waitForRequest((request) => {
      const params = new URL(request.url()).searchParams;
      return params.get('partial') === '1' && params.get('tab') === 'mv' && !params.has('sub');
    });
    await subtabPage.locator('#mediaSubtabMenu').getByRole('link', { name: '티저', exact: true }).click();
    await cancelSub;
    await subtabPage.waitForFunction(() => !document.querySelector('main.media-shell')?.hasAttribute('aria-busy'));
    assert.equal(await subtabPage.locator('#mediaSubtabMenu a[aria-current="page"]').textContent(), '전체');

    await toolbar.getByRole('searchbox').click();
    assert.equal(await subMenu.isVisible(), true, 'search should keep the open subtab menu');
    const searchBox = toolbar.getByRole('searchbox');
    await searchBox.fill('응원');
    const keptFilter = subtabPage.waitForRequest((request) => {
      const params = new URL(request.url()).searchParams;
      return params.get('partial') === '1' && params.get('tab') === 'fancam' && params.get('q') === '응원' && params.get('sort') === 'latest';
    });
    await subtabPage.getByRole('link', { name: '직캠', exact: true }).click();
    await keptFilter;
    await subtabPage.waitForFunction(() => !document.querySelector('main.media-shell')?.hasAttribute('aria-busy'));
    assert.equal(await searchBox.inputValue(), '응원');
    assert.equal(await subtabPage.locator('#mediaSort').inputValue(), 'latest');
    await toolbar.getByRole('searchbox').waitFor();
    const linkPreview = await browser.newPage({ viewport: { width: 390, height: 844 } });
    await linkPreview.setContent(`<!doctype html><html lang="ko"><head><meta charset="utf-8">
<style>
${read('css/schedule-categories.css')}
${read('css/album-detail.css')}
body { margin: 0; background: #0d0e12; color: #e3e2e8; }
</style></head>
<body>
<div id="dayScheduleModal">
  <div class="day-schedule-detail" style="--schedule-color:#00f5d4">
    <span class="schedule-category-label">팬사인회</span>
    <h3 class="day-detail-title">사운드웨이브</h3>
    <p class="day-detail-desc">오후 다섯 시, 신촌.</p>
    <a class="day-detail-media" href="/media/official?from=2026-12-08&amp;to=2026-12-08">-&gt; 미디어 확인하기</a>
  </div>
</div>
<div class="album-mv" style="width:240px;padding:16px">
  <div class="site-ratio-16x9" style="background:#111;border-radius:12px"></div>
  <a class="album-mv-media" href="/media/official?tab=mv&amp;video=abcdefghijk">미디어에서 보기</a>
  <div style="margin-top:12px"><a class="album-track-link album-track-link-yt" href="/media/official?tab=mv&amp;video=abcdefghijk">미디어</a></div>
</div>
</body></html>`, { waitUntil: 'load' });
    const mediaLink = linkPreview.locator('.day-detail-media');
    const desc = linkPreview.locator('.day-detail-desc');
    const descBox = await desc.boundingBox();
    const linkBox = await mediaLink.boundingBox();
    assert.ok(linkBox.y >= descBox.y + descBox.height - 1);
    assert.equal(await mediaLink.getAttribute('href'), '/media/official?from=2026-12-08&to=2026-12-08');
    assert.equal(await mediaLink.evaluate((node) => getComputedStyle(node).textDecorationLine), 'none');
    await linkPreview.locator('#dayScheduleModal').screenshot({ path: path.join(artifactDir, 'schedule-media-link-mobile.png') });
    await linkPreview.locator('.album-mv').screenshot({ path: path.join(artifactDir, 'album-media-link-mobile.png') });
    await linkPreview.close();
    await subtabPage.close();
  } finally {
    await browser.close();
  }
})().catch((error) => {
  console.error(error);
  process.exitCode = 1;
});

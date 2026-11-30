const fs = require('node:fs');
const path = require('node:path');
const assert = require('node:assert/strict');
const {chromium, devices} = require('playwright');

const root = path.resolve(__dirname, '../..');
const staticRoot = path.join(root, 'src/main/resources/static');
const tinyMp4 = fs.readFileSync(path.join(__dirname, 'fixtures/tiny-motion.mp4'));

const mediaTemplate = fs.readFileSync(path.join(root, "src/main/resources/templates/cosmo/partials/objekt-media.mustache"), "utf8");
const still = Buffer.from("R0lGODlhAQABAIAAAAAAAP///ywAAAAAAQABAAACAUwAOw==", "base64");

const html = `<!doctype html>
<html>
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width, initial-scale=1">
<link rel="stylesheet" href="/css/site.css">
<link rel="stylesheet" href="/css/site-mobile.css">
<link rel="stylesheet" href="/css/objekt-page.css">
<link rel="stylesheet" href="/css/objekt-grid-cols.css">
<link rel="stylesheet" href="/css/objekt-media.css">
<link rel="stylesheet" href="/css/objekt-modal.css">
<style>
body{margin:0;background:#0d0e12;color:#e3e2e8}
.hidden{display:none}
</style>
</head>
<body class="site-page min-h-screen flex flex-col">
<header class="site-header sticky top-0 z-50" id="top-header" style="height:64px;background:#16181f">헤더</header>
<main class="main-content">
<section class="card-box relative z-30" style="backdrop-filter:blur(12px);padding:1rem">
<form id="objekt-search-form" action="/cosmo/objekts" method="get">
<input type="hidden" name="page" value="0">
<input type="hidden" name="group" id="objekt-member-group" value="all">
<div id="member-dropdown">
  <button type="button" id="objekt-member-toggle">멤버 <span id="member-label">전체</span></button>
  <div id="objekt-member-picker"></div>
  <p id="objekt-other-notice" hidden>기타</p>
</div>
<div class="objekt-filter-bar">
  <div class="objekt-filter" id="season-dropdown">
    <span id="season-label">전체</span>
    <div id="season-menu" class="objekt-dropdown-menu hidden" hidden></div>
  </div>
  <div class="objekt-filter" id="class-dropdown">
    <span id="class-label">전체</span>
    <div id="class-menu" class="objekt-dropdown-menu hidden" hidden></div>
  </div>
  <div class="objekt-filter" id="kind-dropdown">
    <input class="objekt-kind-select" name="kind" value="전체">
    <button type="button" id="objekt-kind-toggle"></button>
    <div id="kind-menu" class="objekt-dropdown-menu hidden" hidden>
      <button type="button" class="objekt-kind-option" data-value="all">전체</button>
    </div>
  </div>
  <div class="objekt-filter relative" id="sort-dropdown">
    <button type="button" id="objekt-sort-toggle" class="objekt-filter-control"><span id="sort-label">최신순</span></button>
    <label id="sort-native-control"><select name="sort" class="objekt-sort-select"><option value="latest">최신순</option></select></label>
    <div id="sort-menu" class="objekt-dropdown-menu hidden"></div>
  </div>
  <div class="objekt-search-row">
    <div class="objekt-search site-search">
      <span class="objekt-search-glyph" aria-hidden="true"><svg viewBox="0 0 24 24" aria-hidden="true"><circle cx="10.5" cy="10.5" r="6.5"/><path d="m16 16 5 5"/></svg></span>
      <label><input type="search" name="search" class="objekt-search-input site-search__input"></label>
    </div>
    <button type="button" id="objekt-reset" class="objekt-reset-button">초기화</button>
  </div>
</div>
</form>
</section>
<div class="objekt-result-bar">
  <p id="objekt-result-summary" data-result-count="2" data-all-count="2" data-loaded="2">검색 결과 <strong>2</strong>개</p>
  <div class="objekt-cols-control" id="objekt-cols-dropdown" data-objekt-cols-filter>
    <button type="button" class="objekt-cols-toggle" data-objekt-cols-toggle aria-label="열 수">열</button>
  </div>
</div>
<div id="objekt-empty" class="hidden"></div>
<div id="objekt-card-grid" class="objekt-card-grid" data-objekt-grid data-cols="2">
  <article class="objekt-card objekt-item" data-objekt-key="special-card" data-member="S1 x S20">
    <button type="button" class="objekt-open-detail" aria-label="일반 상세 보기">
      <img class="objekt-image" alt="" src="data:image/gif;base64,R0lGODlhAQABAIAAAAAAAP///ywAAAAAAQABAAACAUwAOw==">
    </button>
    <span class="objekt-card-title" title="Cream02 HaYeon 367Z">일반 카드</span>
    <span class="objekt-member-chip"><span class="objekt-member-name">윤서연 × 박시온</span></span>
    <button type="button" id="card-favorite" aria-pressed="false" onclick="this.setAttribute('aria-pressed', 'true')">찜</button>
  </article>
  <article class="objekt-card objekt-item" data-objekt-key="cream02-kaede-504z">
    <button type="button" class="objekt-open-detail" aria-label="Motion 상세 보기">
      <img class="objekt-image" alt="" src="data:image/gif;base64,R0lGODlhAQABAIAAAAAAAP///ywAAAAAAQABAAACAUwAOw==">
    </button>
    <span class="objekt-card-title">Kaede 504Z</span>
  </article>
</div>
<div id="objekt-scroll-sentinel" data-has-more="false" data-next-page="1">
  <p id="objekt-scroll-status"></p>
  <div id="objekt-scroll-spinner" class="hidden"></div>
</div>
</main>
<div id="objektDetailModal" class="objekt-detail-modal" hidden aria-hidden="true">
  <div class="objekt-detail-panel" role="dialog" aria-modal="true" aria-labelledby="objektDetailTitle" tabindex="-1">
    <button type="button" class="objekt-detail-close" id="objektDetailClose" aria-label="닫기">&times;</button>
    <figure class="objekt-detail-media">
      ${mediaTemplate}
    </figure>
    <div class="objekt-detail-body">
      <h2 class="objekt-detail-title" id="objektDetailTitle">—</h2>
      <dl class="objekt-detail-meta">
        <div><dt>멤버</dt><dd><span class="objekt-detail-member" id="objektDetailMember">—</span></dd></div>
        <div><dt>시즌</dt><dd id="objektDetailSeason">—</dd></div>
        <div><dt>클래스</dt><dd id="objektDetailClass">—</dd></div>
        <div><dt>번호</dt><dd id="objektDetailNo">—</dd></div>
        <div><dt>발행량</dt><dd id="objektIssuedCount">확인 중</dd></div>
      </dl>
      <p class="objekt-detail-desc is-empty" id="objektDetailDesc">불러오는 중…</p>
      <p id="objektFavoriteStatus" hidden></p>
      <div class="objekt-detail-actions">
        <button type="button" id="objektDetailFavorite">♡ 찜하기</button>
        <a id="objektDetailMemberLink" href="/cosmo/objekts">멤버</a>
        <a id="objektDetailTradeLink" href="/cosmo/trade/new">교환</a>
        <a id="objektDetailSellLink" href="/cosmo/sell/new">거래</a>
        <a id="objektDetailFullLink" href="/cosmo/objekts/x">전체</a>
      </div>
    </div>
  </div>
</div>
<script src="/js/about-modal.js"></script>
<script src="/js/objekt-grid-cols.js"></script>
<script src="/js/objekt-media.js"></script>
<script src="/js/objekt-page.js"></script>
</body>
</html>`;

const marketTemplate = fs.readFileSync(path.join(root, "src/main/resources/templates/article/article.mustache"), "utf8");
const marketDialog = marketTemplate.match(/<dialog id="marketObjektDialog"[\s\S]*?<\/dialog>/)[0]
  .replace("{{>cosmo/partials/objekt-media}}", mediaTemplate);
const marketHtml = `<!doctype html>
<meta name="viewport" content="width=device-width, initial-scale=1">
<link rel="stylesheet" href="/css/article-page.css">
<link rel="stylesheet" href="/css/objekt-media.css">
<button data-objekt-open="cream02-kaede-504z">오브젝트</button>
${marketDialog}
<script src="/js/objekt-media.js"></script>
<script src="/js/article-market-board.js"></script>`;

const details = {
  'special-card': {
    objektKey: 'special-card',
    collectionId: 'Cream02 HaYeon 367Z',
    member: 'S1 x S20',
    memberDisplay: '윤서연 × 박시온',
    season: 'Cream02',
    class: 'Special',
    collectionNo: '367Z',
    frontImage: 'https://example.com/front.webp',
    thumbnailImage: 'https://example.com/front.webp',
    backImage: '',
    hasBack: false,
    description: '일반',
    isFavorite: false,
    isAdmin: false
  },
  'cream02-kaede-504z': {
    objektKey: 'cream02-kaede-504z',
    collectionId: 'Cream02 Kaede 504Z',
    member: 'Kaede',
    season: 'Cream02',
    class: 'Motion',
    collectionNo: '504Z',
    slug: 'cream02-kaede-504z',
    artist: 'triples',
    frontImage: 'https://example.com/kaede.webp',
    thumbnailImage: 'https://example.com/kaede.webp',
    backImage: "https://example.com/kaede-back.webp",
    hasBack: true,
    frontMedia: 'https://cdn.apollo.cafe/mco/triples/cream02-kaede-504z.mp4',
    description: '모션',
    isFavorite: false,
    isAdmin: false
  }
};

(async () => {
  const browser = await chromium.launch({
    headless: true,
    executablePath: process.env.CHROMIUM_PATH || (fs.existsSync('/usr/bin/chromium') ? '/usr/bin/chromium' : undefined),
    args: ['--no-sandbox']
  });
  try {
    const page = await browser.newPage({
      ...devices['Pixel 7'],
      viewport: {width: 390, height: 844},
      deviceScaleFactor: 2,
      hasTouch: true,
      isMobile: true
    });
    let downloadError = 0;
    await page.route('**/*', async (route) => {
      const url = new URL(route.request().url());
      if (url.pathname === "/cosmo/trade") return route.fulfill({contentType: "text/html", body: marketHtml});
      if (url.pathname === '/' || url.pathname === '/cosmo/objekts') {
        return route.fulfill({contentType: 'text/html', body: html});
      }
      if (url.pathname.startsWith('/cosmo/objekts/') && (route.request().headers().accept || '').includes('application/json')) {
        const key = decodeURIComponent(url.pathname.split('/').pop());
        const body = details[key];
        if (!body) return route.fulfill({status: 404, body: '{}'});
        return route.fulfill({contentType: 'application/json', body: JSON.stringify(body)});
      }
      if (url.pathname.includes("/download/")) {
        if (downloadError) return route.fulfill({status: downloadError, body: ""});
        const [, key, side] = url.pathname.match(/\/cosmo\/objekts\/([^/]+)\/download\/(front|back)$/);
        const isVideo = key === "cream02-kaede-504z" && side === "front";
        const prefix = key === "special-card" ? "Cream02-HaYeon-367Z" : "Cream02-Kaede-504Z";
        return route.fulfill({
          headers: {"Content-Disposition": `attachment; filename="${prefix}-${side}.${isVideo ? "mp4" : "gif"}"`},
          contentType: isVideo ? "video/mp4" : "image/gif",
          body: isVideo ? tinyMp4 : still
        });
      }
      const file = path.resolve(staticRoot, '.' + url.pathname);
      if (file.startsWith(staticRoot + path.sep) && fs.existsSync(file) && fs.statSync(file).isFile()) {
        return route.fulfill({
          path: file,
          contentType: url.pathname.endsWith('.js') ? 'application/javascript' : url.pathname.endsWith('.css') ? 'text/css' : undefined
        });
      }
      if (url.pathname.endsWith('.webp')) {
        return route.fulfill({status: 200, body: still, contentType: "image/gif"});
      }
      if (url.pathname.endsWith('.mp4')) {
        return route.fulfill({status: 200, body: tinyMp4, contentType: 'video/mp4'});
      }
      return route.fulfill({status: 404, body: ''});
    });

    const errors = [];
    page.on('pageerror', (error) => errors.push(String(error)));
    await page.emulateMedia({reducedMotion: 'no-preference'});
    await page.goto('https://mobile.test/cosmo/objekts', {waitUntil: 'load'});
    assert.deepEqual(errors, [], '페이지 스크립트 오류: ' + errors.join('; '));

    await page.evaluate(() => {
      const select = document.querySelector('select[name="sort"]');
      const option = document.createElement('option');
      option.value = 'oldest';
      option.textContent = '오래된순';
      select.append(option);
      select.value = 'oldest';
      select.dispatchEvent(new Event('change', {bubbles: true}));
    });
    const resetBtn = page.locator('#objekt-reset');
    await resetBtn.waitFor({state: 'visible'});
    const resetWidth = await resetBtn.evaluate((el) => el.getBoundingClientRect().width);
    assert.ok(resetWidth >= 80, '모바일 초기화 버튼 너비: ' + resetWidth);

    await page.locator('#card-favorite').tap();
    assert.equal(await page.locator('#card-favorite').getAttribute('aria-pressed'), 'true');
    assert.equal(await page.locator('#objektDetailModal').isVisible(), false);
    const unitCard = page.locator('[data-objekt-key="special-card"]');
    const trigger = unitCard.locator('.objekt-open-detail');
    const prefetched = page.waitForRequest(req => req.url().includes('/cosmo/objekts/special-card'));
    await unitCard.locator('.objekt-member-chip').dispatchEvent('pointerdown', {button: 0});
    await prefetched;
    assert.equal(await page.locator('#objektDetailModal').isVisible(), false);
    await unitCard.locator('.objekt-member-chip').tap();
    await page.locator('#objektDetailTitle').filter({hasText: 'Cream02 HaYeon 367Z'}).waitFor();
    assert.equal(await page.locator('#objektDetailModal').isVisible(), true);
    assert.equal(await page.locator('#objektDetailMember').textContent(), '윤서연 × 박시온');
    assert.equal(await page.locator('#objektDetailMember').getAttribute('href'), null);

    const layer = await page.evaluate(() => {
      const modal = document.getElementById('objektDetailModal');
      const filter = document.querySelector('.card-box');
      const header = document.getElementById('top-header');
      const z = (el) => Number.parseInt(getComputedStyle(el).zIndex, 10) || 0;
      const flip = document.getElementById('objektDetailFlip');
      const video = document.getElementById('objektDetailVideo');
      return {
        modalZ: z(modal),
        filterZ: z(filter),
        headerZ: z(header),
        open: modal.classList.contains('is-open'),
        hidden: modal.hidden,
        flipDisabled: flip.disabled,
        flippable: flip.classList.contains('is-flippable'),
        videoInsideButton: Boolean(flip.contains(video)),
        faceHidden: document.getElementById('objektDetailFace').hidden
      };
    });
    assert.equal(layer.open, true);
    assert.equal(layer.hidden, false);
    assert.ok(layer.modalZ > layer.filterZ, `모달 z ${layer.modalZ} > 필터 ${layer.filterZ}`);
    assert.ok(layer.modalZ > layer.headerZ, `모달 z ${layer.modalZ} > 헤더 ${layer.headerZ}`);
    assert.equal(layer.flipDisabled, true);
    assert.equal(layer.flippable, false);
    assert.equal(layer.videoInsideButton, false);
    assert.equal(layer.faceHidden, true);

    async function expectDownload(filename, bytes) {
      const pending = page.waitForEvent("download");
      await page.locator("#objektMediaDownload").tap();
      const download = await pending;
      assert.equal(download.suggestedFilename(), filename);
      assert.deepEqual(fs.readFileSync(await download.path()), bytes);
    }

    await expectDownload("Cream02-HaYeon-367Z-front.gif", still);

    await page.evaluate(() => {
      const modal = document.getElementById('objektDetailModal');
      const card = document.querySelector('[data-objekt-key="special-card"] .objekt-open-detail');
      const box = card.getBoundingClientRect();
      modal.dispatchEvent(new MouseEvent('click', {
        bubbles: true,
        clientX: box.left + box.width / 2,
        clientY: box.top + box.height / 2
      }));
    });
    assert.equal(await page.locator('#objektDetailModal').isVisible(), true);

    await page.waitForTimeout(550);
    await page.locator('#objektDetailClose').click();
    await page.waitForFunction(() => {
      const modal = document.getElementById('objektDetailModal');
      return modal.hidden || !modal.classList.contains('is-open');
    });

    assert.equal(await trigger.evaluate(el => document.activeElement === el), true);
    for (const key of ['Enter', 'Space']) {
      await trigger.press(key);
      assert.equal(await page.locator('#objektDetailModal').isVisible(), true);
      await page.keyboard.press('Escape');
      assert.equal(await page.locator('#objektDetailModal').isVisible(), false);
      assert.equal(await trigger.evaluate(el => document.activeElement === el), true);
    }
    await page.locator('[data-objekt-key="cream02-kaede-504z"] .objekt-open-detail').tap();
    await page.locator('#objektDetailTitle').filter({hasText: 'Cream02 Kaede 504Z'}).waitFor();
    const video = page.locator("#objektDetailVideo");
    const flip = page.locator("#objektDetailFlip");
    const download = page.locator("#objektMediaDownload");
    await page.waitForFunction(() => !document.getElementById("objektDetailVideo").paused);
    assert.match(await video.getAttribute("src"), /cream02-kaede-504z\.mp4/);
    assert.equal(await flip.getAttribute("aria-pressed"), "false");

    fs.mkdirSync("/tmp/objekt-ui", {recursive: true});
    await page.screenshot({path: "/tmp/objekt-ui/objekt-detail-mobile-open.png"});
    try {
      fs.mkdirSync("/opt/cursor/artifacts", {recursive: true});
      await page.screenshot({path: "/opt/cursor/artifacts/objekt-detail-mobile-motion.png"});
    } catch (_) {
      // Keep the /tmp screenshot when the optional artifact directory is unavailable.
    }
    await expectDownload("Cream02-Kaede-504Z-front.mp4", tinyMp4);

    await flip.tap();
    assert.equal(await flip.getAttribute("aria-pressed"), "true");
    assert.equal(await video.evaluate(el => el.paused && el.hidden), true);
    assert.match(await page.locator("#objektDetailImage").getAttribute("src"), /kaede-back\.webp/);
    assert.equal(await download.textContent(), "뒷면 다운로드");
    await page.screenshot({path: "/tmp/objekt-ui/objekt-detail-mobile-back.png"});
    await expectDownload("Cream02-Kaede-504Z-back.gif", still);

    await flip.press("Enter");
    assert.equal(await flip.getAttribute("aria-pressed"), "false");
    await page.waitForFunction(() => !document.getElementById("objektDetailVideo").paused);
    await flip.press("Space");
    assert.equal(await flip.getAttribute("aria-pressed"), "true");
    await page.emulateMedia({reducedMotion: "reduce"});
    await flip.press("Space");
    assert.equal(await flip.getAttribute("aria-pressed"), "false");
    assert.equal(await video.evaluate(el => el.paused && el.hidden), true);
    await expectDownload("Cream02-Kaede-504Z-front.mp4", tinyMp4);
    for (const status of [502, 429, 503]) {
      downloadError = status;
      await download.tap();
      const message = status === 502 ? "다시 시도해 주세요." : "잠시 후 다시 시도해 주세요.";
      await page.locator("#objektMediaStatus").filter({hasText: message}).waitFor();
      assert.equal(await download.isEnabled(), true);
    }
    downloadError = 0;
    await expectDownload("Cream02-Kaede-504Z-front.mp4", tinyMp4);

    await page.goto("https://mobile.test/cosmo/trade");
    await page.locator("[data-objekt-open]").tap();
    await page.locator("#marketObjektTitle").filter({hasText: "Cream02 Kaede 504Z"}).waitFor();
    await flip.tap();
    assert.equal(await flip.getAttribute("aria-pressed"), "true");
    await expectDownload("Cream02-Kaede-504Z-back.gif", still);
    await page.keyboard.press("Escape");
    assert.equal(await page.locator("#marketObjektDialog").isVisible(), false);
    assert.deepEqual(errors, []);
    console.log('PASS: 모바일 탭으로 상세 모달이 열리고 바로 닫히지 않으며 Motion 영상을 건다');
  } finally {
    await browser.close();
  }
})().catch((error) => {
  console.error(error);
  process.exit(1);
});

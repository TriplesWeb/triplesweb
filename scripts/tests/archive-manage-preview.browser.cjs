const fs = require('node:fs');
const path = require('node:path');
const assert = require('node:assert/strict');
const { chromium } = require('playwright');

const root = path.resolve(__dirname, '../..');
const staticRoot = path.join(root, 'src/main/resources/static');
const css = fs.readFileSync(path.join(staticRoot, 'css', 'archive-page.css'), 'utf8');
const site = fs.readFileSync(path.join(staticRoot, 'css', 'site.css'), 'utf8');
const siteUi = fs.readFileSync(path.join(staticRoot, 'css', 'site-ui.css'), 'utf8');
const unitPickerJs = fs.readFileSync(path.join(staticRoot, 'js', 'unit-checkbox-group.js'), 'utf8');
const pickerJs = fs.readFileSync(path.join(staticRoot, 'js', 'member-portrait-picker.js'), 'utf8');
const filePickerJs = fs.readFileSync(path.join(staticRoot, 'js', 'file-picker.js'), 'utf8');
const manageJs = fs.readFileSync(path.join(staticRoot, 'js', 'archive-manage.js'), 'utf8');
const metadataJs = fs.readFileSync(path.join(staticRoot, 'js', 'archive-detail-metadata.js'), 'utf8');
const detailMetadata = fs.readFileSync(path.join(root, 'src/main/resources/templates/partials/archive-detail-metadata.mustache'), 'utf8');
const detailJs = fs.readFileSync(path.join(staticRoot, 'js', 'archive-detail.js'), 'utf8');
const videoJs = fs.readFileSync(path.join(staticRoot, 'js', 'archive-video-player.js'), 'utf8');
const videoTrigger = fs.readFileSync(path.join(root, 'src/main/resources/templates/partials/archive-video-card.mustache'), 'utf8')
  .match(/<(a|button) [^>]*class="ar-photo-link ar-video-thumb"[\s\S]*?<\/\1>/)[0];
const videoUrl = '/uploads/videos/clip.mp4';
const videoDialog = fs.readFileSync(path.join(root, 'src/main/resources/templates/archive/archive.mustache'), 'utf8')
  .match(/<dialog [^>]*id="archiveVideoPlayer"[\s\S]*?<\/dialog>/)[0]
  .replace('{{>partials/archive-detail-metadata}}', detailMetadata);
assert.ok(videoDialog.includes('archiveVideoElement'), '영상 상세 모달 마크업을 찾지 못했다');
assert.ok(!videoDialog.includes('원본 영상 열기'), '원본 영상 열기 링크가 남아 있다');

const jiyeonLogo = '/images/archive/member-logos/24.png';

/** 운영과 같이 카드에는 수정 버튼이 없고 상세 버튼만 있는 사진 페이지. */
function photoReorderHtml() {
  return `<!doctype html><html lang="ko"><head><meta charset="utf-8">
<meta name="viewport" content="width=device-width, initial-scale=1">
<style>
*,*::before,*::after{box-sizing:border-box}
body{margin:0;background:#0d0e12;color:#e3e2e8;font-family:"Pretendard Variable",Pretendard,sans-serif}
${site}${css}${siteUi}
</style></head>
<body class="site-page">
<main class="archive-page" data-archive-kind="image" data-date-label="사진 날짜">
  <section class="ar-grid" id="archiveGrid">
    <article class="ar-panel ar-card" data-id="1" data-description="지서연" data-headline="지서연" data-artists="지연" data-url="/portrait.svg" data-images='["/portrait.svg","/poster.svg"]' data-registered="2026-10-25" data-source="COSMO_ROOM" data-source-label="코스모룸">
      <button type="button" class="ar-photo-link" data-archive-open aria-label="자세히 보기"><img src="/portrait.svg" alt=""></button>
      <div class="ar-body">
        <h3>지서연</h3>
        <div class="ar-card-members" hidden></div>
      </div>
    </article>
  </section>
</main>
<div class="ar-dialog" id="archiveDetail" hidden>
  <div class="ar-dialog-panel">
    <div class="ar-detail-photo" id="archiveDetailPhoto">
      <img id="archiveDetailImage" alt="">
      <button type="button" class="ar-detail-nav" id="archiveDetailPrev" hidden></button>
      <button type="button" class="ar-detail-nav" id="archiveDetailNext" hidden></button>
      <div class="ar-detail-dots" id="archiveDetailDots" hidden></div>
      <p class="ar-detail-count" id="archiveDetailCount" hidden></p>
    </div>
    <div class="ar-detail-side">
      ${detailMetadata}
      <div class="ar-dialog-foot">
        <button type="button" class="site-btn" data-archive-edit id="archiveDetailEdit">수정하기</button>
        <button type="button" class="site-btn" data-archive-delete id="archiveDetailDelete">삭제하기</button>
      </div>
    </div>
  </div>
</div>
<div class="ar-dialog" id="editModal" hidden>
  <div class="ar-dialog-panel">
    <form id="archiveEditForm" enctype="multipart/form-data">
      <label class="ar-field">설명<textarea name="description" rows="3"></textarea></label>
      <label class="ar-field">사진 날짜<input type="date" name="registeredOn"></label>
      <label class="ar-field">출처<select name="source"><option value="COSMO_ROOM">코스모룸</option></select></label>
      <div class="member-portrait-picker" id="archive-edit-picker">
        <button type="button" class="mpp-item" data-value="지연" data-name="지연" data-frame="24" style="--artist-color:#7bba8d" aria-pressed="false">
          <span class="artist-tab-avatar"><img class="artist-tab-photo" src="/portrait.svg" alt=""></span>
          <span class="artist-tab-label">지연</span>
        </button>
      </div>
      <div data-artist-chips></div>
      <span data-picker-count>0</span>
      <span class="ar-file">
        <input type="file" id="archiveEditFile" name="file" accept="image/*" multiple>
        <label for="archiveEditFile" class="ar-file-pick">파일 선택</label>
        <span class="ar-file-name" data-file-name>선택된 파일 없음</span>
      </span>
      <div class="ar-preview" id="editPreview" hidden>
        <p class="ar-preview-info" data-preview-file></p>
        <div class="ar-preview-tools" data-image-edit-tools hidden>
          <span class="ar-preview-tools-label">사진 편집</span>
          <button type="button" class="ar-edit-tool" data-image-edit="rotate-cw">cw</button>
        </div>
        <div><p>현재 사진</p><div class="ar-preview-full"></div></div>
        <div><p>목록에서 보이는 모습</p><div class="ar-preview-card"></div></div>
        <p class="ar-preview-error" data-preview-error hidden></p>
      </div>
      <button type="submit" class="ar-submit">저장</button>
    </form>
  </div>
</div>
<script>${pickerJs}</script>
<script>${metadataJs}</script>
<script>${detailJs}</script>
<script>${manageJs}</script>
</body></html>`;
}

/** 운영과 같이 카드에는 수정 버튼이 없고 상세 버튼만 있는 사진 페이지. */
function photoReorderHtml() {
  return `<!doctype html><html lang="ko"><head><meta charset="utf-8">
<meta name="viewport" content="width=device-width, initial-scale=1">
<style>
*,*::before,*::after{box-sizing:border-box}
body{margin:0;background:#0d0e12;color:#e3e2e8;font-family:"Pretendard Variable",Pretendard,sans-serif}
${site}${css}${siteUi}
</style></head>
<body class="site-page">
<main class="archive-page" data-archive-kind="image" data-date-label="사진 날짜">
  <section class="ar-grid" id="archiveGrid">
    <article class="ar-panel ar-card" data-id="1" data-description="지서연" data-headline="지서연" data-artists="지연" data-url="/portrait.svg" data-images='["/portrait.svg","/poster.svg"]' data-registered="2026-10-25" data-source="COSMO_ROOM" data-source-label="코스모룸">
      <button type="button" class="ar-photo-link" data-archive-open aria-label="자세히 보기"><img src="/portrait.svg" alt=""></button>
      <div class="ar-body">
        <h3>지서연</h3>
        <div class="ar-card-members" hidden></div>
      </div>
    </article>
  </section>
</main>
<div class="ar-dialog" id="archiveDetail" hidden>
  <div class="ar-dialog-panel">
    <div class="ar-detail-photo" id="archiveDetailPhoto">
      <img id="archiveDetailImage" alt="">
      <button type="button" class="ar-detail-nav" id="archiveDetailPrev" hidden></button>
      <button type="button" class="ar-detail-nav" id="archiveDetailNext" hidden></button>
      <div class="ar-detail-dots" id="archiveDetailDots" hidden></div>
      <p class="ar-detail-count" id="archiveDetailCount" hidden></p>
    </div>
    <div class="ar-detail-side">
      ${detailMetadata}
      <div class="ar-dialog-foot">
        <button type="button" class="site-btn" data-archive-edit id="archiveDetailEdit">수정하기</button>
        <button type="button" class="site-btn" data-archive-delete id="archiveDetailDelete">삭제하기</button>
      </div>
    </div>
  </div>
</div>
<div class="ar-dialog" id="editModal" hidden>
  <div class="ar-dialog-panel">
    <form id="archiveEditForm" enctype="multipart/form-data">
      <label class="ar-field">설명<textarea name="description" rows="3"></textarea></label>
      <label class="ar-field">사진 날짜<input type="date" name="registeredOn"></label>
      <label class="ar-field">출처<select name="source"><option value="COSMO_ROOM">코스모룸</option></select></label>
      <div class="member-portrait-picker" id="archive-edit-picker">
        <button type="button" class="mpp-item" data-value="지연" data-name="지연" data-frame="24" style="--artist-color:#7bba8d" aria-pressed="false">
          <span class="artist-tab-avatar"><img class="artist-tab-photo" src="/portrait.svg" alt=""></span>
          <span class="artist-tab-label">지연</span>
        </button>
      </div>
      <div data-artist-chips></div>
      <span data-picker-count>0</span>
      <span class="ar-file">
        <input type="file" id="archiveEditFile" name="file" accept="image/*" multiple>
        <label for="archiveEditFile" class="ar-file-pick">파일 선택</label>
        <span class="ar-file-name" data-file-name>선택된 파일 없음</span>
      </span>
      <div class="ar-preview" id="editPreview" hidden>
        <p class="ar-preview-info" data-preview-file></p>
        <div class="ar-preview-tools" data-image-edit-tools hidden>
          <span class="ar-preview-tools-label">사진 편집</span>
          <button type="button" class="ar-edit-tool" data-image-edit="rotate-cw">cw</button>
        </div>
        <div><p>현재 사진</p><div class="ar-preview-full"></div></div>
        <div><p>목록에서 보이는 모습</p><div class="ar-preview-card"></div></div>
        <p class="ar-preview-error" data-preview-error hidden></p>
      </div>
      <button type="submit" class="ar-submit">저장</button>
    </form>
  </div>
</div>
<script>${pickerJs}</script>
<script>${metadataJs}</script>
<script>${detailJs}</script>
<script>${manageJs}</script>
</body></html>`;
}

function pageHtml(kind, { postArtists = false, poster = '/poster.svg', videoTitle = '옛 제목', videoDescription = '지서연' } = {}) {
  const isVideo = kind === 'video';
  const noun = isVideo ? '영상' : '사진';
  const previewLabel = '목록에서 보이는 모습';
  const imagePreviewShell = (id, heading) => `<div class="ar-preview" id="${id}" hidden>
        <p class="ar-preview-info" data-preview-file></p>
        <div class="ar-preview-tools" data-image-edit-tools hidden>
          <span class="ar-preview-tools-label">사진 편집</span>
          <button type="button" class="ar-edit-tool" data-image-edit="rotate-cw">cw</button>
        </div>
        <div><p>${heading}</p><div class="ar-preview-full"></div></div>
        <div><p>${previewLabel}</p><div class="ar-preview-card"></div></div>
        <p class="ar-preview-error" data-preview-error hidden></p>
      </div>`;
  const videoPreviewShell = (id, heading) => `<div class="ar-preview" id="${id}" hidden>
        <p class="ar-preview-info" data-preview-file></p>
        <div><p>${heading}</p><div class="ar-preview-full"></div></div>
        <div><p>${previewLabel}</p><div class="ar-preview-card"></div></div>
        <p class="ar-preview-error" data-preview-error hidden></p>
      </div>`;
  const descriptionField = '<label class="ar-field">설명<textarea name="description" rows="3"></textarea></label>';
  const headline = isVideo ? videoDescription : '지서연';
  const additionalMembers = postArtists ? ['서연', '혜린'].map(name =>
    `<button type="button" class="mpp-item" data-value="${name}" aria-pressed="false">${name}</button>`).join('') : '';
  const unitPicker = postArtists
    ? '<div data-unit-checks><label><input type="checkbox" value="7" data-members="지연,서연" data-formation-date="2025-06-01"> 테스트 유닛</label></div>'
    : '';
  return `<!doctype html><html lang="ko"><head><meta charset="utf-8">
<meta name="viewport" content="width=device-width, initial-scale=1">
<style>
*,*::before,*::after{box-sizing:border-box}
body{margin:0;background:#0d0e12;color:#e3e2e8;font-family:"Pretendard Variable",Pretendard,sans-serif}
${site}${css}${siteUi}
</style></head>
<body class="site-page site-admin-enabled">
<main class="archive-page" data-archive-kind="${kind}" data-date-label="${noun} 날짜" data-default-artists="${postArtists ? '' : '지연'}">
  <section class="ar-grid" id="archiveGrid">
    <article class="ar-panel ar-card" data-id="1" data-description="${isVideo ? videoDescription : '지서연'}" data-headline="${headline}" data-artists="지연" data-url="${isVideo ? videoUrl : '/portrait.svg'}" data-images='${isVideo ? '' : '["/portrait.svg","/poster.svg"]'}' data-registered="2026-10-25" data-thumbnail-url="${isVideo ? poster : ''}" data-source="COSMO_ROOM" data-source-label="코스모룸">
      ${isVideo
        ? videoTrigger
          .replace('{{file.url}}', videoUrl)
          .replace('{{#hasHeadline}}{{headline}}{{/hasHeadline}}{{^hasHeadline}}영상{{/hasHeadline}}', headline || '영상')
          .replace(/{{#thumbnailUrl}}([\s\S]*?){{\/thumbnailUrl}}/, (_, image) => poster ? image : '')
          .replaceAll('{{thumbnailUrl}}', poster)
        : '<button type="button" class="ar-photo-link"><img src="/portrait.svg" alt=""></button>'}
      <div class="ar-body">
        <h3>지서연</h3>
        <div class="ar-meta" style="--member-count: 1">
          <span class="archive-member-chip archive-symbol-chip" style="--member-color:#7bba8d" title="지연" aria-label="지연"><img src="${jiyeonLogo}" alt="지연"><span class="archive-chip-name">지연</span></span>
          <time class="ar-card-date" datetime="2026-10-25">2026/10/25</time>
        </div>
        <div class="ar-card-members" hidden><span class="unit-member-chip"><span>지연</span></span></div>
      </div>
      ${isVideo ? '' : `<button type="button" class="site-btn" data-archive-edit ${postArtists ? 'data-unit-ids="7"' : ''} data-id="1" data-description="지서연" data-artists="지연" data-url="/portrait.svg" data-images='["/portrait.svg","/poster.svg"]' data-registered="2026-10-25" data-source="COSMO_ROOM">수정하기</button>`}
    </article>
  </section>
</main>
<div class="ar-dialog" id="uploadModal" hidden>
  <div class="ar-dialog-panel">
    <form id="archiveUploadForm" enctype="multipart/form-data" data-upload-url="/media/archive/upload/${kind}">
      ${descriptionField}
      <label class="ar-field">${noun} 날짜<input type="date" name="registeredOn"></label>
      ${postArtists || isVideo ? '<select name="source"><option value="COSMO_ROOM">코스모룸</option></select>' : ''}
      <div class="member-portrait-picker" id="archive-upload-picker">
        <button type="button" class="mpp-item" data-value="지연" data-name="지연" data-frame="24" style="--artist-color:#7bba8d" aria-pressed="false">
          <span class="artist-tab-avatar"><img class="artist-tab-photo" src="/portrait.svg" alt=""></span>
          <span class="artist-tab-label">지연</span>
        </button>
        ${additionalMembers}
      </div>
      ${unitPicker}
      <div data-artist-chips></div>
      <span data-picker-count>0</span>
      <span class="ar-file">
        <input type="file" id="archiveUploadFile" name="file" accept="${isVideo ? 'video/*' : 'image/*'}" ${isVideo ? '' : 'multiple'}>
        <label for="archiveUploadFile" class="ar-file-pick">파일 선택</label>
        <span class="ar-file-name" data-file-name>선택된 파일 없음</span>
      </span>
      ${isVideo ? '<input type="file" name="thumbnail" accept="image/*"><div class="ar-thumbnail-preview" data-thumbnail-preview hidden><img alt=""><p data-thumbnail-info></p></div>' : ''}
      ${isVideo ? videoPreviewShell('uploadPreview', '원본') : imagePreviewShell('uploadPreview', '원본')}
      ${postArtists || isVideo ? '<button type="submit">저장</button>' : ''}
    </form>
  </div>
</div>
<div class="ar-dialog" id="editModal" hidden>
  <div class="ar-dialog-panel">
    <form id="archiveEditForm" enctype="multipart/form-data">
      ${descriptionField}
      <label class="ar-field">${noun} 날짜<input type="date" name="registeredOn"></label>
      <label class="ar-field">출처<select name="source"><option value="COSMO_ROOM">코스모룸</option></select></label>
      <div class="member-portrait-picker" id="archive-edit-picker">
        <button type="button" class="mpp-item" data-value="지연" data-name="지연" data-frame="24" style="--artist-color:#7bba8d" aria-pressed="false">
          <span class="artist-tab-avatar"><img class="artist-tab-photo" src="/portrait.svg" alt=""></span>
          <span class="artist-tab-label">지연</span>
        </button>
        ${additionalMembers}
      </div>
      ${unitPicker}
      <div data-artist-chips></div>
      <span data-picker-count>0</span>
      <span class="ar-file">
        <input type="file" id="archiveEditFile" name="file" accept="${isVideo ? 'video/*' : 'image/*'}" ${isVideo ? '' : 'multiple'}>
        <label for="archiveEditFile" class="ar-file-pick">파일 선택</label>
        <span class="ar-file-name" data-file-name>선택된 파일 없음</span>
      </span>
      ${isVideo ? '<input type="file" name="thumbnail" accept="image/*"><input type="hidden" name="clearThumbnail" value="false"><div class="ar-thumbnail-preview" data-thumbnail-preview hidden><img alt=""><p data-thumbnail-info></p></div>' : ''}
      ${isVideo ? videoPreviewShell('editPreview', '현재 ' + noun) : imagePreviewShell('editPreview', '현재 사진')}
      ${postArtists || isVideo ? '<button type="submit">저장</button>' : ''}
    </form>
  </div>
</div>
<script>${pickerJs}</script>
${postArtists ? `<script>${unitPickerJs}</script>` : ''}
<script>${manageJs}</script>
${isVideo ? `<script>${metadataJs}</script>` : ''}
${isVideo ? videoDialog + '<script>' + videoJs + '</script>' : ''}
</body></html>`;
}

const svg = '<svg xmlns="http://www.w3.org/2000/svg" width="80" height="80"><circle cx="40" cy="40" r="40" fill="#7bba8d"/></svg>';

function listlessPhotoHtml() {
  const admin = fs.readFileSync(path.join(root, 'src/main/resources/templates/archive/admin.mustache'), 'utf8');
  return ['archiveUploadFile', 'archiveEditFile'].reduce((html, id) => {
    const field = admin.match(new RegExp('<div class="ar-file ar-file--drop">\\s*<div[^>]*>\\s*<input[^>]*id="' + id + '"[^>]*>\\s*</div>\\s*<span[^>]*>[^<]*</span>\\s*</div>'));
    assert.ok(field, '아카이브 사진 입력을 찾을 수 없다: ' + id);
    return html.replace(new RegExp('<span class="ar-file">\\s*<input[^>]*id="' + id + '"[^>]*>[^]*?</label>[^]*?</span>\\s*</span>'), field[0]);
  }, pageHtml('image'));
}

async function withPage(html, run, { filePicker = false } = {}) {
  const browser = await chromium.launch({
    headless: true,
    executablePath: process.env.CHROMIUM_PATH || (fs.existsSync('/usr/bin/chromium') ? '/usr/bin/chromium' : undefined),
    args: ['--no-sandbox']
  });
  try {
    const page = await browser.newPage({ viewport: { width: 1100, height: 900 } });
    if (filePicker) await page.addInitScript({ content: filePickerJs });
    await page.route('**/*', (route) => {
      const url = new URL(route.request().url());
      if (url.pathname === '/' || url.pathname.endsWith('.html')) {
        return route.fulfill({ contentType: 'text/html', body: html.replace('</head>', '<script defer src="/js/site-feedback.js"></script></head>') });
      }
      if (url.pathname === videoUrl) {
        return route.fulfill({ contentType: 'video/mp4', path: path.join(__dirname, 'fixtures/tiny-motion.mp4') });
      }
      if (url.pathname.startsWith('/uploads/')) {
        const file = path.resolve(root, '.' + decodeURIComponent(url.pathname));
        if (file.startsWith(root + path.sep) && fs.existsSync(file)) {
          return route.fulfill({ path: file });
        }
      }
      if (url.pathname.endsWith('.svg') || url.pathname.endsWith('.png')) {
        return route.fulfill({ contentType: 'image/svg+xml', body: svg });
      }
      if (url.pathname.endsWith('.mp4')) {
        return route.fulfill({ contentType: 'video/mp4', body: Buffer.from('0000') });
      }
      const file = path.resolve(staticRoot, '.' + url.pathname);
      if (file.startsWith(staticRoot + path.sep) && fs.existsSync(file)) {
        return route.fulfill({ path: file });
      }
      return route.fulfill({ status: 404, body: '' });
    });
    await page.goto('https://archive-manage-preview.test/', { waitUntil: 'load' });
    await run(page);
  } finally {
    await browser.close();
  }
}

async function archiveSave(page, form, pathname) {
  const saved = page.waitForResponse(response =>
    response.request().method() === 'POST' && new URL(response.url()).pathname === pathname);
  await form.locator('[type="submit"]').click();
  await page.getByRole('alertdialog').getByRole('button', { name: '확인' }).click();
  const response = await saved;
  assert.equal(response.status(), 200);
  await form.locator('[type="submit"]:enabled').waitFor();
  const request = response.request();
  return new Request(request.url(), {
    method: 'POST',
    headers: { 'content-type': request.headers()['content-type'] },
    body: request.postDataBuffer()
  }).formData();
}

function checkedCast(form) {
  return form.locator('.mpp-item[aria-pressed="true"]').evaluateAll(items => items.map(item => item.dataset.value));
}

async function assertPostArtists(page) {
  await page.addInitScript(() => {
    window.refreshArchiveGrid = async () => {};
  });
  await page.route('**/media/archive/{upload/image,1/edit}', route => route.request().method() === 'POST'
    ? route.fulfill({ status: 200, body: 'ok' })
    : route.fallback());
  const files = ['first.svg', 'second.svg'].map(name => ({
    name, mimeType: 'image/svg+xml', buffer: Buffer.from(svg)
  }));
  const cases = [
    { initialMembers: [], changeMember: '서연', expected: ['지연'] },
    { initialMembers: [], changeMember: '혜린', expected: ['지연', '서연', '혜린'] },
    { initialMembers: ['지연'], expected: ['지연'] },
    { initialMembers: ['지연', '서연'], autoMatch: true, expected: ['지연', '서연'] }
  ];
  for (const date of ['2025-05-01', '2025-07-01']) {
    for (const count of [1, 2]) {
      for (const { initialMembers, changeMember, autoMatch, expected } of cases) {
        await page.reload();
        await page.evaluate(() => window.showAddModal());
        const form = page.locator('#archiveUploadForm');
        const unit = form.getByRole('checkbox');
        const member = name => form.locator(`.mpp-item[data-value="${name}"]`);
        await form.locator('[name="registeredOn"]').fill(date);
        await form.locator('[name="file"]').setInputFiles(files.slice(0, count));
        for (const name of initialMembers) await member(name).click();
        if (!autoMatch) {
          await unit.check();
          if (!initialMembers.length) assert.deepEqual(await checkedCast(form), ['지연', '서연']);
        }
        if (changeMember) await member(changeMember).click();
        if (count === 2) {
          await form.locator('.ar-file-thumb').nth(1).click();
          assert.deepEqual(await checkedCast(form), expected);
          await form.locator('.ar-file-thumb').first().click();
        }
        assert.deepEqual(await checkedCast(form), expected);
        const unitSelected = !autoMatch || date >= '2025-06-01';
        assert.equal(await unit.isChecked(), unitSelected);
        await page.locator('#uploadPreview:not([hidden]):not([data-pending])').waitFor();
        const body = await archiveSave(page, form, '/media/archive/upload/image');
        assert.deepEqual(body.getAll('artistNames'), expected);
        assert.deepEqual(body.getAll('unitIds'), unitSelected ? ['7'] : []);
        assert.equal(body.getAll('file').length, count);
        assert.equal(body.has('imageArtistsJson'), false);
      }
    }

    await page.reload();
    const editButton = page.locator('[data-archive-edit]');
    await editButton.evaluate((button, date) => { button.dataset.registered = date; }, date);
    await editButton.click();
    const edit = page.locator('#archiveEditForm');
    await edit.locator('.ar-file-thumb').nth(1).waitFor();
    assert.equal(await edit.locator('[name="registeredOn"]').inputValue(), date);
    assert.deepEqual(await checkedCast(edit), ['지연']);
    assert.equal(await edit.getByRole('checkbox').isChecked(), true);
    await edit.locator('.mpp-item[data-value="혜린"]').click();
    await edit.locator('.ar-file-thumb').nth(1).click();
    assert.deepEqual(await checkedCast(edit), ['지연', '혜린']);
    const body = await archiveSave(page, edit, '/media/archive/1/edit');
    assert.equal(body.get('artistNames'), '지연,혜린');
    assert.deepEqual(body.getAll('unitIds'), ['7']);
    assert.deepEqual(JSON.parse(body.get('keepImageUrlsJson')), ['/portrait.svg', '/poster.svg']);
    assert.equal(body.has('imageArtistsJson'), false);
  }
}

(async () => {
  await withPage(pageHtml('image', { postArtists: true }), assertPostArtists);

  await withPage(pageHtml('image'), async (page) => {
    const artifactDir = fs.existsSync('/opt/cursor/artifacts') ? '/opt/cursor/artifacts' : '/tmp/objekt-ui';
    fs.mkdirSync(artifactDir, { recursive: true });
    await page.locator('#archiveGrid .ar-card').screenshot({
      path: path.join(artifactDir, 'archive-live-photo-card.png')
    });
    await page.evaluate(() => window.showAddModal());
    await page.locator('#uploadModal .mpp-item.is-active').waitFor();
    const preselected = await page.evaluate(() => {
      const active = document.querySelectorAll('#uploadModal .mpp-item.is-active');
      return {
        count: active.length,
        names: Array.from(active).map((btn) => btn.dataset.value || ''),
        chip: document.querySelector('#uploadModal [data-artist-chips]')?.textContent.trim() || ''
      };
    });
    assert.equal(preselected.count, 1, '멤버 폴더 기본 선택이 없다');
    assert.deepEqual(preselected.names, ['지연']);
    assert.match(preselected.chip, /지연/);
    await page.evaluate(() => {
      document.getElementById('uploadModal').hidden = true;
      document.body.style.overflow = '';
    });

    await page.click('[data-archive-edit]');
    await page.locator('#editPreview:not([hidden])').waitFor();

    const preview = await page.evaluate(() => {
      const box = document.getElementById('editPreview');
      const keptTiles = Array.from(document.querySelectorAll('#archiveEditForm [data-file-name] .ar-file-tile img'))
        .map((img) => img.getAttribute('src') || '');
      const tools = box?.querySelector('[data-image-edit-tools]');
      const card = box?.querySelector('.ar-preview-photo-card');
      const sourceOnCard = card?.querySelector('[data-preview-source]');
      const orphanBadges = box
        ? Array.from(box.children).some((child) => child.classList?.contains('ar-card-badges'))
        : false;
      return {
        hidden: box?.hidden ?? true,
        hasCardPreview: Boolean(box?.querySelector('.ar-preview-card, .ar-preview-full, .ar-preview-photo-card')),
        toolsVisible: tools ? !tools.hidden : false,
        sourceOnCard: sourceOnCard?.textContent?.trim() || '',
        orphanBadges,
        fullSrc: box?.querySelector('.ar-preview-full img')?.getAttribute('src') || '',
        keptTiles,
        description: document.querySelector('#archiveEditForm [name="description"]')?.value || '',
        registeredOn: document.querySelector('#archiveEditForm [name="registeredOn"]')?.value || ''
      };
    });

    assert.equal(preview.hidden, false, '수정 미리보기가 열리지 않는다');
    assert.equal(preview.hasCardPreview, true, '사진 수정에 목록 카드 미리보기가 없다');
    assert.equal(preview.toolsVisible, true, '기존 사진 편집 툴이 없다');
    assert.equal(preview.orphanBadges, false, '출처 배지가 목록 카드 밖에 떠 있다');
    assert.equal(preview.sourceOnCard, '코스모룸', '목록 카드에 출처 배지가 없다');
    assert.equal(preview.fullSrc, '/portrait.svg', '원본 사진 미리보기가 없다');
    assert.deepEqual(preview.keptTiles, ['/portrait.svg', '/poster.svg'], '수정 모달에 기존 사진 타일이 없다');
    assert.equal(preview.description, '지서연');
    assert.equal(preview.registeredOn, '2026-10-25');

    await page.locator('#editPreview').screenshot({
      path: path.join(artifactDir, 'archive-edit-preview-photo-tools.png')
    });

    await page.fill('#archiveEditForm [name="description"]', '지서연 수정');
    await page.fill('#archiveEditForm [name="registeredOn"]', '2026-11-16');
    const updated = await page.evaluate(() => ({
      description: document.querySelector('#archiveEditForm [name="description"]')?.value || '',
      registeredOn: document.querySelector('#archiveEditForm [name="registeredOn"]')?.value || '',
      keptTiles: Array.from(document.querySelectorAll('#archiveEditForm [data-file-name] .ar-file-tile img'))
        .map((img) => img.getAttribute('src') || '')
    }));
    assert.equal(updated.description, '지서연 수정');
    assert.equal(updated.registeredOn, '2026-11-16');
    assert.deepEqual(updated.keptTiles, ['/portrait.svg', '/poster.svg']);

    await page.evaluate(() => {
      document.getElementById('editModal').hidden = true;
      document.getElementById('uploadModal').hidden = false;
    });
    const pasted = await page.evaluate(() => {
      const png = Uint8Array.from(atob(
        'iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mP8z8BQDwAEhQGAhKmMIQAAAABJRU5ErkJggg=='
      ), (c) => c.charCodeAt(0));
      const blob = new File([png], 'image.png', { type: 'image/png' });
      const clipboardData = {
        items: [{
          kind: 'file',
          type: 'image/png',
          getAsFile: () => blob
        }],
        files: [blob]
      };
      const event = new Event('paste', { bubbles: true, cancelable: true });
      Object.defineProperty(event, 'clipboardData', { get: () => clipboardData });
      document.dispatchEvent(event);
      const input = document.querySelector('#archiveUploadForm input[name="file"]');
      const preview = document.getElementById('uploadPreview');
      return {
        name: input?.files?.[0]?.name || '',
        type: input?.files?.[0]?.type || '',
        previewHidden: preview?.hidden ?? true,
        toolsVisible: preview ? !preview.querySelector('[data-image-edit-tools]')?.hidden : false,
        tileCount: document.querySelectorAll('#archiveUploadForm .ar-file-tile').length
      };
    });
    assert.equal(pasted.type, 'image/png');
    assert.match(pasted.name, /\.(png|jpe?g|webp|gif|bmp)$/i);
    assert.equal(pasted.previewHidden, false, '붙여넣은 사진 미리보기가 열리지 않는다');
    assert.equal(pasted.toolsVisible, true, '붙여넣은 사진 편집 툴이 없다');
    assert.equal(pasted.tileCount, 1, '붙여넣은 사진 타일이 없다');

    const multi = await page.evaluate(() => {
      const png = Uint8Array.from(atob(
        'iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mP8z8BQDwAEhQGAhKmMIQAAAABJRU5ErkJggg=='
      ), (c) => c.charCodeAt(0));
      const input = document.querySelector('#archiveUploadForm input[name="file"]');
      const transfer = new DataTransfer();
      transfer.items.add(new File([png], 'one.png', { type: 'image/png' }));
      transfer.items.add(new File([png], 'two.png', { type: 'image/png' }));
      transfer.items.add(new File([png], 'three.png', { type: 'image/png' }));
      input.files = transfer.files;
      input.dispatchEvent(new Event('change', { bubbles: true }));
      const tiles = Array.from(document.querySelectorAll('#archiveUploadForm .ar-file-tile'));
      const thumbs = tiles.map((tile) => ({
        src: tile.querySelector('.ar-file-thumb img')?.getAttribute('src') || '',
        label: tile.querySelector('.ar-file-remove')?.getAttribute('aria-label') || ''
      }));
      const summary = document.querySelector('#uploadPreview [data-preview-file]')?.textContent.trim() || '';
      document.querySelectorAll('#archiveUploadForm .ar-file-remove')[1]?.click();
      const afterLabels = Array.from(document.querySelectorAll('#archiveUploadForm .ar-file-remove')).map((btn) => btn.getAttribute('aria-label') || '');
      const afterNames = Array.from(input.files || []).map((file) => file.name);
      const afterThumbs = Array.from(document.querySelectorAll('#archiveUploadForm .ar-file-thumb img')).map((img) => img.getAttribute('src') || '');
      return {
        tileCount: tiles.length,
        thumbs,
        summary,
        afterLabels,
        afterNames,
        afterThumbs,
        count: input.files.length
      };
    });
    assert.equal(multi.tileCount, 3);
    assert.deepEqual(multi.thumbs.map((item) => item.label), ['사진 제거', '사진 제거', '사진 제거']);
    assert.ok(multi.thumbs.every((item) => item.src.startsWith('blob:')), '선택 파일 썸네일이 없다');
    assert.equal(multi.summary, '3장 선택');
    assert.deepEqual(multi.afterLabels, ['사진 제거', '사진 제거']);
    assert.deepEqual(multi.afterNames, ['one.png', 'three.png']);
    assert.ok(multi.afterThumbs.every((src) => src.startsWith('blob:')), '제거 후 썸네일이 깨졌다');
    assert.equal(multi.count, 2);
  });

  await withPage(listlessPhotoHtml(), async (page) => {
    const png = Buffer.from(await page.evaluate(() => document.createElement('canvas').toDataURL().split(',')[1]), 'base64');
    const photo = name => ({ name, mimeType: 'image/png', buffer: png });
    const uploadInput = page.locator('#archiveUploadFile');
    const uploadTiles = page.locator('#archiveUploadForm .ar-file-tile');
    const selected = input => input.evaluate(field => ({
      input: Array.from(field.files, file => file.name),
      picker: window.FilePicker.files(field).map(file => file.name)
    }));
    const assertSelected = async (input, names) => {
      assert.deepEqual(await selected(input), { input: names, picker: names });
    };
    await uploadInput.locator('xpath=ancestor::*[@data-file-drop-ready="true"]').waitFor({ state: 'attached' });
    await page.evaluate(() => window.showAddModal());
    await uploadInput.setInputFiles(photo('discarded.png'));
    await assertSelected(uploadInput, ['discarded.png']);
    await page.keyboard.press('Escape');
    await page.locator('#uploadModal').waitFor({ state: 'hidden' });
    await assertSelected(uploadInput, []);
    await page.evaluate(() => window.showAddModal());
    await uploadInput.setInputFiles(photo('after-reopen.png'));
    await assertSelected(uploadInput, ['after-reopen.png']);
    assert.equal(await uploadTiles.count(), 1);

    await page.locator('#archiveUploadForm').evaluate(form => form.reset());
    await assertSelected(uploadInput, []);
    assert.equal(await uploadTiles.count(), 0);
    await uploadInput.setInputFiles([photo('a.png'), photo('b.png')]);
    await uploadTiles.nth(1).dragTo(uploadTiles.nth(0));
    await assertSelected(uploadInput, ['b.png', 'a.png']);
    await uploadInput.setInputFiles(photo('c.png'));
    await assertSelected(uploadInput, ['b.png', 'a.png', 'c.png']);
    assert.deepEqual(await uploadTiles.evaluateAll(tiles => tiles.map(tile => tile.title)),
      ['b.png', 'a.png', 'c.png']);
    await page.keyboard.press('Escape');

    await page.evaluate(() => {
      const toBlob = HTMLCanvasElement.prototype.toBlob;
      HTMLCanvasElement.prototype.toBlob = function (callback, ...args) {
        return toBlob.call(this, blob => {
          window.releaseArchiveEdit = () => callback(blob);
        }, ...args);
      };
    });
    const editInput = page.locator('#archiveEditFile');
    const editTiles = page.locator('#archiveEditForm .ar-file-tile');
    const startEdit = async () => {
      await page.locator('[data-archive-edit]').click();
      await page.waitForFunction(() => document.querySelectorAll('#archiveEditForm .ar-file-tile').length === 2);
      await editInput.setInputFiles([photo('a.png'), photo('b.png')]);
      await assertSelected(editInput, ['a.png', 'b.png']);
      assert.equal(await editTiles.count(), 4);
      await page.locator('#editPreview [data-image-edit="rotate-cw"]').click();
      await page.waitForFunction(() => typeof window.releaseArchiveEdit === 'function');
    };
    const finishEdit = async () => {
      await page.evaluate(() => {
        window.releaseArchiveEdit();
        delete window.releaseArchiveEdit;
      });
      await page.waitForFunction(() => !document.querySelector('#editPreview')._archiveEditBusy);
    };
    await startEdit();
    await editTiles.nth(2).locator('.ar-file-remove').click();
    await finishEdit();
    await assertSelected(editInput, ['b.png']);
    assert.equal(await editTiles.count(), 3);
    await page.keyboard.press('Escape');

    await startEdit();
    await editTiles.nth(3).dragTo(editTiles.nth(2));
    await finishEdit();
    await assertSelected(editInput, ['b.png', 'a.png']);
  }, { filePicker: true });

  await withPage(photoReorderHtml(), async (page) => {
    await page.click('[data-archive-open]');
    await page.click('#archiveDetailEdit');
    const form = page.locator('#archiveEditForm');
    await page.locator('#editPreview:not([hidden])').waitFor();
    const description = form.locator('[name="description"]');
    assert.equal(await description.inputValue(), '지서연');
    await description.fill('');
    const input = form.locator('input[name="file"]');
    await input.setInputFiles({ name: 'new.svg', mimeType: 'image/svg+xml', buffer: Buffer.from(svg) });
    await page.locator('#editPreview:not([data-pending])').waitFor();

    await page.evaluate(() => {
      // 설명으로 검색한 결과에서는 설명을 비운 카드가 빠진다.
      window.refreshArchiveGrid = async () => document.getElementById('archiveGrid').replaceChildren();
    });
    await page.route('**/media/archive/1/edit', route => route.fulfill({ status: 200, body: 'ok' }));
    let editCardRequests = 0;
    await page.route('**/media/archive/1/edit-card', route => {
      editCardRequests++;
      return route.fulfill({ contentType: 'text/html', body: `
        <article class="ar-card" data-id="1" data-description="" data-artists="지연"
          data-url="/portrait.svg" data-images='["/portrait.svg","/poster.svg","/saved.svg"]'
          data-registered="2026-10-25" data-source="COSMO_ROOM"></article>` });
    });
    const body = await archiveSave(page, form, '/media/archive/1/edit');

    assert.equal(body.get('description'), '');
    assert.equal(body.get('file').name, 'new.svg');
    assert.equal(await page.locator('#archiveGrid .ar-card').count(), 0);
    assert.equal(await description.inputValue(), '', '검색에서 빠진 사진의 예전 설명으로 폼을 되돌렸다');
    assert.equal(editCardRequests, 1);
    assert.equal(await input.evaluate(field => field.files.length), 0);
    assert.deepEqual(await form.evaluate(node => JSON.parse(node.dataset.originalImages)),
      ['/portrait.svg', '/poster.svg', '/saved.svg']);

    await description.fill('설명만 다시 수정');
    const second = await archiveSave(page, form, '/media/archive/1/edit');
    assert.equal(second.has('file'), false, '첫 저장의 파일을 다시 업로드했다');
    assert.deepEqual(JSON.parse(second.get('keepImageUrlsJson')), ['/portrait.svg', '/poster.svg', '/saved.svg']);
  });

  await withPage(photoReorderHtml(), async (page) => {
    await page.click('[data-archive-open]');
    await page.click('#archiveDetailEdit');
    await page.locator('#editPreview:not([hidden])').waitFor();

    const tiles = page.locator('#archiveEditForm [data-file-name] .ar-file-tile');
    await tiles.nth(0).dragTo(tiles.nth(1));
    assert.deepEqual(await tiles.locator('img').evaluateAll(images => images.map(img => img.getAttribute('src'))),
      ['/poster.svg', '/portrait.svg'], '드래그로 사진 순서가 바뀌지 않았다');

    await page.evaluate(() => {
      window.SiteFeedback.confirm = async () => true;
      window.refreshArchiveGrid = async () => {
        const card = document.querySelector('#archiveGrid .ar-card[data-id="1"]');
        card.dataset.images = JSON.stringify(['/poster.svg', '/portrait.svg']);
        card.dataset.url = '/poster.svg';
        // 상세 버튼은 예전 순서를 유지한 채 남긴다(버그 재현 조건).
        const detailEdit = document.getElementById('archiveDetailEdit');
        detailEdit.dataset.id = '1';
        detailEdit.dataset.images = JSON.stringify(['/portrait.svg', '/poster.svg']);
        detailEdit.dataset.url = '/portrait.svg';
      };
    });
    let savedOrder;
    await page.route('**/media/archive/1/edit', async (route) => {
      if (route.request().method() === 'POST') {
        savedOrder = route.request().postData();
        return route.fulfill({ status: 200, body: 'ok' });
      }
      return route.fallback();
    });

    await page.click('#archiveEditForm [type="submit"]');
    await page.waitForFunction(() => {
      const tiles = Array.from(document.querySelectorAll('#archiveEditForm [data-file-name] .ar-file-tile img'))
        .map((img) => img.getAttribute('src') || '');
      return tiles.length === 2 && document.getElementById('archiveEditForm').dataset.originalImages
        === JSON.stringify(['/poster.svg', '/portrait.svg']);
    });

    const after = await page.evaluate(() => ({
      tiles: Array.from(document.querySelectorAll('#archiveEditForm [data-file-name] .ar-file-tile img'))
        .map((img) => img.getAttribute('src') || ''),
      originalImages: document.getElementById('archiveEditForm')?.dataset.originalImages || '',
      detailImages: document.getElementById('archiveDetailEdit')?.dataset.images || ''
    }));
    assert.ok(savedOrder.indexOf('/poster.svg') < savedOrder.indexOf('/portrait.svg'), '저장 요청의 사진 순서가 다르다');
    assert.deepEqual(after.tiles, ['/poster.svg', '/portrait.svg'], '저장 후 파일 목록 순서가 원래대로 돌아갔다');
    assert.equal(after.originalImages, JSON.stringify(['/poster.svg', '/portrait.svg']));
    assert.equal(after.detailImages, JSON.stringify(['/poster.svg', '/portrait.svg']), '상세 수정 버튼 이미지도 동기화되지 않았다');
  });

  for (const { poster, videoTitle, videoDescription, expected } of [
    { poster: '/poster.svg', videoTitle: '기존 제목', videoDescription: '', expected: '' },
    { poster: '', videoTitle: '기존 제목', videoDescription: '영상 설명', expected: '영상 설명' },
    { poster: '', videoTitle: '', videoDescription: '', expected: '' }
  ]) {
    const html = pageHtml('video', { poster, videoTitle, videoDescription }).replace('<script>' + videoJs + '</script>', '');
    await withPage(html, async (page) => {
      if (!poster) await page.setViewportSize({ width: 390, height: 700 });
      const archiveUrl = page.url();
      const trigger = page.locator('[data-archive-video]');
      await trigger.click();
      assert.equal(page.url(), archiveUrl, '재생 스크립트가 준비되기 전에 원본 영상으로 이동했다');
      await page.addScriptTag({ content: videoJs });
      if (poster) await trigger.press('Enter');
      else await trigger.click();
      const dialog = page.locator('#archiveVideoPlayer');
      await dialog.waitFor({ state: 'visible' });
      assert.equal(await dialog.locator('[data-detail-description]').textContent(), expected);
      assert.equal(await dialog.locator('[data-detail-description]').isVisible(), Boolean(expected));
      assert.equal(await dialog.locator('video').getAttribute('poster'), poster || null);
      await page.waitForFunction(() => document.getElementById('archiveVideoElement').currentTime > 0);
      assert.equal(page.url(), archiveUrl);
      await page.keyboard.press('Escape');
      await dialog.waitFor({ state: 'hidden' });
      await page.waitForFunction(() => document.activeElement.matches('[data-archive-video]'));
      await trigger.click();
      await dialog.getByRole('button', { name: '수정하기' }).click();
      await page.locator('#editPreview .ar-preview-video-card').waitFor();
      assert.equal(await page.locator('#archiveEditForm [name="description"]').inputValue(), expected);
    });
  }

  await withPage(pageHtml('video'), async (page) => {
    const card = page.locator('#archiveGrid .ar-card');
    const dialog = page.locator('#archiveVideoPlayer');
    assert.equal(await card.locator('[data-archive-edit], [data-archive-delete]').count(), 0);
    await page.setViewportSize({ width: 390, height: 700 });
    await card.locator('[data-archive-video]').click();
    await dialog.waitFor({ state: 'visible' });
    assert.equal(await dialog.locator('[data-detail-description]').innerText(), '지서연');
    assert.equal(await dialog.getByRole('link', { name: '원본 보기' }).getAttribute('href'), videoUrl);
    assert.equal(await dialog.locator('time').getAttribute('datetime'), '2026-10-25');
    assert.equal(await dialog.locator('[data-detail-source]').innerText(), '코스모룸');
    assert.equal(await dialog.locator('[data-detail-members]').innerText(), '지연');
    for (const theme of ['light', 'dark']) {
      await page.evaluate(theme => { document.documentElement.dataset.theme = theme; }, theme);
      const pane = await dialog.locator('video').boundingBox();
      const side = await dialog.locator('.ar-detail-side').boundingBox();
      assert.ok(pane.y < side.y, `${theme} 모바일에서는 영상이 메타데이터 위에 있어야 한다`);
      assert.ok(side.x >= 0 && side.x + side.width <= 390);
      assert.equal(await dialog.getByRole('link', { name: '원본 보기' }).isVisible(), true);
    }
    await page.keyboard.press('Escape');
    await dialog.waitFor({ state: 'hidden' });
    await page.setViewportSize({ width: 1100, height: 900 });
    await card.locator('[data-archive-video]').click();
    const desktopPane = await dialog.locator('video').boundingBox();
    const desktopSide = await dialog.locator('.ar-detail-side').boundingBox();
    assert.ok(desktopPane.x < desktopSide.x, '데스크톱에서는 영상과 메타데이터를 나란히 보여야 한다');
    await dialog.getByRole('button', { name: '수정하기' }).click();
    await dialog.waitFor({ state: 'hidden' });
    await page.locator('#editPreview .ar-preview-video-card').waitFor();
    const form = page.locator('#archiveEditForm');
    assert.equal(await form.locator('[name="title"]').count(), 0);
    assert.equal(await form.locator('[name="description"]').inputValue(), '지서연');

    const preview = await page.evaluate(() => {
      const card = document.querySelector('#editPreview .ar-preview-card');
      const article = card.querySelector('.ar-preview-video-card');
      const poster = article.querySelector('[data-preview-poster]');
      const play = article.querySelector('.ar-video-play');
      const title = article.querySelector('[data-preview-title]');
      const chip = article.querySelector('.archive-member-chip');
      const date = article.querySelector('.ar-card-date');
      const cropped = card.querySelector(':scope > video');
      const full = document.querySelector('#editPreview .ar-preview-full video');
      return {
        title: title?.textContent || '',
        chip: chip?.getAttribute('aria-label') || '',
        symbol: chip?.classList.contains('archive-symbol-chip') || false,
        date: date?.textContent || '',
        poster: poster?.getAttribute('src') || '',
        posterHidden: poster?.hidden || false,
        play: play?.textContent.trim() || '',
        cropped: Boolean(cropped),
        fullVideo: Boolean(full),
        badges: article.querySelectorAll('.ar-badge').length,
        videoPreview: card.classList.contains('is-video-preview')
      };
    });

    assert.equal(preview.title, '지서연');
    assert.equal(preview.chip, '지연');
    assert.equal(preview.symbol, true);
    assert.equal(preview.date, '2026/10/25');
    assert.equal(preview.poster, '/poster.svg');
    assert.equal(preview.posterHidden, false);
    assert.equal(preview.play, '▶');
    assert.equal(preview.cropped, false, '영상 카드 미리보기가 잘린 video다');
    assert.equal(preview.fullVideo, true, '원본 영상 미리보기가 없다');
    assert.equal(preview.badges, 0);
    assert.equal(preview.videoPreview, true);

    const artifactDir = fs.existsSync('/opt/cursor/artifacts') ? '/opt/cursor/artifacts' : '/tmp/objekt-ui';
    fs.mkdirSync(artifactDir, { recursive: true });
    await page.locator('#editPreview .ar-preview-video-card').screenshot({
      path: path.join(artifactDir, 'archive-edit-preview-video-card.png')
    });

    await page.evaluate(() => { window.refreshArchiveGrid = async () => {}; });
    await page.route('**/media/archive/1/edit', route => route.fulfill({ status: 200, body: 'ok' }));
    const initialBody = await archiveSave(page, form, '/media/archive/1/edit');
    assert.equal(initialBody.get('description'), '지서연');
    assert.equal(initialBody.has('title'), false);

    await form.locator('[name="description"]').fill('수정한 영상 설명');
    assert.equal(await form.locator('[data-preview-title]').innerText(), '수정한 영상 설명');
    const editBody = await archiveSave(page, form, '/media/archive/1/edit');
    assert.equal(editBody.get('description'), '수정한 영상 설명');
    assert.equal(editBody.has('title'), false);

    await form.locator('[name="description"]').fill('');
    assert.equal(await form.locator('[data-preview-title]').innerText(), '영상');
    await page.evaluate(() => {
      window.refreshArchiveGrid = async () => {
        const card = document.querySelector('#archiveGrid .ar-card');
        card.dataset.description = '';
        card.dataset.headline = '';
      };
    });
    const cleared = await archiveSave(page, form, '/media/archive/1/edit');
    assert.equal(cleared.get('description'), '');
    assert.equal(cleared.has('title'), false);
    assert.equal(await form.locator('[name="description"]').inputValue(), '');

    await page.keyboard.press('Escape');
    await page.locator('#editModal').waitFor({ state: 'hidden' });
    await page.evaluate(() => window.showAddModal());
    const upload = page.locator('#archiveUploadForm');
    assert.equal(await upload.locator('[name="title"]').count(), 0);
    const linkedDescription = 'https://x.com/triplescosmos/status/123\nhttps://x.com/triplescosmos/status/456';
    await upload.locator('[name="description"]').fill(linkedDescription);
    await upload.locator('[name="registeredOn"]').fill('2026-10-25');
    await upload.locator('[name="file"]').setInputFiles(path.join(__dirname, 'fixtures/tiny-motion.mp4'));
    await page.locator('#uploadPreview:not([hidden]):not([data-pending]):not([data-invalid])').waitFor();
    assert.equal(await upload.locator('[data-preview-title]').textContent(), linkedDescription);
    await page.route('**/media/archive/upload/video', route => route.fulfill({ status: 200, body: 'ok' }));
    const uploadBody = await archiveSave(page, upload, '/media/archive/upload/video');
    assert.equal(uploadBody.get('description').replaceAll('\r\n', '\n'), linkedDescription);
    assert.equal(uploadBody.has('title'), false);

    await page.keyboard.press('Escape');
    await card.locator('[data-archive-video]').click();
    await page.evaluate(() => {
      window.SiteFeedback.confirm = async () => false;
      window.refreshArchiveGrid = async () => {};
    });
    await dialog.getByRole('button', { name: '삭제하기' }).click();
    assert.equal(await dialog.isVisible(), true);
    await page.evaluate(() => { window.SiteFeedback.confirm = async () => true; });
    await page.route('**/media/archive/1/delete', route => {
      assert.equal(route.request().method(), 'POST');
      return route.fulfill({ status: 200, body: 'ok' });
    });
    await dialog.getByRole('button', { name: '삭제하기' }).click();
    await card.waitFor({ state: 'detached' });
    await dialog.waitFor({ state: 'hidden' });
  });
})().catch((error) => {
  console.error(error);
  process.exit(1);
});

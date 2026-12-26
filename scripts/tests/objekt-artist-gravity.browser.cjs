const fs=require('node:fs'),path=require('node:path'),assert=require('node:assert/strict');
const {chromium}=require('playwright');const base=path.resolve(__dirname,'../..');
(async()=>{
 const browser=await chromium.launch({headless:true,executablePath:process.env.CHROMIUM_PATH||(fs.existsSync('/usr/bin/chromium')?'/usr/bin/chromium':undefined),args:['--no-sandbox']});
 try{
  const page=await browser.newPage({viewport:{width:1280,height:1000}});const calls=[];let failure=true;
  await page.route('**/*',async route=>{
   const u=new URL(route.request().url());if(u.origin!=='https://perf.test')return route.abort();
   if(u.pathname.endsWith('/feeds')){
    calls.push(u.pathname);
    if(u.pathname.includes('/8/')&&failure){failure=false;return route.fulfill({status:503,contentType:'text/html',body:'일시 오류'});}
    await new Promise(resolve=>setTimeout(resolve,150));
    return route.fulfill({contentType:'text/html',body:'<div class="member-activities"><h2>선택한 멤버 콘텐츠</h2><article class="artist-content-card">최근 콘텐츠</article></div>'});
   }
   if(u.pathname.endsWith('/admin/status'))return route.fulfill({contentType:'application/json',body:'{"configured":false,"isAdmin":false}'});
   if (/^\/cosmo\/gravity\/\d+$/.test(u.pathname) || u.pathname === '/cosmo/gravity' && u.searchParams.get('view') === 'stats') {
    const file = u.pathname === '/cosmo/gravity'
     ? (u.searchParams.get('year') === '2025' ? 'gravity-stats-2025.html' : 'gravity-stats.html')
     : (u.pathname === '/cosmo/gravity/10' ? 'gravity-detail-10-69.html' : 'gravity-detail.html');
    return route.fulfill({contentType:'text/html',body:fs.readFileSync(path.join(base,'build/perf-pages',file),'utf8')});
   }
   if(['/about/members','/about/members','/cosmo/gravity'].includes(u.pathname))return route.fulfill({contentType:'text/html',body:fs.readFileSync(path.join(base,'build/perf-pages',u.pathname.includes('artist')?'artist.html':u.pathname.includes('members')?'members.html':'gravity.html'),'utf8')});
   const file=path.resolve(base,'src/main/resources/static','.'+u.pathname);
   if(file.startsWith(path.join(base,'src/main/resources/static')+path.sep)&&fs.existsSync(file)&&fs.statSync(file).isFile())return route.fulfill({path:file,contentType:u.pathname.endsWith('.css')?'text/css':u.pathname.endsWith('.js')?'application/javascript':undefined});
   return route.fulfill({status:404,body:''});
  });
  await page.goto('https://perf.test/about/members');
  await page.waitForFunction(()=>typeof window.__artistActivateTab==='function');
  assert.equal(calls.length,0);assert.equal(await page.locator('.member-activities').count(),0);
  assert.equal(await page.locator('#member-7 img[data-member-src]').first().getAttribute('src'),null);
  await page.locator('[data-target="#member-7"]').click();
  await page.evaluate(()=>{window.__artistActivateTab('#member-7');window.__artistActivateTab('#member-7');});
  await page.locator('#member-7 .member-activities').waitFor();
  assert.equal(calls.filter(x=>x.includes('/7/')).length,1);
  assert.equal(await page.locator('.tab-pane:not([hidden])').count(),1);
  assert.equal(await page.locator('#member-6 img[data-member-src]').first().getAttribute('src'),null);
  const idleAfter=await page.locator('.artist-tab-avatar').first().evaluate(n=>getComputedStyle(n,'::after').filter);
  assert.doesNotMatch(idleAfter,/drop-shadow/);
  assert.equal(await page.locator('.artist-tab-shine').first().isVisible(),false);
  await page.locator('[data-target="#member-8"]').click();
  await page.locator('#member-8 [data-artist-feed-retry]').waitFor({state:'visible'});
  await page.locator('#member-8 [data-artist-feed-retry]').click();
  await page.locator('#member-8 .member-activities').waitFor();
  await page.locator('[data-target="#member-7"]').click();assert.equal(calls.filter(x=>x.includes('/7/')).length,1);
  await page.locator('[data-target="#member-7"]').focus();await page.keyboard.press('End');
  await page.locator('#member-24 .member-activities').waitFor();
  assert.equal(await page.locator('.nav-tab-btn.is-active').count(),1);
  assert.equal(new URL(page.url()).searchParams.get('tab'),'member-24');
  fs.mkdirSync('/tmp/objekt-ui',{recursive:true});await page.screenshot({path:'/tmp/objekt-ui/artist-desktop.png',fullPage:true});
  await page.goto('https://perf.test/about/members?tab=member-3');await page.locator('#member-3 .member-activities').waitFor();
  await page.setViewportSize({width:390,height:844});assert.equal(await page.evaluate(()=>document.documentElement.scrollWidth<=innerWidth),true);
  await page.screenshot({path:'/tmp/objekt-ui/artist-mobile.png',fullPage:true});
  await page.goto('https://perf.test/about/members?tab=member-3');
  await page.locator('#member-3 .member-activities').waitFor();
  assert.equal(await page.locator('#triples-tab').count(),1);assert.equal(await page.locator('[data-member-tab]').count(),24);
  assert.equal(await page.locator('#groupImageDisplay').count(),1);
  assert.equal(await page.locator('.member-directory-card').count(),0);
  await page.screenshot({path:'/tmp/objekt-ui/members-restored-mobile.png',fullPage:true});
  await page.setViewportSize({width:1280,height:1000});
  await page.screenshot({path:'/tmp/objekt-ui/members-restored-desktop.png',fullPage:true});
  // Chromium은 HTTP 404 네비게이션을 예외로 올려 page.goto가 실패하므로 fetch로 상태를 확인한다.
  assert.equal(await page.evaluate(async () => (await fetch('/about')).status),404);
  await page.goto('https://perf.test/cosmo/gravity');
  const shown = page.locator('#gvGrid .ga-card:not([hidden])');
  const search = page.locator('#gvSearch');
  const sort = page.getByRole('button', {name:'정렬', exact:true});
  const type = page.getByRole('button', {name:'유형', exact:true});
  const choose = async (button, name) => {
   await button.click();
   await page.getByRole('option', {name, exact:true}).click();
  };
  const waitForCount = count => page.waitForFunction(expected =>
   document.querySelectorAll('#gvGrid .ga-card:not([hidden])').length === expected, count);
  await page.getByRole('button', {name:'더 보기 (24/132)'}).waitFor();
  assert.equal(await shown.count(), 24);
  assert.equal(await page.locator('.ar-panel.ar-toolbar .objekt-filter-label').count(), 4);
  assert.equal(await page.locator('.ga-results').textContent().then(t => t.includes('한국 시간 기준')), true);
  assert.equal(await page.locator('#gvGrid .ga-card').first().textContent().then(t => t.includes('(한국 시간)')), false);
  assert.equal(await sort.locator('..').evaluate(root => root.classList.contains('is-filtered')), false);
  await page.locator('#gvMore').click();
  await waitForCount(48);
  await shown.first().click();
  await page.goBack();
  await waitForCount(48);
  await choose(type, '이벤트 그래비티 (85)');
  // 연속 입력 시 history.replaceState가 글자마다 호출되지 않고 모아서 쓰는지와 예외 시 목록 갱신 유지 확인
  await page.evaluate(() => {
   window.__replaceCalls = 0;
   const orig = history.replaceState.bind(history);
   window.__origReplaceState = orig;
   history.replaceState = (...args) => { window.__replaceCalls++; return orig(...args); };
  });
  await search.focus();
  await page.keyboard.type('Awards', {delay: 15});
  assert(await page.evaluate(() => window.__replaceCalls) < 6);
  await page.waitForFunction(() => new URL(location.href).searchParams.get('q') === 'Awards');
  const shareUrl = page.url();
  assert.equal(new URL(shareUrl).searchParams.get('type'), 'event-gravity');
  assert.equal(new URL(shareUrl).searchParams.get('q'), 'Awards');
  const matches = await shown.count();
  assert(matches > 0 && matches < 24);
  const assertFilters = async () => {
   await waitForCount(matches);
   assert.equal(await search.inputValue(), 'Awards');
   assert.equal(await page.locator('#gvType').inputValue(), 'event-gravity');
   assert.match(await type.textContent(), /이벤트 그래비티/);
   assert.equal(await page.locator('#gvVisible').textContent(), matches + '건');
  };
  await shown.first().click();
  await page.waitForFunction(expected => document.getElementById('gaBack')?.href === expected, shareUrl);
  await page.goBack();
  await assertFilters();
  // 검색 직후 200ms 전에 카드를 클릭해도 주소 쓰기가 먼저 반영돼 뒤로 가기 복원이 깨지지 않는지 확인
  await search.fill('Awards 2024');
  await shown.first().click();
  await page.waitForFunction(() => new URL(document.getElementById('gaBack')?.href || location.href).searchParams.get('q') === 'Awards 2024');
  await page.goBack();
  await page.waitForFunction(() => document.getElementById('gvSearch')?.value === 'Awards 2024');
  // 지우기 버튼 클릭 시 목록·주소·건수가 모두 복원되는지 확인
  await page.locator('#gvFilters [data-search-clear]').click();
  assert.equal(await search.inputValue(), '');
  assert.equal(new URL(page.url()).searchParams.get('q'), null);
  assert.equal(await page.locator('#gvVisible').textContent(), '85건');
  await search.fill('Awards');
  await page.waitForFunction(() => new URL(location.href).searchParams.get('q') === 'Awards');
  await page.reload();
  await assertFilters();
  await page.goto(shareUrl);
  await assertFilters();
  await page.evaluate(() => {
   document.getElementById('gvSearch').value = '';
   document.getElementById('gvType').value = '';
   window.dispatchEvent(new PageTransitionEvent('pageshow', {persisted:true}));
  });
  await page.waitForFunction(() => document.getElementById('gvSearch').value === 'Awards');
  await assertFilters();
  // history.replaceState가 예외를 던져도 목록 갱신은 계속돼야 한다.
  await page.evaluate(() => {
   history.replaceState = () => { throw new DOMException('rate limit', 'SecurityError'); };
  });
  await search.fill('awards 2024');
  assert.equal(await page.locator('#gvGrid [data-id="83"]:not([hidden])').count(), 1);
  assert(await shown.count() < matches);
  await page.goto('https://perf.test/cosmo/gravity');
  await search.fill('Ｇｒａｎｄ   Gravity: Visionary');
  assert(await shown.count() >= 3);
  await search.fill('서연');
  assert.equal(await page.locator('#gvVisible').textContent(), '23건');
  const memberGravity = await shown.first().getAttribute('data-id');
  await search.fill('SeoYeon');
  assert.equal(await page.locator('#gvVisible').textContent(), '23건');
  assert.equal(await page.locator('#gvGrid [data-id="' + memberGravity + '"]:not([hidden])').count(), 1);
  await search.fill('Midnight Flower 앙코르');
  assert.equal(await shown.first().getAttribute('data-id'), '257');
  await page.locator('#gvReset').click();
  await choose(page.getByRole('button', {name:'진행 상태', exact:true}), '진행 중 (0)');
  assert.equal(await shown.count(), 0);
  assert.equal(await page.locator('#gvEmptyMessage').textContent(), '지금 진행 중인 그래비티가 없습니다.');
  await page.locator('#gvEmptyReset').click();
  await choose(sort, 'COMO 많은 순');
  const amounts = await shown.evaluateAll(cards => cards.map(card => Number(card.dataset.como)));
  assert.deepEqual(amounts, [...amounts].sort((a,b) => b-a));
  await page.goto('https://perf.test/cosmo/gravity?type=wrong&year=1800&status=wrong&sort=wrong');
  await waitForCount(24);
  assert.equal(new URL(page.url()).search, '');
  assert.equal(await sort.locator('..').evaluate(root => root.classList.contains('is-filtered')), false);
  await choose(page.getByRole('button', {name:'연도', exact:true}), '2025년 (54)');
  assert.equal(await page.locator('#gvVisible').textContent(), '54건');
  const screenshots = path.join(base, 'build/perf-pages');
  await page.screenshot({path:path.join(screenshots, 'gravity-list-desktop.png')});
  await page.setViewportSize({width:390,height:844});
  const noOverflow = () => page.evaluate(() => document.documentElement.scrollWidth <= innerWidth);
  assert.equal(await noOverflow(), true);
  await page.screenshot({path:path.join(screenshots, 'gravity-list-mobile.png')});
  await page.getByRole('link', {name:'통계', exact:true}).click();
  assert.equal(await page.locator('.ga-metrics--header').count(), 0);
  assert.equal(await page.locator('.ga-year a[aria-current="page"]').textContent(), '전체');
  assert.equal(await page.locator('.ga-year select').count(), 0);
  assert.deepEqual(await page.locator('.ga-chart-yaxis span').allTextContents(), ['800만', '600만', '400만', '200만', '0']);
  assert.equal(await page.evaluate(() => {
   const topLine = document.querySelector('.ga-gridlines span').getBoundingClientRect().top;
   const tallest = Math.min(...[...document.querySelectorAll('.ga-stack')].map(el => el.getBoundingClientRect().top));
   return tallest >= topLine - 1;
  }), true);
  assert.equal(await page.locator('.ga-column-plot[role="img"][tabindex="0"]').count(), 5);
  assert.equal(await page.locator('.ga-bar[tabindex]').count(), 0);
  const members = page.locator('#gaMembers li');
  assert.equal(await members.count(), 24);
  assert.match(await members.first().textContent(), /ChaeYeon/);
  await page.getByRole('button', {name:'1위 횟수', exact:true}).click();
  assert.equal(await page.getByRole('button', {name:'1위 횟수', exact:true}).getAttribute('aria-pressed'), 'true');
  assert.match(await members.first().locator('.ga-rank-value').textContent(), /회 1위/);
  await page.locator('.ga-column-plot').first().focus();
  await page.locator('.ga-tooltip').waitFor();
  await page.keyboard.press('Escape');
  assert.equal(await page.locator('.ga-tooltip').isVisible(), false);
  await page.getByRole('button', {name:'COMO', exact:true}).click();
  await page.mouse.move(0, 0);
  await page.evaluate(() => { document.activeElement.blur(); window.scrollTo(0, 0); });
  assert.equal(await noOverflow(), true);
  await page.screenshot({path:path.join(screenshots, 'gravity-stats-mobile.png'),fullPage:true});
  await page.setViewportSize({width:1280,height:1000});
  assert.equal(await noOverflow(), true);
  await page.screenshot({path:path.join(screenshots, 'gravity-stats-desktop.png')});
  await page.setViewportSize({width:390,height:844});
  await page.locator('.ga-year a', {hasText: '2025'}).click();
  assert.equal(await page.locator('.ga-year a[aria-current="page"]').textContent(), '2025');
  assert.deepEqual(await page.locator('.ga-chart-yaxis span').allTextContents(), ['400만', '300만', '200만', '100만', '0']);
  assert.equal(await page.evaluate(() => {
   const labels = [...document.querySelectorAll('.ga-columns--months .ga-column > span')].map(el => el.getBoundingClientRect());
   const ticks = [...document.querySelectorAll('.ga-chart-yaxis span')].map(el => el.getBoundingClientRect());
   const chart = document.querySelector('.ga-chart').getBoundingClientRect();
   const noLabelOverlap = labels.every((r, i) => i === 0 || labels[i - 1].right <= r.left + 0.5);
   const noTickClip = ticks.every(r => r.left >= chart.left - 1 && r.top >= chart.top - 8);
   const topLine = document.querySelector('.ga-gridlines span').getBoundingClientRect().top;
   const tallest = Math.min(...[...document.querySelectorAll('.ga-stack')].map(el => el.getBoundingClientRect().top));
   return noLabelOverlap && noTickClip && tallest >= topLine - 1;
  }), true);
  assert.equal(await noOverflow(), true);
  await page.goto('https://perf.test/cosmo/gravity/257');
  assert.equal(await page.locator('.ga-ranks--ranked').evaluate(el => getComputedStyle(el).listStyleType), 'none');
  assert.equal(await page.locator('.ga-detail-header .ga-image img').evaluate(el => getComputedStyle(el).objectFit), 'contain');
  assert.equal(await page.locator('.ga-bar[tabindex]').count(), 0);
  assert.equal(await noOverflow(), true);
  await page.screenshot({path:path.join(screenshots, 'gravity-detail-mobile.png')});
  await page.goto('https://perf.test/cosmo/gravity/10?pollId=69');
  assert.equal(await page.evaluate(() => document.body.textContent.includes('공개된 후보 COMO 합 기준')), false);
  assert.equal(await noOverflow(), true);
  const noJsContext = await browser.newContext({javaScriptEnabled:false});
  const noJs = await noJsContext.newPage();
  await noJs.route('https://perf.test/cosmo/gravity*', route => route.fulfill({
   contentType:'text/html', path:path.join(screenshots,route.request().url().includes('view=stats') ? 'gravity-stats.html' : 'gravity.html')
  }));
  await noJs.goto('https://perf.test/cosmo/gravity');
  assert.equal(await noJs.locator('#gvGrid .ga-card:not([hidden])').count(), 132);
  await noJs.goto('https://perf.test/cosmo/gravity?view=stats');
  assert.equal(await noJs.locator('#gaMembers .ga-bar span[style]').count(), 24);
  await noJsContext.close();
  console.log('통과: 아티스트 초기 콘텐츠 요청 0건 · 선택한 멤버만 조회 · 중복 요청 방지·재시도·탭 이동 · 그래비티 상태/유형/검색/정렬/초기화');
 }finally{await browser.close();}
})().catch(e=>{console.error(e);process.exit(1)});

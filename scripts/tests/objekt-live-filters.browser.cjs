const fs=require('node:fs'),path=require('node:path'),assert=require('node:assert/strict');
const {chromium}=require('playwright');
const root=path.resolve(__dirname,'../..');
const html=`<!doctype html><html><head><meta charset="utf-8">
<link rel="stylesheet" href="/css/objekt-page.css">
<style>.hidden{display:none}#objekt-card-grid{min-height:40px}</style>
</head><body>
<form id="objekt-search-form" action="/cosmo/objekts" method="get">
<input type="hidden" name="page" value="0">
<input type="hidden" name="group" id="objekt-member-group" value="all">
<div id="member-dropdown">
  <button type="button" id="objekt-member-toggle" aria-expanded="false">멤버 <span id="member-label">전체 오브젝트</span></button>
  <button type="button" data-objekt-group="all" aria-pressed="true">전체 / 멤버</button>
  <button type="button" data-objekt-group="other" aria-pressed="false">기타 옵젝</button>
  <div class="objekt-member-checks">
    <input type="checkbox" name="member" value="윤서연" class="member-checkbox" data-mpp-value="윤서연">
  </div>
  <div class="member-portrait-picker" id="objekt-member-picker">
    <button type="button" class="mpp-item" data-value="윤서연">윤서연</button>
  </div>
  <p id="objekt-other-notice" hidden>기타</p>
</div>
<div id="season-dropdown">
  <span id="season-label">전체</span>
  <div id="season-menu" class="hidden">
    <label><input type="checkbox" value="all" class="season-checkbox" checked><span class="objekt-choice-text">전체 시즌</span></label>
    <label><input type="checkbox" name="season" value="Atom01" class="season-checkbox"><span class="objekt-choice-text">Atom01</span></label>
  </div>
</div>
<div class="objekt-filter">
  <input class="objekt-kind-select" name="kind" value="all">
  <button type="button" id="objekt-kind-toggle"></button>
  <div id="kind-menu" class="hidden">
    <button type="button" class="objekt-kind-option" data-value="all">전체</button>
    <button type="button" class="objekt-kind-option" data-value="001Z">001Z</button>
    <button type="button" class="objekt-kind-option" data-value="101Z">101Z</button>
    <button type="button" class="objekt-kind-option" data-value="201Z">201Z</button>
  </div>
  <p id="kind-empty" hidden></p>
</div>
<div id="class-dropdown">
  <span id="class-label">전체</span>
  <div id="class-menu" class="hidden">
    <label><input type="checkbox" value="all" class="class-checkbox" checked><span class="objekt-choice-text">전체 클래스</span></label>
    <label><input type="checkbox" name="class" value="First" class="class-checkbox"><span class="objekt-choice-text">First</span></label>
    <label><input type="checkbox" name="class" value="Welcome" class="class-checkbox"><span class="objekt-choice-text">Welcome</span></label>
    <label><input type="checkbox" name="class" value="Special" class="class-checkbox"><span class="objekt-choice-text">Special</span></label>
  </div>
</div>
<div class="objekt-filter-bar">
<div class="objekt-filter relative" id="sort-dropdown">
  <span class="objekt-filter-label">정렬</span>
  <button type="button" id="objekt-sort-toggle" class="objekt-filter-control" hidden><span id="sort-label">최신순</span></button>
  <label id="sort-native-control"><select name="sort" class="objekt-sort-select"><option value="latest">최신순</option><option value="oldest">오래된순</option><option value="number_low">번호 낮은순</option><option value="number_high">번호 높은순</option><option value="first_member">첫 멤버</option><option value="last_member">마지막 멤버</option><option value="mint_low">민팅 적은순</option><option value="mint_high">민팅 많은순</option></select></label>
  <div id="sort-menu" class="objekt-dropdown-menu hidden absolute top-full left-0" role="listbox" aria-label="정렬 목록">
    <button type="button" class="objekt-kind-option" data-value="latest" role="option">최신순</button>
    <button type="button" class="objekt-kind-option" data-value="oldest" role="option">오래된순</button>
    <button type="button" class="objekt-kind-option" data-value="number_low" role="option">번호 낮은순</button>
    <button type="button" class="objekt-kind-option" data-value="number_high" role="option">번호 높은순</button>
    <button type="button" class="objekt-kind-option" data-value="first_member" role="option">첫 멤버</button>
    <button type="button" class="objekt-kind-option" data-value="last_member" role="option">마지막 멤버</button>
    <button type="button" class="objekt-kind-option" data-value="mint_low" role="option">민팅 적은순</button>
    <button type="button" class="objekt-kind-option" data-value="mint_high" role="option">민팅 많은순</button>
  </div>
</div>
<div class="objekt-search-row">
<input type="search" name="search" value="" class="objekt-search-input" style="display:block;width:100%;min-height:44px">
<button type="button" id="objekt-reset" hidden>초기화</button>
</div>
</div>
</form>
<p id="objekt-result-summary" data-result-count="1" data-all-count="8" data-loaded="1">검색 결과 <strong>1</strong>개</p>
<div id="objekt-empty" class="hidden">없음</div>
<div id="objekt-card-grid"><article class="objekt-card objekt-item" data-objekt-key="first">초기카드</article></div>
<div id="objekt-scroll-sentinel" data-has-more="false" data-next-page="1"><p id="objekt-scroll-status"></p><div id="objekt-scroll-spinner" class="hidden"></div></div>
<script type="application/json" id="objekt-kind-by-class">{"First":["001Z"],"Welcome":["101Z"],"Special":["201Z"]}</script>
<script src="/js/season-filters.js"></script>
<script src="/js/member-portrait-picker.js"></script>
<script src="/js/objekt-page.js"></script>
</body></html>`;
(async()=>{
 const browser=await chromium.launch({headless:true,executablePath:process.env.CHROMIUM_PATH||(fs.existsSync('/usr/bin/chromium')?'/usr/bin/chromium':undefined),args:['--no-sandbox']});
 try{
  const page=await browser.newPage();
  const moreCalls=[];
  await page.route('**/*',route=>{
   const url=new URL(route.request().url());
   if(url.pathname==='/'||url.pathname==='/cosmo/objekts')return route.fulfill({contentType:'text/html',body:html});
   if(url.pathname==='/cosmo/objekts/more'){
    moreCalls.push(Object.fromEntries(url.searchParams));
    const members=url.searchParams.getAll('member');
    const seasons=url.searchParams.getAll('season');
    const group=url.searchParams.get('group')||'all';
    const kind=url.searchParams.get('kind')||'all';
    const search=url.searchParams.get('search')||'';
    const label=search||members[0]||seasons[0]||(group==='other'?'other':kind!=='all'?kind:'filtered');
    const unit = search === '서연';
    const member = unit ? 'S1 x S20' : members[0] || (group === 'other' ? 'zenith' : '');
    const memberMarkFill = unit ? 'linear-gradient(135deg, #22aeff, #ff428a)' : member === '윤서연' ? '#22aeff' : '';
    const memberMarkMask = memberMarkFill ? '/images/objekt-member-logos/clef.png' : '';
    return route.fulfill({contentType:'application/json',body:JSON.stringify({
      items:[{id:label,publicKey:label,collectionId:label+' 카드',member,memberDisplay:unit?'윤서연 × 박시온':member,memberMarkFill,memberMarkMask,season:seasons[0]||'',class:'First',collectionNo:'1'}],
      resultCount:3,allCount:8,hasMore:false,nextPage:null
    })});
   }
   const file=path.resolve(root,'src/main/resources/static','.'+url.pathname);
   if(file.startsWith(path.join(root,'src/main/resources/static')+path.sep)&&fs.existsSync(file)){
    const type=url.pathname.endsWith('.js')?'application/javascript':url.pathname.endsWith('.png')?'image/png':'text/css';
    return route.fulfill({path:file,contentType:type});
   }
   return route.fulfill({status:404,body:''});
  });
  await page.goto('https://filters.test/cosmo/objekts',{waitUntil:'load'});
  assert.equal(await page.locator('.objekt-kind-select').inputValue(),'전체');
  assert.equal(await page.locator('#objekt-reset').isHidden(),true);
  await page.locator('.mpp-item').click();
  await page.waitForFunction(()=>document.querySelector('[data-objekt-key="윤서연"]'));
  assert.equal(await page.locator('#objekt-card-grid .objekt-item').count(),1);
  assert.equal(await page.locator('#objekt-result-summary strong').textContent(),'3');
  assert.ok(moreCalls.some(call=>call.member==='윤서연'&&call.group==='members'));
  const soloMark = page.locator('.objekt-member-logo--filled');
  assert.equal(await soloMark.count(), 1);
  assert.match(await soloMark.evaluate(el => getComputedStyle(el).maskImage), /\/objekt-member-logos\/clef\.png/);
  assert.equal(await soloMark.evaluate(el => getComputedStyle(el).backgroundColor), 'rgb(34, 174, 255)');
  assert.equal(await page.locator('.objekt-member-name').textContent(),'윤서연');
  assert.equal(await page.locator('.objekt-member-name').evaluate(el=>getComputedStyle(el).color),'rgb(244, 246, 251)');

  moreCalls.length=0;
  await page.locator('[data-objekt-group="other"]').click();
  await page.waitForFunction(()=>document.querySelector('[data-objekt-key="other"]'));
  assert.ok(moreCalls.some(call=>call.group==='other'));
  assert.equal(await page.locator('[data-objekt-key="other"] .objekt-member-name').textContent(),'zenith');
  assert.equal(await page.locator('[data-objekt-key="other"] span.objekt-member-logo').count(),1);
  assert.equal(await page.locator('[data-objekt-key="other"] .objekt-member-logo--filled').count(),0);

  moreCalls.length=0;
  await page.locator('.season-checkbox[value="Atom01"]').evaluate(el=>{el.checked=true;el.dispatchEvent(new Event('change',{bubbles:true}));});
  await page.waitForFunction(()=>document.querySelector('[data-objekt-key="Atom01"]'));
  assert.ok(moreCalls.some(call=>call.season==='Atom01'));
  assert.equal(await page.locator('#objekt-reset').isHidden(),false);
  assert.equal(await page.locator('.objekt-card-season').evaluate(el=>getComputedStyle(el).backgroundColor),'rgb(255, 221, 0)');

  moreCalls.length=0;
  const kindWait=page.waitForResponse(res=>{try{return new URL(res.url()).searchParams.get('kind')==='101Z';}catch{return false;}});
  await page.locator('.objekt-kind-option[data-value="101Z"]').evaluate(el=>el.click());
  await kindWait;
  assert.ok(moreCalls.some(call=>call.kind==='101Z'));

  moreCalls.length=0;
  const classWait=page.waitForResponse(res=>{try{const url=new URL(res.url());return url.pathname==='/cosmo/objekts/more'&&url.searchParams.get('class')==='First';}catch{return false;}});
  await page.locator('.class-checkbox[value="First"]').evaluate(el=>{el.checked=true;el.dispatchEvent(new Event('change',{bubbles:true}));});
  await classWait;
  await page.waitForFunction(()=>document.querySelector('.objekt-kind-option[data-value="101Z"]').hidden);
  assert.equal(await page.locator('.objekt-kind-option[data-value="001Z"]').evaluate(el=>el.hidden),false);
  assert.equal(await page.locator('.objekt-kind-option[data-value="201Z"]').evaluate(el=>el.hidden),true);
  assert.equal(await page.locator('.objekt-kind-select').inputValue(),'전체');
  assert.ok(moreCalls.some(call=>call.class==='First'&&call.kind==='all'));

  moreCalls.length=0;
  await page.locator('#objekt-sort-toggle').click();
  const oldestWait=page.waitForResponse(res=>{try{const url=new URL(res.url());return url.pathname==='/cosmo/objekts/more'&&url.searchParams.get('sort')==='oldest';}catch{return false;}});
  await page.locator('#sort-menu [data-value="oldest"]').click();
  await oldestWait;
  assert.ok(moreCalls.some(call=>call.sort==='oldest'));

  moreCalls.length=0;
  await page.locator('#objekt-sort-toggle').click();
  const lastMember=page.locator('#sort-menu [data-value="last_member"]');
  await lastMember.waitFor();
  const hit=await lastMember.evaluate((el)=>{
    const box=el.getBoundingClientRect();
    const top=document.elementFromPoint(box.left+box.width/2,box.top+box.height/2);
    return {coveredBy:top&&!el.contains(top)&&top!==el?(top.id||top.className||top.tagName):'',open:el.closest('.objekt-filter')?.classList.contains('is-open')};
  });
  assert.equal(hit.coveredBy,'','마지막 멤버가 '+hit.coveredBy+'에 가려지면 안 된다');
  assert.equal(hit.open,true);
  const lastMemberWait=page.waitForResponse(res=>{try{const url=new URL(res.url());return url.pathname==='/cosmo/objekts/more'&&url.searchParams.get('sort')==='last_member';}catch{return false;}});
  await lastMember.click();
  await lastMemberWait;
  assert.ok(moreCalls.some(call=>call.sort==='last_member'));

  moreCalls.length=0;
  const searchWait=page.waitForResponse(res=>{try{const url=new URL(res.url());return url.pathname==='/cosmo/objekts/more'&&url.searchParams.get('search')==='서연';}catch{return false;}});
  await page.locator('input[name="search"]').fill('서연');
  await searchWait;
  await page.waitForFunction(()=>document.querySelector('[data-objekt-key="서연"]'));
  assert.ok(moreCalls.some(call=>call.search==='서연'));
  const unitCard = page.locator('[data-objekt-key="서연"]');
  assert.equal(await unitCard.getAttribute('data-member'), 'S1 x S20');
  assert.equal(await unitCard.locator('.objekt-member-name').textContent(), '윤서연 × 박시온');
  const unitMark = unitCard.locator('.objekt-member-logo--filled');
  assert.match(await unitMark.evaluate(el => getComputedStyle(el).maskImage), /\/objekt-member-logos\/clef\.png/);
  assert.equal(await unitMark.evaluate(el => getComputedStyle(el).backgroundImage),
    'linear-gradient(135deg, rgb(34, 174, 255), rgb(255, 66, 138))');

  console.log('PASS: 멤버·그룹·시즌·종류·검색어 변경 시 검색 버튼 없이 결과 갱신');
 }finally{await browser.close();}
})().catch(error=>{console.error(error);process.exit(1)});

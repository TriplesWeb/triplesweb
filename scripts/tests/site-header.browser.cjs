const fs=require('node:fs'),path=require('node:path'),assert=require('node:assert/strict');
const {chromium}=require('playwright');
const root=path.resolve(__dirname,'../..');
const alertsWithDrops={
 catalogSig:'sig-1',catalogCount:2,dropWindow:true,

 objekts:[
  {label:'Cream02 334Z 새 오브젝트 출시',href:'/cosmo/objekts?kind=334z',collectionId:'cc334',createdAt:'2026-12-26'},
  {label:'Cream02 336Z 새 오브젝트 출시',href:'/cosmo/objekts?kind=336z',collectionId:'cc336',createdAt:'2026-12-26'},
  {label:'Cream02 337Z 새 오브젝트 출시',href:'/cosmo/objekts?kind=337z',collectionId:'cc337',createdAt:'2026-12-26'},
  {label:'Cream02 335Z 새 오브젝트 출시',href:'/cosmo/objekts?kind=335z',collectionId:'cc335',createdAt:'2026-12-26'}
 ]
};
alertsWithDrops.today='2026-12-26';
alertsWithDrops.nextRefreshMs=600000;
alertsWithDrops.items=alertsWithDrops.objekts.slice(0,3).map(item=>({
 id:'2026-12-26:OBJEKT:'+item.collectionId,type:'OBJEKT',title:item.label,href:item.href,detail:'오브젝트 출시',imageUrl:'',color:'#8decd9'
}));
const richAlerts={
 catalogSig:'sig-rich',catalogCount:5,dropWindow:true,
 today:'2026-12-26',nextRefreshMs:600000,
 objekts:[alertsWithDrops.objekts[0]],
 items:[
  {id:'2026-12-26:BIRTHDAY:kaede',type:'BIRTHDAY',title:'카에데 생일',detail:'생일을 축하합니다',href:'/schedule?date=2026-12-26',imageUrl:'/images/artist/bite/9.png',color:'#ffc935'},
  {id:'2026-12-26:RELEASE:14',type:'RELEASE',title:'ASSEMBLE24',detail:'새 앨범 발매',href:'/about/albums/14',imageUrl:'/images/archive/folder-triples.png',color:'#a24870'},
  {id:'2026-12-26:CONCERT:18',type:'CONCERT',title:'2026 tripleS World Tour [ANDLESS]',detail:'시카고',href:'/info/events/18',imageUrl:'',color:'#275d9b'},
  {id:'2026-12-26:OBJEKT:cc334',type:'OBJEKT',title:'Cream02(CC) 334Z 새 오브젝트 출시',detail:'새 오브젝트 출시',href:'/cosmo/objekts?kind=334z',imageUrl:'/images/archive/folder-dimension.png',color:'#795ac8'},
  {id:'2026-12-26:ANNIVERSARY:aaa',type:'ANNIVERSARY',title:'AAA 기념일',detail:'유닛 기념일',href:'/schedule?date=2026-12-26',imageUrl:'/images/archive/unit-folders/27.png',color:'#c699d4'}
 ]
};
const emptyAlerts={today:'2026-12-26',nextRefreshMs:600000,items:[]};
const captureDir=process.env.SEARCH308_SCREENSHOTS;
(async()=>{
 let alertsPayload=alertsWithDrops;
 let failAlertsOnce=false;
 let failedAlertsRequests=0;
 let alertsRequests=0;
 const browser=await chromium.launch({headless:true,executablePath:process.env.CHROMIUM_PATH||(fs.existsSync('/usr/bin/chromium')?'/usr/bin/chromium':undefined),args:['--no-sandbox']});
 try{
  const page=await browser.newPage(); const errors=[]; const suggestionQueries=[]; page.on('pageerror',e=>errors.push(e.message));
  await page.clock.install({time:new Date('2026-12-26T12:00:00Z')});
  await page.addInitScript(()=>{
   window.alertsSettled=0;
   const fetch=window.fetch.bind(window);
   function markAlertsSettled(){
    // JSON 처리가 끝난 뒤의 태스크에서 화면 갱신과 finally까지 확인한다.
    const {port1,port2}=new MessageChannel();
    port1.onmessage=()=>{
     window.alertsSettled++;
     port1.close();
     port2.close();
    };
    port2.postMessage(null);
   }
   window.fetch=(...args)=>{
    const request=fetch(...args);
    if(args[0]!=='/api/site/alerts') return request;
    return request.then(response=>{
     if(!response.ok){
      markAlertsSettled();
      return response;
     }
     const json=response.json.bind(response);
     response.json=()=>{
      const body=json();
      body.then(markAlertsSettled,markAlertsSettled);
      return body;
     };
     return response;
    },error=>{
     markAlertsSettled();
     throw error;
    });
   };
  });
  async function waitForAlertsSettled(count){
   await page.waitForFunction(expected=>window.alertsSettled>=expected,count);
   assert.equal(await page.evaluate(()=>window.alertsSettled),count);
  }
  const isAlertsResponse=response=>new URL(response.url()).pathname==='/api/site/alerts';
  async function refreshAlerts(status,trigger){
   const settled=await page.evaluate(()=>window.alertsSettled);
   await Promise.all([
    page.waitForResponse(response=>isAlertsResponse(response)&&response.status()===status),
    trigger()
   ]);
   await waitForAlertsSettled(settled+1);
  }
  await page.route('**/*',async route=>{
   const url=new URL(route.request().url()); if(url.origin!=='https://header.test')return route.abort();
   if(url.pathname==='/api/search/suggest'){
    return route.fulfill({json:[{label:'카에데',type:'멤버',href:'/about/members?tab=member-9'}]});
   }
   if(url.pathname==='/cosmo/profiles/suggest'){
    const q=url.searchParams.get('q'); suggestionQueries.push(q);
    if(q==='old') await new Promise(resolve=>setTimeout(resolve,300));
    return route.fulfill({contentType:'application/json',body:JSON.stringify({items:q.startsWith('new')?['newwave','newday']:['oldname']})}).catch(()=>{});
   }
   if(url.pathname==='/api/site/alerts'){
    alertsRequests++;
    if(failAlertsOnce){
     failAlertsOnce=false;
     failedAlertsRequests++;
     return route.fulfill({status:503,contentType:'application/json',body:'{}'});
    }
    return route.fulfill({contentType:'application/json',body:JSON.stringify(alertsPayload)});
   }
   if(url.pathname==='/api/about/members/admin/status'){
    return route.fulfill({contentType:'application/json',body:JSON.stringify({configured:true,admin:false})});
   }
   if(url.pathname==='/'||url.pathname==='/home'){
    const fixture=url.pathname==='/home'?'header-home.html':'header-auth.html';
    let html=fs.readFileSync(path.join(root,'build/mobile-pages',fixture),'utf8')
      .replace(/<script\b[^>]*>[\s\S]*?<\/script>/g,'');
    html=html.replace('</head>','<style>main{min-height:1400px}</style></head>');
    // header.mustache already embeds site-header.js; strip then inject once so the menu toggle is not double-bound.
    html=html.replace('</body>','<script src="/js/about-admin-auth.js"></script><script src="/js/site-admin-controls.js"></script><script src="/js/site-header.js"></script><script src="/js/header-nickname-suggest.js"></script><script src="/js/header-site-search-suggest.js"></script><script src="/js/site-mobile.js"></script></body>');
    return route.fulfill({contentType:'text/html',body:html});
   }
   const file=path.resolve(root,'src/main/resources/static','.'+url.pathname);
   if(file.startsWith(path.join(root,'src/main/resources/static')+path.sep)&&fs.existsSync(file))return route.fulfill({path:file,contentType:url.pathname.endsWith('.css')?'text/css':url.pathname.endsWith('.js')?'application/javascript':undefined});
   return route.fulfill({status:404,body:''});
  });
  fs.mkdirSync('/tmp/objekt-ui',{recursive:true});
  for(const width of [320,360,390,1024,1040,1280,1440]){
   await page.setViewportSize({width,height:900});
   await page.goto('https://header.test/',{waitUntil:'load'});
   await page.evaluate(()=>new Promise(resolve=>requestAnimationFrame(()=>requestAnimationFrame(resolve))));
   await page.waitForFunction(()=>document.getElementById('siteAdminBtn')?.classList.contains('is-ready'));
   assert.equal(await page.evaluate(()=>document.documentElement.scrollWidth<=innerWidth),true,`header overflow ${width}`);
   const desktop=await page.locator('#navbar').evaluate(n=>getComputedStyle(n).display!=='none');
   const jump=page.locator('.header-objekt-jump');
   const barCosmo=page.locator('.header-cosmo-wrap [data-cosmo-id-open]');
   const barAlerts=page.locator('.header-alerts-wrap [data-alerts-open]');
   assert.equal(await jump.count(),1,`모든 페이지에 오브젝트 바로가기가 있다 ${width}`);
   assert.equal(await jump.getAttribute('href'),'/cosmo/objekts');
   assert.equal(await jump.getAttribute('aria-label'),'오브젝트');
   if(!desktop){
    assert.equal(await jump.isVisible(),true,`모바일 바에 Objekt 버튼 ${width}`);
    const labelShown=await page.locator('.header-objekt-jump__label').evaluate(n=>getComputedStyle(n).display!=='none');
    assert.equal(labelShown,width>=420,`Objekt 라벨은 420px 이상에서만 ${width}`);
    if(width<420){
      const tile=await jump.boundingBox();
      const bell=await barAlerts.boundingBox();
      assert.ok(tile&&bell,`Objekt·종 크기 ${width}`);
      for(const box of [tile,bell]){
        assert.ok(Math.abs(box.width-40)<=2&&Math.abs(box.height-40)<=2,`40px 타일 ${width} ${box.width}x${box.height}`);
      }
    }
    const admin=page.locator('#siteAdminBtn');
    const jumpBox=await jump.boundingBox();
    const adminBox=await admin.boundingBox();
    const alertsBox=await barAlerts.boundingBox();
    assert.equal(await admin.isVisible(),true,`모바일 바에 관리자 로그인 버튼 ${width}`);
    assert.equal(await admin.getAttribute('aria-label'),'관리자 로그인');
    assert.ok(adminBox&&jumpBox&&adminBox.x+adminBox.width<=jumpBox.x+1,`관리자가 Objekt 왼쪽 ${width}`);
    assert.ok(Math.abs(adminBox.height-40)<=2,`관리자 40px 타일 ${width} ${adminBox.height}`);
    assert.ok(jumpBox&&alertsBox&&jumpBox.x+jumpBox.width<=alertsBox.x+1,`Objekt가 종 왼쪽 ${width}`);
    await admin.click();
    await page.waitForFunction(()=>document.getElementById('siteAdminLoginModal')?.classList.contains('is-open'));
    assert.equal(await page.locator('#siteAdminLoginTitle').isVisible(),true,`모바일 헤더 관리자 로그인 모달 ${width}`);
    await page.keyboard.press('Escape');
    await page.waitForFunction(()=>!document.getElementById('siteAdminLoginModal')?.classList.contains('is-open'));
    assert.equal(await page.locator('[data-header-search-open]').isVisible(),false,`모바일 헤더 돋보기는 없다 ${width}`);
    assert.equal(await page.locator('[data-header-search]').evaluate(n=>getComputedStyle(n).display==='none'),true,`모바일 헤더 검색칸 숨김 ${width}`);
    assert.equal(await barCosmo.isVisible(),false,`모바일 바에서 코스모 아이콘 숨김 ${width}`);
    assert.equal(await barAlerts.isVisible(),true,`모바일 종 ${width}`);
    assert.equal(await page.locator('#mobile-menu-btn').isVisible(),true,`모바일 햄버거 ${width}`);
    assert.equal(await page.locator('#mobile-menu .mobile-shortcut').count(),0,`전체 메뉴에 원형 바로가기 없음 ${width}`);
    await barAlerts.click();
    await page.locator('#site-alerts-title').waitFor({state:'visible'});
    await page.getByText(alertsWithDrops.items[0].title,{exact:true}).waitFor();
    assert.equal(await page.locator('#site-alerts-title').textContent(),'오늘의 알림');
    assert.equal(await page.locator('[data-alerts-panel]').getAttribute('aria-labelledby'),'site-alerts-title');
    assert.equal(await page.locator('[data-alerts-panel] h2').count(),0,'알림 패널 제목은 h2를 쓰지 않는다');
    assert.equal(await page.getByText('Cream02 334Z 새 오브젝트 출시').isVisible(),true);
    assert.equal(await page.getByText('Cream02 336Z 새 오브젝트 출시').isVisible(),true);
    assert.equal(await page.getByText('Cream02 337Z 새 오브젝트 출시').isVisible(),true);
    assert.equal(await page.getByText('Cream02 335Z 새 오브젝트 출시').count(),0);
    assert.equal(await page.locator('.site-header-popover__title').filter({hasText:'알림'}).count(),0);
    assert.equal(await page.locator('[data-alerts-panel] a[href*="/article/notice"]').count(),0);
    await page.keyboard.press('Escape');
    await page.waitForFunction(()=>document.querySelector('[data-alerts-panel]').hidden);
    await page.locator('#mobile-menu-btn').click();
    await page.waitForFunction(()=>!document.getElementById('mobile-menu').classList.contains('hidden'));
    assert.equal(await page.locator('#mobile-menu').evaluate(n=>getComputedStyle(n).display!=='none'),true);
    const mobileSearch = page.locator('#mobile-menu form[action="/search"]');
    const mobileSearchInput = mobileSearch.getByRole('combobox');
    assert.equal(await mobileSearchInput.isVisible(),true,`전체 메뉴 검색 ${width}`);
    await mobileSearchInput.fill('카에');
    await mobileSearch.getByRole('option', {name:'카에데 · 멤버'}).waitFor();
    assert.equal(await page.evaluate(()=>document.documentElement.scrollWidth<=innerWidth),true);
    await mobileSearchInput.press('Escape');
    await mobileSearch.getByRole('listbox').waitFor({state:'hidden'});
    await mobileSearchInput.fill('');
    assert.equal(await page.locator('#mobile-menu .mobile-menu-brand').count(),0,`전체 메뉴에 로고 없음 ${width}`);
    assert.equal(await page.locator('#mobile-menu img[alt="tripleS"]').count(),0,`전체 메뉴에 워드마크 없음 ${width}`);
    assert.equal(await page.locator('#siteAdminMobileBtn').count(),0,`전체 메뉴에 관리자 버튼 없음 ${width}`);
    const cosmoToggle=page.locator('.mobile-nav-toggle').filter({hasText:'코스모'});
    await cosmoToggle.click();
    assert.equal(await page.locator('.mobile-nav-panel a[href="/cosmo/trade"]').first().isVisible(),true);
    assert.equal(await page.locator('.mobile-nav-panel summary').count(),0);
    assert.equal(await page.locator('a[href="/community"]').count(),0);
    await page.screenshot({timeout:10000,animations:'disabled',path:`/tmp/objekt-ui/flat-menu-chromium-${width}.png`}).catch(error=>console.warn(`[preview] chromium ${width}px screenshot skipped: ${error.message}`));
    assert.equal(await page.locator('.mobile-account a[href="/account"]').isVisible(),true);
    assert.equal(await page.locator('[data-mobile-menu-close]').count(),0,`전체 메뉴에 닫기 버튼 없음 ${width}`);
    await page.locator('#mobile-menu-btn').click();
    await page.waitForFunction(()=>document.getElementById('mobile-menu').classList.contains('hidden'));
    await page.screenshot({timeout:10000,animations:'disabled',path:`/tmp/objekt-ui/header-chromium-${width}.png`,fullPage:false}).catch(error=>console.warn(`[preview] chromium ${width}px screenshot skipped: ${error.message}`));
   }else{
    const labels=await page.locator('#navbar > a.nav-item-link, #navbar > .relative > button.nav-item-link').evaluateAll(nodes=>
      nodes.map(n=>n.childNodes[0]?.textContent?.trim() || n.textContent.replace(/expand_more/g,'').trim())
    );
    assert.deepEqual(labels,['About 트리플에스','코스모','미디어','정보','일정']);
    const schedule=page.locator('#navbar > a.nav-item-link').filter({hasText:/^일정$/});
    const scheduleBox=await schedule.boundingBox();
    const jumpBox=await jump.boundingBox();
    const searchBox=await page.locator('[data-header-search]').boundingBox();
    const cosmoIdBox=await barCosmo.boundingBox();
    const alertsBox=await barAlerts.boundingBox();
    assert.equal(await jump.isVisible(),true,`데스크톱 Objekt 필 ${width}`);
    assert.equal(await page.locator('.header-objekt-jump__label').evaluate(n=>n.textContent.trim()),'Objekt');
    assert.equal(await page.locator('.header-objekt-jump__label').evaluate(n=>getComputedStyle(n).display!=='none'),true,`PC에서 Objekt 라벨 ${width}`);
    assert.ok(jumpBox&&alertsBox&&Math.abs(jumpBox.height-alertsBox.height)<=2,`Objekt 버튼 높이가 종과 같다 ${width}`);
    const labelBox=await page.locator('.header-objekt-jump__label').boundingBox();
    const cardBox=await page.locator('.header-objekt-jump__cards').boundingBox();
    assert.ok(labelBox&&cardBox&&jumpBox&&cardBox.x>=jumpBox.x-1&&labelBox.x+labelBox.width<=jumpBox.x+jumpBox.width+1,`아이콘과 글자가 한 버튼 안 ${width}`);
    const caret=page.locator('#navbar .group .nav-caret').first();
    assert.equal(await caret.evaluate(n=>getComputedStyle(n).display!=='none'),true,`PC 캐럿 ${width}`);
    const searchForm=page.locator('[data-header-search]');
    assert.equal(await searchForm.locator('[data-header-search-input]').getAttribute('placeholder'),'검색',`검색 placeholder ${width}`);
    const searchBoxForHit=await searchForm.boundingBox();
    const desktopSearchInput=searchForm.getByRole('combobox');
    await desktopSearchInput.fill('카에');
    await searchForm.getByRole('option', {name:'카에데 · 멤버'}).waitFor();
    assert.equal((await searchForm.boundingBox()).height,searchBoxForHit.height);
    assert.equal(await page.evaluate(()=>document.documentElement.scrollWidth<=innerWidth),true);
    await desktopSearchInput.press('Escape');
    await searchForm.getByRole('listbox').waitFor({state:'hidden'});
    await desktopSearchInput.fill('');
    const submitBox=await searchForm.locator('.site-header-search__submit').boundingBox();
    assert.ok(searchBoxForHit&&submitBox&&Math.abs(submitBox.height-searchBoxForHit.height)<=1,`돋보기 클릭 높이가 알약과 같다 ${width}`);
    const headerInput=searchForm.locator('[data-header-search-input]');
    await headerInput.fill('jQuery');
    const inputBox=await headerInput.boundingBox();
    const inputStyle=await headerInput.evaluate(n=>({paddingLeft:parseFloat(getComputedStyle(n).paddingLeft),radius:getComputedStyle(n).borderTopLeftRadius}));
    assert.ok(inputBox&&submitBox&&inputBox.x+inputStyle.paddingLeft>submitBox.x+submitBox.width,`첫 글자가 돋보기와 겹치지 않는다 ${width}`);
    assert.ok(inputStyle.paddingLeft>=2&&inputStyle.radius==='0px',`왼쪽으로 뻗는 글자도 잘리지 않는다 ${width}`);
    assert.equal(await headerInput.inputValue(),'jQuery');
    assert.ok(scheduleBox&&jumpBox&&jumpBox.x>=scheduleBox.x+scheduleBox.width-1,`오브젝트 아이콘이 일정 오른쪽 ${width}`);
    assert.ok(scheduleBox&&searchBox&&scheduleBox.x+scheduleBox.width<=searchBox.x+2,`일정이 검색과 겹치지 않는다 ${width}`);
    assert.ok(searchBox&&cosmoIdBox&&searchBox.x+searchBox.width<=cosmoIdBox.x+1,`검색칸이 코스모 왼쪽 ${width}`);
    assert.ok(cosmoIdBox&&jumpBox&&cosmoIdBox.x+cosmoIdBox.width<=jumpBox.x+1,`코스모 아이디가 오브젝트 바로가기 왼쪽 ${width}`);
    assert.ok(jumpBox&&alertsBox&&jumpBox.x+jumpBox.width<=alertsBox.x+1,`Objekt 필이 종 왼쪽 ${width}`);
    if(width>=1280){
      assert.ok(searchBox.width>=180,`검색 알약이 너무 좁지 않다 ${width} ${searchBox.width}`);
      assert.ok(searchBox.width<=280,`검색칸이 네비까지 붙지 않는다 ${width} ${searchBox.width}`);
      assert.ok(searchBox.x>=scheduleBox.x+scheduleBox.width+24,`일정과 검색 사이 여백 ${width}`);
    }
    assert.equal(await page.locator('#navbar').evaluate(n=>!!n.parentElement.querySelector('.header-objekt-jump')),false,`오브젝트 아이콘이 로고·네비 div 밖 ${width}`);
    assert.ok(await jump.evaluate(n=>n.closest('.ml-auto')!=null),`오브젝트 아이콘이 우측 도구 줄 ${width}`);
    const logoBox=await page.locator('.header-brand-cluster').boundingBox();
    const aboutBox=await page.locator('#navbar > .relative > button.nav-item-link').filter({hasText:'About'}).boundingBox();
    assert.ok(logoBox&&aboutBox&&aboutBox.x>=logoBox.x+logoBox.width+20,`About이 로고에서 떨어져 있다 ${width}`);
    const cosmo=page.locator('#navbar .relative').filter({has:page.locator('button',{hasText:'코스모'})});
    // 1024~1040px에서는 우측 계정/검색이 네비를 가려 :hover가 안 붙을 수 있음 — 넓은 폭에서 hover, 그 외는 패널만 연다.
    await cosmo.hover();
    await cosmo.locator('a[href="/cosmo/trade"]').first().waitFor({state:'visible',timeout:2000});
    assert.equal(await cosmo.locator('a[href="/cosmo/trade"]').first().isVisible(),true);
    assert.equal(await cosmo.locator('a[href="/cosmo/collection"]').isVisible(),true);
    assert.equal(await cosmo.locator('a[href="/cosmo/objekts/transfers"]').count(),0);
    assert.equal(await barCosmo.isVisible(),true,`데스크톱 코스모 아이디 ${width}`);
    assert.equal(await barAlerts.isVisible(),true,`데스크톱 종 ${width}`);
    if(width===1280){
      await page.evaluate(()=>localStorage.setItem('cosmo-nickname-recents',JSON.stringify(['ottomagic','newwave'])));
      await barCosmo.click();
      assert.equal(await page.getByText('내 아이디로 보기').count(),0);
      assert.equal(await page.getByText('ottomagic').count(),0);
      assert.equal(await page.getByText('최근 검색 삭제').count(),0);
      const nickname=page.locator('[data-cosmo-id-input]');
      const suggestions=page.locator('#site-cosmo-id-suggest');
      await nickname.fill('ne');
      await page.waitForTimeout(250);
      assert.equal(suggestionQueries.length,0,'3글자 미만은 추천 요청을 보내지 않는다');
      await nickname.fill('old');
      await page.waitForTimeout(220);
      await nickname.fill('new');
      await page.waitForFunction(()=>document.querySelectorAll('#site-cosmo-id-suggest [role=option]').length===2);
      await page.waitForTimeout(350);
      assert.deepEqual(await suggestions.locator('[role=option]').allTextContents(),['newwave','newday'],'오래된 응답이 최신 추천을 덮지 않는다');
      assert.equal(await nickname.getAttribute('aria-expanded'),'true');
      await nickname.press('ArrowDown');
      assert.equal(await nickname.getAttribute('aria-activedescendant'),'site-cosmo-id-option-0');
      await nickname.press('Escape');
      assert.equal(await suggestions.isHidden(),true,'Escape로 추천만 닫는다');
      assert.equal(await page.locator('[data-cosmo-id-panel]').isVisible(),true);
      await nickname.fill('neww');
      await page.waitForFunction(()=>!document.getElementById('site-cosmo-id-suggest').hidden);
      await page.route('**/cosmo/profiles/*/collection', route => route.fulfill({status: 204}));
      const keyboardRequest = page.waitForRequest('**/cosmo/profiles/newwave/collection');
      await nickname.press('ArrowDown');
      await nickname.press('Enter');
      await keyboardRequest;
      await nickname.fill('new');
      await page.waitForFunction(()=>document.querySelectorAll('#site-cosmo-id-suggest [role=option]').length===2);
      const clickRequest = page.waitForRequest('**/cosmo/profiles/newday/collection');
      await suggestions.getByRole('option',{name:'newday'}).click();
      await clickRequest;
      await page.keyboard.press('Escape');
    }
    assert.equal(await page.locator('#siteAdminBtn').isVisible(),true,`PC 관리자 로그인 버튼 ${width}`);
    assert.equal(await page.locator('#siteAdminBtn').getAttribute('aria-label'),'관리자 로그인');
    assert.ok(await page.locator('#top-header').evaluate(n=>n.getBoundingClientRect().height)<=66, 'main처럼 한 줄 헤더 유지');
    const search=page.locator('[data-header-search]');
    assert.equal(await search.locator('[data-header-search-input]').isVisible(),true,`데스크톱 검색 입력칸 ${width}`);
    assert.equal(await page.locator('[data-header-search-open]').evaluate(n=>getComputedStyle(n).display==='none'),true,`데스크톱은 검색 토글이 숨겨진다 ${width}`);
    assert.ok(await search.locator('[data-header-search-input]').evaluate(n=>getComputedStyle(n).opacity==='1'));
    // 100px 이하에서는 sticky를 유지하고, 이후 방향에 따라 숨김과 표시를 전환한다.
    assert.equal(await page.locator('#top-header').evaluate(n=>getComputedStyle(n).position==='sticky'),true);
    await page.evaluate(()=>window.scrollTo(0,80));
    await page.waitForFunction(()=>document.getElementById('top-header').getBoundingClientRect().top>=-0.5,null,{timeout:3000});
    await page.evaluate(()=>window.scrollTo(0,200));
    await page.waitForFunction(()=>{
      const header=document.getElementById('top-header');
      const box=header.getBoundingClientRect();
      return header.style.transform==='translateY(-100%)' && box.bottom<=1;
    },null,{timeout:3000});
    await page.evaluate(()=>window.scrollTo(0,100));
    await page.waitForFunction(()=>{
      const header=document.getElementById('top-header');
      return header.style.transform==='translateY(0px)' && header.getBoundingClientRect().top>=-0.5;
    },null,{timeout:3000});
    await page.screenshot({timeout:10000,animations:'disabled',path:`/tmp/objekt-ui/header-chromium-${width}.png`,fullPage:false}).catch(error=>console.warn(`[preview] chromium ${width}px screenshot skipped: ${error.message}`));
   }
  }
  for(const width of [320,390,1024]){
    await page.setViewportSize({width,height:900});
    await page.goto('https://header.test/home',{waitUntil:'load'});
    const homeJump=page.locator('.header-objekt-jump');
    assert.equal(await homeJump.getAttribute('href'),'/cosmo/objekts');
    assert.equal(await homeJump.isVisible(),true,`홈 오브젝트 바로가기 ${width}`);
    assert.equal(await page.evaluate(()=>document.documentElement.scrollWidth<=innerWidth),true,`home header overflow ${width}`);
  }
  alertsPayload=emptyAlerts;
  await page.setViewportSize({width:390,height:900});
  await page.goto('https://header.test/',{waitUntil:'load'});
  await waitForAlertsSettled(1);
  await page.evaluate(()=>localStorage.removeItem('site-alerts-read-ids'));
  await page.locator('.header-alerts-wrap [data-alerts-open]').click();
  await page.locator('[data-alerts-panel] [data-alerts-body]').waitFor();
  assert.equal(await page.getByText('오브젝트 드롭시간입니다').count(),0);
  assert.equal(await page.getByText('오늘 새 알림이 없습니다.').isVisible(),true);
  assert.equal(await page.locator('.site-header-popover__title').filter({hasText:'알림'}).count(),0);
  assert.equal(await page.locator('[data-alerts-panel] a[href*="/article/notice"]').count(),0);
  await page.evaluate(()=>localStorage.removeItem('site-alerts-read-ids'));
  // 이전 문서를 내린 뒤에 다음 응답 데이터를 설정한다.
  await page.goto('about:blank');
  await page.clock.pauseAt(new Date('2026-12-26T14:50:25Z'));
  alertsPayload={...richAlerts,nextRefreshMs:600000};
  await page.goto('https://header.test/');
  await waitForAlertsSettled(1);
  const bell=page.locator('.header-alerts-wrap [data-alerts-open]');
  await page.waitForFunction(()=>document.querySelector('[data-alerts-open]').getAttribute('aria-label')==='알림, 새 알림 5개');

  // 1) 다른 탭에서 읽은 알림이 storage 이벤트로 배지에 반영되고, 폴링 저장 시 덮어쓰지 않는다.
  await page.evaluate(()=>{
   const next=['2026-12-26:BIRTHDAY:kaede'];
   localStorage.setItem('site-alerts-read-ids',JSON.stringify(next));
   window.dispatchEvent(new StorageEvent('storage',{key:'site-alerts-read-ids',newValue:JSON.stringify(next)}));
  });
  await page.waitForFunction(()=>document.querySelector('[data-alerts-open]').getAttribute('aria-label')==='알림, 새 알림 4개');

  await bell.click();
  await page.locator('[data-alerts-date]').waitFor();
  assert.equal(await page.locator('[data-alerts-date]').textContent(),'12월 26일 토');
  assert.equal(await page.locator('.site-alerts-new__dot').count(),4,'새 알림 점은 아직 읽지 않은 4개에만 보인다');
  assert.equal(await page.locator('[data-alerts-panel] img[src="/images/artist/bite/9.png"]').count(),1,'생일 멤버 얼굴 표시');
  assert.equal(await page.locator('[data-alerts-panel] img[src="/images/archive/unit-folders/27.png"]').count(),1,'유닛 기념일 사진 표시');
  assert.equal(await bell.getAttribute('aria-label'),'알림');
  assert.deepEqual((await page.evaluate(()=>JSON.parse(localStorage.getItem('site-alerts-read-ids')))).sort(),
   ['2026-12-26:ANNIVERSARY:aaa','2026-12-26:BIRTHDAY:kaede','2026-12-26:CONCERT:18','2026-12-26:OBJEKT:cc334','2026-12-26:RELEASE:14']);
  if(captureDir){
   fs.mkdirSync(captureDir,{recursive:true});
   for(const width of [390,1440]){
    await page.setViewportSize({width,height:900});
    await page.screenshot({path:path.join(captureDir,'알림-'+width+'.png')});
   }
  }
  await page.keyboard.press('Escape');

  // 2) 한 자료(앨범)가 잠깐 누락되어도 오늘 날짜 읽음 id는 지워지지 않는다.
  // 다음 자정 예약이 5분 주기 폴링보다 먼저 실행되도록 한다.
  alertsPayload={...richAlerts,nextRefreshMs:280000,items:richAlerts.items.filter(i=>i.type!=='RELEASE')};
  await page.evaluate(()=>{
   const fromOtherTab=JSON.parse(localStorage.getItem('site-alerts-read-ids')||'[]');
   fromOtherTab.push('2026-12-26:EVENT:other-tab','2026-12-25:EVENT:expired');
   localStorage.setItem('site-alerts-read-ids',JSON.stringify(fromOtherTab));
  });
  await refreshAlerts(200,()=>page.clock.fastForward(300001));
  // 응답 적용으로 어제 읽음이 정리될 때까지 기다린다.
  await page.waitForFunction(()=>{
   const ids=JSON.parse(localStorage.getItem('site-alerts-read-ids'));
   return Array.isArray(ids)&&!ids.includes('2026-12-25:EVENT:expired');
  });
  const retainedAfterPartial=await page.evaluate(()=>JSON.parse(localStorage.getItem('site-alerts-read-ids')));
  assert.ok(retainedAfterPartial.includes('2026-12-26:RELEASE:14'),'잠깐 실패한 오늘 알림의 읽음이 유지된다');
  assert.ok(retainedAfterPartial.includes('2026-12-26:EVENT:other-tab'),'다른 탭이 저장한 읽음이 합쳐져 유지된다');

  // 3) 자정 예약 fetch가 실패해도 다음 복귀/확인에서 새 날짜 알림을 반드시 가져온다.
  alertsPayload={today:'2026-12-27',nextRefreshMs:86400000,items:[
   {id:'2026-12-27:RELEASE:1',type:'RELEASE',title:'자정 앨범',detail:'새 앨범 발매',href:'/about/albums/1',imageUrl:'',color:'#a24870'}
  ]};
  failAlertsOnce=true;
  await refreshAlerts(503,()=>page.clock.fastForward(286000));
  assert.equal(failedAlertsRequests,1,'자정 예약 요청은 한 번만 503으로 실패한다');
  // 자정 예약 요청이 503으로 실패한 뒤, 화면 복귀(visibilitychange)에서 날짜 변화로 즉시 재시도한다.
  const requestsBeforeVisible=alertsRequests;
  await refreshAlerts(200,()=>page.evaluate(()=>{
    Object.defineProperty(document,'hidden',{configurable:true,value:false});
    document.dispatchEvent(new Event('visibilitychange'));
  }));
  await page.waitForFunction(()=>document.querySelector('[data-alerts-open]').getAttribute('aria-label')==='알림, 새 알림 1개');
  assert.equal(alertsRequests,requestsBeforeVisible+1,'화면에 한 번 복귀하면 알림을 한 번 재조회한다');
  await bell.click();
  await page.getByText('자정 앨범',{exact:true}).waitFor();
  assert.equal(await page.locator('[data-alerts-date]').textContent(),'12월 27일 일');
  assert.deepEqual(await page.evaluate(()=>JSON.parse(localStorage.getItem('site-alerts-read-ids'))),['2026-12-27:RELEASE:1']);
  await page.keyboard.press('Escape');

  // 4) 화면이 숨겨져 있는 동안 자정을 넘기면 복귀 시 즉시 새 날짜 알림으로 갱신된다.
  await page.evaluate(()=>Object.defineProperty(document,'hidden',{configurable:true,value:true}));
  alertsPayload={today:'2026-12-28',nextRefreshMs:86400000,items:[
   {id:'2026-12-28:OBJEKT:drop1',type:'OBJEKT',title:'숨김 후 자정 드롭',detail:'새 오브젝트 출시',href:'/cosmo/objekts',imageUrl:'',color:'#795ac8'}
  ]};
  const requestsBeforeHidden=alertsRequests;
  await page.clock.fastForward(86405000);
  assert.equal(alertsRequests,requestsBeforeHidden,'화면이 숨겨진 동안 알림을 조회하지 않는다');
  await refreshAlerts(200,()=>page.evaluate(()=>{
   Object.defineProperty(document,'hidden',{configurable:true,value:false});
   document.dispatchEvent(new Event('visibilitychange'));
  }));
  await page.waitForFunction(()=>document.querySelector('[data-alerts-open]').getAttribute('aria-label')==='알림, 새 알림 1개');
  await bell.click();
  await page.getByText('숨김 후 자정 드롭',{exact:true}).waitFor();
  assert.equal(await page.locator('.site-alerts-new').count(),1);
  assert.deepEqual(errors,[]);console.log('PASS: chromium header 320/360/390/1024/1040/1280/1440px, keyboard, navigation, community removed, outside click, search, alerts, cosmo id');
 }finally{await browser.close();}
})().catch(error=>{console.error(error);process.exit(1)});

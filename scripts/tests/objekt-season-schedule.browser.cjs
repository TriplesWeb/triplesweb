const fs=require('node:fs'),path=require('node:path'),assert=require('node:assert/strict');
const {chromium}=require('playwright');
const base=path.resolve(__dirname,'../..'),staticRoot=path.join(base,'src/main/resources/static');
const urls={
 calendar:'https://cdn.jsdelivr.net/npm/fullcalendar@6.1.10/index.global.min.js'
};
(async()=>{
 const libraries={};
 await Promise.all(Object.entries(urls).map(async([key,url])=>{
   const response=await fetch(url,{signal:AbortSignal.timeout(30000)});
   assert.ok(response.ok,'검사 라이브러리 다운로드: '+key);libraries[url]=await response.text();
 }));
 const browser=await chromium.launch({headless:true,executablePath:process.env.CHROMIUM_PATH||undefined,args:['--no-sandbox']});
 try{
  const page=await browser.newPage({viewport:{width:1280,height:900}});
  await page.addInitScript(()=>{window.tailwind={};});
   const posts=[], pageErrors=[];
   const decorations = [], decorationPosts = [];
   const scheduleUpdates = new Map(), scheduleRanges = [];
   let modalEvents = [];
   const decorationDate = new Date().toISOString().slice(0, 8) + '10';
  page.on('pageerror',error=>pageErrors.push(error.message));
  await page.context().addCookies([{name:'XSRF-TOKEN',value:'fixture-csrf',domain:'filters.test',path:'/'}]);
  await page.route('**/*',async route=>{
   const request=route.request(),url=new URL(request.url());
   if(libraries[request.url()])return route.fulfill({body:libraries[request.url()],contentType:request.url().endsWith('.css')?'text/css':'application/javascript'});
   if(url.origin!=='https://filters.test')return route.fulfill({body:'',contentType:url.pathname.endsWith('.css')?'text/css':'application/javascript'});
   if(/\.(png|jpe?g|webp|gif)$/i.test(url.pathname)){
    return route.fulfill({contentType:'image/png',body:Buffer.from('iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mP8z8BQDwAEhQGAhKmMIQAAAABJRU5ErkJggg==','base64')});
   }
   if(url.pathname==='/api/about/members/admin/status')return route.fulfill({json:{configured:true,admin:true}});
    if(url.pathname==='/api/schedule/decorations/birthdays')return route.fulfill({status:503});
    if(url.pathname==='/api/schedule/decorations/events'){
     const start=url.searchParams.get('start'), end=url.searchParams.get('end');
     return route.fulfill({json:decorations.filter(item=>item.eventDate>=start&&item.eventDate<=end).map(item=>({
      ...item,
      id:'decoration-'+item.id+'-'+item.eventDate.slice(0,4),
      start:item.eventDate,
      repeatYearly:false,
      categoryLabel:item.kind==='UNIT'?'유닛':'기념일'
     }))});
    }
    if(url.pathname==='/api/schedule/events'){
     const start=url.searchParams.get('start'),end=url.searchParams.get('end');
     scheduleRanges.push({start,end});
     const fixture=fs.readFileSync(path.join(base,'build/filter-pages/schedule.html'),'utf8');
     const initial=JSON.parse(fixture.match(/const injectedEvents = (\[.*\]);/)[1]);
     const events=new Map(initial.map(item=>[item.id,item]));
     scheduleUpdates.forEach((item,id)=>events.set(id,item));
     return route.fulfill({json:[...events.values()].filter(item=>item.start<end&&(item.end?item.end>start:item.start>=start))});
    }
    if(url.pathname==='/api/schedule/decorations'){
     if(request.method()==='POST'){
      decorationPosts.push(request.headers());
      const saved={id:1,title:'테스트 유닛 스티커',kind:'UNIT',eventDate:decorationDate,color:'#00f5d4'};
      decorations.push(saved);
      return route.fulfill({json:saved});
     }
     return route.fulfill({json:decorations});
    }
   if(request.method()==='POST'&&(url.pathname==='/schedule'||url.pathname==='/schedule/42/edit')){
    const params=new URLSearchParams(request.postData());posts.push({params,headers:request.headers()});
    const category=params.get('category'),title=params.get('title'),start=params.get('start')||params.get('startDate');
    const color=category==='ANNIVERSARY'?'#22aeff':'#f87171',categoryLabel=category==='ANNIVERSARY'?'기념일':'발매';
    const saved={id:posts.length===3?'43':'42',title,displayTitle:(category==='ANNIVERSARY'?'🎂 ':'')+title,start,end:null,rawEnd:null,artistNames:'윤서연',category,categoryLabel,color,description:params.get('description')||''};
    scheduleUpdates.set(saved.id,saved);
    return route.fulfill({json:saved});
   }
   if(url.pathname.startsWith('/fixture/')){
    const name=url.pathname.slice('/fixture/'.length);
    if(name==='native')return route.fulfill({contentType:'text/html',body:'<!doctype html><html><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1"><link rel="stylesheet" href="/css/season-filters.css"><script defer src="/js/season-filters.js"></script></head><body style="margin:16px;background:#101216;color:white"><form><div class="tr-facets"><div class="objekt-filter"><select data-season aria-label="시즌 필터"><option value="">전체</option><option>Atom01</option><option>Binary01</option></select></div></div><button type="reset">초기화</button><output></output></form><script>document.querySelector("select").addEventListener("change",event=>document.querySelector("output").textContent=event.target.value);</script></body></html>'});
    const file=name==='schedule'?path.join(base,'build/filter-pages/schedule.html'):path.join(base,'build/mobile-pages','cosmo_'+name+'.mustache.html');
    let body = fs.readFileSync(file, 'utf8');
    if (name === 'schedule' && modalEvents.length) {
     body = body.replace(/const injectedEvents = \[.*\];/, 'const injectedEvents = ' + JSON.stringify(modalEvents) + ';');
    }
    return route.fulfill({contentType:'text/html',body});
   }
   const file=path.resolve(staticRoot,'.'+url.pathname);
   if(file.startsWith(staticRoot+path.sep)&&fs.existsSync(file)&&fs.statSync(file).isFile())
    return route.fulfill({path:file,contentType:url.pathname.endsWith('.js')?'application/javascript':url.pathname.endsWith('.css')?'text/css':undefined});
   if(url.pathname.startsWith('/api/')||url.pathname.includes('objekt-options'))return route.fulfill({json:{items:[],objekts:[],hasMore:false}});
   return route.fulfill({status:404,body:''});
  });
  for(const name of ['objekt','collection']){
   await page.setViewportSize({width:1280,height:900});
   await page.goto('https://filters.test/fixture/'+name);
   assert.equal(await page.locator('.season-quick-filters:visible').count(),0,'시즌 버튼은 열었을 때만 표시');
   const kindInput=page.locator(name==='objekt'?'#objekt-kind-input':'#collection-kind-select');
   assert.equal(await kindInput.inputValue(),'전체',name+' 종류 기본 표시는 전체');
   assert.match(await kindInput.evaluate(el=>getComputedStyle(el).fontFamily),/Pretendard/i,name+' 종류 입력 사이트 폰트');
   const kindOption=page.locator(name==='objekt'?'#kind-menu .objekt-kind-option':'#collection-kind-menu .objekt-kind-option').first();
   assert.match(await kindOption.evaluate(el=>getComputedStyle(el).fontFamily),/Pretendard/i,name+' 종류 목록 사이트 폰트');
   const seasonToggle=page.locator(name==='objekt'?'#season-toggle':'#collection-season-toggle');
   assert.equal(await seasonToggle.getAttribute('aria-expanded'),'false',name+' 시즌 토글 aria-expanded 기본값');
   assert.equal(await seasonToggle.getAttribute('aria-controls'),name==='objekt'?'season-menu':'collection-season-menu',name+' 시즌 토글 aria-controls');
   await seasonToggle.click();
   assert.equal(await seasonToggle.getAttribute('aria-expanded'),'true',name+' 시즌 열림 aria-expanded');
   const row=page.getByRole('group',{name:'시즌 선택',exact:true});
   const chip=(value)=>row.locator(`.season-chip:has(input.season-checkbox[value="${value}"])`);
   await chip('Atom01').waitFor({timeout:10000}).catch(async error=>{
    console.log('시즌 칩 진단',name,JSON.stringify(await page.evaluate(()=>({
      api:typeof window.SeasonChips,
      source:[...document.querySelectorAll('.season-checkbox')].map(el=>({value:el.value,parent:el.closest('.objekt-dropdown-menu')?.id,chip:el.closest('.season-chip')?.className})),
      rows:[...document.querySelectorAll('.season-quick-filters')].map(el=>el.outerHTML),
      assets:[...document.scripts].map(el=>el.src).filter(src=>src.includes('season'))
    }))),JSON.stringify(pageErrors));
    throw error;
   });
   assert.equal(await page.locator('.season-native-options').count(),0,'체크박스 미러 컨테이너 없음');
   assert.equal(await row.locator('.season-chip-list').evaluate(el=>getComputedStyle(el).flexWrap),'wrap',name+' 웹에서 시즌 전체 펼침');
   assert.equal(await row.locator('.season-chip-list').evaluate(el=>el.scrollWidth<=el.clientWidth),true,name+' 웹 가로 스크롤 없음');
   const atom=chip('Atom01'),binary=chip('Binary01');
   assert.notEqual(await atom.evaluate(el=>getComputedStyle(el).borderColor),await binary.evaluate(el=>getComputedStyle(el).borderColor));
   await atom.click();await binary.click();
   assert.equal(await page.locator('input.season-checkbox[value="Atom01"]').first().isChecked(),true);
   assert.equal(await page.locator('input.season-checkbox[value="Binary01"]').first().isChecked(),true);
   assert.equal(await atom.evaluate(el=>el.matches(':has(input:checked)')),true);
   await chip('all').click();
   assert.equal(await page.locator('input.season-checkbox[value="Atom01"]').first().isChecked(),false);
   const input=page.locator('input.season-checkbox[value="Cream02"]').first();
   await input.evaluate(el=>{el.checked=true;el.dispatchEvent(new Event('change',{bubbles:true}));});
   assert.equal(await chip('Cream02').evaluate(el=>el.matches(':has(input:checked)')),true);
   const creamChip=chip('Cream02');
   const creamColor=await creamChip.evaluate(el=>getComputedStyle(el).borderTopColor);
   const badge=page.locator(name==='objekt'?'.objekt-card-season':'.collection-card-season').filter({hasText:'Cream02'}).first();
   assert.equal(await badge.count(),1,name+' 카드에 Cream02 뱃지');
   assert.equal(await badge.evaluate(el=>getComputedStyle(el).backgroundColor),creamColor,name+' 카드 시즌 색이 드롭다운과 같음');
   await page.setViewportSize({width:390,height:844});
   if(!await page.evaluate(()=>document.documentElement.scrollWidth<=innerWidth))console.log('시즌 배치 진단',await page.evaluate(()=>({w:innerWidth,scroll:document.documentElement.scrollWidth,items:[...document.querySelectorAll('.season-control,.season-choice-panel,.season-chip-list')].map(n=>({cls:n.className,rect:JSON.stringify(n.getBoundingClientRect()),min:getComputedStyle(n).minWidth,max:getComputedStyle(n).maxWidth,box:getComputedStyle(n).boxSizing}))})));
   assert.equal(await page.evaluate(()=>document.documentElement.scrollWidth<=innerWidth),true,name+' 시즌 버튼 모바일 넘침');
   assert.equal(await row.locator('.season-chip-list').evaluate(el=>getComputedStyle(el).flexWrap),'wrap',name+' 모바일도 메뉴 안에서 버튼 줄바꿈');
  }
  await page.goto('https://filters.test/fixture/native');
  assert.equal(await page.evaluate(()=>document.characterSet),'UTF-8');
  const nativeRow=page.locator('.season-quick-filters');
  await page.locator('.season-toggle').click();
  await nativeRow.locator('button[data-value="Binary01"]').click();
  assert.equal(await page.locator('output').textContent(),'Binary01');
  await page.locator('select').evaluate(el=>{el.value='Atom01';el.dispatchEvent(new Event('change',{bubbles:true}));});
  assert.equal(await nativeRow.locator('button[data-value="Atom01"]').getAttribute('aria-pressed'),'true');
  await page.locator('select').evaluate(el=>el.add(new Option('Ever02','Ever02')));
  await page.locator('.season-toggle').click();
  await nativeRow.locator('button[data-value="Ever02"]').waitFor();
  await nativeRow.locator('button[data-value="Ever02"]').click();
  assert.equal(await page.locator('select').inputValue(),'Ever02');
  await page.getByRole('button',{name:'초기화',exact:true}).click();
  await page.waitForFunction(()=>document.querySelector('.season-chip[data-value=""]').getAttribute('aria-pressed')==='true');
  await page.locator('.season-toggle').click();
  await nativeRow.locator('button[data-value="Atom01"]').focus();await page.keyboard.press('Enter');
  assert.equal(await page.locator('select').inputValue(),'Atom01');
  assert.deepEqual(await page.evaluate(()=>Object.fromEntries(['Atom01','Binary01','Cream01','Divine01','Ever01','Atom02','Binary02','Cream02'].map(k=>[k,window.SeasonChips.colorFor(k)]))),{Atom01:'#FFDD00',Binary01:'#00FF00',Cream01:'#FF7477',Divine01:'#B400FF',Ever01:'#33ECFD',Atom02:'#FFD13E',Binary02:'#83FF00',Cream02:'#FF8389'});
  fs.mkdirSync('/tmp/objekt-ui',{recursive:true});
  await page.screenshot({path:'/tmp/objekt-ui/season-chips-mobile.png',fullPage:true,timeout:15000});
  await page.setViewportSize({width:1280,height:1000});
  await page.goto('https://filters.test/fixture/schedule');
  await page.addStyleTag({content:'.material-symbols-outlined{font-size:0!important;width:20px;flex:none}'});
  await page.locator('#calendar .fc-view').waitFor();
  assert.equal(await page.locator('#deleteForm input[name="_csrf"]').inputValue(),'fixture-csrf');
  const purple=page.locator('.fc-event:visible').filter({hasText:'팬사인회'}).or(page.locator('.fc-event:visible[title="팬사인회"]')).first();
  if(!await purple.count()){
   const more=page.locator('.fc-more-link:visible').first();
   if(await more.count())await more.click();
  }
  await purple.waitFor();
  assert.equal(await purple.evaluate(el=>getComputedStyle(el).borderTopColor),'rgb(167, 139, 250)');
  const artifactDir = process.env.DESIGN308_ARTIFACTS;
  async function closeButton(id) {
   const button = page.locator('#' + id).getByRole('button', { name: '\uB2EB\uAE30', exact: true });
   assert.equal(await button.count(), 1);
   assert.equal(await button.textContent(), '\u00D7');
   const box = await button.boundingBox();
   assert.ok(box.width >= 44 && box.height >= 44);
   return button;
  }
  await page.locator('[onclick="showAddModal()"]').click();
  await page.locator('#addScheduleModal .ar-dialog-backdrop').click({ position: { x: 4, y: 4 }, force: true });
  assert.equal(await page.locator('#addScheduleModal').isVisible(), true, 'add modal backdrop click must not close');
  await page.setViewportSize({ width: 1280, height: 520 });
  const addPanel = page.locator('#addScheduleModal .ar-dialog-panel');
  assert.equal(await addPanel.evaluate(el => el.scrollHeight > el.clientHeight), true);
  await addPanel.evaluate(el => { el.scrollTop = el.scrollHeight; });
  const addClose = await closeButton('addScheduleModal');
  assert.ok(Math.abs((await addClose.boundingBox()).y - (await addPanel.boundingBox()).y) < 14, 'add modal close stays visible on scroll');
  await addPanel.evaluate(el => { el.scrollTop = 0; });
  await page.setViewportSize({ width: 1280, height: 1000 });
  await page.keyboard.press('Escape');
  await page.locator('#addScheduleModal').waitFor({ state: 'hidden' });
  await page.locator('[onclick="showAddModal()"]').click();
  await (await closeButton('addScheduleModal')).click();
  await page.locator('#addScheduleModal').waitFor({ state: 'hidden' });
  await page.locator('[onclick="showAddModal()"]').click();
  await page.locator('#titleInput').fill('새 기념일');
  const day=new Date().toISOString().slice(0,10);
  await page.locator('#startInput').fill(day);
  await page.locator('#addScheduleCategory').selectOption('ANNIVERSARY');
  await page.locator('#addScheduleDescription').fill('데뷔 무대 안내');
  await page.locator('#add-schedule-picker .mpp-item[data-name="윤서연"]').waitFor();
  assert.equal(await page.locator('#addSchedulePager .ar-pager-step').count(),0);
  assert.equal(await page.locator('#add-schedule-picker .mpp-item:visible').count(),await page.locator('#add-schedule-picker .mpp-item').count());
  await page.locator('#add-schedule-picker .mpp-item[data-name="윤서연"]').click();
  assert.equal(await page.locator('#add-schedule-picker .mpp-item[data-name="윤서연"]').getAttribute('aria-pressed'),'true');
  assert.equal(await page.locator('#addSchedulePreview').textContent(),'🎂 새 기념일');
  assert.equal(await page.locator('#addSchedulePreview').evaluate(el=>getComputedStyle(el).borderLeftColor),'rgb(34, 174, 255)');
  await page.locator('#addScheduleForm .ar-submit').click();
  await page.locator('.site-feedback-dialog button[value=accept]').click();
  await page.waitForFunction(()=>document.getElementById('addScheduleModal').hidden);
  assert.equal(posts[0].params.get('category'),'ANNIVERSARY');
  assert.equal(posts[0].params.get('description'),'데뷔 무대 안내');
  assert.equal(posts[0].headers['x-xsrf-token'],'fixture-csrf');
  function scheduleEvent(title){
   return page.locator('.fc-event:visible').filter({hasText:title}).or(page.locator('.fc-event[title="'+title+'"]')).first();
  }
  async function openEvent(title){
   const event=scheduleEvent(title);
   try {await event.waitFor({state:'visible',timeout:3000});}
   catch (_) {
    const more=page.locator('.fc-more-link:visible').first();
    if(await more.count())await more.click();
    await event.waitFor({state:'visible',timeout:5000}).catch(async error=>{
      console.log('일정 렌더링 진단',title,JSON.stringify(await page.locator('.fc-event').allTextContents()),JSON.stringify(pageErrors));
      throw error;
    });
   }
   await event.click();
  }
  await openEvent('🎂 새 기념일');
  await page.locator('#editBtn').click();
  await page.locator('#editTitleInput').waitFor({state:'visible'});
  await page.locator('#editScheduleModal .ar-dialog-backdrop').click({ position: { x: 4, y: 4 }, force: true });
  assert.equal(await page.locator('#editScheduleModal').isVisible(), true, 'edit modal backdrop click must not close');
  await page.setViewportSize({ width: 1280, height: 520 });
  const editPanel = page.locator('#editScheduleModal .ar-dialog-panel');
  assert.equal(await editPanel.evaluate(el => el.scrollHeight > el.clientHeight), true);
  await editPanel.evaluate(el => { el.scrollTop = el.scrollHeight; });
  const editClose = await closeButton('editScheduleModal');
  assert.ok(Math.abs((await editClose.boundingBox()).y - (await editPanel.boundingBox()).y) < 14, 'edit modal close stays visible on scroll');
  await editPanel.evaluate(el => { el.scrollTop = 0; });
  await page.setViewportSize({ width: 1280, height: 1000 });
  await page.keyboard.press('Escape');
  await page.locator('#editScheduleModal').waitFor({ state: 'hidden' });
  await openEvent('🎂 새 기념일');
  await page.locator('#editBtn').click();
  await page.locator('#editTitleInput').waitFor({state:'visible'});
  await (await closeButton('editScheduleModal')).click();
  await page.locator('#editScheduleModal').waitFor({ state: 'hidden' });
  await openEvent('🎂 새 기념일');
  await page.locator('#editBtn').click();

  assert.equal(await page.locator('#editTitleInput').inputValue(),'새 기념일');
  assert.equal(await page.locator('#editScheduleDescription').inputValue(),'데뷔 무대 안내');
  assert.equal(await page.locator('#editScheduleCategory').inputValue(),'ANNIVERSARY');
  await page.locator('#editScheduleCategory').selectOption('RELEASE');
  await page.locator('#editTitleInput').fill('새 음원 발매');
  await page.locator('#editScheduleForm .ar-submit').click();
  await page.locator('.site-feedback-dialog button[value=accept]').click();
  await page.waitForFunction(()=>document.getElementById('editScheduleModal').hidden);
  assert.equal(posts[1].params.get('category'),'RELEASE');
  assert.equal(posts[1].headers['x-xsrf-token'],'fixture-csrf');
  await openEvent('새 음원 발매');
  await page.locator('#dayScheduleModal.is-open').waitFor();
  assert.equal(await page.locator('#dayScheduleDetail .day-detail-title').textContent(),'새 음원 발매');
  assert.equal(await page.locator('#dayScheduleDetail .schedule-category-label').textContent(),'발매');
  assert.equal(await page.locator('#dayScheduleList .day-schedule-pick:visible').count() > 0, true);
  await closeButton('dayScheduleModal');
  await page.locator('#dayScheduleModal button[data-site-dismiss=modal]').first().click();
  // 실제 등록으로 FullCalendar가 긴 제목의 높이와 배치를 다시 계산하게 한다.
  // 매월 1일에는 오늘(day)의 기본 일정들과 겹쳐 +more 팝오버로 접히므로, 1일 실행 시 2일을 사용한다.
  const longTitle='윤서연 온라인 팬사인회 및 새 앨범 발매 기념 행사';
  const longTitleDay=day.slice(0,8)+(day.endsWith('-01')?'02':'01');
  await page.locator('[onclick="showAddModal()"]').click();
  await page.locator('#titleInput').fill(longTitle);
  await page.locator('#startInput').fill(longTitleDay);
  await page.locator('#addScheduleCategory').selectOption('FANSIGN');
  await page.locator('#addScheduleForm .ar-submit').click();
  await page.locator('.site-feedback-dialog button[value=accept]').click();
  await page.waitForFunction(()=>document.getElementById('addScheduleModal').hidden);
  function titledScheduleEvent(title){
   return page.locator('#calendar .fc-event:visible, .fc-popover .fc-event:visible').filter({hasText:title})
    .or(page.locator('#calendar .fc-event[title="'+title+'"], .fc-popover .fc-event[title="'+title+'"]'));
  }
  async function visibleScheduleEvent(title){
   let event=titledScheduleEvent(title).first();
   try{await event.waitFor({state:'visible',timeout:3000});}
   catch(_){
    const hidden=page.locator('#calendar .fc-event').filter({hasText:title}).or(page.locator('#calendar .fc-event[title="'+title+'"]')).first();
    await hidden.waitFor({state:'attached'});
    const day=page.locator('#calendar .fc-daygrid-day').filter({has:hidden}).first();
    const more=day.locator('.fc-more-link:visible');
    if(await more.count())await more.click();
    event=titledScheduleEvent(title).first();
    await event.waitFor({state:'visible',timeout:10000}).catch(async error=>{
     console.log('일정 렌더링 진단',title,JSON.stringify(await page.locator('.fc-event').allTextContents()),JSON.stringify(pageErrors));
     throw error;
    });
   }
   return event;
  }
  for(const width of [1280,390,360]){
    await page.setViewportSize({width,height:1000});
    await page.waitForTimeout(250);
    const sizedEvent=await visibleScheduleEvent(longTitle);
    await sizedEvent.scrollIntoViewIfNeeded();
    // FullCalendar sticky/popover 복제본은 줄 수·높이가 환경마다 달라서, 줄바꿈 CSS와 가로 잘림만 고정 검증한다.
    const metrics=await sizedEvent.evaluate(eventEl=>{
     const pick=[...eventEl.querySelectorAll('.fc-event-title')].filter(el=>{
      const style=getComputedStyle(el);
      return style.visibility!=='hidden'&&style.display!=='none'&&el.getBoundingClientRect().width>0;
     }).map(el=>({whiteSpace:getComputedStyle(el).whiteSpace,scroll:el.scrollWidth,width:el.clientWidth,height:el.getBoundingClientRect().height})).sort((a,b)=>b.height-a.height)[0];
     return pick||{whiteSpace:'',scroll:0,width:0,height:0};
    });
    assert.equal(metrics.whiteSpace,'normal',width+'px 달력 제목 줄바꿈');
    assert.ok(metrics.width>0&&metrics.scroll<=metrics.width+1,width+'px 제목 가로 잘림 없음');
    assert.ok(metrics.height>0,width+'px 제목 표시');
    assert.equal(await page.evaluate(()=>document.documentElement.scrollWidth<=innerWidth),true,width+'px 달력 가로 넘침 없음');
  }
  await page.setViewportSize({width:1280,height:1000});
  await page.screenshot({path:'/tmp/objekt-ui/schedule-categories-desktop.png',fullPage:true,timeout:15000});
  await page.setViewportSize({width:390,height:844});
  assert.equal(await page.evaluate(()=>document.documentElement.scrollWidth<=innerWidth),true,'일정 모바일 넘침');
  await page.screenshot({path:'/tmp/objekt-ui/schedule-categories-mobile.png',fullPage:true,timeout:15000});
   await page.setViewportSize({width:1280,height:1000});
   await page.locator('[onclick="showAddModal()"]').click();
   await page.locator('#addPaneDecoration').click();
   await page.getByText('등록된 유닛·기념일이 없습니다.', {exact:true}).waitFor();
   await page.locator('#decorationTitle').fill('테스트 유닛 스티커');
   await page.locator('#decorationDate').fill(decorationDate);
   await page.locator('#decorationForm button[type="submit"]').click();
   await page.locator('#decorationList').getByText('테스트 유닛 스티커', {exact:true}).waitFor();
   assert.equal(decorationPosts[0]['x-xsrf-token'],'fixture-csrf');
   await page.locator('#addScheduleModal [data-ar-close]').first().click();
   await visibleScheduleEvent('테스트 유닛 스티커');
   await visibleScheduleEvent(longTitle);
   await page.goto('https://filters.test/fixture/schedule?focus=1');
   await page.locator('#dayScheduleModal.is-open').waitFor();
   assert.equal(await page.locator('#dayScheduleDetail .day-detail-title').textContent(),'팬사인회');
   await page.locator('#dayScheduleModal [data-site-dismiss="modal"]').click();
   const nextRange=page.waitForResponse(response=>new URL(response.url()).pathname==='/api/schedule/events');
   await page.locator('#calendar .fc-next-button').click();
   assert.equal((await nextRange).ok(),true);
   const range=scheduleRanges.at(-1);
   assert.match(range.start,/^\d{4}-\d{2}-\d{2}$/);
   assert.ok((Date.parse(range.end)-Date.parse(range.start))/86400000<=42);
  await page.goto('https://filters.test/fixture/schedule');
  const currentCells = page.locator('.fc-daygrid-day:not(.fc-day-other)');
  await currentCells.first().waitFor();
  const dates = await currentCells.evaluateAll(cells => cells
   .filter(cell => !cell.querySelector('.fc-event, .fc-more-link')).slice(0, 3).map(cell => cell.dataset.date));
  assert.equal(dates.length, 3);
  const testImage = '/images/dialog-test.svg';
  await page.route('**/dialog-test.svg', route => route.fulfill({
   contentType: 'image/svg+xml',
   body: '<svg xmlns="http://www.w3.org/2000/svg" width="1200" height="600"><rect width="1200" height="600" fill="#52897e"/></svg>'
  }));
  const modalEntry = (id, start, title, description) => ({
   id, title, start, category: 'OTHER', categoryLabel: '\uC77C\uC815', color: '#7dd3fc',
   imageUrl: testImage, description
  });
  modalEvents = [
   modalEntry('301', dates[1], 'One event'),
   modalEntry('302', dates[2], 'First event', ('Schedule details. '.repeat(100) + '\n').repeat(10)),
   modalEntry('303', dates[2], 'Second event')
  ];
  await page.reload();
  await page.locator('.fc-event').filter({ hasText: 'One event' }).first().waitFor();
  const dayDialog = page.locator('#dayScheduleModal .site-modal-dialog');
  const dayList = page.locator('#dayScheduleList');
  async function openDate(date) {
   await page.locator('.fc-daygrid-day[data-date="' + date + '"] .fc-daygrid-day-frame').click({ position: { x: 3, y: 5 } });
   await dayDialog.waitFor();
  }
  for (const [count, width] of [416, 576, 960].entries()) {
   await openDate(dates[count]);
   const close = await closeButton('dayScheduleModal');
   const box = await dayDialog.boundingBox();
   assert.ok(Math.abs(box.width - width) <= 2, 'dialog width for ' + count + ' events');
   assert.equal(await dayList.isVisible(), count > 1);
   assert.equal(await dayList.locator('.day-schedule-pick').count(), count > 1 ? count : 0);
   if (count === 0) assert.ok(box.height < 210);
   if (count === 1) {
    const body = await page.locator('#dayScheduleModal .site-modal-body').boundingBox();
    const detail = await page.locator('#dayScheduleDetail').boundingBox();
    assert.ok(body.height - detail.height <= 32, 'single event body fits its detail');
    assert.ok(box.height - body.height <= 68, 'single event panel fits its header and body');
    assert.equal(await page.locator('#dayScheduleDetail .pick-edit:visible, #dayScheduleDetail .pick-delete:visible').count(), 2);
    assert.equal(new URL(page.url()).pathname, '/schedule/301');
    assert.match(await page.locator('#deleteForm').getAttribute('action'), /\/schedule\/301\/delete$/);
   }
   if (count === 2) {
    assert.equal(await dayDialog.evaluate(el => el.scrollHeight > el.clientHeight), true);
    await dayDialog.evaluate(el => { el.scrollTop = el.scrollHeight; });
    assert.ok(Math.abs((await close.boundingBox()).y - box.y) < 14);
    await dayDialog.evaluate(el => { el.scrollTop = 0; });
    await dayList.locator('.pick-open').first().focus();
    await page.keyboard.press('ArrowDown');
    assert.equal(await page.locator('#dayScheduleDetail .day-detail-title').textContent(), 'Second event');
    await page.keyboard.press('ArrowUp');
    assert.equal(await page.locator('#dayScheduleDetail .day-detail-title').textContent(), 'First event');
   }
   if (artifactDir) await dayDialog.screenshot({ path: path.join(artifactDir, 'modal-1280-' + count + '.png') });
   await page.mouse.click(4, 4);
   assert.equal(await dayDialog.isVisible(), true, 'day modal backdrop click must not close (count=' + count + ')');
   if (count === 1) {
    await page.locator('#editBtn').click();
    await page.locator('#editTitleInput').waitFor({ state: 'visible' });
    assert.equal(await page.locator('#editTitleInput').inputValue(), 'One event');
    await page.keyboard.press('Escape');
    await page.locator('#editScheduleModal').waitFor({ state: 'hidden' });
    await openDate(dates[1]);
    await page.keyboard.press('Escape');
    await dayDialog.waitFor({ state: 'hidden' });
    assert.equal(new URL(page.url()).pathname, '/schedule');
   } else if (count === 0) {
    await page.keyboard.press('Escape');
    await dayDialog.waitFor({ state: 'hidden' });
   } else {
    await close.click();
    await dayDialog.waitFor({ state: 'hidden' });
   }
  }
  await page.setViewportSize({ width: 390, height: 844 });
  await openDate(dates[2]);
  const detail = page.locator('#dayScheduleDetail');
  assert.ok((await detail.boundingBox()).y >= (await dayList.boundingBox()).y + (await dayList.boundingBox()).height);
  const image = detail.locator('.day-detail-image');
  await image.evaluate(el => el.decode());
  const imageBox = await image.boundingBox();
  const detailBox = await detail.boundingBox();
  assert.ok(imageBox.x >= detailBox.x && imageBox.x + imageBox.width <= detailBox.x + detailBox.width);
  assert.equal(await dayDialog.evaluate(el => el.scrollWidth <= el.clientWidth), true);
  if (artifactDir) await dayDialog.screenshot({ path: path.join(artifactDir, 'modal-390-2.png') });
  console.log('통과: 시즌 버튼 색상·다중/단일 선택·동기화·동적 옵션·초기화·키보드·모바일 / 실제 FullCalendar·SiteUi 일정 분류·멤버색·케이크·CSRF·저장 후 수정');
 }finally{await browser.close();}
})().catch(error=>{console.error(error);process.exit(1);});

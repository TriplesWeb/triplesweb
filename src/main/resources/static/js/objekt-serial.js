(() => {
  const root = document.querySelector('[data-serial-panel]');
  if (!root) return;
  const $ = selector => root.querySelector(selector);
  const form = $('[data-serial-lookup]'), status = $('[data-serial-status]');
  const owner = $('[data-serial-owner]'), history = $('[data-serial-history]');
  const list = $('[data-serial-rows]'), more = $('[data-serial-more]');
  let loading = false, currentSerial = '', nextPage = null, version=0, abort;
  const memory = new Map();
  const inflight = new Map();
  function cacheId(url, serial, page) {
    return `${url}|${serial}|${page}`;
  }
  function setCollection(url) {
    url = url || '';
    if (root.dataset.url === url) return;
    version++;abort?.abort();abort=null;loading=false;currentSerial='';nextPage=null;root.dataset.url=url;
    memory.clear();inflight.clear();
    owner.hidden=true;history.hidden=true;owner.replaceChildren();list.replaceChildren();more.hidden=true;status.textContent='';
    root.removeAttribute('aria-busy');form.querySelector('button').disabled=!url;more.disabled=false;form.elements.namedItem('serial').value='1';
  }
  function fetchPage(serial, page, signal) {
    const url = root.dataset.url;
    const id = cacheId(url, serial, page);
    if (memory.has(id)) return Promise.resolve(memory.get(id));
    const pending = inflight.get(id);
    if (pending) return pending;
    const request = fetch(`${url}?${new URLSearchParams({serial, page: String(page)})}`, {
      headers:{Accept:'application/json'}, credentials:'same-origin', cache:'no-store', signal
    }).then(async response => {
      const data = await response.json();
      if (!response.ok) throw new Error();
      if (root.dataset.url === url) memory.set(id, data);
      return data;
    }).finally(() => {
      if (inflight.get(id) === request) inflight.delete(id);
    });
    inflight.set(id, request);
    return request;
  }
  function prefetch(serial) {
    if (!root.dataset.url || !Number.isSafeInteger(Number(serial)) || Number(serial) < 1) return;
    if (!abort || abort.signal.aborted) abort = new AbortController();
    fetchPage(String(serial), 0, abort.signal).catch(() => {});
  }
  function refresh() {
    if (!root.dataset.url || loading || !currentSerial) return;
    if (Number(nextPage) > 1) return;
    form.elements.namedItem('serial').value = currentSerial;
    load(false, true);
  }
  window.ObjektSerialLookup={setCollection,refresh,prefetch};
  function el(tag, cls, text) {
    const node = document.createElement(tag); if (cls) node.className = cls;
    if (text !== undefined) node.textContent = text; return node;
  }
  function profile(name) {
    const node = el(name ? 'a' : 'span', '', name || '공개 닉네임 미확인');
    if (name) node.href = `/cosmo/profiles/${encodeURIComponent(name)}`; return node;
  }
  function date(value) {
    const result = new Date(value); if (!Number.isFinite(result.getTime())) throw new Error(); return result;
  }
  async function load(append, quiet) {
    if (!root.dataset.url || loading || (!append && !form.reportValidity())) return;
    const requestVersion=version; if (!abort || abort.signal.aborted) abort=new AbortController();
    const serial = append ? currentSerial : form.elements.namedItem('serial').value;
    if (!Number.isSafeInteger(Number(serial)) || Number(serial) < 1 || (append && nextPage === null)) return;
    loading = true; form.querySelector('button').disabled = true; more.disabled = true;
    root.setAttribute('aria-busy', 'true');
    if (!append && !quiet) { owner.hidden = true; history.hidden = true; owner.replaceChildren(); list.replaceChildren(); more.hidden = true; nextPage = null; }
    if (!quiet) status.textContent = '시리얼과 전송 내역을 확인하는 중…';
    try {
      const data = await fetchPage(serial, append ? nextPage : 0, abort.signal);
      if(requestVersion!==version)return;
      if (['hidden','not_found'].includes(data.status)) {
        owner.hidden = true; history.hidden = true; list.replaceChildren(); nextPage = null; more.hidden = true;
        status.textContent = data.status === 'hidden' ? '이 시리얼의 정보는 현재 제공되지 않습니다.' : '발행되지 않았거나 아직 반영되지 않은 시리얼입니다.'; return;
      }
      if (data.status !== 'available' || !Array.isArray(data.transfers) || !data.owner || !Number.isSafeInteger(data.page) || data.page < 0 || !Number.isSafeInteger(data.total) || data.total < 0 || typeof data.hasNext !== 'boolean') throw new Error();
      if (append && data.page !== nextPage) throw new Error();
      const elements = data.transfers.map((row, i) => {
        const timestamp = date(row.timestamp), li = el('li', !append && i === 0 && data.owner.status === 'indexed' ? 'is-latest' : '');
        const name = el('p'); name.append(profile(row.nickname));
        if (li.className) name.append(el('span','serial-latest-label','최근 수신'));
        const time = el('time','',timestamp.toLocaleString('ko-KR')); time.dateTime = row.timestamp;
        li.append(name,time); return li;
      });
      const block = document.createDocumentFragment();
      const heading = el('div','serial-owner-label',`#${Number(serial).toLocaleString('ko-KR')} · 보유 계정`);
      heading.append(el('span','','최근 전송 기준')); block.append(heading);
      const name = el('div','serial-owner-name');
      if (data.owner.status === 'indexed') name.append(profile(data.owner.nickname));
      else name.textContent = data.owner.status === 'burned' ? '소각된 오브젝트' : '보유 계정 확인 불가';
      block.append(name);
      if (data.owner.timestamp) block.append(el('time','serial-owner-time',`마지막 전송 · ${date(data.owner.timestamp).toLocaleString('ko-KR')}`));
      owner.replaceChildren(block); owner.hidden = false;
      elements.forEach(node => list.append(node)); history.hidden = false;
      $('[data-serial-count]').textContent = `${data.total.toLocaleString('ko-KR')}건`;
      currentSerial = serial; nextPage = data.hasNext ? data.page + 1 : null; more.hidden = nextPage === null;
      status.textContent = data.total ? '' : '기록된 전송 내역이 없습니다.';
    } catch {
      if(requestVersion!==version)return;
      if (quiet && !owner.hidden) return;
      status.textContent = append ? '이전 내역을 불러오지 못했습니다. 더 보기 버튼으로 다시 시도해 주세요.' : '조회하지 못했습니다. 잠시 후 다시 시도해 주세요.';
    } finally {
      if(requestVersion===version){loading = false; form.querySelector('button').disabled = false; more.disabled = false; root.removeAttribute('aria-busy');}
    }
  }
  form.addEventListener('submit', event => {event.preventDefault(); load(false);});
  more.addEventListener('click', () => load(true));
})();

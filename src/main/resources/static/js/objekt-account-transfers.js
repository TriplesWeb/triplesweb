(() => {
  const root = document.querySelector('[data-account-transfers]');
  if (!root) return;
  const $ = s => root.querySelector(s);
  const nickname = root.dataset.account || '';
  const chain = root.dataset.chain;
  const isBase = chain === 'base';
  const timeline = $('[data-timeline]'), status = $('[data-status]');
  const more = $('[data-more]'), retry = $('[data-retry]'), empty = $('[data-empty]');
  let rows = [], next = null, loading = false, filter = 'all', failedAppend = false;
  let state = 'idle', partial = false;
  let memberNumberQueries = new Set();
  const dayFormat = new Intl.DateTimeFormat('ko-KR', {year: 'numeric', month: 'long', day: 'numeric', weekday: 'short'});
  const timeFormat = new Intl.DateTimeFormat('ko-KR', {hour: '2-digit', minute: '2-digit', hour12: false});
  function el(tag, className, text) {
    const node = document.createElement(tag);
    if (className) node.className = className;
    if (text !== undefined) node.textContent = text;
    return node;
  }
  function accountLink(name) {
    const node = el(name ? 'a' : 'strong', '', name || '닉네임 미확인');
    if (name) {
      const query = new URLSearchParams({nickname: name});
      if (chain === 'base' || chain === 'legacy') query.set('chain', chain);
      node.href = `/cosmo/objekts/transfers?${query}`;
    }
    return node;
  }
  function cardParts(row) {
    const thumb = el('div', 'tr-thumb', 'OBJEKT');
    try {
      const url = new URL(row.thumbnailImage);
      if (url.protocol === 'https:' && !url.username && !url.password) {
        const image = el('img'); image.src = url.href; image.alt = ''; image.loading = 'lazy';
        image.referrerPolicy = 'no-referrer';
        image.addEventListener('error', () => image.remove(), {once: true}); thumb.append(image);
      }
    } catch { /* Keep the card placeholder when no valid image is available. */ }
    const card = el('div', 'tr-card');
    const title = [row.memberDisplay || row.member, row.collectionNo].filter(Boolean).join(' · ') ||
      row.collectionId || (row.tokenId ? `오브젝트 #${row.tokenId}` : '오브젝트');
    if (typeof row.transactionUrl === 'string' && /^https:\/\/basescan\.org\/tx\/0x[0-9a-f]{64}$/.test(row.transactionUrl)) {
      const link = el('a', 'tr-card-name', title);
      link.href = row.transactionUrl;
      card.append(link);
    } else {
      card.append(el('strong', 'tr-card-name', title));
    }
    const meta = el('div', 'tr-card-meta', [row.season, row.class].filter(Boolean).join(' / ') || row.collectionId || '카드 정보 미확인');
    if (Number.isSafeInteger(row.reportedSerial) && row.reportedSerial > 0) {
      const serial = el('span', 'tr-serial', `#${row.reportedSerial.toLocaleString('ko-KR')}`);
      serial.title = '공개 인덱스가 보고한 시리얼 · 추정치가 포함될 수 있습니다'; meta.append(serial);
    }
    card.append(meta);
    return [thumb, card];
  }
  function timeCell(row) {
    const time = el('time', 'tr-time', timeFormat.format(row.date));
    time.dateTime = row.timestamp;
    time.title = row.date.toLocaleString('ko-KR');
    return time;
  }
  function spinRow(row) {
    const li = el('li', 'tr-row tr-spin-row');
    const sent = el('div', 'tr-spin-card');
    sent.append(el('span', 'tr-peer-label', '보낸 카드'), ...cardParts(row));
    const received = el('div', 'tr-spin-card');
    received.append(el('span', 'tr-peer-label', '받은 카드'));
    if (row.rewardTokenId) {
      received.append(...cardParts({tokenId: row.rewardTokenId, transactionUrl: row.rewardTransactionUrl}));
    } else {
      received.append(el('span', 'tr-spin-empty', row.spinOutcome === 'fail' ? '보상 없음' : '보상 미확인'));
    }
    const outcome = {success: '성공', fail: '실패', pending: '확인 중', unknown: '결과 미확인'}[row.spinOutcome] || '결과 미확인';
    const badge = el('span', `tr-badge tr-spin-result ${row.spinOutcome === 'success' ? 'in' : row.spinOutcome === 'fail' ? 'tr-spin-fail' : ''}`, outcome);
    badge.title = 'Base 전송 기록을 대조한 결과';
    li.append(timeCell(row), sent, received, badge, el('span', 'tr-spin-peer', '코스모 스핀'));
    return li;
  }
  function activity(row) {
    if (row.action === 'spin-reward') return 'received';
    if (row.action && row.action !== 'transfer') return row.action;
    if (row.direction === '보냄') return 'sent';
    if (row.direction === '받음') return 'received';
    return 'self';
  }
  function cardRow(row) {
    if (row.action === 'spin') return spinRow(row);
    const li = el('li', 'tr-row');
    const [thumb, card] = cardParts(row);
    const direction = row.direction;
    const mint = row.action === 'mint';
    const badge = el('span', `tr-badge ${direction === '받음' ? 'in' : direction === '보냄' ? 'out' : ''}`,
      mint ? (isBase ? '⊕ Base 발행' : '⊕ 민트') : row.action === 'burn' ? '소각' : row.action === 'exchange' ? '교환' : row.action === 'spin-reward' ? '스핀 보상' : `${direction === '받음' ? '↙ ' : direction === '보냄' ? '↗ ' : '↔ '}${direction}`);
    const peer = el('div', 'tr-peer');
    peer.append(el('span', 'tr-peer-label', direction === '받음' ? '보낸 계정' : direction === '보냄' ? '받는 계정' : '동일 계정'),
      row.action === 'spin-reward' ? el('strong', '', '코스모 스핀') :
      mint || row.action === 'burn' ? el('strong', '', isBase ? '제로 주소' : '코스모 · 신규 발행') : accountLink(direction === '받음' ? row.fromNickname : direction === '보냄' ? row.toNickname : nickname));
    const time = timeCell(row);
    time.append(el('small', '', '전송 시각'));
    li.append(thumb, card, badge, peer, time); return li;
  }
  function render() {
    const search = $('[data-search]').value.trim().toLocaleLowerCase();
    const isMemberNumber = memberNumberQueries.has(search);
    const selectedAction = $('[data-action]').value;
    const matching = rows.filter(row => (filter === 'all' || row.direction === filter) &&
      (!$('[data-season]').value || row.season === $('[data-season]').value) &&
      (!$('[data-class]').value || row.class === $('[data-class]').value) &&
      (!selectedAction || activity(row) === selectedAction) &&
      (isMemberNumber ? row.memberNumbers?.includes(search) :
        [row.member, ...(row.memberSearch || []), row.collectionNo, row.collectionId, row.season, row.class, row.fromNickname, row.toNickname, row.reportedSerial, row.tokenId, row.rewardTokenId]
          .some(value => String(value || '').toLocaleLowerCase().includes(search))));
    const pairedRewards = new Set(matching.filter(row => row.action === 'spin' && row.rewardTokenId)
      .map(row => `${row.rewardTransactionUrl}:${row.rewardTokenId}`));
    const visible = matching.filter(row => row.action !== 'spin-reward' ||
      !pairedRewards.has(`${row.transactionUrl}:${row.tokenId}`));
    const groups = new Map();
    visible.forEach(row => { const key = dayFormat.format(row.date); if (!groups.has(key)) groups.set(key, []); groups.get(key).push(row); });
    const fragment = document.createDocumentFragment();
    groups.forEach((items, day) => {
      const section = el('section', 'tr-day'), heading = el('h3', '', day), list = el('ul');
      const summary = selectedAction === 'spin'
        ? `스핀 ${items.length}회 · 성공 ${items.filter(row => row.spinOutcome === 'success').length} · 실패 ${items.filter(row => row.spinOutcome === 'fail').length}`
        : `${items.length}건`;
      heading.append(el('span', '', summary));
      items.forEach(row => list.append(cardRow(row)));
      section.append(heading, list); fragment.append(section);
    });
    timeline.replaceChildren(fragment);

    empty.hidden = loading || state !== 'available' || visible.length > 0 || (partial && !rows.length);
    $('[data-empty-title]').textContent = rows.length ? '조건에 맞는 내역이 없습니다' : '아직 전송 내역이 없습니다';
    $('[data-empty-text]').textContent = rows.length ? '검색어나 필터를 바꾸거나, 이전 내역을 더 불러와 보세요.' : '공개 인덱스에 기록된 전송이 생기면 이곳에 표시됩니다.';
    if (state === 'available' && !loading) status.textContent = partial ? 'Base 수집이 진행 중입니다. 수집된 전송만 표시합니다.' : '최신 전송 내역부터 표시합니다.';
  }
  async function load(append = false) {
    if (loading || !nickname) return;
    loading = true; failedAppend = append; retry.hidden = true; more.disabled = true;
    root.setAttribute('aria-busy', 'true'); $('[data-loading]').hidden = append;
    empty.hidden = true; status.textContent = append ? '이전 전송 내역을 불러오는 중…' : '전송 내역을 불러오는 중…';
    try {
      const query = new URLSearchParams({nickname});
      if (root.dataset.chain) query.set('chain', root.dataset.chain);
      if (append && next) { query.set('cursorTimestamp', next.timestamp); query.set('cursorId', next.id); }
      const response = await fetch(`${root.dataset.url}?${query}`, {headers: {Accept: 'application/json'}, credentials: 'same-origin', cache: 'no-store'});
      const data = await response.json();
      if (!response.ok) throw new Error(typeof data.message === 'string' ? data.message : '');
      if (typeof data.displayName === 'string' && data.displayName) {
        $('[data-account-title]').textContent = data.displayName;
        $('[data-account-initial]').textContent = Array.from(data.displayName)[0].toUpperCase();
      }
      if (['hidden', 'not_found'].includes(data.status)) {
        state = data.status; rows = []; next = null; render();
        status.textContent = data.status === 'hidden' ? '이 계정의 전송 내역은 현재 제공되지 않습니다.' : '계정 또는 전송 내역을 찾지 못했습니다.';
        return;
      }
      if (data.status !== 'available' || !Array.isArray(data.transfers) || typeof data.hasNext !== 'boolean') throw new Error();
      const incoming = data.transfers.map(row => {
        const date = new Date(row.timestamp);
        if (!Number.isFinite(date.getTime()) || !['받음', '보냄', '자기 전송'].includes(row.direction)) throw new Error();
        return {...row, date};
      });
      let following = null;
      if (data.hasNext) {
        if (typeof data.cursorTimestamp !== 'string' || !Number.isFinite(Date.parse(data.cursorTimestamp)) || typeof data.cursorId !== 'string' || !data.cursorId || !incoming.length) throw new Error();
        following = {timestamp: data.cursorTimestamp, id: data.cursorId};
        if (append && next && following.timestamp === next.timestamp && following.id === next.id) throw new Error();
      }
      memberNumberQueries = new Set(data.memberNumberQueries || []);
      rows = (append ? rows.concat(incoming) : incoming).sort((a,b) => b.date - a.date);
      for (const [selector, field] of [['[data-season]', 'season'], ['[data-class]', 'class']]) {
        const select = $(selector), selected = select.value;
        select.replaceChildren(el('option', '', '전체')); select.firstChild.value = '';
        [...new Set(rows.map(row => row[field]).filter(Boolean))].sort().forEach(value => {
          const option = el('option', '', value); option.value = value; select.append(option);
        });
        select.value = selected;
      }
      partial = data.partial === true;
      const coverage = $('[data-base-coverage]');
      if (coverage && Number.isSafeInteger(data.startBlock)) {
        coverage.textContent = `수집 시작 블록 ${data.startBlock.toLocaleString('ko-KR')}.`;
      }
      next = following; state = 'available';
    } catch (error) {
      state = 'error'; retry.hidden = false;
      status.textContent = append ? '이전 내역을 불러오지 못했습니다. 표시된 내역은 유지됩니다. 다시 시도해 주세요.' : (error.message || '전송 내역을 불러오지 못했습니다. 잠시 후 다시 시도해 주세요.');
    } finally {
      loading = false; more.disabled = false; more.hidden = !next || state === 'hidden' || state === 'not_found';
      $('[data-loading]').hidden = true; root.removeAttribute('aria-busy');
      if (state === 'available') render();
    }
  }
  root.querySelectorAll('[data-filter]').forEach(button => button.addEventListener('click', () => {
    filter = button.dataset.filter;
    root.querySelectorAll('[data-filter]').forEach(tab => { tab.classList.toggle('is-active', tab === button); tab.setAttribute('aria-pressed', String(tab === button)); });
    render();
  }));
  $('[data-search]').addEventListener('input', render);
  ['[data-season]', '[data-class]', '[data-action]'].forEach(selector => $(selector).addEventListener('change', render));
  more.addEventListener('click', () => load(true)); retry.addEventListener('click', () => load(failedAppend));
  if (nickname) {
    const displayName = /^0x[0-9a-f]{40}$/i.test(nickname) ? nickname.slice(0, 6) + '…' + nickname.slice(-4) : nickname;
    $('[data-account-title]').textContent = displayName;
    $('[data-account-initial]').textContent = Array.from(displayName)[0].toUpperCase();
    const profileUrl = `/cosmo/profiles/${encodeURIComponent(nickname)}`;
    for (const [selector, tab] of [['[data-profile-overview]', 'overview'], ['[data-profile-members]', 'members']]) {
      const link = $(selector); link.href = `${profileUrl}?tab=${tab}`; link.hidden = false;
    }
    load();
  }
})();

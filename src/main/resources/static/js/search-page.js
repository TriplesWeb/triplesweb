// 검색 결과 페이지: 첫 응답에서 미룬 분류를 순서대로 가져와 제자리에 끼워 넣는다.
(function () {
  'use strict';
  var pending = Array.prototype.slice.call(document.querySelectorAll('[data-search-load]'));
  if (!pending.length || !window.fetch) return;

  function showEmptyIfNothingFound() {
    var empty = document.querySelector('[data-search-empty]');
    if (!empty) return;
    var anyHit = document.querySelector('.search-members, .search-section .search-hits, [data-search-shortcuts]');
    empty.hidden = Boolean(anyHit || document.querySelector('[data-search-load]'));
  }

  function fail(section) {
    section.removeAttribute('aria-busy');
    var chip = document.querySelector('[data-search-chip="' + section.dataset.searchSection + '"] span');
    if (chip) chip.textContent = '오류';
    var note = section.querySelector('.search-section__empty');
    if (!note) return;
    note.textContent = '결과를 불러오지 못했습니다. ';
    var retry = document.createElement('a');
    retry.href = '#';
    retry.textContent = '다시 시도';
    retry.addEventListener('click', function (event) {
      event.preventDefault();
      note.textContent = '불러오는 중…';
      section.setAttribute('aria-busy', 'true');
      load(section);
    });
    note.appendChild(retry);
  }

  function load(section) {
    return fetch(section.getAttribute('data-search-load'), { headers: { 'X-Requested-With': 'fetch' } })
      .then(function (response) {
        if (!response.ok) throw new Error('search section ' + response.status);
        return response.text();
      })
      .then(function (html) {
        var holder = document.createElement('template');
        holder.innerHTML = html.trim();
        var next = holder.content.firstElementChild;
        if (!next) throw new Error('empty search section');
        section.replaceWith(next);
        var chipLink = document.querySelector('[data-search-chip="' + next.dataset.searchSection + '"]');
        var chip = chipLink?.querySelector('span');
        var count = next.querySelector('em[data-search-count]')?.textContent || '0';
        if (chip) chip.textContent = count;
        if (chipLink) chipLink.classList.toggle('search-chip--empty', count === '0');
        showEmptyIfNothingFound();
      })
      .catch(function () { fail(section); });
  }

  // 서버 부담을 나누려고 한 분류씩 차례로 가져온다.
  pending.reduce(function (chain, section) {
    return chain.then(function () { return load(section); });
  }, Promise.resolve()).then(showEmptyIfNothingFound);
})();

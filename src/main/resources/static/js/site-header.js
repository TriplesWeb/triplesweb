(() => {
  if (window.__siteHeaderBound) return;
  window.__siteHeaderBound = true;
  let lastScrollTop = 0;
  const header = document.getElementById("top-header");
  const mobileMenuBtn = document.getElementById("mobile-menu-btn");
  const mobileMenu = document.getElementById("mobile-menu");
  const mobileMenuIcon = document.getElementById("mobile-menu-icon");
  const MASCOT_FRAME_COUNT = 54;
  const MASCOT_FRAME_FPS = 24;
  const MASCOT_REST_FRAME = 54; // 1→54 재생 후 최종 고정
  const MASCOT_FRAME_BASE = "/images/sss-mascot-motion/";
  // 페이지를 열 때마다 워드마크 우측 → 홈 인트로 재생

  function mascotFrameSrc(index) {
    const n = String(index).padStart(2, "0");
    return MASCOT_FRAME_BASE + n + ".webp";
  }

  // 첫 화면 대역폭 보호: 프레임은 load 이후 유휴 시점에 받고, 전부 도착했을 때만 인트로를 재생한다.
  // 시간 안에 못 받으면 애니메이션 없이 마지막 프레임만 보여 준다.
  const MASCOT_PRELOAD_DELAY_MS = 1500;
  const MASCOT_PRELOAD_TIMEOUT_MS = 6000;

  function preloadMascotFrames() {
    const loads = [];
    for (let i = 1; i <= MASCOT_FRAME_COUNT; i++) {
      loads.push(new Promise((resolve) => {
        const img = new Image();
        img.decoding = "async";
        img.onload = () => resolve(true);
        img.onerror = () => resolve(false);
        img.src = mascotFrameSrc(i);
      }));
    }
    const timeout = new Promise((resolve) => setTimeout(() => resolve(false), MASCOT_PRELOAD_TIMEOUT_MS));
    return Promise.race([Promise.all(loads).then((r) => r.every(Boolean)), timeout]);
  }

  function whenIdleAfterLoad(fn) {
    // load 직후에는 지연 로딩 이미지가 먼저 받도록 한 박자 늦춘 뒤 유휴 시점에 시작한다.
    const run = () => setTimeout(() => {
      if (typeof window.requestIdleCallback === "function") {
        window.requestIdleCallback(fn, { timeout: 1500 });
      } else {
        fn();
      }
    }, MASCOT_PRELOAD_DELAY_MS);
    if (document.readyState === "complete") run();
    else window.addEventListener("load", run, { once: true });
  }

  function waitWordmarkReady(wordmark) {
    if (!wordmark) return Promise.resolve();
    if (wordmark.complete && wordmark.naturalWidth > 0) return Promise.resolve();
    return new Promise((resolve) => {
      const done = () => resolve();
      wordmark.addEventListener("load", done, { once: true });
      wordmark.addEventListener("error", done, { once: true });
    });
  }

  function measureMascotFlyFromS(wrap, wordmark) {
    if (!wrap || !wordmark) return { x: 96, y: 0 };
    const wr = wrap.getBoundingClientRect();
    const wod = wordmark.getBoundingClientRect();
    // 시작·종료 높이는 동일(워드마크/홈 세로 중앙), 중간만 아래로 우회
    const startX = wod.right + wr.width * 0.55;
    const startY = wod.top + wod.height * 0.5;
    const homeX = wr.left + wr.width * 0.5;
    const homeY = wr.top + wr.height * 0.5;
    return { x: startX - homeX, y: startY - homeY };
  }

  function stopMascotMotion(mascot) {
    if (!mascot) return;
    if (mascot._motionTimer) {
      clearTimeout(mascot._motionTimer);
      mascot._motionTimer = 0;
    }
    mascot.dataset.motionRunning = "0";
  }

  // 인트로 전용: 위치 이동과 프레임 1→54를 같은 진행도로 맞춘 뒤 54 고정
  function runMascotIntroSequence(mascot, options) {
    if (!mascot || mascot.dataset.motionRunning === "1") return;
    mascot.dataset.motionRunning = "1";
    const holdMs = options.holdMs || 0;
    const moveMs = options.moveMs;
    const onUpdate = options.onUpdate;
    const onDone = options.onDone;
    const duration = holdMs + moveMs;
    const started = performance.now();
    const interval = 1000 / MASCOT_FRAME_FPS;
    let lastFrame = 0;

    const tick = () => {
      const now = performance.now();
      const local = Math.max(0, now - started);
      const moving = Math.max(0, local - holdMs);
      // 위치·프레임 같은 선형 진행 → 도착과 동시에 54
      const e = local < holdMs ? 0 : Math.min(1, moving / moveMs);
      let frame = 1;
      if (local >= holdMs) {
        frame = e >= 1
          ? MASCOT_FRAME_COUNT
          : Math.min(MASCOT_FRAME_COUNT, 1 + Math.floor(e * (MASCOT_FRAME_COUNT - 1)));
      }
      if (frame !== lastFrame) {
        lastFrame = frame;
        mascot.src = mascotFrameSrc(frame);
      }
      if (typeof onUpdate === "function") onUpdate(local, e, e, frame);
      if (local >= duration) {
        stopMascotMotion(mascot);
        mascot.src = mascotFrameSrc(MASCOT_REST_FRAME);
        if (typeof onDone === "function") onDone();
        return;
      }
      mascot._motionTimer = setTimeout(tick, interval);
    };
    mascot._motionTimer = setTimeout(tick, 0);
  }

  function playMascotIntro() {
    const wrap = document.getElementById("sss-mascot-wrap");
    const mascot = document.getElementById("sss-mascot");
    const wordmark = document.getElementById("sss-wordmark");
    if (!wrap || !mascot) return;
    const reduce = window.matchMedia("(prefers-reduced-motion: reduce)").matches;
    try {
      sessionStorage.removeItem("sss-mascot-intro-seen");
      sessionStorage.removeItem("sss-mascot-intro-seen-v2");
    } catch (_) {}
    if (reduce) {
      wrap.classList.add("is-ready");
      mascot.src = mascotFrameSrc(MASCOT_REST_FRAME);
      return;
    }

    const framesReady = new Promise((resolve) => whenIdleAfterLoad(() => resolve(preloadMascotFrames())));
    Promise.all([waitWordmarkReady(wordmark), framesReady]).then((res) => {
      if (!res[1]) {
        mascot.src = mascotFrameSrc(MASCOT_REST_FRAME);
        wrap.classList.add("is-ready");
        return;
      }
      requestAnimationFrame(() => {
        const fly = measureMascotFlyFromS(wrap, wordmark);
        if (!(fly.x > 8)) {
          const wod = wordmark ? wordmark.getBoundingClientRect() : null;
          const wr = wrap.getBoundingClientRect();
          fly.x = wod ? Math.max(64, wod.width + wr.width * 0.55 + 4) : 96;
          fly.y = 0;
        }
        const holdMs = 450;
        const moveMs = (MASCOT_FRAME_COUNT / MASCOT_FRAME_FPS) * 1000; // 54프레임 1회

        wrap.classList.add("is-intro");
        wrap.classList.remove("is-ready");
        wrap.querySelectorAll(".sss-mascot-trail").forEach((el) => el.remove());
        mascot.src = mascotFrameSrc(1);
        mascot.style.opacity = "1";
        mascot.style.transform = "translate(" + fly.x.toFixed(2) + "px, " + fly.y.toFixed(2) + "px) scale(0.85)";

        runMascotIntroSequence(mascot, {
          holdMs: holdMs,
          moveMs: moveMs,
          onUpdate: (_local, _p, e) => {
            const x = fly.x * (1 - e);
            // 시작·종료 Y는 fly.y→0, 중간만 글자 아래로 우회
            const y = fly.y * (1 - e) + Math.sin(e * Math.PI) * 18;
            const scale = 0.85 + 0.15 * e;
            mascot.style.opacity = "1";
            mascot.style.transform = "translate(" + x.toFixed(2) + "px, " + y.toFixed(2) + "px) scale(" + scale.toFixed(3) + ")";
          },
          onDone: () => {
            wrap.classList.remove("is-intro");
            wrap.querySelectorAll(".sss-mascot-trail").forEach((el) => el.remove());
            mascot.style.opacity = "";
            mascot.style.transform = "";
            mascot.src = mascotFrameSrc(MASCOT_REST_FRAME);
            wrap.classList.add("is-ready");
          }
        });
      });
    });
  }

  if (document.readyState === "loading") {
    document.addEventListener("DOMContentLoaded", playMascotIntro);
  } else {
    playMascotIntro();
  }

  function closeHeaderPopovers() {
    setCosmoIdOpen(false);
    setAlertsOpen(false);
  }

  function setMobileMenuOpen(open) {
    if (!mobileMenu || !mobileMenuBtn || !mobileMenuIcon) return;
    if (open) {
      setHeaderSearchOpen(false);
      closeHeaderPopovers();
    }
    mobileMenu.classList.toggle("hidden", !open);
    mobileMenuBtn.setAttribute("aria-expanded", open ? "true" : "false");
    mobileMenuBtn.setAttribute("aria-label", open ? "메뉴 닫기" : "메뉴 열기");
    mobileMenuIcon.textContent = open ? "close" : "menu";
  }

  if (mobileMenuBtn && mobileMenu) {
    mobileMenuBtn.addEventListener("click", function () {
      const willOpen = mobileMenu.classList.contains("hidden");
      setMobileMenuOpen(willOpen);
    });

    mobileMenu.querySelectorAll(".mobile-nav-toggle").forEach(function (btn) {
      btn.setAttribute("aria-expanded", "false");
      btn.addEventListener("click", function () {
        const group = btn.closest(".mobile-nav-group");
        const panel = group && group.querySelector(".mobile-nav-panel");
        const icon = btn.querySelector(".material-symbols-outlined");
        if (!panel) return;
        const willOpen = panel.classList.contains("hidden");
        panel.classList.toggle("hidden", !willOpen);
        btn.setAttribute("aria-expanded", String(willOpen));
        if (icon) icon.style.transform = willOpen ? "rotate(180deg)" : "";
      });
    });
  }

  document.addEventListener("keydown", function (event) {
    if (event.key === "Escape" && mobileMenu && !mobileMenu.classList.contains("hidden")) {
      setMobileMenuOpen(false);
      mobileMenuBtn.focus();
    }
  });
  window.addEventListener("resize", function () {
    if (window.innerWidth >= 1024) {
      setMobileMenuOpen(false);
      setHeaderSearchOpen(false);
    }
  });

  window.addEventListener("scroll", function () {
    if (!header) return;
    let currentScroll = window.pageYOffset || document.documentElement.scrollTop;

    if (mobileMenu && !mobileMenu.classList.contains("hidden")) {
      header.style.transform = "translateY(0)";
      lastScrollTop = currentScroll;
      return;
    }
    if (currentScroll > lastScrollTop && currentScroll > 100) {
      header.style.transform = "translateY(-100%)";
      setMobileMenuOpen(false);
    } else {
      header.style.transform = "translateY(0)";
    }
    lastScrollTop = currentScroll <= 0 ? 0 : currentScroll;
  }, false);

  function headerSearchRoot() {
    return document.querySelector("[data-header-search]");
  }

  function isCompactHeader() {
    return window.matchMedia("(max-width: 1023px)").matches;
  }

  let headerSearchIgnoreCloseUntil = 0;

  function setHeaderSearchOpen(open) {
    const headerSearch = headerSearchRoot();
    if (!headerSearch) return;
    const searchInput = headerSearch.querySelector("[data-header-search-input]");
    const searchOpen = headerSearch.querySelector("[data-header-search-open]");
    if (!isCompactHeader()) {
      headerSearch.classList.remove("is-open");
      if (searchInput) searchInput.removeAttribute("tabindex");
      if (searchOpen) searchOpen.setAttribute("aria-expanded", "false");
      return;
    }
    if (open) {
      setMobileMenuOpen(false);
      closeHeaderPopovers();
    }
    headerSearch.classList.toggle("is-open", open);
    if (searchOpen) {
      searchOpen.setAttribute("aria-expanded", open ? "true" : "false");
      searchOpen.setAttribute("aria-label", open ? "검색 닫기" : "검색 열기");
    }
    if (!searchInput) return;
    if (open) {
      headerSearchIgnoreCloseUntil = Date.now() + 500;
      searchInput.removeAttribute("tabindex");
      window.setTimeout(function () {
        searchInput.focus();
        try { searchInput.select(); } catch (_) {}
      }, 0);
    } else {
      searchInput.setAttribute("tabindex", "-1");
      searchInput.blur();
    }
  }

  (function bindHeaderSearch() {
    const headerSearch = headerSearchRoot();
    if (!headerSearch) return;
    const searchOpen = headerSearch.querySelector("[data-header-search-open]");
    const searchInput = headerSearch.querySelector("[data-header-search-input]");
    if (isCompactHeader() && searchInput) searchInput.setAttribute("tabindex", "-1");
    if (!searchOpen) return;
    searchOpen.setAttribute("aria-expanded", "false");

    function openFromToggle(event) {
      if (event.type === "pointerdown" && event.button != null && event.button !== 0) return;
      event.preventDefault();
      event.stopPropagation();
      setHeaderSearchOpen(true);
    }

    searchOpen.addEventListener("pointerdown", openFromToggle);
    searchOpen.addEventListener("click", openFromToggle);
  })();

  document.addEventListener("keydown", function (event) {
    const headerSearch = headerSearchRoot();
    if (event.key !== "Escape" || !headerSearch || !headerSearch.classList.contains("is-open")) return;
    setHeaderSearchOpen(false);
    const searchOpen = headerSearch.querySelector("[data-header-search-open]");
    if (searchOpen) searchOpen.focus();
  });

  document.addEventListener("pointerdown", function (event) {
    if (Date.now() < headerSearchIgnoreCloseUntil) return;
    const headerSearch = headerSearchRoot();
    if (!headerSearch || !headerSearch.classList.contains("is-open")) return;
    const target = event.target;
    if (target instanceof Node && headerSearch.contains(target)) return;
    const searchInput = headerSearch.querySelector("[data-header-search-input]");
    if (searchInput && searchInput.value.trim()) return;
    setHeaderSearchOpen(false);
  });

  const ALERTS_CATALOG_KEY = "site-alerts-catalog-sig";
  const cosmoOpens = document.querySelectorAll("[data-cosmo-id-open]");
  const cosmoPanel = document.querySelector("[data-cosmo-id-panel]");
  const alertsOpens = document.querySelectorAll("[data-alerts-open]");
  const alertsPanel = document.querySelector("[data-alerts-panel]");
  const alertsBadges = document.querySelectorAll("[data-alerts-badge]");
  let alertsCache = null;

  function nodeListContains(nodes, target) {
    return Array.from(nodes).some((node) => node.contains(target));
  }

  function setExpanded(nodes, open) {
    nodes.forEach((node) => node.setAttribute("aria-expanded", open ? "true" : "false"));
  }

  function setCosmoIdOpen(open) {
    if (!cosmoPanel) return;
    if (open) {
      setMobileMenuOpen(false);
      setHeaderSearchOpen(false);
      setAlertsOpen(false);
    }
    cosmoPanel.hidden = !open;
    setExpanded(cosmoOpens, open);
    if (open) {
      const input = cosmoPanel.querySelector("[data-cosmo-id-input]");
      if (input) requestAnimationFrame(() => input.focus());
    }
  }

  function setAlertsOpen(open) {
    if (!alertsPanel) return;
    alertsPanel.hidden = !open;
    setExpanded(alertsOpens, open);
    if (open) {
      setMobileMenuOpen(false);
      setHeaderSearchOpen(false);
      setCosmoIdOpen(false);
      loadAlerts(true);
    }
  }

  // Separate preferences from read state. Existing catalog read key stays compatible.
  const ALERTS_PREF_KEY = "site-alerts-preferences-v1";
  const ALERTS_SEEN_KEY = "site-alerts-seen-v1";
  const alertTypes = [
    { key: "objekts", label: "오브젝트", empty: "새로 출시된 오브젝트가 없습니다." },
    { key: "notices", label: "코스모 공지" },
    { key: "rooms", label: "코스모 룸" },
    { key: "lives", label: "라이브" }
  ];
  function readStoredObject(key) {
    try {
      const value = JSON.parse(localStorage.getItem(key) || "{}");
      return value && typeof value === "object" && !Array.isArray(value) ? value : {};
    } catch (_) { return {}; }
  }
  let alertPrefs = readStoredObject(ALERTS_PREF_KEY);
  let alertSeen = readStoredObject(ALERTS_SEEN_KEY);
  try { if (!alertSeen.objekts) alertSeen.objekts = localStorage.getItem(ALERTS_CATALOG_KEY) || ""; } catch (_) {}
  function enabled(key) { return alertPrefs[key] !== false; }
  function alertItems(data, key) {
    return data && Array.isArray(data[key]) ? data[key].filter(item => item && typeof item === "object").slice(0, key === "objekts" ? 3 : 10) : [];
  }
  function sourceReady(data, key) {
    if (key === "objekts") return !!data;
    return !!(data && (data.sources?.[key] === "ready" || (data.sources?.[key] == null && Array.isArray(data[key]))));
  }
  function signature(data, key) {
    const items = alertItems(data, key);
    if (!items.length || !sourceReady(data, key)) return "";
    if (key === "objekts" && data.catalogSig) return String(data.catalogSig);
    return JSON.stringify(items.map(item => [item.id || "", item.createdAt || "", item.href || "", item.label || item.title || ""]));
  }
  function markAlertsSeen(data) {
    if (!data) return;
    alertTypes.forEach(({key}) => {
      if (!enabled(key)) return;
      const sig = signature(data, key);
      if (sig) alertSeen[key] = sig;
    });
    try {
      localStorage.setItem(ALERTS_SEEN_KEY, JSON.stringify(alertSeen));
      if (enabled("objekts") && alertSeen.objekts) localStorage.setItem(ALERTS_CATALOG_KEY, alertSeen.objekts);
    } catch (_) {}
    alertsBadges.forEach(badge => { badge.hidden = true; });
  }
  function hasUnreadAlerts(data) {
    return alertTypes.some(({key}) => {
      const sig = signature(data, key);
      return enabled(key) && !!sig && sig !== alertSeen[key];
    });
  }
  function safeAlertHref(value, fallback) {
    try {
      const url = new URL(String(value || ""), location.origin);
      return url.origin === location.origin || url.protocol === "https:" ? url.href : fallback;
    } catch (_) { return fallback; }
  }
  function renderAlerts(data) {
    if (!alertsPanel) return;
    const status = alertsPanel.querySelector("[data-alerts-status]");
    const body = alertsPanel.querySelector("[data-alerts-body]");
    if (!body) return;
    body.replaceChildren();
    if (!data) {
      if (status) { status.hidden = false; status.textContent = "알림을 불러오지 못했습니다."; }
      return;
    }
    if (status) status.hidden = true;
    alertTypes.forEach(({key}) => {
      const source = alertsPanel.querySelector('[data-alert-source="' + key + '"]');
      if (source) source.textContent = sourceReady(data, key) ? "연동됨" : "연동 예정";
    });
    const active = alertTypes.filter(({key}) => enabled(key));
    if (!active.length) {
      const empty = document.createElement("p");
      empty.className = "site-header-popover__empty";
      empty.textContent = "모든 알림이 꺼져 있습니다. 설정에서 다시 켤 수 있습니다.";
      body.appendChild(empty);
      return;
    }
    let rendered = false;
    active.forEach(({key, label}) => {
      if (!sourceReady(data, key)) return;
      const items = alertItems(data, key);
      if (!items.length) return;
      rendered = true;
      const section = document.createElement("section");
      section.className = "ed-alert-group";
      const heading = document.createElement("h3");
      heading.textContent = label;
      section.appendChild(heading);
      if (key === "objekts") {
        const drop = document.createElement("a");
        drop.className = "site-header-popover__drop";
        drop.href = "/cosmo/objekts";
        drop.textContent = "오브젝트 드롭시간입니다";
        section.appendChild(drop);
      }
      const list = document.createElement("ul");
      list.className = "site-header-popover__list";
      items.forEach(item => {
        const li = document.createElement("li");
        const link = document.createElement("a");
        const fallback = key === "objekts" ? "/cosmo/objekts" : "/";
        const title = item.label || item.title || label;
        if (item.href || key === "objekts") {
          link.href = safeAlertHref(item.href || fallback, fallback);
          link.textContent = String(title);
          li.appendChild(link);
        } else {
          const copy = document.createElement("span");
          copy.className = "ed-alert-item";
          copy.textContent = String(title);
          li.appendChild(copy);
        }
        list.appendChild(li);
      });
      section.appendChild(list);
      body.appendChild(section);
    });
    if (!rendered) {
      const empty = document.createElement("p");
      empty.className = "site-header-popover__empty";
      empty.textContent = active.length === 1 && active[0].key === "objekts" ||
        (enabled("objekts") && active.every(({key}) => key === "objekts" || !sourceReady(data, key)))
        ? "새로 출시된 오브젝트가 없습니다." : "새로운 알림이 없습니다.";
      body.appendChild(empty);
    }
    if (active.some(({key}) => !sourceReady(data, key))) {
      const note = document.createElement("p");
      note.className = "ed-alert-source-note";
      note.textContent = "코스모 공지·룸·라이브는 데이터 연동 후 알림이 표시됩니다.";
      body.appendChild(note);
    }
  }
  if (alertsPanel) {
    const toggle = alertsPanel.querySelector("[data-alerts-settings-toggle]");
    const settings = alertsPanel.querySelector("[data-alerts-settings]");
    if (toggle && settings) {
      toggle.addEventListener("click", () => {
        settings.hidden = !settings.hidden;
        toggle.setAttribute("aria-expanded", String(!settings.hidden));
      });
      const switches = Array.from(settings.querySelectorAll("[data-alert-pref]"));
      const sync = () => switches.forEach(input => { input.checked = enabled(input.dataset.alertPref); });
      sync();
      switches.forEach(input => input.addEventListener("change", () => {
        alertPrefs[input.dataset.alertPref] = input.checked;
        const status = settings.querySelector("[data-alert-save-status]");
        try {
          localStorage.setItem(ALERTS_PREF_KEY, JSON.stringify(alertPrefs));
          if (status) status.textContent = "알림 설정 저장됨";
        } catch (_) { if (status) status.textContent = "현재 탭에만 적용됩니다."; }
        if (alertsCache) { renderAlerts(alertsCache); markAlertsSeen(alertsCache); }
      }));
      window.addEventListener("storage", event => {
        if (event.key !== ALERTS_PREF_KEY && event.key !== ALERTS_SEEN_KEY) return;
        alertPrefs = readStoredObject(ALERTS_PREF_KEY);
        alertSeen = readStoredObject(ALERTS_SEEN_KEY);
        sync();
        if (alertsCache) {
          alertsBadges.forEach(badge => { badge.hidden = !hasUnreadAlerts(alertsCache); });
          if (!alertsPanel.hidden) renderAlerts(alertsCache);
        }
      });
    }
  }

  function loadAlerts(markSeen) {
    const apply = (data) => {
      alertsCache = data;
      alertsBadges.forEach((badge) => { badge.hidden = !hasUnreadAlerts(data); });
      if (markSeen && alertsPanel && !alertsPanel.hidden) {
        renderAlerts(data);
        markAlertsSeen(data);
      }
    };
    if (alertsCache && markSeen) apply(alertsCache);
    fetch("/api/site/alerts", { headers: { Accept: "application/json" } })
      .then((res) => (res.ok ? res.json() : Promise.reject()))
      .then(apply)
      .catch(() => {
        alertsBadges.forEach((badge) => { badge.hidden = true; });
        if (markSeen) renderAlerts(null);
      });
  }

  if (cosmoPanel) {
    cosmoOpens.forEach((btn) => {
      btn.addEventListener("click", function (event) {
        event.preventDefault();
        event.stopPropagation();
        setCosmoIdOpen(cosmoPanel.hidden);
      });
    });
  }
  if (alertsPanel) {
    alertsOpens.forEach((btn) => {
      btn.addEventListener("click", function (event) {
        event.preventDefault();
        event.stopPropagation();
        setAlertsOpen(alertsPanel.hidden);
      });
    });
  }

  document.addEventListener("keydown", function (event) {
    if (event.key !== "Escape") return;
    if (cosmoPanel && !cosmoPanel.hidden) {
      setCosmoIdOpen(false);
      const visible = Array.from(cosmoOpens).find((btn) => btn.offsetParent !== null);
      if (visible) visible.focus();
      return;
    }
    if (alertsPanel && !alertsPanel.hidden) {
      setAlertsOpen(false);
      const visible = Array.from(alertsOpens).find((btn) => btn.offsetParent !== null);
      if (visible) visible.focus();
    }
  });

  document.addEventListener("pointerdown", function (event) {
    const target = event.target;
    if (!(target instanceof Node)) return;
    if (cosmoPanel && !cosmoPanel.hidden) {
      const wrap = cosmoPanel.closest(".site-header-popover-wrap") || cosmoPanel;
      if (!wrap.contains(target) && !nodeListContains(cosmoOpens, target)) setCosmoIdOpen(false);
    }
    if (alertsPanel && !alertsPanel.hidden) {
      const wrap = alertsPanel.closest(".site-header-popover-wrap") || alertsPanel;
      if (!wrap.contains(target) && !nodeListContains(alertsOpens, target)) setAlertsOpen(false);
    }
  });

  loadAlerts(false);
})();

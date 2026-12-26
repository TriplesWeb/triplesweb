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

  const ALERTS_READ_KEY = "site-alerts-read-ids";
  const ALERTS_POLL_MS = 300000;
  const ALERT_WEEKDAYS = ["일", "월", "화", "수", "목", "금", "토"];
  const alertKinds = {
    OBJEKT: ["오브젝트", "layers"], RELEASE: ["앨범 발매", "album"],
    BIRTHDAY: ["생일", "favorite"], ANNIVERSARY: ["기념일", "calendar_today"],
    CONCERT: ["콘서트", "graphic_eq"], FANMEETING: ["팬미팅", "groups"],
    EVENT: ["행사", "event"]
  };
  function readStoredAlertIds() {
    try {
      const saved = JSON.parse(localStorage.getItem(ALERTS_READ_KEY));
      if (Array.isArray(saved)) return new Set(saved.filter((id) => typeof id === "string"));
    } catch (_) {}
    return new Set();
  }
  let readAlertIds = readStoredAlertIds();
  const openedUnread = new Set();
  let lastAlertCheck = 0;
  let midnightTimer;
  let alertsRequest;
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
    if (open) {
      setMobileMenuOpen(false);
      setHeaderSearchOpen(false);
      setCosmoIdOpen(false);
    } else {
      openedUnread.clear();
    }
    alertsPanel.hidden = !open;
    setExpanded(alertsOpens, open);
    if (!open) return;
    if (alertsCache) showAndReadAlerts();
    if (alertsNeedRefresh()) loadAlerts();
  }

  function alertsToday() {
    const parts = new Intl.DateTimeFormat("en", {
      timeZone: "Asia/Seoul", year: "numeric", month: "2-digit", day: "2-digit"
    }).formatToParts(new Date());
    const part = (type) => parts.find((entry) => entry.type === type).value;
    return part("year") + "-" + part("month") + "-" + part("day");
  }

  function alertsNeedRefresh() {
    return alertsCache?.today !== alertsToday() || Date.now() - lastAlertCheck >= ALERTS_POLL_MS;
  }

  function formatAlertDate(isoDate) {
    const match = typeof isoDate === "string" && /^(\d{4})-(\d{2})-(\d{2})$/.exec(isoDate.trim());
    if (!match) return isoDate || "";
    const year = Number(match[1]);
    const month = Number(match[2]);
    const day = Number(match[3]);
    const weekday = ALERT_WEEKDAYS[new Date(Date.UTC(year, month - 1, day)).getUTCDay()] || "";
    return month + "월 " + day + "일 " + weekday;
  }

  function pruneAlertIds(ids, today, currentIds) {
    const prefix = today ? today + ":" : "";
    const next = new Set();
    for (const id of ids) {
      if (/^\d{4}-\d{2}-\d{2}:/.test(id)) {
        if (!prefix || id.startsWith(prefix)) next.add(id);
      } else if (currentIds && currentIds.has(id)) {
        next.add(id);
      }
    }
    return next;
  }

  function syncAndSaveAlertIds(today, currentIds) {
    const merged = readStoredAlertIds();
    for (const id of readAlertIds) merged.add(id);
    readAlertIds = pruneAlertIds(merged, today, currentIds);
    try { localStorage.setItem(ALERTS_READ_KEY, JSON.stringify([...readAlertIds])); } catch (_) {}
  }

  function updateAlertBadges() {
    const count = (alertsCache?.items || []).filter((item) => !readAlertIds.has(item.id)).length;
    alertsBadges.forEach((badge) => { badge.hidden = count === 0; });
    alertsOpens.forEach((button) => {
      button.setAttribute("aria-label", count ? "알림, 새 알림 " + count + "개" : "알림");
    });
  }

  function alertUrl(value, image) {
    if (typeof value !== "string" || !value || /[\\\s]/.test(value)) return "";
    try {
      const url = new URL(value, location.origin);
      if (value.startsWith("/") && url.origin === location.origin) return url.pathname + url.search + url.hash;
      if (image && url.protocol === "https:") {
        const host = url.hostname.toLowerCase();
        if (host === "resources.cosmo.fans" || host.endsWith(".cosmo.fans")
            || host === "media.objekt.top" || host === "i.namu.wiki"
            || host === "img.youtube.com" || host === "i.ytimg.com"
            || host === "imagedelivery.net" || host.endsWith(".mzstatic.com")) {
          return url.href;
        }
      }
    } catch (_) {}
    return "";
  }

  function alertText(tag, className, value) {
    const node = document.createElement(tag);
    if (className) node.className = className;
    node.textContent = value || "";
    return node;
  }

  function alertIcon(icon) {
    const box = document.createElement("span");
    box.className = "site-alerts-item__icon";
    box.setAttribute("aria-hidden", "true");
    box.append(alertText("span", "material-symbols-outlined", icon));
    return box;
  }

  function showAndReadAlerts() {
    if (!alertsCache || alertsPanel.hidden) return;
    const status = alertsPanel.querySelector("[data-alerts-status]");
    const body = alertsPanel.querySelector("[data-alerts-body]");
    const date = alertsPanel.querySelector("[data-alerts-date]");
    if (date) {
      if (alertsCache.today) date.setAttribute("datetime", alertsCache.today);
      date.textContent = formatAlertDate(alertsCache.today);
    }
    status.hidden = true;
    const focusedId = document.activeElement?.dataset.alertId;
    const stored = readStoredAlertIds();
    for (const id of stored) readAlertIds.add(id);
    const list = document.createElement("ul");
    list.className = "site-alerts-list";
    const currentIds = new Set(alertsCache.items.map((item) => item.id));
    for (const item of alertsCache.items) {
      if (!readAlertIds.has(item.id)) openedUnread.add(item.id);
      readAlertIds.add(item.id);
      const [label, icon] = alertKinds[item.type] || alertKinds.EVENT;
      const row = document.createElement("li");
      const href = alertUrl(item.href, false);
      const card = document.createElement(href ? "a" : "div");
      const isUnread = openedUnread.has(item.id);
      card.className = "site-alerts-item" + (isUnread ? " is-unread" : "");
      card.dataset.alertId = item.id;
      if (href) card.href = href;
      if (/^#(?:[a-f0-9]{3}|[a-f0-9]{6})$/i.test(item.color)) card.style.setProperty("--alert-color", item.color);
      const imageUrl = alertUrl(item.imageUrl, true);
      if (imageUrl) {
        const image = document.createElement("img");
        image.src = imageUrl;
        image.width = 40;
        image.height = 40;
        image.decoding = "async";
        image.referrerPolicy = "no-referrer";
        image.dataset.noPlaceholder = "1";
        image.alt = "";
        image.addEventListener("error", () => image.replaceWith(alertIcon(icon)), { once: true });
        card.append(image);
      } else {
        card.append(alertIcon(icon));
      }
      const copy = document.createElement("span");
      copy.className = "site-alerts-item__copy";
      const kindLine = document.createElement("small");
      kindLine.className = "site-alerts-item__kind";
      kindLine.append(alertText("span", "", label));
      if (isUnread) {
        const badge = document.createElement("span");
        badge.className = "site-alerts-new";
        const dot = document.createElement("span");
        dot.className = "site-alerts-new__dot";
        dot.setAttribute("aria-hidden", "true");
        badge.append(dot, document.createTextNode("새 알림"));
        kindLine.append(badge);
      }
      copy.append(kindLine, alertText("strong", "site-alerts-item__title", item.title));
      if (item.detail) copy.append(alertText("span", "site-alerts-item__detail", item.detail));
      card.append(copy);
      row.append(card);
      list.append(row);
    }
    body.replaceChildren(alertsCache.items.length ? list :
      alertText("p", "site-header-popover__empty", "오늘 새 알림이 없습니다."));
    if (focusedId) Array.from(list.querySelectorAll("a")).find((link) => link.dataset.alertId === focusedId)?.focus();
    syncAndSaveAlertIds(alertsCache.today || alertsToday(), currentIds);
    updateAlertBadges();
  }

  function loadAlerts() {
    if (!alertsPanel || alertsRequest) return;
    alertsRequest = fetch("/api/site/alerts", { cache: "no-store", headers: { Accept: "application/json" } })
      .then((response) => {
        if (!response.ok) throw new Error("alerts");
        return response.json();
      })
      .then((data) => {
        const items = Array.isArray(data.items) ? data.items.filter((item) => item && typeof item.id === "string") : [];
        if (alertsCache?.today !== data.today) openedUnread.clear();
        alertsCache = { ...data, items };
        lastAlertCheck = Date.now();
        const ids = new Set(items.map((item) => item.id));
        syncAndSaveAlertIds(data.today || alertsToday(), ids);
        updateAlertBadges();
        showAndReadAlerts();
        clearTimeout(midnightTimer);
        if (Number.isFinite(data.nextRefreshMs) && data.nextRefreshMs >= 0) {
          midnightTimer = setTimeout(() => {
            if (!document.hidden) loadAlerts();
          }, data.nextRefreshMs + 1000 + Math.random() * 4000);
        }
      })
      .catch(() => {
        if (alertsCache || alertsPanel.hidden) return;
        const status = alertsPanel.querySelector("[data-alerts-status]");
        status.hidden = false;
        status.textContent = "알림을 불러오지 못했습니다.";
      })
      .finally(() => { alertsRequest = null; });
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

  if (alertsPanel) {
    loadAlerts();
    setInterval(() => { if (!document.hidden) loadAlerts(); }, ALERTS_POLL_MS);
    document.addEventListener("visibilitychange", () => {
      if (!document.hidden && alertsNeedRefresh()) loadAlerts();
    });
    window.addEventListener("storage", (event) => {
      if (event.key !== ALERTS_READ_KEY && event.key !== null) return;
      readAlertIds = readStoredAlertIds();
      updateAlertBadges();
    });
  }
})();

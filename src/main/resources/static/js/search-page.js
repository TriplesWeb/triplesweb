(() => {
  "use strict";
  const root = document.querySelector("[data-search-results]");
  if (!root) return;
  const tabs = root.querySelector(".search-tabs");
  const header = document.getElementById("top-header");

  function syncHeaderOffset() {
    if (!header) return;
    const hidden = /translateY\(-/.test(header.style.transform || "");
    const height = Math.max(0, Math.round(header.getBoundingClientRect().height));
    root.style.setProperty("--search-header-height", height + "px");
    root.style.setProperty("--search-tabs-top", (hidden ? 0 : Math.max(0, height - 1)) + "px");
  }

  if (header) {
    syncHeaderOffset();
    if (window.ResizeObserver) new ResizeObserver(syncHeaderOffset).observe(header);
    if (window.MutationObserver) {
      new MutationObserver(syncHeaderOffset).observe(header, { attributes: true, attributeFilter: ["style"] });
    }
    window.addEventListener("scroll", syncHeaderOffset, { passive: true });
    window.addEventListener("resize", syncHeaderOffset, { passive: true });
  }

  function replaceWithIcon(img) {
    const iconName = img.dataset.fallbackIcon;
    if (!iconName || !img.parentNode) return;
    const wrap = img.parentElement;
    const icon = document.createElement("span");
    icon.className = "material-symbols-outlined search-fallback-icon";
    icon.setAttribute("aria-hidden", "true");
    icon.textContent = iconName;
    img.replaceWith(icon);
    if (wrap) wrap.classList.add("is-fallback");
  }

  function checkBrokenImages(scope) {
    (scope || root).querySelectorAll("img[data-fallback-icon]").forEach((img) => {
      if (img.getAttribute("src") && img.complete && img.naturalWidth === 0) {
        replaceWithIcon(img);
      }
    });
  }

  root.addEventListener("error", (event) => {
    const img = event.target;
    if (img instanceof HTMLImageElement && img.dataset.fallbackIcon) {
      replaceWithIcon(img);
    }
  }, true);

  const chips = [...tabs.querySelectorAll("[data-search-chip]")];
  const chipFor = (id) => chips.find((chip) => chip.dataset.searchChip === id);
  const sectionFor = (id) => document.getElementById("search-" + id);

  function centerActiveChip(chip) {
    if (!chip || !tabs || tabs.scrollWidth <= tabs.clientWidth + 1) return;
    const left = chip.offsetLeft - (tabs.clientWidth - chip.offsetWidth) / 2;
    tabs.scrollLeft = Math.max(0, Math.min(left, tabs.scrollWidth - tabs.clientWidth));
  }

  function firstVisibleTarget(id) {
    const reps = root.querySelector(".search-representatives");
    const hasReps = Boolean(reps && reps.children.length > 0);
    if (id === "about") {
      if (hasReps) return reps;
      const aboutSec = sectionFor("about");
      return aboutSec && !aboutSec.hidden ? aboutSec : null;
    }
    if (id === "all") {
      return [...root.querySelectorAll(".search-section")].find((sec) => !sec.hidden) || (hasReps ? reps : null);
    }
    const sec = sectionFor(id);
    return sec && !sec.hidden ? sec : root.querySelector("[data-active-empty]:not([hidden])");
  }

  function alignResultsBelowTabs(id) {
    const target = firstVisibleTarget(id);
    if (!target || !tabs) return;
    const tabsRect = tabs.getBoundingClientRect();
    const targetRect = target.getBoundingClientRect();
    if (targetRect.top < tabsRect.bottom + 4) {
      window.scrollBy(0, targetRect.top - (tabsRect.bottom + 12));
    }
  }

  function activate(id, options) {
    if (!chipFor(id)) id = "all";
    root.dataset.activeTab = id;
    let currentChip = null;
    chips.forEach((chip) => {
      if (chip.dataset.searchChip === id) {
        chip.setAttribute("aria-current", "page");
        currentChip = chip;
      } else {
        chip.removeAttribute("aria-current");
      }
    });
    updateEmpty();
    centerActiveChip(currentChip);
    if (options && options.align) {
      requestAnimationFrame(() => alignResultsBelowTabs(id));
    }
  }

  function updateEmpty() {
    const emptyChips = chips.filter((chip) => chip.getAttribute("aria-disabled") === "true");
    for (const chip of emptyChips) tabs.append(chip);
    const labels = emptyChips.map((chip) => chip.dataset.label);
    const emptyNotice = root.querySelector("[data-empty-categories]");
    if (emptyNotice) {
      emptyNotice.textContent = labels.length ? labels.join(" · ") + "에는 결과가 없습니다." : "";
    }
    const activeEmpty = root.querySelector("[data-active-empty]");
    if (activeEmpty) {
      activeEmpty.hidden = !emptyChips.includes(chipFor(root.dataset.activeTab));
    }
    const empty = root.querySelector("[data-search-empty]");
    if (empty) {
      empty.hidden = Boolean(root.querySelector(".search-representatives article, .search-member-card, .search-hits, [data-search-load], [data-search-error], [data-search-shortcuts]"));
    }
  }

  const inFlight = new WeakMap();
  function load(section) {
    if (!section?.dataset.searchLoad || inFlight.has(section)) return inFlight.get(section);
    section.setAttribute("aria-busy", "true");
    const chip = chipFor(section.dataset.searchSection);
    const count = chip.querySelector("[data-tab-count]");
    const url = section.dataset.searchLoad;
    const request = fetch(url, { headers: { "X-Requested-With": "fetch" } })
      .then((response) => {
        if (!response.ok) throw new Error("search response");
        return response.text();
      })
      .then((html) => {
        const holder = document.createElement("template");
        holder.innerHTML = html.trim();
        const next = holder.content.firstElementChild;
        if (!next || next.dataset.searchSection !== section.dataset.searchSection) throw new Error("search fragment");
        section.replaceWith(next);
        checkBrokenImages(next);
        const label = next.querySelector("[data-search-count]")?.textContent.trim();
        const empty = next.hasAttribute("data-section-empty") || label === "0";
        count.textContent = empty ? "0" : label;
        if (empty) {
          chip.removeAttribute("href");
          chip.setAttribute("aria-disabled", "true");
          next.hidden = true;
        }
        updateEmpty();
      })
      .catch(() => {
        delete section.dataset.searchLoad;
        section.dataset.searchError = "";
        count.textContent = "오류";
        const placeholder = section.querySelector(".search-skeleton, .search-section__empty");
        const retry = document.createElement("button");
        retry.type = "button";
        retry.textContent = "다시 시도";
        retry.addEventListener("click", () => {
          section.dataset.searchLoad = url;
          delete section.dataset.searchError;
          placeholder.textContent = "불러오는 중…";
          load(section);
        });
        placeholder.className = "search-section__empty";
        placeholder.textContent = "결과를 불러오지 못했습니다. ";
        placeholder.append(retry);
        updateEmpty();
      })
      .finally(() => {
        inFlight.delete(section);
        section.removeAttribute("aria-busy");
      });
    inFlight.set(section, request);
    return request;
  }

  if (window.fetch) {
    if (!history.state || typeof history.state.tab !== "string") {
      try {
        history.replaceState({ tab: root.dataset.activeTab || "all", scrollY: window.scrollY }, "", location.href);
      } catch (_) {}
    }
    tabs.addEventListener("click", (event) => {
      const chip = event.target.closest("a[data-search-chip]");
      if (!chip?.href || event.button !== 0 || event.metaKey || event.ctrlKey || event.shiftKey || event.altKey) return;
      event.preventDefault();
      const id = chip.dataset.searchChip;
      if (id === root.dataset.activeTab) {
        alignResultsBelowTabs(id);
        return;
      }
      try {
        history.replaceState({ tab: root.dataset.activeTab || "all", scrollY: window.scrollY }, "", location.href);
        history.pushState({ tab: id, scrollY: null }, "", chip.href);
      } catch (_) {}
      activate(id, { align: true });
      load(sectionFor(id));
    });
    window.addEventListener("popstate", (event) => {
      const id = new URL(location.href).searchParams.get("tab") || "all";
      activate(id);
      load(sectionFor(id));
      if (event.state && typeof event.state.scrollY === "number") {
        const y = event.state.scrollY;
        requestAnimationFrame(() => window.scrollTo(0, y));
      }
    });
    [...root.querySelectorAll("[data-search-load]")].reduce(
      (chain, section) => chain.then(() => load(section)), Promise.resolve()
    );
  }
  updateEmpty();
  centerActiveChip(chipFor(root.dataset.activeTab || "all"));
  checkBrokenImages(root);
})();

(() => {
  const auth = window.AboutAdminAuth;
  let adminConfigured = false;
  let isAdmin = false;

  function getAdminToken() {
    return auth ? auth.getToken() : "";
  }

  function setAdminToken(token) {
    if (auth) auth.setToken(token);
  }

  async function artistFetch(url, options) {
    const opts = options ? { ...options } : {};
    opts.headers = auth ? auth.applyAuthHeaders(opts.headers || {}) : new Headers(opts.headers || {});
    opts.credentials = "same-origin";
    return fetch(url, opts);
  }

  async function readError(res, fallback) {
    try {
      const data = await res.json();
      if (data && (data.detail || data.message || data.error)) {
        return data.detail || data.message || data.error;
      }
      if (typeof data === "string") return data;
    } catch (_) {
      /* ignore */
    }
    try {
      const text = await res.text();
      if (text) return text;
    } catch (_) {
      /* ignore */
    }
    if (res.status === 403) return "관리자 로그인이 필요합니다. 다시 로그인해 주세요.";
    return fallback || "요청에 실패했습니다.";
  }

  function setAdminUi() {
    const page = document.querySelector(".artist-page");
    const hint = document.getElementById("artistAdminHint");
    // 관리자 인증 전에는 소개/멤버 편집 버튼을 표시하지 않는다.
    document.querySelectorAll(".artist-edit-inline").forEach((control) => {
      control.hidden = !isAdmin;
    });
    if (page) page.classList.toggle("is-admin", Boolean(isAdmin));
    if (hint) hint.classList.toggle("hidden", !isAdmin);
  }

  function applyAdminState(state) {
    if (!state) return;
    adminConfigured = Boolean(state.configured);
    isAdmin = Boolean(state.admin);
    if (!isAdmin) setAdminToken("");
    setAdminUi();
  }

  function openModal(id) {
    const modal = document.getElementById(id);
    if (!modal) return;
    modal.classList.remove("hidden");
    modal.classList.add("flex");
    document.body.style.overflow = "hidden";
  }

  function closeModal(id) {
    const modal = document.getElementById(id);
    if (!modal) return;
    modal.classList.add("hidden");
    modal.classList.remove("flex");
    modal.querySelectorAll('[data-file-drop] input[type="file"]').forEach((input) => window.FilePicker?.reset(input));
    const anyOpen = document.querySelector(".artist-modal.flex");
    if (!anyOpen) document.body.style.overflow = "";
  }

  function openLoginModal() {
    if (window.SiteAdmin && typeof window.SiteAdmin.openLogin === "function") {
      window.SiteAdmin.openLogin();
    }
  }

  function paintFrameMask(avatar, frame) {
    if (!avatar || !frame) return;
    const src = frame.currentSrc || frame.src;
    if (!src) return;
    avatar.style.setProperty("--frame-mask", 'url("' + src.replace(/"/g, "") + '")');
    avatar.classList.add("has-frame-mask");
  }

  function bindMemberTabFrames() {
    document.querySelectorAll(".nav-tab-btn[data-member-tab]").forEach((btn, index) => {
      const n = index + 1;
      const frame = btn.querySelector(".artist-tab-frame");
      const avatar = btn.querySelector(".artist-tab-avatar");
      if (!frame) return;
      if (n > 24) {
        frame.hidden = true;
        return;
      }
      frame.onload = () => paintFrameMask(avatar, frame);
      frame.loading = "lazy";
      frame.src = "/images/artist/tab-frames/" + n + ".png";
      frame.hidden = false;
      if (frame.complete && frame.naturalWidth) paintFrameMask(avatar, frame);
    });
  }


  async function loadMemberFeeds(pane) {
    const slot = pane.querySelector('[data-artist-feed-url]');
    if (!slot || slot.dataset.loaded === 'true' || slot.dataset.loading === 'true') return;
    slot.dataset.loading = 'true';slot.setAttribute('aria-busy','true');
    const message=slot.querySelector('.artist-feed-status'), retry=slot.querySelector('[data-artist-feed-retry]');
    message.textContent='멤버 콘텐츠를 불러오는 중…'; retry.hidden=true;
    const abort = new AbortController(), timer = setTimeout(() => abort.abort(), 15000);
    try {
      const response=await fetch(slot.dataset.artistFeedUrl,{headers:{Accept:'text/html'},credentials:'same-origin',signal:abort.signal});
      if(!response.ok || !(response.headers.get('Content-Type')||'').includes('text/html'))throw new Error();
      const html=await response.text();
      const fragment=document.createRange().createContextualFragment(html);
      if(!fragment.querySelector('.member-activities'))throw new Error();
      slot.replaceChildren(fragment);slot.dataset.loaded='true';
    } catch {
      message.textContent='콘텐츠를 불러오지 못했습니다. 다시 시도해 주세요.';retry.hidden=false;
    } finally {clearTimeout(timer);delete slot.dataset.loading;slot.removeAttribute('aria-busy');}
  }

  function bindTabs() {
    const tabButtons = document.querySelectorAll(".nav-tab-btn");
    const tabPanes = document.querySelectorAll("#memberTabContent > .tab-pane");
    document.querySelectorAll("[data-artist-feed-retry]").forEach(button => button.addEventListener("click", () => loadMemberFeeds(button.closest(".tab-pane"))));
    tabPanes.forEach(pane => {pane.hidden = true; pane.classList.add('hidden');});
    tabButtons.forEach(button => {button.setAttribute('aria-selected','false');button.tabIndex=-1;});
    bindMemberTabFrames();
    let activePane = null, activeButton = null;

    function scrollToMemberContent() {
      const content = document.getElementById("memberTabContent");
      if (!content) return;
      const reduce = window.matchMedia && window.matchMedia("(prefers-reduced-motion: reduce)").matches;
      const headerOffset = 72;
      const top = content.getBoundingClientRect().top + window.scrollY - headerOffset;
      window.scrollTo({ top: Math.max(0, top), behavior: reduce ? "auto" : "smooth" });
    }

    function activateTab(targetId, options) {
      if (!targetId) return;
      const btn = Array.from(tabButtons).find(button => button.getAttribute('data-target') === targetId);
      const targetPane = Array.from(tabPanes).find(pane => '#' + pane.id === targetId);
      if (!targetPane || !btn) return;
      if (activePane !== targetPane) {
        if (activePane) {activePane.hidden = true; activePane.classList.add('hidden');}
        if (activeButton) {activeButton.classList.remove('is-active');activeButton.setAttribute('aria-selected','false');activeButton.tabIndex=-1;}
        targetPane.hidden=false; targetPane.classList.remove('hidden');
        btn.classList.add('is-active');btn.setAttribute('aria-selected','true');btn.tabIndex=0;
        activePane=targetPane;activeButton=btn;
      }
      targetPane.querySelectorAll('img[data-member-src]').forEach(image => {
        if (image.loading !== 'lazy') image.fetchPriority = 'high';
        if (image.dataset.memberSrcset) {
          image.srcset = image.dataset.memberSrcset;
          delete image.dataset.memberSrcset;
        }
        image.src = image.dataset.memberSrc;
        delete image.dataset.memberSrc;
      });
      loadMemberFeeds(targetPane);
      if (options && options.scrollToContent) {
        scrollToMemberContent();
      }
    }

    tabButtons.forEach((btn) => {
      btn.addEventListener("click", () => {
        const targetId = btn.getAttribute("data-target");
        activateTab(targetId, { scrollToContent: true });
        if (targetId && targetId.startsWith("#")) {
          const url = new URL(window.location.href);
          url.searchParams.set("tab", targetId.slice(1));
          url.hash = "";
          history.replaceState(null, "", url.pathname + url.search);
        }
      });
    });
    if (window.AboutTabs) {
      window.AboutTabs.enhanceTabs("#triplesTabs", {
        onActivate: (btn) => {
          const targetId = btn.getAttribute("data-target");
          activateTab(targetId, { scrollToContent: true });
          if (targetId && targetId.startsWith("#")) {
            const url = new URL(window.location.href);
            url.searchParams.set("tab", targetId.slice(1));
            url.hash = "";
            history.replaceState(null, "", url.pathname + url.search);
          }
        }
      });
    }

    const allowedTargets = new Set(
      Array.from(document.querySelectorAll("#triplesTabs .nav-tab-btn[data-target]"))
        .map((btn) => btn.getAttribute("data-target"))
        .filter(Boolean)
    );
    const params = new URLSearchParams(window.location.search);
    const tab = params.get("tab");
    const hash = window.location.hash;
    let initial = allowedTargets.has("#triples") ? "#triples" : allowedTargets.values().next().value;
    if (tab && allowedTargets.has("#" + tab)) {
      initial = "#" + tab;
    } else if (hash && allowedTargets.has(hash)) {
      initial = hash;
    }
    activeButton = Array.from(tabButtons).find(button => button.classList.contains('is-active')) || null;
    activateTab(initial);

    window.__artistActivateTab = activateTab;
  }

  function setUnitChecks(selectedIds) {
    if (window.UnitCheckboxGroup) {
      UnitCheckboxGroup.setChecks("#artistEditUnits", selectedIds);
      return;
    }
    const selected = new Set((selectedIds || []).map(String));
    document.querySelectorAll('#artistEditUnits input[type="checkbox"]').forEach((cb) => {
      cb.checked = selected.has(String(cb.value));
    });
  }

  function createLinkRow(title, url) {
    const row = document.createElement("div");
    row.className = "artist-link-row";
    row.innerHTML =
      '<input type="text" class="artist-link-title" placeholder="표시 제목" autocomplete="off">' +
      '<input type="url" class="artist-link-url" placeholder="https://" autocomplete="off">' +
      '<button type="button" class="artist-link-remove" aria-label="링크 삭제">' +
      '<span class="material-symbols-outlined" style="font-size:18px">close</span></button>';
    row.querySelector(".artist-link-title").value = title || "";
    row.querySelector(".artist-link-url").value = url || "";
    row.querySelector(".artist-link-remove").addEventListener("click", () => {
      const box = row.parentElement;
      row.remove();
      if (box && !box.querySelector(".artist-link-row")) {
        box.appendChild(createLinkRow("", ""));
      }
    });
    return row;
  }

  function renderLinkRows(containerId, links) {
    const box = document.getElementById(containerId);
    if (!box) return;
    box.innerHTML = "";
    const list = Array.isArray(links) ? links.filter((l) => l && (l.title || l.url)) : [];
    if (!list.length) {
      box.appendChild(createLinkRow("", ""));
      return;
    }
    list.forEach((link) => box.appendChild(createLinkRow(link.title || "", link.url || "")));
  }

  function collectLinksJson(containerId) {
    const box = document.getElementById(containerId);
    const out = [];
    if (!box) return "[]";
    box.querySelectorAll(".artist-link-row").forEach((row) => {
      const title = (row.querySelector(".artist-link-title")?.value || "").trim();
      const url = (row.querySelector(".artist-link-url")?.value || "").trim();
      if (!title && !url) return;
      out.push({ title: title || url, url });
    });
    return JSON.stringify(out);
  }

  async function refreshAdminStatus() {
    if (window.SiteAdmin && typeof window.SiteAdmin.refresh === "function") {
      const state = await window.SiteAdmin.refresh();
      applyAdminState(state);
      return Boolean(state && state.admin);
    }
    try {
      const res = await artistFetch("/api/about/members/admin/status");
      if (!res.ok) {
        applyAdminState({ configured: false, admin: false });
        return false;
      }
      const status = await res.json();
      applyAdminState(status);
      return Boolean(status.admin);
    } catch (_) {
      applyAdminState({ configured: false, admin: false });
      return false;
    }
  }

  async function requireAdminOrLogin() {
    if (await refreshAdminStatus()) return true;
    openLoginModal();
    return false;
  }

  async function openMemberEdit(artistId) {
    if (!(await requireAdminOrLogin())) return;
    const err = document.getElementById("artistEditError");
    if (err) {
      err.hidden = true;
      err.textContent = "";
    }
    try {
      const res = await artistFetch("/api/about/members/" + artistId);
      if (!res.ok) throw new Error(await readError(res, "멤버 정보를 불러오지 못했습니다."));
      const data = await res.json();
      document.getElementById("artistEditId").value = data.artistId;
      document.getElementById("artistEditName").value = data.name || "";
      document.getElementById("artistEditEngName").value = data.engName || "";
      document.getElementById("artistEditBirthDate").value = data.birthDate || "";
      document.getElementById("artistEditBornPlace").value = data.bornPlace || "";
      document.getElementById("artistEditBirthPlace").value = data.birthPlace || "";
      document.getElementById("artistEditRealName").value = data.realName || "";
      document.getElementById("artistEditMbti").value = data.mbti || "";
      document.getElementById("artistEditNationality").value = data.nationality || "";
      document.getElementById("artistEditRevealDate").value = data.revealDate || "";
      document.getElementById("artistEditDormEntryDate").value = data.dormEntryDate || "";
      document.getElementById("artistEditColor").value = data.color || "#00f5d4";
      renderLinkRows("artistEditSoloLinks", data.soloLinks || []);
      renderLinkRows("artistEditBroadcastLinks", data.broadcastLinks || []);
      document.getElementById("artistEditClearImage").checked = false;
      document.getElementById("artistEditClearSignatureImage").checked = false;
      window.FilePicker?.setOriginal(document.getElementById("artistEditImage"), data.profileImage || "");
      window.FilePicker?.setOriginal(document.getElementById("artistEditSignatureImage"), data.signatureImage || "");
      setUnitChecks(data.unitIds || []);
      document.getElementById("artistEditTitle").textContent = "멤버 수정 — " + (data.name || "");
      openModal("artistEditModal");
    } catch (e) {
      window.SiteFeedback.alert(e.message || "멤버 정보를 불러오지 못했습니다.");
    }
  }

  function openGroupEdit() {
    const err = document.getElementById("artistGroupError");
    if (err) {
      err.hidden = true;
      err.textContent = "";
    }
    const titleEl = document.getElementById("groupTitleDisplay");
    const bodyEl = document.getElementById("groupBodyDisplay");
    const imgEl = document.getElementById("groupImageDisplay");
    document.getElementById("artistGroupTitle").value = (titleEl && titleEl.textContent) || "";
    document.getElementById("artistGroupBody").value = (bodyEl && bodyEl.textContent) || "";
    document.getElementById("artistGroupClearImage").checked = false;
    window.FilePicker?.setOriginal(document.getElementById("artistGroupImage"), imgEl?.getAttribute("src") || "");
    openModal("artistGroupModal");
  }

  function bindAdminUi() {
    for (const [inputId, clearId] of [
      ["artistGroupImage", "artistGroupClearImage"],
      ["artistEditImage", "artistEditClearImage"],
      ["artistEditSignatureImage", "artistEditClearSignatureImage"]
    ]) {
      document.getElementById(inputId)?.addEventListener("file-picker:change", (event) => {
        if (event.detail.files.length) document.getElementById(clearId).checked = false;
      });
    }

    document.querySelectorAll(".artist-edit-close").forEach((btn) => {
      btn.addEventListener("click", () => closeModal("artistEditModal"));
    });
    document.querySelectorAll(".artist-group-close").forEach((btn) => {
      btn.addEventListener("click", () => closeModal("artistGroupModal"));
    });

    document.querySelectorAll("[data-artist-edit]").forEach((btn) => {
      btn.addEventListener("click", () => {
        openMemberEdit(btn.getAttribute("data-artist-edit"));
      });
    });

    const addSolo = document.getElementById("artistAddSoloLink");
    if (addSolo) {
      addSolo.addEventListener("click", () => {
        const box = document.getElementById("artistEditSoloLinks");
        if (box) box.appendChild(createLinkRow("", ""));
      });
    }
    const addBroadcast = document.getElementById("artistAddBroadcastLink");
    if (addBroadcast) {
      addBroadcast.addEventListener("click", () => {
        const box = document.getElementById("artistEditBroadcastLinks");
        if (box) box.appendChild(createLinkRow("", ""));
      });
    }

    const groupEditBtn = document.getElementById("artistGroupEditBtn");
    if (groupEditBtn) {
      groupEditBtn.addEventListener("click", async () => {
        if (!(await requireAdminOrLogin())) return;
        openGroupEdit();
      });
    }

    const editForm = document.getElementById("artistEditForm");
    if (editForm) {
      editForm.addEventListener("submit", async (e) => {
        e.preventDefault();
        if (!(await requireAdminOrLogin())) return;
        const err = document.getElementById("artistEditError");
        const id = document.getElementById("artistEditId").value;
        const name = document.getElementById("artistEditName").value.trim();
        if (!name) {
          if (err) { err.textContent = "이름을 입력해 주세요."; err.hidden = false; }
          return;
        }
        const clearChecked = Boolean(document.getElementById("artistEditClearImage")?.checked);
        const clearSig = Boolean(document.getElementById("artistEditClearSignatureImage")?.checked);
        const saveMessage = (clearChecked || clearSig)
          ? "이 멤버 정보를 저장하시겠습니까? 체크한 사진은 삭제됩니다."
          : "이 멤버 정보를 저장하시겠습니까?";
        if (!await window.SiteFeedback.confirm(saveMessage)) return;
        const fd = new FormData();
        fd.append("name", document.getElementById("artistEditName").value);
        fd.append("engName", document.getElementById("artistEditEngName").value);
        fd.append("birthDate", document.getElementById("artistEditBirthDate").value);
        fd.append("bornPlace", document.getElementById("artistEditBornPlace").value);
        fd.append("birthPlace", document.getElementById("artistEditBirthPlace").value);
        fd.append("realName", document.getElementById("artistEditRealName").value);
        fd.append("mbti", document.getElementById("artistEditMbti").value);
        fd.append("nationality", document.getElementById("artistEditNationality").value);
        fd.append("revealDate", document.getElementById("artistEditRevealDate").value);
        fd.append("dormEntryDate", document.getElementById("artistEditDormEntryDate").value);
        fd.append("color", document.getElementById("artistEditColor").value);
        fd.append("soloContent", collectLinksJson("artistEditSoloLinks"));
        fd.append("broadcastContent", collectLinksJson("artistEditBroadcastLinks"));
        document.querySelectorAll('#artistEditUnits input[type="checkbox"]:checked').forEach((cb) => {
          fd.append("unitIds", cb.value);
        });
        fd.append("clearImage", clearChecked ? "true" : "false");
        const file = document.getElementById("artistEditImage").files[0];
        if (file && !clearChecked) fd.append("image", file);
        fd.append("clearSignatureImage", clearSig ? "true" : "false");
        const sigFile = document.getElementById("artistEditSignatureImage").files[0];
        if (sigFile && !clearSig) fd.append("signatureImage", sigFile);
        const doneBusy = window.SiteFeedback.beginBusy();
        try {
          const res = await artistFetch("/api/about/members/" + id, { method: "POST", body: fd });
          if (!res.ok) {
            if (err) {
              err.textContent = await readError(res, "저장에 실패했습니다.");
              err.hidden = false;
            }
            if (res.status === 403) {
              isAdmin = false;
              setAdminToken("");
              setAdminUi();
            }
            return;
          }
          const tab = "member-" + id;
          const base = document.body.dataset.artistBase || "/about/members";
          window.location.href = base + "?tab=" + encodeURIComponent(tab);
        } catch (_) {
          if (err) {
            err.textContent = "저장에 실패했습니다.";
            err.hidden = false;
          }
        } finally {
          doneBusy();
        }
      });
    }

    const groupForm = document.getElementById("artistGroupForm");
    if (groupForm) {
      groupForm.addEventListener("submit", async (e) => {
        e.preventDefault();
        if (!(await requireAdminOrLogin())) return;
        const err = document.getElementById("artistGroupError");
        const title = document.getElementById("artistGroupTitle").value.trim();
        if (!title) {
          if (err) { err.textContent = "제목을 입력해 주세요."; err.hidden = false; }
          return;
        }
        const clearImage = document.getElementById("artistGroupClearImage").checked;
        const groupMessage = clearImage
          ? "그룹 소개를 저장하시겠습니까? 체크한 사진은 삭제됩니다."
          : "그룹 소개를 저장하시겠습니까?";
        if (!await window.SiteFeedback.confirm(groupMessage)) return;
        const fd = new FormData();
        fd.append("title", document.getElementById("artistGroupTitle").value);
        fd.append("body", document.getElementById("artistGroupBody").value);
        fd.append("clearImage", clearImage ? "true" : "false");
        const image = document.getElementById("artistGroupImage").files[0];
        if (image && !clearImage) fd.append("image", image);
        const doneBusy = window.SiteFeedback.beginBusy();
        try {
          const res = await artistFetch("/api/about/members/group", { method: "POST", body: fd });
          if (!res.ok) {
            if (err) {
              err.textContent = await readError(res, "저장에 실패했습니다.");
              err.hidden = false;
            }
            if (res.status === 403) {
              isAdmin = false;
              setAdminToken("");
              setAdminUi();
            }
            return;
          }
          const base = document.body.dataset.artistBase || "/about/members";
          window.location.href = base + "?tab=triples";
        } catch (_) {
          if (err) {
            err.textContent = "저장에 실패했습니다.";
            err.hidden = false;
          }
        } finally {
          doneBusy();
        }
      });
    }
  }

  async function initAdmin() {
    bindAdminUi();
    if (window.SiteAdmin && typeof window.SiteAdmin.subscribe === "function") {
      window.SiteAdmin.subscribe(applyAdminState);
    } else {
      await refreshAdminStatus();
      document.addEventListener("site-admin:change", (event) => applyAdminState(event.detail));
    }
  }

  function bindSectionChipCounts() {
    document.querySelectorAll(".artist-chip-section").forEach((section) => {
      const badge = section.querySelector("[data-artist-chip-count]");
      if (!badge) return;
      const count = section.querySelectorAll(".artist-unit-chips > .artist-unit-chip").length;
      if (count > 0) {
        badge.textContent = String(count);
        badge.hidden = false;
      } else {
        badge.textContent = "";
        badge.hidden = true;
      }
    });
  }

  /* Lucian UX/UI Prompt #008 · MIT License (c) 2026 Seokwoooo · https://lucianlabs.dev/uxui-prompt/#008 */
  function writeClipboardText(text) {
    try {
      if (navigator.clipboard && window.isSecureContext) {
        return navigator.clipboard.writeText(text).catch(() => {});
      }
    } catch (_) {
      /* ignore */
    }
    try {
      const area = document.createElement("textarea");
      area.value = text;
      area.setAttribute("readonly", "");
      area.style.position = "fixed";
      area.style.opacity = "0";
      document.body.appendChild(area);
      area.select();
      document.execCommand("copy");
      area.remove();
    } catch (_) {
      /* ignore */
    }
    return Promise.resolve();
  }

  function bindColorCopy() {
    document.querySelectorAll(".artist-color-copy-btn[data-copy-hex]").forEach((btn) => {
      let timer = 0;
      btn.addEventListener("click", () => {
        const hex = (btn.dataset.copyHex || "").trim();
        if (!hex) return;
        const card = btn.closest(".artist-color-card");
        const tip = card ? card.querySelector(".artist-color-copy-tip") : null;
        writeClipboardText(hex);
        clearTimeout(timer);
        if (card) {
          card.classList.remove("is-copied");
          void card.offsetWidth;
          card.classList.add("is-copied");
        }
        if (tip) tip.textContent = "복사됨";
        timer = setTimeout(() => {
          if (card && card.isConnected) card.classList.remove("is-copied");
          if (tip && tip.isConnected) tip.textContent = "";
        }, 1800);
      });
    });
  }

  document.addEventListener("DOMContentLoaded", () => {
    bindTabs();
    bindSectionChipCounts();
    bindColorCopy();
    initAdmin();
  });
})();

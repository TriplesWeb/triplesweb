(() => {
  const PLACEHOLDER = "/images/image-upload-pending.png";

  function isChemistryImage(img) {
    if (!(img instanceof HTMLImageElement)) return true;
    if (img.dataset.noPlaceholder === "1") return true;
    if (img.classList.contains("chem-modal-img")) return true;
    if (img.closest(".chem-carousel, .u470-thumb")) return true;
    if (img.id === "chemistryImage" || img.id === "chemEditImagePreview") return true;
    return Boolean(
      img.closest(
        ".chem-page-main, .chem-table-wrap, .chem-modal, .chem-pair-card, #chemEditModal, #chemistryModal, #chemEditImagePreview"
      )
    );
  }

  function alreadyPlaceholder(img) {
    const src = img.getAttribute("src") || "";
    return src.includes("image-upload-pending.png") || img.dataset.ph === "1";
  }

  function reducedMotionPreview(img) {
    return img.parentElement?.querySelector("source[data-reduced-motion-preview]");
  }

  function applyPlaceholder(img) {
    if (isChemistryImage(img) || alreadyPlaceholder(img)) return;
    const reducedMotionSource = reducedMotionPreview(img);
    if (reducedMotionSource && window.matchMedia(reducedMotionSource.media).matches) {
      if (reducedMotionSource.getAttribute("srcset") !== PLACEHOLDER) reducedMotionSource.srcset = PLACEHOLDER;
      return;
    }
    img.dataset.ph = "1";
    img.src = PLACEHOLDER;
  }

  function fillIfEmpty(img) {
    if (img.hasAttribute("data-member-src") || img.hasAttribute("data-lazy-src")) return;
    if (isChemistryImage(img) || alreadyPlaceholder(img)) return;
    const src = (img.getAttribute("src") || img.getAttribute("data-unit-src") || "").trim();
    const failedPreview = img.complete && img.currentSrc && !img.naturalWidth && reducedMotionPreview(img);
    if (!src || failedPreview) applyPlaceholder(img);
  }

  document.addEventListener(
    "error",
    (event) => {
      const img = event.target;
      if (img instanceof HTMLImageElement) applyPlaceholder(img);
    },
    true
  );

  function scan(root) {
    (root || document).querySelectorAll("img").forEach(fillIfEmpty);
  }

  if (document.readyState === "loading") {
    document.addEventListener("DOMContentLoaded", () => scan());
  } else {
    scan();
  }

  window.__imagePlaceholder = PLACEHOLDER;
  window.__applyImagePlaceholder = applyPlaceholder;
})();

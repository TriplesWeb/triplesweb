/**
 * 화면 근처에 들어온 이미지만 받는다.
 * 브라우저 기본 loading="lazy"는 저속 회선에서 뷰포트 아래 1250~2500px까지 미리 받아
 * 외부 원본 이미지가 많은 목록에서 첫 화면 이미지와 대역폭을 다툰다.
 * data-lazy-priority="low"는 문서 load 이후에 시작해 첫 화면 LCP 이미지·CSS와 회선을 다투지 않는다.
 * 사용: <img data-lazy-src="URL" [data-lazy-srcset="..."] [data-lazy-priority="high|low"]> (src 없이 둔다)
 */
(() => {
  if (window.__lazyImagesBound) return;
  window.__lazyImagesBound = true;
  const SELECTOR = "img[data-lazy-src]";

  function load(img) {
    const src = img.getAttribute("data-lazy-src");
    if (!src) return;
    const priority = img.getAttribute("data-lazy-priority");
    if (priority) img.fetchPriority = priority;
    img.decoding = "async";
    img.removeAttribute("data-lazy-src");
    const srcset = img.getAttribute("data-lazy-srcset");
    if (srcset) {
      img.removeAttribute("data-lazy-srcset");
      img.srcset = srcset;
    }
    img.src = src;
  }

  let documentLoaded = document.readyState === "complete";
  const waitingForLoad = new Set();
  if (!documentLoaded) {
    window.addEventListener("load", () => {
      documentLoaded = true;
      waitingForLoad.forEach(load);
      waitingForLoad.clear();
    }, { once: true });
  }

  function start(img) {
    if (!documentLoaded && img.getAttribute("data-lazy-priority") === "low") waitingForLoad.add(img);
    else load(img);
  }

  const observer = "IntersectionObserver" in window
    ? new IntersectionObserver((entries) => {
      entries.forEach((entry) => {
        if (!entry.isIntersecting) return;
        observer.unobserve(entry.target);
        start(entry.target);
      });
    }, { rootMargin: "120px 0px" })
    : null;

  function watch(img) {
    if (img.__lazyWatched) return;
    img.__lazyWatched = true;
    if (observer) observer.observe(img);
    else start(img);
  }

  function scan(root) {
    if (root.matches && root.matches(SELECTOR)) watch(root);
    if (root.querySelectorAll) root.querySelectorAll(SELECTOR).forEach(watch);
  }

  new MutationObserver((records) => {
    records.forEach((record) => record.addedNodes.forEach((node) => {
      if (node.nodeType === 1) scan(node);
    }));
  }).observe(document.documentElement, { childList: true, subtree: true });

  if (document.readyState === "loading") {
    document.addEventListener("DOMContentLoaded", () => scan(document));
  } else {
    scan(document);
  }
})();

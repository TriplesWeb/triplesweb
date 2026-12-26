(function () {
    function move(index, length, delta) {
        if (!length) return -1;
        if (index < 0) return delta > 0 ? 0 : length - 1;
        return (index + delta + length) % length;
    }

    if (typeof module !== "undefined") module.exports = { move };
    if (typeof document === "undefined") return;

    document.querySelectorAll("[data-site-search-suggest]").forEach((form, index) => {
        const input = form.querySelector('[name="keyword"]');
        if (!input) return;
        const list = document.createElement("div");
        list.id = "header-site-suggestions-" + index;
        list.className = "site-header-nickname-suggest header-site-search-suggestions";
        list.setAttribute("role", "listbox");
        list.setAttribute("aria-label", "사이트 검색 추천");
        form.append(list);
        input.setAttribute("role", "combobox");
        input.setAttribute("aria-controls", list.id);
        input.setAttribute("aria-autocomplete", "list");

        let active = -1;
        let pending;
        let timer;
        let generation = 0;
        let composing = false;

        function highlight(next) {
            active = next;
            Array.from(list.children).forEach((item, id) => item.setAttribute("aria-selected", String(id === active)));
            if (active >= 0) {
                input.setAttribute("aria-activedescendant", list.children[active].id);
                list.children[active].scrollIntoView({ block: "nearest" });
            } else input.removeAttribute("aria-activedescendant");
        }

        function close() {
            generation++;
            pending?.abort();
            clearTimeout(timer);
            list.hidden = true;
            list.replaceChildren();
            input.setAttribute("aria-expanded", "false");
            highlight(-1);
        }

        function queue() {
            close();
            const query = input.value.trim();
            if (!query || composing) return;
            const version = generation;
            timer = setTimeout(async () => {
                pending = new AbortController();
                try {
                    const response = await fetch("/api/search/suggest?q=" + encodeURIComponent(query),
                        { signal: pending.signal });
                    if (!response.ok) return;
                    const rows = await response.json();
                    if (version !== generation || !Array.isArray(rows)) return;
                    for (const row of rows.slice(0, 8)) {
                        if (typeof row.href !== "string" || !/^\/(about|cosmo|info|media|schedule)(?:[/?]|$)/.test(row.href)) continue;
                        const option = document.createElement("a");
                        option.id = list.id + "-" + list.children.length;
                        option.href = row.href;
                        option.tabIndex = -1;
                        option.setAttribute("role", "option");
                        option.setAttribute("aria-selected", "false");
                        option.textContent = row.label + " · " + row.type;
                        list.append(option);
                    }
                    list.hidden = !list.children.length;
                    input.setAttribute("aria-expanded", String(!list.hidden));
                } catch {
                    // 네트워크 오류 시 폼의 기본 검색을 유지한다.
                }
            }, 180);
        }

        input.addEventListener("input", queue);
        input.addEventListener("compositionstart", () => { composing = true; close(); });
        input.addEventListener("compositionend", () => { composing = false; queue(); });
        input.addEventListener("keydown", event => {
            if (event.isComposing || composing || event.keyCode === 229) {
                if (event.key === "Enter") event.preventDefault();
                return;
            }
            if (event.key === "Escape" && !list.hidden) {
                event.preventDefault();
                event.stopPropagation();
                close();
            } else if (!list.hidden && (event.key === "ArrowUp" || event.key === "ArrowDown")) {
                event.preventDefault();
                highlight(move(active, list.children.length, event.key === "ArrowDown" ? 1 : -1));
            } else if (event.key === "Enter" && active >= 0) {
                event.preventDefault();
                location.assign(list.children[active].href);
            }
        });
        form.addEventListener("focusout", event => {
            if (!form.contains(event.relatedTarget)) close();
        });
        form.addEventListener("submit", event => { if (composing) event.preventDefault(); });
        close();
    });
})();

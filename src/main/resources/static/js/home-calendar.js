(function () {
    const formatter = new Intl.DateTimeFormat("en-CA", {
        timeZone: "Asia/Seoul", year: "numeric", month: "2-digit", day: "2-digit"
    });
    const kstDate = time => {
        const parts = Object.fromEntries(formatter.formatToParts(time).map(part => [part.type, part.value]));
        return parts.year + "-" + parts.month + "-" + parts.day;
    };
    const DAY = 86400000;
    const date = key => new Date(key + "T00:00:00Z");
    const key = value => value.toISOString().slice(0, 10);
    const shiftMonth = (month, delta) => {
        const value = date(month);
        value.setUTCMonth(value.getUTCMonth() + delta);
        return key(value);
    };
    const midnightDelay = now => date(kstDate(now)).getTime() + DAY - 9 * 3600000 - now;
    const onDate = (events, day) => events.filter(event => event.start <= day && event.end >= day);
    if (typeof module !== "undefined") module.exports = { kstDate, midnightDelay, onDate, shiftMonth };
    if (typeof document === "undefined") return;

    const root = document.getElementById("miniCalendar");
    const panel = document.getElementById("homeSchedulePanel");
    if (!root || !panel) return;
    let today = kstDate(Date.now());
    const currentMonth = () => today.slice(0, 7) + "-01";
    let month = currentMonth();
    let selected = "";
    let timer;
    let revision = 0;
    const cache = new Map();
    const initial = JSON.parse(document.getElementById("homeScheduleData").textContent || "[]");
    if (root.dataset.initialToday === today && root.dataset.initialMonth + "-01" === month) {
        cache.set("upcoming:" + today, initial);
    }
    const prefix = { BIRTHDAY: "🎂 ", UNIT: "★ ", ANNIVERSARY: "🎉 ", SCHEDULE: "" };
    const weekdays = ["일", "월", "화", "수", "목", "금", "토"];
    const homeDay = value => Number(value.slice(5, 7)) + "." + Number(value.slice(8, 10))
        + " (" + weekdays[date(value).getUTCDay()] + ")";
    const rangeDay = value => Number(value.slice(5, 7)) + "." + Number(value.slice(8, 10));
    const selectedHeading = value => Number(value.slice(5, 7)) + "월 " + Number(value.slice(8, 10))
        + "일 (" + weekdays[date(value).getUTCDay()] + ") 일정";

    function node(tag, className, label) {
        const el = document.createElement(tag);
        if (className) el.className = className;
        if (label != null) el.textContent = label;
        return el;
    }

    function action(label, callback) {
        const button = node("button", "main-calendar-action", label);
        button.type = "button";
        button.addEventListener("click", callback);
        return button;
    }

    function color(el, event) {
        if (/^#(?:[a-f\d]{3}|[a-f\d]{6})$/i.test(event.color)) {
            el.style.setProperty("--schedule-color", event.color);
        }
    }

    function calendarLink(label, day) {
        const link = node("a", "main-upcoming-more", label);
        link.href = day ? "/schedule?date=" + day : "/schedule";
        return link;
    }

    function emptyState(selectedDay) {
        const empty = node("div", "main-upcoming-empty");
        empty.setAttribute("role", "status");
        const icon = node("span", "material-symbols-outlined main-upcoming-empty-icon", "event_busy");
        icon.setAttribute("aria-hidden", "true");
        empty.append(icon, node("p", "main-upcoming-empty-title", selectedDay
            ? "이 날 등록된 일정이 없습니다" : "등록된 일정이 없습니다"));
        if (!selectedDay) {
            empty.append(node("p", "main-upcoming-empty-copy", "곧 올라올 스케줄을 전체 달력에서 확인해 보세요."));
            const more = node("a", "main-upcoming-empty-link", "전체 달력 보기 ");
            more.href = "/schedule";
            const arrow = node("span", "material-symbols-outlined", "arrow_forward");
            arrow.setAttribute("aria-hidden", "true");
            more.append(arrow);
            empty.append(more);
        }
        return empty;
    }

    function renderCalendar(events) {
        const toolbar = node("div", "main-calendar-toolbar");
        const title = node("h3", "main-calendar-title", month.slice(0, 4) + "년 " + Number(month.slice(5, 7)) + "월");
        title.setAttribute("aria-live", "polite");
        const nav = node("div", "main-calendar-nav");
        const todayButton = action("오늘", () => navigate(currentMonth(), "next"));
        todayButton.dataset.control = "today";
        todayButton.classList.add("main-calendar-today");
        if (month === currentMonth()) todayButton.style.visibility = "hidden";
        nav.append(todayButton);
        for (const delta of [-1, 1]) {
            const button = action(null, () => navigate(shiftMonth(month, delta), button.dataset.control));
            button.dataset.control = delta < 0 ? "previous" : "next";
            button.setAttribute("aria-label", delta < 0 ? "이전 달" : "다음 달");
            const icon = node("span", "material-symbols-outlined", delta < 0 ? "chevron_left" : "chevron_right");
            icon.setAttribute("aria-hidden", "true");
            button.append(icon);
            nav.append(button);
        }
        toolbar.append(title, nav);

        const table = node("table", "main-calendar-grid");
        table.setAttribute("aria-label", title.textContent);
        const head = table.createTHead().insertRow();
        for (const label of ["일", "월", "화", "수", "목", "금", "토"]) {
            const th = node("th", "", label);
            th.scope = "col";
            head.append(th);
        }
        const body = table.createTBody();
        const start = date(month);
        const offset = start.getUTCDay();
        const days = (date(shiftMonth(month, 1)) - start) / DAY;
        let row;
        for (let i = 0; i < Math.ceil((offset + days) / 7) * 7; i++) {
            if (i % 7 === 0) row = body.insertRow();
            const cell = row.insertCell();
            const day = i - offset + 1;
            const value = new Date(start.getTime() + (day - 1) * DAY);
            if (day < 1 || day > days) {
                const outside = node("span", "main-calendar-outside");
                outside.setAttribute("aria-hidden", "true");
                outside.append(node("span", "main-calendar-number", value.getUTCDate()));
                cell.append(outside);
                continue;
            }
            const dayKey = key(value);
            const items = onDate(events, dayKey);
            const link = node("a", "main-calendar-day");
            link.append(node("span", "main-calendar-number", day));
            if (dayKey < today) link.classList.add("is-past");
            link.href = "/schedule?date=" + dayKey;
            link.dataset.day = dayKey;
            link.setAttribute("role", "button");
            link.setAttribute("aria-label", [dayKey, ...items.map(item =>
                item.categoryLabel + " " + item.title)].join(", "));
            link.setAttribute("aria-pressed", String(dayKey === selected));
            if (dayKey === today) link.setAttribute("aria-current", "date");
            if (items.length) {
                link.classList.add("has-events");
                color(link, items[0]);
                const marks = node("span", "main-calendar-labels");
                marks.setAttribute("aria-hidden", "true");
                for (const event of items.slice(0, 2)) {
                    const label = node("span", "main-calendar-label",
                        event.shortTitle || event.title);
                    color(label, event);
                    marks.append(label);
                }
                if (items.length > 2) marks.append(node("span", "main-calendar-more", "+" + (items.length - 2)));
                const dots = node("span", "main-calendar-dots");
                dots.setAttribute("aria-hidden", "true");
                for (const event of items.slice(0, 3)) {
                    const dot = node("span", "main-calendar-dot");
                    color(dot, event);
                    dots.append(dot);
                }
                link.append(marks, dots);
            }
            const select = () => {
                selected = dayKey;
                root.querySelectorAll("[data-day]").forEach(item =>
                    item.setAttribute("aria-pressed", String(item === link)));
                renderPanel(events);
            };
            link.addEventListener("click", event => {
                if (event.button !== 0 || event.ctrlKey || event.metaKey || event.shiftKey || event.altKey) return;
                event.preventDefault();
                select();
            });
            link.addEventListener("keydown", event => {
                if (event.key === " ") {
                    event.preventDefault();
                    select();
                }
            });
            cell.append(link);
        }
        const control = document.activeElement?.dataset.control;
        const activeDay = document.activeElement?.dataset.day;
        root.replaceChildren(toolbar, table);
        if (control) root.querySelector('[data-control="' + control + '"]')?.focus();
        if (activeDay) root.querySelector('[data-day="' + activeDay + '"]')?.focus();
    }

    function renderPanel(events, failure = false) {
        const isCurrent = month === currentMonth();
        const heading = selected ? selectedHeading(selected) : isCurrent ? "다가오는 일정" : Number(month.slice(5, 7)) + "월 일정";
        const head = node("div", "main-upcoming-head");
        head.append(node("p", "main-upcoming-heading", heading));
        if (!selected && isCurrent) head.append(node("span", "main-upcoming-basis", "오늘 기준"));
        if (selected) head.append(action("전체로", () => {
            selected = "";
            renderCalendar(events);
            renderPanel(events);
            panel.querySelector("a, button")?.focus();
        }));
        panel.replaceChildren(head);
        if (failure) {
            panel.append(node("p", "", "일정을 불러오지 못했습니다."), action("다시 시도", showMonth));
            return;
        }
        const items = selected ? onDate(events, selected) : isCurrent
            ? events.filter(item => item.end >= today) : events;
        const max = selected ? items.length : 6;
        if (!items.length) {
            panel.append(emptyState(Boolean(selected)));
        } else {
            const list = node("ul", "main-upcoming-list");
            for (const event of items.slice(0, max)) {
                const item = node("li");
                const link = node("a", "main-upcoming-item");
                link.href = /^\/schedule(?:\/\d+|\?date=\d{4}-\d{2}-\d{2})$/.test(event.href) ? event.href : "/schedule";
                color(link, event);
                const dates = node("span", "main-upcoming-date", event.end === event.start
                    ? homeDay(event.start) : rangeDay(event.start) + "–" + rangeDay(event.end));
                if (isCurrent && event.end >= today) {
                    dates.append(node("br"));
                    const days = Math.round((date(event.start) - date(today)) / DAY);
                    dates.append(document.createTextNode(days <= 0 ? "오늘" : "D-" + days));
                }
                const body = node("span", "main-upcoming-body");
                body.append(node("span", "main-upcoming-title", (prefix[event.kind] || "") + event.title),
                    node("span", "main-upcoming-category", event.categoryLabel));
                const chevron = node("span", "material-symbols-outlined main-upcoming-chevron", "chevron_right");
                chevron.setAttribute("aria-hidden", "true");
                link.append(dates, body, chevron);
                item.append(link);
                list.append(item);
            }
            panel.append(list);
        }
        if (selected) panel.append(calendarLink("이 날짜 전체 달력", selected));
        else if (items.length > max) panel.append(calendarLink("외 " + (items.length - max) + "개 · 전체 달력"));
    }

    function navigate(next, focus) {
        month = next;
        selected = "";
        showMonth();
        root.querySelector('[data-control="' + focus + '"]')?.focus();
    }

    async function showMonth() {
        const request = ++revision;
        const current = month === currentMonth();
        const cacheKey = current ? "upcoming:" + today : month;
        let events = cache.get(cacheKey);
        if (events) {
            root.setAttribute("aria-busy", "false");
            renderCalendar(events);
            renderPanel(events);
            return;
        }
        renderCalendar([]);
        root.setAttribute("aria-busy", "true");
        panel.textContent = "일정을 불러오는 중입니다.";
        const end = current ? key(new Date(date(today).getTime() + 366 * DAY)) : shiftMonth(month, 1);
        try {
            const response = await fetch("/api/schedule/feed?start=" + month + "&end=" + end);
            if (!response.ok) throw new Error();
            events = await response.json();
            if (!Array.isArray(events)) throw new Error();
            if (request !== revision) return;
            cache.set(cacheKey, events);
            if (cache.size > 12) cache.delete(cache.keys().next().value);
            renderCalendar(events);
            renderPanel(events);
        } catch {
            if (request === revision) renderPanel([], true);
        } finally {
            if (request === revision) root.setAttribute("aria-busy", "false");
        }
    }

    function checkDate() {
        const now = Date.now();
        const next = kstDate(now);
        if (next !== today) {
            const following = month === currentMonth();
            today = next;
            if (following && month !== currentMonth()) {
                month = currentMonth();
                selected = "";
            }
            showMonth();
        }
        clearTimeout(timer);
        timer = setTimeout(checkDate, midnightDelay(now) + 20);
    }

    document.addEventListener("visibilitychange", () => {
        if (!document.hidden) checkDate();
    });
    window.addEventListener("pageshow", checkDate);
    showMonth();
    checkDate();
})();

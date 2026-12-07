# Home editorial refresh · 2026-12-08

Scope: home body, shared header/footer, header search results, COSMO nickname popover, notifications, mobile menu, account popover and administrator authentication dialog, plus footer policy placeholders. All menu destinations (including members, album list/detail, schedule, archive, COSMO collection and Objekt) are deferred to separate menu-specific redesigns, even when linked from the home body or header shortcuts. Shared chrome is the sole global exception.

## Component translation
- Lucian Labs #412/#418/#429/#440 and Superdesign: navigation, footer, search, empty-state references.
- 21st.dev / SmoothUI / Uiverse: editorial bento, media cards, image/CTA microinteractions.
- shadcn/ui: Navigation Menu, Popover, Sheet, Card, Calendar, Empty, Dialog, Tabs and input focus patterns.
- Animate UI / Motion Primitives: scoped transition, disclosure and focus states; reduced-motion.
- ReUI / shadcn Studio: compact search results and admin dialog visual language.
- Magic UI / Aceternity: restrained image hover and accent, not perpetual decorative loops.

These are native CSS/Mustache adaptations, not React component installations. Preserve current Spring Boot + Mustache + Tailwind 4 + daisyUI pipeline; no additional dependency. Existing dynamic values, action URLs, IDs, data hooks, auth/CSRF, and JS are preserved. Policy content is not invented: the original pending state is presented in a dedicated template.

## Verification checklist
- Run `npm ci && npm run build:css && npm run check:css`, `./gradlew test` and existing CI Playwright suite.
- Check desktop/mobile home (320/390/768/1280), keyboard focus, no overflow, album title and missing art, video facade, calendar month navigation/day links, archive empty and populated states.
- Check search results and deferred groups, header COSMO nickname autocomplete/error, notifications/admin login, mobile menu, policy routes and link visibility.
- Verify scope by visiting all menu pages; main content should retain original appearance (shared chrome excepted).

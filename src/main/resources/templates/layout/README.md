# 전역 레이아웃 패키지 (`layout/`)

페이지마다 복제하지 말고 아래 partial만 사용합니다.

## 필수 골격

```mustache
{{>layout/head-open}}
<title>페이지 제목</title>
<!-- 페이지 전용 CSS/JS 링크만 추가 -->
</head>
<body class="site-page ...">
{{>layout/header}}
<main>...</main>
{{>layout/page-end}}
```

## 구성

| Partial / 자산 | 역할 |
|---|---|
| `head-open` | `<!DOCTYPE>` + `<html class="dark">` + `<head>` + 전역 head |
| `site-head` | favicon·폰트(`site-fonts`)·`site.css`·`site-ui.css` |
| `site-fonts` | Pretendard core preload + 인라인 `@font-face` + 폴백 슬라이스 CSS(비차단). **생성물** — `scripts/fonts/README.md` 참고 |
| `file-picker-assets` | `file-picker.css` + 지연 `file-picker.js`. 파일 선택기(`data-file-drop`)가 있는 화면만 `head-open` 바로 뒤에 포함 |
| `date-calendar-assets` | `date-calendar.css`. `.ar-cal` 날짜 선택 달력이 있는 화면만 `head-open` 바로 뒤에 포함 |
| `favicon` | 모바일/시즌필터/헤더/푸터/크롬 CSS·JS |
| `header` | 전역 네비게이션 |
| `footer` | 전역 푸터 |
| `page-end` | footer + `</body></html>` |
| `triples-head` | site-head + triples 번들 CSS |
| `gravity-fonts` | site-head + gravity 번들 CSS |

## 디자인 시스템 / CSS 빌드

- **토큰 소스:** [`scripts/css/tokens.css`](../../../../../scripts/css/tokens.css)
- **빌드:** `./scripts/setup-css.sh --no-run` (`npm ci` + `build:css`; 로컬 기본은 `bootRun`까지)
- **CI:** `./scripts/setup-css.sh --check` / `--no-run` · **Docker:** `--no-run --skip-install`
- **번들:** `site.css` / `triples.css` / `objekt.css` / `gravity.css` (생성물 — 직접 수정 금지)

## 규칙


- `charset` / `viewport` / Pretendard(자체 호스팅) / `site-ui.css` / 헤더·푸터 CSS는 페이지에 다시 넣지 않습니다.
- `body`에는 항상 `site-page`를 포함해 푸터가 아래로 붙게 합니다.
- 영어 페이지는 컨트롤러에서 `pageLang=en` 등을 넣습니다 (`chemistry-en`).

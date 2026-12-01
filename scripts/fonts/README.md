# 자체 호스팅 글꼴 빌드

공통 글꼴(Pretendard)을 외부 CDN 대신 같은 출처에서 내려받도록 다시 잘라 낸 결과물을 만드는 스크립트입니다.
생성물은 저장소에 커밋하며, 글자 집합이나 원본 버전을 바꿀 때만 다시 실행합니다.

```bash
python3 -m venv /tmp/fonts-venv && /tmp/fonts-venv/bin/pip install fonttools brotli
/tmp/fonts-venv/bin/python scripts/fonts/build-pretendard.py
```

## 구성

| 파일 | 역할 |
|---|---|
| `pretendard-core-chars.txt` | core 서브셋에 넣을 글자(라틴·기호·공개 화면과 템플릿/JS/Java 문자열에 실제로 쓰이는 한글·자모) |
| `static/fonts/pretendard/pretendard-core.<hash>.woff2` | 첫 화면용 글꼴 1파일. `layout/site-fonts`가 preload + 인라인 `@font-face`로 로드 |
| `static/fonts/pretendard/pretendard-s<N>.<hash>.woff2` | core에 없는 글자용 폴백 슬라이스. 공식 dynamic-subset과 같은 분할이며 필요한 글자가 있을 때만 내려받음 |
| `static/css/pretendard-fallback.css` | 폴백 슬라이스 `@font-face`. 렌더를 막지 않도록 `media="print"` + `onload`로 비차단 로드 |
| `static/fonts/pretendard/pretendard-plus-w300.<hash>.woff2` | 케미스트리 `+` 기호(`font-weight:300`) 전용 |

- 가변 축은 `wght 400–900`으로 제한합니다(사이트 CSS의 실제 사용 범위. 300은 `+` 기호뿐이라 별도 정적 파일).
- 새 글자(예: 새 UI 문구의 한글)는 폴백 슬라이스에서 자동으로 보충되므로 글자 파일을 바로 고치지 않아도 깨지지 않습니다.
  자주 쓰이는 글자가 폴백으로 새는 것이 보이면 `pretendard-core-chars.txt`에 추가하고 스크립트를 다시 실행합니다.
- 라이선스: Pretendard v1.3.9, SIL OFL 1.1 (`static/fonts/pretendard/OFL.txt`). OFL의 Reserved Font Name 조항에 따라 파생 파일의 내부 글꼴 이름은 `tripleS Web Sans`입니다. CSS의 `font-family: "Pretendard Variable"`은 선언 이름일 뿐입니다.
- JetBrains Mono(오브젝트 화면): `static/fonts/jetbrains-mono/` — `@fontsource/jetbrains-mono@5.2.5` 라틴 서브셋을 그대로 복사했고 라이선스는 SIL OFL 1.1입니다.

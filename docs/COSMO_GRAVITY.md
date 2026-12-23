# COSMO 그래비티

그래비티 화면·상세·사이트 검색은 앱에 포함된 `src/main/resources/data/gravity-archive.json`을 읽는다. 보관 자료에는 tripleS 그래비티 132건과 투표 138건이 있다. 목록 상태는 각 행의 시작·종료 시각으로 계산한다.

`/cosmo/gravity`에서 목록을 열고 `/cosmo/gravity/{id}?pollId={pollId}`에서 투표를 선택한다. 읽기 API는 `/api/cosmo/gravity` 및 기존 별칭 `/api/gravity`의 목록, `/{id}`, `/polls/{id}`를 제공한다. 자료에 없는 ID는 404, `artms`와 `idntt`는 410, 알 수 없는 아티스트는 400이다.

기존 계정 연결 주소 `/cosmo/gravity/connect`는 목록으로 이동한다. 사이트 관리자는 공용 관리자 로그인과 세션을 사용한다.

# 오브젝트 데이터 조회

## 데이터 원천과 책임

| 데이터 | 원천 | 읽기 방식 |
| --- | --- | --- |
| 전체 카탈로그 | objekt.top | 기본 1분마다 검증 후 DB·메모리 스냅샷 교체. 페이지에서는 저장된 목록만 읽음 |
| 컬렉션별 발행량 | 체인 민팅 + DB 기준 발행량 | 확정 커서와 미처리 민팅을 함께 저장하고, 메타데이터가 준비되면 발행량을 반영 |
| 컬렉션 상세 설명 | `objekt_description` | 관리자가 상세 모달과 `/cosmo/objekts/incomplete`에서 넣는다. 멤버·번호 공유 범위도 저장 시 직접 고른다. 빈 뒷면은 매일 04:40 대조에서 컬렉션 식별자가 정확히 일치하는 tripleS 카드 전체를 대상으로 채우며 관리자 보완 화면에서도 채울 수 있다 |
| 공개 계정 보유 목록 | Base 보유 스냅샷과 전송 기록 | 계정 주소를 확인한 뒤 스냅샷과 최신 전송으로 보유 목록을 구성 |
| 카드별 전송 내역 | objekt.top serial transfers | 사용자가 시리얼 조회 시 읽음. 20건씩 화면 페이지. 현재 소유자 조회와 최대 30초 동안 응답 공유 |
| 계정별 전송 내역 | Base 전송 기록 | 보유 목록을 먼저 읽지 않고 upstream 커서로 한 페이지만 조회. 자동 반복 수집 없음 |
| 현재 소유자 | DB의 시리얼 매핑 + Base ownerOf | RPC 검증은 매번 수행. 실패 시 과거 인덱스 소유자를 현재 소유자로 표시하지 않음 |

전역 검색도 같은 카탈로그 스냅샷을 읽는다. 컬렉션 ID가 같아도 시즌 등
화면에 제공하는 값이 바뀌면 저장된 스냅샷과 검색 대상이 함께 갱신된다.
데이터는 objekt.top에서 제공하는 범위와 반영 시점에 의존하며, Apollo의
검색 인덱스 갱신 주기를 이 사이트의 데이터 반영 시간으로 보장하지 않는다.

## 토큰 메타데이터와 계정 조회

`ALCHEMY_API_KEY`가 있으면 토큰 메타데이터는 Alchemy NFT API에서 가져온다. 키가 비어 있고 공개 API를 켠 경우 COSMO에서 조회한다. 공개 API는 기본으로 꺼져 있다. 확정 민팅 대기는 `objekt_mint_pending`에 저장하며 메타데이터 요청 실패 중에도 체인 커서는 진행한다.

스핀·소각의 `objekt_mint_event` 민팅 조회는 현재 체인과 레거시 Abstract 각각에 체인 ID·컨트랙트를 지정해 `uk_objekt_mint_token_kind`의 선두 열을 사용하고 전체 스캔을 피한다.
레거시 컨트랙트가 비어 있을 때는 기존과 같이 Abstract 체인 ID만 지정한다.

Alchemy를 쓰면 수집 한 바퀴에서 확정 민팅 대기를 100건씩 최대 10묶음 또는
20초까지 처리한다. COSMO 경로는 20건씩 한 묶음을 처리한다. 메타데이터가
없는 토큰은 다음 시도 시각을 늦추고, 조회가 중단되면 그때까지 확정한 발행량을
반영한다. Alchemy 묶음 요청은 1초 이상 간격을 두며 단건은 기존 250ms 간격을
유지한다. Alchemy·COSMO·objekt.top 닉네임 조회의 429 응답은 유효한
`Retry-After`를 따른다. 값이 없거나 해석할 수 없으면 1분부터 두 배씩 늘려
최대 30분을 기다리며, 조회가 성공하면 1분으로 돌아간다.

계정 보유 목록·프로필·전송 내역은 닉네임 또는 지갑 주소로 조회할 수 있다. 자동완성은 `cosmo_user_cache`에서만 읽는다.

닉네임과 주소의 짝은 다음 순서로 확인한다.

1. `cosmo_user_cache`에서 최근 24시간 이내에 확인한 값
2. objekt.top 공개 API. 닉네임 검색은 `/users/search`, 주소의 이름은 `/profiles/{address}`를 쓴다. 검색 결과 중 닉네임이 같은 한 계정만 저장한다.
3. 2번이 실패하면 DB에 남은 오래된 값. 검색에 쓸 값이 없으면 지갑 주소로 검색하도록 안내한다.

방문자가 계정이나 시리얼을 조회할 때만 확인하며 미리 모으지 않는다. 없는 닉네임은 5분, 닉네임이 없는 주소는 1시간 동안 다시 묻지 않는다. objekt.top이 요청을 거절하거나 응답하지 않으면 요청을 멈췄다가 다시 시도한다. `OBJEKT_NICKNAME_FALLBACK_ENABLED=false`이면 objekt.top에 묻지 않으며, 이때 COSMO 공개 API가 켜져 있으면 닉네임 검색에 쓴다.

## 조회 화면

- 카드: `/cosmo/objekts/{key}`의 **카드별 전송 내역**에서 시리얼을 제출한다.
- 계정: `/cosmo/objekts/transfers?nickname=...`. 프로필과 보유 목록에서 연결한다.
- 계정 JSON: `/api/cosmo/objekts/transfers?nickname=...`.
  다음 페이지는 응답의 `cursorTimestamp`, `cursorId`를 그대로 보낸다.
- 카드 JSON: `/cosmo/objekts/{key}/transfers?serial=...&page=0`.
- 목록 모달에서 전체 상세 페이지를 열면 카드 전송 내역 조회를 사용할 수 있다.

`ObjektIndexClient`는 전송 HTTP 규약과 타임아웃을 담당한다.
카드의 응답 캐시는 최대 256개·30초이며 동일 키의 중복 호출을 합친다.
계정별 응답은 캐시하지 않으며 브라우저/API는 `no-store`를 사용한다.
오래된 캐시를 장애 시 전송 내역 대신 제공하지 않는다. `hide`는 내용을 숨기고
오류·미발견과 구분한다. 다음 페이지 오류는 기존 화면과 커서를 보존해 재시도할 수 있다.

## 정확성의 한계

전송 내역의 닉네임은 인덱스가 제공하는 공개 이름이며, 전송 당시의 닉네임이나
현재 소유자를 확정하는 근거가 아니다. 계정 화면의 보냄/받음은 전송 주소로 판정한다.
공개 응답은 표시용 필드만 제공하며 지갑 주소·토큰 ID·원본 응답을 전달하지 않는다.
카드 시리얼 매핑은 인덱스에 의존한다. 일부 신규 시리얼은 추정일 수 있으므로
COSMO에서 검증한 실제 시리얼이라고 주장하지 않는다. 인덱스 반영 지연도 있을 수 있다.

## 전체 활동의 지속 기록

체인 민팅 모드가 켜져 있으면 전체 활동 수집을 중지한다. 체인 모드가 꺼져 있고
`objekt.ingest.enabled`가 `true`이면 공개 `/activity?type=all` 피드를
`objekt.ingest.poll-ms`(기본 5000ms) 간격으로 읽는다. 한 번에 최근 활동 최대 3페이지,
과거 활동 1페이지를 처리하고 각각 독립 커서를 DB에 저장한다. 최근 활동은 완료된
주기의 시작 시점을 저장하고 60초를 겹쳐 다시 읽는다. 프로세스 재시작·페이지 오류 시
마지막 성공 커서부터 재시도한다. 과거 스캔은 맨 끝까지 진행한 뒤 하루마다 다시 훑는다.
동시 실행 인스턴스도 커서 버전을 비교해 같은 페이지를 중복 완료하지 않는다.
활성화를 원하지 않으면 `OBJEKT_INGEST_ENABLED=false`로 설정한다.

한 페이지의 전송 기록과 토큰 정보를 각각 JDBC 배치로 묶어서 커서와 함께 저장한다.
전송 ID를 기본 키로 저장해 겹친 페이지를 중복 기록하지 않는다. 이미 본 전송은
소유자를 바꾸지 않으며 나중에 확인된 시리얼은 반영할 수 있다. `objekt_observed_token`의
`indexed_owner`는 **공개 인덱스가 마지막으로 보고한 전송 수신자**다. 체인에서 확인한
현재 소유자가 아니다. `reported_serial`은 인덱스가 제공한 값이다.
인덱스가 시리얼을 제공하지 않으면 빈 값으로 두며 토큰 ID로 추론하지 않는다.

운영 점검 시 `objekt_ingest_cursor`의 `live`/`backfill` 행에서 `last_success_ms`,
`watermark_ms`, `complete`, `cursor_time`을 확인한다. 새 카드가 보이지 않는 경우
이 값과 수집 로그를 먼저 확인한다. `backfill.complete=true`는 인덱스 피드의 현재
끝까지 읽었다는 뜻이다.

수집 범위는 공개 인덱스가 실제 제공하는 활동에 한정된다. 피드의 누락·지연, 60초보다
늦게 도착한 과거 이벤트, 인덱스의 추정 시리얼까지 자동으로 바로잡는 보장은 없다.
COSMO 전 계정의 확정 시리얼 전체 목록과도 동일하지 않다. Abstract 전체 로그 수집기는
계속 비활성화 상태다. 카드별·계정별 화면은 기존 요청 기반 조회를 사용한다.

## 검증

`node scripts/tests/objekt-detail.test.cjs`

`node scripts/tests/objekt-transfers.test.cjs`

`./gradlew test --tests '*ObjektMarketDataServiceTest' --tests '*ObjektTransferServiceTest' --tests '*CosmoCollectionServiceTest' --tests '*ObjektFeaturesTest' --tests '*ObjektActivityClientTest' --tests '*ObjektIngestStoreTest'`

PR의 Objekt data reads workflow도 동일 검사를 수행한다. 실제 외부 서비스 가용성과
인덱스 데이터 정확성은 로컬 fixture 테스트가 보장하지 않는다.

### 발행 시리얼과 발행량

- Abstract 이전(Polygon) ever-minted·스냅샷 persist 설계는 `OBJEKT_MINT_VOLUME_BACKFILL.md`를 본다.
- `/collections/{slug}/serials`의 실제 시리얼 집합을 정렬·중복 제거해 개수와 연속 구간을 함께 계산한다. 최대 시리얼, 토큰 ID, 별도 `spun` 배열을 발행량에 더하지 않는다. 중간 누락 번호는 표시하지 않는다.
- 화면의 카드만 백그라운드 조회한다. 동시 호출 2개, 대기열 64개, 컬렉션 캐시 128개로 제한한다. 유효 캐시 60초, 일시 실패 시 마지막 확인값은 최대 5분까지 확인 시각과 함께 사용한다. 확인 실패·불완전 응답은 0으로 바꾸지 않는다.
- 상세 주소 `/cosmo/objekts/{key}`로 들어오면 목록에서 기존 모달을 열고 상세 주소를 주소창에 표시한다. 소유자·전송 내역·설명 편집·찜은 이 모달에서만 표시한다. 조회 중 다른 오브젝트를 열거나 모달을 닫으면 이전 요청을 취소한다.

# 도메인별 역할 · 기능 · 흐름

tripleS 팬 커뮤니티를 **도메인(관심사)** 단위로 나눈 설명입니다.  
레이어 강제 여부는 [LAYER_ARCHITECTURE.md](./LAYER_ARCHITECTURE.md), 패키지·URL 전체는 [PROJECT_STRUCTURE.md](./PROJECT_STRUCTURE.md)를 참고하세요.

---

## 도메인 지도

```mermaid
flowchart TB
  subgraph community [커뮤니티]
    Board[게시판·댓글·검색]
  end
  subgraph content [공식 콘텐츠]
    Triples[tripleS 소개]
    Media[공식 미디어 YouTube]
    Archive[사진·영상 아카이브]
    Schedule[일정]
  end
  subgraph commerce [커머스성]
    Shop[샵·장바구니]
  end
  Main[메인 홈] --> Board
  Main --> Schedule
  Member --> Board
  Member --> Shop
```

| 도메인 | 한 줄 역할 | 사용자에게 보이는 것 |
|--------|------------|----------------------|
| [회원·인증](#1-회원인증) | 계정·세션·권한 | 로그인, 가입, 마이페이지 |
| [게시판](#2-게시판-글댓글검색) | 팬 커뮤니티 글·소통 | 교환/거래/분철, 댓글, 검색 |
| [tripleS 소개](#3-triples-소개-아티스트유닛앨범) | 그룹 메타 정보 조회 | 멤버·유닛·앨범·트랙·케미 |
| [공식 미디어](#4-공식-미디어-youtube-카탈로그) | 공식 영상 큐레이션 | MV, SIGNAL, 비하인드 등 탭 |
| [아카이브](#5-파일-아카이브) | 유저/운영 업로드 미디어 보관 | 사진·영상 아카이브 |
| [일정](#6-일정) | 스케줄 캘린더 | 일정 목록·등록(ADMIN) |
| [샵](#7-샵) | 굿즈 소개·장바구니 | 카테고리별 상품, 카트 |
| [메인](#8-메인-홈) | 여러 도메인 요약 | 최근 글·인기글·일정 위젯 |
| [공통](#9-공통-인프라) | 파일·보안·시드 | uploads, Security, DataInitializer |

---

## 1. 회원·인증

### 역할

사이트 **신원(Identity)** 과 **권한(Authorization)** 을 담당한다.  
게시글 작성자 표시, ADMIN 전용 기능(공지·미디어 등록·샵 등록·일정 편집)의 전제 조건이다.

### 기능

| 기능 | 설명 |
|------|------|
| 회원가입 | ID/이메일 중복 검사, 비밀번호 해시, `ROLE_USER`·level·points 초기화 |
| 로그인 / 로그아웃 | Spring Security formLogin + 세션에 `loginMember`, `userId`, `role` |
| 마이페이지 조회·수정 | 이메일·주소 등 프로필 |
| 내 글 / 내 댓글 | 해당 userId로 작성 목록 (게시판·댓글 도메인 데이터 조회) |
| 레벨·포인트 | `Members.addPoints` — 포인트 구간으로 level 상승 (글 작성 등과 연동 가능) |

### 흐름

```mermaid
flowchart LR
  MPC --> MR
```

```mermaid
sequenceDiagram
  actor U as User
  participant Sec as Spring Security
  participant Repo as MemberRepository
  participant S as Session
  U->>Sec: POST /login
  Sec->>Repo: findByUserId
  Sec->>Sec: BCrypt 검증
  Sec->>S: loginMember, userId, role
  Sec-->>U: redirect /
```

### 핵심 구성요소

| 종류 | 이름 |
|------|------|
| Entity | `Members` (`userId`, `password`, `email`, `address`, `role`, `level`, `points`) |
| Repository | `MemberRepository` |
| Controller | `LoginController`, `MyPageController` (+ `MyPost`/`MyComment`는 조회만) |
| 보안 | `SecurityConfig`, `CustomUserDetailsService`, `CustomAuthFailureHandler` |

### 레이어 메모

Service 없이 Controller → Repository. 가입·프로필은 규칙이 있어 [Should](./LAYER_ARCHITECTURE.md)로 `MemberService` 후보. 순수 조회·Security는 Repo 직접 허용.

---

## 2. 게시판 (글·댓글·검색)

### 역할

팬이 **정보를 올리고 소통**하는 핵심 커뮤니티 도메인.  
교환·거래·분철 게시판에서 글과 첨부를 관리하고 댓글과 검색을 제공한다.

### 기능

| 기능 | 설명 |
|------|------|
| 글 CRUD | `/article/{category}` — 목록·작성·상세·수정·삭제 |
| 카테고리 | `trade`(교환), `sell`(거래), `group-orders`(분철) |
| 첨부파일 | 업로드 API + 본문 HTML에서 미디어 추출해 `ArticleFile` 연결 |
| 댓글 | REST `/api/articles/{id}/comments` — 목록/작성/수정/삭제 |
| 검색 | 제목·내용·작성자 부분 일치 (`/search`) |
| 내 글·내 댓글 | 마이페이지 연계 조회 |

### 흐름 (글 작성)

```mermaid
sequenceDiagram
  actor U as User
  participant C as ArticleController
  participant AS as ArticleService
  participant AFS as ArticleFileService
  participant FS as FileStorage
  participant DB as MariaDB
  U->>C: POST /article/{category}/new
  C->>C: 세션·notice면 ADMIN
  C->>AS: create(article)
  AS->>DB: Article
  opt 파일
    C->>AFS: upload / attach
    AFS->>FS: ./uploads
    AFS->>DB: ArticleFile
  end
  C-->>U: redirect 상세
```

### 흐름 (구조)

```mermaid
flowchart TB
  subgraph entry [진입점]
    AC[ArticleController]
    CAC[CommentApiController]
    AUC[ArticleUploadController]
    PAC[PopularArticleController]
    SC[SearchController]
    MyP[MyPostController]
    MyC[MyCommentController]
  end
  subgraph svc [Service]
    AS[ArticleService]
    AFS[ArticleFileService]
    CS[CommentService]
    FS[FileStorageService]
  end
  AC --> AS
  AC --> AFS
  AC --> CS
  CAC --> CS
  AUC --> FS
  PAC -.->|Must: 통일 권장| AS
  SC --> AR[(ArticleRepository)]
  MyP --> AR
  MyC --> CR[(CommentRepository)]
  AS --> AR
  AFS --> AFR[(ArticleFileRepository)]
  AFS --> FS
  CS --> CR
```

### 핵심 구성요소

| 종류 | 이름 |
|------|------|
| Entity | `Article`, `ArticleFile`, `Comment` |
| Service | `ArticleService`(+Impl), `ArticleFileService`(+Impl), `CommentService`, `DateTimeFormatService` |
| Controller | `ArticleController`, `CommentApiController`, `ArticleUploadController`, `PopularArticleController`, `SearchController`, `MyPostController`, `MyCommentController` |
| 뷰 | `templates/article/*`, `templates/comment/*` |

### 레이어 메모

글·댓글·파일은 **정상 C→S→R**. Popular/Search/My* 는 Repo 직접 — Popular만 로직 불일치로 **Must** 정리 대상 ([레이어 가이드](./LAYER_ARCHITECTURE.md)).

---

## 3. tripleS 소개 (아티스트·유닛·앨범)

### 역할

그룹의 **공식 메타데이터 카탈로그** (멤버 프로필, 유닛 계층, 디스코그래피).  
커뮤니티 글과 분리된 **읽기 중심** 콘텐츠이다.

### 기능

| 기능 | 설명 |
|------|------|
| 아티스트 목록·상세 | 이름, 영문, 국적, 생일, 프로필 이미지, 대표 컬러 |
| 유닛 목록·상세 | 유닛명, 결성일, 상위/하위 유닛, 소속 멤버 |
| 앨범 목록·상세 | 앨범 정보, 트랙리스트(타이틀곡·러닝타임), `AlbumType`(SUBUNIT/FULL_10/FULL_24) |
| 멤버간 케미 | 2인 매트릭스, KO/EN, 관리자 CRUD·시드 (`/api/about/chemistry`) |
| 시드 | 기동 시 앨범이 비어 있으면 `DataInitializer`가 대량 삽입 |

### 흐름

```mermaid
flowchart LR
  TC[TriplesController] --> ArtR[ArtistRepository]
  TC --> UniS[UnitService]
  TC --> AlbS[AlbumService]
  TC --> Chem[chemistry_templates]
  UniS --> UniR[UnitRepository]
  AlbS --> AlbR[AlbumRepository]
  ArtR --> Artist
  UniR --> Unit
  AlbR --> Album
  Unit --> UnitMember
  Artist --> UnitMember
  Unit --> Album
  Album --> Track
  ChemApi[ChemistryApiController] --> ChemS[ChemistryService]
  DI[DataInitializer] --> ArtR
  DI --> UniR
  DI --> AlbR
```

```mermaid
erDiagram
  Unit ||--o{ Unit : parent_sub
  Unit ||--o{ UnitMember : has
  Artist ||--o{ UnitMember : has
  Unit ||--o{ Album : has
  Album ||--o{ Track : has
```

### 핵심 구성요소

| 종류 | 이름 |
|------|------|
| Entity | `Artist`, `Unit`, `UnitMember`, `Album`, `AlbumType`, `Track`, `Chemistry` |
| Repository | `ArtistRepository`, `UnitRepository`, `AlbumRepository`, `ChemistryRepository` |
| Service | `UnitService`, `AlbumService`, `ArtistAdminService`, `ChemistryService` |
| Controller | `TriplesController` (`/about/members`, `/about/albums`, `/about/units`, `/about/chemistry`), `ChemistryApiController`, `ArtistApiController` |
| Config | `DataInitializer` |
| 뷰 | `templates/triples/*` (+ `partials/chemistry-modals`) |
| Util | `TrackInfo` (시드용 트랙 상수) |

### 레이어 메모

앨범·유닛 조회는 `AlbumService`/`UnitService`로 분리. 아티스트·케미는 Admin/API Service 사용.

---

## 4. 공식 미디어

관리자는 「릴스·틱톡 업로드」에서 영상과 커버 파일을 등록합니다. Shorts & 릴스 탭에 등록하며 관리자는 그 탭의 하위 탭만 고를 수 있습니다. 전체 화면에서는 Shorts & 릴스 구역에 표시합니다. 플랫폼의 HTTPS 원본 링크를 선택해 저장할 수 있습니다. 영상은 최대 500MB, 커버는 최대 10MB입니다. 삭제하면 커밋 뒤에 해당 소셜 업로드 파일만 지웁니다. 앞단 프록시의 업로드 한도는 확인하지 못했습니다.

### 역할

공식 채널 영상을 **탭별로 큐레이션**해 보여 준다.  
DB Entity가 아니라 **JSON 파일 카탈로그** + YouTube API 메타데이터다.

### 기능

| 기능 | 설명 |
|------|------|
| 탭별 목록 | `mv`, `signal`, `behind`, `secret`, `contents` (`MediaTab`) |
| 상세 | `/media/official/{youtubeId}` |
| 등록·삭제 | ADMIN — URL/ID 입력 후 API로 메타 조회 → JSON append/remove |
| 지정 계정 자동 수집 | 상위·하위 탭 이름에 나서지유가 있으면 해당 계정의 신규 YouTube 업로드를 수집합니다. [상세 규칙](MEDIA_RULES.md#지정-계정-자동-수집나서지유) |
| Resolve API | `/api/media/official/resolve` — oEmbed / Data API로 미리보기 메타 |

### 흐름

```mermaid
sequenceDiagram
  actor A as Admin
  participant C as MediaArchiveController
  participant YT as YoutubeDataApiClient
  participant MS as MediaService
  participant J as videos.json
  A->>C: POST /media/official/new
  C->>YT: video 메타
  YT-->>C: title, duration, thumb…
  C->>MS: add(tab, dto)
  MS->>J: write
  C-->>A: redirect /media/official
```

```mermaid
flowchart LR
  MAC[MediaArchiveController] --> MS[MediaService]
  MS --> JSON["media.catalog.path JSON"]
  MRC[MediaResolveController] --> OE[YoutubeOembedClient]
  MRC --> YT[YoutubeDataApiClient]
```

### 핵심 구성요소

| 종류 | 이름 |
|------|------|
| 저장 | `MediaService` → `media.catalog.path` (기본 `~/triplesWeb/data/videos.json`) |
| DTO | `MediaDto` |
| Infra | `YoutubeDataApiClient`, `YoutubeOembedClient`, `YoutubeIdExtractor`, `ISODuration` |
| Controller | `MediaArchiveController`, `MediaResolveController` |
| 뷰 | `archive/media*.mustache` |

### 레이어 메모

C → Service → JSON 은 정상(파일 백엔드). Resolve는 Infra 직접 호출 — Optional.

---

## 5. 파일 아카이브

### 역할

커뮤니티가 모은 **사진·영상 파일을 서버에 저장·열람**한다.  
공식 미디어(YouTube 링크)와 달리 **바이너리가 `uploads/`에 존재**한다.

### 기능

| 기능 | 설명 |
|------|------|
| 이미지/영상 목록 | `/media/archive`, `/media/archive?type=video` (페이징·검색) |
| 업로드 | 이미지·영상 전용 엔드포인트, `SavedMeta` + `MediaType` |
| 삭제 | ID 기준 삭제 (파일+DB) |

### 흐름

```mermaid
flowchart LR
  ArcC[ArchiveController] --> ArcS[ArchiveService]
  ArcS --> ArcR[ArchiveRepository]
  ArcS --> FS[FileStorageService]
  ArcR --> Archive
  Archive --> SavedMeta
  FS --> Uploads["./uploads"]
```

### 핵심 구성요소

| 종류 | 이름 |
|------|------|
| Entity | `Archive` + embed `SavedMeta`, enum `MediaType` |
| Service | `ArchiveService`, `FileStorageService` |
| Controller | `ArchiveController` |
| 뷰 | `templates/archive/image_archive`, `video_archive` |

### 레이어 메모

**정상 C→S→R→E.** 게시판 첨부(`ArticleFile`)와 저장소(`uploads`)는 공유하되 도메인 Entity는 분리.

---

## 6. 일정

### 역할

그룹·팬 관련 **스케줄을 캘린더에 표시**하고, ADMIN이 추가·수정·삭제한다.  
메인 홈에도 JSON으로 넘겨 위젯에 쓴다.

### 기능

| 기능 | 설명 |
|------|------|
| 목록·캘린더 | GET `/schedule` — FullCalendar용 JSON |
| 상세 | GET `/schedule/{id}` |
| 추가·수정·삭제 | ADMIN (`@PreAuthorize`) |

`GET /api/schedule/feed?start=YYYY-MM-DD&end=YYYY-MM-DD`는 등록 일정, 멤버 생일과 유닛·기념일을 반환한다. 조회 종료일은 제외하며 각 항목의 종료일은 포함한다.

### 흐름

```mermaid
flowchart LR
  SchC[ScheduleController] --> SchS[ScheduleService]
  SchC -.->|일부| SchR[ScheduleRepository]
  MainC[MainController] -.-> SchR
  SchS --> SchR
  SchR --> Schedule
```

### 핵심 구성요소

| 종류 | 이름 |
|------|------|
| Entity | `Schedule` (`title`, `start`, `end`) |
| Service | `ScheduleService`, `SiteCalendarService` |
| Controller | `ScheduleController`, (조회) `MainController` |
| DTO | `ScheduleForm` |
| 뷰 | `schedule.mustache` |

### 레이어 메모

대부분 Service. 상세·메인의 Repo 직접은 Optional — 모듈 내 스타일만 맞추면 충분.

---

## 7. 샵

### 역할

앨범·굿즈 등 **상품 소개와 세션 장바구니**.  
결제·주문 도메인은 없고, 카탈로그 + 카트 UI 수준이다.

### 기능

| 기능 | 설명 |
|------|------|
| 카테고리 목록 | `album`, `merch`, `photobook`, `magazine`, `tour` |
| 상세 | 이미지 슬라이드 |
| 상품 등록 | ADMIN — 이미지 다중 업로드 후 `Shop`+`ShopImage` |
| 장바구니 | 세션 `CART`에 ID 목록, 결제 없음 |
| 이미지 업로드 API | ADMIN `/api/info/goods/md-photo` |

### 흐름

```mermaid
flowchart TB
  ShopC[ShopController] --> ShopS[ShopService]
  ShopC --> ShopR[ShopItemRepository]
  ShopC --> FS[FileStorageService]
  ShopS --> ShopR
  ShopS --> FS
  ShopR --> Shop
  Shop --> ShopImage
  ShopC --> Session[HttpSession CART]
```

### 핵심 구성요소

| 종류 | 이름 |
|------|------|
| Entity | `Shop`, `ShopImage` (+ `SavedMeta`) |
| Service | `ShopService`, `FileStorageService` |
| Repository | `ShopItemRepository` |
| Util | `ShopCategory` |
| DTO | `ShopCardDto` |
| 뷰 | `templates/shop/*` |

### 레이어 메모

등록·카드 목록은 Service, 상세·카트는 Repo — Optional. 섞임만 정리하면 됨.

---

## 8. 메인 홈

### 역할

여러 도메인의 **요약 허브**. 자체 Entity는 없고, 게시판·일정을 모아 첫 화면을 만든다.

### 기능

| 기능 | 설명 |
|------|------|
| 최근 글 | `free` / `notice` 카테고리 일부 |
| 인기글 | `ArticleService.findPopularArticles` |
| 일정 위젯 | 한국 시간 현재 월과 다가오는 일정. 넓은 화면은 목록을 두 열로 두고, 날짜를 선택하면 해당 날짜의 전체 제목을 표시 |
| 로그인 표시 | 세션의 level·points |

### 흐름

```mermaid
flowchart LR
  Main[MainController] --> AS[ArticleService]
  Main --> SchR[ScheduleRepository]
  AS --> Article
  SchR --> Schedule
  Main --> View[main.mustache]
```

경로: `GET /` (앱 진입 홈).

---

## 9. 공통 인프라

도메인은 아니지만 모든 업로드·보안의 기반이다.

| 구성요소 | 역할 |
|----------|------|
| `FileStorageService` | Multipart → `./uploads`, `SavedMeta` 생성 (썸네일 등) |
| `WebMvcConfig` | `/uploads/**` 정적 매핑 |
| `SecurityConfig` | URL별 permit / authenticated / ADMIN |
| `DataInitializer` | tripleS 메타 시드 |
| `GlobalUserInfo` / ModelAdvice | 템플릿 공통 로그인 정보·CSRF 토큰(설정상 CSRF는 비활성) |

```mermaid
flowchart LR
  Domains[게시판·아카이브·샵] --> FS[FileStorageService]
  FS --> Disk["./uploads"]
  Requests[HTTP] --> Sec[SecurityConfig]
  Sec --> Controllers
```

### 사이트 통합 검색

`/search`는 검색어 토큰을 여러 필드에 걸쳐 모두 대조한다. 구두점만 남거나 기호가 빠진 질의는 원문 부분 일치도 함께 본다. 앨범 수록곡, 행사 장소·셋리스트, 등록 일정 전체와 다음 생일·기념일을 검색하며 공개 메뉴 바로가기를 제공한다. 영상·수록곡·공연·자동완성 후보는 정규화한 읽기 전용 색인을 재사용하고, 원본 목록의 제목·출연·탭이 바뀌면 다시 만든다. 헤더의 `/api/search/suggest`는 5분마다 갱신하는 메모리 스냅샷에서 최대 8개를 반환한다.

---

## 도메인 간 의존 (간단)

```mermaid
flowchart TB
  Member -->|작성자 userId·ADMIN| Board
  Member -->|ADMIN| Media
  Member -->|ADMIN| Shop
  Member -->|ADMIN| Schedule
  Board -->|첨부| FileStorage
  Archive --> FileStorage
  Shop --> FileStorage
  Media --> YouTube[YouTube API]
  Main --> Board
  Main --> Schedule
  Triples --> Seed[DataInitializer]
```

- **강한 결합**: 게시글·댓글의 `userId` 문자열 (Members와 FK가 아닐 수 있음 — 코드상 연관 컬럼)
- **권한 결합**: ADMIN 플래그는 Security role
- **저장소 공유**: `uploads/` 를 게시판·아카이브·샵이 공유

---

## 관련 문서

| 문서 | 내용 |
|------|------|
| [PROJECT_STRUCTURE.md](./PROJECT_STRUCTURE.md) | 패키지, URL, ERD, 시퀀스 |
| [LAYER_ARCHITECTURE.md](./LAYER_ARCHITECTURE.md) | C→S→R 권장 범위 (Must/Should/Optional) |
| [README.md](../README.md) | 진입 링크 |

*기준: 2026-10 소스 트리.*

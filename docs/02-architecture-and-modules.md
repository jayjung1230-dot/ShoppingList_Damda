# Damda (담다) — 아키텍처 및 기능별 모듈화 설계 (Architecture & Modularization)

> **설계 원칙:** 기능별(Feature-based) 멀티모듈 구조를 채택하여, 특정 기능의 개선·추가·디버깅 시 다른 기능에 의도치 않은 영향(Side Effect)이 번지지 않도록 경계를 강제한다.
> **디자인 토큰 & 오프닝 기준:** `:core:ui`에 Damda 브랜드 컬러(`#152242`, `#F8F9FC`, `#EBEEF5`)와 `DamdaSplashScreen`(참고: `docs/assets/damda_splash_animation.html`의 이중 `"D"` `PathMeasure` 드로잉·교차 슬라이드·리플·워드마크 순차 리빌 애니메이션을 Compose `Canvas`로 네이티브 구현)을 정의한다.

---

## 1. 기술 스택

| 영역 | 기술 선택 | 선택 이유 |
| :--- | :--- | :--- |
| **언어** | Kotlin | Android 공식 언어, Coroutines/Flow 기반 비동기 처리에 최적화 |
| **UI** | Jetpack Compose (Material 3) | 선언형 UI, 상태 관리 명확, 바텀시트/차트 커스터마이징 용이 |
| **로컬 DB** | Room (SQLite) | 100% 온디바이스 저장, 관계형 쿼리 및 Flow 실시간 관찰 지원 |
| **DI** | Hilt | 멀티모듈 환경에서 인터페이스-구현체 바인딩과 테스트 교체 용이 |
| **네트워크/파싱** | OkHttp + Jsoup + Offscreen WebView | 1차 고속 HTML 파싱 + 2차 JS 동적 페이지 폴백 |
| **백그라운드** | WorkManager | OS 배터리 정책을 준수하는 주기적 가격 업데이트 스케줄링 |
| **설정 저장** | Jetpack DataStore (Preferences) | 업데이트 주기, 마지막 실행 날짜, 알림 토글 등 경량 설정 저장 |
| **이미지** | Coil | Compose 네이티브 지원, 디스크/메모리 캐싱 |

---

## 2. 기능별 멀티모듈 구조 (Gradle Modules)

기능 모듈(`:feature:*`)끼리는 **서로 직접 의존하지 않는다.** 공통 데이터와 도메인 모델은 `:core:*` 모듈을 통해서만 공유하며, 화면 간 이동은 `:app`의 Navigation이 조율한다.

```text
ShoppingListApp/
├── app/                          # 앱 진입점, DI 조립, Navigation 그래프, Application 초기화
│
├── core/
│   ├── model/                    # 순수 Kotlin 도메인 모델 (Product, PriceRecord, Folder, ProductStatus 등)
│   ├── analytics/                # 순수 Kotlin 가격 타이밍 인사이트 분석 엔진 (평균가 대비 등락률, 최저가 구간 판정)
│   ├── database/                 # Room DB, Entity, DAO, 마이그레이션
│   ├── datastore/                # 사용자 설정 (업데이트 주기, 마지막 자동 업데이트 일자, 알림 설정, 월간 예산, 테마)
│   ├── parser/                   # 온디바이스 상품 파싱 엔진 (공통 파서 + 쇼핑몰별 전용 파서 + WebView 폴백 + 원격 JSON 규칙)
│   ├── data/                     # Repository 인터페이스 및 구현체 (DB + Parser + DataStore 조합)
│   ├── notification/             # 로컬 알림 채널 및 알림 발송기 (목표가 도달, 하락, 판매중지, 고민 타이머)
│   └── ui/                       # 공통 Compose 디자인 시스템 (라이트/다크 테마, 가격 포맷터, 오프닝 스플래시)
│
└── feature/
    ├── share/                    # 외부 앱 공유 수신(ShareActivity) + URL 입력 및 상품 등록 바텀시트
    ├── home/                     # 메인 쇼핑리스트, 검색, 클립보드 감지, 폴더·판매처 필터, 2~3개 비교, 예산 합계
    ├── detail/                   # 상품 상세, 가격 인사이트, 주간/월간 가격 차트, 목표가·예산 연동, 고민 타이머, 편집, 구매 완료
    ├── sync/                     # 하루 최초 실행 자동 업데이트 + WorkManager 주기 업데이트 + 고민 타이머 Worker
    ├── report/                   # 과거 구매 이력, 월간/연간 소비 추이, 쇼핑몰 순위, 절약·충동구매 방어 리포트, 예산 진행 바
    ├── settings/                 # 테마, 월간 예산, 업데이트 주기, 알림 설정, 카테고리 관리, JSON 백업/복원, 원격 파서 규칙
    └── social/                   # 무서버 소셜 공유 (폴더/선물 리스트 카톡 텍스트 공유 + Damda 위시보드 PNG 이미지 카드 생성)
```

### 모듈 의존성 규칙 (격리 원칙)

```mermaid
flowchart TD
    App[":app"]
    FShare[":feature:share"]
    FHome[":feature:home"]
    FDetail[":feature:detail"]
    FSync[":feature:sync"]
    FReport[":feature:report"]
    FSettings[":feature:settings"]

    CData[":core:data"]
    CUI[":core:ui"]
    CNoti[":core:notification"]
    CParser[":core:parser"]
    CDB[":core:database"]
    CDS[":core:datastore"]
    CModel[":core:model"]

    App --> FShare & FHome & FDetail & FSync & FReport & FSettings
    FShare & FHome & FDetail & FReport & FSettings --> CData & CUI & CModel
    FSync --> CData & CNoti & CModel

    CData --> CDB & CDS & CParser & CModel
    CParser --> CModel
    CDB --> CModel
    CNoti --> CModel
    CUI --> CModel
```

- **규칙 1:** `:feature:*` 모듈은 다른 `:feature:*` 모듈을 `implementation` 할 수 없다.
- **규칙 2:** `:core:model`은 Android 프레임워크 의존성이 없는 순수 Kotlin 모듈로 유지한다 (유닛 테스트 속도 극대화).
- **규칙 3:** `:core:parser`는 UI나 DB를 모른다. 오직 `URL -> ParsedProductResult` 변환만 책임진다. 따라서 특정 쇼핑몰 파서를 수정/디버깅할 때 앱의 다른 부분을 건드릴 일이 없다.
- **규칙 4:** `:feature:sync`는 UI 없이 데이터 갱신과 알림 발송만 담당한다. 업데이트 정책을 바꿔도 홈/상세 화면 로직이 깨지지 않는다.

---

## 3. 각 핵심 모듈 상세 설계

### 3.1 `:core:parser` — 공유 텍스트 추출 + 2단계 온디바이스 파싱 엔진
국내 쇼핑몰 앱의 공유 기능은 순수 URL만 넘기지 않고 `"[쇼핑몰] 상품명 가격 https://단축링크"` 형태의 혼합 텍스트를 전달하는 경우가 많다. 이를 적극 활용하고 쇼핑몰 구조 변경에 유연하게 대응하기 위해 **3단계 파이프라인 + 전략 패턴**으로 분리한다.

```text
SharePayloadExtractor (0단계: 공유 Intent 텍스트 분석 — 네트워크 불필요)
 ├── EXTRA_TEXT / EXTRA_SUBJECT에서 URL 추출 및 텍스트 내 상품명·쇼핑몰명·가격 1차 파싱
 └── 단축 URL(link.coupang.com, naver.me 등) 리다이렉트 추적 → 정규화 URL 확보

UrlParserEngine (1~2단계: 웹페이지 상세 보강)
 ├── 1단계: OkHttp + Jsoup (고속/저전력 HTML 조회)
 │    ├── MallParserRegistry (도메인 매칭 시 전용 파서 실행)
 │    │    ├── CoupangParser
 │    │    ├── NaverSmartStoreParser
 │    │    ├── MusinsaParser
 │    │    ├── TwentyNineCmParser
 │    │    └── ... (쇼핑몰별 독립 파일로 격리)
 │    └── GenericMetaParser (폴백: JSON-LD Schema.org → Open Graph → 가격 정규식)
 │
 └── 2단계: OffscreenWebViewParser (1단계 실패 또는 SPA 동적 가격 감지 시 폴백)
      └── 백그라운드 WebView 로드 완료 후 JS 인터페이스로 DOM 텍스트/메타 추출

ProductResultMerger
 └── 웹페이지 파싱 결과(이미지·정확한 가격·브랜드·상태)와 0단계 공유 텍스트 추출 결과를 병합
     (웹 파싱이 차단되더라도 공유 텍스트에서 뽑은 상품명·쇼핑몰·URL은 보존)
 └── CategoryAutoSuggester: 쇼핑몰명·상품명 키워드 룰로 기본 카테고리 자동 추천
```

- **가격 추출 기준 (`baseSalePrice`):** 쿠폰·카드할인·적립금 혜택가는 무시하고, 비로그인 공개 페이지에 노출되는 **기본 할인 적용가(판매가)** 만 추출하여 일관된 시계열 가격 트렌드를 유지한다.
- **판매 상태 판정 기준 (`ProductStatus`):**
  - `ACTIVE`: 정상 가격 추출 및 구매 가능 상태
  - `OUT_OF_STOCK`: 페이지는 존재하나 품절 키워드/비활성 버튼 감지
  - `DISCONTINUED`: HTTP 404/410, 삭제 안내 문구, 판매 종료 리다이렉트 감지
  - `PARSE_FAILED`: 일시적 네트워크 오류나 봇 차단 (즉시 판매중지로 바꾸지 않고 연속 실패 횟수 누적 후 사용자에게 안내)

### 3.2 `:core:database` — 로컬 DB 스키마 (Room)

| 테이블 | 주요 컬럼 | 설명 |
| :--- | :--- | :--- |
| **`folders`** | `id`, `name`, `colorHex`, `iconKey`, `isDefault`, `sortOrder`, `lastUsedAt`, `createdAt` | 카테고리/폴더 (기본 10종 프리셋 + 사용자 자유 추가·수정·삭제, 리포트 차트 색상 및 최근 사용순 정렬 연동) |
| **`products`** | `id`, `folderId`, `url`, `mallName`, `brand`, `title`, `imageUrl`, `initialPrice`, `currentPrice`, `targetPrice`, `status`, `consecutiveFailCount`, `isPurchased`, `createdAt`, `lastCheckedAt` | 위시리스트에 저장된 추적 대상 상품 |
| **`price_records`** | `id`, `productId` (FK), `price`, `status`, `recordedAt` | 가격 변동 히스토리 (주간/월간 가격 차트용) |
| **`purchase_records`** | `id`, `productId` (nullable FK), `folderId` (nullable FK), `title`, `mallName`, `brand`, `purchasedPrice`, `originalPrice` (nullable), `sourceType` (`WISHLIST` \| `MANUAL`), `purchasedAt`, `memo` | 구매 이력 통합 테이블 (소비패턴 분석 차트 및 절약 리포트용) |

- **기록 최적화:** 가격 업데이트 시 **직전 기록과 가격이 동일하고 같은 날 이미 기록이 있다면 중복 행을 쌓지 않거나 일별 대표값으로 유지**하여 DB 용량을 깔끔하게 관리한다.
- **구매 테이블 분리 이유:** 수동 구매 이력은 URL이나 가격 추적이 필요 없으므로 `purchase_records`로 분리한다. 이렇게 하면 `:feature:sync`가 수동 입력 데이터를 신경 쓸 필요가 없고, `:feature:report`는 이 테이블 하나만으로 기간별·카테고리별·쇼핑몰별·계획/비계획 소비 통계를 깔끔하게 집계할 수 있다.

### 3.3 `:feature:sync` — 업데이트 스케줄링 & 알림 정책

1. **하루 최초 실행 자동 업데이트 (`DailyLaunchSyncManager`)**
   - 앱이 포그라운드로 진입할 때 `:core:datastore`의 `lastAutoSyncDate` (예: `2026-12-26`)를 오늘 날짜와 비교.
   - 다르면 즉시 백그라운드 코루틴(또는 OneTime `WorkManager`)으로 활성 상품 목록 갱신 시작 및 `lastAutoSyncDate` 갱신.
2. **주기적 백그라운드 업데이트 (`PeriodicPriceSyncWorker`)**
   - 사용자가 설정한 주기(`6h / 12h / 24h / 72h`)와 네트워크 제약(`Wi-Fi 전용` 여부)으로 `PeriodicWorkRequest` 등록.
3. **차단 방지 & 배터리 보호 규칙**
   - `isPurchased == true` 또는 `status == DISCONTINUED` 상품은 자동 갱신 제외.
   - 동일 도메인(쇼핑몰) 요청 간 **1.5~3초 랜덤 딜레이** 적용.
   - 가격 변동/목표가 도달/판매 중지 감지 시 `:core:notification`을 통해 묶음 알림 또는 개별 알림 발송.

---

## 4. 디버깅 및 테스트 전략 (모듈화 이점 극대화)

- **파서 단위 테스트 (`:core:parser`):** 각 쇼핑몰의 실제 HTML 샘플을 테스트 리소스로 저장해 두고 JVM 유닛 테스트로 검증 → 쇼핑몰 UI가 깨져도 앱을 실행하지 않고 몇 초 만에 파서 수정 및 회귀 테스트 가능.
- **가격/상태 판정 테스트 (`:core:data`, `:feature:sync`):** 가짜(Fake) 파서를 주입해 "목표가 도달 시 알림 발송", "연속 실패 시 상태 처리", "하루 최초 실행 1회만 동작" 등의 핵심 로직을 안전하게 검증.
- **UI 프리뷰 격리 (`:feature:*`):** 각 기능 화면이 독립 모듈에 있으므로 Compose `@Preview` 빌드 및 UI 수정 속도가 빠르고 충돌이 적다.

---

## 5. 향후 확장을 위한 설계 여지 (MVP 이후)

- **원격 파서 규칙 (무서버 유지):** `:core:parser` 내부의 CSS Selector 규칙을 추후 JSON 형태로 분리하면, GitHub Raw 파일이나 Firebase Remote Config에서 규칙만 내려받아 앱 배포 없이 파서 핫픽스 가능.
- **수익화(제휴 링크):** `구매하러 가기` URL 변환기를 `:core:data`의 독립 인터페이스로 분리해 두면, 추후 제휴 링크 변환 로직만 끼워 넣을 수 있음.
- **클라우드 동기화:** 모든 Repository가 인터페이스로 추상화되어 있어, 추후 로컬 Room DB에 원격 Sync 레이어만 추가 가능.

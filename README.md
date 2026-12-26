# Damda (담다) — Curated Living

여러 국내·해외 쇼핑몰의 관심 상품을 공유 한 번으로 저장하고, 가격 추이와 소비 패턴을 관리하는 **100% 온디바이스(무서버) Android 앱**입니다.

## 주요 기능

- **간편 등록**: 쇼핑몰 앱·브라우저의 공유(`ACTION_SEND`) 및 클립보드 URL 자동 감지
- **가격 추적**: 일일 최초 실행 자동 동기화 · 백그라운드 주기적 업데이트(`WorkManager`) · 목표가 알림 · 가격 타이밍 인사이트
- **합리적 소비**: 월 예산 연동, 고민 타이머(3일/7일), 월간·연간 소비 리포트 및 쇼핑몰별 지출 분석
- **글로벌 & 옵션**: 국내 주요 몰 + 해외 직구(AliExpress, Temu, Amazon) 자동 통화 감지 및 원화 환산, 수량·옵션 관리
- **멀티 폼팩터**: Android 11(API 30) 이상 및 폴더블(Galaxy Z Fold 등) 적응형 레이아웃 지원
- **위젯 & 공유**: 홈 화면 가격 하락 위젯, 위시보드 이미지·텍스트 공유, JSON 로컬 백업/복원

## 기술 스택 & 구조

- **Language / UI**: Kotlin, Jetpack Compose, Material 3
- **Local & Background**: Room, DataStore, WorkManager, Offscreen WebView Parser
- **Min / Target SDK**: Android 11 (API 30) / API 36
- **Architecture**: 기능별 독립 **17개 멀티 모듈** (`:app`, `:core:*` 9개, `:feature:*` 7개 — feature 간 직접 의존성 0)

## 빌드 & 테스트

```bash
# 단위 테스트 및 디버그 APK 빌드
./gradlew :core:currency:test :core:analytics:test :core:parser:testDebugUnitTest :app:assembleDebug
```

## 문서

- [제품 기획서](docs/01-product-spec.md)
- [아키텍처 및 모듈 설계](docs/02-architecture-and-modules.md)
- [버그 로그](docs/03-bug-log.md)

# Damda 버그 및 디버깅 관리 대장 (Bug Log)

> **원칙:** 모든 버그는 수정 전 이 문서에 먼저 기록하고, 이전 발견/수정 이력과 개발자 의도를 확인한 뒤 승인된 항목만 수정한다.

---

## 수정 완료 (FIXED)

| ID | 날짜 | 심각도 | 위치 | 내용 및 수정 내역 |
| :--- | :---: | :---: | :--- | :--- |
| **BUG-01** | 2026-12-26 | 🔴 높음 | `HomeScreen.kt` | 클립보드 `primaryClip.itemCount > 0` 가드 추가하여 빈 클립보드 크래시 방지 |
| **BUG-02** | 2026-12-26 | 🔴 높음 | `DamdaRepository.kt` | 구매 완료 상품 동일 URL 재등록 시 `REPLACE` 대신 기존 행 `update(isPurchased=false)`로 처리해 `price_records` CASCADE 삭제 방지 |
| **BUG-03** | 2026-12-26 | 🔴 높음 | `DamdaDatabase.kt`<br>`DamdaApplication.kt` | `fallbackToDestructiveMigration` 제거 후 명시적 `MIGRATION_1_2` 적용으로 업데이트 시 사용자 데이터 보존 |
| **BUG-04** | 2026-12-26 | 🟡 중간 | `MainActivity.kt` | `ProductDetailScreen`에 `BackHandler` 추가해 기기 뒤로가기 시 앱 종료 대신 홈으로 복귀 |
| **BUG-05** | 2026-12-26 | 🟡 중간 | `HomeScreen.kt` | 필터링된 마지막 상품 삭제/구매 시 사라진 카테고리·판매처 필터 자동 초기화 |
| **BUG-06** | 2026-12-26 | 🟡 중간 | `ShareReceiverActivity.kt` | 공유 바텀시트에 `settings.themeMode` 연동 및 `navigationBarsPadding()` + `imePadding()` 적용 |
| **BUG-07** | 2026-12-26 | 🟡 중간 | `DamdaRepository.kt`<br>`ProductDetailScreen.kt` | 수동 가격 편집 시 `price_records` 자동 기록 연동 + 상세 삭제 다이얼로그에 충동구매 방어 선택 체크박스 추가 |
| **BUG-08** | 2026-12-26 | 🟢 낮음 | `ShareSaveSheet.kt` | 하드코딩 색상을 `MaterialTheme.colorScheme` 시맨틱 토큰으로 교체해 다크 모드 일관성 확보 |
| **BUG-09** | 2026-12-26 | 🟢 낮음 | `DamdaRepository.kt` | `importBackupJson`에서 커스텀 `folders` 복원 및 ID 매핑, 기존 URL 안전 업데이트 적용 |
| **BUG-10** | 2026-12-26 | 🟡 중간 | `app/src/main/res/values-v31/themes.xml`<br>`DamdaSplashScreen.kt` | Android 12+ 시스템 아이콘 스플래시 투명 처리(이중 표시 제거) 및 오프닝 `1.0초 실행 + 0.5초 지연` 타이밍 조정 |
| **BUG-11** | 2026-12-26 | 🟢 낮음 | `DamdaRepository.kt` | JSON 백업·복원에 `lowestPrice`, `currencyCode`, `originalCurrencyPrice`, `quantity`, `optionText`, `memo` 및 구매 `quantity` 필드 직렬화·복원 반영 |
| **BUG-12** | 2026-12-26 | 🟢 낮음 | `HomeScreen.kt` | 2~3개 상품 비교 시트에서 `단가 기준` 명시 및 수량 2개 이상 상품의 `합계 금액` 병기 |

---

## 검토 대기 / 미수정 (OPEN)

*(현재 미수정 버그 없음)*

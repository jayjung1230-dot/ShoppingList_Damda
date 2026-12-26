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
| **BUG-13** | 2026-12-26 | 🔴 높음 | `UrlParserEngine.kt` | 2단계 WebView 폴백 `mergeResults()`에서 `currencyCode`, `originalCurrencyPrice`, `suggestedOptionText` 및 리다이렉트 `finalUrl`/`mallName` 보존 + `parseViaHttp` 몰명을 `finalUrl` 기준으로 판별 |
| **BUG-14** | 2026-12-26 | 🔴 높음 | `UrlParserEngine.kt` | `detectStatus()`에서 JSON-LD `InStock` 최우선 처리 및 `footer`/`nav`/추천 영역 제외 + 단품 품절 문구(`재입고 알림`, `sold out`) 오탐 제거 |
| **BUG-15** | 2026-12-26 | 🔴 높음 | `DamdaDatabase.kt`<br>`DamdaRepository.kt` | JSON 백업 v2에 `priceRecords`·`impulseSavedRecords` 포함, 복원 시 `isPurchased`·`memo` 보존 및 가격/구매/충동방어 이력 중복 방지 |
| **BUG-16** | 2026-12-26 | 🔴 높음 | `DamdaNotificationChannels.kt`<br>`DamdaSyncScheduler.kt`<br>`DeliberationReminderWorker.kt`<br>`MainActivity.kt` | 알림 `PendingIntent` (`setContentIntent`) 및 `EXTRA_PRODUCT_ID` 딥링크 연동으로 알림 탭 시 해당 상품 상세로 즉시 이동 |
| **BUG-17** | 2026-12-26 | 🟡 중간 | `UrlParserEngine.kt`<br>`OffscreenWebViewParser.kt` | `metaPrice` 소수점 보존 파싱(`parseDecimalAmount`)으로 해외 메타 가격 정확도 확보 + WebView 폴링 정규식에 `$`/`€`/`£`/`¥` 추가 |
| **BUG-18** | 2026-12-26 | 🟡 중간 | `OffscreenWebViewParser.kt` | `invokeOnCancellation`에서 `mainScope.launch`로 메인 스레드에서 `WebView.destroy()` 호출해 타임아웃 시 누수 방지 |
| **BUG-19** | 2026-12-26 | 🟡 중간 | `ProductDetailScreen.kt`<br>`ShareSaveSheet.kt` | 외화 상품의 원화 가격 수동 수정 시 `currencyCode = "KRW"`, `originalCurrencyPrice = null`로 전환해 수정가가 즉시 표시되도록 개선 |
| **BUG-20** | 2026-12-26 | 🟡 중간 | `ShareSaveSheet.kt` | 공유 시트에서 새 카테고리 추가 직후 `userManuallyPickedFolder = true` 설정해 선택 유지 |
| **BUG-21** | 2026-12-26 | 🟡 중간 | `ReportScreen.kt` | 수동 구매 입력 다이얼로그의 `folders.take(6)` 제한 제거 및 `verticalScroll` 추가 |
| **BUG-22** | 2026-12-26 | 🟡 중간 | `themes.xml`<br>`MainActivity.kt`<br>`ReportScreen.kt`<br>`SettingsScreen.kt` | API 30–34 `windowLightStatusBar`/`windowLightNavigationBar` 적용, `MainActivity` 테마 연동 시스템 바 제어, 하드코딩 색상 시맨틱 토큰 교체 |
| **BUG-23** | 2026-12-26 | 🟡 중간 | `DamdaDatabase.kt`<br>`DamdaRepository.kt`<br>`ReportScreen.kt` | 카테고리 삭제 시 `purchase_records.folderId`도 `"기타"`로 이관하고 리포트 도넛 차트를 표시명 기준으로 병합 |
| **BUG-24** | 2026-12-26 | 🟡 중간 | `HomeScreen.kt` | `Lifecycle.Event.ON_RESUME` 옵저버 추가로 앱 재진입 시 새로 복사한 쇼핑몰 URL 즉시 감지 |
| **BUG-25** | 2026-12-26 | 🟡 중간 | `HomeScreen.kt` | 폴더블 `600~679dp` 구간(`NavigationRail` 80dp 차감 후 `520dp+`)에서도 2열 그리드가 활성화되도록 임계값을 `500.dp`로 보정 |
| **BUG-26** | 2026-12-26 | 🟡 중간 | `DamdaFormatters.kt`<br>`DamdaSyncScheduler.kt`<br>`HomeScreen.kt`<br>`ProductDetailScreen.kt`<br>`FolderShareBottomSheet.kt`<br>`WishlistShareFormatter.kt`<br>`DamdaPriceDropWidgetProvider.kt`<br>`MainActivity.kt` | `effectiveKrwUnitPrice()`로 예산·구매·공유·위젯 환율 일원화, 일일/주기 동기화 전 당일 환율 갱신, 위젯 즉시 갱신 및 `0원` 가드 추가 |
| **BUG-27** | 2026-12-26 | 🟢 낮음 | `ProductDetailScreen.kt` | 상세 삭제 확인 다이얼로그에 `단가 × 수량` 합계 금액 표시로 실제 충동구매 방어 기록과 일치시킴 |
| **BUG-28** | 2026-12-26 | 🟢 낮음 | `UrlParserEngine.kt` | 미언급 대표 몰(롯데온·W컨셉·알라딘·교보문고·현대Hmall·이케아·아이허브·이베이·큐텐) 및 공유 단축 도메인(`ozip.me`, `a.co`, `amzn.to`, `11st.kr`) 몰명 매핑 + JSON-LD `"name"` 제목 폴백 추가 |
| **BUG-29** | 2026-12-26 | 🔴 높음 | `UrlParserEngine.kt` | `parseDecimalAmount()` 및 `foreignPriceRegex`의 `(?:,\d{3})*`를 `(?:,\d{3})+`로 수정해 쉼표 없는 4자리 이상 가격(`39900`, `$1299.99`) 절삭 회귀 해결 + 회귀 테스트 추가 |
| **BUG-30** | 2026-12-26 | 🟡 중간 | `MainActivity.kt` | 알림 딥링크 `savedInstanceState == null` 가드 및 소비 시 `intent.removeExtra(EXTRA_PRODUCT_ID)` 추가로 다크 모드 전환·재생성 시 재이동 방지 |
| **BUG-31** | 2026-12-26 | 🟡 중간 | `UrlParserEngine.kt` | `mergeResults()`에서 SPA 빈 껍데기(`"상품명 입력 필요"` / `baseSalePrice == null`) 폴백 시 2단계 WebView 제목·상태를 우선 반영 |
| **BUG-32** | 2026-12-26 | 🟡 중간 | `DamdaRepository.kt` | `refreshEntity()`에서 `baseSalePrice == null` 시 기존 외화 `currencyCode` 보존 + `0원` 저장 상품도 목표가 이하 갱신 시 `targetReached` 알림 발송 |
| **BUG-33** | 2026-12-26 | 🟡 중간 | `HomeScreen.kt`<br>`ProductDetailScreen.kt`<br>`DamdaRepository.kt`<br>`DeliberationReminderWorker.kt` | 미선택 예산 바·삭제 다이얼로그·상품 비교 시트·상세 월 예산 카드·충동방어 저장·고민 타이머 알림까지 실시간 외화 환산가(`effectiveKrwUnitPrice`) 일원화 및 `0원` 표기 제거 |

---

## 검토 대기 / 미수정 (OPEN)

*(현재 미수정 버그 없음)*

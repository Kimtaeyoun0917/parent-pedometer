# 부모님 만보기 v1.0.0

어르신이 보기 편한 큰 글씨 만보기 앱과 4×2 홈 화면 위젯 — 첫 배포입니다.

## 내려받기

- **APK**: [ParentPedometer_v1.0.0.apk](https://github.com/Kimtaeyoun0917/parent-pedometer/releases/download/v1.0.0/ParentPedometer_v1.0.0.apk)
- 파일 크기: 104,597 bytes
- SHA-256: `9354e116e9bf36b7081b91925e852ea387a6ed49e26f3c2f0cc82423b522ecd5`
- 패키지 `com.parentpedometer.app` · versionCode 1 · versionName 1.0.0
- 최소 Android 8.0 (API 26) · 대상 Android 14 (API 34)
- 서명 인증서 SHA-256: `67066146b2e936ef17db917d33cca2562e81da26212206926c518154ee7a5fd3`

## 이번 버전의 기능

### 4×2 홈 화면 위젯
- 왼쪽 끝: 오늘 걸음수(큰 굵은 숫자), `오늘 걸음` 라벨, 목표 대비 진행 막대와 퍼센트
- 오른쪽: 최근 7일 요일별 막대그래프(월~일), 날짜별 걸음수, 7일 합계, 오늘 막대 주황색 강조
- 위젯 탭 → 앱 실행, 걸음수 변경·자정·30분 주기로 자동 갱신
- `targetCellWidth=4` · `targetCellHeight=2` · `minWidth=250dp` · `minHeight=110dp` · 가로/세로 크기 조절

### 메인 화면
- 오늘 걸음수 초대형 표시, 목표 대비 달성률·진행 막대·거리(km)·칼로리(kcal)
- 목표 걸음수 `－`/`＋` 조절 (3,000~10,000보, 500보씩, 기본 5,000보)
- 최근 7일 막대그래프와 주간 합계·하루 평균
- 권한·설정 확인 카드: 활동 인식 · 알림 · 배터리 최적화 제외를 상태와 버튼으로 안내
- **홈 화면에 4×2 위젯 바로 추가** 버튼(`requestPinAppWidget`) — 미지원 런처는 안내 문구 표시

### 걸음수 측정
- `TYPE_STEP_COUNTER` 우선, 미지원 기기는 `TYPE_STEP_DETECTOR` 폴백
- `ForegroundService` (`foregroundServiceType="health"`) + 조용한 상시 알림(오늘 걸음수 표시)
- `BOOT_COMPLETED` 리시버, 자정 알람·날짜 변경 방송으로 날짜 넘김 처리
- baseline/delta 계산: 첫 측정 기준점, 같은 날 누적, 재부팅(부팅 횟수 변경·누적값 감소) 보정,
  자정을 걸친 측정의 시간 비율 분배, 여러 날 건너뛴 측정 폐기, 30일 기록 보관

### 검증
- 단위 테스트 23건 전부 통과 (`bash tests/run-tests.sh`) — 날짜 전환, 재부팅 보정, 주간 7일 통계 등
- `aapt2 dump badging` · `aapt2 dump xmltree` · `apksigner verify` 통과 (v2/v3 서명)
- 개인정보 0건 (네트워크 권한 없음, 기록은 기기 안에만 저장)

## 설치

1. APK 를 내려받아 휴대폰에서 엽니다. (처음이면 "출처를 알 수 없는 앱 설치" 허용)
2. 앱을 열고 권한·설정 확인 카드에서 활동 인식 권한 → 알림 권한 → 배터리 최적화 제외를 차례로 허용합니다.
3. `홈 화면에 4×2 위젯 바로 추가` 버튼을 누르고 확인 창에서 [추가]를 누릅니다.

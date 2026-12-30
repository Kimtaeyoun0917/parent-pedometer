# 부모님 만보기 (Parent Pedometer)

어르신이 보기 편한 **큰 글씨 네이티브 안드로이드 만보기 앱**과 **4×2 홈 화면 위젯**입니다.
걸음은 휴대폰의 걸음 센서로만 세며, 어디에도 전송하지 않고 기기 안에만 저장합니다.

- 패키지: `com.parentpedometer.app`
- 최소 지원: Android 8.0 (API 26) · 대상: Android 14 (API 34)
- 버전: `1.0.1` (versionCode 2) — 위젯 오류 수정, 변경 사항은 [docs/release-notes-1.0.1.md](docs/release-notes-1.0.1.md)
- APK: [Releases](https://github.com/Kimtaeyoun0917/parent-pedometer/releases/latest) 에서 `ParentPedometer_v1.0.1.apk` 다운로드

## 기능

### 4×2 홈 화면 위젯 (`AppWidgetProvider`)
- `targetCellWidth=4`, `targetCellHeight=2`, `minWidth=250dp`, `minHeight=110dp`, 가로·세로 크기 조절 가능
- **왼쪽 끝**: 오늘 걸음수(큰 굵은 숫자) · `오늘 걸음` 라벨 · 목표 대비 진행 막대와 퍼센트
- **오른쪽**: 최근 7일 요일별 막대그래프 — 요일(월~일), 날짜별 걸음수, 7일 합계, 오늘 막대는 주황색 강조
- 위젯을 누르면 앱이 열리고, 걸음수가 바뀌거나 자정이 지나면 자동으로 다시 그립니다 (30분 주기 갱신도 함께 설정)
- 위젯 레이아웃(`widget_pedometer.xml`)은 `RemoteViews` 로만 inflate 되므로 `@RemoteView` 가 있는 `LinearLayout`·`TextView`·`ImageView`·`ProgressBar` 만 씁니다.
  `android.view.View` 같은 클래스가 들어가면 런처에서 `Class not allowed to be inflated` 예외가 나고 홈 화면에 **"위젯을 불러올 수 없습니다."** 가 뜹니다 (v1.0.0 오류 — v1.0.1 에서 수정). `tests/check_widget_layout.py` 가 재발을 막습니다.

### 메인 화면
- 오늘 걸음수 초대형 표시(글자 크기에 맞춰 자동 조절), 목표 대비 달성률·진행 막대·거리(km)·칼로리(kcal)
- 목표 걸음수 조절: `－` / `＋` 버튼, 3,000 ~ 10,000보를 500보씩 (기본 5,000보)
- 최근 7일 막대그래프와 주간 합계·하루 평균
- 권한·설정 안내 카드: 활동 인식 권한, 알림 권한, 배터리 최적화 제외를 상태와 함께 보여 주고 버튼 한 번으로 허용 화면을 엽니다
- **"홈 화면에 4×2 위젯 바로 추가"** 버튼 — `AppWidgetManager.requestPinAppWidget()` 사용.
  지원하지 않는 런처에서는 홈 화면을 길게 눌러 [위젯]에서 고르라는 안내를 보여 줍니다.

### 걸음수 측정
- `Sensor.TYPE_STEP_COUNTER` 우선 사용, 없는 기기는 `TYPE_STEP_DETECTOR` 로 자동 폴백
- `ForegroundService` (`foregroundServiceType="health"`)로 화면을 닫아도 계속 측정,
  중요도 낮은(IMPORTANCE_LOW, 소리·진동 없음) 조용한 상시 알림에 `오늘 6,240보` 와 목표 달성률을 표시
- `BOOT_COMPLETED` 리시버로 재부팅 뒤 자동 재시작, 자정 알람과 날짜 변경 방송으로 날짜 넘김 처리

### 날짜 전환 · 재부팅 보정 로직 (`core/StepTracker`)
Android API에 의존하지 않는 순수 Java 상태 기계로 구현하고 단위 테스트로 검증합니다.

| 상황 | 처리 |
| --- | --- |
| 첫 측정 | 누적값은 부팅 이후 전체 걸음이므로 기준점(baseline)만 잡고 0보부터 시작 |
| 같은 날 측정 | `delta = 센서값 − 마지막 센서값` 을 오늘 걸음에 누적 |
| 같은 날 재부팅 | 부팅 횟수(`Settings.Global.BOOT_COUNT`)가 바뀌거나 누적값이 줄면 누적값이 0부터 다시 시작한 것으로 보고, 새로 읽힌 값 전체를 오늘 걸음에 더함(재부팅 전 걸음 유지) |
| 날짜 변경 | 지난 날짜를 기록에 보관하고 오늘은 0부터 다시 셈 |
| 자정을 걸친 측정 | 마지막 측정과 이번 측정 사이에 자정이 끼면 자정 이후 시간 비율만큼만 오늘로 가져오고 나머지는 어제로 보관 |
| 여러 날을 건너뛴 측정 | 어느 날의 걸음인지 알 수 없으므로 어느 쪽에도 더하지 않고 기준점을 다시 잡음 |
| 자정 알람 | 센서 이벤트 없이도 지난 날을 보관하고 오늘을 0으로 되돌림(기준점은 유지) |
| 기록 보관 | 최근 30일치만 유지, 주간 통계는 오늘을 포함한 7일 |

## 설치 방법

1. 위 Releases 링크에서 `ParentPedometer_v1.0.1.apk` 를 내려받습니다.
   v1.0.0 이 이미 설치되어 있으면 같은 서명 키라 그대로 덮어쓰기 설치됩니다(설정·기록 유지).
2. 휴대폰에서 파일을 열고, 처음이라면 "출처를 알 수 없는 앱 설치" 를 허용합니다.
3. 앱을 열고 **권한·설정 확인** 카드에서 세 가지를 차례로 허용합니다.
   - 활동 인식 권한 → 걸음 센서를 읽기 위해 필요 (Android 10 이상)
   - 알림 권한 → 오늘 걸음수를 조용한 상시 알림으로 보여 주기 위해 필요 (Android 13 이상)
   - 배터리 최적화 제외 → 앱을 닫아도 백그라운드에서 계속 세기 위해 필요
4. **홈 화면에 4×2 위젯 바로 추가** 버튼을 누르고 확인 창에서 [추가]를 누릅니다.
   바로 추가가 지원되지 않는 런처는 홈 화면을 길게 눌러 [위젯] → [부모님 만보기]에서 4×2 위젯을 끌어다 놓습니다.

## 빌드

Gradle 없이 JDK 17 + Android build-tools 34 로 조립하는 스크립트가 들어 있습니다.

```bash
export JAVA_HOME=/path/to/jdk-17
export BUILD_TOOLS=/path/to/android-sdk/build-tools/34.0.0
export ANDROID_JAR=/path/to/android-sdk/platforms/android-34/android.jar
export KEYSTORE=/path/to/parent-pedometer.keystore   # 없으면 새로 만든다
export KS_ALIAS=parentpedometer
export KS_PASS=...                                   # 키 비밀번호

bash android/tools/build-apk.sh out/ParentPedometer.apk
```

- 스크립트 순서: `aapt2 compile` → `aapt2 link --java` (R.java 생성) → `javac` → `d8` (min-api 26) →
  `classes.dex` 삽입 → `zipalign` → `apksigner` (v1+v2+v3)
- Android Studio / Gradle 로 열 때를 위한 `android/build.gradle`, `android/app/build.gradle` 도 함께 들어 있습니다.
- 서명 키를 새로 만들면 다음 버전은 같은 키로 서명해야 덮어쓰기 설치됩니다.

## 테스트

```bash
bash tests/run-tests.sh
```

외부 라이브러리 없이 일반 JVM 에서 실행하며, `core/StepTracker`·`core/StepFormat` 을 검증합니다.
날짜 전환, 자정 경계 분할, 재부팅 보정(부팅 횟수 변경·누적값 감소), 주간 7일 통계, 기록 30일 정리,
직렬화 왕복, 목표 범위, 표시 형식, 막대 눈금까지 23개 테스트가 들어 있습니다.
이어서 `tests/check_widget_layout.py` 가 위젯 레이아웃에 RemoteViews 비허용 태그(`<View>` 등)가 없는지,
`PedometerWidgetProvider` 가 참조하는 id 가 레이아웃에 모두 있는지 점검합니다.

## 폴더 구조

```
android/
  app/src/main/
    AndroidManifest.xml
    java/com/parentpedometer/app/
      MainActivity.java            메인 화면(큰 글씨, 목표 조절, 권한 안내, 위젯 추가 버튼)
      WeeklyChartView.java         최근 7일 막대그래프 커스텀 뷰
      StepService.java             포그라운드 서비스(health) — 걸음 센서·조용한 알림
      SystemReceiver.java          부팅·날짜 변경·자정 알람 리시버
      MidnightAlarm.java           다음 자정 알람 예약
      PedometerWidgetProvider.java 4×2 위젯 제공자
      StepStore.java               상태 저장(SharedPreferences)
      core/                        Android 비의존 순수 Java 로직(단위 테스트 대상)
    res/layout/widget_pedometer.xml   4×2 위젯 레이아웃
    res/layout/activity_main.xml      메인 화면 레이아웃
    res/xml/pedometer_widget_info.xml 위젯 정보(4×2, 250×110dp, 크기 조절)
  tools/build-apk.sh              Gradle 없는 APK 빌드 스크립트
tests/
  run-tests.sh                    단위 테스트 + 위젯 레이아웃 점검 실행
  check_widget_layout.py          위젯 레이아웃 RemoteViews 허용 태그 점검
  java/.../StepTrackerTest.java   단위 테스트 23건
tools/make_icons.py               런처 아이콘(발자국) 생성
docs/release-notes-1.0.0.md      v1.0.0 릴리스 노트
docs/release-notes-1.0.1.md      v1.0.1 릴리스 노트 (위젯 오류 수정)
```

## 개인정보

- 걸음수와 날짜별 기록은 휴대폰의 `SharedPreferences` 에만 저장됩니다. 네트워크 권한 자체가 없습니다.
- 계정·광고·분석 도구를 쓰지 않습니다.

## 라이선스

MIT License — [LICENSE](LICENSE)

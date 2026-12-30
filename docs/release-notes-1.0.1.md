# 부모님 만보기 v1.0.1

홈 화면 4×2 위젯이 **"위젯을 불러올 수 없습니다."** 로 표시되던 오류를 고친 버전입니다.

## 내려받기

- **APK**: [ParentPedometer_v1.0.1.apk](https://github.com/Kimtaeyoun0917/parent-pedometer/releases/download/v1.0.1/ParentPedometer_v1.0.1.apk)
- 파일 크기: 104,597 bytes
- SHA-256: `f28718c0c47fe5a039a68c8ad75223da01b114118a0b53ec0a7aecf1b1501de8`
- 패키지 `com.parentpedometer.app` · versionCode 2 · versionName 1.0.1
- 최소 Android 8.0 (API 26) · 대상 Android 14 (API 34)
- 서명 인증서 SHA-256: `67066146b2e936ef17db917d33cca2562e81da26212206926c518154ee7a5fd3` (v1.0.0 과 같은 키 — 기존 앱 위에 덮어쓰기 설치)

## 무엇을 고쳤나

### 원인
위젯 레이아웃 `res/layout/widget_pedometer.xml` 의 세로 구분선이
`<View android:background="@color/divider" />` 였습니다.
`android.view.View` 는 `@RemoteView` 가 아니어서, 홈 화면 런처(`AppWidgetHostView`)가 위젯을
`RemoteViews` 로 inflate 할 때

```
Class not allowed to be inflated android.view.View
```

예외를 내고, 화면에 **"위젯을 불러올 수 없습니다."** 를 표시했습니다.
(위젯 미리보기·앱 본화면은 정상이라 설치 직후에는 문제가 드러나지 않았습니다.)

### 수정
- 구분선을 `<ImageView android:contentDescription="@null" />` 로 바꿨습니다. 1dp 폭·배경색(`@color/divider`)·양쪽 여백 6dp 는 그대로라 위젯 모양은 같습니다.
- 위젯 레이아웃 전체를 전수 점검했습니다 — 쓰인 태그는 `LinearLayout`, `TextView`, `ImageView`, `ProgressBar` 뿐이고 `View` 는 0건입니다.
  (android-34 `android.jar` 에서 네 클래스 모두 `@RemoteView` 가 붙어 있음을 확인했고, 빌드된 APK 의 `aapt2 dump xmltree` 로도 확인했습니다.)
- `PedometerWidgetProvider.updateWidget` 에 try-catch(메모리 부족 `OutOfMemoryError` 포함)를 두어,
  위젯 하나를 갱신하다 실패해도 다른 위젯과 걸음 세기(서비스·앱 화면)는 계속 돌게 했습니다.
- 막대 비트맵(10dp×40dp, 7장)은 화면 밀도가 아무리 커도 넘지 않는 상한(64×256px)을 두었습니다.
  xxhdpi(3.0배)에서 한 장 30×120px 약 14KB, 7장이어도 100KB 안팎입니다.
- 재발 방지: `tests/run-tests.sh` 가 `tests/check_widget_layout.py` 로 위젯 레이아웃에 RemoteViews 비허용 태그가 없는지 점검합니다.

### 검증
- 단위 테스트 23건 통과 + 위젯 레이아웃 점검 통과 (`bash tests/run-tests.sh`)
- `aapt2 dump badging`: versionCode 2 · versionName 1.0.1
- `aapt2 dump xmltree res/layout/widget_pedometer.xml`: `View` 0건, `LinearLayout` 12 · `TextView` 19 · `ImageView` 8 · `ProgressBar` 1
- `apksigner verify`: v2·v3 서명 통과, 서명 인증서가 v1.0.0 과 동일
- 개인정보 0건 유지 (네트워크 권한 없음, 기록은 기기 안에만 저장)

## 설치

1. v1.0.0 이 설치되어 있으면 이 APK 를 그대로 덮어쓰기 설치합니다(설정·걸음 기록 유지).
2. 업데이트 직후 앱이 위젯을 다시 그립니다(`MY_PACKAGE_REPLACED`). 홈 화면의 위젯이 저절로 바뀌지 않으면 위젯을 한 번 떼었다가 다시 추가해 주세요.

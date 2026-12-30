# Android 빌드 메모

이 앱은 AndroidX 없이 프레임워크 API 만으로 만들었습니다.

## Gradle 없이 빌드 (권장)

```bash
JAVA_HOME=... BUILD_TOOLS=... ANDROID_JAR=... \
KEYSTORE=... KS_ALIAS=parentpedometer KS_PASS=... \
bash android/tools/build-apk.sh out/ParentPedometer.apk
```

스크립트가 하는 일:

1. `aapt2 compile --dir app/src/main/res -o build/res.zip`
2. `aapt2 link ... --java build/gen` — 링크용 manifest 사본에 `package` 를 넣고 `R.java` 생성
3. `javac --classpath android.jar` 로 소스 + R.java 컴파일
4. `d8 --min-api 26` 로 `classes.dex` 생성
5. `base.apk` 에 `classes.dex` 추가 → `zipalign` → `apksigner`(v1+v2+v3)

## Android Studio

`android/` 폴더를 프로젝트로 열면 `build.gradle` 설정으로 그대로 빌드할 수 있습니다.

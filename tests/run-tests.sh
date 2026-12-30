#!/usr/bin/env bash
# StepTracker / StepFormat 단위 테스트 실행 (외부 라이브러리 없이 JDK 만 사용)
#
#   bash tests/run-tests.sh
#
# JAVA_HOME 을 지정하지 않으면 PATH 의 javac/java 를 쓴다.
set -euo pipefail

HERE=$(cd "$(dirname "$0")" && pwd)
REPO=$(dirname "$HERE")
CORE="$REPO/android/app/src/main/java/com/parentpedometer/app/core"

if [ -n "${JAVA_HOME:-}" ] && [ -x "$JAVA_HOME/bin/javac" ]; then
  JAVAC="$JAVA_HOME/bin/javac"
  JAVA="$JAVA_HOME/bin/java"
else
  JAVAC=$(command -v javac)
  JAVA=$(command -v java)
fi

OUT=$(mktemp -d)
trap 'rm -rf "$OUT"' EXIT

# shellcheck disable=SC2046
"$JAVAC" -encoding UTF-8 -d "$OUT" \
  $(find "$CORE" -name '*.java') \
  $(find "$HERE/java" -name '*.java')

"$JAVA" -Dfile.encoding=UTF-8 -cp "$OUT" com.parentpedometer.app.core.StepTrackerTest

# 위젯 레이아웃이 RemoteViews 허용 클래스만 쓰는지 점검 (v1.0.1: <View> 태그 오류 재발 방지)
python3 "$HERE/check_widget_layout.py"

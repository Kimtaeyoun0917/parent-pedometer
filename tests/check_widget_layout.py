#!/usr/bin/env python3
"""위젯 레이아웃이 RemoteViews 로 inflate 될 수 있는지 정적으로 점검한다.

홈 화면 런처(AppWidgetHostView)는 위젯 레이아웃을 RemoteViews 로 inflate 하면서
@RemoteView 가 붙지 않은 클래스(android.view.View, android.widget.Switch 등)를 만나면
  Class not allowed to be inflated android.view.View
예외를 내고, 화면에는 "위젯을 불러올 수 없습니다." 라고 표시된다. (v1.0.0 오류의 원인)

이 스크립트는 android/app/src/main/res/layout/widget_pedometer.xml 을 읽어
  1) RemoteViews 허용 클래스(태그)만 쓰였는지
  2) PedometerWidgetProvider.java 가 참조하는 R.id / R.layout 이 실제로 있는지
를 확인한다. 하나라도 어긋나면 종료 코드 1 로 실패한다.

외부 라이브러리 없이 python3 표준 라이브러리만 쓴다.
"""

from __future__ import annotations

import re
import sys
import xml.etree.ElementTree as ET
from pathlib import Path

HERE = Path(__file__).resolve().parent
REPO = HERE.parent
LAYOUT_DIR = REPO / "android/app/src/main/res/layout"
WIDGET_LAYOUT = LAYOUT_DIR / "widget_pedometer.xml"
PROVIDER = (
    REPO
    / "android/app/src/main/java/com/parentpedometer/app/PedometerWidgetProvider.java"
)

ANDROID_NS = "{http://schemas.android.com/apk/res/android}"

# Android 문서 "Create a simple widget > Create the widget layout" 에 실린
# RemoteViews 로 inflate 할 수 있는 레이아웃/위젯 클래스.
# (이 목록에 없는 태그는 @RemoteView 가 없어 런처에서 "Class not allowed to be inflated" 가 난다.)
ALLOWED_TAGS = frozenset(
    {
        # 레이아웃
        "FrameLayout",
        "LinearLayout",
        "RelativeLayout",
        "GridLayout",
        # 위젯
        "AnalogClock",
        "Button",
        "Chronometer",
        "ImageButton",
        "ImageView",
        "ProgressBar",
        "TextView",
        "ViewFlipper",
        "ListView",
        "GridView",
        "StackView",
        "AdapterViewFlipper",
        "ViewStub",
        "RadioGroup",
        "RadioButton",
        "CheckBox",
        "ToggleButton",
        "EditText",
        "MultiAutoCompleteTextView",
        "AutoCompleteTextView",
        "TextClock",
        "DigitalClock",
    }
)


def local(tag: str) -> str:
    return tag.rsplit("}", 1)[-1]


def main() -> int:
    errors: list[str] = []

    if not WIDGET_LAYOUT.is_file():
        print(f"[FAIL] 레이아웃 파일이 없습니다: {WIDGET_LAYOUT}", file=sys.stderr)
        return 1

    root = ET.parse(WIDGET_LAYOUT).getroot()

    tag_counts: dict[str, int] = {}
    layout_ids: set[str] = set()
    for el in root.iter():
        name = local(el.tag)
        tag_counts[name] = tag_counts.get(name, 0) + 1
        if name not in ALLOWED_TAGS:
            errors.append(
                f"RemoteViews 에서 inflate 할 수 없는 태그 <{name}> "
                f"({WIDGET_LAYOUT.name}) — @RemoteView 없는 클래스는 런처에서 예외가 난다"
            )
        raw_id = el.attrib.get(ANDROID_NS + "id", "")
        if raw_id.startswith("@+id/"):
            layout_ids.add(raw_id[len("@+id/") :])

    print("== 위젯 레이아웃 RemoteViews 점검")
    print(f"   파일: {WIDGET_LAYOUT.relative_to(REPO)}")
    print("   태그: " + ", ".join(f"{k} {v}" for k, v in sorted(tag_counts.items())))
    if "View" in tag_counts:
        errors.append(
            f"<View> 태그가 {tag_counts['View']}건 남아 있다 — "
            "<ImageView android:contentDescription=\"@null\" /> 로 바꿔야 한다"
        )
    if not errors:
        print(f"   [PASS] 허용 태그만 사용 (금지 태그 0건, id {len(layout_ids)}개)")

    # PedometerWidgetProvider.java 가 참조하는 리소스가 레이아웃에 실제로 있는지
    src = PROVIDER.read_text(encoding="utf-8")
    referenced_ids = sorted(set(re.findall(r"R\.id\.(\w+)", src)))
    missing_ids = [i for i in referenced_ids if i not in layout_ids]
    for i in missing_ids:
        errors.append(f"PedometerWidgetProvider 가 참조하는 R.id.{i} 가 위젯 레이아웃에 없다")
    referenced_layouts = sorted(set(re.findall(r"R\.layout\.(\w+)", src)))
    for lay in referenced_layouts:
        if not (LAYOUT_DIR / f"{lay}.xml").is_file():
            errors.append(f"PedometerWidgetProvider 가 참조하는 R.layout.{lay} 파일이 없다")
    if not missing_ids:
        print(f"   [PASS] Provider 참조 id {len(referenced_ids)}개 모두 레이아웃에 존재")

    if errors:
        print("위젯 레이아웃 점검 실패:", file=sys.stderr)
        for e in errors:
            print(f"   - {e}", file=sys.stderr)
        return 1

    print("위젯 레이아웃 점검 통과")
    return 0


if __name__ == "__main__":
    sys.exit(main())

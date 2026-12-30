#!/usr/bin/env python3
"""부모님 만보기 런처 아이콘을 만든다 (외부 이미지 없이 도형으로 그린 발자국).

  python3 tools/make_icons.py

만드는 파일
  android/app/src/main/res/drawable-nodpi/ic_launcher_foreground.png   (적응형 아이콘 전경 432px)
  android/app/src/main/res/mipmap-<density>/ic_launcher.png             (48~192px 둥근 사각형)
  android/app/src/main/res/mipmap-<density>/ic_launcher_round.png       (48~192px 원형)
"""
import os
from PIL import Image, ImageDraw

HERE = os.path.dirname(os.path.abspath(__file__))
REPO = os.path.dirname(HERE)
RES = os.path.join(REPO, "android", "app", "src", "main", "res")

GREEN = (0x1E, 0x7A, 0x46, 255)
WHITE = (255, 255, 255, 255)

DENSITIES = {
    "mdpi": 48,
    "hdpi": 72,
    "xhdpi": 96,
    "xxhdpi": 144,
    "xxxhdpi": 192,
}


def draw_footprint(draw, cx, cy, s, color):
    """발자국(발바닥 + 발가락 5개)을 그린다. s 는 발 크기 기준 단위(픽셀)."""
    # 발바닥(앞꿈치)
    draw.ellipse([cx - 0.17 * s, cy - 0.06 * s, cx + 0.17 * s, cy + 0.30 * s], fill=color)
    # 뒤꿈치
    draw.ellipse([cx - 0.15 * s, cy + 0.12 * s, cx + 0.15 * s, cy + 0.48 * s], fill=color)
    # 발가락 5개 (엄지가 왼쪽)
    toes = [
        (-0.105, -0.170, 0.078, 0.060),
        (-0.020, -0.235, 0.060, 0.050),
        (0.060, -0.225, 0.054, 0.046),
        (0.130, -0.180, 0.047, 0.042),
        (0.185, -0.115, 0.040, 0.036),
    ]
    for dx, dy, rx, ry in toes:
        tx = cx + dx * s
        ty = cy + dy * s
        draw.ellipse([tx - rx * s, ty - ry * s, tx + rx * s, ty + ry * s], fill=color)


def make_foreground(size=432):
    big = size * 4
    img = Image.new("RGBA", (big, big), (0, 0, 0, 0))
    d = ImageDraw.Draw(img)
    s = 270 * 4
    cx = big / 2 - 4 * 4  # 발가락이 오른쪽으로 기울어 살짝 왼쪽 보정
    cy = big / 2 - 26 * 4
    draw_footprint(d, cx, cy, s, WHITE)
    img = img.resize((size, size), Image.LANCZOS)
    out = os.path.join(RES, "drawable-nodpi", "ic_launcher_foreground.png")
    os.makedirs(os.path.dirname(out), exist_ok=True)
    img.save(out, "PNG", optimize=True)
    print("wrote", out, img.size)


def make_legacy(size, round_icon):
    big = size * 8
    img = Image.new("RGBA", (big, big), (0, 0, 0, 0))
    d = ImageDraw.Draw(img)
    if round_icon:
        d.ellipse([0, 0, big - 1, big - 1], fill=GREEN)
    else:
        radius = int(big * 0.22)
        d.rounded_rectangle([0, 0, big - 1, big - 1], radius=radius, fill=GREEN)
    s = big * 0.60
    cx = big * 0.5 - big * 0.01
    cy = big * 0.46
    draw_footprint(d, cx, cy, s, WHITE)
    img = img.resize((size, size), Image.LANCZOS)
    return img


def main():
    make_foreground(432)
    for density, size in DENSITIES.items():
        folder = os.path.join(RES, "mipmap-" + density)
        os.makedirs(folder, exist_ok=True)
        square = make_legacy(size, False)
        square.save(os.path.join(folder, "ic_launcher.png"), "PNG", optimize=True)
        circle = make_legacy(size, True)
        circle.save(os.path.join(folder, "ic_launcher_round.png"), "PNG", optimize=True)
        print("wrote", density, size)

    anydpi = os.path.join(RES, "mipmap-anydpi-v26")
    os.makedirs(anydpi, exist_ok=True)
    for name in ("ic_launcher.xml", "ic_launcher_round.xml"):
        with open(os.path.join(anydpi, name), "w", encoding="utf-8") as f:
            f.write(
                '<?xml version="1.0" encoding="utf-8"?>\n'
                '<adaptive-icon xmlns:android="http://schemas.android.com/apk/res/android">\n'
                '    <background android:drawable="@color/ic_launcher_background" />\n'
                '    <foreground android:drawable="@drawable/ic_launcher_foreground" />\n'
                '</adaptive-icon>\n'
            )
    print("wrote adaptive icon xml")


if __name__ == "__main__":
    main()

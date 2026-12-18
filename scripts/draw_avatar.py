# -*- coding: utf-8 -*-
"""绘制数字人 Q 版头像（chibi 风格）。

参考特征（来自用户提供的正装照）：
    · 深色短发、略偏分、发际线清晰
    · 黑色西装外套 + 白色衬衫 + 黑色领带
    · 白色耳机（单侧，左耳）
    · 肤色偏暖，眉毛较浓，眼神专注

Q 版化处理：
    · 头身比约 1:1.15，头大身小
    · 眼睛放大、眉毛加粗，突出表情
    · 简化细节，保留发型/配色/服装等辨识特征
    · 圆润线条 + 柔和描边，扁平化配色

输出：透明背景 PNG，1024x1024
"""
from pathlib import Path

from PIL import Image, ImageDraw, ImageFilter

OUT_DIR = Path(r"C:\Users\鸢\WorkBuddy\2026-10-27-14-01-41\001\frontend\src\assets\avatar")
OUT_DIR.mkdir(parents=True, exist_ok=True)
SIZE = 1024

# ---------------- 配色 ----------------
SKIN = "#f6d3b8"
SKIN_SHADE = "#e8bb9c"
HAIR = "#2b2b33"
HAIR_LIGHT = "#3d3d47"
SUIT = "#3a3f4b"
SUIT_DARK = "#2b303a"
SHIRT = "#f2f5fa"
SHIRT_SHADE = "#dfe5ee"
TIE = "#23262e"
TIE_LIGHT = "#33373f"
OUTLINE = "#33363f"
BROW = "#2a2a32"
EYE_WHITE = "#ffffff"
IRIS = "#3a3226"
BLUSH = "#f2a68f"
MOUTH = "#c4705e"
DEVICE = "#e8ebf0"
DEVICE_DARK = "#b9bfca"


def E(v):
    """设计稿坐标（1000 基准）转实际像素。"""
    return int(round(v * SIZE / 1000))


def ellipse(d, cx, cy, rx, ry, fill=None, outline=None, width=0):
    d.ellipse([E(cx - rx), E(cy - ry), E(cx + rx), E(cy + ry)],
              fill=fill, outline=outline, width=width)


def round_rect(d, x1, y1, x2, y2, r, fill=None, outline=None, width=0):
    d.rounded_rectangle([E(x1), E(y1), E(x2), E(y2)], radius=E(r),
                        fill=fill, outline=outline, width=width)


def polygon(d, points, fill=None, outline=None):
    d.polygon([(E(x), E(y)) for x, y in points], fill=fill, outline=outline)


# 身体轮廓坐标（供主体和阴影复用）
BODY = [(276, 1000), (296, 736), (414, 660), (586, 660), (704, 736), (724, 1000)]


def draw_body(d):
    """西装身体：肩膀 → 翻领 → 衬衫 → 领带，与头部通过颈部衔接。"""
    # 脖子
    round_rect(d, 452, 596, 548, 712, 20, fill=SKIN_SHADE)

    # 肩膀主体
    polygon(d, BODY, fill=SUIT)

    # 左右西装翻领
    polygon(d, [(414, 660), (470, 1000), (500, 1000), (492, 726), (450, 672)], fill=SUIT_DARK)
    polygon(d, [(586, 660), (530, 1000), (500, 1000), (508, 726), (550, 672)], fill=SUIT_DARK)

    # 白衬衫 V 领
    polygon(d, [(450, 672), (492, 726), (508, 726), (550, 672), (542, 880), (458, 880)],
            fill=SHIRT)
    # 衬衫领口翻边
    polygon(d, [(450, 672), (492, 726), (468, 742), (436, 698)], fill=SHIRT_SHADE)
    polygon(d, [(550, 672), (508, 726), (532, 742), (564, 698)], fill=SHIRT_SHADE)

    # 领带结 + 领带身
    polygon(d, [(492, 728), (508, 728), (516, 756), (500, 788), (484, 756)], fill=TIE_LIGHT)
    polygon(d, [(500, 788), (516, 756), (524, 880), (500, 990), (476, 880), (484, 756)],
            fill=TIE)


def draw_head(d):
    """头部：后发 → 脸 → 五官 → 前发。"""
    # 耳机（左耳侧，来自原照的特征）
    ellipse(d, 392, 522, 24, 40, fill=DEVICE, outline=OUTLINE, width=E(4))
    round_rect(d, 356, 548, 396, 622, 16, fill=DEVICE, outline=OUTLINE, width=E(4))
    d.arc([E(448), E(330), E(556), E(472)], start=105, end=195,
          fill=DEVICE_DARK, width=E(9))

    # 后层头发
    ellipse(d, 500, 396, 234, 228, fill=HAIR)

    # 脸
    ellipse(d, 500, 452, 196, 214, fill=SKIN)
    ellipse(d, 306, 472, 34, 46, fill=SKIN, outline=SKIN_SHADE, width=E(3))
    ellipse(d, 694, 472, 34, 46, fill=SKIN, outline=SKIN_SHADE, width=E(3))

    # 下巴轻微阴影
    # 下巴底部渐变阴影（改用弧线而非色块，避免"贴纸"感）

    # 前层头发：斜分刘海
    # 下沿走一条连续缓和的弧线（右侧略低），不做 M 形缺口，避免露出额头尖角
    polygon(d, [(296, 442), (312, 326), (396, 256), (500, 238), (604, 252), (680, 300),
                (706, 430), (688, 372), (640, 326), (582, 308), (520, 314),
                (458, 320), (398, 332), (344, 362), (310, 400)], fill=HAIR)
    d.arc([E(356), E(266), E(556), E(398)], start=200, end=290,
          fill=HAIR_LIGHT, width=E(10))
    d.arc([E(558), E(276), E(678), E(398)], start=250, end=320,
          fill=HAIR_LIGHT, width=E(7))

    # 眉毛：加粗上扬，保留浓眉特征
    polygon(d, [(376, 430), (410, 406), (462, 410), (462, 426), (412, 426), (384, 442)],
            fill=BROW)
    polygon(d, [(538, 410), (590, 406), (624, 430), (616, 442), (588, 426), (538, 426)],
            fill=BROW)

    # 眼睛（Q 版放大）
    for cx, flip in ((424, 1), (576, -1)):
        ellipse(d, cx, 494, 52, 44, fill=EYE_WHITE, outline=OUTLINE, width=E(5))
        ellipse(d, cx, 498, 34, 38, fill=IRIS)
        ellipse(d, cx, 500, 18, 21, fill="#1c1812")
        ellipse(d, cx - 12 * flip, 482, 13, 14, fill="#ffffff")
        ellipse(d, cx + 14 * flip, 514, 7, 7, fill="#f0e6d8")
        d.arc([E(cx - 52), E(450), E(cx + 52), E(538)], start=195, end=345,
              fill=OUTLINE, width=E(8))

    # 鼻子
    d.arc([E(482), E(538), E(518), E(580)], start=30, end=150,
          fill=SKIN_SHADE, width=E(6))

    # 嘴
    d.arc([E(468), E(578), E(532), E(626)], start=15, end=165,
          fill=MOUTH, width=E(7))


def draw_blush(img):
    """腮红单独一层并模糊，做出柔和的 Q 版红晕。"""
    layer = Image.new("RGBA", (SIZE, SIZE), (0, 0, 0, 0))
    bd = ImageDraw.Draw(layer)
    ellipse(bd, 364, 572, 34, 19, fill=BLUSH)
    ellipse(bd, 636, 572, 34, 19, fill=BLUSH)
    layer = layer.filter(ImageFilter.GaussianBlur(E(20)))
    img.alpha_composite(layer)


def draw_avatar() -> Image.Image:
    img = Image.new("RGBA", (SIZE, SIZE), (0, 0, 0, 0))
    d = ImageDraw.Draw(img)
    draw_body(d)
    draw_head(d)
    draw_blush(img)

    # 柔和投影，提升立体感
    shadow = Image.new("RGBA", (SIZE, SIZE), (0, 0, 0, 0))
    sd = ImageDraw.Draw(shadow)
    ellipse(sd, 500, 466, 252, 270, fill=(60, 64, 78, 85))
    polygon(sd, BODY, fill=(60, 64, 78, 85))
    shadow = shadow.filter(ImageFilter.GaussianBlur(E(24)))

    base = Image.new("RGBA", (SIZE, SIZE), (0, 0, 0, 0))
    base.alpha_composite(shadow)
    base.alpha_composite(img)
    return base


def main() -> int:
    img = draw_avatar()

    full = OUT_DIR / "digital-human-q.png"
    img.save(full)
    print(f"  digital-human-q.png         {img.size[0]}x{img.size[1]}  {full.stat().st_size/1024:.1f} KB")

    # 圆形版（前端圆形头像卡片）
    rounded = img.copy()
    mask = Image.new("L", (SIZE, SIZE), 0)
    ImageDraw.Draw(mask).ellipse([0, 0, SIZE - 1, SIZE - 1], fill=255)
    rounded.putalpha(mask)
    circle = OUT_DIR / "digital-human-q-circle.png"
    rounded.save(circle)
    print(f"  digital-human-q-circle.png  {SIZE}x{SIZE}  {circle.stat().st_size/1024:.1f} KB")

    # 小尺寸（列表/角标）
    small = img.resize((160, 160), Image.LANCZOS)
    sp = OUT_DIR / "digital-human-q-160.png"
    small.save(sp)
    print(f"  digital-human-q-160.png     160x160  {sp.stat().st_size/1024:.1f} KB")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
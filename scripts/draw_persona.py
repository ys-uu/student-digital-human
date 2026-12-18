# -*- coding: utf-8 -*-
"""数字人形象生成器：3 种风格 × 6 种表情，纯 Pillow 矢量拼装。

设计思路（对应《形象与情绪》方案）：
    · 形象层 = 风格(style) × 皮肤(skin)：1 学识型 / 2 活泼型 / 3 沉稳型
    · 表情层 = 6 种情绪状态：idle 平静 / thinking 思考 / happy 开心 /
                              shy 害羞 / concerned 关切 / encouraging 鼓劲
    · 每套输出三种尺寸用途的图：主图 512（形象页）、圆形 256（卡片）、缩略 96（列表）

坐标系：所有图形按 1000×1000 设计稿坐标书写，输出时按目标尺寸等比缩放，
这样换尺寸不用改坐标，也方便和设计师的稿子对齐。

用法：
    python scripts/draw_persona.py
"""
from __future__ import annotations

import math
from dataclasses import dataclass, field
from pathlib import Path

from PIL import Image, ImageDraw, ImageFilter

OUT_ROOT = Path(
    r"C:\Users\鸢\WorkBuddy\2026-10-27-14-01-41\001\frontend\src\assets\persona"
)


# ============================================================
# 风格定义
# ============================================================
@dataclass
class Style:
    key: str
    name: str
    # 配色
    skin: str
    skin_shade: str
    hair: str
    hair_light: str
    cloth: str
    cloth_dark: str
    accent: str
    iris: str = "#3a3226"
    # 造型开关
    hair_style: str = "short_split"   # short_split / bob / buzz
    headset: bool = False
    glasses: bool = False
    collar: str = "suit"              # suit / hoodie / vest
    extra: dict = field(default_factory=dict)


STYLES = [
    # 学识型：深色短发 + 西装领带 + 耳机，参考现有 Q 版形象
    Style(
        key="1", name="学识型",
        skin="#f6d3b8", skin_shade="#e8bb9c",
        hair="#2b2b33", hair_light="#3d3d47",
        cloth="#3a3f4b", cloth_dark="#2b303a",
        accent="#6a8dff",
        hair_style="short_split", headset=True, collar="suit",
    ),
    # 活泼型：栗色空气刘海 + 黄色连帽衫
    Style(
        key="2", name="活泼型",
        skin="#fbdcc4", skin_shade="#f0c6a6",
        hair="#8a4a2b", hair_light="#a4603c",
        cloth="#f2a33c", cloth_dark="#d98b23",
        accent="#ff7a59",
        iris="#5a3a22",
        hair_style="bob", headset=False, collar="hoodie",
    ),
    # 沉稳型：黑发 + 细框眼镜 + 藏青马甲 + 白衬衫
    Style(
        key="3", name="沉稳型",
        skin="#efc9a8", skin_shade="#dcb28f",
        hair="#1f1f26", hair_light="#2e2e37",
        cloth="#26364f", cloth_dark="#1a2637",
        accent="#3aa6a0",
        iris="#2b2b33",
        hair_style="buzz", headset=False, glasses=True, collar="vest",
    ),
]

# ============================================================
# 表情定义
# ============================================================
# eye：normal / happy(弯月) / half(半眯) / wide(睁大) / down(向下看)
# brow：normal / raise / worry / angry_soft
# mouth：smile / open_smile / small / o / flat / grin
# extra：blush / tears_shine / sparkle / sweat / fist

EMOTIONS = {
    "idle": dict(name="平静", eye="normal", brow="normal", mouth="small", extra=[]),
    "thinking": dict(name="思考", eye="up", brow="raise", mouth="flat", extra=[]),
    "happy": dict(name="开心", eye="happy", brow="raise", mouth="open_smile", extra=["sparkle"]),
    "shy": dict(name="害羞", eye="happy", brow="worry", mouth="small", extra=["blush", "sweat"]),
    "concerned": dict(name="关切", eye="wide", brow="worry", mouth="o", extra=[]),
    "encouraging": dict(name="鼓劲", eye="normal", brow="raise", mouth="grin", extra=["sparkle"]),
}

EMOTION_ORDER = ["idle", "thinking", "happy", "shy", "concerned", "encouraging"]


# ============================================================
# 绘图基类
# ============================================================
class Painter:
    def __init__(self, size: int, style: Style, emo: dict):
        self.S = size
        self.st = style
        self.emo = emo
        self.img = Image.new("RGBA", (size, size), (0, 0, 0, 0))
        self.d = ImageDraw.Draw(self.img)

    # ---------- 坐标换算 ----------
    def E(self, v) -> int:
        return int(round(v * self.S / 1000))

    def sc(self, pts):
        return [(self.E(x), self.E(y)) for x, y in pts]

    # ---------- 基础图元 ----------
    def ell(self, cx, cy, rx, ry, fill=None, outline=None, width=0):
        self.d.ellipse(
            [self.E(cx - rx), self.E(cy - ry), self.E(cx + rx), self.E(cy + ry)],
            fill=fill, outline=outline, width=width or 0,
        )

    def rrect(self, x1, y1, x2, y2, r, fill=None, outline=None, width=0):
        self.d.rounded_rectangle(
            [self.E(x1), self.E(y1), self.E(x2), self.E(y2)],
            radius=self.E(r), fill=fill, outline=outline, width=width or 0,
        )

    def poly(self, pts, fill=None, outline=None):
        self.d.polygon(self.sc(pts), fill=fill, outline=outline)

    def arc(self, box, start, end, fill, width):
        self.d.arc([self.E(v) for v in box], start=start, end=end,
                   fill=fill, width=width or 1)

    def line(self, pts, fill, width):
        self.d.line(self.sc(pts), fill=fill, width=width or 1, joint="curve")

    def dot(self, cx, cy, r, fill):
        self.ell(cx, cy, r, r, fill=fill)


# ============================================================
# 造型绘制
# ============================================================
BODY = [(276, 1000), (296, 736), (414, 660), (586, 660), (704, 736), (724, 1000)]
OUTLINE = "#33363f"
WHITE = "#ffffff"


def draw_body(p: Painter):
    st = p.st
    w = p.E(4)

    # 脖子
    p.rrect(452, 596, 548, 712, 20, fill=st.skin_shade)

    # 肩膀主体
    p.poly(BODY, fill=st.cloth)

    if st.collar == "suit":
        # 西装翻领 + 白衬衫 V 领 + 领带
        p.poly([(414, 660), (470, 1000), (500, 1000), (492, 726), (450, 672)], fill=st.cloth_dark)
        p.poly([(586, 660), (530, 1000), (500, 1000), (508, 726), (550, 672)], fill=st.cloth_dark)
        p.poly([(450, 672), (492, 726), (508, 726), (550, 672), (542, 880), (458, 880)], fill="#f2f5fa")
        p.poly([(450, 672), (492, 726), (468, 742), (436, 698)], fill="#dfe5ee")
        p.poly([(550, 672), (508, 726), (532, 742), (564, 698)], fill="#dfe5ee")
        p.poly([(492, 728), (508, 728), (516, 756), (500, 788), (484, 756)], fill="#33373f")
        p.poly([(500, 788), (516, 756), (524, 880), (500, 990), (476, 880), (484, 756)], fill="#23262e")

    elif st.collar == "hoodie":
        # 连帽衫：帽子轮廓 + 抽绳 + 大领口
        p.ell(500, 690, 150, 46, fill=st.cloth_dark)
        p.poly([(414, 660), (446, 1000), (554, 1000), (586, 660),
                (556, 700), (500, 760), (444, 700)], fill=st.cloth)
        # 领口白色内衬
        p.poly([(444, 700), (500, 760), (556, 700), (546, 688), (500, 730), (454, 688)], fill="#fdf7ec")
        # 抽绳
        p.line([(468, 740), (462, 872)], fill="#fdf7ec", width=p.E(9))
        p.line([(532, 740), (538, 872)], fill="#fdf7ec", width=p.E(9))
        p.dot(462, 872, 13, "#fdf7ec")
        p.dot(538, 872, 13, "#fdf7ec")
        # 胸前小图案
        p.dot(500, 900, 26, st.accent)

    else:  # vest 马甲 + 白衬衫
        p.poly([(414, 660), (470, 1000), (530, 1000), (586, 660)], fill="#eef2f8")
        p.poly([(414, 660), (470, 1000), (500, 1000), (492, 726), (450, 672)], fill=st.cloth_dark)
        p.poly([(586, 660), (530, 1000), (500, 1000), (508, 726), (550, 672)], fill=st.cloth_dark)
        p.poly([(450, 672), (492, 726), (508, 726), (550, 672), (546, 740), (454, 740)], fill="#f2f5fa")
        # 马甲纽扣
        for cy in (820, 900, 970):
            p.dot(500, cy, 10, "#dbe2ec")
        # 口袋巾
        p.poly([(500, 790), (520, 790), (516, 806), (504, 806)], fill=st.accent)


def draw_head(p: Painter):
    st = p.st
    w = p.E(4)

    # 耳机（学识型）
    if st.headset:
        p.ell(392, 522, 24, 40, fill="#e8ebf0", outline=OUTLINE, width=w)
        p.rrect(356, 548, 396, 622, 16, fill="#e8ebf0", outline=OUTLINE, width=w)
        p.arc([448, 330, 556, 472], 105, 195, fill="#b9bfca", width=p.E(9))

    # 后层头发
    if st.hair_style == "bob":
        p.ell(500, 404, 250, 246, fill=st.hair)
    else:
        p.ell(500, 396, 234, 228, fill=st.hair)

    # 脸
    p.ell(500, 452, 196, 214, fill=st.skin)
    p.ell(306, 472, 34, 46, fill=st.skin, outline=st.skin_shade, width=p.E(3))
    p.ell(694, 472, 34, 46, fill=st.skin, outline=st.skin_shade, width=p.E(3))

    # 前发
    if st.hair_style == "short_split":
        p.poly([(296, 442), (312, 326), (396, 256), (500, 238), (604, 252), (680, 300),
                (706, 430), (688, 372), (640, 326), (582, 308), (520, 314),
                (458, 320), (398, 332), (344, 362), (310, 400)], fill=st.hair)
        p.arc([356, 266, 556, 398], 200, 290, fill=st.hair_light, width=p.E(10))
        p.arc([558, 276, 678, 398], 250, 320, fill=st.hair_light, width=p.E(7))

    elif st.hair_style == "bob":
        # 空气刘海：几个弧形发束 + 两侧鬓发
        p.poly([(276, 470), (286, 340), (380, 268), (500, 252), (620, 268), (714, 340),
                (724, 470), (700, 470), (690, 360), (620, 330), (540, 372),
                (460, 372), (380, 330), (310, 360), (300, 470)], fill=st.hair)
        # 刘海分束
        p.poly([(402, 340), (460, 300), (540, 300), (598, 340),
                (578, 368), (540, 336), (500, 350), (460, 336), (422, 368)], fill=st.hair_light)
        # 分束高光（比发色亮一档，避免大块死黑）
        for x1, x2 in ((380, 470), (470, 540), (540, 620)):
            p.arc([x1 - 26, 282, x2 + 26, 392], 200, 340, fill=st.hair_light, width=p.E(7))
        # 两侧长发
        p.poly([(276, 470), (296, 700), (330, 700), (316, 470)], fill=st.hair)
        p.poly([(724, 470), (704, 700), (670, 700), (684, 470)], fill=st.hair)

    else:  # buzz 短寸：不要画成"发箍"，用整体发际线 + 极淡的发丝高光
        p.poly([(290, 446), (302, 338), (392, 264), (500, 246), (608, 264), (698, 338),
                (710, 446), (694, 380), (640, 332), (560, 316), (440, 316),
                (360, 332), (306, 380)], fill=st.hair)
        p.arc([350, 292, 650, 386], 205, 335, fill=st.hair_light, width=p.E(5))
        for ox in (-70, 0, 70):
            p.arc([470 + ox, 268, 530 + ox, 330], 210, 330, fill=st.hair_light, width=p.E(3))

    # 眉毛
    draw_brows(p)

    # 眼睛 / 嘴 / 附加
    draw_eyes(p)
    draw_mouth(p)
    draw_extras(p)

    # 眼镜（沉稳型）
    if st.glasses:
        for cx in (424, 576):
            p.rrect(cx - 74, 448, cx + 74, 552, 30, outline="#5a6472", width=p.E(7))
        p.line([(498, 500), (502, 500)], fill="#5a6472", width=p.E(7))
        p.line([(350, 492), (306, 486)], fill="#5a6472", width=p.E(6))
        p.line([(650, 492), (694, 486)], fill="#5a6472", width=p.E(6))


def draw_brows(p: Painter):
    mode = p.emo["brow"]
    c = p.st.hair_light if p.st.hair_style == "bob" else p.st.hair

    if mode == "raise":
        left = [(376, 420), (410, 392), (462, 396), (462, 414), (412, 414), (384, 432)]
        right = [(538, 396), (590, 392), (624, 420), (616, 432), (588, 414), (538, 414)]
    elif mode == "worry":
        # 八字眉：内侧（靠鼻梁）高、外侧低，眉头皱起
        left = [(376, 444), (410, 436), (462, 404), (462, 420), (412, 450), (384, 458)]
        right = [(538, 404), (590, 436), (624, 444), (616, 458), (588, 450), (538, 420)]
    else:  # normal
        left = [(376, 430), (410, 406), (462, 410), (462, 426), (412, 426), (384, 442)]
        right = [(538, 410), (590, 406), (624, 430), (616, 442), (588, 426), (538, 426)]

    p.poly(left, fill=c)
    p.poly(right, fill=c)


def draw_eyes(p: Painter):
    mode = p.emo["eye"]
    st = p.st

    for cx, flip in ((424, 1), (576, -1)):
        if mode == "happy":
            # 弯月眼：向上凸的弧
            p.arc([cx - 58, 462, cx + 58, 540], 200, 340, fill=OUTLINE, width=p.E(11))
            continue
        if mode == "half":
            # 半眯：只画下半部 + 一条眼睑
            p.d.rectangle([p.E(cx - 52), p.E(452), p.E(cx + 52), p.E(538)], fill=None)
            p.ell(cx, 494, 52, 44, fill=WHITE, outline=OUTLINE, width=p.E(5))
            p.ell(cx, 512, 34, 26, fill=st.iris)
            p.ell(cx, 512, 16, 14, fill="#1c1812")
            p.ell(cx - 12 * flip, 504, 12, 12, fill=WHITE)
            p.ell(cx, 470, 56, 22, fill=st.skin)
            p.arc([cx - 52, 450, cx + 52, 538], 195, 345, fill=OUTLINE, width=p.E(8))
            continue

        # 正常 / 睁大 / 向下看
        rx, ry = 52, 44
        if mode == "wide":
            rx, ry = 56, 50
        p.ell(cx, 494, rx, ry, fill=WHITE, outline=OUTLINE, width=p.E(5))

        if mode == "wide":
            p.ell(cx, 498, 30, 34, fill=st.iris)
            p.ell(cx, 500, 15, 18, fill="#1c1812")
            p.ell(cx - 11 * flip, 482, 12, 13, fill=WHITE)
        elif mode == "up":
            # 思考：瞳孔上移，看向斜上
            p.ell(cx + 6 * flip, 480, 30, 34, fill=st.iris)
            p.ell(cx + 6 * flip, 482, 15, 18, fill="#1c1812")
            p.ell(cx - 6 * flip, 468, 12, 13, fill=WHITE)
        else:
            p.ell(cx, 498, 34, 38, fill=st.iris)
            p.ell(cx, 500, 18, 21, fill="#1c1812")
            p.ell(cx - 12 * flip, 482, 13, 14, fill=WHITE)
            p.ell(cx + 14 * flip, 514, 7, 7, fill="#f0e6d8")

        p.arc([cx - rx, 450, cx + rx, 538], 195, 345, fill=OUTLINE, width=p.E(8))


def draw_mouth(p: Painter):
    mode = p.emo["mouth"]
    lip = "#c4705e"

    if mode == "open_smile":
        p.ell(500, 602, 40, 26, fill=lip)
        p.ell(500, 614, 26, 16, fill="#f7eadf")
    elif mode == "o":
        p.ell(500, 604, 20, 24, fill=lip)
    elif mode == "grin":
        p.arc([458, 570, 542, 622], 15, 165, fill=lip, width=p.E(9))
        p.line([(466, 588), (534, 588)], fill="#9c5a4c", width=p.E(5))
    elif mode == "flat":
        p.line([(474, 602), (526, 602)], fill=lip, width=p.E(7))
    elif mode == "small":
        p.arc([474, 582, 526, 620], 20, 160, fill=lip, width=p.E(7))
    else:  # smile
        p.arc([468, 578, 532, 626], 15, 165, fill=lip, width=p.E(7))


def draw_extras(p: Painter):
    ex = p.emo.get("extra") or []
    st = p.st

    if "blush" in ex:
        layer = Image.new("RGBA", p.img.size, (0, 0, 0, 0))
        bd = ImageDraw.Draw(layer)
        for cx in (364, 636):
            bd.ellipse([p.E(cx - 40), p.E(556), p.E(cx + 40), p.E(600)], fill="#f2a68f")
        layer = layer.filter(ImageFilter.GaussianBlur(p.E(16)))
        p.img.alpha_composite(layer)
        p.d = ImageDraw.Draw(p.img)

    if "sparkle" in ex:
        # 三颗四角星
        for cx, cy, r in ((700, 330, 34), (752, 420, 22), (664, 258, 20)):
            p.poly([(cx, cy - r), (cx + r * 0.28, cy - r * 0.28), (cx + r, cy),
                    (cx + r * 0.28, cy + r * 0.28), (cx, cy + r),
                    (cx - r * 0.28, cy + r * 0.28), (cx - r, cy),
                    (cx - r * 0.28, cy - r * 0.28)], fill="#ffd45e")

    if "sweat" in ex:
        # 额头一滴汗
        p.ell(672, 372, 18, 26, fill="#9fd6ff", outline="#6db8ea", width=p.E(3))
        p.arc([646, 330, 698, 400], 200, 340, fill="#9fd6ff", width=p.E(8))
        # 害羞符号：脸颊两侧的斜线
        for side in (-1, 1):
            for i in range(3):
                cx = 500 + side * (150 + i * 16)
                p.line([(cx - 8, 566), (cx + 8, 542)], fill="#e8917c", width=p.E(5))


# ============================================================
# 输出
# ============================================================
def draw_persona(style: Style, emo_key: str, size: int = 1024) -> Image.Image:
    p = Painter(size, style, EMOTIONS[emo_key])
    draw_body(p)
    draw_head(p)

    # 柔和投影
    shadow = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    sd = ImageDraw.Draw(shadow)
    sd.ellipse([p.E(500 - 252), p.E(466 - 270), p.E(500 + 252), p.E(466 + 270)],
               fill=(60, 64, 78, 85))
    sd.polygon(p.sc(BODY), fill=(60, 64, 78, 85))
    shadow = shadow.filter(ImageFilter.GaussianBlur(p.E(24)))

    base = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    base.alpha_composite(shadow)
    base.alpha_composite(p.img)
    return base


def circle_of(img: Image.Image) -> Image.Image:
    s = img.size[0]
    out = img.copy()
    mask = Image.new("L", (s, s), 0)
    ImageDraw.Draw(mask).ellipse([0, 0, s - 1, s - 1], fill=255)
    out.putalpha(mask)
    return out


def main() -> int:
    total = 0
    for st in STYLES:
        sdir = OUT_ROOT / st.key
        sdir.mkdir(parents=True, exist_ok=True)
        main_img = draw_persona(st, "idle")
        main_img.resize((512, 512), Image.LANCZOS).save(sdir / "full-512.png")
        circle_of(main_img).resize((256, 256), Image.LANCZOS).save(sdir / "circle-256.png")
        main_img.resize((96, 96), Image.LANCZOS).save(sdir / "thumb-96.png")
        total += 3

        edir = sdir / "expr"
        edir.mkdir(exist_ok=True)
        for key in EMOTION_ORDER:
            img = draw_persona(st, key)
            img.resize((512, 512), Image.LANCZOS).save(edir / f"{key}.png")
            total += 1
        print(f"[{st.key}] {st.name}: 主图 + 圆形 + 缩略 + {len(EMOTION_ORDER)} 张表情")

    print(f"\n共输出 {total} 张 → {OUT_ROOT}")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
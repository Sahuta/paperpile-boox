#!/usr/bin/env python3
# Paper Finder ランチャーアイコン生成
# デザイン: 濃紺グレー背景 + 白い書類 + アンバーの虫めがね（検索）
import os
from PIL import Image, ImageDraw

BG     = (38, 50, 56, 255)     # #263238 背景
DOC    = (250, 250, 250, 255)  # 書類
FOLD   = (205, 213, 217, 255)  # 折り返し影
LINE   = (120, 144, 156, 255)  # 本文の線
ACCENT = (255, 193, 7, 255)    # #FFC107 虫めがね
GLASS  = (255, 255, 255, 70)   # レンズのガラス

SS = 4  # スーパーサンプリング倍率

def rounded_rect(d, box, r, fill):
    d.rounded_rectangle(box, radius=r, fill=fill)

def draw_content(base, box):
    """content(書類+虫めがね)を box=(x0,y0,x1,y1) の正方領域に描く"""
    x0, y0, x1, y1 = box
    B = x1 - x0
    d = ImageDraw.Draw(base)
    def px(fx, fy): return (x0 + fx * B, y0 + fy * B)

    # --- 書類本体（右上折り返し） ---
    dx0, dy0 = px(0.12, 0.05)
    dx1, dy1 = px(0.70, 0.83)
    rr = 0.055 * B
    rounded_rect(d, [dx0, dy0, dx1, dy1], rr, DOC)
    # 折り返しの三角
    fold = 0.16 * B
    d.polygon([(dx1 - fold, dy0), (dx1, dy0 + fold), (dx1 - fold, dy0 + fold)], fill=FOLD)
    # 折り返しを隠すため本体角を再度白で（上辺を切り直す）
    rounded_rect(d, [dx0, dy0, dx1 - fold, dy1], rr, DOC)
    d.polygon([(dx1 - fold, dy0 + fold), (dx1, dy0 + fold), (dx1 - fold, dy1)], fill=DOC)

    # --- 本文の線 ---
    lh = 0.045 * B
    lx0 = 0.22 * B + x0
    for i, fy in enumerate([0.24, 0.36, 0.48, 0.60]):
        yy = y0 + fy * B
        lx1 = x0 + (0.60 if i < 3 else 0.46) * B
        d.rounded_rectangle([lx0, yy, lx1, yy + lh], radius=lh / 2, fill=LINE)

    # --- 虫めがね（右下、書類に重ねる） ---
    cx, cy = px(0.66, 0.66)
    R = 0.205 * B
    ring = 0.075 * B
    # ガラス
    d.ellipse([cx - R, cy - R, cx + R, cy + R], fill=GLASS)
    # リング
    d.ellipse([cx - R, cy - R, cx + R, cy + R], outline=ACCENT, width=int(ring))
    # 取っ手
    import math
    ang = math.radians(45)
    hx0 = cx + math.cos(ang) * (R + ring * 0.1)
    hy0 = cy + math.sin(ang) * (R + ring * 0.1)
    hx1 = cx + math.cos(ang) * (R + 0.22 * B)
    hy1 = cy + math.sin(ang) * (R + 0.22 * B)
    d.line([hx0, hy0, hx1, hy1], fill=ACCENT, width=int(ring * 1.25))
    d.ellipse([hx1 - ring * 0.62, hy1 - ring * 0.62, hx1 + ring * 0.62, hy1 + ring * 0.62], fill=ACCENT)


def make_full(size, shape):
    """背景付きフル icon。shape='square'(角丸) or 'circle'"""
    S = size * SS
    img = Image.new("RGBA", (S, S), (0, 0, 0, 0))
    d = ImageDraw.Draw(img)
    if shape == "circle":
        d.ellipse([0, 0, S, S], fill=BG)
    else:
        rounded_rect(d, [0, 0, S, S], 0.18 * S, BG)
    pad = 0.14 * S
    draw_content(img, (pad, pad, S - pad, S - pad))
    return img.resize((size, size), Image.LANCZOS)


def make_foreground(size):
    """adaptive icon 前景（透明背景、安全域内に content）"""
    S = size * SS
    img = Image.new("RGBA", (S, S), (0, 0, 0, 0))
    # adaptive の安全域は中央 66/108 ≈ 0.61。content をそこに収める
    m = S * (1 - 0.62) / 2
    draw_content(img, (m, m, S - m, S - m))
    return img.resize((size, size), Image.LANCZOS)


ROOT = "paperpile-boox/app/src/main/res"
DENS = {"mdpi": 1, "hdpi": 1.5, "xhdpi": 2, "xxhdpi": 3, "xxxhdpi": 4}

for name, mult in DENS.items():
    d = os.path.join(ROOT, f"mipmap-{name}")
    os.makedirs(d, exist_ok=True)
    leg = int(48 * mult)
    fg = int(108 * mult)
    make_full(leg, "square").save(os.path.join(d, "ic_launcher.png"))
    make_full(leg, "circle").save(os.path.join(d, "ic_launcher_round.png"))
    make_foreground(fg).save(os.path.join(d, "ic_launcher_foreground.png"))

# プレビュー（Play Store 相当 512）
os.makedirs("icon_preview", exist_ok=True)
make_full(512, "square").save("icon_preview/paper_finder_icon_512.png")
print("done")

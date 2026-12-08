# ClaNotiNow icon: rounded green tile, white bell, coral badge with a check mark. Run: python make_icon.py
import os
from PIL import Image, ImageDraw
S = 1024
here = os.path.dirname(os.path.abspath(__file__))

def tile():
    im = Image.new("RGBA", (S, S), (0, 0, 0, 0))
    g = Image.new("RGBA", (S, S))
    gd = ImageDraw.Draw(g)
    for y in range(S):  # vertical gradient
        t = y / S
        c = (int(0x3C + (0x1E - 0x3C) * t), int(0xB3 + (0x7A - 0xB3) * t), int(0x71 + (0x4A - 0x71) * t), 255)
        gd.line([(0, y), (S, y)], fill=c)
    mask = Image.new("L", (S, S), 0)
    ImageDraw.Draw(mask).rounded_rectangle([40, 40, S - 40, S - 40], radius=220, fill=255)
    im.paste(g, (0, 0), mask)
    return im

def bell(d, cx, cy, s, fill):
    # dome + flared body
    d.ellipse([cx - 0.30 * s, cy - 0.42 * s, cx + 0.30 * s, cy + 0.05 * s], fill=fill)
    d.polygon([(cx - 0.30 * s, cy - 0.185 * s), (cx + 0.30 * s, cy - 0.185 * s), (cx + 0.40 * s, cy + 0.22 * s), (cx - 0.40 * s, cy + 0.22 * s)], fill=fill)
    d.rounded_rectangle([cx - 0.46 * s, cy + 0.17 * s, cx + 0.46 * s, cy + 0.28 * s], radius=0.05 * s, fill=fill)
    d.ellipse([cx - 0.09 * s, cy + 0.27 * s, cx + 0.09 * s, cy + 0.42 * s], fill=fill)   # clapper
    d.ellipse([cx - 0.06 * s, cy - 0.52 * s, cx + 0.06 * s, cy - 0.40 * s], fill=fill)   # top knob

def badge(d, cx, cy, r):
    d.ellipse([cx - r - 18, cy - r - 18, cx + r + 18, cy + r + 18], fill=(0x1E, 0x7A, 0x4A, 255))
    d.ellipse([cx - r, cy - r, cx + r, cy + r], fill=(0xFF, 0x8A, 0x5B, 255))
    w = int(r * 0.24)
    d.line([(cx - r * 0.45, cy + r * 0.02), (cx - r * 0.10, cy + r * 0.38), (cx + r * 0.50, cy - r * 0.35)], fill="white", width=w, joint="curve")

im = tile()
d = ImageDraw.Draw(im)
bell(d, 470, 540, 620, "white")
badge(d, 735, 300, 150)
im.save(os.path.join(here, "icon_1024.png"))
im.resize((512, 512), Image.LANCZOS).save(os.path.join(here, "icon_512.png"))
im.save(os.path.join(here, "..", "pc", "app.ico"), sizes=[(16, 16), (24, 24), (32, 32), (48, 48), (64, 64), (128, 128), (256, 256)])

# Android adaptive foreground (transparent, art inside the 66% safe zone) + legacy icons
fg = Image.new("RGBA", (S, S), (0, 0, 0, 0))
fd = ImageDraw.Draw(fg)
bell(fd, 490, 545, 420, "white")
badge(fd, 668, 372, 100)
res = os.path.join(here, "..", "android", "app", "src", "main", "res")
for name, px in {"mdpi": 108, "hdpi": 162, "xhdpi": 216, "xxhdpi": 324, "xxxhdpi": 432}.items():
    p = os.path.join(res, "mipmap-" + name); os.makedirs(p, exist_ok=True)
    fg.resize((px, px), Image.LANCZOS).save(os.path.join(p, "ic_launcher_foreground.png"))
    lp = int(px / 108 * 48)
    im.resize((lp, lp), Image.LANCZOS).save(os.path.join(p, "ic_launcher.png"))
print("ok")

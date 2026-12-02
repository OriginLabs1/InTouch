#!/usr/bin/env python3
"""Renders site/assets/og.png (1200x630 social card) from the site's own fonts.

Requires: pip install fonttools brotli pillow
Run from the repository root: python3 scripts/make-og.py
"""
import io
import pathlib

from fontTools.ttLib import TTFont
from PIL import Image, ImageDraw, ImageFont

ROOT = pathlib.Path(__file__).resolve().parent.parent
ASSETS = ROOT / "site" / "assets"
W, H = 1200, 630

BG = (7, 7, 11)
PAPER = (244, 243, 250)
MUTED = (167, 164, 186)
FAINT = (138, 135, 158)
VIOLET = (167, 139, 250)
AZURE = (56, 189, 248)
MINT = (52, 211, 153)
LINE = (44, 44, 59)


def load(font_path: pathlib.Path, size: int) -> ImageFont.FreeTypeFont:
    data = io.BytesIO()
    font = TTFont(font_path)
    font.flavor = None
    font.save(data)
    data.seek(0)
    return ImageFont.truetype(data, size)


def radial(img: Image.Image, cx: int, cy: int, rx: int, ry: int, color, alpha: int) -> None:
    glow = Image.new("L", (W, H), 0)
    d = ImageDraw.Draw(glow)
    steps = 64
    for i in range(steps, 0, -1):
        t = i / steps
        d.ellipse(
            [cx - rx * t, cy - ry * t, cx + rx * t, cy + ry * t],
            fill=int(alpha * (1 - t) ** 1.6),
        )
    layer = Image.new("RGB", (W, H), color)
    img.paste(layer, (0, 0), glow)


def main() -> None:
    inter = ASSETS / "fonts" / "inter.woff2"

    img = Image.new("RGB", (W, H), BG)
    radial(img, 1060, -60, 720, 440, (76, 29, 149), 210)
    radial(img, 40, 700, 540, 330, (6, 78, 59), 120)
    radial(img, 1160, 650, 460, 300, (12, 74, 110), 120)

    d = ImageDraw.Draw(img)
    mark = load(inter, 38)
    title = load(inter, 86)
    body = load(inter, 26)
    small = load(inter, 20)
    mono = load(inter, 18)

    # Brand mark: two nodes on one line, like the app's chat glyph.
    d.line([(84, 96), (120, 96)], fill=VIOLET, width=3)
    d.ellipse([84 - 7, 96 - 7, 84 + 7, 96 + 7], fill=VIOLET)
    d.ellipse([120 - 7, 96 - 7, 120 + 7, 96 + 7], fill=MINT)
    d.text((144, 72), "InTouch", font=mark, fill=PAPER)

    # Headline
    d.text((84, 214), "A private line", font=title, fill=PAPER)
    d.text((84, 310), "between ", font=title, fill=PAPER)
    w = d.textlength("between ", font=title)
    d.text((84 + w, 310), "two phones.", font=title, fill=VIOLET)

    d.text(
        (84, 436),
        "Direct, end-to-end encrypted messages on Android.",
        font=body,
        fill=MUTED,
    )
    d.text((84, 474), "No account. No server that can read them.", font=body, fill=MUTED)

    d.line([(84, 548), (1116, 548)], fill=LINE, width=2)
    d.text((84, 572), "Developed by Sir Collins Tech-Agency", font=small, fill=FAINT)
    d.text((84 + d.textlength("Developed by Sir Collins Tech-Agency", font=small) + 14, 572),
           "· Released by OriginLabs", font=small, fill=FAINT)
    d.text((1116 - d.textlength("INTOUCH.CCULTURE.NET", font=mono), 572),
           "INTOUCH.CCULTURE.NET", font=mono, fill=AZURE)

    out = ASSETS / "og.png"
    img.save(out, optimize=True)
    print(f"wrote {out.relative_to(ROOT)} ({out.stat().st_size // 1024} KB)")


if __name__ == "__main__":
    main()

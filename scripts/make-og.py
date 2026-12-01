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

BG = (247, 241, 230)
PAPER = (26, 22, 17)
MUTED = (102, 92, 78)
FAINT = (116, 106, 91)
AMBER = (169, 62, 26)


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
    fraunces = ASSETS / "fonts" / "fraunces.woff2"
    fraunces_italic = ASSETS / "fonts" / "fraunces-italic.woff2"
    inter = ASSETS / "fonts" / "inter.woff2"

    img = Image.new("RGB", (W, H), BG)
    radial(img, 1060, -40, 700, 420, (244, 221, 207), 175)
    radial(img, 40, 690, 520, 320, (223, 233, 226), 150)

    d = ImageDraw.Draw(img)
    mark = load(fraunces, 38)
    title = load(fraunces, 86)
    title_it = load(fraunces_italic, 86)
    body = load(inter, 26)
    small = load(inter, 20)
    mono = load(inter, 18)

    # Brand mark
    d.line([(84, 96), (120, 96)], fill=AMBER, width=3)
    d.ellipse([84 - 7, 96 - 7, 84 + 7, 96 + 7], fill=AMBER)
    d.ellipse([120 - 7, 96 - 7, 120 + 7, 96 + 7], fill=AMBER)
    d.text((144, 74), "InTouch", font=mark, fill=PAPER)

    # Headline
    d.text((84, 214), "A private line", font=title, fill=PAPER)
    d.text((84, 306), "between ", font=title, fill=PAPER)
    w = d.textlength("between ", font=title)
    d.text((84 + w, 306), "two phones.", font=title_it, fill=AMBER)

    d.text(
        (84, 430),
        "Direct, end-to-end encrypted messages on Android.",
        font=body,
        fill=MUTED,
    )
    d.text((84, 468), "No account. No server. No relay.", font=body, fill=MUTED)

    d.line([(84, 548), (1116, 548)], fill=(220, 207, 187), width=2)
    d.text((84, 572), "Developed by Sir Collins Tech-Agency", font=small, fill=FAINT)
    d.text((84 + d.textlength("Developed by Sir Collins Tech-Agency", font=small) + 14, 572),
           "· Released by OriginLabs", font=small, fill=FAINT)
    d.text((1116 - d.textlength("INTOUCH.CCULTURE.NET", font=mono), 572),
           "INTOUCH.CCULTURE.NET", font=mono, fill=AMBER)

    out = ASSETS / "og.png"
    img.save(out, optimize=True)
    print(f"wrote {out.relative_to(ROOT)} ({out.stat().st_size // 1024} KB)")


if __name__ == "__main__":
    main()

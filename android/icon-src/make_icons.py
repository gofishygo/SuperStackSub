"""Draws the launcher icon: a stack of three pages, black on white."""
import os
from PIL import Image, ImageDraw

here = os.path.dirname(os.path.abspath(__file__))
for name, px in (("mdpi", 48), ("hdpi", 72), ("xhdpi", 96), ("xxhdpi", 144), ("xxxhdpi", 192)):
    s = 8
    n = px * s
    im = Image.new("RGB", (n, n), "white")
    d = ImageDraw.Draw(im)
    d.rounded_rectangle((0, 0, n - 1, n - 1), radius=n // 5, fill="black")
    for i, y in enumerate((0.26, 0.44, 0.62)):
        d.rounded_rectangle((n * 0.22, n * y, n * (0.78 - 0.14 * (i == 2)), n * (y + 0.11)), radius=n // 40, fill="white")
    out = os.path.join(here, "..", "res", "mipmap-" + name)
    os.makedirs(out, exist_ok=True)
    im.resize((px, px), Image.LANCZOS).save(os.path.join(out, "ic_launcher.png"))

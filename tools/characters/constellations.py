"""Render editable constellation lines, symbols and procedural light masks."""
from pathlib import Path
import math
import resvg_py  # pip install resvg-py Pillow
from io import BytesIO
from PIL import Image

root = Path(__file__).resolve().parents[2]
out = root / "src/main/resources/assets/giaction/textures/gui/constellation"
out.mkdir(parents=True, exist_ok=True)


def raster(path, size):
    data = resvg_py.svg_to_bytes(svg_path=str(path), width=size, height=size)
    return Image.open(BytesIO(data)).convert("RGBA")


art = root / "art"
for p in (art / "constellation").glob("*.svg"):
    raster(p, 650 if p.stem == "traveler_light" else 256).save(out / (p.stem + ".png"))
for p in (art / "elements").glob("*.svg"):
    raster(p, 384).save(out / (p.stem + ".png"))

# Share one ornamental ring with the constellation badges, including C3/C5.
frame = raster(art / "constellation/frame.svg", 256)
for p in (art / "character_talents").glob("*.svg"):
    badge = frame.copy()
    badge.alpha_composite(raster(p, 184), (36, 36))
    badge.save(out.parent / "talents" / (p.stem + ".png"))


# HUD placeholder atlas uses the same frame. Tint is applied by the HUD.
atlas = Image.new("RGBA", (512, 1024))
for row, name in enumerate(("drop", "leaf", "gem", "wave")):
    for col, symbol in enumerate((name, "burst")):
        badge = frame.copy()
        glyph = art / "character_talents/placeholders" / (symbol + ".svg")
        badge.alpha_composite(raster(glyph, 184), (36, 36))
        atlas.alpha_composite(badge, (256 * col, 256 * row))
atlas.save(out.parent / "skills_neutral.png")


def mask(name, width, height, fn):
    img = Image.new("RGBA", (width, height))
    img.putdata([(255, 255, 255, round(255 * min(1, max(0, fn(2*(x+.5)/width-1, 2*(y+.5)/height-1)))))
                 for y in range(height) for x in range(width)])
    img.save(out / (name + ".png"))


def glow(x, y):
    r = math.hypot(x, y)
    a = math.atan2(y, x)
    rays = .5 + .25*math.cos(11*a+1) + .15*math.cos(47*a) + .1*math.sin(21*a)
    return (1-r)**3 * (.6 + rays) if r < 1 else 0


mask("glow", 256, 256, glow)
mask("beam", 256, 64, lambda x, y: math.exp(-abs(y)*5) * (1-.55*x*x))
mask("flare", 256, 64, lambda x, y: math.exp(-abs(y)*13) * (1-abs(x))**2)

mask("ray", 256, 64, lambda x, y: math.exp(-abs(y)*7) * (1-x*x)**1.4)

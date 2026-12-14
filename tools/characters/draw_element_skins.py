"""Draw the seven original 64×64 Wide skins and render a review sheet with Pillow."""

from dataclasses import dataclass
from math import cos, radians, sin
from pathlib import Path
import os

from PIL import Image, ImageColor, ImageDraw, ImageFont


ROOT = Path(__file__).resolve().parents[2]
SKINS = ROOT / "src/main/resources/assets/giaction/textures/characters"
ART = ROOT / "art/element_skins"
SIDES = ("front", "back", "right", "left")


@dataclass(frozen=True)
class Design:
    id: str
    element: str
    outfit: str
    accent: str
    cloth: tuple[str, str, str]
    trim: str
    hair: tuple[str, str, str]
    skin: tuple[str, str]
    fringe: tuple[int, ...]


# Colors sampled from materials/Elements. Cloth shades are selected around those accents.
DESIGNS = (
    Design("pyro", "火", "炉焰铸甲", "#ef7938", ("#492520", "#9e4030", "#e05931"), "#ffd17a",
           ("#452527", "#84362b", "#c95339"), ("#db9d71", "#ab6d50"), (3, 3, 2, 1, 1, 2, 3, 4)),
    Design("hydro", "水", "潮汐领与贝冠", "#4cc2f1", ("#172d4a", "#234f79", "#3675a4"), "#d5f0ec",
           ("#172943", "#28496e", "#3b6488"), ("#bb825c", "#926142"), (2, 2, 3, 3, 2, 1, 1, 2)),
    Design("anemo", "风", "轻风羽披", "#74c2a8", ("#234840", "#337b66", "#58a587"), "#e5e0bd",
           ("#395850", "#6b9a85", "#a9c9a8"), ("#eac1a0", "#b98669"), (4, 3, 2, 2, 1, 2, 2, 3)),
    Design("electro", "雷", "紫电符纹夹克", "#af8ec1", ("#292139", "#523964", "#83589b"), "#e4c7ff",
           ("#211b2e", "#43305c", "#715490"), ("#ca926d", "#9c634f"), (3, 3, 3, 2, 2, 2, 1, 3)),
    Design("cryo", "冰", "霜晶厚外套", "#9fd6e3", ("#243e54", "#3d6984", "#64a5bb"), "#edf6f3",
           ("#687d8a", "#a0bcca", "#e1edf0"), ("#ead1bd", "#b78f81"), (3, 1, 1, 2, 3, 3, 2, 3)),
    Design("dendro", "草", "翠芽藤织装", "#a5c83b", ("#36432b", "#596e30", "#78953d"), "#f0d992",
           ("#3d3524", "#635336", "#828748"), ("#986a4e", "#764b3d"), (3, 4, 3, 2, 2, 1, 2, 3)),
    Design("geo", "岩", "琥珀石铠", "#fab632", ("#443329", "#785132", "#af7840"), "#fee2a1",
           ("#372d26", "#68513a", "#b48249"), ("#d4a17a", "#a27357"), (3, 2, 1, 1, 2, 2, 3, 3)),
)


@dataclass(frozen=True)
class Part:
    name: str
    size: tuple[int, int, int]
    position: tuple[int, int, int]
    base_uv: tuple[int, int]
    outer_uv: tuple[int, int]

    def faces(self, outer=False):
        w, h, d = self.size
        u, v = self.outer_uv if outer else self.base_uv
        return {
            "top": (u+d, v, w, d), "bottom": (u+d+w, v, w, d),
            "right": (u, v+d, d, h), "front": (u+d, v+d, w, h),
            "left": (u+d+w, v+d, d, h), "back": (u+2*d+w, v+d, w, h),
        }


PARTS = (
    Part("head", (8, 8, 8), (-4, 0, -4), (0, 0), (32, 0)),
    Part("body", (8, 12, 4), (-4, 8, -2), (16, 16), (16, 32)),
    Part("right_arm", (4, 12, 4), (-8, 8, -2), (40, 16), (40, 32)),
    Part("left_arm", (4, 12, 4), (4, 8, -2), (32, 48), (48, 48)),
    Part("right_leg", (4, 12, 4), (-4, 20, -2), (0, 16), (0, 32)),
    Part("left_leg", (4, 12, 4), (0, 20, -2), (16, 48), (0, 48)),
)


def shade(color, percent):
    value = ImageColor.getrgb(color) if isinstance(color, str) else color[:3]
    return tuple(max(0, min(255, round(channel * percent))) for channel in value)


def surface(width, height, color, variation=0.055):
    image = Image.new("RGBA", (width, height))
    for y in range(height):
        for x in range(width):
            grain = ((x * 17 + y * 11 + x * y * 3) % 9 - 4) / 4
            image.putpixel((x, y), (*shade(color, 1 + variation * grain), 255))
    return image


def dot(draw, x, y, color):
    draw.point((x, y), fill=color)


HEAD_ORNAMENTS = {
    "pyro": ("t......t", "at....ta", ".ad..da."),
    "hydro": ("...t....", "..tat...", ".talaa.."),
    "anemo": ("......t.", ".....tt.", "....tat.", "...ta..."),
    "electro": ("...t....", "...ta...", "..tat...", "...a...."),
    "cryo": ("t..tt..t", "taattaat", ".atada.."),
    "dendro": ("..t..a..", ".tat.aa.", "..tata..", "....a..."),
    "geo": (".t....t.", ".tal..at", "..at.ta.", "...ta..."),
}

# Each pattern is painted by hand into a UV face. A dot leaves the underlying pixel visible.
BACK_DETAIL = {
    "pyro": ("d..t...d", "d.ta...d", ".taa.t..", ".taaata.", ".atatat.", "..taat..", "...a...."),
    "hydro": ("...tt...", "..taat..", ".taaaat.", "..tttt..", "tt..tt..", "..tt..tt", "...aa..."),
    "anemo": ("t......t", "tt....tt", ".tt..tt.", "atttttta", ".atatat.", "..ataa..", "...aa..."),
    "electro": ("d....ttd", "d...ttad", "a..tta.a", ".attat..", "..tatt.a", "..ta..a.", ".ta..a.."),
    "cryo": ("....t...", ".t..a..t", "..t.a.t.", "...tat..", ".aaaaaa.", "..t.a.t.", ".t..a..t", "....t..."),
    "dendro": ("..aat...", ".ata.ta.", "aata..a.", ".ata.at.", "..atta..", "...aata.", "...a..a."),
    "geo": ("..tttt..", ".talaa..", "taaadaa.", "taddada.", "taadaaa.", ".aaaaaa.", "..aaaa.."),
}

BRACERS = {
    "pyro": (".t..", "tta.", "ataa", ".aa."),
    "hydro": ("...t", "..ta", ".ta.", "ta.."),
    "anemo": ("..t.", ".tt.", "ta..", "a..."),
    "electro": ("..tt", ".ta.", "..ta", ".ta."),
    "cryo": ("t..t", ".aa.", "atta", ".aa."),
    "dendro": (".aa.", "ata.", ".aa.", "..at"),
    "geo": (".tt.", "taat", "adda", ".aa."),
}


def paint_detail(draw, design, pattern, x, y, flip=False):
    colors = dict(a=design.accent, t=design.trim, d=design.cloth[0], l=design.cloth[2])
    for row, pixels in enumerate(pattern):
        for column, pixel in enumerate(reversed(pixels) if flip else pixels):
            if pixel != ".":
                dot(draw, x + column, y + row, colors[pixel])


def head_face(design, face, outer):
    hair_shadow, hair, hair_light = design.hair
    skin, skin_shadow = design.skin
    image = Image.new("RGBA", (8, 8)) if outer else surface(8, 8, skin)
    draw = ImageDraw.Draw(image)
    if face == "front":
        if outer:
            for x, length in enumerate(design.fringe):
                draw.line((x, 0, x, length - 1), fill=(hair_light if x in (2, 5) else hair))
            if design.id == "pyro":
                draw.line((0, 1, 4, 1), fill=design.accent)
                draw.point((2, 1), fill=design.trim)
            elif design.id == "hydro":
                draw.rectangle((0, 0, 7, 1), fill=design.cloth[2])
                draw.line((0, 2, 5, 2), fill=design.trim)
            elif design.id == "anemo":
                draw.line((0, 1, 3, 0), fill=design.accent)
            elif design.id == "electro":
                draw.line((5, 1, 6, 2), fill=design.trim)
                dot(draw, 7, 2, design.accent)
            elif design.id == "cryo":
                draw.line((0, 0, 5, 0), fill=design.trim)
                draw.line((0, 2, 0, 5), fill=design.trim)
                draw.line((7, 1, 7, 5), fill=design.accent)
            elif design.id == "dendro":
                draw.line((0, 1, 4, 1), fill=design.cloth[2])
                draw.line((5, 1, 6, 0), fill=design.accent)
            else:
                draw.line((1, 1, 6, 1), fill=design.accent)
                draw.line((6, 1, 6, 2), fill=design.trim)
        else:
            for x, length in enumerate(design.fringe):
                draw.line((x, 0, x, length - 1), fill=hair_shadow)
            for x in (1, 5):
                draw.line((x, 4, x + 1, 4), fill=hair_shadow)
                dot(draw, x, 4, design.trim)
            draw.point(((0, 5), (7, 5)), fill=skin_shadow)
            draw.line((3, 6, 4, 6), fill=skin_shadow)
    elif face != "bottom":
        if not outer or face != "top":
            low = 7 if face in ("top", "back") else 5
            draw.rectangle((0, 0, 7, low), fill=hair)
            for x in (1, 3, 6):
                draw.line((x, 1, x, low - (x % 2)), fill=hair_shadow)
            draw.line((2, 1, 2, max(2, low - 1)), fill=hair_light)
            draw.line((5, 0, 5, max(2, low - 2)), fill=hair_light)
            if face in ("right", "left") and outer:
                # Short styles expose an ear; longer styles continue one lock below it.
                draw.rectangle((3, 4, 4, 6), fill=(0, 0, 0, 0))
                if design.id in ("cryo", "anemo", "dendro"):
                    draw.line((5, 3, 5, 7), fill=hair_light)
                if design.id in ("geo", "hydro", "pyro"):
                    draw.line((0, 2, 7, 2), fill=design.trim if design.id == "hydro" else design.accent)
    if outer:
        if face == "front":
            paint_detail(draw, design, HEAD_ORNAMENTS[design.id], 0, 0)
        elif face == "left":
            paint_detail(draw, design, BRACERS[design.id], 1, 1)
    return image


def emblem(draw, kind, cx, y, color):
    patterns = {
        "pyro": ("..#..", ".##..", ".###.", "#####", ".###."),
        "hydro": ("..#..", ".###.", "##.##", ".###.", "..#.."),
        "anemo": ("#...#", ".#.#.", "..#..", ".#.#.", "#...#"),
        "electro": ("...##", "..##.", ".###.", "..#..", ".#..."),
        "cryo": ("#.#.#", ".###.", "#####", ".###.", "#.#.#"),
        "dendro": ("..###", ".#.#.", "###..", ".#...", "#...."),
        "geo": ("#####", "#...#", "#.#.#", "#...#", "#####"),
    }
    for dy, row in enumerate(patterns[kind]):
        for dx, value in enumerate(row):
            if value == "#":
                dot(draw, cx - 2 + dx, y + dy, color)


def outfit_face(design, part, face, width, height, outer):
    dark, cloth, light = design.cloth
    accent, trim = design.accent, design.trim
    body = part == "body"
    arm = part.endswith("arm")
    front = face == "front"
    back = face == "back"
    image = Image.new("RGBA", (width, height)) if outer else surface(width, height, cloth if body or arm else dark)
    draw = ImageDraw.Draw(image)
    if face not in SIDES:
        if not outer:
            draw.line((0, 0, width - 1, 0), fill=light if face == "top" else dark)
        return image

    if body and not outer:
        draw.rectangle((0, 0, 7, 1), fill=dark)
        draw.line((0, 11, 7, 11), fill=dark)
        if width == 8:
            draw.line((0, 3, 0, 10), fill=light)
            draw.line((7, 4, 7, 10), fill=dark)
    if arm:
        if not outer:
            draw.rectangle((0, 9, 3, 11), fill=design.skin[0])
            draw.line((3, 9, 3, 11), fill=design.skin[1])
            draw.line((0, 8, 3, 8), fill=dark)
            draw.line((0, 2, 0, 7), fill=light)
        arm_details(draw, design, part, face, outer)
    elif not body:
        if not outer:
            draw.line((0, 1, 0, 6), fill=cloth)
            draw.rectangle((0, 7, 3, 11), fill=cloth)
            draw.line((0, 11, 3, 11), fill=dark)
        leg_details(draw, design, part, outer)
    elif width == 8:
        torso_details(draw, design, front, back, outer)
    elif outer:
        draw.line((0, 8, 3, 8), fill=dark)
        draw.line((0, 9, 3, 9), fill=light)
    return image


def torso_details(draw, design, front, back, outer):
    dark, cloth, light = design.cloth
    accent, trim = design.accent, design.trim
    kind = design.id
    if not outer:
        if front:
            draw.rectangle((2, 2, 5, 10), fill=dark)
            draw.rectangle((3, 2, 4, 9), fill=cloth)
        return

    if kind == "pyro":
        draw.polygon([(0, 1), (2, 2), (2, 5), (5, 5), (5, 2), (7, 1), (7, 10), (0, 10)], fill=light)
        draw.rectangle((1, 6, 6, 10), fill=dark)
        draw.line((1, 9, 6, 9), fill=accent)
        draw.line((1, 2, 1, 5), fill=trim)
        draw.line((6, 2, 6, 5), fill=trim)
        emblem(draw, kind, 4, 3, accent if front else trim)
    elif kind == "hydro":
        draw.polygon([(0, 0), (7, 0), (7, 2), (4, 5), (3, 5), (0, 2)], fill=trim)
        draw.line((1, 1, 4, 4, 6, 1), fill=accent, width=1)
        draw.line((0, 8, 7, 8), fill=accent)
        draw.line((1, 10, 6, 10), fill=light)
        if front:
            draw.line((4, 5, 4, 7), fill=trim)
        else:
            emblem(draw, kind, 4, 4, light)
    elif kind == "anemo":
        draw.polygon([(0, 0), (7, 0), (7, 3), (5, 4), (3, 3), (1, 6), (0, 6)], fill=trim)
        draw.line((0, 4, 3, 2, 7, 2), fill=accent, width=1)
        draw.polygon([(5, 4), (6, 4), (6, 10), (7, 11), (5, 11), (4, 8)], fill=accent)
        draw.line((0, 9, 4, 9), fill=dark)
        if back:
            emblem(draw, kind, 3, 4, light)
    elif kind == "electro":
        draw.rectangle((0, 1, 2, 8), fill=light)
        draw.rectangle((5, 1, 7, 8), fill=light)
        draw.line((3, 1, 3, 8), fill=trim if front else cloth)
        draw.line((0, 8, 7, 8), fill=accent)
        draw.line((1, 1, 2, 1), fill=accent)
        emblem(draw, kind, 5 if front else 4, 2, trim)
    elif kind == "cryo":
        draw.rectangle((0, 0, 7, 2), fill=trim)
        draw.line((1, 2, 1, 10), fill=light)
        draw.line((6, 2, 6, 10), fill=light)
        draw.line((0, 10, 7, 10), fill=trim)
        if front:
            draw.line((4, 3, 4, 9), fill=accent)
            draw.line((2, 5, 5, 5), fill=light)
            draw.line((2, 7, 5, 7), fill=light)
        else:
            emblem(draw, kind, 4, 4, accent)
    elif kind == "dendro":
        draw.polygon([(0, 0), (4, 0), (4, 2), (2, 6), (0, 7)], fill=light)
        draw.line((0, 7, 5, 2, 7, 2), fill=trim, width=2)
        draw.rectangle((0, 9, 7, 10), fill=dark)
        draw.rectangle((1 if front else 5, 6, 3 if front else 7, 10), fill="#836338")
        draw.line((2, 9, 5, 9), fill=accent)
        emblem(draw, kind, 5, 4, accent)
    else:
        draw.polygon([(0, 1), (7, 1), (7, 6), (5, 8), (2, 8), (0, 6)], fill=light)
        draw.line((1, 2, 6, 2), fill=trim)
        draw.line((1, 7, 6, 7), fill=dark)
        draw.line((0, 9, 7, 9), fill=accent)
        emblem(draw, kind, 4, 2, accent if front else trim)

    if back:
        draw.rectangle((0, 3, 7, 10), fill=dark)
        paint_detail(draw, design, BACK_DETAIL[kind], 0, 3)
    elif kind in ("hydro", "anemo", "cryo", "dendro"):
        paint_detail(draw, design, BRACERS[kind], 2, 4)


def arm_details(draw, design, part, face, outer):
    dark, cloth, light = design.cloth
    accent, trim = design.accent, design.trim
    if not outer:
        return
    if design.id in ("geo", "electro"):
        draw.rectangle((0, 0, 3, 2), fill=light)
        draw.line((0, 1, 3, 1), fill=accent)
        draw.rectangle((0, 6, 3, 8), fill=dark)
        draw.line((0, 6, 3, 6), fill=trim)
    elif design.id == "cryo":
        draw.rectangle((0, 0, 3, 8), fill=light)
        draw.line((1, 1, 1, 6), fill=cloth)
        draw.rectangle((0, 7, 3, 8), fill=trim)
        draw.line((0, 9, 3, 9), fill=accent)
    elif design.id == "dendro" and part == "right_arm":
        draw.rectangle((0, 1, 3, 3), fill=light)
        draw.line((0, 2, 3, 2), fill=accent)
        draw.rectangle((0, 6, 3, 8), fill="#836338")
    else:
        draw.line((0, 2, 3, 2), fill=accent)
        draw.line((0, 7, 3, 7), fill=trim)
        draw.line((0, 8, 3, 8), fill=accent)

    if face == "front" or face == ("right" if part == "right_arm" else "left"):
        plate_top = 3 if design.id in ("geo", "electro", "pyro", "cryo") else 2
        draw.rectangle((0, plate_top, 3, plate_top + 3), fill=dark if design.id == "geo" else cloth)
        paint_detail(draw, design, BRACERS[design.id], 0, plate_top, flip=part == "right_arm")


def leg_details(draw, design, part, outer):
    dark, cloth, light = design.cloth
    accent, trim = design.accent, design.trim
    if not outer:
        return
    x = 0 if part == "right_leg" else 3
    if design.id in ("cryo", "geo"):
        draw.rectangle((0, 6, 3, 10), fill=light)
        draw.line((0, 6, 3, 6), fill=trim)
        draw.line((x, 7, x, 10), fill=accent)
    else:
        draw.line((x, 1, x, 7), fill=light)
        draw.line((0, 8, 3, 8), fill=trim if design.id == "hydro" else accent)
    if design.id == "anemo" and part == "left_leg":
        draw.line((1, 0, 2, 5), fill=accent, width=2)
    if design.id == "dendro" and part == "right_leg":
        draw.rectangle((0, 2, 2, 5), fill="#836338")
        dot(draw, 1, 3, trim)


def draw_skin(design):
    atlas = Image.new("RGBA", (64, 64))
    for part in PARTS:
        for outer in (False, True):
            for face, (u, v, w, h) in part.faces(outer).items():
                tile = (head_face(design, face, outer) if part.name == "head" else
                        outfit_face(design, part.name, face, w, h, outer))
                assert tile.size == (w, h)
                if not outer:
                    assert tile.getchannel("A").getextrema() == (255, 255), (part.name, face)
                assert atlas.crop((u, v, u + w, v + h)).getbbox() is None
                atlas.paste(tile, (u, v))
    return atlas


def face_basis(part, face, outer):
    x, y, z = part.position
    w, h, d = part.size
    pad = (0.5 if part.name == "head" else 0.25) if outer else 0
    x, y, z = x - pad, y - pad, z - pad
    w, h, d = w + 2 * pad, h + 2 * pad, d + 2 * pad
    return {
        "front": ((x, y, z), (w, 0, 0), (0, h, 0), (0, 0, -1)),
        "back": ((x+w, y, z+d), (-w, 0, 0), (0, h, 0), (0, 0, 1)),
        "right": ((x, y, z+d), (0, 0, -d), (0, h, 0), (-1, 0, 0)),
        "left": ((x+w, y, z), (0, 0, d), (0, h, 0), (1, 0, 0)),
        "top": ((x, y, z+d), (w, 0, 0), (0, 0, -d), (0, -1, 0)),
        "bottom": ((x, y+h, z+d), (w, 0, 0), (0, 0, -d), (0, 1, 0)),
    }[face]


def render_player(canvas, skin, center, scale, yaw):
    angle = radians(yaw)
    elevation = radians(12)
    sine, cosine = sin(angle), cos(angle)
    view = (sine * cos(elevation), -sin(elevation), -cosine * cos(elevation))

    def project(x, y, z):
        return (center[0] + (x * cosine + z * sine) * scale,
                center[1] + (y * cos(elevation) + (x * sine - z * cosine) * sin(elevation)) * scale)

    def depth(position):
        return sum(a * b for a, b in zip(position, view))

    tiles = []
    light = {"top": 1.08, "front": 1, "back": 0.97, "left": 0.81, "right": 0.81, "bottom": 0.69}
    for part in PARTS:
        for outer in (False, True):
            for face, (u, v, w, h) in part.faces(outer).items():
                origin, horizontal, vertical, normal = face_basis(part, face, outer)
                if depth(normal) <= 0:
                    continue
                points = [
                    [tuple(o + a * column / w + b * row / h for o, a, b in zip(origin, horizontal, vertical))
                     for column in range(w + 1)]
                    for row in range(h + 1)
                ]
                for row in range(h):
                    for column in range(w):
                        rgba = skin.getpixel((u + column, v + row))
                        if rgba[3] == 0:
                            continue
                        corners = (points[row][column], points[row][column + 1],
                                   points[row + 1][column + 1], points[row + 1][column])
                        tiles.append((sum(map(depth, corners)) / 4, tuple(project(*p) for p in corners),
                                      shade(rgba, light[face])))
    draw = ImageDraw.Draw(canvas)
    for _, polygon, color in sorted(tiles, key=lambda tile: tile[0]):
        draw.polygon(polygon, fill=color)


def font(size, bold=False):
    fonts = Path(os.environ.get("WINDIR", "C:/Windows")) / "Fonts"
    candidates = (fonts / ("msyhbd.ttc" if bold else "msyh.ttc"),
                  Path("/usr/share/fonts/opentype/noto/NotoSansCJK-Regular.ttc"),
                  Path("/System/Library/Fonts/PingFang.ttc"))
    for path in candidates:
        if path.is_file():
            return ImageFont.truetype(str(path), size)
    raise FileNotFoundError("Install a CJK font to render the Chinese captions.")


def render_sheet(skins):
    # Supersampling keeps the angled edges smooth while the UV texels remain discrete.
    factor = 2
    width, height = 1520, 1024
    sheet = Image.new("RGB", (width * factor, height * factor), "#10161d")
    draw = ImageDraw.Draw(sheet)

    def px(*coordinates):
        return tuple(value * factor for value in coordinates)

    def caption(x, y, value, size, color, bold=False):
        draw.text(px(x, y), value, font=font(size * factor, bold), fill=color, anchor="lt")

    caption(56, 36, "GI ACTION", 15, "#a5b7c3", True)
    caption(55, 66, "七元素皮肤", 44, "#f2eee5", True)
    caption(58, 124, "Minecraft Java  ·  64 × 64  ·  Wide", 16, "#9fafb9")
    for design, x in zip(DESIGNS, range(1267, 1470, 30)):
        draw.rectangle(px(x, 123, x + 17, 129), fill=design.accent)

    for index, design in enumerate(DESIGNS):
        row, column = (0, index) if index < 4 else (1, index - 4)
        x, y = 56 + 356 * column + 178 * row, 173 + 416 * row
        draw.rectangle(px(x, y, x + 340, y + 390), fill="#1a242d", outline="#33424e", width=factor)
        draw.rectangle(px(x + 1, y + 1, x + 338, y + 4), fill=design.accent)
        caption(x + 18, y + 20, design.element, 32, design.accent, True)
        caption(x + 63, y + 25, design.id.upper(), 14, "#d8e1e6", True)
        caption(x + 64, y + 46, design.outfit, 15, "#b8c3ca")

        draw.ellipse(px(x + 34, y + 316, x + 196, y + 343), fill="#141d25")
        draw.ellipse(px(x + 228, y + 326, x + 309, y + 340), fill="#141d25")
        render_player(sheet, skins[design.id], px(x + 119, y + 82), 7.9 * factor, 25)
        render_player(sheet, skins[design.id], px(x + 270, y + 169), 5.1 * factor, 205)
        caption(x + 93, y + 359, "正面", 14, "#a5b7c3")
        caption(x + 255, y + 359, "背面", 14, "#a5b7c3")
    return sheet.resize((width, height), Image.Resampling.LANCZOS)


def main():
    SKINS.mkdir(parents=True, exist_ok=True)
    ART.mkdir(parents=True, exist_ok=True)
    skins = {design.id: draw_skin(design) for design in DESIGNS}
    for key, skin in skins.items():
        (SKINS / key).mkdir(exist_ok=True)
        skin.save(SKINS / key / "skin.png")
    render_sheet(skins).save(ART / "preview.png")
    print(f"Rendered {len(skins)} Wide skins and their front/back review sheet.")


if __name__ == "__main__":
    main()

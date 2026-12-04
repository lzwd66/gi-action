"""Render the editable Returning Table SVGs with ImageMagick and Pillow."""

from io import BytesIO
from pathlib import Path
import subprocess

from PIL import Image, ImageDraw, ImageFont


ROOT = Path(__file__).resolve().parents[1]
ART = ROOT / "art" / "returning_table"
TEXTURES = ROOT / "src/main/resources/assets/giaction/textures"
FACES = ("top", "south", "east", "north", "west", "bottom")
LABELS = ("Top", "Front (south)", "Right (east)", "Back (north)", "Left (west)", "Bottom")


def render(name, size, density=96):
    result = subprocess.run(
        ["magick", "-background", "none", "-density", str(density), str(ART / name), "PNG32:-"],
        check=True,
        capture_output=True,
    )
    with Image.open(BytesIO(result.stdout)) as image:
        if image.size != size:
            raise ValueError(f"{name}: expected {size}, got {image.size}")
        return image.convert("RGBA")


def projected_face(image, size, origin, along_x, along_y, light):
    ux, uy = along_x
    vx, vy = along_y
    ox, oy = origin
    determinant = ux * vy - uy * vx
    inverse = tuple(value * 16 / determinant for value in (
        vy, -vx, -ox * vy + oy * vx,
        -uy, ux, ox * uy - oy * ux,
    ))
    red, green, blue, alpha = image.split()
    palette = [round(value * light) for value in range(256)]
    shaded = Image.merge("RGBA", (red.point(palette), green.point(palette), blue.point(palette), alpha))
    return shaded.transform(size, Image.Transform.AFFINE, inverse, Image.Resampling.NEAREST)


def block_preview(faces):
    sheet = Image.new("RGBA", (736, 340), "#24292b")
    draw = ImageDraw.Draw(sheet)
    title = ImageFont.load_default(size=23)
    label = ImageFont.load_default(size=15)
    draw.text((26, 19), "Returning Table", font=title, fill="#f0e6ce")
    draw.text((329, 27), "Six faces / 16 x 16", font=label, fill="#c0c8c5")
    draw.polygon([(47, 264), (171, 299), (293, 264), (170, 231)], fill="#1c2022")
    for name, origin, horizontal, vertical, light in (
        ("south", (54, 104), (116, 54), (0, 108), 0.92),
        ("east", (170, 158), (116, -54), (0, 108), 0.75),
        ("top", (170, 50), (116, 54), (-116, 54), 1),
    ):
        sheet.alpha_composite(projected_face(faces[name], sheet.size, origin, horizontal, vertical, light))
    for index, (name, caption) in enumerate(zip(FACES, LABELS)):
        x = 329 + (index % 3) * 127
        y = 62 + (index // 3) * 132
        draw.rectangle((x, y, x + 91, y + 91), fill="#15191b", outline="#596361")
        sheet.alpha_composite(faces[name].resize((88, 88), Image.Resampling.NEAREST), (x + 2, y + 2))
        draw.text((x + 46, y + 106), caption, font=label, fill="#d5dcd8", anchor="mm")
    return sheet


def main():
    face_strip = render("block_faces.svg", (96, 16))
    faces = {name: face_strip.crop((index * 16, 0, (index + 1) * 16, 16))
             for index, name in enumerate(FACES)}
    for name, face in faces.items():
        if face.getchannel("A").getextrema() != (255, 255):
            raise ValueError(f"The {name} face must be fully opaque.")
    gui = render("gui.svg", (256, 256))
    gui_preview = gui.crop((0, 0, 248, 246)).resize((744, 738), Image.Resampling.NEAREST)
    gui_preview.alpha_composite(render("gui_preview.svg", (744, 738), density=288))
    for name, face in faces.items():
        destination = TEXTURES / "block" / "returning_table" / f"{name}.png"
        destination.parent.mkdir(parents=True, exist_ok=True)
        face.save(destination)
    gui_destination = TEXTURES / "gui" / "returning_table.png"
    gui_destination.parent.mkdir(parents=True, exist_ok=True)
    gui.save(gui_destination)
    previews = ART / "preview"
    previews.mkdir(exist_ok=True)
    block_preview(faces).save(previews / "block.png")
    gui_preview.save(previews / "gui.png")


if __name__ == "__main__":
    main()

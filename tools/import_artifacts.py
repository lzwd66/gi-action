"""Generate artifact item assets and metadata from materials/artifacts/sets."""

import argparse
from io import BytesIO
from pathlib import Path
import re

from PIL import Image, ImageDraw

from import_weapons import PROJECT, json_bytes, import_icon, require


SOURCE = PROJECT.parent / "materials/artifacts/sets"
OUTPUT = PROJECT / "src/generated/artifacts"
ASSETS = Path("assets/giaction")
LANGUAGE = Path("assets/giaction_artifacts/lang")
SLOTS = ("flower", "plume", "sands", "goblet", "circlet")
CJK = re.compile(r"[\u3400-\u9fff]")
FRAME_COLORS = {2: "#55ff55", 3: "#5555ff", 4: "#ff55ff", 5: "#ffaa00"}


def names(line):
    result = tuple(part.strip() for part in line.split("|"))
    require(len(result) == 2 and all(result), f"Expected a bilingual title: {line}")
    return result


def frame_texture(color):
    image = Image.new("RGBA", (32, 32))
    ImageDraw.Draw(image).rectangle((0, 0, 31, 31), outline=color, width=2)
    buffer = BytesIO()
    image.save(buffer, format="PNG")
    return buffer.getvalue()


def item_model(layers):
    return {"parent": "minecraft:item/generated",
            "textures": {f"layer{index}": texture for index, texture in enumerate(layers)}}


def write_models(output, item, minimum, maximum):
    icon = f"giaction:item/artifacts/{item}"
    base = item_model([icon])
    overrides = []
    # Minecraft picks the last matching override. Each rarity's lock variant follows its plain variant.
    for rarity in range(minimum, maximum + 1):
        layers = [icon]
        if rarity > 1:
            layers.append(f"giaction:item/artifact_frames/{rarity}")
        for locked in (False, True):
            if rarity == 1 and not locked:
                continue
            variant = f"artifacts/{item}_{rarity}{'_locked' if locked else ''}"
            predicate = {"giaction:artifact_rarity": rarity}
            extra = []
            if locked:
                predicate["giaction:locked"] = 1
                extra.append("giaction:item/artifact_lock")
            overrides.append({"predicate": predicate, "model": f"giaction:item/{variant}"})
            output[ASSETS / f"models/item/{variant}.json"] = json_bytes(item_model(layers + extra))
    if overrides:
        base["overrides"] = overrides
    output[ASSETS / f"models/item/artifact/{item}.json"] = json_bytes(base)


def parse_set(path, output, locales):
    lines = [line.rstrip().removesuffix(chr(92)).strip()
             for line in path.read_text(encoding="utf-8-sig").splitlines()]
    chinese, english = names(lines[0])
    stars = re.fullmatch(r"Star (⭐{1,5}) \| (⭐{1,5})", lines[1])
    require(stars is not None, "Invalid rarity range")
    minimum, maximum = map(len, stars.groups())
    require(minimum <= maximum, "Descending rarity range")
    source_id = int(lines[2].removeprefix("ID:").strip())
    set_id = re.sub(r"([a-z0-9])([A-Z])", r"\1_\2", path.stem).lower()
    prefix = f"artifact.giaction.{set_id}"
    locales["zh_cn"][prefix] = chinese
    locales["en_us"][prefix] = english

    headings = [i for i, line in enumerate(lines) if line.startswith("### ")]
    bonuses = []
    for start, end in zip(headings, headings[1:]):
        count = re.search(r"\b([124])-Piece Set$", lines[start])
        require(count is not None, f"Unknown set bonus: {lines[start]}")
        block = lines[start + 1:end]
        zh, en = block.index("zh"), block.index("en")
        require(zh < en, "Expected the Chinese bonus before English")
        key = f"{prefix}.bonus.{count[1]}"
        locales["zh_cn"][key] = "\n".join(block[zh + 1:en]).strip()
        locales["en_us"][key] = "\n".join(block[en + 1:]).strip()
        bonuses.append(int(count[1]))
    require(sorted(bonuses) in ([1], [2, 4]), "Expected a 1-piece or 2-/4-piece set")
    require(lines[headings[-1]].endswith("| Story"), "Missing Story heading")

    pieces = [i for i in range(headings[-1] + 1, len(lines)) if lines[i].startswith("#### ")]
    indices = (5,) if bonuses == [1] else range(1, 6)
    require(len(pieces) == len(indices), "Unexpected number of pieces")
    require({p.stem for p in path.parent.glob("*.webp")} == {str(i) for i in indices},
            "The numbered icons do not match the pieces")
    items = []
    for index, start, end in zip(indices, pieces, pieces[1:] + [len(lines)]):
        slot = SLOTS[index - 1]
        item = f"{set_id}_{slot}"
        zh, en = names(lines[start].removeprefix("#### "))
        story = lines[start + 1:end]
        split = next((i for i, line in enumerate(story) if re.search(r"[A-Za-z]{2}", line)
                      and not CJK.search(line)), 0)
        require(split > 0 and not any(map(CJK.search, story[split:])), f"Cannot split the {slot} story")
        name_key = f"item.giaction.artifact.{item}"
        for code, title, body in (("zh_cn", zh, story[:split]), ("en_us", en, story[split:])):
            locales[code][name_key] = title
            locales[code][name_key + ".description"] = "\n".join(body).strip()
        output[ASSETS / f"textures/item/artifacts/{item}.png"] = import_icon(path.with_name(f"{index}.webp"))
        write_models(output, item, minimum, maximum)
        items.append({"name": item, "slot": slot})
    return {"id": source_id, "name": set_id, "minRarity": minimum, "maxRarity": maximum,
            "bonuses": bonuses, "pieces": items}


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--source", type=Path, default=SOURCE)
    parser.add_argument("--check", action="store_true")
    args = parser.parse_args()
    output = {}
    for rarity, color in FRAME_COLORS.items():
        output[ASSETS / f"textures/item/artifact_frames/{rarity}.png"] = frame_texture(color)
    locales = {"zh_cn": {}, "en_us": {}}
    sets = []
    try:
        paths = sorted(args.source.glob("*/*.md"))
        require(paths, f"No set files in {args.source}")
        for path in paths:
            try:
                sets.append(parse_set(path, output, locales))
            except (ValueError, IndexError) as error:
                raise ValueError(f"{path}: {error}") from error
        for field in ("id", "name"):
            require(len({item[field] for item in sets}) == len(sets), f"Duplicate set {field}")
        for code, entries in locales.items():
            output[LANGUAGE / f"{code}.json"] = json_bytes(entries)
        output[Path("data/giaction/artifacts/catalog.json")] = json_bytes(sorted(sets, key=lambda item: item["id"]))
        existing = {path.relative_to(OUTPUT) for path in OUTPUT.rglob("*") if path.is_file()}
        if args.check:
            require(existing == output.keys() and all((OUTPUT / path).read_bytes() == data
                    for path, data in output.items()), "Generated artifact resources differ")
        else:
            for path, data in output.items():
                target = OUTPUT / path
                require(target.resolve().is_relative_to(OUTPUT.resolve()), f"Path escapes output: {path}")
                if not target.exists() or target.read_bytes() != data:
                    target.parent.mkdir(parents=True, exist_ok=True)
                    temporary = target.with_suffix(target.suffix + ".tmp")
                    temporary.write_bytes(data)
                    temporary.replace(target)
            for path in existing - output.keys():
                target = OUTPUT / path
                require(target.resolve().is_relative_to(OUTPUT.resolve()), f"Path escapes output: {path}")
                target.unlink()
        print(f"{'Verified' if args.check else 'Imported'} {len(sets)} artifact sets and "
              f"{sum(len(item['pieces']) for item in sets)} pieces.")
    except (OSError, ValueError) as error:
        parser.exit(1, f"{error}\n")


if __name__ == "__main__":
    main()

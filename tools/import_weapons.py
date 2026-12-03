"""Import the supplied weapon Markdown and WebP files into the mod's resource tree."""

import argparse
from collections import Counter
from dataclasses import dataclass
import io
import json
from pathlib import Path
import re
import sys

from PIL import Image


PROJECT = Path(__file__).resolve().parents[1]
DEFAULT_SOURCE = PROJECT.parent / "materials" / "weapons"
OUTPUT = PROJECT / "src" / "generated" / "weapons"
ASSETS = Path("assets") / "giaction"
LANG = Path("assets") / "giaction_weapons" / "lang"
CATEGORIES = {
    "bow": "弓",
    "catalyst": "法器",
    "claymore": "双手剑",
    "polearm": "长柄武器",
    "sword": "单手剑",
}
NO_ART = {"ebony-bow", "amber-bead", "quartz", "the-flagstaff"}
DRAFTS = {
    "kunwus-wyrmbane", "mirror-breaker", "primordial-jade-vista", "lost-ballade",
    "primordial-jade-greatsword", "the-other-side", "deicide", "one-side",
    "primordial-jade-cutter-11506",
}
STATS = {
    "ATK": ("atk", "ATK%", "攻击力"),
    "HP": ("hp", "HP%", "生命值"),
    "DEF": ("def", "DEF%", "防御力"),
    "CRIT Rate": ("crit_rate", "Crit Rate", "暴击率"),
    "CRIT DMG": ("crit_dmg", "Crit DMG", "暴击伤害"),
    "Energy Recharge": ("energy_recharge", "Energy Recharge", "元素充能效率"),
    "Elemental Mastery": ("elemental_mastery", "Elemental Mastery", "元素精通"),
    "Physical DMG Bonus": ("physical_dmg", "Physical DMG Bonus", "物理伤害加成"),
}
BANDS = ("1-20", "20-40", "40-50", "50-60", "60-70", "70-80", "80-90")
ATTACK_ROW = re.compile(r"\|\s*(\d+-\d+)\s*\|\s*(--|\d+-\d+)\s*\|")
SECONDARY_RANGE = re.compile(r"(\d+(?:\.\d+)?)\s*-\s*(\d+(?:\.\d+)?)")


@dataclass
class Weapon:
    path: Path
    definition: dict
    english: dict
    chinese: dict


def require(condition, message):
    if not condition:
        raise ValueError(message)


def bilingual_sections(lines):
    sections = {}
    heading = None
    language = None
    for line in lines:
        if line in ("Effects", "Skill", "Description"):
            heading = "description" if line == "Description" else "skill"
            require(heading not in sections, f"Duplicate {heading} section")
            sections[heading] = {}
            language = None
        elif line in ("en", "zh"):
            require(heading is not None and line not in sections[heading], f"Unexpected {line} marker")
            language = line
            sections[heading][language] = []
        elif heading is not None and language is not None:
            sections[heading][language].append(line)
        elif line:
            raise ValueError(f"Expected a section heading or language marker before {line!r}")

    result = {}
    for heading, languages in sections.items():
        require(languages.keys() == {"zh", "en"}, f"{heading} requires zh and en markers")
        result[heading] = {code: "\n".join(text).strip() for code, text in languages.items()}
    return result


def read_weapon(path):
    name = path.stem
    category = path.parent.name
    hidden = name in NO_ART or name in DRAFTS
    require(re.fullmatch(r"[a-z0-9]+(?:-[a-z0-9]+)*", name), "Invalid item ID")
    lines = [line.rstrip().removesuffix(chr(92)).strip()
             for line in path.read_text(encoding="utf-8-sig").splitlines()]
    names = [part.strip() for part in lines[0].split("|")]
    require(len(names) == 2 and all(names), "Expected Chinese and English names")
    stars = re.fullmatch(r"Star ([⭐]{1,5})", lines[1])
    require(stars is not None, "Invalid rarity")
    rarity = len(stars[1])
    require(lines[2] == "类型：" + CATEGORIES[category], "Weapon type does not match its folder")
    source_id = next((re.fullmatch(r"ID:\s*(\d+)", line) for line in lines if line.startswith("ID:")), None)
    require(source_id is not None, "Missing numeric source ID")

    rows = [(i, match) for i, line in enumerate(lines) if (match := ATTACK_ROW.fullmatch(line))]
    require(tuple(match[1] for _, match in rows) == BANDS, "Invalid Base ATK level bands")
    attack = []
    max_level = 70 if rarity <= 2 else 90
    for (_, match), band in zip(rows, BANDS):
        end = int(band.split("-")[1])
        if end > max_level:
            require(match[2] == "--", f"Unexpected Base ATK row beyond level {max_level}")
            continue
        if match[2] == "--":
            require(hidden, f"Missing Base ATK at {band}")
            attack.append([0, 0])
        else:
            lower, upper = map(int, match[2].split("-"))
            require(lower <= upper, f"Descending Base ATK at {band}")
            attack.append([lower, upper])

    section_start = next((i for i, line in enumerate(lines) if line in ("Effects", "Skill", "Description")), len(lines))
    stats = [line for line in lines[rows[-1][0] + 1:section_start] if line]
    row = {
        "name": name,
        "source_id": int(source_id[1]),
        "type": category,
        "rarity": rarity,
        "hidden": hidden,
        "attack": attack,
    }
    if stats:
        require(len(stats) == 2 and stats[0] in STATS, f"Unrecognized secondary stat {stats}")
        values = SECONDARY_RANGE.fullmatch(stats[1])
        require(values is not None, f"Invalid secondary stat range {stats[1]}")
        minimum, maximum = map(float, values.groups())
        require(minimum <= maximum, "Descending secondary stat range")
        row["secondary"] = {"stat": STATS[stats[0]][0], "start": minimum, "end": maximum}
    else:
        require(rarity <= 2 or hidden, "Missing secondary stat")

    sections = bilingual_sections(lines[section_start:])
    require("description" in sections or hidden or name == "blazing-lionfang", "Missing Description")
    require(rarity <= 2 or hidden or "skill" in sections, "Missing Effects")
    prefix = f"item.giaction.{name}"
    chinese = {prefix: names[0]}
    english = {prefix: names[1]}
    for key, translations in sections.items():
        for language, localized in (("zh", chinese), ("en", english)):
            if translations[language]:
                localized[f"{prefix}.{key}"] = translations[language]
    require(path.with_suffix(".webp").is_file() or hidden, "Missing normal icon")
    require(path.with_name(f"{name}-acs.webp").is_file() or hidden, "Missing ascended icon")
    return Weapon(path, row, english, chinese)


def json_bytes(data):
    return (json.dumps(data, ensure_ascii=False, indent=2) + "\n").encode("utf-8")


def import_icon(path):
    with Image.open(path) as image:
        require(image.format == "WEBP" and not getattr(image, "is_animated", False),
                f"{path.name} must be a single WebP image")
        result = io.BytesIO()
        image.convert("RGBA").save(result, format="PNG", optimize=True)
        return result.getvalue()


def item_model(texture):
    return {"parent": "minecraft:item/generated", "textures": {"layer0": f"giaction:item/weapons/{texture}"}}


def resources(source):
    require((source / "weapons.md").is_file(), f"Missing weapons.md in {source}")
    weapons = []
    for category in CATEGORIES:
        paths = sorted((source / category).glob("*.md"))
        require(paths, f"No weapon files in {source / category}")
        for path in paths:
            try:
                weapons.append(read_weapon(path))
            except (ValueError, IndexError) as error:
                raise ValueError(f"{path.relative_to(source)}: {error}") from error

    for field in ("name", "source_id"):
        repeated = [key for key, count in Counter(item.definition[field] for item in weapons).items() if count > 1]
        require(not repeated, f"Duplicate {field}: {repeated}")

    output = {}
    english = {
        "itemGroup.giaction.weapons": "GI Action Weapons",
        "tooltip.giaction.weapon.level": "Lv. %s/%s",
        "tooltip.giaction.weapon.attack": "Base ATK  %s",
        "tooltip.giaction.weapon.secondary": "%s  %s",
        "tooltip.giaction.weapon.skill": "Skill",
        "tooltip.giaction.weapon.shift": "Hold Shift to read the weapon story",
        "tooltip.giaction.weapon.story_page": "%s/%s   Z: Next page",
    }
    chinese = {
        "itemGroup.giaction.weapons": "GI Action 武器",
        "tooltip.giaction.weapon.level": "Lv. %s/%s",
        "tooltip.giaction.weapon.attack": "基础攻击力  %s",
        "tooltip.giaction.weapon.secondary": "%s  %s",
        "tooltip.giaction.weapon.skill": "技能",
        "tooltip.giaction.weapon.shift": "按住 Shift 查看武器故事",
        "tooltip.giaction.weapon.story_page": "%s/%s   Z：下一页",
    }
    for key, en, zh in STATS.values():
        english[f"tooltip.giaction.weapon.stat.{key}"] = en
        chinese[f"tooltip.giaction.weapon.stat.{key}"] = zh

    for weapon in weapons:
        name = weapon.definition["name"]
        english.update(weapon.english)
        chinese.update(weapon.chinese)
        normal = weapon.path.with_suffix(".webp")
        ascended = weapon.path.with_name(f"{name}-acs.webp")
        if ascended.is_file():
            texture = f"{name}-acs"
            output[ASSETS / f"textures/item/weapons/{texture}.png"] = import_icon(ascended)
            output[ASSETS / f"models/item/weapons/{texture}.json"] = json_bytes(item_model(texture))
        if normal.is_file():
            output[ASSETS / f"textures/item/weapons/{name}.png"] = import_icon(normal)
        if normal.is_file() or ascended.is_file():
            model = item_model(name) if normal.is_file() else {"parent": "minecraft:builtin/missing"}
            if ascended.is_file():
                model["overrides"] = [
                    {"predicate": {"giaction:ascension": 2}, "model": f"giaction:item/weapons/{name}-acs"}
                ]
            output[ASSETS / f"models/item/{name}.json"] = json_bytes(model)

    output[LANG / "en_us.json"] = json_bytes(english)
    output[LANG / "zh_cn.json"] = json_bytes(chinese)
    output[Path("data/giaction/weapons/catalog.json")] = json_bytes([item.definition for item in weapons])
    return output, weapons


def write_resources(output, check):
    existing = {path.relative_to(OUTPUT) for path in OUTPUT.rglob("*") if path.is_file()}
    stale = existing - output.keys()
    changed = {path for path, content in output.items()
               if path not in existing or (OUTPUT / path).read_bytes() != content}
    if check:
        require(not changed and not stale, f"Generated weapons differ: {len(changed)} changed, {len(stale)} stale")
        return
    for path in sorted(changed):
        target = OUTPUT / path
        require(target.resolve().is_relative_to(OUTPUT.resolve()), f"Generated path escapes output: {path}")
        target.parent.mkdir(parents=True, exist_ok=True)
        temporary = target.with_suffix(target.suffix + ".tmp")
        temporary.write_bytes(output[path])
        temporary.replace(target)
    for path in sorted(stale):
        target = OUTPUT / path
        require(target.resolve().is_relative_to(OUTPUT.resolve()), f"Stale path escapes output: {path}")
        target.unlink()


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--source", type=Path, default=DEFAULT_SOURCE, help="directory containing weapons.md")
    parser.add_argument("--check", action="store_true", help="verify generated resources without changing files")
    args = parser.parse_args()
    try:
        output, weapons = resources(args.source.resolve())
        write_resources(output, args.check)
    except (OSError, ValueError) as error:
        print(error, file=sys.stderr)
        return 1
    verb = "Verified" if args.check else "Imported"
    hidden = sum(weapon.definition["hidden"] for weapon in weapons)
    print(f"{verb} {len(weapons)} weapons ({hidden} command-only), {len(output)} resource files.")
    return 0


if __name__ == "__main__":
    sys.exit(main())

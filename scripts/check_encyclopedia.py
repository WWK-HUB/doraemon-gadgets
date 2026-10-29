"""Validate encyclopedia JSON, localization, navigation and live recipe references."""
import json
import re
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
RESOURCES = ROOT / "src/main/resources"
ASSETS = RESOURCES / "assets/doraemon_gadgets"
DATA = RESOURCES / "data/doraemon_gadgets"
BOOK = "future_technology_encyclopedia"


def read(path):
    return json.loads(path.read_text(encoding="utf-8"))


def check():
    book = read(DATA / "patchouli_books" / BOOK / "book.json")
    assert book["i18n"] and book["use_resource_pack"]
    assert book["dont_generate_book"] and book["custom_book_item"] == "doraemon_gadgets:" + BOOK
    folder = ASSETS / "patchouli_books" / BOOK / "en_us"
    categories = {"doraemon_gadgets:" + p.relative_to(folder / "categories").with_suffix("").as_posix(): read(p)
                  for p in (folder / "categories").rglob("*.json")}
    entries = {"doraemon_gadgets:" + p.relative_to(folder / "entries").with_suffix("").as_posix(): read(p)
               for p in (folder / "entries").rglob("*.json")}
    shaped = {p.stem: read(p) for p in (DATA / "recipes").glob("*.json")
              if read(p)["type"] == "minecraft:crafting_shaped"}
    required = {r["result"]["item"].split(":")[1] for r in shaped.values()} - {BOOK}
    assert required, "No gadget recipes found"
    assert {"doraemon_gadgets:" + name for name in required} <= entries.keys()
    assert "doraemon_gadgets:guide" in entries
    assert {"doraemon_gadgets:" + name for name in ("basics", "mobility", "storage", "environment", "creatures", "support", "outfit")} <= categories.keys()
    languages = {loc: read(ASSETS / "lang" / f"{loc}.json") for loc in ("zh_cn", "en_us")}

    def text(key):
        for loc, lang in languages.items():
            assert isinstance(lang.get(key), str) and lang[key].strip(), (loc, key)
            for target in re.findall(r"\$\(l:([^\)]+)\)", lang[key]):
                if target.startswith("https://"):
                    continue
                name, _, anchor = target.partition("#")
                name = name if ":" in name else "doraemon_gadgets:" + name
                assert name in entries or name in categories, (key, target)
                if anchor:
                    assert name in entries and anchor in {p.get("anchor") for p in entries[name]["pages"]}, (key, target)

    for field in ("name", "landing_text", "subtitle"):
        text(book[field])
    for name, category in categories.items():
        text(category["name"])
        text(category["description"])
        assert any(entry["category"] == name for entry in entries.values()), name
    pages = 0
    for eid, entry in entries.items():
        assert entry["category"] in categories, eid
        text(entry["name"])
        item = entry["icon"]
        assert item.startswith("doraemon_gadgets:"), eid
        assert (ASSETS / "models/item" / (item.split(":")[1] + ".json")).is_file(), item
        assert entry["pages"] and entry["pages"][0]["type"] in {"patchouli:text", "patchouli:spotlight"}, eid
        if eid.removeprefix("doraemon_gadgets:") in required:
            assert entry["pages"][0]["anchor"] == "overview", eid
            assert entry["pages"][1]["anchor"] == "contents", eid
            assert "advancement" not in entry and not entry.get("secret", False), eid
        anchors = [p["anchor"] for p in entry["pages"] if "anchor" in p]
        assert len(anchors) == len(set(anchors)), eid
        references = []
        for page in entry["pages"]:
            pages += 1
            assert page["type"] in {"patchouli:text", "patchouli:spotlight", "patchouli:crafting", "patchouli:relations", "patchouli:image"}, eid
            for field in ("text", "title"):
                if field in page:
                    text(page[field])
            if page["type"] == "patchouli:spotlight":
                assert page["item"] == item, eid
            if page["type"] == "patchouli:crafting":
                recipe = page["recipe"]
                assert recipe.startswith("doraemon_gadgets:"), recipe
                r = read(DATA / "recipes" / (recipe.split(":")[1] + ".json"))
                assert r["type"] == "minecraft:crafting_shaped"
                assert r["result"]["item"] == item, eid
                assert r["result"]["count"] == (8 if recipe.endswith(":momotaro_dumpling") else 1), eid
                # No copy of ingredients or pattern is kept in chapter data.
                assert not {"pattern", "ingredients", "key", "result"} & page.keys(), eid
                references.append(recipe)
            for target in page.get("entries", []):
                assert target in entries, (eid, target)
            for image in page.get("images", []):
                namespace, path = image.split(":", 1)
                assert (RESOURCES / "assets" / namespace / path).is_file(), image
        if eid.removeprefix("doraemon_gadgets:") in required:
            expected = {"doraemon_gadgets:" + recipe for recipe, value in shaped.items() if value["result"]["item"] == item}
            assert set(references) == expected and len(references) == len(expected), eid
            assert not entry.get("reader_hidden", False), eid
            narration = entry["reader_text"]
            text(narration)
            for locale, language in languages.items():
                prose = language[narration]
                assert "$(br2)" in prose, (eid, locale)
                assert not re.search(r"\b(?:NBT|API|Tick)\b|同步规则|碰撞箱|伤害计算公式", prose, re.I), (eid, locale)
        print("PASS", eid, len(entry["pages"]), "pages")
    visible = [entry for entry in entries.values() if not entry.get("reader_hidden", False)]
    assert len(visible) == len(required)
    assert len({entry["reader_order"] for entry in visible}) == len(visible)
    grant = read(DATA / "advancements/encyclopedia_received.json")
    assert grant["criteria"]["joined_world"]["trigger"] == "minecraft:tick"
    assert grant["rewards"]["loot"] == ["doraemon_gadgets:encyclopedia_on_join"]
    loot = read(DATA / "loot_tables/encyclopedia_on_join.json")
    assert loot["pools"][0]["entries"][0]["name"] == "doraemon_gadgets:" + BOOK
    for file in RESOURCES.rglob("*.json"):
        read(file)
    print(f"PASS {len(visible)} flat reader entries; {len(categories)} legacy categories, {len(entries)} entries, {pages} pages preserved; both languages and live recipe references")


if __name__ == "__main__":
    check()

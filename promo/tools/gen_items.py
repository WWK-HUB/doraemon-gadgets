#!/usr/bin/env python3
"""把 Mod 的物品注册表 + 中文语言文件转成 Remotion 字卡数据。

单一真相源是 Mod 本身：物品顺序取自创造模式标签页的 displayItems 顺序，
中文名取自 assets/doraemon_gadgets/lang/zh_cn.json，贴图复制到 Remotion 的
public/items/。这里只额外维护「一句话功能」和「主题色」两张人工表。

    python promo/tools/gen_items.py

每次增删道具后重跑一次即可，不要手改 items.json。
"""
from __future__ import annotations

import json
import re
import shutil
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]          # 仓库根
ASSETS = ROOT / "src/main/resources/assets/doraemon_gadgets"
LANG = ASSETS / "lang/zh_cn.json"
TEXTURES_ITEM = ASSETS / "textures/item"
TEXTURES_BLOCK = ASSETS / "textures/block"
OUT_DATA = ROOT / "promo/remotion/src/items.json"
OUT_ICONS = ROOT / "promo/remotion/public/items"

# 一句话功能：说人话，不抄配方，每个不超过 16 个汉字
TAGLINE = {
    "take_copter": "戴上就飞，真能当竹蜻蜓用",
    "anywhere_door": "两扇门配成对，想去哪去哪",
    "through_ring": "往墙上一套，直接钻过去",
    "bag": "108 格储物，装在胸甲里也能掏",
    "retrieval_bag": "隔空把箱子里的东西抽出来",
    "air_cannon": "一发把人吹飞三十格",
    "orchestra": "三个小人，自带背景音乐",
    "enlarging_light": "照一下，东西变三倍大",
    "shrinking_light": "照自己，缩成一只蚂蚁",
    "stone_hat": "戴上，你就是一块石头",
    "adaptation_light": "岩浆深海，想去哪待哪",
    "momotaro_dumpling": "打服的怪，从此跟着你走",
    "gravity_paint": "在墙上和天花板走路",
    "future_technology_core": "合成材料，本身什么都不做",
    "future_technology_encyclopedia": "内置 130 页图鉴，随查随用",
    "doraemon_hood": "套装四件之一，凑齐消耗减半",
    "doraemon_chestplate": "套装四件之一，能装百宝袋",
    "doraemon_leggings": "套装四件之一，铁锭可修",
    "doraemon_boots": "套装四件之一，凑齐消耗减半",
}

# 主题色按功能分组，让相邻字卡在时间线上不撞色
ACCENT = {
    "move_blue": "#22A6F2",
    "light_amber": "#FFB020",
    "fun_pink": "#FF6B9D",
    "store_green": "#4ADE80",
    "combat_red": "#F0524E",
    "tech_grey": "#9AA7C7",
    "set_cyan": "#5AD1E6",
}
CATEGORY = {
    "take_copter": "move_blue",
    "anywhere_door": "move_blue",
    "through_ring": "move_blue",
    "gravity_paint": "move_blue",
    "enlarging_light": "light_amber",
    "shrinking_light": "light_amber",
    "adaptation_light": "light_amber",
    "bag": "store_green",
    "retrieval_bag": "store_green",
    "air_cannon": "combat_red",
    "orchestra": "fun_pink",
    "momotaro_dumpling": "fun_pink",
    "stone_hat": "fun_pink",
    "future_technology_core": "tech_grey",
    "future_technology_encyclopedia": "tech_grey",
    "doraemon_hood": "set_cyan",
    "doraemon_chestplate": "set_cyan",
    "doraemon_leggings": "set_cyan",
    "doraemon_boots": "set_cyan",
}
EN = {
    "take_copter": "Take Copter",
    "anywhere_door": "Anywhere Door",
    "through_ring": "Through Ring",
    "bag": "4D Pocket",
    "retrieval_bag": "Retrieval Bag",
    "air_cannon": "Air Cannon",
    "orchestra": "Atmosphere Orchestra",
    "enlarging_light": "Enlarging Light",
    "shrinking_light": "Shrinking Light",
    "stone_hat": "Stone Hat",
    "adaptation_light": "Adaptation Light",
    "momotaro_dumpling": "Momotaro Dumpling",
    "gravity_paint": "Gravity Paint",
    "future_technology_core": "Future Tech Core",
    "future_technology_encyclopedia": "Future Tech Encyclopedia",
    "doraemon_hood": "Doraemon Hood",
    "doraemon_chestplate": "Doraemon Chestplate",
    "doraemon_leggings": "Doraemon Leggings",
    "doraemon_boots": "Doraemon Boots",
}


def creative_tab_order() -> list[str]:
    """从 GadgetRegistry 的 displayItems(...) 里按顺序取注册名。"""
    src = (ROOT / "src/main/java/dev/xiaoye/doraemon/registry/GadgetRegistry.java").read_text(
        encoding="utf-8"
    )
    block = re.search(r"displayItems\(\(parameters, output\) -> \{(.*?)\}\)", src, re.S)
    if not block:
        sys.exit("GadgetRegistry: 找不到 displayItems，注册表结构可能改了")
    names = []
    for field in re.findall(r"output\.accept\((\w+)\.get\(\)\)", block.group(1)):
        m = re.search(rf'{field} = (?:ITEMS|BLOCKS)\.register\("([a-z_]+)"', src)
        if not m:
            sys.exit(f"GadgetRegistry: 找不到 {field} 的注册名")
        names.append(m.group(1))
    return names


def main() -> None:
    lang = json.loads(LANG.read_text(encoding="utf-8"))
    order = creative_tab_order()

    OUT_ICONS.mkdir(parents=True, exist_ok=True)
    items = []
    missing = []
    for idx, key in enumerate(order, start=1):
        name = (
            lang.get(f"item.doraemon_gadgets.{key}")
            or lang.get(f"block.doraemon_gadgets.{key}")
        )
        if not name:
            sys.exit(f"zh_cn.json 缺 {key} 的中文名")

        src_icon = TEXTURES_ITEM / f"{key}.png"
        if not src_icon.exists():
            src_icon = TEXTURES_BLOCK / f"{key}.png"
        if src_icon.exists():
            shutil.copy2(src_icon, OUT_ICONS / f"{key}.png")
        else:
            missing.append(key)

        items.append(
            {
                "key": key,
                "name": name,
                "en": EN.get(key, key),
                "tagline": TAGLINE.get(key, ""),
                "index": idx,
                "total": len(order),
                "accent": ACCENT[CATEGORY.get(key, "tech_grey")],
                "category": CATEGORY.get(key, "tech_grey"),
            }
        )

    for key in order:
        if not TAGLINE.get(key):
            print(f"  ! {key} 没有一句话功能，字卡会留空")

    OUT_DATA.write_text(
        json.dumps(items, ensure_ascii=False, indent=2) + "\n", encoding="utf-8"
    )

    print(f"  写出 {OUT_DATA.relative_to(ROOT)}：{len(items)} 项")
    print(f"  贴图 -> {OUT_ICONS.relative_to(ROOT)}：{len(items) - len(missing)} 个")
    if missing:
        print(f"  ! 缺贴图：{', '.join(missing)}")
        if len(missing) > 1:
            sys.exit(1)


if __name__ == "__main__":
    main()

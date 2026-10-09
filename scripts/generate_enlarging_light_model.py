"""Build the three lamp models using the checked-in 64px lights_atlas texture.

Original artwork in image/ is preserved. The barrel points along +Y so vanilla's
third-person hand transform aims it forwards. Model generation never edits textures.
"""
import json
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
ASSETS = ROOT / 'src/main/resources/assets/doraemon_gadgets'
MATERIALS = {
    'red': 0, 'green': 1, 'blue': 2, 'purple': 3,
    'gold': 4, 'recess': 5, 'mirror': 6, 'lens': 7,
    'switch': 8, 'indicator': 9, 'button': 10, 'muzzle': 11,
    'red_grip': 12, 'green_grip': 13, 'vent': 14, 'cap': 15,
}


def uv(material, bounds=(0, 0, 1, 1)):
    cell = MATERIALS[material]
    u, v = cell % 4 * 4, cell // 4 * 4
    # Half-texel inset avoids sampling neighbouring materials at tile edges.
    return [round(u + .125 + bounds[0] * 3.75, 5),
            round(v + .125 + bounds[1] * 3.75, 5),
            round(u + .125 + bounds[2] * 3.75, 5),
            round(v + .125 + bounds[3] * 3.75, 5)]


def cube(lo, hi, material, overrides=None):
    faces = {face: {'texture': '#body', 'uv': uv((overrides or {}).get(face, material))}
             for face in ('north', 'south', 'east', 'west', 'up', 'down')}
    return {'from': lo, 'to': hi, 'faces': faces}


def barrel(y0, y1, radius, material, top=None, bottom=None, center=(8, 8)):
    """Five touching strips form a stepped round section without overlapping caps."""
    cx, cz = center
    cuts = [-1, -.8, -.6, .6, .8, 1]
    depths = [.6, .8, 1, .8, .6]
    parts = []
    for index, depth in enumerate(depths):
        x0, x1 = cuts[index], cuts[index + 1]
        lo = [round(cx + x0 * radius, 4), y0, round(cz - depth * radius, 4)]
        hi = [round(cx + x1 * radius, 4), y1, round(cz + depth * radius, 4)]
        part = cube(lo, hi, material)
        # Continuous cap UVs keep the mirror's reflections aligned between strips.
        bounds = ((x0 + 1) / 2, (1 - depth) / 2, (x1 + 1) / 2, (1 + depth) / 2)
        part['faces']['up']['uv'] = uv(top or material, bounds)
        part['faces']['down']['uv'] = uv(bottom or material, bounds)
        for face in ('north', 'south'):
            part['faces'][face]['uv'] = uv(material, ((x0 + 1) / 2, 0, (x1 + 1) / 2, 1))
        parts.append(part)
    return parts


def elements(name):
    parts = []
    if name in ('enlarging_light', 'shrinking_light'):
        shrinking = name == 'shrinking_light'
        body = 'green' if shrinking else 'red'
        rim = 'blue' if shrinking else 'gold'
        parts += barrel(1, 1.7, 2.1, 'gold', bottom='cap')
        parts += barrel(1.7, 7.8, 2.0, body)
        parts += barrel(7.8, 9.5, 2.35, body)
        parts += barrel(9.5, 10.3, 2.8, rim)
        parts += barrel(10.3, 11.8, 3.35, rim)
        parts += barrel(11.8, 12.35, 3.65, rim)
        parts += barrel(12.35, 12.4, 2.9, 'recess')
        parts += barrel(12.4, 12.45, 2.6, 'recess', top='mirror' if shrinking else 'lens')
        parts.append(cube([6.6, 2.3, 10.005], [9.4, 6.8, 10.08], body,
                          {'south': 'green_grip' if shrinking else 'red_grip'}))
        parts.append(cube([7.25, 8, 10.35], [8.75, 9.05, 10.7],
                          'gold' if shrinking else 'green',
                          {'south': 'button' if shrinking else 'switch'}))
        if shrinking:
            for cx, cz in ((4.15, 8), (11.85, 8), (8, 4.15), (8, 11.85)):
                parts += barrel(10.35, 11.65, .72, 'gold', top='button', center=(cx, cz))
            parts.append(cube([7.4, 7.85, 10.72], [8.6, 8.2, 10.95], 'red',
                              {'south': 'indicator'}))
        return parts

    # The green barrel is perpendicular to the purple grip, matching the source gun.
    parts += barrel(4.0, 4.75, 2.3, 'purple')
    parts += barrel(4.75, 11.7, 2.15, 'green')
    parts += barrel(11.7, 12.3, 1.8, 'green')
    parts += barrel(12.3, 14.1, 1.3, 'purple', top='muzzle')
    parts.append(cube([7.2, 5.5, 4.0], [8.8, 7.6, 6.0], 'green'))
    parts.append(cube([6.75, 4.9, -.8], [9.25, 7.5, 4.0], 'purple'))
    for z in (-.4, 1.1, 2.6):
        parts.append(cube([6.85, 7.5, z], [9.15, 7.85, z + .35], 'purple'))
    parts.append(cube([6.5, 4.7, -1.15], [9.5, 7.7, -.55], 'purple'))
    parts.append(cube([7.3, 7.86, 2.8], [8.7, 8.15, 3.9], 'gold', {'up': 'button'}))
    # Duplicate the small details on both sides for left- and right-handed use.
    for right in (False, True):
        x0, x1 = (10.15, 10.23) if right else (5.77, 5.85)
        side = 'east' if right else 'west'
        parts.append(cube([x0, 5.2, 6.7], [x1, 7.0, 9.3], 'green', {side: 'vent'}))
        for y in (7.65, 8.95, 10.25):
            parts.append(cube([x0, y, 7.65], [x1, y + .7, 8.35], 'red', {side: 'indicator'}))
    parts.append(cube([5.7, 10.7, 7.45], [10.3, 11.1, 8.55], 'green'))
    return parts


def model(name):
    gun = name == 'adaptation_light'
    # Vanilla mirrors the left hand internally; matching transforms avoid double flips.
    third = {'rotation': [0, 0, 0], 'translation': [0, 1.3, 4.6] if gun else [0, 2.8, 0],
             'scale': [.72, .72, .72]}
    first = {'rotation': [-65, 0, 0], 'translation': [1.3, 4.3, .7] if gun else [1.3, 2.5, 1.0],
             'scale': [.65, .65, .65]}
    return {
        'textures': {'body': 'doraemon_gadgets:item/lights_atlas',
                     'particle': 'doraemon_gadgets:item/lights_atlas'},
        'display': {
            'gui': {'rotation': [-35, 20, 75] if gun else [25, -35, -30],
                    'translation': [0, .3, 0], 'scale': [.95, .95, .95]},
            'ground': {'rotation': [0, 0, 0], 'translation': [0, 2.5, 0],
                       'scale': [.5, .5, .5]},
            'fixed': {'rotation': [0, 180, 0], 'translation': [0, 0, 0],
                      'scale': [.85, .85, .85]},
            'thirdperson_righthand': third, 'thirdperson_lefthand': third,
            'firstperson_righthand': first, 'firstperson_lefthand': first,
        },
        'elements': elements(name),
    }


def main():
    if not (ASSETS / 'textures/item/lights_atlas.png').is_file():
        raise FileNotFoundError('The checked-in lights_atlas.png is required.')
    for name in ('enlarging_light', 'shrinking_light', 'adaptation_light'):
        target = ASSETS / f'models/item/{name}.json'
        target.write_text(json.dumps(model(name), ensure_ascii=False, indent=2) + '\n', encoding='utf-8')
        print(f'Wrote {target.relative_to(ROOT)}')


if __name__ == '__main__':
    main()

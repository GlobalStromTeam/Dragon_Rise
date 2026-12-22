"""Append the gun-barrel meshes added in Blockbench (``炮管*`` elements) to a
vehicle's Bedrock geo.json.

The 8 WWII aircraft's ``.bbmodel`` (Blockbench free format) is the source of
truth; their ``.geo.json`` was exported by a separate bbmodel->geo step
(groups array order becomes bone order, parent comes from the outliner,
geo = (-bb.x, bb.y, bb.z), UV = (u/W, 1-v/H), triangles padded to quads,
normals = -normalize(Newell), 5-decimal rounding).

Rather than re-exporting whole bones (which would round a couple of old
normals differently), this tool only appends the new barrel elements to the
affected bones' existing ``poly_mesh`` arrays, so the pre-existing geometry
stays byte-identical.

Usage:
  py tools/apply_barrel_geo.py <vehicle-id>
"""
import io
import json
import math
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
ART = {
    'a6m2': ROOT / 'art/ww2_fighters/a6m2/A6M2_Model_21.bbmodel',
    'bf109g2': ROOT / 'art/ww2_aircraft_02/bf109g2/Bf_109_G2_Trop.bbmodel',
    'bf109g6': ROOT / 'art/ww2_fighters/bf109g6/Bf_109_G6.bbmodel',
    'p51d': ROOT / 'art/p51d/P-51D_Mustang.bbmodel',
    'spitfire_mk9': ROOT / 'art/ww2_fighters/spitfire_mk9/Spitfire_Mk_IX.bbmodel',
    'yak3': ROOT / 'art/ww2_fighters/yak3/Yak_3.bbmodel',
    'il2m3': ROOT / 'art/ww2_aircraft_02/il2m3/Il_2M3.bbmodel',
    'ju87b2': ROOT / 'art/ww2_aircraft_02/ju87b2/Ju_87_B2.bbmodel',
    'ju87_pod': ROOT / 'art/ww2_aircraft_02/ju87_pod/Ju_87_Twin_Pod.bbmodel',
}
GEO = ROOT / 'src/main/resources/assets/dragonrise_reforge/models/bedrock/vehicle'


def _norm(pts):
    nx = ny = nz = 0.0
    for i in range(len(pts)):
        q = pts[i]
        r = pts[(i + 1) % len(pts)]
        nx += (q[1] - r[1]) * (q[2] + r[2])
        ny += (q[2] - r[2]) * (q[0] + r[0])
        nz += (q[0] - r[0]) * (q[1] + r[1])
    length = math.sqrt(nx * nx + ny * ny + nz * nz)
    if length == 0:
        return (0.0, 0.0, 0.0)
    return (round(-nx / length, 5) + 0.0, round(-ny / length, 5) + 0.0, round(-nz / length, 5) + 0.0)


def part_mesh(elements, width, height):
    """Build one poly_mesh from bbmodel mesh elements (same rules as export)."""
    positions, pd = [], {}
    normals, nd = [], {}
    uvs, uvd = [], {}
    polys = []
    for e in elements:
        idx = {}
        full = {}
        origin = e['origin']
        for k, local in e['vertices'].items():
            x = -(local[0] + origin[0])
            y = local[1] + origin[1]
            z = local[2] + origin[2]
            full[k] = (x, y, z)
            key = (round(x, 5) + 0.0, round(y, 5) + 0.0, round(z, 5) + 0.0)
            if key not in pd:
                pd[key] = len(positions)
                positions.append(list(key))
            idx[k] = pd[key]
        for face in e['faces'].values():
            vs = face['vertices']
            nn = _norm([full[k] for k in vs])
            if nn not in nd:
                nd[nn] = len(normals)
                normals.append(list(nn))
            ni = nd[nn]
            poly = []
            for k in vs:
                u, v = face['uv'][k]
                uv = (round(u / width, 8) + 0.0, round(1.0 - v / height, 8) + 0.0)
                if uv not in uvd:
                    uvd[uv] = len(uvs)
                    uvs.append(list(uv))
                poly.append([idx[k], ni, uvd[uv]])
            if len(poly) == 3:
                poly.append(list(poly[0]))
            elif len(poly) != 4:
                raise ValueError('unexpected polygon: %r' % (poly,))
            polys.append(poly)
    return {'positions': positions, 'normals': normals, 'uvs': uvs, 'polys': polys}


def apply(vehicle):
    bb = json.loads(io.open(ART[vehicle], encoding='utf-8').read())
    geo_path = GEO / (vehicle + '.geo.json')
    geo_text = io.open(geo_path, encoding='utf-8-sig').read()
    geo = json.loads(geo_text)
    width = bb['resolution']['width']
    height = bb['resolution']['height']

    els = {e['uuid']: e for e in bb['elements']}
    grp = {g['uuid']: g for g in bb['groups']}
    children = {}

    def walk(node):
        if isinstance(node, dict):
            children[node['uuid']] = node.get('children', [])
            for c in node.get('children', []):
                walk(c)

    for n in bb['outliner']:
        walk(n)

    bones = {bn['name']: bn for bn in geo['minecraft:geometry'][0]['bones']}
    added = {}
    for g in bb['groups']:
        uid = g['uuid']
        parts = [els[c] for c in children.get(uid, []) if isinstance(c, str) and c in els
                 and els[c].get('type') == 'mesh' and els[c].get('export', True)
                 and els[c].get('name', '').startswith('炮管')]
        if not parts:
            continue
        name = g['name']
        bone = bones.get(name)
        if bone is None:
            raise KeyError('geo bone not found: ' + name)
        if 'poly_mesh' not in bone:
            raise KeyError('geo bone has no poly_mesh: ' + name)
        pm = bone['poly_mesh']
        part = part_mesh(parts, width, height)
        off_p, off_n, off_t = len(pm['positions']), len(pm['normals']), len(pm['uvs'])
        pm['positions'].extend(part['positions'])
        pm['normals'].extend(part['normals'])
        pm['uvs'].extend(part['uvs'])
        for poly in part['polys']:
            pm['polys'].append([[p[0] + off_p, p[1] + off_n, p[2] + off_t] for p in poly])
        added[name] = {'elements': len(parts), 'polys': len(part['polys'])}

    text = json.dumps(geo, ensure_ascii=False, separators=(',', ':')) + '\n'
    with io.open(geo_path, 'w', encoding='utf-8', newline='\n') as f:
        f.write(text)
    return added


if __name__ == '__main__':
    vehicle_id = sys.argv[1]
    result = apply(vehicle_id)
    print(vehicle_id, json.dumps(result, ensure_ascii=False))

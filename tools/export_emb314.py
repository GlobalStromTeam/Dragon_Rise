"""Export the free-format Blockbench 5 EMB-314 or F-35B for Dragon Rise's SBM renderer.

Usage: py tools/export_emb314.py <model.bbmodel> [--vehicle f35b]
Then refresh icons with: py tools/make_vehicle_icons.py <vehicle> --no-flag --margin 2
"""
import argparse
import base64
import json
from pathlib import Path

ASSETS = Path(__file__).resolve().parents[1] / "src/main/resources/assets/dragonrise_reforge"


def point(x, y, z, offset):
    return [-x, y, round(z + offset, 6)]


def vector(channel, x, y, z):
    # Blockbench 5 saves its editor axes directly. Bedrock changes the signs on import.
    return [-x, -y, z] if channel == "rotation" else [-x, y, z]


def cube(element, offset):
    lo, hi = element["from"], element["to"]
    result = {"origin": point(hi[0], lo[1], lo[2], offset),
              "size": [round(b - a, 6) for a, b in zip(lo, hi)], "uv": {}}
    if any(element.get("rotation", [])):
        result["pivot"] = point(*element["origin"], offset)
        result["rotation"] = vector("rotation", *element["rotation"])
    for side, face in element["faces"].items():
        u, v, u2, v2 = face["uv"]
        if side in ("up", "down"):
            u, u2, v, v2 = u2, u, v2, v
        result["uv"][side] = {"uv": [u, v], "uv_size": [round(u2-u, 6), round(v2-v, 6)]}
    return result


def mesh(parts, width, height, offset):
    # SBM accepts a single indexed poly_mesh per bone. Keep UV seams independent
    # of position indices. The baker restores X and computes flat normals.
    positions, texcoords, polys = [], {}, []
    for element in parts:
        if any(element.get("rotation", [])):
            raise ValueError("Bake mesh rotation before export: " + element["name"])
        indices = {}
        for key, local in element["vertices"].items():
            indices[key] = len(positions)
            positions.append(point(*(round(x+y, 6) for x, y in zip(local, element["origin"])), offset))
        for face in element["faces"].values():
            poly = []
            for key in face["vertices"]:
                u, v = face["uv"][key]
                uv = (round(u/width, 9), round(1-v/height, 9))
                idx = indices[key]
                poly.append([idx, idx, texcoords.setdefault(uv, len(texcoords))])
            if len(poly) not in (3, 4):
                raise ValueError("Unexpected polygon in " + element["name"])
            polys.append(poly)
    return {"normalized_uvs": True, "positions": positions, "uvs": list(texcoords), "polys": polys}


def export(project, vehicle="emb314"):
    # Only the EMB-314 requires recentering between the nose and main wheels.
    lightning = vehicle == "f35b"
    offset = 0 if lightning else 20
    if not project["meta"]["format_version"].startswith("5.") or len(project["textures"]) != 1:
        raise ValueError("Expected a Blockbench 5 model with one embedded texture")
    width, height = (project["resolution"][axis] for axis in ("width", "height"))
    elements = {e["uuid"]: e for e in project["elements"]}
    groups = {g["uuid"]: g for g in project["groups"]}
    # SBW folds static bones unless their name matches move_* or an animation references them.
    groups = {uid: {**g, "name": "move_propeller"} if g["name"] == "propeller" else g
              for uid, g in groups.items()}
    bones = []

    def visit(node, parent=None):
        group = groups[node["uuid"]]
        name = group["name"]
        bone = {"name": name, "pivot": point(*group["origin"], offset)}
        if parent:
            bone["parent"] = parent
        if any(group.get("rotation", [])):
            bone["rotation"] = vector("rotation", *group["rotation"])
        bones.append(bone)
        parts = []
        for child in node["children"]:
            if isinstance(child, dict):
                visit(child, name)
                continue
            element = elements.pop(child)
            if not element.get("export", True):
                continue
            if any(f.get("texture") != 0 or f.get("rotation", 0) for f in element["faces"].values()):
                raise ValueError("Unsupported face settings: " + element["name"])
            if element["type"] == "cube":
                bone.setdefault("cubes", []).append(cube(element, offset))
            elif element["type"] == "mesh":
                parts.append(element)
            else:
                raise ValueError(element["type"])
        if parts:
            bone["poly_mesh"] = mesh(parts, width, height, offset)

    for node in project["outliner"]:
        visit(node)
    names = {b["name"] for b in bones}
    required = {"move_vtol_lid", "move_vtol_fan", "move_vtol_nozzle", "move_bay_outer_l",
                "move_bay_outer_r", "move_bay_inner_l", "move_bay_inner_r"} if lightning else {"move_propeller"}
    if lightning:
        required.update(f"move_bay_payload_{index}" for index in range(1, 5))
    if elements or len(names) != len(bones) or not required <= names:
        raise ValueError(f"Check {vehicle} hierarchy and pivot names: {required - names}")
    description = {"identifier": f"geometry.{vehicle}", "texture_width": width, "texture_height": height,
                   "visible_bounds_width": 18 if lightning else 14, "visible_bounds_height": 6 if lightning else 5, "visible_bounds_offset": [0, 2, 0]}
    geometry = {"format_version": "1.21.0", "minecraft:geometry": [{"description": description, "bones": bones}]}
    animations = {}
    clips = {"gear_retract": "gear_up", "gear_extend": "gear_down"}
    if lightning:
        clips.update({name: name for name in ("vtol_on", "vtol_off", "bay_open", "bay_close", "control_check", "fan_spin")})
    for key, action in clips.items():
        clip = next(c for c in project["animations"] if c["name"] == key)
        tracks = {}
        for uid, animator in clip["animators"].items():
            track = tracks[groups[uid]["name"]] = {}
            for frame in animator["keyframes"]:
                channel = frame["channel"]
                if channel not in ("rotation", "position") or frame["interpolation"] != "linear":
                    raise ValueError("Expected linear rotation and position tracks")
                values = [float(frame["data_points"][0][axis]) for axis in "xyz"]
                track.setdefault(channel, {})[str(float(frame["time"]))] = vector(channel, *values)
        animations[f"animation.{vehicle}.{action}"] = {
            "loop": True if clip["loop"] == "loop" else "hold_on_last_frame",
            "animation_length": clip["length"], "bones": tracks}
    png = base64.b64decode(project["textures"][0]["source"].split(",", 1)[1], validate=True)
    (ASSETS / f"textures/entity/{vehicle}.png").write_bytes(png)
    for filename, content in [
        (f"models/bedrock/vehicle/{vehicle}.geo.json", geometry),
        (f"animations/bedrock/vehicle/{vehicle}.animation.json", {"format_version": "1.8.0", "animations": animations})
    ]:
        (ASSETS / filename).write_text(json.dumps(content, separators=(",", ":"), allow_nan=False) + "\n",
                                       encoding="utf8", newline="\n")


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("model", type=Path)
    parser.add_argument("--vehicle", choices=("emb314", "f35b"), default="emb314")
    args = parser.parse_args()
    export(json.loads(args.model.read_text(encoding="utf-8-sig")), args.vehicle)

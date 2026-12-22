"""Generate SBW 0.8.10 running gear from Dragon Rise's authored geometry.

Run from the repository root. By default validate without writing. --write
migrates legacy wheel, terrain and collision data and preserves any existing
SBW 0.8.10 setup. --output DIR writes an isolated preview instead.
"""


import argparse
import json
import math
import re
from copy import deepcopy
from itertools import product
from pathlib import Path
from statistics import median

RES = Path("src/main/resources")
VEHICLES = RES / "data/dragonrise_reforge/sbw/vehicles"
ASSETS = RES / "assets"
MANIFESTS = ASSETS / "dragonrise_reforge/sbw/vehicles"
SIDES = {"Left": 1, "Right": -1}
# Most tanks use a rear drive sprocket. On front-engine chassis the powered
# guide is at the front; order here is independent of wheel bone numbering.
FRONT_DRIVE = {
    "aav7a1", "aavc7c1", "amx_10p", "bkan1c", "churchill_vii", "cv90",
    "flarakpz1", "m10booker", "m113", "m270", "m3a3", "m3stuart", "m4a2",
    "m4a2_105", "marder_1a1_milan_f1", "marder_1a2_milan_f1", "mcv_80_warrior",
    "merkava_mk1", "merkava_mk2", "merkava_mk3", "merkava_mk4", "namer_30",
    "panzer4", "t26b", "tiger", "type3", "type97", "type97q", "vn20",
    "zbd04a", "zbd05", "zsd05", "zsd89a", "zsd89a_covered", "ztd05",
}


def limit(n, lo, hi):
    return round(min(hi, max(lo, n)), 6)


def model_location(name):
    """Read the client's primary model, including aliases, LODs and runtime variants."""
    manifest = MANIFESTS / f"{name}.json"
    if manifest.is_file():
        resource = json.loads(manifest.read_text(encoding="utf-8-sig"))
        models = resource.get("Models") or resource.get("Model") or []
        if isinstance(models, dict):
            models = [models]
        for entry in sorted(models, key=lambda entry: entry.get("LODDistance", 0)):
            if entry.get("Model"):
                return entry["Model"]
    return f"dragonrise_reforge:models/bedrock/vehicle/{name}.geo.json"


def model_path(location):
    path = (ASSETS / location.replace(":", "/")).resolve()
    if not path.is_relative_to(ASSETS.resolve()):
        raise ValueError(f"Invalid model location: {location}")
    return path


def transmission(vehicle):
    track = vehicle["EngineType"] == "Track"
    info = vehicle["EngineInfo"]
    audio = info.get("EngineAudio", vehicle.get("EngineAudio", {}))
    idle = audio.get("idle_rpm", 1000 if track else 800)
    redline = audio.get("max_rpm", 3000 if track else 7000)
    table = audio.get("gears", [])
    forward = len(table) or audio.get("forward_gears", 6 if track else 5)
    reverse = audio.get("reverse_gears", 1)
    top = table[-1]["top_speed"] / 3.6 if table else info["MaxForwardSpeedRate"] * 20
    top = limit(top, 1.5, 45)
    back = limit(abs(info["MaxBackwardSpeedRate"]) * 20, 1, top)
    if vehicle["EngineType"] == "WheelChair":
        return {"DriveKind": "ElectricDirect", "MaxForwardSpeedMps": top, "MaxReverseSpeedMps": back}
    # SBW resolves the final drive from the last forward ratio. Preserve the
    # original rpm/km/h ratios, or the original equal-speed spacing.
    per_kmh = [entry["shift_rpm"] / entry["top_speed"] for entry in table]
    ratios = ([v / per_kmh[-1] for v in per_kmh] if table else
              [forward / i for i in range(1, forward + 1)])
    return {
        "DriveKind": "Tracked" if track else "Wheeled",
        "IdleRpm": idle, "RedlineRpm": redline,
        "ForwardGears": [round(v, 6) for v in ratios],
        "ReverseGears": [round(top * reverse / (back * i), 6) for i in range(1, reverse + 1)],
        "MaxForwardSpeedMps": top, "MaxReverseSpeedMps": back,
    }


def position(bone, index):
    """BedrockModelGeometry.worldPivot -> toPhysicsLocal (metres, +Z forward)."""
    xyz = list(bone["pivot"])
    parent = bone.get("parent")
    while parent:
        ancestor = index[parent]
        center = ancestor["pivot"]
        for i, angle in enumerate(ancestor.get("rotation", [])):
            if not angle:
                continue
            a, b = (i + 1) % 3, (i + 2) % 3
            rad = math.radians(angle)
            u, v = xyz[a] - center[a], xyz[b] - center[b]
            xyz[a] = center[a] + u * math.cos(rad) - v * math.sin(rad)
            xyz[b] = center[b] + u * math.sin(rad) + v * math.cos(rad)
        parent = ancestor.get("parent")
    return [round(n / 16, 6) for n in (xyz[0], xyz[1], -xyz[2])]


def radial_extent(name, index):
    """Largest YZ radius of the rendered wheel, including child meshes."""
    hub = position(index[name], index)
    children = {}
    for key, bone in index.items():
        children.setdefault(bone.get("parent"), []).append(key)
    todo = [name]
    farthest = 0
    while todo:
        key = todo.pop()
        todo.extend(children.get(key, ()))
        # SBW cross-checks cube-bearing hubs. On mixed hubs the cubes can be
        # only the bolts, so include the rim before capping the guide radius.
        if index[key].get("cubes"):
            for vertex in index[key].get("poly_mesh", {}).get("positions", []):
                point = position({"pivot": vertex, "parent": key}, index)
                farthest = max(farthest, math.dist(point[1:], hub[1:]))
        for cube in index[key].get("cubes", []):
            inflation = cube.get("inflate", 0)
            bounds = [(o - inflation, o + s + inflation) for o, s in zip(cube["origin"], cube["size"])]
            # Apply the cube rotation before the bone and ancestor transforms.
            parent = key
            if "pivot" in cube and "rotation" in cube:
                index['#cube'] = dict(cube, parent=key)
                parent = '#cube'
            for corner in product(*bounds):
                point = position({"pivot": corner, "parent": parent}, index)
                farthest = max(farthest, math.dist(point[1:], hub[1:]))
            index.pop("#cube", None)
    return round(farthest, 6)


def align_guides(vehicle, index):
    """Guide wheels carry no ground load and must fit their modeled envelope."""
    track = vehicle["Physics"]["Tracked"]
    top = {w["Name"]: w for w in vehicle["Wheels"]}
    for side in SIDES:
        for wheel in track[side]["Wheels"]:
            if wheel.get("Role") not in ("IdlerGuide", "DriveGuide"):
                continue
            wheel["LoadShare"] = 0
            radius = radial_extent(wheel["Bone"], index)
            if radius > .01 and wheel["Radius"] > radius + .01:
                top[wheel["Bone"]]["Radius"] = wheel["Radius"] = radius


def rolling_radius(bone):
    """Estimate the tread contact radius in metres for a new tracked station."""
    _, y, z = bone["pivot"]
    # A mesh hub may have additional cube bolts. Measure the polygon rim
    # across its flats, excluding isolated vertices such as bolt heads.
    rings = {}
    profile = []
    for _, py, pz in bone.get("poly_mesh", {}).get("positions", []):
        profile.append((py - y, pz - z))
        distance = round(math.hypot(py - y, pz - z), 2)
        rings.setdefault(distance, set()).add(round(math.atan2(py - y, pz - z), 3))
    for distance, angles in sorted(rings.items(), reverse=True):
        if len(angles) < 6:
            continue
        if distance < .95 * max(rings):
            break
        ordered = sorted(angles)
        step = 2 * math.pi / len(ordered)
        if all(abs(b - a - step) < .08 for a, b in zip(ordered, ordered[1:] + [ordered[0] + 2 * math.pi])):
            return distance * math.cos(step / 2) / 16
    if profile:
        # An irregular sprocket can have isolated teeth between rim flats.
        return min(max(dy * math.cos(a) + dz * math.sin(a) for dy, dz in profile)
                   for a in map(math.radians, range(360))) / 16
    faces, disks = [], []
    for cube in bone.get("cubes", []):
        _, sy, sz = map(abs, cube["size"])
        if not sy or not sz:
            continue
        # Project the axle into the cube's local YZ plane. The wheel rotates
        # around X, including on models with a pivot offset from the axle.
        rx, ry, rz = cube.get("rotation", [0, 0, 0])
        if abs(ry) > 1 or abs(math.remainder(rz, 180)) > 1:
            continue
        _, py, pz = cube.get("pivot", bone["pivot"])
        c, s = math.cos(math.radians(rx)), math.sin(math.radians(rx))
        rel_y = (y - py) * math.cos(math.radians(rz))
        cy = py + rel_y * c - (z - pz) * s
        cz = pz + rel_y * s + (z - pz) * c
        dy = abs(cube["origin"][1] + cube["size"][1] / 2 - cy)
        dz = abs(cube["origin"][2] + cube["size"][2] / 2 - cz)
        if max(dy, dz) < .06 * max(sy, sz):
            # A textured square or crossed planes have transparent corners.
            disks.append(max(sy, sz) / 2)
        elif (dy < sy / 4 and dz > sz / 2) or (dz < sz / 4 and dy > sy / 2):
            faces.append(max(dy + sy / 2, dz + sz / 2))
    if len(faces) >= 8:
        return median(sorted(faces)[-8:]) / 16
    if disks:
        return max(disks) / 16
    return None


def station(bone, loc, is_track):
    # Use the broadest radial faces of the wheel. Some wheels are just pivots
    # whose children carry the mesh. Their pivot height supplies the radius.
    x, y, z = loc
    sizes = [c["size"] for c in bone.get("cubes", [])]
    nominal = max((max(s[1], s[2]) / 32 for s in sizes), default=0)
    radius = nominal if (0.48 if is_track else .8) * y <= nominal <= 1.18 * y else y * (0.82 if is_track else 1)
    if is_track:
        radius = rolling_radius(bone) or radius
    width = max((s[0] / 32 for s in sizes), default=0)
    return {
        "Name": bone["name"], "Position": loc,
        "Radius": limit(radius, 0.08, 1.95),
        "Width": limit(width if width > .05 else radius * .40, .06, .42),
    }


def wheel_rows(name, vehicle, index):
    tracked = vehicle["EngineType"] == "Track"
    rows = {side: [] for side in SIDES}
    for key, bone in index.items():
        if not re.fullmatch(r"wheel[LR](?:\d+|End\d+)(?:Turn\d*)?|(?:idler|sprocket)[LR]|endWheel[LR]\d+|[LR]-Wheel\d+", key):
            if not (name == "humveetow" and re.fullmatch("wheel[1-4]", key)
                    or name == "ztz96a" and key == "wheelR"
                    or name == "bm13n" and key == "wheelR1B"):
                continue
        if name == "strv103" and key == "wheelL0":
            continue  # unpaired, raised guide
        loc = position(bone, index)
        if abs(loc[0]) < .04:
            continue
        row = rows["Left" if loc[0] > 0 else "Right"]
        if any(abs(other["Position"][2] - loc[2]) < .025 for other in row):
            continue  # nested steering and rolling bones share an axle
        row.append(station(bone, loc, tracked))

    # The sidecar has three real contact points. Split its tyre patch laterally
    # and lengthwise to satisfy SBW's two independent supports per side.
    if name == "motuo":
        for side, sign in SIDES.items():
            for bone in ("wheelL1Turn", "wheelL"):
                loc = position(index[bone], index)
                loc[0] = .08 if sign > 0 else position(index["wheelR"], index)[0]
                rows[side].append(station(index[bone], loc, False))
    if name == "pak40":
        # A towed gun has only one axle. The trails support its rear.
        for row in rows.values():
            x, _, _ = row[0]["Position"]
            row.append({"Name": "trail", "Position": [round(x * .4, 6), .10, -1.20],
                        "Radius": .10, "Width": .08})
    if name == "markv":
        # The Mark V's small rollers are static cubes. Sample the bottom belt
        # at the first, last and central shoe contacts on each side.
        for side, sign in SIDES.items():
            links = [position(b, index) for k, b in index.items() if re.fullmatch(r"trackRot[LR]\d+", k)]
            points = sorted([q for q in links if sign * q[0] > 0 and q[1] < .25], key=lambda q: q[2])
            for q in points[::2]:
                rows[side].append({"Position": [q[0], .225, q[2]], "Radius": .225, "Width": .20})
    if name == "test":
        # Oversized developer fixture, no running-gear bones. Use its hull OBB.
        box = next(o for o in vehicle["OBB"] if o.get("Part") == "Collision")
        for side, sign in SIDES.items():
            for z in (-1, 1):
                rows[side].append({"Position": [round(box["Size"][0]*.9*sign, 5), 1,
                                                round(box["Size"][2]*.7*z, 5)], "Radius": 1, "Width": .5})

    for side, row in rows.items():
        row.sort(key=lambda w: -w["Position"][2])
        if tracked and len(row) >= 4 and name != "markv":
            # Return rollers above the road-wheel line do not act as supports.
            floor = min(w["Position"][1] for w in row[1:-1])
            row[1:-1] = [w for w in row[1:-1] if w["Position"][1] < floor * 1.55]
        if len(row) < 2:
            raise ValueError(f"{name}: fewer than two {side} stations: {row}")
    return rows


def running_gear(name, vehicle):
    model = model_location(name)
    path = model_path(model)
    geometry = json.loads(path.read_text(encoding="utf-8-sig"))["minecraft:geometry"][0]
    index = {b["name"]: b for b in geometry["bones"]}
    rows = wheel_rows(name, vehicle, index)
    links = {side: [] for side in SIDES}
    for key, b in index.items():
        if re.fullmatch(r"trackRot[LR]\d+", key) and b.get("cubes"):
            x = position(b, index)[0]
            links["Left" if x > 0 else "Right"].append(b)
    gear = transmission(vehicle)
    physics = {"Transmission": gear}
    tracked = vehicle["EngineType"] == "Track"
    real_belt = tracked and all(links.values()) and all(len(row) >= 4 for row in rows.values()) and name not in ("markv", "cyborg_tank")
    if tracked and not real_belt:
        # SBW rejects TrackRun without a compilable link template and independent
        # guides. Use its wheeled suspension on the measured road-wheel line.
        physics["Model"] = "Wheeled"
        for row in rows.values():
            if len(row) >= 4 and name not in ("markv", "cyborg_tank"):
                row[:] = row[1:-1]
    if real_belt:
        mass = vehicle["Mass"] * 1000
        collision = next((e for e in vehicle["OBB"] if e.get("Part") == "Collision"), vehicle["OBB"][0])
        origin = collision["Position"].copy()
        origin[0] = 0
        count = min(map(len, links.values()))
        template = links["Left"][0]["cubes"][0]["size"]
        pitch = round(max(.03, template[2] / 16), 6)
        # Reserve 8% total for the two track belts, another 8% for all wheels.
        # Leave the remainder for the sprung body and articulation.
        belt_mass = round(mass * .04, 6)
        track = {
            "Model": model,
            "ChassisOrigin": origin, "MassKg": mass,
            "Track": {
                "Pitch": pitch, "PinInset": round(template[1] / 32, 6),
                "LinkCount": count, "LinkMass": round(belt_mass / count, 6),
                "Clearance": .002, "Topology": "EnvelopeBelt",
                "Envelope": {"SplitWheelRuns": True, "SolverSubsteps": 4, "SolverIterations": 20,
                             "Tension": 0, "TensionDamping": 0, "TensionTravel": 0},
                "AnimatedBelt": {},
            },
            "Terrain": {
                "BulletRamps": {"Enabled": True, "MaxClimb": 2.0, "Step": 3.0, "SpeedGraded": True},
                "WindowRadius": 14, "VerticalAbove": 8, "VerticalBelow": 10,
            },
            "Drivetrain": {"MaxSpeed": gear["MaxForwardSpeedMps"]},
        }
        physics["Tracked"] = track
        for side, row in rows.items():
            belt = links[side][0]
            wheel_mass = round(mass * .04 / len(row), 6)
            for i, wheel in enumerate(row):
                if i == 0 or i == len(row)-1:
                    wheel["Role"] = "DriveGuide" if (i == 0) == (name in FRONT_DRIVE) else "IdlerGuide"
                    # A raised guide pivot is not a ground-contact height.
                    # Only use a road-wheel estimate if the rim has no usable faces.
                    radius = rolling_radius(index[wheel["Name"]])
                    if radius is None:
                        radius = min(wheel["Radius"], median(w["Radius"] for w in row[1:-1]))
                    wheel["Radius"] = limit(radius, .08, 1.95)
            # The compiler treats each wheel as a solid cylinder, including
            # interleaved visual wheels. Leave 2% clearance between neighbours.
            for a, b in zip(row, row[1:]):
                distance = math.dist(a["Position"][1:], b["Position"][1:])
                scale = min(1, .98 * distance / (a["Radius"] + b["Radius"]))
                a["Radius"] = round(a["Radius"] * scale, 6)
                b["Radius"] = round(b["Radius"] * scale, 6)
            track[side] = {
                "LinkTemplateBone": belt["name"],
                "VisibleBonePrefix": belt["name"].rstrip("0123456789"),
                "AlignWheelsToBelt": True,
                "Wheels": [{"Bone": w["Name"], "Wrap": "Outside", "Role": w.get("Role", "Support"),
                            "Radius": w["Radius"], "HalfWidth": w["Width"], "Mass": wheel_mass}
                           for w in row],
                "BeltOrder": [w["Name"] for w in row],
                "RunMassBudgetKg": belt_mass,
            }

    wheels = [dict(Side=side, Index=i, **wheel) for side, row in rows.items() for i, wheel in enumerate(row)]
    result = {"Wheels": wheels, "Physics": physics}
    if real_belt:
        align_guides(result, index)
    return result


GROUND = {"Track", "Wheel", "WheelChair"}
AIR = {"Aircraft", "Helicopter", "AirShip"}


def landing_gear(name, vehicle):
    model = model_path(model_location(name))
    index = {}
    if model.exists():
        geometry = json.loads(model.read_text(encoding="utf-8-sig"))["minecraft:geometry"][0]
        index = {b["name"]: b for b in geometry["bones"]}
    hubs = [position(b, index) for k, b in index.items() if re.fullmatch(r"(?:wheel|tyre)[_a-z0-9]*", k, re.I)]
    points = vehicle.get("TerrainCompat", [])
    if name == "shuangweixie" and not points:
        # No historical contact markers. These three strut meshes carry
        # radial tyre segments rotated around an X-axis pivot.
        for key in ("bone13", "bone10", "bone12"):
            cube = index[key]["cubes"][0]
            x = (cube["origin"][0] + cube["size"][0] * .5) / 16
            y, z = cube["pivot"][1:]
            hub = [round(x, 7), round(y / 16, 7), round(-z / 16, 7)]
            points.append([hub[0], 0, hub[2]])
            hubs.append(hub)
    if not points:
        raise ValueError(f"{name}: missing landing gear")
    span = max(p[2] for p in points) - min(p[2] for p in points)
    skids = vehicle["EngineType"] == "Helicopter" and len(points) == 4
    wheels = []
    counts = dict.fromkeys(SIDES, 0)
    for x, y, z in points:
        # AirVehicleSpecResolver subtracts the radius from hub Y. Do not
        # place the centre itself on the authored terrain contact.
        side = "Left" if x >= 0 else "Right"
        measured = [(math.hypot(px-x, pz-z), py-y) for px, py, pz in hubs
                    if .06 <= py-y <= .75 and math.hypot(px-x, pz-z) < .18]
        radius = min(measured)[1] if measured else limit(span * .05, .16, .47)
        radius = .08 if skids else round(radius, 7)
        wheels.append({"Side": side, "Index": counts[side], "Position": [x, round(y + radius, 9), z],
                       "Radius": radius, "Width": .08 if skids else round(radius * .3, 6)})
        counts[side] += 1
    override = {}
    collision = next((e for e in vehicle.get("OBB", []) if e.get("Part") == "Collision"), None)
    if collision:
        override["ReferenceComFoot"] = collision["Position"]
    return {"Wheels": wheels, "Physics": {"Air": override}}


def format_node(node, indent):
    if isinstance(node, list) and node and isinstance(node[0], dict):
        # One station per line also keeps wheel and belt diffs readable.
        items = [json.dumps(v, ensure_ascii=False) for v in node]
        left, right = "[", "]"
    elif isinstance(node, dict) and node:
        items = [json.dumps(k) + ": " + format_node(v, indent + "  ") for k, v in node.items()]
        left, right = "{", "}"
    else:
        return json.dumps(node, ensure_ascii=False)
    gap = "\n" + indent + "  "
    return left + gap + ("," + gap).join(items) + "\n" + indent + right


def skip(text, i):
    while text[i].isspace():
        i += 1
    return i


def clean_boxes(text):
    decoder = json.JSONDecoder()
    cursor = text.index("[") + 1
    kept = []
    while text[skip(text, cursor)] != "]":
        box, end = decoder.raw_decode(text, skip(text, cursor))
        if box.get("Part") != "Collision":
            kept.append(text[cursor:end])
        cursor = skip(text, end)
        if text[cursor] == "]":
            break
        cursor += 1
    if not kept:
        # A legacy collision-only model still needs a solid body.
        return re.sub(r'("Part"\s*:\s*)"Collision"', r'\1"Body"', text)
    return "[" + ",".join(kept) + text[end:]


def migrate(name, text):
    vehicle = json.loads(text)
    engine = vehicle.get("EngineType")
    additions = {}
    if engine in GROUND | AIR and not (vehicle.get("Wheels") and "Physics" in vehicle):
        if "Physics" in vehicle or "Wheels" in vehicle:
            raise ValueError(f"{name}: partial physics data, refusing to overwrite")
        additions = (running_gear if engine in GROUND else landing_gear)(name, vehicle)
    collision = any(box.get("Part") == "Collision" for box in vehicle.get("OBB", []))
    if not additions and not collision and not ("TerrainCompat" in vehicle or "TerrainCompatRotateRate" in vehicle):
        return text
    # Retain original formatting for all other fields including custom data.
    decoder = json.JSONDecoder()
    cursor = text.index("{") + 1
    kept = []
    while text[skip(text, cursor)] != "}":
        key, j = decoder.raw_decode(text, skip(text, cursor))
        start = skip(text, skip(text, j) + 1)
        _, end = decoder.raw_decode(text, start)
        if key not in ("TerrainCompat", "TerrainCompatRotateRate"):
            value = text[start:end]
            if key == "OBB" and collision:
                value = clean_boxes(value)
            kept.append(text[cursor:start] + value)
        cursor = skip(text, end)
        if text[cursor] == "}":
            break
        cursor += 1
    newline = "\r\n" if "\r\n" in text else "\n"
    for key, value in additions.items():
        kept.append(newline + '  "' + key + '": ' + format_node(value, "  ").replace("\n", newline))
    return text[:text.index("{")+1] + ",".join(kept) + text[end:]


def validate(name, before, vehicle):
    forbidden = {"Model", "Models", "Animation", "UpStep", "RotateOffsetHeight", "InertiaRotateRate",
                 "EngineAudio", "OverlayTexture", "TurretPos", "BarrelPos", "TurretCustomPitch"}
    stale = forbidden.intersection(vehicle)
    if stale:
        raise ValueError(f"{name}: migrate outdated server keys first: {sorted(stale)}. "
                         "Keep rendering in the client manifest and audio under EngineInfo.EngineAudio.")
    if isinstance(vehicle.get("EngineInfo"), dict) and "SeatOverlays" in vehicle["EngineInfo"]:
        raise ValueError(f"{name}: move EngineInfo.SeatOverlays to each seat's OverlayTexture")
    if "ParticleType" in vehicle.get("DestroyInfo", {}):
        raise ValueError(f"{name}: DestroyInfo.ParticleType is unsupported by SBW 0.8.10")
    old_weapon_keys = {"RecoilTime", "ShootAnimationTime", "BoundBonesPitch", "BoundBonesYaw",
                       "IsArmorPiercingProjectile", "IsHighExplosiveProjectile"}
    for key, weapon in vehicle.get("Weapons", {}).items():
        if stale := old_weapon_keys.intersection(weapon):
            raise ValueError(f"{name}: migrate outdated {key} keys first: {sorted(stale)}")
    model = model_path(model_location(name))
    if not model.is_file():
        raise ValueError(f"{name}: missing model {model}")
    other = lambda data: {k: v for k, v in data.items() if k not in ("Wheels", "Physics", "OBB", "TerrainCompat", "TerrainCompatRotateRate")}
    if other(vehicle) != other(before) or "TerrainCompat" in vehicle or "TerrainCompatRotateRate" in vehicle:
        raise ValueError(f"{name}: invalid migration")
    boxes = [b for b in before.get("OBB", []) if b.get("Part") != "Collision"]
    if not boxes:
        boxes = [dict(b, Part="Body") for b in before.get("OBB", [])]
    if boxes != vehicle.get("OBB", []):
        raise ValueError(f"{name}: collision boxes changed")
    engine = vehicle.get("EngineType")
    if engine not in GROUND | AIR:
        return
    wheels = vehicle["Wheels"]
    if not wheels or any(w["Radius"] <= 0 or w["Width"] <= 0 for w in wheels):
        raise ValueError(f"{name}: invalid wheel dimensions")
    for side in SIDES:
        row = [w for w in wheels if w["Side"] == side]
        if len(row) < (2 if engine in GROUND else 0) or [w["Index"] for w in row] != list(range(len(row))):
            raise ValueError(f"{name}: invalid {side} index sequence")
    if engine in AIR:
        if "TerrainCompat" in before:
            for point, wheel in zip(before["TerrainCompat"], wheels, strict=True):
                x, y, z = wheel["Position"]
                if math.dist(point, (x, y-wheel["Radius"], z)) > 1e-6:
                    raise ValueError(f"{name}: landing point changed")
    else:
        if track := vehicle["Physics"].get("Tracked"):
            expected = {w["Name"]: w["Radius"] for w in wheels}
            actual = {w["Bone"]: w["Radius"] for side in SIDES for w in track[side]["Wheels"]}
            if actual != expected:
                raise ValueError(f"{name}: wheel radii differ between Wheels and Physics.Tracked")
            if "Terrain" not in track:
                raise ValueError(f"{name}: missing Physics.Tracked.Terrain")
            geometry = model_path(track["Model"])
            bones = json.loads(geometry.read_text(encoding="utf-8-sig"))["minecraft:geometry"][0]["bones"]
            check = deepcopy({"Wheels": wheels, "Physics": vehicle["Physics"]})
            align_guides(check, {b["name"]: b for b in bones})
            if check["Wheels"] != wheels or check["Physics"] != vehicle["Physics"]:
                raise ValueError(f"{name}: guide radius exceeds mesh bounds or guide carries ground load")
        config = vehicle["Physics"]["Transmission"]
        if config != transmission(vehicle):
            raise ValueError(f"{name}: transmission no longer matches EngineInfo.EngineAudio or speed rates")
        for key in ("ForwardGears", "ReverseGears"):
            ratios = config.get(key, [1])
            if not ratios or min(ratios) <= 0 or any(a <= b for a, b in zip(ratios, ratios[1:])):
                raise ValueError(f"{name}: invalid {key}")


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    mode = parser.add_mutually_exclusive_group()
    mode.add_argument("--write", action="store_true", help="update vehicle JSON in place")
    mode.add_argument("--output", type=Path, help="write a complete preview to this folder")
    args = parser.parse_args()
    if args.output:
        args.output.mkdir(parents=True, exist_ok=True)
    count = changed = 0
    for path in sorted(VEHICLES.glob("*.json")):
        old = path.read_bytes()
        text = old.decode("utf-8-sig")
        new = migrate(path.stem, text)
        validate(path.stem, json.loads(text), json.loads(new))
        count += 1
        changed += new != text
        payload = new.encode("utf-8-sig" if old.startswith(b"\xef\xbb\xbf") else "utf-8")
        if args.output:
            (args.output / path.name).write_bytes(payload)
        elif args.write and new != text:
            if path.read_bytes() != old:
                raise ValueError(f"{path}: input changed during generation")
            path.write_bytes(payload)
    print(f"Validated {count} vehicles, {changed} migrations" + (" written" if args.write else ""))
    if not count or (changed and not args.write and not args.output):
        raise SystemExit(1)


if __name__ == "__main__":
    main()

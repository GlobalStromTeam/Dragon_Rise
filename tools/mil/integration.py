"""Generate SBW 03cec170 data after all mesh pivots have been finalized."""

import json

from mesh import ASSETS, DATA, ROOT, dump

from build import SIDES, aircraft


def config(m):
    name = m.name
    big = name == "mi8"
    ns = "dragonrise_reforge:"
    vid = ns + name
    model = {
        "Model": ns + f"models/bedrock/vehicle/{name}.geo.json",
        "Texture": ns + f"textures/entity/{name}.png",
    }
    dump(ASSETS / f"sbw/vehicles/{name}.json", {"ID": vid, "Model": model, "Models": [model]})
    sbw = ROOT / ".gradle/sbw-update/03cec170/src/main/resources/data/superbwarfare/sbw/vehicles"
    base = json.loads((sbw / "mi_28.json").read_text(encoding="utf-8"))
    fields = [
        "MaxHealth",
        "MaxEnergy",
        "DamageModifiers",
        "EngineType",
        "EngineInfo",
        "EngineSound",
        "Type",
        "HudType",
    ]
    vehicle = dict(ID=vid, **{k: base[k] for k in fields})
    vehicle["EngineInfo"].update(
        Speed=0.895 if big else 0.71,
        PitchSpeed=0.64 if big else 0.58,
        RollSpeed=0.62 if big else 0.55,
        YawSpeed=0.7 if big else 0.65,
    )
    boxes = []

    def box(x, y, z, w, h, l, **params):
        boxes.append(dict(Position=[x, y, -z], Size=[w, h, l], **params))

    if big:
        box(0, 2.052, -5.184, 0.726, 0.537, 0.366)
        box(0, 2.176, -4.441, 1.071, 0.814, 0.421)
        box(0, 2.18, -3.3, 1.225, 0.998, 0.808)
        box(0, 1.011, -1.88, 1.321, 0.149, 0.76)
        box(0, 3.132, -1.88, 1.339, 0.163, 0.76)
        box(0, 2.117, 0.8, 1.33, 1.133, 1.92)
        box(0, 2.244, 3.26, 1.04, 0.961, 0.579)
        box(0, 2.617, 4.174, 0.734, 0.611, 0.484)
        box(0, 3.663, -1.187, 0.967, 0.493, 2.305, Part="MainEngine")
        for s in SIDES:
            box(s * 1.546, 1.2, 0.56, 0.258, 0.283, 1.535)
    else:
        # Round piston cowl, raised flight deck, low observation bay and aft clamshell doors.
        box(0, 2.062, -3.736, 0.503, 0.474, 0.269, Part="MainEngine")
        box(0, 2.153, -3.028, 0.793, 0.816, 0.447, Part="MainEngine")
        box(0, 2.107, -2.041, 0.956, 0.947, 0.543)
        box(0, 3.45, -1.092, 0.746, 0.523, 0.791)
        box(0, 3.231, 0.538, 0.715, 0.499, 0.844)
        box(0, 0.879, -1.631, 0.361, 0.369, 1.024)
        box(0, 1.883, -0.295, 1.009, 0.916, 1.204)
        box(-0.121, 1.815, 1.588, 0.855, 0.953, 0.68)
        box(0, 1.921, 2.777, 0.917, 1.102, 0.518)
        box(0, 2.137, 3.758, 0.563, 0.739, 0.464)
    box(0, 2.874 if big else 2.68, 5.76, 0.442, 0.467, 1.43)
    box(0, 2.701 if big else 2.519, 8.312, 0.333, 0.342, 1.141)
    box(0, 2.582 if big else 2.435, 10.595, 0.247, 0.268, 1.15)
    box(0, 3.287 if big else 3.069, 12.098, 0.172, 0.933, 0.301, CustomRotate=[-36, 0, 0])
    vehicle.update(
        Mass=11.1 if big else 7.3,
        PassengerRenderScale=0.78 if big else 0.716,
        AllowFreeCam=True,
        HasDecoy=False,
        SmokeDecoy=False,
        HUDColor="0xFFC700",
        DestroyInfo={"ExplosionDamage": 400, "ExplosionRadius": 11, "CrashPassengers": True},
        VehicleIcon=ns + f"textures/vehicle_icon/{name}_icon.png",
        ContainerIcon=ns + "textures/gui/vehicle/type/ussr_aircraft.png",
        Seats=m.seats,
        Wheels=m.wheels,
        Physics={"Air": {"ReferenceComFoot": [0, 2.34 if big else 2.19, 0.27]}},
        OBB=boxes,
    )
    if big:
        gun = json.loads((sbw / "bmp_2.json").read_text(encoding="utf-8"))["Weapons"]["@MG"]
        sound = json.loads((DATA / "sbw/vehicles/t72b3.json").read_text(encoding="utf-8"))["Weapons"][
            "MachineGun"
        ]["SoundInfo"]
        vehicle.update(Weapons={}, Turrets=[])
        for station, yaw in [("left", 90), ("right", -90)]:
            vehicle["Turrets"].append(
                {
                    "Id": station,
                    "YawBone": "turret_" + station + "_yaw",
                    "PitchBone": "turret_" + station + "_pitch",
                    "DefaultBarrelDirection": [0, yaw],
                    "TurretYawRange": [-56, 56],
                    "BarrelPitchRange": [-42, 23],
                    "TurnSpeed": [4.5, 4.5],
                    "Stabilized": False,
                    "StabilizerType": "None",
                    "HasTurnSounds": False,
                }
            )
            weapon = gun.copy()
            weapon.update(
                Name=ns + "pkm_" + station,
                SoundInfo=sound,
                Magazine=100,
                EmptyReloadTime=160,
                RPM=650,
                Velocity=20.625,
                ShootPos={
                    "Positions": ["dummy_dr_" + station + "_muzzle"],
                    "Directions": ["Barrel:" + station],
                },
            )
            vehicle["Weapons"]["PKM_" + station] = weapon
            frame = "Barrel:" + station
            box(
                0,
                0,
                -0.098,
                0.093,
                0.092,
                0.528,
                Part="Turret",
                Turret=station,
                Transform=frame,
                Rotation=frame,
            )
    dump(DATA / f"sbw/vehicles/{name}.json", vehicle)
    inputs = [
        ("10" if big else "7") + " #forge:storage_blocks/steel",
        "2 superbwarfare:medium_battery_pack",
        "superbwarfare:large_propeller",
        "superbwarfare:propeller",
        ("2 " if big else "") + "superbwarfare:large_motor",
        "2 minecraft:chest",
        "2 superbwarfare:armor_plate",
    ]
    if big:
        inputs.append("2 superbwarfare:light_armament_module")
    dump(
        DATA / f"recipes/{name}.json",
        {
            "type": "superbwarfare:vehicle_assembling",
            "category": "aircraft",
            "inputs": inputs,
            "result": {"entity": vid},
        },
    )
    lootdir = ROOT / "src/generated/resources/data/dragonrise_reforge/sbw/loot"
    loot = json.loads((lootdir / "uh60.json").read_text(encoding="utf-8"))
    loot["ID"] = vid
    for pool in loot["Pools"]:
        for e in pool["Entries"]:
            if e["Name"] == "superbwarfare:steel_block":
                e["Count"] = 4 if big else 3
    dump(lootdir / (name + ".json"), loot)


if __name__ == "__main__":
    for big in (False, True):
        config(aircraft(big))

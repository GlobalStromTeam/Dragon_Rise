"""Optional Blender step. Extract and simplify the supplied Mi-4AV OBJ into the editable shell template.
Run blender -b --factory-startup --python-exit-code 1 -P tools/mil/prepare_hound.py -- <obj path>.
"""

import json
import sys
from collections import defaultdict
from pathlib import Path

import bmesh
import bpy

ROOT = Path(__file__).resolve().parents[2]
path = (
    Path(sys.argv[sys.argv.index("--") + 1])
    if "--" in sys.argv
    else next((ROOT / "build/mil/4AV").glob("*.obj"))
)


def read():
    points = []
    batches = defaultdict(list)
    name = mat = ""
    for line in path.open(encoding="utf8"):
        if line.startswith("v "):
            x, y, z = map(float, line.split()[1:4])
            points.append((x, round(y + 2, 6), -z))
        elif line.startswith("o "):
            name = line.split("#")[-1].strip()
        elif line.startswith("usemtl "):
            mat = line.split()[1][:4]
        elif line.startswith("f ") and name.startswith(
            ("fuse_", "radiator_", "door_", "blister1_", "blister2_", "tail_", "elevator_")
        ):
            f = [points[int(v.split("/")[0]) - 1] for v in line.split()[1:]]
            batches[name, mat].append(f)
    return batches


def islands(faces):
    roots = list(range(len(faces)))

    def find(i):
        while roots[i] != i:
            roots[i] = roots[roots[i]]
            i = roots[i]
        return i

    seen = {}
    for i, face in enumerate(faces):
        for v in face:
            j = seen.setdefault(v, i)
            a, b = find(i), find(j)
            roots[max(a, b)] = min(a, b)
    groups = defaultdict(list)
    for i, face in enumerate(faces):
        groups[find(i)].append(face)
    return sorted(groups.values(), key=len, reverse=True)


def select():
    for (name, mat), faces in read().items():
        if mat == "1bcc":
            if name.startswith("tail_"):
                continue
            for group in islands(faces):
                _, y, z = group[0][0]
                # Keep only the exterior lens of the nose light.
                if len(group) == 49 and z < -3.8:
                    continue
                if y > 2.7:
                    label = "Canopy"
                elif y < 1.4:
                    label = "Chin windows"
                elif z < -3:
                    label = "Light lenses"
                else:
                    label = "Portholes"
                yield label, group
        if mat == "eccf":
            yield "Cowl screens", faces
        if mat != "0622":
            continue
        groups = islands(faces)
        if name == "fuse_23":
            assert len(groups[0]) == 13346, "Expected the Mi-4AV airframe"
            yield "Mi-4 monocoque", groups[0]
            for i in (6, 7, 16, 17):
                yield "Engine ducts", groups[i]
        elif name.startswith("blister"):
            yield (
                "Sliding canopy",
                max(groups, key=lambda f: max(p[1] for t in f for p in t) - min(p[1] for t in f for p in t)),
            )
        elif name.startswith("door_"):
            yield "Clamshells", faces
        elif name.startswith("radiator_"):
            yield "Cooling gills", faces
        elif name.startswith("tail_"):
            yield "Tail boom and fin", groups[0]
            for group in groups[1:]:
                if min(p[1] for f in group for p in f) < 1.6:
                    yield "Tail bumper", group
        elif name.startswith("elevator"):
            yield "Stabilizers", faces


def bake():
    pts = {}
    polys = []
    labels = []
    palette = []
    for name, faces in select():
        if name not in palette:
            palette.append(name)
        for face in faces:
            idx = [pts.setdefault(p, len(pts)) for p in face]
            if len(set(idx)) != len(idx):
                continue
            polys.append(idx)
            labels.append(palette.index(name))
    base = bpy.data.meshes.new("source")
    base.from_pydata(list(pts), [], polys)
    for name in palette:
        base.materials.append(bpy.data.materials.new(name))
    base.polygons.foreach_set("material_index", labels)
    bm = bmesh.new()
    bm.from_mesh(base)
    bmesh.ops.remove_doubles(bm, verts=list(bm.verts), dist=0.00025)
    bmesh.ops.dissolve_degenerate(bm, edges=list(bm.edges), dist=0.0001)
    bm.to_mesh(base)
    bm.free()
    obj = bpy.data.objects.new("Mi4AV", base)
    bpy.context.scene.collection.objects.link(obj)
    dec = obj.modifiers.new("Broad facets", "DECIMATE")
    dec.ratio = 0.215
    dec.use_collapse_triangulate = True
    dec.use_symmetry = True
    dec.symmetry_axis = "X"
    obj_eval = obj.evaluated_get(bpy.context.evaluated_depsgraph_get())
    mesh = obj_eval.to_mesh()
    mesh.calc_loop_triangles()
    dest = defaultdict(list)
    for f in mesh.loop_triangles:
        if f.area < 1e-7:
            continue
        dest[palette[f.material_index]].append(list(f.vertices))
    output = {"vertices": [[round(v, 5) for v in point.co] for point in mesh.vertices], "groups": dest}
    print("Mi-4AV", len(polys), "->", sum(map(len, dest.values())), {k: len(v) for k, v in dest.items()})
    (ROOT / "art/mil/mi4_shell.json").write_text(
        json.dumps(output, separators=(",", ":")) + "\n", encoding="utf8"
    )
    obj_eval.to_mesh_clear()


bake()

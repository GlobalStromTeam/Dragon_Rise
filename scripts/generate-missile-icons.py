"""Render missile and aerial bomb HUD sprites from the mod's textured models."""
import argparse
import io
import json
import zipfile
from functools import cache
from pathlib import Path

import numpy as np
from PIL import Image, ImageDraw, ImageFont

ROOT = Path("src/main/resources/assets/dragonrise_reforge")
ICONS = ROOT / "textures/overlay/vehicle/weapon/icons"
REPORT = Path("build/reports/modern-vehicle-hud")
SS = 4

# Relative PNG stem | printed designation | textured in-game model | weapon Name keys.
# An asterisk denotes the existing Superb Warfare projectile asset.
CATALOG = """
missile_aim9|AIM-9|aim9|aim9
missile_aim54|AIM-54|aim54|aim54
missile_aim120|AIM-120|aim120|aim120
missile_agm65|AGM-65|agm65|agm65 weapon.superbwarfare.agm_65_missile_entity
missile_dyh|AGM-114|agm114|dyh dyh_ground
missile_dyh_ac130|AGM-114|ac130_missile|
missile_dyh_ec665|AGM-114|ec665_atgm|
missile_akd10|AKD-10|akd10|akd10
missile_ba11|LJ-11|lj11|ba11_1 ba11_2
missile_yj88c|KD-88|kd_88a|yj88c
missile_kd88a|KD-88A|kd_88a|kd88a
missile_pl_8|PL-8|pl_10|pl8
missile_pl10|PL-10|pl_10|pl10
missile_pl12|PL-12|pl_12|pl12
missile_pl15|PL-15|pl_15|pl15 pl_15
missile_ty90|TY-90|ty90|ty90
missile_r60|R-60|r60|r60
missile_r73|R-73|r_73|r73
missile_r77|R-77|r_77|r77
missile_r550|R550|r550|r550
missile_magic2|Magic 2|refaleaa/missile1|mgi2
missile_mica|MICA|refaleaa/MICA-1|mica
missile_kh25|Kh-25|kh25|kh25
missile_kh29|Kh-29|kh_29|kh29
missile_kh39|Kh-39|*kh_39|mi24v_asm_entity mi24v_asm_ground
missile_9m336|9M336|*ru_9m336_missile|mi24v_aam
missile_9m311|9M311|tunguska/barrel:12+bone12|missile_9m311
missile_9m37|9M37|akm/missile1|missile_9m37
missile_fb10|FB-10|625e/missile1|missile_fb10
missile_mistral|Mistral|*ru_9m336_missile|mistral
missile_roland|Roland|flarakpz1/barrel2|roland
missile_fim92|FIM-92|l1a2/missile1|weapon.superbwarfare.fim_92_missile
missile_9m113|9M113|btr90/move_missileRack:0+move_missileCover1|9m113 weapon.superbwarfare.9m113_missile
missile_9m114|9M114|mi24v/missile:0,1,2|mi24v_atgm
missile_9m120|9M120|bmpt72/missile1|weapon.superbwarfare.9m120_missile
missile_9m127|9M127|ka50/bone18:0|9m127
missile_9m133|9M133|9m133/move_missile|9m133
missile_hj73c|HJ-73C|zbl08/move_missile3|hj73c
missile_hj73c_zsl92b|HJ-73C|zsl92b/move_missile_loaded|
missile_hj8|HJ-8|hj8/move_missile|hj8
missile_milan_f1|MILAN F1|milan_f1/move_missile|milan_f1
missile_tow|BGM-71 TOW|m3a3/tow:2,6|tow
missile_tow_humvee|BGM-71 TOW|humveetow/missile|weapon.superbwarfare.tow_missile
missile_tow_top|TOW TOP|m3a3/tow:2,6|tow_top_attack
missile_spike-lr|Spike-LR|puma/move_spike_0|spike_lr_entity spike_lr_point
missile_spike_cv90|Spike-LR|cv90/missile1|
missile_aasm|AASM|aasm|aasm aasmg
ls_6|LS-6|ls_6|ls_6
ls_6_ir|LS-6 IR|ls_6_ir|ls_6_ir
bomb_gb_250|GB-250|gb_250|gb_250
bomb_gb_500|GB-500|gb_500|gb_500 airbomb500kg 500kg
bomb_gbu_12|GBU-12|gbu_12|gbu12
bomb_gbu_24|GBU-24|gbu_24|gbu24
bomb_jdam_er|JDAM-ER|jdam_er|jdam_er
bomb_fab_500|FAB-500|fab500|fab500
bomb_sd905|SD-905|sd905_bomb|
bomb_mk_82|Mk 82|*mk_82|
"""

# BedrockGeometryBaker reflects X before indexing BedrockCube.VERTEX_ORDER.
# These are its UV corners back in the original geo coordinate system.
FACES = {
    "west": ((1,1,0),(1,1,1),(1,0,0),(1,0,0)),
    "east": ((0,1,1),(0,1,0),(0,0,1),(-1,0,0)),
    "up": ((0,1,1),(1,1,1),(0,1,0),(0,1,0)),
    "down": ((0,0,0),(1,0,0),(0,0,1),(0,-1,0)),
    "north": ((0,1,0),(1,1,0),(0,0,0),(0,0,-1)),
    "south": ((1,1,1),(0,1,1),(1,0,1),(0,0,1)),
}


def transform(node):
    angles = np.radians(node.get("rotation", [0, 0, 0])) * [-1, 1, -1]
    cx, cy, cz = np.cos(angles)
    sx, sy, sz = np.sin(angles)
    rx = np.array([[1,0,0],[0,cx,-sx],[0,sx,cx]])
    ry = np.array([[cy,0,sy],[0,1,0],[-sy,0,cy]])
    rz = np.array([[cz,-sz,0],[sz,cz,0],[0,0,1]])
    matrix = np.eye(4)
    rotation = rz @ ry @ rx
    pivot = np.array(node.get("pivot", [0, 0, 0]))
    matrix[:3,:3] = rotation
    matrix[:3,3] = pivot - rotation @ pivot
    return matrix


def face_uvs(cube, mirror):
    uv = cube["uv"]
    if isinstance(uv, dict):
        return uv
    u, v = uv
    x, y, z = np.floor(cube["size"])
    layout = {
        "east": (u, v+z, z, y), "north": (u+z, v+z, x, y),
        "west": (u+z+x, v+z, z, y), "south": (u+2*z+x, v+z, x, y),
        "up": (u+z, v, x, z), "down": (u+z+x, v+z, x, -z),
    }
    if mirror:
        layout["west"], layout["east"] = layout["east"], layout["west"]
    return {k: {"uv": (u+w if mirror else u,v), "uv_size": (-w if mirror else w,h)}
            for k,(u,v,w,h) in layout.items()}


def visible_faces(geometry, selection=None):
    bones = {b["name"]: b for b in geometry["bones"]}
    view = transform({"rotation":[0,0,14]})
    desc = geometry["description"]
    atlas_size = np.array([desc["texture_width"],desc["texture_height"]])

    @cache
    def world(name):
        if name is None:
            return np.eye(4)
        bone = bones[name]
        parent = world(bone.get("parent"))
        if parent is None or name.lower().startswith("flare"):
            return None
        return parent @ transform(bone)

    for name, bone in bones.items():
        if selection is not None and name not in selection:
            continue
        matrix = world(name)
        if matrix is None:
            continue
        matrix = view @ matrix
        mesh = bone.get("poly_mesh")
        if mesh:
            positions = np.asarray(mesh["positions"]) @ matrix[:3,:3].T + matrix[:3,3]
            uvs = np.array(mesh["uvs"],dtype=float)
            if mesh.get("normalized_uvs"):
                uvs *= atlas_size
            uvs[:,1] = atlas_size[1] - uvs[:,1]
            for polygon in mesh["polys"]:
                for i in range(1,len(polygon)-1):
                    indices = np.array([polygon[0],polygon[i],polygon[i+1]])
                    points = positions[indices[:,0]]
                    normal = np.cross(points[1]-points[0],points[2]-points[0])
                    if abs(normal[0]) > 1e-8:
                        normal *= -np.sign(normal[0])/np.linalg.norm(normal)
                        yield points, normal, uvs[indices[:,2]], True
        for index,cube in enumerate(bone.get("cubes", [])):
            if selection is not None and selection[name] is not None and index not in selection[name]:
                continue
            pose = matrix @ transform(cube)
            inflate = cube.get("inflate", bone.get("inflate", 0))
            size = np.asarray(cube["size"]) + 2*inflate
            origin = np.asarray(cube["origin"]) - inflate
            for face, uv in face_uvs(cube, cube.get("mirror", bone.get("mirror", False))).items():
                if isinstance(cube["uv"],dict) and 0 in uv["uv_size"]:
                    continue
                a, b, c, normal = FACES[face]
                normal = pose[:3,:3] @ normal
                if normal[0] < -1e-7:
                    points = (np.array([a,b,c])*size + origin) @ pose[:3,:3].T + pose[:3,3]
                    st = np.array([[0,0],[1,0],[0,1]])
                    for _ in range(int(uv.get("uv_rotation",0))%360//90):
                        st = np.column_stack([st[:,1],1-st[:,0]])
                    yield points, normal, st*uv["uv_size"]+uv["uv"], False


def body_image(geometry, atlas, selection=None):
    faces = list(visible_faces(geometry,selection))
    if selection:
        # A parked launcher can be elevated. Level the longest longitudinal
        # edge in projection, keeping the vehicle's forward direction on the left.
        edges = [edge[[2,1]] for p,_,_,tri in faces if not tri for edge in p[1:]-p[0]]
        axis = max((e for e in edges if abs(e[0])>abs(e[1])),key=np.linalg.norm)
        axis = axis*np.sign(axis[0])/np.linalg.norm(axis)
        c,s = axis
        level = np.array([[1,0,0],[0,c,-s],[0,s,c]])
        faces = [(p @ level.T, level @ n, uv, tri) for p,n,uv,tri in faces]
    corners = np.concatenate([p if tri else np.vstack((p,p[1]+p[2]-p[0])) for p,_,_,tri in faces])
    left, bottom = corners[:,[2,1]].min(axis=0)
    right, top = corners[:,[2,1]].max(axis=0)
    scale = min(140/(right-left), 34/(top-bottom)) * SS
    width, height = np.ceil(np.array([right-left,top-bottom])*scale).astype(int)+2
    depth = np.full((height,width), np.inf)
    pixels = np.zeros((height,width,4), np.uint8)
    desc = geometry["description"]
    uv_scale = np.array(atlas.size) / [desc["texture_width"], desc["texture_height"]]
    lum = np.asarray(atlas.convert("L"))
    alpha = np.asarray(atlas.getchannel("A"))
    for points, normal, texcoords, triangle in faces:
        uv_points = (points[:,[2,1]]-[left,top])*[scale,-scale]+1
        p,u,v = uv_points
        basis = np.column_stack([u-p,v-p])
        if abs(np.linalg.det(basis)) < 1e-8:
            continue
        quad = np.vstack([p,u,v,u+v-p])
        x0,y0 = np.maximum(0,np.floor(quad.min(axis=0)).astype(int))
        x1,y1 = np.minimum([width,height],np.ceil(quad.max(axis=0)).astype(int))
        ys,xs = np.mgrid[y0:y1,x0:x1]
        st = (np.stack([xs,ys],axis=-1)+.5-p) @ np.linalg.inv(basis).T
        inside = np.all((st>=0)&(st<1),axis=-1)
        if triangle:
            inside &= st[:,:,0]+st[:,:,1]<=1
        coords = st[inside]
        x,y = xs[inside],ys[inside]
        z = points[0,0] + coords @ (points[1:,0]-points[0,0])
        uv = (texcoords[0] + coords @ (texcoords[1:]-texcoords[0]))*uv_scale
        ix,iy = np.clip(np.floor(uv).astype(int),0,np.array(atlas.size)-1).T
        keep = (alpha[iy,ix]>0)&(z<depth[y,x])
        x,y,ix,iy = x[keep],y[keep],ix[keep],iy[keep]
        depth[y,x] = z[keep]
        shade = np.clip((109+.54*lum[iy,ix])*(.91+.12*normal[1]),0,239)
        pixels[y,x,:3] = shade[:,None]
        pixels[y,x,3] = alpha[iy,ix]
    image = Image.fromarray(pixels)
    if not image.getbbox():
        raise ValueError("Empty model projection")
    return image.crop(image.getbbox())


def compose(body, label, font):
    image = Image.new("RGBA",(300,64))
    scale = min(128/body.width, 28/body.height)
    body = body.resize((round(body.width*scale),round(body.height*scale)),Image.Resampling.BOX)
    left = 102-body.width//2
    image.alpha_composite(body,(left,27-body.height//2))
    mask = Image.new("L",(1000,120))
    ImageDraw.Draw(mask).text((0,0),label,font=font,fill=255,anchor="lt")
    mask = mask.crop(mask.getbbox())
    mask = mask.resize(tuple(round(n/SS) for n in mask.size),Image.Resampling.BOX)
    lettering = Image.new("RGBA",mask.size,(235,235,235))
    lettering.putalpha(mask)
    image.alpha_composite(lettering,(left+body.width-mask.width,60-mask.height))
    return image


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--font",default="C:/Windows/Fonts/Deng.ttf")
    parser.add_argument("--jar",type=Path)
    args = parser.parse_args()
    font = ImageFont.truetype(args.font,20*SS)
    entries = [line.split("|") for line in CATALOG.strip().splitlines()]
    mapping = {}
    REPORT.mkdir(parents=True,exist_ok=True)
    preview = Image.new("RGB",(4*192,((len(entries)+3)//4)*70),(35,39,45))
    with zipfile.ZipFile(args.jar or next(Path("libs").glob("superbwarfare-*.jar"))) as jar:
        @cache
        def render(model):
            if "/" in model:
                vehicle, parts = model.split("/")
                cfg = json.loads((ROOT/f"sbw/vehicles/{vehicle}.json").read_bytes())
                asset = cfg.get("Models",[cfg.get("Model")])[0]
                geo = json.loads((ROOT/asset["Model"].split(":")[1]).read_bytes())["minecraft:geometry"][0]
                atlas = Image.open(ROOT/asset["Texture"].split(":")[1]).convert("RGBA")
                bones = {b["name"]:b for b in geo["bones"]}
                selection = {}
                for part in parts.split("+"):
                    name,_,indices = part.partition(":")
                    if indices:
                        selection[name] = [int(i) for i in indices.split(",")]
                        assert max(selection[name]) < len(bones[name]["cubes"])
                    else:
                        assert name in bones
                        for key in bones:
                            ancestor = key
                            while ancestor and ancestor != name:
                                ancestor = bones[ancestor].get("parent")
                            if ancestor == name:
                                selection[key] = None
                return body_image(geo,atlas,selection)
            name = model.lstrip("*")
            def resource(folder,ext):
                rel = f"{folder}/bedrock/projectile/{name}.{ext}"
                if model.startswith("*"):
                    return jar.read("assets/superbwarfare/"+rel)
                return (ROOT/rel).read_bytes()
            geometry = json.loads(resource("models","geo.json"))["minecraft:geometry"][0]
            atlas = Image.open(io.BytesIO(resource("textures","png"))).convert("RGBA")
            return body_image(geometry,atlas)

        for i,(stem,label,model,names) in enumerate(entries):
            path = ICONS/(stem+".png")
            if model == "r60" and path.is_file():
                image = Image.open(path).convert("RGBA")  # Keep the approved master.
            else:
                image = compose(render(model),label,font)
                image.save(path)
            preview.paste(image,(i%4*192-8,i//4*70),image)
            for name in names.split():
                key = name if name.startswith("weapon.") else "dragonrise_reforge:"+name
                if key in mapping:
                    raise ValueError(key)
                mapping[key] = "dragonrise_reforge:textures/overlay/vehicle/weapon/icons/"+stem+".png"
    preview.save(REPORT/"missile-icons.png")
    (REPORT/"missile-icons.json").write_text(json.dumps(mapping,indent=2),encoding="utf-8")
    print(f"{len(entries)} sprites, {len(mapping)} name keys")


if __name__ == "__main__":
    main()

package com.redabysslucia.dragonrise_reforge.datagen;

import com.github.mcmodderanchor.simplebedrockmodel.v1.common.resource.GsonUtil;
import com.github.mcmodderanchor.simplebedrockmodel.v1.common.resource.pojo.BedrockModelPOJO;
import com.github.mcmodderanchor.simplebedrockmodel.v2.common.model.baked.BakedBedrockModel;
import com.github.mcmodderanchor.simplebedrockmodel.v2.common.model.baked.BakedQuadData;
import com.github.mcmodderanchor.simplebedrockmodel.v2.common.model.baked.BakerOptions;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;
import org.joml.Vector3f;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Objects;
import java.util.Set;

/** Gradle 离线工具。始终从原稿烘焙，只在输出目录写入结果。 */
public final class VehicleModelGenerator {
    private static final BakerOptions OPTIONS = BakerOptions.defaults().withPreservedBoneRegexes(Set.of(".*"));
    // SBM 的 Direction 顺序。模型坐标与烘焙坐标的 X 轴相反。
    private static final String[] SIDES = {"down", "up", "north", "south", "west", "east"};
    private static final int[] AXES = {1, 1, 2, 2, 0, 0};

    public static void main(String[] args) throws IOException {
        Path source = Path.of(args[0]).toAbsolutePath().normalize();
        Path output = Path.of(args[1]).toAbsolutePath().normalize();
        if (source.startsWith(output) || output.startsWith(source))
            throw new IllegalArgumentException("Output must be separate from source");
        Files.createDirectories(output);
        try (var files = Files.walk(output)) {
            for (Path old : files.filter(VehicleModelGenerator::isModel).toList()) {
                if (!Files.exists(source.resolve(output.relativize(old)))) Files.delete(old);
            }
        }
        int checked = 0, changed = 0, moved = 0;
        try (var files = Files.walk(source)) {
            for (Path file : files.filter(VehicleModelGenerator::isModel).sorted().toList()) {
                Path target = output.resolve(source.relativize(file));
                try {
                    String original = Files.readString(file);
                    JsonObject model = JsonParser.parseString(original).getAsJsonObject();
                    int count = generate(model);
                    checked++;
                    if (count > 0) changed++;
                    moved += count;
                    Files.createDirectories(target.getParent());
                    Files.writeString(target, count == 0 ? original : model.toString());
                } catch (RuntimeException e) {
                    throw new IllegalStateException("Cannot generate " + file, e);
                }
            }
        }
        System.out.printf("Vehicle models checked: %d, changed: %d, faces separated: %d%n", checked, changed, moved);
    }

    private static boolean isModel(Path file) {
        return Files.isRegularFile(file) && file.toString().endsWith(".geo.json");
    }

    private static BakedBedrockModel bake(JsonObject model) {
        return BakedBedrockModel.bake(GsonUtil.CLIENT_GSON.fromJson(model, BedrockModelPOJO.class), OPTIONS);
    }

    public static int generate(JsonObject model) {
        var geometry = model.getAsJsonArray("minecraft:geometry");
        if (geometry.size() != 1) throw new IllegalArgumentException("Expected one SBM geometry");
        var geo = geometry.get(0).getAsJsonObject();
        var description = geo.getAsJsonObject("description");
        var bones = new HashMap<String, JsonObject>();
        for (var entry : geo.getAsJsonArray("bones")) {
            var bone = entry.getAsJsonObject();
            String name = bone.get("name").getAsString();
            if (bones.put(name, bone) != null) throw new IllegalArgumentException("Duplicate bone " + name);
        }
        var baked = bake(model);
        var separation = new VehicleSurfaceSeparation();
        int moved = separation.separateModel(baked);
        if (moved == 0) return 0;
        var definitions = baked.bones();
        for (var chunk : baked.chunks()) {
            var bone = bones.get(definitions[chunk.attachBoneIndex()].name());
            var quads = separation.offsets(chunk.quads().positions());
            if (quads != null) shiftCubes(bone, chunk.quads(), quads, description);
            var mesh = separation.offsets(chunk.vertices().positions());
            if (mesh != null) shiftMesh(bone.getAsJsonObject("poly_mesh"), mesh);
        }
        // 再烘焙核对实际顶点与 UV，防止 SBM 升级后面顺序改变而静默错位。
        var expected = baked.chunks();
        var generated = bake(model);
        var actual = generated.chunks();
        if (expected.length != actual.length) throw new IllegalStateException("Chunk count changed");
        for (int i = 0; i < actual.length; i++) {
            var a = expected[i];
            var b = actual[i];
            String bone = definitions[a.attachBoneIndex()].name();
            check(bone, a.quads().positions(), b.quads().positions(), 0.00001f);
            check(bone, a.vertices().positions(), b.vertices().positions(), 0.00001f);
            check(bone, a.quads().uvs(), b.quads().uvs(), 0.000001f);
            check(bone, a.vertices().uvs(), b.vertices().uvs(), 0.000001f);
        }
        if (VehicleSurfaceSeparation.apply(generated) != 0)
            throw new IllegalStateException("Overlapping faces remain after generation");
        return moved;
    }

    private static void check(String bone, float[] expected, float[] actual, float tolerance) {
        if (expected.length != actual.length) throw new IllegalStateException("Face count changed on " + bone);
        for (int i = 0; i < expected.length; i++) {
            if (!(Math.abs(expected[i] - actual[i]) <= tolerance))
                throw new IllegalStateException(bone + " at " + i + ": " + expected[i] + " != " + actual[i]);
        }
    }

    // 一个 cube 的各面共享 origin。仅把需要移动的面拆出来，保留旋转、枢轴和原 UV。
    private static void shiftCubes(JsonObject bone, BakedQuadData baked, Vector3f[] offsets, JsonObject description) {
        JsonArray result = new JsonArray();
        int index = 0;
        for (var entry : bone.getAsJsonArray("cubes")) {
            var cube = entry.getAsJsonObject();
            var uv = cube.get("uv");
            int first = index;
            for (String side : SIDES) if (visible(uv, side)) index++;
            boolean changed = false;
            for (int i = first; i < index; i++) changed |= offsets[i * 4] != null;
            if (!changed) {
                result.add(cube);
                continue;
            }
            JsonObject stationary = null;
            int face = first;
            for (int side = 0; side < SIDES.length; side++) {
                String name = SIDES[side];
                if (!visible(uv, name)) continue;
                var delta = offsets[face * 4];
                var data = uv.isJsonArray() ? boxFace(baked.uvs(), face * 8, description) : uv.getAsJsonObject().get(name);
                if (delta == null && stationary != null) {
                    stationary.add(name, data);
                } else {
                    var part = cube.deepCopy();
                    var faces = new JsonObject();
                    faces.add(name, data);
                    part.add("uv", faces);
                    result.add(part);
                    stationary = delta == null ? faces : null;
                    if (delta != null) {
                        var n = baked.normals();
                        int p = face * 3;
                        int layers = Math.round(delta.dot(n[p], n[p+1], n[p+2]) / VehicleSurfaceSeparation.STEP);
                        int sign = (side == 0 || side == 2 || side == 5) ? -1 : 1;
                        add(part.getAsJsonArray("origin"), AXES[side], sign * layers * VehicleSurfaceSeparation.MODEL_STEP);
                    }
                }
                face++;
            }
        }
        if (index != baked.quadCount()) throw new IllegalStateException("SBM cube face order changed");
        bone.add("cubes", result);
    }

    private static boolean visible(JsonElement uv, String side) {
        if (uv.isJsonArray()) return true;
        var face = uv.getAsJsonObject().getAsJsonObject(side);
        if (face == null || !face.has("uv") || !face.has("uv_size")) return false;
        var size = face.getAsJsonArray("uv_size");
        return size.size() >= 2 && Math.abs(size.get(0).getAsFloat()) >= 1e-9f
                && Math.abs(size.get(1).getAsFloat()) >= 1e-9f;
    }

    private static JsonObject boxFace(float[] uv, int i, JsonObject description) {
        int w = description.get("texture_width").getAsInt(), h = description.get("texture_height").getAsInt();
        JsonObject face = new JsonObject();
        JsonArray origin = new JsonArray(), size = new JsonArray();
        origin.add(uv[i+2] * w);
        origin.add(uv[i+3] * h);
        // SBM 会丢弃尺寸为零的逐面 UV，但 box UV 允许零宽采样。
        size.add(uv[i] == uv[i+2] ? 1e-8f : (uv[i] - uv[i+2]) * w);
        size.add(uv[i+5] == uv[i+3] ? 1e-8f : (uv[i+5] - uv[i+3]) * h);
        face.add("uv", origin);
        face.add("uv_size", size);
        return face;
    }

    private static void add(JsonArray array, int axis, double amount) {
        if (amount != 0) array.set(axis, new JsonPrimitive(array.get(axis).getAsDouble() + amount));
    }

    // 索引网格可能与未移动的相邻面共用顶点。只复制移动面的 position，UV、法线索引沿用原值。
    private static void shiftMesh(JsonObject mesh, Vector3f[] offsets) {
        var positions = mesh.getAsJsonArray("positions");
        var polys = mesh.get("polys");
        if (polys.isJsonPrimitive()) {
            int stride = polys.getAsString().equals("quad_list") ? 4 : 3;
            var indexed = new JsonArray();
            for (int i = 0; i + stride <= positions.size(); i += stride) {
                var poly = new JsonArray();
                for (int j = i; j < i + stride; j++) {
                    var v = new JsonArray();
                    v.add(j); v.add(j); v.add(j);
                    poly.add(v);
                }
                indexed.add(poly);
            }
            polys = indexed;
        }
        var result = new JsonArray();
        int cursor = 0;
        for (var element : polys.getAsJsonArray()) {
            var poly = element.getAsJsonArray();
            int count = poly.size();
            if (count > 1 && same(positions, poly, 0, count - 1)) count--;
            int start = cursor;
            var triangles = new JsonArray();
            boolean uniform = true;
            for (int i = 1; i + 1 < count; i++) {
                // SBM 以 ABC、CDA 的顺序输出四边形，其余多边形用扇形三角化。
                int a = count == 4 && i == 2 ? 2 : 0;
                int b = a == 2 ? 3 : i, c = a == 2 ? 0 : i + 1;
                if (same(positions, poly, a, b) || same(positions, poly, b, c) || same(positions, poly, a, c)) continue;
                var tri = new JsonArray();
                tri.add(poly.get(a)); tri.add(poly.get(b)); tri.add(poly.get(c));
                triangles.add(tri);
                uniform &= Objects.equals(offsets[start], offsets[cursor]);
                cursor += 3;
            }
            if (cursor == start) result.add(poly);
            else if (uniform) result.add(shiftPolygon(positions, poly, offsets[start]));
            else for (int i = 0; i < triangles.size(); i++) {
                result.add(shiftPolygon(positions, triangles.get(i).getAsJsonArray(), offsets[start + 3 * i]));
            }
        }
        if (cursor != offsets.length) throw new IllegalStateException("SBM mesh vertex count changed");
        mesh.add("polys", result);
    }

    private static boolean same(JsonArray positions, JsonArray poly, int a, int b) {
        var p = positions.get(poly.get(a).getAsJsonArray().get(0).getAsInt()).getAsJsonArray();
        var q = positions.get(poly.get(b).getAsJsonArray().get(0).getAsInt()).getAsJsonArray();
        for (int i = 0; i < 3; i++)
            if (Math.abs(p.get(i).getAsFloat() - q.get(i).getAsFloat()) >= 16e-6f) return false;
        return true;
    }

    private static JsonArray shiftPolygon(JsonArray positions, JsonArray poly, Vector3f delta) {
        if (delta == null) return poly;
        var copy = poly.deepCopy();
        for (var vertex : copy) {
            var indices = vertex.getAsJsonArray();
            int old = indices.get(0).getAsInt();
            while (indices.size() < 3) indices.add(old);
            var point = positions.get(old).getAsJsonArray().deepCopy();
            add(point, 0, -16 * delta.x);
            add(point, 1, 16 * delta.y);
            add(point, 2, 16 * delta.z);
            indices.set(0, new JsonPrimitive(positions.size()));
            positions.add(point);
        }
        return copy;
    }
}
